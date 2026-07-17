package com.hanna.translator.deepl

import android.util.Base64
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class DeepLVoiceClient(
    private val backendBaseUrl: String,
    private val okHttpClient: OkHttpClient = OkHttpClient(),
    private val listener: Listener
) {
    interface Listener {
        fun onConnected()
        fun onSourceTranscript(text: String)
        fun onTargetTranscript(language: String, text: String)
        fun onError(message: String)
        fun onClosed()
    }

    private val isOpen = AtomicBoolean(false)
    private val isStarting = AtomicBoolean(false)
    private var webSocket: WebSocket? = null
    private var latestToken: String? = null

    fun start(direction: String) {
        if (!isStarting.compareAndSet(false, true)) return

        val body = JSONObject()
            .put("direction", direction)
            .put("sourceLanguageMode", "fixed")
            .toString()
            .toRequestBody(JSON)

        val request = Request.Builder()
            .url("${backendBaseUrl.trimEnd('/')}/api/deepl/voice/session")
            .post(body)
            .build()

        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                isStarting.set(false)
                listener.onError("Backend недоступен: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val responseBody = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        isStarting.set(false)
                        listener.onError(readBackendError(it.code, responseBody))
                        return
                    }

                    try {
                        connectWebSocket(JSONObject(responseBody))
                    } catch (error: Throwable) {
                        isStarting.set(false)
                        listener.onError("Не удалось прочитать DeepL session: ${error.message}")
                    }
                }
            }
        })
    }

    fun sendAudioChunk(data: ByteArray) {
        if (!isOpen.get()) return

        val encoded = Base64.encodeToString(data, Base64.NO_WRAP)
        val message = JSONObject()
            .put("source_media_chunk", JSONObject().put("data", encoded))
            .toString()

        webSocket?.send(message)
    }

    fun stop() {
        isStarting.set(false)

        if (isOpen.get()) {
            webSocket?.send(JSONObject().put("end_of_source_media", JSONObject()).toString())
        }

        webSocket?.close(1000, "Stopped by user")
        webSocket = null
        isOpen.set(false)
    }

    private fun connectWebSocket(session: JSONObject) {
        val streamingUrl = session.getString("streaming_url")
        latestToken = session.getString("token")
        val token = latestToken ?: error("Missing DeepL token")
        val request = Request.Builder()
            .url("$streamingUrl?token=$token")
            .build()

        webSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    isStarting.set(false)
                    isOpen.set(true)
                    listener.onConnected()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    isOpen.set(false)
                    isStarting.set(false)
                    listener.onError("DeepL WebSocket ошибка: ${t.message}")
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    isOpen.set(false)
                    isStarting.set(false)
                    listener.onClosed()
                }
            }
        )
    }

    private fun handleMessage(text: String) {
        val message = JSONObject(text)

        when {
            message.has("source_transcript_update") -> {
                val update = message.getJSONObject("source_transcript_update")
                listener.onSourceTranscript(readConcludedSegments(update))
            }
            message.has("target_transcript_update") -> {
                val update = message.getJSONObject("target_transcript_update")
                listener.onTargetTranscript(
                    language = update.optString("language"),
                    text = readConcludedSegments(update)
                )
            }
            message.has("error") -> {
                val error = message.getJSONObject("error")
                listener.onError(error.optString("error_message", "DeepL Voice API error"))
            }
            message.has("end_of_stream") -> {
                listener.onClosed()
            }
        }
    }

    private fun readBackendError(statusCode: Int, responseBody: String): String {
        val fallback = "Backend вернул ошибку $statusCode"

        return try {
            val json = JSONObject(responseBody)
            when (json.optString("error")) {
                "deepl_quota_exceeded" -> {
                    "Лимит DeepL исчерпан. Проверьте Usage или Cost Control в аккаунте DeepL."
                }
                "deepl_forbidden" -> {
                    "DeepL отклонил запрос. Проверьте ключ, endpoint и доступ к Voice API."
                }
                "deepl_unauthorized" -> {
                    "DeepL API key неверный или не найден."
                }
                else -> json.optString("message", fallback)
            }
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun readConcludedSegments(update: JSONObject): String {
        val concluded = update.optJSONArray("concluded") ?: JSONArray()
        return readSegmentText(concluded)
    }

    private fun readSegmentText(segments: JSONArray): String {
        val builder = StringBuilder()
        for (index in 0 until segments.length()) {
            builder.append(segments.getJSONObject(index).optString("text"))
        }
        return builder.toString().trim()
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
