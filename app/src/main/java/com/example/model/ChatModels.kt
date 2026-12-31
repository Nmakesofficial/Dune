package com.example.model

import androidx.compose.runtime.Immutable

const val NAME_CHANGE_COOLDOWN_DAYS = 90L
const val NAME_CHANGE_COOLDOWN_MS = NAME_CHANGE_COOLDOWN_DAYS * 24L * 60L * 60L * 1000L

enum class ChatRole {
    USER,
    ASSISTANT
}

enum class AppThemeMode {
    DARK,       // Default Dark (#000000 + #2A2A29 warm charcoal input + ivory ink)
    PURE_BLACK, // High-contrast OLED #000000 background + #FFFFFF foreground
    CHARCOAL,   // Matte studio charcoal (#171717)
    LIGHT,      // Default Light warm alabaster (#FAF8F4)
    PURE_WHITE, // Crisp #FFFFFF background + #000000 ink
    SYSTEM      // Follow device dark/light preference
}

enum class AppLanguage(
    val code: String,
    val speechTag: String,
    val nativeLabel: String,
    val isRtl: Boolean
) {
    ENGLISH("en", "en-US", "English", false),
    ARABIC("ar", "ar-SA", "العربية", true),
    JAPANESE("ja", "ja-JP", "日本語", false),
    FRENCH("fr", "fr-FR", "Français", false),
    SPANISH("es", "es-ES", "Español", false),
    GERMAN("de", "de-DE", "Deutsch", false),
    TURKISH("tr", "tr-TR", "Türkçe", false),
    KOREAN("ko", "ko-KR", "한국어", false),
    CHINESE("zh", "zh-CN", "中文", false)
}

enum class EnglishFontStyle {
    DEFAULT,         // Inter / Outfit
    EDITORIAL_SERIF, // Lora
    GEOMETRIC_SANS   // Space Grotesk
}

enum class ArabicFontStyle {
    IBM_PLEX_ARABIC, // IBM Plex Sans Arabic
    DEFAULT,         // Cairo
    CLASSICAL_NASKH, // Amiri
    MODERN_TAJAWAL,  // Tajawal
    ALMARAI,         // Almarai
    READEX_PRO,      // Readex Pro
    NOTO_KUFI,       // Noto Kufi Arabic
    ALEXANDRIA       // Alexandria
}

enum class VoicePreset(
    val pitch: Float,
    val speechRate: Float
) {
    WARM(1.0f, 0.96f),
    CLEAR(1.05f, 1.03f),
    CALM(0.93f, 0.88f),
    DEEP(0.84f, 0.95f)
}

enum class VoicePace(
    val rateMultiplier: Float
) {
    SLOW(0.84f),
    NORMAL(1.0f),
    FAST(1.18f)
}

enum class SubscriptionPlan(
    val monthlyUsd: Int,
    val dailyMessages: Int,
    val dailyResearch: Int,
    val dailyDevBuilds: Int,
    val dailyVoiceMinutes: Int,
    val dailyImages: Int
) {
    // Sized from Gemini pricing: chat ~$0.004/msg, research/dev ~$0.014/task (3.8 Flash),
    // so a fully-used plan costs <= ~60% of net revenue after Google Play's 15% fee.
    FREE(0, 10, 1, 1, 5, 2),
    STUDENT(6, 20, 1, 1, 10, 5),
    MEDIUM(14, 50, 2, 1, 20, 10),
    PRO(24, 85, 4, 2, 40, 20),
    MAX(60, 220, 9, 5, 90, 50)
}

enum class SafetyLevel {
    STANDARD,
    BALANCED,
    STRICT
}

enum class MessageFeedback {
    NONE,
    UP,
    DOWN
}

enum class ReplyMode {
    CHAT,
    PAPER,
    MARKET,
    DEV_AGENT,
    IMAGE_GEN,
    SHOPPING,
    SELLER_STUDIO,
    KNOWLEDGE
}

enum class KnowledgeCategory {
    PERSON,
    PLACE,
    RESTAURANT,
    HOTEL
}

