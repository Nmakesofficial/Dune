package com.example.agent

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.browser.BrowserController
import com.example.data.ExternalConnectorCredentials
import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Dedicated ViewModel for Dune's autonomous project-building agent loop.
 * Keeps ChatViewModel lean while owning workspace isolation, persistence/resume,
 * delete-approval gating, snapshots/undo, and real GitHub Actions checks.
 */
class AgentViewModel(application: Application) : AndroidViewModel(application) {
    private val workspacesRoot: File = File(application.filesDir, ProjectWorkspace.WORKSPACES_DIR)
        .also { it.mkdirs() }
    private val persistenceStore = AgentPersistenceStore(workspacesRoot)
    private val browserController = BrowserController(application, viewModelScope)
    private val checkRunner = GitHubActionsCheckRunner()
    private val config = AgentConfig()

    private val _uiState = MutableStateFlow(AgentUiState(maxSteps = config.maxSteps, maxTokens = config.maxTokenBudget))
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private var activeWorkspace: ProjectWorkspace? = null
    private var lastPersistedState: AgentPersistedState? = null
    private var runJob: Job? = null
    private var pendingApprovalDeferred: CompletableDeferred<Boolean>? = null

    init {
        restoreLastActiveIfPresent()
    }

    private fun restoreLastActiveIfPresent() {
        val lastId = persistenceStore.loadActiveProjectId() ?: return
        val ws = runCatching { ProjectWorkspace(workspacesRoot, lastId) }.getOrNull() ?: return
        val saved = persistenceStore.load(ws) ?: return
        activeWorkspace = ws
        lastPersistedState = saved
        applyPersistedToUi(saved, ws, openVisible = false)
    }

    fun openForProject(project: DevAgentProject? = null, initialPrompt: String = "") {
        val projectId = if (project != null) {
            ProjectWorkspace.sanitizeProjectId("${project.projectName}-${project.id.take(6)}")
        } else {
            persistenceStore.loadActiveProjectId() ?: "app-${UUID.randomUUID().toString().take(8)}"
        }
        val ws = ProjectWorkspace(workspacesRoot, projectId)
        activeWorkspace = ws

        if (project != null && ws.listFiles().isEmpty() && project.files.isNotEmpty()) {
            ws.seedFromDevFiles(project.files)
            ws.createSnapshot("Initial project files")
        }

        val saved = persistenceStore.load(ws)
        lastPersistedState = saved
        if (saved != null) {
            applyPersistedToUi(saved, ws, openVisible = true)
            if (initialPrompt.isNotBlank()) {
                _uiState.update { it.copy(promptInput = initialPrompt) }
            }
        } else {
            _uiState.update {
                it.copy(
                    isVisible = true,
                    projectId = ws.safeProjectId,
                    projectName = project?.projectName ?: ws.safeProjectId,
                    promptInput = initialPrompt,
                    files = ws.listFiles(),
                    snapshots = ws.listSnapshots(),
                    isGitHubConnected = !ExternalConnectorCredentials.gitHubToken.isNullOrBlank(),
                    canResume = false
                )
            }
        }
    }

    fun startNewWorkspace(projectName: String = "") {
        stopRun()
        val id = if (projectName.isNotBlank()) {
            ProjectWorkspace.sanitizeProjectId("$projectName-${UUID.randomUUID().toString().take(4)}")
        } else {
            "app-${UUID.randomUUID().toString().take(8)}"
        }
        val ws = ProjectWorkspace(workspacesRoot, id)
        activeWorkspace = ws
        lastPersistedState = null
        persistenceStore.saveActiveProjectId(ws.safeProjectId)
        _uiState.update {
            AgentUiState(
                isVisible = true,
                projectId = ws.safeProjectId,
                projectName = projectName.ifBlank { ws.safeProjectId },
                isGitHubConnected = !ExternalConnectorCredentials.gitHubToken.isNullOrBlank(),
                maxSteps = config.maxSteps,
                maxTokens = config.maxTokenBudget
            )
        }
    }

    fun close() {
        _uiState.update { it.copy(isVisible = false) }
    }

