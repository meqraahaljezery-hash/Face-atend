package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * إعدادات الإدارة، بيانات المدير/المشرف، وقت الحلقة، عتبة التطابق (افتراضياً 55%)،
 * وحماية لوحة الإدارة برمز PIN مشفّر بـ SHA-256 (اختياري؛ يكون فارغاً للتجربة حتى يحدده المدير).
 */
data class AdminSettings(
    val academyName: String = "مقرأة الإمام الجزري",
    val sessionName: String = "الحلقة الرئيسية",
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
    val hasPinSet: Boolean = false
)

class AdminSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AdminSettings> = _settings.asStateFlow()

    private fun readSettings(): AdminSettings {
        val pinHash = prefs.getString(KEY_ADMIN_PIN_HASH, "").orEmpty()
        return AdminSettings(
            academyName = prefs.getString(KEY_ACADEMY_NAME, "مقرأة الإمام الجزري")
                ?.let { if (it == "المقرأة الإمام الجزري" || it.isBlank()) "مقرأة الإمام الجزري" else it }
                ?: "مقرأة الإمام الجزري",
            sessionName = prefs.getString(KEY_SESSION_NAME, "الحلقة الرئيسية")
                ?.ifBlank { "الحلقة الرئيسية" } ?: "الحلقة الرئيسية",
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
            hasPinSet = pinHash.isNotEmpty()
        )
    }

    fun update(transform: (AdminSettings) -> AdminSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(KEY_ACADEMY_NAME, next.academyName.trim().ifBlank { "مقرأة الإمام الجزري" })
            .putString(KEY_SESSION_NAME, next.sessionName.trim().ifBlank { "الحلقة الرئيسية" })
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
        private const val KEY_ADMIN_PIN_HASH = "admin_pin_hash"
    }
}
