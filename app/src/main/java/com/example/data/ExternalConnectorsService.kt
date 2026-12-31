package com.example.data

import android.util.Base64
import com.example.model.DevFileItem
import com.example.model.FirebaseDocItem
import com.example.model.GitHubBranchSummary
import com.example.model.GitHubRepoSummary
import com.example.model.MapsPlaceResult
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Encrypted credentials vault for external connectors backed by [ConnectorTokenVault]
 * (Android Keystore AES-256-GCM, scoped per account).
 * Never written in plaintext or logged; cleared on disconnect, sign-out, and account deletion.
 */
object ExternalConnectorCredentials {
    private const val PREFIX = "ext:"
    private const val KEY_GITHUB_TOKEN = "${PREFIX}github_pat"
    private const val KEY_FIREBASE_TOKEN = "${PREFIX}firebase_oauth"
    private const val KEY_FIREBASE_API_KEY = "${PREFIX}firebase_api_key"
    private const val KEY_MAPS_API_KEY = "${PREFIX}maps_api_key"

    var gitHubToken: String?
        get() = ConnectorTokenVault.get(KEY_GITHUB_TOKEN)
        set(value) = ConnectorTokenVault.put(KEY_GITHUB_TOKEN, value)

    var firebaseToken: String?
        get() = ConnectorTokenVault.get(KEY_FIREBASE_TOKEN)
        set(value) = ConnectorTokenVault.put(KEY_FIREBASE_TOKEN, value)

    var firebaseApiKey: String?
        get() = ConnectorTokenVault.get(KEY_FIREBASE_API_KEY)
        set(value) = ConnectorTokenVault.put(KEY_FIREBASE_API_KEY, value)

    var googleMapsApiKey: String?
        get() = ConnectorTokenVault.get(KEY_MAPS_API_KEY)
        set(value) = ConnectorTokenVault.put(KEY_MAPS_API_KEY, value)

    fun isGitHubExpired(): Boolean = ConnectorTokenVault.isExpired(KEY_GITHUB_TOKEN)
    fun isFirebaseExpired(): Boolean = ConnectorTokenVault.isExpired(KEY_FIREBASE_TOKEN)
    fun markGitHubExpired() = ConnectorTokenVault.markExpired(KEY_GITHUB_TOKEN)
    fun markFirebaseExpired() = ConnectorTokenVault.markExpired(KEY_FIREBASE_TOKEN)

    fun clearGitHub() {
        ConnectorTokenVault.remove(KEY_GITHUB_TOKEN)
    }

    fun clearFirebase() {
        ConnectorTokenVault.remove(KEY_FIREBASE_TOKEN)
        ConnectorTokenVault.remove(KEY_FIREBASE_API_KEY)
    }

    fun clearGoogleMapsKey() {
        ConnectorTokenVault.remove(KEY_MAPS_API_KEY)
    }

    fun clearAll() {
        ConnectorTokenVault.removeByPrefix(PREFIX)
    }
}

sealed class ConnectorResult<out T> {
    data class Success<T>(val data: T) : ConnectorResult<T>()
    data class Error(val message: String, val code: Int = 0) : ConnectorResult<Nothing>()
}

private fun readHttpBody(conn: HttpURLConnection): String {
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    if (stream == null) return ""
    return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
}

private fun openHttps(urlStr: String, method: String, timeoutMs: Int = 15_000): HttpURLConnection {
    require(urlStr.startsWith("https://")) { "Only HTTPS endpoints are permitted." }
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.instanceFollowRedirects = false
    conn.requestMethod = method
    conn.connectTimeout = timeoutMs
    conn.readTimeout = timeoutMs
    conn.setRequestProperty("Accept", "application/json")
    return conn
}

private fun sanitizeErrorMessage(raw: String, fallback: String): String {
    if (raw.isBlank()) return fallback
    return runCatching {
        val obj = JSONObject(raw)
        obj.optString("message")
            .ifBlank { obj.optJSONObject("error")?.optString("message").orEmpty() }
            .ifBlank { fallback }
    }.getOrDefault(fallback).take(220)
}

data class GitHubUserProfile(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val htmlUrl: String
)

data class GitHubPushOutcome(
    val repoFullName: String,
    val repoUrl: String,
    val pushedCount: Int,
    val branch: String,
    val commitSha: String = "",
    val compareUrl: String = "",
    val createdBranch: Boolean = false,
    val usedAtomicCommit: Boolean = false
)

