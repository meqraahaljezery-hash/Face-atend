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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.audio.ScannerCue
import com.example.core.audio.ScannerSoundEngine
import com.example.core.i18n.LocaleManager
import com.example.data.local.PeriodEntity
import com.example.data.local.StudentEntity
import com.example.data.repository.AttendanceAction
import com.example.ml.BiometricFaceOverlayData
import com.example.ml.EmbeddingResult
import com.example.ml.FaceEmbeddingExtractor
import com.example.ml.FaceLandmarkOverlay
import com.example.ml.FaceQualityAnalyzer
import com.example.ml.FaceQualityStatus
import com.example.ml.LivenessDetector
import com.example.ml.LivenessStatus
import com.example.ml.ScannerVisualState
import com.example.ui.components.CameraPermissionGate
import com.example.ui.components.ScanResultOverlay
import com.example.ui.theme.ScannerAnalyzingBlue
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.PeriodScanOutcome
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Biometric face scanner screen powered by the preserved MobileFaceNet (192-dim) engine.
 * Adds independent ML Kit contours/landmarks geometric mesh, 3-sweep visual beam,
 * quality & lightweight liveness checks, multi-tone audio cues (3 short beeps ONLY after DB save),
 * and a rich confirmation overlay with captured face thumbnail.
 */
