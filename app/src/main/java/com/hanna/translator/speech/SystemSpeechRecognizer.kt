package com.hanna.translator.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class SystemSpeechRecognizer(
    private val context: Context,
    private val languageTag: String?,
    private val autoDetectLanguage: Boolean = false,
    private val listener: Listener
) {
    interface Listener {
        fun onResult(text: String, detectedLanguage: String?)
        fun onError(message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var isRunning = false
    private var lastDetectedLanguage: String? = null

    fun start() {
        if (isRunning) return
        isRunning = true
        mainHandler.post { startListening() }
    }

    fun stop() {
        isRunning = false
        mainHandler.post {
            recognizer?.stopListening()
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun startListening() {
        if (!isRunning) return

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener.onError("Системное распознавание речи недоступно")
            return
        }

        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onLanguageDetection(results: Bundle) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        lastDetectedLanguage = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                    }
                }

                override fun onError(error: Int) {
                    if (isRunning) {
                        mainHandler.postDelayed({ startListening() }, RESTART_DELAY_MS)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()

                    if (text.isNotBlank()) {
                        listener.onResult(text, lastDetectedLanguage)
                    }

                    if (isRunning) {
                        mainHandler.postDelayed({ startListening() }, RESTART_DELAY_MS)
                    }
                }
            })
            startListening(createIntent())
        }
    }

    private fun createIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            languageTag?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && autoDetectLanguage) {
                val allowedLanguages = arrayListOf("ru-RU", "zh-CN")
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    allowedLanguages
                )
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                )
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    allowedLanguages
                )
            }
        }
    }

    companion object {
        private const val RESTART_DELAY_MS = 300L
    }
}