/**
 * Real HTTPS REST client for GitHub API (api.github.com).
 * Supports verifying tokens, listing repositories & branches, creating repositories & feature
 * branches, and pushing project files safely via atomic Git Data API commits (with conflict
 * retry and empty-repo fallback).
 */
class GitHubConnectorService {

    suspend fun verifyAndGetUser(token: String): ConnectorResult<GitHubUserProfile> = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.length < 10) {
            return@withContext ConnectorResult.Error("Enter a valid GitHub Personal Access Token.")
        }
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/user", "GET")
            applyAuthHeaders(conn, clean)
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "GitHub authentication failed (HTTP $code)."),
                    code
                )
            }
            val obj = JSONObject(body)
            ConnectorResult.Success(
                GitHubUserProfile(
                    login = obj.optString("login"),
                    name = obj.optString("name").ifBlank { obj.optString("login") },
                    avatarUrl = obj.optString("avatar_url"),
                    htmlUrl = obj.optString("html_url")
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "verifyAndGetUser error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not reach GitHub API. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun listRepos(token: String, perPage: Int = 25): ConnectorResult<List<GitHubRepoSummary>> =
        withContext(Dispatchers.IO) {
            val clean = token.trim()
            if (clean.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.")
            var conn: HttpURLConnection? = null
            try {
                val limit = perPage.coerceIn(1, 50)
                conn = openHttps("$API_BASE/user/repos?sort=updated&per_page=$limit&affiliation=owner,collaborator", "GET")
                applyAuthHeaders(conn, clean)
                val code = conn.responseCode
                val body = readHttpBody(conn)
                if (code !in 200..299) {
                    return@withContext ConnectorResult.Error(
                        sanitizeErrorMessage(body, "Failed to list repositories (HTTP $code)."),
                        code
                    )
                }
                val arr = JSONArray(body)
                val out = ArrayList<GitHubRepoSummary>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ownerObj = o.optJSONObject("owner")
                    out.add(
                        GitHubRepoSummary(
                            id = o.optLong("id"),
                            fullName = o.optString("full_name"),
                            name = o.optString("name"),
                            owner = ownerObj?.optString("login").orEmpty(),
                            description = o.optString("description"),
                            defaultBranch = o.optString("default_branch").ifBlank { "main" },
                            htmlUrl = o.optString("html_url"),
                            isPrivate = o.optBoolean("private", false),
                            language = o.optString("language")
                        )
                    )
                }
                ConnectorResult.Success(out)
            } catch (e: Exception) {
                AppLog.w(TAG, "listRepos error: ${e.javaClass.simpleName}")
                ConnectorResult.Error("Unable to load GitHub repositories.")
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun createRepo(
        token: String,
        name: String,
        description: String = "",
        isPrivate: Boolean = true
    ): ConnectorResult<GitHubRepoSummary> = withContext(Dispatchers.IO) {
        val safeName = sanitizeRepoName(name)
            ?: return@withContext ConnectorResult.Error("Use letters, numbers, hyphens, or underscores for the repo name.")
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/user/repos", "POST")
            applyAuthHeaders(conn, token.trim())
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val payload = JSONObject()
                .put("name", safeName)
                .put("description", description.trim().take(200))
                .put("private", isPrivate)
                .put("auto_init", true)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Failed to create repository (HTTP $code)."),
                    code
                )
            }
            val o = JSONObject(body)
            ConnectorResult.Success(
                GitHubRepoSummary(
                    id = o.optLong("id"),
                    fullName = o.optString("full_name"),
                    name = o.optString("name"),
                    owner = o.optJSONObject("owner")?.optString("login").orEmpty(),
                    description = o.optString("description"),
                    defaultBranch = o.optString("default_branch").ifBlank { "main" },
                    htmlUrl = o.optString("html_url"),
                    isPrivate = o.optBoolean("private", false),
                    language = o.optString("language")
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "createRepo error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to create GitHub repository.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun listBranches(
        token: String,
        owner: String,
        repo: String
    ): ConnectorResult<List<GitHubBranchSummary>> = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.")
        if (!SAFE_SEGMENT_REGEX.matches(owner) || !SAFE_SEGMENT_REGEX.matches(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.")
        }
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/branches?per_page=100", "GET")
            applyAuthHeaders(conn, clean)
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(
                        code,
                        sanitizeErrorMessage(body, "Failed to list branches (HTTP $code)."),
                        "read branches"
                    ),
                    code
                )
            }
            val arr = JSONArray(body)
            val out = ArrayList<GitHubBranchSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isBlank()) continue
                out.add(
                    GitHubBranchSummary(
                        name = name,
                        sha = o.optJSONObject("commit")?.optString("sha").orEmpty(),
                        isProtected = o.optBoolean("protected", false)
                    )
                )
            }
            ConnectorResult.Success(out)
        } catch (e: Exception) {
            AppLog.w(TAG, "listBranches error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to load branches for $owner/$repo.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun createBranch(
        token: String,
        owner: String,
        repo: String,
        newBranch: String,
        baseBranch: String = "main"
    ): ConnectorResult<GitHubBranchSummary> = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.")
        if (!SAFE_SEGMENT_REGEX.matches(owner) || !SAFE_SEGMENT_REGEX.matches(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.")
        }
        val safeBranch = GitHubBranchPolicy.sanitizeBranchName(newBranch)
        val safeBase = GitHubBranchPolicy.sanitizeBranchName(baseBranch, "main")
        val baseSha = getBranchHeadShaWithRetry(clean, owner, repo, safeBase)
            ?: return@withContext ConnectorResult.Error(
                "Could not read base branch '$safeBase'. Make sure the repository is initialized.",
                409
            )
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/refs", "POST")
            applyAuthHeaders(conn, clean)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val payload = JSONObject()
                .put("ref", "refs/heads/$safeBranch")
                .put("sha", baseSha)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code in 200..299) {
                val createdSha = JSONObject(body).optJSONObject("object")?.optString("sha").orEmpty().ifBlank { baseSha }
                return@withContext ConnectorResult.Success(GitHubBranchSummary(name = safeBranch, sha = createdSha))
            }
            if (code == 422) {
                // Branch may already exist; return its current HEAD safely.
                val existingSha = getBranchHeadSha(clean, owner, repo, safeBranch)
                if (!existingSha.isNullOrBlank()) {
                    return@withContext ConnectorResult.Success(GitHubBranchSummary(name = safeBranch, sha = existingSha))
                }
            }
            ConnectorResult.Error(
                GitHubBranchPolicy.friendlyGitHubError(
                    code,
                    sanitizeErrorMessage(body, "Failed creating branch '$safeBranch' (HTTP $code)."),
                    "create branches"
                ),
                code
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "createBranch error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not create branch '$safeBranch'.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun pushFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        files: List<DevFileItem>,
        commitMessage: String = "Add files generated with Dune",
        defaultBranch: String = "main",
        allowMainBranch: Boolean = false
    ): ConnectorResult<GitHubPushOutcome> = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.")
        if (!SAFE_SEGMENT_REGEX.matches(owner) || !SAFE_SEGMENT_REGEX.matches(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.")
        }
        val validFiles = files.mapNotNull { item ->
            sanitizeRepoPath(item.path)?.let { safe -> safe to item.content }
        }.distinctBy { it.first }
        if (validFiles.isEmpty()) {
            return@withContext ConnectorResult.Error("No valid project files to push.")
        }

        val safeDefault = GitHubBranchPolicy.sanitizeBranchName(defaultBranch, "main")
        // Hard service-level guardrail: never write directly to main/master/default unless explicitly requested.
        val requestedBranch = GitHubBranchPolicy.sanitizeBranchName(branch, "dune/changes")
        val targetBranch = if (!allowMainBranch && GitHubBranchPolicy.isProtectedMainBranch(requestedBranch, safeDefault)) {
            GitHubBranchPolicy.chooseTargetBranch(
                projectName = repo,
                defaultBranch = safeDefault,
                allowMainBranch = false,
                reuseExistingPreferred = true
            )
        } else {
            requestedBranch
        }
        val safeMessage = commitMessage.trim().ifBlank { "Update files with Dune" }.take(140)

        var createdBranch = false
        var branchSha = getBranchHeadSha(clean, owner, repo, targetBranch)

        // If the target feature branch doesn't exist yet, branch cleanly off defaultBranch.
        if (branchSha == null && !targetBranch.equals(safeDefault, ignoreCase = true)) {
            val baseSha = getBranchHeadShaWithRetry(clean, owner, repo, safeDefault)
            if (baseSha != null) {
                when (val createRes = createBranch(clean, owner, repo, targetBranch, safeDefault)) {
                    is ConnectorResult.Success -> {
                        branchSha = createRes.data.sha
                        createdBranch = true
                    }
                    is ConnectorResult.Error -> return@withContext createRes
                }
            }
        }

        // Primary path: atomic single-commit push via Git Data API with automatic conflict retry.
        if (branchSha != null) {
            when (val atomicRes = pushAtomicCommit(clean, owner, repo, targetBranch, validFiles, safeMessage, branchSha)) {
                is ConnectorResult.Success -> {
                    return@withContext ConnectorResult.Success(
                        GitHubPushOutcome(
                            repoFullName = "$owner/$repo",
                            repoUrl = "https://github.com/$owner/$repo/tree/${encodeBranchPath(targetBranch)}",
                            pushedCount = validFiles.size,
                            branch = targetBranch,
                            commitSha = atomicRes.data,
                            compareUrl = GitHubBranchPolicy.buildCompareUrl(owner, repo, safeDefault, targetBranch),
                            createdBranch = createdBranch,
                            usedAtomicCommit = true
                        )
                    )
                }
                is ConnectorResult.Error -> {
                    // Only fall back to Contents API when the repo is genuinely empty (409 "empty")
                    // or Git Data API is disallowed; otherwise surface the clear conflict/permission error.
                    val isEmptyRepo = atomicRes.code == 409 &&
                        atomicRes.message.contains("empty", ignoreCase = true)
                    if (!isEmptyRepo) {
                        return@withContext atomicRes
                    }
                }
            }
        }

        // Fallback path for brand-new empty repositories (initializes the repo cleanly via Contents API).
        var pushed = 0
        val effectiveBranch = if (branchSha == null && targetBranch != safeDefault) {
            // GitHub cannot target a non-existent branch in an empty repo until the first commit exists.
            safeDefault
        } else {
            targetBranch
        }
        try {
            for ((safePath, content) in validFiles) {
                val pushFileRes = putFileWithConflictRetry(clean, owner, repo, effectiveBranch, safePath, content, safeMessage)
                if (pushFileRes is ConnectorResult.Error) return@withContext pushFileRes
                pushed++
            }
            // If we had to bootstrap an empty repo on defaultBranch and user didn't want main, create their branch now.
            var finalBranch = effectiveBranch
            if (effectiveBranch.equals(safeDefault, ignoreCase = true) &&
                !targetBranch.equals(safeDefault, ignoreCase = true) &&
                !allowMainBranch
            ) {
                if (createBranch(clean, owner, repo, targetBranch, safeDefault) is ConnectorResult.Success) {
                    finalBranch = targetBranch
                    createdBranch = true
                }
            }
            ConnectorResult.Success(
                GitHubPushOutcome(
                    repoFullName = "$owner/$repo",
                    repoUrl = "https://github.com/$owner/$repo/tree/${encodeBranchPath(finalBranch)}",
                    pushedCount = pushed,
                    branch = finalBranch,
                    compareUrl = GitHubBranchPolicy.buildCompareUrl(owner, repo, safeDefault, finalBranch),
                    createdBranch = createdBranch,
                    usedAtomicCommit = false
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "pushFiles fallback error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not push files to GitHub.")
        }
    }

    private suspend fun pushAtomicCommit(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        files: List<Pair<String, String>>,
        commitMessage: String,
        initialHeadSha: String
    ): ConnectorResult<String> {
        var currentHeadSha = initialHeadSha
        // Pre-create blobs once (content-addressed, safe to reuse across conflict retries).
        val blobShas = ArrayList<Pair<String, String>>(files.size)
        for ((path, content) in files) {
            when (val blobRes = createBlob(token, owner, repo, content)) {
                is ConnectorResult.Success -> blobShas.add(path to blobRes.data)
                is ConnectorResult.Error -> return blobRes
            }
        }

        // Up to 3 attempts in case the remote branch moves concurrently (non-fast-forward conflict).
        repeat(3) { attempt ->
            val baseTreeSha = getCommitTreeSha(token, owner, repo, currentHeadSha)
                ?: return ConnectorResult.Error("Could not read base commit tree for branch '$branch'.", 409)
            val newTreeSha = when (val treeRes = createTree(token, owner, repo, baseTreeSha, blobShas)) {
                is ConnectorResult.Success -> treeRes.data
                is ConnectorResult.Error -> return treeRes
            }
            val newCommitSha = when (val commitRes = createCommit(token, owner, repo, commitMessage, newTreeSha, currentHeadSha)) {
                is ConnectorResult.Success -> commitRes.data
                is ConnectorResult.Error -> return commitRes
            }
            when (val refRes = updateBranchRef(token, owner, repo, branch, newCommitSha)) {
                is ConnectorResult.Success -> return ConnectorResult.Success(newCommitSha)
                is ConnectorResult.Error -> {
                    if ((refRes.code == 409 || refRes.code == 422) && attempt < 2) {
                        delay(250L * (attempt + 1))
                        val latest = getBranchHeadSha(token, owner, repo, branch)
                        if (!latest.isNullOrBlank() && latest != currentHeadSha) {
                            currentHeadSha = latest
                            return@repeat
                        }
                    }
                    return refRes
                }
            }
        }
        return ConnectorResult.Error(
            GitHubBranchPolicy.friendlyGitHubError(409, "Branch moved repeatedly while pushing.", "update branch"),
            409
        )
    }

    private suspend fun getBranchHeadShaWithRetry(
        token: String,
        owner: String,
        repo: String,
        branch: String
    ): String? {
        repeat(3) { attempt ->
            val sha = getBranchHeadSha(token, owner, repo, branch)
            if (!sha.isNullOrBlank()) return sha
            if (attempt < 2) delay(450L * (attempt + 1))
        }
        return null
    }

    private fun getBranchHeadSha(token: String, owner: String, repo: String, branch: String): String? {
        val refPath = encodeBranchPath(branch)
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/ref/heads/$refPath", "GET")
            applyAuthHeaders(conn, token)
            if (conn.responseCode in 200..299) {
                JSONObject(readHttpBody(conn)).optJSONObject("object")?.optString("sha")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun getCommitTreeSha(token: String, owner: String, repo: String, commitSha: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/commits/$commitSha", "GET")
            applyAuthHeaders(conn, token)
            if (conn.responseCode in 200..299) {
                JSONObject(readHttpBody(conn)).optJSONObject("tree")?.optString("sha")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun createBlob(token: String, owner: String, repo: String, content: String): ConnectorResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/blobs", "POST")
            applyAuthHeaders(conn, token)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val payload = JSONObject()
                .put("content", encoded)
                .put("encoding", "base64")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, sanitizeErrorMessage(body, "Failed creating blob."), "write files"),
                    code
                )
            }
            val sha = JSONObject(body).optString("sha")
            if (sha.isBlank()) ConnectorResult.Error("GitHub returned empty blob SHA.", 500)
            else ConnectorResult.Success(sha)
        } catch (e: Exception) {
            AppLog.w(TAG, "createBlob error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not upload file blob to GitHub.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun createTree(
        token: String,
        owner: String,
        repo: String,
        baseTreeSha: String,
        blobs: List<Pair<String, String>>
    ): ConnectorResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/trees", "POST")
            applyAuthHeaders(conn, token)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val entries = JSONArray()
            blobs.forEach { (path, sha) ->
                entries.put(
                    JSONObject()
                        .put("path", path)
                        .put("mode", "100644")
                        .put("type", "blob")
                        .put("sha", sha)
                )
            }
            val payload = JSONObject()
                .put("base_tree", baseTreeSha)
                .put("tree", entries)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, sanitizeErrorMessage(body, "Failed creating commit tree."), "write files"),
                    code
                )
            }
            val sha = JSONObject(body).optString("sha")
            if (sha.isBlank()) ConnectorResult.Error("GitHub returned empty tree SHA.", 500)
            else ConnectorResult.Success(sha)
        } catch (e: Exception) {
            AppLog.w(TAG, "createTree error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not assemble commit tree on GitHub.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun createCommit(
        token: String,
        owner: String,
        repo: String,
        message: String,
        treeSha: String,
        parentCommitSha: String
    ): ConnectorResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/commits", "POST")
            applyAuthHeaders(conn, token)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val payload = JSONObject()
                .put("message", message)
                .put("tree", treeSha)
                .put("parents", JSONArray().put(parentCommitSha))
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, sanitizeErrorMessage(body, "Failed creating commit."), "create commits"),
                    code
                )
            }
            val sha = JSONObject(body).optString("sha")
            if (sha.isBlank()) ConnectorResult.Error("GitHub returned empty commit SHA.", 500)
            else ConnectorResult.Success(sha)
        } catch (e: Exception) {
            AppLog.w(TAG, "createCommit error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not create commit on GitHub.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun updateBranchRef(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        commitSha: String
    ): ConnectorResult<Unit> {
        val refPath = encodeBranchPath(branch)
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/git/refs/heads/$refPath", "PATCH")
            applyAuthHeaders(conn, token)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val payload = JSONObject()
                .put("sha", commitSha)
                .put("force", false)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, sanitizeErrorMessage(body, "Failed updating branch '$branch'."), "push to '$branch'"),
                    code
                )
            }
            ConnectorResult.Success(Unit)
        } catch (e: Exception) {
            AppLog.w(TAG, "updateBranchRef error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not update branch '$branch' on GitHub.")
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun putFileWithConflictRetry(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        safePath: String,
        content: String,
        commitMessage: String
    ): ConnectorResult<Unit> {
        val encodedBranch = URLEncoder.encode(branch, "UTF-8")
        val encodedPath = safePath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        val encodedContent = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        repeat(2) { attempt ->
            val existingSha = fetchFileSha(token, owner, repo, safePath, encodedBranch)
            var conn: HttpURLConnection? = null
            try {
                conn = openHttps("$API_BASE/repos/$owner/$repo/contents/$encodedPath", "PUT")
                applyAuthHeaders(conn, token)
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                conn.doOutput = true
                val payload = JSONObject()
                    .put("message", commitMessage.take(120))
                    .put("content", encodedContent)
                    .put("branch", branch)
                if (!existingSha.isNullOrBlank()) {
                    payload.put("sha", existingSha)
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = readHttpBody(conn)
                if (code in 200..299) {
                    return ConnectorResult.Success(Unit)
                }
                if (code == 409 && attempt == 0) {
                    delay(200L)
                    return@repeat
                }
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, sanitizeErrorMessage(body, "Failed pushing $safePath (HTTP $code)."), "write files"),
                    code
                )
            } finally {
                conn?.disconnect()
            }
        }
        return ConnectorResult.Error("Conflict while pushing $safePath. Please retry.", 409)
    }

    private fun encodeBranchPath(branch: String): String =
        branch.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }

    private fun fetchFileSha(token: String, owner: String, repo: String, path: String, encodedBranch: String): String? {
        val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/contents/$encodedPath?ref=$encodedBranch", "GET")
            applyAuthHeaders(conn, token)
            if (conn.responseCode == 200) {
                val body = readHttpBody(conn)
                JSONObject(body).optString("sha").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun applyAuthHeaders(conn: HttpURLConnection, token: String) {
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
    }

    companion object {
        private const val TAG = "GitHubConnector"
        private const val API_BASE = "https://api.github.com"
        private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]{1,100}$")

        fun sanitizeRepoName(raw: String): String? {
            val cleaned = raw.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9._-]+"), "-")
                .trim('-', '.')
                .take(80)
            return cleaned.takeIf { it.length >= 2 && SAFE_SEGMENT_REGEX.matches(it) }
        }

        private fun sanitizeRepoPath(raw: String): String? {
            val normalized = raw.trim().replace('\\', '/').trimStart('/')
            if (normalized.isBlank() || normalized.contains("..") || normalized.contains('\u0000')) {
                return null
            }
            return normalized.take(240)
        }
    }
}

