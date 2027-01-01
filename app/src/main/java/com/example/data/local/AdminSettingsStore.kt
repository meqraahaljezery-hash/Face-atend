package com.example.data.local

import android.content.Context
import com.example.core.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * Organization branding, admin/manager info, schedule defaults, recognition threshold (default 55%),
 * default language (Amharic on first launch), and optional SHA-256 Admin PIN.
 */
data class AdminSettings(
    val academyName: String = DEFAULT_ORG_NAME,
    val sessionName: String = DEFAULT_GROUP_NAME,
    val adminName: String = "",
    val managerName: String = "",
    val managerEmail: String = "",
    val managerPhone: String = "",
    val sessionStartHour: Int = 8,
    val sessionStartMinute: Int = 0,
    val gracePeriodMinutes: Int = 15,
    val matchThreshold: Float = 0.55f,
    val autoCaptureEnabled: Boolean = true,
    val feedbackSoundEnabled: Boolean = true,
    val feedbackVolumePercent: Int = 85,
    val hapticsEnabled: Boolean = true,
    val livenessCheckEnabled: Boolean = true,
    val defaultLanguageCode: String = AppLanguage.DEFAULT.code,
    val hasPinSet: Boolean = false
) {
    companion object {
        const val DEFAULT_ORG_NAME = "FaceTrack Pro"
        const val DEFAULT_GROUP_NAME = "Main Branch"
    }
}

class AdminSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AdminSettings> = _settings.asStateFlow()

    private fun readSettings(): AdminSettings {
        val pinHash = prefs.getString(KEY_ADMIN_PIN_HASH, "").orEmpty()
        val storedOrg = prefs.getString(KEY_ACADEMY_NAME, null)
        val resolvedOrg = if (storedOrg.isNullOrBlank()) {
            AdminSettings.DEFAULT_ORG_NAME
        } else {
            storedOrg
        }
        val storedGroup = prefs.getString(KEY_SESSION_NAME, null)
        val resolvedGroup = if (storedGroup.isNullOrBlank()) {
            AdminSettings.DEFAULT_GROUP_NAME
        } else {
            storedGroup
        }
        return AdminSettings(
            academyName = resolvedOrg,
            sessionName = resolvedGroup,
            adminName = prefs.getString(KEY_ADMIN_NAME, "") ?: "",
            managerName = prefs.getString(KEY_MANAGER_NAME, "") ?: "",
            managerEmail = prefs.getString(KEY_MANAGER_EMAIL, "") ?: "",
            managerPhone = prefs.getString(KEY_MANAGER_PHONE, "") ?: "",
            sessionStartHour = prefs.getInt(KEY_START_HOUR, 8).coerceIn(0, 23),
            sessionStartMinute = prefs.getInt(KEY_START_MINUTE, 0).coerceIn(0, 59),
            gracePeriodMinutes = prefs.getInt(KEY_GRACE_MINUTES, 15).coerceIn(0, 120),
            matchThreshold = prefs.getFloat(KEY_MATCH_THRESHOLD, DEFAULT_THRESHOLD).coerceIn(0.45f, 0.90f),
            autoCaptureEnabled = prefs.getBoolean(KEY_AUTO_CAPTURE, true),
            feedbackSoundEnabled = prefs.getBoolean(KEY_FEEDBACK_SOUND, true),
            feedbackVolumePercent = prefs.getInt(KEY_FEEDBACK_VOLUME, 85).coerceIn(0, 100),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
            livenessCheckEnabled = prefs.getBoolean(KEY_LIVENESS_ENABLED, true),
            defaultLanguageCode = prefs.getString(KEY_DEFAULT_LANGUAGE, AppLanguage.DEFAULT.code)
                ?: AppLanguage.DEFAULT.code,
            hasPinSet = pinHash.isNotEmpty()
        )
    }

    fun update(transform: (AdminSettings) -> AdminSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(KEY_ACADEMY_NAME, next.academyName.trim().ifBlank { AdminSettings.DEFAULT_ORG_NAME })
            .putString(KEY_SESSION_NAME, next.sessionName.trim().ifBlank { AdminSettings.DEFAULT_GROUP_NAME })
            .putString(KEY_ADMIN_NAME, next.adminName.trim())
            .putString(KEY_MANAGER_NAME, next.managerName.trim())
            .putString(KEY_MANAGER_EMAIL, next.managerEmail.trim())
            .putString(KEY_MANAGER_PHONE, next.managerPhone.trim())
            .putInt(KEY_START_HOUR, next.sessionStartHour.coerceIn(0, 23))
            .putInt(KEY_START_MINUTE, next.sessionStartMinute.coerceIn(0, 59))
            .putInt(KEY_GRACE_MINUTES, next.gracePeriodMinutes.coerceIn(0, 120))
            .putFloat(KEY_MATCH_THRESHOLD, next.matchThreshold.coerceIn(0.45f, 0.90f))
            .putBoolean(KEY_AUTO_CAPTURE, next.autoCaptureEnabled)
            .putBoolean(KEY_FEEDBACK_SOUND, next.feedbackSoundEnabled)
            .putInt(KEY_FEEDBACK_VOLUME, next.feedbackVolumePercent.coerceIn(0, 100))
            .putBoolean(KEY_HAPTICS_ENABLED, next.hapticsEnabled)
            .putBoolean(KEY_LIVENESS_ENABLED, next.livenessCheckEnabled)
            .putString(KEY_DEFAULT_LANGUAGE, AppLanguage.fromCode(next.defaultLanguageCode).code)
            .apply()
        _settings.value = readSettings()
    }

    fun setAdminPin(pin: String) {
        val clean = pin.trim()
        val hash = if (clean.isEmpty()) "" else sha256(clean)
        prefs.edit().putString(KEY_ADMIN_PIN_HASH, hash).apply()
        _settings.value = readSettings()
    }

    fun clearAdminPin() {
        prefs.edit().putString(KEY_ADMIN_PIN_HASH, "").apply()
        _settings.value = readSettings()
    }

    fun verifyAdminPin(pin: String): Boolean {
        val storedHash = prefs.getString(KEY_ADMIN_PIN_HASH, "").orEmpty()
        if (storedHash.isEmpty()) return true
        return storedHash == sha256(pin.trim())
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "aljazaari_admin_settings"
        const val DEFAULT_THRESHOLD = 0.55f

        private const val KEY_ACADEMY_NAME = "academy_name"
        private const val KEY_SESSION_NAME = "session_name"
        private const val KEY_ADMIN_NAME = "admin_name"
        private const val KEY_MANAGER_NAME = "manager_name"
        private const val KEY_MANAGER_EMAIL = "manager_email"
        private const val KEY_MANAGER_PHONE = "manager_phone"
        private const val KEY_START_HOUR = "start_hour"
        private const val KEY_START_MINUTE = "start_minute"
        private const val KEY_GRACE_MINUTES = "grace_minutes"
        private const val KEY_MATCH_THRESHOLD = "match_threshold"
        private const val KEY_AUTO_CAPTURE = "auto_capture"
        private const val KEY_FEEDBACK_SOUND = "feedback_sound"
        private const val KEY_FEEDBACK_VOLUME = "feedback_volume"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_LIVENESS_ENABLED = "liveness_enabled"
        private const val KEY_DEFAULT_LANGUAGE = "default_language"
        private const val KEY_ADMIN_PIN_HASH = "admin_pin_hash"
    }
}
