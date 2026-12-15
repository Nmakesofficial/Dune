package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ArtifactCategory
import com.example.ui.theme.DuneTheme

private const val THIN_STROKE = 1.35f

/**
 * Minimalist Ghost icon matching the delicate thin-stroke rounded outline family.
 */
@Composable
fun GhostIcon(
    tint: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier.size(26.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f

        val bodyPath = Path().apply {
            moveTo(12f * sx, 2.8f * sy)
            cubicTo(6.9f * sx, 2.8f * sy, 2.8f * sx, 6.9f * sy, 2.8f * sx, 12f * sy)
            cubicTo(2.8f * sx, 14.1f * sy, 3.8f * sx, 15.7f * sy, 5.4f * sx, 16.8f * sy)
            cubicTo(6.0f * sx, 17.2f * sy, 6.0f * sx, 17.9f * sy, 6.0f * sx, 18.7f * sy)
            cubicTo(6.0f * sx, 19.7f * sy, 6.8f * sx, 20.5f * sy, 7.8f * sx, 20.5f * sy)
            cubicTo(9.8f * sx, 20.5f * sy, 10.2f * sx, 19.1f * sy, 12.0f * sx, 19.1f * sy)
            cubicTo(13.8f * sx, 19.1f * sy, 14.2f * sx, 20.5f * sy, 16.2f * sx, 20.5f * sy)
            cubicTo(17.2f * sx, 20.5f * sy, 18.0f * sx, 19.7f * sy, 18.0f * sx, 18.7f * sy)
            cubicTo(18.0f * sx, 17.9f * sy, 18.0f * sx, 17.2f * sy, 18.6f * sx, 16.8f * sy)
            cubicTo(20.2f * sx, 15.7f * sy, 21.2f * sx, 14.1f * sy, 21.2f * sx, 12f * sy)
            cubicTo(21.2f * sx, 6.9f * sy, 17.1f * sx, 2.8f * sy, 12f * sx, 2.8f * sy)
            close()
        }

        if (isActive) {
            drawPath(
                path = bodyPath,
                color = tint.copy(alpha = 0.16f),
                style = Fill
            )
        }

        drawPath(
            path = bodyPath,
            color = tint,
            style = Stroke(
                width = 1.45f * sx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        val eyeRadius = 1.05f * sx
        drawCircle(color = tint, radius = eyeRadius, center = Offset(9f * sx, 11f * sy))
        drawCircle(color = tint, radius = eyeRadius, center = Offset(15f * sx, 11f * sy))
    }
}

/**
 * 3-line asymmetric hamburger icon that mirrors properly between LTR and RTL:
 * line 1 = 100%, line 2 = 72% flush to outer screen edge, line 3 = 100%.
 */
@Composable
fun AsymmetricHamburgerIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(width = 24.dp, height = 18.dp)
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier = modifier) {
        val barHeight = 1.65.dp.toPx()
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)
        val midY = (size.height - barHeight) / 2f
        val botY = size.height - barHeight
        val midWidth = size.width * 0.72f
        val midX = if (isRtl) 0f else size.width - midWidth

        drawRoundRect(
            color = tint,
            topLeft = Offset(0f, 0f),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(midX, midY),
            size = Size(midWidth, barHeight),
            cornerRadius = radius
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(0f, botY),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )
    }
}

/**
 * Delicate thin-stroke outline microphone matching the reference icon aesthetic.
 */
@Composable
fun OutlineMicIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(9f * sx, 2.5f * sy),
            size = Size(6f * sx, 11.2f * sy),
            cornerRadius = CornerRadius(3f * sx, 3f * sy),
            style = stroke
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(5.2f * sx, 3.8f * sy),
            size = Size(13.6f * sx, 13.2f * sy),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(12f * sx, 17f * sy),
            end = Offset(12f * sx, 21f * sy),
            strokeWidth = w,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(8.5f * sx, 21f * sy),
            end = Offset(15.5f * sx, 21f * sy),
            strokeWidth = w,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Voice chat waveform icon (`ic_wave_lines`).
 */
@Composable
fun VoiceWaveIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_wave_lines),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

