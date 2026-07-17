package com.hanna.translator

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hanna.translator.service.TranslationForegroundService
import com.hanna.translator.ui.TranslatorApp
import com.hanna.translator.ui.theme.TranslatorTheme

class MainActivity : ComponentActivity() {
    private var state by mutableStateOf(TranslatorUiState())

    private val translationStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != TranslationForegroundService.ACTION_STATE) return

            val nextStatus = when (intent.getStringExtra(TranslationForegroundService.EXTRA_STATUS)) {
                "idle" -> SessionStatus.Idle
                "listening" -> SessionStatus.Listening
                "translating" -> SessionStatus.Translating
                "speaking" -> SessionStatus.Speaking
                "error" -> SessionStatus.Error
                else -> state.status
            }

            state = state.copy(
                status = nextStatus,
                sourceText = intent.getStringExtra(TranslationForegroundService.EXTRA_SOURCE_TEXT)
                    ?: state.sourceText,
                translatedText = intent.getStringExtra(TranslationForegroundService.EXTRA_TRANSLATED_TEXT)
                    ?: state.translatedText
            )
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true ||
            hasPermission(Manifest.permission.RECORD_AUDIO)

        if (audioGranted) {
            startTranslationService()
        } else {
            state = state.copy(
                status = SessionStatus.Error,
                sourceText = "Нет доступа к микрофону",
                translatedText = "Разрешите микрофон в настройках приложения"
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            TranslatorTheme {
                TranslatorApp(
                    state = state,
                    onDirectionSelected = { direction ->
                        state = state.copy(direction = direction)
                    },
                    onToggleListening = {
                        if (state.status == SessionStatus.Idle || state.status == SessionStatus.Error) {
                            requestPermissionsOrStart()
                        } else {
                            stopTranslationService()
                        }
                    },
                    onToggleSpeech = {
                        state = state.copy(isSpeechEnabled = !state.isSpeechEnabled)
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            translationStateReceiver,
            IntentFilter(TranslationForegroundService.ACTION_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        unregisterReceiver(translationStateReceiver)
        super.onStop()
    }

    private fun requestPermissionsOrStart() {
        val permissionsToRequest = buildList {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                add(Manifest.permission.RECORD_AUDIO)
            }

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isEmpty()) {
            startTranslationService()
        } else {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun startTranslationService() {
        val intent = Intent(this, TranslationForegroundService::class.java).apply {
            action = TranslationForegroundService.ACTION_START
            putExtra(TranslationForegroundService.EXTRA_DIRECTION, state.direction.backendKey)
            putExtra(TranslationForegroundService.EXTRA_SPEECH_ENABLED, state.isSpeechEnabled)
        }

        ContextCompat.startForegroundService(this, intent)

        state = state.copy(
            status = SessionStatus.Listening,
            sourceText = "Готов слушать речь",
            translatedText = "Перевод появится здесь"
        )
    }

    private fun stopTranslationService() {
        val intent = Intent(this, TranslationForegroundService::class.java).apply {
            action = TranslationForegroundService.ACTION_STOP
        }

        startService(intent)

        state = state.copy(
            status = SessionStatus.Idle,
            sourceText = "Сессия остановлена"
        )
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}
