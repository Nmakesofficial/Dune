package com.example.education

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.GeminiAiService
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.MomentumGreen
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class PronunciationScore(
    val percent: Int,
    val feedback: String
)

/** Detects language-pronunciation practice prompts inside AI replies (Arabic & English). */
object PronunciationPromptDetector {
    private val PRACTICE_PHRASES = listOf(
        // Arabic
        "جرب نطقها", "جرّب نطقها", "حاول نطقها", "نطق هذه", "اقرأ هذه", "اقرأها بصوت عال",
        "بصوت عالٍ", "بصوت عال", "كرر بعدي", "انطق الكلمة", "تدرب على نطق",
        // English
        "try saying", "try pronouncing", "say it out loud", "read aloud", "read these aloud",
        "practice saying", "repeat after me", "pronounce these", "pronounce this", "speak these",
        "try reading these", "try speaking"
    )

    fun isPronunciationLine(text: String): Boolean {
        val lower = text.lowercase()
        return PRACTICE_PHRASES.any { lower.contains(it) }
    }

    /** Extracts the target symbols/words from the surrounding message so Gemini scores accurately. */
    fun extractTargetPhrase(line: String, fullMessage: String): String {
        val candidates = mutableListOf<String>()
        val sourceLines = fullMessage.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // Collect lines containing bulleted symbols like `• ㅏ = ؟ • ㅣ = ؟ • ㅡ = ؟` or quoted target words.
        for (l in sourceLines) {
            val hasNonLatinTarget = l.any { ch ->
                ch in '\u3130'..'\u318F' || // Hangul Compatibility Jamo (ㅏ, ㅣ, ㅡ)
                    ch in '\uAC00'..'\uD7AF' || // Hangul Syllables
                    ch in '\u3040'..'\u30FF' || // Hiragana / Katakana
                    ch in '\u4E00'..'\u9FFF' // CJK
            }
            if (hasNonLatinTarget || l.contains("= ؟") || l.contains("= ?") || l.startsWith("•")) {
                candidates.add(l)
            }
        }
        val combined = if (candidates.isNotEmpty()) candidates.joinToString(" | ") else line
        return combined.take(400)
    }

    fun parseScoreResponse(raw: String): PronunciationScore? {
        val trimmed = raw.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        runCatching {
            val jsonStart = trimmed.indexOf('{')
            val jsonEnd = trimmed.lastIndexOf('}')
            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                val obj = JSONObject(trimmed.substring(jsonStart, jsonEnd + 1))
                val pct = obj.optInt("percent", -1)
                if (pct in 0..100) {
                    val tip = obj.optString("feedback").trim().take(120)
                    return PronunciationScore(percent = pct, feedback = tip)
                }
            }
        }
        val pctMatch = Regex("""\b(\d{1,3})\s*%""").find(trimmed) ?: return null
        val pct = pctMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return null
        return PronunciationScore(percent = pct, feedback = "")
    }
}

/** Real on-device audio recorder for short pronunciation checks (AAC/M4A, auto-deleted after scoring). */
class PronunciationRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    val isRecording: Boolean get() = recorder != null

    fun start(): File? {
        stopAndGetFile()?.delete()
        val outFile = File(context.cacheDir, "dune_pron_${UUID.randomUUID().toString().take(8)}.m4a")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64_000)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioChannels(1)
            mr.setMaxDuration(15_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentFile = outFile
            outFile
        } catch (_: Exception) {
            runCatching { outFile.delete() }
            recorder = null
            currentFile = null
            null
        }
    }

    fun stopAndGetFile(): File? {
        val mr = recorder
        val file = currentFile
        recorder = null
        currentFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        return file?.takeIf { it.exists() && it.length() > 512L }
    }

    fun release() {
        stopAndGetFile()?.delete()
    }
}

