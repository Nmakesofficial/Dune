package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GeneratedImagePreview
import com.example.ui.theme.DuneTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tracks generated image IDs whose initial matrix reveal has already completed in this session
 * so scrolling through conversation history shows the crisp finished artwork without re-locking.
 */
private object RevealedImageRegistry {
    val completedIds = mutableSetOf<String>()
}

private data class MatrixPhaseCopy(
    val headlineEn: String,
    val subtitleEn: String,
    val headlineAr: String,
    val subtitleAr: String
)

private val MATRIX_PHASES = listOf(
    MatrixPhaseCopy(
        headlineEn = "Dreaming",
        subtitleEn = "Gathering visual mood & light",
        headlineAr = "أحلم بالفكرة",
        subtitleAr = "أجمع الإحساس البصري والإضاءة"
    ),
    MatrixPhaseCopy(
        headlineEn = "Imagining",
        subtitleEn = "Shaping silhouette & balance",
        headlineAr = "أتخيّل التكوين",
        subtitleAr = "أشكّل التوازن والخطوط الأساسية"
    ),
    MatrixPhaseCopy(
        headlineEn = "Sketching",
        subtitleEn = "Tracing bold ink contours",
        headlineAr = "أرسم الملامح",
        subtitleAr = "أحدّد التفاصيل والحواف بدقة"
    ),
    MatrixPhaseCopy(
        headlineEn = "Coloring",
        subtitleEn = "Blending tones & high contrast",
        headlineAr = "ألوّن وأظلّل",
        subtitleAr = "أوازن الدرجات والتباين"
    ),
    MatrixPhaseCopy(
        headlineEn = "Refining",
        subtitleEn = "Crystallizing final details",
        headlineAr = "أُتقن التفاصيل",
        subtitleAr = "أضع اللمسات النهائية للصورة"
    )
)

private const val TOTAL_REVEAL_SECONDS = 3.75f
private const val DISSOLVE_START = 0.72f

/**
 * Gallery-clean inline image reveal with a luminous procedural Matrix / latent-diffusion animation
 * (`Dreaming` -> `Imagining` -> `Sketching` -> `Coloring` -> `Refining`) that dissolves cell-by-cell
 * straight into the finished artwork.
 */
