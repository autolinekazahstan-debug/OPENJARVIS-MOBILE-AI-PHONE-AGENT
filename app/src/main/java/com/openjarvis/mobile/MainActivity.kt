package com.openjarvis.mobile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var heardText by mutableStateOf("Нажми кнопку и произнеси команду.")
    private var typedCommand by mutableStateOf("")
    private var statusText by mutableStateOf("Готов к работе")
    private var ttsReady = false

    private val speechLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    heardText = spoken
                    handleCommand(spoken)
                } else {
                    statusText = "Не удалось распознать команду"
                }
            } else {
                statusText = "Голосовой ввод отменён"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF58C7FA),
                secondary = Color(0xFF8BE9FD),
                background = Color(0xFF07111F),
                surface = Color(0xFF102238)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07111F)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("OPENJARVIS", color = Color(0xFF75D7FF), fontSize = 14.sp)
                        Text("МОБИЛЬНЫЙ АССИСТЕНТ", color = Color.White, fontSize = 25.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Голосовое управление смартфоном", color = Color(0xFF9DB5CC))
                        Spacer(Modifier.height(26.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF102238))
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                Text("СОСТОЯНИЕ", color = Color(0xFF75D7FF), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(statusText, color = Color.White, fontSize = 18.sp)
                                Spacer(Modifier.height(18.dp))
                                Text("ПОСЛЕДНЯЯ КОМАНДА", color = Color(0xFF75D7FF), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(heardText, color = Color.White, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        OutlinedTextField(
                            value = typedCommand,
                            onValueChange = { typedCommand = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Напиши команду") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val command = typedCommand.trim()
                                if (command.isNotEmpty()) {
                                    heardText = command
                                    typedCommand = ""
                                    handleCommand(command)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ВЫПОЛНИТЬ КОМАНДУ") }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { startVoiceInput() }, modifier = Modifier.fillMaxWidth()) {
                            Text("🎙  ГОВОРИТЬ С JARVIS")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                statusText = "Открой специальный доступ Jarvis и включи службу вручную"
                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ВКЛЮЧИТЬ УПРАВЛЕНИЕ ТЕЛЕФОНОМ")
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Пока доступны базовые команды. Для кнопок «Назад» и «Домой» включи службу специальных возможностей.",
                            color = Color(0xFF7892AA),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val result = tts?.setLanguage(Locale("ru", "RU"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                statusText = "Русский голос TTS не установлен на устройстве"
            }
        }
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите команду для Jarvis")
        }
        try {
            statusText = "Слушаю..."
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            statusText = "Не найден сервис распознавания речи"
            speak("Не найден сервис распознавания речи")
        }
    }

    private fun handleCommand(command: String) {
        val text = command.lowercase(Locale("ru", "RU"))
        when {
            "настройк" in text -> openSystemSettings()
            "браузер" in text || "интернет" in text || "открой сайт" in text -> openBrowser()
            "назад" in text -> performNavigation(GLOBAL_BACK)
            "домой" in text || "главный экран" in text -> performNavigation(GLOBAL_HOME)
            "уведомлен" in text -> performNavigation(GLOBAL_NOTIFICATIONS)
            "быстрые настройки" in text || "шторку" in text -> performNavigation(GLOBAL_QUICK_SETTINGS)
            text.startsWith("запомни ") -> saveMemory(command.removePrefix("запомни ").trim())
            "что ты помнишь" in text || "покажи память" in text -> readMemory()
            "wi-fi" in text || "вай фай" in text || "вайфай" in text || "блютуз" in text || "bluetooth" in text ->
                openConnectivityPanel()
            else -> {
                val app = findApp(text)
                if (app != null) launchApp(app.first, app.second)
                else {
                    statusText = "Команда распознана, но действие пока не подключено"
                    speak("Я услышал команду. Это действие пока не поддерживается.")
                }
            }
        }
    }

    private fun openSystemSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            .onSuccess { respond("Открываю настройки") }
            .onFailure { respond("Не удалось открыть настройки") }
    }

    private fun openBrowser() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        runCatching { startActivity(intent) }
            .onSuccess { respond("Открываю браузер") }
            .onFailure { respond("Не найден браузер") }
    }

    private fun openConnectivityPanel() {
        val panelIntent = if (android.os.Build.VERSION.SDK_INT >= 29) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        runCatching { startActivity(panelIntent) }
            .onSuccess { respond("Открываю панель подключения. Изменение параметров подтверди на экране.") }
            .onFailure { respond("Не удалось открыть панель подключения") }
    }

    private fun findApp(text: String): Pair<String, String>? {
        val apps = listOf(
            Triple("youtube", "com.google.android.youtube", "YouTube"),
            Triple("ютуб", "com.google.android.youtube", "YouTube"),
            Triple("телеграм", "org.telegram.messenger", "Telegram"),
            Triple("telegram", "org.telegram.messenger", "Telegram"),
            Triple("ватсап", "com.whatsapp", "WhatsApp"),
            Triple("whatsapp", "com.whatsapp", "WhatsApp"),
            Triple("карты", "com.google.android.apps.maps", "Карты"),
            Triple("google maps", "com.google.android.apps.maps", "Карты"),
            Triple("фотографии", "com.google.android.apps.photos", "Google Фото"),
            Triple("галере", "com.google.android.apps.photos", "Галерея"),
            Triple("spotify", "com.spotify.music", "Spotify")
        )
        val match = apps.firstOrNull { text.contains(it.first) } ?: return null
        return match.second to match.third
    }

    private fun launchApp(packageName: String, label: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            respond("$label не найдено на телефоне")
            return
        }
        runCatching { startActivity(launchIntent) }
            .onSuccess { respond("Открываю $label") }
            .onFailure { respond("Не удалось открыть $label") }
    }

    private fun performNavigation(action: Int) {
        val success = JarvisAccessibilityService.performGlobalAction(action)
        if (success) {
            statusText = "Системная команда выполнена"
            speak("Готово")
        } else {
            statusText = "Сначала включи службу специальных возможностей Jarvis"
            speak("Для этой команды нужно включить специальный доступ Jarvis в настройках Android")
        }
    }

    private fun saveMemory(note: String) {
        if (note.isBlank()) {
            respond("Скажи, что именно нужно запомнить")
            return
        }
        val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
        val notes = prefs.getStringSet("notes", emptySet())?.toMutableSet() ?: mutableSetOf()
        notes.add(note)
        prefs.edit().putStringSet("notes", notes).apply()
        respond("Запомнил. Запись сохранена на этом телефоне.")
    }

    private fun readMemory() {
        val notes = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
            .getStringSet("notes", emptySet()).orEmpty().toList()
        respond(if (notes.isEmpty()) "Пока память пуста." else "Я помню: " + notes.joinToString(". "))
    }

    private fun respond(message: String) {
        statusText = message
        speak(message)
    }

    private fun speak(message: String) {
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val GLOBAL_BACK = 1
        private const val GLOBAL_HOME = 2
        private const val GLOBAL_NOTIFICATIONS = 4
        private const val GLOBAL_QUICK_SETTINGS = 5
    }
}
