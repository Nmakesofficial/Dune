package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GitHubBranchPolicy
import com.example.data.GitHubConnectorService
import com.example.model.ExternalConnectorsUiState
import com.example.model.GitHubRepoSummary
import com.example.model.WorkspaceConnector
import com.example.ui.theme.DuneTheme

/**
 * In-chat modal sheet prompting for a GitHub Personal Access Token (PAT) when the user asks to
 * connect GitHub or push code while disconnected. The token lives strictly in Compose `remember`
 * state and is cleared immediately on submit (never persisted or sent to the AI model).
 */
@Composable
fun GitHubPatConnectDialog(
    state: ExternalConnectorsUiState,
    isArabic: Boolean,
    onConnect: (token: String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val fontFamily = if (isArabic) fonts.arabic else fonts.latin

    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(enabled = !state.isBusy, onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 18.dp, vertical = 20.dp)
            .testTag("github_pat_dialog_backdrop"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(28.dp),
            color = colors.background,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ConnectorCircleBadge(
                        connector = WorkspaceConnector.GITHUB,
                        size = 42.dp,
                        ringColor = soft.hairline,
                        ringWidth = 0.8.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "ربط حساب GitHub" else "Connect GitHub",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = soft.inkPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                if (state.pendingGitHubProjectName != null) "لرفع «${state.pendingGitHubProjectName}» بأمان"
                                else "أدخل رمز الوصول الشخصي (PAT)"
                            } else {
                                if (state.pendingGitHubProjectName != null) "To push '${state.pendingGitHubProjectName}' safely"
                                else "Paste your Personal Access Token (PAT)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("github_pat_dialog_close")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (isArabic) "إغلاق" else "Close",
                            tint = soft.inkMuted
                        )
                    }
                }

                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp)
                        )
                        Text(
                            text = if (isArabic) {
                                "يُحفظ الرمز في الذاكرة المؤقتة فقط (لا يُكتب على الجهاز ولا يُرسل للذكاء الاصطناعي). يرفع Dune دائماً إلى فرع منفصل ولا يمس main إلا إذا طلبت ذلك صراحةً."
                            } else {
                                "Stored in memory only — never written to disk or sent to AI. Dune always pushes to a safe feature branch and protects main unless you explicitly ask."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = fontFamily,
                                lineHeight = 18.sp
                            ),
                            color = soft.inkMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isArabic) {
                                "الصلاحيات المطلوبة: Contents (قراءة وكتابة) + Metadata"
                            } else {
                                "Scopes: Contents (read/write) · classic 'repo' works too"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                            color = soft.inkMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = patInput,
                    onValueChange = { patInput = it },
                    singleLine = true,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    label = {
                        Text(
                            if (isArabic) "رمز الوصول الشخصي (PAT)" else "Personal Access Token",
                            fontFamily = fontFamily
                        )
                    },
                    placeholder = { Text("ghp_... or github_pat_...", fontFamily = FontFamily.Monospace) },
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showToken) {
                                    if (isArabic) "إخفاء الرمز" else "Hide token"
                                } else {
                                    if (isArabic) "إظهار الرمز" else "Show token"
                                },
                                tint = soft.inkMuted
                            )
                        }
                    },
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth().testTag("github_pat_dialog_input")
                )

                AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && patInput.trim().length >= 10,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_pat_dialog_connect"),
                    onClick = {
                        val token = patInput
                        patInput = ""
                        onConnect(token)
                    }
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = soft.primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (isArabic) "جارٍ التحقق..." else "Connecting...",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                            color = soft.primaryInk
                        )
                    } else {
                        Text(
                            text = if (isArabic) "اتصال واختيار المستودع" else "Connect GitHub",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                            color = if (patInput.trim().length >= 10) soft.primaryInk else soft.inkMuted
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-height smart target picker shown after first-time GitHub connection (or when switching repos).
 * Lets the user choose an existing repo or create a new one, and picks a safe feature branch
 * (never `main` unless explicitly enabled). Dune remembers the selection for future pushes.
 */
@Composable
fun GitHubTargetPickerSheet(
    state: ExternalConnectorsUiState,
    isArabic: Boolean,
    onLoadBranches: (fullName: String) -> Unit,
    onConfirmExisting: (fullName: String, branch: String, allowMain: Boolean) -> Unit,
    onConfirmNew: (name: String, description: String, isPrivate: Boolean, branch: String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val fontFamily = if (isArabic) fonts.arabic else fonts.latin

    var modeNew by rememberSaveable { mutableStateOf(state.gitHubRepos.isEmpty()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedRepoFullName by rememberSaveable(state.selectedGitHubRepoFullName) {
        mutableStateOf(
            state.selectedGitHubRepoFullName?.takeIf { full -> state.gitHubRepos.any { it.fullName == full } }
                ?: state.gitHubRepos.firstOrNull()?.fullName
                ?: ""
        )
    }

    val suggestedRepoName = remember(state.pendingGitHubProjectName) {
        state.pendingGitHubProjectName
            ?.let { GitHubConnectorService.sanitizeRepoName(it) }
            ?: "dune-project"
    }
    var newRepoName by rememberSaveable { mutableStateOf(suggestedRepoName) }
    var newRepoDesc by rememberSaveable { mutableStateOf("") }
    var newRepoPrivate by rememberSaveable { mutableStateOf(true) }

    val activeRepo = remember(selectedRepoFullName, state.gitHubRepos) {
        state.gitHubRepos.firstOrNull { it.fullName == selectedRepoFullName }
    }
    val defaultBranch = activeRepo?.defaultBranch?.ifBlank { "main" } ?: "main"

    val existingBranchNames = remember(state.gitHubBranches) {
        state.gitHubBranches.map { it.name }.toSet()
    }
    val suggestedBranch = remember(state.pendingGitHubProjectName, defaultBranch, existingBranchNames) {
        GitHubBranchPolicy.suggestNewBranchName(
            projectName = state.pendingGitHubProjectName ?: newRepoName.ifBlank { "feature" },
            existingBranches = existingBranchNames,
            defaultBranch = defaultBranch
        )
    }
    var branchInput by rememberSaveable {
        mutableStateOf(
            state.selectedGitHubBranch
                .takeIf { it.isNotBlank() && !GitHubBranchPolicy.isProtectedMainBranch(it, defaultBranch) }
                ?: suggestedBranch
        )
    }
    var allowMain by rememberSaveable { mutableStateOf(state.pendingGitHubAllowMain) }

    LaunchedEffect(selectedRepoFullName, modeNew) {
        if (!modeNew && selectedRepoFullName.isNotBlank()) {
            onLoadBranches(selectedRepoFullName)
        }
    }

    LaunchedEffect(allowMain, defaultBranch) {
        if (allowMain && GitHubBranchPolicy.isProtectedMainBranch(branchInput, defaultBranch)) {
            // Keep explicit main choice as entered.
        } else if (!allowMain && GitHubBranchPolicy.isProtectedMainBranch(branchInput, defaultBranch)) {
            branchInput = suggestedBranch
        }
    }

    val filteredRepos = remember(state.gitHubRepos, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) state.gitHubRepos
        else state.gitHubRepos.filter {
            it.fullName.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true) ||
                it.language.contains(q, ignoreCase = true)
        }
    }

    val branchTargetsMain = GitHubBranchPolicy.isProtectedMainBranch(branchInput, defaultBranch)
    val canSubmit = !state.isBusy && if (modeNew) {
        GitHubConnectorService.sanitizeRepoName(newRepoName) != null
    } else {
        activeRepo != null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("github_target_picker_sheet")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 8.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = !state.isBusy,
                    modifier = Modifier.align(Alignment.CenterStart).testTag("github_target_picker_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (isArabic) "رجوع" else "Back",
                        tint = soft.inkPrimary
                    )
                }
                Text(
                    text = if (isArabic) "وجهة رفع الكود" else "Where should code go?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = soft.inkPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
                if (state.isBusy) {
                    CircularProgressIndicator(
                        color = soft.inkPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 14.dp)
                            .size(18.dp)
                    )
                }
            }

            SoftPremiumDivider(insetStart = 0.dp)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "intro") {
                    Text(
                        text = if (isArabic) {
                            "اختر مستودعاً مرة واحدة وسيستخدمه Dune تلقائياً للرفعات القادمة. تُرفع الملفات دائماً إلى فرع منفصل لتفادي التعارض مع main."
                        } else {
                            "Pick once — Dune remembers this repo for future pushes. Code is pushed to a separate branch by default to keep main conflict-free."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = fontFamily,
                            lineHeight = 19.sp
                        ),
                        color = soft.inkMuted
                    )
                }

                // Mode Switch: Existing vs New repo
                item(key = "mode_pills") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SoftPremiumPill(
                            text = if (isArabic) "مستودع موجود (${state.gitHubRepos.size})" else "Existing (${state.gitHubRepos.size})",
                            selected = !modeNew,
                            fontFamily = fontFamily,
                            horizontalPadding = 16.dp,
                            verticalPadding = 10.dp,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("github_target_mode_existing"),
                            onClick = { modeNew = false }
                        )
                        SoftPremiumPill(
                            text = if (isArabic) "مستودع جديد" else "New repository",
                            selected = modeNew,
                            fontFamily = fontFamily,
                            horizontalPadding = 16.dp,
                            verticalPadding = 10.dp,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("github_target_mode_new"),
                            onClick = { modeNew = true }
                        )
                    }
                }

                if (modeNew) {
                    item(key = "new_repo_form") {
                        SoftPremiumCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = newRepoName,
                                onValueChange = { newRepoName = it },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(if (isArabic) "اسم المستودع" else "Repository name", fontFamily = fontFamily) },
                                colors = minimalFieldColors(soft),
                                modifier = Modifier.fillMaxWidth().testTag("github_target_new_name")
                            )
                            OutlinedTextField(
                                value = newRepoDesc,
                                onValueChange = { newRepoDesc = it },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(if (isArabic) "وصف (اختياري)" else "Description (optional)", fontFamily = fontFamily) },
                                colors = minimalFieldColors(soft),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftPremiumPill(
                                    text = if (isArabic) "خاص" else "Private",
                                    selected = newRepoPrivate,
                                    fontFamily = fontFamily,
                                    horizontalPadding = 14.dp,
                                    verticalPadding = 8.dp,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("github_target_private_pill"),
                                    onClick = { newRepoPrivate = true }
                                )
                                SoftPremiumPill(
                                    text = if (isArabic) "عام" else "Public",
                                    selected = !newRepoPrivate,
                                    fontFamily = fontFamily,
                                    horizontalPadding = 14.dp,
                                    verticalPadding = 8.dp,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("github_target_public_pill"),
                                    onClick = { newRepoPrivate = false }
                                )
                            }
                        }
                    }
                } else {
                    item(key = "repo_search") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = soft.inkMuted, modifier = Modifier.size(18.dp))
                            },
                            placeholder = {
                                Text(
                                    if (isArabic) "ابحث في مستودعاتك..." else "Filter repositories...",
                                    fontFamily = fontFamily
                                )
                            },
                            colors = minimalFieldColors(soft),
                            modifier = Modifier.fillMaxWidth().testTag("github_target_search")
                        )
                    }

                    if (filteredRepos.isEmpty()) {
                        item(key = "repo_empty") {
                            SoftPremiumCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 18.dp,
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Text(
                                    text = if (isArabic) "لا توجد مستودعات مطابقة. جرّب إنشاء مستودع جديد." else "No matching repositories. Switch to 'New repository' to create one.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                                    color = soft.inkMuted
                                )
                            }
                        }
                    } else {
                        itemsIndexed(filteredRepos, key = { _, r -> r.fullName }) { _, repo ->
                            PickerRepoRow(
                                repo = repo,
                                selected = repo.fullName == selectedRepoFullName,
                                fontFamily = fontFamily,
                                onSelect = {
                                    selectedRepoFullName = repo.fullName
                                    if (!allowMain && GitHubBranchPolicy.isProtectedMainBranch(branchInput, repo.defaultBranch)) {
                                        branchInput = GitHubBranchPolicy.suggestNewBranchName(
                                            projectName = state.pendingGitHubProjectName ?: repo.name,
                                            existingBranches = emptySet(),
                                            defaultBranch = repo.defaultBranch
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                // Branch Safety Card
                item(key = "branch_safety") {
                    SoftPremiumCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountTree,
                                contentDescription = null,
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isArabic) "فرع الرفع الآمن" else "Target branch",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = soft.inkPrimary
                            )
                        }

                        OutlinedTextField(
                            value = branchInput,
                            onValueChange = { branchInput = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = {
                                Text(
                                    if (isArabic) "اسم الفرع (يُنشأ تلقائياً إن لم يوجد)" else "Branch name (auto-created if new)",
                                    fontFamily = fontFamily
                                )
                            },
                            placeholder = { Text("dune/feature-name", fontFamily = FontFamily.Monospace) },
                            colors = minimalFieldColors(soft),
                            modifier = Modifier.fillMaxWidth().testTag("github_target_branch_input")
                        )

                        // Quick branch suggestion chips
                        val chipOptions = remember(suggestedBranch, state.gitHubBranches, defaultBranch, allowMain) {
                            val list = mutableListOf(suggestedBranch)
                            state.gitHubBranches
                                .map { it.name }
                                .filter { allowMain || !GitHubBranchPolicy.isProtectedMainBranch(it, defaultBranch) }
                                .forEach { if (it !in list && list.size < 8) list.add(it) }
                            list
                        }
                        if (chipOptions.isNotEmpty() && !modeNew) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                chipOptions.forEach { name ->
                                    SoftPremiumPill(
                                        text = name,
                                        selected = branchInput.trim() == name,
                                        fontFamily = FontFamily.Monospace,
                                        horizontalPadding = 12.dp,
                                        verticalPadding = 6.dp,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { branchInput = name }
                                    )
                                }
                            }
                        }

                        // Explicit opt-in toggle for main branch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Switch) { allowMain = !allowMain }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (allowMain) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = if (allowMain) Color(0xFFD97706) else soft.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isArabic) "السماح بالرفع المباشر إلى $defaultBranch" else "Allow direct push to '$defaultBranch'",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = fontFamily,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = soft.inkPrimary
                                )
                                Text(
                                    text = if (isArabic) {
                                        if (allowMain) "تحذير: سيُكتب مباشرةً على الفرع الرئيسي."
                                        else "مُعطّل لحماية الفرع الرئيسي ومنع التعارض."
                                    } else {
                                        if (allowMain) "Caution: commits directly to the default branch."
                                        else "Off by default to protect main from conflicts."
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                                    color = if (allowMain) Color(0xFFD97706) else soft.inkMuted
                                )
                            }
                            Switch(
                                checked = allowMain,
                                onCheckedChange = { allowMain = it },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = Color(0xFFD97706)
                                ),
                                modifier = Modifier.testTag("github_allow_main_switch")
                            )
                        }

                        if (!allowMain && branchTargetsMain) {
                            Text(
                                text = if (isArabic) {
                                    "سيحول Dune الرفع تلقائياً إلى فرع آمن '$suggestedBranch' بدلاً من '$defaultBranch'."
                                } else {
                                    "Dune will automatically route this push to safe branch '$suggestedBranch' instead of '$defaultBranch'."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                                color = soft.inkMuted
                            )
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    item(key = "error") {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Sticky Confirm Footer
            SoftPremiumDivider(insetStart = 0.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val safeBranch = if (allowMain) {
                    GitHubBranchPolicy.sanitizeBranchName(branchInput, defaultBranch)
                } else {
                    GitHubBranchPolicy.chooseTargetBranch(
                        projectName = state.pendingGitHubProjectName ?: newRepoName.ifBlank { "changes" },
                        defaultBranch = defaultBranch,
                        requestedBranch = branchInput,
                        allowMainBranch = false,
                        reuseExistingPreferred = true
                    )
                }
                SoftPremiumPrimaryButton(
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("github_target_confirm_button"),
                    onClick = {
                        if (modeNew) {
                            onConfirmNew(newRepoName, newRepoDesc, newRepoPrivate, safeBranch)
                        } else {
                            onConfirmExisting(selectedRepoFullName, safeBranch, allowMain)
                        }
                    }
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = soft.primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                    } else {
                        Icon(
                            imageVector = if (modeNew) Icons.Outlined.Add else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (canSubmit) soft.primaryInk else soft.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                    }
                    val label = when {
                        state.pendingGitHubPushMessageId != null && isArabic -> "حفظ ورفع إلى $safeBranch"
                        state.pendingGitHubPushMessageId != null -> "Save & Push to $safeBranch"
                        isArabic -> "حفظ الوجهة ($safeBranch)"
                        else -> "Save target ($safeBranch)"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (canSubmit) soft.primaryInk else soft.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerRepoRow(
    repo: GitHubRepoSummary,
    selected: Boolean,
    fontFamily: FontFamily,
    onSelect: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) soft.inkPrimary.copy(alpha = 0.08f) else colors.inputBg.copy(alpha = 0.55f))
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) soft.inkPrimary.copy(alpha = 0.45f) else soft.hairline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("github_picker_repo_${repo.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.FolderOpen,
            contentDescription = null,
            tint = if (selected) soft.inkPrimary else soft.inkMuted,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repo.fullName,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = soft.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(
                repo.language.takeIf { it.isNotBlank() },
                "default: ${repo.defaultBranch}",
                if (repo.isPrivate) "Private" else "Public"
            ).joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
            contentDescription = null,
            tint = soft.inkMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}