    fun onPromptChanged(value: String) {
        _uiState.update { it.copy(promptInput = value) }
    }

    fun onGitHubTargetChanged(owner: String, repo: String, branch: String) {
        _uiState.update {
            it.copy(
                gitHubOwner = owner.trim(),
                gitHubRepo = repo.trim(),
                gitHubBranch = branch.trim(),
                isGitHubConnected = !ExternalConnectorCredentials.gitHubToken.isNullOrBlank()
            )
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index.coerceIn(0, 2)) }
    }

    fun startBuild() {
        val current = _uiState.value
        if (current.isRunning) return
        val prompt = current.promptInput.trim()
        if (prompt.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Enter a one-line prompt to build.") }
            return
        }
        val ws = activeWorkspace ?: ProjectWorkspace(workspacesRoot, "app-${UUID.randomUUID().toString().take(8)}").also {
            activeWorkspace = it
        }
        launchRunner(
            workspace = ws,
            prompt = prompt,
            projectName = current.projectName.ifBlank { ws.safeProjectId },
            resumeState = null
        )
    }

    fun resumeBuild() {
        val current = _uiState.value
        if (current.isRunning) return
        val ws = activeWorkspace ?: return
        val saved = persistenceStore.load(ws) ?: lastPersistedState ?: return
        if (saved.prompt.isBlank()) return
        launchRunner(
            workspace = ws,
            prompt = saved.prompt,
            projectName = saved.projectName.ifBlank { ws.safeProjectId },
            resumeState = saved
        )
    }

    fun stopRun() {
        pendingApprovalDeferred?.complete(false)
        pendingApprovalDeferred = null
        runJob?.cancel()
        runJob = null
        _uiState.update {
            it.copy(
                isRunning = false,
                pendingApproval = null,
                phase = if (it.phase == AgentRunPhase.COMPLETED) it.phase else AgentRunPhase.STOPPED,
                canResume = it.activePrompt.isNotBlank() && it.phase != AgentRunPhase.COMPLETED
            )
        }
    }

    fun resolveDeleteApproval(approved: Boolean) {
        pendingApprovalDeferred?.complete(approved)
        pendingApprovalDeferred = null
        _uiState.update { it.copy(pendingApproval = null) }
    }

    fun undoLatestSnapshot() {
        val ws = activeWorkspace ?: return
        if (_uiState.value.isRunning) {
            _uiState.update { it.copy(statusNote = "Stop the running build before undoing.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = runCatching { ws.restoreSnapshot() }
            outcome.onSuccess { restored ->
                _uiState.update {
                    it.copy(
                        files = ws.listFiles(),
                        snapshots = ws.listSnapshots(),
                        statusNote = "Restored snapshot: ${restored.label}",
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "No snapshot available to undo.")
                }
            }
        }
    }

    fun readWorkspaceFile(path: String): String = runCatching {
        activeWorkspace?.readAllText(path).orEmpty()
    }.getOrDefault("")

    fun exportZip(): GeneratedFileAttachment? {
        val ws = activeWorkspace ?: return null
        return runCatching { ws.exportAsZip(_uiState.value.projectName.ifBlank { ws.safeProjectId }) }.getOrNull()
    }

    fun exportDevFiles(): List<DevFileItem> = activeWorkspace?.exportAllDevFiles().orEmpty()

    private fun launchRunner(
        workspace: ProjectWorkspace,
        prompt: String,
        projectName: String,
        resumeState: AgentPersistedState?
    ) {
        val contextManager = AgentContextManager(workspace, config)
        val executor = AgentToolExecutor(
            workspace = workspace,
            contextManager = contextManager,
            checkRunner = checkRunner,
            webSearchFn = { query, maxResults ->
                val res = browserController.searchCoordinator.search(
                    query = query,
                    isArabic = false,
                    maxResults = maxResults,
                    minDesiredResults = 2
                )
                if (res.results.isEmpty()) {
                    "No web results found for '$query'."
                } else {
                    res.results.take(maxResults).joinToString("\n\n") { hit ->
                        "${hit.title}\nURL: ${hit.url}\nSite: ${hit.siteName}\n${hit.snippet}"
                    }
                }
            },
            requestDeleteApproval = { req ->
                val deferred = CompletableDeferred<Boolean>()
                pendingApprovalDeferred = deferred
                _uiState.update {
                    it.copy(
                        pendingApproval = req,
                        phase = AgentRunPhase.WAITING_APPROVAL
                    )
                }
                try {
                    deferred.await()
                } finally {
                    pendingApprovalDeferred = null
                    _uiState.update { it.copy(pendingApproval = null) }
                }
            },
            checkTargetProvider = {
                val st = _uiState.value
                if (st.gitHubOwner.isNotBlank() && st.gitHubRepo.isNotBlank()) {
                    GitHubActionsTarget(
                        owner = st.gitHubOwner,
                        repo = st.gitHubRepo,
                        branch = st.gitHubBranch
                    )
                } else null
            },
            config = config
        )
        val runner = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = persistenceStore,
            llmClient = FirebaseGeminiAgentClient(),
            toolExecutor = executor,
            config = config
        )

        _uiState.update {
            it.copy(
                isRunning = true,
                activePrompt = prompt,
                errorMessage = null,
                statusNote = null,
                isGitHubConnected = !ExternalConnectorCredentials.gitHubToken.isNullOrBlank()
            )
        }

        runJob = viewModelScope.launch {
            try {
                val target = _uiState.value.let { st ->
                    if (st.gitHubOwner.isNotBlank() && st.gitHubRepo.isNotBlank()) {
                        GitHubActionsTarget(st.gitHubOwner, st.gitHubRepo, st.gitHubBranch)
                    } else null
                }
                val finalState = withContext(Dispatchers.IO) {
                    runner.run(
                        prompt = prompt,
                        projectName = projectName,
                        resumeState = resumeState,
                        gitHubTarget = target,
                        callbacks = AgentRunCallbacks(
                            onStateChanged = { persisted ->
                                lastPersistedState = persisted
                                applyPersistedToUi(persisted, workspace, openVisible = true)
                            }
                        )
                    )
                }
                lastPersistedState = finalState
                applyPersistedToUi(finalState, workspace, openVisible = true)
            } catch (_: CancellationException) {
                // Stop state already persisted by AgentRunner.
            } finally {
                _uiState.update { it.copy(isRunning = false) }
            }
        }
    }

    private fun applyPersistedToUi(
        s: AgentPersistedState,
        ws: ProjectWorkspace,
        openVisible: Boolean
    ) {
        val resumable = s.prompt.isNotBlank() &&
            s.phase in setOf(
                AgentRunPhase.STOPPED,
                AgentRunPhase.FAILED,
                AgentRunPhase.PLANNING,
                AgentRunPhase.IMPLEMENTING,
                AgentRunPhase.VERIFYING,
                AgentRunPhase.REVIEWING,
                AgentRunPhase.WAITING_APPROVAL
            )
        _uiState.update { prev ->
            prev.copy(
                isVisible = openVisible || prev.isVisible,
                projectId = s.projectId.ifBlank { ws.safeProjectId },
                projectName = s.projectName.ifBlank { ws.safeProjectId },
                activePrompt = s.prompt,
                phase = s.phase,
                canResume = resumable && !prev.isRunning,
                stepCount = s.stepCount,
                tokensUsed = s.estimatedTokensUsed,
                plan = s.plan,
                steps = s.steps,
                diffs = s.diffs,
                files = ws.listFiles(),
                snapshots = ws.listSnapshots(),
                lastCheckResult = s.lastCheckResult,
                finalSummary = s.finalSummary,
                errorMessage = s.lastError,
                gitHubOwner = prev.gitHubOwner.ifBlank { s.gitHubOwner },
                gitHubRepo = prev.gitHubRepo.ifBlank { s.gitHubRepo },
                gitHubBranch = prev.gitHubBranch.ifBlank { s.gitHubBranch },
                isGitHubConnected = !ExternalConnectorCredentials.gitHubToken.isNullOrBlank()
            )
        }
    }

    override fun onCleared() {
        pendingApprovalDeferred?.complete(false)
        runJob?.cancel()
        super.onCleared()
    }
}
