package com.example.agent

import com.example.data.GeminiAiService
import com.example.data.ToolRegistry
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONArray
import org.json.JSONObject

data class AgentToolCall(
    val name: String,
    val args: JSONObject
)

data class AgentModelTurn(
    val text: String,
    val toolCalls: List<AgentToolCall>,
    val tokensUsed: Int
)

/**
 * Abstraction over a stateful function-calling chat session so [AgentRunner]
 * runs identically on live Gemini (via Firebase AI Logic) and in deterministic JVM tests.
 */
interface AgentChatSession {
    suspend fun sendUserMessage(text: String): AgentModelTurn
    suspend fun sendToolResponses(responses: List<Pair<String, String>>): AgentModelTurn
}

interface AgentLlmClient {
    fun startSession(
        systemPrompt: String,
        initialHistory: List<AgentTranscriptEntry>
    ): AgentChatSession
}

/** Production Gemini function-calling client backed by Firebase AI Logic + App Check. */
class FirebaseGeminiAgentClient(
    private val modelName: String = GeminiAiService.MODEL_PRIMARY_TEXT,
    private val maxOutputTokens: Int = 8_192,
    private val thinkingLevel: ThinkingLevel = ThinkingLevel.MEDIUM
) : AgentLlmClient {

    override fun startSession(
        systemPrompt: String,
        initialHistory: List<AgentTranscriptEntry>
    ): AgentChatSession {
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.maxOutputTokens = this@FirebaseGeminiAgentClient.maxOutputTokens
                thinkingConfig = thinkingConfig { this.thinkingLevel = this@FirebaseGeminiAgentClient.thinkingLevel }
            },
            systemInstruction = content { text(ToolRegistry.withDateTimeContext(systemPrompt)) },
            tools = listOf(Tool.functionDeclarations(AgentToolDefinitions.declarations))
        )
        val historyContent: List<Content> = initialHistory
            .filter { it.role == "user" || it.role == "model" }
            .filter { it.text.isNotBlank() }
            .map { entry ->
                content(role = if (entry.role == "user") "user" else "model") {
                    text(entry.text)
                }
            }
        val chat = model.startChat(history = historyContent)
        return FirebaseAgentChatSession(chat)
    }

    private class FirebaseAgentChatSession(
        private val chat: Chat
    ) : AgentChatSession {
        override suspend fun sendUserMessage(text: String): AgentModelTurn {
            val response = chat.sendMessage(text)
            return mapResponse(response, promptChars = text.length)
        }

        override suspend fun sendToolResponses(responses: List<Pair<String, String>>): AgentModelTurn {
            val parts = responses.map { (name, output) ->
                FunctionResponsePart(
                    name = name,
                    response = JsonObject(mapOf("result" to JsonPrimitive(output)))
                )
            }
            val payload = content(role = "function") {
                parts.forEach { part(it) }
            }
            val totalChars = responses.sumOf { it.second.length }
            val response = chat.sendMessage(payload)
            return mapResponse(response, promptChars = totalChars)
        }

        private fun mapResponse(
            response: com.google.firebase.ai.type.GenerateContentResponse,
            promptChars: Int
        ): AgentModelTurn {
            val text = response.text.orEmpty().trim()
            val calls = response.functionCalls.map { call ->
                AgentToolCall(
                    name = call.name,
                    args = jsonElementMapToOrgJson(call.args)
                )
            }
            val realTokens = response.usageMetadata?.totalTokenCount ?: 0
            val estimated = if (realTokens > 0) {
                realTokens
            } else {
                val outChars = text.length + calls.sumOf { it.args.toString().length + it.name.length }
                AgentContextManager.estimateTokens(" ".repeat(promptChars + outChars))
            }
            return AgentModelTurn(text = text, toolCalls = calls, tokensUsed = estimated)
        }
    }

    private companion object {
        fun jsonElementMapToOrgJson(map: Map<String, JsonElement>): JSONObject {
            val obj = JSONObject()
            for ((k, v) in map) {
                obj.put(k, jsonElementToOrgValue(v))
            }
            return obj
        }

        fun jsonElementToOrgValue(el: JsonElement): Any = when (el) {
            is JsonNull -> JSONObject.NULL
            is JsonPrimitive -> when {
                el.isString -> el.content
                el.content.equals("true", ignoreCase = true) -> true
                el.content.equals("false", ignoreCase = true) -> false
                el.content.toLongOrNull() != null -> el.content.toLong()
                el.content.toDoubleOrNull() != null -> el.content.toDouble()
                else -> el.content
            }
            is JsonArray -> JSONArray().also { arr -> el.forEach { arr.put(jsonElementToOrgValue(it)) } }
            is JsonObject -> jsonElementMapToOrgJson(el)
        }
    }
}
