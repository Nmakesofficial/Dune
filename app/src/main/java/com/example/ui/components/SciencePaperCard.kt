package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.SciencePaperData
import com.example.model.SpecimenPin
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.containsArabicScript

private data class SciencePalette(
    val sheetBg: Color,
    val figureBg: Color,
    val primaryInk: Color,
    val secondaryHeadline: Color,
    val bodyInk: Color,
    val labelAccent: Color,
    val metaInk: Color,
    val divider: Color,
    val pinBg: Color,
    val pinInk: Color,
    val pinActiveBg: Color,
    val pinActiveInk: Color
)

@Composable
private fun rememberSciencePalette(): SciencePalette {
    val soft = rememberSoftPremiumTokens()
    return remember(soft) {
        if (soft.isDark) {
            SciencePalette(
                sheetBg = soft.cardSurface,
                figureBg = soft.subtleFill,
                primaryInk = soft.inkPrimary,
                secondaryHeadline = soft.inkMuted,
                bodyInk = soft.inkSecondary,
                labelAccent = soft.inkPrimary,
                metaInk = soft.inkMuted,
                divider = soft.divider,
                pinBg = Color(0xCC222226),
                pinInk = Color(0xFFF5F5F7),
                pinActiveBg = soft.primaryBg,
                pinActiveInk = soft.primaryInk
            )
        } else {
            SciencePalette(
                sheetBg = soft.cardSurface,
                figureBg = soft.subtleFill,
                primaryInk = soft.inkPrimary,
                secondaryHeadline = soft.inkMuted,
                bodyInk = soft.inkSecondary,
                labelAccent = soft.inkPrimary,
                metaInk = soft.inkMuted,
                divider = soft.divider,
                pinBg = Color(0xEBFFFFFF),
                pinInk = Color(0xFF0E0E10),
                pinActiveBg = soft.primaryBg,
                pinActiveInk = soft.primaryInk
            )
        }
    }
}

/**
 * Editorial Scientific Paper / Specimen card embedded directly inside the chat stream,
 * styled in the Minimal Soft Premium monochromatic aesthetic with real Wikipedia photography
 * and interactive numbered callout pins (`01`–`04`).
 */