/**
 * Cloud upload / attach icon (`ic_upload_cloud`).
 */
@Composable
fun PaperclipAttachIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_upload_cloud),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

/**
 * Delicate thin-stroke two-row horizontal sliders icon.
 */
@Composable
fun SlidersSettingsIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawLine(tint, Offset(3.2f * sx, 7.2f * sy), Offset(4.5f * sx, 7.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
        drawCircle(tint, radius = 2.3f * sx, center = Offset(7f * sx, 7.2f * sy), style = stroke)
        drawLine(tint, Offset(9.4f * sx, 7.2f * sy), Offset(20.8f * sx, 7.2f * sy), strokeWidth = w, cap = StrokeCap.Round)

        drawLine(tint, Offset(3.2f * sx, 16.8f * sy), Offset(14.6f * sx, 16.8f * sy), strokeWidth = w, cap = StrokeCap.Round)
        drawCircle(tint, radius = 2.3f * sx, center = Offset(17f * sx, 16.8f * sy), style = stroke)
        drawLine(tint, Offset(19.4f * sx, 16.8f * sy), Offset(20.8f * sx, 16.8f * sy), strokeWidth = w, cap = StrokeCap.Round)
    }
}

/**
 * Delicate multi-orbit floral/atom outline icon inspired by the reference screenshot,
 * used for the Thinking toggle pill inside the composer.
 */
@Composable
fun ThinThinkingIcon(
    tint: Color,
    isActive: Boolean = false,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(
            width = (if (isActive) 1.45f else 1.25f) * sx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val ovalTopLeft = Offset(3.2f * sx, 8.6f * sy)
        val ovalSize = Size(17.6f * sx, 6.8f * sy)
        val center = Offset(size.width / 2f, size.height / 2f)

        listOf(0f, 60f, 120f).forEach { angle ->
            rotate(degrees = angle, pivot = center) {
                drawOval(
                    color = tint,
                    topLeft = ovalTopLeft,
                    size = ovalSize,
                    style = stroke
                )
            }
        }
        drawCircle(
            color = tint,
            radius = (if (isActive) 1.6f else 1.15f) * sx,
            center = center
        )
    }
}

/**
 * Send message paper-plane icon (`ic_send_message`), auto-mirrored for RTL.
 */
@Composable
fun ThinSendArrowIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(19.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_send_message),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

/**
 * Delicate thin-stroke rounded outline thumbs-up icon matching the Evening reading reference.
 */
@Composable
fun ThinThumbsUpIcon(
    tint: Color,
    selected: Boolean,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = 1.3f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val hand = Path().apply {
            moveTo(7.5f * sx, 10.5f * sy)
            lineTo(11.3f * sx, 3.6f * sy)
            cubicTo(11.9f * sx, 2.7f * sy, 13.4f * sx, 2.9f * sy, 13.7f * sx, 4.0f * sy)
            cubicTo(14.0f * sx, 5.0f * sy, 13.5f * sx, 7.6f * sy, 13.2f * sx, 9.2f * sy)
            lineTo(18.5f * sx, 9.2f * sy)
            cubicTo(20.0f * sx, 9.2f * sy, 21.0f * sx, 10.6f * sy, 20.6f * sx, 12.1f * sy)
            lineTo(19.1f * sx, 18.1f * sy)
            cubicTo(18.8f * sx, 19.3f * sy, 17.7f * sx, 20.1f * sy, 16.5f * sx, 20.1f * sy)
            lineTo(7.5f * sx, 20.1f * sy)
            close()
        }

        if (selected) {
            drawPath(hand, color = tint.copy(alpha = 0.18f), style = Fill)
        }
        drawPath(hand, color = tint, style = stroke)

        drawRoundRect(
            color = tint,
            topLeft = Offset(3.4f * sx, 10.5f * sy),
            size = Size(4.1f * sx, 9.6f * sy),
            cornerRadius = CornerRadius(1.4f * sx, 1.4f * sy),
            style = stroke
        )
    }
}

/**
 * Delicate thin-stroke rounded outline thumbs-down icon matching the Evening reading reference.
 */