@Composable
fun MatrixGeneratedImageView(
    preview: GeneratedImagePreview,
    isArabic: Boolean,
    onOpenFullScreen: () -> Unit,
    onSavePng: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin

    var replayNonce by remember(preview.id) { mutableIntStateOf(0) }
    val alreadyDone = remember(preview.id, replayNonce) {
        replayNonce == 0 && preview.id in RevealedImageRegistry.completedIds
    }
    var isRevealed by remember(preview.id, replayNonce) { mutableStateOf(alreadyDone) }
    var progress by remember(preview.id, replayNonce) { mutableFloatStateOf(if (alreadyDone) 1f else 0f) }
    var elapsedSec by remember(preview.id, replayNonce) { mutableFloatStateOf(0f) }

    LaunchedEffect(preview.id, replayNonce) {
        if (alreadyDone) {
            progress = 1f
            isRevealed = true
            return@LaunchedEffect
        }
        isRevealed = false
        progress = 0f
        var startNanos = -1L
        while (true) {
            val done = withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                val sec = ((frameNanos - startNanos) / 1_000_000_000f).coerceAtLeast(0f)
                elapsedSec = sec
                val p = (sec / TOTAL_REVEAL_SECONDS).coerceIn(0f, 1f)
                progress = p
                p >= 1f
            }
            if (done) break
        }
        RevealedImageRegistry.completedIds += preview.id
        isRevealed = true
    }

    val phaseIndex = when {
        progress < 0.20f -> 0
        progress < 0.40f -> 1
        progress < 0.60f -> 2
        progress < 0.80f -> 3
        else -> 4
    }
    val currentPhase = MATRIX_PHASES[phaseIndex]
    val dissolveFraction = ((progress - DISSOLVE_START) / (1f - DISSOLVE_START)).coerceIn(0f, 1f)
    // Smoothstep easing for graceful image emergence
    val smoothDissolve = dissolveFraction * dissolveFraction * (3f - 2f * dissolveFraction)
    val imageAlpha = if (isRevealed) 1f else smoothDissolve
    val imageScale = if (isRevealed) 1f else (1.045f - 0.045f * smoothDissolve)
    val aspect = 4f / 3f
    val seed = remember(preview.id) { abs(preview.id.hashCode()) % 997 }
    val shape = RoundedCornerShape(24.dp)
    val subtleBorder = if (colors.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("generated_image_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 360.dp)
                .aspectRatio(aspect)
                .clip(shape)
                .background(Color(0xFF07080B))
                .border(0.6.dp, subtleBorder, shape)
                .then(
                    if (isRevealed) {
                        Modifier.minimumInteractiveComponentSize().clickable(role = Role.Image, onClick = onOpenFullScreen)
                    } else {
                        Modifier
                    }
                )
        ) {
            // Underlying final artwork — emerges smoothly as matrix cells dissolve away
            if (imageAlpha > 0.005f) {
                GeneratedImageArtworkCanvas(
                    preview = preview,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = imageAlpha
                            scaleX = imageScale
                            scaleY = imageScale
                        }
                )
            }

            // Procedural shimmering Matrix / latent-diffusion grid overlay
            if (!isRevealed) {
                MatrixDiffusionGridCanvas(
                    elapsedSec = elapsedSec,
                    progress = progress,
                    dissolve = smoothDissolve,
                    seed = seed,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("matrix_reveal_canvas")
                )

                // Soft central vignette + poetic cross-fading generation stage label
                val textAlpha = (1f - (dissolveFraction * 1.65f)).coerceIn(0f, 1f)
                if (textAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = textAlpha }
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xC906070A),
                                        Color(0x7006070A),
                                        Color.Transparent
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            MiniMatrixSpinner(elapsedSec = elapsedSec, phaseIndex = phaseIndex)

                            AnimatedContent(
                                targetState = currentPhase,
                                transitionSpec = {
                                    (fadeIn(tween(260)) + slideInVertically(tween(280)) { it / 3 }) togetherWith
                                        (fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 3 })
                                },
                                label = "matrix_phase_label"
                            ) { phase ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = if (isArabic) "${phase.headlineAr}…" else "${phase.headlineEn}…",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 19.sp,
                                            letterSpacing = if (isArabic) 0.sp else (-0.2).sp,
                                            textDirection = if (isArabic) TextDirection.Rtl else TextDirection.Ltr
                                        ),
                                        color = Color(0xFFF6F5F1),
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (isArabic) phase.subtitleAr else phase.subtitleEn,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = uiFont,
                                            fontSize = 12.sp,
                                            letterSpacing = 0.sp,
                                            textDirection = if (isArabic) TextDirection.Rtl else TextDirection.Ltr
                                        ),
                                        color = Color(0xFFA8B0BC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Bottom delicate hairline progress & percentage whisper
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .graphicsLayer { alpha = textAlpha }
                                .padding(horizontal = 22.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    Color(0xFF7AE8B4),
                                                    Color(0xFFE7CAA0),
                                                    Color(0xFFF6F5F1)
                                                )
                                            )
                                        )
                                )
                            }
                            Text(
                                text = "${(progress * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = Color(0xFFD6DAE2),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Minimal translucent floating Save button once revealed (zero loud chrome)
            androidx.compose.animation.AnimatedVisibility(
                visible = isRevealed,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Color(0xC8101012))
                        .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable(role = Role.Button, onClick = onSavePng)
                        .semantics {
                            contentDescription = if (isArabic) "حفظ الصورة PNG" else "Save PNG image"
                        }
                        .testTag("save_generated_png_button"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinDownloadIcon(
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Whisper-quiet borderless caption + subtle replay button (not a boxy card footer)
        Row(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 360.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isRevealed) {
                    preview.title
                } else {
                    if (isArabic) "جارٍ إنشاء الصورة…" else "Creating image…"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    fontSize = 12.2.sp,
                    letterSpacing = 0.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isRevealed) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            RevealedImageRegistry.completedIds.remove(preview.id)
                            replayNonce++
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("replay_matrix_reveal_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = if (isArabic) "إعادة التأثير" else "Replay matrix animation",
                        tint = colors.muted.copy(alpha = 0.78f),
                        modifier = Modifier.size(12.5.dp)
                    )
                    Text(
                        text = if (isArabic) "إعادة" else "Replay",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 11.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.muted.copy(alpha = 0.78f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMatrixSpinner(
    elapsedSec: Float,
    phaseIndex: Int
) {
    val activeTint = when (phaseIndex) {
        0 -> Color(0xFFB9C6D8)
        1 -> Color(0xFF6FE3AC)
        2 -> Color(0xFFF3EFE7)
        3 -> Color(0xFFE9C390)
        else -> Color(0xFFFFFFFF)
    }
    Canvas(modifier = Modifier.size(22.dp)) {
        val gap = size.width / 3f
        val baseRadius = gap * 0.25f
        for (r in 0..2) {
            for (c in 0..2) {
                val dist = hypot((c - 1f), (r - 1f))
                val wave = 0.5f + 0.5f * sin(elapsedSec * 5.6f - dist * 1.4f + c * 0.55f)
                val alpha = 0.18f + 0.82f * wave
                val rad = baseRadius * (0.65f + 0.48f * wave)
                drawRoundRect(
                    color = activeTint.copy(alpha = alpha),
                    topLeft = Offset(c * gap + (gap - rad * 2f) / 2f, r * gap + (gap - rad * 2f) / 2f),
                    size = Size(rad * 2f, rad * 2f),
                    cornerRadius = CornerRadius(rad * 0.55f, rad * 0.55f)
                )
            }
        }
    }
}

/**
 * Multi-layered procedural Matrix grid:
 * 1) Cascading luminous matrix rain columns (varied speeds & fade tails)
 * 2) Organic neural diffusion wave interference across rows & columns
 * 3) Phase-shifting editorial palette (`Dreaming` silver -> `Imagining` matrix sage ->
 *    `Sketching` chalk ivory -> `Coloring` sand/violet/coral/emerald bloom -> `Refining` pearl)
 * 4) Sweeping synthesis scanline
 * 5) Deterministic cell-by-cell radial + hash dissolve revealing the crisp artwork underneath
 */
@Composable
private fun MatrixDiffusionGridCanvas(
    elapsedSec: Float,
    progress: Float,
    dissolve: Float,
    seed: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cols = 22
        val rows = 28
        val cellW = size.width / cols
        val cellH = size.height / rows
        val pad = minOf(cellW, cellH) * 0.16f
        val corner = CornerRadius(minOf(cellW, cellH) * 0.22f, minOf(cellW, cellH) * 0.22f)
        val scanY = ((elapsedSec * 0.58f) % 1.35f) - 0.18f

        // Background matrix field fades cleanly away during dissolve
        val bgAlpha = (1f - dissolve * 1.12f).coerceIn(0f, 1f)
        if (bgAlpha > 0.01f) {
            drawRect(color = Color(0xFF07080B).copy(alpha = bgAlpha))
        }

        // Phase colors
        val dreamCol = Color(0xFF9FB2C9)
        val imagineCol = Color(0xFF5EE2A6)
        val sketchCol = Color(0xFFEAE5DC)
        val warmSand = Color(0xFFE8C28B)
        val softViolet = Color(0xFFA8A6FF)
        val softCoral = Color(0xFFE5957E)
        val pearl = Color(0xFFFDFCFA)

        for (c in 0 until cols) {
            val colHash = hash01(c, 13, seed)
            val speed = 0.28f + colHash * 0.52f
            val tailLen = 0.22f + hash01(c, 37, seed) * 0.34f
            val headPos = ((elapsedSec * speed + hash01(c, 71, seed) * 1.7f) % 1.45f) - 0.15f
            val nx = c / (cols - 1f)

            for (r in 0 until rows) {
                val ny = r / (rows - 1f)
                val cellRand = hash01(c, r, seed)

                // Cell-by-cell dissolve from center outward with organic noise
                val radial = hypot((nx - 0.5f) * 1.15f, (ny - 0.48f) * 1.15f)
                val threshold = (radial * 0.62f + cellRand * 0.46f).coerceIn(0.02f, 0.99f)
                val cellVisibility = if (dissolve <= 0f) {
                    1f
                } else {
                    ((threshold - dissolve * 1.08f) / 0.18f + 0.5f).coerceIn(0f, 1f)
                }
                if (cellVisibility <= 0.01f) continue

                // 1) Cascading Matrix column trail
                val distBehindHead = headPos - ny
                val rainIntensity = if (distBehindHead in 0f..tailLen) {
                    val t = 1f - (distBehindHead / tailLen)
                    t * t
                } else {
                    0f
                }
                val isRainHead = distBehindHead in 0f..0.045f

                // 2) Neural wave interference
                val ripple = 0.5f + 0.5f * sin(
                    nx * 7.2f + ny * 5.8f - elapsedSec * 2.8f + cellRand * 2.1f
                ) * cos(ny * 6.4f - elapsedSec * 1.9f + nx * 3.1f)

                // 3) Sweeping horizontal scanline glow
                val scanDist = abs(ny - scanY)
                val scanGlow = if (scanDist < 0.11f) (1f - scanDist / 0.11f) * 0.52f else 0f

                // Flickering quantized matrix tick
                val tick = ((elapsedSec * (5f + colHash * 5f)) + cellRand * 12f).toInt()
                val glyphHash = hash01(c + tick, r * 3 + tick, seed)
                val sparkle = if (glyphHash > 0.92f) 0.42f else 0f

                val energy = (0.06f + ripple * 0.24f + rainIntensity * 0.72f + scanGlow + sparkle)
                    .coerceIn(0.04f, 1f)

                // Choose evolving editorial color per generation phase
                val baseColor = when {
                    progress < 0.24f -> lerp(dreamCol, imagineCol, (progress / 0.24f) * 0.55f)
                    progress < 0.48f -> lerp(imagineCol, sketchCol, ((progress - 0.24f) / 0.24f) * 0.65f)
                    progress < 0.76f -> {
                        val colorMix = ((progress - 0.48f) / 0.28f).coerceIn(0f, 1f)
                        val waveHue = 0.5f + 0.5f * sin((nx * 3.4f - ny * 2.8f + elapsedSec * 0.9f) * PI.toFloat() * 0.5f)
                        val chromatic = when {
                            waveHue < 0.33f -> lerp(imagineCol, softViolet, waveHue / 0.33f)
                            waveHue < 0.66f -> lerp(softViolet, softCoral, (waveHue - 0.33f) / 0.33f)
                            else -> lerp(softCoral, warmSand, (waveHue - 0.66f) / 0.34f)
                        }
                        lerp(sketchCol, chromatic, colorMix * 0.85f)
                    }
                    else -> lerp(warmSand, pearl, dissolve)
                }

                val drawColor = if (isRainHead) {
                    lerp(baseColor, Color.White, 0.72f)
                } else {
                    baseColor
                }

                // Slightly occlude the emerging artwork behind undissolved dark matrix cells
                val left = c * cellW + pad
                val top = r * cellH + pad
                val w = (cellW - pad * 2f).coerceAtLeast(1f)
                val h = (cellH - pad * 2f).coerceAtLeast(1f)

                if (dissolve > 0.02f) {
                    drawRoundRect(
                        color = Color(0xFF07080B).copy(alpha = cellVisibility * 0.88f),
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW + 0.6f, cellH + 0.6f),
                        cornerRadius = CornerRadius.Zero
                    )
                }

                val alpha = (energy * 0.88f * cellVisibility).coerceIn(0f, 0.96f)
                val shrink = 0.62f + 0.38f * energy * cellVisibility
                val sw = w * shrink
                val sh = h * shrink
                val ox = left + (w - sw) / 2f
                val oy = top + (h - sh) / 2f

                // Mix crisp rounded matrix squares, micro hollow cells, and tiny plus glyphs
                val glyphKind = ((glyphHash * 100).toInt()) % 11
                when {
                    glyphKind == 0 && energy > 0.36f -> {
                        // Delicate matrix '+' glyph
                        val cx = ox + sw / 2f
                        val cy = oy + sh / 2f
                        val arm = minOf(sw, sh) * 0.42f
                        val strokeW = maxOf(1f, minOf(cellW, cellH) * 0.09f)
                        drawLine(drawColor.copy(alpha = alpha), Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = strokeW)
                        drawLine(drawColor.copy(alpha = alpha), Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = strokeW)
                    }
                    glyphKind == 1 && energy > 0.32f -> {
                        // Hollow micro square glyph
                        drawRoundRect(
                            color = drawColor.copy(alpha = alpha * 0.85f),
                            topLeft = Offset(ox, oy),
                            size = Size(sw, sh),
                            cornerRadius = corner,
                            style = Stroke(width = maxOf(0.9f, minOf(cellW, cellH) * 0.08f))
                        )
                    }
                    else -> {
                        // Signature glowing dot-matrix rounded pixel
                        drawRoundRect(
                            color = drawColor.copy(alpha = alpha),
                            topLeft = Offset(ox, oy),
                            size = Size(sw, sh),
                            cornerRadius = corner
                        )
                    }
                }
            }
        }
    }
}

private fun hash01(x: Int, y: Int, seed: Int): Float {
    var n = x * 374761393 + y * 668265263 + seed * 1442695041
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return (n and 0x7FFFFFFF).toFloat() / Int.MAX_VALUE.toFloat()
}
