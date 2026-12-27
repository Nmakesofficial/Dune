package com.example.data

/** Recognizes short commands such as "اربط Gmail" or "disconnect Drive". */
object ConnectorIntent {
    private val names = listOf(
        "gmail" to listOf("gmail", "جيميل", "gemini", "جيميني"),
        "drive" to listOf("drive", "درايف"),
        "docs" to listOf("docs", "دوكس", "مستندات"),
        "sheets" to listOf("sheets", "شيتس", "جداول"),
        "colab_mcp" to listOf("colab", "كولاب"),
        "maps" to listOf("maps", "خرائط"),
        "github" to listOf("github", "جيت هب"),
        "firebase" to listOf("firebase", "فايربيس")
    )
    private val off = Regex("^(من فضلك |please )?(افصل|افصلي|فك الربط|فك ربط|الغ الربط|إلغاء ربط|الغاء ربط|disconnect|unlink)(\\s|$)")
    private val on = Regex("^(من فضلك |please )?(اربط|اربطي|وصل|وصّل|ربط|connect|link)(\\s|$)")

    fun parse(raw: String): Pair<Boolean, String>? {
        val text = raw.trim().lowercase()
        if (text.length > 60) return null
        val connect = when {
            off.containsMatchIn(text) -> false
            on.containsMatchIn(text) -> true
            else -> return null
        }
        val id = names.firstOrNull { (_, words) -> words.any { it in text } }?.first ?: return null
        return connect to id
    }
}
