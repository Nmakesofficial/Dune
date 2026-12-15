package com.example.ui.components.parentsecurity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.security.PendingBiometricPrompt
import com.example.ui.theme.DuneTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Calm, native security settings palette preserving Dune's warm off-white & soft cream identity.
 * Restrained green for active/verified states; soft blue for selected security level.
 * Zero neon colors, zero heavy gradients, zero excessive shadows.
 */
@Immutable
data class ParentSecurityTokens(
    val isDark: Boolean,
    val pageBackground: Color,
    val cardSurface: Color,
    val cardSurfaceMuted: Color,
    val borderHairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val primaryButtonBg: Color,
    val primaryButtonInk: Color,
    val greenInk: Color,
    val greenSurface: Color,
    val greenBorder: Color,
    val blueInk: Color,
    val blueSurface: Color,
    val blueBorder: Color,
    val amberInk: Color,
    val amberSurface: Color,
    val dangerInk: Color,
    val dangerSurface: Color
)

@Composable
fun rememberParentSecurityTokens(): ParentSecurityTokens {
    val c = DuneTheme.colors
    return remember(c.isDark, c.background, c.surface) {
        if (!c.isDark) {
            ParentSecurityTokens(
                isDark = false,
                pageBackground = Color(0xFFF7F4EE),   // Warm off-white
                cardSurface = Color(0xFFFDFBF7),      // Soft cream card
                cardSurfaceMuted = Color(0xFFF1EDE5), // Subtle inner well
                borderHairline = Color(0xFFE2DDD3),   // Fine neutral border
                inkPrimary = Color(0xFF171614),       // Near-black typography
                inkSecondary = Color(0xFF645F57),     // Warm muted gray
                primaryButtonBg = Color(0xFF171614),
                primaryButtonInk = Color(0xFFFDFBF7),
                greenInk = Color(0xFF236642),         // Restrained green
                greenSurface = Color(0xFFEAF3ED),
                greenBorder = Color(0xFFC5DEC9),
                blueInk = Color(0xFF2B5B9A),          // Soft blue for selected security level
                blueSurface = Color(0xFFECF2FA),
                blueBorder = Color(0xFFBBD0EC),
                amberInk = Color(0xFF8A5A12),
                amberSurface = Color(0xFFFAF2E4),
                dangerInk = Color(0xFF9B2C2C),
                dangerSurface = Color(0xFFFAECEC)
            )
        } else {
            ParentSecurityTokens(
                isDark = true,
                pageBackground = c.background,
                cardSurface = c.surface,
                cardSurfaceMuted = c.surfaceHigh,
                borderHairline = c.inputBorder.copy(alpha = 0.35f),
                inkPrimary = c.headingInk,
                inkSecondary = c.muted,
                primaryButtonBg = c.sendEnabledBg,
                primaryButtonInk = c.sendEnabledInk,
                greenInk = Color(0xFF6CC08D),
                greenSurface = Color(0xFF1A2B21),
                greenBorder = Color(0xFF2B4A37),
                blueInk = Color(0xFF7FAEE8),
                blueSurface = Color(0xFF192434),
                blueBorder = Color(0xFF2C4261),
                amberInk = Color(0xFFE5B567),
                amberSurface = Color(0xFF2B2316),
                dangerInk = Color(0xFFEB8A8A),
                dangerSurface = Color(0xFF2E1B1B)
            )
        }
    }
}

@Composable
fun ParentCreamCard(
    tokens: ParentSecurityTokens,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    borderColor: Color = tokens.borderHairline,
    backgroundColor: Color = tokens.cardSurface,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(backgroundColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(cornerRadius))
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun ParentSectionHeader(
    title: String,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 0.sp
            ),
            color = tokens.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun ParentStatusPill(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    uiFont: FontFamily,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.sp
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ParentNoticeBanner(
    message: String,
    isError: Boolean,
    tokens: ParentSecurityTokens,
    uiFont: FontFamily,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isError) tokens.dangerSurface else tokens.greenSurface
    val ink = if (isError) tokens.dangerInk else tokens.greenInk
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(0.8.dp, ink.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = uiFont,
                lineHeight = 19.sp,
                letterSpacing = 0.sp
            ),
            color = ink,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss",
                tint = ink,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Screen 3 — Biometric Verification Pre-Prompt Dialog.
 * Displays the calm security explanation ("تحقق من هويتك للمتابعة") with a simple
 * fingerprint icon and triggers the REAL native Android BiometricPrompt (never a fake scanner).
 */
@Composable
fun NativeBiometricPrePromptDialog(
    prompt: PendingBiometricPrompt,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onLaunchSystemPrompt: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = tokens.cardSurface,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("parent_biometric_preprompt_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.cardSurfaceMuted)
                        .border(0.8.dp, tokens.borderHairline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = if (isArabic) "التحقق بالبصمة" else "Biometric verification",
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = if (isArabic) "تحقق من هويتك للمتابعة" else "Verify your identity to continue",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        letterSpacing = 0.sp
                    ),
                    color = tokens.inkPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isArabic) prompt.subtitleAr else prompt.subtitleEn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 20.sp,
                        letterSpacing = 0.sp
                    ),
                    color = tokens.inkSecondary,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.cardSurfaceMuted)
                        .border(0.7.dp, tokens.borderHairline, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = tokens.inkSecondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = if (isArabic) prompt.operationSummaryAr else prompt.operationSummaryEn,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp,
                            letterSpacing = 0.sp
                        ),
                        color = tokens.inkPrimary
                    )
                }

                Text(
                    text = if (isArabic) {
                        "سيُفتح مربع المصادقة الرسمي لنظام أندرويد (Android BiometricPrompt). لا يحفظ التطبيق صور البصمة أبداً."
                    } else {
                        "Opens the official Android BiometricPrompt. This app never stores or transmits biometric data."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 17.sp,
                        letterSpacing = 0.sp
                    ),
                    color = tokens.inkSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(2.dp))

                Button(
                    onClick = onLaunchSystemPrompt,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryButtonBg,
                        contentColor = tokens.primaryButtonInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("parent_biometric_confirm_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) "المتابعة بالبصمة" else "Verify with Android Biometrics",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    border = BorderStroke(0.8.dp, tokens.borderHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("parent_biometric_cancel_btn")
                ) {
                    Text(
                        text = if (isArabic) "إلغاء" else "Cancel",
                        fontFamily = uiFont,
                        color = tokens.inkPrimary
                    )
                }
            }
        }
    }
}

/**
 * Renders a genuine ISO/IEC 18004 scannable QR code using ZXing core directly on a Compose Canvas.
 */
@Composable
fun ScannableQrCodeView(
    payload: String,
    sizeDp: Dp = 196.dp,
    modifier: Modifier = Modifier
) {
    val matrix = remember(payload) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(0.8.dp, Color(0xFFE2DDD3), RoundedCornerShape(20.dp))
            .padding(14.dp)
            .testTag("pairing_qr_code"),
        contentAlignment = Alignment.Center
    ) {
        if (matrix != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = matrix.width.coerceAtLeast(1)
                val rows = matrix.height.coerceAtLeast(1)
                val cellW = size.width / cols
                val cellH = size.height / rows
                for (y in 0 until rows) {
                    for (x in 0 until cols) {
                        if (matrix.get(x, y)) {
                            drawRect(
                                color = Color(0xFF171614),
                                topLeft = Offset(x * cellW, y * cellH),
                                size = Size(cellW + 0.4f, cellH + 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}
