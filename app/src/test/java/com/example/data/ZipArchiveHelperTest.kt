package com.example.data

import com.example.model.ReplyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveHelperTest {

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, data) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun sanitizeZipPath_blocksTraversalAndNormalizesSlashes() {
        assertNull(ZipArchiveHelper.sanitizeZipPath("../secret.txt"))
        assertNull(ZipArchiveHelper.sanitizeZipPath("src/../../etc/passwd"))
        assertNull(ZipArchiveHelper.sanitizeZipPath("/etc/passwd"))
        assertNull(ZipArchiveHelper.sanitizeZipPath("C:\\Windows\\System32\\cmd.exe"))
        assertNull(ZipArchiveHelper.sanitizeZipPath("bad\u0000name.kt"))
        assertEquals("src/app/Main.kt", ZipArchiveHelper.sanitizeZipPath("src\\app\\Main.kt"))
        assertEquals("README.md", ZipArchiveHelper.sanitizeZipPath("./README.md"))
    }

    @Test
    fun extractZipForAi_extractsSafeTextFilesAndEmitsProgress() {
        val bytes = buildZip(
            linkedMapOf(
                "src/main.py" to "print('hello dune')".toByteArray(Charsets.UTF_8),
                "README.md" to "# Demo".toByteArray(Charsets.UTF_8),
                "../evil.txt" to "nope".toByteArray(Charsets.UTF_8),
                "node_modules/pkg/index.js" to "skip".toByteArray(Charsets.UTF_8),
                "assets/logo.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x01)
            )
        )
        val progressEvents = mutableListOf<String>()
        val summary = ZipArchiveHelper.extractZipForAi(
            inputStream = ByteArrayInputStream(bytes),
            archiveName = "demo.zip",
            maxTextChars = 8_000,
            onProgress = { progressEvents += it }
        )

        assertTrue(progressEvents.contains("Unzipping demo.zip"))
        assertTrue(progressEvents.contains("Reading src/main.py"))
        assertTrue(progressEvents.contains("Reading README.md"))
        assertTrue(summary.fileTree.contains("src/main.py"))
        assertTrue(summary.fileTree.contains("README.md"))
        assertFalse(summary.fileTree.any { it.contains("evil.txt") })
        assertFalse(summary.fileTree.any { it.contains("node_modules") })
        assertTrue(summary.readableContents.contains("print('hello dune')"))
        assertFalse(summary.readableContents.contains("nope"))
        assertEquals(3, summary.fileCount) // src/main.py, README.md, assets/logo.png listed (binary skipped for text)
        assertTrue(summary.skippedCount >= 3)
    }

    @Test
    fun zipIntents_matchEnglishAndArabic() {
        assertTrue(ZipArchiveHelper.isZipExportRequest("give me zip file for code"))
        assertTrue(ZipArchiveHelper.isZipExportRequest("export this project as a .zip"))
        assertTrue(ZipArchiveHelper.isZipExportRequest("أعطني ملف zip للكود"))
        assertFalse(ZipArchiveHelper.isZipExportRequest("explain recursion in kotlin"))

        assertTrue(ZipArchiveHelper.isWaitingForZipRequest("wait for my zip file, unzip and read it"))
        assertTrue(ZipArchiveHelper.isWaitingForZipRequest("I'll upload a zip file in a sec"))
        assertTrue(ZipArchiveHelper.isWaitingForZipRequest("استنى ملف zip سأرسله لك"))
        assertFalse(ZipArchiveHelper.isWaitingForZipRequest("give me a zip file"))
    }

    @Test
    fun replyRouter_keepsWaitForZipInChatAndExportInDevAgent() {
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("wait for my zip file and read it"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("استنى ملف zip"))
        assertEquals(ReplyMode.DEV_AGENT, ReplyRouter.detectKeywordMode("give me zip file for code"))
    }

    @Test
    fun extractStreamingDevPaths_parsesPartialJsonDistinctly() {
        val partial = """{"projectName":"Demo","files":[{"path":"src\/App.tsx","content":"export const A=1"},{"path":"src/index.css","content":"body{}"},{"path":"src/App.tsx"""
        val paths = ZipArchiveHelper.extractStreamingDevPaths(partial)
        assertEquals(listOf("src/App.tsx", "src/index.css"), paths)
    }

    @Test
    fun extractCodeBlocksAndCreateZipAttachment_buildsRealZipPayload() {
        val markdown = """
            Here is your code:
            ```python
            # app/main.py
            print("hello")
            ```
            ```json
            {"ok": true}
            ```
        """.trimIndent()
        val entries = ZipArchiveHelper.extractCodeBlocksToZipEntries(markdown, "My Demo")
        assertTrue(entries.containsKey("app/main.py"))
        assertTrue(entries.containsKey("file_2.json"))
        assertTrue(entries.containsKey("README.md"))

        val attachment = ZipArchiveHelper.createZipAttachment("My Demo", entries)
        assertTrue(attachment.isZipArchive)
        assertNotNull(attachment.zipEntries)
        assertTrue(attachment.fileName.endsWith(".zip"))
        assertTrue(attachment.zipEntries.containsKey("app/main.py"))
    }
}