@Composable
fun ThinThumbsDownIcon(
    tint: Color,
    selected: Boolean,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = 1.3f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val hand = Path().apply {
            moveTo(16.5f * sx, 13.5f * sy)
            lineTo(12.7f * sx, 20.4f * sy)
            cubicTo(12.1f * sx, 21.3f * sy, 10.6f * sx, 21.1f * sy, 10.3f * sx, 20.0f * sy)
            cubicTo(10.0f * sx, 19.0f * sy, 10.5f * sx, 16.4f * sy, 10.8f * sx, 14.8f * sy)
            lineTo(5.5f * sx, 14.8f * sy)
            cubicTo(4.0f * sx, 14.8f * sy, 3.0f * sx, 13.4f * sy, 3.4f * sx, 11.9f * sy)
            lineTo(4.9f * sx, 5.9f * sy)
            cubicTo(5.2f * sx, 4.7f * sy, 6.3f * sx, 3.9f * sy, 7.5f * sx, 3.9f * sy)
            lineTo(16.5f * sx, 3.9f * sy)
            close()
        }

        if (selected) {
            drawPath(hand, color = tint.copy(alpha = 0.18f), style = Fill)
        }
        drawPath(hand, color = tint, style = stroke)

        drawRoundRect(
            color = tint,
            topLeft = Offset(16.5f * sx, 3.9f * sy),
            size = Size(4.1f * sx, 9.6f * sy),
            cornerRadius = CornerRadius(1.4f * sx, 1.4f * sy),
            style = stroke
        )
    }
}

/**
 * Delicate thin-stroke copy icon.
 */
@Composable
fun ThinCopyIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = 1.3f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(8.5f * sx, 8.5f * sy),
            size = Size(11.8f * sx, 11.8f * sy),
            cornerRadius = CornerRadius(2.4f * sx, 2.4f * sy),
            style = stroke
        )
        val backPath = Path().apply {
            moveTo(6.2f * sx, 15.5f * sy)
            lineTo(5.6f * sx, 15.5f * sy)
            cubicTo(4.5f * sx, 15.5f * sy, 3.7f * sx, 14.7f * sy, 3.7f * sx, 13.6f * sy)
            lineTo(3.7f * sx, 5.6f * sy)
            cubicTo(3.7f * sx, 4.5f * sy, 4.5f * sx, 3.7f * sy, 5.6f * sx, 3.7f * sy)
            lineTo(13.6f * sx, 3.7f * sy)
            cubicTo(14.7f * sx, 3.7f * sy, 15.5f * sx, 4.5f * sy, 15.5f * sx, 5.6f * sy)
            lineTo(15.5f * sx, 6.2f * sy)
        }
        drawPath(backPath, color = tint, style = stroke)
    }
}

/**
 * Delicate thin-stroke speaker icon.
 */
@Composable
fun ThinSpeakIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = 1.3f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(11f * sx, 5.4f * sy)
            lineTo(6.6f * sx, 9f * sy)
            lineTo(3.8f * sx, 9f * sy)
            cubicTo(3.3f * sx, 9f * sy, 3f * sx, 9.3f * sy, 3f * sx, 9.8f * sy)
            lineTo(3f * sx, 14.2f * sy)
            cubicTo(3f * sx, 14.7f * sy, 3.3f * sx, 15f * sy, 3.8f * sx, 15f * sy)
            lineTo(6.6f * sx, 15f * sy)
            lineTo(11f * sx, 18.6f * sy)
            close()
        }
        drawPath(body, color = tint, style = stroke)
        drawArc(
            color = tint,
            startAngle = -42f,
            sweepAngle = 84f,
            useCenter = false,
            topLeft = Offset(11.5f * sx, 8.2f * sy),
            size = Size(5.6f * sx, 7.6f * sy),
            style = stroke
        )
        drawArc(
            color = tint,
            startAngle = -44f,
            sweepAngle = 88f,
            useCenter = false,
            topLeft = Offset(12.2f * sx, 5.4f * sy),
            size = Size(8.8f * sx, 13.2f * sy),
            style = stroke
        )
    }
}

/**
 * Delicate thin-stroke stop circle icon.
 */