@Immutable
data class AttachedUserFile(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long = -1L,
    val extensionLabel: String = "FILE"
)

@Immutable
data class KnowledgeFact(
    val label: String,
    val value: String,
    val isLtr: Boolean = false
)

@Immutable
data class KnowledgeWorkItem(
    val title: String,
    val subtitle: String = "",
    val meta: String = "",
    val badge: String = ""
)

@Immutable
data class KnowledgeReviewSnippet(
    val author: String,
    val rating: Float,
    val comment: String,
    val dateLabel: String
)

@Immutable
data class KnowledgePanelData(
    val category: KnowledgeCategory,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val summary: String,
    val imageUrl: String? = null,
    val rating: Float? = null,
    val reviewCount: String? = null,
    val priceTier: String? = null,
    val statusLabel: String? = null,
    val isOpenNow: Boolean? = null,
    val quickFacts: List<KnowledgeFact> = emptyList(),
    val worksTabTitle: String = "",
    val works: List<KnowledgeWorkItem> = emptyList(),
    val detailFacts: List<KnowledgeFact> = emptyList(),
    val highlights: List<String> = emptyList(),
    val amenitiesOrTags: List<String> = emptyList(),
    val reviews: List<KnowledgeReviewSnippet> = emptyList(),
    val address: String? = null,
    val phone: String? = null,
    val hoursSummary: String? = null,
    val websiteUrl: String? = null,
    val wikiUrl: String? = null,
    val mapQuery: String? = null,
    val relatedQueries: List<String> = emptyList(),
    val isLiveSearch: Boolean = false,
    val isArabic: Boolean = false
)

enum class HighlightTone {
    NONE,
    BLUE,
    ROSE,
    SAND,
    MINT
}

enum class ArtifactCategory {
    AUTOMATION,
    DESIGN_3D,
    LIBRARY,
    FRAMEWORK,
    PROJECTS,
    CONNECTORS,
    MERGERS
}

enum class WorkspaceConnector(val id: String) {
    GMAIL("gmail"),
    DOCS("docs"),
    SHEETS("sheets"),
    WEBSITE_MCP("website_mcp"),
    DRIVE("drive"),
    COLAB_MCP("colab_mcp"),
    FIREBASE("firebase"),
    MAPS("maps"),
    GITHUB("github")
}

enum class MarketRegion(val defaultSymbol: String, val exchangeLabel: String) {
    WALL_STREET("NVDA", "NASDAQ"),
    SAUDI("2222.SR", "Tadawul"),
    UAE("EMAAR.AE", "DFM"),
    EGYPT("COMI.CA", "EGX"),
    CRYPTO("BTC-USD", "24/7 Spot")
}

enum class MarketSignal {
    BUY,
    ACCUMULATE,
    HOLD,
    WATCH
}

@Immutable
data class PaperParagraph(
    val id: String,
    val text: String,
    val highlight: HighlightTone = HighlightTone.NONE,
    val tagLabel: String? = null
)

@Immutable
data class StoryPaperData(
    val id: String,
    val dateLabel: String,
    val title: String,
    val categoryTag: String,
    val paragraphs: List<PaperParagraph>,
    val isArabic: Boolean = false
) {
    val wordCount: Int
        get() = paragraphs.sumOf { p ->
            p.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        }

    val estimatedDurationSeconds: Int
        get() = ((wordCount / 145f) * 60f).toInt().coerceAtLeast(12)

    fun paragraphStartSeconds(index: Int): Int {
        if (index <= 0 || paragraphs.isEmpty()) return 0
        val wordsBefore = paragraphs.take(index).sumOf { p ->
            p.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        }
        val total = wordCount.coerceAtLeast(1)
        return ((wordsBefore.toFloat() / total) * estimatedDurationSeconds).toInt()
    }

    fun toPlainText(): String = buildString {
        appendLine(title)
        appendLine(dateLabel)
        appendLine()
        paragraphs.forEachIndexed { idx, p ->
            append(p.text.trim())
            if (idx < paragraphs.lastIndex) {
                appendLine()
                appendLine()
            }
        }
    }
}

