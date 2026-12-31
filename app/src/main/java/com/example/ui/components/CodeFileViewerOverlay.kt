package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.TerminalOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ViewerMenu { NONE, DOWNLOAD, SHARE }

/**
 * Clean, distraction-free full-screen file & code viewer inspired by minimal gallery viewers:
 * - Floating top bar with 4 circular pill icons (`X`, `↓`, `↑`, `✎`) and a rounded filename pill.
 * - Edge-to-edge swipeable read-only syntax-highlighted code canvas (`HorizontalPager`), with
 *   optional one-tap inline live editing.
 * - Compact floating bottom counter pill (`1 of 7`) — tapping either the filename pill or the
 *   bottom counter opens a sleek file switcher sheet with per-file download and full ZIP export.
 * - Zero terminal / console / preview clutter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevAgentFullScreenIde(
    project: DevAgentProject,
    isSyncingDrive: Boolean = false,
    isRunningColab: Boolean = false,
    colabAccelerator: String = "CPU",
    onToggleColabAccelerator: () -> Unit = {},
    onSyncToDrive: () -> Unit = {},
    isGitHubConnected: Boolean = false,
    isPushingGitHub: Boolean = false,
    onPushToGitHub: () -> Unit = {},
    onOpenAgentBuilder: () -> Unit = {},
    onRunColabMcp: (DevFileItem) -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    onSelectFile: (String) -> Unit,
    onUpdateFile: (path: String, newContent: String) -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCode: (fileName: String, content: String) -> Unit,
    onDownloadZip: () -> Unit,
    onDownloadFile: (DevFileItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isDark = colors.isDark
    val isArabic = project.isArabic
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val files = project.files
    val initialIndex = remember(project.id) {
        files.indexOfFirst { it.path == project.selectedFilePath }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (files.size - 1).coerceAtLeast(0)),
        pageCount = { files.size.coerceAtLeast(1) }
    )

    var isEditing by remember(project.id) { mutableStateOf(false) }
    var activeMenu by remember(project.id) { mutableStateOf(ViewerMenu.NONE) }
    var isFilesSheetOpen by remember(project.id) { mutableStateOf(false) }
    var isOutputPanelOpen by remember(project.id) { mutableStateOf(false) }
    var feedbackLabel by remember(project.id) { mutableStateOf<String?>(null) }
    var locallyEditedPaths by remember(project.id) { mutableStateOf(emptySet<String>()) }
    val touchedSet = remember(project.touchedFilePaths, locallyEditedPaths) {
        project.touchedFilePaths.toSet() + locallyEditedPaths
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (files.size - 1).coerceAtLeast(0))
    val activeFile = files.getOrNull(currentIndex)
    val activeFileName = activeFile?.path?.substringAfterLast('/') ?: project.projectName
    val activeLangTag = remember(activeFile?.path, activeFile?.language) {
        activeFile?.let {
            formatLanguageBadge(com.example.data.GeminiSchemas.inferLanguageFromPath(it.path, it.language))
        }.orEmpty()
    }
    val isPythonProject = remember(project.stackLabel, files, activeFile) {
        project.stackLabel.contains("python", ignoreCase = true) ||
            activeFile?.path?.endsWith(".py", ignoreCase = true) == true ||
            activeFile?.path?.endsWith(".ipynb", ignoreCase = true) == true ||
            files.any { it.path.endsWith(".py", ignoreCase = true) || it.path.endsWith(".ipynb", ignoreCase = true) }
    }
    val hasColabOutput = !project.lastExecutionOutput.isNullOrBlank() || !project.lastExecutionError.isNullOrBlank()

    // Keep ViewModel selectedFilePath synced when swiping between files
    LaunchedEffect(pagerState.settledPage, files.size) {
        val settled = files.getOrNull(pagerState.settledPage)
        if (settled != null && settled.path != project.selectedFilePath) {
            onSelectFile(settled.path)
        }
    }

    // Automatically open output drawer whenever a new Colab MCP execution finishes
    LaunchedEffect(project.lastExecutedAtMillis) {
        if (project.lastExecutedAtMillis != null && hasColabOutput) {
            isOutputPanelOpen = true
        }
    }

    // Clear transient pill feedback
    LaunchedEffect(feedbackLabel) {
        if (feedbackLabel != null) {
            delay(1600L)
            feedbackLabel = null
        }
    }

    BackHandler {
        when {
            activeMenu != ViewerMenu.NONE -> activeMenu = ViewerMenu.NONE
            isFilesSheetOpen -> isFilesSheetOpen = false
            isOutputPanelOpen -> isOutputPanelOpen = false
            isEditing -> {
                focusManager.clearFocus()
                isEditing = false
            }
            else -> onClose()
        }
    }

    // Surface palette: pure black in dark/OLED themes matching reference; crisp canvas in light theme
    val canvasBg = if (isDark) Color(0xFF000000) else colors.background
    val pillBg = if (isDark) Color(0xFF1A1A1A) else colors.surfaceHigh
    val pillBorder = if (isDark) Color(0xFF2B2B2B) else colors.inputBorder.copy(alpha = 0.65f)
    val counterBg = if (isDark) Color(0xFF141414) else colors.surfaceHigh
    val iconInk = if (isDark) Color(0xFFF5F5F5) else colors.headingInk
    val mutedInk = if (isDark) Color(0xFF8A8A8A) else colors.muted
    val lineNumInk = if (isDark) Color(0xFF474747) else colors.muted.copy(alpha = 0.52f)
    val menuBg = if (isDark) Color(0xFF19191B) else colors.surface
    val editActiveBg by animateColorAsState(
        targetValue = if (isEditing) (if (isDark) Color(0xFFF5F5F5) else colors.headingInk) else pillBg,
        animationSpec = tween(180),
        label = "edit_circle_bg"
    )
    val editActiveInk by animateColorAsState(
        targetValue = if (isEditing) (if (isDark) Color(0xFF0A0A0A) else colors.background) else iconInk,
        animationSpec = tween(180),
        label = "edit_circle_ink"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .imePadding()
            .testTag("dev_agent_fullscreen_ide")
    ) {
        // 1) Edge-to-edge swipeable code canvas
        if (files.isEmpty()) {
            EmptyViewerCanvas(
                pillBg = pillBg,
                mutedInk = mutedInk,
                label = if (isArabic) "لا توجد ملفات للعرض" else "No files to display",
                uiFont = uiFont
            )
        } else {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isEditing && activeMenu == ViewerMenu.NONE,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val file = files[page]
                    val isCurrentEdit = isEditing && page == currentIndex
                    if (isCurrentEdit) {
                        EditableCodePage(
                            file = file,
                            textColor = if (isDark) Color(0xFFF0EFEA) else colors.headingInk,
                            mutedInk = mutedInk,
                            cursorColor = if (isDark) TerminalOrange else colors.accentSand,
                            onUpdate = { updated ->
                                locallyEditedPaths = locallyEditedPaths + file.path
                                onUpdateFile(file.path, updated)
                            }
                        )
                    } else {
                        ReadOnlyCodePage(
                            file = file,
                            isDark = isDark,
                            lineNumInk = lineNumInk,
                            mutedInk = mutedInk,
                            isTouched = file.path in touchedSet
                        )
                    }
                }
            }
        }

        // 2) Subtle top & bottom fade scrims behind floating controls
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .height(132.dp)
                .background(
                    Brush.verticalGradient(
                        0f to canvasBg,
                        0.72f to canvasBg.copy(alpha = 0.94f),
                        1f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(74.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.5f to canvasBg.copy(alpha = 0.86f),
                        1f to canvasBg
                    )
                )
        )

        // 3) Scrim to dismiss open top dropdown menus on outside tap
        if (activeMenu != ViewerMenu.NONE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { activeMenu = ViewerMenu.NONE }
            )
        }

        // 4) Top floating action bar: [X] [↓] [↑] [✎]  [filename.tsx]
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ViewerCircleButton(
                        background = pillBg,
                        border = pillBorder,
                        description = if (isArabic) "إغلاق" else "Close viewer",
                        tag = "dev_ide_close_button",
                        onClick = {
                            activeMenu = ViewerMenu.NONE
                            focusManager.clearFocus()
                            onClose()
                        }
                    ) {
                        ThinCloseIcon(tint = iconInk, modifier = Modifier.size(18.dp))
                    }

                    ViewerCircleButton(
                        background = pillBg,
                        border = if (activeMenu == ViewerMenu.DOWNLOAD) iconInk.copy(alpha = 0.35f) else pillBorder,
                        description = if (isArabic) "تنزيل" else "Download file or ZIP",
                        tag = "dev_ide_download_button",
                        enabled = activeFile != null,
                        onClick = {
                            activeMenu = if (activeMenu == ViewerMenu.DOWNLOAD) ViewerMenu.NONE else ViewerMenu.DOWNLOAD
                        }
                    ) {
                        ThinDownloadIcon(tint = iconInk, modifier = Modifier.size(19.dp))
                    }

                    ViewerCircleButton(
                        background = pillBg,
                        border = if (activeMenu == ViewerMenu.SHARE) iconInk.copy(alpha = 0.35f) else pillBorder,
                        description = if (isArabic) "مشاركة أو نسخ" else "Share or copy code",
                        tag = "dev_ide_share_button",
                        enabled = activeFile != null,
                        onClick = {
                            activeMenu = if (activeMenu == ViewerMenu.SHARE) ViewerMenu.NONE else ViewerMenu.SHARE
                        }
                    ) {
                        ThinShareIcon(tint = iconInk, modifier = Modifier.size(18.5.dp))
                    }

                    ViewerCircleButton(
                        background = editActiveBg,
                        border = if (isEditing) Color.Transparent else pillBorder,
                        description = if (isEditing) {
                            if (isArabic) "إنهاء التعديل" else "Done editing"
                        } else {
                            if (isArabic) "تعديل الملف" else "Edit file"
                        },
                        tag = "dev_ide_edit_button",
                        enabled = activeFile != null,
                        onClick = {
                            activeMenu = ViewerMenu.NONE
                            if (isEditing) {
                                focusManager.clearFocus()
                                isEditing = false
                                feedbackLabel = if (isArabic) "تم الحفظ" else "Saved"
                            } else {
                                isEditing = true
                            }
                        }
                    ) {
                        if (isEditing) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = editActiveInk,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            ThinEditIcon(tint = editActiveInk, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // Filename pill — taps open the clean file switcher sheet
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(0.6.dp, pillBorder, CircleShape)
                            .clickable(role = Role.Button, enabled = files.isNotEmpty()) {
                                activeMenu = ViewerMenu.NONE
                                focusManager.clearFocus()
                                isFilesSheetOpen = true
                            }
                            .padding(horizontal = 16.dp)
                            .testTag("dev_ide_file_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeFile != null && activeFile.path in touchedSet) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MomentumGreen)
                                )
                            }
                            Text(
                                text = activeFileName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = fonts.latin,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    letterSpacing = (-0.2).sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = iconInk,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeLangTag.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isDark) Color(0xFF2B2B2E) else colors.inputBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = activeLangTag,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.mono,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 9.5.sp,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        color = if (isDark) Color(0xFFD6A76F) else colors.accentSand,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Cloud Workspace Strip: Google Drive sync + Google Colab MCP execution & Open in Colab
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val driveSynced = project.driveFolderId != null
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(
                                if (driveSynced) MomentumGreen.copy(alpha = if (isDark) 0.22f else 0.14f)
                                else pillBg
                            )
                            .border(
                                0.6.dp,
                                if (driveSynced) MomentumGreen.copy(alpha = 0.55f) else pillBorder,
                                CircleShape
                            )
                            .clickable(enabled = !isSyncingDrive, role = Role.Button, onClick = onSyncToDrive)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("dev_ide_drive_sync_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSyncingDrive) {
                            CircularProgressIndicator(
                                strokeWidth = 1.8.dp,
                                color = iconInk,
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (driveSynced) Icons.Rounded.Check else Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = if (driveSynced) MomentumGreen else iconInk,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = when {
                                isSyncingDrive -> if (isArabic) "جارٍ الحفظ..." else "Syncing..."
                                driveSynced -> if (isArabic) "Drive ✓" else "Drive ✓"
                                else -> if (isArabic) "حفظ في Drive" else "Save to Drive"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = if (driveSynced) MomentumGreen else iconInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isGitHubConnected) (if (isDark) Color(0xFF24292F) else Color(0xFF1F2328).copy(alpha = 0.08f))
                                else pillBg
                            )
                            .border(
                                0.6.dp,
                                if (isGitHubConnected) iconInk.copy(alpha = 0.35f) else pillBorder,
                                CircleShape
                            )
                            .clickable(enabled = !isPushingGitHub, role = Role.Button, onClick = onPushToGitHub)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("dev_ide_github_push_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isPushingGitHub) {
                            CircularProgressIndicator(
                                strokeWidth = 1.8.dp,
                                color = iconInk,
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = iconInk,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = when {
                                isPushingGitHub -> if (isArabic) "جارٍ الرفع..." else "Pushing..."
                                isGitHubConnected -> if (isArabic) "رفع إلى GitHub" else "Push to GitHub"
                                else -> if (isArabic) "ربط GitHub" else "GitHub"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = iconInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(0.6.dp, pillBorder, CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenAgentBuilder)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("dev_ide_agent_build_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = iconInk,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isArabic) "بناء بالوكيل" else "Agent Build",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = iconInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (project.colabUrl != null) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, pillBorder, CircleShape)
                                .clickable(role = Role.Button) {
                                    onOpenExternalUrl(project.colabUrl)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("dev_ide_open_colab_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = Color(0xFFF9AB00),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isArabic) "فتح في Colab" else "Open in Colab",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                ),
                                color = iconInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else if (project.driveFolderUrl != null) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, pillBorder, CircleShape)
                                .clickable(role = Role.Button) {
                                    onOpenExternalUrl(project.driveFolderUrl)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("dev_ide_open_drive_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = iconInk,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isArabic) "فتح المجلد" else "Open Drive",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                ),
                                color = iconInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (isPythonProject && activeFile != null) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, pillBorder, CircleShape)
                                .clickable(role = Role.Button, onClick = onToggleColabAccelerator)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                                .testTag("dev_ide_accel_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = colabAccelerator,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp
                                ),
                                color = if (colabAccelerator.contains("GPU", ignoreCase = true)) {
                                    TerminalOrange
                                } else {
                                    mutedInk
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDark) Color(0xFFF9AB00).copy(alpha = 0.22f)
                                    else Color(0xFFF9AB00).copy(alpha = 0.16f)
                                )
                                .border(0.6.dp, Color(0xFFF9AB00).copy(alpha = 0.65f), CircleShape)
                                .clickable(enabled = !isRunningColab, role = Role.Button) {
                                    onRunColabMcp(activeFile)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("dev_ide_colab_run_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isRunningColab) {
                                CircularProgressIndicator(
                                    strokeWidth = 1.8.dp,
                                    color = Color(0xFFF9AB00),
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFFF9AB00),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isRunningColab) {
                                    if (isArabic) "جارٍ التشغيل..." else "Running..."
                                } else {
                                    if (isArabic) "تشغيل Colab" else "Run Colab"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                color = iconInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (hasColabOutput) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOutputPanelOpen) (if (isDark) Color(0xFF2B2B2D) else colors.surfaceHigh)
                                    else pillBg
                                )
                                .border(0.6.dp, pillBorder, CircleShape)
                                .clickable(role = Role.Button) {
                                    isOutputPanelOpen = !isOutputPanelOpen
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                                .testTag("dev_ide_toggle_output_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = if (!project.lastExecutionError.isNullOrBlank()) TerminalOrange else MomentumGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isArabic) "المخرجات" else "Output",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                ),
                                color = iconInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Floating rounded action menu under Download / Share buttons
                AnimatedVisibility(
                    visible = activeMenu != ViewerMenu.NONE && activeFile != null,
                    enter = fadeIn(tween(130)) + scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.25f, 0f),
                        animationSpec = tween(150)
                    ),
                    exit = fadeOut(tween(100)) + scaleOut(
                        targetScale = 0.96f,
                        transformOrigin = TransformOrigin(0.25f, 0f),
                        animationSpec = tween(100)
                    ),
                    modifier = Modifier.padding(
                        top = 10.dp,
                        start = if (activeMenu == ViewerMenu.SHARE) 56.dp else 16.dp
                    )
                ) {
                    val file = activeFile
                    if (file != null) {
                        val lineCount = remember(file.content) { file.content.lines().size }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = menuBg,
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .widthIn(min = 232.dp, max = 288.dp)
                                .border(0.7.dp, pillBorder, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                if (activeMenu == ViewerMenu.DOWNLOAD) {
                                    ViewerMenuRow(
                                        title = if (isArabic) "تنزيل هذا الملف" else "Download file",
                                        subtitle = "$activeFileName · $lineCount ${if (isArabic) "سطر" else "lines"}",
                                        titleFont = uiFont,
                                        subtitleFont = fonts.mono,
                                        ink = iconInk,
                                        mutedInk = mutedInk,
                                        tag = "dev_menu_download_file",
                                        onClick = {
                                            activeMenu = ViewerMenu.NONE
                                            onDownloadFile(file)
                                        },
                                        leading = {
                                            Icon(
                                                imageVector = Icons.Outlined.Description,
                                                contentDescription = null,
                                                tint = iconInk,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    )
                                    HorizontalDivider(
                                        color = pillBorder.copy(alpha = 0.6f),
                                        thickness = 0.6.dp,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                    ViewerMenuRow(
                                        title = if (isArabic) "تنزيل المشروع ZIP" else "Download project ZIP",
                                        subtitle = "${project.projectName}.zip · ${files.size} ${if (isArabic) "ملفات" else "files"}",
                                        titleFont = uiFont,
                                        subtitleFont = fonts.mono,
                                        ink = iconInk,
                                        mutedInk = mutedInk,
                                        tag = "dev_menu_download_zip",
                                        onClick = {
                                            activeMenu = ViewerMenu.NONE
                                            onDownloadZip()
                                        },
                                        leading = {
                                            Icon(
                                                imageVector = Icons.Rounded.FolderZip,
                                                contentDescription = null,
                                                tint = iconInk,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    )
                                } else {
                                    ViewerMenuRow(
                                        title = if (isArabic) "نسخ الكود" else "Copy code",
                                        subtitle = activeFileName,
                                        titleFont = uiFont,
                                        subtitleFont = fonts.mono,
                                        ink = iconInk,
                                        mutedInk = mutedInk,
                                        tag = "dev_menu_copy_code",
                                        onClick = {
                                            activeMenu = ViewerMenu.NONE
                                            onCopyCode(file.content)
                                            feedbackLabel = if (isArabic) "تم النسخ" else "Copied"
                                        },
                                        leading = {
                                            ThinCopyIcon(tint = iconInk, modifier = Modifier.size(17.dp))
                                        }
                                    )
                                    HorizontalDivider(
                                        color = pillBorder.copy(alpha = 0.6f),
                                        thickness = 0.6.dp,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                    ViewerMenuRow(
                                        title = if (isArabic) "مشاركة الملف" else "Share file",
                                        subtitle = if (isArabic) "إرسال عبر التطبيقات" else "Send via system sheet",
                                        titleFont = uiFont,
                                        subtitleFont = uiFont,
                                        ink = iconInk,
                                        mutedInk = mutedInk,
                                        tag = "dev_menu_share_file",
                                        onClick = {
                                            activeMenu = ViewerMenu.NONE
                                            onShareCode(activeFileName, file.content)
                                        },
                                        leading = {
                                            ThinShareIcon(tint = iconInk, modifier = Modifier.size(17.dp))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4.5) Dismissible Colab MCP Output Drawer above the bottom counter pill
        AnimatedVisibility(
            visible = isOutputPanelOpen && hasColabOutput,
            enter = slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 3 } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, bottom = 70.dp)
        ) {
            val outputBody = project.lastExecutionError?.takeIf { it.isNotBlank() }
                ?: project.lastExecutionOutput.orEmpty()
            val isErr = !project.lastExecutionError.isNullOrBlank()
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isDark) Color(0xFF141416) else colors.surface,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 280.dp)
                    .border(
                        0.8.dp,
                        if (isErr) TerminalOrange.copy(alpha = 0.55f) else pillBorder,
                        RoundedCornerShape(20.dp)
                    )
                    .testTag("dev_ide_colab_output_panel")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = if (isErr) TerminalOrange else MomentumGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = buildString {
                                        append("Colab MCP")
                                        project.runtimeSpecLabel?.takeIf { it.isNotBlank() }?.let {
                                            append(" · ").append(it)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = fonts.mono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    ),
                                    color = iconInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            onCopyCode(outputBody)
                                            feedbackLabel = if (isArabic) "تم النسخ" else "Copied"
                                        }
                                        .padding(8.dp)
                                        .semantics { contentDescription = "Copy output" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ThinCopyIcon(tint = mutedInk, modifier = Modifier.size(15.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { isOutputPanelOpen = false }
                                        .padding(8.dp)
                                        .semantics { contentDescription = "Close output" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = mutedInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        color = pillBorder.copy(alpha = 0.55f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = outputBody,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = if (isErr) TerminalOrange else iconInk
                            )
                        }
                    }
                }
            }
        }

        // 5) Floating bottom counter pill (`1 of 7` / `Editing · Done` / `Copied`)
        if (files.isNotEmpty()) {
            val pillState = when {
                feedbackLabel != null -> "feedback:$feedbackLabel"
                isEditing -> "editing"
                else -> "counter:${currentIndex + 1}/${files.size}"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                AnimatedContent(
                    targetState = pillState,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "viewer_bottom_pill"
                ) { state ->
                    when {
                        state.startsWith("feedback:") -> {
                            val msg = state.removePrefix("feedback:")
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(counterBg)
                                    .border(0.6.dp, pillBorder, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MomentumGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = iconInk,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        state == "editing" -> {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(counterBg)
                                    .border(0.6.dp, pillBorder, RoundedCornerShape(16.dp))
                                    .clickable(role = Role.Button) {
                                        focusManager.clearFocus()
                                        isEditing = false
                                        feedbackLabel = if (isArabic) "تم الحفظ" else "Saved"
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MomentumGreen)
                                )
                                Text(
                                    text = if (isArabic) "حفظ تلقائي" else "Auto-saved",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = uiFont,
                                        fontSize = 12.5.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = mutedInk,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (isArabic) "تم" else "Done",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = iconInk,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        else -> {
                            val counterText = if (isArabic) {
                                "${currentIndex + 1} من ${files.size}"
                            } else {
                                "${currentIndex + 1} of ${files.size}"
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(counterBg)
                                    .border(0.6.dp, pillBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) {
                                        activeMenu = ViewerMenu.NONE
                                        isFilesSheetOpen = true
                                    }
                                    .padding(horizontal = 15.dp, vertical = 8.dp)
                                    .testTag("dev_ide_counter_pill"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = counterText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = if (isArabic) fonts.arabic else fonts.latin,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = iconInk,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 6) Clean modern Files Bottom Sheet (file picker + per-file download + full ZIP export)
    if (isFilesSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { isFilesSheetOpen = false },
            sheetState = sheetState,
            containerColor = menuBg,
            contentColor = iconInk,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.projectName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = fonts.latin,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = iconInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${project.stackLabel} · ${files.size} ${if (files.size == 1) "file" else "files"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 11.5.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = mutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Rounded grouped file cards list
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isDark) Color(0xFF111113) else colors.surfaceLow)
                        .border(0.6.dp, pillBorder, RoundedCornerShape(20.dp)),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(files, key = { _, item -> item.path }) { idx, file ->
                        val isSelected = idx == currentIndex
                        val name = file.path.substringAfterLast('/')
                        val folder = file.path.substringBeforeLast('/', "")
                        val linesCount = remember(file.content) { file.content.lines().size }
                        val isTouched = file.path in touchedSet

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) {
                                            if (isDark) Color(0xFF202024) else colors.surfaceHigh
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable(role = Role.Button) {
                                        isEditing = false
                                        isFilesSheetOpen = false
                                        onSelectFile(file.path)
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("dev_sheet_file_${file.path}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isTouched) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MomentumGreen)
                                            )
                                        }
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = fonts.mono,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                fontSize = 13.5.sp,
                                                textDirection = TextDirection.Ltr
                                            ),
                                            color = iconInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val rowLangTag = formatLanguageBadge(
                                        com.example.data.GeminiSchemas.inferLanguageFromPath(file.path, file.language)
                                    )
                                    Text(
                                        text = buildString {
                                            if (rowLangTag.isNotBlank()) append("$rowLangTag · ")
                                            if (folder.isNotEmpty()) append("$folder · ")
                                            append("$linesCount lines")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.mono,
                                            fontSize = 11.sp,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        color = mutedInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            isFilesSheetOpen = false
                                            onDownloadFile(file)
                                        }
                                        .semantics { contentDescription = "Download $name" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ThinDownloadIcon(
                                        tint = mutedInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (idx < files.lastIndex) {
                            HorizontalDivider(
                                color = pillBorder.copy(alpha = 0.45f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }

                // Prominent rounded ZIP download action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFFF4F4F4) else colors.headingInk)
                        .clickable(role = Role.Button) {
                            isFilesSheetOpen = false
                            onDownloadZip()
                        }
                        .testTag("dev_ide_zip_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val onCta = if (isDark) Color(0xFF0A0A0A) else colors.background
                    Icon(
                        imageVector = Icons.Rounded.FolderZip,
                        contentDescription = null,
                        tint = onCta,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) {
                            "تنزيل كل الملفات (${project.projectName}.zip)"
                        } else {
                            "Download ZIP · ${project.projectName}.zip"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = onCta,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerCircleButton(
    background: Color,
    border: Color,
    description: String,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(background)
            .border(0.6.dp, border, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun ViewerMenuRow(
    title: String,
    subtitle: String,
    titleFont: androidx.compose.ui.text.font.FontFamily,
    subtitleFont: androidx.compose.ui.text.font.FontFamily,
    ink: Color,
    mutedInk: Color,
    tag: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            leading()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = titleFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    letterSpacing = 0.sp
                ),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = subtitleFont,
                    fontSize = 11.2.sp,
                    letterSpacing = 0.sp
                ),
                color = mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyViewerCanvas(
    pillBg: Color,
    mutedInk: Color,
    label: String,
    uiFont: androidx.compose.ui.text.font.FontFamily
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(pillBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = label,
                    tint = mutedInk,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = uiFont,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp
                ),
                color = mutedInk
            )
        }
    }
}

@Composable
private fun ReadOnlyCodePage(
    file: DevFileItem,
    isDark: Boolean,
    lineNumInk: Color,
    mutedInk: Color,
    isTouched: Boolean
) {
    val fonts = DuneTheme.fonts
    val resolvedLang = remember(file.path, file.language) {
        com.example.data.GeminiSchemas.inferLanguageFromPath(file.path, file.language)
    }
    val lines = remember(file.content) { file.content.lines() }
    val highlighted = remember(file.content, resolvedLang, isDark) {
        lines.map { highlightCodeLine(it, resolvedLang, isDark) }
    }
    val gutterWidth = if (lines.size >= 100) 40.dp else 32.dp

    SelectionContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                top = 124.dp,
                bottom = 86.dp,
                start = 12.dp,
                end = 16.dp
            )
        ) {
            // Subtle scrollable path caption (scrolls away cleanly while reading)
            item(key = "header_${file.path}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = gutterWidth + 12.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isTouched) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(MomentumGreen)
                        )
                    }
                    Text(
                        text = "${file.path} · ${lines.size} lines",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 11.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = mutedInk.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            itemsIndexed(highlighted) { idx, annotatedLine ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 12.sp,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.End,
                            textDirection = TextDirection.Ltr
                        ),
                        color = lineNumInk,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(gutterWidth)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = annotatedLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditableCodePage(
    file: DevFileItem,
    textColor: Color,
    mutedInk: Color,
    cursorColor: Color,
    onUpdate: (String) -> Unit
) {
    val fonts = DuneTheme.fonts
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    LaunchedEffect(file.path) {
        delay(80L)
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(top = 124.dp, bottom = 92.dp, start = 18.dp, end = 18.dp)
    ) {
        Text(
            text = file.path,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fonts.mono,
                fontSize = 11.sp,
                textDirection = TextDirection.Ltr
            ),
            color = mutedInk.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        BasicTextField(
            value = file.content,
            onValueChange = onUpdate,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = fonts.mono,
                fontSize = 13.sp,
                lineHeight = 21.sp,
                color = textColor,
                textDirection = TextDirection.Ltr
            ),
            cursorBrush = SolidColor(cursorColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp)
                .focusRequester(focusRequester)
                .testTag("dev_code_editor_field")
        )
    }
}

private fun formatLanguageBadge(lang: String): String = when (lang.lowercase()) {
    "tsx" -> "TSX"
    "jsx" -> "JSX"
    "typescript", "ts" -> "TS"
    "javascript", "js" -> "JS"
    "python", "py" -> "PY"
    "cpp" -> "C++"
    "c" -> "C"
    "rust", "rs" -> "RS"
    "go" -> "GO"
    "kotlin", "kt" -> "KT"
    "java" -> "JAVA"
    "swift" -> "SWIFT"
    "dart" -> "DART"
    "csharp", "cs" -> "C#"
    "ruby", "rb" -> "RB"
    "php" -> "PHP"
    "sql" -> "SQL"
    "bash", "sh" -> "SH"
    "html" -> "HTML"
    "css" -> "CSS"
    "json" -> "JSON"
    "toml" -> "TOML"
    "yaml" -> "YAML"
    "xml" -> "XML"
    "cmake" -> "CMAKE"
    "dockerfile" -> "DOCKER"
    "makefile" -> "MAKE"
    "vue" -> "VUE"
    "svelte" -> "SVELTE"
    "markdown", "md" -> "MD"
    else -> lang.uppercase().take(6)
}

private val KEYWORD_REGEX = Regex(
    "\\b(import|export|from|default|const|let|var|function|return|async|await|if|else|for|while|do|switch|case|break|continue|new|try|catch|finally|throw|type|interface|class|extends|implements|enum|struct|union|namespace|using|template|typename|public|private|protected|internal|static|final|abstract|virtual|override|constexpr|inline|auto|void|int|long|short|float|double|char|bool|boolean|byte|string|String|size_t|std|vector|map|set|unique_ptr|shared_ptr|nullptr|true|false|null|undefined|fun|val|data|sealed|object|package|when|suspend|companion|fn|mut|pub|mod|use|impl|trait|where|match|loop|ref|move|crate|self|Self|super|unsafe|extern|Result|Option|Some|None|Ok|Err|Vec|Box|Arc|Rc|i8|i16|i32|i64|u8|u16|u32|u64|usize|f32|f64|str|func|defer|go|chan|select|range|fallthrough|def|elif|pass|with|as|in|not|and|or|lambda|yield|global|nonlocal|True|False|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE|CREATE|TABLE|DROP|ALTER|JOIN|INDEX|PRIMARY|KEY|NULL|AND|OR|ORDER|BY|GROUP|LIMIT|VALUES|INTO|SET|actor|guard|protocol|extension|throws|rethrows|widget|build|final|late|dynamic|required|echo|foreach|readonly|typedef)\\b"
)
private val STRING_REGEX = Regex("(\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`)")
private val NUMBER_REGEX = Regex("\\b(?:0x[0-9A-Fa-f]+|\\d+(?:\\.\\d+)?(?:[uUlLfF]+)?)\\b")
private val ANNOTATION_REGEX = Regex("@[A-Za-z_][A-Za-z0-9_]*")
private val CPP_PREPROCESSOR_REGEX = Regex("^\\s*#\\s*(include|define|ifdef|ifndef|endif|pragma|if|else|elif|undef)\\b.*")
private val RUST_ATTR_REGEX = Regex("^\\s*#!?\\[[^\\]]+\\]")
private val RUST_MACRO_REGEX = Regex("\\b[a-z_][a-z0-9_]*!")
private val TAG_NAME_REGEX = Regex("</?[A-Za-z][A-Za-z0-9._-]*")

/**
 * High-contrast multi-language syntax highlighter covering React/TSX/JSX, TypeScript, JS,
 * Python, C/C++, Rust, Go, Kotlin, Java, Swift, Dart, C#, SQL, Shell, HTML, CSS, JSON, TOML, YAML.
 */
