package com.example.ml

import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ScannerAnalyzingBlue
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.google.mlkit.vision.face.FaceContour
import kotlin.math.max

enum class ScannerVisualState {
    IDLE,
    ANALYZING,
    POOR_QUALITY,
    SUCCESS,
    FAILURE
}

data class BiometricFaceOverlayData(
    val boundingBox: Rect,
    val label: String,
    val state: ScannerVisualState,
    val contours: Map<Int, List<PointF>> = emptyMap(),
    val landmarks: List<PointF> = emptyList()
)

/**
 * Biometric face scanner HUD overlay:
 * - Connects ML Kit face contours & landmarks into a geometric mesh
 * - Draws corner reticle brackets tinted by semantic scanner color state
 * - Animates a luminous scanning beam sweeping top-to-bottom visually 3 times
 *   (purely visual animation — never triggers repeated MobileFaceNet inference!)
 */
@Composable
fun FaceLandmarkOverlay(
    faces: List<BiometricFaceOverlayData>,
    frameWidth: Int,
    frameHeight: Int,
    visualState: ScannerVisualState,
    modifier: Modifier = Modifier
) {
    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val sweepProgress = remember { Animatable(0f) }
    val hasActiveFace = faces.isNotEmpty()

    LaunchedEffect(hasActiveFace, visualState) {
        if (hasActiveFace && (visualState == ScannerVisualState.ANALYZING || visualState == ScannerVisualState.POOR_QUALITY)) {
            // Visually sweep top-to-bottom 3 times independently from MobileFaceNet inference
            repeat(3) {
                sweepProgress.snapTo(0f)
                sweepProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 680, easing = LinearEasing)
                )
            }
        } else {
            sweepProgress.snapTo(0f)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val scale = max(size.width / frameWidth.coerceAtLeast(1).toFloat(), size.height / frameHeight.coerceAtLeast(1).toFloat())
        val offsetX = (size.width - frameWidth * scale) / 2f
        val offsetY = (size.height - frameHeight * scale) / 2f

        fun mapPoint(p: PointF): Offset = Offset(p.x * scale + offsetX, p.y * scale + offsetY)

        faces.forEach { face ->
            val left = face.boundingBox.left * scale + offsetX
            val top = face.boundingBox.top * scale + offsetY
            val right = face.boundingBox.right * scale + offsetX
            val bottom = face.boundingBox.bottom * scale + offsetY
            val boxW = (right - left).coerceAtLeast(1f)
            val boxH = (bottom - top).coerceAtLeast(1f)

            val accent = when (face.state) {
                ScannerVisualState.SUCCESS -> SuccessEmerald
                ScannerVisualState.FAILURE -> ErrorCrimson
                ScannerVisualState.POOR_QUALITY -> WarningAmber
                ScannerVisualState.ANALYZING, ScannerVisualState.IDLE -> ScannerAnalyzingBlue
            }

            // 1. Subtle inner tint
            drawRoundRect(
                color = accent.copy(alpha = 0.08f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(24f, 24f)
            )

            // 2. Corner reticle brackets
            val cornerLen = (minOf(boxW, boxH) * 0.22f).coerceIn(24f, 64f)
            val strokePx = 4.dp.toPx()
            // Top-left
            drawLine(accent, Offset(left, top + cornerLen), Offset(left, top), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(accent, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = strokePx, cap = StrokeCap.Round)
            // Top-right
            drawLine(accent, Offset(right - cornerLen, top), Offset(right, top), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(accent, Offset(right, top), Offset(right, top + cornerLen), strokeWidth = strokePx, cap = StrokeCap.Round)
            // Bottom-left
            drawLine(accent, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(accent, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)
            // Bottom-right
            drawLine(accent, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(accent, Offset(right, bottom - cornerLen), Offset(right, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)

            // 3. Geometric Face Landmarks Mesh from ML Kit Contours
            val meshStroke = Stroke(width = 1.6.dp.toPx())
            val contourOrder = listOf(
                FaceContour.FACE to true,
                FaceContour.LEFT_EYEBROW_TOP to false,
                FaceContour.RIGHT_EYEBROW_TOP to false,
                FaceContour.LEFT_EYE to true,
                FaceContour.RIGHT_EYE to true,
                FaceContour.NOSE_BRIDGE to false,
                FaceContour.NOSE_BOTTOM to false,
                FaceContour.UPPER_LIP_TOP to false,
                FaceContour.LOWER_LIP_BOTTOM to false
            )
            contourOrder.forEach { (type, closed) ->
                val pts = face.contours[type] ?: return@forEach
                if (pts.size < 2) return@forEach
                val path = Path()
                val first = mapPoint(pts[0])
                path.moveTo(first.x, first.y)
                for (i in 1 until pts.size) {
                    val p = mapPoint(pts[i])
                    path.lineTo(p.x, p.y)
                }
                if (closed) path.close()
                drawPath(path = path, color = accent.copy(alpha = 0.72f), style = meshStroke)
            }

            // Connect key biometric landmarks into triangular geometry lines
            if (face.landmarks.size >= 3) {
                val mapped = face.landmarks.map(::mapPoint)
                for (i in mapped.indices) {
                    val next = mapped[(i + 1) % mapped.size]
                    drawLine(
                        color = accent.copy(alpha = 0.38f),
                        start = mapped[i],
                        end = next,
                        strokeWidth = 1.2.dp.toPx()
                    )
                }
                mapped.forEach { pt ->
                    drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = pt)
                    drawCircle(color = accent, radius = 2.dp.toPx(), center = pt)
                }
            }

            // 4. Visual Scanning Light Beam sweeping top-to-bottom 3 times
            if (face.state == ScannerVisualState.ANALYZING || face.state == ScannerVisualState.POOR_QUALITY) {
                val beamY = top + (boxH * sweepProgress.value)
                val bandHeight = (boxH * 0.16f).coerceIn(18f, 64f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0f),
                            accent.copy(alpha = 0.42f),
                            accent.copy(alpha = 0f)
                        ),
                        startY = (beamY - bandHeight * 0.5f).coerceAtLeast(top),
                        endY = (beamY + bandHeight * 0.5f).coerceAtMost(bottom)
                    ),
                    topLeft = Offset(left, (beamY - bandHeight * 0.5f).coerceAtLeast(top)),
                    size = Size(boxW, bandHeight.coerceAtMost(bottom - top))
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.90f),
                    start = Offset(left + 6f, beamY),
                    end = Offset(right - 6f, beamY),
                    strokeWidth = 2.2.dp.toPx()
                )
            }

            // 5. Status Label Pill above bounding box
            if (face.label.isNotBlank()) {
                val textWidth = labelPaint.measureText(face.label)
                val pillWidth = textWidth + 36f
                val pillHeight = 50f
                val centerX = (left + right) / 2f
                val pillTop = (top - pillHeight - 12f).coerceAtLeast(16f)
                drawRoundRect(
                    color = accent.copy(alpha = 0.94f),
                    topLeft = Offset(centerX - pillWidth / 2f, pillTop),
                    size = Size(pillWidth, pillHeight),
                    cornerRadius = CornerRadius(25f, 25f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    face.label,
                    centerX,
                    pillTop + 35f,
                    labelPaint
                )
            }
        }
    }
}
