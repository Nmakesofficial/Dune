package com.example.data

import java.net.URLEncoder
import java.util.Locale

/**
 * Pure, testable rules that keep Dune's GitHub pushes safe, conflict-free, and branch-first:
 * - Never push to `main` / `master` / repository default branch unless the user explicitly asks.
 * - Generate clean, valid git branch names with collision-safe suffixes.
 * - Detect natural-language GitHub intent (English & Arabic) for pushing, switching repos,
 *   and explicitly opting into `main`.
 */
object GitHubBranchPolicy {

    private val invalidBranchChars = Regex("[^A-Za-z0-9._/-]+")
    private val repeatedSlashes = Regex("/+")
    private val repeatedDots = Regex("\\.{2,}")
    private val repeatedHyphens = Regex("-{2,}")

    private val protectedDefaultNames = setOf("main", "master")

    private val explicitMainRegex = Regex(
        "\\b(push|commit|write|upload|send|save|deploy|merge|put|direct(?:ly)?)\\b[^.?!\\n]{0,40}\\b(to|into|onto|on)\\s+(the\\s+)?(main|master|default)(\\s+branch)?\\b|" +
            "\\b(directly\\s+(on|to|into)\\s+(main|master|default))\\b|" +
            "\\b(use|on|to|into)\\s+(the\\s+)?(main|master)\\s+branch\\b|" +
            "(ارفع|ادفع|أرسل|ارسل|احفظ|انشر|ضع|ادمج)[^.؟!\\n]{0,30}(على|إلى|الى|في|ب)\\s*(الفرع\\s+الرئيسي|فرع\\s*main|فرع\\s*master|main|master)|" +
            "(مباشرة\\s+(على|إلى|الى)\\s*(الفرع\\s+الرئيسي|main|master))",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val repoSwitchRegex = Regex(
        "\\b(switch|change|choose|pick|select|different|another|new)\\s+(a\\s+)?(github\\s+)?(repo|repository|branch|target)\\b|" +
            "\\b(push\\s+to\\s+(a\\s+)?new\\s+repo)\\b|" +
            "(غير|غيّر|بدّل|بدل|اختر|اختار|تغيير)\\s+(المستودع|مستودع|الريبو|ريبو|الفرع)",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val pushRequestRegex = Regex(
        "\\b(push|upload|sync|commit|publish|send|save)\\b[^.?!\\n]{0,40}\\b(to\\s+)?(my\\s+)?(git-?hub|repo|repository)\\b|" +
            "\\b(git-?hub\\s+push)\\b|" +
            "(ارفع|ادفع|زامن|أرسل|ارسل|انشر|احفظ)[^.؟!\\n]{0,30}(على|إلى|الى|لـ|ل)?\\s*(جيت\\s*هاب|غيت\\s*هاب|جيتهاب|المستودع|الريبو|github)",
        setOf(RegexOption.IGNORE_CASE)
    )

    /** Returns true if [branch] is `main`, `master`, or the repository's [defaultBranch]. */
    fun isProtectedMainBranch(branch: String, defaultBranch: String = "main"): Boolean {
        val clean = branch.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return true
        val def = defaultBranch.trim().lowercase(Locale.ROOT).ifBlank { "main" }
        return clean == def || clean in protectedDefaultNames
    }

    /** Returns true ONLY when the user explicitly requests pushing directly to `main`/`master`. */
    fun explicitlyRequestsMainBranch(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase(Locale.ROOT)
        if (lower.contains("not main") || lower.contains("don't push to main") ||
            lower.contains("do not push to main") || lower.contains("never push to main") ||
            lower.contains("avoid main") || lower.contains("ليس main") ||
            lower.contains("لا ترفع على main") || lower.contains("مش على main")
        ) {
            return false
        }
        return explicitMainRegex.containsMatchIn(clean)
    }

    /** Returns true when the user asks to pick/change/switch their target GitHub repo or branch. */
    fun requestsRepoChange(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > 200) return false
        return repoSwitchRegex.containsMatchIn(clean)
    }

    /** Returns true when the user asks to push/sync/upload code to GitHub. */
    fun requestsGitHubPush(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > 220) return false
        return pushRequestRegex.containsMatchIn(clean)
    }

    /** Sanitizes an arbitrary string into a valid git branch name segment. */
    fun sanitizeBranchName(raw: String, fallback: String = "dune/update"): String {
        var cleaned = raw.trim()
            .replace('\\', '/')
            .replace(' ', '-')
            .replace(invalidBranchChars, "-")
            .replace(repeatedSlashes, "/")
            .replace(repeatedDots, "-")
            .replace(repeatedHyphens, "-")
            .trim('/', '.', '-', '_')
        if (cleaned.endsWith(".lock", ignoreCase = true)) {
            cleaned = cleaned.dropLast(5).trim('/', '.', '-', '_')
        }
        cleaned = cleaned.take(80).trim('/', '.', '-', '_')
        return if (cleaned.length < 2) fallback else cleaned
    }

    /** Builds a clean feature branch name like `dune/weather-app` (lowercase, URL-safe). */
    fun slugifyForBranch(projectName: String): String {
        val slug = projectName.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
        return slug.ifBlank { "changes" }
    }

