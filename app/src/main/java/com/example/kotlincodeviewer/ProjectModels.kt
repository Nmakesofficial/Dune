package com.example.kotlincodeviewer

data class ProjectFile(
    val name: String,
    val content: String
)

object SampleAiProjects {
    val defaultFiles = listOf(
        ProjectFile(
            name = "CounterApp.kt",
            content = """
                package com.ai.generated

                import androidx.compose.material3.*
                import androidx.compose.runtime.*

                @Composable
                fun CounterApp() {
                    var count by remember { mutableStateOf(0) }
                    Button(onClick = { count++ }) {
                        Text("Clicks: ${'$'}count")
                    }
                }
            """.trimIndent()
        ),
        ProjectFile(
            name = "GreetingScreen.kt",
            content = """
                package com.ai.generated

                import androidx.compose.material3.Text
                import androidx.compose.runtime.Composable

                @Composable
                fun GreetingScreen(name: String = "Developer") {
                    Text(text = "Hello, ${'$'}name from AI Kotlin code!")
                }
            """.trimIndent()
        )
    )
}