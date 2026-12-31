package com.example.data

import android.util.Base64
import com.example.model.DevFileItem
import com.example.model.GitHubRepoSummary
import com.example.security.AppLog
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class GitHubContentEntry(
    val name: String,
    val path: String,
    val type: String,
    val size: Long,
    val sha: String,
    val htmlUrl: String
)

data class GitHubFileContent(
    val path: String,
    val sha: String,
    val size: Long,
    val content: String,
    val truncated: Boolean,
    val htmlUrl: String
)

data class GitHubCodeSearchHit(
    val repository: String,
    val path: String,
    val sha: String,
    val htmlUrl: String,
    val snippets: List<String>
)

data class GitHubIssueSummary(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val body: String,
    val labels: List<String>,
    val commentsCount: Int,
    val htmlUrl: String,
    val updatedAt: String
)

data class GitHubIssueComment(
    val id: Long,
    val author: String,
    val body: String,
    val createdAt: String,
    val htmlUrl: String
)

data class GitHubIssueDetail(
    val issue: GitHubIssueSummary,
    val comments: List<GitHubIssueComment>
)

data class GitHubPullRequestSummary(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val body: String,
    val headRef: String,
    val baseRef: String,
    val isDraft: Boolean,
    val htmlUrl: String,
    val updatedAt: String
)

data class GitHubCommitSummary(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
    val htmlUrl: String
)

data class GitHubCommitFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String
)

data class GitHubCommitDetail(
    val commit: GitHubCommitSummary,
    val additions: Int,
    val deletions: Int,
    val totalChanges: Int,
    val files: List<GitHubCommitFile>
)

data class GitHubMergeResult(
    val merged: Boolean,
    val sha: String,
    val message: String
)

/**
 * Extended REST client for GitHub API operations not already in [GitHubConnectorService]:
 * directory listing, file reading, code search, issues, pull requests, and commits.
 */
