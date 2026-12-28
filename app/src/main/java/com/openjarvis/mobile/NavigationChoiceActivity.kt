package com.openjarvis.mobile

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Driver-facing chooser for installed 2GIS and Yandex navigation apps. */
class NavigationChoiceActivity : Activity() {
    private data class Target(val title: String, val packageName: String, val activityName: String)
    private val packageCandidates = listOf(
        "2ГИС" to listOf("ru.dublgis.dgismobile"),
        "Яндекс Навигатор" to listOf("ru.yandex.yandexnavi", "ru.yandex.yandexmaps")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val targets = findTargets()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = rounded(Color.rgb(12, 22, 36), dp(22))
        }
        root.addView(text("JARVIS  •  НАВИГАЦИЯ", 13f, Color.rgb(90, 205, 255), true))
        root.addView(text("Какую навигацию открыть?", 23f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(8))
        })
        root.addView(text("Выбери установленное приложение", 14f, Color.LTGRAY, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        })
        packageCandidates.forEach { (title, _) ->
            val target = targets.firstOrNull { it.title == title }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(Color.rgb(24, 42, 62), dp(14))
            }
            card.addView(text(title, 19f, Color.WHITE, true))
            card.addView(text(if (target != null) "Приложение установлено" else "Приложение не найдено",
                12f, if (target != null) Color.rgb(105, 220, 155) else Color.LTGRAY, false)
                .apply { setPadding(0, dp(5), 0, dp(8)) })
            card.addView(Button(this).apply {
                text = if (target != null) "ОТКРЫТЬ ${title.uppercase(Locale.ROOT)}" else "${title.uppercase(Locale.ROOT)} НЕ УСТАНОВЛЕНО"
                isEnabled = target != null
                setOnClickListener { target?.let { launch(it) } }
            })
            root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
        root.addView(Button(this).apply { text = "ЗАКРЫТЬ"; setOnClickListener { finish() } })
        setContentView(root)
        window?.let {
            it.setBackgroundDrawableResource(android.R.color.transparent)
            it.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
            it.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            it.attributes = it.attributes.apply { dimAmount = 0.55f; gravity = Gravity.CENTER }
        }
        if (targets.isEmpty()) Toast.makeText(this, "Установи 2ГИС или Яндекс Навигатор", Toast.LENGTH_LONG).show()
    }

    private fun findTargets(): List<Target> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcher, 0).mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            val title = packageCandidates.firstOrNull { (_, candidates) -> pkg in candidates }?.first
                ?: return@mapNotNull null
            Target(title, pkg, info.activityInfo.name)
        }.distinctBy { it.title }
    }

    private fun launch(target: Target) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(target.packageName, target.activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent); finish() }
            .onFailure { Toast.makeText(this, "Не удалось открыть ${target.title}", Toast.LENGTH_LONG).show() }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat(); setStroke(dp(1), Color.rgb(58, 84, 108))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
