package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleDriveWorkspaceServiceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureNonLoopbackEndpointByDefault() {
        GoogleDriveWorkspaceService(
            apiBaseUrl = "http://drive.example.com/drive/v3",
            uploadBaseUrl = "http://drive.example.com/upload/drive/v3",
            allowInsecureLoopbackForTest = false
        )
    }

    @Test
    fun syncDevProjectCreatesWorkspaceUploadsFilesAndGeneratesColabNotebook() = runTest {
        val base = server.url("/drive/v3").toString().trimEnd('/')
        val uploadBase = server.url("/upload/drive/v3").toString().trimEnd('/')
        val service = GoogleDriveWorkspaceService(
            apiBaseUrl = base,
            uploadBaseUrl = uploadBase,
            allowInsecureLoopbackForTest = true
        )

        // 1. Search workspace folder -> none
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        // 2. Create workspace folder -> ws-1
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"ws-1","name":"Dune Workspace"}"""))
        // 3. Search project folder -> none
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        // 4. Create project folder -> proj-1
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"proj-1","name":"ML Pipeline"}"""))
        // 5. Find requirements.txt -> none; upload POST
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"file-req","name":"requirements.txt","mimeType":"text/plain"}"""))
        // 6. Find main.py -> none; upload POST
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"file-py","name":"main.py","mimeType":"text/x-python"}"""))
        // 7. Find auto-generated .ipynb -> none; upload POST
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"nb-42","name":"ml_pipeline.ipynb","mimeType":"application/x-ipynb+json"}"""))

        val project = DevAgentProject(
            id = "p1",
            projectName = "ML Pipeline",
            stackLabel = "Python · Colab",
            summary = "Train a quick regression model",
            progressPercent = 100,
            completedSteps = 3,
            totalSteps = 3,
            activeStage = "Done",
            cliCommand = "colab-mcp run main.py",
            apiSnippet = "python main.py",
            promptNote = "Train regression model",
            files = listOf(
                DevFileItem("requirements.txt", "text", "numpy\nscikit-learn"),
                DevFileItem("main.py", "python", "import numpy as np\nprint(np.mean([1, 2, 3]))")
            ),
            selectedFilePath = "main.py",
            runLogs = emptyList()
        )

        val result = service.syncDevProject(accessToken = "tok-drive-1", project = project)

        assertEquals("ws-1", result.workspaceFolderId)
        assertEquals("proj-1", result.projectFolderId)
        assertEquals(3, result.syncedFilesCount)
        assertEquals("nb-42", result.notebookFileId)
        assertEquals("https://colab.research.google.com/drive/nb-42", result.colabUrl)

        // Inspect recorded requests to confirm Authorization header & nbformat 4.5 notebook upload
        val requests = List(10) { server.takeRequest() }
        assertTrue(requests.all { it.getHeader("Authorization") == "Bearer tok-drive-1" })

        val nbUploadBody = requests.last().body.readUtf8()
        assertTrue(nbUploadBody.contains("\"nbformat\": 4"))
        assertTrue(nbUploadBody.contains("pip install -q -r requirements.txt"))
        assertTrue(nbUploadBody.contains("%%writefile requirements.txt"))
    }

    @Test
    fun uploadOrUpdateFilePatchesExistingFileAndListsReadsContent() = runTest {
        val base = server.url("/drive/v3").toString().trimEnd('/')
        val uploadBase = server.url("/upload/drive/v3").toString().trimEnd('/')
        val service = GoogleDriveWorkspaceService(
            apiBaseUrl = base,
            uploadBaseUrl = uploadBase,
            allowInsecureLoopbackForTest = true
        )

        // Existing file found -> PATCH via X-HTTP-Method-Override
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[{"id":"existing-99"}]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"existing-99","name":"main.py","mimeType":"text/x-python"}"""))
        // listWorkspaceFiles
        val listPayload = JSONObject().put(
            "files",
            JSONArray().put(
                JSONObject()
                    .put("id", "existing-99")
                    .put("name", "main.py")
                    .put("mimeType", "text/x-python")
                    .put("size", "42")
            )
        ).toString()
        server.enqueue(MockResponse().setResponseCode(200).setBody(listPayload))
        // readFileContent
        server.enqueue(MockResponse().setResponseCode(200).setBody("print('hello cloud')"))

        val updated = service.uploadOrUpdateFile(
            accessToken = "tok-2",
            fileName = "main.py",
            content = "print('hello cloud')",
            mimeType = "text/x-python",
            parentFolderId = "proj-1"
        )
        assertEquals("existing-99", updated.id)

        val entries = service.listWorkspaceFiles(accessToken = "tok-2", folderId = "proj-1")
        assertEquals(1, entries.size)
        assertEquals(42L, entries.first().sizeBytes)

        val content = service.readFileContent(accessToken = "tok-2", fileId = "existing-99")
        assertEquals("print('hello cloud')", content)

        server.takeRequest() // findFileIdInFolder GET
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.getHeader("X-HTTP-Method-Override"))
        assertNotNull(patchReq.path)
        assertTrue(patchReq.path!!.contains("existing-99"))
    }
}
