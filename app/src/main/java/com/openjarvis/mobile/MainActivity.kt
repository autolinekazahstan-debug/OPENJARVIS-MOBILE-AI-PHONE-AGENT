package com.openjarvis.mobile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
                    handleBasicCommand(spoken)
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
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF07111F)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("OPENJARVIS", color = Color(0xFF75D7FF), fontSize = 14.sp)
                        Text("МОБИЛЬНЫЙ АССИСТЕНТ", color = Color.White, fontSize = 25.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Голосовое управление смартфоном", color = Color(0xFF9DB5CC))
                        Spacer(Modifier.height(30.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF102238))
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                Text("СОСТОЯНИЕ", color = Color(0xFF75D7FF), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(statusText, color = Color.White, fontSize = 18.sp)
                                Spacer(Modifier.height(20.dp))
                                Text("ПОСЛЕДНЯЯ КОМАНДА", color = Color(0xFF75D7FF), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(heardText, color = Color.White, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                        Button(
                            onClick = { startVoiceInput() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🎙  ГОВОРИТЬ С JARVIS")
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Это ранняя версия. Доступные действия пока ограничены базовыми командами.",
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
        tts?.language = Locale("ru", "RU")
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
            statusText = "На устройстве нет доступного сервиса распознавания речи"
            speak("Не найден сервис распознавания речи")
        }
    }

    private fun handleBasicCommand(command: String) {
        val normalized = command.lowercase(Locale("ru", "RU"))
        when {
            "настройк" in normalized -> {
                statusText = "Открываю настройки Android"
                speak("Открываю настройки")
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            }
            "браузер" in normalized || "интернет" in normalized -> {
                statusText = "Открываю браузер"
                speak("Открываю браузер")
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")))
            }
            "назад" in normalized -> {
                statusText = "Команда принята"
                speak("Для системного действия назад используйте кнопку навигации Android")
            }
            else -> {
                statusText = "Команда распознана, но пока не подключён ИИ-агент"
                speak("Я услышал команду. Модуль искусственного интеллекта ещё разрабатывается.")
            }
        }
    }

    private fun speak(message: String) {
        if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
