package com.example.screentranslate.translate

import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TranslatorHelper {

    companion object {
        private const val TAG = "TranslatorHelper"
    }

    private var enTranslator: Translator? = null
    private var jaTranslator: Translator? = null
    private var enReady = false
    private var jaReady = false

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun prepare(language: String = "en") {
        if (language == "ja") {
            if (jaTranslator == null) {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.JAPANESE)
                    .setTargetLanguage(TranslateLanguage.CHINESE)
                    .build()
                jaTranslator = Translation.getClient(options)
                try {
                    jaTranslator?.downloadModelIfNeeded(
                        DownloadConditions.Builder().build()
                    )?.await()
                    jaReady = true
                    Log.d(TAG, "日文离线模型就绪")
                } catch (e: Exception) {
                    Log.w(TAG, "日文离线模型失败: ${e.message}")
                    jaReady = false
                }
            }
        } else {
            if (enTranslator == null) {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH)
                    .setTargetLanguage(TranslateLanguage.CHINESE)
                    .build()
                enTranslator = Translation.getClient(options)
                try {
                    enTranslator?.downloadModelIfNeeded(
                        DownloadConditions.Builder().build()
                    )?.await()
                    enReady = true
                    Log.d(TAG, "英文离线模型就绪")
                } catch (e: Exception) {
                    Log.w(TAG, "英文离线模型失败: ${e.message}")
                    enReady = false
                }
            }
        }
    }

    suspend fun translate(text: String, language: String = "en"): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext ""

        // 1. 优先用 Google 在线翻译（质量更好）
        try {
            val online = googleTranslate(text, language)
            if (online.isNotBlank() && online != text) {
                return@withContext online
            }
        } catch (e: Exception) {
            Log.w(TAG, "Google 在线翻译失败: ${e.message}")
        }

        // 2. 离线备用
        val offline = if (language == "ja" && jaReady && jaTranslator != null) {
            try {
                jaTranslator!!.translate(text).await()
            } catch (e: Exception) {
                null
            }
        } else if (language != "ja" && enReady && enTranslator != null) {
            try {
                enTranslator!!.translate(text).await()
            } catch (e: Exception) {
                null
            }
        } else null

        if (!offline.isNullOrBlank() && offline != text) {
            return@withContext offline
        }

        text
    }

    /**
     * Google 翻译免费接口（无需 API Key）
     */
    private fun googleTranslate(text: String, language: String): String {
        val sl = if (language == "ja") "ja" else "en"
        val encoded = URLEncoder.encode(text.take(500), "UTF-8")
        val url =
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=zh-CN&dt=t&q=$encoded"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("HTTP ${response.code}")
            val body = response.body?.string() ?: throw Exception("empty body")

            // 返回格式: [[["译文","原文",...],...],...]
            val json = JSONArray(body)
            val sentences = json.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val item = sentences.getJSONArray(i)
                sb.append(item.getString(0))
            }
            return sb.toString().trim()
        }
    }

    fun close() {
        enTranslator?.close()
        jaTranslator?.close()
        enTranslator = null
        jaTranslator = null
        enReady = false
        jaReady = false
    }
}
