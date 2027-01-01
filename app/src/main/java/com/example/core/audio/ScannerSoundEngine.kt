package com.example.core.audio

import android.media.AudioManager
import android.media.ToneGenerator
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class ScannerCue {
    FACE_DETECTED,
    SCANNING,
    SUCCESS_CONFIRMED,
    DUPLICATE,
    FAILURE,
    POOR_QUALITY
}

/**
 * Offline multi-tone audio feedback engine for the biometric face scanner.
 * Plays 3 crisp short beeps ONLY when called after database persistence succeeds.
 */
class ScannerSoundEngine(
    initialVolumePercent: Int = 85,
    initialEnabled: Boolean = true
) : AutoCloseable {

    private val executor = Executors.newSingleThreadExecutor()
    private val released = AtomicBoolean(false)

    @Volatile
    private var volumePercent: Int = initialVolumePercent.coerceIn(0, 100)

    @Volatile
    private var enabled: Boolean = initialEnabled

    @Volatile
    private var lastVolumeApplied: Int = -1

    private var toneGenerator: ToneGenerator? = null

    fun configure(enabled: Boolean, volumePercent: Int) {
        this.enabled = enabled
        this.volumePercent = volumePercent.coerceIn(0, 100)
    }

    fun play(cue: ScannerCue) {
        if (!enabled || volumePercent <= 0 || released.get()) return
        executor.execute {
            if (released.get() || !enabled || volumePercent <= 0) return@execute
            try {
                val generator = ensureGenerator(volumePercent) ?: return@execute
                when (cue) {
                    ScannerCue.FACE_DETECTED -> {
                        generator.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
                    }
                    ScannerCue.SCANNING -> {
                        generator.startTone(ToneGenerator.TONE_SUP_PIP, 55)
                    }
                    ScannerCue.SUCCESS_CONFIRMED -> {
                        // Exactly 3 short crisp confirmation beeps ("beep, beep, beep")
                        repeat(3) { index ->
                            if (released.get()) return@execute
                            generator.startTone(ToneGenerator.TONE_PROP_ACK, 85)
                            if (index < 2) {
                                Thread.sleep(135L)
                            }
                        }
                    }
                    ScannerCue.DUPLICATE -> {
                        generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
                        Thread.sleep(150L)
                        generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
                    }
                    ScannerCue.FAILURE -> {
                        generator.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                        Thread.sleep(210L)
                        generator.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                    }
                    ScannerCue.POOR_QUALITY -> {
                        generator.startTone(ToneGenerator.TONE_PROP_NACK, 120)
                    }
                }
            } catch (_: Exception) {
                // Safe fallback on devices without audio stream availability
            }
        }
    }

    private fun ensureGenerator(volume: Int): ToneGenerator? {
        if (toneGenerator != null && lastVolumeApplied == volume) {
            return toneGenerator
        }
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        return try {
            lastVolumeApplied = volume
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume).also {
                toneGenerator = it
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun close() {
        if (released.compareAndSet(false, true)) {
            executor.execute {
                try {
                    toneGenerator?.release()
                } catch (_: Exception) {
                } finally {
                    toneGenerator = null
                }
            }
            executor.shutdown()
        }
    }
}
