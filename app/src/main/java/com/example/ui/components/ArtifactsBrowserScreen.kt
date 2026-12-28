package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AiTaskRunRecord
import com.example.model.ArtifactCategory
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import com.example.model.CustomConnectorItem
import com.example.model.GeneratedImagePreview
import com.example.model.WebsiteMcpSite
import com.example.ui.theme.DuneTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface ArtifactItemAction {
    data class OpenDevProject(val sessionId: String?, val messageId: String) : ArtifactItemAction
    data class OpenPaper(val sessionId: String?, val messageId: String) : ArtifactItemAction
    data class OpenImage(val preview: GeneratedImagePreview) : ArtifactItemAction
    data class OpenMessage(val sessionId: String?) : ArtifactItemAction
    data object OpenConnectors : ArtifactItemAction
    data object OpenAiTasks : ArtifactItemAction
}

data class ResolvedArtifactItem(
    val id: String,
    val category: ArtifactCategory,
    val title: String,
    val subtitle: String,
    val timestampMillis: Long,
    val action: ArtifactItemAction
)

private data class ArtifactCategoryMeta(
    val category: ArtifactCategory,
    val titleRes: Int,
    val promptRes: Int
)

private val ArtifactCategories = listOf(
    ArtifactCategoryMeta(ArtifactCategory.AUTOMATION, R.string.artifact_automation, R.string.artifact_automation_prompt),
    ArtifactCategoryMeta(ArtifactCategory.DESIGN_3D, R.string.artifact_3d_design, R.string.artifact_3d_design_prompt),
    ArtifactCategoryMeta(ArtifactCategory.LIBRARY, R.string.artifact_library, R.string.artifact_library_prompt),
    ArtifactCategoryMeta(ArtifactCategory.FRAMEWORK, R.string.artifact_framework, R.string.artifact_framework_prompt),
    ArtifactCategoryMeta(ArtifactCategory.PROJECTS, R.string.artifact_projects, R.string.artifact_projects_prompt),
    ArtifactCategoryMeta(ArtifactCategory.CONNECTORS, R.string.artifact_connectors, R.string.artifact_connectors_prompt),
    ArtifactCategoryMeta(ArtifactCategory.MERGERS, R.string.artifact_mergers, R.string.artifact_mergers_prompt)
)

private val KEYWORDS_3D = listOf(
    "3d", "three.js", "threejs", "webgl", "glsl", "shader", ".obj", ".glb", ".gltf", ".stl",
    "mesh", "babylon", "blender", "orbitcontrols", "three/", "scene3d", "cube", "sphere",
    "ثلاثي الأبعاد", "ثلاثى الابعاد", "مجسم", "٣دي"
)

private val KEYWORDS_FRAMEWORK = listOf(
    "react", "next.js", "nextjs", "vue", "svelte", "angular", "flutter", "jetpack compose",
    "swiftui", "fastapi", "django", "flask", "express", "nestjs", "spring boot", "axum",
    "package.json", "pubspec.yaml", "build.gradle", "cargo.toml"
)

private val KEYWORDS_AUTOMATION = listOf(
    "automation", "workflow", "cron", "pipeline", "webhook", "script", "zapier", "n8n",
    "أتمتة", "اتمتة", "تلقائي", "جدولة", "سكربت"
)

private val KEYWORDS_MERGERS = listOf(
    "merge", "merged", "handoff", "hand off", "combine", "دمج", "نقل المحادثة"
)

/**
 * Collects real AI-created artifacts from saved sessions, ghost messages, task runs,
 * custom connectors, and Website MCP sites, grouped into [ArtifactCategory].
 */
