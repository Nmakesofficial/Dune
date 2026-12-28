package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubBranchPolicyTest {

    @Test
    fun protectedMainBranchDetectsMainMasterAndCustomDefault() {
        assertTrue(GitHubBranchPolicy.isProtectedMainBranch("main", "main"))
        assertTrue(GitHubBranchPolicy.isProtectedMainBranch("MAIN", "main"))
        assertTrue(GitHubBranchPolicy.isProtectedMainBranch("master", "main"))
        assertTrue(GitHubBranchPolicy.isProtectedMainBranch("production", "production"))
        assertTrue(GitHubBranchPolicy.isProtectedMainBranch("", "main"))

        assertFalse(GitHubBranchPolicy.isProtectedMainBranch("dune/weather-app", "main"))
        assertFalse(GitHubBranchPolicy.isProtectedMainBranch("feat/login", "main"))
    }

    @Test
    fun explicitlyRequestsMainBranchRespectsPositiveAndNegatedPhrases() {
        assertTrue(GitHubBranchPolicy.explicitlyRequestsMainBranch("push to main"))
        assertTrue(GitHubBranchPolicy.explicitlyRequestsMainBranch("please commit directly to the main branch"))
        assertTrue(GitHubBranchPolicy.explicitlyRequestsMainBranch("upload to master"))
        assertTrue(GitHubBranchPolicy.explicitlyRequestsMainBranch("ارفع على main"))
        assertTrue(GitHubBranchPolicy.explicitlyRequestsMainBranch("ادفع إلى الفرع الرئيسي"))

        assertFalse(GitHubBranchPolicy.explicitlyRequestsMainBranch("push to github"))
        assertFalse(GitHubBranchPolicy.explicitlyRequestsMainBranch("don't push to main"))
        assertFalse(GitHubBranchPolicy.explicitlyRequestsMainBranch("do not push to main, use a branch"))
        assertFalse(GitHubBranchPolicy.explicitlyRequestsMainBranch("never push to main"))
        assertFalse(GitHubBranchPolicy.explicitlyRequestsMainBranch("لا ترفع على main"))
    }

    @Test
    fun chooseTargetBranchNeverReturnsMainUnlessExplicitlyAllowed() {
        val branch1 = GitHubBranchPolicy.chooseTargetBranch(
            projectName = "Weather App",
            defaultBranch = "main",
            requestedBranch = "main",
            allowMainBranch = false
        )
        assertFalse(GitHubBranchPolicy.isProtectedMainBranch(branch1, "main"))
        assertEquals("dune/weather-app", branch1)

        val branch2 = GitHubBranchPolicy.chooseTargetBranch(
            projectName = "Weather App",
            defaultBranch = "main",
            requestedBranch = "main",
            allowMainBranch = true
        )
        assertEquals("main", branch2)
    }

    @Test
    fun chooseTargetBranchReusesSavedBranchAndAvoidsCollisionsForNewBranch() {
        val reused = GitHubBranchPolicy.chooseTargetBranch(
            projectName = "Other",
            defaultBranch = "main",
            preferredBranch = "dune/my-saved-branch",
            existingBranches = setOf("dune/my-saved-branch"),
            allowMainBranch = false,
            reuseExistingPreferred = true
        )
        assertEquals("dune/my-saved-branch", reused)

        val fresh = GitHubBranchPolicy.suggestNewBranchName(
            projectName = "Weather App",
            existingBranches = setOf("dune/weather-app", "dune/weather-app-2"),
            defaultBranch = "main"
        )
        assertEquals("dune/weather-app-3", fresh)
    }

    @Test
    fun sanitizeBranchNameHandlesInvalidGitCharacters() {
        assertEquals("dune/my-app", GitHubBranchPolicy.sanitizeBranchName(" dune//my..app.lock "))
        assertEquals("dune/update", GitHubBranchPolicy.sanitizeBranchName("..."))
    }

    @Test
    fun intentMatchersDetectPushAndRepoSwitchInEnglishAndArabic() {
        assertTrue(GitHubBranchPolicy.requestsGitHubPush("push my code to github"))
        assertTrue(GitHubBranchPolicy.requestsGitHubPush("ارفع الكود على جيت هاب"))
        assertTrue(GitHubBranchPolicy.requestsRepoChange("switch repo"))
        assertTrue(GitHubBranchPolicy.requestsRepoChange("choose a different repository"))
        assertTrue(GitHubBranchPolicy.requestsRepoChange("غير المستودع"))
        assertFalse(GitHubBranchPolicy.requestsRepoChange("write a kotlin function"))
    }

    @Test
    fun buildCompareUrlAndFriendlyErrors() {
        assertEquals(
            "https://github.com/octocat/demo/compare/main...dune/feature?expand=1",
            GitHubBranchPolicy.buildCompareUrl("octocat", "demo", "main", "dune/feature")
        )
        assertEquals(
            "https://github.com/octocat/demo",
            GitHubBranchPolicy.buildCompareUrl("octocat", "demo", "main", "main")
        )
        assertTrue(GitHubBranchPolicy.friendlyGitHubError(401, "Bad credentials").contains("reconnect"))
        assertTrue(GitHubBranchPolicy.friendlyGitHubError(403, "API rate limit exceeded").contains("rate limit"))
        assertTrue(GitHubBranchPolicy.friendlyGitHubError(403, "Protected branch").contains("protected"))
    }
}
