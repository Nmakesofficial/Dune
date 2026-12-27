package com.example.kotlincodeviewer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF1E1F22)
                ) {
                    MiniStudioScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniStudioScreen() {
    var files by remember { mutableStateOf(SampleAiProjects.defaultFiles) }
    var selectedFile by remember { mutableStateOf(files.first()) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Editor, 1 = Preview
    var consoleOutput by remember { mutableStateOf("Ready. Press Run to preview AI-generated Kotlin code.") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = Color(0xFF4CAF50))
                        Spacer(Modifier.width(8.dp))
                        Text("Kotlin Studio Viewer", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF2B2D30)),
                actions = {
                    Button(
                        onClick = {
                            activeTab = 1
                            consoleOutput = "BUILD SUCCESSFUL in 420ms -> Running ${selectedFile.name}"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF357A38)),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Run")
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                }
            )
        },
        bottomBar = {
            Surface(color = Color(0xFF2B2D30), tonalElevation = 4.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Console: $consoleOutput",
                        color = Color(0xFFBCBEC4),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }
    ) { padding ->
        Row(modifier = Modifier.fillMaxSize().padding(padding)) {
            // File Explorer Sidebar (like Android Studio)
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF2B2D30))
                    .padding(8.dp)
            ) {
                Text("PROJECT", color = Color(0xFF8C8F94), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyColumn {
                    items(files) { file ->
                        val isSelected = file.name == selectedFile.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) Color(0xFF2E436E) else Color.Transparent,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { selectedFile = file }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                tint = Color(0xFF6B9BFA),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(file.name, color = Color.White, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }

            // Main Workspace (Editor + Live Preview)
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                TabRow(selectedTabIndex = activeTab, containerColor = Color(0xFF2B2D30)) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Code Editor") })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Live Preview") })
                }

                if (activeTab == 0) {
                    CodeEditorView(
                        file = selectedFile,
                        onCodeChange = { updated ->
                            selectedFile = selectedFile.copy(content = updated)
                            files = files.map { if (it.name == updated.let { selectedFile.name }) selectedFile else it }
                        }
                    )
                } else {
                    LivePreviewPane(file = selectedFile)
                }
            }
        }
    }
}