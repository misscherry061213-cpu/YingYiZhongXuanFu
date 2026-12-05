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

    private var tvTranslation: TextView? = null
    private var btnAuto: TextView? = null
    private var btnTranslate: TextView? = null
    private var btnClose: TextView? = null

    var onTranslateClick: (() -> Unit)? = null
    var onAutoToggle: (() -> Unit)? = null
    var onCloseClick: (() -> Unit)? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (controlView != null) return

        val inflater = LayoutInflater.from(context)
        controlView = inflater.inflate(R.layout.overlay_translation, null)

        tvTranslation = controlView!!.findViewById(R.id.tvTranslation)
        btnAuto = controlView!!.findViewById(R.id.btnAuto)
        btnTranslate = controlView!!.findViewById(R.id.btnTranslate)
        btnClose = controlView!!.findViewById(R.id.btnClose)

        btnTranslate?.setOnClickListener { onTranslateClick?.invoke() }
        btnAuto?.setOnClickListener { onAutoToggle?.invoke() }
        btnClose?.setOnClickListener { onCloseClick?.invoke() }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        controlParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            x = 0
            y = 80
        }

        var initialY = 0
        var initialTouchY = 0f
        controlView!!.findViewById<View>(R.id.titleBar).setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = controlParams!!.y
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    controlParams!!.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(controlView, controlParams)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(controlView, controlParams)
    }

    fun updateText(text: String) {
        tvTranslation?.text = text
    }

    fun setAutoMode(enabled: Boolean) {
        btnAuto?.text = if (enabled) "自动:开" else "自动:关"
    }

    /**
     * 在原文位置显示译文覆盖
     */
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

            val tv = TextView(context).apply {
                text = translated
                setTextColor(Color.WHITE)
                setBackgroundColor(0xCC000000.toInt())
                textSize = 13f
                setPadding(8, 4, 8, 4)
                maxLines = 4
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
        tvTranslation = null
        btnAuto = null
        btnTranslate = null
        btnClose = null
    }

    fun isShowing(): Boolean = controlView != null
}