class GitHubRestClient(
    private val apiBase: String = DEFAULT_API_BASE,
    private val allowLocalHttpForTesting: Boolean = false
) {
    private val cleanBase: String = apiBase.trimEnd('/')
    private val writeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun listDirectory(
        token: String,
        owner: String,
        repo: String,
        path: String = "",
        ref: String? = null
    ): ConnectorResult<List<GitHubContentEntry>> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val cleanPath = path.trim().replace('\\', '/').trim('/')
        if (cleanPath.isNotEmpty() && !isValidRepoPath(cleanPath)) {
            return@withContext ConnectorResult.Error("Invalid repository path.", 400)
        }
        val encodedPath = if (cleanPath.isEmpty()) "" else "/${encodePathSegments(cleanPath)}"
        val refParam = ref?.trim()?.takeIf { it.isNotBlank() }?.let {
            "?ref=${URLEncoder.encode(it, "UTF-8")}"
        }.orEmpty()
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/contents$encodedPath$refParam",
            token = cleanToken,
            context = "list files"
        ) { body ->
            val trimmed = body.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONArray().put(JSONObject(trimmed))
            }
            val out = ArrayList<GitHubContentEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    GitHubContentEntry(
                        name = o.optString("name"),
                        path = o.optString("path"),
                        type = o.optString("type", "file"),
                        size = o.optLong("size", 0L),
                        sha = o.optString("sha"),
                        htmlUrl = o.optString("html_url")
                    )
                )
            }
            out
        }
    }

    suspend fun readFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        ref: String? = null,
        maxChars: Int = MAX_FILE_CHARS
    ): ConnectorResult<GitHubFileContent> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val cleanPath = sanitizeRepoPath(path)
            ?: return@withContext ConnectorResult.Error("Invalid file path.", 400)
        val encodedPath = encodePathSegments(cleanPath)
        val refParam = ref?.trim()?.takeIf { it.isNotBlank() }?.let {
            "?ref=${URLEncoder.encode(it, "UTF-8")}"
        }.orEmpty()
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/contents/$encodedPath$refParam",
            token = cleanToken,
            context = "read file"
        ) { body ->
            val trimmed = body.trim()
            if (trimmed.startsWith("[")) {
                throw IllegalArgumentException("'$cleanPath' is a directory. Use github_list_files instead.")
            }
            val o = JSONObject(trimmed)
            val type = o.optString("type", "file")
            if (type != "file") {
                throw IllegalArgumentException("'$cleanPath' is a $type, not a readable file.")
            }
            val encoding = o.optString("encoding").lowercase(Locale.ROOT)
            val rawContent = o.optString("content")
            val decoded = when {
                encoding == "base64" && rawContent.isNotBlank() -> {
                    val stripped = rawContent.replace("\n", "").replace("\r", "").trim()
                    val bytes = Base64.decode(stripped, Base64.DEFAULT)
                    if (bytes.size > MAX_RAW_FILE_BYTES) {
                        String(bytes, 0, MAX_RAW_FILE_BYTES, Charsets.UTF_8)
                    } else {
                        String(bytes, Charsets.UTF_8)
                    }
                }
                else -> rawContent
            }
            val limit = maxChars.coerceIn(256, MAX_FILE_CHARS)
            val truncated = decoded.length > limit || o.optLong("size", 0L) > MAX_RAW_FILE_BYTES
            GitHubFileContent(
                path = o.optString("path", cleanPath),
                sha = o.optString("sha"),
                size = o.optLong("size", 0L),
                content = decoded.take(limit),
                truncated = truncated,
                htmlUrl = o.optString("html_url")
            )
        }
    }

    suspend fun searchCode(
        token: String,
        query: String,
        repoFullName: String? = null,
        perPage: Int = 10
    ): ConnectorResult<List<GitHubCodeSearchHit>> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        val cleanQuery = query.trim().take(256)
        if (cleanQuery.isBlank()) {
            return@withContext ConnectorResult.Error("Search query cannot be empty.", 400)
        }
        val scopedQuery = repoFullName?.trim()?.takeIf { it.isNotBlank() }?.let { rawRepo ->
            val parts = rawRepo.split("/")
            if (parts.size == 2 && isValidSegment(parts[0]) && isValidSegment(parts[1])) {
                if (cleanQuery.contains("repo:", ignoreCase = true)) cleanQuery else "$cleanQuery repo:${parts[0]}/${parts[1]}"
            } else {
                return@withContext ConnectorResult.Error("Invalid repository filter. Use owner/repo.", 400)
            }
        } ?: cleanQuery
        val encodedQ = URLEncoder.encode(scopedQuery, "UTF-8")
        val limit = perPage.coerceIn(1, 30)
        executeJsonGet(
            url = "$cleanBase/search/code?q=$encodedQ&per_page=$limit",
            token = cleanToken,
            context = "search code",
            acceptHeader = "application/vnd.github.text-match+json"
        ) { body ->
            val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
            val out = ArrayList<GitHubCodeSearchHit>(items.length())
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val matches = o.optJSONArray("text_matches") ?: JSONArray()
                val snippets = ArrayList<String>(matches.length())
                for (j in 0 until minOf(matches.length(), 3)) {
                    val frag = matches.optJSONObject(j)?.optString("fragment").orEmpty().trim()
                    if (frag.isNotBlank()) snippets.add(frag.take(260))
                }
                out.add(
                    GitHubCodeSearchHit(
                        repository = o.optJSONObject("repository")?.optString("full_name").orEmpty(),
                        path = o.optString("path"),
                        sha = o.optString("sha"),
                        htmlUrl = o.optString("html_url"),
                        snippets = snippets
                    )
                )
            }
            out
        }
    }

    suspend fun listIssues(
        token: String,
        owner: String,
        repo: String,
        state: String = "open",
        perPage: Int = 20
    ): ConnectorResult<List<GitHubIssueSummary>> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val safeState = normalizeState(state)
        val limit = perPage.coerceIn(1, 50)
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/issues?state=$safeState&per_page=$limit&sort=updated",
            token = cleanToken,
            context = "list issues"
        ) { body ->
            val arr = JSONArray(body)
            val out = ArrayList<GitHubIssueSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // GitHub's /issues endpoint also returns pull requests; exclude them here.
                if (o.has("pull_request") && !o.isNull("pull_request")) continue
                out.add(parseIssueSummary(o))
            }
            out
        }
    }

    suspend fun getIssue(
        token: String,
        owner: String,
        repo: String,
        issueNumber: Int
    ): ConnectorResult<GitHubIssueDetail> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (issueNumber <= 0) {
            return@withContext ConnectorResult.Error("Issue number must be positive.", 400)
        }
        val issueRes = executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/issues/$issueNumber",
            token = cleanToken,
            context = "read issue"
        ) { body -> parseIssueSummary(JSONObject(body)) }
        val issue = when (issueRes) {
            is ConnectorResult.Success -> issueRes.data
            is ConnectorResult.Error -> return@withContext issueRes
        }
        val commentsRes = executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/issues/$issueNumber/comments?per_page=20",
            token = cleanToken,
            context = "read issue comments"
        ) { body ->
            val arr = JSONArray(body)
            val list = ArrayList<GitHubIssueComment>(arr.length())
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                list.add(
                    GitHubIssueComment(
                        id = c.optLong("id"),
                        author = c.optJSONObject("user")?.optString("login").orEmpty(),
                        body = c.optString("body").take(1_200),
                        createdAt = c.optString("created_at"),
                        htmlUrl = c.optString("html_url")
                    )
                )
            }
            list
        }
        val comments = when (commentsRes) {
            is ConnectorResult.Success -> commentsRes.data
            is ConnectorResult.Error -> emptyList()
        }
        ConnectorResult.Success(GitHubIssueDetail(issue = issue, comments = comments))
    }

    suspend fun createIssue(
        token: String,
        owner: String,
        repo: String,
        title: String,
        body: String = "",
        labels: List<String> = emptyList()
    ): ConnectorResult<GitHubIssueSummary> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isBlank()) {
            return@withContext ConnectorResult.Error("Issue title cannot be empty.", 400)
        }
        val payload = JSONObject()
            .put("title", cleanTitle)
            .put("body", body.trim().take(8_000))
        val cleanLabels = labels.map { it.trim().take(50) }.filter { it.isNotBlank() }.take(10)
        if (cleanLabels.isNotEmpty()) {
            val labelArr = JSONArray()
            cleanLabels.forEach { labelArr.put(it) }
            payload.put("labels", labelArr)
        }
        executeJsonPost(
            url = "$cleanBase/repos/$owner/$repo/issues",
            token = cleanToken,
            payload = payload,
            context = "create issues"
        ) { resp -> parseIssueSummary(JSONObject(resp)) }
    }

    suspend fun commentOnIssue(
        token: String,
        owner: String,
        repo: String,
        issueNumber: Int,
        body: String
    ): ConnectorResult<GitHubIssueComment> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (issueNumber <= 0) {
            return@withContext ConnectorResult.Error("Issue or PR number must be positive.", 400)
        }
        val cleanBody = body.trim().take(8_000)
        if (cleanBody.isBlank()) {
            return@withContext ConnectorResult.Error("Comment text cannot be empty.", 400)
        }
        executeJsonPost(
            url = "$cleanBase/repos/$owner/$repo/issues/$issueNumber/comments",
            token = cleanToken,
            payload = JSONObject().put("body", cleanBody),
            context = "comment on issues"
        ) { resp ->
            val c = JSONObject(resp)
            GitHubIssueComment(
                id = c.optLong("id"),
                author = c.optJSONObject("user")?.optString("login").orEmpty(),
                body = c.optString("body").take(1_200),
                createdAt = c.optString("created_at"),
                htmlUrl = c.optString("html_url")
            )
        }
    }

    suspend fun listPullRequests(
        token: String,
        owner: String,
        repo: String,
        state: String = "open",
        perPage: Int = 20
    ): ConnectorResult<List<GitHubPullRequestSummary>> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val safeState = normalizeState(state)
        val limit = perPage.coerceIn(1, 50)
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/pulls?state=$safeState&per_page=$limit&sort=updated",
            token = cleanToken,
            context = "list pull requests"
        ) { body ->
            val arr = JSONArray(body)
            val out = ArrayList<GitHubPullRequestSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(parsePullRequest(o))
            }
            out
        }
    }

    suspend fun getPullRequest(
        token: String,
        owner: String,
        repo: String,
        pullNumber: Int
    ): ConnectorResult<GitHubPullRequestSummary> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (pullNumber <= 0) {
            return@withContext ConnectorResult.Error("Pull request number must be positive.", 400)
        }
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/pulls/$pullNumber",
            token = cleanToken,
            context = "read pull request"
        ) { body -> parsePullRequest(JSONObject(body)) }
    }

    suspend fun createPullRequest(
        token: String,
        owner: String,
        repo: String,
        title: String,
        head: String,
        base: String,
        body: String = "",
        draft: Boolean = false
    ): ConnectorResult<GitHubPullRequestSummary> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val cleanTitle = title.trim().take(200)
        val cleanHead = head.trim()
        val cleanBaseBranch = base.trim()
        if (cleanTitle.isBlank() || cleanHead.isBlank() || cleanBaseBranch.isBlank()) {
            return@withContext ConnectorResult.Error("Pull request title, head branch, and base branch are required.", 400)
        }
        val payload = JSONObject()
            .put("title", cleanTitle)
            .put("head", cleanHead)
            .put("base", cleanBaseBranch)
            .put("body", body.trim().take(8_000))
            .put("draft", draft)
        executeJsonPost(
            url = "$cleanBase/repos/$owner/$repo/pulls",
            token = cleanToken,
            payload = payload,
            context = "create pull requests"
        ) { resp -> parsePullRequest(JSONObject(resp)) }
    }

    suspend fun updateIssue(
        token: String,
        owner: String,
        repo: String,
        issueNumber: Int,
        title: String? = null,
        body: String? = null,
        state: String? = null,
        labels: List<String>? = null
    ): ConnectorResult<GitHubIssueSummary> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (issueNumber <= 0) {
            return@withContext ConnectorResult.Error("Issue number must be positive.", 400)
        }
        val payload = JSONObject()
        title?.trim()?.takeIf { it.isNotBlank() }?.let { payload.put("title", it.take(200)) }
        body?.let { payload.put("body", it.trim().take(8_000)) }
        state?.trim()?.lowercase(Locale.ROOT)?.takeIf { it == "open" || it == "closed" }?.let {
            payload.put("state", it)
        }
        if (labels != null) {
            val labelArr = JSONArray()
            labels.map { it.trim().take(50) }.filter { it.isNotBlank() }.take(10).forEach { labelArr.put(it) }
            payload.put("labels", labelArr)
        }
        if (payload.length() == 0) {
            return@withContext ConnectorResult.Error("Provide at least one field to update (title, body, state, or labels).", 400)
        }
        executeJsonMethod(
            url = "$cleanBase/repos/$owner/$repo/issues/$issueNumber",
            method = "PATCH",
            token = cleanToken,
            payload = payload,
            context = "update issue"
        ) { resp -> parseIssueSummary(JSONObject(resp)) }
    }

    suspend fun updatePullRequest(
        token: String,
        owner: String,
        repo: String,
        pullNumber: Int,
        title: String? = null,
        body: String? = null,
        state: String? = null
    ): ConnectorResult<GitHubPullRequestSummary> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (pullNumber <= 0) {
            return@withContext ConnectorResult.Error("Pull request number must be positive.", 400)
        }
        val payload = JSONObject()
        title?.trim()?.takeIf { it.isNotBlank() }?.let { payload.put("title", it.take(200)) }
        body?.let { payload.put("body", it.trim().take(8_000)) }
        state?.trim()?.lowercase(Locale.ROOT)?.takeIf { it == "open" || it == "closed" }?.let {
            payload.put("state", it)
        }
        if (payload.length() == 0) {
            return@withContext ConnectorResult.Error("Provide at least one field to update (title, body, or state).", 400)
        }
        executeJsonMethod(
            url = "$cleanBase/repos/$owner/$repo/pulls/$pullNumber",
            method = "PATCH",
            token = cleanToken,
            payload = payload,
            context = "update pull request"
        ) { resp -> parsePullRequest(JSONObject(resp)) }
    }

    suspend fun mergePullRequest(
        token: String,
        owner: String,
        repo: String,
        pullNumber: Int,
        commitTitle: String? = null,
        mergeMethod: String = "merge"
    ): ConnectorResult<GitHubMergeResult> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        if (pullNumber <= 0) {
            return@withContext ConnectorResult.Error("Pull request number must be positive.", 400)
        }
        val safeMethod = when (mergeMethod.trim().lowercase(Locale.ROOT)) {
            "squash" -> "squash"
            "rebase" -> "rebase"
            else -> "merge"
        }
        val payload = JSONObject().put("merge_method", safeMethod)
        commitTitle?.trim()?.takeIf { it.isNotBlank() }?.let { payload.put("commit_title", it.take(200)) }
        executeJsonMethod(
            url = "$cleanBase/repos/$owner/$repo/pulls/$pullNumber/merge",
            method = "PUT",
            token = cleanToken,
            payload = payload,
            context = "merge pull request"
        ) { resp ->
            val obj = JSONObject(resp)
            GitHubMergeResult(
                merged = obj.optBoolean("merged", false),
                sha = obj.optString("sha"),
                message = obj.optString("message").ifBlank { "Pull request #$pullNumber merged." }
            )
        }
    }

    suspend fun listCommits(
        token: String,
        owner: String,
        repo: String,
        branch: String? = null,
        path: String? = null,
        perPage: Int = 15
    ): ConnectorResult<List<GitHubCommitSummary>> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val params = mutableListOf("per_page=${perPage.coerceIn(1, 40)}")
        branch?.trim()?.takeIf { it.isNotBlank() }?.let {
            params += "sha=${URLEncoder.encode(it, "UTF-8")}"
        }
        path?.trim()?.takeIf { it.isNotBlank() }?.let {
            val safe = sanitizeRepoPath(it)
                ?: return@withContext ConnectorResult.Error("Invalid file path.", 400)
            params += "path=${URLEncoder.encode(safe, "UTF-8")}"
        }
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/commits?${params.joinToString("&")}",
            token = cleanToken,
            context = "list commits"
        ) { body ->
            val arr = JSONArray(body)
            val out = ArrayList<GitHubCommitSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(parseCommitSummary(o))
            }
            out
        }
    }

    suspend fun getCommit(
        token: String,
        owner: String,
        repo: String,
        sha: String
    ): ConnectorResult<GitHubCommitDetail> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.", 401)
        if (!isValidSegment(owner) || !isValidSegment(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.", 400)
        }
        val cleanSha = sha.trim()
        if (!SHA_REGEX.matches(cleanSha)) {
            return@withContext ConnectorResult.Error("Invalid commit SHA.", 400)
        }
        executeJsonGet(
            url = "$cleanBase/repos/$owner/$repo/commits/$cleanSha",
            token = cleanToken,
            context = "inspect commit"
        ) { body ->
            val o = JSONObject(body)
            val stats = o.optJSONObject("stats")
            val filesArr = o.optJSONArray("files") ?: JSONArray()
            val files = ArrayList<GitHubCommitFile>(minOf(filesArr.length(), MAX_COMMIT_FILES))
            for (i in 0 until minOf(filesArr.length(), MAX_COMMIT_FILES)) {
                val f = filesArr.optJSONObject(i) ?: continue
                files.add(
                    GitHubCommitFile(
                        filename = f.optString("filename"),
                        status = f.optString("status"),
                        additions = f.optInt("additions"),
                        deletions = f.optInt("deletions"),
                        patch = f.optString("patch").take(MAX_PATCH_CHARS)
                    )
                )
            }
            GitHubCommitDetail(
                commit = parseCommitSummary(o),
                additions = stats?.optInt("additions") ?: 0,
                deletions = stats?.optInt("deletions") ?: 0,
                totalChanges = stats?.optInt("total") ?: 0,
                files = files
            )
        }
    }

    private fun <T> executeJsonGet(
        url: String,
        token: String,
        context: String,
        acceptHeader: String = "application/vnd.github+json",
        parse: (String) -> T
    ): ConnectorResult<T> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(url, "GET", token, acceptHeader)
            val code = conn.responseCode
            val body = readBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, extractErrorMessage(body, "GitHub request failed (HTTP $code)."), context),
                    code
                )
            }
            ConnectorResult.Success(parse(body))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IllegalArgumentException) {
            ConnectorResult.Error(e.message?.take(240) ?: "Invalid GitHub request.", 400)
        } catch (e: SocketTimeoutException) {
            ConnectorResult.Error("Timed out reaching GitHub API. Check your connection.", 0)
        } catch (e: UnknownHostException) {
            ConnectorResult.Error("No internet connection or GitHub API is unreachable.", 0)
        } catch (e: IOException) {
            AppLog.w(TAG, "$context IO error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Network error while contacting GitHub.", 0)
        } catch (e: Exception) {
            AppLog.w(TAG, "$context error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Failed to $context from GitHub.", 0)
        } finally {
            conn?.disconnect()
        }
    }

    private fun <T> executeJsonPost(
        url: String,
        token: String,
        payload: JSONObject,
        context: String,
        parse: (String) -> T
    ): ConnectorResult<T> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(url, "POST", token, "application/vnd.github+json")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    GitHubBranchPolicy.friendlyGitHubError(code, extractErrorMessage(body, "GitHub request failed (HTTP $code)."), context),
                    code
                )
            }
            ConnectorResult.Success(parse(body))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SocketTimeoutException) {
            ConnectorResult.Error("Timed out reaching GitHub API. Check your connection.", 0)
        } catch (e: UnknownHostException) {
            ConnectorResult.Error("No internet connection or GitHub API is unreachable.", 0)
        } catch (e: IOException) {
            AppLog.w(TAG, "$context IO error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Network error while contacting GitHub.", 0)
        } catch (e: Exception) {
            AppLog.w(TAG, "$context error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Failed to $context on GitHub.", 0)
        } finally {
            conn?.disconnect()
        }
    }

    private fun <T> executeJsonMethod(
        url: String,
        method: String,
        token: String,
        payload: JSONObject,
        context: String,
        parse: (String) -> T
    ): ConnectorResult<T> {
        val allowedLocal = allowLocalHttpForTesting &&
            (url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:"))
        require(url.startsWith("https://") || allowedLocal) {
            "Only HTTPS GitHub endpoints are permitted."
        }
        return try {
            val bodyObj = payload.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())
            val req = Request.Builder()
                .url(url)
                .method(method, bodyObj)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "DuneAndroidApp/1.0")
                .build()
            writeClient.newCall(req).execute().use { resp ->
                val code = resp.code
                val respBody = resp.body?.string().orEmpty()
                if (code !in 200..299) {
                    return ConnectorResult.Error(
                        GitHubBranchPolicy.friendlyGitHubError(
                            code,
                            extractErrorMessage(respBody, "GitHub request failed (HTTP $code)."),
                            context
                        ),
                        code
                    )
                }
                ConnectorResult.Success(parse(respBody))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SocketTimeoutException) {
            ConnectorResult.Error("Timed out reaching GitHub API. Check your connection.", 0)
        } catch (e: UnknownHostException) {
            ConnectorResult.Error("No internet connection or GitHub API is unreachable.", 0)
        } catch (e: IOException) {
            AppLog.w(TAG, "$context IO error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Network error while contacting GitHub.", 0)
        } catch (e: Exception) {
            AppLog.w(TAG, "$context error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Failed to $context on GitHub.", 0)
        }
    }

    private fun openConnection(urlStr: String, method: String, token: String, acceptHeader: String): HttpURLConnection {
        val allowedLocal = allowLocalHttpForTesting &&
            (urlStr.startsWith("http://127.0.0.1:") || urlStr.startsWith("http://localhost:"))
        require(urlStr.startsWith("https://") || allowedLocal) {
            "Only HTTPS GitHub endpoints are permitted."
        }
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.requestMethod = method
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", acceptHeader)
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun extractErrorMessage(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return runCatching {
            val obj = JSONObject(raw)
            obj.optString("message").ifBlank { fallback }
        }.getOrDefault(fallback).take(220)
    }

    private fun parseIssueSummary(o: JSONObject): GitHubIssueSummary {
        val labelsArr = o.optJSONArray("labels") ?: JSONArray()
        val labels = ArrayList<String>(labelsArr.length())
        for (i in 0 until labelsArr.length()) {
            val name = labelsArr.optJSONObject(i)?.optString("name").orEmpty().trim()
            if (name.isNotBlank()) labels.add(name)
        }
        return GitHubIssueSummary(
            number = o.optInt("number"),
            title = o.optString("title"),
            state = o.optString("state"),
            author = o.optJSONObject("user")?.optString("login").orEmpty(),
            body = o.optString("body").take(2_000),
            labels = labels,
            commentsCount = o.optInt("comments"),
            htmlUrl = o.optString("html_url"),
            updatedAt = o.optString("updated_at")
        )
    }

    private fun parsePullRequest(o: JSONObject): GitHubPullRequestSummary = GitHubPullRequestSummary(
        number = o.optInt("number"),
        title = o.optString("title"),
        state = o.optString("state"),
        author = o.optJSONObject("user")?.optString("login").orEmpty(),
        body = o.optString("body").take(2_000),
        headRef = o.optJSONObject("head")?.optString("ref").orEmpty(),
        baseRef = o.optJSONObject("base")?.optString("ref").orEmpty(),
        isDraft = o.optBoolean("draft", false),
        htmlUrl = o.optString("html_url"),
        updatedAt = o.optString("updated_at")
    )

    private fun parseCommitSummary(o: JSONObject): GitHubCommitSummary {
        val commitObj = o.optJSONObject("commit")
        val authorObj = commitObj?.optJSONObject("author")
        val login = o.optJSONObject("author")?.optString("login").orEmpty()
        return GitHubCommitSummary(
            sha = o.optString("sha"),
            message = commitObj?.optString("message").orEmpty().take(500),
            author = login.ifBlank { authorObj?.optString("name").orEmpty() },
            date = authorObj?.optString("date").orEmpty(),
            htmlUrl = o.optString("html_url")
        )
    }

    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        private const val TAG = "GitHubRestClient"
        private const val TIMEOUT_MS = 15_000
        private const val MAX_FILE_CHARS = 12_000
        private const val MAX_RAW_FILE_BYTES = 65_536
        private const val MAX_COMMIT_FILES = 25
        private const val MAX_PATCH_CHARS = 2_000
        private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]{1,100}$")
        private val SHA_REGEX = Regex("^[0-9a-fA-F]{4,64}$")

        fun isValidSegment(value: String): Boolean = SAFE_SEGMENT_REGEX.matches(value.trim())

        fun sanitizeRepoPath(raw: String): String? {
            val normalized = raw.trim().replace('\\', '/').trimStart('/')
            if (!isValidRepoPath(normalized)) return null
            return normalized.take(240)
        }

        private fun isValidRepoPath(path: String): Boolean {
            if (path.isBlank() || path.contains("..") || path.contains('\u0000')) return false
            if (path.any { it < ' ' }) return false
            return true
        }

        private fun encodePathSegments(path: String): String =
            path.split("/").filter { it.isNotBlank() }.joinToString("/") { URLEncoder.encode(it, "UTF-8") }

        private fun normalizeState(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
            "closed" -> "closed"
            "all" -> "all"
            else -> "open"
        }
    }
}

