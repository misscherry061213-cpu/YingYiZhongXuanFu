package com.example.screentranslate.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

data class TextBlock(
    val text: String,
    val boundingBox: Rect
)

class TextRecognizerHelper {

    private val latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val japaneseRecognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())

    /**
     * 优先用整块文字（解决跨行问题），英文和日文并行识别加快速度
     */
    suspend fun recognizeWithBoxes(bitmap: Bitmap): List<TextBlock> = coroutineScope {
        val image = InputImage.fromBitmap(bitmap, 0)
        val blocks = mutableListOf<TextBlock>()

        // 英文和日文并行跑，比串行快
        val latinDeferred = async {
            try {
                latinRecognizer.process(image).await()
            } catch (_: Exception) {
                null
            }
        }
        val jpDeferred = async {
            try {
                japaneseRecognizer.process(image).await()
            } catch (_: Exception) {
                null
            }
        }

        // 处理英文结果：优先用 block 整块，避免把多行标题拆碎
        val latinResult = latinDeferred.await()
        if (latinResult != null) {
            for (block in latinResult.textBlocks) {
                val box = block.boundingBox ?: continue
                val text = block.text.trim()
                if (text.isNotBlank() && text.length >= 2) {
                    blocks.add(TextBlock(text, box))
                }
            }
        }

        // 处理日文结果
        val jpResult = jpDeferred.await()
        if (jpResult != null) {
            for (block in jpResult.textBlocks) {
                val box = block.boundingBox ?: continue
                val text = block.text.trim()
                if (text.isNotBlank() && !isOverlapping(blocks, box)) {
                    blocks.add(TextBlock(text, box))
                }
            }
        }

        blocks
    }

    private fun isOverlapping(existing: List<TextBlock>, box: Rect): Boolean {
        for (b in existing) {
            val other = b.boundingBox
            if (Rect.intersects(other, box)) {
                val inter = Rect()
                inter.setIntersect(other, box)
                val area = inter.width() * inter.height()
                val minArea = minOf(other.width() * other.height(), box.width() * box.height())
                if (minArea > 0 && area.toFloat() / minArea > 0.55f) {
                    return true
                }
            }
        }
        return false
    }

    suspend fun recognize(bitmap: Bitmap): String {
        return recognizeWithBoxes(bitmap).joinToString("\n") { it.text }
    }

    fun close() {
        latinRecognizer.close()
        japaneseRecognizer.close()
    }
}
