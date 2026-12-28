package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DevAgentProject
import com.example.model.LiveFileAction
import com.example.model.LiveThinkingProgress
import com.example.model.DevFileItem
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.TerminalOrange
import com.example.ui.theme.isDominantlyArabic

/**
 * Reusable sleek dark momentum progress card inspired by the user's "Progress in motion" visual:
 * circular pie icon, amber completion pill, and 10 vertical green segmented bars.
 * Used in both Dev Agent workspace cards and Settings Usage Limits.
 */
@Composable
fun ProgressInMotionCard(
    title: String,
    badgeText: String,
    subtitleLabel: String,
    subtitleText: String,
    progressFraction: Float,
    filledBars: Int,
    totalBars: Int = 10,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val clampedFrac = progressFraction.coerceIn(0f, 1f)
    val clampedBars = filledBars.coerceIn(0, totalBars)

    val titleIsAr = isDominantlyArabic(title)
    val badgeIsAr = isDominantlyArabic(badgeText)
    val subLabelIsAr = isDominantlyArabic(subtitleLabel)
    val subTextIsAr = isDominantlyArabic(subtitleText)

    SoftPremiumCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("progress_in_motion_card"),
        cornerRadius = 24.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        drawCircle(
                            color = soft.inkPrimary,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                        if (clampedFrac >= 0.99f) {
                            val check = Path().apply {
                                moveTo(size.width * 0.28f, size.height * 0.52f)
                                lineTo(size.width * 0.44f, size.height * 0.68f)
                                lineTo(size.width * 0.74f, size.height * 0.35f)
                            }
                            drawPath(
                                path = check,
                                color = soft.inkPrimary,
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        } else {
                            val inset = 2.6.dp.toPx()
                            drawArc(
                                color = soft.inkPrimary,
                                startAngle = -90f,
                                sweepAngle = 360f * clampedFrac.coerceAtLeast(0.12f),
                                useCenter = true,
                                topLeft = Offset(inset, inset),
                                size = androidx.compose.ui.geometry.Size(
                                    (size.width - inset * 2).coerceAtLeast(1f),
                                    (size.height - inset * 2).coerceAtLeast(1f)
                                )
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = if (titleIsAr) fonts.arabic else fonts.latin,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.8.sp,
                        letterSpacing = 0.sp,
                        textDirection = if (titleIsAr) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SoftPremiumPill(
                text = badgeText,
                fontFamily = if (badgeIsAr) fonts.arabic else fonts.latin,
                selected = true,
                fontSize = 11.sp,
                horizontalPadding = 12.dp,
                verticalPadding = 6.dp,
                textDirection = if (badgeIsAr) TextDirection.Rtl else TextDirection.Ltr
            )
        }

        SoftPremiumDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = subtitleLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (subLabelIsAr) fonts.arabic else fonts.latin,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.sp,
                        textDirection = if (subLabelIsAr) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = soft.inkMuted
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (subTextIsAr) fonts.arabic else fonts.latin,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = 0.sp,
                        textDirection = if (subTextIsAr) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(soft.subtleFill)
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until totalBars) {
                        Box(
                            modifier = Modifier
                                .width(5.5.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (i < clampedBars) soft.primaryBg else soft.subtleFillStrong)
                        )
                    }
                }
            }
        }
    }
}

private class FileTreeNode(
    val name: String,
    var fullPath: String? = null,
    val children: LinkedHashMap<String, FileTreeNode> = linkedMapOf()
)

private data class FlattenedTreeRow(
    val prefix: String,
    val name: String,
    val fullPath: String?,
    val isFolder: Boolean
)

private fun buildNestedTreeRows(files: List<DevFileItem>): List<FlattenedTreeRow> {
    val root = FileTreeNode(name = "")
    files.forEach { file ->
        val segments = file.path.split("/").filter { it.isNotBlank() }
        var current = root
        segments.forEachIndexed { idx, segment ->
            val node = current.children.getOrPut(segment) { FileTreeNode(name = segment) }
            if (idx == segments.lastIndex) {
                node.fullPath = file.path
            }
            current = node
        }
    }

    val rows = mutableListOf<FlattenedTreeRow>()
    fun walk(node: FileTreeNode, ancestorContinuations: List<Boolean>) {
        // Folders first, then files, preserving relative insertion order within each group
        val entries = node.children.values.sortedBy { it.children.isEmpty() }
        entries.forEachIndexed { idx, child ->
            val isLast = idx == entries.lastIndex
            val prefix = buildString {
                ancestorContinuations.forEach { hasNext ->
                    append(if (hasNext) "│   " else "    ")
                }
                append(if (isLast) "└── " else "├── ")
            }
            val isFolder = child.children.isNotEmpty()
            rows += FlattenedTreeRow(
                prefix = prefix,
                name = child.name,
                fullPath = child.fullPath,
                isFolder = isFolder
            )
            if (isFolder) {
                walk(child, ancestorContinuations + !isLast)
            }
        }
    }
    walk(root, emptyList())
    return rows
}

