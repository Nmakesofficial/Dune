package com.example.agent

import com.example.data.ConnectorResult
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubActionsCheckRunnerTest {

    private lateinit var tempRoot: File
    private lateinit var workspace: ProjectWorkspace
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("dune-gh-check-test").toFile()
        workspace = ProjectWorkspace(tempRoot, "ci-demo")
        workspace.createFile("src/Main.kt", "fun main() {}")
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempRoot.deleteRecursively()
    }

    private fun fakePushSuccess(): suspend (
        String, String, String, String, List<com.example.model.DevFileItem>, String, String
    ) -> ConnectorResult<GitHubActionsCheckRunner.PushedCommitRef> =
        { _, _, _, branch, _, _, _ ->
            ConnectorResult.Success(
                GitHubActionsCheckRunner.PushedCommitRef(
                    branch = branch,
                    commitSha = "abc123def456",
                    repoUrl = "https://github.com/octo/demo"
                )
            )
        }

    @Test
    fun reportsUnconfiguredWhenTokenOrRepoMissing() = runTest {
        val noTokenRunner = GitHubActionsCheckRunner(
            apiBaseUrl = server.url("").toString().trimEnd('/'),
            tokenProvider = { "" },
            pollDelayMs = 1L
        )
        val noTokenRes = noTokenRunner.runCheck(workspace, GitHubActionsTarget("octo", "demo"))
        assertFalse(noTokenRes.ok)
        assertEquals("unconfigured", noTokenRes.status)

        val noRepoRunner = GitHubActionsCheckRunner(
            apiBaseUrl = server.url("").toString().trimEnd('/'),
            tokenProvider = { "ghp_validtokenvalue123456" },
            pollDelayMs = 1L
        )
        val noRepoRes = noRepoRunner.runCheck(workspace, null)
        assertFalse(noRepoRes.ok)
        assertEquals("unconfigured", noRepoRes.status)
    }

    @Test
    fun returnsPassedWhenWorkflowRunSucceeds() = runTest {
        var pushedBranch = ""
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "workflow_runs": [
                    {
                      "id": 99,
                      "name": "Android CI",
                      "status": "completed",
                      "conclusion": "success",
                      "html_url": "https://github.com/octo/demo/actions/runs/99"
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val runner = GitHubActionsCheckRunner(
            apiBaseUrl = server.url("").toString().trimEnd('/'),
            tokenProvider = { "ghp_secret1234567890" },
            pushFilesFn = { token, owner, repo, branch, files, msg, defaultBranch ->
                pushedBranch = branch
                fakePushSuccess()(token, owner, repo, branch, files, msg, defaultBranch)
            },
            pollDelayMs = 1L
        )

        val result = runner.runCheck(workspace, GitHubActionsTarget("octo", "demo"))
        assertTrue(result.ok)
        assertEquals("passed", result.status)
        assertTrue(pushedBranch != "main")
        assertEquals("https://github.com/octo/demo/actions/runs/99", result.runUrl)
    }

    @Test
    fun returnsFailedStepsAnnotationsAndRedactsSecrets() = runTest {
        val secretToken = "ghp_SUPERSECRETTOKEN99999"
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "workflow_runs": [
                    {
                      "id": 42,
                      "name": "Build",
                      "status": "completed",
                      "conclusion": "failure",
                      "html_url": "https://github.com/octo/demo/actions/runs/42"
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "jobs": [
                    {
                      "id": 777,
                      "name": "compileDebugKotlin",
                      "conclusion": "failure",
                      "steps": [
                        { "name": "Build with Gradle", "conclusion": "failure" }
                      ]
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                [
                  {
                    "path": "src/Main.kt",
                    "start_line": 12,
                    "message": "Unresolved reference with token $secretToken and Bearer abcdefghijklmnop"
                  }
                ]
                """.trimIndent()
            )
        )

        val runner = GitHubActionsCheckRunner(
            apiBaseUrl = server.url("").toString().trimEnd('/'),
            tokenProvider = { secretToken },
            pushFilesFn = fakePushSuccess(),
            pollDelayMs = 1L
        )

        val result = runner.runCheck(workspace, GitHubActionsTarget("octo", "demo"))
        assertFalse(result.ok)
        assertEquals("failed", result.status)
        assertTrue(result.errors.any { it.contains("Build with Gradle") })
        assertTrue(result.errors.any { it.contains("src/Main.kt:12:") })
        assertFalse(result.errors.joinToString("\n").contains(secretToken))
        assertFalse(result.errors.joinToString("\n").contains("Bearer abcdefghijklmnop"))
    }

    @Test
    fun reportsUnconfiguredWhenNoWorkflowStarts() = runTest {
        repeat(4) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"workflow_runs":[]}"""))
        }
        val runner = GitHubActionsCheckRunner(
            apiBaseUrl = server.url("").toString().trimEnd('/'),
            tokenProvider = { "ghp_validtokenvalue123456" },
            pushFilesFn = fakePushSuccess(),
            maxPollAttempts = 4,
            pollDelayMs = 1L
        )
        val result = runner.runCheck(workspace, GitHubActionsTarget("octo", "demo"))
        assertFalse(result.ok)
        assertEquals("unconfigured", result.status)
        assertTrue(result.summary.contains("no GitHub Actions workflow run"))
    }
}