@Immutable
data class ThinkingNotes(
    val summaryLine: String,
    val durationSeconds: Float,
    val steps: List<String>
)

@Immutable
data class GeneratedFileAttachment(
    val id: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val sizeLabel: String,
    val badgeLabel: String,
    val content: String = "",
    val isZipArchive: Boolean = false,
    val zipEntries: Map<String, String> = emptyMap()
)

@Immutable
data class GeneratedImagePreview(
    val id: String,
    val prompt: String,
    val title: String,
    val styleTag: String,
    val aspectLabel: String = "4:3",
    val paletteIndex: Int = 0,
    val drawableKey: String? = null,
    val localFilePath: String? = null
)

@Immutable
data class MarketChartPoint(
    val label: String,
    val price: Double
)

@Immutable
data class MarketChartData(
    val symbol: String,
    val companyName: String,
    val region: MarketRegion,
    val exchangeLabel: String,
    val currency: String,
    val currentPrice: Double,
    val changeAmount: Double,
    val changePercent: Double,
    val volumeLabel: String,
    val highRange: Double,
    val lowRange: Double,
    val marketCapLabel: String,
    val timeframe: String,
    val points: List<MarketChartPoint>,
    val signal: MarketSignal,
    val signalHeadline: String,
    val signalRationale: String,
    val peerTickers: List<String>,
    val isLive: Boolean,
    val isArabic: Boolean,
    val lastUpdatedLabel: String
)

@Immutable
data class DevFileItem(
    val path: String,
    val language: String,
    val content: String
)

@Immutable
data class DevAgentProject(
    val id: String,
    val projectName: String,
    val stackLabel: String,
    val summary: String,
    val progressPercent: Int,
    val completedSteps: Int,
    val totalSteps: Int,
    val activeStage: String,
    val cliCommand: String,
    val apiSnippet: String,
    val promptNote: String,
    val files: List<DevFileItem>,
    val selectedFilePath: String,
    val runLogs: List<String>,
    val editSteps: List<String> = emptyList(),
    val touchedFilePaths: List<String> = emptyList(),
    val isArabic: Boolean = false,
    val driveFolderId: String? = null,
    val driveFolderUrl: String? = null,
    val colabNotebookFileId: String? = null,
    val colabUrl: String? = null,
    val lastExecutionOutput: String? = null,
    val lastExecutionError: String? = null,
    val lastExecutedAtMillis: Long? = null,
    val runtimeSpecLabel: String? = null
)

@Immutable
data class ShoppingOffer(
    val id: String,
    val title: String,
    val retailer: String,
    val priceUsd: Double,
    val originalPriceUsd: Double? = null,
    val rating: Float,
    val reviewCount: Int,
    val shippingLabel: String,
    val badge: String? = null,
    val externalUrl: String,
    val accountRequired: Boolean = true,
    val frontImageKey: String = "",
    val backImageKey: String? = null,
    val colorLabel: String = "",
    val sizes: List<String> = listOf("XS", "S", "M", "L", "XL")
)

@Immutable
data class ShoppingResultsData(
    val query: String,
    val cliSearchFlag: String,
    val currency: String = "USD",
    val summary: String,
    val offers: List<ShoppingOffer>,
    val isArabic: Boolean = false
)

@Immutable
data class SellerListingData(
    val id: String,
    val storeName: String,
    val platform: String,
    val storeUrl: String,
    val productName: String,
    val description: String,
    val supplierCostUsd: Double,
    val retailPriceUsd: Double,
    val supplierName: String,
    val supplierUrl: String,
    val frontImageKey: String = "",
    val backImageKey: String? = null,
    val tags: List<String> = emptyList(),
    val isPublished: Boolean = false,
    val isArabic: Boolean = false
) {
    val profitUsd: Double get() = (retailPriceUsd - supplierCostUsd).coerceAtLeast(0.0)
    val marginPercent: Int
        get() = if (retailPriceUsd <= 0.0) 0 else ((profitUsd / retailPriceUsd) * 100.0).toInt()
}