/**
 * Builds the model-driven GitHub [TypedConnectorToolProvider] plugged into Dune's shared [ToolRegistry].
 * - Read tools wrap external GitHub content in [UntrustedDataBoundary] so issues, PRs, READMEs,
 *   and code snippets are treated strictly as data.
 * - Mutating tools require explicit user confirmation via [ConnectorConfirmationGate].
 * - HTTP 401 marks the GitHub token expired and asks the user to reconnect.
 */
object GitHubConnectorTools {

    fun createProvider(
        confirmationGate: ConnectorConfirmationGate,
        tokenProvider: () -> String? = { ExternalConnectorCredentials.gitHubToken },
        isExpiredProvider: () -> Boolean = { ExternalConnectorCredentials.isGitHubExpired() },
        onTokenExpired: () -> Unit = { ExternalConnectorCredentials.markGitHubExpired() },
        gitHubService: GitHubConnectorService = GitHubConnectorService(),
        restClient: GitHubRestClient = GitHubRestClient(),
        defaultRepoProvider: () -> GitHubRepoSummary? = { null },
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider: () -> ConnectorConnectionStatus = {
            when {
                !tokenProvider().isNullOrBlank() -> ConnectorConnectionStatus.CONNECTED
                isExpiredProvider() -> ConnectorConnectionStatus.TOKEN_EXPIRED
                else -> ConnectorConnectionStatus.NOT_CONNECTED
            }
        }

        fun requireToken(): String? = tokenProvider()?.trim()?.takeIf { it.isNotBlank() }

        fun resolveRepo(args: JSONObject): Pair<String, String>? {
            val rawOwner = args.optString("owner").trim()
            val rawRepo = args.optString("repo").trim()
            if (rawOwner.isNotBlank() && rawRepo.isNotBlank()) {
                return if (GitHubRestClient.isValidSegment(rawOwner) && GitHubRestClient.isValidSegment(rawRepo)) {
                    rawOwner to rawRepo
                } else null
            }
            val fallback = defaultRepoProvider()
            if (fallback != null && fallback.owner.isNotBlank() && fallback.name.isNotBlank()) {
                return fallback.owner to fallback.name
            }
            return null
        }

        fun mapError(code: Int, message: String): ConnectorToolResult = when (code) {
            401 -> {
                onTokenExpired()
                ConnectorToolResult.AuthRequired(
                    connector = ConnectorId.GITHUB,
                    reason = "GitHub token expired or invalid. Please reconnect.",
                    expired = true
                )
            }
            403 -> ConnectorToolResult.Error(ConnectorErrorCode.PERMISSION_DENIED, message)
            404 -> ConnectorToolResult.Error(ConnectorErrorCode.NOT_FOUND, message)
            429 -> ConnectorToolResult.Error(ConnectorErrorCode.RATE_LIMITED, message)
            400, 422 -> ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, message)
            0 -> ConnectorToolResult.Error(ConnectorErrorCode.NETWORK_ERROR, message)
            else -> ConnectorToolResult.Error(ConnectorErrorCode.API_ERROR, message)
        }

