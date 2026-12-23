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
import org.json.JSONObject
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
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    /**
     * 按当前语言准备对应模型
     */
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
                    Log.d(TAG, "日文翻译模型就绪")
                } catch (e: Exception) {
                    Log.w(TAG, "日文模型下载失败: ${e.message}")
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
                    Log.d(TAG, "英文翻译模型就绪")
                } catch (e: Exception) {
                    Log.w(TAG, "英文模型下载失败: ${e.message}")
                    enReady = false
                }
            }
        }
    }

    /**
     * @param language "en" 或 "ja"
     */
    suspend fun translate(text: String, language: String = "en"): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext ""

        // 1. 离线优先
        val offline = if (language == "ja" && jaReady && jaTranslator != null) {
            try {
                jaTranslator!!.translate(text).await()
            } catch (e: Exception) {
                Log.w(TAG, "日文离线翻译失败: ${e.message}")
                null
            }
        } else if (language != "ja" && enReady && enTranslator != null) {
            try {
                enTranslator!!.translate(text).await()
            } catch (e: Exception) {
                Log.w(TAG, "英文离线翻译失败: ${e.message}")
                null
            }
        } else null

        if (!offline.isNullOrBlank() && offline != text) {
            return@withContext offline
        }

        // 2. 在线备用
        try {
            onlineTranslate(text, language == "ja")
        } catch (e: Exception) {
            Log.e(TAG, "在线翻译失败: ${e.message}")
            text
        }
    }

    private fun onlineTranslate(text: String, isJapanese: Boolean): String {
        val encoded = URLEncoder.encode(text.take(450), "UTF-8")
        val langPair = if (isJapanese) "ja|zh-CN" else "en|zh-CN"
        val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$langPair"

        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("HTTP ${response.code}")
            val body = response.body?.string() ?: throw Exception("empty body")
            val json = JSONObject(body)
            val translated = json.optJSONObject("responseData")
                ?.optString("translatedText")
            return translated?.takeIf { it.isNotBlank() && it != text } ?: text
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
