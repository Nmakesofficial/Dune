package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ArabicFontStyle
import com.example.model.EnglishFontStyle

// Bundled local static fonts installed via font-util
val InstrumentSerifFontFamily = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold)
)

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.Medium),
    Font(R.font.lora, FontWeight.SemiBold)
)

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold)
)

val IbmPlexSansArabicFontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold)
)

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_bold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold)
)

val AmiriFontFamily = FontFamily(
    Font(R.font.amiri, FontWeight.Normal),
    Font(R.font.amiri, FontWeight.Medium),
    Font(R.font.amiri_bold, FontWeight.SemiBold),
    Font(R.font.amiri_bold, FontWeight.Bold)
)

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold)
)

val AlmaraiFontFamily = FontFamily(
    Font(R.font.almarai, FontWeight.Normal),
    Font(R.font.almarai, FontWeight.Medium),
    Font(R.font.almarai_bold, FontWeight.SemiBold),
    Font(R.font.almarai_bold, FontWeight.Bold)
)

val ReadexProFontFamily = FontFamily(
    Font(R.font.readex_pro, FontWeight.Normal),
    Font(R.font.readex_pro_medium, FontWeight.Medium),
    Font(R.font.readex_pro_bold, FontWeight.SemiBold),
    Font(R.font.readex_pro_bold, FontWeight.Bold)
)

val NotoKufiArabicFontFamily = FontFamily(
    Font(R.font.noto_kufi_arabic, FontWeight.Normal),
    Font(R.font.noto_kufi_arabic_medium, FontWeight.Medium),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.SemiBold),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold)
)

val AlexandriaFontFamily = FontFamily(
    Font(R.font.alexandria, FontWeight.Normal),
    Font(R.font.alexandria_medium, FontWeight.Medium),
    Font(R.font.alexandria_bold, FontWeight.SemiBold),
    Font(R.font.alexandria_bold, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold)
)

@Immutable
data class AppFontPalette(
    val latin: FontFamily = InterFontFamily,
    val latinDisplay: FontFamily = InstrumentSerifFontFamily,
    val arabic: FontFamily = IbmPlexSansArabicFontFamily,
    val mono: FontFamily = JetBrainsMonoFontFamily
) {
    fun forText(text: String, preferArabic: Boolean = false): FontFamily =
        if (preferArabic || isDominantlyArabic(text)) arabic else latin
}

val LocalAppFonts = staticCompositionLocalOf { AppFontPalette() }

fun resolveEnglishFont(style: EnglishFontStyle): FontFamily = when (style) {
    EnglishFontStyle.DEFAULT -> InterFontFamily
    EnglishFontStyle.EDITORIAL_SERIF -> LoraFontFamily
    EnglishFontStyle.GEOMETRIC_SANS -> SpaceGroteskFontFamily
}

fun resolveArabicFont(style: ArabicFontStyle): FontFamily = when (style) {
    ArabicFontStyle.IBM_PLEX_ARABIC -> IbmPlexSansArabicFontFamily
    ArabicFontStyle.DEFAULT -> CairoFontFamily
    ArabicFontStyle.CLASSICAL_NASKH -> AmiriFontFamily
    ArabicFontStyle.MODERN_TAJAWAL -> TajawalFontFamily
    ArabicFontStyle.ALMARAI -> AlmaraiFontFamily
    ArabicFontStyle.READEX_PRO -> ReadexProFontFamily
    ArabicFontStyle.NOTO_KUFI -> NotoKufiArabicFontFamily
    ArabicFontStyle.ALEXANDRIA -> AlexandriaFontFamily
}

fun containsArabicScript(text: String): Boolean =
    text.any { ch ->
        ch in '\u0600'..'\u06FF' ||
            ch in '\u0750'..'\u077F' ||
            ch in '\u08A0'..'\u08FF'
    }

fun containsLatinScript(text: String): Boolean =
    text.any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' }

fun isDominantlyArabic(text: String): Boolean {
    var ar = 0
    var lat = 0
    for (ch in text) {
        when {
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\u08A0'..'\u08FF' -> ar++
            ch in 'A'..'Z' || ch in 'a'..'z' -> lat++
        }
    }
    return ar > 0 && ar >= lat / 2
}

/**
 * Detects language scripts present in a single message so mixed-language conversations
 * (e.g. Arabic + English together) can be counted and rendered clearly.
 */
fun detectLanguagesInText(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    var hasArabic = false
    var hasLatin = false
    var hasJapanese = false
    var hasKorean = false
    var hasChinese = false
    for (ch in text) {
        when {
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\u08A0'..'\u08FF' -> hasArabic = true
            ch in 'A'..'Z' || ch in 'a'..'z' -> hasLatin = true
            ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF' -> hasJapanese = true
            ch in '\uAC00'..'\uD7AF' -> hasKorean = true
            ch in '\u4E00'..'\u9FFF' -> hasChinese = true
        }
    }
    return buildList {
        if (hasArabic) add("AR")
        if (hasLatin) add("EN")
        if (hasJapanese) add("JA")
        if (hasKorean) add("KO")
        if (hasChinese && !hasJapanese) add("ZH")
    }
}

fun buildDuneTypography(
    latinBody: FontFamily = OutfitFontFamily,
    latinDisplay: FontFamily = InstrumentSerifFontFamily,
    compactDisplay: Boolean = false
): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = latinDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = if (compactDisplay) 28.sp else 35.sp,
        lineHeight = if (compactDisplay) 40.sp else 42.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = latinDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = if (compactDisplay) 23.sp else 28.sp,
        lineHeight = if (compactDisplay) 34.sp else 34.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = latinDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = if (compactDisplay) 20.sp else 24.sp,
        lineHeight = if (compactDisplay) 30.sp else 30.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = latinBody,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp
    )
)

val DuneTypography = buildDuneTypography()
