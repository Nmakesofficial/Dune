package com.example.agent

import java.util.UUID

enum class AgentRunPhase(val label: String) {
    IDLE("Ready"),
    PLANNING("Planning SPEC"),
    IMPLEMENTING("Implementing"),
    VERIFYING("Verifying build"),
    REVIEWING("Reviewing against SPEC"),
    WAITING_APPROVAL("Awaiting approval"),
    COMPLETED("Completed"),
    STOPPED("Stopped"),
    FAILED("Failed")
}

enum class AgentTaskStatus {
    PENDING,
    IN_PROGRESS,
    DONE,
    BLOCKED
}

enum class AgentStepKind {
    MODEL,
    TOOL,
    APPROVAL,
    CHECK,
    SUMMARY,
    ERROR,
    FINISH
}

data class AgentPlanTask(
    val id: String,
    val title: String,
    val status: AgentTaskStatus = AgentTaskStatus.PENDING,
    val notes: String = ""
)

data class AgentFileDiff(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val changeType: String, // "CREATED", "EDITED", "DELETED"
    val addedLines: Int,
    val removedLines: Int,
    val unifiedDiff: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AgentStepRecord(
    val index: Int,
    val kind: AgentStepKind,
    val title: String,
    val detail: String,
    val toolName: String? = null,
    val success: Boolean = true,
    val durationMs: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AgentApprovalRequest(
    val id: String = UUID.randomUUID().toString(),
    val action: String, // "delete_file"
    val targetPath: String,
    val reason: String
)

data class AgentCheckResult(
    val ok: Boolean,
    val status: String, // "passed", "failed", "unconfigured", "error"
    val summary: String,
    val errors: List<String> = emptyList(),
    val runUrl: String? = null,
    val branch: String? = null,
    val workflowName: String? = null
)

data class AgentSnapshotMeta(
    val id: String,
    val label: String,
    val fileCount: Int,
    val createdAtMillis: Long
)

data class AgentConfig(
    val maxSteps: Int = 28,
    val maxTokenBudget: Int = 180_000,
    val maxToolOutputChars: Int = 8_000,
    val maxDuplicateCalls: Int = 2,
    val maxRetries: Int = 3,
    val initialBackoffMs: Long = 600L,
    val summarizeAfterSteps: Int = 12,
    val keepRecentSteps: Int = 6
)

data class AgentTranscriptEntry(
    val role: String, // "user", "model", "tool"
    val text: String,
    val toolName: String? = null
)

data class AgentPersistedState(
    val projectId: String,
    val projectName: String,
    val prompt: String,
    val phase: AgentRunPhase = AgentRunPhase.IDLE,
    val stepCount: Int = 0,
    val estimatedTokensUsed: Int = 0,
    val plan: List<AgentPlanTask> = emptyList(),
    val steps: List<AgentStepRecord> = emptyList(),
    val diffs: List<AgentFileDiff> = emptyList(),
    val rolledUpSummary: String = "",
    val recentTranscript: List<AgentTranscriptEntry> = emptyList(),
    val finalSummary: String? = null,
    val lastError: String? = null,
    val lastCheckResult: AgentCheckResult? = null,
    val lastSnapshotId: String? = null,
    val gitHubOwner: String = "",
    val gitHubRepo: String = "",
    val gitHubBranch: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class AgentUiState(
    val isVisible: Boolean = false,
    val projectId: String = "",
    val projectName: String = "",
    val promptInput: String = "",
    val activePrompt: String = "",
    val phase: AgentRunPhase = AgentRunPhase.IDLE,
    val isRunning: Boolean = false,
    val canResume: Boolean = false,
    val stepCount: Int = 0,
    val maxSteps: Int = AgentConfig().maxSteps,
    val tokensUsed: Int = 0,
    val maxTokens: Int = AgentConfig().maxTokenBudget,
    val plan: List<AgentPlanTask> = emptyList(),
    val steps: List<AgentStepRecord> = emptyList(),
    val diffs: List<AgentFileDiff> = emptyList(),
    val files: List<String> = emptyList(),
    val snapshots: List<AgentSnapshotMeta> = emptyList(),
    val pendingApproval: AgentApprovalRequest? = null,
    val lastCheckResult: AgentCheckResult? = null,
    val finalSummary: String? = null,
    val errorMessage: String? = null,
    val statusNote: String? = null,
    val gitHubOwner: String = "",
    val gitHubRepo: String = "",
    val gitHubBranch: String = "",
    val isGitHubConnected: Boolean = false,
    val selectedTab: Int = 0 // 0=Plan & Steps, 1=Diffs, 2=Files
)