@Composable
fun SciencePaperInlineCard(
    paper: SciencePaperData,
    onExpandClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val palette = rememberSciencePalette()
    val font = if (paper.isArabic || containsArabicScript(paper.headlinePrimary)) {
        CairoFontFamily
    } else {
        InterFontFamily
    }
    var activePinIndex by rememberSaveable(paper.specimenCode, paper.headlinePrimary) {
        mutableIntStateOf(0)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 26.dp,
                backgroundColor = palette.sheetBg,
                elevation = soft.cardShadow
            )
            .padding(horizontal = 22.dp, vertical = 20.dp)
            .testTag("science_paper_card")
    ) {
        // Top monospace index bar: (01) <----> [SPECIMEN NO. 01] (expand)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftPremiumPill(
                text = paper.indexLabel,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                horizontalPadding = 10.dp,
                verticalPadding = 4.dp,
                textDirection = TextDirection.Ltr
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = paper.specimenCode,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.6.sp
                    ),
                    color = palette.metaInk
                )
                val expandCd = stringResource(R.string.cd_expand_paper)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(soft.iconWell)
                        .clickable(role = Role.Button, onClick = onExpandClick)
                        .semantics { contentDescription = expandCd }
                        .testTag("science_expand_button"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinExpandIcon(tint = palette.primaryInk, modifier = Modifier.size(14.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Two-tone editorial headline ("Made to be / looked at closely.")
        Text(
            text = paper.headlinePrimary,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 27.sp,
                lineHeight = 32.sp,
                letterSpacing = if (paper.isArabic) 0.sp else (-0.6).sp,
                textDirection = TextDirection.Content
            ),
            color = palette.primaryInk
        )
        Text(
            text = paper.headlineSecondary,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 25.sp,
                lineHeight = 30.sp,
                letterSpacing = if (paper.isArabic) 0.sp else (-0.5).sp,
                textDirection = TextDirection.Content
            ),
            color = palette.secondaryHeadline
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = paper.abstractText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = font,
                fontSize = 14.5.sp,
                lineHeight = if (paper.isArabic) 24.sp else 21.5.sp,
                textDirection = TextDirection.Content
            ),
            color = palette.bodyInk,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Hero specimen figure with interactive numbered pins (01..04)
        SpecimenAnnotatedFigure(
            paper = paper,
            palette = palette,
            activePinIndex = activePinIndex,
            onPinSelected = { activePinIndex = it },
            aspectRatio = 1.48f
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.science_tap_pin_hint),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = font,
                fontSize = 11.sp
            ),
            color = palette.metaInk.copy(alpha = 0.8f)
        )

        // Active pin preview section + quick preview of next section header
        if (paper.pins.isNotEmpty()) {
            val activePin = paper.pins.getOrElse(activePinIndex) { paper.pins.first() }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider, thickness = 1.dp)
            SpecimenSectionItem(
                pin = activePin,
                palette = palette,
                font = font,
                isActive = true,
                onClick = { onExpandClick() }
            )
            val nextPin = paper.pins.getOrNull((activePinIndex + 1) % paper.pins.size)
            if (nextPin != null && nextPin.index != activePin.index) {
                HorizontalDivider(color = palette.divider, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .clickable { activePinIndex = nextPin.index }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = nextPin.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (paper.isArabic) CairoFontFamily else FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            letterSpacing = if (paper.isArabic) 0.sp else 0.7.sp
                        ),
                        color = palette.labelAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.science_expand),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = font,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        ),
                        color = palette.primaryInk,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onExpandClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    if (paper.isLiveSearch) R.string.science_live_badge
                    else R.string.science_offline_badge
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = font,
                    fontSize = 10.5.sp
                ),
                color = palette.metaInk,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val shareCd = stringResource(R.string.cd_share_paper)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onShareClick)
                    .semantics { contentDescription = shareCd },
                contentAlignment = Alignment.Center
            ) {
                ThinShareIcon(tint = palette.metaInk, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/**
 * Full-screen scientific specimen sheet for deep exploration of all numbered sections,
 * real source link opening, copy, share, and audio reading.
 */
@Composable
fun SciencePaperFullScreenReader(
    paper: SciencePaperData,
    isSpeaking: Boolean,
    onBack: () -> Unit,
    onToggleSpeak: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val palette = rememberSciencePalette()
    val uriHandler = LocalUriHandler.current
    val font = if (paper.isArabic || containsArabicScript(paper.headlinePrimary)) {
        CairoFontFamily
    } else {
        InterFontFamily
    }
    var activePinIndex by rememberSaveable(paper.specimenCode) { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.sheetBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 10.dp)
                .testTag("science_fullscreen_reader")
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBack)
                        .testTag("science_back_button"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = palette.primaryInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(palette.figureBg)
                            .clickable(role = Role.Button, onClick = onToggleSpeak),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSpeaking) {
                            ThinStopCircleIcon(tint = palette.labelAccent, modifier = Modifier.size(18.dp))
                        } else {
                            ThinSpeakIcon(tint = palette.primaryInk, modifier = Modifier.size(18.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(palette.figureBg)
                            .clickable(role = Role.Button, onClick = onShare),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinShareIcon(tint = palette.primaryInk, modifier = Modifier.size(17.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = paper.indexLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    color = palette.metaInk
                )
                Text(
                    text = paper.specimenCode,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = palette.metaInk
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = paper.headlinePrimary,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = font,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 33.sp,
                    lineHeight = 38.sp,
                    letterSpacing = if (paper.isArabic) 0.sp else (-0.8).sp,
                    textDirection = TextDirection.Content
                ),
                color = palette.primaryInk
            )
            Text(
                text = paper.headlineSecondary,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = font,
                    fontWeight = FontWeight.Medium,
                    fontSize = 31.sp,
                    lineHeight = 36.sp,
                    letterSpacing = if (paper.isArabic) 0.sp else (-0.7).sp,
                    textDirection = TextDirection.Content
                ),
                color = palette.secondaryHeadline
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = paper.abstractText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = font,
                    fontSize = 15.8.sp,
                    lineHeight = if (paper.isArabic) 27.sp else 24.sp,
                    textDirection = TextDirection.Content
                ),
                color = palette.bodyInk
            )

            Spacer(modifier = Modifier.height(22.dp))

            SpecimenAnnotatedFigure(
                paper = paper,
                palette = palette,
                activePinIndex = activePinIndex,
                onPinSelected = { activePinIndex = it },
                aspectRatio = 1.42f
            )

            if (paper.imageCaption.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (paper.imageUrl != null) {
                        paper.imageCaption
                    } else {
                        stringResource(R.string.science_diagram_caption)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = font,
                        fontSize = 11.5.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = palette.metaInk
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            paper.pins.forEach { pin ->
                HorizontalDivider(color = palette.divider, thickness = 1.dp)
                SpecimenSectionItem(
                    pin = pin,
                    palette = palette,
                    font = font,
                    isActive = pin.index == activePinIndex,
                    onClick = { activePinIndex = pin.index }
                )
            }

            if (paper.references.isNotEmpty() || paper.sourceUrl != null) {
                HorizontalDivider(color = palette.divider, thickness = 1.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.science_references_title),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (paper.isArabic) CairoFontFamily else FontFamily.Monospace,
                        letterSpacing = if (paper.isArabic) 0.sp else 1.sp,
                        fontSize = 11.sp
                    ),
                    color = palette.labelAccent
                )
                Spacer(modifier = Modifier.height(8.dp))
                paper.references.forEach { ref ->
                    Text(
                        text = "• $ref",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = font,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = palette.metaInk,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                if (paper.sourceUrl != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(palette.pinBg)
                            .clickable(role = Role.Button) {
                                runCatching { uriHandler.openUri(paper.sourceUrl) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.science_open_source),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = font,
                                fontWeight = FontWeight.Medium
                            ),
                            color = palette.pinInk
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SpecimenAnnotatedFigure(
    paper: SciencePaperData,
    palette: SciencePalette,
    activePinIndex: Int,
    onPinSelected: (Int) -> Unit,
    aspectRatio: Float
) {
    var imageLoadFailed by remember(paper.imageUrl) { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.figureBg)
    ) {
        if (paper.imageUrl != null && !imageLoadFailed) {
            AsyncImage(
                model = paper.imageUrl,
                contentDescription = paper.sourceTitle.ifBlank { paper.headlinePrimary },
                contentScale = ContentScale.Crop,
                onError = { imageLoadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
            // Delicate contrast vignette so callout pins always stay crisp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.08f))
            )
        } else {
            // Precision scientific entomology vector schematic (Longhorn beetle) for offline mode
            BeetleSpecimenSchematic(
                strokeColor = palette.primaryInk.copy(alpha = 0.82f),
                gridColor = palette.divider.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxSize()
            )
        }

        val pinSize = 28.dp
        val maxX = (maxWidth - pinSize - 8.dp).coerceAtLeast(0.dp)
        val maxY = (maxHeight - pinSize - 8.dp).coerceAtLeast(0.dp)

        paper.pins.forEach { pin ->
            val isSelected = pin.index == activePinIndex
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.2f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "pin_scale_${pin.code}"
            )
            val bg by animateColorAsState(
                targetValue = if (isSelected) palette.pinActiveBg else palette.pinBg,
                animationSpec = tween(180),
                label = "pin_bg_${pin.code}"
            )
            val ink by animateColorAsState(
                targetValue = if (isSelected) palette.pinActiveInk else palette.pinInk,
                animationSpec = tween(180),
                label = "pin_ink_${pin.code}"
            )

            val xOffset = 4.dp + maxX * pin.xFraction.coerceIn(0.08f, 0.92f)
            val yOffset = 4.dp + maxY * pin.yFraction.coerceIn(0.10f, 0.88f)

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .offset(x = xOffset - 8.dp, y = yOffset - 8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onPinSelected(pin.index) }
                    .semantics { contentDescription = pin.label }
                    .testTag("specimen_pin_${pin.code}"),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, bg.copy(alpha = 0.55f), CircleShape)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(pinSize)
                        .scale(scale)
                        .clip(CircleShape)
                        .background(bg)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pin.code,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp
                        ),
                        color = ink
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecimenSectionItem(
    pin: SpecimenPin,
    palette: SciencePalette,
    font: FontFamily,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (isActive) palette.figureBg.copy(alpha = 0.52f) else Color.Transparent,
        animationSpec = tween(200),
        label = "section_bg"
    )
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (isActive) 10.dp else 2.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = pin.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = if (containsArabicScript(pin.label)) CairoFontFamily else FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = if (containsArabicScript(pin.label)) 0.sp else 0.8.sp,
                textDirection = TextDirection.Content
            ),
            color = palette.labelAccent
        )
        Text(
            text = pin.heading,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.5.sp,
                lineHeight = 22.sp,
                textDirection = TextDirection.Content
            ),
            color = palette.primaryInk
        )
        Text(
            text = pin.detail,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = font,
                fontSize = 14.sp,
                lineHeight = if (containsArabicScript(pin.detail)) 23.sp else 20.5.sp,
                textDirection = TextDirection.Content
            ),
            color = palette.bodyInk
        )
    }
}

/**
 * Refined monochrome entomology vector drawing (Cerambycidae longhorn beetle) used seamlessly
 * whenever the device is offline or a searched article has no thumbnail image.
 */
@Composable
private fun BeetleSpecimenSchematic(
    strokeColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val step = w / 10f
        for (i in 1 until 10) {
            drawLine(gridColor.copy(alpha = 0.35f), Offset(i * step, 0f), Offset(i * step, h), 0.7f)
        }
        val vStep = h / 6f
        for (j in 1 until 6) {
            drawLine(gridColor.copy(alpha = 0.35f), Offset(0f, j * vStep), Offset(w, j * vStep), 0.7f)
        }

        val thin = Stroke(width = (w * 0.0045f).coerceAtLeast(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val medium = Stroke(width = (w * 0.007f).coerceAtLeast(2.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Subtle sweeping segmented antennae echoing Cerambycidae silhouette
        val leftAntenna = Path().apply {
            moveTo(w * 0.45f, h * 0.56f)
            cubicTo(w * 0.33f, h * 0.24f, w * 0.14f, h * 0.08f, w * 0.09f, h * 0.30f)
        }
        val rightAntenna = Path().apply {
            moveTo(w * 0.52f, h * 0.55f)
            cubicTo(w * 0.65f, h * 0.20f, w * 0.87f, h * 0.12f, w * 0.91f, h * 0.40f)
        }
        drawPath(leftAntenna, strokeColor, style = thin)
        drawPath(rightAntenna, strokeColor, style = thin)

        // Elytra / body oval
        drawOval(
            color = strokeColor.copy(alpha = 0.10f),
            topLeft = Offset(w * 0.48f, h * 0.44f),
            size = Size(w * 0.24f, h * 0.23f)
        )
        drawOval(
            color = strokeColor,
            topLeft = Offset(w * 0.48f, h * 0.44f),
            size = Size(w * 0.24f, h * 0.23f),
            style = medium
        )
        // Thorax & dorsal hatching lines
        drawOval(
            color = strokeColor.copy(alpha = 0.16f),
            topLeft = Offset(w * 0.42f, h * 0.50f),
            size = Size(w * 0.12f, h * 0.16f)
        )
        drawOval(
            color = strokeColor,
            topLeft = Offset(w * 0.42f, h * 0.50f),
            size = Size(w * 0.12f, h * 0.16f),
            style = medium
        )
        // Head capsule
        drawCircle(
            color = strokeColor.copy(alpha = 0.20f),
            radius = w * 0.036f,
            center = Offset(w * 0.46f, h * 0.63f)
        )
        drawCircle(
            color = strokeColor,
            radius = w * 0.036f,
            center = Offset(w * 0.46f, h * 0.63f),
            style = medium
        )
        // Elytra seam & delicate ribs
        drawLine(strokeColor.copy(alpha = 0.6f), Offset(w * 0.53f, h * 0.55f), Offset(w * 0.71f, h * 0.52f), thin.width)
        drawLine(strokeColor.copy(alpha = 0.35f), Offset(w * 0.54f, h * 0.49f), Offset(w * 0.69f, h * 0.47f), thin.width)
        drawLine(strokeColor.copy(alpha = 0.35f), Offset(w * 0.54f, h * 0.61f), Offset(w * 0.69f, h * 0.59f), thin.width)

        // Articulated legs
        val legs = listOf(
            listOf(Offset(w * 0.43f, h * 0.62f), Offset(w * 0.35f, h * 0.60f), Offset(w * 0.32f, h * 0.79f)),
            listOf(Offset(w * 0.53f, h * 0.65f), Offset(w * 0.56f, h * 0.74f), Offset(w * 0.55f, h * 0.85f)),
            listOf(Offset(w * 0.65f, h * 0.63f), Offset(w * 0.73f, h * 0.66f), Offset(w * 0.76f, h * 0.80f)),
            listOf(Offset(w * 0.50f, h * 0.64f), Offset(w * 0.45f, h * 0.76f), Offset(w * 0.42f, h * 0.82f))
        )
        legs.forEach { pts ->
            val p = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
            }
            drawPath(p, strokeColor, style = medium)
        }
    }
}
