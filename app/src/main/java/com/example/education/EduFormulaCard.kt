package com.example.education

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.rememberSoftPremiumTokens
import com.example.ui.components.softPremiumSurface
import com.example.ui.theme.DuneTheme
import kotlinx.coroutines.delay

/**
 * Editorial soft-premium card for display math, physics, and chemistry formulas (`$$...$$`,
 * `\[...\]`, ```math/```chem blocks, and standalone chemical reactions).
 * Renders true stacked fractions, superscripts/subscripts via [BaselineShift], and a copy action.
 */
@Composable
fun EduFormulaCard(
    rawFormula: String,
    onCopy: (String) -> Unit,
    isArabicContext: Boolean = false,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val kind = remember(rawFormula) { EduRichFormatter.classifyFormula(rawFormula) }
    val parts = remember(rawFormula) { EduRichFormatter.parseDisplayFormulaParts(rawFormula) }
    val copyText = remember(rawFormula) { EduRichFormatter.formatExpressionUnicode(rawFormula) }
    var copied by remember(rawFormula) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400L)
            copied = false
        }
    }

    val accentColor = when (kind) {
        EduRichFormatter.FormulaKind.CHEMISTRY -> if (colors.isDark) Color(0xFF7FD1B9) else Color(0xFF1F7A61)
        EduRichFormatter.FormulaKind.PHYSICS -> if (colors.isDark) Color(0xFF9EC5F8) else Color(0xFF285EA8)
        EduRichFormatter.FormulaKind.MATH -> colors.accentSand
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 18.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.smallShadow
                )
                .border(0.6.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                .testTag("edu_formula_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentColor.copy(alpha = if (colors.isDark) 0.10f else 0.08f))
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isArabicContext) kind.labelAr else kind.labelEn.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (isArabicContext) fonts.arabic else fonts.mono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = if (isArabicContext) 0.sp else 0.8.sp
                    ),
                    color = accentColor
                )
                IconButton(
                    onClick = {
                        onCopy(copyText)
                        copied = true
                    }
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = if (isArabicContext) "نسخ المعادلة" else "Copy formula",
                        tint = if (copied) accentColor else colors.muted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    parts.forEach { part ->
                        when (part) {
                            is EduRichFormatter.FormulaPart.Text -> {
                                val annotated = remember(part.value) {
                                    EduRichFormatter.buildRichMathAnnotatedString(part.value, scriptFontSize = 12.5.sp)
                                }
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 19.sp,
                                        lineHeight = 26.sp,
                                        letterSpacing = 0.2.sp
                                    ),
                                    color = colors.headingInk,
                                    softWrap = false
                                )
                            }
                            is EduRichFormatter.FormulaPart.Fraction -> {
                                val numAnnotated = remember(part.numerator) {
                                    EduRichFormatter.buildRichMathAnnotatedString(part.numerator, scriptFontSize = 11.sp)
                                }
                                val denAnnotated = remember(part.denominator) {
                                    EduRichFormatter.buildRichMathAnnotatedString(part.denominator, scriptFontSize = 11.sp)
                                }
                                Column(
                                    modifier = Modifier
                                        .width(IntrinsicSize.Max)
                                        .padding(horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = numAnnotated,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = FontFamily.Serif,
                                            fontSize = 16.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = colors.headingInk,
                                        textAlign = TextAlign.Center,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.2.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(colors.headingInk.copy(alpha = 0.78f))
                                    )
                                    Text(
                                        text = denAnnotated,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = FontFamily.Serif,
                                            fontSize = 16.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = colors.headingInk,
                                        textAlign = TextAlign.Center,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