/**
 * Real HTTPS REST client for Cloud Firestore (firestore.googleapis.com/v1).
 * Works with either an OAuth Bearer token or a Firebase Web API Key for public/rule-scoped projects.
 */
class FirebaseConnectorService {

    suspend fun listDocuments(
        projectId: String,
        collection: String,
        oauthToken: String? = null,
        apiKey: String? = null,
        pageSize: Int = 20
    ): ConnectorResult<List<FirebaseDocItem>> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        if (!PROJECT_ID_REGEX.matches(cleanProject)) {
            return@withContext ConnectorResult.Error("Enter a valid Firebase Project ID (lowercase letters, digits, hyphens).")
        }
        if (!COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Enter a valid Firestore collection name.")
        }
        var conn: HttpURLConnection? = null
        try {
            val keySuffix = if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
                "&key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
            } else ""
            val encodedCollection = cleanCollection.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
            val url = "$API_BASE/projects/$cleanProject/databases/(default)/documents/$encodedCollection?pageSize=${pageSize.coerceIn(1, 50)}$keySuffix"
            conn = openHttps(url, "GET")
            if (!oauthToken.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${oauthToken.trim()}")
            }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Firestore request failed (HTTP $code). Check project ID, rules, or token."),
                    code
                )
            }
            val obj = JSONObject(body)
            val docs = obj.optJSONArray("documents") ?: JSONArray()
            val out = ArrayList<FirebaseDocItem>(docs.length())
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val fullName = doc.optString("name")
                val docId = fullName.substringAfterLast('/')
                val fields = doc.optJSONObject("fields")
                out.add(
                    FirebaseDocItem(
                        path = fullName,
                        id = docId,
                        fieldsPreview = summarizeFirestoreFields(fields)
                    )
                )
            }
            ConnectorResult.Success(out)
        } catch (e: Exception) {
            AppLog.w(TAG, "listDocuments error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to reach Firestore REST API.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun createDocument(
        projectId: String,
        collection: String,
        docId: String?,
        jsonFields: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<FirebaseDocItem> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        if (!PROJECT_ID_REGEX.matches(cleanProject)) {
            return@withContext ConnectorResult.Error("Invalid Firebase Project ID.")
        }
        if (!COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Invalid Firestore collection name.")
        }
        val cleanDocId = docId?.trim()?.takeIf { it.isNotBlank() }
        if (cleanDocId != null && !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Document ID can only contain letters, digits, hyphens, and underscores.")
        }
        val fieldsJson = try {
            val parsed = JSONObject(jsonFields.trim().ifBlank { "{}" })
            toFirestoreFields(parsed)
        } catch (_: Exception) {
            return@withContext ConnectorResult.Error("Document JSON must be a valid JSON object, e.g. {\"title\":\"Hello\"}.")
        }
        var conn: HttpURLConnection? = null
        try {
            val params = mutableListOf<String>()
            if (cleanDocId != null) params += "documentId=${URLEncoder.encode(cleanDocId, "UTF-8")}"
            if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
                params += "key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
            }
            val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
            val encodedCollection = cleanCollection.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
            val url = "$API_BASE/projects/$cleanProject/databases/(default)/documents/$encodedCollection$qs"
            conn = openHttps(url, "POST")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            if (!oauthToken.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${oauthToken.trim()}")
            }
            conn.doOutput = true
            val payload = JSONObject().put("fields", fieldsJson)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Failed creating Firestore document (HTTP $code)."),
                    code
                )
            }
            val doc = JSONObject(body)
            val fullName = doc.optString("name")
            ConnectorResult.Success(
                FirebaseDocItem(
                    path = fullName,
                    id = fullName.substringAfterLast('/'),
                    fieldsPreview = summarizeFirestoreFields(doc.optJSONObject("fields"))
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "createDocument error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to write document to Firestore.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun toFirestoreFields(obj: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out.put(k, toFirestoreValue(obj.opt(k)))
        }
        return out
    }

    private fun toFirestoreValue(value: Any?): JSONObject = when (value) {
        null, JSONObject.NULL -> JSONObject().put("nullValue", JSONObject.NULL)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int, is Long -> JSONObject().put("integerValue", value.toString())
        is Number -> JSONObject().put("doubleValue", value.toDouble())
        is JSONObject -> JSONObject().put("mapValue", JSONObject().put("fields", toFirestoreFields(value)))
        is JSONArray -> {
            val arr = JSONArray()
            for (i in 0 until value.length()) arr.put(toFirestoreValue(value.opt(i)))
            JSONObject().put("arrayValue", JSONObject().put("values", arr))
        }
        else -> JSONObject().put("stringValue", value.toString())
    }

    private fun summarizeFirestoreFields(fields: JSONObject?): String {
        if (fields == null || fields.length() == 0) return "(empty document)"
        val parts = mutableListOf<String>()
        val keys = fields.keys()
        while (keys.hasNext() && parts.size < 4) {
            val k = keys.next()
            val vObj = fields.optJSONObject(k) ?: continue
            val vStr = when {
                vObj.has("stringValue") -> vObj.optString("stringValue")
                vObj.has("integerValue") -> vObj.optString("integerValue")
                vObj.has("doubleValue") -> vObj.optDouble("doubleValue").toString()
                vObj.has("booleanValue") -> vObj.optBoolean("booleanValue").toString()
                vObj.has("timestampValue") -> vObj.optString("timestampValue")
                vObj.has("mapValue") -> "{...}"
                vObj.has("arrayValue") -> "[...]"
                else -> "null"
            }
            parts += "$k: ${vStr.take(40)}"
        }
        return parts.joinToString(" • ")
    }

    companion object {
        private const val TAG = "FirebaseConnector"
        private const val API_BASE = "https://firestore.googleapis.com/v1"
        private val PROJECT_ID_REGEX = Regex("^[a-z0-9][a-z0-9-]{3,38}[a-z0-9]$")
        private val COLLECTION_REGEX = Regex("^[A-Za-z0-9_-]{1,80}(/[A-Za-z0-9_-]{1,80})*$")
        private val DOC_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,80}$")
    }
}

