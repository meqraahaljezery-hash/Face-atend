package com.example.core.i18n

import android.content.Context
import android.content.res.Configuration
import com.example.R
import com.example.data.local.AttendanceEntity
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val shortLabel: String,
    val isRtl: Boolean
) {
    AMHARIC(code = "am", nativeName = "አማርኛ", shortLabel = "አማ", isRtl = false),
    ARABIC(code = "ar", nativeName = "العربية", shortLabel = "ع", isRtl = true),
    ENGLISH(code = "en", nativeName = "English", shortLabel = "EN", isRtl = false);

    fun toLocale(): Locale = Locale.forLanguageTag(code)

    companion object {
        val DEFAULT: AppLanguage = AMHARIC

        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DEFAULT
        }
    }
}

object LocaleManager {
    private const val PREFS_NAME = "facetrack_locale_prefs"
    private const val KEY_SELECTED_LANGUAGE = "selected_language"
    private const val KEY_ORG_DEFAULT_LANGUAGE = "org_default_language"

    fun getSelectedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SELECTED_LANGUAGE, null)
        if (saved != null) return AppLanguage.fromCode(saved)
        val orgDefault = prefs.getString(KEY_ORG_DEFAULT_LANGUAGE, null)
        return AppLanguage.fromCode(orgDefault ?: AppLanguage.DEFAULT.code)
    }

    fun setSelectedLanguage(context: Context, language: AppLanguage) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SELECTED_LANGUAGE, language.code).apply()
    }

    fun getOrgDefaultLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromCode(prefs.getString(KEY_ORG_DEFAULT_LANGUAGE, AppLanguage.DEFAULT.code))
    }

    fun setOrgDefaultLanguage(context: Context, language: AppLanguage) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ORG_DEFAULT_LANGUAGE, language.code).apply()
    }

    fun wrapContext(base: Context, language: AppLanguage = getSelectedLanguage(base)): Context {
        val locale = language.toLocale()
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun localizedStatus(context: Context, rawStatus: String): String {
        return when (rawStatus.trim().uppercase(Locale.ROOT)) {
            "PRESENT", "حاضر" -> context.getString(R.string.status_present)
            "LATE", "متأخر" -> context.getString(R.string.status_late)
            "ABSENT", "غائب" -> context.getString(R.string.status_absent)
            "EARLY_DEPARTURE", "انصراف مبكر" -> context.getString(R.string.status_early_departure)
            "ON_LEAVE", "إجازة" -> context.getString(R.string.status_on_leave)
            "EXCUSED", "غياب بعذر" -> context.getString(R.string.status_excused)
            else -> rawStatus
        }
    }

    fun localizedPeriodName(context: Context, rawName: String): String {
        return when (rawName.trim()) {
            "الفترة الصباحية", "Morning Shift" -> context.getString(R.string.default_period_morning)
            "الفترة المسائية", "Evening Shift" -> context.getString(R.string.default_period_evening)
            "الفترة الليلية", "Night Shift" -> context.getString(R.string.default_period_night)
            else -> rawName
        }
    }

    fun isLateStatus(rawStatus: String): Boolean {
        val normalized = rawStatus.trim().uppercase(Locale.ROOT)
        return normalized == "LATE" || rawStatus == AttendanceEntity.STATUS_LATE
    }
}
