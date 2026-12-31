package com.example.agent

import android.os.Build
import com.example.data.ZipArchiveHelper
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.Locale
import java.util.UUID

class WorkspaceSecurityException(message: String) : SecurityException(message)

data class ReadFileRangeResult(
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val totalLines: Int,
    val content: String,
    val truncated: Boolean
)

data class SearchCodeHit(
    val path: String,
    val lineNumber: Int,
    val lineText: String
)

data class WorkspaceEditOutcome(
    val path: String,
    val diff: AgentFileDiff
)

/**
 * Isolated per-project filesystem workspace with strict security invariants:
 * - Confines every operation strictly inside [projectDir] using canonical paths + trailing separator.
 * - Rejects `..`, absolute paths, drive prefixes, backslashes-as-traversal, null bytes, and symlinks
 *   on every existing path component (preventing symlink escape attacks).
 * - Creates atomic file writes (temp + rename) and automatic snapshots for reliable undo.
 */
class ProjectWorkspace(
    rootBaseDir: File,
    val projectId: String
) {
    val safeProjectId: String = sanitizeProjectId(projectId)
    private val baseDirCanonical: File = rootBaseDir.canonicalFile
    val projectDir: File = File(baseDirCanonical, safeProjectId).also { dir ->
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Failed to create workspace directory for '$safeProjectId'")
        }
        assertNoSymlinkChain(baseDirCanonical, dir)
    }.canonicalFile

    private val snapshotsDir: File
        get() = File(projectDir, INTERNAL_SNAPSHOTS_DIR).also { it.mkdirs() }

    private val stateFileInternal: File
        get() = File(projectDir, INTERNAL_STATE_FILE)

    init {
        val basePrefix = baseDirCanonical.path.trimEnd(File.separatorChar) + File.separator
        if (!projectDir.path.startsWith(basePrefix)) {
            throw WorkspaceSecurityException("Workspace escaped root directory.")
        }
    }

    /** Public state file path used strictly by [AgentPersistenceStore]. */
    fun internalStateFile(): File = stateFileInternal

    /** Validates a relative path and returns a confined [File], blocking traversal & symlinks. */
    fun resolveSafePath(rawRelativePath: String, allowInternal: Boolean = false): File {
        val normalized = normalizeRelativePath(rawRelativePath)
        if (!allowInternal && isInternalPath(normalized)) {
            throw WorkspaceSecurityException("Access to internal agent directory is blocked.")
        }
        val candidate = File(projectDir, normalized)
        val projectPrefix = projectDir.path.trimEnd(File.separatorChar) + File.separator

        // Walk every component from projectDir down to reject any existing symlink before canonicalizing.
        assertNoSymlinkChain(projectDir, candidate)

        val canonicalCandidate = candidate.canonicalFile
        if (!canonicalCandidate.path.startsWith(projectPrefix)) {
            throw WorkspaceSecurityException("Path '$rawRelativePath' escapes the project workspace.")
        }
        return canonicalCandidate
    }

    fun normalizeRelativePath(rawPath: String): String {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) {
            throw WorkspaceSecurityException("Path cannot be empty.")
        }
        if (trimmed.contains('\u0000')) {
            throw WorkspaceSecurityException("Path contains a null byte.")
        }
        val slash = trimmed.replace('\\', '/')
        if (slash.startsWith("/") || WINDOWS_DRIVE_REGEX.matches(slash)) {
            throw WorkspaceSecurityException("Absolute paths are not allowed: '$rawPath'.")
        }
        val segments = slash.split('/')
        val clean = mutableListOf<String>()
        for (seg in segments) {
            when {
                seg.isEmpty() || seg == "." -> continue
                seg == ".." -> throw WorkspaceSecurityException("Path traversal ('..') is not allowed: '$rawPath'.")
                else -> clean.add(seg)
            }
        }
        if (clean.isEmpty()) {
            throw WorkspaceSecurityException("Path must reference a file inside the project workspace.")
        }
        return clean.joinToString("/")
    }

    fun listFiles(directory: String = "", maxFiles: Int = 400): List<String> {
        val startDir = if (directory.trim().isEmpty() || directory.trim() == ".") {
            projectDir
        } else {
            val target = resolveSafePath(directory)
            if (!target.exists() || !target.isDirectory) return emptyList()
            target
        }
        val results = mutableListOf<String>()
        walkSafe(startDir) { file ->
            if (results.size >= maxFiles) return@walkSafe
            val rel = relativePathOf(file)
            if (!isInternalPath(rel)) {
                results.add(rel)
            }
        }
        return results.sorted()
    }

    fun exists(relativePath: String): Boolean = runCatching {
        val f = resolveSafePath(relativePath)
        f.exists() && f.isFile
    }.getOrDefault(false)

    fun readAllText(relativePath: String): String {
        val file = resolveSafePath(relativePath)
        if (!file.exists() || !file.isFile) {
            throw IOException("File not found: $relativePath")
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw IOException("File exceeds maximum readable size (${MAX_FILE_BYTES / 1024} KB): $relativePath")
        }
        return file.readText(Charsets.UTF_8)
    }

    fun readFileRange(
        relativePath: String,
        startLine: Int = 1,
        endLine: Int = 200
    ): ReadFileRangeResult {
        val norm = normalizeRelativePath(relativePath)
        val raw = readAllText(norm)
        val lines = if (raw.isEmpty()) emptyList() else raw.split('\n')
        val total = lines.size
        if (total == 0) {
            return ReadFileRangeResult(norm, 1, 0, 0, "", false)
        }
        val safeStart = startLine.coerceIn(1, total)
        val maxSpan = MAX_READ_LINES
        val requestedEnd = if (endLine <= 0) safeStart + maxSpan - 1 else endLine
        val safeEnd = requestedEnd.coerceIn(safeStart, minOf(total, safeStart + maxSpan - 1))
        val slice = lines.subList(safeStart - 1, safeEnd).mapIndexed { idx, line ->
            "${safeStart + idx}: $line"
        }.joinToString("\n")
        return ReadFileRangeResult(
            path = norm,
            startLine = safeStart,
            endLine = safeEnd,
            totalLines = total,
            content = slice,
            truncated = safeEnd < total
        )
    }

    fun createFile(
        relativePath: String,
        content: String,
        overwrite: Boolean = false
    ): WorkspaceEditOutcome {
        val norm = normalizeRelativePath(relativePath)
        val file = resolveSafePath(norm)
        if (content.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw IOException("File content exceeds maximum size (${MAX_FILE_BYTES / 1024} KB).")
        }
        val existed = file.exists() && file.isFile
        if (existed && !overwrite) {
            throw IOException("File already exists: $norm. Use edit_file or set overwrite=true.")
        }
        val previous = if (existed) file.readText(Charsets.UTF_8) else ""
        writeAtomically(file, content)
        val diff = buildUnifiedDiff(
            path = norm,
            changeType = if (existed) "EDITED" else "CREATED",
            oldContent = previous,
            newContent = content
        )
        return WorkspaceEditOutcome(norm, diff)
    }

    /**
     * Replaces [oldText] with [newText] ONLY when [oldText] matches EXACTLY ONCE in the file.
     * Prevents silent ambiguous or broken edits.
     */
    fun editFileExact(
        relativePath: String,
        oldText: String,
        newText: String
    ): WorkspaceEditOutcome {
        val norm = normalizeRelativePath(relativePath)
        if (oldText.isEmpty()) {
            throw IllegalArgumentException("old_text must not be empty.")
        }
        val file = resolveSafePath(norm)
        if (!file.exists() || !file.isFile) {
            throw IOException("File not found: $norm")
        }
        val current = file.readText(Charsets.UTF_8)
        val firstIdx = current.indexOf(oldText)
        if (firstIdx < 0) {
            throw IllegalStateException("Exact match not found in '$norm'. Read the file first and copy exact lines.")
        }
        val secondIdx = current.indexOf(oldText, firstIdx + oldText.length)
        if (secondIdx >= 0) {
            throw IllegalStateException(
                "Ambiguous edit: old_text matched multiple times in '$norm'. Provide more surrounding lines to make it unique."
            )
        }
        val updated = current.replaceRange(firstIdx, firstIdx + oldText.length, newText)
        if (updated.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw IOException("Updated file exceeds maximum size (${MAX_FILE_BYTES / 1024} KB).")
        }
        writeAtomically(file, updated)
        val diff = buildUnifiedDiff(
            path = norm,
            changeType = "EDITED",
            oldContent = current,
            newContent = updated
        )
        return WorkspaceEditOutcome(norm, diff)
    }

    fun deleteFile(relativePath: String): WorkspaceEditOutcome {
        val norm = normalizeRelativePath(relativePath)
        val file = resolveSafePath(norm)
        if (!file.exists() || !file.isFile) {
            throw IOException("File not found: $norm")
        }
        val previous = file.readText(Charsets.UTF_8)
        if (!file.delete()) {
            throw IOException("Failed to delete file: $norm")
        }
        val diff = buildUnifiedDiff(
            path = norm,
            changeType = "DELETED",
            oldContent = previous,
            newContent = ""
        )
        return WorkspaceEditOutcome(norm, diff)
    }

    fun searchCode(query: String, maxHits: Int = 50, caseSensitive: Boolean = false): List<SearchCodeHit> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val hits = mutableListOf<SearchCodeHit>()
        val files = listFiles(maxFiles = 400)
        for (rel in files) {
            if (hits.size >= maxHits) break
            val content = runCatching { readAllText(rel) }.getOrNull() ?: continue
            if (content.contains('\u0000')) continue
            val lines = content.split('\n')
            for (idx in lines.indices) {
                val line = lines[idx]
                if (line.contains(needle, ignoreCase = !caseSensitive)) {
                    hits.add(
                        SearchCodeHit(
                            path = rel,
                            lineNumber = idx + 1,
                            lineText = line.trim().take(180)
                        )
                    )
                    if (hits.size >= maxHits) break
                }
            }
        }
        return hits
    }

    /** Writes an internal context file (`SPEC.md`, `PLAN.md`, `DECISIONS.md`) cleanly. */
    fun writeSystemDoc(name: String, content: String) {
        val file = resolveSafePath(name)
        writeAtomically(file, content)
    }

    /** Creates a snapshot of all current project files (excluding internal snapshots/state). */
    fun createSnapshot(label: String): AgentSnapshotMeta {
        val id = "snap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val snapRoot = File(snapshotsDir, id)
        if (!snapRoot.mkdirs()) {
            throw IOException("Could not create snapshot directory.")
        }
        val files = listFiles(maxFiles = 500)
        for (rel in files) {
            val src = resolveSafePath(rel)
            if (!src.isFile) continue
            val dest = File(snapRoot, rel)
            dest.parentFile?.mkdirs()
            src.copyTo(dest, overwrite = true)
        }
        val meta = AgentSnapshotMeta(
            id = id,
            label = label.trim().take(100).ifBlank { "Snapshot" },
            fileCount = files.size,
            createdAtMillis = System.currentTimeMillis()
        )
        val metaJson = JSONObject()
            .put("id", meta.id)
            .put("label", meta.label)
            .put("fileCount", meta.fileCount)
            .put("createdAtMillis", meta.createdAtMillis)
        writeAtomically(File(snapRoot, SNAPSHOT_META_FILE), metaJson.toString())
        pruneOldSnapshots()
        return meta
    }

    fun listSnapshots(): List<AgentSnapshotMeta> {
        val root = snapshotsDir
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val metaFile = File(dir, SNAPSHOT_META_FILE)
            if (!metaFile.exists()) return@mapNotNull null
            runCatching {
                val o = JSONObject(metaFile.readText(Charsets.UTF_8))
                AgentSnapshotMeta(
                    id = o.optString("id", dir.name),
                    label = o.optString("label", "Snapshot"),
                    fileCount = o.optInt("fileCount", 0),
                    createdAtMillis = o.optLong("createdAtMillis", dir.lastModified())
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAtMillis }
    }

    /** Restores the workspace strictly to [snapshotId] (or the newest snapshot if null). */
    fun restoreSnapshot(snapshotId: String? = null): AgentSnapshotMeta {
        val available = listSnapshots()
        val target = if (snapshotId.isNullOrBlank()) {
            available.firstOrNull()
        } else {
            available.firstOrNull { it.id == snapshotId }
        } ?: throw IOException("No snapshot available to undo.")

        if (!SAFE_ID_REGEX.matches(target.id)) {
            throw WorkspaceSecurityException("Invalid snapshot id.")
        }
        val snapRoot = File(snapshotsDir, target.id).canonicalFile
        val snapPrefix = snapshotsDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
        if (!snapRoot.path.startsWith(snapPrefix) || !snapRoot.isDirectory) {
            throw WorkspaceSecurityException("Snapshot directory invalid.")
        }

        // Delete current non-internal files safely.
        listFiles(maxFiles = 500).forEach { rel ->
            runCatching { resolveSafePath(rel).delete() }
        }
        cleanEmptyDirs(projectDir)

        // Restore files from snapshot.
        walkSafe(snapRoot) { file ->
            if (file.name == SNAPSHOT_META_FILE && file.parentFile == snapRoot) return@walkSafe
            val rel = relativePathBetween(snapRoot, file)
            val dest = resolveSafePath(rel)
            dest.parentFile?.mkdirs()
            file.copyTo(dest, overwrite = true)
        }
        return target
    }

    fun seedFromDevFiles(files: List<DevFileItem>) {
        files.forEach { item ->
            val safe = ZipArchiveHelper.sanitizeZipPath(item.path) ?: return@forEach
            val dest = resolveSafePath(safe)
            writeAtomically(dest, item.content)
        }
    }

    fun exportAllDevFiles(): List<DevFileItem> = listFiles(maxFiles = 400).mapNotNull { rel ->
        val content = runCatching { readAllText(rel) }.getOrNull() ?: return@mapNotNull null
        DevFileItem(
            path = rel,
            language = com.example.data.GeminiSchemas.inferLanguageFromPath(rel, ""),
            content = content
        )
    }

    fun exportAsZip(archiveBaseName: String = safeProjectId): GeneratedFileAttachment {
        val entries = linkedMapOf<String, String>()
        listFiles(maxFiles = 400).forEach { rel ->
            runCatching { readAllText(rel) }.getOrNull()?.let { content ->
                entries[rel] = content
            }
        }
        return ZipArchiveHelper.createZipAttachment(archiveBaseName, entries)
    }

    private fun walkSafe(dir: File, onFile: (File) -> Unit) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (isSymlinkSafe(child)) {
                continue
            }
            if (child.isDirectory) {
                if (child.name == INTERNAL_SNAPSHOTS_DIR) continue
                walkSafe(child, onFile)
            } else if (child.isFile) {
                onFile(child)
            }
        }
    }

    private fun cleanEmptyDirs(dir: File) {
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name != INTERNAL_SNAPSHOTS_DIR && !isSymlinkSafe(child)) {
                cleanEmptyDirs(child)
                if (child.listFiles().isNullOrEmpty()) {
                    child.delete()
                }
            }
        }
    }

    private fun relativePathOf(file: File): String = relativePathBetween(projectDir, file)

    private fun relativePathBetween(root: File, file: File): String {
        val rootPath = root.canonicalPath.trimEnd(File.separatorChar) + File.separator
        val filePath = file.canonicalPath
        return if (filePath.startsWith(rootPath)) {
            filePath.removePrefix(rootPath).replace(File.separatorChar, '/')
        } else {
            throw WorkspaceSecurityException("Path escapes root directory.")
        }
    }

    private fun isInternalPath(normalizedPath: String): Boolean {
        val first = normalizedPath.substringBefore('/')
        return first == INTERNAL_SNAPSHOTS_DIR || normalizedPath == INTERNAL_STATE_FILE
    }

    private fun writeAtomically(dest: File, content: String) {
        val parent = dest.parentFile ?: throw IOException("Missing parent directory for ${dest.name}")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Failed to create parent directory: ${parent.name}")
        }
        assertNoSymlinkChain(projectDir, dest)
        val tmp = File(parent, ".${dest.name}.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            tmp.writeText(content, Charsets.UTF_8)
            if (dest.exists()) {
                dest.delete()
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun pruneOldSnapshots(maxKeep: Int = 12) {
        val all = listSnapshots()
        if (all.size <= maxKeep) return
        all.drop(maxKeep).forEach { old ->
            val dir = File(snapshotsDir, old.id)
            runCatching { dir.deleteRecursively() }
        }
    }

    /**
     * Checks whether [file] is a symbolic link on API 26+ using [LinkOption.NOFOLLOW_LINKS],
     * and falls back to canonical-vs-parent path comparison on API 24-25.
     */
    private fun isSymlinkSafe(file: File): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val path = file.toPath()
            Files.exists(path, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(path)
        } else {
            val parent = file.parentFile ?: return false
            val fileInCanonicalParent = File(parent.canonicalFile, file.name)
            fileInCanonicalParent.canonicalFile != fileInCanonicalParent.absoluteFile
        }
    }

    /**
     * Checks every existing component between [root] and [target] so no symlink can redirect
     * reads, writes, or deletes outside the workspace.
     */
    private fun assertNoSymlinkChain(root: File, target: File) {
        if (isSymlinkSafe(root)) {
            throw WorkspaceSecurityException("Workspace root cannot be a symlink.")
        }
        val normalizedRoot = root.absoluteFile.toURI().normalize().path.trimEnd('/')
        val normalizedTarget = target.absoluteFile.toURI().normalize().path.trimEnd('/')
        val rootPrefix = "$normalizedRoot/"
        if (normalizedTarget != normalizedRoot && !normalizedTarget.startsWith(rootPrefix)) {
            throw WorkspaceSecurityException("Target path escapes workspace root.")
        }
        if (normalizedTarget == normalizedRoot) return
        val relParts = normalizedTarget.removePrefix(rootPrefix).split('/').filter { it.isNotEmpty() }
        var current = root.canonicalFile
        for (part in relParts) {
            current = File(current, part)
            if (isSymlinkSafe(current)) {
                throw WorkspaceSecurityException("Symbolic links are forbidden inside the workspace: $part")
            }
        }
    }

    companion object {
        const val WORKSPACES_DIR = "agent_workspaces"
        private const val INTERNAL_SNAPSHOTS_DIR = ".agent_snapshots"
        private const val INTERNAL_STATE_FILE = ".agent_state.json"
        private const val SNAPSHOT_META_FILE = ".meta.json"
        private const val MAX_FILE_BYTES = 2 * 1024 * 1024 // 2 MB
        private const val MAX_READ_LINES = 400
        private val WINDOWS_DRIVE_REGEX = Regex("^[a-zA-Z]:.*")
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}$")

        fun sanitizeProjectId(raw: String): String {
            val slug = raw.trim()
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_-]+"), "-")
                .trim('-', '_')
                .take(48)
            return slug.ifBlank { "project-${UUID.randomUUID().toString().take(8)}" }
        }

        fun buildUnifiedDiff(
            path: String,
            changeType: String,
            oldContent: String,
            newContent: String,
            maxDiffLines: Int = 120
        ): AgentFileDiff {
            val oldLines = if (oldContent.isEmpty()) emptyList() else oldContent.split('\n')
            val newLines = if (newContent.isEmpty()) emptyList() else newContent.split('\n')
            var prefix = 0
            while (prefix < oldLines.size && prefix < newLines.size && oldLines[prefix] == newLines[prefix]) {
                prefix++
            }
            var oldEnd = oldLines.size
            var newEnd = newLines.size
            while (oldEnd > prefix && newEnd > prefix && oldLines[oldEnd - 1] == newLines[newEnd - 1]) {
                oldEnd--
                newEnd--
            }
            val removed = oldLines.subList(prefix, oldEnd)
            val added = newLines.subList(prefix, newEnd)

            val out = mutableListOf<String>()
            out.add("--- a/$path")
            out.add("+++ b/$path")
            out.add("@@ -${prefix + 1},${removed.size} +${prefix + 1},${added.size} @@")
            val contextStart = (prefix - 2).coerceAtLeast(0)
            for (i in contextStart until prefix) {
                out.add(" ${oldLines[i]}")
            }
            removed.forEach { out.add("-$it") }
            added.forEach { out.add("+$it") }
            val contextEnd = (oldEnd + 2).coerceAtMost(oldLines.size)
            for (i in oldEnd until contextEnd) {
                out.add(" ${oldLines[i]}")
            }
            val clipped = if (out.size > maxDiffLines) {
                out.take(maxDiffLines) + listOf("... (${out.size - maxDiffLines} more diff lines omitted)")
            } else out

            return AgentFileDiff(
                path = path,
                changeType = changeType,
                addedLines = added.size,
                removedLines = removed.size,
                unifiedDiff = clipped.joinToString("\n")
            )
        }
    }
}
