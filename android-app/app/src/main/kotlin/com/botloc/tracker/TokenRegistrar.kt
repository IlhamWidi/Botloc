package com.botloc.tracker

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object TokenRegistrar {
    private const val TAG = "TokenRegistrar"
    private const val PREFS_NAME = "botloc_prefs"
    private const val KEY_REGISTERED_TOKEN = "registered_fcm_token"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun isTokenRegistered(context: Context, token: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_REGISTERED_TOKEN, null) == token
    }

    suspend fun registerToken(context: Context, token: String): Boolean = withContext(Dispatchers.IO) {
        val backendUrl = BuildConfig.BACKEND_URL.trimEnd('/')
        val appSecret = BuildConfig.APP_API_SECRET

        if (backendUrl.isBlank() || appSecret.isBlank()) {
            Log.e(TAG, "BACKEND_URL atau APP_API_SECRET belum diisi di local.properties")
            return@withContext false
        }

        val payload = JSONObject()
            .put("token", token)
            .put("deviceId", "primary")
            .toString()

        val request = Request.Builder()
            .url("$backendUrl/api/register-token")
            .addHeader("X-App-Secret", appSecret)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_REGISTERED_TOKEN, token)
                        .apply()
                    true
                } else {
                    Log.e(TAG, "Register token gagal: ${response.code} ${response.body?.string()}")
                    false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saat register token ke backend", e)
            false
        }
    }
}
