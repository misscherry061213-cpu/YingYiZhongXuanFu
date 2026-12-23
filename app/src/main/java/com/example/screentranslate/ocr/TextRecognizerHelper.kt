package com.example.screentranslate.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class TextBlock(
    val text: String,
    val boundingBox: Rect
)

class TextRecognizerHelper {

    private val latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val japaneseRecognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())

    /**
     * @param language "en" 只识别英文，"ja" 只识别日文
     */
    suspend fun recognizeWithBoxes(bitmap: Bitmap, language: String = "en"): List<TextBlock> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val blocks = mutableListOf<TextBlock>()

        if (language == "ja") {
            // 只跑日文识别
            try {
                val result = japaneseRecognizer.process(image).await()
                for (block in result.textBlocks) {
                    val box = block.boundingBox ?: continue
                    val text = block.text.trim()
                    if (text.isNotBlank()) {
                        blocks.add(TextBlock(text, box))
                    }
                }
            } catch (_: Exception) {
            }
        } else {
            // 只跑英文识别
            try {
                val result = latinRecognizer.process(image).await()
                for (block in result.textBlocks) {
                    val box = block.boundingBox ?: continue
                    val text = block.text.trim()
                    if (text.isNotBlank() && text.length >= 2) {
                        blocks.add(TextBlock(text, box))
                    }
                }
            } catch (_: Exception) {
            }
        }

        return blocks
    }

    suspend fun recognize(bitmap: Bitmap): String {
        return recognizeWithBoxes(bitmap, "en").joinToString("\n") { it.text }
    }

    fun close() {
        latinRecognizer.close()
        japaneseRecognizer.close()
    }
}