@Composable
fun AttendanceScreen(
    period: PeriodEntity?,
    action: AttendanceAction,
    students: List<StudentEntity>,
    matchThreshold: Float,
    isModelAvailable: Boolean,
    soundEnabled: Boolean,
    soundVolumePercent: Int,
    hapticsEnabled: Boolean,
    livenessEnabled: Boolean,
    scanOutcome: PeriodScanOutcome?,
    feedbackEvent: SharedFlow<ScannerCue>,
    onExtractEmbedding: (Bitmap) -> EmbeddingResult,
    onFindBestMatch: (FloatArray, List<StudentEntity>, Float) -> Pair<StudentEntity, Float>?,
    onFaceMatched: (StudentEntity, Float) -> Unit,
    onSpoofSuspectDetected: () -> Unit,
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
    val currentLivenessEnabled by rememberUpdatedState(livenessEnabled)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    var localMuted by remember { mutableStateOf(!soundEnabled) }
    val soundEngine = remember { ScannerSoundEngine(soundVolumePercent, soundEnabled) }
    LaunchedEffect(localMuted, soundVolumePercent) {
        soundEngine.configure(enabled = !localMuted, volumePercent = soundVolumePercent)
    }

    val unknownLabel = stringResource(R.string.attendance_status_unknown)
    val checkingLiveLabel = stringResource(R.string.scanner_liveness_checking)
    val qualityTooFar = stringResource(R.string.scanner_quality_too_far)
    val qualityAngle = stringResource(R.string.scanner_quality_angle_off)
    val qualityDark = stringResource(R.string.scanner_quality_too_dark)
    val qualityBright = stringResource(R.string.scanner_quality_too_bright)
    val qualityBlurry = stringResource(R.string.scanner_quality_blurry)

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
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(Unit) {
        feedbackEvent.collect { cue ->
            if (!localMuted) {
                soundEngine.play(cue)
            }
            if (currentHapticsEnabled && cue == ScannerCue.SUCCESS_CONFIRMED) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    var lastMatchedFaceBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Return smoothly after showing the confirmation overlay
    LaunchedEffect(scanOutcome) {
        if (scanOutcome is PeriodScanOutcome.Success) {
            delay(2_000L)
            onNavigateBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            soundEngine.close()
            lastMatchedFaceBitmap?.recycle()
            lastMatchedFaceBitmap = null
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
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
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
    var overlays by remember { mutableStateOf<List<BiometricFaceOverlayData>>(emptyList()) }
    var frameWidth by remember { mutableIntStateOf(1) }
    var frameHeight by remember { mutableIntStateOf(1) }
    var scannerState by remember { mutableStateOf(ScannerVisualState.IDLE) }
    var statusHint by remember { mutableStateOf<String?>(null) }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalysisTimeMs = remember { AtomicLong(0L) }
    val consecutiveMismatchFrames = remember { AtomicInteger(0) }
    val faceDetectedCuePlayed = remember { AtomicBoolean(false) }
    val lastQualityCueMs = remember { AtomicLong(0L) }
    val livenessDetector = remember { LivenessDetector() }

    val faceDetector = remember {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.14f)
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
                                scannerState = ScannerVisualState.IDLE
                                statusHint = null
                                consecutiveMismatchFrames.set(0)
                                faceDetectedCuePlayed.set(false)
                                livenessDetector.reset()
                                uprightBitmap.recycle()
                                return@addOnSuccessListener
                            }

                            if (faceDetectedCuePlayed.compareAndSet(false, true) && !localMuted) {
                                soundEngine.play(ScannerCue.FACE_DETECTED)
                            }

                            val studentList = currentStudents
                            val activeThreshold = currentThreshold
                            val newOverlays = ArrayList<BiometricFaceOverlayData>(faces.size)
                            var matchedAny = false
                            var topHint: String? = null
                            var frameState = ScannerVisualState.ANALYZING

                            for (face in faces) {
                                val contoursMap = buildContourMap(face)
                                val landmarkPoints = buildKeyLandmarkPoints(face)
                                val cropped = FaceEmbeddingExtractor.cropFaceBitmap(uprightBitmap, face.boundingBox)

                                if (cropped == null) {
                                    newOverlays.add(
                                        BiometricFaceOverlayData(
                                            boundingBox = face.boundingBox,
                                            label = unknownLabel,
                                            state = ScannerVisualState.POOR_QUALITY,
                                            contours = contoursMap,
                                            landmarks = landmarkPoints
                                        )
                                    )
                                    continue
                                }

                                val quality = FaceQualityAnalyzer.analyze(face, cropped, frameWidth, frameHeight)
                                if (!quality.isAcceptable) {
                                    val hint = when (quality.status) {
                                        FaceQualityStatus.TOO_FAR -> qualityTooFar
                                        FaceQualityStatus.ANGLE_OFF -> qualityAngle
                                        FaceQualityStatus.TOO_DARK -> qualityDark
                                        FaceQualityStatus.TOO_BRIGHT -> qualityBright
                                        FaceQualityStatus.BLURRY -> qualityBlurry
                                        FaceQualityStatus.GOOD -> ""
                                    }
                                    topHint = hint
                                    frameState = ScannerVisualState.POOR_QUALITY
                                    if (!localMuted && now - lastQualityCueMs.get() > 2_500L) {
                                        lastQualityCueMs.set(now)
                                        soundEngine.play(ScannerCue.POOR_QUALITY)
                                    }
                                    newOverlays.add(
                                        BiometricFaceOverlayData(
                                            boundingBox = face.boundingBox,
                                            label = hint,
                                            state = ScannerVisualState.POOR_QUALITY,
                                            contours = contoursMap,
                                            landmarks = landmarkPoints
                                        )
                                    )
                                    cropped.recycle()
                                    continue
                                }

                                // Lightweight liveness check on primary face
                                val liveness = livenessDetector.evaluate(face, frameWidth, currentLivenessEnabled)
                                if (liveness == LivenessStatus.STATIC_SUSPECT) {
                                    frameState = ScannerVisualState.FAILURE
                                    newOverlays.add(
                                        BiometricFaceOverlayData(
                                            boundingBox = face.boundingBox,
                                            label = "",
                                            state = ScannerVisualState.FAILURE,
                                            contours = contoursMap,
                                            landmarks = landmarkPoints
                                        )
                                    )
                                    cropped.recycle()
                                    onSpoofSuspectDetected()
                                    continue
                                }

                                val matchResult = if (studentList.isNotEmpty() && isModelAvailable) {
                                    val embResult = onExtractEmbedding(cropped)
                                    if (embResult is EmbeddingResult.Success) {
                                        onFindBestMatch(embResult.embedding, studentList, activeThreshold)
                                    } else null
                                } else null

                                if (matchResult != null) {
                                    if (liveness == LivenessStatus.LIVE) {
                                        matchedAny = true
                                        consecutiveMismatchFrames.set(0)
                                        val (student, score) = matchResult
                                        val pct = (score * 100f).toInt().coerceIn(0, 100)
                                        frameState = ScannerVisualState.SUCCESS
                                        val prev = lastMatchedFaceBitmap
                                        lastMatchedFaceBitmap = cropped.copy(Bitmap.Config.ARGB_8888, false)
                                        prev?.recycle()
                                        newOverlays.add(
                                            BiometricFaceOverlayData(
                                                boundingBox = face.boundingBox,
                                                label = "${student.name} • $pct%",
                                                state = ScannerVisualState.SUCCESS,
                                                contours = contoursMap,
                                                landmarks = landmarkPoints
                                            )
                                        )
                                        onFaceMatched(student, score)
                                    } else {
                                        // Still verifying live micro-motion/blink
                                        topHint = checkingLiveLabel
                                        frameState = ScannerVisualState.ANALYZING
                                        newOverlays.add(
                                            BiometricFaceOverlayData(
                                                boundingBox = face.boundingBox,
                                                label = checkingLiveLabel,
                                                state = ScannerVisualState.ANALYZING,
                                                contours = contoursMap,
                                                landmarks = landmarkPoints
                                            )
                                        )
                                    }
                                } else {
                                    newOverlays.add(
                                        BiometricFaceOverlayData(
                                            boundingBox = face.boundingBox,
                                            label = unknownLabel,
                                            state = ScannerVisualState.ANALYZING,
                                            contours = contoursMap,
                                            landmarks = landmarkPoints
                                        )
                                    )
                                }
                                cropped.recycle()
                            }

                            if (!matchedAny && frameState == ScannerVisualState.ANALYZING && studentList.isNotEmpty() && isModelAvailable && topHint == null) {
                                if (consecutiveMismatchFrames.incrementAndGet() >= 8) {
                                    consecutiveMismatchFrames.set(0)
                                    frameState = ScannerVisualState.FAILURE
                                    onNoMatchDetected()
                                }
                            }

                            overlays = newOverlays
                            scannerState = frameState
                            statusHint = topHint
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

    val localizedPeriod = LocaleManager.localizedPeriodName(context, period?.name.orEmpty())
    val thresholdPercent = (matchThreshold * 100f).toInt()
    val modeTitle = if (action == AttendanceAction.CHECK_IN) {
        stringResource(R.string.attendance_mode_check_in, localizedPeriod)
    } else {
        stringResource(R.string.attendance_mode_check_out, localizedPeriod)
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        FaceLandmarkOverlay(
            faces = overlays,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            visualState = scannerState
        )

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
                        .background(Color.Black.copy(alpha = 0.52f))
                        .testTag("attendance_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_back), tint = Color.White)
                }

                Surface(color = Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(50)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(modeTitle, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            text = stringResource(R.string.attendance_threshold_dynamic, thresholdPercent),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF5EBD0)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { localMuted = !localMuted },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f))
                            .testTag("attendance_mute_button")
                    ) {
                        Icon(
                            imageVector = if (localMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_toggle_mute),
                            tint = Color.White
                        )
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
                            .background(Color.Black.copy(alpha = 0.52f))
                            .testTag("attendance_switch_camera_button")
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = stringResource(R.string.camera_action_switch), tint = Color.White)
                    }
                }
            }

            if (!isModelAvailable) {
                Surface(color = WarningAmber.copy(alpha = 0.92f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.model_status_missing_title), style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenModelGuide) {
                            Text(stringResource(R.string.model_guide_button), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (students.isEmpty()) {
                Surface(color = Color.Black.copy(alpha = 0.72f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.attendance_no_students_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFDFA0),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Bottom live status pill
        if (scanOutcome == null) {
            val pillColor = when (scannerState) {
                ScannerVisualState.POOR_QUALITY -> WarningAmber.copy(alpha = 0.90f)
                ScannerVisualState.ANALYZING -> ScannerAnalyzingBlue.copy(alpha = 0.85f)
                else -> Color.Black.copy(alpha = 0.62f)
            }
            Surface(
                color = pillColor,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = statusHint ?: stringResource(R.string.attendance_status_scanning),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        scanOutcome?.let { outcome ->
            ScanResultOverlay(
                outcome = outcome,
                periodName = period?.name.orEmpty(),
                capturedFace = lastMatchedFaceBitmap,
                onRetry = {
                    consecutiveMismatchFrames.set(0)
                    livenessDetector.reset()
                    faceDetectedCuePlayed.set(false)
                    onRetryScan()
                },
                onBack = onNavigateBack,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun buildContourMap(face: com.google.mlkit.vision.face.Face): Map<Int, List<android.graphics.PointF>> {
    val types = intArrayOf(
        FaceContour.FACE,
        FaceContour.LEFT_EYEBROW_TOP,
        FaceContour.RIGHT_EYEBROW_TOP,
        FaceContour.LEFT_EYE,
        FaceContour.RIGHT_EYE,
        FaceContour.NOSE_BRIDGE,
        FaceContour.NOSE_BOTTOM,
        FaceContour.UPPER_LIP_TOP,
        FaceContour.LOWER_LIP_BOTTOM
    )
    val map = HashMap<Int, List<android.graphics.PointF>>(types.size)
    for (type in types) {
        face.getContour(type)?.points?.let { pts ->
            if (pts.isNotEmpty()) map[type] = pts
        }
    }
    return map
}

private fun buildKeyLandmarkPoints(face: com.google.mlkit.vision.face.Face): List<android.graphics.PointF> {
    val types = listOf(
        FaceLandmark.LEFT_EYE,
        FaceLandmark.RIGHT_EYE,
        FaceLandmark.NOSE_BASE,
        FaceLandmark.MOUTH_RIGHT,
        FaceLandmark.MOUTH_LEFT
    )
    return types.mapNotNull { face.getLandmark(it)?.position }
}
