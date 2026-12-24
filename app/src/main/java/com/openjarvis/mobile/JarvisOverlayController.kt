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
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Small draggable Jarvis badge shown above other apps while the voice service is active.
 * Its last screen position is persisted independently from the listening session.
 */
class JarvisOverlayController(private val context: Context) {
    companion object {
        private const val PREFS = "jarvis_overlay"
        private const val KEY_X = "x"
        private const val KEY_Y = "y"
        private const val DEFAULT_MARGIN_DP = 18
    }

    private val main = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Volatile private var root: LinearLayout? = null
    @Volatile private var status: TextView? = null
    @Volatile private var params: WindowManager.LayoutParams? = null
    @Volatile private var expanded = false
    @Volatile private var latestMessage = "Ожидаю обращение «Джарвис»"

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    /** Creates the compact floating button, or updates the existing button's status. */
    fun show(message: String) {
        latestMessage = message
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
                setPadding(dp(5), dp(5), dp(8), dp(5))
                background = rounded(Color.argb(224, 12, 20, 29), dp(30))
                elevation = dp(8).toFloat()
            }

            val avatar = TextView(context).apply {
                text = "J"
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(255, 76, 65), Color.rgb(145, 15, 25))
                ).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(1), Color.rgb(255, 150, 130))
                }
                contentDescription = "Открыть окно Jarvis"
            }

            val statusLine = TextView(context).apply {
                text = message
                textSize = 12f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 2
                setPadding(dp(9), 0, dp(3), 0)
                visibility = View.GONE
            }
            status = statusLine
            val hideButton = TextView(context).apply {
                text = "×"
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(185, 192, 204))
                contentDescription = "Временно скрыть кнопку Jarvis"
                visibility = View.GONE
                setOnClickListener { hide() }
            }
            container.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))
            container.addView(statusLine, LinearLayout.LayoutParams(dp(174), dp(42)))
            container.addView(hideButton, LinearLayout.LayoutParams(dp(28), dp(42)))
            container.setOnClickListener {
                expanded = !expanded
                statusLine.text = latestMessage
                statusLine.visibility = if (expanded) View.VISIBLE else View.GONE
                hideButton.visibility = if (expanded) View.VISIBLE else View.GONE
                container.setPadding(dp(5), dp(5), if (expanded) dp(9) else dp(5), dp(5))
                updateWindowSize(container)
            }
            attachDrag(container)

            val type = if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val windowParams = WindowManager.LayoutParams(
                if (expanded) dp(258) else dp(52),
                dp(52),
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = prefs.getInt(KEY_X, dp(DEFAULT_MARGIN_DP)).coerceAtLeast(0)
                y = prefs.getInt(KEY_Y, dp(120)).coerceAtLeast(0)
            }
            runCatching { windowManager.addView(container, windowParams) }
                .onSuccess {
                    root = container
                    params = windowParams
                }
        }
    }

    fun update(message: String) {
        latestMessage = message
        main.post {
            status?.text = message
            if (root == null) show(message)
        }
    }

    /** Hides the overlay without stopping microphone listening. */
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

    private fun attachDrag(view: View) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        view.setOnTouchListener { _, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                    if (moved) {
                        val metrics = context.resources.displayMetrics
                        lp.x = (startX + dx).coerceIn(0, (metrics.widthPixels - view.width).coerceAtLeast(0))
                        lp.y = (startY + dy).coerceIn(0, (metrics.heightPixels - view.height).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(view, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        prefs.edit().putInt(KEY_X, lp.x).putInt(KEY_Y, lp.y).apply()
                    } else {
                        view.performClick()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun updateWindowSize(view: View) {
        val lp = params ?: return
        lp.width = if (expanded) dp(258) else dp(52)
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.rgb(65, 76, 91))
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