/** Evaluates real recorded audio against the target pronunciation text using Firebase AI Logic. */
object PronunciationEvaluator {
    suspend fun evaluate(
        audioFile: File,
        targetPhrase: String,
        isArabic: Boolean
    ): Result<PronunciationScore> = withContext(Dispatchers.IO) {
        try {
            val audioBytes = audioFile.readBytes()
            if (audioBytes.size < 1024) {
                return@withContext Result.failure(IllegalArgumentException("Recording too short."))
            }
            val model = Firebase.ai.generativeModel(modelName = GeminiAiService.MODEL_FAST_TEXT)
            val feedbackLang = if (isArabic) "Arabic" else "English"
            val prompt = content {
                inlineData(audioBytes, "audio/mp4")
                text(
                    "You are a pronunciation tutor. Listen closely to the user's spoken audio and evaluate how accurately they pronounced the target item(s):\n" +
                        "TARGET: $targetPhrase\n" +
                        "Respond with STRICT JSON ONLY (no markdown, no extra text):\n" +
                        "{\"percent\": <integer 0-100>, \"feedback\": \"<one short tip in $feedbackLang, max 10 words>\"}"
                )
            }
            val response = model.generateContent(prompt)
            val parsed = PronunciationPromptDetector.parseScoreResponse(response.text.orEmpty())
            if (parsed != null) {
                Result.success(parsed)
            } else {
                Result.failure(IllegalStateException("Could not parse pronunciation score."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { audioFile.delete() }
        }
    }
}

private enum class MicUiState { IDLE, RECORDING, EVALUATING }

/**
 * Tiny icon-only inline pronunciation recorder placed directly beside "try saying" / "جرب نطقها"
 * lines. Scores the real recording via Gemini and displays the `%` badge right beside the icon
 * without adding a new message to the conversation.
 */
@Composable
fun InlinePronunciationControl(
    targetPhrase: String,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = DuneTheme.colors
    val scope = rememberCoroutineScope()
    val recorder = remember(context) { PronunciationRecorder(context.applicationContext ?: context) }

    var uiState by remember(targetPhrase) { mutableStateOf(MicUiState.IDLE) }
    var score by remember(targetPhrase) { mutableStateOf<PronunciationScore?>(null) }
    var errorNote by remember(targetPhrase) { mutableStateOf<String?>(null) }
    var showFeedback by remember(targetPhrase) { mutableStateOf(false) }
    var autoStopJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(recorder) {
        onDispose {
            autoStopJob?.cancel()
            recorder.release()
        }
    }

    fun finishAndScore() {
        autoStopJob?.cancel()
        val audioFile = recorder.stopAndGetFile()
        if (audioFile == null) {
            uiState = MicUiState.IDLE
            errorNote = if (isArabic) "قصير جداً" else "Too short"
            return
        }
        uiState = MicUiState.EVALUATING
        errorNote = null
        scope.launch {
            val res = PronunciationEvaluator.evaluate(audioFile, targetPhrase, isArabic)
            res.onSuccess {
                score = it
                errorNote = null
            }.onFailure {
                errorNote = if (isArabic) "تعذر التقييم" else "Retry"
            }
            uiState = MicUiState.IDLE
        }
    }

    fun startRecording() {
        errorNote = null
        val file = recorder.start()
        if (file == null) {
            errorNote = if (isArabic) "الميكروفون غير متاح" else "Mic busy"
            return
        }
        uiState = MicUiState.RECORDING
        autoStopJob?.cancel()
        autoStopJob = scope.launch {
            delay(14_000L)
            if (uiState == MicUiState.RECORDING) finishAndScore()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else errorNote = if (isArabic) "إذن الميكروفون" else "Mic denied"
    }

    val pulse = if (uiState == MicUiState.RECORDING) {
        val transition = rememberInfiniteTransition(label = "mic_pulse")
        val s by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
            label = "mic_scale"
        )
        s
    } else 1f

    Row(
        modifier = modifier.testTag("inline_pronunciation_control"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Minimal icon-only mic control (no bulky button chrome, preserves 48.dp touch target)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = uiState != MicUiState.EVALUATING,
                    role = Role.Button
                ) {
                    when (uiState) {
                        MicUiState.RECORDING -> finishAndScore()
                        MicUiState.IDLE -> {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startRecording()
                            else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        MicUiState.EVALUATING -> Unit
                    }
                }
                .semantics {
                    contentDescription = when (uiState) {
                        MicUiState.RECORDING -> if (isArabic) "إيقاف وتقييم النطق" else "Stop and score pronunciation"
                        MicUiState.EVALUATING -> if (isArabic) "جاري تقييم النطق" else "Evaluating pronunciation"
                        MicUiState.IDLE -> if (isArabic) "سجل نطقك" else "Record pronunciation"
                    }
                }
                .testTag("inline_pronunciation_mic_icon"),
            contentAlignment = Alignment.Center
        ) {
            when (uiState) {
                MicUiState.EVALUATING -> CircularProgressIndicator(
                    strokeWidth = 1.8.dp,
                    color = colors.accentSand,
                    modifier = Modifier.size(14.dp)
                )
                MicUiState.RECORDING -> Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    tint = Color(0xFFEA4335),
                    modifier = Modifier
                        .size(16.dp)
                        .scale(pulse)
                )
                MicUiState.IDLE -> Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = null,
                    tint = colors.accentSand,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Inline % score directly beside the icon (zero new conversation bubble!)
        AnimatedVisibility(
            visible = score != null || errorNote != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(120))
        ) {
            val s = score
            if (s != null) {
                val badgeColor = when {
                    s.percent >= 80 -> MomentumGreen
                    s.percent >= 55 -> colors.accentSand
                    else -> Color(0xFFE06C58)
                }
                Box {
                    Text(
                        text = "${s.percent}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = badgeColor,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.14f))
                            .clickable(enabled = s.feedback.isNotBlank()) { showFeedback = true }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("inline_pronunciation_score")
                    )
                    DropdownMenu(
                        expanded = showFeedback && s.feedback.isNotBlank(),
                        onDismissRequest = { showFeedback = false }
                    ) {
                        Text(
                            text = s.feedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.headingInk,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else if (errorNote != null) {
                Text(
                    text = errorNote.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}