@Composable
fun ThinStopCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = 1.35f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(tint, radius = 8.8f * sx, center = Offset(12f * sx, 12f * sy), style = stroke)
        drawRoundRect(
            color = tint,
            topLeft = Offset(9f * sx, 9f * sy),
            size = Size(6f * sx, 6f * sy),
            cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy),
            style = Fill
        )
    }
}

/**
 * Subtle disclosure triangle matching the Evening reading header (`▾`).
 */
@Composable
fun DisclosureTriangleIcon(
    tint: Color,
    expanded: Boolean,
    modifier: Modifier = Modifier.size(10.dp)
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = when {
            expanded -> 0f
            isRtl -> 90f
            else -> -90f
        },
        animationSpec = tween(180),
        label = "disclosure_rot"
    )
    Canvas(
        modifier = modifier.graphicsLayer { rotationZ = rotation }
    ) {
        val sx = size.width / 12f
        val sy = size.height / 12f
        val path = Path().apply {
            moveTo(2.0f * sx, 3.4f * sy)
            lineTo(10.0f * sx, 3.4f * sy)
            lineTo(6.0f * sx, 9.2f * sy)
            close()
        }
        drawPath(path = path, color = tint, style = Fill)
    }
}

@Composable
fun ThinSearchIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        drawCircle(
            color = tint,
            radius = 7.2f * sx,
            center = Offset(10.6f * sx, 10.6f * sy),
            style = Stroke(width = w)
        )
        drawLine(
            color = tint,
            start = Offset(16.0f * sx, 16.0f * sy),
            end = Offset(20.4f * sx, 20.4f * sy),
            strokeWidth = w,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun ThinNewChatIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_new_conversation),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
fun ThinCloseIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = 1.45f * sx
        drawLine(tint, Offset(5.8f * sx, 5.8f * sy), Offset(18.2f * sx, 18.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(18.2f * sx, 5.8f * sy), Offset(5.8f * sx, 18.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
fun ThinDeleteIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = 1.3f * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(4.5f * sx, 6.5f * sy), Offset(19.5f * sx, 6.5f * sy), strokeWidth = w, cap = StrokeCap.Round)
        val lid = Path().apply {
            moveTo(9.2f * sx, 6.5f * sy)
            lineTo(9.8f * sx, 4.2f * sy)
            lineTo(14.2f * sx, 4.2f * sy)
            lineTo(14.8f * sx, 6.5f * sy)
        }
        drawPath(lid, tint, style = stroke)
        val body = Path().apply {
            moveTo(6.5f * sx, 6.5f * sy)
            lineTo(7.4f * sx, 18.6f * sy)
            cubicTo(7.5f * sx, 19.6f * sy, 8.3f * sx, 20.3f * sy, 9.3f * sx, 20.3f * sy)
            lineTo(14.7f * sx, 20.3f * sy)
            cubicTo(15.7f * sx, 20.3f * sy, 16.5f * sx, 19.6f * sy, 16.6f * sx, 18.6f * sy)
            lineTo(17.5f * sx, 6.5f * sy)
        }
        drawPath(body, tint, style = stroke)
    }
}

@Composable
fun ThinSettingsIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_settings_gear),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
fun ThinAccountIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_profile),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
fun ThinArtifactsIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = THIN_STROKE * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val top = Path().apply {
            moveTo(12f * sx, 3.5f * sy)
            lineTo(20.2f * sx, 8.1f * sy)
            lineTo(12f * sx, 12.7f * sy)
            lineTo(3.8f * sx, 8.1f * sy)
            close()
        }
        val mid = Path().apply {
            moveTo(3.8f * sx, 12.2f * sy)
            lineTo(12f * sx, 16.8f * sy)
            lineTo(20.2f * sx, 12.2f * sy)
        }
        val bot = Path().apply {
            moveTo(3.8f * sx, 16.2f * sy)
            lineTo(12f * sx, 20.8f * sy)
            lineTo(20.2f * sx, 16.2f * sy)
        }
        drawPath(top, tint, style = stroke)
        drawPath(mid, tint, style = stroke)
        drawPath(bot, tint, style = stroke)
    }
}