    /**
     * Resolves the safe branch to push to.
     * - If [allowMainBranch] is true, returns [requestedBranch] (or [defaultBranch]).
     * - Otherwise guarantees the returned branch is NOT `main`/`master`/[defaultBranch].
     * - If [reuseExistingPreferred] is true and [preferredBranch] is a valid non-main branch, reuses it.
     * - When creating a new feature branch, appends `-2`, `-3`, ... if it collides with [existingBranches]
     *   and [reuseExistingPreferred] is false.
     */
    fun chooseTargetBranch(
        projectName: String,
        defaultBranch: String = "main",
        requestedBranch: String = "",
        preferredBranch: String = "",
        existingBranches: Set<String> = emptySet(),
        allowMainBranch: Boolean = false,
        reuseExistingPreferred: Boolean = true
    ): String {
        val safeDefault = sanitizeBranchName(defaultBranch, "main")

        if (allowMainBranch) {
            val chosen = requestedBranch.trim()
                .ifBlank { preferredBranch.trim() }
                .ifBlank { safeDefault }
            return sanitizeBranchName(chosen, safeDefault)
        }

        // 1. Explicit non-main requested branch always wins.
        if (requestedBranch.isNotBlank()) {
            val sanitizedReq = sanitizeBranchName(requestedBranch)
            if (!isProtectedMainBranch(sanitizedReq, safeDefault)) {
                return sanitizedReq
            }
        }

        // 2. Reuse saved non-main branch for repeat pushes to the same repo.
        if (reuseExistingPreferred && preferredBranch.isNotBlank()) {
            val sanitizedPref = sanitizeBranchName(preferredBranch)
            if (!isProtectedMainBranch(sanitizedPref, safeDefault)) {
                return sanitizedPref
            }
        }

        // 3. Generate a clean feature branch under `dune/<slug>`.
        val base = sanitizeBranchName("dune/${slugifyForBranch(projectName)}", "dune/changes")
        if (isProtectedMainBranch(base, safeDefault)) {
            return "dune/changes"
        }
        val lowerExisting = existingBranches.map { it.lowercase(Locale.ROOT) }.toSet()
        if (reuseExistingPreferred || base.lowercase(Locale.ROOT) !in lowerExisting) {
            return base
        }
        var suffix = 2
        while (suffix <= 99) {
            val candidate = "$base-$suffix"
            if (candidate.lowercase(Locale.ROOT) !in lowerExisting) {
                return candidate
            }
            suffix++
        }
        return "$base-${System.currentTimeMillis() % 10_000}"
    }

    /** Generates a new collision-free branch name suggestion for the Target Picker UI. */
    fun suggestNewBranchName(
        projectName: String?,
        existingBranches: Set<String>,
        defaultBranch: String = "main"
    ): String = chooseTargetBranch(
        projectName = projectName?.takeIf { it.isNotBlank() } ?: "feature",
        defaultBranch = defaultBranch,
        existingBranches = existingBranches,
        allowMainBranch = false,
        reuseExistingPreferred = false
    )

    /** Builds the GitHub Compare / Pull Request URL so the user can review and merge safely. */
    fun buildCompareUrl(
        owner: String,
        repo: String,
        baseBranch: String,
        headBranch: String
    ): String {
        val cleanBase = baseBranch.trim().ifBlank { "main" }
        val cleanHead = headBranch.trim()
        if (cleanHead.isBlank() || cleanHead.equals(cleanBase, ignoreCase = true)) {
            return "https://github.com/$owner/$repo"
        }
        val encBase = URLEncoder.encode(cleanBase, "UTF-8").replace("%2F", "/")
        val encHead = URLEncoder.encode(cleanHead, "UTF-8").replace("%2F", "/")
        return "https://github.com/$owner/$repo/compare/$encBase...$encHead?expand=1"
    }

    /** Translates GitHub API HTTP status codes into clear, actionable guidance. */
    fun friendlyGitHubError(code: Int, rawMessage: String, context: String = ""): String {
        val cleanRaw = rawMessage.trim().take(180)
        return when (code) {
            401 -> "GitHub token expired or invalid. Please reconnect with a valid Personal Access Token."
            403 -> when {
                cleanRaw.contains("rate limit", ignoreCase = true) ->
                    "GitHub API rate limit reached. Please wait a moment and retry."
                cleanRaw.contains("protected", ignoreCase = true) ->
                    "This branch is protected by GitHub rules. Dune will use a separate feature branch instead."
                else ->
                    "Token lacks permission${if (context.isNotBlank()) " to $context" else ""}. Grant 'Contents: Read and write' (or classic 'repo' scope)."
            }
            404 -> "Repository or branch not found. Verify the token has access to this repository."
            409 -> when {
                cleanRaw.contains("empty", ignoreCase = true) ->
                    "Repository is empty. Dune is initializing it safely — please retry once if needed."
                else ->
                    "Branch updated remotely while pushing. Re-syncing and retrying prevents conflicts."
            }
            422 -> when {
                cleanRaw.contains("already exists", ignoreCase = true) ->
                    "A repo or branch with that name already exists. Try a different name."
                else -> cleanRaw.ifBlank { "GitHub rejected the request (validation error)." }
            }
            else -> cleanRaw.ifBlank {
                if (code > 0) "GitHub request failed (HTTP $code)." else "Could not reach GitHub API."
            }
        }
    }
}
