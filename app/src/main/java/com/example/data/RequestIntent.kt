package com.example.data

import java.util.Locale

/**
 * Spots requests too simple for Agent / Thinking. Deliberately strict: a message qualifies only
 * when every word is known, so any extra instruction goes through the normal flow.
 */
internal object RequestIntent {

    private fun words(raw: String): List<String> = raw.lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا")
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.isNotEmpty() }

    private val smallTalk = words(
        "hi hello hey thanks thank you thx good morning evening " +
            "مرحبا اهلا هلا السلام سلام عليكم ورحمة الله وبركاته شكرا لك جزيلا مشكور يعطيك العافية صباح مساء الخير النور"
    ).toSet()

    private val zipWords = words("zip مضغوط المضغوط اضغط اضغطها اضغطهم").toSet()

    private val zipFillers = words(
        "give send me a an the as it this them all my please can you i want need file files project code " +
            "download export archive in to " +
            "اعطني اعطيني عطني هات ارسل ارسلي ابغي ابي اريد بدي عايز لي ملف الملف ملفات الملفات " +
            "المشروع مشروع الكود كود كل كلها في بصيغة صيغة على شكل من فضلك لو سمحت ممكن الان فقط"
    ).toSet()

    fun isSmallTalk(raw: String): Boolean {
        val w = words(raw)
        return w.size in 1..6 && w.all { it in smallTalk }
    }

    /** "Give me the zip": package what already exists, change nothing. */
    fun isZipOnly(raw: String): Boolean {
        val w = words(raw)
        return w.any { it in zipWords } && w.all { it in zipWords || it in zipFillers }
    }
}
