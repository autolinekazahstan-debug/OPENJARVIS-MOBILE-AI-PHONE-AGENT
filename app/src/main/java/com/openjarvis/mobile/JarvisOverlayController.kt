package com.openjarvis.mobile

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Compact Jarvis floating assistant badge: circular red identity mark,
 * JARVIS title and a live status line. Closing the badge never stops listening.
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
            if (root != null) {
                status?.text = message
                return@post
            }

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(9), dp(12), dp(9))
                background = rounded(Color.rgb(15, 20, 29), dp(28))
                elevation = dp(10).toFloat()
            }

            val avatar = TextView(context).apply {
                text = "J"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(255, 76, 65), Color.rgb(145, 15, 25))
                ).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2), Color.rgb(255, 150, 130))
                }
                contentDescription = "Jarvis"
            }

            val textColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(11), 0, dp(8), 0)
            }
            val name = TextView(context).apply {
                text = "JARVIS"
                textSize = 12f
                letterSpacing = 0.16f
                setTextColor(Color.rgb(255, 105, 90))
                typeface = Typeface.DEFAULT_BOLD
            }
            val statusLine = TextView(context).apply {
                text = message
                textSize = 14f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
            }
            textColumn.addView(name)
            textColumn.addView(statusLine)
            status = statusLine

            val close = TextView(context).apply {
                text = "×"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(185, 192, 204))
                setPadding(dp(8), 0, dp(2), 0)
                setOnClickListener { hide() }
                contentDescription = "Скрыть окно Jarvis"
            }

            container.addView(avatar, LinearLayout.LayoutParams(dp(46), dp(46)))
            container.addView(textColumn, LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, dp(46), 1f
            ))
            container.addView(close, LinearLayout.LayoutParams(dp(30), dp(46)))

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
                .onSuccess { root = container }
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

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.rgb(65, 76, 91))
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