@Composable
fun ThinArtifactCategoryIcon(
    category: ArtifactCategory,
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (category) {
            ArtifactCategory.OFFICE -> {
                val page = Path().apply {
                    moveTo(6.2f * sx, 3.2f * sy)
                    lineTo(14.0f * sx, 3.2f * sy)
                    lineTo(18.6f * sx, 7.8f * sy)
                    lineTo(18.6f * sx, 19.0f * sy)
                    cubicTo(18.6f * sx, 20.1f * sy, 17.7f * sx, 21.0f * sy, 16.6f * sx, 21.0f * sy)
                    lineTo(6.2f * sx, 21.0f * sy)
                    cubicTo(5.1f * sx, 21.0f * sy, 4.2f * sx, 20.1f * sy, 4.2f * sx, 19.0f * sy)
                    lineTo(4.2f * sx, 5.2f * sy)
                    cubicTo(4.2f * sx, 4.1f * sy, 5.1f * sx, 3.2f * sy, 6.2f * sx, 3.2f * sy)
                    close()
                }
                drawPath(page, tint, style = stroke)
                val fold = Path().apply {
                    moveTo(13.8f * sx, 3.3f * sy)
                    lineTo(13.8f * sx, 8.0f * sy)
                    lineTo(18.5f * sx, 8.0f * sy)
                }
                drawPath(fold, tint, style = stroke)
                drawLine(tint, Offset(7.8f * sx, 12.2f * sy), Offset(15.0f * sx, 12.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
                drawLine(tint, Offset(7.8f * sx, 16.0f * sy), Offset(13.0f * sx, 16.0f * sy), strokeWidth = w, cap = StrokeCap.Round)
            }
            ArtifactCategory.AUTOMATION -> {
                val bolt = Path().apply {
                    moveTo(13.2f * sx, 2.8f * sy)
                    lineTo(5.6f * sx, 13.0f * sy)
                    lineTo(11.6f * sx, 13.0f * sy)
                    lineTo(10.8f * sx, 21.2f * sy)
                    lineTo(18.4f * sx, 11.0f * sy)
                    lineTo(12.4f * sx, 11.0f * sy)
                    close()
                }
                drawPath(bolt, tint, style = stroke)
            }
            ArtifactCategory.DESIGN_3D -> {
                val outer = Path().apply {
                    moveTo(12f * sx, 3.0f * sy)
                    lineTo(19.8f * sx, 7.5f * sy)
                    lineTo(19.8f * sx, 16.5f * sy)
                    lineTo(12f * sx, 21.0f * sy)
                    lineTo(4.2f * sx, 16.5f * sy)
                    lineTo(4.2f * sx, 7.5f * sy)
                    close()
                }
                drawPath(outer, tint, style = stroke)
                drawLine(tint, Offset(4.2f * sx, 7.5f * sy), Offset(12f * sx, 12f * sy), strokeWidth = w, cap = StrokeCap.Round)
                drawLine(tint, Offset(19.8f * sx, 7.5f * sy), Offset(12f * sx, 12f * sy), strokeWidth = w, cap = StrokeCap.Round)
                drawLine(tint, Offset(12f * sx, 12f * sy), Offset(12f * sx, 21f * sy), strokeWidth = w, cap = StrokeCap.Round)
            }
            ArtifactCategory.LIBRARY -> {
                val book = Path().apply {
                    moveTo(12f * sx, 6.2f * sy)
                    cubicTo(9.8f * sx, 4.6f * sy, 6.5f * sx, 4.4f * sy, 3.8f * sx, 5.4f * sy)
                    lineTo(3.8f * sx, 18.4f * sy)
                    cubicTo(6.5f * sx, 17.4f * sy, 9.8f * sx, 17.6f * sy, 12f * sx, 19.2f * sy)
                    cubicTo(14.2f * sx, 17.6f * sy, 17.5f * sx, 17.4f * sy, 20.2f * sx, 18.4f * sy)
                    lineTo(20.2f * sx, 5.4f * sy)
                    cubicTo(17.5f * sx, 4.4f * sy, 14.2f * sx, 4.6f * sy, 12f * sx, 6.2f * sy)
                }
                drawPath(book, tint, style = stroke)
                drawLine(tint, Offset(12f * sx, 6.2f * sy), Offset(12f * sx, 19.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
            }
            ArtifactCategory.FRAMEWORK -> {
                val r = CornerRadius(1.8f * sx, 1.8f * sy)
                drawRoundRect(tint, Offset(3.8f * sx, 3.8f * sy), Size(6.8f * sx, 6.8f * sy), r, style = stroke)
                drawRoundRect(tint, Offset(13.4f * sx, 3.8f * sy), Size(6.8f * sx, 6.8f * sy), r, style = stroke)
                drawRoundRect(tint, Offset(3.8f * sx, 13.4f * sy), Size(6.8f * sx, 6.8f * sy), r, style = stroke)
                drawRoundRect(tint, Offset(13.4f * sx, 13.4f * sy), Size(6.8f * sx, 6.8f * sy), r, style = stroke)
            }
            ArtifactCategory.PROJECTS -> {
                val folder = Path().apply {
                    moveTo(3.6f * sx, 7.2f * sy)
                    cubicTo(3.6f * sx, 5.9f * sy, 4.6f * sx, 5.0f * sy, 5.8f * sx, 5.0f * sy)
                    lineTo(9.4f * sx, 5.0f * sy)
                    lineTo(11.4f * sx, 7.4f * sy)
                    lineTo(18.2f * sx, 7.4f * sy)
                    cubicTo(19.4f * sx, 7.4f * sy, 20.4f * sx, 8.4f * sy, 20.4f * sx, 9.6f * sy)
                    lineTo(20.4f * sx, 17.2f * sy)
                    cubicTo(20.4f * sx, 18.4f * sy, 19.4f * sx, 19.4f * sy, 18.2f * sx, 19.4f * sy)
                    lineTo(5.8f * sx, 19.4f * sy)
                    cubicTo(4.6f * sx, 19.4f * sy, 3.6f * sx, 18.4f * sy, 3.6f * sx, 17.2f * sy)
                    close()
                }
                drawPath(folder, tint, style = stroke)
            }
            ArtifactCategory.CONNECTORS -> {
                val left = Path().apply {
                    moveTo(10.2f * sx, 13.8f * sy)
                    cubicTo(8.5f * sx, 12.1f * sy, 8.5f * sx, 9.4f * sy, 10.2f * sx, 7.7f * sy)
                    lineTo(13.2f * sx, 4.7f * sy)
                    cubicTo(14.9f * sx, 3.0f * sy, 17.6f * sx, 3.0f * sy, 19.3f * sx, 4.7f * sy)
                    cubicTo(21.0f * sx, 6.4f * sy, 21.0f * sx, 9.1f * sy, 19.3f * sx, 10.8f * sy)
                    lineTo(17.4f * sx, 12.7f * sy)
                }
                val right = Path().apply {
                    moveTo(13.8f * sx, 10.2f * sy)
                    cubicTo(15.5f * sx, 11.9f * sy, 15.5f * sx, 14.6f * sy, 13.8f * sx, 16.3f * sy)
                    lineTo(10.8f * sx, 19.3f * sy)
                    cubicTo(9.1f * sx, 21.0f * sy, 6.4f * sx, 21.0f * sy, 4.7f * sx, 19.3f * sy)
                    cubicTo(3.0f * sx, 17.6f * sy, 3.0f * sx, 14.9f * sy, 4.7f * sx, 13.2f * sy)
                    lineTo(6.6f * sx, 11.3f * sy)
                }
                drawPath(left, tint, style = stroke)
                drawPath(right, tint, style = stroke)
            }
            ArtifactCategory.MERGERS -> {
                drawCircle(tint, radius = 2.2f * sx, center = Offset(6.5f * sx, 6.0f * sy), style = stroke)
                drawCircle(tint, radius = 2.2f * sx, center = Offset(6.5f * sx, 18.0f * sy), style = stroke)
                drawCircle(tint, radius = 2.2f * sx, center = Offset(17.5f * sx, 18.0f * sy), style = stroke)
                drawLine(tint, Offset(6.5f * sx, 8.2f * sy), Offset(6.5f * sx, 15.8f * sy), strokeWidth = w, cap = StrokeCap.Round)
                val branch = Path().apply {
                    moveTo(6.5f * sx, 8.2f * sy)
                    cubicTo(6.5f * sx, 13.2f * sy, 17.5f * sx, 11.2f * sy, 17.5f * sx, 15.8f * sy)
                }
                drawPath(branch, tint, style = stroke)
            }
        }
    }
}

/**
 * Crisp scalable SVG vector camel logo (`R.drawable.ic_camel_logo`) whose stroke tint adapts
 * smoothly between Dark mode, Light mode, and Ghost mode, with a serene subtle float motion.
 */
@Composable
fun DuneCamelSvgHero(
    isGhostMode: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 104.dp
) {
    val colors = DuneTheme.colors
    val transition = rememberInfiniteTransition(label = "camel_svg_float")
    val floatY by transition.animateFloat(
        initialValue = -2.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "camel_svg_float_y"
    )
    val tint by animateColorAsState(
        targetValue = if (isGhostMode) colors.heroLogoGhost else colors.heroLogo,
        animationSpec = tween(260),
        label = "camel_svg_tint"
    )

    Image(
        painter = painterResource(id = R.drawable.ic_camel_logo),
        contentDescription = stringResource(id = R.string.cd_brand_logo),
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(width = width, height = width * 0.74f)
            .graphicsLayer {
                translationY = floatY.dp.toPx()
            }
    )
}

/**
 * Refined 3-dot staggered pulse indicator while composing a reply.
 */
@Composable
fun DuneTypingDots(
    modifier: Modifier = Modifier,
    dotColor: Color = DuneTheme.colors.muted
) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val alphas = listOf(0, 160, 320).map { delayMs ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 600,
                    delayMillis = delayMs,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_$delayMs"
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        alphas.forEach { alphaState ->
            Box(modifier = Modifier.size(6.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(color = dotColor.copy(alpha = alphaState.value))
                }
            }
        }
    }
}

@Composable
fun ThinScienceIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Minimalist laboratory flask
        drawLine(tint, Offset(8.6f * sx, 3.6f * sy), Offset(15.4f * sx, 3.6f * sy), strokeWidth = w, cap = StrokeCap.Round)
        val flask = Path().apply {
            moveTo(9.8f * sx, 3.6f * sy)
            lineTo(9.8f * sx, 9.2f * sy)
            lineTo(4.6f * sx, 18.2f * sy)
            cubicTo(3.9f * sx, 19.4f * sy, 4.8f * sx, 20.8f * sy, 6.2f * sx, 20.8f * sy)
            lineTo(17.8f * sx, 20.8f * sy)
            cubicTo(19.2f * sx, 20.8f * sy, 20.1f * sx, 19.4f * sy, 19.4f * sx, 18.2f * sy)
            lineTo(14.2f * sx, 9.2f * sy)
            lineTo(14.2f * sx, 3.6f * sy)
        }
        drawPath(flask, tint, style = stroke)
        drawLine(tint, Offset(7.2f * sx, 15.0f * sy), Offset(16.8f * sx, 15.0f * sy), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
fun ThinPaperIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(5.0f * sx, 3.2f * sy),
            size = Size(14.0f * sx, 17.6f * sy),
            cornerRadius = CornerRadius(2.4f * sx, 2.4f * sy),
            style = stroke
        )
        drawLine(tint, Offset(8.4f * sx, 8.4f * sy), Offset(15.6f * sx, 8.4f * sy), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(8.4f * sx, 12.2f * sy), Offset(15.6f * sx, 12.2f * sy), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(8.4f * sx, 16.0f * sy), Offset(12.6f * sx, 16.0f * sy), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
fun ThinShareIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(12f * sx, 14.5f * sy), Offset(12f * sx, 3.6f * sy), strokeWidth = w, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(8.0f * sx, 7.6f * sy)
            lineTo(12f * sx, 3.6f * sy)
            lineTo(16.0f * sx, 7.6f * sy)
        }
        drawPath(arrow, tint, style = stroke)
        val tray = Path().apply {
            moveTo(5.0f * sx, 12.8f * sy)
            lineTo(5.0f * sx, 18.2f * sy)
            cubicTo(5.0f * sx, 19.4f * sy, 6.0f * sx, 20.4f * sy, 7.2f * sx, 20.4f * sy)
            lineTo(16.8f * sx, 20.4f * sy)
            cubicTo(18.0f * sx, 20.4f * sy, 19.0f * sx, 19.4f * sy, 19.0f * sx, 18.2f * sy)
            lineTo(19.0f * sx, 12.8f * sy)
        }
        drawPath(tray, tint, style = stroke)
    }
}