/**
 * True hierarchical monospace ASCII directory tree inspired by the user's
 * `snack-app / change directory` reference, strictly isolated in LTR so branch
 * connectors (`├──`, `│`, `└──`) never mirror in Arabic UI mode.
 */
@Composable
fun AsciiFileTreeView(
    projectName: String,
    files: List<DevFileItem>,
    selectedPath: String,
    onSelectFile: (String) -> Unit,
    touchedPaths: Set<String> = emptySet(),
    maxVisible: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val allRows = remember(files) { buildNestedTreeRows(files) }
    val visibleRows = remember(allRows, maxVisible) { allRows.take(maxVisible) }
    val hiddenCount = (allRows.size - visibleRows.size).coerceAtLeast(0)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 22.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.cardShadow
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$projectName /",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fonts.mono,
                        fontSize = 11.5.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    maxLines = 1,
                    softWrap = false,
                    color = soft.inkMuted
                )
                Text(
                    text = "files",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fonts.mono,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDirection = TextDirection.Ltr
                    ),
                    maxLines = 1,
                    softWrap = false,
                    color = soft.inkPrimary
                )
            }
            SoftPremiumDivider(modifier = Modifier.padding(vertical = 8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    visibleRows.forEach { row ->
                        val isSelected = row.fullPath != null && row.fullPath == selectedPath
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (row.fullPath != null) {
                                        Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable(role = Role.Button) { onSelectFile(row.fullPath) }
                                            .testTag("dev_tree_file_${row.fullPath}")
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(vertical = 2.5.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.prefix,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 11.8.sp,
                                    lineHeight = 18.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                maxLines = 1,
                                softWrap = false,
                                color = soft.inkMuted.copy(alpha = 0.6f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (isSelected) soft.primaryBg else Color.Transparent)
                                    .padding(horizontal = if (isSelected) 6.dp else 0.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = row.name,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = fonts.mono,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = when {
                                            isSelected -> FontWeight.SemiBold
                                            row.isFolder -> FontWeight.Medium
                                            else -> FontWeight.Normal
                                        },
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = when {
                                        isSelected -> soft.primaryInk
                                        row.isFolder -> soft.inkSecondary
                                        else -> soft.inkPrimary
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (!isSelected && row.fullPath != null && row.fullPath in touchedPaths) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(soft.inkPrimary.copy(alpha = 0.6f))
                                )
                            }
                        }
                    }
                    if (hiddenCount > 0) {
                        Text(
                            text = "└── +$hiddenCount more entries…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 11.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = soft.inkMuted,
                            modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                        )
                    }
                }
            }

            SoftPremiumDivider(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            Text(
                text = "TAP open · EDIT modify · ZIP export",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fonts.mono,
                    fontSize = 10.sp,
                    textDirection = TextDirection.Ltr
                ),
                color = soft.inkMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Minimal, borderless inline status trail showing where the coding agent is editing in real time
 * (e.g., pulsing dot `Editing Home.tsx…` -> `Editing index.ts…`), collapsing to a crisp single
 * expandable summary line (`Edited 2 files · Home.tsx, index.ts`) once streaming completes.
 */
@Composable
fun DevAgentLiveEditStrip(
    activeStep: String?,
    completedSteps: List<String>,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    if (activeStep == null && completedSteps.isEmpty()) return
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isLive = activeStep != null
    var expanded by rememberSaveable { mutableStateOf(false) }

    val pulseAlpha = if (isLive) {
        val transition = rememberInfiniteTransition(label = "agent_edit_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(560, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "agent_dot_alpha"
        )
        anim
    } else {
        1f
    }

    val touchedFileLabels = remember(completedSteps) {
        completedSteps.mapNotNull { step ->
            when {
                step.startsWith("Editing ") -> step.removePrefix("Editing ").trim()
                step.startsWith("Creating ") -> step.removePrefix("Creating ").trim()
                else -> null
            }
        }.distinct()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dev_live_edit_strip"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isLive) {
            // Show completed steps quietly above the live active file edit
            completedSteps.takeLast(4).forEach { done ->
                AgentEditStepLine(
                    label = done,
                    isActive = false,
                    dotAlpha = 0.8f
                )
            }
            activeStep?.let { current ->
                AgentEditStepLine(
                    label = "$current…",
                    isActive = true,
                    dotAlpha = pulseAlpha
                )
            }
        } else {
            val uiFont = if (isArabic) fonts.arabic else fonts.latin
            val filePreview = touchedFileLabels.take(2).joinToString(", ")
            val overflow = (touchedFileLabels.size - 2).coerceAtLeast(0)
            val summaryTitle = if (touchedFileLabels.isNotEmpty()) {
                if (isArabic) {
                    "تم تعديل ${touchedFileLabels.size} ملفات"
                } else {
                    "Edited ${touchedFileLabels.size} file${if (touchedFileLabels.size == 1) "" else "s"}"
                }
            } else {
                if (isArabic) "${completedSteps.size} خطوات مكتملة" else "${completedSteps.size} steps completed"
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(vertical = 4.dp)
                    .testTag("dev_edit_summary_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MomentumGreen,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = summaryTitle,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted,
                    maxLines = 1,
                    softWrap = false
                )
                if (filePreview.isNotEmpty()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = if (overflow > 0) "· $filePreview +$overflow" else "· $filePreview",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 11.2.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = colors.muted.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.muted.copy(alpha = 0.65f),
                    modifier = Modifier.size(15.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(140)) + expandVertically(),
                exit = fadeOut(tween(110)) + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    completedSteps.forEach { step ->
                        AgentEditStepLine(
                            label = step,
                            isActive = false,
                            dotAlpha = 0.7f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentEditStepLine(
    label: String,
    isActive: Boolean,
    dotAlpha: Float
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val splitIdx = label.indexOf(' ')
    val verb = if (splitIdx > 0) label.substring(0, splitIdx) else label
    val target = if (splitIdx > 0) label.substring(splitIdx + 1) else ""

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 1.5.dp)
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TerminalOrange.copy(alpha = dotAlpha))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MomentumGreen.copy(alpha = dotAlpha),
                    modifier = Modifier.size(11.5.dp)
                )
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontFamily = fonts.latin,
                            color = if (isActive) colors.headingInk else colors.muted.copy(alpha = 0.78f),
                            fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
                        )
                    ) {
                        append(verb)
                    }
                    if (target.isNotEmpty()) {
                        append(" ")
                        withStyle(
                            SpanStyle(
                                fontFamily = fonts.mono,
                                color = if (isActive) TerminalOrange else colors.bodyInk.copy(alpha = 0.72f),
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                            )
                        ) {
                            append(target)
                        }
                    }
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    textDirection = TextDirection.Ltr
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Simple, elegant, borderless single-line `Open IDE` action at the end of a coding message.
 * Intentionally NOT a card — just a crisp hairline and a serene tappable row.
 */
@Composable
fun OpenIdeInlineLine(
    project: DevAgentProject,
    onClick: () -> Unit,
    isArabic: Boolean,
    onSyncToDrive: (() -> Unit)? = null,
    onOpenColabUrl: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val hasPython = remember(project.files, project.stackLabel) {
        project.stackLabel.contains("python", ignoreCase = true) ||
            project.files.any {
                it.path.endsWith(".py", ignoreCase = true) || it.path.endsWith(".ipynb", ignoreCase = true)
            }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = colors.inputBorder.copy(alpha = if (colors.isDark) 0.24f else 0.36f),
            thickness = 0.6.dp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 2.dp)
                .testTag("dev_open_ide_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = colors.accentSand,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (isArabic) "عرض الكود" else "View code",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.headingInk,
                    maxLines = 1,
                    softWrap = false
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "· ${project.stackLabel} · ${project.files.size} ${if (project.files.size == 1) "file" else "files"}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = colors.muted.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.82f),
                modifier = Modifier.size(16.dp)
            )
        }

        if (onSyncToDrive != null || project.colabUrl != null || hasPython) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (project.driveFolderUrl != null) {
                    SoftPremiumPill(
                        text = if (isArabic) "محفوظ في Drive ✓" else "In Google Drive ✓",
                        fontFamily = uiFont,
                        selected = true,
                        fontSize = 11.sp,
                        horizontalPadding = 10.dp,
                        verticalPadding = 5.dp,
                        onClick = { onOpenColabUrl?.invoke(project.driveFolderUrl) ?: onClick() },
                        modifier = Modifier.testTag("inline_drive_synced_pill")
                    )
                } else if (onSyncToDrive != null) {
                    SoftPremiumPill(
                        text = if (isArabic) "حفظ في Google Drive" else "Save to Google Drive",
                        fontFamily = uiFont,
                        selected = false,
                        fontSize = 11.sp,
                        horizontalPadding = 10.dp,
                        verticalPadding = 5.dp,
                        onClick = onSyncToDrive,
                        modifier = Modifier.testTag("inline_drive_sync_pill")
                    )
                }

                if (project.colabUrl != null && onOpenColabUrl != null) {
                    SoftPremiumPill(
                        text = if (isArabic) "فتح في Colab" else "Open in Colab",
                        fontFamily = uiFont,
                        selected = false,
                        fontSize = 11.sp,
                        horizontalPadding = 10.dp,
                        verticalPadding = 5.dp,
                        onClick = { onOpenColabUrl(project.colabUrl) },
                        modifier = Modifier.testTag("inline_open_colab_pill")
                    )
                } else if (hasPython) {
                    SoftPremiumPill(
                        text = if (isArabic) "تشغيل عبر Colab MCP" else "Run on Colab MCP",
                        fontFamily = uiFont,
                        selected = project.lastExecutionOutput != null,
                        fontSize = 11.sp,
                        horizontalPadding = 10.dp,
                        verticalPadding = 5.dp,
                        onClick = onClick,
                        modifier = Modifier.testTag("inline_colab_mcp_pill")
                    )
                }
            }
        }
    }
}

