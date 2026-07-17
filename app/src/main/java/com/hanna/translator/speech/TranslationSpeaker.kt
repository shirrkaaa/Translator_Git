package com.hanna.translator.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale
import java.util.UUID

class TranslationSpeaker(
    context: Context,
    private val listener: Listener
) : TextToSpeech.OnInitListener {
    interface Listener {
        fun onReady()
        fun onError(message: String)
    }

    private val textToSpeech = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var pendingLocale: Locale = Locale.SIMPLIFIED_CHINESE

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            textToSpeech.setSpeechRate(DEFAULT_SPEECH_RATE)
            textToSpeech.setPitch(DEFAULT_PITCH)
            setLanguage(pendingLocale)
            listener.onReady()
        } else {
            listener.onError("TTS не запустился")
        }
    }

    fun setLanguage(locale: Locale) {
        pendingLocale = locale
        if (!isReady) return

        val result = textToSpeech.setLanguage(locale)
        if (
            result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            listener.onError("Нет установленного голоса для ${locale.toLanguageTag()}")
            return
        }

        chooseBestVoice(locale)?.let { voice ->
            textToSpeech.voice = voice
        }
    }

    fun speak(text: String) {
        if (!isReady || text.isBlank()) return

        textToSpeech.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            UUID.randomUUID().toString()
        )
    }

    fun stop() {
        textToSpeech.stop()
    }

    fun shutdown() {
        textToSpeech.stop()
        textToSpeech.shutdown()
        isReady = false
    }

    private fun chooseBestVoice(locale: Locale): Voice? {
        val voices = textToSpeech.voices ?: return null
        val language = locale.language
        val country = locale.country

        return voices
            .asSequence()
            .filter { voice ->
                voice.locale.language == language &&
                    !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            .sortedWith(
                compareByDescending<Voice> { voice ->
                    if (voice.locale.country.equals(country, ignoreCase = true)) 1 else 0
                }.thenByDescending { voice ->
                    voice.quality
                }.thenBy { voice ->
                    voice.latency
                }.thenBy { voice ->
                    if (voice.isNetworkConnectionRequired) 1 else 0
                }
            )
            .firstOrNull()
    }

    companion object {
        private const val DEFAULT_SPEECH_RATE = 0.92f
        private const val DEFAULT_PITCH = 1.0f
    }
}
