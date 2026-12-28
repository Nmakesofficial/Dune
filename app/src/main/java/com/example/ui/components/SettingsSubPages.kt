package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.EnglishFontStyle
import com.example.model.DunePreferences
import com.example.model.VoicePace
import com.example.model.VoicePreset
import com.example.ui.theme.AlexandriaFontFamily
import com.example.ui.theme.AlmaraiFontFamily
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.IbmPlexSansArabicFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.MomentumGreenDark
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.NotoKufiArabicFontFamily
import com.example.ui.theme.ReadexProFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TajawalFontFamily
import com.example.ui.theme.previewColorsForTheme

// ============================================================================
// 1) APPEARANCE & THEMES — Live mini chat canvas + visual theme preview cards
// ============================================================================
@Composable
internal fun AppearanceSubPage(
    preferences: DunePreferences,
    isArabic: Boolean,
    uiFont: FontFamily,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    onLanguageChanged: (AppLanguage) -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val systemDark = isSystemInDarkTheme()
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)
    val activeAccent = if (colors.isDark) MomentumGreen else MomentumGreenDark

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Live mini-conversation preview banner reflecting active theme
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.accentSand.copy(alpha = if (colors.isDark) 0.14f else 0.22f),
                            cardBg
                        )
                    )
                )
                .border(0.8.dp, cardBorder, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "معاينة فورية" else "Live preview",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted,
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.85f))
                        .border(0.6.dp, cardBorder, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = themeDisplayLabel(preferences.themeMode, isArabic),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = colors.headingInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Miniature chat window showing user bubble + AI reply + composer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.background)
                    .border(0.6.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.userBubble)
                            .border(
                                0.6.dp,
                                colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.35f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (isArabic) "اقترح لي فكرة تصميم هادئة" else "Suggest a calm design idea",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = uiFont,
                                fontSize = 12.sp,
                                letterSpacing = 0.sp
                            ),
                            color = colors.userBubbleInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.accentSand)
                    )
                    Text(
                        text = if (isArabic) {
                            "استخدم بطاقات ناعمة بحواف دائرية وتباين مريح للعين."
                        } else {
                            "Soft rounded cards with balanced contrast feel effortless."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.bodyInk
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.inputBg)
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.muted.copy(alpha = 0.35f))
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.sendEnabledBg)
                    )
                }
            }
        }

        // 2-Column Rich Mini-Screen Theme Cards
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "اختر المظهر" else "Choose theme",
                subtitle = if (isArabic) "6 أنماط مصمّمة لراحة القراءة ليلاً ونهاراً" else "6 handcrafted palettes for day & night",
                uiFont = uiFont
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppThemeMode.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { mode ->
                            ThemePreviewCard(
                                mode = mode,
                                selected = preferences.themeMode == mode,
                                systemDark = systemDark,
                                isArabic = isArabic,
                                uiFont = uiFont,
                                activeAccent = activeAccent,
                                onClick = { onThemeModeChanged(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Tactile Side-by-Side Language Cards
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "لغة الواجهة" else "Interface language",
                subtitle = if (isArabic) "تغيير اتجاه التطبيق بالكامل تلقائياً" else "Automatically adapts full RTL / LTR layout",
                uiFont = uiFont
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LanguageChoiceCard(
                    code = "EN",
                    title = "English",
                    directionTag = "LTR",
                    titleFont = fonts.latin,
                    selected = preferences.language == AppLanguage.ENGLISH,
                    activeAccent = activeAccent,
                    tag = "app_lang_sub_en",
                    onClick = { onLanguageChanged(AppLanguage.ENGLISH) },
                    modifier = Modifier.weight(1f)
                )
                LanguageChoiceCard(
                    code = "AR",
                    title = "العربية",
                    directionTag = "RTL",
                    titleFont = fonts.arabic,
                    selected = preferences.language == AppLanguage.ARABIC,
                    activeAccent = activeAccent,
                    tag = "app_lang_sub_ar",
                    onClick = { onLanguageChanged(AppLanguage.ARABIC) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun ThemePreviewCard(
    mode: AppThemeMode,
    selected: Boolean,
    systemDark: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    activeAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val swatch = previewColorsForTheme(mode, systemDark)
    val darkSwatch = previewColorsForTheme(AppThemeMode.DARK, true)
    val lightSwatch = previewColorsForTheme(AppThemeMode.LIGHT, false)
    val borderColor by animateColorAsState(
        targetValue = if (selected) soft.primaryBg else soft.hairline,
        animationSpec = tween(200),
        label = "theme_card_border"
    )
    val subtitle = when (mode) {
        AppThemeMode.DARK -> if (isArabic) "افتراضي دافئ" else "Warm default"
        AppThemeMode.PURE_BLACK -> "OLED"
        AppThemeMode.CHARCOAL -> if (isArabic) "رمادي مطفي" else "Matte studio"
        AppThemeMode.LIGHT -> if (isArabic) "فاتح ناعم" else "Soft alabaster"
        AppThemeMode.PURE_WHITE -> if (isArabic) "أبيض ناصع" else "Crisp paper"
        AppThemeMode.SYSTEM -> if (isArabic) "تلقائي" else "Auto match"
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = if (selected && !soft.isDark) 10.dp else soft.cardShadow,
                borderColor = borderColor,
                borderWidth = if (selected) 1.8.dp else 0.6.dp
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(8.dp)
            .testTag("theme_swatch_${mode.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Miniature UI screen thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(17.dp))
                .border(0.5.dp, swatch.inputBorder.copy(alpha = 0.45f), RoundedCornerShape(17.dp))
        ) {
            if (mode == AppThemeMode.SYSTEM) {
                Row(modifier = Modifier.fillMaxSize()) {
                    MiniThemeHalf(
                        bg = lightSwatch.background,
                        bubble = lightSwatch.userBubble,
                        accent = lightSwatch.accentSand,
                        ink = lightSwatch.primaryInk,
                        modifier = Modifier.weight(1f)
                    )
                    MiniThemeHalf(
                        bg = darkSwatch.background,
                        bubble = darkSwatch.userBubble,
                        accent = darkSwatch.accentSand,
                        ink = darkSwatch.primaryInk,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(swatch.background)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Fake status pill + tiny user bubble
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(swatch.accentSand)
                        )
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(13.dp)
                                .clip(CircleShape)
                                .background(swatch.userBubble)
                        )
                    }
                    // Fake AI editorial text lines
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(swatch.primaryInk.copy(alpha = 0.72f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.52f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(swatch.primaryInk.copy(alpha = 0.34f))
                        )
                    }
                    // Fake mini composer bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(15.dp)
                            .clip(CircleShape)
                            .background(swatch.inputBg)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(swatch.sendEnabledBg)
                        )
                    }
                }
            }
        }

        // Card footer: label + subtitle + animated check circle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = themeDisplayLabel(mode, isArabic),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.headingInk,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SelectionCheckCircle(selected = selected, activeColor = activeAccent)
        }
    }
}

@Composable
private fun MiniThemeHalf(
    bg: Color,
    bubble: Color,
    accent: Color,
    ink: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(bg)
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.72f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.3f))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(bubble)
        )
    }
}

