package com.example.roadsignai

import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class GigaChatClient(
    private val authKey: String, // Authorization Key из личного кабинета GigaChat Studio
    private val model: String = "GigaChat"
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Геттер вместо поля — устраняет ошибку "Property must be initialized"
    val isConfigured: Boolean
        get() = authKey.isNotBlank() && !authKey.startsWith("ВАШ_")

    @Volatile private var cachedToken: String? = null
    @Volatile private var tokenExpiry: Long = 0L

    private fun getToken(): String {
        val now = System.currentTimeMillis()
        if (cachedToken != null && now < tokenExpiry) return cachedToken!!

        val formBody = FormBody.Builder()
            .add("scope", "GIGACHAT_API_PERS") // для физлиц
            .build()

        val request = Request.Builder()
            .url("https://ngw.devices.sberbank.ru:9443/api/v2/oauth")
            .addHeader("Content-Type", "application/x-www-form-urlencoded")
            .addHeader("Accept", "application/json")
            .addHeader("RqUID", UUID.randomUUID().toString())
            .addHeader("Authorization", "Basic $authKey")
            .post(formBody)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw RuntimeException("GigaChat auth ${response.code}: ${response.body?.string()}")
            val json = JSONObject(response.body?.string() ?: "{}")
            cachedToken = json.getString("access_token")
            tokenExpiry = now + 25 * 60 * 1000L
            return cachedToken!!
        }
    }

    fun ask(systemPrompt: String, userQuestion: String): String {
        if (!isConfigured) throw IllegalStateException("GigaChat не настроен")

        val token = getToken()
        // АКТУАЛЬНЫЙ адрес API (старый gigachat.devices.sberbank.ru отключается 25.12.2026)
        val url = "https://api.giga.chat/v1/chat/completions"

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userQuestion)
            })
        }

        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.2)
            put("max_tokens", 600)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw RuntimeException("GigaChat ${response.code}: $raw")
            val json = JSONObject(raw)
            return json.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        }
    }
}