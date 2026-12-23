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

    suspend fun prepare() {
        // 英文 → 中文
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

        // 日文 → 中文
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
    }

    /**
     * 自动判断主要是英文还是日文，再翻译成简体中文
     */
    suspend fun translate(text: String): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext ""

        val isJapanese = containsJapanese(text)

        // 1. 优先离线
        val offline = if (isJapanese && jaReady && jaTranslator != null) {
            try {
                jaTranslator!!.translate(text).await()
            } catch (e: Exception) {
                Log.w(TAG, "日文离线翻译失败: ${e.message}")
                null
            }
        } else if (!isJapanese && enReady && enTranslator != null) {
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
            onlineTranslate(text, isJapanese)
        } catch (e: Exception) {
            Log.e(TAG, "在线翻译失败: ${e.message}")
            text
        }
    }

    private fun containsJapanese(text: String): Boolean {
        return text.any { ch ->
            ch in '\u3040'..'\u30FF' ||  // 平假名 + 片假名
            ch in '\u4E00'..'\u9FFF'     // 汉字（日文也可能有）
        } && text.any { it in '\u3040'..'\u30FF' }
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