        fun resolveSafeWriteBranch(args: JSONObject, repoName: String): Pair<String, Boolean> {
            val defaultBranch = args.optString("default_branch").trim()
                .ifBlank { defaultRepoProvider()?.defaultBranch.orEmpty() }
                .ifBlank { "main" }
            val allowMain = args.optBoolean("allow_main", false)
            val requested = args.optString("branch").trim()
            val target = GitHubBranchPolicy.chooseTargetBranch(
                projectName = repoName,
                defaultBranch = defaultBranch,
                requestedBranch = requested,
                allowMainBranch = allowMain,
                reuseExistingPreferred = true
            )
            return target to allowMain
        }

        val specs = listOf(
            ConnectorToolSpec(
                name = "github_get_profile",
                description = "Get the authenticated GitHub user's profile (username, name, URL).",
                parameters = emptyMap(),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = {
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    when (val res = gitHubService.verifyAndGetUser(token)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("login", res.data.login)
                                .put("name", res.data.name)
                                .put("url", res.data.htmlUrl)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_repos",
                description = "List GitHub repositories accessible to the user, sorted by recently updated.",
                parameters = mapOf(
                    "per_page" to Schema.integer("Max repositories to return (1-50, default 20).")
                ),
                optionalParameters = listOf("per_page"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val limit = args.optInt("per_page", 20).coerceIn(1, 50)
                    when (val res = gitHubService.listRepos(token, limit)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { r ->
                                arr.put(
                                    JSONObject()
                                        .put("full_name", r.fullName)
                                        .put("owner", r.owner)
                                        .put("name", r.name)
                                        .put("description", r.description)
                                        .put("default_branch", r.defaultBranch)
                                        .put("private", r.isPrivate)
                                        .put("language", r.language)
                                        .put("url", r.htmlUrl)
                                )
                            }
                            ConnectorToolResult.Ok(JSONObject().put("repos", arr).put("count", arr.length()))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_branches",
                description = "List branches in a GitHub repository (defaults to selected repo if omitted).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner or org login."),
                    "repo" to Schema.string("Repository name.")
                ),
                optionalParameters = listOf("owner", "repo"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    when (val res = gitHubService.listBranches(token, owner, repo)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { b ->
                                arr.put(
                                    JSONObject()
                                        .put("name", b.name)
                                        .put("sha", b.sha)
                                        .put("protected", b.isProtected)
                                )
                            }
                            ConnectorToolResult.Ok(JSONObject().put("repo", "$owner/$repo").put("branches", arr))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_files",
                description = "List files and directories at a path in a GitHub repository.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "path" to Schema.string("Directory path (empty for root)."),
                    "ref" to Schema.string("Optional branch, tag, or commit SHA.")
                ),
                optionalParameters = listOf("owner", "repo", "path", "ref"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val path = args.optString("path").trim()
                    val ref = args.optString("ref").trim().takeIf { it.isNotBlank() }
                    when (val res = restClient.listDirectory(token, owner, repo, path, ref)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { e ->
                                arr.put(
                                    JSONObject()
                                        .put("name", e.name)
                                        .put("path", e.path)
                                        .put("type", e.type)
                                        .put("size", e.size)
                                        .put("sha", e.sha)
                                        .put("url", e.htmlUrl)
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject().put("repo", "$owner/$repo").put("path", path).put("entries", arr)
                            )
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_read_file",
                description = "Read a text/source file from a GitHub repository (UTF-8 decoded, size-capped).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "path" to Schema.string("File path inside the repository (e.g. README.md or src/App.kt)."),
                    "ref" to Schema.string("Optional branch, tag, or commit SHA.")
                ),
                optionalParameters = listOf("owner", "repo", "ref"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val path = args.optString("path").trim()
                    val ref = args.optString("ref").trim().takeIf { it.isNotBlank() }
                    when (val res = restClient.readFile(token, owner, repo, path, ref)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("repo", "$owner/$repo")
                                .put("path", res.data.path)
                                .put("sha", res.data.sha)
                                .put("size", res.data.size)
                                .put("truncated", res.data.truncated)
                                .put("url", res.data.htmlUrl)
                                .put("content", res.data.content)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_search_code",
                description = "Search code across GitHub or inside a specific repository (owner/repo).",
                parameters = mapOf(
                    "query" to Schema.string("Code search query (e.g. 'Retrofit' or 'fun login')."),
                    "repo_full_name" to Schema.string("Optional filter formatted as owner/repo."),
                    "per_page" to Schema.integer("Max matches to return (1-30, default 10).")
                ),
                optionalParameters = listOf("repo_full_name", "per_page"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val query = args.optString("query").trim()
                    val repoFilter = args.optString("repo_full_name").trim().takeIf { it.isNotBlank() }
                    val limit = args.optInt("per_page", 10).coerceIn(1, 30)
                    when (val res = restClient.searchCode(token, query, repoFilter, limit)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { hit ->
                                arr.put(
                                    JSONObject()
                                        .put("repository", hit.repository)
                                        .put("path", hit.path)
                                        .put("sha", hit.sha)
                                        .put("url", hit.htmlUrl)
                                        .put("snippets", JSONArray(hit.snippets))
                                )
                            }
                            ConnectorToolResult.Ok(JSONObject().put("query", query).put("matches", arr))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_issues",
                description = "List issues in a GitHub repository (excludes pull requests).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "state" to Schema.enumeration(listOf("open", "closed", "all"), "Issue state filter."),
                    "per_page" to Schema.integer("Max issues to return (1-50, default 20).")
                ),
                optionalParameters = listOf("owner", "repo", "state", "per_page"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val state = args.optString("state", "open")
                    val limit = args.optInt("per_page", 20).coerceIn(1, 50)
                    when (val res = restClient.listIssues(token, owner, repo, state, limit)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { arr.put(issueToJson(it)) }
                            ConnectorToolResult.Ok(JSONObject().put("repo", "$owner/$repo").put("issues", arr))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_get_issue",
                description = "Read a single GitHub issue and its recent comments.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "issue_number" to Schema.integer("Issue number.")
                ),
                optionalParameters = listOf("owner", "repo"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val number = args.optInt("issue_number", 0)
                    when (val res = restClient.getIssue(token, owner, repo, number)) {
                        is ConnectorResult.Success -> {
                            val commentsArr = JSONArray()
                            res.data.comments.forEach { c ->
                                commentsArr.put(
                                    JSONObject()
                                        .put("id", c.id)
                                        .put("author", c.author)
                                        .put("body", c.body)
                                        .put("created_at", c.createdAt)
                                        .put("url", c.htmlUrl)
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("repo", "$owner/$repo")
                                    .put("issue", issueToJson(res.data.issue))
                                    .put("comments", commentsArr)
                            )
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_prs",
                description = "List pull requests in a GitHub repository.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "state" to Schema.enumeration(listOf("open", "closed", "all"), "PR state filter."),
                    "per_page" to Schema.integer("Max PRs to return (1-50, default 20).")
                ),
                optionalParameters = listOf("owner", "repo", "state", "per_page"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val state = args.optString("state", "open")
                    val limit = args.optInt("per_page", 20).coerceIn(1, 50)
                    when (val res = restClient.listPullRequests(token, owner, repo, state, limit)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { arr.put(prToJson(it)) }
                            ConnectorToolResult.Ok(JSONObject().put("repo", "$owner/$repo").put("pull_requests", arr))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_get_pr",
                description = "Read details of a single pull request in a GitHub repository.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "pull_number" to Schema.integer("Pull request number.")
                ),
                optionalParameters = listOf("owner", "repo"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val number = args.optInt("pull_number", 0)
                    when (val res = restClient.getPullRequest(token, owner, repo, number)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject().put("repo", "$owner/$repo").put("pull_request", prToJson(res.data))
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_list_commits",
                description = "List recent commits in a GitHub repository, optionally filtered by branch or file path.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "branch" to Schema.string("Optional branch or commit SHA."),
                    "path" to Schema.string("Optional file path to filter history."),
                    "per_page" to Schema.integer("Max commits to return (1-40, default 15).")
                ),
                optionalParameters = listOf("owner", "repo", "branch", "path", "per_page"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val branch = args.optString("branch").trim().takeIf { it.isNotBlank() }
                    val path = args.optString("path").trim().takeIf { it.isNotBlank() }
                    val limit = args.optInt("per_page", 15).coerceIn(1, 40)
                    when (val res = restClient.listCommits(token, owner, repo, branch, path, limit)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { c ->
                                arr.put(
                                    JSONObject()
                                        .put("sha", c.sha)
                                        .put("message", c.message)
                                        .put("author", c.author)
                                        .put("date", c.date)
                                        .put("url", c.htmlUrl)
                                )
                            }
                            ConnectorToolResult.Ok(JSONObject().put("repo", "$owner/$repo").put("commits", arr))
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_get_commit",
                description = "Inspect a specific commit including changed files and diff patches.",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "sha" to Schema.string("Commit SHA (full or short).")
                ),
                optionalParameters = listOf("owner", "repo"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "github",
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val sha = args.optString("sha").trim()
                    when (val res = restClient.getCommit(token, owner, repo, sha)) {
                        is ConnectorResult.Success -> {
                            val filesArr = JSONArray()
                            res.data.files.forEach { f ->
                                filesArr.put(
                                    JSONObject()
                                        .put("filename", f.filename)
                                        .put("status", f.status)
                                        .put("additions", f.additions)
                                        .put("deletions", f.deletions)
                                        .put("patch", f.patch)
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("repo", "$owner/$repo")
                                    .put("sha", res.data.commit.sha)
                                    .put("message", res.data.commit.message)
                                    .put("author", res.data.commit.author)
                                    .put("date", res.data.commit.date)
                                    .put("additions", res.data.additions)
                                    .put("deletions", res.data.deletions)
                                    .put("total_changes", res.data.totalChanges)
                                    .put("files", filesArr)
                                    .put("url", res.data.commit.htmlUrl)
                            )
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_create_repo",
                description = "Create a new GitHub repository (requires user confirmation).",
                parameters = mapOf(
                    "name" to Schema.string("Repository name."),
                    "description" to Schema.string("Optional description."),
                    "private" to Schema.boolean("Create as private repository (default true).")
                ),
                optionalParameters = listOf("description", "private"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val name = args.optString("name").trim()
                    val isPriv = args.optBoolean("private", true)
                    "Create GitHub repo '$name'" to "Visibility: ${if (isPriv) "Private" else "Public"}\nDescription: ${args.optString("description").take(200)}"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val name = args.optString("name").trim()
                    val desc = args.optString("description").trim()
                    val isPrivate = args.optBoolean("private", true)
                    when (val res = gitHubService.createRepo(token, name, desc, isPrivate)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created repository ${res.data.fullName}")
                                .put("full_name", res.data.fullName)
                                .put("url", res.data.htmlUrl)
                                .put("default_branch", res.data.defaultBranch)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_create_branch",
                description = "Create a new branch from a base branch (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "branch" to Schema.string("New branch name."),
                    "base_branch" to Schema.string("Base branch (default 'main').")
                ),
                optionalParameters = listOf("owner", "repo", "base_branch"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val branch = args.optString("branch").trim()
                    val base = args.optString("base_branch", "main").trim().ifBlank { "main" }
                    "Create branch '$branch' in $repo" to "Branched from: $base"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val newBranch = args.optString("branch").trim()
                    val baseBranch = args.optString("base_branch", "main").trim().ifBlank { "main" }
                    when (val res = gitHubService.createBranch(token, owner, repo, newBranch, baseBranch)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created branch '${res.data.name}' in $owner/$repo")
                                .put("branch", res.data.name)
                                .put("sha", res.data.sha)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_create_issue",
                description = "Create a new GitHub issue (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "title" to Schema.string("Issue title."),
                    "body" to Schema.string("Issue description/body."),
                    "labels" to Schema.array(Schema.string("Label name."), "Optional labels.")
                ),
                optionalParameters = listOf("owner", "repo", "body", "labels"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val title = args.optString("title").trim()
                    "Create issue in $repo" to "Title: $title\n\n${args.optString("body").take(350)}"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val labelsArr = args.optJSONArray("labels")
                    val labels = buildList {
                        if (labelsArr != null) {
                            for (i in 0 until labelsArr.length()) {
                                val lbl = labelsArr.optString(i).trim()
                                if (lbl.isNotBlank()) add(lbl)
                            }
                        }
                    }
                    when (val res = restClient.createIssue(token, owner, repo, args.optString("title"), args.optString("body"), labels)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created issue #${res.data.number} in $owner/$repo")
                                .put("issue", issueToJson(res.data))
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_comment_issue",
                description = "Post a comment on a GitHub issue or pull request (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "issue_number" to Schema.integer("Issue or PR number."),
                    "body" to Schema.string("Comment markdown body.")
                ),
                optionalParameters = listOf("owner", "repo"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val num = args.optInt("issue_number", 0)
                    "Comment on #$num in $repo" to args.optString("body").take(400)
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val num = args.optInt("issue_number", 0)
                    when (val res = restClient.commentOnIssue(token, owner, repo, num, args.optString("body"))) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Posted comment on #$num in $owner/$repo")
                                .put("comment_id", res.data.id)
                                .put("url", res.data.htmlUrl)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_create_pr",
                description = "Open a new pull request in a GitHub repository (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "title" to Schema.string("Pull request title."),
                    "head" to Schema.string("Source branch containing changes."),
                    "base" to Schema.string("Target branch (e.g. main)."),
                    "body" to Schema.string("Optional PR description."),
                    "draft" to Schema.boolean("Open as draft PR (default false).")
                ),
                optionalParameters = listOf("owner", "repo", "body", "draft"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val head = args.optString("head").trim()
                    val base = args.optString("base").trim()
                    "Open PR in $repo ($head -> $base)" to "Title: ${args.optString("title").trim()}\n\n${args.optString("body").take(350)}"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    when (
                        val res = restClient.createPullRequest(
                            token = token,
                            owner = owner,
                            repo = repo,
                            title = args.optString("title"),
                            head = args.optString("head"),
                            base = args.optString("base"),
                            body = args.optString("body"),
                            draft = args.optBoolean("draft", false)
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Opened PR #${res.data.number} in $owner/$repo")
                                .put("pull_request", prToJson(res.data))
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_push_file",
                description = "Create or update a file in a GitHub repository on a safe feature branch unless allow_main is true (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "path" to Schema.string("File path inside the repository."),
                    "content" to Schema.string("Complete UTF-8 file content."),
                    "commit_message" to Schema.string("Clear commit message."),
                    "branch" to Schema.string("Target branch (defaults to a safe feature branch, never main unless allow_main=true)."),
                    "allow_main" to Schema.boolean("Only true if the user explicitly asked to push directly to main/master.")
                ),
                optionalParameters = listOf("owner", "repo", "branch", "allow_main"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    val pair = resolveRepo(args)
                    val repoLabel = pair?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val (safeBranch, _) = resolveSafeWriteBranch(args, pair?.second ?: "changes")
                    val path = args.optString("path").trim()
                    val msg = args.optString("commit_message").trim().ifBlank { "Update $path" }
                    "Push '$path' to $repoLabel ($safeBranch)" to "Commit: $msg\nSize: ${args.optString("content").length} chars"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val safePath = GitHubRestClient.sanitizeRepoPath(args.optString("path"))
                        ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                            ConnectorErrorCode.INVALID_PARAMS, "Invalid file path."
                        )
                    val content = args.optString("content")
                    val commitMessage = args.optString("commit_message").trim().ifBlank { "Update $safePath" }
                    val defaultBranch = defaultRepoProvider()?.defaultBranch.orEmpty().ifBlank { "main" }
                    val (targetBranch, allowMain) = resolveSafeWriteBranch(args, repo)
                    val fileItem = DevFileItem(
                        path = safePath,
                        language = safePath.substringAfterLast('.', "text"),
                        content = content
                    )
                    when (
                        val res = gitHubService.pushFiles(
                            token = token,
                            owner = owner,
                            repo = repo,
                            branch = targetBranch,
                            files = listOf(fileItem),
                            commitMessage = commitMessage,
                            defaultBranch = defaultBranch,
                            allowMainBranch = allowMain
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Pushed $safePath to ${res.data.repoFullName} (${res.data.branch})")
                                .put("repo", res.data.repoFullName)
                                .put("branch", res.data.branch)
                                .put("commit_sha", res.data.commitSha)
                                .put("compare_url", res.data.compareUrl)
                                .put("url", res.data.repoUrl)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_update_issue",
                description = "Update an existing GitHub issue's title, body, state (open/closed), or labels (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "issue_number" to Schema.integer("Issue number to update."),
                    "title" to Schema.string("Optional new issue title."),
                    "body" to Schema.string("Optional new issue body."),
                    "state" to Schema.enumeration(listOf("open", "closed"), "Optional issue state."),
                    "labels" to Schema.array(Schema.string("Label name."), "Optional replacement labels.")
                ),
                optionalParameters = listOf("owner", "repo", "title", "body", "state", "labels"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val num = args.optInt("issue_number", 0)
                    val stateNote = args.optString("state").takeIf { it.isNotBlank() }?.let { "State: $it\n" }.orEmpty()
                    "Update issue #$num in $repo" to "${stateNote}${args.optString("title").take(140)}"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val num = args.optInt("issue_number", 0)
                    val labelsArg = if (args.has("labels") && !args.isNull("labels")) {
                        val arr = args.optJSONArray("labels")
                        buildList<String> {
                            if (arr != null) {
                                for (i in 0 until arr.length()) add(arr.optString(i))
                            }
                        }
                    } else null
                    when (
                        val res = restClient.updateIssue(
                            token = token,
                            owner = owner,
                            repo = repo,
                            issueNumber = num,
                            title = if (args.has("title")) args.optString("title") else null,
                            body = if (args.has("body")) args.optString("body") else null,
                            state = if (args.has("state")) args.optString("state") else null,
                            labels = labelsArg
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated issue #${res.data.number} in $owner/$repo")
                                .put("issue", issueToJson(res.data))
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_update_pr",
                description = "Update an existing pull request's title, body, or state (open/closed) (requires user confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "pull_number" to Schema.integer("Pull request number to update."),
                    "title" to Schema.string("Optional new PR title."),
                    "body" to Schema.string("Optional new PR body."),
                    "state" to Schema.enumeration(listOf("open", "closed"), "Optional PR state.")
                ),
                optionalParameters = listOf("owner", "repo", "title", "body", "state"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val num = args.optInt("pull_number", 0)
                    val stateNote = args.optString("state").takeIf { it.isNotBlank() }?.let { "State: $it\n" }.orEmpty()
                    "Update PR #$num in $repo" to "${stateNote}${args.optString("title").take(140)}"
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val num = args.optInt("pull_number", 0)
                    when (
                        val res = restClient.updatePullRequest(
                            token = token,
                            owner = owner,
                            repo = repo,
                            pullNumber = num,
                            title = if (args.has("title")) args.optString("title") else null,
                            body = if (args.has("body")) args.optString("body") else null,
                            state = if (args.has("state")) args.optString("state") else null
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated PR #${res.data.number} in $owner/$repo")
                                .put("pull_request", prToJson(res.data))
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "github_merge_pr",
                description = "Merge a pull request into its base branch (always requires explicit confirmation).",
                parameters = mapOf(
                    "owner" to Schema.string("Repository owner."),
                    "repo" to Schema.string("Repository name."),
                    "pull_number" to Schema.integer("Pull request number to merge."),
                    "commit_title" to Schema.string("Optional merge commit title."),
                    "merge_method" to Schema.enumeration(listOf("merge", "squash", "rebase"), "Merge strategy (default 'merge').")
                ),
                optionalParameters = listOf("owner", "repo", "commit_title", "merge_method"),
                riskLevel = ToolRiskLevel.DESTRUCTIVE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    val repo = resolveRepo(args)?.let { "${it.first}/${it.second}" } ?: "selected repo"
                    val num = args.optInt("pull_number", 0)
                    val method = args.optString("merge_method", "merge").ifBlank { "merge" }
                    "MERGE PR #$num in $repo ($method)" to "This merges the pull request into its target branch."
                },
                execute = { args ->
                    val token = requireToken() ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(
                        ConnectorId.GITHUB, "GitHub is not connected."
                    )
                    val (owner, repo) = resolveRepo(args) ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                        ConnectorErrorCode.INVALID_PARAMS, "Provide valid owner and repo names."
                    )
                    val num = args.optInt("pull_number", 0)
                    when (
                        val res = restClient.mergePullRequest(
                            token = token,
                            owner = owner,
                            repo = repo,
                            pullNumber = num,
                            commitTitle = if (args.has("commit_title")) args.optString("commit_title") else null,
                            mergeMethod = args.optString("merge_method", "merge")
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", res.data.message)
                                .put("merged", res.data.merged)
                                .put("sha", res.data.sha)
                                .put("pull_number", num)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            )
        )

        val defaultRepoRule = defaultRepoProvider()?.fullName?.takeIf { it.isNotBlank() }?.let {
            "Currently selected repo (used when owner/repo are omitted): `$it`."
        } ?: "If the user does not specify a repo, call `github_list_repos` first."

        return TypedConnectorToolProvider(
            connector = ConnectorId.GITHUB,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "$defaultRepoRule Always push to a feature branch unless the user explicitly asks to push to main/master.",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }

    private fun issueToJson(issue: GitHubIssueSummary): JSONObject = JSONObject()
        .put("number", issue.number)
        .put("title", issue.title)
        .put("state", issue.state)
        .put("author", issue.author)
        .put("body", issue.body)
        .put("labels", JSONArray(issue.labels))
        .put("comments", issue.commentsCount)
        .put("url", issue.htmlUrl)
        .put("updated_at", issue.updatedAt)

    private fun prToJson(pr: GitHubPullRequestSummary): JSONObject = JSONObject()
        .put("number", pr.number)
        .put("title", pr.title)
        .put("state", pr.state)
        .put("author", pr.author)
        .put("body", pr.body)
        .put("head", pr.headRef)
        .put("base", pr.baseRef)
        .put("draft", pr.isDraft)
        .put("url", pr.htmlUrl)
        .put("updated_at", pr.updatedAt)
}
