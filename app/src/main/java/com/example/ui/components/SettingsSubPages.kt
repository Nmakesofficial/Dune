package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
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
import com.example.model.SystemVoiceOption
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
// 2) VOICE & AUDIO — Minimal soft-premium side-scroll tones (auto-play on change),
//    grouped speech languages card, and single TTS voices entry opening sub-page
// ============================================================================
@Composable
internal fun VoiceSubPage(
    preferences: DunePreferences,
    isGhostMode: Boolean,
    availableSystemVoices: List<SystemVoiceOption>,
    isArabic: Boolean,
    uiFont: FontFamily,
    onVoicePresetChanged: (VoicePreset) -> Unit,
    onVoiceLanguageChanged: (AppLanguage) -> Unit,
    onOpenTtsVoicesPage: () -> Unit,
    onDontShareVoiceChanged: (Boolean) -> Unit,
    onAutoReadChanged: (Boolean) -> Unit,
    onAutoSendChanged: (Boolean) -> Unit,
    onToggleGhostMode: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val currentVoiceLabel = remember(preferences.selectedSystemVoiceName, availableSystemVoices, isArabic) {
        if (preferences.selectedSystemVoiceName.isBlank()) {
            if (isArabic) "تلقائي" else "Auto"
        } else {
            availableSystemVoices.firstOrNull { it.name == preferences.selectedSystemVoiceName }?.label
                ?: preferences.selectedSystemVoiceName
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Horizontal side-scroll Voice Tone Preset Cards (auto-plays preview immediately on tap)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "نبرة الصوت" else "Voice personality",
                subtitle = if (isArabic) "اسحب جانبياً واضغط للاستماع تلقائياً" else "Swipe & tap any voice to preview automatically",
                uiFont = uiFont
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoicePreset.entries.forEach { preset ->
                    val picked = preferences.voicePreset == preset
                    val desc = when (preset) {
                        VoicePreset.WARM -> if (isArabic) "طبيعي وودود" else "Natural & friendly"
                        VoicePreset.CLEAR -> if (isArabic) "واضح وسريع" else "Crisp & brisk"
                        VoicePreset.CALM -> if (isArabic) "بطيء وهادئ" else "Slow & soothing"
                        VoicePreset.DEEP -> if (isArabic) "عميق ومتزن" else "Rich & steady"
                    }
                    val cardBg = if (picked) soft.primaryBg else soft.cardSurface
                    val titleInk = if (picked) soft.primaryInk else soft.inkPrimary
                    val subInk = if (picked) soft.primaryInk.copy(alpha = 0.72f) else soft.inkMuted
                    val iconWellBg = if (picked) soft.primaryInk.copy(alpha = 0.14f) else soft.iconWell

                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .width(138.dp)
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 22.dp,
                                backgroundColor = cardBg,
                                elevation = if (picked && !soft.isDark) 8.dp else soft.smallShadow,
                                borderColor = if (picked) soft.primaryBg else soft.hairline,
                                borderWidth = if (picked) 1.dp else 0.6.dp
                            )
                            .clickable(role = Role.RadioButton) { onVoicePresetChanged(preset) }
                            .padding(14.dp)
                            .testTag("voice_preset_${preset.name.lowercase()}"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(iconWellBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (picked) Icons.Outlined.VolumeUp else Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = titleInk,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            if (picked) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(soft.primaryInk),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = soft.primaryBg,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, soft.hairline, CircleShape)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = voicePresetLabel(preset, isArabic),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = titleInk,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = subInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Single clickable card opening the dedicated Device TTS Voices page
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "أصوات الجهاز المثبتة (TTS)" else "Installed device voices",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenTtsVoicesPage)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_open_tts_voices_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp) {
                        Icon(
                            imageVector = Icons.Outlined.RecordVoiceOver,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isArabic) "جميع أصوات TTS" else "All TTS voices",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (availableSystemVoices.isEmpty()) {
                                if (isArabic) "$currentVoiceLabel · الافتراضي للنظام" else "$currentVoiceLabel · System default"
                            } else {
                                if (isArabic) "$currentVoiceLabel · ${availableSystemVoices.size} صوت متاح" else "$currentVoiceLabel · ${availableSystemVoices.size} available"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = uiFont,
                                fontSize = 12.sp,
                                letterSpacing = 0.sp
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = soft.inkMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Grouped vertical card listing all 9 Speech Languages by name
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "لغة الاستماع والنطق" else "Speech language",
                subtitle = if (isArabic) "اختر لغة المحادثة الصوتية والإملاء" else "Select language for voice & dictation",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                AppLanguage.entries.forEachIndexed { idx, lang ->
                    val picked = preferences.voiceLanguage == lang
                    val secondaryName = speechLanguageSubtitle(lang, isArabic)
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onVoiceLanguageChanged(lang) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("voice_lang_${lang.code}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (picked) soft.primaryBg else soft.iconWell),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lang.code.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = if (picked) soft.primaryInk else soft.inkPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = if (lang == AppLanguage.ARABIC) fonts.arabic else fonts.latin,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 14.5.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = secondaryName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SelectionCheckCircle(selected = picked, activeColor = soft.primaryBg)
                    }
                    if (idx < AppLanguage.entries.lastIndex) {
                        SettingsInsetDivider()
                    }
                }
            }
        }

        // Behavior & Privacy card with icon tiles
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "السلوك والخصوصية" else "Behavior & Privacy",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsIconToggleRow(
                    icon = Icons.Outlined.Lock,
                    title = if (isArabic) "عدم مشاركة محادثاتي الصوتية" else "Don't share voice chats",
                    subtitle = if (isArabic) "مستبعدة من تدريب الذكاء الاصطناعي" else "Excluded from AI training",
                    checked = preferences.dontShareVoiceConversations,
                    onCheckedChange = onDontShareVoiceChanged,
                    uiFont = uiFont,
                    tag = "settings_dont_share_voice_sub_switch"
                )
                SettingsInsetDivider()
                SettingsIconToggleRow(
                    icon = Icons.Outlined.VolumeUp,
                    title = if (isArabic) "قراءة الردود تلقائياً" else "Auto-read replies",
                    checked = preferences.autoReadVoiceReplies,
                    onCheckedChange = onAutoReadChanged,
                    uiFont = uiFont,
                    tag = "settings_auto_read_sub_switch"
                )
                SettingsInsetDivider()
                SettingsIconToggleRow(
                    icon = Icons.Outlined.Send,
                    title = if (isArabic) "إرسال الإملاء الصوتي تلقائياً" else "Auto-send dictation",
                    checked = preferences.autoSendDictation,
                    onCheckedChange = onAutoSendChanged,
                    uiFont = uiFont,
                    tag = "settings_auto_send_switch"
                )
                SettingsInsetDivider()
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

        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ============================================================================
// 2B) DEVICE TTS VOICES — Full page listing all installed system TTS voices
// ============================================================================
@Composable
internal fun DeviceTtsVoicesSubPage(
    selectedVoiceName: String,
    availableSystemVoices: List<SystemVoiceOption>,
    isArabic: Boolean,
    uiFont: FontFamily,
    onSelectVoice: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .testTag("device_tts_voices_page"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الاختيار التلقائي" else "Default",
                subtitle = if (isArabic) "يشتغل الصوت تلقائياً عند اختياره" else "Tap any voice to select and preview automatically",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                val isAuto = selectedVoiceName.isBlank()
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .clickable(role = Role.RadioButton) { onSelectVoice("") }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("tts_voice_auto"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SoftPremiumIconWell(size = 36.dp, cornerRadius = 11.dp, highlighted = isAuto) {
                        Icon(
                            imageVector = Icons.Outlined.RecordVoiceOver,
                            contentDescription = null,
                            tint = if (isAuto) soft.primaryInk else soft.inkPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isArabic) "تلقائي (صوت النظام الأنسب)" else "Auto (best system voice)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isArabic) "يطابق لغة المحادثة تلقائياً" else "Matches active speech language",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SelectionCheckCircle(selected = isAuto, activeColor = soft.primaryBg)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "أصوات الجهاز المثبتة (${availableSystemVoices.size})" else "Installed voices (${availableSystemVoices.size})",
                uiFont = uiFont
            )
            if (availableSystemVoices.isEmpty()) {
                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isArabic) "لا توجد أصوات إضافية مكتشفة" else "No additional voices detected",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "يستخدم التطبيق حالياً محرك النطق الافتراضي لجهازك. يمكنك تثبيت أصوات إضافية من إعدادات تحويل النص إلى كلام في أندرويد."
                        } else {
                            "Dune is using your device's default speech engine. You can download more voices inside Android's Text-to-Speech settings."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkMuted
                    )
                }
            } else {
                SettingsGroupedCard {
                    availableSystemVoices.forEachIndexed { idx, voice ->
                        val picked = selectedVoiceName == voice.name
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) { onSelectVoice(voice.name) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("tts_voice_item_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SoftPremiumIconWell(size = 36.dp, cornerRadius = 11.dp, highlighted = picked) {
                                Icon(
                                    imageVector = if (picked) Icons.Outlined.VolumeUp else Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = if (picked) soft.primaryInk else soft.inkPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = voice.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = fonts.latin,
                                        fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 14.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    color = soft.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "${voice.localeTag} · ${voice.name}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.mono,
                                            fontSize = 11.sp,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        color = soft.inkMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            SelectionCheckCircle(selected = picked, activeColor = soft.primaryBg)
                        }
                        if (idx < availableSystemVoices.lastIndex) {
                            SettingsInsetDivider()
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
    }
}

private fun speechLanguageSubtitle(lang: AppLanguage, isArabic: Boolean): String = when (lang) {
    AppLanguage.ENGLISH -> if (isArabic) "الإنجليزية · en-US" else "English · en-US"
    AppLanguage.ARABIC -> if (isArabic) "العربية · ar-SA" else "Arabic · ar-SA"
    AppLanguage.JAPANESE -> if (isArabic) "اليابانية · ja-JP" else "Japanese · ja-JP"
    AppLanguage.FRENCH -> if (isArabic) "الفرنسية · fr-FR" else "French · fr-FR"
    AppLanguage.SPANISH -> if (isArabic) "الإسبانية · es-ES" else "Spanish · es-ES"
    AppLanguage.GERMAN -> if (isArabic) "الألمانية · de-DE" else "German · de-DE"
    AppLanguage.TURKISH -> if (isArabic) "التركية · tr-TR" else "Turkish · tr-TR"
    AppLanguage.KOREAN -> if (isArabic) "الكورية · ko-KR" else "Korean · ko-KR"
    AppLanguage.CHINESE -> if (isArabic) "الصينية · zh-CN" else "Chinese · zh-CN"
}

private fun voicePresetLabel(preset: VoicePreset, isArabic: Boolean): String = when (preset) {
    VoicePreset.WARM -> if (isArabic) "دافئ" else "Warm"
    VoicePreset.CLEAR -> if (isArabic) "واضح" else "Clear"
    VoicePreset.CALM -> if (isArabic) "هادئ" else "Calm"
    VoicePreset.DEEP -> if (isArabic) "عميق" else "Deep"
}

@Composable
private fun VoiceChipPill(
    label: String,
    selected: Boolean,
    uiFont: FontFamily,
    onClick: () -> Unit
) {
    val colors = DuneTheme.colors
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(if (selected) colors.sendEnabledBg else cardBg)
            .border(0.7.dp, if (selected) colors.sendEnabledBg else cardBorder, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.RecordVoiceOver,
            contentDescription = null,
            tint = if (selected) colors.sendEnabledInk else colors.muted,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = uiFont,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.sp
            ),
            color = if (selected) colors.sendEnabledInk else colors.bodyInk,
            maxLines = 1,
            softWrap = false
        )
    }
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