@Immutable
data class WishlistItem(
    val offerId: String,
    val title: String,
    val retailer: String,
    val priceUsd: Double,
    val externalUrl: String,
    val selectedSize: String,
    val imageKey: String,
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Immutable
data class ParentalControlsConfig(
    val enabled: Boolean = false,
    val safetyLevel: SafetyLevel = SafetyLevel.BALANCED,
    val bindingRules: List<String> = listOf(
        "Use age-appropriate, encouraging explanations",
        "Block mature, violent, or unsafe instructions",
        "Disable shopping checkout actions for kids"
    ),
    val sendParentNotes: Boolean = false,
    val parentEmail: String = ""
)

@Immutable
data class TrainingDataPrefs(
    val shareTextChats: Boolean = false,
    val shareVoiceChats: Boolean = false,
    val shareCodeSnippets: Boolean = false,
    val shareUploadedFiles: Boolean = false,
    val shareShoppingSignals: Boolean = false
)

@Immutable
data class AdsPreferences(
    val personalizedAds: Boolean = false,
    val sponsoredOffers: Boolean = true
)

@Immutable
data class AccountProfile(
    val displayName: String = "Local Guest",
    val email: String = "",
    val photoUrl: String = "",
    val lastNameChangedMillis: Long = 0L
) {
    fun canChangeName(nowMillis: Long = System.currentTimeMillis()): Boolean =
        lastNameChangedMillis <= 0L || (nowMillis - lastNameChangedMillis) >= NAME_CHANGE_COOLDOWN_MS

    fun remainingCooldownDays(nowMillis: Long = System.currentTimeMillis()): Int {
        if (lastNameChangedMillis <= 0L) return 0
        val remaining = NAME_CHANGE_COOLDOWN_MS - (nowMillis - lastNameChangedMillis)
        if (remaining <= 0L) return 0
        return ((remaining + 86_399_999L) / 86_400_000L).toInt()
    }

    fun nextEligibleChangeMillis(): Long =
        if (lastNameChangedMillis <= 0L) 0L else lastNameChangedMillis + NAME_CHANGE_COOLDOWN_MS

    companion object {
        private val GOOGLE_SIZE_SUFFIX = Regex("=s\\d+(-c)?$")

        /** Accepts only HTTPS URLs and upgrades small Google profile thumbnails to s256 for sharp rendering. */
        fun normalizePhotoUrl(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return ""
            return if (trimmed.contains("googleusercontent.com", ignoreCase = true)) {
                if (GOOGLE_SIZE_SUFFIX.containsMatchIn(trimmed)) {
                    trimmed.replace(GOOGLE_SIZE_SUFFIX, "=s256-c")
                } else {
                    trimmed
                }
            } else {
                trimmed
            }
        }
    }
}

@Immutable
data class UsageStats(
    val messagesToday: Int = 0,
    val researchToday: Int = 0,
    val devBuildsToday: Int = 0,
    val voiceMinutesToday: Int = 0,
    val imagesToday: Int = 0,
    val streakDays: Int = 1
)

@Immutable
data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val headerTitle: String? = null,
    val imageUri: String? = null,
    val imageUris: List<String> = emptyList(),
    val attachedFiles: List<AttachedUserFile> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val isPreviewPlaceholder: Boolean = false,
    val isArabicReply: Boolean = false,
    val detectedLanguages: List<String> = emptyList(),
    val wasThinkingMode: Boolean = false,
    val thinkingNotes: ThinkingNotes? = null,
    val feedback: MessageFeedback = MessageFeedback.NONE,
    val replyMode: ReplyMode = ReplyMode.CHAT,
    val storyPaper: StoryPaperData? = null,
    val marketChart: MarketChartData? = null,
    val devProject: DevAgentProject? = null,
    val liveEditingStep: String? = null,
    val completedEditSteps: List<String> = emptyList(),
    val generatedImage: GeneratedImagePreview? = null,
    val generatedFiles: List<GeneratedFileAttachment> = emptyList(),
    val shoppingResults: ShoppingResultsData? = null,
    val sellerListing: SellerListingData? = null,
    val knowledgePanel: KnowledgePanelData? = null,
    val gmailInboxWidget: GmailInboxWidgetData? = null,
    val webSources: List<com.example.browser.models.WebSource> = emptyList(),
    val isFailed: Boolean = false
) {
    val allImageUris: List<String>
        get() = when {
            imageUris.isNotEmpty() -> imageUris
            imageUri != null -> listOf(imageUri)
            else -> emptyList()
        }
}

