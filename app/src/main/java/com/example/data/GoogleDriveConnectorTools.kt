package com.example.data

import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Typed model-driven [TypedConnectorToolProvider] for Google Drive (`drive.file` least-privilege scope).
 * Supports search, folder listing, file reading (with Docs/Sheets export), folder/file creation,
 * content updates, rename, move, and delete (always requires explicit destructive confirmation).
 */
object GoogleDriveConnectorTools {

    fun createProvider(
        confirmationGate: ConnectorConfirmationGate,
        driveService: GoogleDriveWorkspaceService = GoogleDriveWorkspaceService(),
        tokenProvider: () -> String? = { GoogleWorkspaceAuthManager.getValidCachedDriveToken() },
        isExpiredProvider: () -> Boolean = { GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.DRIVE_ONLY) },
        onTokenExpired: () -> Unit = { GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.DRIVE_ONLY) },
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

        suspend fun runCall(block: suspend () -> ConnectorToolResult): ConnectorToolResult = try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GoogleWorkspaceHttpException) {
            if (e.status == 401) onTokenExpired()
            mapConnectorException(ConnectorId.GOOGLE_DRIVE, e)
        } catch (e: Exception) {
            mapConnectorException(ConnectorId.GOOGLE_DRIVE, e)
        }

        fun entryJson(f: DriveFileEntry): JSONObject = JSONObject()
            .put("id", f.id)
            .put("name", f.name)
            .put("mime_type", f.mimeType)
            .put("url", f.webViewLink ?: "https://drive.google.com/file/d/${f.id}/view")
            .put("modified_time", f.modifiedTime ?: JSONObject.NULL)
            .put("size_bytes", f.sizeBytes ?: JSONObject.NULL)

        val specs = listOf(
            ConnectorToolSpec(
                name = "drive_search_files",
                description = "Search Google Drive files and folders authorized for Dune (drive.file scope).",
                parameters = mapOf(
                    "query" to Schema.string("Optional file name search text."),
                    "mime_type" to Schema.string("Optional MIME type filter (e.g. 'application/vnd.google-apps.spreadsheet' or 'application/vnd.google-apps.folder')."),
                    "page_size" to Schema.integer("Max files to return (1-50, default 20).")
                ),
                optionalParameters = listOf("query", "mime_type", "page_size"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_drive",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    runCall {
                        val files = driveService.searchFiles(
                            accessToken = token,
                            query = args.optString("query"),
                            mimeTypeFilter = args.optString("mime_type").takeIf { it.isNotBlank() },
                            pageSize = args.optInt("page_size", 20)
                        )
                        val arr = JSONArray()
                        files.forEach { arr.put(entryJson(it)) }
                        ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("files", arr))
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_list_folder",
                description = "List files inside a Google Drive folder (defaults to Dune Workspace folder).",
                parameters = mapOf(
                    "folder_id" to Schema.string("Optional Drive folder ID; omit to list Dune Workspace root."),
                    "page_size" to Schema.integer("Max files to return (1-50, default 25).")
                ),
                optionalParameters = listOf("folder_id", "page_size"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_drive",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    runCall {
                        val files = driveService.listWorkspaceFiles(
                            accessToken = token,
                            folderId = args.optString("folder_id").takeIf { it.isNotBlank() },
                            pageSize = args.optInt("page_size", 25)
                        )
                        val arr = JSONArray()
                        files.forEach { arr.put(entryJson(it)) }
                        ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("files", arr))
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_read_file",
                description = "Read text contents of a Drive file (supports plain text, code, JSON, Markdown, and exports Google Docs as text/plain or Sheets as text/csv).",
                parameters = mapOf(
                    "file_id" to Schema.string("Google Drive file ID."),
                    "mime_type" to Schema.string("Optional file MIME type so Google Docs/Sheets export cleanly.")
                ),
                optionalParameters = listOf("mime_type"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_drive",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    val fileId = args.optString("file_id").trim()
                    if (fileId.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "file_id is required.")
                    }
                    val mime = args.optString("mime_type").trim()
                    runCall {
                        val text = when (mime) {
                            "application/vnd.google-apps.document" ->
                                driveService.exportWorkspaceFileText(token, fileId, "text/plain")
                            "application/vnd.google-apps.spreadsheet" ->
                                driveService.exportWorkspaceFileText(token, fileId, "text/csv")
                            else -> driveService.readFileContent(token, fileId)
                        }
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("file_id", fileId)
                                .put("content", text.take(10_000))
                                .put("truncated", text.length > 10_000)
                                .put("url", "https://drive.google.com/file/d/$fileId/view")
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_create_folder",
                description = "Create a folder inside Google Drive (defaults to Dune Workspace).",
                parameters = mapOf(
                    "name" to Schema.string("Folder name."),
                    "parent_id" to Schema.string("Optional parent folder ID.")
                ),
                optionalParameters = listOf("parent_id"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Create Drive folder '${args.optString("name").trim()}'" to
                        "Parent: ${args.optString("parent_id").ifBlank { "Dune Workspace" }}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    val name = args.optString("name").trim()
                    if (name.isEmpty()) return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "name is required.")
                    runCall {
                        val parent = args.optString("parent_id").takeIf { it.isNotBlank() }
                            ?: driveService.ensureWorkspaceFolder(token)
                        val folderId = driveService.ensureFolder(token, name, parent)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created folder '$name'")
                                .put("id", folderId)
                                .put("name", name)
                                .put("url", "https://drive.google.com/drive/folders/$folderId")
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_create_file",
                description = "Create or update a text/code/markdown/CSV file in Google Drive.",
                parameters = mapOf(
                    "name" to Schema.string("File name including extension (e.g. notes.md)."),
                    "content" to Schema.string("Text content to upload."),
                    "mime_type" to Schema.string("Optional MIME type (default text/plain)."),
                    "folder_id" to Schema.string("Optional target folder ID (defaults to Dune Workspace).")
                ),
                optionalParameters = listOf("mime_type", "folder_id"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Upload '${args.optString("name").trim()}' to Google Drive" to args.optString("content").take(400)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    val name = args.optString("name").trim()
                    val mime = args.optString("mime_type").trim().ifBlank { "text/plain" }
                    runCall {
                        val parent = args.optString("folder_id").takeIf { it.isNotBlank() }
                            ?: driveService.ensureWorkspaceFolder(token)
                        val entry = driveService.uploadOrUpdateFile(token, name, args.optString("content"), mime, parent)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Saved '${entry.name}' in Google Drive")
                                .put("file", entryJson(entry))
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_rename_file",
                description = "Rename an existing file or folder in Google Drive.",
                parameters = mapOf(
                    "file_id" to Schema.string("Target Drive file or folder ID."),
                    "new_name" to Schema.string("New file or folder name.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Rename Drive file ${args.optString("file_id").trim()}" to "New name: ${args.optString("new_name").trim()}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    runCall {
                        val entry = driveService.renameFile(token, args.optString("file_id"), args.optString("new_name"))
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Renamed file to '${entry.name}'")
                                .put("file", entryJson(entry))
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_move_file",
                description = "Move a file into another Google Drive folder.",
                parameters = mapOf(
                    "file_id" to Schema.string("Target Drive file ID."),
                    "target_folder_id" to Schema.string("Destination folder ID."),
                    "remove_parent_id" to Schema.string("Optional previous parent folder ID to remove.")
                ),
                optionalParameters = listOf("remove_parent_id"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Move Drive file ${args.optString("file_id").trim()}" to
                        "Destination folder: ${args.optString("target_folder_id").trim()}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    runCall {
                        val entry = driveService.moveFile(
                            accessToken = token,
                            fileId = args.optString("file_id"),
                            targetFolderId = args.optString("target_folder_id"),
                            removeParentId = args.optString("remove_parent_id").takeIf { it.isNotBlank() }
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Moved '${entry.name}' to destination folder")
                                .put("file", entryJson(entry))
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "drive_delete_file",
                description = "Permanently delete a file from Google Drive (always requires explicit confirmation).",
                parameters = mapOf(
                    "file_id" to Schema.string("Drive file ID to delete."),
                    "file_name" to Schema.string("Optional file name for confirmation clarity.")
                ),
                optionalParameters = listOf("file_name"),
                riskLevel = ToolRiskLevel.DESTRUCTIVE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    val label = args.optString("file_name").ifBlank { args.optString("file_id").trim() }
                    "DELETE Drive file '$label'" to "This permanently deletes file ID '${args.optString("file_id").trim()}' from Google Drive."
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DRIVE, "Google Drive is not connected.")
                    val fileId = args.optString("file_id").trim()
                    runCall {
                        driveService.deleteFile(token, fileId)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Deleted file '$fileId' from Google Drive")
                                .put("deleted", true)
                                .put("file_id", fileId)
                        )
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.GOOGLE_DRIVE,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "Access is scoped to files created or opened with Dune (drive.file). Always confirm before deleting files.",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }
}