@Composable
private fun LanguageChoiceCard(
    code: String,
    title: String,
    directionTag: String,
    titleFont: FontFamily,
    selected: Boolean,
    activeAccent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val borderColor by animateColorAsState(
        targetValue = if (selected) soft.primaryBg else soft.hairline,
        animationSpec = tween(200),
        label = "lang_border"
    )
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = if (selected && !soft.isDark) 10.dp else soft.cardShadow,
                borderColor = borderColor,
                borderWidth = if (selected) 1.8.dp else 0.6.dp
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(16.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SoftPremiumPill(
                    text = "$code · $directionTag",
                    fontFamily = fonts.mono,
                    selected = selected,
                    fontSize = 10.sp,
                    horizontalPadding = 9.dp,
                    verticalPadding = 4.dp,
                    textDirection = TextDirection.Ltr
                )
            }
            SelectionCheckCircle(selected = selected, activeColor = soft.primaryBg)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = titleFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                letterSpacing = 0.sp
            ),
            color = soft.inkPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

// ============================================================================
// 2) VOICE & DICTATION — Minimal centered waveform pager, Auto language steppers,
//    Pace selector, Dictation language, and Privacy settings row (no local TTS)
// ============================================================================
@Composable
internal fun VoiceSubPage(
    preferences: DunePreferences,
    isArabic: Boolean,
    uiFont: FontFamily,
    onVoicePresetChanged: (VoicePreset, Boolean) -> Unit,
    onVoiceLanguageAutoChanged: (Boolean) -> Unit,
    onVoiceLanguageChanged: (AppLanguage) -> Unit,
    onVoicePaceChanged: (VoicePace) -> Unit,
    onDictationLanguageAutoChanged: (Boolean) -> Unit,
    onDictationLanguageChanged: (AppLanguage) -> Unit,
    onOpenPrivacySettings: () -> Unit
) {
    val colors = DuneTheme.colors
    val scope = rememberCoroutineScope()
    val presets = VoicePreset.entries
    val initialIndex = remember { presets.indexOf(preferences.voicePreset).coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { presets.size })
    var isPreviewAnimating by remember { mutableStateOf(false) }

    // Sync pager if preference updates externally
    LaunchedEffect(preferences.voicePreset) {
        val target = presets.indexOf(preferences.voicePreset).coerceAtLeast(0)
        if (pagerState.settledPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Update saved voice preset when user swipes (do not auto-play on initial open)
    LaunchedEffect(pagerState) {
        var firstEmission = true
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                if (firstEmission) {
                    firstEmission = false
                } else {
                    val preset = presets[page]
                    if (preset != preferences.voicePreset) {
                        onVoicePresetChanged(preset, false)
                    }
                }
            }
    }

    var activePicker by remember { mutableStateOf<VoicePickerTarget?>(null) }

    val discBg = if (colors.isDark) Color(0xFF17161C) else Color(0xFFF0EEF8)
    val accentBar = if (colors.isDark) Color(0xFFB3A6E8) else Color(0xFF6B5CE7)
    val inactiveDot = colors.muted.copy(alpha = if (colors.isDark) 0.42f else 0.35f)
    val dividerColor = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.52f)

    // Language options: null represents "Auto"
    val languageOptions: List<AppLanguage?> = remember { listOf(null) + AppLanguage.entries }
    val currentVoiceLangOption: AppLanguage? = if (preferences.voiceLanguageAuto) null else preferences.voiceLanguage
    val currentDictationLangOption: AppLanguage? = if (preferences.dictationLanguageAuto) null else preferences.dictationLanguage

    val voiceLangLabel = currentVoiceLangOption?.nativeLabel ?: if (isArabic) "تلقائي" else "Auto"
    val dictationLangLabel = currentDictationLangOption?.nativeLabel ?: if (isArabic) "تلقائي" else "Auto"
    val paceLabel = voicePaceLabel(preferences.voicePace, isArabic)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .testTag("voice_settings_page")
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (isArabic) "وضع الصوت" else "Voice mode",
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Normal,
                fontSize = 15.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Swipeable Hero Voice Disc Pager
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_preset_pager")
        ) { page ->
            val preset = presets[page]
            val isCurrent = pagerState.currentPage == page
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VoiceWaveformDisc(
                    preset = preset,
                    discBg = discBg,
                    barColor = accentBar,
                    isAnimating = isPreviewAnimating && isCurrent,
                    contentDescription = if (isArabic) {
                        "معاينة صوت ${voicePresetLabel(preset, true)}"
                    } else {
                        "Preview ${voicePresetLabel(preset, false)} voice"
                    },
                    onClick = {
                        isPreviewAnimating = true
                        onVoicePresetChanged(preset, true)
                    },
                    modifier = Modifier.testTag("voice_preset_${preset.name.lowercase()}")
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = voicePresetLabel(preset, isArabic),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 23.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    color = colors.headingInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Centered Pager Indicator Dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEachIndexed { idx, _ ->
                val selected = pagerState.currentPage == idx
                val dotColor by animateColorAsState(
                    targetValue = if (selected) accentBar else inactiveDot,
                    animationSpec = tween(180),
                    label = "voice_dot_color"
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(width = 22.dp, height = 28.dp)
                        .clickable(role = Role.Tab) {
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        }
                        .testTag("voice_preset_dot_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(
            color = dividerColor,
            thickness = 0.75.dp,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // Voice mode Language stepper (Auto by default, no Beta badge)
        VoiceStepperRow(
            valueText = voiceLangLabel,
            labelText = if (isArabic) "اللغة" else "Language",
            uiFont = uiFont,
            rowTag = "voice_language_row",
            prevTag = "voice_language_prev",
            nextTag = "voice_language_next",
            onPrevious = {
                val idx = languageOptions.indexOf(currentVoiceLangOption).coerceAtLeast(0)
                val prev = languageOptions[(idx - 1 + languageOptions.size) % languageOptions.size]
                if (prev == null) onVoiceLanguageAutoChanged(true) else onVoiceLanguageChanged(prev)
            },
            onNext = {
                val idx = languageOptions.indexOf(currentVoiceLangOption).coerceAtLeast(0)
                val next = languageOptions[(idx + 1) % languageOptions.size]
                if (next == null) onVoiceLanguageAutoChanged(true) else onVoiceLanguageChanged(next)
            },
            onOpenPicker = { activePicker = VoicePickerTarget.VOICE_LANGUAGE }
        )

        HorizontalDivider(
            color = dividerColor,
            thickness = 0.75.dp,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // Voice mode Pace stepper
        val paces = VoicePace.entries
        VoiceStepperRow(
            valueText = paceLabel,
            labelText = if (isArabic) "السرعة" else "Pace",
            uiFont = uiFont,
            rowTag = "voice_pace_row",
            prevTag = "voice_pace_prev",
            nextTag = "voice_pace_next",
            onPrevious = {
                val idx = paces.indexOf(preferences.voicePace).coerceAtLeast(0)
                onVoicePaceChanged(paces[(idx - 1 + paces.size) % paces.size])
            },
            onNext = {
                val idx = paces.indexOf(preferences.voicePace).coerceAtLeast(0)
                onVoicePaceChanged(paces[(idx + 1) % paces.size])
            },
            onOpenPicker = { activePicker = VoicePickerTarget.PACE }
        )

        HorizontalDivider(
            color = dividerColor,
            thickness = 0.75.dp,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Dictation section
        Text(
            text = if (isArabic) "الإملاء الصوتي" else "Dictation",
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Normal,
                fontSize = 15.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        VoiceStepperRow(
            valueText = dictationLangLabel,
            labelText = if (isArabic) "اللغة" else "Language",
            uiFont = uiFont,
            rowTag = "dictation_language_row",
            prevTag = "dictation_language_prev",
            nextTag = "dictation_language_next",
            onPrevious = {
                val idx = languageOptions.indexOf(currentDictationLangOption).coerceAtLeast(0)
                val prev = languageOptions[(idx - 1 + languageOptions.size) % languageOptions.size]
                if (prev == null) onDictationLanguageAutoChanged(true) else onDictationLanguageChanged(prev)
            },
            onNext = {
                val idx = languageOptions.indexOf(currentDictationLangOption).coerceAtLeast(0)
                val next = languageOptions[(idx + 1) % languageOptions.size]
                if (next == null) onDictationLanguageAutoChanged(true) else onDictationLanguageChanged(next)
            },
            onOpenPicker = { activePicker = VoicePickerTarget.DICTATION_LANGUAGE }
        )

        HorizontalDivider(
            color = dividerColor,
            thickness = 0.75.dp,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // Privacy settings row
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpenPrivacySettings)
                .padding(horizontal = 24.dp, vertical = 22.dp)
                .testTag("voice_privacy_settings_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.PrivacyTip,
                contentDescription = null,
                tint = colors.headingInk,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = if (isArabic) "إعدادات الخصوصية" else "Privacy settings",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = 17.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.headingInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(28.dp))
    }

    // Minimal selection dialog when tapping a stepper row's center
    activePicker?.let { target ->
        val title = when (target) {
            VoicePickerTarget.VOICE_LANGUAGE -> if (isArabic) "لغة وضع الصوت" else "Voice language"
            VoicePickerTarget.DICTATION_LANGUAGE -> if (isArabic) "لغة الإملاء الصوتي" else "Dictation language"
            VoicePickerTarget.PACE -> if (isArabic) "سرعة الصوت" else "Pace"
        }
        AlertDialog(
            onDismissRequest = { activePicker = null },
            containerColor = if (colors.isDark) Color(0xFF18181A) else colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.headingInk
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    when (target) {
                        VoicePickerTarget.PACE -> {
                            VoicePace.entries.forEach { pace ->
                                val picked = preferences.voicePace == pace
                                VoicePickerOptionRow(
                                    label = voicePaceLabel(pace, isArabic),
                                    selected = picked,
                                    accentColor = accentBar,
                                    uiFont = uiFont,
                                    onClick = {
                                        onVoicePaceChanged(pace)
                                        activePicker = null
                                    }
                                )
                            }
                        }
                        VoicePickerTarget.VOICE_LANGUAGE,
                        VoicePickerTarget.DICTATION_LANGUAGE -> {
                            val isVoice = target == VoicePickerTarget.VOICE_LANGUAGE
                            val isAutoPicked = if (isVoice) preferences.voiceLanguageAuto else preferences.dictationLanguageAuto
                            val activeLang = if (isVoice) preferences.voiceLanguage else preferences.dictationLanguage

                            VoicePickerOptionRow(
                                label = if (isArabic) "تلقائي" else "Auto",
                                selected = isAutoPicked,
                                accentColor = accentBar,
                                uiFont = uiFont,
                                onClick = {
                                    if (isVoice) onVoiceLanguageAutoChanged(true) else onDictationLanguageAutoChanged(true)
                                    activePicker = null
                                }
                            )
                            AppLanguage.entries.forEach { lang ->
                                VoicePickerOptionRow(
                                    label = lang.nativeLabel,
                                    selected = !isAutoPicked && activeLang == lang,
                                    accentColor = accentBar,
                                    uiFont = if (lang == AppLanguage.ARABIC) DuneTheme.fonts.arabic else DuneTheme.fonts.latin,
                                    onClick = {
                                        if (isVoice) onVoiceLanguageChanged(lang) else onDictationLanguageChanged(lang)
                                        activePicker = null
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activePicker = null }) {
                    Text(
                        text = if (isArabic) "إغلاق" else "Close",
                        fontFamily = uiFont,
                        color = colors.headingInk
                    )
                }
            }
        )
    }
}

private enum class VoicePickerTarget {
    VOICE_LANGUAGE,
    PACE,
    DICTATION_LANGUAGE
}

@Composable
private fun VoiceWaveformDisc(
    preset: VoicePreset,
    discBg: Color,
    barColor: Color,
    isAnimating: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val baseHeights = remember(preset) {
        when (preset) {
            VoicePreset.WARM -> listOf(0.28f, 0.56f, 0.88f, 0.56f, 0.28f)
            VoicePreset.CLEAR -> listOf(0.36f, 0.70f, 0.92f, 0.50f, 0.30f)
            VoicePreset.CALM -> listOf(0.24f, 0.44f, 0.68f, 0.44f, 0.24f)
            VoicePreset.DEEP -> listOf(0.34f, 0.60f, 0.82f, 0.66f, 0.38f)
        }
    }
    val phase = if (isAnimating) {
        val transition = rememberInfiniteTransition(label = "voice_disc_wave")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .size(174.dp)
            .clip(CircleShape)
            .background(discBg)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(68.dp)
        ) {
            baseHeights.forEachIndexed { idx, base ->
                val animatedFactor = if (isAnimating) {
                    val offset = sin((phase * 2f * PI + idx * 0.9f).toDouble()).toFloat()
                    (base + offset * 0.14f).coerceIn(0.18f, 1f)
                } else {
                    base
                }
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight(animatedFactor)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun VoiceStepperRow(
    valueText: String,
    labelText: String,
    uiFont: FontFamily,
    rowTag: String,
    prevTag: String,
    nextTag: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenPicker: () -> Unit
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(prevTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onOpenPicker)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = 17.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.headingInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = labelText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.muted,
                maxLines = 1,
                softWrap = false
            )
        }
        IconButton(
            onClick = onNext,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(nextTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun VoicePickerOptionRow(
    label: String,
    selected: Boolean,
    accentColor: Color,
    uiFont: FontFamily,
    onClick: () -> Unit
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = uiFont,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 16.sp
            ),
            color = if (selected) colors.headingInk else colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ============================================================================
// 2B) VOICE PRIVACY SETTINGS — Flat sub-page opened from "Privacy settings"
// ============================================================================
@Composable
internal fun VoicePrivacySubPage(
    preferences: DunePreferences,
    isGhostMode: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    onDontShareVoiceChanged: (Boolean) -> Unit,
    onAutoReadChanged: (Boolean) -> Unit,
    onAutoSendChanged: (Boolean) -> Unit,
    onToggleGhostMode: () -> Unit
) {
    val colors = DuneTheme.colors
    val dividerColor = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.52f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("voice_privacy_settings_page")
    ) {
        SettingsIconToggleRow(
            icon = Icons.Outlined.Lock,
            title = if (isArabic) "عدم مشاركة محادثاتي الصوتية" else "Don't share voice chats",
            subtitle = if (isArabic) "مستبعدة من تدريب الذكاء الاصطناعي" else "Excluded from AI training",
            checked = preferences.dontShareVoiceConversations,
            onCheckedChange = onDontShareVoiceChanged,
            uiFont = uiFont,
            tag = "settings_dont_share_voice_sub_switch"
        )
        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)
        SettingsIconToggleRow(
            icon = Icons.Outlined.VolumeUp,
            title = if (isArabic) "قراءة الردود تلقائياً" else "Auto-read replies",
            checked = preferences.autoReadVoiceReplies,
            onCheckedChange = onAutoReadChanged,
            uiFont = uiFont,
            tag = "settings_auto_read_sub_switch"
        )
        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)
        SettingsIconToggleRow(
            icon = Icons.Outlined.Send,
            title = if (isArabic) "إرسال الإملاء الصوتي تلقائياً" else "Auto-send dictation",
            checked = preferences.autoSendDictation,
            onCheckedChange = onAutoSendChanged,
            uiFont = uiFont,
            tag = "settings_auto_send_switch"
        )
        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)
        SettingsIconToggleRow(
            icon = Icons.Outlined.VisibilityOff,
            title = if (isArabic) "وضع الشبح (محادثة مؤقتة)" else "Ghost mode",
            checked = isGhostMode,
            onCheckedChange = { onToggleGhostMode() },
            uiFont = uiFont,
            tag = "settings_ghost_sub_switch"
        )
    }
}

private fun voicePaceLabel(pace: VoicePace, isArabic: Boolean): String = when (pace) {
    VoicePace.SLOW -> if (isArabic) "بطيء" else "Slow"
    VoicePace.NORMAL -> if (isArabic) "عادي" else "Normal"
    VoicePace.FAST -> if (isArabic) "سريع" else "Fast"
}

private fun voicePresetLabel(preset: VoicePreset, isArabic: Boolean): String = when (preset) {
    VoicePreset.WARM -> if (isArabic) "دافئ" else "Warm"
    VoicePreset.CLEAR -> if (isArabic) "واضح" else "Clear"
    VoicePreset.CALM -> if (isArabic) "هادئ" else "Calm"
    VoicePreset.DEEP -> if (isArabic) "عميق" else "Deep"
}

// ============================================================================
// 3) FONTS — Editorial Type Foundry specimen cards ("Aa" & "أب")
// ============================================================================
@Composable
internal fun FontsSubPage(
    preferences: DunePreferences,
    isArabic: Boolean,
    uiFont: FontFamily,
    onEnglishFontChanged: (EnglishFontStyle) -> Unit,
    onArabicFontChanged: (ArabicFontStyle) -> Unit,
    onFontScaleChanged: (Float) -> Unit = {}
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)
    val activeAccent = if (colors.isDark) MomentumGreen else MomentumGreenDark

    val activeEnLabel = when (preferences.englishFont) {
        EnglishFontStyle.DEFAULT -> "Inter"
        EnglishFontStyle.EDITORIAL_SERIF -> "Lora"
        EnglishFontStyle.GEOMETRIC_SANS -> "Space Grotesk"
    }
    val activeArLabel = when (preferences.arabicFont) {
        ArabicFontStyle.IBM_PLEX_ARABIC -> "IBM Plex Arabic"
        ArabicFontStyle.DEFAULT -> "Cairo"
        ArabicFontStyle.CLASSICAL_NASKH -> "Amiri"
        ArabicFontStyle.MODERN_TAJAWAL -> "Tajawal"
        ArabicFontStyle.ALMARAI -> "Almarai"
        ArabicFontStyle.READEX_PRO -> "Readex Pro"
        ArabicFontStyle.NOTO_KUFI -> "Noto Kufi"
        ArabicFontStyle.ALEXANDRIA -> "Alexandria"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Editorial Live Bilingual Specimen Hero Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.accentSand.copy(alpha = if (colors.isDark) 0.14f else 0.2f),
                            cardBg
                        )
                    )
                )
                .border(0.8.dp, cardBorder, RoundedCornerShape(28.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "معاينة الثنائي" else "Active pairing",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted,
                    maxLines = 1,
                    softWrap = false
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.background.copy(alpha = 0.85f))
                            .border(0.6.dp, cardBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$activeEnLabel × $activeArLabel",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDirection = TextDirection.Ltr
                            ),
                            color = colors.headingInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "Clarity turns complex ideas into quiet focus.",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = fonts.latin,
                        fontWeight = FontWeight.Normal,
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = colors.headingInk,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SettingsInsetDivider(startInset = 0.dp, endInset = 0.dp)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "جمال الخط العربي يرفع وضوح القراءة",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = fonts.arabic,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            lineHeight = 28.sp,
                            letterSpacing = 0.sp,
                            textDirection = TextDirection.Rtl
                        ),
                        color = colors.headingInk,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "الخط الجيّد يجعل القراءة والبحث متعة هادئة ومريحة بأوزان Google Fonts الأصلية.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fonts.arabic,
                            fontWeight = FontWeight.Normal,
                            fontSize = 15.5.sp,
                            lineHeight = 27.sp,
                            letterSpacing = 0.sp,
                            textDirection = TextDirection.Rtl
                        ),
                        color = colors.bodyInk,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Text size control (applies app-wide)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            var scale by remember(preferences.fontScale) { mutableStateOf(preferences.fontScale) }
            SettingsGroupLabel(
                text = (if (isArabic) "حجم الخط" else "Text size") + "  ·  ${(scale * 100).roundToInt()}%",
                uiFont = uiFont
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("A", fontFamily = uiFont, fontSize = 13.sp, color = colors.bodyInk)
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    onValueChangeFinished = { onFontScaleChanged(scale) },
                    valueRange = 0.85f..1.3f,
                    steps = 8,
                    colors = SliderDefaults.colors(thumbColor = activeAccent, activeTrackColor = activeAccent),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp).testTag("font_scale_slider")
                )
                Text("A", fontFamily = uiFont, fontSize = 22.sp, color = colors.bodyInk)
            }
        }

        // English Specimen Cards ("Aa")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الخط الإنجليزي" else "English typeface",
                uiFont = uiFont
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(
                    Triple(EnglishFontStyle.DEFAULT, "Inter" to (if (isArabic) "واضح" else "Clean"), InterFontFamily),
                    Triple(EnglishFontStyle.EDITORIAL_SERIF, "Lora" to (if (isArabic) "أدبي" else "Serif"), LoraFontFamily),
                    Triple(EnglishFontStyle.GEOMETRIC_SANS, "Space" to (if (isArabic) "هندسي" else "Modern"), SpaceGroteskFontFamily)
                ).forEach { (style, labels, family) ->
                    FontSpecimenCard(
                        glyph = "Aa",
                        name = labels.first,
                        caption = labels.second,
                        glyphFont = family,
                        nameFont = family,
                        captionFont = uiFont,
                        isArabicGlyph = false,
                        selected = preferences.englishFont == style,
                        activeAccent = activeAccent,
                        tag = "en_font_${style.name.lowercase()}",
                        onClick = { onEnglishFontChanged(style) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Arabic Specimen Cards ("أب") — 8 real full-glyph Google Fonts families
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الخط العربي (Google Fonts)" else "Arabic typeface (Google Fonts)",
                subtitle = if (isArabic) "8 خطوط عربية أصلية مدمجة بالكامل بأوزان حقيقية" else "8 bundled full-glyph Arabic Google Fonts",
                uiFont = uiFont
            )
            val arabicFonts = listOf(
                Triple(ArabicFontStyle.IBM_PLEX_ARABIC, "آي بي إم بلكس" to (if (isArabic) "تحريري · IBM Plex" else "IBM Plex Arabic"), IbmPlexSansArabicFontFamily),
                Triple(ArabicFontStyle.DEFAULT, "كايرو" to (if (isArabic) "عصري · Cairo" else "Cairo"), CairoFontFamily),
                Triple(ArabicFontStyle.ALMARAI, "المرعى" to (if (isArabic) "واضح · Almarai" else "Almarai"), AlmaraiFontFamily),
                Triple(ArabicFontStyle.READEX_PRO, "ريدكس برو" to (if (isArabic) "واجهات · Readex Pro" else "Readex Pro"), ReadexProFontFamily),
                Triple(ArabicFontStyle.MODERN_TAJAWAL, "تجوّل" to (if (isArabic) "ناعم · Tajawal" else "Tajawal"), TajawalFontFamily),
                Triple(ArabicFontStyle.ALEXANDRIA, "الإسكندرية" to (if (isArabic) "هندسي · Alexandria" else "Alexandria"), AlexandriaFontFamily),
                Triple(ArabicFontStyle.NOTO_KUFI, "نوتو كوفي" to (if (isArabic) "كوفي · Noto Kufi" else "Noto Kufi"), NotoKufiArabicFontFamily),
                Triple(ArabicFontStyle.CLASSICAL_NASKH, "أميري" to (if (isArabic) "نسخ كلاسيكي · Amiri" else "Amiri"), AmiriFontFamily)
            )
            arabicFonts.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { (style, labels, family) ->
                        FontSpecimenCard(
                            glyph = "أبجد",
                            name = labels.first,
                            caption = labels.second,
                            glyphFont = family,
                            nameFont = family,
                            captionFont = uiFont,
                            isArabicGlyph = true,
                            selected = preferences.arabicFont == style,
                            activeAccent = activeAccent,
                            tag = "ar_font_${style.name.lowercase()}",
                            onClick = { onArabicFontChanged(style) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun FontSpecimenCard(
    glyph: String,
    name: String,
    caption: String,
    glyphFont: FontFamily,
    nameFont: FontFamily,
    captionFont: FontFamily,
    isArabicGlyph: Boolean,
    selected: Boolean,
    activeAccent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val borderColor by animateColorAsState(
        targetValue = if (selected) soft.primaryBg else soft.hairline,
        animationSpec = tween(200),
        label = "font_card_border"
    )
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = if (selected && !soft.isDark) 10.dp else soft.cardShadow,
                borderColor = borderColor,
                borderWidth = if (selected) 1.8.dp else 0.6.dp
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 14.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) soft.primaryBg else soft.subtleFill),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = glyph,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = glyphFont,
                    fontSize = if (isArabicGlyph) 28.sp else 30.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    textDirection = if (isArabicGlyph) TextDirection.Rtl else TextDirection.Ltr
                ),
                color = if (selected) soft.primaryInk else soft.inkPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = nameFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkPrimary,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = captionFont,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkMuted,
                maxLines = 1,
                softWrap = false
            )
        }
        SelectionCheckCircle(selected = selected, activeColor = soft.primaryBg, sizeDp = 20)
    }
}

@Composable
internal fun SelectionCheckCircle(
    selected: Boolean,
    activeColor: Color,
    sizeDp: Int = 22
) {
    val soft = rememberSoftPremiumTokens()
    val bg by animateColorAsState(
        targetValue = if (selected) soft.primaryBg else Color.Transparent,
        animationSpec = tween(180),
        label = "check_bg"
    )
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (selected) 0.dp else 1.2.dp,
                color = if (selected) Color.Transparent else soft.inkMuted.copy(alpha = 0.42f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = soft.primaryInk,
                modifier = Modifier.size((sizeDp - 9).dp)
            )
        }
    }
}
