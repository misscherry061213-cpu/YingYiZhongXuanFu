package com.example.screentranslate.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class TextBlock(
    val text: String,
    val boundingBox: Rect
)

class TextRecognizerHelper {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /**
     * 识别 Bitmap 中的文本，返回带位置的文本块列表
     */
    suspend fun recognizeWithBoxes(bitmap: Bitmap): List<TextBlock> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = recognizer.process(image).await()

        val blocks = mutableListOf<TextBlock>()
        for (block in result.textBlocks) {
            val box = block.boundingBox ?: continue
            val text = block.text.trim()
            if (text.isNotBlank()) {
                blocks.add(TextBlock(text, box))
            }
        }
        return blocks
    }

    /**
     * 兼容旧接口：只返回纯文本
     */
    suspend fun recognize(bitmap: Bitmap): String {
        return recognizeWithBoxes(bitmap).joinToString("\n") { it.text }
    }

    fun close() {
        recognizer.close()
    }
}