package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import com.example.model.GeneratedFileAttachment
import com.example.model.GeneratedImagePreview
import java.io.OutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Zero-permission file export helper using Android SAF [Uri] streams (`CreateDocument`)
 * for saving real `.zip` bundles, source files, Markdown/CSV docs, and rendered PNG previews,
 * plus conversation formatting for handing off chats to external AI assistants.
 */
object FileExportHelper {

    fun writeAttachmentToUri(
        context: Context,
        uri: Uri,
        attachment: GeneratedFileAttachment
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if (attachment.isZipArchive) {
                writeZipEntries(out, attachment.zipEntries)
            } else {
                out.write(attachment.content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } ?: error("Unable to open output stream")
    }

    fun writeZipEntries(out: OutputStream, entries: Map<String, String>) {
        ZipOutputStream(out).use { zos ->
            entries.forEach { (rawPath, content) ->
                val safePath = rawPath.trimStart('/').replace("..", "")
                if (safePath.isNotBlank()) {
                    zos.putNextEntry(ZipEntry(safePath))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            zos.finish()
        }
    }

    fun writeGeneratedImagePng(
        context: Context,
        uri: Uri,
        preview: GeneratedImagePreview
    ): Result<Unit> = runCatching {
        val bitmap = renderImagePreviewBitmap(context, preview)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                out.flush()
            } ?: error("Unable to open image output stream")
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderImagePreviewBitmap(
        context: Context,
        preview: GeneratedImagePreview
    ): Bitmap {
        val localPath = preview.localFilePath
        if (!localPath.isNullOrBlank()) {
            BitmapFactory.decodeFile(localPath)?.let { return it }
        }

        val w = 1200
        val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val palettes = listOf(
            intArrayOf(0xFF0E1117.toInt(), 0xFF2B1F16.toInt(), 0xFFFFCD8E.toInt(), 0xFFE08A6D.toInt()),
            intArrayOf(0xFF071A2F.toInt(), 0xFF143D66.toInt(), 0xFF7DD3FC.toInt(), 0xFF38BDF8.toInt()),
            intArrayOf(0xFF1A1025.toInt(), 0xFF3B1F54.toInt(), 0xFFF7C948.toInt(), 0xFFC084FC.toInt()),
            intArrayOf(0xFF0F1F18.toInt(), 0xFF1D4032.toInt(), 0xFFA7F3D0.toInt(), 0xFFFDE68A.toInt())
        )
        val p = palettes[kotlin.math.abs(preview.paletteIndex) % palettes.size]

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), p[0], p[1], Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w * 0.68f, h * 0.30f, w * 0.42f, p[2], 0x00000000, Shader.TileMode.CLAMP)
            alpha = 180
        }
        c.drawCircle(w * 0.68f, h * 0.30f, w * 0.42f, glowPaint)

        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p[2]
        }
        c.drawCircle(w * 0.68f, h * 0.30f, 110f, sunPaint)

        val dune1 = Path().apply {
            moveTo(0f, h * 0.66f)
            cubicTo(w * 0.28f, h * 0.48f, w * 0.56f, h * 0.74f, w.toFloat(), h * 0.56f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        val dune1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p[3]
            alpha = 155
        }
        c.drawPath(dune1, dune1Paint)

        val dune2 = Path().apply {
            moveTo(0f, h * 0.78f)
            cubicTo(w * 0.35f, h * 0.65f, w * 0.65f, h * 0.86f, w.toFloat(), h * 0.72f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        val dune2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p[0]
            alpha = 215
        }
        c.drawPath(dune2, dune2Paint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5F2EC.toInt()
            textSize = 42f
        }
        c.drawText(preview.title.take(46), 64f, h - 76f, titlePaint)
        return bmp
    }

    fun formatConversationMarkdown(
        title: String,
        messages: List<ChatMessage>,
        languages: List<String> = emptyList()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return buildString {
            appendLine("# $title")
            if (languages.isNotEmpty()) {
                appendLine("Languages: ${languages.joinToString(" + ")}")
            }
            appendLine("Exported from Dune · ${fmt.format(Date())}")
            appendLine()
            appendLine("---")
            appendLine()
            messages.forEach { msg ->
                val who = when (msg.role) {
                    ChatRole.USER -> "User"
                    ChatRole.ASSISTANT -> "Dune"
                }
                appendLine("### $who (${fmt.format(Date(msg.timestampMillis))})")
                if (msg.text.isNotBlank()) {
                    appendLine(msg.text.trim())
                }
                msg.marketChart?.let { m ->
                    appendLine("> Market snapshot: ${m.symbol} (${m.exchangeLabel}) — ${m.currentPrice} ${m.currency} (${String.format(Locale.US, "%+.2f%%", m.changePercent)})")
                }
                msg.devProject?.let { d ->
                    appendLine("> Developer project: ${d.projectName} (${d.stackLabel}) — ${d.files.size} files")
                }
                msg.shoppingResults?.let { s ->
                    appendLine("> Shopping offers for \"${s.query}\": ${s.offers.size} listings")
                }
                appendLine()
            }
        }
    }

    fun formatAllSessionsMarkdown(sessions: List<ChatSession>): String = buildString {
        appendLine("# Dune Local Conversations Export")
        appendLine("Total conversations: ${sessions.size}")
        appendLine()
        sessions.forEach { session ->
            appendLine(formatConversationMarkdown(session.title, session.messages, session.detectedLanguages))
            appendLine()
        }
    }

    fun buildAssistantHandoffUrl(provider: String, transcript: String): String {
        val compact = if (transcript.length > 1400) {
            transcript.take(1400) + "\n\n[Full transcript copied to clipboard]"
        } else {
            transcript
        }
        val encoded = URLEncoder.encode("Continue this conversation:\n\n$compact", "UTF-8")
        return when (provider) {
            "chatgpt" -> "https://chatgpt.com/?q=$encoded"
            "claude" -> "https://claude.ai/new?q=$encoded"
            "perplexity" -> "https://www.perplexity.ai/search?q=$encoded"
            "gemini" -> "https://gemini.google.com/app"
            else -> "https://chatgpt.com/?q=$encoded"
        }
    }

    fun buildParentalDigestText(sessions: List<ChatSession>, isArabic: Boolean): String {
        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)
        return buildString {
            if (isArabic) {
                appendLine("ملخص متابعة محادثات الأطفال — تطبيق Dune")
                appendLine("عدد المحادثات المسجلة: ${sessions.size}")
                appendLine()
                if (sessions.isEmpty()) {
                    appendLine("لا توجد محادثات محفوظة حتى الآن.")
                } else {
                    sessions.take(8).forEach { s ->
                        val userCount = s.messages.count { it.role == ChatRole.USER }
                        appendLine("• ${s.title} (${fmt.format(Date(s.updatedAtMillis))}) — $userCount رسالة")
                    }
                }
            } else {
                appendLine("Dune Kids Conversation Summary Digest")
                appendLine("Recorded conversations: ${sessions.size}")
                appendLine()
                if (sessions.isEmpty()) {
                    appendLine("No saved conversations yet.")
                } else {
                    sessions.take(8).forEach { s ->
                        val userCount = s.messages.count { it.role == ChatRole.USER }
                        appendLine("• ${s.title} (${fmt.format(Date(s.updatedAtMillis))}) — $userCount prompts")
                    }
                }
            }
        }
    }
}
