package com.example.agent

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProjectWorkspaceSafetyTest {

    private lateinit var tempRoot: File
    private lateinit var outsideDir: File
    private lateinit var workspace: ProjectWorkspace

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("dune-ws-test").toFile()
        outsideDir = Files.createTempDirectory("dune-outside-test").toFile()
        workspace = ProjectWorkspace(File(tempRoot, "workspaces"), "demo-proj")
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
        outsideDir.deleteRecursively()
    }

    @Test
    fun blocksPathTraversalAndUnsafePaths() {
        val badPaths = listOf(
            "../secret.txt",
            "src/../../etc/passwd",
            "/etc/passwd",
            "\\windows\\system32\\config",
            "C:\\Users\\admin\\key.pem",
            "foo\u0000bar.kt",
            "",
            ".",
            ".agent_snapshots/snap_1/file.txt",
            ".agent_state.json"
        )
        for (bad in badPaths) {
            try {
                workspace.resolveSafePath(bad)
                fail("Expected WorkspaceSecurityException for path: '$bad'")
            } catch (_: WorkspaceSecurityException) {
                // expected
            }
        }
    }

    @Test
    fun blocksSymlinkEscapeInsideWorkspace() {
        val outsideSecret = File(outsideDir, "secret.txt").apply { writeText("TOP_SECRET") }
        val symlinkFile = File(workspace.projectDir, "linked_secret.txt")
        Files.createSymbolicLink(symlinkFile.toPath(), outsideSecret.toPath())

        val symlinkDir = File(workspace.projectDir, "linked_dir")
        Files.createSymbolicLink(symlinkDir.toPath(), outsideDir.toPath())

        try {
            workspace.readAllText("linked_secret.txt")
            fail("Expected symlink file read to be blocked")
        } catch (_: WorkspaceSecurityException) {
            // expected
        }

        try {
            workspace.createFile("linked_dir/pwned.txt", "bad")
            fail("Expected symlink directory write to be blocked")
        } catch (_: WorkspaceSecurityException) {
            // expected
        }

        // listFiles must skip symlinks cleanly.
        val listed = workspace.listFiles()
        assertFalse(listed.contains("linked_secret.txt"))
        assertFalse(listed.any { it.startsWith("linked_dir/") })
        assertFalse(File(outsideDir, "pwned.txt").exists())
    }

    @Test
    fun createReadRangeEditExactAndDelete() {
        val created = workspace.createFile(
            "src/App.kt",
            "line1\nval title = \"Old\"\nline3\nval count = 1\nline5"
        )
        assertEquals("CREATED", created.diff.changeType)
        assertTrue(workspace.exists("src/App.kt"))

        // Prevent accidental overwrite when overwrite=false.
        try {
            workspace.createFile("src/App.kt", "boom", overwrite = false)
            fail("Expected IOException when overwriting without flag")
        } catch (_: IOException) {
            // expected
        }

        val range = workspace.readFileRange("src/App.kt", startLine = 2, endLine = 3)
        assertEquals(2, range.startLine)
        assertEquals(3, range.endLine)
        assertEquals(5, range.totalLines)
        assertTrue(range.truncated)
        assertTrue(range.content.contains("2: val title = \"Old\""))
        assertTrue(range.content.contains("3: line3"))

        // Exact unique match edit succeeds.
        val edited = workspace.editFileExact("src/App.kt", "val title = \"Old\"", "val title = \"New\"")
        assertEquals("EDITED", edited.diff.changeType)
        assertTrue(edited.diff.unifiedDiff.contains("-val title = \"Old\""))
        assertTrue(edited.diff.unifiedDiff.contains("+val title = \"New\""))

        // Missing match fails.
        try {
            workspace.editFileExact("src/App.kt", "does_not_exist", "x")
            fail("Expected failure when old_text is missing")
        } catch (_: IllegalStateException) {
            // expected
        }

        // Ambiguous duplicate match fails.
        workspace.createFile("src/Dup.kt", "val x = 1\nval y = 2\nval x = 1")
        try {
            workspace.editFileExact("src/Dup.kt", "val x = 1", "val x = 99")
            fail("Expected failure on ambiguous duplicate match")
        } catch (_: IllegalStateException) {
            // expected
        }

        val hits = workspace.searchCode("title = \"New\"")
        assertEquals(1, hits.size)
        assertEquals("src/App.kt", hits.first().path)
        assertEquals(2, hits.first().lineNumber)

        val deleted = workspace.deleteFile("src/Dup.kt")
        assertEquals("DELETED", deleted.diff.changeType)
        assertFalse(workspace.exists("src/Dup.kt"))
    }

    @Test
    fun snapshotAndUndoRestoresPreviousWorkspaceState() {
        workspace.createFile("README.md", "v1")
        workspace.createFile("src/Keep.kt", "fun keep() = 1")
        val snap = workspace.createSnapshot("Before edits")
        assertEquals(2, snap.fileCount)

        workspace.editFileExact("README.md", "v1", "v2")
        workspace.createFile("src/Extra.kt", "fun extra() = 2")
        workspace.deleteFile("src/Keep.kt")

        assertEquals("v2", workspace.readAllText("README.md"))
        assertTrue(workspace.exists("src/Extra.kt"))
        assertFalse(workspace.exists("src/Keep.kt"))

        val restored = workspace.restoreSnapshot(snap.id)
        assertEquals(snap.id, restored.id)
        assertEquals("v1", workspace.readAllText("README.md"))
        assertTrue(workspace.exists("src/Keep.kt"))
        assertFalse(workspace.exists("src/Extra.kt"))
    }
}
