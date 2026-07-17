package com.hanna.translator.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationCompat
import com.hanna.translator.BuildConfig
import com.hanna.translator.audio.AudioCaptureEngine
import com.hanna.translator.deepl.DeepLTextClient
import com.hanna.translator.deepl.DeepLVoiceClient
import com.hanna.translator.MainActivity
import com.hanna.translator.R
import com.hanna.translator.speech.SystemSpeechRecognizer
import com.hanna.translator.speech.TranslationSpeaker
import java.util.Locale

class TranslationForegroundService : Service() {
    private var audioCaptureEngine: AudioCaptureEngine? = null
    private var deepLVoiceClient: DeepLVoiceClient? = null
    private var deepLTextClient: DeepLTextClient? = null
    private var systemSpeechRecognizer: SystemSpeechRecognizer? = null
    private var translationSpeaker: TranslationSpeaker? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationUpdateMs = 0L
    private var currentStatusText = "Подготовка микрофона"
    private var targetLocale: Locale = Locale.SIMPLIFIED_CHINESE
    private var sourceLanguageCode = "ru"
    private var targetLanguageCode = "zh-HANS"
    private var directionKey = DEFAULT_DIRECTION
    private var speechEnabled = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopDeepLClient()
                stopFallbackRecognizer()
                stopSpeaker()
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
            }
            else -> {
                acquireWakeLock()
                startForegroundMode()
                val isAutoDirection = intent?.getStringExtra(EXTRA_DIRECTION) == AUTO_DIRECTION
                startDeepLClient(intent)
                if (!isAutoDirection) {
                    startCapture()
                }
            }
        }

        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onDestroy() {
        stopCapture()
        stopDeepLClient()
        stopFallbackRecognizer()
        stopSpeaker()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (audioCaptureEngine != null) {
            acquireWakeLock()
            startForegroundMode()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun startForegroundMode() {
        val notification = createNotification(currentStatusText)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCapture() {
        if (audioCaptureEngine != null) return

        audioCaptureEngine = AudioCaptureEngine(
            listener = object : AudioCaptureEngine.Listener {
                override fun onAudioChunk(data: ByteArray, bytesRead: Int, voiceLevel: Float) {
                    deepLVoiceClient?.sendAudioChunk(data)
                    updateMicrophoneLevel(voiceLevel)
                }

                override fun onError(error: Throwable) {
                    publishState(status = "error", source = "Ошибка микрофона")
                    updateNotification("Ошибка микрофона")
                    stopSelf()
                }
            }
        ).also { engine ->
            engine.start()
        }
    }

    private fun stopCapture() {
        audioCaptureEngine?.stop()
        audioCaptureEngine = null
    }

    private fun startDeepLClient(intent: Intent?) {
        if (deepLVoiceClient != null) return

        val direction = intent?.getStringExtra(EXTRA_DIRECTION) ?: DEFAULT_DIRECTION
        directionKey = direction
        applyDirection(direction)
        speechEnabled = intent?.getBooleanExtra(EXTRA_SPEECH_ENABLED, true) ?: true
        startSpeaker()

        if (direction == AUTO_DIRECTION) {
            startTextFallback("Auto conversation mode")
            return
        }

        currentStatusText = "Подключение к DeepL"
        publishState(status = "translating", translated = currentStatusText)
        updateNotification(currentStatusText)

        deepLVoiceClient = DeepLVoiceClient(
            backendBaseUrl = BuildConfig.BACKEND_BASE_URL,
            listener = object : DeepLVoiceClient.Listener {
                override fun onConnected() {
                    currentStatusText = "DeepL подключен"
                    publishState(status = "listening", translated = "DeepL подключен, говорите")
                    updateNotification(currentStatusText)
                }

                override fun onSourceTranscript(text: String) {
                    if (text.isNotBlank()) {
                        currentStatusText = "Распознано: ${text.take(NOTIFICATION_TEXT_LIMIT)}"
                        publishState(status = "listening", source = text)
                        updateNotification(currentStatusText)
                    }
                }

                override fun onTargetTranscript(language: String, text: String) {
                    if (text.isNotBlank()) {
                        currentStatusText = "Перевод: ${text.take(NOTIFICATION_TEXT_LIMIT)}"
                        publishState(status = "speaking", translated = text)
                        if (speechEnabled) {
                            translationSpeaker?.speak(text)
                        }
                        updateNotification(currentStatusText)
                    }
                }

                override fun onError(message: String) {
                    currentStatusText = message.take(NOTIFICATION_TEXT_LIMIT)
                    publishState(status = "error", translated = currentStatusText)
                    updateNotification(currentStatusText)
                    startTextFallback(message)
                }

                override fun onClosed() {
                    currentStatusText = "DeepL соединение закрыто"
                    publishState(status = "idle", translated = currentStatusText)
                    updateNotification(currentStatusText)
                }
            }
        ).also { client ->
            client.start(direction)
        }
    }

    private fun stopDeepLClient() {
        deepLVoiceClient?.stop()
        deepLVoiceClient = null
    }

    private fun startTextFallback(reason: String) {
        if (systemSpeechRecognizer != null) return

        stopCapture()
        stopDeepLClient()

        currentStatusText = "Fallback: системное распознавание"
        publishState(
            status = "listening",
            translated = "Voice API недоступен, включен fallback через Android SpeechRecognizer"
        )
        updateNotification("$currentStatusText - $reason")

        deepLTextClient = DeepLTextClient(BuildConfig.BACKEND_BASE_URL)
        systemSpeechRecognizer = SystemSpeechRecognizer(
            context = this,
            languageTag = when (directionKey) {
                "zh-to-ru" -> "zh-CN"
                AUTO_DIRECTION -> null
                else -> "ru-RU"
            },
            autoDetectLanguage = directionKey == AUTO_DIRECTION,
            listener = object : SystemSpeechRecognizer.Listener {
                override fun onResult(text: String, detectedLanguage: String?) {
                    if (directionKey == AUTO_DIRECTION) {
                        applyDirection(detectDirection(text, detectedLanguage))
                        translationSpeaker?.setLanguage(targetLocale)
                    }

                    publishState(status = "translating", source = text)
                    deepLTextClient?.translate(
                        text = text,
                        sourceLang = sourceLanguageCode,
                        targetLang = targetLanguageCode,
                        listener = object : DeepLTextClient.Listener {
                            override fun onTranslated(text: String) {
                                publishState(status = "speaking", translated = text)
                                updateNotification("Перевод: ${text.take(NOTIFICATION_TEXT_LIMIT)}")
                                if (speechEnabled) {
                                    translationSpeaker?.speak(text)
                                }
                            }

                            override fun onError(message: String) {
                                publishState(status = "error", translated = message)
                                updateNotification(message)
                            }
                        }
                    )
                }

                override fun onError(message: String) {
                    publishState(status = "error", translated = message)
                    updateNotification(message)
                }
            }
        ).also { recognizer ->
            recognizer.start()
        }
    }

    private fun stopFallbackRecognizer() {
        systemSpeechRecognizer?.stop()
        systemSpeechRecognizer = null
        deepLTextClient = null
    }

    private fun applyDirection(direction: String) {
        if (direction == "zh-to-ru") {
            sourceLanguageCode = "zh"
            targetLanguageCode = "ru"
            targetLocale = Locale("ru", "RU")
        } else {
            sourceLanguageCode = "ru"
            targetLanguageCode = "zh-HANS"
            targetLocale = Locale.SIMPLIFIED_CHINESE
        }
    }

    private fun detectDirection(text: String, detectedLanguage: String?): String {
        val normalizedLanguage = detectedLanguage?.lowercase().orEmpty()

        return when {
            normalizedLanguage.startsWith("zh") -> "zh-to-ru"
            normalizedLanguage.startsWith("ru") -> "ru-to-zh"
            hasChineseCharacters(text) -> "zh-to-ru"
            else -> "ru-to-zh"
        }
    }

    private fun hasChineseCharacters(text: String): Boolean {
        return text.any { character ->
            character.code in 0x4E00..0x9FFF ||
                character.code in 0x3400..0x4DBF ||
                character.code in 0xF900..0xFAFF
        }
    }

    private fun startSpeaker() {
        if (translationSpeaker != null) return

        translationSpeaker = TranslationSpeaker(
            context = this,
            listener = object : TranslationSpeaker.Listener {
                override fun onReady() {
                    translationSpeaker?.setLanguage(targetLocale)
                }

                override fun onError(message: String) {
                    publishState(status = "error", translated = message)
                    updateNotification(message)
                }
            }
        )
    }

    private fun stopSpeaker() {
        translationSpeaker?.shutdown()
        translationSpeaker = null
    }

    private fun updateMicrophoneLevel(voiceLevel: Float) {
        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdateMs < NOTIFICATION_UPDATE_INTERVAL_MS) return

        lastNotificationUpdateMs = now
        val levelPercent = (voiceLevel * 100).toInt().coerceIn(0, 100)
        updateNotification("$currentStatusText - микрофон $levelPercent%")
    }

    private fun publishState(
        status: String? = null,
        source: String? = null,
        translated: String? = null
    ) {
        val intent = Intent(ACTION_STATE).apply {
            setPackage(packageName)
            status?.let { putExtra(EXTRA_STATUS, it) }
            source?.let { putExtra(EXTRA_SOURCE_TEXT, it) }
            translated?.let { putExtra(EXTRA_TRANSLATED_TEXT, it) }
        }
        sendBroadcast(intent)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "LiveTranslator:AudioCapture"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification(contentText: String) {
        NotificationManagerCompat.from(this).notify(
            NOTIFICATION_ID,
            createNotification(contentText)
        )
    }

    private fun createNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Live Translator")
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live translation",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Постоянное уведомление во время перевода"
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    companion object {
        const val ACTION_START = "com.hanna.translator.action.START"
        const val ACTION_STOP = "com.hanna.translator.action.STOP"
        const val ACTION_STATE = "com.hanna.translator.action.STATE"
        const val EXTRA_DIRECTION = "com.hanna.translator.extra.DIRECTION"
        const val EXTRA_SPEECH_ENABLED = "com.hanna.translator.extra.SPEECH_ENABLED"
        const val EXTRA_STATUS = "com.hanna.translator.extra.STATUS"
        const val EXTRA_SOURCE_TEXT = "com.hanna.translator.extra.SOURCE_TEXT"
        const val EXTRA_TRANSLATED_TEXT = "com.hanna.translator.extra.TRANSLATED_TEXT"
        private const val AUTO_DIRECTION = "auto"
        private const val DEFAULT_DIRECTION = "ru-to-zh"
        private const val CHANNEL_ID = "live_translation"
        private const val NOTIFICATION_ID = 1001
        private const val NOTIFICATION_UPDATE_INTERVAL_MS = 900L
        private const val NOTIFICATION_TEXT_LIMIT = 80
    }
}
