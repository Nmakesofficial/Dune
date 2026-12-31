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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ConnectorCapability
import com.example.data.MapsConnectorService
import com.example.model.ConnectorHubTab
import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorRuntime
import com.example.model.CustomConnectorTool
import com.example.model.ExternalConnectorsUiState
import com.example.model.FirebaseDocItem
import com.example.model.GitHubRepoSummary
import com.example.model.MapsPlaceResult
import com.example.model.WorkspaceConnector
import com.example.ui.theme.DuneTheme
import java.net.URI

private enum class ConnectorsRoute {
    OVERVIEW,
    GITHUB,
    FIREBASE,
    MAPS,
    WORKSPACE,
    ADD_CUSTOM,
    CUSTOM_DETAIL
}

/**
 * Minimal Soft Premium Connectors page opened from the composer menu ("Connectors") or top-bar pill.
 *
 * Overview shows built-in connectors and custom connectors in quiet grouped cards matching
 * Dune's Settings aesthetic, with a top-bar `+` icon to add new custom connectors in any language.
 * All tokens and API keys are held strictly in session memory.
 */
@Composable
fun ConnectorsHubSheet(
    state: ExternalConnectorsUiState,
    isGoogleWorkspaceAuthorized: Boolean,
    isArabic: Boolean,
    activeConnectorIds: Set<String> = emptySet(),
    onToggleConnector: (String) -> Unit = {},
    onClose: () -> Unit,
    onSelectTab: (ConnectorHubTab) -> Unit,
    onAddCustomConnector: (
        name: String,
        endpointUrl: String,
        protocol: CustomConnectorProtocol,
        runtime: CustomConnectorRuntime,
        authHeaderName: String,
        token: String
    ) -> Unit,
    onSelectCustomConnector: (String) -> Unit,
    onReconnectCustomConnector: (String, String?) -> Unit,
    onRemoveCustomConnector: (String) -> Unit,
    onRunCustomTool: (String, CustomConnectorTool, String) -> Unit,
    onAskAiUseCustomConnector: (String) -> Unit,
    onAskAiBuildCustomConnector: (CustomConnectorRuntime) -> Unit,
    onConnectGitHub: (token: String) -> Unit,
    onDisconnectGitHub: () -> Unit,
    onRefreshGitHubRepos: () -> Unit,
    onSelectGitHubRepo: (fullName: String) -> Unit,
    onCreateGitHubRepo: (name: String, description: String, isPrivate: Boolean) -> Unit,
    onOpenGitHubTargetPicker: () -> Unit = {},
    onConnectFirebase: (projectId: String, tokenOrKey: String, isApiKey: Boolean, collection: String) -> Unit,
    onDisconnectFirebase: () -> Unit,
    onLoadFirebaseDocs: (projectId: String, collection: String) -> Unit,
    onCreateFirebaseDoc: (projectId: String, collection: String, docId: String, jsonFields: String) -> Unit,
    onSetMapsApiKey: (key: String) -> Unit,
    onClearMapsApiKey: () -> Unit,
    onSearchMaps: (query: String) -> Unit,
    onConnectGoogleWorkspace: () -> Unit,
    onDisconnectGoogleWorkspace: () -> Unit = {},
    onOpenAiTaskHub: () -> Unit,
    onAskAiWithContext: (prompt: String) -> Unit,
    onOpenExternalUrl: (url: String) -> Unit,
    savedCapabilities: List<ConnectorCapability> = emptyList(),
    onRevokeCapability: (ConnectorCapability) -> Unit = {},
    onResetAllPermissions: () -> Unit = {}
) {
    val initialRoute = remember {
        when (state.activeTab) {
            ConnectorHubTab.GITHUB -> ConnectorsRoute.GITHUB
            ConnectorHubTab.FIREBASE -> ConnectorsRoute.FIREBASE
            ConnectorHubTab.MAPS -> ConnectorsRoute.MAPS
            ConnectorHubTab.WORKSPACE -> ConnectorsRoute.WORKSPACE
            ConnectorHubTab.CUSTOM -> ConnectorsRoute.OVERVIEW
        }
    }
    var route by rememberSaveable { mutableStateOf(initialRoute) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var previousCustomCount by remember { mutableIntStateOf(state.customConnectors.size) }

    LaunchedEffect(state.customConnectors.size) {
        if (route == ConnectorsRoute.ADD_CUSTOM && state.customConnectors.size > previousCustomCount) {
            route = ConnectorsRoute.CUSTOM_DETAIL
        }
        previousCustomCount = state.customConnectors.size
    }

    fun navigateBack() {
        if (route == ConnectorsRoute.OVERVIEW) {
            onClose()
        } else {
            route = ConnectorsRoute.OVERVIEW
            onSelectTab(ConnectorHubTab.CUSTOM)
        }
    }

    BackHandler { navigateBack() }

    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val fontFamily = if (isArabic) fonts.arabic else fonts.latin
    val layoutDir = LocalLayoutDirection.current
    val isRtl = layoutDir == LayoutDirection.Rtl || isArabic
    val slideSign = if (isRtl) -1 else 1

    val headerTitle = when (route) {
        ConnectorsRoute.OVERVIEW -> if (isArabic) "الروابط" else "Connectors"
        ConnectorsRoute.GITHUB -> "GitHub"
        ConnectorsRoute.FIREBASE -> "Firebase"
        ConnectorsRoute.MAPS -> if (isArabic) "الخرائط" else "Maps"
        ConnectorsRoute.WORKSPACE -> "Google Workspace"
        ConnectorsRoute.ADD_CUSTOM -> if (isArabic) "إضافة رابط مخصص" else "Add custom connector"
        ConnectorsRoute.CUSTOM_DETAIL -> state.selectedCustomConnector?.name ?: (if (isArabic) "رابط مخصص" else "Connector")
    }

    val colors = DuneTheme.colors
    val headerFont = if (isArabic) fonts.arabic else FontFamily.Serif

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("connectors_hub_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Minimal centered editorial header matching the reference screenshot,
            // with search & plus icons on the overview route.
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
                        .testTag("connectors_hub_close_button")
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
                        fontSize = if (route == ConnectorsRoute.ADD_CUSTOM) 18.5.sp else 20.sp,
                        letterSpacing = if (isArabic) 0.sp else (-0.25).sp,
                        textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = if (route == ConnectorsRoute.OVERVIEW) 96.dp else 56.dp)
                )

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(
                            color = soft.inkPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(end = 14.dp)
                                .size(18.dp)
                        )
                    } else if (route == ConnectorsRoute.OVERVIEW) {
                        IconButton(
                            onClick = {
                                isSearchOpen = !isSearchOpen
                                if (!isSearchOpen) searchQuery = ""
                            },
                            modifier = Modifier.testTag("connectors_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = if (isArabic) "بحث" else "Search",
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                isSearchOpen = false
                                searchQuery = ""
                                onSelectTab(ConnectorHubTab.CUSTOM)
                                route = ConnectorsRoute.ADD_CUSTOM
                            },
                            modifier = Modifier.testTag("connectors_add_custom_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = if (isArabic) "إضافة رابط مخصص" else "Add custom connector",
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }
            }

            SoftPremiumDivider(insetStart = 0.dp)

            // Expandable minimal inline search field on overview
            AnimatedVisibility(visible = route == ConnectorsRoute.OVERVIEW && isSearchOpen) {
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
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = fontFamily,
                                color = soft.inkPrimary,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(soft.inkPrimary),
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = if (isArabic) "ابحث في الروابط…" else "Search connectors…",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                                            color = soft.inkMuted
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connectors_search_input")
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

            // Quiet feedback banners
            AnimatedVisibility(visible = !state.statusMessage.isNullOrBlank()) {
                HubBanner(
                    text = state.statusMessage.orEmpty(),
                    isError = false,
                    fontFamily = fontFamily,
                    isRtl = isRtl
                )
            }
            AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                HubBanner(
                    text = state.errorMessage.orEmpty(),
                    isError = true,
                    fontFamily = fontFamily,
                    isRtl = isRtl
                )
            }

            // Animated page body
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val forward = targetState != ConnectorsRoute.OVERVIEW
                    val dir = if (forward) slideSign else -slideSign
                    (slideInHorizontally(tween(210)) { it / 5 * dir } + fadeIn(tween(180)))
                        .togetherWith(
                            slideOutHorizontally(tween(170)) { -it / 6 * dir } + fadeOut(tween(140))
                        )
                },
                label = "connectors_route"
            ) { currentRoute ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (currentRoute) {
                        ConnectorsRoute.OVERVIEW -> ConnectorsOverviewContent(
                            state = state,
                            searchQuery = searchQuery,
                            isGoogleWorkspaceAuthorized = isGoogleWorkspaceAuthorized,
                            activeConnectorIds = activeConnectorIds,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            onToggleConnector = onToggleConnector,
                            onOpenGitHub = {
                                onSelectTab(ConnectorHubTab.GITHUB)
                                route = ConnectorsRoute.GITHUB
                            },
                            onOpenFirebase = {
                                onSelectTab(ConnectorHubTab.FIREBASE)
                                route = ConnectorsRoute.FIREBASE
                            },
                            onOpenMaps = {
                                onSelectTab(ConnectorHubTab.MAPS)
                                route = ConnectorsRoute.MAPS
                            },
                            onOpenWorkspace = {
                                onSelectTab(ConnectorHubTab.WORKSPACE)
                                route = ConnectorsRoute.WORKSPACE
                            },
                            onOpenAiTasks = onOpenAiTaskHub,
                            onAddCustom = {
                                onSelectTab(ConnectorHubTab.CUSTOM)
                                route = ConnectorsRoute.ADD_CUSTOM
                            },
                            onOpenCustom = { id ->
                                onSelectTab(ConnectorHubTab.CUSTOM)
                                onSelectCustomConnector(id)
                                route = ConnectorsRoute.CUSTOM_DETAIL
                            },
                            savedCapabilities = savedCapabilities,
                            onRevokeCapability = onRevokeCapability,
                            onResetAllPermissions = onResetAllPermissions
                        )

                        ConnectorsRoute.GITHUB -> GitHubDetailContent(
                            state = state,
                            isEnabledInChat = WorkspaceConnector.GITHUB.id in activeConnectorIds,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            onToggleInChat = { onToggleConnector(WorkspaceConnector.GITHUB.id) },
                            onConnect = onConnectGitHub,
                            onDisconnect = onDisconnectGitHub,
                            onRefresh = onRefreshGitHubRepos,
                            onSelectRepo = onSelectGitHubRepo,
                            onCreateRepo = onCreateGitHubRepo,
                            onOpenTargetPicker = onOpenGitHubTargetPicker,
                            onAskAi = onAskAiWithContext,
                            onOpenExternalUrl = onOpenExternalUrl
                        )

                        ConnectorsRoute.FIREBASE -> FirebaseDetailContent(
                            state = state,
                            isEnabledInChat = WorkspaceConnector.FIREBASE.id in activeConnectorIds,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            onToggleInChat = { onToggleConnector(WorkspaceConnector.FIREBASE.id) },
                            onConnect = onConnectFirebase,
                            onDisconnect = onDisconnectFirebase,
                            onLoadDocs = onLoadFirebaseDocs,
                            onCreateDoc = onCreateFirebaseDoc,
                            onAskAi = onAskAiWithContext
                        )

                        ConnectorsRoute.MAPS -> MapsDetailContent(
                            state = state,
                            isEnabledInChat = WorkspaceConnector.MAPS.id in activeConnectorIds,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            onToggleInChat = { onToggleConnector(WorkspaceConnector.MAPS.id) },
                            onSetApiKey = onSetMapsApiKey,
                            onClearApiKey = onClearMapsApiKey,
                            onSearch = onSearchMaps,
                            onAskAi = onAskAiWithContext,
                            onOpenExternalUrl = onOpenExternalUrl
                        )

                        ConnectorsRoute.WORKSPACE -> WorkspaceDetailContent(
                            isAuthorized = isGoogleWorkspaceAuthorized,
                            activeConnectorIds = activeConnectorIds,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            onToggleConnector = onToggleConnector,
                            onConnectWorkspace = onConnectGoogleWorkspace,
                            onDisconnectWorkspace = onDisconnectGoogleWorkspace,
                            onOpenAiTaskHub = onOpenAiTaskHub
                        )

                        ConnectorsRoute.ADD_CUSTOM -> AddCustomConnectorContent(
                            isBusy = state.isBusy,
                            isArabic = isArabic,
                            fontFamily = fontFamily,
                            isRtl = isRtl,
                            onAddConnector = onAddCustomConnector,
                            onAskAiBuildConnector = onAskAiBuildCustomConnector
                        )

                        ConnectorsRoute.CUSTOM_DETAIL -> {
                            val selected = state.selectedCustomConnector
                            if (selected != null) {
                                CustomConnectorDetailContent(
                                    item = selected,
                                    isBusy = state.isBusy,
                                    isArabic = isArabic,
                                    fontFamily = fontFamily,
                                    onReconnect = { tok -> onReconnectCustomConnector(selected.id, tok) },
                                    onRemove = {
                                        onRemoveCustomConnector(selected.id)
                                        route = ConnectorsRoute.OVERVIEW
                                    },
                                    onRunTool = { tool, args -> onRunCustomTool(selected.id, tool, args) },
                                    onAskAiUse = { onAskAiUseCustomConnector(selected.id) }
                                )
                            } else {
                                HubEmptyState(
                                    text = if (isArabic) "لا يوجد رابط محدد." else "No connector selected.",
                                    fontFamily = fontFamily
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun ConnectorsOverviewContent(
    state: ExternalConnectorsUiState,
    searchQuery: String,
    isGoogleWorkspaceAuthorized: Boolean,
    activeConnectorIds: Set<String>,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onToggleConnector: (String) -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenFirebase: () -> Unit,
    onOpenMaps: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onOpenAiTasks: () -> Unit,
    onAddCustom: () -> Unit,
    onOpenCustom: (String) -> Unit,
    savedCapabilities: List<ConnectorCapability>,
    onRevokeCapability: (ConnectorCapability) -> Unit,
    onResetAllPermissions: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val q = searchQuery.trim().lowercase()

    data class BuiltInEntry(
        val id: String,
        val connector: WorkspaceConnector,
        val title: String,
        val subtitle: String,
        val connected: Boolean,
        val isToggle: Boolean,
        val tag: String,
        val onClick: () -> Unit
    )

    val builtInItems = listOf(
        BuiltInEntry(
            id = "github",
            connector = WorkspaceConnector.GITHUB,
            title = "GitHub",
            subtitle = if (state.isGitHubConnected) "@${state.gitHubUsername}" else if (isArabic) "المستودعات والكود" else "Repos & code",
            connected = state.isGitHubConnected,
            isToggle = false,
            tag = "connectors_row_github",
            onClick = onOpenGitHub
        ),
        BuiltInEntry(
            id = "firebase",
            connector = WorkspaceConnector.FIREBASE,
            title = "Firebase",
            subtitle = if (state.isFirebaseConnected) state.firebaseProjectId else "Cloud Firestore",
            connected = state.isFirebaseConnected,
            isToggle = false,
            tag = "connectors_row_firebase",
            onClick = onOpenFirebase
        ),
        BuiltInEntry(
            id = "maps",
            connector = WorkspaceConnector.MAPS,
            title = if (isArabic) "الخرائط" else "Maps",
            subtitle = if (state.isMapsCustomKeyActive) "Google Places" else if (isArabic) "بحث مباشر" else "Live search",
            connected = true,
            isToggle = false,
            tag = "connectors_row_maps",
            onClick = onOpenMaps
        ),
        BuiltInEntry(
            id = "workspace",
            connector = WorkspaceConnector.DRIVE,
            title = "Google Workspace",
            subtitle = if (isGoogleWorkspaceAuthorized) (if (isArabic) "متصل" else "Connected") else "Drive, Gmail, Docs & Sheets",
            connected = isGoogleWorkspaceAuthorized,
            isToggle = false,
            tag = "connectors_row_workspace",
            onClick = onOpenWorkspace
        ),
        BuiltInEntry(
            id = "colab",
            connector = WorkspaceConnector.COLAB_MCP,
            title = "Colab MCP",
            subtitle = if (isArabic) "Python و GPU" else "Python & GPU",
            connected = WorkspaceConnector.COLAB_MCP.id in activeConnectorIds,
            isToggle = true,
            tag = "connectors_row_colab",
            onClick = { onToggleConnector(WorkspaceConnector.COLAB_MCP.id) }
        ),
        BuiltInEntry(
            id = "website_mcp",
            connector = WorkspaceConnector.WEBSITE_MCP,
            title = "Website MCP",
            subtitle = if (isArabic) "مواقع وأدوات MCP" else "Websites & tools",
            connected = false,
            isToggle = false,
            tag = "connectors_row_website_mcp",
            onClick = onOpenAiTasks
        )
    ).filter {
        q.isEmpty() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
    }

    val filteredCustom = state.customConnectors.filter {
        q.isEmpty() || it.name.lowercase().contains(q) || it.endpointUrl.lowercase().contains(q) ||
            it.runtime.label.lowercase().contains(q)
    }

    if (builtInItems.isEmpty() && filteredCustom.isEmpty()) {
        HubEmptyState(
            text = if (isArabic) "لا توجد روابط مطابقة." else "No matching connectors.",
            fontFamily = fontFamily
        )
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        builtInItems.forEachIndexed { idx, entry ->
            if (idx > 0) SoftPremiumDivider(insetStart = 66.dp)
            if (entry.isToggle) {
                ChatToggleConnectorRow(
                    connector = entry.connector,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    checked = entry.connected,
                    fontFamily = fontFamily,
                    testTag = entry.tag,
                    onToggle = entry.onClick
                )
            } else {
                BuiltInConnectorRow(
                    connector = entry.connector,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    connected = entry.connected,
                    fontFamily = fontFamily,
                    testTag = entry.tag,
                    onClick = entry.onClick
                )
            }
        }

        if (filteredCustom.isNotEmpty()) {
            if (builtInItems.isNotEmpty()) {
                SoftPremiumDivider(insetStart = 0.dp)
                Spacer(modifier = Modifier.height(14.dp))
                SectionLabel(
                    text = if (isArabic) "مخصصة" else "Custom",
                    fontFamily = fontFamily,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            filteredCustom.forEachIndexed { index, item ->
                if (index > 0) SoftPremiumDivider(insetStart = 66.dp)
                val host = remember(item.endpointUrl) {
                    runCatching { URI(item.endpointUrl).host ?: item.endpointUrl }.getOrDefault(item.endpointUrl)
                }
                val sub = buildString {
                    append(host)
                    if (item.tools.isNotEmpty()) append(" · ${item.tools.size} tools")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clickable(role = Role.Button) { onOpenCustom(item.id) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("connectors_row_custom_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CustomRuntimeBadge(runtime = item.runtime)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.isConnected) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(soft.statusDot)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = soft.inkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else if (q.isEmpty()) {
            SoftPremiumDivider(insetStart = 66.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clickable(role = Role.Button, onClick = onAddCustom)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("connectors_add_custom_empty_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SoftPremiumIconWell(size = 38.dp, cornerRadius = 19.dp) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "إضافة رابط مخصص" else "Add custom connector",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = "Node.js, Python, Go, Rust & HTTPS",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (savedCapabilities.isNotEmpty() && q.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .testTag("connectors_saved_permissions_section"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionLabel(
                    text = if (isArabic) "الأذونات المحفوظة" else "Saved permissions",
                    fontFamily = fontFamily
                )
                androidx.compose.material3.TextButton(
                    onClick = onResetAllPermissions,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("permissions_revoke_all_button")
                ) {
                    Text(
                        text = if (isArabic) "إلغاء الكل" else "Revoke all",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(
                        width = 1.dp,
                        color = soft.inkMuted.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                savedCapabilities.forEachIndexed { idx, cap ->
                    if (idx > 0) SoftPremiumDivider(insetStart = 58.dp)
                    val wsConnector = workspaceConnectorFor(cap.connector)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("saved_permission_row_${cap.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (wsConnector != null) {
                            ConnectorCircleBadge(
                                connector = wsConnector,
                                size = 32.dp,
                                ringColor = soft.inkMuted.copy(alpha = 0.2f),
                                ringWidth = 1.dp
                            )
                        } else {
                            SoftPremiumIconWell(size = 32.dp, cornerRadius = 10.dp) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cap.label(isArabic),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                ),
                                color = soft.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = cap.connector.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                                color = soft.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        androidx.compose.material3.TextButton(
                            onClick = { onRevokeCapability(cap) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("revoke_permission_${cap.id}")
                        ) {
                            Text(
                                text = if (isArabic) "إلغاء" else "Revoke",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            Text(
                text = if (isArabic) {
                    "الأذونات المحفوظة هنا لا تتجاوز صلاحيات نظام Android أو OAuth."
                } else {
                    "Saved permissions never override Android system or OAuth scopes."
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted.copy(alpha = 0.78f),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }

    Text(
        text = if (isArabic) "تُحفظ مفاتيح الجلسة في الذاكرة فقط." else "Session tokens stay in memory only.",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
        color = soft.inkMuted.copy(alpha = 0.72f),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    )
}

@Composable
private fun BuiltInConnectorRow(
    connector: WorkspaceConnector,
    title: String,
    subtitle: String,
    connected: Boolean,
    fontFamily: FontFamily,
    testTag: String,
    onClick: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ConnectorCircleBadge(
            connector = connector,
            size = 38.dp,
            ringColor = soft.hairline,
            ringWidth = 0.8.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                ),
                color = soft.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (connected) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(soft.statusDot)
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = soft.inkMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ChatToggleConnectorRow(
    connector: WorkspaceConnector,
    title: String,
    subtitle: String,
    checked: Boolean,
    fontFamily: FontFamily,
    testTag: String,
    onToggle: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ConnectorCircleBadge(
            connector = connector,
            size = 38.dp,
            ringColor = soft.hairline,
            ringWidth = 0.8.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                ),
                color = soft.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        MinimalSwitch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun GitHubDetailContent(
    state: ExternalConnectorsUiState,
    isEnabledInChat: Boolean,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onToggleInChat: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onSelectRepo: (String) -> Unit,
    onCreateRepo: (String, String, Boolean) -> Unit,
    onOpenTargetPicker: () -> Unit,
    onAskAi: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    // Secrets live strictly in remember (never rememberSaveable) and are cleared on submit.
    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showCreateForm by rememberSaveable { mutableStateOf(false) }
    var newRepoName by rememberSaveable { mutableStateOf("") }
    var newRepoDesc by rememberSaveable { mutableStateOf("") }
    var newRepoPrivate by rememberSaveable { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConnectorCircleBadge(WorkspaceConnector.GITHUB, 38.dp, soft.hairline, 0.8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isGitHubConnected) "@${state.gitHubUsername}" else "GitHub",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (state.isGitHubConnected) {
                            if (isArabic) "نشط في هذه المحادثة" else "Use in this chat"
                        } else {
                            if (isArabic) "أضف رمز الوصول الشخصي (PAT)" else "Connect with Personal Access Token"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                if (state.isGitHubConnected) {
                    MinimalSwitch(checked = isEnabledInChat, onCheckedChange = { onToggleInChat() })
                }
            }

            if (!state.isGitHubConnected) {
                OutlinedTextField(
                    value = patInput,
                    onValueChange = { patInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (isArabic) "رمز الوصول (PAT)" else "Personal Access Token", fontFamily = fontFamily) },
                    placeholder = { Text("ghp_...", fontFamily = FontFamily.Monospace) },
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showToken) "Hide token" else "Show token",
                                tint = soft.inkMuted
                            )
                        }
                    },
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth().testTag("github_token_input")
                )
                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && patInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("github_connect_button"),
                    onClick = {
                        val token = patInput
                        patInput = ""
                        onConnect(token)
                    }
                ) {
                    Text(
                        text = if (isArabic) "اتصال" else "Connect",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (!state.isBusy && patInput.isNotBlank()) soft.primaryInk else soft.inkMuted
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.weight(1f).testTag("github_refresh_button"),
                        onClick = onRefresh
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                        Text(if (isArabic) "تحديث" else "Refresh", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.weight(1f).testTag("github_new_repo_toggle"),
                        onClick = { showCreateForm = !showCreateForm }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                        Text(if (isArabic) "جديد" else "New", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.testTag("github_disconnect_button"),
                        onClick = onDisconnect
                    ) {
                        Icon(Icons.Outlined.LinkOff, contentDescription = if (isArabic) "فصل" else "Disconnect", tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        AnimatedVisibility(visible = state.isGitHubConnected && showCreateForm) {
            SoftPremiumCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = newRepoName,
                    onValueChange = { newRepoName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (isArabic) "اسم المستودع" else "Repository name", fontFamily = fontFamily) },
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth().testTag("github_new_repo_name")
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
                        modifier = Modifier.heightIn(min = 48.dp).testTag("github_repo_private_chip"),
                        onClick = { newRepoPrivate = true }
                    )
                    SoftPremiumPill(
                        text = if (isArabic) "عام" else "Public",
                        selected = !newRepoPrivate,
                        fontFamily = fontFamily,
                        horizontalPadding = 14.dp,
                        verticalPadding = 8.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("github_repo_public_chip"),
                        onClick = { newRepoPrivate = false }
                    )
                }
                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && newRepoName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("github_create_repo_submit"),
                    onClick = {
                        onCreateRepo(newRepoName, newRepoDesc, newRepoPrivate)
                        newRepoName = ""
                        newRepoDesc = ""
                        showCreateForm = false
                    }
                ) {
                    Text(
                        text = if (isArabic) "إنشاء" else "Create",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (!state.isBusy && newRepoName.isNotBlank()) soft.primaryInk else soft.inkMuted
                    )
                }
            }
        }

        if (state.isGitHubConnected) {
            SectionLabel(text = if (isArabic) "المستودعات (${state.gitHubRepos.size})" else "Repositories (${state.gitHubRepos.size})", fontFamily = fontFamily)
            if (state.gitHubRepos.isEmpty()) {
                HubEmptyState(
                    text = if (isArabic) "لا توجد مستودعات بعد." else "No repositories yet.",
                    fontFamily = fontFamily
                )
            } else {
                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    state.gitHubRepos.forEachIndexed { idx, repo ->
                        if (idx > 0) SoftPremiumDivider(insetStart = 46.dp)
                        GitHubRepoRow(
                            repo = repo,
                            selected = repo.fullName == state.selectedGitHubRepo?.fullName,
                            fontFamily = fontFamily,
                            onSelect = { onSelectRepo(repo.fullName) },
                            onOpen = { onOpenExternalUrl(repo.htmlUrl) }
                        )
                    }
                }
                state.selectedGitHubRepo?.let { selected ->
                    val activeBranch = state.selectedGitHubBranch.ifBlank {
                        "dune/${selected.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "changes" }}"
                    }
                    SoftPremiumCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountTree,
                                contentDescription = null,
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isArabic) "الفرع النشط: $activeBranch" else "Target branch: $activeBranch",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = fontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = soft.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isArabic) {
                                        "الفرع ${selected.defaultBranch} محمي — يُرفع إلى فرع منفصل لتجنب التعارض"
                                    } else {
                                        "${selected.defaultBranch} is protected — pushes go to a separate branch"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                                    color = soft.inkMuted
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SoftPremiumSecondaryButton(
                                modifier = Modifier.weight(1f).testTag("github_change_target_button"),
                                onClick = onOpenTargetPicker
                            ) {
                                Text(
                                    text = if (isArabic) "تغيير المستودع/الفرع" else "Change target",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = fontFamily),
                                    color = soft.secondaryInk
                                )
                            }
                            state.lastGitHubCompareUrl?.takeIf { it.isNotBlank() }?.let { compareUrl ->
                                SoftPremiumSecondaryButton(
                                    modifier = Modifier.weight(1f).testTag("github_open_compare_button"),
                                    onClick = { onOpenExternalUrl(compareUrl) }
                                ) {
                                    Text(
                                        text = if (isArabic) "مراجعة PR" else "Compare / PR",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = fontFamily),
                                        color = soft.secondaryInk
                                    )
                                }
                            }
                        }
                    }
                    SoftPremiumPrimaryButton(
                        modifier = Modifier.fillMaxWidth().testTag("github_ask_ai_button"),
                        onClick = {
                            onAskAi(
                                if (isArabic) "ساعدني في تطوير مشروع لمستودع GitHub: ${selected.fullName} (على الفرع الآمن $activeBranch، دون تعديل ${selected.defaultBranch})."
                                else "Help me build and push features for my GitHub repository ${selected.fullName} (on safe branch $activeBranch, keeping ${selected.defaultBranch} protected)."
                            )
                        }
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = soft.primaryInk, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (isArabic) "استخدم ${selected.name} في الشات" else "Use ${selected.name} in chat",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                            color = soft.primaryInk,
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GitHubRepoRow(
    repo: GitHubRepoSummary,
    selected: Boolean,
    fontFamily: FontFamily,
    onSelect: () -> Unit,
    onOpen: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.FolderOpen,
            contentDescription = null,
            tint = if (selected) soft.inkPrimary else soft.inkMuted,
            modifier = Modifier.size(19.dp)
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
                if (repo.isPrivate) "Private" else "Public"
            ).joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted,
                maxLines = 1
            )
        }
        IconButton(onClick = onOpen) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open repository",
                tint = soft.inkMuted,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun FirebaseDetailContent(
    state: ExternalConnectorsUiState,
    isEnabledInChat: Boolean,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onToggleInChat: () -> Unit,
    onConnect: (String, String, Boolean, String) -> Unit,
    onDisconnect: () -> Unit,
    onLoadDocs: (String, String) -> Unit,
    onCreateDoc: (String, String, String, String) -> Unit,
    onAskAi: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var projectId by rememberSaveable(state.firebaseProjectId) { mutableStateOf(state.firebaseProjectId) }
    var collection by rememberSaveable(state.firebaseCollection) { mutableStateOf(state.firebaseCollection.ifBlank { "items" }) }
    var secretInput by remember { mutableStateOf("") }
    var isApiKeyMode by rememberSaveable { mutableStateOf(true) }
    var showSecret by remember { mutableStateOf(false) }
    var showNewDoc by rememberSaveable { mutableStateOf(false) }
    var newDocId by rememberSaveable { mutableStateOf("") }
    var newDocJson by rememberSaveable { mutableStateOf("{\"title\": \"Hello\", \"active\": true}") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConnectorCircleBadge(WorkspaceConnector.FIREBASE, 38.dp, soft.hairline, 0.8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isFirebaseConnected) state.firebaseProjectId else "Firebase",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (state.isFirebaseConnected) {
                            if (isArabic) "نشط في هذه المحادثة" else "Use in this chat"
                        } else "Cloud Firestore",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                if (state.isFirebaseConnected) {
                    MinimalSwitch(checked = isEnabledInChat, onCheckedChange = { onToggleInChat() })
                }
            }

            OutlinedTextField(
                value = projectId,
                onValueChange = { projectId = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text("Project ID", fontFamily = fontFamily) },
                colors = minimalFieldColors(soft),
                modifier = Modifier.fillMaxWidth().testTag("firebase_project_id_input")
            )

            OutlinedTextField(
                value = collection,
                onValueChange = { collection = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (isArabic) "المجموعة" else "Collection", fontFamily = fontFamily) },
                colors = minimalFieldColors(soft),
                modifier = Modifier.fillMaxWidth().testTag("firebase_collection_input")
            )

            if (!state.isFirebaseConnected) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftPremiumPill(
                        text = "API key",
                        selected = isApiKeyMode,
                        fontFamily = fontFamily,
                        horizontalPadding = 14.dp,
                        verticalPadding = 8.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("firebase_mode_apikey"),
                        onClick = { isApiKeyMode = true }
                    )
                    SoftPremiumPill(
                        text = "OAuth",
                        selected = !isApiKeyMode,
                        fontFamily = fontFamily,
                        horizontalPadding = 14.dp,
                        verticalPadding = 8.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("firebase_mode_oauth"),
                        onClick = { isApiKeyMode = false }
                    )
                }
                OutlinedTextField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (isApiKeyMode) "Web API Key" else "OAuth Token", fontFamily = fontFamily) },
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showSecret) "Hide" else "Show",
                                tint = soft.inkMuted
                            )
                        }
                    },
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth().testTag("firebase_secret_input")
                )
                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && projectId.isNotBlank() && collection.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("firebase_connect_button"),
                    onClick = {
                        val sec = secretInput
                        secretInput = ""
                        onConnect(projectId, sec, isApiKeyMode, collection)
                    }
                ) {
                    Text(
                        text = if (isArabic) "اتصال" else "Connect",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (!state.isBusy && projectId.isNotBlank() && collection.isNotBlank()) soft.primaryInk else soft.inkMuted
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.weight(1f).testTag("firebase_reload_button"),
                        onClick = { onLoadDocs(projectId, collection) }
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                        Text(if (isArabic) "تحديث" else "Reload", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.weight(1f).testTag("firebase_new_doc_toggle"),
                        onClick = { showNewDoc = !showNewDoc }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                        Text(if (isArabic) "مستند" else "New", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    SoftPremiumSecondaryButton(
                        modifier = Modifier.testTag("firebase_disconnect_button"),
                        onClick = onDisconnect
                    ) {
                        Icon(Icons.Outlined.LinkOff, contentDescription = if (isArabic) "فصل" else "Disconnect", tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        AnimatedVisibility(visible = state.isFirebaseConnected && showNewDoc) {
            SoftPremiumCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = newDocId,
                    onValueChange = { newDocId = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (isArabic) "المعرف (اختياري)" else "Document ID (optional)", fontFamily = fontFamily) },
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newDocJson,
                    onValueChange = { newDocJson = it },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("JSON", fontFamily = fontFamily) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    colors = minimalFieldColors(soft),
                    modifier = Modifier.fillMaxWidth().testTag("firebase_new_doc_json")
                )
                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && projectId.isNotBlank() && collection.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("firebase_create_doc_button"),
                    onClick = {
                        onCreateDoc(projectId, collection, newDocId, newDocJson)
                        showNewDoc = false
                    }
                ) {
                    Text(
                        text = if (isArabic) "حفظ" else "Save",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (!state.isBusy && projectId.isNotBlank() && collection.isNotBlank()) soft.primaryInk else soft.inkMuted
                    )
                }
            }
        }

        if (state.isFirebaseConnected) {
            SectionLabel(text = if (isArabic) "المستندات (${state.firebaseDocs.size})" else "Documents (${state.firebaseDocs.size})", fontFamily = fontFamily)
            if (state.firebaseDocs.isEmpty()) {
                HubEmptyState(
                    text = if (isArabic) "لا توجد مستندات." else "No documents in this collection.",
                    fontFamily = fontFamily
                )
            } else {
                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    state.firebaseDocs.forEachIndexed { idx, doc ->
                        if (idx > 0) SoftPremiumDivider(insetStart = 16.dp)
                        FirebaseDocRow(doc = doc, fontFamily = fontFamily)
                    }
                }
            }
            SoftPremiumSecondaryButton(
                modifier = Modifier.fillMaxWidth().testTag("firebase_ask_ai_button"),
                onClick = {
                    onAskAi("Using my Firebase project '${state.firebaseProjectId}' and collection '${state.firebaseCollection}', help me design clean Firestore security rules and a repository.")
                }
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                Text(if (isArabic) "تصميم المخطط في الشات" else "Design schema in chat", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun FirebaseDocRow(doc: FirebaseDocItem, fontFamily: FontFamily) {
    val soft = rememberSoftPremiumTokens()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = doc.id,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
            color = soft.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = doc.fieldsPreview,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
            color = soft.inkMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MapsDetailContent(
    state: ExternalConnectorsUiState,
    isEnabledInChat: Boolean,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onToggleInChat: () -> Unit,
    onSetApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSearch: (String) -> Unit,
    onAskAi: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var query by rememberSaveable(state.mapsLastQuery) { mutableStateOf(state.mapsLastQuery) }
    var showKeyPanel by rememberSaveable { mutableStateOf(false) }
    var mapsKeyInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConnectorCircleBadge(WorkspaceConnector.MAPS, 38.dp, soft.hairline, 0.8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "الخرائط" else "Maps",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (state.isMapsCustomKeyActive) "Google Places" else "OpenStreetMap Live",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                MinimalSwitch(checked = isEnabledInChat, onCheckedChange = { onToggleInChat() })
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (isArabic) "ابحث عن مكان" else "Search place", fontFamily = fontFamily) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = soft.inkMuted) },
                colors = minimalFieldColors(soft),
                modifier = Modifier.fillMaxWidth().testTag("maps_search_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SoftPremiumPrimaryButton(
                    enabled = !state.isBusy && query.trim().length >= 2,
                    modifier = Modifier.weight(1f).testTag("maps_search_button"),
                    onClick = { onSearch(query) }
                ) {
                    Text(
                        text = if (isArabic) "بحث" else "Search",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = if (!state.isBusy && query.trim().length >= 2) soft.primaryInk else soft.inkMuted
                    )
                }
                SoftPremiumSecondaryButton(
                    modifier = Modifier.testTag("maps_key_toggle_button"),
                    onClick = { showKeyPanel = !showKeyPanel }
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = "API Key", tint = soft.secondaryInk, modifier = Modifier.size(18.dp))
                }
            }

            AnimatedVisibility(visible = showKeyPanel) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mapsKeyInput,
                        onValueChange = { mapsKeyInput = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Google Places API Key", fontFamily = fontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = minimalFieldColors(soft),
                        modifier = Modifier.fillMaxWidth().testTag("maps_api_key_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftPremiumSecondaryButton(
                            modifier = Modifier.weight(1f).testTag("maps_save_key_button"),
                            onClick = {
                                val k = mapsKeyInput
                                mapsKeyInput = ""
                                showKeyPanel = false
                                onSetApiKey(k)
                            }
                        ) {
                            Text(if (isArabic) "حفظ" else "Apply", fontFamily = fontFamily, color = soft.secondaryInk, style = MaterialTheme.typography.labelLarge)
                        }
                        if (state.isMapsCustomKeyActive) {
                            SoftPremiumSecondaryButton(
                                modifier = Modifier.testTag("maps_clear_key_button"),
                                onClick = onClearApiKey
                            ) {
                                Text(if (isArabic) "مسح" else "Clear", fontFamily = fontFamily, color = soft.secondaryInk, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        if (state.mapsResults.isNotEmpty()) {
            SectionLabel(text = "${state.mapsProviderLabel.ifBlank { "Results" }} (${state.mapsResults.size})", fontFamily = fontFamily)
            SoftPremiumCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                state.mapsResults.forEachIndexed { idx, place ->
                    if (idx > 0) SoftPremiumDivider(insetStart = 16.dp)
                    MapsPlaceRow(
                        place = place,
                        fontFamily = fontFamily,
                        onOpen = { onOpenExternalUrl(place.mapsUrl) },
                        onDirections = {
                            onOpenExternalUrl(MapsConnectorService.buildGoogleMapsDirectionsUrl("${place.latitude},${place.longitude}"))
                        }
                    )
                }
            }
            SoftPremiumSecondaryButton(
                modifier = Modifier.fillMaxWidth().testTag("maps_ask_ai_button"),
                onClick = {
                    val summary = state.mapsResults.take(5).joinToString("; ") { "${it.name} (${it.address})" }
                    onAskAi("Help me choose and plan a route across these places from '${state.mapsLastQuery}': $summary")
                }
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                Text(if (isArabic) "تخطيط المسار في الشات" else "Plan route in chat", fontFamily = fontFamily, color = soft.secondaryInk, modifier = Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MapsPlaceRow(
    place: MapsPlaceResult,
    fontFamily: FontFamily,
    onOpen: () -> Unit,
    onDirections: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = place.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.Medium),
                color = soft.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = place.address,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                color = soft.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onDirections) {
            Icon(Icons.Outlined.Directions, contentDescription = "Directions", tint = soft.inkPrimary, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onOpen) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in Maps", tint = soft.inkMuted, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun WorkspaceDetailContent(
    isAuthorized: Boolean,
    activeConnectorIds: Set<String>,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onToggleConnector: (String) -> Unit,
    onConnectWorkspace: () -> Unit,
    onDisconnectWorkspace: () -> Unit = {},
    onOpenAiTaskHub: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ConnectorCircleBadge(WorkspaceConnector.DRIVE, 38.dp, soft.hairline, 0.8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google Workspace",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isAuthorized) {
                            if (isArabic) "متصل عبر OAuth" else "Connected via OAuth"
                        } else {
                            if (isArabic) "ربط بنقرة واحدة عبر Google" else "One-click Google OAuth"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = if (isAuthorized) soft.statusDot else soft.inkMuted
                    )
                }
            }
            SoftPremiumPrimaryButton(
                modifier = Modifier.fillMaxWidth().testTag("workspace_connect_button"),
                onClick = onConnectWorkspace
            ) {
                Icon(Icons.Outlined.Cloud, contentDescription = null, tint = soft.primaryInk, modifier = Modifier.size(17.dp))
                Text(
                    text = if (isAuthorized) (if (isArabic) "إعادة الربط" else "Reconnect") else (if (isArabic) "ربط حساب Google" else "Connect Google"),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                    color = soft.primaryInk,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            if (isAuthorized) {
                SoftPremiumSecondaryButton(
                    modifier = Modifier.fillMaxWidth().testTag("workspace_disconnect_button"),
                    onClick = onDisconnectWorkspace
                ) {
                    Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isArabic) "فصل حساب Google" else "Disconnect Google",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(text = if (isArabic) "نشط في هذه المحادثة" else "In this chat", fontFamily = fontFamily)
            SoftPremiumCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                val services = listOf(
                    Triple(WorkspaceConnector.DRIVE, "Google Drive", if (isArabic) "الملفات السحابية" else "Files & notebooks"),
                    Triple(WorkspaceConnector.GMAIL, "Gmail", if (isArabic) "الرسائل والمسودات" else "Email & drafts"),
                    Triple(WorkspaceConnector.DOCS, "Google Docs", if (isArabic) "المستندات" else "Documents"),
                    Triple(WorkspaceConnector.SHEETS, "Google Sheets", if (isArabic) "الجداول" else "Spreadsheets")
                )
                services.forEachIndexed { idx, (conn, title, sub) ->
                    if (idx > 0) SoftPremiumDivider(insetStart = 66.dp)
                    ChatToggleConnectorRow(
                        connector = conn,
                        title = title,
                        subtitle = sub,
                        checked = conn.id in activeConnectorIds,
                        fontFamily = fontFamily,
                        testTag = "workspace_toggle_${conn.id}",
                        onToggle = { onToggleConnector(conn.id) }
                    )
                }
            }
        }

        SoftPremiumSecondaryButton(
            modifier = Modifier.fillMaxWidth().testTag("workspace_open_ai_tasks_button"),
            onClick = onOpenAiTaskHub
        ) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
            Text(
                text = if (isArabic) "فتح مهام AI" else "Open AI Tasks",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                color = soft.secondaryInk,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp
        ),
        color = soft.inkMuted,
        modifier = modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun MinimalSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val soft = rememberSoftPremiumTokens()
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.scale(0.84f),
        colors = SwitchDefaults.colors(
            checkedThumbColor = soft.primaryInk,
            checkedTrackColor = soft.primaryBg,
            uncheckedThumbColor = if (soft.isDark) Color(0xFFB5B5B0) else Color.White,
            uncheckedTrackColor = soft.subtleFillStrong,
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun HubBanner(text: String, isError: Boolean, fontFamily: FontFamily, isRtl: Boolean) {
    val colors = DuneTheme.colors
    val soft = rememberSoftPremiumTokens()
    val bg = if (isError) colors.danger.copy(alpha = 0.14f) else soft.statusDot.copy(alpha = 0.14f)
    val fg = if (isError) colors.danger else if (soft.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = fontFamily,
                textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
            ),
            color = fg
        )
    }
}

@Composable
private fun HubEmptyState(text: String, fontFamily: FontFamily) {
    val soft = rememberSoftPremiumTokens()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(soft.cardSurface)
            .border(0.6.dp, soft.hairline, RoundedCornerShape(18.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
            color = soft.inkMuted
        )
    }
}
