package com.example.agent

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.ProgressInMotionCard
import com.example.ui.components.SoftPremiumPill
import com.example.ui.components.rememberSoftPremiumTokens
import com.example.ui.components.softPremiumSurface
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.TerminalOrange

/**
 * Full-screen Compose UI for Dune's autonomous project-building agent.
 * Shows plan tasks, live tool steps, unified diffs, pending delete approvals,
 * Stop / Resume / Undo / Export ZIP controls, and GitHub Actions target settings.
 * No live preview pane.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectAgentOverlay(
    state: AgentUiState,
    onClose: () -> Unit,
    onPromptChanged: (String) -> Unit,
    onStartBuild: () -> Unit,
    onResumeBuild: () -> Unit,
    onStopRun: () -> Unit,
    onNewWorkspace: () -> Unit,
    onUndo: () -> Unit,
    onExportZip: () -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onSelectTab: (Int) -> Unit,
    onGitHubTargetChanged: (owner: String, repo: String, branch: String) -> Unit,
    onReadFile: (String) -> String,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    var showGitHubConfig by remember { mutableStateOf(false) }
    var viewingFilePath by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(soft.sheetBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("project_agent_overlay")
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("agent_close_button")
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close agent", tint = soft.inkPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.projectName.ifBlank { "Project Agent" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = fonts.latin,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${state.phase.label} · ${state.stepCount}/${state.maxSteps} steps · ${state.tokensUsed / 1000}k/${state.maxTokens / 1000}k tok",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.8.sp),
                    color = soft.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onUndo,
                enabled = !state.isRunning && state.snapshots.isNotEmpty(),
                modifier = Modifier.testTag("agent_undo_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo last snapshot",
                    tint = if (!state.isRunning && state.snapshots.isNotEmpty()) soft.inkPrimary else soft.inkMuted.copy(alpha = 0.4f)
                )
            }
            IconButton(
                onClick = onExportZip,
                enabled = state.files.isNotEmpty(),
                modifier = Modifier.testTag("agent_export_zip_button")
            ) {
                Icon(
                    Icons.Outlined.FolderZip,
                    contentDescription = "Export ZIP",
                    tint = if (state.files.isNotEmpty()) soft.inkPrimary else soft.inkMuted.copy(alpha = 0.4f)
                )
            }
            IconButton(
                onClick = onNewWorkspace,
                enabled = !state.isRunning,
                modifier = Modifier.testTag("agent_new_workspace_button")
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = "New workspace",
                    tint = if (!state.isRunning) soft.inkPrimary else soft.inkMuted.copy(alpha = 0.4f)
                )
            }
        }

        // Prompt composer + primary Run / Stop / Resume controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.promptInput,
                onValueChange = onPromptChanged,
                enabled = !state.isRunning,
                placeholder = {
                    Text(
                        "One-line goal (e.g. Build a Kotlin CLI task manager with tests)",
                        fontFamily = fonts.latin,
                        fontSize = 13.sp
                    )
                },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_prompt_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isRunning) {
                    Button(
                        onClick = onStopRun,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("agent_stop_button")
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = onStartBuild,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("agent_build_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Build", fontWeight = FontWeight.SemiBold)
                    }
                    if (state.canResume) {
                        OutlinedButton(
                            onClick = onResumeBuild,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("agent_resume_button")
                        ) {
                            Text("Resume")
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                SoftPremiumPill(
                    text = if (state.gitHubRepo.isNotBlank()) {
                        "CI: ${state.gitHubRepo}"
                    } else if (state.isGitHubConnected) {
                        "Set CI repo"
                    } else {
                        "CI off"
                    },
                    fontFamily = fonts.mono,
                    selected = state.isGitHubConnected && state.gitHubRepo.isNotBlank(),
                    fontSize = 11.sp,
                    horizontalPadding = 10.dp,
                    verticalPadding = 6.dp,
                    onClick = { showGitHubConfig = !showGitHubConfig },
                    modifier = Modifier.testTag("agent_ci_config_toggle")
                )
            }

            AnimatedVisibility(visible = showGitHubConfig) {
                GitHubTargetConfigCard(
                    owner = state.gitHubOwner,
                    repo = state.gitHubRepo,
                    branch = state.gitHubBranch,
                    isConnected = state.isGitHubConnected,
                    onChanged = onGitHubTargetChanged
                )
            }

            // Delete approval banner
            state.pendingApproval?.let { req ->
                DeleteApprovalBanner(
                    request = req,
                    onApprove = { onResolveApproval(true) },
                    onDeny = { onResolveApproval(false) }
                )
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    color = Color(0xFFDC2626),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.latin),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFDC2626).copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            state.statusNote?.let { note ->
                Text(
                    text = note,
                    color = MomentumGreen,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.latin),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Section tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.selectedTab == 0,
                onClick = { onSelectTab(0) },
                label = { Text("Plan & Steps") },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("agent_tab_plan")
            )
            FilterChip(
                selected = state.selectedTab == 1,
                onClick = { onSelectTab(1) },
                label = { Text("Diffs (${state.diffs.size})") },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("agent_tab_diffs")
            )
            FilterChip(
                selected = state.selectedTab == 2,
                onClick = { onSelectTab(2) },
                label = { Text("Files (${state.files.size})") },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("agent_tab_files")
            )
        }

        Spacer(Modifier.height(6.dp))

        when (state.selectedTab) {
            0 -> PlanAndStepsTab(state = state)
            1 -> DiffsTab(diffs = state.diffs)
            2 -> FilesTab(files = state.files, onOpenFile = { viewingFilePath = it })
        }
    }

    viewingFilePath?.let { path ->
        val content = remember(path, state.diffs.size) { onReadFile(path) }
        ModalBottomSheet(
            onDismissRequest = { viewingFilePath = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = path,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = fonts.mono,
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Ltr
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = content.ifEmpty { "(empty file)" },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteApprovalBanner(
    request: AgentApprovalRequest,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val fonts = DuneTheme.fonts
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TerminalOrange.copy(alpha = 0.12f))
            .border(1.dp, TerminalOrange.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("agent_delete_approval_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = TerminalOrange)
            Text(
                text = "Approve deleting ${request.targetPath}?",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = fonts.latin, fontWeight = FontWeight.SemiBold)
            )
        }
        Text(
            text = request.reason,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.latin)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onDeny,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("agent_deny_delete_button")
            ) {
                Text("Deny")
            }
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("agent_approve_delete_button")
            ) {
                Text("Approve delete")
            }
        }
    }
}

@Composable
private fun GitHubTargetConfigCard(
    owner: String,
    repo: String,
    branch: String,
    isConnected: Boolean,
    onChanged: (String, String, String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .softPremiumSurface(soft, cornerRadius = 16.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isConnected) {
                "GitHub Actions target (pushes to safe non-main branch)"
            } else {
                "Connect GitHub in Connectors first to enable real remote checks."
            },
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.latin),
            color = soft.inkMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = owner,
                onValueChange = { onChanged(it, repo, branch) },
                label = { Text("Owner") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = repo,
                onValueChange = { onChanged(owner, it, branch) },
                label = { Text("Repo") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = branch,
            onValueChange = { onChanged(owner, repo, it) },
            label = { Text("Branch (optional, never main)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PlanAndStepsTab(state: AgentUiState) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val totalTasks = state.plan.size.coerceAtLeast(1)
    val doneTasks = state.plan.count { it.status == AgentTaskStatus.DONE }
    val fraction = if (state.plan.isEmpty()) 0f else doneTasks.toFloat() / totalTasks.toFloat()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.plan.isNotEmpty() || state.isRunning) {
            item {
                ProgressInMotionCard(
                    title = state.phase.label,
                    badgeText = "$doneTasks/${state.plan.size} tasks",
                    subtitleLabel = "Active goal",
                    subtitleText = state.activePrompt.ifBlank { "Waiting for prompt" },
                    progressFraction = fraction,
                    filledBars = (fraction * 10).toInt()
                )
            }
        }

        state.lastCheckResult?.let { check ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(soft, cornerRadius = 18.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (check.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = if (check.ok) MomentumGreen else TerminalOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Remote check: ${check.status.uppercase()}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = fonts.mono, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                            color = soft.inkPrimary
                        )
                    }
                    Text(
                        text = check.summary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.latin),
                        color = soft.inkMuted
                    )
                    check.errors.take(5).forEach { err ->
                        Text(
                            text = "• $err",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 11.sp),
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }
        }

        state.finalSummary?.let { summary ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(soft, cornerRadius = 18.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Summary & SPEC Review",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = soft.inkMuted
                    )
                }
            }
        }

        if (state.plan.isNotEmpty()) {
            item {
                Text(
                    text = "PLAN.md",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = fonts.mono, fontWeight = FontWeight.SemiBold),
                    color = soft.inkMuted
                )
            }
            items(state.plan, key = { it.id }) { task ->
                val dotColor = when (task.status) {
                    AgentTaskStatus.DONE -> MomentumGreen
                    AgentTaskStatus.IN_PROGRESS -> TerminalOrange
                    AgentTaskStatus.BLOCKED -> Color(0xFFDC2626)
                    AgentTaskStatus.PENDING -> soft.inkMuted.copy(alpha = 0.4f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(soft, cornerRadius = 14.dp, backgroundColor = soft.cardSurface, elevation = 0.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${task.id}: ${task.title}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = 13.5.sp),
                            color = soft.inkPrimary
                        )
                        if (task.notes.isNotBlank()) {
                            Text(
                                text = task.notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = soft.inkMuted
                            )
                        }
                    }
                    Text(
                        text = task.status.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.sp),
                        color = dotColor
                    )
                }
            }
        }

        if (state.steps.isNotEmpty()) {
            item {
                Text(
                    text = "Live tool steps",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = fonts.mono, fontWeight = FontWeight.SemiBold),
                    color = soft.inkMuted,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(state.steps.asReversed(), key = { "${it.index}_${it.timestampMillis}" }) { step ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(soft.cardSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "#${step.index}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                            color = soft.inkMuted
                        )
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (step.success) soft.inkPrimary else Color(0xFFDC2626),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (step.durationMs > 0L) {
                            Text(
                                text = "${step.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.sp),
                                color = soft.inkMuted
                            )
                        }
                    }
                    if (step.detail.isNotBlank()) {
                        Text(
                            text = step.detail,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.mono, fontSize = 11.sp),
                            color = soft.inkMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DiffsTab(diffs: List<AgentFileDiff>) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    if (diffs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No file diffs yet.", color = soft.inkMuted, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(diffs.asReversed(), key = { it.id }) { diff ->
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(soft, cornerRadius = 16.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = diff.path,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = fonts.mono, fontWeight = FontWeight.SemiBold),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "+${diff.addedLines} -${diff.removedLines}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                            color = MomentumGreen
                        )
                    }
                    HorizontalDivider(color = soft.inkMuted.copy(alpha = 0.16f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        diff.unifiedDiff.lineSequence().forEach { line ->
                            val bg = when {
                                line.startsWith("+") && !line.startsWith("+++") -> MomentumGreen.copy(alpha = 0.14f)
                                line.startsWith("-") && !line.startsWith("---") -> Color(0xFFDC2626).copy(alpha = 0.14f)
                                else -> Color.Transparent
                            }
                            val fg = when {
                                line.startsWith("+") && !line.startsWith("+++") -> MomentumGreen
                                line.startsWith("-") && !line.startsWith("---") -> Color(0xFFDC2626)
                                line.startsWith("@@") -> TerminalOrange
                                else -> soft.inkPrimary
                            }
                            Text(
                                text = line.ifEmpty { " " },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 11.sp,
                                    lineHeight = 15.5.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = fg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bg)
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun FilesTab(files: List<String>, onOpenFile: (String) -> Unit) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    if (files.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Workspace is empty.", color = soft.inkMuted, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(files, key = { it }) { rel ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(soft.cardSurface)
                    .clickable { onOpenFile(rel) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("agent_file_row_$rel"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = soft.inkMuted, modifier = Modifier.size(18.dp))
                Text(
                    text = rel,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.mono, textDirection = TextDirection.Ltr),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
