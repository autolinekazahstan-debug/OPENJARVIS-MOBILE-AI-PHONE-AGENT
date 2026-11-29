package com.openjarvis.mobile

import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var heardText by mutableStateOf("Нажми кнопку и произнеси команду.")
    private var typedCommand by mutableStateOf("")
    private var statusText by mutableStateOf("Готов к работе")
    private var apiEndpoint by mutableStateOf("https://api.openai.com/v1/chat/completions")
    private var apiModel by mutableStateOf("gpt-4o-mini")
    private var apiKeyInput by mutableStateOf("")
    private var agentBusy by mutableStateOf(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var ttsReady = false

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchSpeechRecognizer()
            else respond("Для голосовых команд нужно разрешить доступ к микрофону.")
        }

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
        val config = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        apiEndpoint = config.getString("endpoint", apiEndpoint) ?: apiEndpoint
        apiModel = config.getString("model", apiModel) ?: apiModel

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF58C7FA),
                secondary = Color(0xFF8BE9FD),
                background = Color(0xFF07111F),
                surface = Color(0xFF102238)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07111F)) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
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
                        Text("ПОДКЛЮЧЕНИЕ ИИ", color = Color(0xFF75D7FF), fontSize = 12.sp)
                        OutlinedTextField(
                            value = apiEndpoint,
                            onValueChange = { apiEndpoint = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Адрес API (только HTTPS)") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = apiModel,
                            onValueChange = { apiModel = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Название модели") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Ключ API (вводится на устройстве)") },
                            placeholder = { Text("Оставь пустым, чтобы сохранить прежний ключ") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { saveAgentSettings() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("СОХРАНИТЬ НАСТРОЙКИ ИИ") }
                        OutlinedButton(
                            onClick = { clearAgentHistory() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ОЧИСТИТЬ ИСТОРИЮ ДИАЛОГА") }
                        Spacer(Modifier.height(14.dp))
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
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            return
        }
        launchSpeechRecognizer()
    }

    private fun launchSpeechRecognizer() {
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
            "сбрось диалог" in text || "очисти историю диалога" in text -> clearAgentHistory()
            "wi-fi" in text || "вай фай" in text || "вайфай" in text || "блютуз" in text || "bluetooth" in text ->
                openConnectivityPanel()
            else -> {
                val app = findApp(text)
                if (app != null) launchApp(app.first, app.second)
                else askAgent(command)
            }
        }
    }


    private fun saveAgentSettings() {
        val endpoint = apiEndpoint.trim()
        val model = apiModel.trim()
        if (!endpoint.startsWith("https://") || model.isBlank()) {
            respond("Укажи HTTPS адрес API и название модели")
            return
        }
        val prefs = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        val editor = prefs.edit().putString("endpoint", endpoint).putString("model", model)
        if (apiKeyInput.isNotBlank()) {
            runCatching { ApiKeyVault.encrypt(apiKeyInput.trim()) }
                .onSuccess { editor.putString("api_key_encrypted", it) }
                .onFailure {
                    respond("Не удалось защитить ключ API на этом устройстве")
                    return
                }
        }
        editor.apply()
        apiKeyInput = ""
        respond("Настройки ИИ сохранены. Ключ хранится в зашифрованном виде Android Keystore.")
    }

    private fun askAgent(userCommand: String) {
        val prefs = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        val endpoint = prefs.getString("endpoint", "") ?: ""
        val model = prefs.getString("model", "") ?: ""
        val encryptedKey = prefs.getString("api_key_encrypted", "") ?: ""
        val apiKey = ApiKeyVault.decrypt(encryptedKey)
        if (!endpoint.startsWith("https://") || model.isBlank() || apiKey.isBlank()) {
            respond("Эта команда требует подключения ИИ. Заполни адрес API, модель и ключ, затем сохрани настройки.")
            return
        }
        if (agentBusy) {
            respond("Я ещё выполняю предыдущую задачу")
            return
        }
        agentBusy = true
        statusText = "Jarvis анализирует команду..."
        Thread {
            val result = runCatching {
                val memory = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
                    .getStringSet("notes", emptySet()).orEmpty().take(12).joinToString("; ")
                val systemPrompt = """
                    Ты — Jarvis, русскоязычный Android-агент. Составь короткий план максимум из 3 последовательных действий.
                    Верни только JSON: {"reply":"краткое пояснение","steps":[{"action":"open_app","argument":"youtube"}]}.
                    Допустимые action: none, open_app, open_settings, open_browser, go_back, go_home,
                    show_notifications, quick_settings, remember, recall_memory.
                    Для open_app разрешены только: youtube, telegram, whatsapp, maps, photos, spotify.
                    Для remember в argument укажи короткую заметку. Каждый шаг должен быть необходим для задачи.
                    Не включай неизвестные инструменты. Не выдумывай, что действие уже выполнено.
                    Запрещены платежи, отправка сообщений, удаление файлов, изменение безопасности и любые опасные действия.
                    Если задача не решается разрешёнными действиями, верни пустой steps и объясни ограничение в reply.
                    Память пользователя (локальные заметки): $memory
                """.trimIndent()
                val configPrefs = getSharedPreferences("jarvis_config", MODE_PRIVATE)
                val savedHistory = runCatching {
                    JSONArray(configPrefs.getString("dialog_history", "[]") ?: "[]")
                }.getOrDefault(JSONArray())
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                for (index in 0 until savedHistory.length()) {
                    messages.put(savedHistory.getJSONObject(index))
                }
                messages.put(JSONObject().put("role", "user").put("content", userCommand))
                val body = JSONObject()
                    .put("model", model)
                    .put("messages", messages)
                    .put("temperature", 0.2)
                    .put("response_format", JSONObject().put("type", "json_object"))
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                try {
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val response = stream.bufferedReader().use { it.readText() }
                    if (code !in 200..299) throw IllegalStateException("Ошибка API $code")
                    val content = JSONObject(response)
                        .getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").getString("content")
                    JSONObject(content)
                } finally {
                    connection.disconnect()
                }
            }
            mainHandler.post {
                agentBusy = false
                result.onSuccess { answer ->
                    val history = runCatching {
                        JSONArray(getSharedPreferences("jarvis_config", MODE_PRIVATE)
                            .getString("dialog_history", "[]") ?: "[]")
                    }.getOrDefault(JSONArray())
                    history.put(JSONObject().put("role", "user").put("content", userCommand))
                    history.put(JSONObject().put("role", "assistant").put("content", answer.toString()))
                    val trimmedHistory = JSONArray()
                    for (index in (history.length() - 12).coerceAtLeast(0) until history.length()) {
                        trimmedHistory.put(history.getJSONObject(index))
                    }
                    getSharedPreferences("jarvis_config", MODE_PRIVATE).edit()
                        .putString("dialog_history", trimmedHistory.toString()).apply()
                    val reply = answer.optString("reply", "Выполняю задачу.")
                    val steps = answer.optJSONArray("steps")
                    if (steps != null) {
                        executeAgentPlan(steps, reply)
                    } else {
                        // Backward compatibility with an older model response format.
                        executeAgentAction(
                            answer.optString("action", "none"),
                            answer.optString("argument", ""),
                            reply
                        )
                    }
                }.onFailure {
                    respond("Не удалось связаться с ИИ. Проверь адрес, ключ, модель и интернет.")
                }
            }
        }.start()
    }

    private fun clearAgentHistory() {
        getSharedPreferences("jarvis_config", MODE_PRIVATE).edit().remove("dialog_history").apply()
        respond("История диалога с ИИ очищена.")
    }

    private fun executeAgentPlan(steps: JSONArray, reply: String) {
        val allowed = setOf(
            "none", "open_app", "open_settings", "open_browser", "go_back",
            "go_home", "show_notifications", "quick_settings", "remember", "recall_memory"
        )
        if (steps.length() == 0) {
            respond(reply)
            return
        }
        if (steps.length() > 3) {
            respond("План слишком длинный. Я ограничиваю одну задачу тремя действиями.")
            return
        }
        val validated = ArrayList<Pair<String, String>>()
        for (index in 0 until steps.length()) {
            val step = steps.optJSONObject(index) ?: run {
                respond("План содержит некорректный шаг. Ничего не выполнено.")
                return
            }
            val action = step.optString("action", "none")
            val argument = step.optString("argument", "")
            if (action !in allowed) {
                respond("План содержит запрещённое действие. Ничего не выполнено.")
                return
            }
            if (action == "open_app" && findApp(argument.lowercase(Locale.ROOT)) == null) {
                respond("План содержит приложение вне разрешённого списка. Ничего не выполнено.")
                return
            }
            validated.add(action to argument)
        }
        statusText = "Jarvis выполняет ${validated.size} шага..."
        validated.forEachIndexed { index, step ->
            if (index == validated.lastIndex && step.first == "none") {
                respond(reply)
            } else {
                executeAgentAction(step.first, step.second, "")
            }
        }
        if (reply.isNotBlank() && validated.none { it.first == "none" }) {
            respond(reply)
        }
    }

    private fun executeAgentAction(action: String, argument: String, reply: String) {
        when (action) {
            "none" -> respond(reply)
            "open_app" -> {
                val app = findApp(argument.lowercase(Locale.ROOT))
                if (app == null) respond("Это приложение не входит в разрешённый список.")
                else launchApp(app.first, app.second)
            }
            "open_settings" -> openSystemSettings()
            "open_browser" -> openBrowser()
            "go_back" -> performNavigation(GLOBAL_BACK)
            "go_home" -> performNavigation(GLOBAL_HOME)
            "show_notifications" -> performNavigation(GLOBAL_NOTIFICATIONS)
            "quick_settings" -> performNavigation(GLOBAL_QUICK_SETTINGS)
            "remember" -> saveMemory(argument)
            "recall_memory" -> readMemory()
            else -> respond("ИИ предложил неизвестное действие. Я его не выполняю.")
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
            Triple("maps", "com.google.android.apps.maps", "Карты"),
            Triple("фотографии", "com.google.android.apps.photos", "Google Фото"),
            Triple("photos", "com.google.android.apps.photos", "Google Фото"),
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