@Composable
fun ThinDownloadIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val w = THIN_STROKE * sx
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(12f * sx, 4.2f * sy), Offset(12f * sx, 16.0f * sy), strokeWidth = w, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(7.4f * sx, 11.4f * sy)
            lineTo(12f * sx, 16.0f * sy)
            lineTo(16.6f * sx, 11.4f * sy)
        }
        drawPath(arrow, tint, style = stroke)
        drawLine(tint, Offset(5.2f * sx, 19.6f * sy), Offset(18.8f * sx, 19.6f * sy), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
fun ThinEditIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(17.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = THIN_STROKE * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pen = Path().apply {
            moveTo(15.6f * sx, 4.4f * sy)
            cubicTo(16.4f * sx, 3.6f * sy, 17.8f * sx, 3.6f * sy, 18.6f * sx, 4.4f * sy)
            lineTo(19.6f * sx, 5.4f * sy)
            cubicTo(20.4f * sx, 6.2f * sy, 20.4f * sx, 7.6f * sy, 19.6f * sx, 8.4f * sy)
            lineTo(8.4f * sx, 19.6f * sy)
            lineTo(4.0f * sx, 20.4f * sy)
            lineTo(4.8f * sx, 16.0f * sy)
            close()
        }
        drawPath(pen, tint, style = stroke)
    }
}

