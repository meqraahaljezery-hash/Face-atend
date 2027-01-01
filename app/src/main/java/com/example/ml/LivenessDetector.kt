package com.example.ml

import com.google.mlkit.vision.face.Face
import kotlin.math.abs

enum class LivenessStatus {
    CHECKING,
    LIVE,
    STATIC_SUSPECT
}

/**
 * Lightweight on-device liveness heuristic using ML Kit eye-openness probabilities
 * and subtle inter-frame head-pose / face-center micro-movement.
 *
 * Honest scope note: Helps deter casual static-photo or frozen-screen spoofing
 * without slowing recognition, but is not a replacement for dedicated 3D depth/NIR
 * neural anti-spoofing hardware.
 */
class LivenessDetector {

    private var frameCount = 0
    private var lastCenterX: Float? = null
    private var lastCenterY: Float? = null
    private var lastYaw: Float? = null
    private var lastPitch: Float? = null
    private var lastEyeAvg: Float? = null

    private var cumulativeMotion = 0f
    private var cumulativeEyeDelta = 0f
    private var sawBlink = false
    private var lowEyeOpenSeen = false
    private var highEyeOpenSeen = false

    fun reset() {
        frameCount = 0
        lastCenterX = null
        lastCenterY = null
        lastYaw = null
        lastPitch = null
        lastEyeAvg = null
        cumulativeMotion = 0f
        cumulativeEyeDelta = 0f
        sawBlink = false
        lowEyeOpenSeen = false
        highEyeOpenSeen = false
    }

    fun evaluate(face: Face, frameWidth: Int, enabled: Boolean): LivenessStatus {
        if (!enabled) return LivenessStatus.LIVE

        val normW = frameWidth.coerceAtLeast(1).toFloat()
        val cx = face.boundingBox.exactCenterX() / normW
        val cy = face.boundingBox.exactCenterY() / normW
        val yaw = face.headEulerAngleY
        val pitch = face.headEulerAngleX

        val leftEye = face.leftEyeOpenProbability
        val rightEye = face.rightEyeOpenProbability
        val eyeAvg = if (leftEye != null && rightEye != null) (leftEye + rightEye) * 0.5f else null

        if (eyeAvg != null) {
            if (eyeAvg < 0.35f) lowEyeOpenSeen = true
            if (eyeAvg > 0.72f) highEyeOpenSeen = true
            if (lowEyeOpenSeen && highEyeOpenSeen) sawBlink = true
        }

        lastCenterX?.let { prevX ->
            lastCenterY?.let { prevY ->
                cumulativeMotion += abs(cx - prevX) + abs(cy - prevY)
            }
        }
        lastYaw?.let { prevYaw ->
            lastPitch?.let { prevPitch ->
                val angleDelta = abs(yaw - prevYaw) + abs(pitch - prevPitch)
                cumulativeMotion += angleDelta * 0.008f
            }
        }
        if (eyeAvg != null && lastEyeAvg != null) {
            cumulativeEyeDelta += abs(eyeAvg - lastEyeAvg!!)
        }

        lastCenterX = cx
        lastCenterY = cy
        lastYaw = yaw
        lastPitch = pitch
        lastEyeAvg = eyeAvg
        frameCount++

        return when {
            sawBlink || cumulativeEyeDelta >= 0.08f || cumulativeMotion >= 0.025f -> LivenessStatus.LIVE
            frameCount >= 14 && cumulativeMotion < 0.008f && cumulativeEyeDelta < 0.02f -> LivenessStatus.STATIC_SUSPECT
            else -> LivenessStatus.CHECKING
        }
    }
}