data class MapsSearchOutcome(
    val providerLabel: String,
    val results: List<MapsPlaceResult>
)

/**
 * Live place & location search connector.
 * Uses Google Places API v1 when the user supplies a Google Maps API key in session,
 * or falls back transparently to live OpenStreetMap Nominatim results without needing a key.
 */
class MapsConnectorService {

    suspend fun searchPlaces(
        query: String,
        googleMapsApiKey: String? = null
    ): ConnectorResult<MapsSearchOutcome> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext ConnectorResult.Error("Enter a place, address, or city to search.")
        }
        if (!googleMapsApiKey.isNullOrBlank()) {
            val googleResult = searchGooglePlaces(clean, googleMapsApiKey.trim())
            if (googleResult is ConnectorResult.Success) return@withContext googleResult
            return@withContext googleResult
        }
        searchNominatim(clean)
    }

    private fun searchGooglePlaces(query: String, apiKey: String): ConnectorResult<MapsSearchOutcome> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("https://places.googleapis.com/v1/places:searchText", "POST")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("X-Goog-Api-Key", apiKey)
            conn.setRequestProperty(
                "X-Goog-FieldMask",
                "places.displayName,places.formattedAddress,places.location,places.googleMapsUri,places.rating,places.primaryTypeDisplayName"
            )
            conn.doOutput = true
            val payload = JSONObject()
                .put("textQuery", query)
                .put("maxResultCount", 8)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Google Places error (HTTP $code)."),
                    code
                )
            }
            val arr = JSONObject(body).optJSONArray("places") ?: JSONArray()
            val results = ArrayList<MapsPlaceResult>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val loc = p.optJSONObject("location")
                val lat = loc?.optDouble("latitude") ?: 0.0
                val lon = loc?.optDouble("longitude") ?: 0.0
                val name = p.optJSONObject("displayName")?.optString("text").orEmpty().ifBlank { query }
                val address = p.optString("formattedAddress")
                val mapsUri = p.optString("googleMapsUri")
                    .takeIf { it.startsWith("https://") }
                    ?: buildGoogleMapsSearchUrl("$name $address")
                val rating = if (p.has("rating")) "★ ${p.optDouble("rating")}" else ""
                val category = p.optJSONObject("primaryTypeDisplayName")?.optString("text").orEmpty()
                results.add(
                    MapsPlaceResult(
                        name = name,
                        address = address,
                        latitude = lat,
                        longitude = lon,
                        mapsUrl = mapsUri,
                        category = category,
                        ratingLabel = rating
                    )
                )
            }
            ConnectorResult.Success(MapsSearchOutcome("Google Places", results))
        } catch (e: Exception) {
            AppLog.w(TAG, "searchGooglePlaces error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not reach Google Places API.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun searchNominatim(query: String): ConnectorResult<MapsSearchOutcome> {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            conn = openHttps("https://nominatim.openstreetmap.org/search?format=jsonv2&q=$encoded&limit=8&addressdetails=0", "GET")
            conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error("Maps search failed (HTTP $code).", code)
            }
            val arr = JSONArray(body)
            val results = ArrayList<MapsPlaceResult>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val lat = p.optString("lat").toDoubleOrNull() ?: 0.0
                val lon = p.optString("lon").toDoubleOrNull() ?: 0.0
                val displayName = p.optString("display_name")
                val name = p.optString("name").ifBlank { displayName.substringBefore(',').trim() }
                val type = p.optString("type").replace('_', ' ').replaceFirstChar { it.uppercase() }
                results.add(
                    MapsPlaceResult(
                        name = name.ifBlank { query },
                        address = displayName,
                        latitude = lat,
                        longitude = lon,
                        mapsUrl = buildGoogleMapsSearchUrl("$lat,$lon"),
                        category = type
                    )
                )
            }
            ConnectorResult.Success(MapsSearchOutcome("OpenStreetMap Live", results))
        } catch (e: Exception) {
            AppLog.w(TAG, "searchNominatim error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to reach live maps search. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val TAG = "MapsConnector"

        fun buildGoogleMapsSearchUrl(query: String): String =
            "https://www.google.com/maps/search/?api=1&query=${URLEncoder.encode(query.trim(), "UTF-8")}"

        fun buildGoogleMapsDirectionsUrl(destination: String): String =
            "https://www.google.com/maps/dir/?api=1&destination=${URLEncoder.encode(destination.trim(), "UTF-8")}"
    }
}