@Immutable
data class ChatSession(
    val id: String,
    val title: String,
    val messages: List<ChatMessage> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val isGhost: Boolean = false,
    val activeConnectorIds: Set<String> = emptySet()
) {
    val detectedLanguages: List<String>
        get() = messages.flatMap { it.detectedLanguages }.distinct()
}

@Immutable
data class DunePreferences(
    val autoReadVoiceReplies: Boolean = true,
    val autoSendDictation: Boolean = false,
    val dontShareVoiceConversations: Boolean = true,
    val voicePreset: VoicePreset = VoicePreset.WARM,
    val voicePace: VoicePace = VoicePace.NORMAL,
    val selectedSystemVoiceName: String = "",
    val voiceLanguageAuto: Boolean = true,
    val voiceLanguage: AppLanguage = AppLanguage.ENGLISH,
    val dictationLanguageAuto: Boolean = true,
    val dictationLanguage: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.PURE_WHITE,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val englishFont: EnglishFontStyle = EnglishFontStyle.DEFAULT,
    val arabicFont: ArabicFontStyle = ArabicFontStyle.DEFAULT,
    val fontScale: Float = 1f,
    val plan: SubscriptionPlan = SubscriptionPlan.FREE,
    val parental: ParentalControlsConfig = ParentalControlsConfig(),
    val trainingData: TrainingDataPrefs = TrainingDataPrefs(),
    val ads: AdsPreferences = AdsPreferences(),
    val account: AccountProfile = AccountProfile(),
    val usage: UsageStats = UsageStats(),
    val connectedStoreName: String = "",
    val connectedStorePlatform: String = "Shopify",
    val connectedStoreUrl: String = "",
    val analyticsConsent: Boolean = false
) {
    fun resolvedVoiceLanguage(): AppLanguage = if (voiceLanguageAuto) language else voiceLanguage
    fun resolvedDictationLanguage(): AppLanguage = if (dictationLanguageAuto) language else dictationLanguage
}

sealed interface VoiceSessionState {
    data object Idle : VoiceSessionState
    data class Listening(
        val partialText: String = "",
        val amplitude: Float = 0f
    ) : VoiceSessionState
    data class Processing(val partialText: String = "") : VoiceSessionState
    data class Speaking(val text: String) : VoiceSessionState
    data class Error(val message: String) : VoiceSessionState
}

@Immutable
data class SystemVoiceOption(
    val name: String,
    val label: String,
    val localeTag: String
)

