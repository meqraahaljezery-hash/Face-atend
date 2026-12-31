package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.media.AudioManager
import android.media.ToneGenerator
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
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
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
import com.example.data.local.PeriodEntity
import com.example.data.local.StudentEntity
import com.example.data.repository.AttendanceAction
import com.example.data.repository.AttendanceRepository
import com.example.ml.EmbeddingResult
import com.example.ml.FaceEmbeddingExtractor
import com.example.ui.components.CameraPermissionGate
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.PeriodScanOutcome
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

data class DetectedFaceOverlay(
    val boundingBox: Rect,
    val label: String,
    val isRecognized: Boolean
)

/**
 * شاشة الكاميرا الذكية لتسجيل دخول/خروج الطالب في الفترة المختارة:
 * - تتعرف بسرعة عند عتبة التطابق (الافتراضية 55%)
 * - عند المطابقة: تعرض تأكيد "حاضر" بالوقت الدقيق (س:د:ث) وتُغلق الكاميرا تلقائياً!
 * - عند عدم التطابق: تعرض رسالة واضحة "عذراً لم تطابق بصمة الوجه" مع زر إعادة المحاولة
 */
@Composable
fun AttendanceScreen(
    period: PeriodEntity?,
    action: AttendanceAction,
    students: List<StudentEntity>,
    matchThreshold: Float,
    isModelAvailable: Boolean,
    scanOutcome: PeriodScanOutcome?,
    feedbackEvent: SharedFlow<Unit>,
    onExtractEmbedding: (android.graphics.Bitmap) -> EmbeddingResult,
    onFindBestMatch: (FloatArray, List<StudentEntity>, Float) -> Pair<StudentEntity, Float>?,
    onFaceMatched: (StudentEntity, Float) -> Unit,
    onNoMatchDetected: () -> Unit,
    onRetryScan: () -> Unit,
    onOpenModelGuide: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    val currentStudents by rememberUpdatedState(students)
    val currentThreshold by rememberUpdatedState(matchThreshold)
    val currentOutcome by rememberUpdatedState(scanOutcome)
    val unknownLabel = stringResource(R.string.attendance_status_unknown)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val toneGenerator = remember {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
        } catch (_: Exception) {
            null
        }
    }

    LaunchedEffect(Unit) {
        feedbackEvent.collect {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            } catch (_: Exception) { }
        }
    }

    // إغلاق الكاميرا تلقائياً بعد نجاح تسجيل الدخول أو الخروج بـ 1.5 ثانية
    LaunchedEffect(scanOutcome) {
        if (scanOutcome is PeriodScanOutcome.Success) {
            delay(1_500L)
            onNavigateBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                toneGenerator?.release()
            } catch (_: Exception) { }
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_back))
            }
            CameraPermissionGate(onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            })
        }
        return
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var overlays by remember { mutableStateOf<List<DetectedFaceOverlay>>(emptyList()) }
    var frameWidth by remember { mutableIntStateOf(1) }
    var frameHeight by remember { mutableIntStateOf(1) }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalysisTimeMs = remember { AtomicLong(0L) }
    val consecutiveMismatchFrames = remember { AtomicInteger(0) }

    val faceDetector = remember {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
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
                    if (currentOutcome != null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastAnalysisTimeMs.get() < 110L) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastAnalysisTimeMs.set(now)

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
                            frameWidth = uprightBitmap.width.coerceAtLeast(1)
                            frameHeight = uprightBitmap.height.coerceAtLeast(1)

                            if (faces.isEmpty()) {
                                overlays = emptyList()
                                consecutiveMismatchFrames.set(0)
                                uprightBitmap.recycle()
                                return@addOnSuccessListener
                            }

                            val studentList = currentStudents
                            val activeThreshold = currentThreshold
                            val newOverlays = ArrayList<DetectedFaceOverlay>(faces.size)
                            var matchedAny = false

                            for (face in faces) {
                                val cropped = FaceEmbeddingExtractor.cropFaceBitmap(uprightBitmap, face.boundingBox)
                                val matchResult = if (cropped != null && studentList.isNotEmpty() && isModelAvailable) {
                                    val embResult = onExtractEmbedding(cropped)
                                    cropped.recycle()
                                    if (embResult is EmbeddingResult.Success) {
                                        onFindBestMatch(embResult.embedding, studentList, activeThreshold)
                                    } else null
                                } else {
                                    cropped?.recycle()
                                    null
                                }

                                if (matchResult != null) {
                                    matchedAny = true
                                    consecutiveMismatchFrames.set(0)
                                    val (student, score) = matchResult
                                    val pct = (score * 100f).toInt().coerceIn(0, 100)
                                    newOverlays.add(
                                        DetectedFaceOverlay(
                                            boundingBox = face.boundingBox,
                                            label = "${student.name} • $pct%",
                                            isRecognized = true
                                        )
                                    )
                                    onFaceMatched(student, score)
                                } else {
                                    newOverlays.add(
                                        DetectedFaceOverlay(
                                            boundingBox = face.boundingBox,
                                            label = unknownLabel,
                                            isRecognized = false
                                        )
                                    )
                                }
                            }

                            if (!matchedAny && studentList.isNotEmpty() && isModelAvailable) {
                                // إذا وُجد وجه واضح لـ 7 إطارات متتالية دون تطابق → أبلغ المستخدم
                                if (consecutiveMismatchFrames.incrementAndGet() >= 7) {
                                    consecutiveMismatchFrames.set(0)
                                    onNoMatchDetected()
                                }
                            }

                            overlays = newOverlays
                            uprightBitmap.recycle()
                        }
                        .addOnFailureListener { uprightBitmap.recycle() }
                        .addOnCompleteListener { imageProxy.close() }
                }

                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageAnalysis)
            } catch (e: Exception) {
                Log.e("AttendanceScreen", "Camera init failed", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val thresholdPercent = (matchThreshold * 100f).toInt()
    val modeTitle = if (action == AttendanceAction.CHECK_IN) {
        stringResource(R.string.attendance_mode_check_in, period?.name.orEmpty())
    } else {
        stringResource(R.string.attendance_mode_check_out, period?.name.orEmpty())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = max(size.width / frameWidth.toFloat(), size.height / frameHeight.toFloat())
            val offsetX = (size.width - frameWidth * scale) / 2f
            val offsetY = (size.height - frameHeight * scale) / 2f

            overlays.forEach { overlay ->
                val left = overlay.boundingBox.left * scale + offsetX
                val top = overlay.boundingBox.top * scale + offsetY
                val right = overlay.boundingBox.right * scale + offsetX
                val bottom = overlay.boundingBox.bottom * scale + offsetY
                val boxColor = if (overlay.isRecognized) SuccessEmerald else Color(0xFFE05252)

                drawRoundRect(
                    color = boxColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(24f, 24f),
                    style = Stroke(width = 4.dp.toPx())
                )
                val textWidth = labelPaint.measureText(overlay.label)
                val pillWidth = textWidth + 36f
                val pillHeight = 52f
                val centerX = (left + right) / 2f
                val pillTop = (top - pillHeight - 10f).coerceAtLeast(16f)

                drawRoundRect(
                    color = boxColor.copy(alpha = 0.92f),
                    topLeft = Offset(centerX - pillWidth / 2f, pillTop),
                    size = Size(pillWidth, pillHeight),
                    cornerRadius = CornerRadius(26f, 26f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    overlay.label,
                    centerX,
                    pillTop + 37f,
                    labelPaint
                )
            }
        }

        // Top Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .testTag("attendance_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_back), tint = Color.White)
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(50)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = modeTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.attendance_threshold_dynamic, thresholdPercent),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF5D88A)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .testTag("attendance_switch_camera_button")
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = stringResource(R.string.camera_action_switch), tint = Color.White)
                }
            }

            if (!isModelAvailable) {
                Surface(
                    color = WarningAmber.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.model_status_missing_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenModelGuide) {
                            Text(stringResource(R.string.model_guide_button), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (students.isEmpty()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.attendance_no_students_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFDFA0),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Bottom Scanning Hint (when no outcome yet)
        if (scanOutcome == null) {
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.attendance_status_scanning),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // Result Overlay (Auto-closing on success, Retry on mismatch)
        scanOutcome?.let { outcome ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                when (outcome) {
                    is PeriodScanOutcome.Success -> {
                        val isLate = outcome.lateMinutes > 0 && outcome.action == AttendanceAction.CHECK_IN && !outcome.isRepeat
                        val accent = if (isLate) WarningAmber else SuccessEmerald
                        val title = if (outcome.action == AttendanceAction.CHECK_IN) {
                            stringResource(R.string.attendance_check_in_confirmed, outcome.studentName)
                        } else {
                            stringResource(R.string.attendance_check_out_confirmed, outcome.studentName)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(78.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLate) Icons.Rounded.Schedule else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(46.dp)
                                    )
                                }
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${AttendanceRepository.formatDisplayTimeWithSeconds(outcome.timestamp)}  •  ${(outcome.similarity * 100f).toInt()}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (outcome.isRepeat) {
                                    Text(
                                        text = stringResource(
                                            if (outcome.action == AttendanceAction.CHECK_IN) R.string.attendance_already_done_in
                                            else R.string.attendance_already_done_out
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (isLate) {
                                    Text(
                                        text = stringResource(R.string.attendance_late_badge, outcome.lateMinutes),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = WarningAmber
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.attendance_auto_closing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is PeriodScanOutcome.NotCheckedInYet -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = WarningAmber,
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = stringResource(R.string.attendance_not_checked_in_yet, outcome.studentName),
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onNavigateBack,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(stringResource(R.string.nav_back))
                                    }
                                    Button(
                                        onClick = {
                                            consecutiveMismatchFrames.set(0)
                                            onRetryScan()
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(stringResource(R.string.action_retry))
                                    }
                                }
                            }
                        }
                    }

                    PeriodScanOutcome.NoMatch -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(ErrorCrimson.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = ErrorCrimson,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.attendance_no_match_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = ErrorCrimson,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.attendance_no_match_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onNavigateBack,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(stringResource(R.string.nav_back))
                                    }
                                    Button(
                                        onClick = {
                                            consecutiveMismatchFrames.set(0)
                                            onRetryScan()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_retry))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
