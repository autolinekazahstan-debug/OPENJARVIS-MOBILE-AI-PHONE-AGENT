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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var heardText by mutableStateOf("Нажми кнопку и произнеси команду.")
    private var typedCommand by mutableStateOf("")
    private var statusText by mutableStateOf("Готов к работе")
    private var modelInstallBusy by mutableStateOf(true)
    private var modelInstallStatus by mutableStateOf("Офлайн-модели ещё не загружены")
    private var showCommandList by mutableStateOf(false)
    private var assistantLanguage by mutableStateOf("ru")
    private var selectedNavigationApp by mutableStateOf("google_maps")
    private var availableSystemVoices by mutableStateOf<List<android.speech.tts.Voice>>(emptyList())
    private var selectedSystemVoice by mutableStateOf("")
    private var voiceSpeed by mutableStateOf(1.0f)
    private var voicePitch by mutableStateOf(0.92f)
    private var wakeChimeEnabled by mutableStateOf(true)
    private var wakeChimeVolume by mutableStateOf(0.7f)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var ttsReady = false
    private val offlineAsr by lazy { SherpaOfflineAsr(applicationContext) }
    private val offlineKazakhAsr by lazy { SherpaKazakhOfflineAsr(applicationContext) }
    private val offlineTts by lazy { SherpaOfflineTts(applicationContext) }
    private val offlineKazakhTts by lazy { SherpaKazakhOfflineTts(applicationContext) }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startWakeWordService()
            else respond("Для голосовых команд нужно разрешить доступ к микрофону.")
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) statusText = "Уведомления отключены. Android может скрыть постоянный индикатор фонового микрофона."
            launchVoiceService(notificationDenied = !granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val voicePrefs = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
        assistantLanguage = voicePrefs.getString("assistant_language", "ru") ?: "ru"
        selectedNavigationApp = voicePrefs.getString("navigation_app", "google_maps") ?: "google_maps"
        selectedSystemVoice = voicePrefs.getString("system_voice_name", "") ?: ""
        voiceSpeed = voicePrefs.getFloat("voice_speed", 1.0f).coerceIn(0.8f, 1.2f)
        voicePitch = voicePrefs.getFloat("voice_pitch", 0.92f).coerceIn(0.75f, 1.15f)
        wakeChimeEnabled = voicePrefs.getBoolean("wake_chime_enabled", true)
        wakeChimeVolume = WakeChimeVolumePolicy.normalize(voicePrefs.getFloat("wake_chime_volume", 0.7f))
        modelInstallStatus = "Подготовка встроенной русской модели распознавания..."
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF35D6C8),
                secondary = Color(0xFF74E8DF),
                background = Color(0xFF07171C),
                surface = Color(0xFF102B31)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07171C)) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("JARVIS KZ", color = Color(0xFF74E8DF), fontSize = 30.sp, fontWeight = FontWeight.Black)
                        Text("АВТОМОБИЛЬНЫЙ ПОМОЩНИК", color = Color(0xFF65D9F2), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("ГОЛОСОВОЙ АССИСТЕНТ", color = Color.White, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Голосовое управление магнитолой и телефоном", color = Color(0xFFA7C5C8))
                        Spacer(Modifier.height(26.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF102B31))
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                Text("СОСТОЯНИЕ", color = Color(0xFF55DFD2), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(statusText, color = Color.White, fontSize = 18.sp)
                                Spacer(Modifier.height(18.dp))
                                Text("ПОСЛЕДНЯЯ КОМАНДА", color = Color(0xFF55DFD2), fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(heardText, color = Color.White, fontSize = 16.sp)
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("ЯЗЫК АССИСТЕНТА / КӨМЕКШІ ТІЛІ", color = Color(0xFF55DFD2), fontSize = 12.sp)
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(onClick = {
                                assistantLanguage = "ru"
                                getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putString("assistant_language", "ru").apply()
                                statusText = "Язык ответов: русский"
                            }, modifier = Modifier.weight(1f)) { Text(if (assistantLanguage == "ru") "✓ РУССКИЙ" else "РУССКИЙ") }
                            Button(onClick = {
                                assistantLanguage = "kk"
                                getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putString("assistant_language", "kk").apply()
                                statusText = "Жауап тілі: қазақша"
                            }, modifier = Modifier.weight(1f)) { Text(if (assistantLanguage == "kk") "✓ ҚАЗАҚША" else "ҚАЗАҚША") }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (assistantLanguage == "kk") "Қазақша жауаптар үшін APK құрамындағы офлайн дауыс қолданылады. Қазіргі офлайн ASR моделі әзірге тек орыс тілін таниды." else "Выбери язык голосовых ответов. Русское офлайн-распознавание уже встроено; казахское распознавание пока не подключено.",
                            color = Color(0xFFA7C5C8), fontSize = 12.sp
                        )
                        Spacer(Modifier.height(18.dp))
                        Text("НАВИГАЦИЯ", color = Color(0xFF55DFD2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Приложение, которое будет открываться по команде «Включить навигацию»", color = Color(0xFFA7C5C8), fontSize = 12.sp)
                        NavigationAppCatalog.options.forEach { option ->
                            OutlinedButton(
                                onClick = {
                                    selectedNavigationApp = option.id
                                    getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit()
                                        .putString("navigation_app", option.id).apply()
                                    statusText = "Навигация: ${option.label}"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text((if (selectedNavigationApp == option.id) "✓  " else "") + option.label)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("ГОЛОС ДЖАРВИСА", color = Color(0xFF55DFD2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        val voiceProfile = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
                            .getString("voice_profile", "piper") ?: "piper"
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putString("voice_profile", "piper").apply()
                                    statusText = "Выбран офлайн-голос JARVIS Classic"
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (voiceProfile == "piper") "✓ PIPER OFFLINE" else "PIPER OFFLINE") }
                            OutlinedButton(
                                onClick = {
                                    getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putString("voice_profile", "system").apply()
                                    statusText = "Выбран системный голос Android"
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (voiceProfile == "system") "✓ ANDROID TTS" else "ANDROID TTS") }
                        }
                        Text(
                            "Piper Denis — локальный русский голос. Для казахского ответа используется встроенный офлайн-голос Iseke. Android TTS остаётся резервным вариантом.",
                            color = Color(0xFFA7C5C8), fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("СИСТЕМНЫЙ ГОЛОС", color = Color(0xFF55DFD2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        val matchingVoices = availableSystemVoices.filter {
                            it.locale.language == if (assistantLanguage == "kk") "kk" else "ru"
                        }.take(8)
                        if (matchingVoices.isEmpty()) {
                            Text(
                                if (assistantLanguage == "kk") "Қазақша дауыс құрылғыда орнатылмаған. Төмендегі батырмамен Android дауыс деректерін ашып көр." else "Русский голос Android не найден. Можно использовать встроенный Piper.",
                                color = Color(0xFFA7C5C8), fontSize = 12.sp
                            )
                        } else {
                            matchingVoices.forEach { voice ->
                                OutlinedButton(
                                    onClick = {
                                        selectedSystemVoice = voice.name
                                        getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit()
                                            .putString("system_voice_name", voice.name)
                                            .putString("voice_profile", "system")
                                            .apply()
                                        statusText = "Выбран голос Android: " + voice.name
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text((if (selectedSystemVoice == voice.name) "✓ " else "") + voice.locale.displayName + " · " + voice.name) }
                            }
                        }
                        Text("СКОРОСТЬ РЕЧИ", color = Color(0xFFA7C5C8), fontSize = 12.sp)
                        Slider(value = voiceSpeed, onValueChange = { voiceSpeed = it }, valueRange = 0.8f..1.2f,
                            onValueChangeFinished = { getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putFloat("voice_speed", voiceSpeed).apply() })
                        Text("ВЫСОТА ГОЛОСА", color = Color(0xFFA7C5C8), fontSize = 12.sp)
                        Slider(value = voicePitch, onValueChange = { voicePitch = it }, valueRange = 0.75f..1.15f,
                            onValueChangeFinished = { getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putFloat("voice_pitch", voicePitch).apply() })
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("СИГНАЛ ПРОБУЖДЕНИЯ", color = Color(0xFF55DFD2), fontSize = 12.sp)
                            Switch(checked = wakeChimeEnabled, onCheckedChange = {
                                wakeChimeEnabled = it
                                getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit().putBoolean("wake_chime_enabled", it).apply()
                            })
                        }
                        Text("ГРОМКОСТЬ СИГНАЛА ПРОБУЖДЕНИЯ", color = Color(0xFFA7C5C8), fontSize = 12.sp)
                        Slider(
                            value = wakeChimeVolume,
                            onValueChange = { wakeChimeVolume = it },
                            valueRange = 0.0f..1.0f,
                            onValueChangeFinished = {
                                getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).edit()
                                    .putFloat("wake_chime_volume", wakeChimeVolume).apply()
                            }
                        )
                        Text("${(wakeChimeVolume * 100).toInt()}%", color = Color(0xFFA7C5C8), fontSize = 12.sp)
                        OutlinedButton(onClick = { speak("Здравствуйте, сэр. Джарвис на связи.") }, modifier = Modifier.fillMaxWidth()) {
                            Text("ПРОСЛУШАТЬ ГОЛОС")
                        }
                        OutlinedButton(
                            onClick = { runCatching { JarvisWakeChime.play(this@MainActivity, respectPreference = false) }
                                .onFailure { statusText = "Не удалось воспроизвести сигнал: " + (it.message ?: "ошибка аудио") } },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ПРОСЛУШАТЬ СИГНАЛ ПРОБУЖДЕНИЯ") }
                        Spacer(Modifier.height(22.dp))
                        Text("ГОЛОСОВОЕ УПРАВЛЕНИЕ БЕЗ КЛЮЧЕЙ", color = Color(0xFF55DFD2), fontSize = 12.sp)
                        Text(
                            "Русское распознавание и русская/казахская озвучка входят в APK. При первом запуске модели один раз копируются в память приложения, затем повторная загрузка не нужна.",
                            color = Color(0xFFA7C5C8),
                            fontSize = 13.sp
                        )
                        OutlinedButton(
                            onClick = { showCommandList = !showCommandList },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (showCommandList) "СКРЫТЬ СПИСОК КОМАНД" else "ПОКАЗАТЬ ВСЕ 37 КОМАНД") }
                        if (showCommandList) {
                            Text(
                                listOf(
                                    "Включить радио", "Включить Bluetooth музыку", "Включить телефон",
                                    "Включить навигатор", "Выключить радио", "Выключить Bluetooth музыку",
                                    "Выключить телефон", "Выключить навигатор", "Включить YouTube",
                                    "Выключить YouTube", "Главный экран", "Разделение экрана",
                                    "Предыдущая песня", "Следующая песня", "Увеличить громкость",
                                    "Уменьшить громкость", "Воспроизвести", "Остановить воспроизведение",
                                    "Выключить экран", "Включить экран", "Включить камеру",
                                    "Выключить камеру", "Принять", "Отменить", "Включить звук",
                                    "Выключить звук", "Увеличить яркость", "Уменьшить яркость",
                                    "Максимальная яркость", "Минимальная яркость", "Давление в шинах",
                                    "Включить музыку", "Выключить музыку", "Включить телевидение / OttPlayer",
                                    "Включить кино (Zona / Лифт)", "Следующий канал (OttPlayer)", "Предыдущий канал (OttPlayer)"
                                ).mapIndexed { index, item -> "${index + 1}. $item" }.joinToString("\n"),
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "После запуска можно выйти из CAR JARVIS VOICE и открыть карты, YouTube, OttPlayer или музыку. Служба продолжит ожидать фразу «Привет, Джарвис» в фоне. После пробуждения окно появится поверх текущего приложения; повторять имя перед каждой командой не нужно.",
                            color = Color(0xFFC4DDDF),
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { startVoiceInput() }, modifier = Modifier.fillMaxWidth()) {
                            Text("ВКЛЮЧИТЬ ФОНОВОГО ДЖАРВИСА")
                        }
                        OutlinedButton(
                            onClick = {
                                stopService(Intent(this@MainActivity, VoiceListeningService::class.java))
                                statusText = "Голосовое ожидание остановлено"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ОСТАНОВИТЬ ПРОСЛУШИВАНИЕ") }
                        Spacer(Modifier.height(10.dp))
                        Text(modelInstallStatus, color = Color(0xFFA7C5C8), fontSize = 12.sp)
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
                            "Для команд «Главный экран», «Принять», «Отменить» и блокировки экрана включи службу специальных возможностей. На Android 14+ микрофонную службу нужно запускать кнопкой из открытого приложения. На некоторых магнитолах отключи оптимизацию батареи.",
                            color = Color(0xFF76999D),
                            fontSize = 12.sp
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                                    .onFailure { statusText = "Открой настройки батареи и разреши фоновую работу Jarvis" }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("НАСТРОЙКИ РАБОТЫ В ФОНЕ") }
                    }
                }
            }
        }
        prepareBundledAsr()
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val chosenLocale = if (assistantLanguage == "kk") Locale("kk", "KZ") else Locale("ru", "RU")
            val result = tts?.setLanguage(chosenLocale)
            availableSystemVoices = tts?.voices.orEmpty()
                .filter { it.locale.language == "ru" || it.locale.language == "kk" }
                .sortedByDescending { it.quality }
            availableSystemVoices.firstOrNull { it.name == selectedSystemVoice }?.let { tts?.voice = it }
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                statusText = "Русский голос TTS не установлен на устройстве"
            }
        }
    }

    private fun offlineModelsStatus(): String {
        val asr = if (offlineAsr.isReady()) "русское распознавание встроено и готово" else "встроенная русская модель ещё готовится"
        val tts = if (offlineTts.isReady()) "русский офлайн-голос Piper готов" else "русский ответ системным голосом Android"
        val kazakh = if (offlineKazakhTts.isReady()) "казахский офлайн-голос готов" else "казахская модель голоса не установлена"
        val kazakhAsr = if (offlineKazakhAsr.isReady()) "казахское офлайн-распознавание готово" else "казахская ASR-модель не установлена"
        return "$asr • $tts • $kazakh • $kazakhAsr"
    }

    private fun prepareBundledAsr() {
        if (offlineAsr.isReady() && offlineKazakhAsr.isReady() && offlineTts.isReady() && offlineKazakhTts.isReady()) {
            modelInstallBusy = false
            modelInstallStatus = offlineModelsStatus()
            return
        }
        modelInstallBusy = true
        Thread {
            val asrResult = runCatching { offlineAsr.installBundledModel() }
            val russianVoiceResult = runCatching { offlineTts.installBundledModel() }
            val kazakhAsrResult = runCatching { offlineKazakhAsr.installBundledModel() }
            val kazakhResult = runCatching { offlineKazakhTts.installBundledModel() }
            mainHandler.post {
                modelInstallBusy = false
                modelInstallStatus = when {
                    asrResult.getOrDefault(false) && kazakhAsrResult.getOrDefault(false) && russianVoiceResult.getOrDefault(false) && kazakhResult.getOrDefault(false) -> offlineModelsStatus()
                    asrResult.getOrDefault(false) && russianVoiceResult.getOrDefault(false) -> "Русские модели готовы. Ошибка казахских моделей: ${kazakhAsrResult.exceptionOrNull()?.message ?: kazakhResult.exceptionOrNull()?.message ?: "модель не найдена в APK"}"
                    else -> "Ошибка подготовки моделей: ${asrResult.exceptionOrNull()?.message ?: kazakhAsrResult.exceptionOrNull()?.message ?: russianVoiceResult.exceptionOrNull()?.message ?: "модель недоступна"}"
                }
            }
        }.start()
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
        startWakeWordService()
    }

    private fun startWakeWordService() {
        if (modelInstallBusy) {
            respond("Подготавливаю встроенные голосовые модели. Подожди завершения первой установки.")
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            statusText = "Разреши CAR JARVIS VOICE показывать небольшое окно поверх приложений"
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }.onFailure { respond("Не удалось открыть разрешение плавающего окна") }
            return
        }
        if (!offlineAsr.isReady()) {
            respond("Встроенная русская модель ещё подготавливается. Подожди немного и нажми запуск ещё раз.")
            return
        }
        if (assistantLanguage == "kk" && !offlineKazakhAsr.isReady()) {
            respond("Казахская модель распознавания ещё подготавливается. Подожди завершения установки.")
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        launchVoiceService()
    }

    private fun launchVoiceService(notificationDenied: Boolean = false) {
        val intent = Intent(this, VoiceListeningService::class.java).setAction(VoiceListeningService.ACTION_START)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            statusText = if (notificationDenied) {
                "Фоновое ожидание запущено, но уведомления запрещены Android."
            } else {
                "Фоновое ожидание запущено. Можно выйти из приложения."
            }
        } catch (error: Exception) {
            respond("Не удалось запустить голосовую службу: ${error.message ?: "ошибка Android"}")
        }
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
                if (assistantLanguage == "kk") offlineKazakhAsr.transcribe(samples) else offlineAsr.transcribe(samples)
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
        when (VoiceCommandRouter.resolve(text)) {
            VoiceCommandAction.RADIO_ON -> controlRadio(true)
            VoiceCommandAction.BLUETOOTH_MUSIC_ON -> startBluetoothMusic()
            VoiceCommandAction.PHONE_ON -> respond("Телефон уже включён. Запустить выключенное устройство голосом из приложения невозможно.")
            VoiceCommandAction.NAVIGATOR_ON -> launchSelectedNavigation()
            VoiceCommandAction.RADIO_OFF -> controlRadio(false)
            VoiceCommandAction.BLUETOOTH_MUSIC_OFF -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена; фактическая остановка Bluetooth-музыки не подтверждена.")
            VoiceCommandAction.PHONE_OFF -> respond("Android не разрешает обычному приложению выключать питание телефона. Если ты имел в виду выключить экран, скажи «Выключить экран».")
            VoiceCommandAction.NAVIGATOR_OFF -> performNavigation(GLOBAL_HOME)
            VoiceCommandAction.YOUTUBE_ON -> launchApp("com.google.android.youtube", "YouTube")
            VoiceCommandAction.TV_ON -> launchInstalledAppByLabel(listOf("ottplayer"), "OttPlayer")
            VoiceCommandAction.MOVIES_ON -> launchInstalledAppByLabel(listOf("zona", "lift"), "приложение для фильмов")
            VoiceCommandAction.YOUTUBE_OFF -> performNavigation(GLOBAL_HOME)
            VoiceCommandAction.HOME -> performNavigation(GLOBAL_HOME)
            VoiceCommandAction.SPLIT_SCREEN -> toggleSplitScreen()
            VoiceCommandAction.MUSIC_ON -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Включаю музыку в активном медиаплеере. Если плеер не запущен, сначала открой его.")
            VoiceCommandAction.MUSIC_OFF -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда остановки музыки отправлена активному медиаплееру.")
            VoiceCommandAction.PREVIOUS_TRACK -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Команда перехода к предыдущей песне отправлена. Фактическое переключение зависит от активного медиаплеера.")
            VoiceCommandAction.NEXT_TRACK -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Команда перехода к следующей песне отправлена. Фактическое переключение зависит от активного медиаплеера.")
            VoiceCommandAction.NEXT_CHANNEL -> sendMediaKey(KeyEvent.KEYCODE_CHANNEL_UP, "Команда следующего канала отправлена OttPlayer. Переключение зависит от поддержки этой клавиши приложением.")
            VoiceCommandAction.PREVIOUS_CHANNEL -> sendMediaKey(KeyEvent.KEYCODE_CHANNEL_DOWN, "Команда предыдущего канала отправлена OttPlayer. Переключение зависит от поддержки этой клавиши приложением.")
            VoiceCommandAction.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            VoiceCommandAction.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            VoiceCommandAction.PLAY -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Команда воспроизведения отправлена; проверь, что активный плеер её принял.")
            VoiceCommandAction.STOP -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена; фактическая остановка воспроизведения не подтверждена.")
            VoiceCommandAction.SCREEN_OFF -> lockScreen()
            VoiceCommandAction.SCREEN_ON -> wakeCurrentActivity()
            VoiceCommandAction.CAMERA_ON -> openCamera()
            VoiceCommandAction.CAMERA_OFF -> performNavigation(GLOBAL_BACK)
            VoiceCommandAction.ACCEPT -> clickVisibleChoice(true)
            VoiceCommandAction.CANCEL -> clickVisibleChoice(false)
            VoiceCommandAction.SOUND_ON -> muteMusic(false)
            VoiceCommandAction.SOUND_OFF -> muteMusic(true)
            VoiceCommandAction.BRIGHTNESS_UP -> changeBrightness(30)
            VoiceCommandAction.BRIGHTNESS_DOWN -> changeBrightness(-30)
            VoiceCommandAction.BRIGHTNESS_MAX -> setBrightness(255)
            VoiceCommandAction.BRIGHTNESS_MIN -> setBrightness(10)
            VoiceCommandAction.TIRE_PRESSURE -> respond("Данные о давлении в шинах пока не подключены. Нужен совместимый TPMS или OBD-адаптер.")
            null -> handleAdditionalCommand(command, text)
            else -> respond("Эта команда пока не поддерживается в текущем режиме.")
        }
    }

    /** Additional convenience intents; the fixed 33 commands above never depend on these fallbacks. */
    private fun handleAdditionalCommand(command: String, text: String) {
        when {
            "настройк" in text -> openSystemSettings()
            "браузер" in text || "интернет" in text || "открой сайт" in text -> openBrowser()
            "назад" in text -> performNavigation(GLOBAL_BACK)
            "домой" in text || "главный экран" in text -> performNavigation(GLOBAL_HOME)
            "уведомлен" in text -> performNavigation(GLOBAL_NOTIFICATIONS)
            "быстрые настройки" in text || "шторку" in text -> performNavigation(GLOBAL_QUICK_SETTINGS)
            text.startsWith("запомни ") -> saveMemory(command.removePrefix("запомни ").trim())
            "что ты помнишь" in text || "покажи память" in text -> readMemory()
            "прочитай экран" in text || "что на экране" in text || "прочитай что написано" in text ->
                respond(JarvisAccessibilityService.readVisibleScreen())
            "wi-fi" in text || "вай фай" in text || "вайфай" in text || "блютуз" in text || "bluetooth" in text ->
                openConnectivityPanel()
            text in listOf("список команд", "покажи список команд", "какие команды ты знаешь") ->
                respond("Доступны 37 команд. Открой кнопку «Показать 37 команд» на главном экране Jarvis.")
            else -> {
                val app = findApp(text)
                if (app != null) launchApp(app.first, app.second)
                else respond("Эту свободную фразу я пока не поддерживаю. Я работаю без облака и распознаю 37 утверждённых команд. Скажи «Покажи список команд».")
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

    private fun launchInstalledAppByLabel(labelMatches: List<String>, displayName: String) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = packageManager.queryIntentActivities(launcherIntent, 0)
        val target = labelMatches.firstNotNullOfOrNull { wanted ->
            installed.firstOrNull { info ->
                val label = packageManager.getApplicationLabel(info.activityInfo.applicationInfo)
                    .toString().lowercase(java.util.Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]"), "")
                label == wanted.lowercase(java.util.Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]"), "")
            }
        }
        if (target == null) {
            respond("$displayName не найдено. Установи приложение и повтори команду")
            return
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(target.activityInfo.packageName, target.activityInfo.name)
        runCatching { startActivity(intent) }
            .onSuccess { respond("Открываю $displayName") }
            .onFailure { respond("Android не разрешил открыть $displayName") }
    }

    private fun performNavigation(action: Int) {
        if (action == GLOBAL_HOME) {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            runCatching { startActivity(homeIntent) }
                .onSuccess { statusText = "Возвращаюсь на главный экран" }
                .onFailure { respond("Android не разрешил открыть главный экран") }
            return
        }
        val success = JarvisAccessibilityService.performGlobalAction(action)
        if (success) {
            statusText = "Системная команда выполнена"
            speak("Готово")
        } else {
            statusText = "Сначала включи службу специальных возможностей Jarvis"
            speak("Для этой команды нужно включить специальный доступ Jarvis в настройках Android")
        }
    }

    private fun launchSelectedNavigation() {
        val selectedId = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
            .getString("navigation_app", "google_maps") ?: "google_maps"
        val option = NavigationAppCatalog.get(selectedId)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = packageManager.queryIntentActivities(launcherIntent, 0)
        val target = option.packageNames.firstNotNullOfOrNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)
        } ?: option.launcherLabels.firstNotNullOfOrNull { wanted ->
            installed.firstOrNull { info ->
                packageManager.getApplicationLabel(info.activityInfo.applicationInfo).toString()
                    .equals(wanted, ignoreCase = true)
            }?.let { info ->
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(info.activityInfo.packageName, info.activityInfo.name)
            }
        }
        if (target == null) {
            respond("${option.label} не найдено. Установи приложение или выбери другую навигацию.")
            return
        }
        runCatching { startActivity(target) }
            .onSuccess { respond("Открываю ${option.label}") }
            .onFailure { respond("Не удалось открыть ${option.label}") }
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
        val prefs = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
        val profile = prefs.getString("voice_profile", "piper") ?: "piper"
        val speed = prefs.getFloat("voice_speed", 1.0f).coerceIn(0.8f, 1.2f)
        val pitch = prefs.getFloat("voice_pitch", 0.92f).coerceIn(0.75f, 1.15f)
        if (assistantLanguage == "kk" && offlineKazakhTts.isReady()) {
            Thread {
                val spoken = runCatching { offlineKazakhTts.speak(message, speed) }.isSuccess
                if (!spoken) mainHandler.post { speakWithSystemTts(message, speed, pitch) }
            }.start()
        } else if (assistantLanguage != "kk" && profile == "piper" && offlineTts.isReady()) {
            Thread {
                val spoken = runCatching { offlineTts.speak(message, speed) }.isSuccess
                if (!spoken) mainHandler.post { speakWithSystemTts(message, speed, pitch) }
            }.start()
        } else {
            speakWithSystemTts(message, speed, pitch)
        }
    }

    private fun speakWithSystemTts(message: String, speed: Float, pitch: Float) {
        if (!ttsReady) return
        tts?.let { engine ->
            engine.setSpeechRate(speed)
            engine.setPitch(pitch)
            val expectedLanguage = if (assistantLanguage == "kk") "kk" else "ru"
            val locale = if (assistantLanguage == "kk") Locale("kk", "KZ") else Locale("ru", "RU")
            engine.setLanguage(locale)
            availableSystemVoices.firstOrNull { it.name == selectedSystemVoice && it.locale.language == expectedLanguage }
                ?.let { engine.voice = it }
            engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
        }
    }

    override fun onDestroy() {
        offlineAsr.close()
        offlineKazakhAsr.close()
        offlineTts.close()
        offlineKazakhTts.close()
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
