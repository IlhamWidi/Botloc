package com.botloc.tracker

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object TelegramSender {
    private const val TAG = "TelegramSender"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun sendMessage(text: String): Boolean = withContext(Dispatchers.IO) {
        val token = BuildConfig.TELEGRAM_BOT_TOKEN
        val chatId = BuildConfig.AUTHORIZED_CHAT_ID

        if (token.isBlank() || chatId.isBlank()) {
            Log.e(TAG, "TELEGRAM_BOT_TOKEN atau AUTHORIZED_CHAT_ID belum diisi di local.properties")
            return@withContext false
        }

        val url = "https://api.telegram.org/bot$token/sendMessage"
        val body = FormBody.Builder()
            .add("chat_id", chatId)
            .add("text", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .post(body)
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "Telegram API error: ${response.code} ${response.body?.string()}")
                }
                response.isSuccessful
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengirim pesan ke Telegram", e)
            false
        }
    }
}
