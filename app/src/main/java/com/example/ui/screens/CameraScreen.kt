package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import android.util.Size as AndroidSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ml.EmbeddingResult
import com.example.ml.FaceEmbeddingExtractor
import com.example.ui.components.CameraPermissionGate
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * شاشة الكاميرا لالتقاط صورة وجه الطالب الجديد واستخراج متجه الوجه (192 بُعداً)
 * مع وضع الالتقاط التلقائي السريع عند استقرار وجه واحد واضح داخل الإطار.
 */
@Composable
fun CameraScreen(
    isModelAvailable: Boolean,
    autoCaptureDefault: Boolean,
    onExtractEmbedding: (Bitmap) -> EmbeddingResult,
    onFaceCaptured: (FloatArray, Bitmap) -> Unit,
    onOpenModelGuide: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back)
                )
            }
            CameraPermissionGate(onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            })
        }
        return
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var detectedFaceCount by remember { mutableIntStateOf(0) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var autoCaptureEnabled by remember { mutableStateOf(autoCaptureDefault) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isModelMissingError by remember { mutableStateOf(false) }

    val currentAutoCapture by rememberUpdatedState(autoCaptureEnabled)
    val currentModelAvailable by rememberUpdatedState(isModelAvailable)

    val captureRequested = remember { AtomicBoolean(false) }
    val captureCompleted = remember { AtomicBoolean(false) }
    val steadyFaceFrames = remember { AtomicInteger(0) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val faceDetector = remember {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.18f)
            .build()
        FaceDetection.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            faceDetector.close()
            cameraExecutor.shutdown()
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    LaunchedEffect(lensFacing) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            AndroidSize(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    if (captureCompleted.get()) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val mirror = lensFacing == CameraSelector.LENS_FACING_FRONT
                    val uprightBitmap = try {
                        FaceEmbeddingExtractor.imageProxyToUprightBitmap(imageProxy, mirror)
                    } catch (_: Exception) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val inputImage = InputImage.fromBitmap(uprightBitmap, 0)
                    faceDetector.process(inputImage)
                        .addOnSuccessListener { faces ->
                            detectedFaceCount = faces.size

                            // التقاط تلقائي فوري عند ثبات وجه واحد لمدة 3 إطارات متتالية
                            if (faces.size == 1 && currentAutoCapture && currentModelAvailable && !isProcessingCapture) {
                                if (steadyFaceFrames.incrementAndGet() >= 3) {
                                    steadyFaceFrames.set(0)
                                    captureRequested.set(true)
                                    isProcessingCapture = true
                                }
                            } else if (faces.size != 1) {
                                steadyFaceFrames.set(0)
                            }

                            if (captureRequested.compareAndSet(true, false)) {
                                scope.launch {
                                    when {
                                        faces.isEmpty() -> {
                                            isProcessingCapture = false
                                            errorMessage = context.getString(R.string.camera_error_no_face)
                                            isModelMissingError = false
                                            uprightBitmap.recycle()
                                        }
                                        faces.size > 1 -> {
                                            isProcessingCapture = false
                                            errorMessage = context.getString(R.string.camera_error_multi_face)
                                            isModelMissingError = false
                                            uprightBitmap.recycle()
                                        }
                                        else -> {
                                            val face = faces.first()
                                            val cropped = withContext(Dispatchers.Default) {
                                                FaceEmbeddingExtractor.cropFaceBitmap(
                                                    uprightBitmap,
                                                    face.boundingBox
                                                )
                                            }
                                            uprightBitmap.recycle()
                                            if (cropped == null) {
                                                isProcessingCapture = false
                                                errorMessage = context.getString(R.string.camera_error_extract)
                                                isModelMissingError = false
                                                return@launch
                                            }
                                            val result = withContext(Dispatchers.Default) {
                                                onExtractEmbedding(cropped)
                                            }
                                            isProcessingCapture = false
                                            when (result) {
                                                is EmbeddingResult.Success -> {
                                                    if (captureCompleted.compareAndSet(false, true)) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onFaceCaptured(result.embedding, cropped)
                                                    } else {
                                                        cropped.recycle()
                                                    }
                                                }
                                                EmbeddingResult.ModelMissing -> {
                                                    cropped.recycle()
                                                    isModelMissingError = true
                                                    errorMessage = context.getString(R.string.model_status_missing_title)
                                                }
                                                is EmbeddingResult.Error -> {
                                                    cropped.recycle()
                                                    isModelMissingError = false
                                                    errorMessage = context.getString(R.string.camera_error_extract)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                uprightBitmap.recycle()
                            }
                        }
                        .addOnFailureListener {
                            uprightBitmap.recycle()
                            if (captureRequested.compareAndSet(true, false)) {
                                scope.launch {
                                    isProcessingCapture = false
                                    errorMessage = context.getString(R.string.camera_error_extract)
                                }
                            }
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                }

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            } catch (e: Exception) {
                Log.e("CameraScreen", "Camera init failed", e)
                errorMessage = context.getString(R.string.camera_error_init)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val ovalColor = when (detectedFaceCount) {
        1 -> SuccessEmerald
        0 -> Color.White.copy(alpha = 0.85f)
        else -> WarningAmber
    }

    val hintText = when (detectedFaceCount) {
        1 -> if (autoCaptureEnabled && isModelAvailable) {
            stringResource(R.string.camera_hint_single_face)
        } else {
            stringResource(R.string.camera_hint_single_manual)
        }
        0 -> stringResource(R.string.camera_hint_no_face)
        else -> stringResource(R.string.camera_hint_multiple_faces)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Oval Alignment Overlay
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.45f))
            val ovalW = size.width * 0.72f
            val ovalH = ovalW * 1.28f
            val left = (size.width - ovalW) / 2f
            val top = (size.height - ovalH) / 2.25f

            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(ovalW, ovalH),
                cornerRadius = CornerRadius(ovalW / 2f, ovalW / 2f),
                blendMode = BlendMode.Clear
            )
            drawRoundRect(
                color = ovalColor,
                topLeft = Offset(left, top),
                size = Size(ovalW, ovalH),
                cornerRadius = CornerRadius(ovalW / 2f, ovalW / 2f),
                style = Stroke(width = 4.dp.toPx())
            )
        }

        // Top Bar Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("camera_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = Color.White
                )
            }

            Text(
                text = stringResource(R.string.camera_enroll_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            IconButton(
                onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                        CameraSelector.LENS_FACING_BACK
                    } else {
                        CameraSelector.LENS_FACING_FRONT
                    }
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("camera_switch_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = stringResource(R.string.camera_action_switch),
                    tint = Color.White
                )
            }
        }

        // Bottom Controls & Guidance
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isModelAvailable) {
                Surface(
                    color = WarningAmber.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.model_status_missing_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenModelGuide) {
                            Text(
                                text = stringResource(R.string.model_guide_button),
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            errorMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (isModelMissingError) {
                            TextButton(onClick = onOpenModelGuide) {
                                Text(stringResource(R.string.model_guide_button))
                            }
                        }
                    }
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.labelLarge,
                    color = ovalColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            // Auto-Capture Toggle Pill
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFFF5D88A),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.camera_auto_capture_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Switch(
                        checked = autoCaptureEnabled,
                        onCheckedChange = {
                            autoCaptureEnabled = it
                            steadyFaceFrames.set(0)
                        },
                        modifier = Modifier.testTag("camera_auto_capture_switch")
                    )
                }
            }

            // Shutter Capture Button
            IconButton(
                onClick = {
                    if (!isProcessingCapture) {
                        errorMessage = null
                        isModelMissingError = false
                        isProcessingCapture = true
                        captureRequested.set(true)
                    }
                },
                enabled = !isProcessingCapture,
                modifier = Modifier
                    .size(74.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (detectedFaceCount == 1) SuccessEmerald else Color.White)
                    .testTag("camera_shutter_button")
            ) {
                if (isProcessingCapture) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = stringResource(R.string.camera_action_capture),
                        tint = if (detectedFaceCount == 1) Color.White else Color(0xFF0E5A47),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}
