package com.example.memory

import androidx.compose.runtime.Immutable

enum class MemoryCategory(
    val labelEn: String,
    val labelAr: String
) {
    PROJECT("Project", "مشروع"),
    NAME("Name", "اسم"),
    PREFERENCE("Preference", "تفضيل"),
    GOAL("Goal", "هدف"),
    FACT("Important", "معلومة مهمة")
}

@Immutable
data class AiMemoryItem(
    val id: String,
    val text: String,
    val category: MemoryCategory = MemoryCategory.FACT,
    val importance: Int = 2, // 1=normal, 2=important, 3=critical
    val sourceSessionId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Immutable
data class AiMemoryState(
    val enabled: Boolean = true,
    val items: List<AiMemoryItem> = emptyList(),
    val totalBytes: Int = 0
) {
    val maxItems: Int get() = AiMemoryLimits.MAX_ITEMS
    val maxBytes: Int get() = AiMemoryLimits.MAX_TOTAL_BYTES
}

object AiMemoryLimits {
    const val MAX_ITEMS = 40
    const val MAX_ITEM_CHARS = 180
    const val MAX_TOTAL_BYTES = 12_288 // 12 KB compact cap per account
    const val MAX_PROMPT_CONTEXT_CHARS = 2_000
}

@Immutable
data class ConversationSearchMatch(
    val sessionId: String,
    val title: String,
    val updatedAtMillis: Long,
    val score: Double,
    val matchedTerms: List<String>,
    val summary: String,
    val continuationExcerpt: String
)
