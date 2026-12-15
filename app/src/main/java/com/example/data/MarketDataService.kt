package com.example.data

import com.example.model.MarketChartData
import com.example.model.MarketChartPoint
import com.example.model.MarketRegion
import com.example.model.MarketSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Fetches live stock, local-market, and crypto chart series from the public Yahoo Finance
 * chart JSON API on [Dispatchers.IO]. Falls back cleanly to a clearly labeled snapshot when
 * offline or rate-limited so the UI never hangs or crashes.
 */
object MarketDataService {

    private data class TickerMeta(
        val symbol: String,
        val name: String,
        val region: MarketRegion,
        val exchange: String,
        val currency: String,
        val fallbackPrice: Double,
        val fallbackChangePct: Double,
        val marketCap: String,
        val peers: List<String>
    )

    private val knownTickers = listOf(
        TickerMeta("NVDA", "NVIDIA Corp.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 142.65, 2.84, "$3.48T", listOf("NVDA", "AAPL", "MSFT", "TSLA", "SPY")),
        TickerMeta("AAPL", "Apple Inc.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 234.12, 1.18, "$3.54T", listOf("AAPL", "MSFT", "NVDA", "AMZN", "GOOGL")),
        TickerMeta("MSFT", "Microsoft Corp.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 442.80, 0.92, "$3.29T", listOf("MSFT", "AAPL", "NVDA", "GOOGL", "AMZN")),
        TickerMeta("TSLA", "Tesla Inc.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 356.40, 3.45, "$1.14T", listOf("TSLA", "NVDA", "AAPL", "AMZN", "SPY")),
        TickerMeta("AMZN", "Amazon.com Inc.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 218.90, 1.64, "$2.30T", listOf("AMZN", "AAPL", "MSFT", "NVDA", "GOOGL")),
        TickerMeta("GOOGL", "Alphabet Inc.", MarketRegion.WALL_STREET, "NASDAQ", "USD", 184.35, 1.12, "$2.26T", listOf("GOOGL", "MSFT", "AAPL", "NVDA", "AMZN")),
        TickerMeta("SPY", "S&P 500 ETF", MarketRegion.WALL_STREET, "NYSE Arca", "USD", 604.20, 0.64, "$620B", listOf("SPY", "NVDA", "AAPL", "MSFT", "TSLA")),
        TickerMeta("2222.SR", "Saudi Aramco", MarketRegion.SAUDI, "Tadawul", "SAR", 28.45, 0.71, "6.88T SAR", listOf("2222.SR", "1120.SR", "7010.SR", "2010.SR")),
        TickerMeta("1120.SR", "Al Rajhi Bank", MarketRegion.SAUDI, "Tadawul", "SAR", 93.80, 1.42, "375B SAR", listOf("1120.SR", "2222.SR", "7010.SR", "2010.SR")),
        TickerMeta("7010.SR", "stc Group", MarketRegion.SAUDI, "Tadawul", "SAR", 41.25, 0.49, "206B SAR", listOf("7010.SR", "2222.SR", "1120.SR", "2010.SR")),
        TickerMeta("2010.SR", "SABIC", MarketRegion.SAUDI, "Tadawul", "SAR", 71.10, -0.42, "213B SAR", listOf("2010.SR", "2222.SR", "1120.SR", "7010.SR")),
        TickerMeta("EMAAR.AE", "Emaar Properties", MarketRegion.UAE, "DFM", "AED", 9.64, 1.90, "85B AED", listOf("EMAAR.AE", "AIRARABIA.AE", "2222.SR")),
        TickerMeta("AIRARABIA.AE", "Air Arabia", MarketRegion.UAE, "DFM", "AED", 2.94, 0.68, "13.7B AED", listOf("AIRARABIA.AE", "EMAAR.AE", "2222.SR")),
        TickerMeta("COMI.CA", "CIB Egypt", MarketRegion.EGYPT, "EGX", "EGP", 82.50, 1.35, "251B EGP", listOf("COMI.CA", "TMGH.CA", "2222.SR")),
        TickerMeta("TMGH.CA", "Talaat Moustafa", MarketRegion.EGYPT, "EGX", "EGP", 59.80, 2.15, "123B EGP", listOf("TMGH.CA", "COMI.CA", "EMAAR.AE")),
        TickerMeta("BTC-USD", "Bitcoin", MarketRegion.CRYPTO, "24/7 Spot", "USD", 96420.0, 2.38, "$1.91T", listOf("BTC-USD", "ETH-USD", "SOL-USD")),
        TickerMeta("ETH-USD", "Ethereum", MarketRegion.CRYPTO, "24/7 Spot", "USD", 3640.0, 1.85, "$438B", listOf("ETH-USD", "BTC-USD", "SOL-USD")),
        TickerMeta("SOL-USD", "Solana", MarketRegion.CRYPTO, "24/7 Spot", "USD", 228.50, 4.10, "$108B", listOf("SOL-USD", "BTC-USD", "ETH-USD"))
    )

    fun resolveTickerFromPrompt(prompt: String): String {
        val lower = prompt.lowercase(Locale.ROOT)
        return when {
            lower.contains("aramco") || lower.contains("أرامكو") || lower.contains("ارامكو") || lower.contains("2222") -> "2222.SR"
            lower.contains("rajhi") || lower.contains("الراجحي") || lower.contains("1120") -> "1120.SR"
            lower.contains("stc") || lower.contains("7010") || lower.contains("الاتصالات السعودية") -> "7010.SR"
            lower.contains("sabic") || lower.contains("سابك") || lower.contains("2010") -> "2010.SR"
            lower.contains("tadawul") || lower.contains("تداول") || lower.contains("السوق السعودي") || lower.contains("سعودي") -> "2222.SR"
            lower.contains("emaar") || lower.contains("إعمار") || lower.contains("اعمار") || lower.contains("دبي") || lower.contains("الإمارات") || lower.contains("dfm") -> "EMAAR.AE"
            lower.contains("air arabia") || lower.contains("العربية للطيران") -> "AIRARABIA.AE"
            lower.contains("cib") || lower.contains("التجاري الدولي") || lower.contains("البورصة المصرية") || lower.contains("مصر") || lower.contains("egx") -> "COMI.CA"
            lower.contains("talaat") || lower.contains("طلعت مصطفى") -> "TMGH.CA"
            lower.contains("bitcoin") || lower.contains("btc") || lower.contains("بيتكوين") -> "BTC-USD"
            lower.contains("ethereum") || lower.contains("eth") || lower.contains("إيثيريوم") -> "ETH-USD"
            lower.contains("solana") || lower.contains("sol") || lower.contains("سولانا") -> "SOL-USD"
            lower.contains("apple") || lower.contains("aapl") || lower.contains("أبل") || lower.contains("ابل") -> "AAPL"
            lower.contains("microsoft") || lower.contains("msft") || lower.contains("مايكروسوفت") -> "MSFT"
            lower.contains("tesla") || lower.contains("tsla") || lower.contains("تسلا") -> "TSLA"
            lower.contains("amazon") || lower.contains("amzn") || lower.contains("أمازون") -> "AMZN"
            lower.contains("google") || lower.contains("alphabet") || lower.contains("googl") || lower.contains("جوجل") -> "GOOGL"
            lower.contains("s&p") || lower.contains("spy") || lower.contains("wall street") || lower.contains("وول ستريت") -> "SPY"
            lower.contains("nvidia") || lower.contains("nvda") || lower.contains("إنفيديا") || lower.contains("انفيديا") -> "NVDA"
            else -> {
                val explicit = Regex("\\b([A-Z]{2,5}(?:\\.(?:SR|AE|CA)|-USD)?)\\b").find(prompt)?.groupValues?.get(1)
                if (explicit != null && explicit !in setOf("BUY", "SELL", "USD", "AI", "ETF", "API", "WHAT", "BEST", "LIVE", "STOCK", "CHART")) {
                    explicit
                } else {
                    "NVDA"
                }
            }
        }
    }

    suspend fun fetchMarketChart(
        symbol: String,
        timeframe: String = "1M",
        isArabic: Boolean = false
    ): MarketChartData = withContext(Dispatchers.IO) {
        val cleanSymbol = symbol.trim().uppercase(Locale.ROOT)
        val meta = knownTickers.firstOrNull { it.symbol.equals(cleanSymbol, ignoreCase = true) }
            ?: TickerMeta(
                symbol = cleanSymbol,
                name = cleanSymbol,
                region = when {
                    cleanSymbol.endsWith(".SR") -> MarketRegion.SAUDI
                    cleanSymbol.endsWith(".AE") -> MarketRegion.UAE
                    cleanSymbol.endsWith(".CA") -> MarketRegion.EGYPT
                    cleanSymbol.endsWith("-USD") -> MarketRegion.CRYPTO
                    else -> MarketRegion.WALL_STREET
                },
                exchange = if (cleanSymbol.endsWith(".SR")) "Tadawul" else "Market",
                currency = when {
                    cleanSymbol.endsWith(".SR") -> "SAR"
                    cleanSymbol.endsWith(".AE") -> "AED"
                    cleanSymbol.endsWith(".CA") -> "EGP"
                    else -> "USD"
                },
                fallbackPrice = 128.40,
                fallbackChangePct = 1.45,
                marketCap = "—",
                peers = listOf(cleanSymbol, "NVDA", "AAPL", "2222.SR", "BTC-USD").distinct()
            )

        val (rangeParam, intervalParam) = when (timeframe) {
            "1D" -> "1d" to "15m"
            "1W" -> "5d" to "1h"
            "1M" -> "1mo" to "1d"
            "6M" -> "6mo" to "1wk"
            "1Y" -> "1y" to "1wk"
            else -> "1mo" to "1d"
        }

        val live = runCatching {
            fetchYahooChart(meta, rangeParam, intervalParam, timeframe, isArabic)
        }.getOrNull()

        live ?: buildFallbackChart(meta, timeframe, isArabic)
    }

    private fun fetchYahooChart(
        meta: TickerMeta,
        rangeParam: String,
        intervalParam: String,
        timeframe: String,
        isArabic: Boolean
    ): MarketChartData? {
        val encoded = URLEncoder.encode(meta.symbol, "UTF-8")
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=$rangeParam&interval=$intervalParam")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5500
            readTimeout = 6000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) DuneApp/1.0")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
            val metaJson = result.optJSONObject("meta") ?: return null
            val timestamps = result.optJSONArray("timestamp") ?: return null
            val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return null
            val closes = quote.optJSONArray("close") ?: return null
            val volumes = quote.optJSONArray("volume")

            val labelFmt = when (timeframe) {
                "1D" -> SimpleDateFormat("HH:mm", Locale.US)
                "1W" -> SimpleDateFormat("EEE HH:mm", Locale.US)
                else -> SimpleDateFormat("MMM d", Locale.US)
            }

            val rawPoints = ArrayList<MarketChartPoint>()
            var lastVol = 0L
            for (i in 0 until minOf(timestamps.length(), closes.length())) {
                if (!closes.isNull(i)) {
                    val price = closes.optDouble(i, Double.NaN)
                    if (!price.isNaN() && price > 0.0) {
                        val ts = timestamps.optLong(i) * 1000L
                        rawPoints.add(MarketChartPoint(labelFmt.format(Date(ts)), price))
                    }
                }
                if (volumes != null && !volumes.isNull(i)) {
                    val v = volumes.optLong(i, 0L)
                    if (v > 0L) lastVol = v
                }
            }
            if (rawPoints.size < 3) return null

            val points = downsamplePoints(rawPoints, 36)
            val currentPrice = metaJson.optDouble("regularMarketPrice", points.last().price)
                .takeIf { !it.isNaN() && it > 0.0 } ?: points.last().price
            val basePrice = points.first().price
            val changeAmt = currentPrice - basePrice
            val changePct = if (basePrice > 0.0) (changeAmt / basePrice) * 100.0 else 0.0
            val currency = metaJson.optString("currency").ifBlank { meta.currency }
            val company = metaJson.optString("shortName")
                .ifBlank { metaJson.optString("longName") }
                .ifBlank { meta.name }
            val exchange = metaJson.optString("fullExchangeName")
                .ifBlank { metaJson.optString("exchangeName") }
                .ifBlank { meta.exchange }
            val high = points.maxOf { it.price }
            val low = points.minOf { it.price }
            val vol = metaJson.optLong("regularMarketVolume", lastVol)

            val (signal, headline, rationale) = computeMomentumAnalysis(
                symbol = meta.symbol,
                points = points,
                changePct = changePct,
                timeframe = timeframe,
                isArabic = isArabic
            )
            val nowLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date())

            return MarketChartData(
                symbol = meta.symbol,
                companyName = company,
                region = meta.region,
                exchangeLabel = exchange,
                currency = currency,
                currentPrice = currentPrice,
                changeAmount = changeAmt,
                changePercent = changePct,
                volumeLabel = formatCompactVolume(vol),
                highRange = high,
                lowRange = low,
                marketCapLabel = meta.marketCap,
                timeframe = timeframe,
                points = points,
                signal = signal,
                signalHeadline = headline,
                signalRationale = rationale,
                peerTickers = meta.peers,
                isLive = true,
                isArabic = isArabic,
                lastUpdatedLabel = if (isArabic) "مباشر · $nowLabel" else "Live · $nowLabel"
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun buildFallbackChart(
        meta: TickerMeta,
        timeframe: String,
        isArabic: Boolean
    ): MarketChartData {
        val count = 24
        val scale = when (timeframe) {
            "1D" -> 0.35
            "1W" -> 0.8
            "1M" -> 1.6
            "6M" -> 3.8
            else -> 6.2
        }
        val seed = abs(meta.symbol.hashCode() % 17)
        val trend = meta.fallbackChangePct * scale / 100.0
        val start = meta.fallbackPrice / (1.0 + trend)
        val points = (0 until count).map { i ->
            val t = i.toDouble() / (count - 1)
            val wave = kotlin.math.sin((i + seed) * 0.65) * 0.012 * scale.coerceAtMost(2.5) +
                kotlin.math.cos((i + seed) * 1.15) * 0.006
            val price = (start * (1.0 + trend * t + wave)).coerceAtLeast(0.1)
            val label = when (timeframe) {
                "1D" -> "${9 + (i * 7 / count)}:${if (i % 2 == 0) "00" else "30"}"
                "1W" -> "D${(i / 5) + 1}"
                else -> "P${i + 1}"
            }
            MarketChartPoint(label, price)
        }
        val last = points.last().price
        val first = points.first().price
        val delta = last - first
        val pct = if (first > 0.0) (delta / first) * 100.0 else meta.fallbackChangePct
        val (signal, headline, rationale) = computeMomentumAnalysis(
            symbol = meta.symbol,
            points = points,
            changePct = pct,
            timeframe = timeframe,
            isArabic = isArabic
        )
        return MarketChartData(
            symbol = meta.symbol,
            companyName = meta.name,
            region = meta.region,
            exchangeLabel = meta.exchange,
            currency = meta.currency,
            currentPrice = last,
            changeAmount = delta,
            changePercent = pct,
            volumeLabel = "18.4M",
            highRange = points.maxOf { it.price },
            lowRange = points.minOf { it.price },
            marketCapLabel = meta.marketCap,
            timeframe = timeframe,
            points = points,
            signal = signal,
            signalHeadline = headline,
            signalRationale = rationale,
            peerTickers = meta.peers,
            isLive = false,
            isArabic = isArabic,
            lastUpdatedLabel = if (isArabic) "لقطة مرجعية (غير متصل)" else "Offline snapshot"
        )
    }

    private fun computeMomentumAnalysis(
        symbol: String,
        points: List<MarketChartPoint>,
        changePct: Double,
        timeframe: String,
        isArabic: Boolean
    ): Triple<MarketSignal, String, String> {
        val tail = points.takeLast(minOf(6, points.size))
        val avgAll = points.map { it.price }.average()
        val avgTail = tail.map { it.price }.average()
        val aboveAvg = avgTail >= avgAll

        return when {
            changePct >= 3.0 && aboveAvg -> Triple(
                MarketSignal.BUY,
                if (isArabic) "زخم صاعد قوي" else "Strong upward momentum",
                if (isArabic) {
                    "يتداول $symbol أعلى متوسط فترة $timeframe مع زخم شرائي واضح. يُفضّل الدخول التدريجي مع إدارة المخاطر — هذا تحليل تعليمي وليس نصيحة مالية."
                } else {
                    "$symbol trades above its $timeframe moving mean with sustained upward slope. Consider staged entries rather than chasing spikes — informational only, not financial advice."
                }
            )
            changePct >= 0.6 && aboveAvg -> Triple(
                MarketSignal.ACCUMULATE,
                if (isArabic) "تجميع تدريجي إيجابي" else "Constructive accumulation",
                if (isArabic) {
                    "الأداء متماسك فوق المتوسط خلال $timeframe بتقلب معتدل. مناسب للمراقبة أو الشراء على دفعات — للأغراض المعلوماتية فقط."
                } else {
                    "Steady strength above the $timeframe average with controlled swings. Fits gradual dollar-cost averaging — informational only, not financial advice."
                }
            )
            changePct <= -2.0 -> Triple(
                MarketSignal.WATCH,
                if (isArabic) "ضغط بيعي · راقب الدعم" else "Pullback · watch support",
                if (isArabic) {
                    "سجّل $symbol تراجعاً ملحوظاً خلال $timeframe. انتظر إشارة استقرار عند القاع قبل اتخاذ قرار — للأغراض المعلوماتية فقط."
                } else {
                    "$symbol is pulling back across $timeframe. Wait for volume stabilization near range support before sizing in — informational only, not financial advice."
                }
            )
            else -> Triple(
                MarketSignal.HOLD,
                if (isArabic) "تداول عرضي متوازن" else "Balanced consolidation",
                if (isArabic) {
                    "حركة السهم قريبة من المتوسط السعري لفترة $timeframe دون اختراق حاسم. راقب المحفزات والنتائج المالية — للأغراض المعلوماتية فقط."
                } else {
                    "Price action is hugging the $timeframe average in a balanced range. Monitor volume breakout and earnings catalysts — informational only, not financial advice."
                }
            )
        }
    }

    private fun downsamplePoints(points: List<MarketChartPoint>, maxCount: Int): List<MarketChartPoint> {
        if (points.size <= maxCount) return points
        val step = (points.size - 1).toDouble() / (maxCount - 1)
        return (0 until maxCount).map { i ->
            val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
            points[idx]
        }
    }

    private fun formatCompactVolume(vol: Long): String = when {
        vol <= 0L -> "—"
        vol >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", vol / 1_000_000_000.0)
        vol >= 1_000_000L -> String.format(Locale.US, "%.1fM", vol / 1_000_000.0)
        vol >= 1_000L -> String.format(Locale.US, "%.1fK", vol / 1_000.0)
        else -> vol.toString()
    }
}
