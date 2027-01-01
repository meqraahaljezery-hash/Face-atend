package com.example.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.face.Face
import kotlin.math.abs

enum class FaceQualityStatus {
    GOOD,
    TOO_FAR,
    ANGLE_OFF,
    TOO_DARK,
    TOO_BRIGHT,
    BLURRY
}

data class FaceQualityReport(
    val status: FaceQualityStatus,
    val brightness: Float,
    val sharpness: Float
) {
    val isAcceptable: Boolean
        get() = status == FaceQualityStatus.GOOD
}

/**
 * Lightweight, fast on-device face image quality analyzer.
 * Evaluates pose angle, face scale, luminance brightness, and sharpness before running MobileFaceNet.
 */
object FaceQualityAnalyzer {

    fun analyze(
        face: Face,
        croppedFace: Bitmap,
        frameWidth: Int,
        frameHeight: Int
    ): FaceQualityReport {
        val minFrameDim = frameWidth.coerceAtMost(frameHeight).coerceAtLeast(1).toFloat()
        val faceSizeRatio = face.boundingBox.width().toFloat() / minFrameDim

        val yaw = abs(face.headEulerAngleY)
        val pitch = abs(face.headEulerAngleX)
        val roll = abs(face.headEulerAngleZ)

        val (brightness, sharpness) = measureLuminanceAndSharpness(croppedFace)

        val status = when {
            faceSizeRatio < 0.20f -> FaceQualityStatus.TOO_FAR
            yaw > 26f || pitch > 22f || roll > 24f -> FaceQualityStatus.ANGLE_OFF
            brightness < 42f -> FaceQualityStatus.TOO_DARK
            brightness > 232f -> FaceQualityStatus.TOO_BRIGHT
            sharpness < 14f -> FaceQualityStatus.BLURRY
            else -> FaceQualityStatus.GOOD
        }

        return FaceQualityReport(
            status = status,
            brightness = brightness,
            sharpness = sharpness
        )
    }

    private fun measureLuminanceAndSharpness(bitmap: Bitmap): Pair<Float, Float> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return 128f to 30f

        val grid = 24
        val stepX = (w.toFloat() / grid).coerceAtLeast(1f)
        val stepY = (h.toFloat() / grid).coerceAtLeast(1f)

        val lum = FloatArray(grid * grid)
        var sum = 0f
        var count = 0

        for (gy in 0 until grid) {
            val py = (gy * stepY).toInt().coerceIn(0, h - 1)
            for (gx in 0 until grid) {
                val px = (gx * stepX).toInt().coerceIn(0, w - 1)
                val pixel = bitmap.getPixel(px, py)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val yVal = 0.299f * r + 0.587f * g + 0.114f * b
                lum[gy * grid + gx] = yVal
                sum += yVal
                count++
            }
        }

        val meanBrightness = if (count > 0) sum / count else 128f

        // Fast gradient-magnitude sharpness proxy (higher = sharper edges, lower = blurry)
        var gradSum = 0f
        var gradCount = 0
        for (gy in 1 until grid - 1) {
            for (gx in 1 until grid - 1) {
                val idx = gy * grid + gx
                val dx = abs(lum[idx + 1] - lum[idx - 1])
                val dy = abs(lum[idx + grid] - lum[idx - grid])
                gradSum += (dx + dy) * 0.5f
                gradCount++
            }
        }
        val sharpness = if (gradCount > 0) gradSum / gradCount else 0f
        return meanBrightness to sharpness
    }
}
