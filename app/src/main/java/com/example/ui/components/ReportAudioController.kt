package com.example.ui.components

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.SavedContract
import com.example.domain.model.FindingSeverity
import java.util.Locale

@Stable
class ReportAudioController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready by mutableStateOf(false)

    var isSpeaking by mutableStateOf(false)
        private set

    var isUnavailable by mutableStateOf(false)
        private set

    var speechRate by mutableFloatStateOf(1.0f)
        private set

    private var pendingText: String? = null

    private fun ensureInitialized() {
        if (tts != null || isUnavailable) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val result = engine.setLanguage(Locale.getDefault())
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.US)
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { isSpeaking = true }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { isSpeaking = false }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { isSpeaking = false }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { isSpeaking = false }
                    }
                })
                mainHandler.post {
                    ready = true
                    val queued = pendingText
                    pendingText = null
                    if (!queued.isNullOrBlank()) {
                        speakNow(queued)
                    }
                }
            } else {
                mainHandler.post {
                    isUnavailable = true
                    isSpeaking = false
                }
            }
        }
    }

    fun toggleSpeak(script: String) {
        if (isSpeaking) {
            stop()
            return
        }
        ensureInitialized()
        if (ready) {
            speakNow(script)
        } else if (!isUnavailable) {
            pendingText = script
            isSpeaking = true
        }
    }

    fun cycleSpeed(): Float {
        speechRate = when {
            speechRate < 1.15f -> 1.25f
            speechRate < 1.4f -> 1.5f
            else -> 1.0f
        }
        tts?.setSpeechRate(speechRate)
        return speechRate
    }

    fun stop() {
        pendingText = null
        tts?.stop()
        isSpeaking = false
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private fun speakNow(script: String) {
        val engine = tts ?: return
        engine.setSpeechRate(speechRate)
        val trimmed = script.take(3800)
        engine.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, "fineprint_summary")
        isSpeaking = true
    }

    companion object {
        fun buildReportSpeechScript(contract: SavedContract): String = buildString {
            val report = contract.report
            append("FinePrint audio summary for ${contract.title}. ")
            append("Overall risk rating: ${report.overallRiskLevel.label}. ")
            append("Contract status: ${report.lifecycleStatus.label}. ")
            append(report.plainEnglishSummary)
            append(" ")

            val topFindings = report.findings
                .filter { it.severity == FindingSeverity.RED_FLAG || it.severity == FindingSeverity.WATCH_OUT }
                .take(4)
            if (topFindings.isNotEmpty()) {
                append("Top clauses to review: ")
                topFindings.forEachIndexed { idx, finding ->
                    append("${idx + 1}. ${finding.title}. ${finding.plainEnglishExplanation} ")
                    if (finding.suggestedPushback.isNotBlank()) {
                        append("Suggested pushback: ${finding.suggestedPushback} ")
                    }
                }
            }
            append("Reminder: this is informational document analysis, not legal advice.")
        }
    }
}

@Composable
fun rememberReportAudioController(): ReportAudioController {
    val context = LocalContext.current
    val controller = remember { ReportAudioController(context) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
