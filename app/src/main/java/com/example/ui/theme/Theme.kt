package com.example.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.EnglishFontStyle
import java.util.Locale

@Immutable
data class DuneColors(
    val isDark: Boolean,
    val background: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val inputBg: Color,
    val inputBorder: Color,
    val inputBorderFocused: Color,
    val focusHalo: Color,
    val topSheen: Color,
    val dividerMid: Color,
    val modelBorder: Color,
    val controlFill: Color,
    val iconTint: Color,
    val disabledInk: Color,
    val heroLogo: Color,
    val heroLogoGhost: Color,
    val heroText: Color,
    val heroTextGhost: Color,
    val userBubble: Color,
    val userBubbleInk: Color,
    val assistantBubble: Color,
    val primaryInk: Color,
    val headingInk: Color,
    val bodyInk: Color,
    val placeholder: Color,
    val muted: Color,
    val sendEnabledBg: Color,
    val sendEnabledInk: Color,
    val sendDisabledBg: Color,
    val accentSand: Color,
    val accentSandOn: Color,
    val accentWarm: Color,
    val danger: Color
)

private val DarkDuneColors = DuneColors(
    isDark = true,
    background = DarkVoid,
    surfaceLow = DarkSurfaceLow,
    surface = DarkSurface,
    surfaceHigh = DarkSurfaceHigh,
    inputBg = DarkInputBg,
    inputBorder = DarkInputBorder,
    inputBorderFocused = DarkInputBorderFocused,
    focusHalo = DarkFocusHalo,
    topSheen = DarkTopSheen,
    dividerMid = DarkDividerMid,
    modelBorder = DarkModelBorder,
    controlFill = DarkControlFill,
    iconTint = DarkIconTint,
    disabledInk = DarkDisabledInk,
    heroLogo = DarkHeroLogo,
    heroLogoGhost = Color(0xFF565656),
    heroText = DarkHeroText,
    heroTextGhost = Color(0xFF6B6B6B),
    userBubble = DarkUserBubble,
    userBubbleInk = DarkUserBubbleInk,
    assistantBubble = DarkAssistantBubble,
    primaryInk = DarkPrimaryInk,
    headingInk = DarkIvoryInk,
    bodyInk = DarkCreamInk,
    placeholder = DarkPlaceholder,
    muted = DarkMuted,
    sendEnabledBg = DarkSendEnabledBg,
    sendEnabledInk = DarkSendEnabledInk,
    sendDisabledBg = DarkSendDisabledBg,
    accentSand = CamelSand,
    accentSandOn = CamelEspresso,
    accentWarm = DuneTerracotta,
    danger = DuneDanger
)

private val PureBlackDuneColors = DarkDuneColors.copy(
    background = PureBlackBg,
    surfaceLow = PureBlackSurfaceLow,
    surface = PureBlackSurface,
    surfaceHigh = PureBlackSurfaceHigh,
    inputBg = PureBlackInputBg,
    inputBorder = PureBlackBorder,
    controlFill = PureBlackControl,
    iconTint = PureBlackInk,
    heroLogo = Color(0xFFFFFFFF),
    heroText = Color(0xFFB5B5B5),
    userBubble = PureBlackInputBg,
    userBubbleInk = PureBlackInk,
    assistantBubble = PureBlackSurface,
    primaryInk = PureBlackInk,
    headingInk = PureBlackInk,
    bodyInk = Color(0xFFF5F5F5),
    placeholder = PureBlackMuted,
    muted = PureBlackMuted,
    sendEnabledBg = PureBlackInk,
    sendEnabledInk = PureBlackBg,
    accentSand = Color(0xFFFFFFFF),
    accentSandOn = PureBlackBg
)

private val CharcoalDuneColors = DarkDuneColors.copy(
    background = CharcoalBg,
    surfaceLow = CharcoalSurfaceLow,
    surface = CharcoalSurface,
    surfaceHigh = CharcoalSurfaceHigh,
    inputBg = CharcoalInputBg,
    inputBorder = CharcoalBorder,
    controlFill = CharcoalControl,
    heroLogo = CharcoalHeroLogo,
    heroText = CharcoalHeroText,
    userBubble = CharcoalInputBg,
    userBubbleInk = DarkPrimaryInk,
    assistantBubble = CharcoalSurface
)

