package com.hanna.translator.deepl

import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

class DeepLTextClient(
    private val backendBaseUrl: String,
    private val okHttpClient: OkHttpClient = OkHttpClient()
) {
    interface Listener {
        fun onTranslated(text: String)
        fun onError(message: String)
    }

    fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        listener: Listener
    ) {
        val body = JSONObject()
            .put("text", text)
            .put("sourceLang", sourceLang)
            .put("targetLang", targetLang)
            .toString()
            .toRequestBody(JSON)

        val request = Request.Builder()
            .url("${backendBaseUrl.trimEnd('/')}/api/deepl/translate")
            .post(body)
            .build()

        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                listener.onError("Text API недоступен: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val responseBody = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        listener.onError("Text API ошибка ${it.code}")
                        return
                    }

                    try {
                        val translations = JSONObject(responseBody).getJSONArray("translations")
                        listener.onTranslated(translations.getJSONObject(0).getString("text"))
                    } catch (error: Throwable) {
                        listener.onError("Не удалось прочитать перевод: ${error.message}")
                    }
                }
            }
        })
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