@Composable
fun ThinExpandIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(width = THIN_STROKE * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val topRight = Path().apply {
            moveTo(14.5f * sx, 4.2f * sy)
            lineTo(19.8f * sx, 4.2f * sy)
            lineTo(19.8f * sx, 9.5f * sy)
            moveTo(19.6f * sx, 4.4f * sy)
            lineTo(13.6f * sx, 10.4f * sy)
        }
        val botLeft = Path().apply {
            moveTo(9.5f * sx, 19.8f * sy)
            lineTo(4.2f * sx, 19.8f * sy)
            lineTo(4.2f * sx, 14.5f * sy)
            moveTo(4.4f * sx, 19.6f * sy)
            lineTo(10.4f * sx, 13.6f * sy)
        }
        drawPath(topRight, tint, style = stroke)
        drawPath(botLeft, tint, style = stroke)
    }
}

@Composable
fun ThinPlayIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val path = Path().apply {
            moveTo(7.4f * sx, 5.2f * sy)
            lineTo(19.0f * sx, 12.0f * sy)
            lineTo(7.4f * sx, 18.8f * sy)
            close()
        }
        drawPath(path, tint, style = Fill)
    }
}

@Composable
fun ThinPauseIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(16.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val r = CornerRadius(1.2f * sx, 1.2f * sy)
        drawRoundRect(tint, Offset(6.5f * sx, 5.5f * sy), Size(3.6f * sx, 13.0f * sy), r)
        drawRoundRect(tint, Offset(13.9f * sx, 5.5f * sy), Size(3.6f * sx, 13.0f * sy), r)
    }
}

@Composable
fun SolidRoomHomeIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(15.dp)
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val path = Path().apply {
            moveTo(12f * sx, 3.6f * sy)
            lineTo(20.2f * sx, 10.4f * sy)
            lineTo(20.2f * sx, 19.8f * sy)
            lineTo(14.5f * sx, 19.8f * sy)
            lineTo(14.5f * sx, 14.2f * sy)
            lineTo(9.5f * sx, 14.2f * sy)
            lineTo(9.5f * sx, 19.8f * sy)
            lineTo(3.8f * sx, 19.8f * sy)
            lineTo(3.8f * sx, 10.4f * sy)
            close()
        }
        drawPath(path, tint, style = Fill)
    }
}
