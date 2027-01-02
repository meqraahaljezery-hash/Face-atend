package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val AlmaraiFontFamily = FontFamily(
    Font(R.font.almarai, FontWeight.Normal),
    Font(R.font.almarai, FontWeight.Medium),
    Font(R.font.almarai, FontWeight.SemiBold),
    Font(R.font.almarai, FontWeight.Bold)
)

val BelaBerekaFontFamily = FontFamily(
    Font(R.font.bela_bereka, FontWeight.Normal),
    Font(R.font.bela_bereka, FontWeight.Medium),
    Font(R.font.bela_bereka, FontWeight.SemiBold),
    Font(R.font.bela_bereka, FontWeight.Bold)
)

val AddisAbebaFontFamily = FontFamily(
    Font(R.font.addis_abeba, FontWeight.Normal),
    Font(R.font.addis_abeba, FontWeight.Medium),
    Font(R.font.addis_abeba, FontWeight.SemiBold),
    Font(R.font.addis_abeba, FontWeight.Bold)
)

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.ft_jakarta, FontWeight.Normal),
    Font(R.font.ft_jakarta, FontWeight.Medium),
    Font(R.font.ft_jakarta, FontWeight.SemiBold),
    Font(R.font.ft_jakarta, FontWeight.Bold)
)

fun buildTypographyForLanguage(languageCode: String): Typography {
    val displayFont = when (languageCode) {
        "am" -> BelaBerekaFontFamily
        "ar" -> AlmaraiFontFamily
        else -> PlusJakartaSansFontFamily
    }
    val bodyFont = when (languageCode) {
        "am" -> AddisAbebaFontFamily
        "ar" -> AlmaraiFontFamily
        else -> PlusJakartaSansFontFamily
    }
    return Typography(
        displaySmall = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 40.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 34.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 30.sp
        ),
        titleLarge = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 28.sp
        ),
        titleMedium = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        titleSmall = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 22.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 21.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp
        ),
        labelLarge = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
    )
}

val AlJazaariTypography = buildTypographyForLanguage("am")
