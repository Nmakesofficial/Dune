package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import com.example.security.AppLog
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiTaskStore
import com.example.data.AppAnalytics
import com.example.data.AppError
import com.example.data.ChatHistoryStore
import com.example.memory.AiMemoryState
import com.example.memory.AiMemoryStore
import com.example.memory.MemoryAndHistoryToolProvider
import com.example.memory.MemoryCategory
import com.example.data.ChatReplyRepository
import com.example.data.ColabMcpAgentContext
import com.example.data.ColabMcpClient
import com.example.data.ColabMcpIntentHelper
import com.example.data.ConnectorAction
import com.example.data.ConnectorAvailabilityProvider
import com.example.data.ConnectorCapability
import com.example.data.ConnectorCommand
import com.example.data.ConnectorConfirmationGate
import com.example.data.ConnectorConnectionStatus
import com.example.data.ConnectorId
import com.example.data.ConnectorIntentParser
import com.example.data.ConnectorPermissionDecision
import com.example.data.ConnectorPermissionManager
import com.example.data.ConnectorPermissionScope
import com.example.data.ConnectorResult
import com.example.data.ConnectorTokenVault
import com.example.data.ConnectorToolResult
import com.example.data.DeviceLocationOutcome
import com.example.data.PendingPermissionRequestUi
import com.example.data.ConnectorsStore
import com.example.data.CustomConnectorClient
import com.example.data.CustomConnectorTemplateBuilder
import com.example.data.CustomConnectorTokenRegistry
import com.example.data.CustomConnectorTools
import com.example.data.ExternalConnectorCredentials
import com.example.data.FirebaseConnectorService
import com.example.data.FirebaseFirestoreTools
import com.example.data.GeminiAiErrorMapper
import com.example.data.GeminiChatReplyRepository
import com.example.data.GeminiRateLimitException
import com.example.data.GitHubBranchPolicy
import com.example.data.GitHubConnectorService
import com.example.data.GitHubConnectorTools
import com.example.data.ConnectorAccountManager
import com.example.data.ConnectorRegistry
import com.example.data.ConversationToolManager
import com.example.data.GoogleDriveConnectorTools
import com.example.data.GoogleDriveWorkspaceService
import com.example.data.GoogleWorkspaceAuthManager
import com.example.data.GoogleWorkspaceAuthStatus
import com.example.data.GoogleWorkspaceConnectorTools
import com.example.data.GoogleWorkspaceHttpException
import com.example.data.GoogleWorkspaceTaskService
import com.example.data.InputTooLargeException
import com.example.data.MapsConnectorService
import com.example.data.MapsConnectorTools
import com.example.data.MapsLocationHelper
import com.example.data.MarketDataService
import com.example.data.NotebookFormatConverter
import com.example.data.OAuthManager
import com.example.data.PartialStreamException
import com.example.notifications.AppNotificationManager
import com.example.notifications.AutomationIntentParser
import com.example.notifications.AutomationType
import com.example.notifications.NotificationAutomation
import com.example.notifications.NotificationAutomationScheduler
import com.example.notifications.NotificationAutomationStore
import com.example.notifications.NotificationDeepLink
import com.example.notifications.NotificationPreferences
import com.example.service.GenerationKeepAliveService
import com.example.data.PreferencesRepository
import com.example.data.SavedAiTaskData
import com.example.data.SavedConnectorMetadata
import com.example.data.WebsiteMcpAgentContext
import com.example.data.WebsiteMcpClient
import com.example.data.WebsiteMcpTemplateBuilder
import com.example.data.WebsiteMcpTokenRegistry
import com.example.data.WorkspaceAuthOutcome
import com.example.data.WorkspaceAuthScope
import com.example.security.CrashlyticsReporter
import com.example.model.AdsPreferences
import com.example.model.AiTaskCategory
import com.example.model.AiTaskRunRecord
import com.example.model.AiTaskRunStatus
import com.example.model.AiTaskUiState
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.ArtifactCategory
import com.example.model.AttachedUserFile
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import com.example.model.ChatUiState
import com.example.model.ConnectorHubTab
import com.example.model.CustomConnectorItem
import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorRuntime
import com.example.model.CustomConnectorTool
import com.example.model.ExternalConnectorsUiState
import com.example.model.WebsiteMcpSite
import com.example.model.WebsiteMcpTool
import com.example.model.WorkspaceConnector
import com.example.model.DunePreferences
import com.example.model.EnglishFontStyle
import com.example.model.GeneratedImagePreview
import com.example.model.HighlightTone
import com.example.model.MessageFeedback
import com.example.model.PaperParagraph
import com.example.model.ParentalControlsConfig
import com.example.model.ReplyMode
import com.example.model.SellerListingData
import com.example.model.ShoppingOffer
import com.example.model.StoryPaperData
import com.example.model.SubscriptionPlan
import com.example.model.SystemVoiceOption
import com.example.model.TrainingDataPrefs
import com.example.model.VoicePreset
import com.example.model.VoiceSessionState
import com.example.model.GmailInboxWidgetData
import com.example.model.WishlistItem
import org.json.JSONObject
import com.example.ui.theme.detectLanguagesInText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val replyRepository: ChatReplyRepository = GeminiChatReplyRepository(application)
    private val preferencesRepository = PreferencesRepository(application)
    private val chatHistoryStore = ChatHistoryStore(application)
    private val aiTaskStore = AiTaskStore(application)
    private val connectorsStore = ConnectorsStore(application)
    private val googleDriveService = GoogleDriveWorkspaceService()
    private val workspaceTaskService = GoogleWorkspaceTaskService()
    private val colabMcpClient = ColabMcpClient()
    private val websiteMcpClient = WebsiteMcpClient()
    private val gitHubService = GitHubConnectorService()
    private val firebaseService = FirebaseConnectorService()
    private val mapsService = MapsConnectorService()
    private val customConnectorClient = CustomConnectorClient()
    val browserController = com.example.browser.BrowserController(application, viewModelScope)

    private val initialDeviceLanguage = PreferencesRepository.resolveDeviceDefaultLanguage(application)
    private val _uiState = MutableStateFlow(
        ChatUiState(
            preferences = DunePreferences(
                language = initialDeviceLanguage,
                voiceLanguage = initialDeviceLanguage
            ),
            verseSeed = Random.nextInt(0, 1000)
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var replyJob: Job? = null
    @Volatile private var activeReplyGenerationId: Long = 0L

    /** uid whose chats are currently loaded; null while signed out or while switching accounts. */
    private val historyOwner = MutableStateFlow<String?>(null)
    private var historyLoadJob: Job? = null
    private var pendingWorkspaceAction: (suspend (String) -> Unit)? = null
    private var pendingWorkspaceUnavailableAction: ((String) -> Unit)? = null
    private var pendingTaskWorkspaceAction: (suspend (String) -> Unit)? = null
    private var pendingConsentScope: WorkspaceAuthScope = WorkspaceAuthScope.DRIVE_AND_COLAB
    val connectorPermissionManager = ConnectorPermissionManager(
        application.getSharedPreferences(ConnectorPermissionManager.PREFS_NAME, Context.MODE_PRIVATE)
    )
    private var pendingPermissionDeferred: CompletableDeferred<ConnectorPermissionDecision>? = null
    private var pendingOsLocationDeferred: CompletableDeferred<Boolean>? = null
    val connectorConfirmationGate = ConnectorConfirmationGate { pending ->
        _uiState.update { it.copy(pendingConnectorConfirmation = pending) }
    }
    private val notificationStore = NotificationAutomationStore(application)
    private val _notificationPrefs = MutableStateFlow(notificationStore.loadPreferences())
    val notificationPrefs: StateFlow<NotificationPreferences> = _notificationPrefs.asStateFlow()
    private val _notificationAutomations = MutableStateFlow(notificationStore.loadAutomations())
    val notificationAutomations: StateFlow<List<NotificationAutomation>> = _notificationAutomations.asStateFlow()
    private val aiMemoryStore = AiMemoryStore(application)
    private val _aiMemoryState = MutableStateFlow(aiMemoryStore.load(null))
    val aiMemoryState: StateFlow<AiMemoryState> = _aiMemoryState.asStateFlow()

    private data class TurnOptions(
        val thinking: Boolean,
        val agent: Boolean,
        val createImage: Boolean,
        val mode: ReplyMode,
        val isVoiceTurn: Boolean
    )

    private val turnOptions = mutableMapOf<String, TurnOptions>()
    private var dictationBase = ""

    @OptIn(FlowPreview::class)
    private fun startHistoryAutosave() {
        viewModelScope.launch {
            combine(_uiState.map { it.sessions }.distinctUntilChanged(), historyOwner) { sessions, uid -> uid to sessions }
                .debounce(HISTORY_SAVE_DEBOUNCE_MS)
                .collect { (uid, sessions) ->
                    // Checked after the debounce so a stale snapshot of a previous account is never written.
                    if (uid != null && uid == historyOwner.value) {
                        chatHistoryStore.save(uid, sessions)
                    }
                }
        }
    }

    /**
     * Called whenever the Firebase user changes (cold start, sign-in, sign-out, account switch).
     * Chats are stored per uid: the previous account's chats are removed from memory first, then the
     * new account's saved chats are loaded. Signing out keeps the files, so chats return after sign-in.
     */
    fun onAuthUserChanged(uid: String?) {
        val normalized = uid?.takeIf { it.isNotBlank() }
        if (normalized == historyOwner.value && (normalized != null || _uiState.value.sessions.isEmpty())) return
        historyLoadJob?.cancel()
        replyJob?.cancel()
        // Flush the outgoing account's chats right away so nothing typed in the last moments is lost.
        historyOwner.value?.let { previousUid ->
            val snapshot = _uiState.value.sessions
            viewModelScope.launch { chatHistoryStore.save(previousUid, snapshot) }
        }
        historyOwner.value = null // pause autosave while the in-memory chats are swapped
        pendingTaskWorkspaceAction = null
        pendingConsentScope = WorkspaceAuthScope.DRIVE_AND_COLAB
        connectorConfirmationGate.clearAll()
        GoogleWorkspaceAuthManager.clearCachedToken(clearVault = false)
        ConnectorTokenVault.setScope(normalized)
        GoogleWorkspaceAuthManager.hydrateFromVault()
        browserController.clearAllSessionData()
        _aiMemoryState.value = aiMemoryStore.load(normalized)
        _uiState.update { it.withFreshChatContext(sessions = emptyList()) }
        if (normalized == null) return
        historyLoadJob = viewModelScope.launch {
            val saved = chatHistoryStore.load(normalized)
            val savedTasks = aiTaskStore.load(normalized)
            val savedConnMeta = connectorsStore.load(normalized)
            val restoredCustoms = savedConnMeta.customConnectors.map { item ->
                val hasToken = CustomConnectorTokenRegistry.hasToken(item.id)
                item.copy(hasTokenInSession = hasToken, isConnected = hasToken && item.tools.isNotEmpty())
            }
            val restoredSites = savedTasks.websites.map { site ->
                site.copy(hasTokenInSession = WebsiteMcpTokenRegistry.hasToken(site.id))
            }
            _uiState.update { state ->
                // Keep anything the person already started while the saved chats were loading.
                val extra = saved.filterNot { old -> state.sessions.any { it.id == old.id } }
                state.copy(
                    sessions = (state.sessions + extra).sortedByDescending { it.updatedAtMillis },
                    aiTaskState = state.aiTaskState.copy(
                        connectedWebsites = restoredSites.ifEmpty { state.aiTaskState.connectedWebsites },
                        recentRuns = savedTasks.runs.ifEmpty { state.aiTaskState.recentRuns },
                        selectedWebsiteId = state.aiTaskState.selectedWebsiteId
                            ?: restoredSites.firstOrNull()?.id
                    ),
                    connectorsState = state.connectorsState.copy(
                        isGitHubConnected = ExternalConnectorCredentials.gitHubToken != null,
                        gitHubUsername = savedConnMeta.gitHubUsername,
                        selectedGitHubRepoFullName = savedConnMeta.selectedGitHubRepo.ifBlank { null },
                        selectedGitHubBranch = savedConnMeta.selectedGitHubBranch,
                        hasChosenGitHubTarget = savedConnMeta.hasChosenGitHubTarget,
                        isFirebaseConnected = ExternalConnectorCredentials.firebaseToken != null ||
                            ExternalConnectorCredentials.firebaseApiKey != null,
                        firebaseProjectId = savedConnMeta.firebaseProjectId,
                        firebaseCollection = savedConnMeta.firebaseCollection.ifBlank { "items" },
                        isMapsCustomKeyActive = ExternalConnectorCredentials.googleMapsApiKey != null,
                        mapsLastQuery = savedConnMeta.mapsLastQuery,
                        customConnectors = restoredCustoms,
                        selectedCustomConnectorId = restoredCustoms.firstOrNull()?.id
                    )
                )
            }
            historyOwner.value = normalized
        }
    }

    private fun ChatUiState.withFreshChatContext(sessions: List<ChatSession>): ChatUiState = copy(
        sessions = sessions,
        activeSessionId = null,
        ghostMessages = emptyList(),
        isGhostMode = false,
        isGenerating = false,
        streamingMessageId = null,
        browserActivity = null,
        liveProgress = null,
        pendingImageUri = null,
        pendingImageUris = emptyList(),
        pendingFiles = emptyList(),
        inputText = "",
        drawerSearchQuery = "",
        openPaperMessageId = null,
        openDevMessageId = null,
        playingPaperMessageId = null,
        playingParagraphIndex = -1,
        speakingMessageId = null,
        transferSessionId = null,
        draftConnectorIds = emptySet(),
        isConnectorsPopoverOpen = false,
        isConnectorsHubOpen = false,
        connectorsState = ExternalConnectorsUiState(),
        isAiTaskSheetOpen = false,
        aiTaskState = AiTaskUiState(
            isGoogleTaskAuthorized = GoogleWorkspaceAuthManager.taskStatus.value == GoogleWorkspaceAuthStatus.CONNECTED
        ),
        replyMode = ReplyMode.CHAT,
        isAgentModeEnabled = false,
        isCreateImageMode = false,
        verseSeed = verseSeed + 1
    )

    init {
        ConnectorTokenVault.init(application)
        GoogleWorkspaceAuthManager.hydrateFromVault()
        NotificationAutomationScheduler.scheduleAllEnabled(application)
        startHistoryAutosave()
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                AppAnalytics.setConsent(prefs.analyticsConsent)
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        hasLoadedPreferences = true
                    )
                }
            }
        }
        viewModelScope.launch {
            GoogleWorkspaceAuthManager.status.collect { status ->
                _uiState.update {
                    it.copy(isGoogleWorkspaceAuthorized = status == GoogleWorkspaceAuthStatus.CONNECTED)
                }
            }
        }
        viewModelScope.launch {
            GoogleWorkspaceAuthManager.taskStatus.collect { status ->
                _uiState.update {
                    it.copy(
                        aiTaskState = it.aiTaskState.copy(
                            isGoogleTaskAuthorized = status == GoogleWorkspaceAuthStatus.CONNECTED
                        )
                    )
                }
            }
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value) }
    }

    fun onDrawerSearchQueryChanged(query: String) {
        _uiState.update { it.copy(drawerSearchQuery = query) }
    }

    fun onImageSelected(uriString: String?) {
        onImagesSelected(listOfNotNull(uriString))
    }

    fun onImagesSelected(uris: List<String>) {
        if (uris.isEmpty()) return
        _uiState.update { state ->
            val merged = (state.allPendingImageUris + uris).distinct().take(8)
            state.copy(
                pendingImageUri = merged.firstOrNull(),
                pendingImageUris = merged,
            )
        }
    }

    fun removePendingImage(uri: String) {
        _uiState.update { state ->
            val next = state.allPendingImageUris.filterNot { it == uri }
            state.copy(
                pendingImageUri = next.firstOrNull(),
                pendingImageUris = next
            )
        }
    }

    fun clearPendingImage() {
        _uiState.update {
            it.copy(
                pendingImageUri = null,
                pendingImageUris = emptyList()
            )
        }
    }

    fun onFilesSelected(files: List<AttachedUserFile>) {
        if (files.isEmpty()) return
        _uiState.update { state ->
            val merged = (state.pendingFiles + files).distinctBy { it.uri }.take(8)
            state.copy(
                pendingFiles = merged,
            )
        }
    }

    fun removePendingFile(uri: String) {
        _uiState.update { state ->
            state.copy(pendingFiles = state.pendingFiles.filterNot { it.uri == uri })
        }
    }

    fun toggleThinking() {
        _uiState.update { it.copy(isThinkingEnabled = !it.isThinkingEnabled) }
    }

    fun toggleAgentMode() {
        _uiState.update {
            val next = !it.isAgentModeEnabled
            it.copy(
                isAgentModeEnabled = next,
                isCreateImageMode = if (next) false else it.isCreateImageMode,
                replyMode = if (next) ReplyMode.CHAT else it.replyMode
            )
        }
    }

    fun toggleCreateImageMode() {
        _uiState.update {
            val next = !it.isCreateImageMode
            it.copy(
                isCreateImageMode = next,
                isAgentModeEnabled = if (next) false else it.isAgentModeEnabled,
                replyMode = if (next) ReplyMode.CHAT else it.replyMode
            )
        }
    }

    fun setReplyMode(mode: ReplyMode) {
        _uiState.update {
            it.copy(
                replyMode = mode,
                isAgentModeEnabled = if (mode != ReplyMode.CHAT) false else it.isAgentModeEnabled,
                isCreateImageMode = if (mode != ReplyMode.CHAT) false else it.isCreateImageMode
            )
        }
    }

    fun toggleConnector(connectorId: String) {
        val turningOn = connectorId !in _uiState.value.activeConnectorIds
        mutateActiveConnectors { current ->
            if (connectorId in current) current - connectorId else current + connectorId
        }
        if (turningOn && connectorId == WorkspaceConnector.DRIVE.id) {
            ensureGoogleWorkspaceAuthorized(scope = WorkspaceAuthScope.DRIVE_ONLY, silentOnly = false)
        } else if (turningOn && connectorId == WorkspaceConnector.COLAB_MCP.id) {
            ensureGoogleWorkspaceAuthorized(scope = WorkspaceAuthScope.COLAB_ONLY, silentOnly = false)
        } else if (turningOn && (connectorId == WorkspaceConnector.GMAIL.id || connectorId == WorkspaceConnector.DOCS.id || connectorId == WorkspaceConnector.SHEETS.id)) {
            ensureGoogleTasksAuthorized(silentOnly = false)
        }
    }

    /**
     * One-click OAuth toggle for the on-screen connectors sheet.
     * - If the service isn't authorized yet, enables it in chat and immediately starts Play Services OAuth.
     * - If already authorized, toggles it on/off in the current chat without re-prompting OAuth.
     */
    fun connectOneClickConnector(connector: WorkspaceConnector) {
        val state = _uiState.value
        val isAr = state.preferences.language == AppLanguage.ARABIC
        val isActive = connector.id in state.activeConnectorIds
        val label = ConnectorIntentParser.displayName(connector, isAr)
        when (connector) {
            WorkspaceConnector.DRIVE -> {
                mutateActiveConnectors { it + connector.id }
                if (state.isGoogleWorkspaceAuthorized) {
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = if (isAr) "تم ربط $label" else "$label connected"
                        )
                    }
                } else {
                    ensureGoogleWorkspaceAuthorized(
                        scope = WorkspaceAuthScope.DRIVE_ONLY,
                        silentOnly = false
                    ) {
                        _uiState.update {
                            it.copy(
                                statusBannerMessage = if (isAr) "تم ربط Google Drive" else "Google Drive connected"
                            )
                        }
                    }
                }
            }
            WorkspaceConnector.COLAB_MCP -> {
                mutateActiveConnectors { it + connector.id }
                if (GoogleWorkspaceAuthManager.getValidCachedColabToken() != null) {
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = if (isAr) "تم ربط $label" else "$label connected"
                        )
                    }
                } else {
                    ensureGoogleWorkspaceAuthorized(
                        scope = WorkspaceAuthScope.COLAB_ONLY,
                        silentOnly = false
                    ) {
                        _uiState.update {
                            it.copy(
                                statusBannerMessage = if (isAr) "تم ربط Google Colab MCP" else "Google Colab MCP connected"
                            )
                        }
                    }
                }
            }
            WorkspaceConnector.GMAIL,
            WorkspaceConnector.DOCS,
            WorkspaceConnector.SHEETS -> {
                mutateActiveConnectors { it + connector.id }
                if (state.aiTaskState.isGoogleTaskAuthorized) {
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = if (isAr) "تم ربط $label" else "$label connected"
                        )
                    }
                } else {
                    ensureGoogleTasksAuthorized(silentOnly = false) {
                        _uiState.update {
                            it.copy(
                                statusBannerMessage = if (isAr) {
                                    "تم ربط Gmail وDocs وSheets بنجاح"
                                } else {
                                    "Gmail, Docs & Sheets connected"
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                if (!isActive) mutateActiveConnectors { it + connector.id }
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) "تم ربط $label" else "$label connected"
                    )
                }
            }
        }
    }

    /**
     * Explicit one-tap disconnect for the on-screen connectors bottom card and AI prompt commands.
     * Immediately removes the connector from the active session and shows live feedback.
     */
    fun disconnectOneClickConnector(connector: WorkspaceConnector) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val label = ConnectorIntentParser.displayName(connector, isAr)
        mutateActiveConnectors { current -> current - connector.id }
        _uiState.update {
            it.copy(
                statusBannerMessage = if (isAr) {
                    "تم إيقاف $label في هذه المحادثة (الحساب لا يزال متصلاً)"
                } else {
                    "$label turned off for this chat — account stays connected"
                }
            )
        }
    }

    fun disconnectGoogleWorkspace() {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        OAuthManager.revokeAllWorkspaceTokens()
        _uiState.update { st ->
            st.copy(
                isGoogleWorkspaceAuthorized = false,
                aiTaskState = st.aiTaskState.copy(isGoogleTaskAuthorized = false),
                statusBannerMessage = if (isAr) {
                    "تم فصل حساب Google وحذف رموز الدخول."
                } else {
                    "Google Workspace disconnected and OAuth tokens revoked."
                }
            )
        }
    }

    private fun applyConnectorCommand(command: ConnectorCommand, openSheet: Boolean) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val names = command.connectors.joinToString(", ") {
            ConnectorIntentParser.displayName(it, isAr)
        }
        val targetIds = command.connectors.map { it.id }.toSet()
        when (command.action) {
            ConnectorAction.CONNECT -> {
                mutateActiveConnectors { it + targetIds }
                val needsDrive = WorkspaceConnector.DRIVE in command.connectors &&
                    !_uiState.value.isGoogleWorkspaceAuthorized
                val needsColab = WorkspaceConnector.COLAB_MCP in command.connectors &&
                    GoogleWorkspaceAuthManager.getValidCachedColabToken() == null
                val needsTasks = command.connectors.any {
                    it == WorkspaceConnector.GMAIL ||
                        it == WorkspaceConnector.DOCS ||
                        it == WorkspaceConnector.SHEETS
                } && !_uiState.value.aiTaskState.isGoogleTaskAuthorized

                if (needsDrive) {
                    ensureGoogleWorkspaceAuthorized(
                        scope = if (needsColab) WorkspaceAuthScope.DRIVE_AND_COLAB else WorkspaceAuthScope.DRIVE_ONLY,
                        silentOnly = false,
                        fallbackToDriveOnUnavailable = true
                    )
                } else if (needsColab) {
                    ensureGoogleWorkspaceAuthorized(
                        scope = WorkspaceAuthScope.COLAB_ONLY,
                        silentOnly = false
                    )
                } else if (needsTasks) {
                    ensureGoogleTasksAuthorized(silentOnly = false)
                }
                val wantsGitHub = WorkspaceConnector.GITHUB in command.connectors
                if (wantsGitHub && !_uiState.value.connectorsState.isGitHubConnected) {
                    updateConnectorsState {
                        it.copy(
                            isGitHubPatSheetOpen = true,
                            statusMessage = null,
                            errorMessage = null
                        )
                    }
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = if (isAr) "أدخل رمز GitHub (PAT) لإكمال الربط" else "Paste your GitHub PAT to connect"
                        )
                    }
                    return
                }
                _uiState.update {
                    it.copy(
                        isConnectorsPopoverOpen = openSheet || it.isConnectorsPopoverOpen,
                        statusBannerMessage = if (isAr) "تم ربط $names" else "$names connected"
                    )
                }
            }
            ConnectorAction.DISCONNECT -> {
                mutateActiveConnectors { it - targetIds }
                if (WorkspaceConnector.GITHUB in command.connectors) {
                    disconnectGitHub()
                }
                _uiState.update {
                    it.copy(
                        isConnectorsPopoverOpen = openSheet || it.isConnectorsPopoverOpen,
                        statusBannerMessage = if (isAr) "تم فصل $names" else "$names disconnected"
                    )
                }
            }
        }
    }

    fun toggleAllConnectors() {
        val turningOn = _uiState.value.activeConnectorIds.isEmpty()
        mutateActiveConnectors { current ->
            if (current.isNotEmpty()) {
                emptySet()
            } else {
                WorkspaceConnector.entries.map { it.id }.toSet()
            }
        }
        if (turningOn) {
            ensureGoogleWorkspaceAuthorized(scope = WorkspaceAuthScope.DRIVE_ONLY, silentOnly = false)
        }
    }

    fun connectGoogleWorkspace() {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleWorkspaceAuthorized(
            scope = WorkspaceAuthScope.DRIVE_AND_COLAB,
            silentOnly = false,
            fallbackToDriveOnUnavailable = true
        ) {
            val hasColab = GoogleWorkspaceAuthManager.getValidCachedColabToken() != null
            _uiState.update {
                it.copy(
                    statusBannerMessage = when {
                        hasColab && isAr -> "تم ربط Google Drive وColab MCP"
                        hasColab -> "Google Drive & Colab MCP connected"
                        isAr -> "تم ربط Google Drive (تأكّد من تفعيل Colab MCP API)"
                        else -> "Google Drive connected (enable Colaboratory API for Colab MCP)"
                    }
                )
            }
        }
    }

    fun consumeConsentPrompt(promptId: String) {
        _uiState.update { state ->
            if (state.pendingConsentId == promptId) {
                state.copy(pendingConsentId = null, pendingConsentIntentSender = null)
            } else {
                state
            }
        }
    }

    fun onWorkspaceAuthorizationResult(
        data: Intent?,
        resultCode: Int = android.app.Activity.RESULT_OK
    ) {
        val consentScope = pendingConsentScope
        pendingConsentScope = WorkspaceAuthScope.DRIVE_AND_COLAB
        val forTasks = consentScope == WorkspaceAuthScope.TASKS
        val outcome = GoogleWorkspaceAuthManager.handleAuthorizationActivityResult(
            context = getApplication(),
            data = data,
            forTasks = forTasks,
            scope = consentScope,
            resultCode = resultCode
        )
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        if (forTasks) {
            val taskAction = pendingTaskWorkspaceAction
            pendingTaskWorkspaceAction = null
            when (outcome) {
                is WorkspaceAuthOutcome.Authorized -> {
                    if (taskAction != null) {
                        viewModelScope.launch { taskAction(outcome.accessToken) }
                    } else {
                        updateAiTaskState {
                            it.copy(
                                isGoogleTaskAuthorized = true,
                                errorMessage = null,
                                statusMessage = if (isAr) {
                                    "تم ربط Gmail وDocs وSheets بنجاح"
                                } else {
                                    "Gmail, Docs & Sheets connected"
                                }
                            )
                        }
                        when (_uiState.value.aiTaskState.activeTab) {
                            AiTaskCategory.EMAIL -> refreshRecentEmails()
                            AiTaskCategory.DOCS -> refreshRecentDocs()
                            AiTaskCategory.SHEETS -> refreshRecentSheets()
                            AiTaskCategory.WEBSITE_MCP -> Unit
                        }
                    }
                }
                is WorkspaceAuthOutcome.NeedsConsent -> Unit
                is WorkspaceAuthOutcome.Unavailable -> {
                    updateAiTaskState {
                        it.copy(isBusy = false, errorMessage = outcome.message)
                    }
                    _uiState.update { it.copy(statusBannerMessage = outcome.message) }
                }
            }
            return
        }

        val pendingAction = pendingWorkspaceAction
        val pendingUnavailable = pendingWorkspaceUnavailableAction
        pendingWorkspaceAction = null
        pendingWorkspaceUnavailableAction = null
        when (outcome) {
            is WorkspaceAuthOutcome.Authorized -> {
                if (pendingAction != null) {
                    viewModelScope.launch { pendingAction(outcome.accessToken) }
                } else {
                    val label = when (consentScope) {
                        WorkspaceAuthScope.DRIVE_ONLY -> if (isAr) "تم تفعيل صلاحيات Google Drive" else "Google Drive authorized"
                        WorkspaceAuthScope.COLAB_ONLY -> if (isAr) "تم تفعيل صلاحيات Google Colab MCP" else "Google Colab MCP authorized"
                        else -> if (isAr) "تم تفعيل صلاحيات Google Drive وColab MCP" else "Google Drive & Colab MCP authorized"
                    }
                    _uiState.update { it.copy(statusBannerMessage = label) }
                }
            }
            is WorkspaceAuthOutcome.NeedsConsent -> Unit
            is WorkspaceAuthOutcome.Unavailable -> {
                if (consentScope == WorkspaceAuthScope.DRIVE_AND_COLAB &&
                    !outcome.message.contains("cancelled", ignoreCase = true)
                ) {
                    ensureGoogleWorkspaceAuthorized(
                        scope = WorkspaceAuthScope.DRIVE_ONLY,
                        silentOnly = false,
                        onUnavailable = pendingUnavailable,
                        onAuthorized = pendingAction
                    )
                } else {
                    _uiState.update { it.copy(statusBannerMessage = outcome.message) }
                    pendingUnavailable?.invoke(outcome.message)
                }
            }
        }
    }

    private fun ensureGoogleWorkspaceAuthorized(
        scope: WorkspaceAuthScope = WorkspaceAuthScope.DRIVE_AND_COLAB,
        silentOnly: Boolean,
        fallbackToDriveOnUnavailable: Boolean = false,
        onUnavailable: ((String) -> Unit)? = null,
        onAuthorized: (suspend (String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (val outcome = GoogleWorkspaceAuthManager.requestForScope(getApplication(), scope)) {
                is WorkspaceAuthOutcome.Authorized -> {
                    onAuthorized?.invoke(outcome.accessToken)
                }
                is WorkspaceAuthOutcome.NeedsConsent -> {
                    if (!silentOnly) {
                        pendingConsentScope = scope
                        pendingWorkspaceAction = onAuthorized
                        pendingWorkspaceUnavailableAction = onUnavailable
                        _uiState.update {
                            it.copy(
                                pendingConsentId = UUID.randomUUID().toString(),
                                pendingConsentIntentSender = outcome.intentSender
                            )
                        }
                    } else {
                        onUnavailable?.invoke("Authorization required.")
                    }
                }
                is WorkspaceAuthOutcome.Unavailable -> {
                    if (fallbackToDriveOnUnavailable &&
                        scope == WorkspaceAuthScope.DRIVE_AND_COLAB &&
                        !outcome.message.contains("cancelled", ignoreCase = true)
                    ) {
                        ensureGoogleWorkspaceAuthorized(
                            scope = WorkspaceAuthScope.DRIVE_ONLY,
                            silentOnly = silentOnly,
                            fallbackToDriveOnUnavailable = false,
                            onUnavailable = onUnavailable,
                            onAuthorized = onAuthorized
                        )
                    } else {
                        if (!silentOnly) {
                            _uiState.update { it.copy(statusBannerMessage = outcome.message) }
                        }
                        onUnavailable?.invoke(outcome.message)
                    }
                }
            }
        }
    }

    private fun ensureGoogleTasksAuthorized(
        silentOnly: Boolean,
        onAuthorized: (suspend (String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (val outcome = GoogleWorkspaceAuthManager.requestTaskAuthorization(getApplication())) {
                is WorkspaceAuthOutcome.Authorized -> {
                    updateAiTaskState { it.copy(isGoogleTaskAuthorized = true, errorMessage = null) }
                    onAuthorized?.invoke(outcome.accessToken)
                }
                is WorkspaceAuthOutcome.NeedsConsent -> {
                    if (!silentOnly) {
                        pendingConsentScope = WorkspaceAuthScope.TASKS
                        pendingTaskWorkspaceAction = onAuthorized
                        _uiState.update {
                            it.copy(
                                pendingConsentId = UUID.randomUUID().toString(),
                                pendingConsentIntentSender = outcome.intentSender
                            )
                        }
                    }
                }
                is WorkspaceAuthOutcome.Unavailable -> {
                    if (!silentOnly) {
                        updateAiTaskState {
                            it.copy(isBusy = false, errorMessage = outcome.message)
                        }
                        _uiState.update { it.copy(statusBannerMessage = outcome.message) }
                    }
                }
            }
        }
    }

    // --- AI Task Action Hub (Gmail, Docs, Sheets, Website MCP) -----------------------------------

    private fun updateAiTaskState(transform: (AiTaskUiState) -> AiTaskUiState) {
        _uiState.update { it.copy(aiTaskState = transform(it.aiTaskState)) }
    }

    private fun persistAiTaskData() {
        val uid = historyOwner.value
        val snapshot = _uiState.value.aiTaskState
        viewModelScope.launch {
            aiTaskStore.save(
                uid = uid,
                data = SavedAiTaskData(
                    websites = snapshot.connectedWebsites,
                    runs = snapshot.recentRuns
                )
            )
        }
    }

    private fun appendAiTaskRun(
        category: AiTaskCategory,
        title: String,
        summary: String,
        status: AiTaskRunStatus,
        targetUrl: String? = null
    ) {
        val record = AiTaskRunRecord(
            id = UUID.randomUUID().toString(),
            category = category,
            title = title.take(80),
            resultSummary = summary.take(220),
            status = status,
            targetUrl = targetUrl,
            timestampMillis = System.currentTimeMillis()
        )
        updateAiTaskState { state ->
            state.copy(recentRuns = (listOf(record) + state.recentRuns).take(40))
        }
        persistAiTaskData()
    }

    fun openAiTaskSheet() {
        _uiState.update {
            it.copy(
                isAiTaskSheetOpen = true,
                aiTaskState = it.aiTaskState.copy(
                    isGoogleTaskAuthorized = GoogleWorkspaceAuthManager.taskStatus.value == GoogleWorkspaceAuthStatus.CONNECTED,
                    statusMessage = null,
                    errorMessage = null
                )
            )
        }
    }

    fun dismissAiTaskSheet() {
        _uiState.update { it.copy(isAiTaskSheetOpen = false) }
    }

    fun selectAiTaskTab(category: AiTaskCategory) {
        updateAiTaskState {
            it.copy(activeTab = category, statusMessage = null, errorMessage = null)
        }
    }

    fun clearAiTaskMessages() {
        updateAiTaskState { it.copy(statusMessage = null, errorMessage = null) }
    }

    // ---- External Connectors Hub (GitHub, Firebase Firestore, Live Maps, Workspace) ----

    private fun updateConnectorsState(transform: (ExternalConnectorsUiState) -> ExternalConnectorsUiState) {
        _uiState.update { it.copy(connectorsState = transform(it.connectorsState)) }
    }

    private fun persistConnectorMetadata() {
        val uid = historyOwner.value
        val s = _uiState.value.connectorsState
        viewModelScope.launch {
            connectorsStore.save(
                uid,
                SavedConnectorMetadata(
                    gitHubUsername = s.gitHubUsername,
                    selectedGitHubRepo = s.selectedGitHubRepoFullName.orEmpty(),
                    selectedGitHubBranch = s.selectedGitHubBranch,
                    hasChosenGitHubTarget = s.hasChosenGitHubTarget,
                    firebaseProjectId = s.firebaseProjectId,
                    firebaseCollection = s.firebaseCollection.ifBlank { "items" },
                    mapsLastQuery = s.mapsLastQuery,
                    customConnectors = s.customConnectors
                )
            )
        }
    }

    fun openConnectorsHub(tab: ConnectorHubTab? = null) {
        _uiState.update {
            it.copy(
                isConnectorsPopoverOpen = false,
                isConnectorsHubOpen = true,
                connectorsState = it.connectorsState.copy(
                    activeTab = tab ?: ConnectorHubTab.CUSTOM,
                    statusMessage = null,
                    errorMessage = null
                )
            )
        }
    }

    fun dismissConnectorsHub() {
        _uiState.update { it.copy(isConnectorsHubOpen = false) }
    }

    fun selectConnectorsHubTab(tab: ConnectorHubTab) {
        updateConnectorsState {
            it.copy(activeTab = tab, statusMessage = null, errorMessage = null)
        }
    }

    fun openGitHubPatSheet(pendingPushMessageId: String? = null, allowMain: Boolean = false) {
        val pendingProjectName = pendingPushMessageId?.let { id ->
            _uiState.value.activeMessages.firstOrNull { it.id == id }?.devProject?.projectName
        }
        updateConnectorsState {
            it.copy(
                isGitHubPatSheetOpen = true,
                pendingGitHubPushMessageId = pendingPushMessageId ?: it.pendingGitHubPushMessageId,
                pendingGitHubProjectName = pendingProjectName ?: it.pendingGitHubProjectName,
                pendingGitHubAllowMain = if (pendingPushMessageId != null) allowMain else it.pendingGitHubAllowMain,
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun dismissGitHubPatSheet() {
        updateConnectorsState {
            it.copy(
                isGitHubPatSheetOpen = false,
                errorMessage = null
            )
        }
    }

    fun openGitHubTargetPicker(pendingPushMessageId: String? = null, allowMain: Boolean = false) {
        val state = _uiState.value
        val token = ExternalConnectorCredentials.gitHubToken
        if (token.isNullOrBlank() || !state.connectorsState.isGitHubConnected) {
            openGitHubPatSheet(pendingPushMessageId, allowMain)
            return
        }
        val pendingProjectName = pendingPushMessageId?.let { id ->
            state.activeMessages.firstOrNull { it.id == id }?.devProject?.projectName
        }
        updateConnectorsState {
            it.copy(
                isGitHubTargetPickerOpen = true,
                pendingGitHubPushMessageId = pendingPushMessageId ?: it.pendingGitHubPushMessageId,
                pendingGitHubProjectName = pendingProjectName ?: it.pendingGitHubProjectName,
                pendingGitHubAllowMain = if (pendingPushMessageId != null) allowMain else it.pendingGitHubAllowMain,
                errorMessage = null
            )
        }
        state.connectorsState.selectedGitHubRepo?.fullName?.let { loadGitHubBranches(it) }
    }

    fun dismissGitHubTargetPicker() {
        updateConnectorsState {
            it.copy(
                isGitHubTargetPickerOpen = false,
                pendingGitHubPushMessageId = null,
                pendingGitHubProjectName = null,
                pendingGitHubAllowMain = false,
                errorMessage = null
            )
        }
    }

    fun loadGitHubBranches(fullName: String) {
        val token = ExternalConnectorCredentials.gitHubToken ?: return
        val parts = fullName.split("/")
        if (parts.size != 2) return
        viewModelScope.launch {
            when (val res = gitHubService.listBranches(token, parts[0], parts[1])) {
                is ConnectorResult.Success -> {
                    updateConnectorsState { it.copy(gitHubBranches = res.data) }
                }
                is ConnectorResult.Error -> {
                    // Keep existing UI quiet if branches fail temporarily on empty/new repo.
                }
            }
        }
    }

    fun connectGitHub(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val userRes = gitHubService.verifyAndGetUser(clean)) {
                is ConnectorResult.Error -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            errorMessage = GitHubBranchPolicy.friendlyGitHubError(userRes.code, userRes.message, "authenticate")
                        )
                    }
                }
                is ConnectorResult.Success -> {
                    ExternalConnectorCredentials.gitHubToken = clean
                    val reposRes = gitHubService.listRepos(clean)
                    val repos = (reposRes as? ConnectorResult.Success)?.data.orEmpty()
                    val previousState = _uiState.value.connectorsState
                    val savedRepoMatch = previousState.selectedGitHubRepoFullName
                        ?.takeIf { full -> repos.any { it.fullName == full } }
                    val canReuseSavedTarget = previousState.hasChosenGitHubTarget && savedRepoMatch != null
                    val pickedRepoObj = if (canReuseSavedTarget) repos.firstOrNull { it.fullName == savedRepoMatch } else null
                    val safeBranch = if (pickedRepoObj != null) {
                        GitHubBranchPolicy.chooseTargetBranch(
                            projectName = previousState.pendingGitHubProjectName ?: pickedRepoObj.name,
                            defaultBranch = pickedRepoObj.defaultBranch,
                            preferredBranch = previousState.selectedGitHubBranch,
                            allowMainBranch = false,
                            reuseExistingPreferred = true
                        )
                    } else {
                        previousState.selectedGitHubBranch
                    }
                    val pendingMsgId = previousState.pendingGitHubPushMessageId
                    val pendingAllowMain = previousState.pendingGitHubAllowMain

                    mutateActiveConnectors { it + WorkspaceConnector.GITHUB.id }
                    updateConnectorsState { state ->
                        state.copy(
                            isBusy = false,
                            isGitHubConnected = true,
                            isGitHubPatSheetOpen = false,
                            isGitHubTargetPickerOpen = !canReuseSavedTarget,
                            gitHubUsername = userRes.data.login,
                            gitHubAvatarUrl = userRes.data.avatarUrl,
                            gitHubRepos = repos,
                            selectedGitHubRepoFullName = savedRepoMatch ?: repos.firstOrNull()?.fullName,
                            selectedGitHubBranch = safeBranch,
                            statusMessage = if (canReuseSavedTarget) {
                                "Connected as @${userRes.data.login} · reusing $savedRepoMatch ($safeBranch)."
                            } else {
                                "Connected as @${userRes.data.login}. Choose a new or existing repo."
                            },
                            errorMessage = (reposRes as? ConnectorResult.Error)?.message
                        )
                    }
                    persistConnectorMetadata()

                    if (pickedRepoObj != null) {
                        loadGitHubBranches(pickedRepoObj.fullName)
                        val msg = if (isAr) {
                            "تم الاتصال بـ GitHub باسم **@${userRes.data.login}**. سأستخدم المستودع المحفوظ **${pickedRepoObj.fullName}** على الفرع الآمن **`$safeBranch`** (الفرع `${pickedRepoObj.defaultBranch}` محمي ولن يُعدّل إلا بطلب صريح)."
                        } else {
                            "Connected to GitHub as **@${userRes.data.login}**. Reusing your saved repo **${pickedRepoObj.fullName}** on safe branch **`$safeBranch`** (`${pickedRepoObj.defaultBranch}` stays protected unless you explicitly ask)."
                        }
                        appendGitHubAssistantReply(msg, if (isAr) "تم ربط GitHub" else "GitHub connected", isAr)
                        if (pendingMsgId != null) {
                            updateConnectorsState {
                                it.copy(
                                    pendingGitHubPushMessageId = null,
                                    pendingGitHubProjectName = null,
                                    pendingGitHubAllowMain = false
                                )
                            }
                            pushDevProjectToGitHub(pendingMsgId, explicitBranch = safeBranch, allowMain = pendingAllowMain)
                        }
                    } else {
                        val firstRepo = repos.firstOrNull()
                        if (firstRepo != null) loadGitHubBranches(firstRepo.fullName)
                        val msg = if (isAr) {
                            "تم الاتصال باسم **@${userRes.data.login}** (${repos.size} مستودع). اختر الآن وجهة الكود (مستودع موجود أو جديد) وسأحفظها تلقائياً للرفعات القادمة — مع الرفع إلى فرع منفصل لحماية `main`."
                        } else {
                            "Connected as **@${userRes.data.login}** (${repos.size} repos). Choose where your code should go — **existing** or **new** repository. I'll remember your choice so future pushes go straight there on a safe branch (never `main` unless you say so)."
                        }
                        appendGitHubAssistantReply(msg, if (isAr) "اختر مستودع GitHub" else "Choose GitHub target", isAr)
                    }
                }
            }
        }
    }

    fun confirmGitHubTargetExisting(fullName: String, branch: String, allowMain: Boolean) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val state = _uiState.value.connectorsState
        val repo = state.gitHubRepos.firstOrNull { it.fullName == fullName } ?: return
        val safeBranch = GitHubBranchPolicy.chooseTargetBranch(
            projectName = state.pendingGitHubProjectName ?: repo.name,
            defaultBranch = repo.defaultBranch,
            requestedBranch = branch,
            allowMainBranch = allowMain,
            reuseExistingPreferred = true
        )
        val pendingMsgId = state.pendingGitHubPushMessageId
        val storedBranch = if (GitHubBranchPolicy.isProtectedMainBranch(safeBranch, repo.defaultBranch)) {
            "" // Never persist main/master as the default automatic push target!
        } else {
            safeBranch
        }
        mutateActiveConnectors { it + WorkspaceConnector.GITHUB.id }
        updateConnectorsState {
            it.copy(
                selectedGitHubRepoFullName = repo.fullName,
                selectedGitHubBranch = storedBranch,
                hasChosenGitHubTarget = true,
                allowPushToMainOnce = allowMain,
                isGitHubTargetPickerOpen = false,
                pendingGitHubPushMessageId = null,
                pendingGitHubProjectName = null,
                pendingGitHubAllowMain = false,
                statusMessage = "Target saved: ${repo.fullName} ($safeBranch)",
                errorMessage = null
            )
        }
        persistConnectorMetadata()
        loadGitHubBranches(repo.fullName)

        if (pendingMsgId != null) {
            pushDevProjectToGitHub(pendingMsgId, explicitBranch = safeBranch, allowMain = allowMain)
        } else {
            val branchNote = if (allowMain && GitHubBranchPolicy.isProtectedMainBranch(safeBranch, repo.defaultBranch)) {
                if (isAr) "تم تفعيل الرفع المباشر إلى `$safeBranch` لهذه المرة فقط." else "Direct push to `$safeBranch` enabled for this push only."
            } else {
                if (isAr) "سيُرفع الكود إلى الفرع الآمن **`$safeBranch`** دون لمس `${repo.defaultBranch}`." else "Code will push to safe branch **`$safeBranch`** without touching `${repo.defaultBranch}`."
            }
            val msg = if (isAr) {
                "تم حفظ المستودع **${repo.fullName}** للرفعات القادمة. $branchNote"
            } else {
                "Saved **${repo.fullName}** for future pushes. $branchNote"
            }
            appendGitHubAssistantReply(msg, if (isAr) "تم حفظ الوجهة" else "Target saved", isAr)
        }
    }

    fun confirmGitHubTargetNew(name: String, description: String, isPrivate: Boolean, branch: String) {
        val token = ExternalConnectorCredentials.gitHubToken ?: run {
            openGitHubPatSheet()
            return
        }
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val pendingMsgId = _uiState.value.connectorsState.pendingGitHubPushMessageId
        val pendingProjectName = _uiState.value.connectorsState.pendingGitHubProjectName
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = gitHubService.createRepo(token, name, description, isPrivate)) {
                is ConnectorResult.Error -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            errorMessage = GitHubBranchPolicy.friendlyGitHubError(res.code, res.message, "create repository")
                        )
                    }
                }
                is ConnectorResult.Success -> {
                    val created = res.data
                    val safeBranch = GitHubBranchPolicy.chooseTargetBranch(
                        projectName = pendingProjectName ?: created.name,
                        defaultBranch = created.defaultBranch,
                        requestedBranch = branch,
                        allowMainBranch = false,
                        reuseExistingPreferred = true
                    )
                    mutateActiveConnectors { it + WorkspaceConnector.GITHUB.id }
                    updateConnectorsState { state ->
                        state.copy(
                            isBusy = false,
                            gitHubRepos = listOf(created) + state.gitHubRepos,
                            selectedGitHubRepoFullName = created.fullName,
                            selectedGitHubBranch = safeBranch,
                            hasChosenGitHubTarget = true,
                            isGitHubTargetPickerOpen = false,
                            pendingGitHubPushMessageId = null,
                            pendingGitHubProjectName = null,
                            pendingGitHubAllowMain = false,
                            lastGitHubOutput = created.htmlUrl,
                            statusMessage = "Created ${created.fullName} · branch $safeBranch"
                        )
                    }
                    persistConnectorMetadata()
                    if (pendingMsgId != null) {
                        pushDevProjectToGitHub(pendingMsgId, explicitBranch = safeBranch, allowMain = false)
                    } else {
                        val msg = if (isAr) {
                            "تم إنشاء المستودع **${created.fullName}** وحفظه كوجهتك الافتراضية على الفرع الآمن **`$safeBranch`**."
                        } else {
                            "Created **${created.fullName}** and saved it as your default target on safe branch **`$safeBranch`** (`${created.defaultBranch}` stays protected)."
                        }
                        appendGitHubAssistantReply(msg, if (isAr) "تم إنشاء المستودع" else "Repository created", isAr)
                    }
                }
            }
        }
    }

    fun disconnectGitHub() {
        ExternalConnectorCredentials.gitHubToken = null
        updateConnectorsState {
            it.copy(
                isGitHubConnected = false,
                gitHubRepos = emptyList(),
                gitHubBranches = emptyList(),
                allowPushToMainOnce = false,
                isGitHubPatSheetOpen = false,
                isGitHubTargetPickerOpen = false,
                pendingGitHubPushMessageId = null,
                pendingGitHubProjectName = null,
                pendingGitHubAllowMain = false,
                statusMessage = "GitHub disconnected and token cleared from memory.",
                errorMessage = null
            )
        }
    }

    fun refreshGitHubRepos() {
        val token = ExternalConnectorCredentials.gitHubToken ?: run {
            updateConnectorsState { it.copy(errorMessage = "Connect GitHub first with a Personal Access Token.") }
            return
        }
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = gitHubService.listRepos(token)) {
                is ConnectorResult.Error -> updateConnectorsState {
                    it.copy(
                        isBusy = false,
                        errorMessage = GitHubBranchPolicy.friendlyGitHubError(res.code, res.message, "list repositories")
                    )
                }
                is ConnectorResult.Success -> {
                    updateConnectorsState { state ->
                        val picked = state.selectedGitHubRepoFullName
                            ?.takeIf { full -> res.data.any { it.fullName == full } }
                            ?: res.data.firstOrNull()?.fullName
                        state.copy(
                            isBusy = false,
                            gitHubRepos = res.data,
                            selectedGitHubRepoFullName = picked,
                            statusMessage = "Loaded ${res.data.size} repositories."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun selectGitHubRepo(fullName: String) {
        val repo = _uiState.value.connectorsState.gitHubRepos.firstOrNull { it.fullName == fullName }
        val safeBranch = if (repo != null) {
            GitHubBranchPolicy.chooseTargetBranch(
                projectName = repo.name,
                defaultBranch = repo.defaultBranch,
                allowMainBranch = false,
                reuseExistingPreferred = true
            )
        } else ""
        updateConnectorsState {
            it.copy(
                selectedGitHubRepoFullName = fullName,
                selectedGitHubBranch = safeBranch,
                hasChosenGitHubTarget = true,
                statusMessage = "Selected $fullName ($safeBranch)",
                errorMessage = null
            )
        }
        persistConnectorMetadata()
        loadGitHubBranches(fullName)
    }

    fun createGitHubRepo(name: String, description: String, isPrivate: Boolean) {
        val token = ExternalConnectorCredentials.gitHubToken ?: run {
            updateConnectorsState { it.copy(errorMessage = "Connect GitHub first.") }
            return
        }
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = gitHubService.createRepo(token, name, description, isPrivate)) {
                is ConnectorResult.Error -> updateConnectorsState {
                    it.copy(
                        isBusy = false,
                        errorMessage = GitHubBranchPolicy.friendlyGitHubError(res.code, res.message, "create repository")
                    )
                }
                is ConnectorResult.Success -> {
                    val created = res.data
                    val safeBranch = GitHubBranchPolicy.chooseTargetBranch(
                        projectName = created.name,
                        defaultBranch = created.defaultBranch,
                        allowMainBranch = false,
                        reuseExistingPreferred = true
                    )
                    updateConnectorsState { state ->
                        state.copy(
                            isBusy = false,
                            gitHubRepos = listOf(created) + state.gitHubRepos,
                            selectedGitHubRepoFullName = created.fullName,
                            selectedGitHubBranch = safeBranch,
                            hasChosenGitHubTarget = true,
                            lastGitHubOutput = created.htmlUrl,
                            statusMessage = "Created repository ${created.fullName} (safe branch: $safeBranch)."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun pushDevProjectToGitHub(
        messageId: String,
        explicitBranch: String? = null,
        allowMain: Boolean = false
    ) {
        val state = _uiState.value
        val isAr = state.preferences.language == AppLanguage.ARABIC
        val msg = state.activeMessages.firstOrNull { it.id == messageId } ?: return
        val project = msg.devProject ?: return
        val token = ExternalConnectorCredentials.gitHubToken
        if (token.isNullOrBlank() || !state.connectorsState.isGitHubConnected) {
            openGitHubPatSheet(pendingPushMessageId = messageId, allowMain = allowMain)
            showStatusBanner(if (isAr) "اربط GitHub لرفع '${project.projectName}'" else "Connect GitHub to push '${project.projectName}'.")
            return
        }
        val connState = state.connectorsState
        val targetRepo = connState.selectedGitHubRepo
        // First time (no remembered repo yet): ask New vs Existing instead of silently creating or picking main.
        if (!connState.hasChosenGitHubTarget || targetRepo == null) {
            openGitHubTargetPicker(pendingPushMessageId = messageId, allowMain = allowMain)
            return
        }

        val effectiveAllowMain = allowMain || connState.allowPushToMainOnce
        val existingBranchNames = connState.gitHubBranches.map { it.name }.toSet()
        val targetBranch = GitHubBranchPolicy.chooseTargetBranch(
            projectName = project.projectName,
            defaultBranch = targetRepo.defaultBranch,
            requestedBranch = explicitBranch.orEmpty(),
            preferredBranch = connState.selectedGitHubBranch,
            existingBranches = existingBranchNames,
            allowMainBranch = effectiveAllowMain,
            reuseExistingPreferred = true
        )

        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val pushRes = gitHubService.pushFiles(
                token = token,
                owner = targetRepo.owner,
                repo = targetRepo.name,
                branch = targetBranch,
                files = project.files,
                commitMessage = "Add ${project.projectName} (${project.stackLabel})",
                defaultBranch = targetRepo.defaultBranch,
                allowMainBranch = effectiveAllowMain
            )) {
                is ConnectorResult.Error -> {
                    val friendly = GitHubBranchPolicy.friendlyGitHubError(pushRes.code, pushRes.message, "push files")
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            allowPushToMainOnce = false,
                            errorMessage = friendly
                        )
                    }
                    showStatusBanner("GitHub push failed: $friendly")
                }
                is ConnectorResult.Success -> {
                    val outcome = pushRes.data
                    val rememberedBranch = if (GitHubBranchPolicy.isProtectedMainBranch(outcome.branch, targetRepo.defaultBranch)) {
                        connState.selectedGitHubBranch
                    } else {
                        outcome.branch
                    }
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            selectedGitHubBranch = rememberedBranch,
                            allowPushToMainOnce = false,
                            lastGitHubOutput = outcome.repoUrl,
                            lastGitHubBranch = outcome.branch,
                            lastGitHubCompareUrl = outcome.compareUrl.takeIf { url -> url != outcome.repoUrl },
                            statusMessage = "Pushed ${outcome.pushedCount} files to ${outcome.repoFullName} (${outcome.branch})."
                        )
                    }
                    val branchNote = when {
                        effectiveAllowMain && GitHubBranchPolicy.isProtectedMainBranch(outcome.branch, targetRepo.defaultBranch) ->
                            if (isAr) "تم الرفع مباشرةً إلى `${outcome.branch}` بناءً على طلبك." else "Pushed directly to `${outcome.branch}` as requested."
                        outcome.createdBranch ->
                            if (isAr) "أُنشئ الفرع الآمن **`${outcome.branch}`** تلقائياً لحماية `${targetRepo.defaultBranch}`." else "Created safe branch **`${outcome.branch}`** automatically to keep `${targetRepo.defaultBranch}` protected."
                        else ->
                            if (isAr) "رُفع إلى الفرع الآمن **`${outcome.branch}`** (${if (outcome.usedAtomicCommit) "commit واحد ذري" else "آمن بدون تعارض"})." else "Pushed cleanly to branch **`${outcome.branch}`** (${if (outcome.usedAtomicCommit) "single atomic commit" else "conflict-safe"})."
                    }
                    val compareHint = if (!outcome.compareUrl.isNullOrBlank() &&
                        !GitHubBranchPolicy.isProtectedMainBranch(outcome.branch, targetRepo.defaultBranch)
                    ) {
                        if (isAr) "\n\n[مراجعة التغييرات وفتح Pull Request](${outcome.compareUrl})" else "\n\n[Review changes & open Pull Request](${outcome.compareUrl})"
                    } else ""
                    appendGitHubAssistantReply(
                        text = if (isAr) {
                            "تم رفع **${outcome.pushedCount} ملفات** من *${project.projectName}* إلى **${outcome.repoFullName}**.\n\n$branchNote$compareHint"
                        } else {
                            "Pushed **${outcome.pushedCount} files** from *${project.projectName}* to **${outcome.repoFullName}**.\n\n$branchNote$compareHint"
                        },
                        headerTitle = if (isAr) "تم الرفع إلى GitHub" else "Pushed to GitHub",
                        isArabic = isAr
                    )
                    showStatusBanner("Pushed ${outcome.pushedCount} files → ${outcome.repoFullName} (${outcome.branch})")
                    persistConnectorMetadata()
                }
            }
        }
    }

    private fun appendGitHubAssistantReply(text: String, headerTitle: String, isArabic: Boolean) {
        val now = System.currentTimeMillis()
        val replyMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.ASSISTANT,
            text = text,
            headerTitle = headerTitle,
            timestampMillis = now,
            isArabicReply = isArabic,
            detectedLanguages = detectLanguagesInText(text),
            replyMode = ReplyMode.CHAT
        )
        _uiState.update { state ->
            if (state.isGhostMode) {
                state.copy(ghostMessages = state.ghostMessages + replyMsg)
            } else {
                val activeId = state.activeSessionId
                if (activeId != null && state.sessions.any { it.id == activeId }) {
                    state.copy(
                        sessions = state.sessions.map { s ->
                            if (s.id == activeId) s.copy(messages = s.messages + replyMsg, updatedAtMillis = now) else s
                        }
                    )
                } else {
                    val newId = UUID.randomUUID().toString()
                    state.copy(
                        sessions = listOf(
                            ChatSession(
                                id = newId,
                                title = headerTitle,
                                messages = listOf(replyMsg),
                                updatedAtMillis = now,
                                isGhost = false,
                                activeConnectorIds = state.draftConnectorIds + WorkspaceConnector.GITHUB.id
                            )
                        ) + state.sessions,
                        activeSessionId = newId,
                        draftConnectorIds = emptySet()
                    )
                }
            }
        }
    }

    fun connectFirebase(projectId: String, tokenOrKey: String, isApiKey: Boolean, collection: String) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().ifBlank { "items" }
        val cleanSecret = tokenOrKey.trim()
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val oauth = if (!isApiKey && cleanSecret.isNotBlank()) cleanSecret else null
            val apiKey = if (isApiKey && cleanSecret.isNotBlank()) cleanSecret else null
            when (val res = firebaseService.listDocuments(cleanProject, cleanCollection, oauth, apiKey)) {
                is ConnectorResult.Error -> updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                is ConnectorResult.Success -> {
                    ExternalConnectorCredentials.firebaseToken = oauth
                    ExternalConnectorCredentials.firebaseApiKey = apiKey
                    val mode = when {
                        oauth != null -> "OAuth"
                        apiKey != null -> "API Key"
                        else -> "Public"
                    }
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            isFirebaseConnected = true,
                            firebaseProjectId = cleanProject,
                            firebaseCollection = cleanCollection,
                            firebaseAuthMode = mode,
                            firebaseDocs = res.data,
                            statusMessage = "Connected to $cleanProject/$cleanCollection (${res.data.size} docs)."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun disconnectFirebase() {
        ExternalConnectorCredentials.firebaseToken = null
        ExternalConnectorCredentials.firebaseApiKey = null
        updateConnectorsState {
            it.copy(
                isFirebaseConnected = false,
                firebaseDocs = emptyList(),
                firebaseAuthMode = "",
                statusMessage = "Firebase disconnected and credentials cleared from memory.",
                errorMessage = null
            )
        }
    }

    fun loadFirebaseDocuments(projectId: String, collection: String) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().ifBlank { "items" }
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = firebaseService.listDocuments(
                cleanProject,
                cleanCollection,
                ExternalConnectorCredentials.firebaseToken,
                ExternalConnectorCredentials.firebaseApiKey
            )) {
                is ConnectorResult.Error -> updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                is ConnectorResult.Success -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            firebaseProjectId = cleanProject,
                            firebaseCollection = cleanCollection,
                            firebaseDocs = res.data,
                            statusMessage = "Loaded ${res.data.size} documents from $cleanCollection."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun createFirebaseDocument(projectId: String, collection: String, docId: String, jsonFields: String) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().ifBlank { "items" }
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = firebaseService.createDocument(
                projectId = cleanProject,
                collection = cleanCollection,
                docId = docId.ifBlank { null },
                jsonFields = jsonFields,
                oauthToken = ExternalConnectorCredentials.firebaseToken,
                apiKey = ExternalConnectorCredentials.firebaseApiKey
            )) {
                is ConnectorResult.Error -> updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                is ConnectorResult.Success -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            firebaseDocs = listOf(res.data) + it.firebaseDocs,
                            statusMessage = "Saved document '${res.data.id}' to $cleanCollection."
                        )
                    }
                }
            }
        }
    }

    fun setMapsApiKey(key: String) {
        val clean = key.trim()
        if (clean.isBlank()) return
        ExternalConnectorCredentials.googleMapsApiKey = clean
        updateConnectorsState {
            it.copy(
                isMapsCustomKeyActive = true,
                statusMessage = "Google Places API key enabled for this session.",
                errorMessage = null
            )
        }
    }

    fun clearMapsApiKey() {
        ExternalConnectorCredentials.googleMapsApiKey = null
        updateConnectorsState {
            it.copy(
                isMapsCustomKeyActive = false,
                statusMessage = "Cleared Google Maps key. Using OpenStreetMap Live.",
                errorMessage = null
            )
        }
    }

    fun searchMapsPlaces(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null, mapsLastQuery = clean) }
            when (val res = mapsService.searchPlaces(clean, ExternalConnectorCredentials.googleMapsApiKey)) {
                is ConnectorResult.Error -> updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                is ConnectorResult.Success -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            mapsResults = res.data.results,
                            mapsProviderLabel = res.data.providerLabel,
                            statusMessage = "Found ${res.data.results.size} places via ${res.data.providerLabel}."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    // ---- Custom Connectors (Node.js, Python, Go, Rust, PHP, any HTTPS MCP / REST) ----

    fun addCustomConnector(
        name: String,
        endpointUrl: String,
        protocol: CustomConnectorProtocol,
        runtime: CustomConnectorRuntime,
        authHeaderName: String,
        token: String
    ) {
        val cleanName = name.trim().take(60)
        val cleanHeader = authHeaderName.trim().ifBlank { "Authorization" }
        val cleanToken = token.trim()
        if (cleanName.isBlank() || endpointUrl.isBlank()) return
        val normalizedUrl = try {
            CustomConnectorClient.normalizeAndValidateHttpsUrl(endpointUrl)
        } catch (e: IllegalArgumentException) {
            updateConnectorsState { it.copy(errorMessage = e.message ?: "Invalid HTTPS endpoint URL.") }
            return
        }
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val id = UUID.randomUUID().toString()
            when (val res = customConnectorClient.probeAndDiscover(
                endpointUrl = normalizedUrl,
                protocol = protocol,
                authHeaderName = cleanHeader,
                token = cleanToken.ifBlank { null }
            )) {
                is ConnectorResult.Error -> {
                    updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                }
                is ConnectorResult.Success -> {
                    if (cleanToken.isNotBlank()) {
                        CustomConnectorTokenRegistry.putToken(id, cleanToken)
                    }
                    val item = CustomConnectorItem(
                        id = id,
                        name = cleanName,
                        endpointUrl = normalizedUrl,
                        protocol = protocol,
                        runtime = runtime,
                        authHeaderName = cleanHeader,
                        hasTokenInSession = cleanToken.isNotBlank(),
                        isConnected = true,
                        serverLabel = res.data.serverLabel,
                        tools = res.data.tools,
                        lastOutput = res.data.rawPreview.takeIf { it.isNotBlank() }
                    )
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            customConnectors = listOf(item) + it.customConnectors,
                            selectedCustomConnectorId = item.id,
                            statusMessage = "Connected '$cleanName' (${res.data.tools.size} tool(s) discovered)."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun selectCustomConnector(connectorId: String) {
        updateConnectorsState {
            it.copy(selectedCustomConnectorId = connectorId, statusMessage = null, errorMessage = null)
        }
    }

    fun reconnectCustomConnector(connectorId: String, newToken: String?) {
        val item = _uiState.value.connectorsState.customConnectors.firstOrNull { it.id == connectorId } ?: return
        val effectiveToken = newToken?.trim()?.takeIf { it.isNotBlank() }
            ?: CustomConnectorTokenRegistry.getToken(connectorId)
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = customConnectorClient.probeAndDiscover(
                endpointUrl = item.endpointUrl,
                protocol = item.protocol,
                authHeaderName = item.authHeaderName,
                token = effectiveToken
            )) {
                is ConnectorResult.Error -> {
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            errorMessage = res.message,
                            customConnectors = it.customConnectors.map { c ->
                                if (c.id == connectorId) c.copy(isConnected = false) else c
                            }
                        )
                    }
                }
                is ConnectorResult.Success -> {
                    if (!newToken.isNullOrBlank()) {
                        CustomConnectorTokenRegistry.putToken(connectorId, newToken)
                    }
                    updateConnectorsState {
                        it.copy(
                            isBusy = false,
                            customConnectors = it.customConnectors.map { c ->
                                if (c.id == connectorId) {
                                    c.copy(
                                        isConnected = true,
                                        hasTokenInSession = CustomConnectorTokenRegistry.hasToken(connectorId),
                                        serverLabel = res.data.serverLabel,
                                        tools = res.data.tools
                                    )
                                } else c
                            },
                            statusMessage = "Reconnected '${item.name}' (${res.data.tools.size} tool(s))."
                        )
                    }
                    persistConnectorMetadata()
                }
            }
        }
    }

    fun removeCustomConnector(connectorId: String) {
        CustomConnectorTokenRegistry.removeToken(connectorId)
        updateConnectorsState { state ->
            val next = state.customConnectors.filterNot { it.id == connectorId }
            state.copy(
                customConnectors = next,
                selectedCustomConnectorId = if (state.selectedCustomConnectorId == connectorId) next.firstOrNull()?.id else state.selectedCustomConnectorId,
                statusMessage = "Custom connector removed and session token cleared.",
                errorMessage = null
            )
        }
        persistConnectorMetadata()
    }

    fun runCustomConnectorTool(connectorId: String, tool: CustomConnectorTool, argsJson: String) {
        val item = _uiState.value.connectorsState.customConnectors.firstOrNull { it.id == connectorId } ?: return
        val token = CustomConnectorTokenRegistry.getToken(connectorId)
        viewModelScope.launch {
            updateConnectorsState { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = customConnectorClient.callTool(
                endpointUrl = item.endpointUrl,
                protocol = item.protocol,
                tool = tool,
                argumentsJson = argsJson,
                authHeaderName = item.authHeaderName,
                token = token
            )) {
                is ConnectorResult.Error -> {
                    updateConnectorsState { it.copy(isBusy = false, errorMessage = res.message) }
                }
                is ConnectorResult.Success -> {
                    val badge = if (res.data.success) "OK" else "ERR"
                    val summary = "[$badge • ${tool.name} • ${res.data.durationMs}ms]\n${res.data.outputText}"
                    updateConnectorsState { state ->
                        state.copy(
                            isBusy = false,
                            customConnectors = state.customConnectors.map { c ->
                                if (c.id == connectorId) c.copy(isConnected = res.data.success, lastOutput = summary) else c
                            },
                            statusMessage = if (res.data.success) "Ran '${tool.name}' (${res.data.durationMs}ms)." else "Tool returned an error."
                        )
                    }
                }
            }
        }
    }

    fun askAiWithCustomConnector(connectorId: String) {
        val item = _uiState.value.connectorsState.customConnectors.firstOrNull { it.id == connectorId } ?: return
        val toolsList = item.tools.take(8).joinToString(", ") { it.name }.ifBlank { "none listed yet" }
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val prompt = buildString {
            append("Help me work with my custom ${item.runtime.label} connector '${item.name}' (${item.protocol.label}). Available tools: $toolsList.")
            if (isAr) append(" Reply in Arabic.")
        }
        sendConnectorPromptToChat(ConnectorHubTab.CUSTOM, prompt)
    }

    fun askAiBuildCustomConnector(runtime: CustomConnectorRuntime) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val prompt = CustomConnectorTemplateBuilder.buildAiProjectPrompt(runtime, isAr)
        sendConnectorPromptToChat(ConnectorHubTab.CUSTOM, prompt)
    }

    fun connectGoogleTasks() {
        ensureGoogleTasksAuthorized(silentOnly = false) {
            val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
            updateAiTaskState {
                it.copy(
                    isGoogleTaskAuthorized = true,
                    errorMessage = null,
                    statusMessage = if (isAr) {
                        "تم ربط Gmail وDocs وSheets بنجاح"
                    } else {
                        "Gmail, Docs & Sheets connected"
                    }
                )
            }
            when (_uiState.value.aiTaskState.activeTab) {
                AiTaskCategory.EMAIL -> refreshRecentEmails()
                AiTaskCategory.DOCS -> refreshRecentDocs()
                AiTaskCategory.SHEETS -> refreshRecentSheets()
                AiTaskCategory.WEBSITE_MCP -> Unit
            }
        }
    }

    fun refreshRecentEmails() {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.listRecentEmails(accessToken = token, maxResults = 8)
            }.onSuccess { emails ->
                updateAiTaskState {
                    it.copy(
                        isBusy = false,
                        recentEmails = emails,
                        statusMessage = if (isAr) {
                            "تم تحديث ${emails.size} رسالة"
                        } else {
                            "Loaded ${emails.size} recent email(s)"
                        }
                    )
                }
                appendAiTaskRun(
                    category = AiTaskCategory.EMAIL,
                    title = if (isAr) "تحديث البريد" else "Refreshed inbox",
                    summary = if (isAr) "${emails.size} رسالة حديثة" else "Loaded ${emails.size} recent message(s)",
                    status = AiTaskRunStatus.DONE
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر جلب رسائل Gmail" else "Could not load Gmail messages"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(AiTaskCategory.EMAIL, "Gmail sync", msg, AiTaskRunStatus.ERROR)
            }
        }
    }

    fun createDraftEmail(to: String, subject: String, body: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        if (to.isBlank() || !to.contains('@')) {
            updateAiTaskState {
                it.copy(
                    errorMessage = if (isAr) "أدخل بريداً إلكترونياً صحيحاً للمستلم" else "Enter a valid recipient email address."
                )
            }
            return
        }
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.createDraftEmail(
                    accessToken = token,
                    to = to,
                    subject = subject,
                    body = body
                )
            }.onSuccess { draft ->
                val msg = if (isAr) "تم حفظ المسودة إلى ${draft.to}" else "Saved draft to ${draft.to}"
                updateAiTaskState { it.copy(isBusy = false, statusMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.EMAIL,
                    title = draft.subject,
                    summary = msg,
                    status = AiTaskRunStatus.DONE
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر إنشاء المسودة" else "Could not create Gmail draft"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(AiTaskCategory.EMAIL, subject.ifBlank { "Draft" }, msg, AiTaskRunStatus.ERROR)
            }
        }
    }

    fun refreshRecentDocs() {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.listRecentDocs(accessToken = token, pageSize = 10)
            }.onSuccess { docs ->
                updateAiTaskState {
                    it.copy(
                        isBusy = false,
                        recentDocs = docs,
                        statusMessage = if (isAr) "تم تحديث ${docs.size} مستند" else "Loaded ${docs.size} recent doc(s)"
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر جلب مستندات Google" else "Could not load Google Docs"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
            }
        }
    }

    fun createGoogleDoc(title: String, initialText: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.createDocument(
                    accessToken = token,
                    title = title,
                    initialText = initialText
                )
            }.onSuccess { created ->
                val msg = if (isAr) "تم إنشاء المستند: ${created.title}" else "Created doc: ${created.title}"
                updateAiTaskState { it.copy(isBusy = false, statusMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.DOCS,
                    title = created.title,
                    summary = msg,
                    status = AiTaskRunStatus.DONE,
                    targetUrl = created.url
                )
                refreshRecentDocs()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر إنشاء المستند" else "Could not create Google Doc"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(AiTaskCategory.DOCS, title.ifBlank { "Google Doc" }, msg, AiTaskRunStatus.ERROR)
            }
        }
    }

    fun refreshRecentSheets() {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.listRecentSpreadsheets(accessToken = token, pageSize = 10)
            }.onSuccess { sheets ->
                updateAiTaskState {
                    it.copy(
                        isBusy = false,
                        recentSheets = sheets,
                        statusMessage = if (isAr) "تم تحديث ${sheets.size} جدول" else "Loaded ${sheets.size} recent sheet(s)"
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر جلب جداول Google" else "Could not load Google Sheets"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
            }
        }
    }

    fun createGoogleSheet(title: String, headersCsv: String, firstRowCsv: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val headers = headersCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val firstRow = firstRowCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.createSpreadsheet(
                    accessToken = token,
                    title = title,
                    headers = headers,
                    initialRow = firstRow
                )
            }.onSuccess { created ->
                val msg = if (isAr) "تم إنشاء الجدول: ${created.title}" else "Created sheet: ${created.title}"
                updateAiTaskState { it.copy(isBusy = false, statusMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.SHEETS,
                    title = created.title,
                    summary = msg,
                    status = AiTaskRunStatus.DONE,
                    targetUrl = created.url
                )
                refreshRecentSheets()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر إنشاء الجدول" else "Could not create Google Sheet"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(AiTaskCategory.SHEETS, title.ifBlank { "Google Sheet" }, msg, AiTaskRunStatus.ERROR)
            }
        }
    }

    fun appendSheetRow(spreadsheetId: String, rowCsv: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val values = rowCsv.split(',').map { it.trim() }
        if (spreadsheetId.isBlank() || values.all { it.isEmpty() }) {
            updateAiTaskState {
                it.copy(
                    errorMessage = if (isAr) "اختر جدولاً وأدخل قيماً مفصولة بفاصلة" else "Select a sheet and enter comma-separated values."
                )
            }
            return
        }
        ensureGoogleTasksAuthorized(silentOnly = false) { token ->
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                workspaceTaskService.appendSheetRow(
                    accessToken = token,
                    spreadsheetId = spreadsheetId,
                    values = values
                )
            }.onSuccess { updatedRange ->
                val msg = if (isAr) "تمت إضافة صف إلى $updatedRange" else "Appended row to $updatedRange"
                updateAiTaskState { it.copy(isBusy = false, statusMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.SHEETS,
                    title = if (isAr) "إضافة صف" else "Appended row",
                    summary = msg,
                    status = AiTaskRunStatus.DONE,
                    targetUrl = "https://docs.google.com/spreadsheets/d/$spreadsheetId/edit"
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّرت إضافة الصف" else "Could not append row"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
            }
        }
    }

    fun buildWebsiteMcpStarter(siteName: String, goal: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val (project, files) = WebsiteMcpTemplateBuilder.buildProject(
            siteNameRaw = siteName,
            siteGoalRaw = goal,
            isArabic = isAr
        )
        val now = System.currentTimeMillis()
        val msgId = UUID.randomUUID().toString()
        val assistantMsg = ChatMessage(
            id = msgId,
            role = ChatRole.ASSISTANT,
            headerTitle = project.projectName,
            text = project.summary,
            timestampMillis = now,
            isArabicReply = isAr,
            detectedLanguages = detectLanguagesInText(project.summary),
            replyMode = ReplyMode.DEV_AGENT,
            devProject = project,
            generatedFiles = files
        )
        mutateActiveConnectors { it + WorkspaceConnector.WEBSITE_MCP.id }
        _uiState.update { state ->
            val targetId = if (state.isGhostMode) null else state.activeSessionId
            if (state.isGhostMode) {
                state.copy(
                    ghostMessages = state.ghostMessages + assistantMsg,
                    isAiTaskSheetOpen = false,
                    openDevMessageId = msgId,
                    statusBannerMessage = if (isAr) {
                        "تم إنشاء مشروع الموقع مع خادم MCP المدمج"
                    } else {
                        "Website + MCP starter ready — deploy & connect in AI Tasks"
                    }
                )
            } else if (targetId != null && state.sessions.any { it.id == targetId }) {
                val updated = state.sessions.map { session ->
                    if (session.id == targetId) {
                        session.copy(
                            messages = session.messages + assistantMsg,
                            updatedAtMillis = now,
                            activeConnectorIds = session.activeConnectorIds + WorkspaceConnector.WEBSITE_MCP.id
                        )
                    } else {
                        session
                    }
                }.sortedByDescending { it.updatedAtMillis }
                state.copy(
                    sessions = updated,
                    isAiTaskSheetOpen = false,
                    openDevMessageId = msgId,
                    statusBannerMessage = if (isAr) {
                        "تم إنشاء مشروع الموقع مع خادم MCP المدمج"
                    } else {
                        "Website + MCP starter ready — deploy & connect in AI Tasks"
                    }
                )
            } else {
                val newSessionId = UUID.randomUUID().toString()
                val newSession = ChatSession(
                    id = newSessionId,
                    title = project.projectName,
                    messages = listOf(assistantMsg),
                    updatedAtMillis = now,
                    activeConnectorIds = state.draftConnectorIds + WorkspaceConnector.WEBSITE_MCP.id
                )
                state.copy(
                    sessions = listOf(newSession) + state.sessions,
                    activeSessionId = newSessionId,
                    draftConnectorIds = emptySet(),
                    isAiTaskSheetOpen = false,
                    openDevMessageId = msgId,
                    statusBannerMessage = if (isAr) {
                        "تم إنشاء مشروع الموقع مع خادم MCP المدمج"
                    } else {
                        "Website + MCP starter ready — deploy & connect in AI Tasks"
                    }
                )
            }
        }
        appendAiTaskRun(
            category = AiTaskCategory.WEBSITE_MCP,
            title = project.projectName,
            summary = if (isAr) "مشروع موقع مع خادم MCP جاهز للنشر" else "Built deployable Website + /mcp Worker project",
            status = AiTaskRunStatus.DONE
        )
    }

    fun askAiToBuildWebsiteMcp(siteName: String, goal: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val cleanName = siteName.trim().ifBlank { "my website" }
        val cleanGoal = goal.trim()
        val prompt = buildString {
            append("Build a complete website named \"$cleanName\" with a built-in Cloudflare Worker MCP server (`/mcp`) ")
            append("protected by Bearer token auth and tools to inspect and update hero, sections, and pages directly from AI.")
            if (cleanGoal.isNotEmpty()) append("\nGoal: $cleanGoal")
            if (isAr) append(" Reply in Arabic.")
        }
        mutateActiveConnectors { it + WorkspaceConnector.WEBSITE_MCP.id }
        _uiState.update {
            it.copy(
                isAiTaskSheetOpen = false,
                isAgentModeEnabled = true,
                isCreateImageMode = false,
                replyMode = ReplyMode.DEV_AGENT,
                inputText = prompt
            )
        }
    }

    fun connectWebsiteMcp(name: String, siteUrl: String, mcpUrl: String, token: String) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val cleanMcpUrl = mcpUrl.trim()
        if (cleanMcpUrl.isEmpty()) {
            updateAiTaskState {
                it.copy(errorMessage = if (isAr) "أدخل رابط خادم MCP بصيغة HTTPS" else "Enter an HTTPS MCP endpoint URL.")
            }
            return
        }
        val cleanSiteUrl = siteUrl.trim()
        if (cleanSiteUrl.isNotEmpty() && !cleanSiteUrl.startsWith("https://", ignoreCase = true)) {
            updateAiTaskState {
                it.copy(errorMessage = if (isAr) "رابط الموقع يجب أن يبدأ بـ https://" else "Website URL must start with https://")
            }
            return
        }
        val cleanToken = token.trim().takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val normalizedEndpoint = websiteMcpClient.normalizeAndValidateUrl(cleanMcpUrl)
                val connectResult = websiteMcpClient.connectAndListTools(
                    endpointUrl = normalizedEndpoint,
                    bearerToken = cleanToken
                )
                normalizedEndpoint to connectResult
            }.onSuccess { (normalizedEndpoint, result) ->
                val existing = _uiState.value.aiTaskState.connectedWebsites.firstOrNull {
                    it.mcpEndpointUrl.equals(normalizedEndpoint, ignoreCase = true)
                }
                val siteId = existing?.id ?: "site_${UUID.randomUUID().toString().take(8)}"
                WebsiteMcpTokenRegistry.putToken(siteId, cleanToken)
                val site = WebsiteMcpSite(
                    id = siteId,
                    name = name.trim().ifBlank { result.serverName }.take(60),
                    siteUrl = cleanSiteUrl,
                    mcpEndpointUrl = normalizedEndpoint,
                    hasTokenInSession = cleanToken != null,
                    isBuiltByDune = existing?.isBuiltByDune ?: false,
                    tools = result.tools,
                    lastConnectedAtMillis = System.currentTimeMillis(),
                    lastStatus = "${result.tools.size} tools"
                )
                val nextSites = listOf(site) + _uiState.value.aiTaskState.connectedWebsites.filterNot { it.id == siteId }
                mutateActiveConnectors { it + WorkspaceConnector.WEBSITE_MCP.id }
                updateAiTaskState {
                    it.copy(
                        isBusy = false,
                        connectedWebsites = nextSites,
                        selectedWebsiteId = siteId,
                        statusMessage = if (isAr) {
                            "تم الربط بـ ${site.name} (${site.tools.size} أداة)"
                        } else {
                            "Connected to ${site.name} (${site.tools.size} tools discovered)"
                        }
                    )
                }
                appendAiTaskRun(
                    category = AiTaskCategory.WEBSITE_MCP,
                    title = site.name,
                    summary = if (isAr) "تم اكتشاف ${site.tools.size} أداة MCP" else "Discovered ${site.tools.size} MCP tool(s)",
                    status = AiTaskRunStatus.DONE,
                    targetUrl = site.siteUrl.takeIf { it.isNotBlank() }
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر الاتصال بخادم MCP" else "Could not connect to Website MCP endpoint"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.WEBSITE_MCP,
                    title = name.ifBlank { "Website MCP" },
                    summary = msg,
                    status = AiTaskRunStatus.ERROR
                )
            }
        }
    }

    fun selectWebsiteMcp(siteId: String) {
        updateAiTaskState { it.copy(selectedWebsiteId = siteId, lastToolOutput = null, errorMessage = null) }
    }

    fun refreshWebsiteMcpTools(site: WebsiteMcpSite) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val token = WebsiteMcpTokenRegistry.getToken(site.id)
        viewModelScope.launch {
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                websiteMcpClient.connectAndListTools(site.mcpEndpointUrl, token)
            }.onSuccess { result ->
                val updatedSite = site.copy(
                    tools = result.tools,
                    hasTokenInSession = token != null,
                    lastConnectedAtMillis = System.currentTimeMillis(),
                    lastStatus = "${result.tools.size} tools"
                )
                updateAiTaskState { state ->
                    state.copy(
                        isBusy = false,
                        connectedWebsites = state.connectedWebsites.map {
                            if (it.id == site.id) updatedSite else it
                        },
                        statusMessage = if (isAr) {
                            "تم تحديث أدوات ${site.name} (${result.tools.size})"
                        } else {
                            "Synced ${result.tools.size} tool(s) from ${site.name}"
                        }
                    )
                }
                persistAiTaskData()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر مزامنة الأدوات" else "Could not sync MCP tools"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
            }
        }
    }

    fun removeWebsiteMcp(siteId: String) {
        WebsiteMcpTokenRegistry.removeToken(siteId)
        updateAiTaskState { state ->
            val remaining = state.connectedWebsites.filterNot { it.id == siteId }
            state.copy(
                connectedWebsites = remaining,
                selectedWebsiteId = if (state.selectedWebsiteId == siteId) remaining.firstOrNull()?.id else state.selectedWebsiteId,
                lastToolOutput = null
            )
        }
        persistAiTaskData()
    }

    fun runWebsiteMcpTool(site: WebsiteMcpSite, tool: WebsiteMcpTool, args: JSONObject) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val token = WebsiteMcpTokenRegistry.getToken(site.id)
        viewModelScope.launch {
            updateAiTaskState { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                websiteMcpClient.callTool(
                    endpointUrl = site.mcpEndpointUrl,
                    toolName = tool.name,
                    arguments = args,
                    bearerToken = token
                )
            }.onSuccess { result ->
                updateAiTaskState {
                    it.copy(
                        isBusy = false,
                        lastToolOutput = result.outputText,
                        statusMessage = if (result.success) {
                            if (isAr) "تم تنفيذ ${tool.name} (${result.durationMs}ms)" else "Ran ${tool.name} (${result.durationMs}ms)"
                        } else null,
                        errorMessage = if (!result.success) result.outputText.take(180) else null
                    )
                }
                appendAiTaskRun(
                    category = AiTaskCategory.WEBSITE_MCP,
                    title = "${site.name}: ${tool.name}",
                    summary = result.outputText.take(160),
                    status = if (result.success) AiTaskRunStatus.DONE else AiTaskRunStatus.ERROR,
                    targetUrl = site.siteUrl.takeIf { it.isNotBlank() }
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isAr) "تعذّر تنفيذ الأداة" else "Tool execution failed"
                updateAiTaskState { it.copy(isBusy = false, errorMessage = msg) }
                appendAiTaskRun(
                    category = AiTaskCategory.WEBSITE_MCP,
                    title = "${site.name}: ${tool.name}",
                    summary = msg,
                    status = AiTaskRunStatus.ERROR
                )
            }
        }
    }

    fun manageWebsiteInChat(site: WebsiteMcpSite) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val prompt = buildString {
            append("I want to manage my website \"${site.name}\" with AI. Show me its current content first, then ask what I want to change.")
            if (isAr) append(" Reply in Arabic.")
        }
        mutateActiveConnectors { it + WorkspaceConnector.WEBSITE_MCP.id }
        _uiState.update {
            it.copy(
                isAiTaskSheetOpen = false,
                inputText = prompt
            )
        }
    }

    fun sendTaskPromptToChat(category: AiTaskCategory, prompt: String) {
        val connectorId = when (category) {
            AiTaskCategory.EMAIL -> WorkspaceConnector.GMAIL.id
            AiTaskCategory.DOCS -> WorkspaceConnector.DOCS.id
            AiTaskCategory.SHEETS -> WorkspaceConnector.SHEETS.id
            AiTaskCategory.WEBSITE_MCP -> WorkspaceConnector.WEBSITE_MCP.id
        }
        mutateActiveConnectors { it + connectorId }
        _uiState.update {
            it.copy(
                isAiTaskSheetOpen = false,
                inputText = prompt.trim()
            )
        }
    }

    fun sendConnectorPromptToChat(tab: ConnectorHubTab, prompt: String) {
        val connectorId = when (tab) {
            ConnectorHubTab.CUSTOM -> WorkspaceConnector.WEBSITE_MCP.id
            ConnectorHubTab.GITHUB -> WorkspaceConnector.GITHUB.id
            ConnectorHubTab.FIREBASE -> WorkspaceConnector.FIREBASE.id
            ConnectorHubTab.MAPS -> WorkspaceConnector.MAPS.id
            ConnectorHubTab.WORKSPACE -> WorkspaceConnector.DRIVE.id
        }
        mutateActiveConnectors { it + connectorId }
        _uiState.update {
            it.copy(
                isConnectorsHubOpen = false,
                inputText = prompt.trim()
            )
        }
    }

    private fun mutateActiveConnectors(transform: (Set<String>) -> Set<String>) {
        _uiState.update { state ->
            val sessionId = if (state.isGhostMode) null else state.activeSessionId
            if (sessionId != null && state.sessions.any { it.id == sessionId }) {
                val updated = state.sessions.map { session ->
                    if (session.id == sessionId) {
                        session.copy(activeConnectorIds = transform(session.activeConnectorIds))
                    } else {
                        session
                    }
                }
                state.copy(sessions = updated)
            } else {
                state.copy(draftConnectorIds = transform(state.draftConnectorIds))
            }
        }
    }

    fun openConnectorsPopover() {
        _uiState.update { it.copy(isConnectorsPopoverOpen = true) }
    }

    fun dismissConnectorsPopover() {
        _uiState.update { it.copy(isConnectorsPopoverOpen = false) }
    }

    fun openSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = true) }
    }

    fun dismissSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = false) }
    }

    fun openAccountSheet() {
        _uiState.update { it.copy(isAccountSheetOpen = true) }
    }

    fun dismissAccountSheet() {
        _uiState.update { it.copy(isAccountSheetOpen = false) }
    }

    fun openArtifactsSheet() {
        _uiState.update { it.copy(isArtifactsSheetOpen = true, selectedArtifact = null) }
    }

    fun dismissArtifactsSheet() {
        _uiState.update { it.copy(isArtifactsSheetOpen = false, selectedArtifact = null) }
    }

    fun selectArtifact(category: ArtifactCategory?) {
        _uiState.update { it.copy(selectedArtifact = category) }
    }

    fun openPaperReader(messageId: String) {
        _uiState.update {
            it.copy(
                openPaperMessageId = messageId,
                openDevMessageId = null,
            )
        }
    }

    fun closePaperReader() {
        _uiState.update { it.copy(openPaperMessageId = null) }
    }

    fun openDevIde(messageId: String) {
        _uiState.update {
            it.copy(
                openDevMessageId = messageId,
                openPaperMessageId = null,
            )
        }
    }

    fun closeDevIde() {
        _uiState.update { it.copy(openDevMessageId = null) }
    }

    fun selectDevFile(messageId: String, path: String) {
        mutateMessage(messageId) { msg ->
            val project = msg.devProject ?: return@mutateMessage msg
            if (project.files.none { it.path == path }) return@mutateMessage msg
            msg.copy(devProject = project.copy(selectedFilePath = path))
        }
    }

    fun updateDevFileContent(messageId: String, path: String, newContent: String) {
        mutateMessage(messageId) { msg ->
            val project = msg.devProject ?: return@mutateMessage msg
            val updatedFiles = project.files.map { file ->
                if (file.path == path) file.copy(content = newContent) else file
            }
            val updatedEntries = updatedFiles.associate { it.path to it.content }
            val updatedAttachments = msg.generatedFiles.map { file ->
                when {
                    file.isZipArchive -> file.copy(zipEntries = updatedEntries)
                    file.fileName == path.substringAfterLast('/') -> file.copy(content = newContent)
                    else -> file
                }
            }
            msg.copy(
                devProject = project.copy(files = updatedFiles),
                generatedFiles = updatedAttachments
            )
        }
    }

    fun toggleColabAccelerator() {
        _uiState.update { state ->
            val next = if (state.colabAccelerator == "CPU") "T4 GPU" else "CPU"
            state.copy(colabAccelerator = next)
        }
    }

    fun syncDevProjectToDrive(messageId: String) {
        if (_uiState.value.isSyncingDriveMessageId != null) return
        val project = _uiState.value.activeMessages.firstOrNull { it.id == messageId }?.devProject ?: return
        val isAr = project.isArabic || _uiState.value.preferences.language == AppLanguage.ARABIC
        ensureGoogleWorkspaceAuthorized(
            scope = WorkspaceAuthScope.DRIVE_ONLY,
            silentOnly = false
        ) { token ->
            syncProjectWithToken(
                messageId = messageId,
                project = project,
                accessToken = token,
                showSuccessBanner = true,
                isAr = isAr,
                allowReauthRetry = true
            )
        }
    }

    private suspend fun syncProjectWithToken(
        messageId: String,
        project: com.example.model.DevAgentProject,
        accessToken: String,
        showSuccessBanner: Boolean,
        isAr: Boolean,
        allowReauthRetry: Boolean = true
    ) {
        _uiState.update { it.copy(isSyncingDriveMessageId = messageId) }
        try {
            val result = googleDriveService.syncDevProject(accessToken, project)
            val logLine = if (result.notebookName != null) {
                "[drive] Synced ${result.syncedFilesCount} file(s) & ${result.notebookName} to Dune Workspace"
            } else {
                "[drive] Synced ${result.syncedFilesCount} file(s) to Dune Workspace"
            }
            mutateMessage(messageId) { msg ->
                val p = msg.devProject ?: return@mutateMessage msg
                msg.copy(
                    devProject = p.copy(
                        driveFolderId = result.projectFolderId,
                        driveFolderUrl = result.projectFolderUrl,
                        colabNotebookFileId = result.notebookFileId,
                        colabUrl = result.colabUrl,
                        runLogs = (p.runLogs + logLine).distinct().takeLast(12)
                    )
                )
            }
            if (showSuccessBanner) {
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) {
                            "تمت المزامنة إلى Google Drive (${result.syncedFilesCount} ملفات)"
                        } else {
                            "Synced ${result.syncedFilesCount} file(s) to Google Drive (Dune Workspace)"
                        }
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: GoogleWorkspaceHttpException) {
            AppLog.w("ChatViewModel", "Google Drive sync HTTP ${e.status}")
            if (e.status == 401 && allowReauthRetry) {
                GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.DRIVE_ONLY)
                if (showSuccessBanner) {
                    ensureGoogleWorkspaceAuthorized(
                        scope = WorkspaceAuthScope.DRIVE_ONLY,
                        silentOnly = false
                    ) { freshToken ->
                        syncProjectWithToken(
                            messageId = messageId,
                            project = project,
                            accessToken = freshToken,
                            showSuccessBanner = true,
                            isAr = isAr,
                            allowReauthRetry = false
                        )
                    }
                    return
                }
            }
            if (showSuccessBanner) {
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) {
                            "تعذّرت مزامنة Google Drive: ${e.localizedMessage ?: "HTTP ${e.status}"}"
                        } else {
                            "Google Drive sync failed: ${e.localizedMessage ?: "HTTP ${e.status}"}"
                        }
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.w("ChatViewModel", "Google Drive sync failed: ${e.javaClass.simpleName}")
            if (showSuccessBanner) {
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) {
                            "تعذّرت مزامنة Google Drive: ${e.localizedMessage ?: "خطأ"}"
                        } else {
                            "Google Drive sync failed: ${e.localizedMessage ?: "error"}"
                        }
                    )
                }
            }
        } finally {
            _uiState.update {
                if (it.isSyncingDriveMessageId == messageId) it.copy(isSyncingDriveMessageId = null) else it
            }
        }
    }

    fun runDevFileOnColabMcp(messageId: String, filePath: String? = null) {
        if (_uiState.value.isRunningColabMessageId != null) return
        runDevFileOnColabMcpInternal(messageId = messageId, filePath = filePath, allowReauthRetry = true)
    }

    private fun runDevFileOnColabMcpInternal(
        messageId: String,
        filePath: String?,
        allowReauthRetry: Boolean
    ) {
        val project = _uiState.value.activeMessages.firstOrNull { it.id == messageId }?.devProject ?: return
        val isAr = project.isArabic || _uiState.value.preferences.language == AppLanguage.ARABIC
        val targetFile = project.files.firstOrNull { it.path == (filePath ?: project.selectedFilePath) }
            ?: project.files.firstOrNull {
                it.path.endsWith(".py", ignoreCase = true) || it.path.endsWith(".ipynb", ignoreCase = true)
            }
            ?: project.files.firstOrNull()
            ?: return

        val pythonSource = NotebookFormatConverter.extractRunnablePython(targetFile.path, targetFile.content)
        val accelerator = _uiState.value.colabAccelerator

        ensureGoogleWorkspaceAuthorized(
            scope = WorkspaceAuthScope.COLAB_ONLY,
            silentOnly = false
        ) { token ->
            _uiState.update { it.copy(isRunningColabMessageId = messageId) }
            try {
                val execResult = colabMcpClient.executePython(
                    accessToken = token,
                    code = pythonSource,
                    preferredAccelerator = accelerator
                )
                val formatted = execResult.formattedOutput()
                val logLine = "[colab-mcp] ${execResult.runtimeLabel} · ${execResult.durationMs}ms · " +
                    if (execResult.success) "OK" else "Error"
                mutateMessage(messageId) { msg ->
                    val p = msg.devProject ?: return@mutateMessage msg
                    msg.copy(
                        devProject = p.copy(
                            lastExecutionOutput = if (execResult.success) formatted else execResult.stdout.ifBlank { null },
                            lastExecutionError = if (execResult.success) null else formatted,
                            lastExecutedAtMillis = System.currentTimeMillis(),
                            runtimeSpecLabel = execResult.runtimeLabel,
                            runLogs = (p.runLogs + logLine).takeLast(12)
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (execResult.success) {
                            if (isAr) "تم التنفيذ عبر Google Colab MCP (${execResult.runtimeLabel})"
                            else "Executed on Google Colab MCP (${execResult.runtimeLabel})"
                        } else {
                            if (isAr) "أعاد Colab MCP خطأ أثناء التنفيذ"
                            else "Colab MCP reported an execution error"
                        }
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: GoogleWorkspaceHttpException) {
                AppLog.w("ChatViewModel", "Colab MCP HTTP ${e.status}")
                if (e.status == 401 && allowReauthRetry) {
                    GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.COLAB_ONLY)
                    runDevFileOnColabMcpInternal(
                        messageId = messageId,
                        filePath = filePath,
                        allowReauthRetry = false
                    )
                    return@ensureGoogleWorkspaceAuthorized
                }
                val errText = e.localizedMessage ?: "Colab MCP HTTP ${e.status}"
                mutateMessage(messageId) { msg ->
                    val p = msg.devProject ?: return@mutateMessage msg
                    msg.copy(
                        devProject = p.copy(
                            lastExecutionError = errText,
                            lastExecutedAtMillis = System.currentTimeMillis(),
                            runtimeSpecLabel = "Colab MCP ($accelerator)",
                            runLogs = (p.runLogs + "[colab-mcp] Failed: $errText").takeLast(12)
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) {
                            "تعذّر التشغيل عبر Colab MCP: $errText"
                        } else {
                            "Colab MCP error: $errText"
                        }
                    )
                }
            } catch (e: Exception) {
                AppLog.w("ChatViewModel", "Colab MCP execution failed: ${e.javaClass.simpleName}")
                val errText = e.localizedMessage ?: "Colab MCP execution failed."
                mutateMessage(messageId) { msg ->
                    val p = msg.devProject ?: return@mutateMessage msg
                    msg.copy(
                        devProject = p.copy(
                            lastExecutionError = errText,
                            lastExecutedAtMillis = System.currentTimeMillis(),
                            runtimeSpecLabel = "Colab MCP ($accelerator)",
                            runLogs = (p.runLogs + "[colab-mcp] Failed: $errText").takeLast(12)
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isAr) {
                            "تعذّر التشغيل عبر Colab MCP: $errText"
                        } else {
                            "Colab MCP error: $errText"
                        }
                    )
                }
            } finally {
                _uiState.update {
                    if (it.isRunningColabMessageId == messageId) it.copy(isRunningColabMessageId = null) else it
                }
            }
        }
    }

    fun refreshMarketChart(messageId: String, symbol: String, timeframe: String) {
        val currentMsg = _uiState.value.activeMessages.firstOrNull { it.id == messageId }
        val isArabic = currentMsg?.marketChart?.isArabic
            ?: (_uiState.value.preferences.language == AppLanguage.ARABIC)
        _uiState.update { it.copy(isRefreshingMarketMessageId = messageId) }
        viewModelScope.launch {
            val fresh = runCatching {
                MarketDataService.fetchMarketChart(
                    symbol = symbol,
                    timeframe = timeframe,
                    isArabic = isArabic
                )
            }.getOrNull()
            if (fresh != null) {
                mutateMessage(messageId) { msg ->
                    msg.copy(
                        marketChart = fresh,
                        headerTitle = "${fresh.symbol} · ${fresh.companyName}"
                    )
                }
            }
            _uiState.update { state ->
                if (state.isRefreshingMarketMessageId == messageId) {
                    state.copy(isRefreshingMarketMessageId = null)
                } else {
                    state
                }
            }
        }
    }

    fun toggleWishlist(offer: ShoppingOffer, selectedSize: String) {
        _uiState.update { state ->
            val exists = state.wishlist.any { it.offerId == offer.id }
            val next = if (exists) {
                state.wishlist.filterNot { it.offerId == offer.id }
            } else {
                listOf(
                    WishlistItem(
                        offerId = offer.id,
                        title = offer.title,
                        retailer = offer.retailer,
                        priceUsd = offer.priceUsd,
                        externalUrl = offer.externalUrl,
                        selectedSize = selectedSize.ifBlank { offer.sizes.firstOrNull() ?: "M" },
                        imageKey = offer.frontImageKey
                    )
                ) + state.wishlist
            }
            state.copy(wishlist = next)
        }
    }

    fun removeWishlistItem(offerId: String) {
        _uiState.update { state ->
            state.copy(wishlist = state.wishlist.filterNot { it.offerId == offerId })
        }
    }

    fun updateSellerListing(messageId: String, updated: SellerListingData) {
        mutateMessage(messageId) { msg ->
            msg.copy(sellerListing = updated)
        }
    }

    fun openGeneratedImagePreview(preview: GeneratedImagePreview) {
        _uiState.update { it.copy(previewGeneratedImage = preview) }
    }

    fun closeGeneratedImagePreview() {
        _uiState.update { it.copy(previewGeneratedImage = null) }
    }

    fun openTransferSheet(sessionId: String) {
        _uiState.update { it.copy(transferSessionId = sessionId) }
    }

    fun dismissTransferSheet() {
        _uiState.update { it.copy(transferSessionId = null) }
    }

    fun mergeSessionsIntoExisting(sourceId: String, targetId: String) {
        if (sourceId == targetId) {
            dismissTransferSheet()
            return
        }
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val source = state.sessions.firstOrNull { it.id == sourceId } ?: return@update state.copy(transferSessionId = null)
            val target = state.sessions.firstOrNull { it.id == targetId } ?: return@update state.copy(transferSessionId = null)
            val combinedMessages = (target.messages + source.messages)
                .distinctBy { it.id }
                .sortedBy { it.timestampMillis }
            val mergedTarget = target.copy(
                messages = combinedMessages,
                activeConnectorIds = target.activeConnectorIds + source.activeConnectorIds,
                updatedAtMillis = now
            )
            val updated = state.sessions
                .map { if (it.id == targetId) mergedTarget else it }
                .sortedByDescending { it.updatedAtMillis }
            state.copy(
                sessions = updated,
                activeSessionId = targetId,
                isGhostMode = false,
                transferSessionId = null
            )
        }
    }

    fun mergeSessionsIntoNew(sourceId: String, otherId: String) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val a = state.sessions.firstOrNull { it.id == sourceId } ?: return@update state.copy(transferSessionId = null)
            val b = state.sessions.firstOrNull { it.id == otherId } ?: return@update state.copy(transferSessionId = null)
            val combinedMessages = (a.messages + b.messages)
                .distinctBy { it.id }
                .sortedBy { it.timestampMillis }
            val newId = UUID.randomUUID().toString()
            val mergedTitle = "${a.title.take(18).trimEnd()} + ${b.title.take(18).trimEnd()}"
            val newSession = ChatSession(
                id = newId,
                title = mergedTitle,
                messages = combinedMessages,
                updatedAtMillis = now,
                isGhost = false,
                activeConnectorIds = a.activeConnectorIds + b.activeConnectorIds
            )
            state.copy(
                sessions = listOf(newSession) + state.sessions,
                activeSessionId = newId,
                isGhostMode = false,
                transferSessionId = null
            )
        }
    }

    fun updateStoryPaper(messageId: String, updated: StoryPaperData) {
        mutateMessage(messageId) { msg ->
            msg.copy(
                storyPaper = updated,
                headerTitle = updated.title,
                text = updated.toPlainText()
            )
        }
    }

    fun promoteMessageToPaper(messageId: String) {
        val state = _uiState.value
        val target = state.activeMessages.firstOrNull { it.id == messageId } ?: return
        if (target.storyPaper != null) {
            openPaperReader(messageId)
            return
        }
        val isArabic = target.isArabicReply || containsArabic(target.text)
        val dateFormat = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        )
        val title = target.headerTitle?.takeIf { it.isNotBlank() }
            ?: if (isArabic) "ملاحظة Dune" else "Dune Note"
        val tag = if (isArabic) "ورقة" else "Note"
        val rawBlocks = markdownToPlainParagraphs(target.text)
        val paragraphs = (if (rawBlocks.isEmpty()) listOf(target.text.trim()) else rawBlocks)
            .filter { it.isNotBlank() }
            .mapIndexed { idx, line ->
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = line,
                    highlight = if (idx == 0) HighlightTone.BLUE else HighlightTone.NONE,
                    tagLabel = if (idx == 0) tag else null
                )
            }
            .ifEmpty {
                listOf(PaperParagraph(id = UUID.randomUUID().toString(), text = title))
            }

        val paper = StoryPaperData(
            id = UUID.randomUUID().toString(),
            dateLabel = dateFormat.format(Date(target.timestampMillis)),
            title = title,
            categoryTag = tag,
            paragraphs = paragraphs,
            isArabic = isArabic
        )
        mutateMessage(messageId) { msg ->
            msg.copy(storyPaper = paper)
        }
        openPaperReader(messageId)
    }

    fun setPaperPlayback(messageId: String?, paragraphIndex: Int) {
        _uiState.update {
            it.copy(
                playingPaperMessageId = messageId,
                playingParagraphIndex = if (messageId == null) -1 else paragraphIndex
            )
        }
    }

    fun openImagePreview(uri: String) {
        _uiState.update { it.copy(previewImageUri = uri) }
    }

    fun closeImagePreview() {
        _uiState.update { it.copy(previewImageUri = null) }
    }

    fun showStatusBanner(message: String?) {
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    fun nextHeroVerse() {
        _uiState.update { it.copy(verseSeed = it.verseSeed + 1) }
    }

    fun toggleGhostMode() {
        replyJob?.cancel()
        _uiState.update { state ->
            val enteringGhost = !state.isGhostMode
            state.copy(
                isGhostMode = enteringGhost,
                ghostMessages = emptyList(),
                verseSeed = state.verseSeed + 1,
                isGenerating = false,
                streamingMessageId = null,
                pendingImageUri = null,
                pendingImageUris = emptyList(),
                pendingFiles = emptyList(),
                inputText = "",
                openPaperMessageId = null,
                openDevMessageId = null,
                playingPaperMessageId = null,
                playingParagraphIndex = -1,
                speakingMessageId = null,
                draftConnectorIds = emptySet(),
                isConnectorsPopoverOpen = false
            )
        }
    }

    fun startNewChat(ghost: Boolean = false) {
        replyJob?.cancel()
        _uiState.update { state ->
            state.copy(
                activeSessionId = null,
                isGhostMode = ghost,
                ghostMessages = emptyList(),
                verseSeed = state.verseSeed + 1,
                isGenerating = false,
                streamingMessageId = null,
                pendingImageUri = null,
                pendingImageUris = emptyList(),
                pendingFiles = emptyList(),
                inputText = "",
                drawerSearchQuery = "",
                openPaperMessageId = null,
                openDevMessageId = null,
                playingPaperMessageId = null,
                playingParagraphIndex = -1,
                speakingMessageId = null,
                draftConnectorIds = emptySet(),
                isConnectorsPopoverOpen = false
            )
        }
    }

    fun selectSession(sessionId: String) {
        replyJob?.cancel()
        _uiState.update { state ->
            state.copy(
                activeSessionId = sessionId,
                isGhostMode = false,
                ghostMessages = emptyList(),
                isGenerating = false,
                streamingMessageId = null,
                drawerSearchQuery = "",
                openPaperMessageId = null,
                openDevMessageId = null,
                playingPaperMessageId = null,
                playingParagraphIndex = -1,
                speakingMessageId = null,
                isConnectorsPopoverOpen = false
            )
        }
    }

    fun deleteSession(sessionId: String) {
        if (sessionId == _uiState.value.activeSessionId) stopGenerating()
        _uiState.update { state ->
            val remaining = state.sessions.filterNot { it.id == sessionId }
            val deletedActive = state.activeSessionId == sessionId
            state.copy(
                sessions = remaining,
                activeSessionId = if (deletedActive) null else state.activeSessionId,
                openPaperMessageId = if (deletedActive) null else state.openPaperMessageId,
                openDevMessageId = if (deletedActive) null else state.openDevMessageId,
                playingPaperMessageId = if (deletedActive) null else state.playingPaperMessageId,
                playingParagraphIndex = if (deletedActive) -1 else state.playingParagraphIndex,
                transferSessionId = if (state.transferSessionId == sessionId) null else state.transferSessionId
            )
        }
    }

    fun clearAllSessions() {
        replyJob?.cancel()
        _uiState.update { state ->
            state.copy(
                sessions = emptyList(),
                activeSessionId = null,
                ghostMessages = emptyList(),
                isGenerating = false,
                streamingMessageId = null,
                drawerSearchQuery = "",
                openPaperMessageId = null,
                openDevMessageId = null,
                playingPaperMessageId = null,
                playingParagraphIndex = -1,
                speakingMessageId = null,
                transferSessionId = null
            )
        }
    }

    fun setMessageFeedback(messageId: String, target: MessageFeedback) {
        mutateMessage(messageId) { msg ->
            val next = if (msg.feedback == target) MessageFeedback.NONE else target
            msg.copy(feedback = next)
        }
    }

    private fun mutateMessage(messageId: String, transform: (ChatMessage) -> ChatMessage) {
        _uiState.update { state ->
            val updater: (ChatMessage) -> ChatMessage = { msg ->
                if (msg.id == messageId) transform(msg) else msg
            }
            if (state.isGhostMode) {
                state.copy(ghostMessages = state.ghostMessages.map(updater))
            } else {
                state.copy(
                    sessions = state.sessions.map { session ->
                        if (session.id == state.activeSessionId) {
                            session.copy(messages = session.messages.map(updater))
                        } else {
                            session
                        }
                    }
                )
            }
        }
    }

    fun sendStarterPrompt(prompt: String) {
        _uiState.update {
            it.copy(
                isArtifactsSheetOpen = false,
                selectedArtifact = null
            )
        }
        val state = _uiState.value
        if (state.inputText.isBlank()) {
            _uiState.update { it.copy(inputText = prompt) }
            sendCurrentMessage()
        } else if (!state.isGenerating) {
            // Send the prompt on its own and keep what the user already typed.
            sendMessageInternal(
                text = prompt.trim(),
                modeOverride = null,
                onReplyReady = null,
                clearComposer = false
            )
        }
    }

    fun retryMessage(messageId: String) {
        val state = _uiState.value
        if (state.isGenerating) return
        val messages = state.activeMessages
        val targetIndex = messages.indexOfFirst { it.id == messageId && it.role == ChatRole.ASSISTANT }
        if (targetIndex < 0) return
        val targetMessage = messages[targetIndex]
        val userMessage = messages.subList(0, targetIndex).lastOrNull { it.role == ChatRole.USER } ?: return
        val options = turnOptions.remove(messageId) ?: TurnOptions(
            thinking = targetMessage.wasThinkingMode || state.isThinkingEnabled,
            agent = targetMessage.replyMode == ReplyMode.DEV_AGENT || state.isAgentModeEnabled,
            createImage = targetMessage.replyMode == ReplyMode.IMAGE_GEN || state.isCreateImageMode,
            mode = targetMessage.replyMode,
            isVoiceTurn = false
        )
        // Drop the assistant reply being retried (and anything after it if retrying an earlier turn)
        val userIndex = messages.indexOfFirst { it.id == userMessage.id }
        val keepMessages = if (userIndex >= 0) messages.subList(0, userIndex + 1) else messages.filterNot { it.id == messageId }
        _uiState.update { current ->
            if (current.isGhostMode) {
                current.copy(ghostMessages = keepMessages)
            } else {
                current.copy(
                    sessions = current.sessions.map { s ->
                        if (s.id == current.activeSessionId) {
                            s.copy(messages = keepMessages)
                        } else s
                    }
                )
            }
        }
        sendMessageInternal(
            text = userMessage.text,
            imageUris = userMessage.allImageUris,
            attachedFiles = userMessage.attachedFiles,
            modeOverride = options.mode,
            isVoiceTurn = options.isVoiceTurn,
            onReplyReady = null,
            clearComposer = false,
            retryOf = userMessage,
            retryOptions = options
        )
    }

    /**
     * Edits a previously sent user message in-place, trims replies after it so the conversation
     * stays coherent, and immediately re-sends the updated prompt with its original attachments.
     */
    fun editAndResendUserMessage(userMessageId: String, newText: String) {
        val trimmed = newText.trim()
        val state = _uiState.value
        if (state.isGenerating) return
        val messages = state.activeMessages
        val userIndex = messages.indexOfFirst { it.id == userMessageId && it.role == ChatRole.USER }
        if (userIndex < 0) return
        val original = messages[userIndex]
        if (trimmed.isEmpty() && original.allImageUris.isEmpty() && original.attachedFiles.isEmpty()) return

        val updatedUserMessage = original.copy(
            text = trimmed,
            timestampMillis = System.currentTimeMillis(),
            detectedLanguages = detectLanguagesInText(trimmed)
        )
        val trimmedHistory = messages.subList(0, userIndex) + updatedUserMessage
        _uiState.update { current ->
            if (current.isGhostMode) {
                current.copy(ghostMessages = trimmedHistory)
            } else {
                current.copy(
                    sessions = current.sessions.map { s ->
                        if (s.id == current.activeSessionId) {
                            s.copy(messages = trimmedHistory, updatedAtMillis = updatedUserMessage.timestampMillis)
                        } else s
                    }
                )
            }
        }
        val options = TurnOptions(
            thinking = state.isThinkingEnabled,
            agent = state.isAgentModeEnabled || original.replyMode == ReplyMode.DEV_AGENT,
            createImage = state.isCreateImageMode || original.replyMode == ReplyMode.IMAGE_GEN,
            mode = original.replyMode,
            isVoiceTurn = false
        )
        sendMessageInternal(
            text = trimmed,
            imageUris = original.allImageUris,
            attachedFiles = original.attachedFiles,
            modeOverride = original.replyMode,
            isVoiceTurn = false,
            onReplyReady = null,
            clearComposer = false,
            retryOf = updatedUserMessage,
            retryOptions = options
        )
    }

    fun sendQuickModeSample(mode: ReplyMode, prompt: String) {
        if (_uiState.value.isGenerating) return
        _uiState.update { it.copy(replyMode = mode) }
        sendMessageInternal(
            text = prompt.trim(),
            imageUris = emptyList(),
            attachedFiles = emptyList(),
            modeOverride = mode,
            onReplyReady = null
        )
    }

    fun stopGenerating() {
        val activeStreamId = _uiState.value.streamingMessageId
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val stoppedNote = if (isAr) "تم إيقاف الرد." else "Generation stopped."
        activeReplyGenerationId++
        replyJob?.cancel()
        replyJob = null
        GenerationKeepAliveService.onStopRequested = null
        GenerationKeepAliveService.stop(getApplication())
        _uiState.update { state ->
            val clearLive: (ChatMessage) -> ChatMessage = { msg ->
                if (msg.id == activeStreamId) {
                    val preserved = msg.text.trimEnd()
                    val nextText = if (preserved.isNotEmpty()) {
                        preserved
                    } else {
                        "> [!NOTE]\n> $stoppedNote"
                    }
                    msg.copy(
                        text = nextText,
                        liveEditingStep = null,
                        isFailed = true
                    )
                } else if (msg.liveEditingStep != null) {
                    msg.copy(liveEditingStep = null)
                } else {
                    msg
                }
            }
            val nextGhost = state.ghostMessages.map(clearLive)
            val nextSessions = state.sessions.map { s ->
                if (s.id == state.activeSessionId) s.copy(messages = s.messages.map(clearLive)) else s
            }
            // If generation stopped before any assistant bubble was inserted, insert a retryable stopped bubble
            val hadAssistantBubble = activeStreamId != null && (
                (state.isGhostMode && nextGhost.any { it.id == activeStreamId }) ||
                    (!state.isGhostMode && nextSessions.firstOrNull { it.id == state.activeSessionId }?.messages?.any { it.id == activeStreamId } == true)
                )
            val fallbackStopped = if (!hadAssistantBubble && state.isGenerating) {
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.ASSISTANT,
                    text = "> [!NOTE]\n> $stoppedNote",
                    headerTitle = if (isAr) "تم الإيقاف" else "Stopped",
                    timestampMillis = System.currentTimeMillis(),
                    isArabicReply = isAr,
                    isFailed = true
                )
            } else null

            state.copy(
                ghostMessages = if (state.isGhostMode && fallbackStopped != null) nextGhost + fallbackStopped else nextGhost,
                sessions = if (!state.isGhostMode && fallbackStopped != null) {
                    nextSessions.map { s ->
                        if (s.id == state.activeSessionId) s.copy(messages = s.messages + fallbackStopped) else s
                    }
                } else nextSessions,
                isGenerating = false,
                streamingMessageId = null,
                browserActivity = null,
                liveProgress = null
            )
        }
    }

    fun sendCurrentMessage(onReplyReady: ((ChatMessage) -> Unit)? = null) {
        val current = _uiState.value
        val trimmed = current.inputText.trim()
        val imageUris = current.allPendingImageUris
        val attachedFiles = current.pendingFiles
        if ((trimmed.isEmpty() && imageUris.isEmpty() && attachedFiles.isEmpty()) || current.isGenerating) return

        sendMessageInternal(
            text = trimmed,
            imageUris = imageUris,
            attachedFiles = attachedFiles,
            modeOverride = null,
            onReplyReady = onReplyReady
        )
    }

    fun sendVoiceTranscript(
        transcript: String,
        onVoiceStreamDelta: ((String) -> Unit)? = null,
        onReplyReady: ((ChatMessage) -> Unit)? = null,
        onVoiceTurnFailed: ((String) -> Unit)? = null
    ) {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty() || _uiState.value.isGenerating) {
            onVoiceTurnFailed?.invoke("")
            return
        }
        sendMessageInternal(
            text = trimmed,
            imageUris = emptyList(),
            attachedFiles = emptyList(),
            modeOverride = null,
            isVoiceTurn = true,
            onReplyReady = onReplyReady,
            onVoiceStreamDelta = onVoiceStreamDelta,
            onVoiceTurnFailed = onVoiceTurnFailed
        )
    }

    private fun sendMessageInternal(
        text: String,
        imageUris: List<String> = emptyList(),
        attachedFiles: List<AttachedUserFile> = emptyList(),
        modeOverride: ReplyMode?,
        isVoiceTurn: Boolean = false,
        onReplyReady: ((ChatMessage) -> Unit)?,
        onVoiceStreamDelta: ((String) -> Unit)? = null,
        onVoiceTurnFailed: ((String) -> Unit)? = null,
        clearComposer: Boolean = !isVoiceTurn,
        retryOf: ChatMessage? = null,
        retryOptions: TurnOptions? = null,
        skipColabAuthPrompt: Boolean = false
    ) {
        val currentState = _uiState.value
        val prefs = currentState.preferences
        val isGhost = currentState.isGhostMode ||
            (retryOf == null && isVoiceTurn && prefs.dontShareVoiceConversations)
        val createImageActive = retryOptions?.createImage ?: currentState.isCreateImageMode
        // Greetings and "just give me the zip" skip Agent / Thinking for this turn only.
        val isSimpleTurn = !createImageActive && imageUris.isEmpty() && attachedFiles.isEmpty() &&
            (com.example.data.RequestIntent.isSmallTalk(text) || com.example.data.RequestIntent.isZipOnly(text))
        val thinkingActive = !isSimpleTurn && (retryOptions?.thinking ?: currentState.isThinkingEnabled)
        val agentActive = !isSimpleTurn && (retryOptions?.agent ?: currentState.isAgentModeEnabled)
        val activeMode = if (isSimpleTurn) ReplyMode.CHAT else modeOverride ?: currentState.replyMode
        if (retryOf == null && dailyLimitReached(activeMode, isVoiceTurn, createImageActive)) {
            val isAr = prefs.language == AppLanguage.ARABIC
            val limitMsg = if (isAr) {
                "وصلت للحد اليومي لخطتك. يتجدد غداً أو رقِّ خطتك."
            } else {
                "Daily limit reached. Resets tomorrow, or upgrade your plan."
            }
            android.widget.Toast.makeText(
                getApplication(),
                limitMsg,
                android.widget.Toast.LENGTH_LONG
            ).show()
            if (isVoiceTurn) {
                onVoiceTurnFailed?.invoke(limitMsg)
            }
            return
        }
        // Auto-activate Google Colab MCP and request OAuth consent cleanly if the user asks to
        // connect or run code on Colab in this conversation, then automatically resume the turn.
        if (retryOf == null && !skipColabAuthPrompt && text.isNotBlank() &&
            ColabMcpIntentHelper.requestsColabAction(text) &&
            !text.contains("disconnect", ignoreCase = true) &&
            !text.contains("افصل")
        ) {
            if (WorkspaceConnector.COLAB_MCP !in currentState.activeConnectors) {
                mutateActiveConnectors { it + WorkspaceConnector.COLAB_MCP.id }
            }
            if (GoogleWorkspaceAuthManager.getValidCachedColabToken() == null) {
                val isArColab = prefs.language == AppLanguage.ARABIC || containsArabic(text)
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (isArColab) {
                            "وافق على صلاحية Google Colab MCP ليتصل الذكاء ويشغّل الكود…"
                        } else {
                            "Approve Google Colab MCP access so the AI can connect and run your code…"
                        }
                    )
                }
                val resumeTurn: () -> Unit = {
                    sendMessageInternal(
                        text = text,
                        imageUris = imageUris,
                        attachedFiles = attachedFiles,
                        modeOverride = modeOverride,
                        isVoiceTurn = isVoiceTurn,
                        onReplyReady = onReplyReady,
                        onVoiceStreamDelta = onVoiceStreamDelta,
                        onVoiceTurnFailed = onVoiceTurnFailed,
                        clearComposer = clearComposer,
                        retryOf = retryOf,
                        retryOptions = retryOptions,
                        skipColabAuthPrompt = true
                    )
                }
                ensureGoogleWorkspaceAuthorized(
                    scope = WorkspaceAuthScope.COLAB_ONLY,
                    silentOnly = false,
                    onUnavailable = { resumeTurn() }
                ) {
                    resumeTurn()
                }
                return
            }
        }

        // Handle natural-language GitHub smart flow (PAT prompt, repo switch, safe branch push)
        if (retryOf == null && text.isNotBlank()) {
            val isArCmd = prefs.language == AppLanguage.ARABIC || containsArabic(text)
            val explicitMain = GitHubBranchPolicy.explicitlyRequestsMainBranch(text)
            val latestDevMsg = currentState.activeMessages.lastOrNull { it.devProject != null }
            val wantsRepoChange = GitHubBranchPolicy.requestsRepoChange(text)
            val wantsPush = GitHubBranchPolicy.requestsGitHubPush(text)

            if (wantsRepoChange && currentState.connectorsState.isGitHubConnected) {
                openGitHubTargetPicker(
                    pendingPushMessageId = if (wantsPush) latestDevMsg?.id else null,
                    allowMain = explicitMain
                )
                val reply = if (isArCmd) {
                    "افتح اختيار المستودع الآن لتحديد مستودع **موجود** أو **جديد** وفرع الرفع الآمن."
                } else {
                    "Opening the repository picker so you can choose an **existing** or **new** repo and safe branch."
                }
                appendGitHubAssistantReply(reply, if (isArCmd) "تغيير المستودع" else "Switch repo", isArCmd)
                _uiState.update {
                    it.copy(
                        inputText = if (clearComposer) "" else it.inputText,
                        pendingImageUri = if (clearComposer) null else it.pendingImageUri,
                        pendingImageUris = if (clearComposer) emptyList() else it.pendingImageUris,
                        pendingFiles = if (clearComposer) emptyList() else it.pendingFiles
                    )
                }
                return
            }

            if (wantsPush && latestDevMsg != null) {
                _uiState.update {
                    it.copy(
                        inputText = if (clearComposer) "" else it.inputText,
                        pendingImageUri = if (clearComposer) null else it.pendingImageUri,
                        pendingImageUris = if (clearComposer) emptyList() else it.pendingImageUris,
                        pendingFiles = if (clearComposer) emptyList() else it.pendingFiles
                    )
                }
                pushDevProjectToGitHub(
                    messageId = latestDevMsg.id,
                    explicitBranch = null,
                    allowMain = explicitMain
                )
                return
            }
        }

        // Handle natural-language notification / briefing automation requests immediately
        val requestedAutomation = if (retryOf == null && text.isNotBlank() && imageUris.isEmpty() && attachedFiles.isEmpty()) {
            AutomationIntentParser.parse(text)
        } else {
            null
        }
        if (requestedAutomation != null) {
            val isAr = prefs.language == AppLanguage.ARABIC || containsArabic(text)
            val resolvedAutomation = if (
                requestedAutomation.type == AutomationType.STORE_WEBSITE_UPDATES &&
                requestedAutomation.promptOrUrl.isBlank() &&
                prefs.connectedStoreUrl.startsWith("https://")
            ) {
                requestedAutomation.copy(promptOrUrl = prefs.connectedStoreUrl)
            } else {
                requestedAutomation
            }
            upsertNotificationAutomation(resolvedAutomation)
            val needsPerm = !AppNotificationManager.hasNotificationPermission(getApplication())
            if (needsPerm) {
                requestOsNotificationPermission()
            }
            val missingUrlNote = if (
                resolvedAutomation.type == AutomationType.STORE_WEBSITE_UPDATES &&
                !resolvedAutomation.promptOrUrl.startsWith("https://")
            ) {
                if (isAr) "\n\nملاحظة: أضف رابط HTTPS للمتجر أو الموقع من **الإعدادات ← الإشعارات والأتمتة** لبدء جلب التحديثات."
                else "\n\nNote: Add your store or website's HTTPS feed URL in **Settings → Notifications & automations** to start polling updates."
            } else ""
            val gmailNote = if (
                resolvedAutomation.type == AutomationType.GMAIL_DAILY_SUMMARY &&
                GoogleWorkspaceAuthManager.getValidCachedTaskToken() == null
            ) {
                if (isAr) "\n\nملاحظة: اربط **Gmail** من الموصلات لتصلك ملخصات بريدك الحقيقية."
                else "\n\nNote: Connect **Gmail** in Connectors so Dune can fetch your real inbox summary."
            } else ""
            val permNote = if (needsPerm) {
                if (isAr) "\n\nاسمح بإذن الإشعارات الذي ظهر لك لتصلك التنبيهات في وقتها."
                else "\n\nAllow the notification permission prompt so these briefings can be delivered."
            } else ""
            val confirmBody = if (isAr) {
                "تمت جدولة **${resolvedAutomation.title}** (${resolvedAutomation.frequency.label(true)} عند **${resolvedAutomation.formattedTime()}**). يمكنك تعديلها أو إيقافها في أي وقت من **الإعدادات ← الإشعارات والأتمتة**.$missingUrlNote$gmailNote$permNote"
            } else {
                "Scheduled **${resolvedAutomation.title}** (${resolvedAutomation.frequency.label(false)} at **${resolvedAutomation.formattedTime()}**). You can edit, run, or disable it anytime in **Settings → Notifications & automations**.$missingUrlNote$gmailNote$permNote"
            }
            val nowAuto = System.currentTimeMillis()
            val userAutoMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.USER,
                text = text,
                timestampMillis = nowAuto,
                detectedLanguages = detectLanguagesInText(text),
                replyMode = ReplyMode.CHAT
            )
            val replyAutoMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.ASSISTANT,
                text = confirmBody,
                headerTitle = if (isAr) "تمت جدولة الأتمتة" else "Automation scheduled",
                timestampMillis = nowAuto + 1L,
                isArabicReply = isAr,
                detectedLanguages = detectLanguagesInText(confirmBody),
                replyMode = ReplyMode.CHAT
            )
            if (isGhost) {
                _uiState.update { state ->
                    state.copy(
                        isGhostMode = true,
                        ghostMessages = state.ghostMessages + userAutoMsg + replyAutoMsg,
                        inputText = if (clearComposer) "" else state.inputText
                    )
                }
            } else {
                val existingId = currentState.activeSessionId
                if (existingId != null && currentState.sessions.any { it.id == existingId }) {
                    _uiState.update { state ->
                        state.copy(
                            sessions = state.sessions.map { s ->
                                if (s.id == existingId) s.copy(messages = s.messages + userAutoMsg + replyAutoMsg) else s
                            },
                            inputText = if (clearComposer) "" else state.inputText
                        )
                    }
                } else {
                    val newSession = ChatSession(
                        id = UUID.randomUUID().toString(),
                        title = text.take(40),
                        messages = listOf(userAutoMsg, replyAutoMsg),
                        updatedAtMillis = nowAuto,
                        activeConnectorIds = currentState.draftConnectorIds
                    )
                    _uiState.update { state ->
                        state.copy(
                            sessions = listOf(newSession) + state.sessions,
                            activeSessionId = newSession.id,
                            draftConnectorIds = emptySet(),
                            inputText = if (clearComposer) "" else state.inputText
                        )
                    }
                }
            }
            if (isVoiceTurn) onReplyReady?.invoke(replyAutoMsg)
            return
        }

        // Handle natural-language connect/disconnect requests immediately right on screen
        val connectorCommand = if (retryOf == null && text.isNotBlank()) {
            ConnectorIntentParser.parse(text)
        } else {
            null
        }
        if (connectorCommand != null) {
            val isGitHubConnect = connectorCommand.action == ConnectorAction.CONNECT &&
                WorkspaceConnector.GITHUB in connectorCommand.connectors
            val ghAlreadyConnected = _uiState.value.connectorsState.isGitHubConnected
            applyConnectorCommand(
                connectorCommand,
                openSheet = connectorCommand.isStandalone && !isGitHubConnect
            )
            if (connectorCommand.isStandalone) {
                val isAr = prefs.language == AppLanguage.ARABIC || containsArabic(text)
                val names = connectorCommand.connectors.joinToString(", ") {
                    ConnectorIntentParser.displayName(it, isAr)
                }
                val isConnect = connectorCommand.action == ConnectorAction.CONNECT
                val replyBody = when {
                    isGitHubConnect && !ghAlreadyConnected && isAr ->
                        "أدخل **رمز الوصول الشخصي (PAT)** في النافذة الظاهرة لربط GitHub بأمان. يُحفظ في الذاكرة فقط، وبعد الاتصال يمكنك اختيار مستودع **جديد** أو **موجود** (والرفع دائماً على فرع آمن غير `main`)."
                    isGitHubConnect && !ghAlreadyConnected ->
                        "Paste your **GitHub Personal Access Token (PAT)** in the prompt to connect safely. It stays in memory only — once connected, I'll let you pick a **new** or **existing** repo (and remember it for future pushes on a safe branch, never `main`)."
                    isGitHubConnect && ghAlreadyConnected -> {
                        val repo = _uiState.value.connectorsState.selectedGitHubRepo
                        val branch = _uiState.value.connectorsState.selectedGitHubBranch
                            .ifBlank { repo?.let { "dune/${GitHubBranchPolicy.slugifyForBranch(it.name)}" } ?: "dune/changes" }
                        if (repo != null) {
                            if (isAr) "حساب **GitHub (@${_uiState.value.connectorsState.gitHubUsername})** متصل بالفعل ويستخدم **${repo.fullName}** على الفرع **`$branch`**. قل «غيّر المستودع» إذا أردت اختيار مستودع آخر."
                            else "**GitHub (@${_uiState.value.connectorsState.gitHubUsername})** is already connected using **${repo.fullName}** on safe branch **`$branch`**. Say *switch repo* anytime to change it."
                        } else {
                            openGitHubTargetPicker()
                            if (isAr) "حساب GitHub متصل. اختر الآن مستودعاً جديداً أو موجوداً." else "GitHub is connected. Pick a new or existing repository in the dialog."
                        }
                    }
                    isConnect && isAr -> "تم ربط **$names** على الشاشة في هذه المحادثة."
                    isConnect -> "Connected **$names** on screen for this chat."
                    isAr -> "تم فصل **$names** على الشاشة في هذه المحادثة."
                    else -> "Disconnected **$names** on screen for this chat."
                }
                val nowCmd = System.currentTimeMillis()
                val userMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.USER,
                    text = text,
                    imageUri = imageUris.firstOrNull(),
                    imageUris = imageUris,
                    attachedFiles = attachedFiles,
                    timestampMillis = nowCmd,
                    detectedLanguages = detectLanguagesInText(text),
                    replyMode = ReplyMode.CHAT
                )
                val replyMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.ASSISTANT,
                    text = replyBody,
                    headerTitle = if (isAr) {
                        if (isConnect) "تم الربط" else "تم الفصل"
                    } else {
                        if (isConnect) "Connected" else "Disconnected"
                    },
                    timestampMillis = nowCmd + 1L,
                    isArabicReply = isAr,
                    detectedLanguages = detectLanguagesInText(replyBody),
                    replyMode = ReplyMode.CHAT
                )
                if (isGhost) {
                    _uiState.update { state ->
                        state.copy(
                            isGhostMode = true,
                            ghostMessages = state.ghostMessages + userMsg + replyMsg,
                            inputText = if (clearComposer) "" else state.inputText,
                            pendingImageUri = if (clearComposer) null else state.pendingImageUri,
                            pendingImageUris = if (clearComposer) emptyList() else state.pendingImageUris,
                            pendingFiles = if (clearComposer) emptyList() else state.pendingFiles
                        )
                    }
                } else {
                    val existingId = currentState.activeSessionId
                    if (existingId != null && currentState.sessions.any { it.id == existingId }) {
                        _uiState.update { state ->
                            state.copy(
                                sessions = state.sessions.map { s ->
                                    if (s.id == existingId) {
                                        s.copy(
                                            messages = s.messages + userMsg + replyMsg,
                                            updatedAtMillis = nowCmd
                                        )
                                    } else s
                                },
                                inputText = if (clearComposer) "" else state.inputText,
                                pendingImageUri = if (clearComposer) null else state.pendingImageUri,
                                pendingImageUris = if (clearComposer) emptyList() else state.pendingImageUris,
                                pendingFiles = if (clearComposer) emptyList() else state.pendingFiles
                            )
                        }
                    } else {
                        val newId = UUID.randomUUID().toString()
                        val newSession = ChatSession(
                            id = newId,
                            title = buildSessionTitle(text, false, false, prefs.language),
                            messages = listOf(userMsg, replyMsg),
                            updatedAtMillis = nowCmd,
                            isGhost = false,
                            activeConnectorIds = _uiState.value.draftConnectorIds
                        )
                        _uiState.update { state ->
                            state.copy(
                                sessions = listOf(newSession) + state.sessions,
                                activeSessionId = newId,
                                draftConnectorIds = emptySet(),
                                inputText = if (clearComposer) "" else state.inputText,
                                pendingImageUri = if (clearComposer) null else state.pendingImageUri,
                                pendingImageUris = if (clearComposer) emptyList() else state.pendingImageUris,
                                pendingFiles = if (clearComposer) emptyList() else state.pendingFiles
                            )
                        }
                    }
                }
                onReplyReady?.invoke(replyMsg)
                return
            }
        }
        val latestState = _uiState.value
        val connectorDisplayNames = latestState.activeConnectors.map { connector ->
            when (connector) {
                WorkspaceConnector.FIREBASE -> "Firebase"
                WorkspaceConnector.SHEETS -> "Google Sheets"
                WorkspaceConnector.MAPS -> "Google Maps"
                WorkspaceConnector.DRIVE -> "Google Drive"
                WorkspaceConnector.COLAB_MCP -> "Google Colab MCP"
                WorkspaceConnector.GITHUB -> {
                    val c = currentState.connectorsState
                    val repo = c.selectedGitHubRepo
                    if (c.isGitHubConnected && repo != null) {
                        val branch = c.selectedGitHubBranch.ifBlank {
                            "dune/${GitHubBranchPolicy.slugifyForBranch(repo.name)}"
                        }
                        "GitHub (connected as @${c.gitHubUsername}, remembered repo: ${repo.fullName}, safe target branch: $branch, default branch '${repo.defaultBranch}' is protected)"
                    } else {
                        "GitHub"
                    }
                }
                WorkspaceConnector.GMAIL -> "Gmail"
                WorkspaceConnector.DOCS -> "Google Docs"
                WorkspaceConnector.WEBSITE_MCP -> "Website MCP"
            }
        } + currentState.connectorsState.customConnectors
            .filter { it.isConnected }
            .map { c ->
                val toolNames = c.tools.take(6).joinToString(", ") { it.name }
                "Custom ${c.runtime.label} Connector '${c.name}' (${c.protocol.label})" +
                    if (toolNames.isNotBlank()) " [tools: $toolNames]" else ""
            }
        val now = System.currentTimeMillis()
        val userDetectedLangs = detectLanguagesInText(text)

        val userMessage = retryOf ?: ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.USER,
            text = text,
            imageUri = imageUris.firstOrNull(),
            imageUris = imageUris,
            attachedFiles = attachedFiles,
            timestampMillis = now,
            detectedLanguages = userDetectedLangs,
            replyMode = activeMode
        )

        val targetSessionId: String?

        if (retryOf != null) {
            // The user message is already in the thread.
            targetSessionId = if (isGhost) null else currentState.activeSessionId
            _uiState.update { it.copy(isGenerating = true) }
        } else if (isGhost) {
            targetSessionId = null
            _uiState.update { state ->
                state.copy(
                    isGhostMode = true,
                    ghostMessages = state.ghostMessages + userMessage,
                    inputText = "",
                    pendingImageUri = null,
                    pendingImageUris = emptyList(),
                    pendingFiles = emptyList(),
                    isGenerating = true
                )
            }
        } else {
            val existingId = currentState.activeSessionId
            if (existingId != null && currentState.sessions.any { it.id == existingId }) {
                targetSessionId = existingId
                _uiState.update { state ->
                    val updated = state.sessions.map { session ->
                        if (session.id == existingId) {
                            session.copy(
                                messages = session.messages + userMessage,
                                updatedAtMillis = now
                            )
                        } else {
                            session
                        }
                    }.sortedByDescending { it.updatedAtMillis }
                    state.copy(
                        sessions = updated,
                        inputText = "",
                        pendingImageUri = null,
                        pendingImageUris = emptyList(),
                        pendingFiles = emptyList(),
                        isGenerating = true
                    )
                }
            } else {
                val newId = UUID.randomUUID().toString()
                targetSessionId = newId
                val title = buildSessionTitle(
                    text = text,
                    hasImage = imageUris.isNotEmpty(),
                    hasFile = attachedFiles.isNotEmpty(),
                    language = prefs.language
                )
                val newSession = ChatSession(
                    id = newId,
                    title = title,
                    messages = listOf(userMessage),
                    updatedAtMillis = now,
                    isGhost = false,
                    activeConnectorIds = currentState.draftConnectorIds
                )
                _uiState.update { state ->
                    state.copy(
                        sessions = listOf(newSession) + state.sessions,
                        activeSessionId = newId,
                        inputText = "",
                        pendingImageUri = null,
                        pendingImageUris = emptyList(),
                        pendingFiles = emptyList(),
                        draftConnectorIds = emptySet(),
                        isGenerating = true
                    )
                }
            }
        }

        if (!clearComposer) {
            _uiState.update {
                it.copy(
                    inputText = currentState.inputText,
                    pendingImageUri = currentState.pendingImageUri,
                    pendingImageUris = currentState.pendingImageUris,
                    pendingFiles = currentState.pendingFiles
                )
            }
        }

        val historySnapshot = _uiState.value.activeMessages
        val assistantMsgId = UUID.randomUUID().toString()
        turnOptions[assistantMsgId] =
            TurnOptions(thinkingActive, agentActive, createImageActive, activeMode, isVoiceTurn)
        var insertedLiveBubble = false

        var inlineGmailWidget: GmailInboxWidgetData? = null

        fun upsertLiveStreamText(accumulated: String) {
            if (accumulated.isEmpty()) return
            if (isVoiceTurn) {
                onVoiceStreamDelta?.invoke(accumulated)
            }
            val ts = System.currentTimeMillis()
            val liveIsArabic = containsArabic(accumulated) || containsArabic(text)
            _uiState.update { state ->
                if (!insertedLiveBubble) {
                    insertedLiveBubble = true
                    val shell = ChatMessage(
                        id = assistantMsgId,
                        role = ChatRole.ASSISTANT,
                        text = accumulated,
                        headerTitle = if (isVoiceTurn) {
                            if (liveIsArabic) "محادثة صوتية · Symphony" else "Voice · Symphony"
                        } else null,
                        timestampMillis = ts,
                        isPreviewPlaceholder = false,
                        isArabicReply = liveIsArabic,
                        detectedLanguages = detectLanguagesInText(accumulated),
                        wasThinkingMode = thinkingActive,
                        replyMode = activeMode,
                        gmailInboxWidget = inlineGmailWidget
                    )
                    if (isGhost) {
                        state.copy(
                            ghostMessages = state.ghostMessages + shell,
                            streamingMessageId = assistantMsgId,
                            isGenerating = true
                        )
                    } else {
                        state.copy(
                            sessions = state.sessions.map { s ->
                                if (s.id == targetSessionId) s.copy(messages = s.messages + shell, updatedAtMillis = ts) else s
                            },
                            streamingMessageId = assistantMsgId,
                            isGenerating = true
                        )
                    }
                } else {
                    val patch: (ChatMessage) -> ChatMessage = { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(
                                text = accumulated,
                                isArabicReply = liveIsArabic,
                                gmailInboxWidget = inlineGmailWidget ?: msg.gmailInboxWidget
                            )
                        } else msg
                    }
                    if (isGhost) {
                        state.copy(ghostMessages = state.ghostMessages.map(patch))
                    } else {
                        state.copy(
                            sessions = state.sessions.map { s ->
                                if (s.id == targetSessionId) s.copy(messages = s.messages.map(patch)) else s
                            }
                        )
                    }
                }
            }
        }

        // When the Website MCP connector is on, the chat model may manage the connected websites
        // through their MCP tools (destructive tools are never exposed to it).
        val websiteMcpAgent = if (WorkspaceConnector.WEBSITE_MCP in latestState.activeConnectors) {
            currentState.aiTaskState.connectedWebsites
                .takeIf { it.isNotEmpty() }
                ?.let { sites ->
                    WebsiteMcpAgentContext(
                        sites = sites,
                        client = websiteMcpClient,
                        tokenProvider = { siteId -> WebsiteMcpTokenRegistry.getToken(siteId) },
                        onToolRun = { site, tool, success, summary ->
                            appendAiTaskRun(
                                category = AiTaskCategory.WEBSITE_MCP,
                                title = "${site.name}: ${tool.name}",
                                summary = summary,
                                status = if (success) AiTaskRunStatus.DONE else AiTaskRunStatus.ERROR,
                                targetUrl = site.siteUrl.takeIf { it.isNotBlank() }
                            )
                        }
                    )
                }
                ?.takeIf { it.hasTools }
        } else {
            null
        }

        // When Google Colab MCP is enabled on this chat or requested in the prompt, expose live
        // Colab MCP tools to Gemini so it can connect, list runtimes, and execute real Python code.
        val colabMcpAgent = if (
            WorkspaceConnector.COLAB_MCP in latestState.activeConnectors ||
            ColabMcpIntentHelper.requestsColabAction(text)
        ) {
            ColabMcpAgentContext(
                client = colabMcpClient,
                preferredAccelerator = latestState.colabAccelerator,
                tokenProvider = { forceRefresh ->
                    if (!forceRefresh) {
                        GoogleWorkspaceAuthManager.getValidCachedColabToken()
                    } else {
                        when (
                            val outcome = GoogleWorkspaceAuthManager.requestForScope(
                                context = getApplication(),
                                scope = WorkspaceAuthScope.COLAB_ONLY,
                                forceRefresh = true
                            )
                        ) {
                            is WorkspaceAuthOutcome.Authorized -> outcome.accessToken
                            else -> null
                        }
                    }
                },
                onAuthExpired = {
                    GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.COLAB_ONLY)
                },
                onToolRun = { run ->
                    val statusTag = if (run.success) "OK" else "Error"
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = "Colab MCP · ${run.runtimeLabel} (${run.durationMs}ms · $statusTag)"
                        )
                    }
                }
            )
        } else {
            null
        }

        val wantsGmailInbox = isEmailInboxQuery(text) && (
            WorkspaceConnector.GMAIL in latestState.activeConnectors ||
                currentState.aiTaskState.isGoogleTaskAuthorized
            )

        val myGenerationId = ++activeReplyGenerationId
        replyJob?.cancel()
        val isArStart = containsArabic(text) || prefs.language == AppLanguage.ARABIC
        GenerationKeepAliveService.onStopRequested = { stopGenerating() }
        GenerationKeepAliveService.start(
            context = getApplication(),
            isArabic = isArStart
        )
        replyJob = viewModelScope.launch {
            try {
                var promptForModel = text
                if (wantsGmailInbox) {
                    val gmailToken = GoogleWorkspaceAuthManager.getValidCachedTaskToken()
                    if (gmailToken != null) {
                        val isArQuery = containsArabic(text) || prefs.language == AppLanguage.ARABIC
                        val emailsDeferred = async {
                            try {
                                workspaceTaskService.listRecentEmails(accessToken = gmailToken, maxResults = 6)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                null
                            }
                        }
                        val unreadDeferred = async {
                            try {
                                workspaceTaskService.getInboxUnreadCount(accessToken = gmailToken)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                0
                            }
                        }
                        val emails = emailsDeferred.await()
                        val unread = unreadDeferred.await()
                        if (emails != null) {
                            inlineGmailWidget = GmailInboxWidgetData(
                                unreadCount = unread,
                                emails = emails,
                                isArabic = isArQuery
                            )
                            updateAiTaskState { it.copy(recentEmails = emails, isGoogleTaskAuthorized = true) }
                            val digest = if (emails.isEmpty()) {
                                "Inbox is currently empty."
                            } else {
                                emails.take(6).joinToString("\n") { e ->
                                    "- From: ${e.from} | Subject: ${e.subject} | Snippet: ${e.snippet.take(140)}"
                                }
                            }
                            promptForModel = buildString {
                                append(text)
                                append("\n\n[Live Gmail Inbox Context — Unread: ")
                                append(unread)
                                append(". An inline Inbox widget card is already rendered above your reply, so keep your text answer concise and directly helpful.]\n")
                                append(digest)
                            }
                        }
                    } else if (WorkspaceConnector.GMAIL in latestState.activeConnectors) {
                        ensureGoogleTasksAuthorized(silentOnly = false)
                    }
                }

                val turnBrowserTool = browserController.createTool(
                    onActivity = { activity ->
                        _uiState.update { it.copy(browserActivity = activity) }
                    }
                )
                var emittedLiveProgress = false
                val availabilityProvider = ConnectorAvailabilityProvider(
                    statuses = buildConnectorStatuses(latestState),
                    onOfferConnect = { offer ->
                        _uiState.update { it.copy(pendingConnectOffer = offer) }
                    }
                )
                val readPermissionRequester: suspend (ConnectorId, String) -> ConnectorPermissionDecision = { connector, encodedDesc ->
                    val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
                    val sepIdx = encodedDesc.indexOf('|')
                    val capability = if (sepIdx > 0) {
                        ConnectorCapability.forId(encodedDesc.substring(0, sepIdx))
                            ?: ConnectorCapability.defaultForScope(connector, ConnectorPermissionScope.READ)
                    } else {
                        ConnectorCapability.defaultForScope(connector, ConnectorPermissionScope.READ)
                    }
                    val detail = if (sepIdx > 0) encodedDesc.substring(sepIdx + 1).trim() else encodedDesc.trim()
                    requestConnectorPermission(
                        connector = connector,
                        scope = capability.scope,
                        capability = capability,
                        title = if (isAr) {
                            "السماح بـ ${capability.label(true)} (${connector.displayName})؟"
                        } else {
                            "Allow ${capability.label(false).lowercase()} on ${connector.displayName}?"
                        },
                        description = if (detail.isNotBlank()) detail else capability.accessSummary(isAr)
                    )
                }
                val gitHubProvider = GitHubConnectorTools.createProvider(
                    confirmationGate = connectorConfirmationGate,
                    gitHubService = gitHubService,
                    defaultRepoProvider = { _uiState.value.connectorsState.selectedGitHubRepo },
                    onTokenExpired = {
                        ExternalConnectorCredentials.markGitHubExpired()
                        _uiState.update { st ->
                            st.copy(connectorsState = st.connectorsState.copy(isGitHubConnected = false))
                        }
                    },
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val gmailProvider = GoogleWorkspaceConnectorTools.createGmailProvider(
                    confirmationGate = connectorConfirmationGate,
                    taskService = workspaceTaskService,
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val docsProvider = GoogleWorkspaceConnectorTools.createDocsProvider(
                    confirmationGate = connectorConfirmationGate,
                    taskService = workspaceTaskService,
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val sheetsProvider = GoogleWorkspaceConnectorTools.createSheetsProvider(
                    confirmationGate = connectorConfirmationGate,
                    taskService = workspaceTaskService,
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val driveProvider = GoogleDriveConnectorTools.createProvider(
                    confirmationGate = connectorConfirmationGate,
                    driveService = googleDriveService,
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val mapsProvider = MapsConnectorTools.createProvider(
                    confirmationGate = connectorConfirmationGate,
                    mapsService = mapsService,
                    locationProvider = { MapsLocationHelper.getLastKnownLocation(getApplication()) },
                    locationRequester = { requestDeviceLocationViaSheet() }
                )
                val firebaseProvider = FirebaseFirestoreTools.createProvider(
                    confirmationGate = connectorConfirmationGate,
                    defaultProjectIdProvider = { _uiState.value.connectorsState.firebaseProjectId },
                    onTokenExpired = {
                        ExternalConnectorCredentials.markFirebaseExpired()
                        _uiState.update { st ->
                            st.copy(connectorsState = st.connectorsState.copy(isFirebaseConnected = false))
                        }
                    },
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val customConnectorProvider = CustomConnectorTools.createProvider(
                    confirmationGate = connectorConfirmationGate,
                    connectorsProvider = { _uiState.value.connectorsState.customConnectors },
                    client = customConnectorClient,
                    onToolsDiscovered = { id, label, tools ->
                        _uiState.update { st ->
                            st.copy(
                                connectorsState = st.connectorsState.copy(
                                    customConnectors = st.connectorsState.customConnectors.map { c ->
                                        if (c.id == id) c.copy(isConnected = true, serverLabel = label, tools = tools) else c
                                    }
                                )
                            )
                        }
                        persistConnectorMetadata()
                    },
                    permissionManager = connectorPermissionManager,
                    readPermissionRequester = readPermissionRequester
                )
                val connectorRegistry = ConnectorRegistry(
                    listOf(
                        gitHubProvider,
                        gmailProvider,
                        docsProvider,
                        sheetsProvider,
                        driveProvider,
                        mapsProvider,
                        firebaseProvider,
                        customConnectorProvider
                    )
                )
                val accountManager = ConnectorAccountManager { buildConnectorStatuses(_uiState.value) }
                val conversationToolManager = ConversationToolManager(accountManager)
                val activeConversationProviders = conversationToolManager.filterProvidersForConversation(
                    registry = connectorRegistry,
                    activeConnectorIds = latestState.activeConnectorIds
                )
                val isGhostTurn = latestState.isGhostMode
                val activeMemoryUid = historyOwner.value
                if (!isGhostTurn && _aiMemoryState.value.enabled) {
                    val extracted = AiMemoryStore.extractImportantMemories(promptForModel)
                    if (extracted.isNotEmpty()) {
                        var nextMem = _aiMemoryState.value
                        extracted.forEach { (fact, cat, importance) ->
                            val (updated, _) = aiMemoryStore.upsertMemory(
                                uid = activeMemoryUid,
                                rawText = fact,
                                category = cat,
                                importance = importance,
                                sourceSessionId = latestState.activeSessionId
                            )
                            nextMem = updated
                        }
                        _aiMemoryState.value = nextMem
                    }
                }
                val memoryProvider = if (isGhostTurn) null else MemoryAndHistoryToolProvider(
                    memoryStateProvider = { _aiMemoryState.value },
                    saveMemoryFn = { fact, cat, importance ->
                        val (updated, saved) = aiMemoryStore.upsertMemory(
                            uid = historyOwner.value,
                            rawText = fact,
                            category = cat,
                            importance = importance,
                            sourceSessionId = _uiState.value.activeSessionId
                        )
                        _aiMemoryState.value = updated
                        saved
                    },
                    sessionsProvider = { _uiState.value.sessions },
                    activeSessionIdProvider = { _uiState.value.activeSessionId }
                )
                val reply = replyRepository.generateReply(
                    userText = promptForModel,
                    hasImage = imageUris.isNotEmpty(),
                    imageCount = imageUris.size,
                    imageUris = imageUris,
                    attachedFileNames = attachedFiles.map { it.displayName },
                    attachedFiles = attachedFiles,
                    isThinkingEnabled = thinkingActive,
                    replyMode = activeMode,
                    activeConnectors = connectorDisplayNames,
                    isAgentModeEnabled = agentActive,
                    isCreateImageMode = createImageActive,
                    isVoiceTurn = isVoiceTurn,
                    voiceLanguageTag = prefs.voiceLanguage.speechTag,
                    parental = prefs.parental,
                    connectedStoreName = prefs.connectedStoreName,
                    connectedStorePlatform = prefs.connectedStorePlatform,
                    connectedStoreUrl = prefs.connectedStoreUrl,
                    websiteMcp = websiteMcpAgent,
                    colabMcp = colabMcpAgent,
                    browserTool = turnBrowserTool,
                    connectorAvailability = availabilityProvider,
                    connectorProviders = if (memoryProvider != null) {
                        activeConversationProviders + memoryProvider
                    } else {
                        activeConversationProviders
                    },
                    history = historySnapshot,
                    onStreamDelta = { accumulated -> upsertLiveStreamText(accumulated) },
                    onBrowserStatus = { activity ->
                        _uiState.update { it.copy(browserActivity = activity) }
                    },
                    onLiveProgress = { progress ->
                        if (progress != null) emittedLiveProgress = true
                        _uiState.update { it.copy(liveProgress = progress) }
                    }
                )
                val replyLangs = reply.detectedLanguages.ifEmpty {
                    detectLanguagesInText(reply.text)
                }
                val replyTimestamp = System.currentTimeMillis()
                val devEditSteps = reply.devProject?.editSteps.orEmpty()
                val liveSteps = if (reply.completedEditSteps.isNotEmpty()) reply.completedEditSteps else devEditSteps
                val initialAssistantMessage = ChatMessage(
                    id = assistantMsgId,
                    role = ChatRole.ASSISTANT,
                    text = if (insertedLiveBubble) reply.text else "",
                    headerTitle = reply.title,
                    timestampMillis = replyTimestamp,
                    isPreviewPlaceholder = reply.isPreviewPlaceholder,
                    isArabicReply = reply.isArabic,
                    detectedLanguages = replyLangs,
                    wasThinkingMode = thinkingActive || reply.thinkingNotes != null,
                    thinkingNotes = reply.thinkingNotes,
                    replyMode = reply.replyMode,
                    liveEditingStep = liveSteps.firstOrNull(),
                    gmailInboxWidget = inlineGmailWidget
                )

                val fullText = reply.text
                val hasTextToStream = !insertedLiveBubble &&
                    (fullText.isNotBlank() || liveSteps.isNotEmpty()) &&
                    reply.storyPaper == null &&
                    reply.generatedImage == null &&
                    reply.marketChart == null &&
                    reply.knowledgePanel == null &&
                    reply.shoppingResults == null &&
                    reply.sellerListing == null

                if (hasTextToStream) {
                    // Insert empty streaming shell first (thinking notes & live edit strip appear immediately)
                    _uiState.update { state ->
                        if (isGhost) {
                            state.copy(
                                ghostMessages = state.ghostMessages + initialAssistantMessage,
                                streamingMessageId = assistantMsgId,
                                isGenerating = true
                            )
                        } else {
                            val updated = state.sessions.map { session ->
                                if (session.id == targetSessionId) {
                                    session.copy(
                                        messages = session.messages + initialAssistantMessage,
                                        updatedAtMillis = replyTimestamp
                                    )
                                } else {
                                    session
                                }
                            }
                            state.copy(
                                sessions = updated,
                                streamingMessageId = assistantMsgId,
                                isGenerating = true
                            )
                        }
                    }

                    // Helper to mutate the streaming assistant message cleanly
                    fun updateStreamingMessage(transform: (ChatMessage) -> ChatMessage) {
                        _uiState.update { state ->
                            if (isGhost) {
                                state.copy(
                                    ghostMessages = state.ghostMessages.map { msg ->
                                        if (msg.id == assistantMsgId) transform(msg) else msg
                                    }
                                )
                            } else {
                                state.copy(
                                    sessions = state.sessions.map { session ->
                                        if (session.id == targetSessionId) {
                                            session.copy(
                                                messages = session.messages.map { msg ->
                                                    if (msg.id == assistantMsgId) transform(msg) else msg
                                                }
                                            )
                                        } else {
                                            session
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // 1) Replay per-file steps ONLY when live streaming progress did not already run
                    if (liveSteps.isNotEmpty() && !emittedLiveProgress) {
                        val completed = mutableListOf<String>()
                        liveSteps.forEach { stepLabel ->
                            updateStreamingMessage { msg ->
                                msg.copy(
                                    liveEditingStep = stepLabel,
                                    completedEditSteps = completed.toList()
                                )
                            }
                            val isFileOp = stepLabel.startsWith("Editing ") || stepLabel.startsWith("Creating ")
                            delay(if (isFileOp) 460L else 320L)
                            completed += stepLabel
                        }
                        updateStreamingMessage { msg ->
                            msg.copy(
                                liveEditingStep = null,
                                completedEditSteps = completed.toList()
                            )
                        }
                    } else if (liveSteps.isNotEmpty()) {
                        updateStreamingMessage { msg ->
                            msg.copy(
                                liveEditingStep = null,
                                completedEditSteps = liveSteps
                            )
                        }
                    }

                    // 2) Stream the normal Markdown response text token-by-token
                    val tokenEnds = Regex("\\S+\\s*").findAll(fullText).map { it.range.last + 1 }.toList()
                    val totalTokens = tokenEnds.size
                    if (totalTokens > 1) {
                        val targetTicks = totalTokens.coerceIn(18, 68)
                        val step = ((totalTokens + targetTicks - 1) / targetTicks).coerceAtLeast(1)
                        var idx = step - 1
                        while (idx < totalTokens - 1) {
                            val partial = fullText.substring(0, tokenEnds[idx])
                            updateStreamingMessage { msg -> msg.copy(text = partial) }
                            delay(20L)
                            idx += step
                        }
                    }
                }

                val assistantMessage = initialAssistantMessage.copy(
                    text = fullText,
                    timestampMillis = System.currentTimeMillis(),
                    storyPaper = reply.storyPaper,
                    marketChart = reply.marketChart,
                    devProject = reply.devProject,
                    liveEditingStep = null,
                    completedEditSteps = liveSteps,
                    generatedImage = reply.generatedImage,
                    generatedFiles = reply.generatedFiles,
                    shoppingResults = reply.shoppingResults,
                    sellerListing = reply.sellerListing,
                    knowledgePanel = reply.knowledgePanel,
                    gmailInboxWidget = inlineGmailWidget,
                    webSources = reply.webSources
                )
                val replaceExisting = hasTextToStream || insertedLiveBubble
                _uiState.update { state ->
                    if (isGhost) {
                        val nextGhost = if (replaceExisting) {
                            state.ghostMessages.map { if (it.id == assistantMsgId) assistantMessage else it }
                        } else {
                            state.ghostMessages + assistantMessage
                        }
                        state.copy(
                            ghostMessages = nextGhost,
                            isGenerating = false,
                            streamingMessageId = null,
                            browserActivity = null,
                            liveProgress = null
                        )
                    } else {
                        val updated = state.sessions.map { session ->
                            if (session.id == targetSessionId) {
                                val nextMsgs = if (replaceExisting) {
                                    session.messages.map { if (it.id == assistantMsgId) assistantMessage else it }
                                } else {
                                    session.messages + assistantMessage
                                }
                                session.copy(
                                    messages = nextMsgs,
                                    updatedAtMillis = assistantMessage.timestampMillis
                                )
                            } else {
                                session
                            }
                        }
                        state.copy(
                            sessions = updated,
                            isGenerating = false,
                            streamingMessageId = null,
                            browserActivity = null,
                            liveProgress = null
                        )
                    }
                }
                runCatching {
                    preferencesRepository.incrementUsage(
                        messages = 1,
                        research = if (reply.replyMode == ReplyMode.MARKET || reply.replyMode == ReplyMode.KNOWLEDGE) 1 else 0,
                        devBuilds = if (reply.replyMode == ReplyMode.DEV_AGENT) 1 else 0,
                        voiceMinutes = if (isVoiceTurn) 1 else 0,
                        images = if (reply.replyMode == ReplyMode.IMAGE_GEN || reply.generatedImage != null) 1 else 0
                    )
                }
                AppAnalytics.featureUsed(reply.replyMode)
                val builtProject = assistantMessage.devProject
                if (builtProject != null &&
                    WorkspaceConnector.DRIVE.id in _uiState.value.activeConnectorIds
                ) {
                    GoogleWorkspaceAuthManager.getValidCachedDriveToken()?.let { cachedToken ->
                        viewModelScope.launch {
                            syncProjectWithToken(
                                messageId = assistantMessage.id,
                                project = builtProject,
                                accessToken = cachedToken,
                                showSuccessBanner = false,
                                isAr = assistantMessage.isArabicReply
                            )
                        }
                    }
                }
                AppNotificationManager.notifyAnswerReady(
                    context = getApplication(),
                    sessionId = targetSessionId,
                    previewText = assistantMessage.text,
                    isArabic = assistantMessage.isArabicReply,
                    isGhost = isGhost
                )
                onReplyReady?.invoke(assistantMessage)
            } catch (e: PartialStreamException) {
                AppLog.w("ChatViewModel", "Long stream interrupted after partial output (${e.partialText.length} chars)", e)
                val isAr = containsArabic(text) || prefs.language == AppLanguage.ARABIC
                val note = if (isAr) {
                    "توقف الاتصال أثناء البناء. تم حفظ ما وصل حتى الآن — اضغط إعادة المحاولة."
                } else {
                    "Connection interrupted during generation. Partial output was kept — tap Retry to run again."
                }
                val preservedText = e.partialText + "\n\n> [!WARNING]\n> $note"
                val isCurrentTurn = myGenerationId == activeReplyGenerationId
                if (isCurrentTurn) {
                    publishErrorAssistantMessage(
                        assistantMsgId = assistantMsgId,
                        insertedLiveBubble = insertedLiveBubble,
                        isGhost = isGhost,
                        targetSessionId = targetSessionId,
                        isArabic = isAr,
                        isVoiceTurn = isVoiceTurn,
                        errorDetail = note,
                        customBodyOverride = preservedText
                    )
                    if (isVoiceTurn) onVoiceTurnFailed?.invoke(note)
                }
            } catch (e: TimeoutCancellationException) {
                AppLog.e("ChatViewModel", "Gemini generation timed out after fallback", e)
                AppAnalytics.errorOccurred(AppError.TIMEOUT)
                val isAr = containsArabic(text) || prefs.language == AppLanguage.ARABIC
                val errText = GeminiAiErrorMapper.formatUserMessage(e, isAr)
                if (myGenerationId == activeReplyGenerationId) {
                    publishErrorAssistantMessage(
                        assistantMsgId = assistantMsgId,
                        insertedLiveBubble = insertedLiveBubble,
                        isGhost = isGhost,
                        targetSessionId = targetSessionId,
                        isArabic = isAr,
                        isVoiceTurn = isVoiceTurn,
                        errorDetail = errText
                    )
                    if (isVoiceTurn) onVoiceTurnFailed?.invoke(errText)
                }
            } catch (e: CancellationException) {
                // Only clear shared generation flags if no newer turn has replaced this job.
                if (myGenerationId == activeReplyGenerationId) {
                    _uiState.update { state ->
                        val clearLive: (ChatMessage) -> ChatMessage = { msg ->
                            if (msg.liveEditingStep != null) msg.copy(liveEditingStep = null) else msg
                        }
                        state.copy(
                            ghostMessages = state.ghostMessages.map(clearLive),
                            sessions = state.sessions.map { s ->
                                if (s.id == state.activeSessionId) s.copy(messages = s.messages.map(clearLive)) else s
                            },
                            isGenerating = false,
                            streamingMessageId = null,
                            browserActivity = null,
                            liveProgress = null
                        )
                    }
                }
                throw e
            } catch (e: Exception) {
                AppLog.e("ChatViewModel", "Gemini generation failed", e)
                AppAnalytics.errorOccurred(AppError.from(e))
                if (e !is GeminiRateLimitException && e !is InputTooLargeException) {
                    CrashlyticsReporter.recordNonFatal("gemini_chat_reply", e, detail = "mode=${activeMode.name}")
                }
                val isAr = containsArabic(text) || prefs.language == AppLanguage.ARABIC
                val detail = GeminiAiErrorMapper.formatUserMessage(e, isAr)
                if (myGenerationId == activeReplyGenerationId) {
                    publishErrorAssistantMessage(
                        assistantMsgId = assistantMsgId,
                        insertedLiveBubble = insertedLiveBubble,
                        isGhost = isGhost,
                        targetSessionId = targetSessionId,
                        isArabic = isAr,
                        isVoiceTurn = isVoiceTurn,
                        errorDetail = detail
                    )
                    if (isVoiceTurn) onVoiceTurnFailed?.invoke(detail)
                }
            } finally {
                if (myGenerationId == activeReplyGenerationId && replyJob?.isActive != true) {
                    GenerationKeepAliveService.onStopRequested = null
                    GenerationKeepAliveService.stop(getApplication())
                }
            }
        }
    }

    private fun publishErrorAssistantMessage(
        assistantMsgId: String,
        insertedLiveBubble: Boolean,
        isGhost: Boolean,
        targetSessionId: String?,
        isArabic: Boolean,
        isVoiceTurn: Boolean,
        errorDetail: String,
        customBodyOverride: String? = null
    ) {
        val ts = System.currentTimeMillis()
        val formatted = customBodyOverride ?: if (isArabic) {
            "> [!WARNING]\n> **تعذّر إكمال الطلب**\n>\n> $errorDetail"
        } else {
            "> [!WARNING]\n> **Request failed**\n>\n> $errorDetail"
        }
        val errMsg = ChatMessage(
            id = assistantMsgId,
            role = ChatRole.ASSISTANT,
            text = formatted,
            headerTitle = if (isArabic) "خطأ في الاتصال" else "AI error",
            timestampMillis = ts,
            isPreviewPlaceholder = false,
            isArabicReply = isArabic,
            replyMode = ReplyMode.CHAT,
            isFailed = true
        )
        _uiState.update { state ->
            val nextVoice = if (isVoiceTurn && state.isVoiceModeOpen) {
                VoiceSessionState.Error(errorDetail)
            } else {
                state.voiceState
            }
            if (isGhost) {
                val msgs = if (insertedLiveBubble) {
                    state.ghostMessages.map { if (it.id == assistantMsgId) errMsg else it }
                } else {
                    state.ghostMessages + errMsg
                }
                state.copy(
                    ghostMessages = msgs,
                    isGenerating = false,
                    streamingMessageId = null,
                    browserActivity = null,
                    liveProgress = null,
                    voiceState = nextVoice,
                    statusBannerMessage = errorDetail
                )
            } else {
                state.copy(
                    sessions = state.sessions.map { s ->
                        if (s.id == targetSessionId) {
                            val msgs = if (insertedLiveBubble) {
                                s.messages.map { if (it.id == assistantMsgId) errMsg else it }
                            } else {
                                s.messages + errMsg
                            }
                            s.copy(messages = msgs, updatedAtMillis = ts)
                        } else s
                    },
                    isGenerating = false,
                    streamingMessageId = null,
                    browserActivity = null,
                    liveProgress = null,
                    voiceState = nextVoice,
                    statusBannerMessage = errorDetail
                )
            }
        }
    }

    private fun buildSessionTitle(
        text: String,
        hasImage: Boolean,
        hasFile: Boolean = false,
        language: AppLanguage
    ): String {
        val base = text.ifBlank {
            when {
                hasImage && language == AppLanguage.ARABIC -> "محادثة صورة"
                hasImage -> "Photo chat"
                hasFile && language == AppLanguage.ARABIC -> "محادثة ملف"
                hasFile -> "File chat"
                language == AppLanguage.ARABIC -> "محادثة جديدة"
                else -> "New chat"
            }
        }
        val singleLine = base.replace('\n', ' ').trim()
        return if (singleLine.length > 42) singleLine.take(42).trimEnd() + "…" else singleLine
    }

    private fun markdownToPlainParagraphs(markdown: String): List<String> {
        val withoutFences = markdown.replace(Regex("```[a-zA-Z0-9_-]*\\n?"), "")
            .replace("```", "")
        return withoutFences
            .split(Regex("\\n\\s*\\n"))
            .map { block ->
                block.lines()
                    .map { it.trim() }
                    .filter { line ->
                        line.isNotBlank() &&
                            !line.matches(Regex("^[-*_]{3,}$")) &&
                            !line.matches(Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?$")) &&
                            !line.matches(Regex("^>\\s*\\[![A-Z]+]$"))
                    }
                    .joinToString(" ") { line ->
                        line
                            .replace(Regex("^#{1,6}\\s+"), "")
                            .replace(Regex("^>\\s*"), "")
                            .replace(Regex("^[-*+]\\s+\\[[xX ]]\\s+"), "• ")
                            .replace(Regex("^[-*+]\\s+"), "• ")
                            .replace(Regex("^\\|(.*)\\|$"), "$1")
                            .replace(Regex("\\s*\\|\\s*"), " · ")
                            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                            .replace("***", "")
                            .replace("**", "")
                            .replace("~~", "")
                            .replace("`", "")
                            .replace(Regex("(?<=^|\\s)\\*([^*]+)\\*(?=$|\\s|[.,،!?:;])"), "$1")
                            .trim()
                    }
                    .trim()
            }
            .filter { it.isNotBlank() }
    }

    private fun containsArabic(text: String): Boolean =
        text.any { ch ->
            ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\u08A0'..'\u08FF'
        }

    fun setInlineDictating(active: Boolean) {
        if (active && !_uiState.value.isDictatingInline) {
            dictationBase = _uiState.value.inputText.trim()
        }
        _uiState.update { it.copy(isDictatingInline = active) }
    }

    fun applyDictationText(text: String, isFinal: Boolean) {
        _uiState.update { state ->
            state.copy(
                inputText = listOf(dictationBase, text).filter { it.isNotBlank() }.joinToString(" "),
                isDictatingInline = if (isFinal) false else state.isDictatingInline
            )
        }
    }

    fun openVoiceMode() {
        _uiState.update {
            it.copy(
                isVoiceModeOpen = true,
                isDictatingInline = false,
                voiceState = VoiceSessionState.Idle
            )
        }
    }

    fun closeVoiceMode() {
        _uiState.update {
            it.copy(
                isVoiceModeOpen = false,
                voiceState = VoiceSessionState.Idle
            )
        }
    }

    fun updateVoiceState(newState: VoiceSessionState) {
        _uiState.update { it.copy(voiceState = newState) }
    }

    fun setSpeakingMessageId(id: String?) {
        _uiState.update { it.copy(speakingMessageId = id) }
    }

    fun setAutoReadVoiceReplies(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoReadVoiceReplies(enabled)
        }
    }

    fun setAutoSendDictation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoSendDictation(enabled)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(verseSeed = it.verseSeed + 1) }
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setAvailableSystemVoices(voices: List<SystemVoiceOption>) {
        _uiState.update { it.copy(availableSystemVoices = voices) }
    }

    fun setEnglishFont(style: EnglishFontStyle) {
        viewModelScope.launch {
            preferencesRepository.setEnglishFont(style)
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setFontScale(scale) }
    }

    fun setArabicFont(style: ArabicFontStyle) {
        viewModelScope.launch {
            preferencesRepository.setArabicFont(style)
        }
    }

    fun setVoicePreset(preset: VoicePreset) {
        viewModelScope.launch {
            preferencesRepository.setVoicePreset(preset)
        }
    }

    fun setVoicePace(pace: com.example.model.VoicePace) {
        viewModelScope.launch {
            preferencesRepository.setVoicePace(pace)
        }
    }

    fun setSystemVoiceName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setSystemVoiceName(name)
        }
    }

    fun setVoiceLanguageAuto(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVoiceLanguageAuto(enabled)
        }
    }

    fun setVoiceLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setVoiceLanguage(language)
        }
    }

    fun setDictationLanguageAuto(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDictationLanguageAuto(enabled)
        }
    }

    fun setDictationLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setDictationLanguage(language)
        }
    }

    fun setDontShareVoiceConversations(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDontShareVoiceConversations(enabled)
        }
    }

    private val billingManager = com.example.data.BillingManager(application) { plan ->
        viewModelScope.launch { preferencesRepository.setSubscriptionPlan(plan) }
    }.also { it.connect() }

    /** Plans change only through Google Play; the UI can never grant a plan directly. */
    fun purchasePlan(context: android.content.Context, plan: SubscriptionPlan) {
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        fun toast(ar: String, en: String) =
            android.widget.Toast.makeText(getApplication(), if (isAr) ar else en, android.widget.Toast.LENGTH_LONG).show()
        if (plan == SubscriptionPlan.FREE) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://play.google.com/store/account/subscriptions"))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        if (!com.example.data.AiBackendConfig.GEMINI_PAID_TIER) {
            toast("الخطط المدفوعة قريباً", "Paid plans are coming soon"); return
        }
        var c = context
        while (c !is android.app.Activity && c is android.content.ContextWrapper) c = c.baseContext
        val activity = c as? android.app.Activity ?: return
        billingManager.launchPurchase(activity, plan) {
            toast("الاشتراك غير متاح حالياً", "Subscription unavailable right now")
        }
    }

    fun refreshPurchases() = billingManager.refresh()

    /** Server-verified admins: no daily caps and no local rate limiting. */
    fun setUnlimitedAccess(enabled: Boolean) {
        com.example.data.GeminiRateLimiterRegistry.unlimitedAccess = enabled
    }

    private fun dailyLimitReached(mode: ReplyMode, isVoice: Boolean, image: Boolean): Boolean {
        if (com.example.data.GeminiRateLimiterRegistry.unlimitedAccess) return false
        val p = _uiState.value.preferences
        val u = p.usage
        val plan = p.plan
        return u.messagesToday >= plan.dailyMessages ||
            (mode in setOf(ReplyMode.MARKET, ReplyMode.KNOWLEDGE) && u.researchToday >= plan.dailyResearch) ||
            (mode == ReplyMode.DEV_AGENT && u.devBuildsToday >= plan.dailyDevBuilds) ||
            ((image || mode == ReplyMode.IMAGE_GEN) && u.imagesToday >= plan.dailyImages) ||
            (isVoice && u.voiceMinutesToday >= plan.dailyVoiceMinutes)
    }

    fun updateParental(config: ParentalControlsConfig) {
        viewModelScope.launch {
            preferencesRepository.updateParental(config)
        }
    }

    fun setAnalyticsConsent(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAnalyticsConsent(enabled)
        }
    }

    fun updateTrainingData(training: TrainingDataPrefs) {
        viewModelScope.launch {
            preferencesRepository.updateTrainingData(training)
        }
    }

    fun updateAds(ads: AdsPreferences) {
        viewModelScope.launch {
            preferencesRepository.updateAds(ads)
        }
    }

    fun updateDisplayNameWithCooldown(newName: String): Boolean {
        val trimmed = newName.trim()
        val account = _uiState.value.preferences.account
        if (trimmed.isEmpty() || !account.canChangeName()) return false
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            preferencesRepository.updateDisplayName(trimmed, now)
        }
        return true
    }

    fun updateEmail(newEmail: String) {
        val trimmed = newEmail.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            preferencesRepository.updateEmail(trimmed)
        }
    }

    /**
     * Mirrors the real Firebase Auth user into the local profile (display only).
     * Firebase Auth remains the only source of truth for "signed in".
     */
    fun syncAccountFromAuth(email: String, displayName: String?, photoUrl: String? = null) {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) return
        val derivedName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: cleanEmail.substringBefore('@')
                .replace(Regex("[._-]+"), " ")
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part -> part.replaceFirstChar { ch -> ch.uppercaseChar() } }
                .take(36)
        viewModelScope.launch {
            preferencesRepository.syncAccount(
                email = cleanEmail,
                displayName = derivedName,
                photoUrl = photoUrl
            )
        }
    }

    fun signOut() {
        replyJob?.cancel()
        pendingWorkspaceAction = null
        pendingWorkspaceUnavailableAction = null
        pendingTaskWorkspaceAction = null
        pendingConsentScope = WorkspaceAuthScope.DRIVE_AND_COLAB
        connectorConfirmationGate.clearAll()
        GoogleWorkspaceAuthManager.clearCachedToken(clearVault = true)
        WebsiteMcpTokenRegistry.clearAll()
        ExternalConnectorCredentials.clearAll()
        CustomConnectorTokenRegistry.clearAll()
        ConnectorTokenVault.clearCurrentScope()
        _aiMemoryState.value = aiMemoryStore.load(null)
        viewModelScope.launch {
            preferencesRepository.clearAccountPhoto()
            colabMcpClient.resetSession()
        }
        _uiState.update {
            it.copy(
                isAccountSheetOpen = false,
                isSettingsSheetOpen = false,
                isArtifactsSheetOpen = false,
                isAiTaskSheetOpen = false,
                isConnectorsHubOpen = false,
                connectorsState = ExternalConnectorsUiState(),
                isVoiceModeOpen = false,
                isGenerating = false,
                streamingMessageId = null,
                isGoogleWorkspaceAuthorized = false,
                aiTaskState = AiTaskUiState(),
                isSyncingDriveMessageId = null,
                isRunningColabMessageId = null,
                pendingConsentId = null,
                pendingConsentIntentSender = null,
                pendingConnectorConfirmation = null,
                pendingPermissionRequest = null,
                pendingConnectOffer = null
            )
        }
        pendingPermissionDeferred?.complete(ConnectorPermissionDecision.DENY)
        pendingPermissionDeferred = null
        pendingOsLocationDeferred?.complete(false)
        pendingOsLocationDeferred = null
    }

    private suspend fun requestConnectorPermission(
        connector: ConnectorId,
        scope: ConnectorPermissionScope,
        title: String,
        description: String,
        preview: String = "",
        capability: ConnectorCapability = ConnectorCapability.defaultForScope(connector, scope)
    ): ConnectorPermissionDecision {
        // Cancel any stale waiter before showing a new request.
        pendingPermissionDeferred?.complete(ConnectorPermissionDecision.DENY)
        val deferred = CompletableDeferred<ConnectorPermissionDecision>()
        pendingPermissionDeferred = deferred
        val ui = PendingPermissionRequestUi(
            id = java.util.UUID.randomUUID().toString(),
            connector = connector,
            scope = scope,
            title = title,
            description = description,
            preview = preview,
            isDestructive = scope == ConnectorPermissionScope.DELETE,
            allowAlwaysOption = scope != ConnectorPermissionScope.DELETE,
            isPendingConfirmation = false,
            capability = capability
        )
        _uiState.update { it.copy(pendingPermissionRequest = ui) }
        return try {
            withTimeoutOrNull(90_000L) { deferred.await() } ?: ConnectorPermissionDecision.DENY
        } finally {
            if (pendingPermissionDeferred === deferred) {
                pendingPermissionDeferred = null
            }
            _uiState.update { st ->
                if (st.pendingPermissionRequest?.id == ui.id) st.copy(pendingPermissionRequest = null) else st
            }
        }
    }

    private suspend fun requestDeviceLocationViaSheet(): DeviceLocationOutcome {
        val app = getApplication<Application>()
        val hasOsPerm = MapsLocationHelper.hasLocationPermission(app)
        val alwaysAllowed = connectorPermissionManager.isAlwaysAllowed(ConnectorCapability.MAPS_LOCATION)
        if (alwaysAllowed && hasOsPerm) {
            return MapsLocationHelper.getCurrentOrLastKnownLocation(app)
        }

        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        val decision = requestConnectorPermission(
            connector = ConnectorId.MAPS,
            scope = ConnectorPermissionScope.LOCATION,
            capability = ConnectorCapability.MAPS_LOCATION,
            title = if (isAr) "السماح باستخدام موقع الجهاز؟" else "Allow Dune to use your location?",
            description = if (isAr) {
                "للعثور على أقرب الأماكن والمسارات الحقيقية حولك على خرائط Google دون الحاجة لكتابة مدينتك."
            } else {
                "Dune uses your device location to find real nearby places and directions on Google Maps without asking you to type your city."
            }
        )
        if (decision == ConnectorPermissionDecision.DENY) {
            return DeviceLocationOutcome.PermissionDenied
        }
        connectorPermissionManager.recordDecision(
            ConnectorCapability.MAPS_LOCATION,
            decision
        )

        val grantedNow = if (MapsLocationHelper.hasLocationPermission(app)) {
            true
        } else {
            pendingOsLocationDeferred?.complete(false)
            val osDeferred = CompletableDeferred<Boolean>()
            pendingOsLocationDeferred = osDeferred
            _uiState.update { it.copy(osLocationPermissionRequestId = it.osLocationPermissionRequestId + 1L) }
            try {
                withTimeoutOrNull(60_000L) { osDeferred.await() } ?: false
            } finally {
                if (pendingOsLocationDeferred === osDeferred) {
                    pendingOsLocationDeferred = null
                }
            }
        }
        if (!grantedNow) {
            return DeviceLocationOutcome.PermissionDenied
        }
        return MapsLocationHelper.getCurrentOrLastKnownLocation(app)
    }

    fun onOsLocationPermissionResult(granted: Boolean) {
        val deferred = pendingOsLocationDeferred
        pendingOsLocationDeferred = null
        deferred?.complete(granted)
    }

    fun resolvePendingPermission(decision: ConnectorPermissionDecision) {
        val pendingReq = _uiState.value.pendingPermissionRequest
        if (pendingReq != null) {
            _uiState.update { it.copy(pendingPermissionRequest = null) }
            val deferred = pendingPermissionDeferred
            pendingPermissionDeferred = null
            deferred?.complete(decision)
            return
        }
        val confirmation = _uiState.value.pendingConnectorConfirmation ?: return
        when (decision) {
            ConnectorPermissionDecision.ALLOW_ONCE -> {
                approvePendingConnectorAction(confirmation.id)
            }
            ConnectorPermissionDecision.ALWAYS_ALLOW -> {
                if (!confirmation.isDestructive && !confirmation.alwaysRequireConfirmation) {
                    connectorPermissionManager.recordDecision(
                        confirmation.capability,
                        ConnectorPermissionDecision.ALWAYS_ALLOW
                    )
                }
                approvePendingConnectorAction(confirmation.id)
            }
            ConnectorPermissionDecision.DENY -> {
                rejectPendingConnectorAction(confirmation.id)
            }
        }
    }

    fun revokePermissionCapability(capability: ConnectorCapability) {
        connectorPermissionManager.revoke(capability)
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        _uiState.update {
            it.copy(
                statusBannerMessage = if (isAr) {
                    "تم إلغاء إذن ${capability.label(true)}"
                } else {
                    "Revoked ${capability.label(false)}"
                }
            )
        }
    }

    fun resetAllConnectorPermissions() {
        connectorPermissionManager.resetAll()
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        _uiState.update {
            it.copy(
                statusBannerMessage = if (isAr) {
                    "تم إلغاء جميع الأذونات المحفوظة"
                } else {
                    "All saved permissions revoked"
                }
            )
        }
    }

    fun approvePendingConnectorAction(actionId: String) {
        viewModelScope.launch {
            val outcome = connectorConfirmationGate.approve(actionId)
            val msg = when (outcome) {
                is ConnectorToolResult.Ok -> outcome.data.optString("summary").ifBlank { "Action completed." }
                is ConnectorToolResult.Error -> outcome.message
                is ConnectorToolResult.AuthRequired -> outcome.reason
                is ConnectorToolResult.ConfirmationRequired -> outcome.summary
            }
            _uiState.update { it.copy(statusBannerMessage = msg) }
        }
    }

    fun rejectPendingConnectorAction(actionId: String) {
        connectorConfirmationGate.reject(actionId)
        _uiState.update { it.copy(statusBannerMessage = "Action cancelled.") }
    }

    fun acceptConnectOffer() {
        val offer = _uiState.value.pendingConnectOffer ?: return
        _uiState.update { it.copy(pendingConnectOffer = null) }
        val tab = offer.connector.hubTab
        if (offer.connector == ConnectorId.WEBSITE_MCP) {
            openAiTaskSheet()
        } else {
            openConnectorsHub(tab)
        }
    }

    fun dismissConnectOffer() {
        _uiState.update { it.copy(pendingConnectOffer = null) }
    }

    private fun buildConnectorStatuses(state: ChatUiState): Map<ConnectorId, ConnectorConnectionStatus> {
        val driveStatus = when {
            GoogleWorkspaceAuthManager.getValidCachedDriveToken() != null -> ConnectorConnectionStatus.CONNECTED
            GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.DRIVE_ONLY) -> ConnectorConnectionStatus.TOKEN_EXPIRED
            else -> ConnectorConnectionStatus.NOT_CONNECTED
        }
        val colabStatus = when {
            GoogleWorkspaceAuthManager.getValidCachedColabToken() != null -> ConnectorConnectionStatus.CONNECTED
            GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.COLAB_ONLY) -> ConnectorConnectionStatus.TOKEN_EXPIRED
            else -> ConnectorConnectionStatus.NOT_CONNECTED
        }
        val tasksStatus = when {
            GoogleWorkspaceAuthManager.getValidCachedTaskToken() != null -> ConnectorConnectionStatus.CONNECTED
            GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.TASKS) -> ConnectorConnectionStatus.TOKEN_EXPIRED
            else -> ConnectorConnectionStatus.NOT_CONNECTED
        }
        return mapOf(
            ConnectorId.GITHUB to when {
                ExternalConnectorCredentials.gitHubToken != null -> ConnectorConnectionStatus.CONNECTED
                ExternalConnectorCredentials.isGitHubExpired() -> ConnectorConnectionStatus.TOKEN_EXPIRED
                else -> ConnectorConnectionStatus.NOT_CONNECTED
            },
            ConnectorId.FIREBASE to when {
                ExternalConnectorCredentials.firebaseToken != null ||
                    ExternalConnectorCredentials.firebaseApiKey != null -> ConnectorConnectionStatus.CONNECTED
                ExternalConnectorCredentials.isFirebaseExpired() -> ConnectorConnectionStatus.TOKEN_EXPIRED
                else -> ConnectorConnectionStatus.NOT_CONNECTED
            },
            ConnectorId.MAPS to ConnectorConnectionStatus.CONNECTED,
            ConnectorId.GMAIL to tasksStatus,
            ConnectorId.GOOGLE_DOCS to tasksStatus,
            ConnectorId.GOOGLE_SHEETS to tasksStatus,
            ConnectorId.GOOGLE_DRIVE to driveStatus,
            ConnectorId.COLAB_MCP to colabStatus,
            ConnectorId.WEBSITE_MCP to if (state.aiTaskState.connectedWebsites.any { it.tools.isNotEmpty() }) {
                ConnectorConnectionStatus.CONNECTED
            } else {
                ConnectorConnectionStatus.NOT_CONNECTED
            },
            ConnectorId.CUSTOM_CONNECTORS to if (state.connectorsState.customConnectors.isNotEmpty()) {
                ConnectorConnectionStatus.CONNECTED
            } else {
                ConnectorConnectionStatus.NOT_CONNECTED
            }
        )
    }

    fun completeAccountDeletionReset() {
        replyJob?.cancel()
        historyLoadJob?.cancel()
        pendingWorkspaceAction = null
        pendingWorkspaceUnavailableAction = null
        pendingTaskWorkspaceAction = null
        pendingConsentScope = WorkspaceAuthScope.DRIVE_AND_COLAB
        connectorConfirmationGate.clearAll()
        GoogleWorkspaceAuthManager.clearCachedToken(clearVault = true)
        WebsiteMcpTokenRegistry.clearAll()
        ExternalConnectorCredentials.clearAll()
        CustomConnectorTokenRegistry.clearAll()
        ConnectorTokenVault.clearAll()
        historyOwner.value?.let { uid ->
            viewModelScope.launch {
                chatHistoryStore.clear(uid)
                aiTaskStore.clear(uid)
                connectorsStore.clear(uid)
                aiMemoryStore.deleteAccountFile(uid)
            }
        }
        _aiMemoryState.value = AiMemoryState()
        viewModelScope.launch {
            preferencesRepository.clearAccountPhoto()
        }
        historyOwner.value = null
        _uiState.update {
            ChatUiState(
                hasLoadedPreferences = true,
                verseSeed = Random.nextInt(0, 1000)
            )
        }
    }

    fun updateConnectedStore(name: String, platform: String, url: String) {
        viewModelScope.launch {
            preferencesRepository.updateConnectedStore(name, platform, url)
        }
    }

    fun updateNotificationPreferences(prefs: NotificationPreferences) {
        notificationStore.savePreferences(prefs)
        _notificationPrefs.value = prefs
        NotificationAutomationScheduler.scheduleStoreUpdates(getApplication(), prefs)
    }

    fun setAiMemoryEnabled(enabled: Boolean) {
        _aiMemoryState.value = aiMemoryStore.setEnabled(historyOwner.value, enabled)
    }

    fun upsertAiMemory(text: String, category: MemoryCategory, importance: Int, editingId: String? = null) {
        val (updated, _) = aiMemoryStore.upsertMemory(
            uid = historyOwner.value,
            rawText = text,
            category = category,
            importance = importance,
            editingId = editingId
        )
        _aiMemoryState.value = updated
    }

    fun deleteAiMemory(itemId: String) {
        _aiMemoryState.value = aiMemoryStore.deleteMemory(historyOwner.value, itemId)
    }

    fun clearAllAiMemories() {
        _aiMemoryState.value = aiMemoryStore.clearAll(historyOwner.value)
    }

    fun upsertNotificationAutomation(automation: NotificationAutomation) {
        val next = notificationStore.upsert(automation)
        _notificationAutomations.value = next
        NotificationAutomationScheduler.schedule(getApplication(), automation)
    }

    fun toggleNotificationAutomation(automationId: String, enabled: Boolean) {
        val current = notificationStore.loadAutomations()
        val updatedItem = current.firstOrNull { it.id == automationId }?.copy(enabled = enabled) ?: return
        val next = notificationStore.upsert(updatedItem)
        _notificationAutomations.value = next
        NotificationAutomationScheduler.schedule(getApplication(), updatedItem)
    }

    fun deleteNotificationAutomation(automationId: String) {
        NotificationAutomationScheduler.cancel(getApplication(), automationId)
        val next = notificationStore.delete(automationId)
        _notificationAutomations.value = next
    }

    fun runNotificationAutomationNow(automationId: String) {
        NotificationAutomationScheduler.runNow(getApplication(), automationId)
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        _uiState.update {
            it.copy(
                statusBannerMessage = if (isAr) "جارٍ تشغيل الأتمتة في الخلفية…" else "Running automation in the background…"
            )
        }
    }

    fun checkStoreFeedNow() {
        NotificationAutomationScheduler.checkStoreFeedNow(getApplication())
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        _uiState.update {
            it.copy(
                statusBannerMessage = if (isAr) "جارٍ فحص تحديثات الموقع…" else "Checking website feed for updates…"
            )
        }
    }

    fun refreshNotificationAutomationsFromStore() {
        _notificationPrefs.value = notificationStore.loadPreferences()
        _notificationAutomations.value = notificationStore.loadAutomations()
    }

    fun requestOsNotificationPermission() {
        _uiState.update {
            it.copy(osNotificationPermissionRequestId = it.osNotificationPermissionRequestId + 1L)
        }
    }

    fun consumeOpenNotificationsSettingsRequest() {
        _uiState.update { it.copy(openNotificationsSettingsRequestId = 0L) }
    }

    fun handleNotificationDeepLink(link: NotificationDeepLink) {
        refreshNotificationAutomationsFromStore()
        if (!link.sessionId.isNullOrBlank()) {
            val target = _uiState.value.sessions.firstOrNull { it.id == link.sessionId }
            if (target != null) {
                _uiState.update {
                    it.copy(
                        isGhostMode = false,
                        activeSessionId = target.id,
                        isSettingsSheetOpen = false
                    )
                }
            }
        }
        if (link.openNotificationsSettings) {
            _uiState.update {
                it.copy(
                    isSettingsSheetOpen = true,
                    openNotificationsSettingsRequestId = it.openNotificationsSettingsRequestId + 1L
                )
            }
        } else if (!link.promptToOpen.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    inputText = link.promptToOpen,
                    isSettingsSheetOpen = false
                )
            }
        }
    }

    private fun isEmailInboxQuery(raw: String): Boolean {
        val q = raw.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return false
        val englishMatches = listOf(
            "inbox", "gmail", "my email", "my emails", "my mail", "unread email", "unread mail",
            "new email", "new emails", "recent email", "recent emails", "latest email", "latest emails",
            "check email", "check my email", "check mail", "any email", "any emails",
            "summarize email", "summarize my email", "show email", "show emails", "read email",
            "read my email", "did i get an email", "who emailed"
        )
        if (englishMatches.any { q.contains(it) }) return true
        val arabicMatches = listOf(
            "البريد الوارد", "بريدي", "بريدك", "ايميلاتي", "إيميلاتي", "رسائلي", "رسائل البريد",
            "جيميل", "الايميل", "الإيميل", "الايميلات", "الإيميلات", "ايميل جديد", "إيميل جديد",
            "شوف الايميل", "شوف الإيميل", "ملخص البريد", "فحص البريد"
        )
        return arabicMatches.any { q.contains(it) }
    }

    private companion object {
        const val HISTORY_SAVE_DEBOUNCE_MS = 600L
    }
}
