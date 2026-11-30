package com.openjarvis.mobile

import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.media.AudioManager
import android.view.KeyEvent
import android.provider.MediaStore
import android.view.WindowManager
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
    private var apiEndpoint by mutableStateOf("http://127.0.0.1:8000/v1/chat/completions")
    private var apiModel by mutableStateOf("auto")
    private var agentBusy by mutableStateOf(false)
    private var modelInstallBusy by mutableStateOf(false)
    private var modelInstallStatus by mutableStateOf("Офлайн-модели ещё не загружены")
    private val mainHandler = Handler(Looper.getMainLooper())
    private var ttsReady = false
    private val offlineAsr by lazy { SherpaOfflineAsr(applicationContext) }
    private val offlineTts by lazy { SherpaOfflineTts(applicationContext) }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startOfflineCapture()
            else respond("Для голосовых команд нужно разрешить доступ к микрофону.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        modelInstallStatus = offlineModelsStatus()
        val config = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        apiEndpoint = config.getString("endpoint", apiEndpoint) ?: apiEndpoint
        apiModel = config.getString("model", apiModel) ?: apiModel
        if (!isLocalEndpoint(apiEndpoint)) {
            apiEndpoint = "http://127.0.0.1:8000/v1/chat/completions"
            apiModel = "auto"
            config.edit().putString("endpoint", apiEndpoint).putString("model", apiModel).remove("api_key_encrypted").apply()
        }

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
                        Text("ЛОКАЛЬНЫЙ ИИ БЕЗ КЛЮЧЕЙ", color = Color(0xFF75D7FF), fontSize = 12.sp)
                        OutlinedTextField(
                            value = apiEndpoint,
                            onValueChange = { apiEndpoint = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Локальный сервер ИИ (без ключа)") },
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
                        Text(modelInstallStatus, color = Color(0xFF9DB5CC), fontSize = 12.sp)
                        OutlinedButton(
                            onClick = { installOfflineModel(OfflineModelPackage.RUSSIAN_ASR) },
                            enabled = !modelInstallBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ЗАГРУЗИТЬ ОФЛАЙН-РАСПОЗНАВАНИЕ") }
                        OutlinedButton(
                            onClick = { installOfflineModel(OfflineModelPackage.RUSSIAN_TTS) },
                            enabled = !modelInstallBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ЗАГРУЗИТЬ РУССКИЙ ГОЛОС") }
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

    private fun offlineModelsStatus(): String {
        val asr = if (offlineAsr.isReady()) "распознавание готово" else "распознавание не загружено"
        val tts = if (offlineTts.isReady()) "голос готов" else "голос не загружен"
        return "$asr • $tts"
    }

    private fun installOfflineModel(model: OfflineModelPackage) {
        if (modelInstallBusy) return
        modelInstallBusy = true
        modelInstallStatus = "Подготовка загрузки..."
        Thread {
            val result = runCatching {
                OfflineModelInstaller(applicationContext).install(model) { downloaded, total ->
                    mainHandler.post {
                        modelInstallStatus = if (total > 0L) {
                            "Загружено ${downloaded / (1024 * 1024)} из ${total / (1024 * 1024)} МБ"
                        } else {
                            "Загружено ${downloaded / (1024 * 1024)} МБ"
                        }
                    }
                }
            }
            mainHandler.post {
                modelInstallBusy = false
                result.onSuccess {
                    modelInstallStatus = offlineModelsStatus()
                    respond(when (model) {
                        OfflineModelPackage.RUSSIAN_ASR -> "Русское офлайн-распознавание установлено."
                        OfflineModelPackage.RUSSIAN_TTS -> "Русский офлайн-голос установлен."
                    })
                }.onFailure { error ->
                    modelInstallStatus = "Не удалось установить модель: ${error.message ?: "ошибка"}"
                    respond(modelInstallStatus)
                }
            }
        }.start()
    }

    private fun startVoiceInput() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            return
        }
        startOfflineCapture()
    }

    private fun startOfflineCapture() {
        if (!offlineAsr.isReady()) {
            respond("Офлайн-модель русского распознавания ещё не установлена. После её загрузки голосовые команды будут работать без интернета.")
            return
        }
        statusText = "Слушаю команду до 6 секунд..."
        Thread {
            val result = runCatching {
                val samples = offlineAsr.recordSamples(maxDurationMs = 8000)
                offlineAsr.transcribe(samples)
            }
            mainHandler.post {
                result.onSuccess { recognized ->
                    if (recognized.isBlank()) {
                        respond("Не удалось разобрать команду. Повтори, пожалуйста.")
                    } else {
                        heardText = recognized
                        handleCommand(recognized)
                    }
                }.onFailure { error ->
                    respond("Ошибка локального распознавания: ${error.message ?: "неизвестная ошибка"}")
                }
            }
        }.start()
    }

    private fun handleCommand(command: String) {
        val text = VoiceCommandNormalizer.normalize(command)
        when {
            text in listOf("включить радио", "запусти радио", "открой радио") -> controlRadio(true)
            text in listOf("выключить радио", "останови радио") -> controlRadio(false)
            text in listOf("включить bluetooth музыку", "включить блютуз музыку", "включить музыку по bluetooth", "включить музыку по блютуз") -> startBluetoothMusic()
            text in listOf("выключить bluetooth музыку", "выключить блютуз музыку", "выключить музыку по bluetooth", "выключить музыку по блютуз") -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена; фактическая остановка Bluetooth-музыки не подтверждена.")
            text == "включить телефон" -> respond("Телефон уже включён. Запустить выключенное устройство голосом из приложения невозможно.")
            text == "выключить телефон" -> respond("Android не разрешает обычному приложению выключать питание телефона. Если ты имел в виду выключить экран, скажи «Выключить экран».")
            text in listOf("включить навигатор", "запусти навигатор", "открой навигатор") -> launchApp("com.google.android.apps.maps", "Google Карты")
            text in listOf("выключить навигатор", "закрой навигатор") -> performNavigation(GLOBAL_HOME)
            text in listOf("включить youtube", "включить ютуб", "открой youtube", "открой ютуб") -> launchApp("com.google.android.youtube", "YouTube")
            text in listOf("выключить youtube", "выключить ютуб", "закрой youtube", "закрой ютуб") -> performNavigation(GLOBAL_HOME)
            text in listOf("главный экран", "на главный экран", "домой") -> performNavigation(GLOBAL_HOME)
            text in listOf("разделение экрана", "раздели экран", "режим разделения экрана") -> toggleSplitScreen()
            text in listOf("предыдущая песня", "предыдущий трек") -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Команда перехода к предыдущей песне отправлена. Фактическое переключение зависит от активного медиаплеера.")
            text in listOf("следующая песня", "следующий трек") -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Команда перехода к следующей песне отправлена. Фактическое переключение зависит от активного медиаплеера.")
            text in listOf("воспроизвести", "продолжить воспроизведение", "играй") -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Команда воспроизведения отправлена; проверь, что активный плеер её принял.")
            text in listOf("остановить воспроизведение", "пауза", "останови музыку") -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена; фактическая остановка воспроизведения не подтверждена.")
            text in listOf("увеличить громкость", "громче") -> adjustVolume(AudioManager.ADJUST_RAISE)
            text in listOf("уменьшить громкость", "тише") -> adjustVolume(AudioManager.ADJUST_LOWER)
            text in listOf("включить звук", "снять беззвучный режим музыки") -> muteMusic(false)
            text in listOf("выключить звук", "без звука", "заглуши музыку") -> muteMusic(true)
            text == "выключить экран" -> lockScreen()
            text == "включить экран" -> wakeCurrentActivity()
            text in listOf("включить камеру", "открой камеру") -> openCamera()
            text in listOf("выключить камеру", "закрой камеру") -> performNavigation(GLOBAL_BACK)
            text in listOf("принять", "подтвердить") -> clickVisibleChoice(true)
            text in listOf("отменить", "отмена") -> clickVisibleChoice(false)
            text == "увеличить яркость" -> changeBrightness(30)
            text == "уменьшить яркость" -> changeBrightness(-30)
            text == "максимальная яркость" -> setBrightness(255)
            text == "минимальная яркость" -> setBrightness(10)
            text.contains("давление в шинах") -> respond("Данные о давлении в шинах пока не подключены. Нужен совместимый TPMS или OBD-адаптер.")
            "настройк" in text -> openSystemSettings()
            "браузер" in text || "интернет" in text || "открой сайт" in text -> openBrowser()
            "назад" in text -> performNavigation(GLOBAL_BACK)
            "домой" in text || "главный экран" in text -> performNavigation(GLOBAL_HOME)
            "уведомлен" in text -> performNavigation(GLOBAL_NOTIFICATIONS)
            "быстрые настройки" in text || "шторку" in text -> performNavigation(GLOBAL_QUICK_SETTINGS)
            text.startsWith("запомни ") -> saveMemory(command.removePrefix("запомни ").trim())
            "что ты помнишь" in text || "покажи память" in text -> readMemory()
            "прочитай экран" in text || "что на экране" in text || "прочитай что написано" in text -> respond(JarvisAccessibilityService.readVisibleScreen())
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


    private fun controlRadio(enable: Boolean) {
        if (!enable) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена медиасессии; остановка радио не подтверждена.")
            return
        }
        val candidates = listOf("com.android.car.radio", "com.google.android.car.radio", "com.syu.radio", "com.ts.MainUI")
        val target = candidates.firstNotNullOfOrNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)?.let { packageName to it }
        }
        if (target == null) {
            respond("Приложение радио не обнаружено. Для управления радио нужно определить приложение магнитолы.")
        } else {
            runCatching { startActivity(target.second) }
                .onSuccess { respond("Открываю радио") }
                .onFailure { respond("Не удалось запустить радио магнитолы") }
        }
    }

    private fun startBluetoothMusic() {
        val musicIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        if (musicIntent.resolveActivity(packageManager) != null) {
            runCatching { startActivity(musicIntent) }
                .onSuccess { respond("Открываю музыкальное приложение. Выбери Bluetooth как источник звука, если он ещё не подключён.") }
                .onFailure { openBluetoothSettings() }
        } else {
            openBluetoothSettings()
        }
    }

    private fun openBluetoothSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            .onSuccess { respond("Открываю настройки Bluetooth. Подключи автомобильную магнитолу.") }
            .onFailure { respond("Не удалось открыть настройки Bluetooth") }
    }

    private fun sendMediaKey(keyCode: Int, message: String) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }.onSuccess { respond(message) }
            .onFailure { respond("Не удалось передать команду медиаплееру. Проверь активное воспроизведение.") }
    }

    private fun adjustVolume(direction: Int) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        runCatching {
            val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            val after = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (after == before) {
                respond(if (direction == AudioManager.ADJUST_RAISE) "Громкость не изменилась: возможно, уже установлен максимум." else "Громкость не изменилась: возможно, уже установлен минимум.")
            } else {
                respond("Громкость изменена: $after из $maximum")
            }
        }.onFailure { respond("Система не разрешила изменить громкость") }
    }

    private fun muteMusic(mute: Boolean) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        runCatching {
            audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
                AudioManager.FLAG_SHOW_UI
            )
            val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
            if (muted == mute) {
                respond(if (mute) "Звук музыкального потока выключен" else "Звук музыкального потока включён")
            } else {
                respond("Android не подтвердил изменение звука")
            }
        }.onFailure { respond("Не удалось изменить звук") }
    }

    private fun toggleSplitScreen() {
        val ok = JarvisAccessibilityService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        respond(if (ok) "Передала системе команду разделения экрана" else "Разделение экрана недоступно. Включи службу Jarvis и проверь поддержку этой функции устройством.")
    }

    private fun lockScreen() {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            val ok = JarvisAccessibilityService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            respond(if (ok) "Блокирую экран" else "Не удалось выключить экран. Включи службу специальных возможностей Jarvis.")
        } else {
            respond("Эта версия Android не поддерживает блокировку экрана через службу Jarvis.")
        }
    }

    private fun wakeCurrentActivity() {
        window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        respond("Экран активирован, если Jarvis открыт на переднем плане. Включить полностью выключенный телефон голосом нельзя.")
    }

    private fun openCamera() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        runCatching { startActivity(intent) }
            .onSuccess { respond("Открываю камеру") }
            .onFailure { respond("Камера не найдена или запуск запрещён системой") }
    }

    private fun clickVisibleChoice(accept: Boolean) {
        val clicked = JarvisAccessibilityService.clickVisibleChoice(accept)
        val label = if (accept) "Принять" else "Отменить"
        respond(if (clicked) "Нажала видимую кнопку «$label»" else "На текущем экране не найдена однозначная кнопка «$label». Ничего не нажимала.")
    }

    private fun changeBrightness(delta: Int) {
        if (!Settings.System.canWrite(this)) {
            respond("Для изменения яркости нужно разрешение Android. Открываю экран разрешения.")
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
            return
        }
        val current = runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        setBrightness((current + delta).coerceIn(10, 255))
    }

    private fun setBrightness(value: Int) {
        if (!Settings.System.canWrite(this)) {
            respond("Для изменения яркости нужно разрешить Jarvis изменять системные настройки.")
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
            return
        }
        runCatching {
            val target = value.coerceIn(10, 255)
            val modeSaved = Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val brightnessSaved = Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, target)
            val actual = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
            if (modeSaved && brightnessSaved && actual == target) {
                respond("Системная яркость установлена на $target из 255")
            } else {
                respond("Android не подтвердил изменение системной яркости")
            }
        }.onFailure { respond("Android не разрешил изменить системную яркость") }
    }

    private fun saveAgentSettings() {
        val endpoint = apiEndpoint.trim()
        val model = apiModel.trim()
        if (!isLocalEndpoint(endpoint) || model.isBlank()) {
            respond("Для Jarvis разрешён только локальный ИИ без API-ключей: http://127.0.0.1:8000/v1/chat/completions")
            return
        }
        val prefs = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        prefs.edit().putString("endpoint", endpoint).putString("model", model).remove("api_key_encrypted").apply()
        respond("Сохранено подключение к локальному ИИ. Ключ и регистрация не нужны.")
    }

    private fun askAgent(userCommand: String) {
        val prefs = getSharedPreferences("jarvis_config", MODE_PRIVATE)
        val endpoint = prefs.getString("endpoint", "") ?: ""
        val model = prefs.getString("model", "") ?: ""
        if (!isLocalEndpoint(endpoint) || model.isBlank()) {
            respond("Сначала установи OlliteRT, загрузи бесплатную модель и запусти локальный сервер. Ключ не нужен.")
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
                val resolvedModel = if (model.equals("auto", ignoreCase = true)) {
                    val modelsUrl = endpoint.substringBefore("/chat/completions") + "/models"
                    val modelsConnection = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 10000
                        readTimeout = 15000
                    }
                    try {
                        val modelsResponse = modelsConnection.inputStream.bufferedReader().use { it.readText() }
                        val data = JSONObject(modelsResponse).optJSONArray("data")
                        data?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
                            ?: throw IllegalStateException("В локальном сервере нет загруженной модели")
                    } finally { modelsConnection.disconnect() }
                } else model
                val body = JSONObject()
                    .put("model", resolvedModel)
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
                    respond("Не удалось связаться с локальным ИИ. Проверь, что OlliteRT запущен на этом телефоне и модель загружена.")
                }
            }
        }.start()
    }

    private fun isLocalEndpoint(value: String): Boolean {
        return runCatching {
            val uri = Uri.parse(value)
            uri.scheme == "http" && (uri.host == "127.0.0.1" || uri.host == "localhost")
        }.getOrDefault(false)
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
        validated.forEach { step ->
            if (step.first != "none") executeAgentAction(step.first, step.second, "")
        }
        if (reply.isNotBlank()) respond(reply)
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
        if (offlineTts.isReady()) {
            Thread {
                val spoken = runCatching { offlineTts.speak(message) }.isSuccess
                if (!spoken) {
                    mainHandler.post {
                        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
                    }
                }
            }.start()
        } else if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
        }
    }

    override fun onDestroy() {
        offlineAsr.close()
        offlineTts.close()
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
