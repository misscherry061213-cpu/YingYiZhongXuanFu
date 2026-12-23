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
     * 同时用英文和日文识别器，合并结果，提高识别率
     */
    suspend fun recognizeWithBoxes(bitmap: Bitmap): List<TextBlock> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val blocks = mutableListOf<TextBlock>()

        // 1. 英文 / 拉丁文字
        try {
            val latinResult = latinRecognizer.process(image).await()
            for (block in latinResult.textBlocks) {
                val box = block.boundingBox ?: continue
                // 优先用行级别，识别更细
                if (block.lines.isNotEmpty()) {
                    for (line in block.lines) {
                        val lineBox = line.boundingBox ?: continue
                        val text = line.text.trim()
                        if (text.isNotBlank() && text.length >= 2) {
                            blocks.add(TextBlock(text, lineBox))
                        }
                    }
                } else {
                    val text = block.text.trim()
                    if (text.isNotBlank() && text.length >= 2) {
                        blocks.add(TextBlock(text, box))
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. 日文
        try {
            val jpResult = japaneseRecognizer.process(image).await()
            for (block in jpResult.textBlocks) {
                val box = block.boundingBox ?: continue
                if (block.lines.isNotEmpty()) {
                    for (line in block.lines) {
                        val lineBox = line.boundingBox ?: continue
                        val text = line.text.trim()
                        if (text.isNotBlank() && text.length >= 1) {
                            // 避免和已有英文块高度重叠
                            if (!isOverlapping(blocks, lineBox)) {
                                blocks.add(TextBlock(text, lineBox))
                            }
                        }
                    }
                } else {
                    val text = block.text.trim()
                    if (text.isNotBlank() && !isOverlapping(blocks, box)) {
                        blocks.add(TextBlock(text, box))
                    }
                }
            }
        } catch (_: Exception) {
        }

        return blocks
    }

    private fun isOverlapping(existing: List<TextBlock>, box: Rect): Boolean {
        for (b in existing) {
            val other = b.boundingBox
            val overlap = Rect.intersects(other, box)
            if (overlap) {
                // 重叠面积较大才认为是重复
                val inter = Rect()
                inter.setIntersect(other, box)
                val area = inter.width() * inter.height()
                val minArea = minOf(other.width() * other.height(), box.width() * box.height())
                if (minArea > 0 && area.toFloat() / minArea > 0.6f) {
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