fun collectArtifactsByCategory(
    sessions: List<ChatSession>,
    ghostMessages: List<ChatMessage>,
    taskRuns: List<AiTaskRunRecord>,
    customConnectors: List<CustomConnectorItem>,
    websites: List<WebsiteMcpSite>
): Map<ArtifactCategory, List<ResolvedArtifactItem>> {
    val buckets = ArtifactCategory.entries.associateWith { mutableListOf<ResolvedArtifactItem>() }
    val seenIds = mutableSetOf<String>()

    fun addItem(item: ResolvedArtifactItem) {
        val key = "${item.category.name}_${item.id}"
        if (seenIds.add(key)) {
            buckets[item.category]?.add(item)
        }
    }

    fun scanMessage(sessionId: String?, sessionLabel: String, msg: ChatMessage) {
        if (msg.role != ChatRole.ASSISTANT) return
        val lowerText = msg.text.lowercase(Locale.ROOT)
        val dev = msg.devProject
        val paper = msg.storyPaper
        val image = msg.generatedImage
        val files = msg.generatedFiles

        if (dev != null) {
            val haystack = buildString {
                append(dev.projectName).append(' ')
                append(dev.summary).append(' ')
                append(dev.stackLabel).append(' ')
                dev.files.forEach { append(it.path).append(' ') }
            }.lowercase(Locale.ROOT)
            val subtitle = "${dev.files.size} files · $sessionLabel"
            addItem(
                ResolvedArtifactItem(
                    id = "dev_${msg.id}",
                    category = ArtifactCategory.PROJECTS,
                    title = dev.projectName,
                    subtitle = subtitle,
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenDevProject(sessionId, msg.id)
                )
            )
            if (KEYWORDS_3D.any { haystack.contains(it) || lowerText.contains(it) }) {
                addItem(
                    ResolvedArtifactItem(
                        id = "3d_dev_${msg.id}",
                        category = ArtifactCategory.DESIGN_3D,
                        title = dev.projectName,
                        subtitle = "3D project · ${dev.files.size} files",
                        timestampMillis = msg.timestampMillis,
                        action = ArtifactItemAction.OpenDevProject(sessionId, msg.id)
                    )
                )
            }
            if (KEYWORDS_FRAMEWORK.any { haystack.contains(it) }) {
                addItem(
                    ResolvedArtifactItem(
                        id = "fw_dev_${msg.id}",
                        category = ArtifactCategory.FRAMEWORK,
                        title = dev.projectName,
                        subtitle = subtitle,
                        timestampMillis = msg.timestampMillis,
                        action = ArtifactItemAction.OpenDevProject(sessionId, msg.id)
                    )
                )
            }
        }

        if (paper != null) {
            addItem(
                ResolvedArtifactItem(
                    id = "paper_${msg.id}",
                    category = ArtifactCategory.LIBRARY,
                    title = paper.title,
                    subtitle = "${paper.categoryTag} · $sessionLabel",
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenPaper(sessionId, msg.id)
                )
            )
        }

        if (image != null) {
            val imgHay = "${image.title} ${image.prompt} ${image.styleTag}".lowercase(Locale.ROOT)
            addItem(
                ResolvedArtifactItem(
                    id = "img_${image.id}",
                    category = ArtifactCategory.LIBRARY,
                    title = image.title.ifBlank { image.prompt.take(40) },
                    subtitle = "${image.styleTag} · $sessionLabel",
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenImage(image)
                )
            )
            if (KEYWORDS_3D.any { imgHay.contains(it) }) {
                addItem(
                    ResolvedArtifactItem(
                        id = "3d_img_${image.id}",
                        category = ArtifactCategory.DESIGN_3D,
                        title = image.title.ifBlank { image.prompt.take(40) },
                        subtitle = "3D render · ${image.aspectLabel}",
                        timestampMillis = msg.timestampMillis,
                        action = ArtifactItemAction.OpenImage(image)
                    )
                )
            }
        }

        if (files.isNotEmpty() && dev == null) {
            files.forEach { file ->
                val fHay = "${file.fileName} ${file.extension} ${file.badgeLabel}".lowercase(Locale.ROOT)
                addItem(
                    ResolvedArtifactItem(
                        id = "file_${file.id}",
                        category = ArtifactCategory.LIBRARY,
                        title = file.fileName,
                        subtitle = "${file.badgeLabel} · $sessionLabel",
                        timestampMillis = msg.timestampMillis,
                        action = ArtifactItemAction.OpenMessage(sessionId)
                    )
                )
                if (KEYWORDS_3D.any { fHay.contains(it) }) {
                    addItem(
                        ResolvedArtifactItem(
                            id = "3d_file_${file.id}",
                            category = ArtifactCategory.DESIGN_3D,
                            title = file.fileName,
                            subtitle = "3D file · ${file.badgeLabel}",
                            timestampMillis = msg.timestampMillis,
                            action = ArtifactItemAction.OpenMessage(sessionId)
                        )
                    )
                }
            }
        }

        val title = msg.headerTitle?.takeIf { it.isNotBlank() }
            ?: msg.text.lineSequence().firstOrNull { it.isNotBlank() }
                ?.removePrefix("#")?.trim()?.take(48)
            ?: sessionLabel

        if (dev == null && image == null && KEYWORDS_3D.any { lowerText.contains(it) }) {
            addItem(
                ResolvedArtifactItem(
                    id = "3d_msg_${msg.id}",
                    category = ArtifactCategory.DESIGN_3D,
                    title = title,
                    subtitle = sessionLabel,
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenMessage(sessionId)
                )
            )
        }
        if (dev == null && KEYWORDS_AUTOMATION.any { lowerText.contains(it) }) {
            addItem(
                ResolvedArtifactItem(
                    id = "auto_msg_${msg.id}",
                    category = ArtifactCategory.AUTOMATION,
                    title = title,
                    subtitle = sessionLabel,
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenMessage(sessionId)
                )
            )
        }
        if (KEYWORDS_MERGERS.any { sessionLabel.lowercase(Locale.ROOT).contains(it) }) {
            addItem(
                ResolvedArtifactItem(
                    id = "merge_msg_${msg.id}",
                    category = ArtifactCategory.MERGERS,
                    title = title,
                    subtitle = sessionLabel,
                    timestampMillis = msg.timestampMillis,
                    action = ArtifactItemAction.OpenMessage(sessionId)
                )
            )
        }
    }

    sessions.forEach { session ->
        session.messages.forEach { msg ->
            scanMessage(session.id, session.title, msg)
        }
    }
    ghostMessages.forEach { msg ->
        scanMessage(null, "Ghost chat", msg)
    }
    taskRuns.forEach { run ->
        addItem(
            ResolvedArtifactItem(
                id = "task_${run.id}",
                category = ArtifactCategory.AUTOMATION,
                title = run.title,
                subtitle = run.resultSummary.take(64),
                timestampMillis = run.timestampMillis,
                action = ArtifactItemAction.OpenAiTasks
            )
        )
    }
    customConnectors.forEach { conn ->
        addItem(
            ResolvedArtifactItem(
                id = "conn_${conn.id}",
                category = ArtifactCategory.CONNECTORS,
                title = conn.name,
                subtitle = "${conn.runtime.label} · ${conn.protocol.label}",
                timestampMillis = System.currentTimeMillis(),
                action = ArtifactItemAction.OpenConnectors
            )
        )
    }
    websites.forEach { site ->
        addItem(
            ResolvedArtifactItem(
                id = "site_${site.id}",
                category = ArtifactCategory.CONNECTORS,
                title = site.name,
                subtitle = site.siteUrl.ifBlank { site.mcpEndpointUrl },
                timestampMillis = site.lastConnectedAtMillis ?: System.currentTimeMillis(),
                action = ArtifactItemAction.OpenAiTasks
            )
        )
    }

    return buckets.mapValues { (_, list) -> list.sortedByDescending { it.timestampMillis } }
}