/**
 * Compact live step-by-step progress card shown while Thinking Mode, Agent Mode, or ZIP reading
 * is active. Displays a pulsing dot, the current thinking/file action, optional file badges
 * (Read / Unzip / Create / Modify / ZIP), and expands smoothly on tap. Collapses into the
 * standard [CollapsibleThinkingBar] once the response finishes.
 */
@Composable
fun LiveThinkingProgressCard(
    progress: LiveThinkingProgress,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val headlineIsAr = isDominantlyArabic(progress.headline) ||
        (isArabic && progress.headline.none { it in 'A'..'Z' || it in 'a'..'z' })
    val uiFont = if (headlineIsAr) fonts.arabic else fonts.latin
    val dir = if (headlineIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (headlineIsAr) TextDirection.Rtl else TextDirection.Ltr
    var expanded by rememberSaveable { mutableStateOf(false) }

    val transition = rememberInfiniteTransition(label = "live_thinking_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_thinking_dot"
    )

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 16.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = if (soft.isDark) 0.dp else 3.dp
                )
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("live_thinking_progress_card"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            (if (progress.isAgentMode) MomentumGreen else colors.accentSand)
                                .copy(alpha = pulseAlpha)
                        )
                )
                Text(
                    text = progress.headline,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontSize = 12.6.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        textDirection = textDir
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (progress.steps.size > 1) {
                    SoftPremiumPill(
                        text = "${progress.steps.size}",
                        fontFamily = fonts.mono,
                        fontSize = 10.5.sp,
                        horizontalPadding = 7.dp,
                        verticalPadding = 2.dp,
                        textDirection = TextDirection.Ltr
                    )
                }
                DisclosureTriangleIcon(
                    tint = soft.inkSecondary,
                    expanded = expanded,
                    modifier = Modifier.size(9.dp)
                )
            }

            if (progress.recentFiles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    progress.recentFiles.takeLast(5).forEach { fileActivity ->
                        val isCurrent = progress.activeFile?.path == fileActivity.path &&
                            progress.activeFile.action == fileActivity.action
                        val actionLabel = when (fileActivity.action) {
                            LiveFileAction.READ -> if (isArabic) "قراءة" else "Read"
                            LiveFileAction.UNZIP -> if (isArabic) "فك" else "Unzip"
                            LiveFileAction.CREATE -> if (isArabic) "إنشاء" else "Create"
                            LiveFileAction.MODIFY -> if (isArabic) "تعديل" else "Modify"
                            LiveFileAction.ZIP -> if (isArabic) "ضغط" else "ZIP"
                        }
                        val shortName = fileActivity.path.substringAfterLast('/')
                        val pillText = "$actionLabel · $shortName"
                        SoftPremiumPill(
                            text = pillText,
                            fontFamily = fonts.mono,
                            selected = isCurrent,
                            fontSize = 10.5.sp,
                            horizontalPadding = 8.dp,
                            verticalPadding = 3.dp,
                            textDirection = TextDirection.Ltr
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded && progress.steps.isNotEmpty(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoftPremiumDivider()
                    Spacer(modifier = Modifier.height(1.dp))
                    progress.steps.forEachIndexed { idx, step ->
                        val stepIsAr = isDominantlyArabic(step)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "%02d", idx + 1),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkSecondary.copy(alpha = 0.7f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (stepIsAr) fonts.arabic else fonts.latin,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    textDirection = if (stepIsAr) TextDirection.Rtl else TextDirection.Ltr
                                ),
                                color = if (idx == progress.steps.lastIndex) soft.inkPrimary else soft.inkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

