package com.openjarvis.mobile

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Movie chooser shown after an explicit voice search.
 * It only reports installed apps and launches the user's selected app;
 * it never claims that a title exists in a catalogue until that is verified.
 */
class MovieChoiceActivity : Activity() {
    companion object {
        const val EXTRA_MOVIE_TITLE = "com.openjarvis.mobile.extra.MOVIE_TITLE"
        const val EXTRA_PREFERRED_APP = "com.openjarvis.mobile.extra.PREFERRED_APP"
    }

    private data class InstalledMovieApp(val app: MovieApp, val packageName: String, val activityName: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_MOVIE_TITLE).orEmpty().trim()
        if (title.isBlank()) {
            finish()
            return
        }
        val preferred = intent.getStringExtra(EXTRA_PREFERRED_APP)
        val installed = findInstalledApps()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = rounded(Color.rgb(12, 22, 36), dp(22))
        }
        root.addView(text("JARVIS  •  ПОИСК ФИЛЬМА", 13f, Color.rgb(90, 205, 255), true))
        root.addView(text(title, 25f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(8))
        })
        root.addView(text("Выбери приложение для продолжения", 14f, Color.LTGRAY, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        })

        MovieApp.values().forEach { app ->
            val match = installed.firstOrNull { it.app == app }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(Color.rgb(24, 42, 62), dp(14))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(text(app.displayName, 19f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
            header.addView(text(if (match != null) "УСТАНОВЛЕНО" else "НЕ НАЙДЕНО", 11f,
                if (match != null) Color.rgb(105, 220, 155) else Color.LTGRAY, true))
            card.addView(header)
            card.addView(text(
                if (match != null) "Приложение найдено на устройстве" else "Установи приложение, чтобы открыть фильм",
                12f, Color.LTGRAY, false
            ).apply { setPadding(0, dp(5), 0, dp(8)) })
            val button = Button(this).apply {
                text = if (match != null) "ПЕРЕЙТИ В ${app.displayName}" else "${app.displayName} НЕ УСТАНОВЛЕНО"
                isEnabled = match != null
                alpha = if (match != null) 1f else 0.5f
                setOnClickListener { match?.let { launchMovieApp(it) } }
            }
            card.addView(button)
            root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }

        val close = Button(this).apply {
            text = "ЗАКРЫТЬ"
            setOnClickListener { finish() }
        }
        root.addView(close, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        window?.let {
            it.setBackgroundDrawableResource(android.R.color.transparent)
            it.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
            it.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            it.attributes = it.attributes.apply { dimAmount = 0.55f; gravity = Gravity.CENTER }
        }
        if (preferred != null && installed.none { it.app.name == preferred }) {
            Toast.makeText(this, "Выбранное приложение не найдено. Показываю оба варианта.", Toast.LENGTH_LONG).show()
        }
    }

    private fun findInstalledApps(): List<InstalledMovieApp> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcher, 0).mapNotNull { info ->
            val label = packageManager.getApplicationLabel(info.activityInfo.applicationInfo).toString()
                .lowercase(java.util.Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}]"), "")
            val app = MovieApp.values().firstOrNull {
                label == it.label.lowercase(java.util.Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]"), "")
            } ?: return@mapNotNull null
            InstalledMovieApp(app, info.activityInfo.packageName, info.activityInfo.name)
        }.distinctBy { it.app }
    }

    private fun launchMovieApp(app: InstalledMovieApp) {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.packageName, app.activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(launch); finish() }
            .onFailure { Toast.makeText(this, "Не удалось открыть ${app.app.displayName}", Toast.LENGTH_LONG).show() }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.rgb(58, 84, 108))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
