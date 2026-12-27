package com.example.model

import androidx.compose.runtime.Immutable

enum class ConnectorHubTab(val id: String) {
    CUSTOM("custom"),
    GITHUB("github"),
    FIREBASE("firebase"),
    MAPS("maps"),
    WORKSPACE("workspace")
}

enum class CustomConnectorProtocol(val id: String, val label: String) {
    MCP_JSON_RPC("mcp", "MCP (JSON-RPC)"),
    REST_API("rest", "REST / OpenAPI")
}

enum class CustomConnectorRuntime(val id: String, val label: String) {
    NODE_JS("node", "Node.js"),
    PYTHON("python", "Python"),
    GO("go", "Go"),
    RUST("rust", "Rust"),
    PHP("php", "PHP"),
    CUSTOM("custom", "Any HTTPS")
}

@Immutable
data class CustomConnectorTool(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = "{}",
    val httpMethod: String = "POST",
    val path: String = ""
)

@Immutable
data class CustomConnectorItem(
    val id: String,
    val name: String,
    val endpointUrl: String,
    val protocol: CustomConnectorProtocol = CustomConnectorProtocol.MCP_JSON_RPC,
    val runtime: CustomConnectorRuntime = CustomConnectorRuntime.NODE_JS,
    val authHeaderName: String = "Authorization",
    val hasTokenInSession: Boolean = false,
    val isConnected: Boolean = false,
    val serverLabel: String = "",
    val tools: List<CustomConnectorTool> = emptyList(),
    val lastOutput: String? = null
)

@Immutable
data class GitHubBranchSummary(
    val name: String,
    val sha: String = "",
    val isProtected: Boolean = false
)

@Immutable
data class GitHubRepoSummary(
    val id: Long,
    val fullName: String,
    val name: String,
    val owner: String,
    val description: String = "",
    val defaultBranch: String = "main",
    val htmlUrl: String,
    val isPrivate: Boolean = false,
    val language: String = ""
)

@Immutable
data class FirebaseDocItem(
    val path: String,
    val id: String,
    val fieldsPreview: String
)

@Immutable
data class MapsPlaceResult(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val mapsUrl: String,
    val category: String = "",
    val ratingLabel: String = ""
)

@Immutable
data class ExternalConnectorsUiState(
    val activeTab: ConnectorHubTab = ConnectorHubTab.CUSTOM,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    // Custom connectors (Node, Python, Go, Rust, PHP, any HTTPS MCP/REST)
    val customConnectors: List<CustomConnectorItem> = emptyList(),
    val selectedCustomConnectorId: String? = null,
    // GitHub
    val isGitHubConnected: Boolean = false,
    val gitHubUsername: String = "",
    val gitHubAvatarUrl: String = "",
    val gitHubRepos: List<GitHubRepoSummary> = emptyList(),
    val gitHubBranches: List<GitHubBranchSummary> = emptyList(),
    val selectedGitHubRepoFullName: String? = null,
    val selectedGitHubBranch: String = "",
    val hasChosenGitHubTarget: Boolean = false,
    val allowPushToMainOnce: Boolean = false,
    val isGitHubPatSheetOpen: Boolean = false,
    val isGitHubTargetPickerOpen: Boolean = false,
    val pendingGitHubPushMessageId: String? = null,
    val pendingGitHubProjectName: String? = null,
    val pendingGitHubAllowMain: Boolean = false,
    val lastGitHubOutput: String? = null,
    val lastGitHubBranch: String = "",
    val lastGitHubCompareUrl: String? = null,
    // Firebase
    val isFirebaseConnected: Boolean = false,
    val firebaseProjectId: String = "",
    val firebaseAuthMode: String = "",
    val firebaseCollection: String = "items",
    val firebaseDocs: List<FirebaseDocItem> = emptyList(),
    // Maps
    val isMapsCustomKeyActive: Boolean = false,
    val mapsLastQuery: String = "",
    val mapsResults: List<MapsPlaceResult> = emptyList(),
    val mapsProviderLabel: String = ""
) {
    val selectedGitHubRepo: GitHubRepoSummary?
        get() = gitHubRepos.firstOrNull { it.fullName == selectedGitHubRepoFullName }
            ?: gitHubRepos.firstOrNull()

    val selectedCustomConnector: CustomConnectorItem?
        get() = customConnectors.firstOrNull { it.id == selectedCustomConnectorId }
            ?: customConnectors.firstOrNull()
}
