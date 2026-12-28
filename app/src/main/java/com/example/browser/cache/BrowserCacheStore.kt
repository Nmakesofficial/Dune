package com.example.browser.cache

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.browser.models.ArticleBlock
import com.example.browser.models.ArticleBlockKind
import com.example.browser.models.PageMetadata
import com.example.browser.models.WebPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BrowserHistoryEntry(
    val url: String,
    val title: String,
    val siteName: String,
    val visitedAtMillis: Long
)

/**
 * Local SQLite cache & browsing history store (using Android's built-in [SQLiteOpenHelper]
 * to avoid adding KSP/Room compiler plugins incompatible with AGP 9.1.1 / Kotlin 2.4.21).
 *
 * Stores only public fetched pages, robots.txt entries, and browsing history locally on device.
 * Bounded in size with TTL expiry; cleared on sign-out or user request.
 */
class BrowserCacheStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val _historyFlow = MutableStateFlow<List<BrowserHistoryEntry>>(emptyList())
    val historyFlow: Flow<List<BrowserHistoryEntry>> = _historyFlow.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS page_cache (
                url TEXT PRIMARY KEY,
                payload_json TEXT NOT NULL,
                cached_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS robots_cache (
                origin TEXT PRIMARY KEY,
                body TEXT NOT NULL,
                cached_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browsing_history (
                url TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                site_name TEXT NOT NULL,
                visited_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS page_cache")
        db.execSQL("DROP TABLE IF EXISTS robots_cache")
        db.execSQL("DROP TABLE IF EXISTS browsing_history")
        onCreate(db)
    }

    suspend fun getCachedPage(url: String, ttlMillis: Long): WebPage? = withContext(Dispatchers.IO) {
        runCatching {
            val db = readableDatabase
            db.rawQuery(
                "SELECT payload_json, cached_at FROM page_cache WHERE url = ? LIMIT 1",
                arrayOf(url)
            ).use { c ->
                if (!c.moveToFirst()) return@withContext null
                val cachedAt = c.getLong(1)
                if (System.currentTimeMillis() - cachedAt > ttlMillis) {
                    return@withContext null
                }
                pageFromJson(c.getString(0))?.copy(fromCache = true)
            }
        }.getOrNull()
    }

    suspend fun putCachedPage(page: WebPage) = withContext(Dispatchers.IO) {
        runCatching {
            val db = writableDatabase
            val values = ContentValues().apply {
                put("url", page.url)
                put("payload_json", pageToJson(page))
                put("cached_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("page_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.execSQL(
                "DELETE FROM page_cache WHERE url NOT IN (SELECT url FROM page_cache ORDER BY cached_at DESC LIMIT ?)",
                arrayOf(MAX_CACHED_PAGES.toString())
            )
        }
        Unit
    }

    suspend fun getRobotsTxt(origin: String, ttlMillis: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            readableDatabase.rawQuery(
                "SELECT body, cached_at FROM robots_cache WHERE origin = ? LIMIT 1",
                arrayOf(origin)
            ).use { c ->
                if (!c.moveToFirst()) return@withContext null
                if (System.currentTimeMillis() - c.getLong(1) > ttlMillis) return@withContext null
                c.getString(0)
            }
        }.getOrNull()
    }

    suspend fun putRobotsTxt(origin: String, body: String) = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply {
                put("origin", origin)
                put("body", body.take(64_000))
                put("cached_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("robots_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        Unit
    }

    suspend fun recordHistory(url: String, title: String, siteName: String) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val db = writableDatabase
            val values = ContentValues().apply {
                put("url", url)
                put("title", title.take(180))
                put("site_name", siteName.take(100))
                put("visited_at", now)
            }
            db.insertWithOnConflict("browsing_history", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            db.execSQL(
                "DELETE FROM browsing_history WHERE url NOT IN (SELECT url FROM browsing_history ORDER BY visited_at DESC LIMIT ?)",
                arrayOf(MAX_HISTORY_ITEMS.toString())
            )
            _historyFlow.value = queryHistoryLocked(db)
        }
        Unit
    }

    suspend fun loadHistory(): List<BrowserHistoryEntry> = withContext(Dispatchers.IO) {
        val list = runCatching { queryHistoryLocked(readableDatabase) }.getOrDefault(emptyList())
        _historyFlow.value = list
        list
    }

    suspend fun deleteHistoryItem(url: String) = withContext(Dispatchers.IO) {
        runCatching {
            val db = writableDatabase
            db.delete("browsing_history", "url = ?", arrayOf(url))
            _historyFlow.value = queryHistoryLocked(db)
        }
        Unit
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        runCatching {
            writableDatabase.delete("browsing_history", null, null)
            _historyFlow.value = emptyList()
        }
        Unit
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching {
            val db = writableDatabase
            db.delete("page_cache", null, null)
            db.delete("robots_cache", null, null)
            db.delete("browsing_history", null, null)
            _historyFlow.value = emptyList()
        }
        Unit
    }

    private fun queryHistoryLocked(db: SQLiteDatabase): List<BrowserHistoryEntry> {
        val out = mutableListOf<BrowserHistoryEntry>()
        db.rawQuery(
            "SELECT url, title, site_name, visited_at FROM browsing_history ORDER BY visited_at DESC LIMIT ?",
            arrayOf(MAX_HISTORY_ITEMS.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    BrowserHistoryEntry(
                        url = c.getString(0),
                        title = c.getString(1),
                        siteName = c.getString(2),
                        visitedAtMillis = c.getLong(3)
                    )
                )
            }
        }
        return out
    }

    private fun pageToJson(page: WebPage): String {
        val meta = JSONObject()
            .put("title", page.metadata.title)
            .put("canonical", page.metadata.canonicalUrl)
            .put("site", page.metadata.siteName)
            .put("desc", page.metadata.description ?: JSONObject.NULL)
            .put("author", page.metadata.author ?: JSONObject.NULL)
            .put("pub", page.metadata.publishedDate ?: JSONObject.NULL)
            .put("mod", page.metadata.modifiedDate ?: JSONObject.NULL)
            .put("lang", page.metadata.language ?: JSONObject.NULL)
            .put("ct", page.metadata.contentType)
        val blocksArr = JSONArray()
        page.blocks.forEach { b ->
            blocksArr.put(
                JSONObject()
                    .put("k", b.kind.name)
                    .put("t", b.text)
                    .put("l", b.level)
            )
        }
        return JSONObject()
            .put("url", page.url)
            .put("finalUrl", page.finalUrl)
            .put("meta", meta)
            .put("blocks", blocksArr)
            .put("text", page.readableText)
            .put("words", page.wordCount)
            .put("next", page.nextPageUrl ?: JSONObject.NULL)
            .put("trunc", page.truncated)
            .put("ts", page.retrievedAtMillis)
            .toString()
    }

    private fun pageFromJson(raw: String): WebPage? = runCatching {
        val o = JSONObject(raw)
        val m = o.getJSONObject("meta")
        val metadata = PageMetadata(
            title = m.optString("title"),
            canonicalUrl = m.optString("canonical"),
            siteName = m.optString("site"),
            description = if (m.isNull("desc")) null else m.optString("desc"),
            author = if (m.isNull("author")) null else m.optString("author"),
            publishedDate = if (m.isNull("pub")) null else m.optString("pub"),
            modifiedDate = if (m.isNull("mod")) null else m.optString("mod"),
            language = if (m.isNull("lang")) null else m.optString("lang"),
            contentType = m.optString("ct", "text/html")
        )
        val blocksArr = o.optJSONArray("blocks")
        val blocks = buildList {
            if (blocksArr != null) {
                for (i in 0 until blocksArr.length()) {
                    val b = blocksArr.optJSONObject(i) ?: continue
                    val kind = runCatching { ArticleBlockKind.valueOf(b.optString("k")) }
                        .getOrDefault(ArticleBlockKind.PARAGRAPH)
                    add(ArticleBlock(kind, b.optString("t"), b.optInt("l", 0)))
                }
            }
        }
        WebPage(
            url = o.getString("url"),
            finalUrl = o.getString("finalUrl"),
            metadata = metadata,
            blocks = blocks,
            readableText = o.optString("text"),
            wordCount = o.optInt("words", 0),
            nextPageUrl = if (o.isNull("next")) null else o.optString("next"),
            truncated = o.optBoolean("trunc", false),
            fromCache = true,
            retrievedAtMillis = o.optLong("ts", System.currentTimeMillis())
        )
    }.getOrNull()

    companion object {
        private const val DB_NAME = "dune_browser_cache.db"
        private const val DB_VERSION = 1
        private const val MAX_CACHED_PAGES = 60
        private const val MAX_HISTORY_ITEMS = 200
    }
}
