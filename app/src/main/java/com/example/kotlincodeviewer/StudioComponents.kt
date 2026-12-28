package com.example.kotlincodeviewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CodeEditorView(file: ProjectFile, onCodeChange: (String) -> Unit) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1F22))
            .padding(12.dp)
            .verticalScroll(scrollState)
    ) {
        Text(
            text = "Editing: ${file.name}",
            color = Color(0xFF7A7E85),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = file.content,
            onValueChange = onCodeChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 420.dp),
            textStyle = LocalTextStyle.current.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = Color(0xFFBCBEC4),
                lineHeight = 20.sp
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF3574F0),
                unfocusedBorderColor = Color(0xFF393B40),
                focusedContainerColor = Color(0xFF1E1F22),
                unfocusedContainerColor = Color(0xFF1E1F22)
            )
        )
    }
}

@Composable
fun LivePreviewPane(file: ProjectFile) {
    var counter by remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF18191C))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Simulated Android Device Frame
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFFFAFAFA),
            tonalElevation = 8.dp,
            modifier = Modifier.width(300.dp).height(520.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Preview: ${file.name}",
                    color = Color(0xFF6200EE),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (file.content.contains("Button"))
                        "Interactive Counter from AI Code"
                    else
                        "Parsed Kotlin Composables (${file.content.lines().size} lines)",
                    color = Color(0xFF333333),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(20.dp))
                Text(text = "Clicks: $counter", color = Color.Black, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { counter++ }) {
                    Text("Run Action")
                }
            }
        }
    }
}