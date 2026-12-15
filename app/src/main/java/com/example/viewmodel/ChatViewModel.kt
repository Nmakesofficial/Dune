package com.example.viewmodel

import android.app.Application
import android.content.Intent
import com.example.security.AppLog
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppAnalytics
import com.example.data.AppError
import com.example.data.ChatReplyRepository
import com.example.data.ColabMcpClient
import com.example.data.GeminiAiErrorMapper
import com.example.data.GeminiChatReplyRepository
import com.example.data.GeminiRateLimitException
import com.example.data.GoogleDriveWorkspaceService
import com.example.data.GoogleWorkspaceAuthManager
import com.example.data.GoogleWorkspaceAuthStatus
import com.example.data.InputTooLargeException
import com.example.data.MarketDataService
import com.example.data.NotebookFormatConverter
import com.example.data.OfficeStudioBuilder
import com.example.data.PreferencesRepository
import com.example.data.WorkspaceAuthOutcome
import com.example.security.CrashlyticsReporter
import com.example.model.AdsPreferences
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.ArtifactCategory
import com.example.model.AttachedUserFile
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import com.example.model.ChatUiState
import com.example.model.WorkspaceConnector
import com.example.model.EnglishFontStyle
import com.example.model.GeneratedImagePreview
import com.example.model.HighlightTone
import com.example.model.MessageFeedback
import com.example.model.OfficeDocType
import com.example.model.OfficeWorkspaceDocument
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
import com.example.model.WishlistItem
import com.example.ui.theme.detectLanguagesInText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    private val googleDriveService = GoogleDriveWorkspaceService()
    private val colabMcpClient = ColabMcpClient()

    private val _uiState = MutableStateFlow(ChatUiState(verseSeed = Random.nextInt(0, 1000)))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var replyJob: Job? = null
    private var pendingWorkspaceAction: (suspend (String) -> Unit)? = null

    private data class TurnOptions(
        val thinking: Boolean,
        val agent: Boolean,
        val createImage: Boolean,
        val mode: ReplyMode,
        val isVoiceTurn: Boolean
    )

    private val turnOptions = mutableMapOf<String, TurnOptions>()
    private var dictationBase = ""

    init {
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
        if (uris.isEmpty()) {
            _uiState.update { it.copy(isAttachmentSheetOpen = false) }
            return
        }
        _uiState.update { state ->
            val merged = (state.allPendingImageUris + uris).distinct().take(8)
            state.copy(
                pendingImageUri = merged.firstOrNull(),
                pendingImageUris = merged,
                isAttachmentSheetOpen = false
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
        if (files.isEmpty()) {
            _uiState.update { it.copy(isAttachmentSheetOpen = false) }
            return
        }
        _uiState.update { state ->
            val merged = (state.pendingFiles + files).distinctBy { it.uri }.take(8)
            state.copy(
                pendingFiles = merged,
                isAttachmentSheetOpen = false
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

    fun toggleDeepResearch() {
        _uiState.update {
            val entering = it.replyMode != ReplyMode.SCIENCE
            it.copy(
                replyMode = if (entering) ReplyMode.SCIENCE else ReplyMode.CHAT,
                isAgentModeEnabled = if (entering) false else it.isAgentModeEnabled,
                isCreateImageMode = if (entering) false else it.isCreateImageMode
            )
        }
    }

    fun toggleConnector(connectorId: String) {
        val turningOn = connectorId !in _uiState.value.activeConnectorIds
        mutateActiveConnectors { current ->
            if (connectorId in current) current - connectorId else current + connectorId
        }
        if (turningOn && (connectorId == WorkspaceConnector.DRIVE.id || connectorId == WorkspaceConnector.COLAB_MCP.id)) {
            ensureGoogleWorkspaceAuthorized(silentOnly = false)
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
            ensureGoogleWorkspaceAuthorized(silentOnly = false)
        }
    }

    fun connectGoogleWorkspace() {
        ensureGoogleWorkspaceAuthorized(silentOnly = false) {
            val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
            _uiState.update {
                it.copy(
                    statusBannerMessage = if (isAr) {
                        "تم ربط Google Drive وColab MCP"
                    } else {
                        "Google Drive & Colab MCP connected"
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

    fun onWorkspaceAuthorizationResult(data: Intent?) {
        val outcome = GoogleWorkspaceAuthManager.handleAuthorizationActivityResult(getApplication(), data)
        val pendingAction = pendingWorkspaceAction
        pendingWorkspaceAction = null
        val isAr = _uiState.value.preferences.language == AppLanguage.ARABIC
        when (outcome) {
            is WorkspaceAuthOutcome.Authorized -> {
                if (pendingAction != null) {
                    viewModelScope.launch { pendingAction(outcome.accessToken) }
                } else {
                    _uiState.update {
                        it.copy(
                            statusBannerMessage = if (isAr) {
                                "تم تفعيل صلاحيات Google Drive وColab MCP"
                            } else {
                                "Google Drive & Colab MCP authorized"
                            }
                        )
                    }
                }
            }
            is WorkspaceAuthOutcome.NeedsConsent -> Unit
            is WorkspaceAuthOutcome.Unavailable -> {
                _uiState.update { it.copy(statusBannerMessage = outcome.message) }
            }
        }
    }

    private fun ensureGoogleWorkspaceAuthorized(
        silentOnly: Boolean,
        onAuthorized: (suspend (String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (val outcome = GoogleWorkspaceAuthManager.requestAuthorization(getApplication())) {
                is WorkspaceAuthOutcome.Authorized -> {
                    onAuthorized?.invoke(outcome.accessToken)
                }
                is WorkspaceAuthOutcome.NeedsConsent -> {
                    if (!silentOnly) {
                        pendingWorkspaceAction = onAuthorized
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
                        _uiState.update { it.copy(statusBannerMessage = outcome.message) }
                    }
                }
            }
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

    fun openAttachmentSheet() {
        _uiState.update { it.copy(isAttachmentSheetOpen = true) }
    }

    fun dismissAttachmentSheet() {
        _uiState.update { it.copy(isAttachmentSheetOpen = false) }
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
                openScienceMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList()
            )
        }
    }

    fun closePaperReader() {
        _uiState.update { it.copy(openPaperMessageId = null) }
    }

    fun openScienceReader(messageId: String) {
        _uiState.update {
            it.copy(
                openScienceMessageId = messageId,
                openPaperMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList()
            )
        }
    }

    fun closeScienceReader() {
        _uiState.update { it.copy(openScienceMessageId = null) }
    }

    fun openDevIde(messageId: String) {
        _uiState.update {
            it.copy(
                openDevMessageId = messageId,
                openPaperMessageId = null,
                openScienceMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList()
            )
        }
    }

    fun closeDevIde() {
        _uiState.update { it.copy(openDevMessageId = null) }
    }

    fun openOfficeHub() {
        _uiState.update { it.copy(isOfficeHubOpen = true) }
    }

    fun dismissOfficeHub() {
        _uiState.update { it.copy(isOfficeHubOpen = false) }
    }

    fun openOfficeStudio(messageId: String) {
        _uiState.update {
            it.copy(
                openOfficeMessageId = messageId,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeHubOpen = false,
                isOfficeAiBusy = false,
                openPaperMessageId = null,
                openScienceMessageId = null,
                openDevMessageId = null
            )
        }
    }

    fun openBlankOfficeDocument(type: OfficeDocType) {
        val isArabic = _uiState.value.preferences.language == AppLanguage.ARABIC
        val blank = OfficeStudioBuilder.buildBlankDocument(type, isArabic)
        _uiState.update {
            it.copy(
                standaloneOfficeDoc = blank,
                openOfficeMessageId = null,
                officeUndoStack = emptyList(),
                isOfficeHubOpen = false,
                isOfficeAiBusy = false,
                openPaperMessageId = null,
                openScienceMessageId = null,
                openDevMessageId = null
            )
        }
    }

    fun launchOfficeTemplate(prompt: String) {
        _uiState.update { it.copy(isOfficeHubOpen = false) }
        sendStarterPrompt(prompt)
    }

    fun closeOfficeStudio() {
        _uiState.update {
            it.copy(
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeAiBusy = false
            )
        }
    }

    fun updateActiveOfficeDocument(
        updated: OfficeWorkspaceDocument,
        pushUndo: Boolean = false
    ) {
        val state = _uiState.value
        val previous = state.activeOfficeDocument
        val nextStack = if (pushUndo && previous != null && previous != updated) {
            (state.officeUndoStack + previous).takeLast(12)
        } else {
            state.officeUndoStack
        }
        val msgId = state.openOfficeMessageId
        if (msgId != null) {
            _uiState.update { s ->
                val updater: (ChatMessage) -> ChatMessage = { msg ->
                    if (msg.id == msgId) {
                        msg.copy(
                            officeDocument = updated,
                            headerTitle = updated.title
                        )
                    } else {
                        msg
                    }
                }
                if (s.isGhostMode) {
                    s.copy(
                        ghostMessages = s.ghostMessages.map(updater),
                        officeUndoStack = nextStack
                    )
                } else {
                    s.copy(
                        sessions = s.sessions.map { session ->
                            if (session.id == s.activeSessionId) {
                                session.copy(messages = session.messages.map(updater))
                            } else {
                                session
                            }
                        },
                        officeUndoStack = nextStack
                    )
                }
            }
        } else if (state.standaloneOfficeDoc != null) {
            _uiState.update {
                it.copy(
                    standaloneOfficeDoc = updated,
                    officeUndoStack = nextStack
                )
            }
        }
    }

    fun undoActiveOfficeDocument() {
        val state = _uiState.value
        val restored = state.officeUndoStack.lastOrNull() ?: return
        val remaining = state.officeUndoStack.dropLast(1)
        val msgId = state.openOfficeMessageId
        if (msgId != null) {
            _uiState.update { s ->
                val updater: (ChatMessage) -> ChatMessage = { msg ->
                    if (msg.id == msgId) {
                        msg.copy(officeDocument = restored, headerTitle = restored.title)
                    } else {
                        msg
                    }
                }
                if (s.isGhostMode) {
                    s.copy(
                        ghostMessages = s.ghostMessages.map(updater),
                        officeUndoStack = remaining
                    )
                } else {
                    s.copy(
                        sessions = s.sessions.map { session ->
                            if (session.id == s.activeSessionId) {
                                session.copy(messages = session.messages.map(updater))
                            } else {
                                session
                            }
                        },
                        officeUndoStack = remaining
                    )
                }
            }
        } else if (state.standaloneOfficeDoc != null) {
            _uiState.update {
                it.copy(
                    standaloneOfficeDoc = restored,
                    officeUndoStack = remaining
                )
            }
        }
    }

    fun runOfficeAiCommand(instruction: String) {
        val trimmed = instruction.trim()
        if (trimmed.isEmpty() || _uiState.value.isOfficeAiBusy) return
        val currentDoc = _uiState.value.activeOfficeDocument ?: return
        _uiState.update { it.copy(isOfficeAiBusy = true) }
        viewModelScope.launch {
            try {
                val latestDoc = _uiState.value.activeOfficeDocument ?: currentDoc
                val (updated, summaryMsg) = replyRepository.applyOfficeAiEdit(latestDoc, trimmed)
                updateActiveOfficeDocument(updated, pushUndo = true)
                _uiState.update {
                    it.copy(
                        isOfficeAiBusy = false,
                        statusBannerMessage = summaryMsg
                    )
                }
            } catch (e: TimeoutCancellationException) {
                AppLog.e("ChatViewModel", "Office AI edit timed out", e)
                val msg = GeminiAiErrorMapper.formatUserMessage(e, currentDoc.isArabic)
                _uiState.update { it.copy(isOfficeAiBusy = false, statusBannerMessage = msg) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isOfficeAiBusy = false) }
                throw e
            } catch (e: Exception) {
                AppLog.e("ChatViewModel", "Office AI edit failed", e)
                if (e !is GeminiRateLimitException && e !is InputTooLargeException) {
                    CrashlyticsReporter.recordNonFatal("gemini_office_edit", e)
                }
                val msg = GeminiAiErrorMapper.formatUserMessage(e, currentDoc.isArabic)
                _uiState.update { it.copy(isOfficeAiBusy = false, statusBannerMessage = msg) }
            }
        }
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
        ensureGoogleWorkspaceAuthorized(silentOnly = false) { token ->
            syncProjectWithToken(messageId = messageId, project = project, accessToken = token, showSuccessBanner = true, isAr = isAr)
        }
    }

    private suspend fun syncProjectWithToken(
        messageId: String,
        project: com.example.model.DevAgentProject,
        accessToken: String,
        showSuccessBanner: Boolean,
        isAr: Boolean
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

        ensureGoogleWorkspaceAuthorized(silentOnly = false) { token ->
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
                openScienceMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeAiBusy = false,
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
                openScienceMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeAiBusy = false,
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
                openScienceMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeAiBusy = false,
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
                openScienceMessageId = if (deletedActive) null else state.openScienceMessageId,
                openDevMessageId = if (deletedActive) null else state.openDevMessageId,
                openOfficeMessageId = if (deletedActive) null else state.openOfficeMessageId,
                officeUndoStack = if (deletedActive) emptyList() else state.officeUndoStack,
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
                openScienceMessageId = null,
                openDevMessageId = null,
                openOfficeMessageId = null,
                standaloneOfficeDoc = null,
                officeUndoStack = emptyList(),
                isOfficeAiBusy = false,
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
                isAttachmentSheetOpen = false,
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
        if (messages.lastOrNull()?.takeIf { it.isFailed }?.id != messageId) return
        val userMessage = messages.lastOrNull { it.role == ChatRole.USER } ?: return
        val options = turnOptions.remove(messageId) ?: return
        _uiState.update { current ->
            if (current.isGhostMode) {
                current.copy(ghostMessages = current.ghostMessages.filterNot { it.id == messageId })
            } else {
                current.copy(
                    sessions = current.sessions.map { s ->
                        if (s.id == current.activeSessionId) {
                            s.copy(messages = s.messages.filterNot { it.id == messageId })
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
        replyJob?.cancel()
        replyJob = null
        _uiState.update { state ->
            val clearLive: (ChatMessage) -> ChatMessage = { msg ->
                if (msg.id == activeStreamId && msg.liveEditingStep != null) {
                    msg.copy(liveEditingStep = null)
                } else {
                    msg
                }
            }
            state.copy(
                ghostMessages = state.ghostMessages.map(clearLive),
                sessions = state.sessions.map { s ->
                    if (s.id == state.activeSessionId) s.copy(messages = s.messages.map(clearLive)) else s
                },
                isGenerating = false,
                streamingMessageId = null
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

    fun sendVoiceTranscript(transcript: String, onReplyReady: ((ChatMessage) -> Unit)? = null) {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty() || _uiState.value.isGenerating) return
        sendMessageInternal(
            text = trimmed,
            imageUris = emptyList(),
            attachedFiles = emptyList(),
            modeOverride = null,
            isVoiceTurn = true,
            onReplyReady = onReplyReady
        )
    }

    private fun sendMessageInternal(
        text: String,
        imageUris: List<String> = emptyList(),
        attachedFiles: List<AttachedUserFile> = emptyList(),
        modeOverride: ReplyMode?,
        isVoiceTurn: Boolean = false,
        onReplyReady: ((ChatMessage) -> Unit)?,
        clearComposer: Boolean = !isVoiceTurn,
        retryOf: ChatMessage? = null,
        retryOptions: TurnOptions? = null
    ) {
        val currentState = _uiState.value
        val prefs = currentState.preferences
        val isGhost = currentState.isGhostMode ||
            (retryOf == null && isVoiceTurn && prefs.dontShareVoiceConversations)
        val thinkingActive = retryOptions?.thinking ?: currentState.isThinkingEnabled
        val agentActive = retryOptions?.agent ?: currentState.isAgentModeEnabled
        val createImageActive = retryOptions?.createImage ?: currentState.isCreateImageMode
        val activeMode = modeOverride ?: currentState.replyMode
        if (retryOf == null && dailyLimitReached(activeMode, isVoiceTurn, createImageActive)) {
            val isAr = prefs.language == AppLanguage.ARABIC
            android.widget.Toast.makeText(
                getApplication(),
                if (isAr) "وصلت للحد اليومي لخطتك. يتجدد غداً أو رقِّ خطتك." else "Daily limit reached. Resets tomorrow, or upgrade your plan.",
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val connectorDisplayNames = currentState.activeConnectors.map { connector ->
            when (connector) {
                WorkspaceConnector.FIREBASE -> "Firebase"
                WorkspaceConnector.SHEETS -> "Google Sheets"
                WorkspaceConnector.MAPS -> "Google Maps"
                WorkspaceConnector.DRIVE -> "Google Drive"
                WorkspaceConnector.COLAB_MCP -> "Google Colab MCP"
                WorkspaceConnector.GITHUB -> "GitHub"
                WorkspaceConnector.NOTION -> "Notion"
            }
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

        fun upsertLiveStreamText(accumulated: String) {
            if (accumulated.isEmpty()) return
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
                        replyMode = activeMode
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
                        if (msg.id == assistantMsgId) msg.copy(text = accumulated, isArabicReply = liveIsArabic) else msg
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

        replyJob?.cancel()
        replyJob = viewModelScope.launch {
            try {
                val reply = replyRepository.generateReply(
                    userText = text,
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
                    history = historySnapshot,
                    onStreamDelta = { accumulated -> upsertLiveStreamText(accumulated) }
                )
                val replyLangs = reply.detectedLanguages.ifEmpty {
                    detectLanguagesInText(reply.text)
                }
                val replyTimestamp = System.currentTimeMillis()
                val devEditSteps = reply.devProject?.editSteps.orEmpty()
                val officeBuildSteps = reply.officeDocument?.buildSteps.orEmpty()
                val liveSteps = if (devEditSteps.isNotEmpty()) devEditSteps else officeBuildSteps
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
                    liveEditingStep = liveSteps.firstOrNull()
                )

                val fullText = reply.text
                val hasTextToStream = !insertedLiveBubble &&
                    (fullText.isNotBlank() || liveSteps.isNotEmpty()) &&
                    reply.sciencePaper == null &&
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

                    // 1) Stream live file-by-file Dev Agent or Office Studio build steps
                    if (liveSteps.isNotEmpty()) {
                        val completed = mutableListOf<String>()
                        liveSteps.forEach { stepLabel ->
                            updateStreamingMessage { msg ->
                                msg.copy(
                                    liveEditingStep = stepLabel,
                                    completedEditSteps = completed.toList()
                                )
                            }
                            val isFileOp = stepLabel.startsWith("Editing ") || stepLabel.startsWith("Creating ")
                            delay(if (reply.officeDocument != null) 310L else if (isFileOp) 460L else 320L)
                            completed += stepLabel
                        }
                        updateStreamingMessage { msg ->
                            msg.copy(
                                liveEditingStep = null,
                                completedEditSteps = completed.toList()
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
                    sciencePaper = reply.sciencePaper,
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
                    officeDocument = reply.officeDocument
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
                            streamingMessageId = null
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
                            streamingMessageId = null
                        )
                    }
                }
                runCatching {
                    preferencesRepository.incrementUsage(
                        messages = 1,
                        research = if (reply.replyMode == ReplyMode.SCIENCE || reply.replyMode == ReplyMode.MARKET || reply.replyMode == ReplyMode.KNOWLEDGE) 1 else 0,
                        devBuilds = if (reply.replyMode == ReplyMode.DEV_AGENT || reply.replyMode == ReplyMode.OFFICE_STUDIO) 1 else 0,
                        voiceMinutes = if (isVoiceTurn) 1 else 0,
                        images = if (reply.replyMode == ReplyMode.IMAGE_GEN || reply.generatedImage != null) 1 else 0
                    )
                }
                AppAnalytics.featureUsed(reply.replyMode)
                val builtProject = assistantMessage.devProject
                if (builtProject != null &&
                    WorkspaceConnector.DRIVE.id in _uiState.value.activeConnectorIds
                ) {
                    GoogleWorkspaceAuthManager.getValidCachedToken()?.let { cachedToken ->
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
                onReplyReady?.invoke(assistantMessage)
            } catch (e: TimeoutCancellationException) {
                AppLog.e("ChatViewModel", "Gemini generation timed out after fallback", e)
                AppAnalytics.errorOccurred(AppError.TIMEOUT)
                val isAr = containsArabic(text) || prefs.language == AppLanguage.ARABIC
                val errText = GeminiAiErrorMapper.formatUserMessage(e, isAr)
                publishErrorAssistantMessage(
                    assistantMsgId = assistantMsgId,
                    insertedLiveBubble = insertedLiveBubble,
                    isGhost = isGhost,
                    targetSessionId = targetSessionId,
                    isArabic = isAr,
                    isVoiceTurn = isVoiceTurn,
                    errorDetail = errText
                )
            } catch (e: CancellationException) {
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
                        streamingMessageId = null
                    )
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
                publishErrorAssistantMessage(
                    assistantMsgId = assistantMsgId,
                    insertedLiveBubble = insertedLiveBubble,
                    isGhost = isGhost,
                    targetSessionId = targetSessionId,
                    isArabic = isAr,
                    isVoiceTurn = isVoiceTurn,
                    errorDetail = detail
                )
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
        errorDetail: String
    ) {
        val ts = System.currentTimeMillis()
        val formatted = if (isArabic) {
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

    fun setSystemVoiceName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setSystemVoiceName(name)
        }
    }

    fun setVoiceLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setVoiceLanguage(language)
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
            (mode in setOf(ReplyMode.SCIENCE, ReplyMode.MARKET, ReplyMode.KNOWLEDGE) && u.researchToday >= plan.dailyResearch) ||
            (mode in setOf(ReplyMode.DEV_AGENT, ReplyMode.OFFICE_STUDIO) && u.devBuildsToday >= plan.dailyDevBuilds) ||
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
    fun syncAccountFromAuth(email: String, displayName: String?) {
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
            preferencesRepository.syncAccount(email = cleanEmail, displayName = derivedName)
        }
    }

    fun signOut() {
        replyJob?.cancel()
        pendingWorkspaceAction = null
        GoogleWorkspaceAuthManager.clearCachedToken()
        viewModelScope.launch { colabMcpClient.resetSession() }
        _uiState.update {
            it.copy(
                isAccountSheetOpen = false,
                isSettingsSheetOpen = false,
                isArtifactsSheetOpen = false,
                isOfficeHubOpen = false,
                isVoiceModeOpen = false,
                isGenerating = false,
                streamingMessageId = null,
                isGoogleWorkspaceAuthorized = false,
                isSyncingDriveMessageId = null,
                isRunningColabMessageId = null,
                pendingConsentId = null,
                pendingConsentIntentSender = null
            )
        }
    }

    fun completeAccountDeletionReset() {
        replyJob?.cancel()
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
}
