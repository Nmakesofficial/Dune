package com.example.browser.search

import java.util.Locale

/**
 * Lightweight language helper for multilingual web search (any language).
 * Normalizes ISO language tags provided by the AI model and detects common scripts
 * when no explicit language hint is supplied.
 */
object SearchLanguage {

    fun normalizeCode(raw: String?, fallbackText: String = ""): String {
        val cleaned = raw?.trim()?.lowercase(Locale.ROOT)
            ?.substringBefore('-')
            ?.substringBefore('_')
            ?.takeIf { it.length in 2..3 && it.all { ch -> ch in 'a'..'z' } }
        if (cleaned != null) return cleaned
        return detectScriptLanguage(fallbackText)
    }

    fun detectScriptLanguage(text: String): String {
        var ar = 0
        var cyrillic = 0
        var cjk = 0
        var hangul = 0
        var hiraganaKatakana = 0
        var devanagari = 0
        var greek = 0
        var hebrew = 0
        var thai = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF -> ar++
                in 0x0400..0x04FF -> cyrillic++
                in 0x3040..0x30FF -> hiraganaKatakana++
                in 0xAC00..0xD7AF -> hangul++
                in 0x4E00..0x9FFF -> cjk++
                in 0x0900..0x097F -> devanagari++
                in 0x0370..0x03FF -> greek++
                in 0x0590..0x05FF -> hebrew++
                in 0x0E00..0x0E7F -> thai++
            }
        }
        return when {
            ar > 0 -> "ar"
            hiraganaKatakana > 0 -> "ja"
            hangul > 0 -> "ko"
            cjk > 0 -> "zh"
            cyrillic > 0 -> "ru"
            devanagari > 0 -> "hi"
            greek > 0 -> "el"
            hebrew > 0 -> "he"
            thai > 0 -> "th"
            else -> "en"
        }
    }

    fun acceptLanguageHeader(langCode: String): String {
        val code = normalizeCode(langCode)
        return if (code == "en") "en-US,en;q=0.9,*;q=0.4"
        else "$code,en-US;q=0.7,en;q=0.6,*;q=0.3"
    }

    fun duckDuckGoRegion(langCode: String): String = when (normalizeCode(langCode)) {
        "ar" -> "xa-ar"
        "fr" -> "fr-fr"
        "es" -> "es-es"
        "de" -> "de-de"
        "it" -> "it-it"
        "pt" -> "br-pt"
        "ja" -> "jp-jp"
        "ko" -> "kr-kr"
        "zh" -> "cn-zh"
        "ru" -> "ru-ru"
        "tr" -> "tr-tr"
        "hi" -> "in-en"
        "nl" -> "nl-nl"
        "pl" -> "pl-pl"
        else -> "wt-wt"
    }

    fun googleNewsLocale(langCode: String): Triple<String, String, String> = when (normalizeCode(langCode)) {
        "ar" -> Triple("ar", "SA", "SA:ar")
        "fr" -> Triple("fr", "FR", "FR:fr")
        "es" -> Triple("es", "ES", "ES:es")
        "de" -> Triple("de", "DE", "DE:de")
        "it" -> Triple("it", "IT", "IT:it")
        "pt" -> Triple("pt-BR", "BR", "BR:pt-419")
        "ja" -> Triple("ja", "JP", "JP:ja")
        "ko" -> Triple("ko", "KR", "KR:ko")
        "zh" -> Triple("zh-CN", "CN", "CN:zh-Hans")
        "ru" -> Triple("ru", "RU", "RU:ru")
        "tr" -> Triple("tr", "TR", "TR:tr")
        "hi" -> Triple("hi", "IN", "IN:hi")
        "nl" -> Triple("nl", "NL", "NL:nl")
        "pl" -> Triple("pl", "PL", "PL:pl")
        else -> Triple("en-US", "US", "US:en")
    }

    fun bingMarket(langCode: String): String = when (normalizeCode(langCode)) {
        "ar" -> "ar-XA"
        "fr" -> "fr-FR"
        "es" -> "es-ES"
        "de" -> "de-DE"
        "it" -> "it-IT"
        "pt" -> "pt-BR"
        "ja" -> "ja-JP"
        "ko" -> "ko-KR"
        "zh" -> "zh-CN"
        "ru" -> "ru-RU"
        "tr" -> "tr-TR"
        "hi" -> "en-IN"
        "nl" -> "nl-NL"
        "pl" -> "pl-PL"
        else -> "en-US"
    }
}
