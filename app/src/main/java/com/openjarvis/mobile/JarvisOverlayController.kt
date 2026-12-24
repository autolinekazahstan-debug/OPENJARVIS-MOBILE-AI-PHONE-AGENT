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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Compact draggable JARVIS bubble. Tap expands the in-place overlay; it never
 * launches the full activity. Position is retained across service restarts.
 */
class JarvisOverlayController(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val preferences = context.getSharedPreferences("jarvis_overlay", Context.MODE_PRIVATE)

    @Volatile private var root: FrameLayout? = null
    @Volatile private var status: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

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

            val bubble = FrameLayout(context)
            root = bubble
            status = null
            expanded = false
            renderBubble(bubble)

            val type = if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val screen = context.resources.displayMetrics
            val defaultX = (screen.widthPixels - dp(56)).coerceAtLeast(dp(8))
            val savedX = preferences.getInt(KEY_X, defaultX)
            val savedY = preferences.getInt(KEY_Y, dp(96))
            val window = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = savedX.coerceIn(0, (screen.widthPixels - dp(48)).coerceAtLeast(0))
                y = savedY.coerceIn(0, (screen.heightPixels - dp(48)).coerceAtLeast(0))
            }
            params = window
            installDragAndTap(bubble)
            runCatching { windowManager.addView(bubble, window) }
                .onFailure {
                    root = null
                    status = null
                    params = null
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
            params = null
            expanded = false
        }
    }

    private fun renderBubble(container: FrameLayout) {
        container.removeAllViews()
        if (!expanded) {
            val avatar = TextView(context).apply {
                text = "J"
                textSize = 22f
                gravity = Gravity.CENTER
                alpha = 0.92f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(255, 76, 65), Color.rgb(125, 12, 25))
                ).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(1), Color.argb(190, 255, 150, 130))
                }
                contentDescription = "JARVIS. Нажми, чтобы открыть окно"
            }
            container.addView(avatar, FrameLayout.LayoutParams(dp(48), dp(48)))
            return
        }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = 0.94f
            setPadding(dp(9), dp(8), dp(8), dp(8))
            background = rounded(Color.rgb(15, 20, 29), dp(22))
            elevation = dp(8).toFloat()
        }
        val avatar = TextView(context).apply {
            text = "J"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 76, 65), Color.rgb(145, 15, 25))
            ).apply { shape = GradientDrawable.OVAL }
        }
        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(7), 0)
        }
        val name = TextView(context).apply {
            text = "JARVIS"
            textSize = 11f
            letterSpacing = 0.14f
            setTextColor(Color.rgb(255, 105, 90))
            typeface = Typeface.DEFAULT_BOLD
        }
        val statusLine = TextView(context).apply {
            text = status?.text ?: ""
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
        }
        status = statusLine
        textColumn.addView(name)
        textColumn.addView(statusLine)
        val close = TextView(context).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(185, 192, 204))
            setPadding(dp(8), 0, dp(2), 0)
            contentDescription = "Временно скрыть кнопку JARVIS"
            setOnClickListener { hide() }
        }
        panel.addView(avatar, LinearLayout.LayoutParams(dp(40), dp(40)))
        panel.addView(textColumn, LinearLayout.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, dp(42), 1f
        ))
        panel.addView(close, LinearLayout.LayoutParams(dp(28), dp(42)))
        container.addView(panel, FrameLayout.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun installDragAndTap(view: View) {
        view.setOnTouchListener { _, event ->
            val window = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = window.x
                    startY = window.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) dragged = true
                    if (dragged) {
                        val screen = context.resources.displayMetrics
                        val width = if (expanded) view.width else dp(48)
                        val height = if (expanded) view.height else dp(48)
                        window.x = (startX + dx).coerceIn(0, (screen.widthPixels - width).coerceAtLeast(0))
                        window.y = (startY + dy).coerceIn(0, (screen.heightPixels - height).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(view, window) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        preferences.edit().putInt(KEY_X, window.x).putInt(KEY_Y, window.y).apply()
                    } else {
                        expanded = !expanded
                        val previousStatus = status?.text?.toString().orEmpty()
                        renderBubble(view as FrameLayout)
                        status?.text = previousStatus
                        view.post {
                            runCatching { windowManager.updateViewLayout(view, window) }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.rgb(65, 76, 91))
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val KEY_X = "position_x"
        private const val KEY_Y = "position_y"
    }
}
