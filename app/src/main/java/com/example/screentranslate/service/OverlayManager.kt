package com.example.screentranslate.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.example.screentranslate.R
import com.example.screentranslate.ocr.TextBlock

class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var controlView: View? = null
    private var controlParams: WindowManager.LayoutParams? = null

    private val textOverlays = mutableListOf<View>()

    private var btnTranslate: TextView? = null
    private var btnClear: TextView? = null

    var onTranslateClick: (() -> Unit)? = null
    var onClearClick: (() -> Unit)? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (controlView != null) return

        val inflater = LayoutInflater.from(context)
        controlView = inflater.inflate(R.layout.overlay_translation, null)

        btnTranslate = controlView!!.findViewById(R.id.btnTranslate)
        btnClear = controlView!!.findViewById(R.id.btnClear)

        btnTranslate?.setOnClickListener { onTranslateClick?.invoke() }
        btnClear?.setOnClickListener { onClearClick?.invoke() }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        controlParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 300
        }

        // 整个按钮区域可拖动
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        controlView!!.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = controlParams!!.x
                    initialY = controlParams!!.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && (Math.abs(dx) > 12 || Math.abs(dy) > 12)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        controlParams!!.x = initialX - dx.toInt()
                        controlParams!!.y = initialY + dy.toInt()
                        windowManager.updateViewLayout(controlView, controlParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDragging
                }
                else -> false
            }
        }

        windowManager.addView(controlView, controlParams)
    }

    fun updateText(text: String) {
        // 不再显示长译文
    }

    fun setAutoMode(enabled: Boolean) {
        // 已移除自动按钮
    }

    fun showTextOverlays(blocks: List<Pair<TextBlock, String>>) {
        clearTextOverlays()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        for ((block, translated) in blocks) {
            if (translated.isBlank()) continue

            // 跳过靠近右侧控制按钮的区域，防止盖住按钮
            val screenWidth = context.resources.displayMetrics.widthPixels
            if (block.boundingBox.right > screenWidth - 180) {
                continue
            }

            val tv = TextView(context).apply {
                text = translated
                setTextColor(Color.WHITE)
                setBackgroundColor(0xCC000000.toInt())
                textSize = 13f
                setPadding(8, 4, 8, 4)
                maxLines = 6
            }

            val box: Rect = block.boundingBox
            val params = WindowManager.LayoutParams(
                box.width().coerceAtLeast(100),
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = box.left
                y = box.top
            }

            try {
                windowManager.addView(tv, params)
                textOverlays.add(tv)
            } catch (_: Exception) {
            }
        }
    }

    fun clearTextOverlays() {
        for (v in textOverlays) {
            try {
                windowManager.removeView(v)
            } catch (_: Exception) {
            }
        }
        textOverlays.clear()
    }

    fun hide() {
        clearTextOverlays()
        controlView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        controlView = null
        btnTranslate = null
        btnClear = null
    }

    fun isShowing(): Boolean = controlView != null
}