private val LightDuneColors = DuneColors(
    isDark = false,
    background = LightCanvas,
    surfaceLow = LightSurfaceLow,
    surface = LightSurface,
    surfaceHigh = LightSurfaceHigh,
    inputBg = LightInputBg,
    inputBorder = LightInputBorder,
    inputBorderFocused = LightInputBorderFocused,
    focusHalo = LightFocusHalo,
    topSheen = LightTopSheen,
    dividerMid = LightDividerMid,
    modelBorder = LightModelBorder,
    controlFill = LightControlFill,
    iconTint = LightIconTint,
    disabledInk = LightDisabledInk,
    heroLogo = LightHeroLogo,
    heroLogoGhost = Color(0xFF7D766D),
    heroText = LightHeroText,
    heroTextGhost = Color(0xFF69635B),
    userBubble = LightUserBubble,
    userBubbleInk = LightUserBubbleInk,
    assistantBubble = LightAssistantBubble,
    primaryInk = LightPrimaryInk,
    headingInk = LightIvoryInk,
    bodyInk = LightCreamInk,
    placeholder = LightPlaceholder,
    muted = LightMuted,
    sendEnabledBg = LightSendEnabledBg,
    sendEnabledInk = LightSendEnabledInk,
    sendDisabledBg = LightSendDisabledBg,
    accentSand = CamelSandDeep,
    accentSandOn = Color(0xFFFFFFFF),
    accentWarm = DuneTerracottaDeep,
    danger = DuneDangerLight
)

private val PureWhiteDuneColors = LightDuneColors.copy(
    background = PureWhiteBg,
    surfaceLow = PureWhiteSurfaceLow,
    surface = PureWhiteSurface,
    surfaceHigh = PureWhiteSurfaceHigh,
    inputBg = PureWhiteInputBg,
    inputBorder = PureWhiteBorder,
    controlFill = PureWhiteControl,
    iconTint = PureWhiteInk,
    heroLogo = PureWhiteInk,
    heroText = Color(0xFF333333),
    userBubble = PureWhiteInputBg,
    userBubbleInk = PureWhiteInk,
    assistantBubble = PureWhiteSurface,
    primaryInk = PureWhiteInk,
    headingInk = PureWhiteInk,
    bodyInk = Color(0xFF111111),
    placeholder = PureWhiteMuted,
    muted = PureWhiteMuted,
    sendEnabledBg = PureWhiteInk,
    sendEnabledInk = PureWhiteBg,
    accentSand = PureWhiteInk,
    accentSandOn = PureWhiteBg
)

private fun buildM3ColorScheme(c: DuneColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.accentSand,
        onPrimary = c.accentSandOn,
        secondary = c.accentWarm,
        onSecondary = c.sendEnabledInk,
        tertiary = c.bodyInk,
        onTertiary = c.sendEnabledInk,
        background = c.background,
        onBackground = c.bodyInk,
        surface = c.background,
        onSurface = c.bodyInk,
        surfaceVariant = c.surfaceHigh,
        onSurfaceVariant = c.placeholder,
        surfaceContainerLowest = c.background,
        surfaceContainerLow = c.surfaceLow,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceHigh,
        outline = c.inputBorder,
        outlineVariant = c.controlFill,
        error = c.danger,
        onError = c.sendEnabledInk
    )
} else {
    lightColorScheme(
        primary = c.primaryInk,
        onPrimary = c.background,
        secondary = c.accentWarm,
        onSecondary = c.background,
        tertiary = c.userBubble,
        onTertiary = c.background,
        background = c.background,
        onBackground = c.bodyInk,
        surface = c.background,
        onSurface = c.bodyInk,
        surfaceVariant = c.surface,
        onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.inputBg,
        surfaceContainerLow = c.surfaceLow,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceHigh,
        outline = c.inputBorder,
        outlineVariant = c.controlFill,
        error = c.danger,
        onError = c.background
    )
}

val LocalDuneColors = staticCompositionLocalOf { DarkDuneColors }

object DuneTheme {
    val colors: DuneColors
        @Composable
        @ReadOnlyComposable
        get() = LocalDuneColors.current

    val fonts: AppFontPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAppFonts.current
}

val DuneShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun resolveIsDarkTheme(mode: AppThemeMode): Boolean = when (mode) {
    AppThemeMode.DARK, AppThemeMode.PURE_BLACK, AppThemeMode.CHARCOAL -> true
    AppThemeMode.LIGHT, AppThemeMode.PURE_WHITE -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

fun previewColorsForTheme(mode: AppThemeMode, systemDark: Boolean = true): DuneColors = when (mode) {
    AppThemeMode.DARK -> DarkDuneColors
    AppThemeMode.PURE_BLACK -> PureBlackDuneColors
    AppThemeMode.CHARCOAL -> CharcoalDuneColors
    AppThemeMode.LIGHT -> LightDuneColors
    AppThemeMode.PURE_WHITE -> PureWhiteDuneColors
    AppThemeMode.SYSTEM -> if (systemDark) DarkDuneColors else LightDuneColors
}

@Composable
fun DuneTheme(
    themeMode: AppThemeMode = AppThemeMode.PURE_WHITE,
    language: AppLanguage = AppLanguage.ENGLISH,
    englishFont: EnglishFontStyle = EnglishFontStyle.DEFAULT,
    arabicFont: ArabicFontStyle = ArabicFontStyle.DEFAULT,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val extended = remember(themeMode, systemDark) {
        previewColorsForTheme(themeMode, systemDark)
    }
    val m3Scheme = remember(extended) { buildM3ColorScheme(extended) }

    val latinFamily = remember(englishFont) { resolveEnglishFont(englishFont) }
    val arabicFamily = remember(arabicFont) { resolveArabicFont(arabicFont) }
    val displayFamily = remember(englishFont) {
        when (englishFont) {
            EnglishFontStyle.DEFAULT -> InstrumentSerifFontFamily
            EnglishFontStyle.EDITORIAL_SERIF -> LoraFontFamily
            EnglishFontStyle.GEOMETRIC_SANS -> SpaceGroteskFontFamily
        }
    }
    val fontPalette = remember(latinFamily, displayFamily, arabicFamily) {
        AppFontPalette(
            latin = latinFamily,
            latinDisplay = displayFamily,
            arabic = arabicFamily,
            mono = JetBrainsMonoFontFamily
        )
    }
    val typography = remember(latinFamily, displayFamily, language, arabicFamily) {
        val activeBody = if (language.isRtl) arabicFamily else latinFamily
        val activeDisplay = if (language.isRtl) arabicFamily else displayFamily
        buildDuneTypography(latinBody = activeBody, latinDisplay = activeDisplay, compactDisplay = language.isRtl)
    }

    ProvideAppLocale(language = language) {
        CompositionLocalProvider(
            LocalDuneColors provides extended,
            LocalAppFonts provides fontPalette,
            LocalDensity provides Density(
                LocalDensity.current.density,
                LocalDensity.current.fontScale * fontScale.coerceIn(0.85f, 1.3f)
            )
        ) {
            MaterialTheme(
                colorScheme = m3Scheme,
                typography = typography,
                shapes = DuneShapes,
                content = content
            )
        }
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

@Composable
fun ProvideAppLocale(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val currentContext = LocalContext.current
    val baseContext = remember(currentContext) {
        currentContext.unwrapLocalizedContext()
    }
    val activityResultOwner = LocalActivityResultRegistryOwner.current
    val backPressedOwner = LocalOnBackPressedDispatcherOwner.current

    val locale = remember(language) {
        if (language == AppLanguage.ENGLISH) Locale.US
        else Locale.forLanguageTag(language.code)
    }
    val baseConfig = baseContext.resources.configuration
    val localizedConfig = remember(baseConfig, language) {
        Configuration(baseConfig).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(baseContext, language) {
        val localizedResources = runCatching {
            baseContext.createConfigurationContext(localizedConfig).resources
        }.getOrElse {
            baseContext.resources
        }
        LocalizedContextWrapper(baseContext, localizedResources)
    }
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val providedValues = buildList {
        add(LocalAppLanguage provides language)
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedConfig)
        add(LocalLayoutDirection provides layoutDirection)
        if (activityResultOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultOwner)
        }
        if (backPressedOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides backPressedOwner)
        }
    }.toTypedArray()

    CompositionLocalProvider(
        values = providedValues,
        content = content
    )
}

/**
 * Wraps an Activity or host [Context] so [getResources] and [getAssets] resolve
 * strings in the selected in-app language while keeping the [ContextWrapper]
 * chain intact for Activity lookups (permission launchers, BackHandler, dialogs, and popups).
 */
private class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

private tailrec fun Context.unwrapLocalizedContext(): Context =
    when (this) {
        is LocalizedContextWrapper -> baseContext.unwrapLocalizedContext()
        else -> this
    }

/**
 * Resolves a string resource against the in-app language ([LocalConfiguration] is provided by
 * [ProvideAppLocale]) instead of the device language. Used by popups/menus, which can otherwise
 * keep showing the device language (e.g. Arabic) when the app language is English.
 */
@Composable
fun appStringResource(@androidx.annotation.StringRes id: Int, vararg args: Any): String {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val localized = remember(context, appLanguage) {
        val base = context.unwrapLocalizedContext()
        val locale = if (appLanguage == AppLanguage.ENGLISH) {
            Locale.US
        } else {
            Locale.forLanguageTag(appLanguage.code)
        }
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        runCatching { base.createConfigurationContext(config) }.getOrDefault(base)
    }
    return if (args.isEmpty()) localized.resources.getString(id) else localized.resources.getString(id, *args)
}
