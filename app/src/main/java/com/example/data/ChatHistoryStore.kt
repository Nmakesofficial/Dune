package com.example.data

import android.content.Context
import com.example.model.AttachedUserFile
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import com.example.model.GeneratedImagePreview
import com.example.model.HighlightTone
import com.example.model.MessageFeedback
import com.example.model.PaperParagraph
import com.example.model.ReplyMode
import com.example.model.StoryPaperData
import com.example.model.ThinkingNotes
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Durable, per-account chat history.
 *
 * Every Firebase user gets their own file (`files/chat_history/<hash of uid>.json`), so:
 * - chats survive sign-out, app restarts and process death;
 * - signing into another account never shows the previous account's chats.
 *
 * Ghost (temporary) chats are never written. Rich cards that are expensive to rebuild
 * (dev projects, market charts, shopping/knowledge cards) are not persisted;
 * their reply text, thinking notes, story papers and generated-image previews are.
 */
class ChatHistoryStore(context: Context) {

    private val dir = File(context.applicationContext.filesDir, DIR_NAME)

    suspend fun load(uid: String): List<ChatSession> = withContext(Dispatchers.IO) {
        val file = fileFor(uid)
        if (!file.exists()) return@withContext emptyList()
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("sessions") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { runCatching { sessionFromJson(it) }.getOrNull() }?.let(::add)
                }
            }.sortedByDescending { it.updatedAtMillis }
        } catch (e: Exception) {
            AppLog.w(TAG, "Could not read saved chats: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    suspend fun save(uid: String, sessions: List<ChatSession>) = withContext(Dispatchers.IO) {
        try {
            val persistable = sessions.filter { !it.isGhost && it.messages.isNotEmpty() }
            if (persistable.isEmpty()) {
                fileFor(uid).delete()
                return@withContext
            }
            dir.mkdirs()
            val root = JSONObject().put("version", 1).put(
                "sessions",
                JSONArray().also { arr -> persistable.forEach { arr.put(sessionToJson(it)) } }
            )
            val target = fileFor(uid)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Could not save chats: ${e.javaClass.simpleName}")
        }
    }

    suspend fun clear(uid: String) = withContext(Dispatchers.IO) {
        runCatching { fileFor(uid).delete() }
        Unit
    }

    private fun fileFor(uid: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }.take(40)
        return File(dir, "$name.json")
    }

    // ---- JSON mapping -------------------------------------------------------------------------

    private fun sessionToJson(s: ChatSession): JSONObject = JSONObject()
        .put("id", s.id)
        .put("title", s.title)
        .put("updatedAt", s.updatedAtMillis)
        .put("connectors", JSONArray(s.activeConnectorIds.toList()))
        .put("messages", JSONArray().also { arr ->
            s.messages.filterNot { it.shouldSkipWhenSaving() }.forEach { arr.put(messageToJson(it)) }
        })

    private fun ChatMessage.shouldSkipWhenSaving(): Boolean =
        role == ChatRole.ASSISTANT &&
            text.isBlank() &&
            storyPaper == null &&
            generatedImage == null &&
            generatedFiles.isEmpty()

    private fun sessionFromJson(o: JSONObject): ChatSession {
        val msgs = o.optJSONArray("messages")
        val messages = buildList {
            if (msgs != null) for (i in 0 until msgs.length()) {
                msgs.optJSONObject(i)?.let { runCatching { messageFromJson(it) }.getOrNull() }?.let(::add)
            }
        }
        return ChatSession(
            id = o.getString("id"),
            title = o.optString("title"),
            messages = messages,
            updatedAtMillis = o.optLong("updatedAt", System.currentTimeMillis()),
            isGhost = false,
            activeConnectorIds = o.optJSONArray("connectors").toStrings().toSet()
        )
    }

    private fun messageToJson(m: ChatMessage): JSONObject {
        val o = JSONObject()
            .put("id", m.id)
            .put("role", m.role.name)
            .put("text", m.text)
            .put("ts", m.timestampMillis)
            .put("ar", m.isArabicReply)
            .put("placeholder", m.isPreviewPlaceholder)
            .put("thinking", m.wasThinkingMode)
            .put("feedback", m.feedback.name)
            .put("mode", m.replyMode.name)
            .put("failed", m.isFailed)
            .put("langs", JSONArray(m.detectedLanguages))
            .put("images", JSONArray(m.allImageUris))
            .put("steps", JSONArray(m.completedEditSteps))
        m.headerTitle?.let { o.put("header", it) }
        if (m.attachedFiles.isNotEmpty()) {
            o.put("files", JSONArray().also { arr ->
                m.attachedFiles.forEach { f ->
                    arr.put(
                        JSONObject().put("uri", f.uri).put("name", f.displayName).put("mime", f.mimeType)
                            .put("size", f.sizeBytes).put("ext", f.extensionLabel)
                    )
                }
            })
        }
        m.thinkingNotes?.let { n ->
            o.put(
                "notes",
                JSONObject().put("summary", n.summaryLine).put("secs", n.durationSeconds.toDouble())
                    .put("steps", JSONArray(n.steps))
            )
        }
        m.storyPaper?.let { p ->
            o.put(
                "story",
                JSONObject().put("id", p.id).put("date", p.dateLabel).put("title", p.title)
                    .put("tag", p.categoryTag).put("ar", p.isArabic)
                    .put("paras", JSONArray().also { arr ->
                        p.paragraphs.forEach { pp ->
                            arr.put(
                                JSONObject().put("id", pp.id).put("text", pp.text)
                                    .put("hl", pp.highlight.name).put("tag", pp.tagLabel ?: JSONObject.NULL)
                            )
                        }
                    })
            )
        }
        m.generatedImage?.let { g ->
            o.put(
                "image",
                JSONObject().put("id", g.id).put("prompt", g.prompt).put("title", g.title)
                    .put("style", g.styleTag).put("aspect", g.aspectLabel).put("palette", g.paletteIndex)
                    .put("drawable", g.drawableKey ?: JSONObject.NULL)
                    .put("path", g.localFilePath ?: JSONObject.NULL)
            )
        }
        if (m.webSources.isNotEmpty()) {
            o.put("sources", JSONArray().also { arr ->
                m.webSources.forEach { s ->
                    arr.put(
                        JSONObject()
                            .put("idx", s.index)
                            .put("title", s.title)
                            .put("url", s.url)
                            .put("site", s.siteName)
                            .put("excerpt", s.excerpt)
                            .put("pub", s.publishedDate ?: JSONObject.NULL)
                            .put("ts", s.retrievedAtMillis)
                            .put("prov", s.providerName)
                    )
                }
            })
        }
        return o
    }

    private fun messageFromJson(o: JSONObject): ChatMessage {
        val images = o.optJSONArray("images").toStrings()
        val files = o.optJSONArray("files")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    add(
                        AttachedUserFile(
                            uri = f.optString("uri"),
                            displayName = f.optString("name"),
                            mimeType = f.optString("mime"),
                            sizeBytes = f.optLong("size", -1L),
                            extensionLabel = f.optString("ext", "FILE")
                        )
                    )
                }
            }
        }.orEmpty()
        val notes = o.optJSONObject("notes")?.let {
            ThinkingNotes(
                summaryLine = it.optString("summary"),
                durationSeconds = it.optDouble("secs", 0.0).toFloat(),
                steps = it.optJSONArray("steps").toStrings()
            )
        }
        val story = o.optJSONObject("story")?.let { s ->
            val paras = s.optJSONArray("paras")
            StoryPaperData(
                id = s.optString("id"),
                dateLabel = s.optString("date"),
                title = s.optString("title"),
                categoryTag = s.optString("tag"),
                paragraphs = buildList {
                    if (paras != null) for (i in 0 until paras.length()) {
                        val p = paras.optJSONObject(i) ?: continue
                        add(
                            PaperParagraph(
                                id = p.optString("id"),
                                text = p.optString("text"),
                                highlight = enumOrDefault(p.optString("hl"), HighlightTone.NONE),
                                tagLabel = if (p.isNull("tag")) null else p.optString("tag")
                            )
                        )
                    }
                },
                isArabic = s.optBoolean("ar")
            )
        }
        val image = o.optJSONObject("image")?.let { g ->
            GeneratedImagePreview(
                id = g.optString("id"),
                prompt = g.optString("prompt"),
                title = g.optString("title"),
                styleTag = g.optString("style"),
                aspectLabel = g.optString("aspect", "4:3"),
                paletteIndex = g.optInt("palette", 0),
                drawableKey = if (g.isNull("drawable")) null else g.optString("drawable"),
                localFilePath = if (g.isNull("path")) null else g.optString("path")
            )
        }
        val webSources = o.optJSONArray("sources")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val url = s.optString("url")
                    if (url.isBlank()) continue
                    add(
                        com.example.browser.models.WebSource(
                            index = s.optInt("idx", i + 1),
                            title = s.optString("title"),
                            url = url,
                            siteName = s.optString("site"),
                            excerpt = s.optString("excerpt"),
                            publishedDate = if (s.isNull("pub")) null else s.optString("pub"),
                            retrievedAtMillis = s.optLong("ts", 0L),
                            providerName = s.optString("prov")
                        )
                    )
                }
            }
        }.orEmpty()
        return ChatMessage(
            id = o.getString("id"),
            role = enumOrDefault(o.optString("role"), ChatRole.USER),
            text = o.optString("text"),
            headerTitle = if (o.has("header")) o.optString("header") else null,
            imageUri = images.firstOrNull(),
            imageUris = if (images.size > 1) images else emptyList(),
            attachedFiles = files,
            timestampMillis = o.optLong("ts", System.currentTimeMillis()),
            isPreviewPlaceholder = o.optBoolean("placeholder"),
            isArabicReply = o.optBoolean("ar"),
            detectedLanguages = o.optJSONArray("langs").toStrings(),
            wasThinkingMode = o.optBoolean("thinking"),
            thinkingNotes = notes,
            feedback = enumOrDefault(o.optString("feedback"), MessageFeedback.NONE),
            replyMode = enumOrDefault(o.optString("mode"), ReplyMode.CHAT),
            storyPaper = story,
            completedEditSteps = o.optJSONArray("steps").toStrings(),
            generatedImage = image,
            webSources = webSources,
            isFailed = o.optBoolean("failed")
        )
    }

    private fun JSONArray?.toStrings(): List<String> {
        if (this == null) return emptyList()
        return buildList { for (i in 0 until length()) add(optString(i)) }
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String, default: E): E =
        runCatching { enumValueOf<E>(name) }.getOrDefault(default)

    private companion object {
        const val TAG = "ChatHistory"
        const val DIR_NAME = "chat_history"
    }
}