/**
 * Full-screen ultra-minimal Artifacts browser matching the Connectors header aesthetic:
 * - Centered editorial title + back arrow + search toggle.
 * - Root shows a clean hairline-separated list of all artifact categories with live item counts.
 * - Selecting any category (e.g. 3D Design) drills into a minimal list of real AI-created items.
 */
@Composable
fun ArtifactsBrowserScreen(
    selectedCategory: ArtifactCategory?,
    artifactsByCategory: Map<ArtifactCategory, List<ResolvedArtifactItem>>,
    isArabic: Boolean,
    onSelectCategory: (ArtifactCategory?) -> Unit,
    onOpenArtifact: (ResolvedArtifactItem) -> Unit,
    onStartPrompt: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val soft = rememberSoftPremiumTokens()
    val fontFamily = if (isArabic) fonts.arabic else fonts.latin
    val headerFont = if (isArabic) fonts.arabic else FontFamily.Serif
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl || isArabic
    val slideSign = if (isRtl) -1 else 1

    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    fun navigateBack() {
        if (selectedCategory != null) {
            isSearchOpen = false
            searchQuery = ""
            onSelectCategory(null)
        } else {
            onClose()
        }
    }

    BackHandler { navigateBack() }

    val activeMeta = selectedCategory?.let { cat ->
        ArtifactCategories.firstOrNull { it.category == cat }
    }
    val headerTitle = if (activeMeta != null) {
        stringResource(activeMeta.titleRes)
    } else {
        stringResource(R.string.artifacts_title)
    }
    val q = searchQuery.trim().lowercase(Locale.ROOT)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("artifacts_browser_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Minimal centered editorial header matching Connectors
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = ::navigateBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag(if (selectedCategory != null) "artifact_back_button" else "artifacts_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (isArabic) "رجوع" else "Back",
                        tint = soft.inkPrimary
                    )
                }

                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = headerFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        letterSpacing = if (isArabic) 0.sp else (-0.25).sp,
                        textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp)
                )

                IconButton(
                    onClick = {
                        isSearchOpen = !isSearchOpen
                        if (!isSearchOpen) searchQuery = ""
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .testTag("artifacts_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = if (isArabic) "بحث" else "Search",
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            SoftPremiumDivider(insetStart = 0.dp)

            // Expandable minimal inline search field
            AnimatedVisibility(visible = isSearchOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.inputBg)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = fontFamily,
                                color = soft.inkPrimary,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = SolidColor(soft.inkPrimary),
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = if (isArabic) "ابحث…" else "Search…",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                                            color = soft.inkMuted
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("artifacts_search_input")
                        )
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                ThinCloseIcon(
                                    tint = soft.inkMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    val forward = targetState != null
                    val dir = if (forward) slideSign else -slideSign
                    (slideInHorizontally(tween(200)) { it / 5 * dir } + fadeIn(tween(170)))
                        .togetherWith(
                            slideOutHorizontally(tween(160)) { -it / 6 * dir } + fadeOut(tween(130))
                        )
                },
                label = "artifacts_route"
            ) { activeCategory ->
                if (activeCategory == null) {
                    val filteredCategories = ArtifactCategories.map { meta ->
                        meta to stringResource(meta.titleRes)
                    }.filter { (_, title) ->
                        q.isEmpty() || title.lowercase(Locale.ROOT).contains(q)
                    }

                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(
                            items = filteredCategories,
                            key = { _, pair -> pair.first.category.name }
                        ) { idx, (meta, title) ->
                            if (idx > 0) SoftPremiumDivider(insetStart = 60.dp)
                            val count = artifactsByCategory[meta.category]?.size ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable(role = Role.Button) {
                                        isSearchOpen = false
                                        searchQuery = ""
                                        onSelectCategory(meta.category)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                                    .testTag("artifact_item_${meta.category.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                ThinArtifactCategoryIcon(
                                    category = meta.category,
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = fontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 16.sp
                                    ),
                                    color = soft.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (count > 0) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = fonts.latin
                                        ),
                                        color = soft.inkMuted
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = soft.inkMuted.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                } else {
                    val meta = ArtifactCategories.first { it.category == activeCategory }
                    val prompt = stringResource(meta.promptRes)
                    val items = remember(artifactsByCategory, activeCategory, q) {
                        artifactsByCategory[activeCategory].orEmpty().filter { item ->
                            q.isEmpty() ||
                                item.title.lowercase(Locale.ROOT).contains(q) ||
                                item.subtitle.lowercase(Locale.ROOT).contains(q)
                        }
                    }

                    if (items.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ThinArtifactCategoryIcon(
                                category = activeCategory,
                                tint = soft.inkMuted.copy(alpha = 0.65f),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (q.isNotEmpty()) {
                                    if (isArabic) "لا توجد عناصر مطابقة." else "No matching items."
                                } else {
                                    if (isArabic) "لا توجد عناصر من الذكاء الاصطناعي هنا بعد." else "Nothing created by AI here yet."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                                color = soft.inkMuted,
                                textAlign = TextAlign.Center
                            )
                            if (q.isEmpty()) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .border(1.dp, soft.hairline, CircleShape)
                                        .clickable(role = Role.Button) { onStartPrompt(prompt) }
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .testTag("artifact_draft_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.artifacts_start_chat),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = fontFamily,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = soft.inkPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        val dateFormatter = remember { SimpleDateFormat("MMM d", Locale.US) }
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(
                                items = items,
                                key = { _, item -> item.id }
                            ) { idx, item ->
                                if (idx > 0) SoftPremiumDivider(insetStart = 60.dp)
                                val dateStr = remember(item.timestampMillis) {
                                    dateFormatter.format(Date(item.timestampMillis))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 64.dp)
                                        .clickable(role = Role.Button) { onOpenArtifact(item) }
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .testTag("artifact_entry_${item.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    ThinArtifactCategoryIcon(
                                        category = item.category,
                                        tint = soft.inkPrimary.copy(alpha = 0.84f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = fontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 15.5.sp,
                                                textDirection = TextDirection.Content
                                            ),
                                            color = soft.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.subtitle} · $dateStr",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = fontFamily,
                                                textDirection = TextDirection.Content
                                            ),
                                            color = soft.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = soft.inkMuted.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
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