@Immutable
data class ChatUiState(
    val sessions: List<ChatSession> = emptyList(),
    val activeSessionId: String? = null,
    val ghostMessages: List<ChatMessage> = emptyList(),
    val isGhostMode: Boolean = false,
    val isThinkingEnabled: Boolean = false,
    val isAgentModeEnabled: Boolean = false,
    val isCreateImageMode: Boolean = false,
    val replyMode: ReplyMode = ReplyMode.CHAT,
    val draftConnectorIds: Set<String> = emptySet(),
    val verseSeed: Int = 0,
    val inputText: String = "",
    val pendingImageUri: String? = null,
    val pendingImageUris: List<String> = emptyList(),
    val pendingFiles: List<AttachedUserFile> = emptyList(),
    val isGenerating: Boolean = false,
    val streamingMessageId: String? = null,
    val isRefreshingMarketMessageId: String? = null,
    val speakingMessageId: String? = null,
    val playingPaperMessageId: String? = null,
    val playingParagraphIndex: Int = -1,
    val isDictatingInline: Boolean = false,
    val isVoiceModeOpen: Boolean = false,
    val voiceState: VoiceSessionState = VoiceSessionState.Idle,
    val availableSystemVoices: List<SystemVoiceOption> = emptyList(),
    val isSettingsSheetOpen: Boolean = false,
    val isAccountSheetOpen: Boolean = false,
    val isArtifactsSheetOpen: Boolean = false,
    val isAiTaskSheetOpen: Boolean = false,
    val isConnectorsPopoverOpen: Boolean = false,
    val isConnectorsHubOpen: Boolean = false,
    val transferSessionId: String? = null,
    val openPaperMessageId: String? = null,
    val openDevMessageId: String? = null,
    val wishlist: List<WishlistItem> = emptyList(),
    val selectedArtifact: ArtifactCategory? = null,
    val drawerSearchQuery: String = "",
    val previewImageUri: String? = null,
    val previewGeneratedImage: GeneratedImagePreview? = null,
    val preferences: DunePreferences = DunePreferences(),
    val hasLoadedPreferences: Boolean = false,
    val statusBannerMessage: String? = null,
    val isGoogleWorkspaceAuthorized: Boolean = false,
    val isSyncingDriveMessageId: String? = null,
    val isRunningColabMessageId: String? = null,
    val colabAccelerator: String = "CPU",
    val pendingConsentId: String? = null,
    val pendingConsentIntentSender: android.content.IntentSender? = null,
    val pendingConnectorConfirmation: com.example.data.PendingConnectorConfirmationUi? = null,
    val pendingPermissionRequest: com.example.data.PendingPermissionRequestUi? = null,
    val osLocationPermissionRequestId: Long = 0L,
    val osNotificationPermissionRequestId: Long = 0L,
    val openNotificationsSettingsRequestId: Long = 0L,
    val pendingConnectOffer: com.example.data.ConnectOffer? = null,
    val aiTaskState: AiTaskUiState = AiTaskUiState(),
    val connectorsState: ExternalConnectorsUiState = ExternalConnectorsUiState(),
    val browserActivity: com.example.browser.models.BrowserActivityState? = null,
    val liveProgress: LiveThinkingProgress? = null
) {
    val activeSession: ChatSession?
        get() = if (isGhostMode) null else sessions.firstOrNull { it.id == activeSessionId }

    val activeConnectorIds: Set<String>
        get() = activeSession?.activeConnectorIds ?: draftConnectorIds

    val activeConnectors: List<WorkspaceConnector>
        get() = WorkspaceConnector.entries.filter { it.id in activeConnectorIds }

    val activeMessages: List<ChatMessage>
        get() = if (isGhostMode) {
            ghostMessages
        } else {
            activeSession?.messages.orEmpty()
        }

    val conversationLanguages: List<String>
        get() = activeMessages.flatMap { it.detectedLanguages }.distinct()

    val openPaperMessage: ChatMessage?
        get() = openPaperMessageId?.let { id -> activeMessages.firstOrNull { it.id == id } }

    val openDevMessage: ChatMessage?
        get() = openDevMessageId?.let { id -> activeMessages.firstOrNull { it.id == id } }

    val hasMessages: Boolean
        get() = activeMessages.isNotEmpty()

    val allPendingImageUris: List<String>
        get() = when {
            pendingImageUris.isNotEmpty() -> pendingImageUris
            pendingImageUri != null -> listOf(pendingImageUri)
            else -> emptyList()
        }

    val hasPendingAttachments: Boolean
        get() = allPendingImageUris.isNotEmpty() || pendingFiles.isNotEmpty()

    val canSend: Boolean
        get() = (inputText.isNotBlank() || hasPendingAttachments) && !isGenerating
}

@Immutable
enum class LiveFileAction {
    READ,
    UNZIP,
    CREATE,
    MODIFY,
    ZIP
}

@Immutable
data class LiveFileActivity(
    val path: String,
    val action: LiveFileAction
)

@Immutable
data class LiveThinkingProgress(
    val headline: String,
    val steps: List<String> = emptyList(),
    val activeFile: LiveFileActivity? = null,
    val recentFiles: List<LiveFileActivity> = emptyList(),
    val isAgentMode: Boolean = false
)
