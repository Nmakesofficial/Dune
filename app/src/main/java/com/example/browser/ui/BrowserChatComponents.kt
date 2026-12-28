package com.example.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.models.BrowserActivityState
import com.example.browser.models.WebSource
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.appStringResource as stringResource

/**
 * Lightweight inline activity indicator displayed while the AI is searching, opening,
 * reading, comparing sources, or preparing an answer, with a quick Cancel control.
 */
@Composable
fun BrowserActivityIndicator(
    activity: BrowserActivityState,
    isArabic: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("browser_activity_indicator"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(colors.inputBg)
                .border(0.8.dp, colors.inputBorder, RoundedCornerShape(18.dp))
                .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                color = colors.accentSand,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = activity.displayLabel(isArabic),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (isArabic) fonts.arabic else fonts.latin,
                    fontSize = 12.2.sp
                ),
                color = colors.bodyInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("browser_activity_cancel")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.browser_cancel_research_cd),
                    tint = colors.muted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Compact horizontal Sources strip placed cleanly beneath grounded AI responses.
 * Tapping any source opens the original URL inside the internal browser.
 */
@Composable
fun WebSourcesStrip(
    sources: List<WebSource>,
    isArabic: Boolean,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (sources.isEmpty()) return
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .testTag("web_sources_strip"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = colors.accentSand,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.browser_sources_header, sources.size),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = if (isArabic) fonts.arabic else fonts.latin,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp
                ),
                color = colors.muted
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sources.forEach { source ->
                Column(
                    modifier = Modifier
                        .widthIn(min = 148.dp, max = 216.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.inputBg)
                        .border(0.8.dp, colors.inputBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenSource(source.url) }
                        .padding(horizontal = 11.dp, vertical = 9.dp)
                        .testTag("web_source_chip_${source.index}"),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(colors.accentSand.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = source.index.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.latin,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.accentSand
                            )
                        }
                        Text(
                            text = source.siteName.ifBlank { source.url },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.latin,
                                fontSize = 11.sp
                            ),
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = colors.muted.copy(alpha = 0.7f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = source.title.ifBlank { source.siteName },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (isArabic) fonts.arabic else fonts.latin,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.headingInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    source.publishedDate?.let { date ->
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.latin,
                                fontSize = 10.sp
                            ),
                            color = colors.muted.copy(alpha = 0.75f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.size(2.dp))
    }
}
