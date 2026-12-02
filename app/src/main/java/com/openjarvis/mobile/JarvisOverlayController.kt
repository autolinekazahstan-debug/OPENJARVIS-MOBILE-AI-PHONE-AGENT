package com.openjarvis.mobile

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Small non-focusable floating status pill. Closing it hides only the overlay;
 * it never stops the microphone foreground service.
 */
class JarvisOverlayController(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    @Volatile private var root: LinearLayout? = null
    @Volatile private var status: TextView? = null

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    fun show(message: String) {
        main.post {
            if (!hasPermission()) return@post
            val existing = root
            if (existing != null) {
                status?.text = message
                return@post
            }
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(8), dp(8), dp(8))
                setBackgroundColor(Color.rgb(18, 27, 39))
            }
            val label = TextView(context).apply {
                text = message
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
            }
            val close = Button(context).apply {
                text = "×"
                textSize = 18f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { hide() }
                contentDescription = "Скрыть окно Jarvis"
            }
            container.addView(label, LinearLayout.LayoutParams(0, dp(44), 1f))
            container.addView(close, LinearLayout.LayoutParams(dp(44), dp(44)))
            val type = if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(72)
            }
            runCatching { windowManager.addView(container, params) }
                .onSuccess {
                    root = container
                    status = label
                }
        }
    }

    fun update(message: String) {
        main.post { status?.text = message }
    }

    fun hide() {
        main.post {
            val view = root ?: return@post
            runCatching { windowManager.removeView(view) }
            root = null
            status = null
        }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