private fun highlightCodeLine(
    line: String,
    language: String,
    isDark: Boolean
): AnnotatedString {
    val baseInk = if (isDark) Color(0xFFEBEAE6) else Color(0xFF1C1C1E)
    val commentInk = if (isDark) Color(0xFF6A6E75) else Color(0xFF7D828A)
    val keywordInk = if (isDark) Color(0xFFA9B7FF) else Color(0xFF4252B8)
    val stringInk = if (isDark) Color(0xFF9AD4A8) else Color(0xFF1F7A3E)
    val numberInk = if (isDark) Color(0xFFE8BE84) else Color(0xFF9E5A0B)
    val annotationInk = if (isDark) Color(0xFFD6A8FF) else Color(0xFF6E38B5)
    val tagInk = if (isDark) Color(0xFF7CC4FA) else Color(0xFF0B63A3)

    if (line.isEmpty()) return AnnotatedString(" ")

    val lang = language.lowercase()
    val trimmed = line.trimStart()
    val usesHashComment = lang in setOf("python", "toml", "yaml", "bash", "cmake", "dockerfile", "makefile", "ruby")
    val isMarkup = lang in setOf("html", "xml", "vue", "svelte", "tsx", "jsx")
    val isSql = lang == "sql"
    val isCppLike = lang in setOf("cpp", "c")
    val isRust = lang == "rust"

    if (trimmed.startsWith("//") ||
        trimmed.startsWith("/*") ||
        trimmed.startsWith("*") ||
        (isMarkup && trimmed.startsWith("<!--")) ||
        (isSql && trimmed.startsWith("--")) ||
        (usesHashComment && trimmed.startsWith("#"))
    ) {
        return buildAnnotatedString {
            pushStyle(SpanStyle(color = commentInk))
            append(line)
            pop()
        }
    }

    if (isCppLike && CPP_PREPROCESSOR_REGEX.containsMatchIn(line)) {
        return buildAnnotatedString {
            pushStyle(SpanStyle(color = annotationInk))
            append(line)
            pop()
            STRING_REGEX.findAll(line).forEach { m ->
                addStyle(SpanStyle(color = stringInk), m.range.first, m.range.last + 1)
            }
        }
    }

    return buildAnnotatedString {
        pushStyle(SpanStyle(color = baseInk))
        append(line)
        pop()

        NUMBER_REGEX.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = numberInk), m.range.first, m.range.last + 1)
        }
        KEYWORD_REGEX.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = keywordInk, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
        }
        if (isMarkup) {
            TAG_NAME_REGEX.findAll(line).forEach { m ->
                addStyle(SpanStyle(color = tagInk, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
            }
        }
        if (isRust) {
            RUST_ATTR_REGEX.findAll(line).forEach { m ->
                addStyle(SpanStyle(color = annotationInk), m.range.first, m.range.last + 1)
            }
            RUST_MACRO_REGEX.findAll(line).forEach { m ->
                addStyle(SpanStyle(color = annotationInk), m.range.first, m.range.last + 1)
            }
        }
        ANNOTATION_REGEX.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = annotationInk), m.range.first, m.range.last + 1)
        }
        STRING_REGEX.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = stringInk), m.range.first, m.range.last + 1)
        }

        val commentToken = when {
            usesHashComment -> "#"
            isSql -> "--"
            else -> "//"
        }
        val commentIdx = findUnquotedCommentIndex(line, commentToken)
        if (commentIdx >= 0) {
            addStyle(SpanStyle(color = commentInk), commentIdx, line.length)
        }
    }
}

private fun findUnquotedCommentIndex(line: String, token: String): Int {
    var quote: Char? = null
    var escaped = false
    for (i in line.indices) {
        val c = line[i]
        if (escaped) {
            escaped = false
            continue
        }
        if (c == '\\' && quote != null) {
            escaped = true
            continue
        }
        if (quote != null) {
            if (c == quote) quote = null
        } else {
            if (c == '"' || c == '\'' || c == '`') {
                quote = c
            } else if (line.startsWith(token, i)) {
                return i
            }
        }
    }
    return -1
}
