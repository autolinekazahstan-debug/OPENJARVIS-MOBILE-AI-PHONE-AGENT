package com.openjarvis.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.media.AudioManager
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.openjarvis.mobile.voice.WakeWordSessionController
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-started microphone foreground service.
 * AudioRecord stays open for the whole listening session; Silero VAD emits speech segments
 * which are decoded locally by the existing Russian Zipformer model.
 */
class VoiceListeningService : Service() {
    companion object {
        const val ACTION_START = "com.openjarvis.mobile.voice.START"
        const val ACTION_STOP = "com.openjarvis.mobile.voice.STOP"
        private const val CHANNEL_ID = "car_jarvis_voice"
        private const val NOTIFICATION_ID = 4107
        private const val SAMPLE_RATE = 16000
        private const val FRAME_SIZE = 512
    }

    private val running = AtomicBoolean(false)
    private val utteranceQueue = ArrayBlockingQueue<FloatArray>(3)
    private var utteranceWorker: Thread? = null
    private var worker: Thread? = null
    private var recorder: AudioRecord? = null
    private var audioRouter: BluetoothAudioRouter? = null
    private var vad: Vad? = null
    private var asr: SherpaOfflineAsr? = null
    private var kazakhAsr: SherpaKazakhOfflineAsr? = null
    private var tts: SherpaOfflineTts? = null
    private var kazakhTts: SherpaKazakhOfflineTts? = null
    private var wakeController: WakeWordSessionController? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var systemTts: android.speech.tts.TextToSpeech? = null
    @Volatile private var systemTtsReady = false
    private lateinit var overlay: JarvisOverlayController
    @Volatile private var speaking = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        systemTts = android.speech.tts.TextToSpeech(this) { status ->
            val engine = systemTts
            systemTtsReady = status == android.speech.tts.TextToSpeech.SUCCESS &&
                engine != null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (::overlay.isInitialized) overlay.hide()
            stopListening()
            stopSelf()
            return START_NOT_STICKY
        }
        if (running.get()) return START_STICKY
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = buildNotification("Подготовка локального распознавания")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        startListening()
        // Ask Android to recreate the foreground service if its process is reclaimed.
        // This does not restart after an explicit user stop or a force-stop.
        return START_STICKY
    }

    private fun startListening() {
        if (running.getAndSet(true)) return
        worker = Thread({ listenLoop() }, "JarvisVoiceLoop").also { it.start() }
    }

    private fun listenLoop() {
        try {
            overlay = JarvisOverlayController(applicationContext)
            if (overlay.hasPermission()) overlay.show(if (isKazakh()) "«Джарвис» сөзін күтемін" else "Ожидаю обращение «Джарвис»")
            asr = SherpaOfflineAsr(applicationContext)
            kazakhAsr = SherpaKazakhOfflineAsr(applicationContext).also { recognizer ->
                runCatching { recognizer.installBundledModel() }
            }
            tts = SherpaOfflineTts(applicationContext).also { voice ->
                runCatching { voice.installBundledModel() }
            }
            kazakhTts = SherpaKazakhOfflineTts(applicationContext).also { voice ->
                // A missing asset in a local development build must not stop Russian listening.
                runCatching { voice.installBundledModel() }
            }
            if (asr?.isReady() != true) {
                updateNotification("Встроенная русская модель не найдена. Переустанови приложение")
                stopListening()
                stopSelf()
                return
            }
            if (isKazakh() && kazakhAsr?.isReady() != true) {
                updateNotification("Казахская модель распознавания не найдена. Переустанови приложение")
                stopListening()
                stopSelf()
                return
            }
            wakeController = WakeWordSessionController()
            val vadFile = File(filesDir, "models/asr/sherpa-onnx-small-zipformer-ru-2024-09-18/silero_vad.onnx")
            check(vadFile.isFile) { "Не найдена модель Silero VAD" }
            vad = Vad(
                config = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = vadFile.absolutePath,
                        threshold = 0.5f,
                        minSilenceDuration = 0.5f,
                        minSpeechDuration = 0.2f,
                        windowSize = FRAME_SIZE
                    ),
                    sampleRate = SAMPLE_RATE,
                    numThreads = 1,
                    provider = "cpu"
                )
            )
            audioRouter = BluetoothAudioRouter(this) { route ->
                updateNotification("Голосовой режим · $route")
                val input = audioRouter?.preferredBluetoothInput()
                recorder?.let { activeRecorder ->
                    runCatching { activeRecorder.setPreferredDevice(input) }
                }
            }.also { router ->
                router.start()
                // Legacy SCO negotiation is asynchronous; wait briefly before opening AudioRecord.
                router.awaitLegacySco()
            }
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBuffer > 0) { "Устройство не поддерживает запись 16 кГц" }
            // Use speech-optimized capture on the phone. Reserve VOICE_COMMUNICATION
            // for an actually selected Bluetooth HFP/BLE microphone route.
            // Some Android audio HALs apply aggressive call processing to that source,
            // suppressing the beginning or consonants of a wake phrase.
            // Keep a communication-capable source when a headset mic exists so the
            // router can switch between HFP capture and the phone mic as media playback
            // starts/stops. While A2DP media is active, the router releases HFP to
            // preserve stereo and explicitly prefers the phone mic.
            val audioSource = if (audioRouter?.hasBluetoothHeadsetInput() == true) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            }
            // Keep enough capture buffering to survive short offline-ASR decode spikes.
            // The previous small buffer could overrun while the same worker decoded a segment.
            val captureBufferBytes = maxOf(minBuffer * 4, SAMPLE_RATE * 2)
            val audio = AudioRecord(
                audioSource,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                captureBufferBytes
            )
            check(audio.state == AudioRecord.STATE_INITIALIZED) { "Не удалось открыть микрофон" }
            // AudioManager's communication route is not proof that AudioRecord
            // actually selected the headset microphone. Prefer the concrete input endpoint.
            val bluetoothInput = audioRouter?.preferredBluetoothInput()
            if (bluetoothInput != null) {
                val accepted = runCatching { audio.setPreferredDevice(bluetoothInput) }.getOrDefault(false)
                updateNotification(
                    if (accepted) "Bluetooth-микрофон выбран · ${bluetoothInput.productName}"
                    else "Bluetooth подключён, но микрофон не выбран · проверяю маршрут"
                )
            }
            recorder = audio
            val power = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CarJarvis:VoiceLoop").apply {
                setReferenceCounted(false)
                acquire()
            }
            audio.startRecording()
            // Verify the route reported by AudioRecord itself, not only AudioManager.
            if (audioRouter?.isBluetoothRouteActive() == true) {
                val routed = audio.routedDevice
                val routedBluetoothMic = routed != null && (
                    routed.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        routed.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                )
                if (!routedBluetoothMic) {
                    updateNotification("Bluetooth-микрофон не попал в AudioRecord · использую микрофон телефона")
                    runCatching { audio.setPreferredDevice(null) }
                } else {
                    updateNotification("Слушаю через Bluetooth-микрофон · ${routed.productName}")
                }
            }
            utteranceWorker = Thread({
                while (running.get() || utteranceQueue.isNotEmpty()) {
                    try {
                        val utterance = utteranceQueue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                        if (running.get()) processUtterance(utterance)
                    } catch (_: InterruptedException) {
                        if (!running.get()) break
                    } catch (error: Throwable) {
                        updateNotification("Ошибка распознавания: ${error.message ?: "ASR"}")
                    }
                }
            }, "JarvisAsrWorker").also { it.start() }
            updateNotification("Слушаю слово «Джарвис» · ${audioRouter?.currentRouteDescription() ?: "микрофон телефона"}")
            val pcm = ShortArray(FRAME_SIZE)
            while (running.get()) {
                var offset = 0
                while (offset < FRAME_SIZE && running.get()) {
                    val count = audio.read(pcm, offset, FRAME_SIZE - offset)
                    if (count < 0) error("Ошибка чтения микрофона: $count")
                    if (count > 0) offset += count
                }
                if (!running.get()) break
                val now = android.os.SystemClock.elapsedRealtime()
                val sessionEvent = wakeController?.tick(now)
                if (sessionEvent?.type == WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED) {
                    returnToWakeStandby()
                }
                val frame = FloatArray(FRAME_SIZE) { pcm[it] / 32768.0f }
                if (speaking) {
                    vad?.reset()
                    continue
                }
                val activeVad = vad ?: break
                activeVad.acceptWaveform(frame)
                while (!activeVad.empty() && running.get()) {
                    val speech = activeVad.front().samples
                    activeVad.pop()
                    if (speech.isNotEmpty()) {
                        // Never run offline ASR on the AudioRecord thread. If decoding is
                        // slower than real time, retain only the newest short backlog.
                        // Keep queued speech in chronological order. The oldest
                        // segment may contain the wake phrase; evicting it in favor of
                        // newer speech can make the assistant miss "Привет, Джарвис".
                        // If offline ASR is saturated, drop the newest segment instead.
                        utteranceQueue.offer(speech)
                    }
                }
            }
        } catch (error: Throwable) {
            updateNotification("Ошибка голосового режима: ${error.message ?: "неизвестно"}")
        } finally {
            running.set(false)
            utteranceQueue.clear()
            utteranceWorker?.interrupt()
            runCatching { utteranceWorker?.join(2_000L) }
            utteranceWorker = null
            if (::overlay.isInitialized) overlay.hide()
            releaseAudio()
            stopSelf()
        }
    }

    /**
     * End only the current command session. The foreground service and microphone
     * capture loop deliberately remain alive so a new wake phrase works hands-free.
     */
    private fun returnToWakeStandby() {
        wakeController?.reset()
        val status = if (isKazakh()) "«Джарвис» сөзін күтемін" else "Ожидаю обращение «Джарвис»"
        if (::overlay.isInitialized) overlay.update(status)
        updateNotification(status)
        speak(if (isKazakh()) "Сау болыңыз, мырза." else "До свидания, сэр.")
    }

    private fun processUtterance(samples: FloatArray) {
        val recognized = (if (isKazakh()) kazakhAsr?.transcribe(samples) else asr?.transcribe(samples))
            ?.trim().orEmpty()
        // A stop request may arrive while native offline recognition is running.
        // Never execute a command after the foreground service has been stopped.
        if (!running.get() || recognized.isBlank()) return
        if (VoiceCommandNormalizer.isGoodbye(recognized)) {
            // "Отдохни" ends only the active command session. Keep the foreground
            // microphone service, AudioRecord, VAD and ASR alive so the wake phrase
            // can start the next session without opening the app or pressing a button.
            returnToWakeStandby()
            return
        }
        val event = wakeController?.onUtterance(
            recognized,
            android.os.SystemClock.elapsedRealtime()
        ) { phrase ->
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(phrase)) != null
        } ?: return
        when (event.type) {
            WakeWordSessionController.EventType.WAKE_WORD_DETECTED -> {
                updateNotification("Активная сессия: команды без повторного обращения")
                if (overlay.hasPermission()) overlay.show((if (isKazakh()) "Тыңдап тұрмын" else "Слушаю вас, сэр") + " · " + (audioRouter?.currentRouteDescription() ?: "микрофон телефона"))
                else updateNotification(if (isKazakh()) "Қалқымалы терезеге рұқсат беріңіз" else "Разреши отображение поверх других окон для плавающего окна")
                val greeting = if (isKazakh()) "Тыңдап тұрмын, мырза" else "Слушаю вас, сэр"
                // Ignore the assistant's own wake chime while it is playing.
                speaking = true
                runCatching {
                    JarvisWakeChime.play(this, respectPreference = false, bluetoothCommunication = audioRouter?.isBluetoothRouteActive() == true) {
                        Thread { speak(greeting) }.start()
                    }
                }.onFailure {
                    updateNotification("Сигнал пробуждения недоступен, продолжаю голосовой ответ")
                    Thread { speak(greeting) }.start()
                }
            }
            WakeWordSessionController.EventType.COMMAND_READY -> {
                val command = event.command.orEmpty()
                updateNotification("Активная сессия: ${command.take(55)}")
                if (overlay.hasPermission()) overlay.show("Выполняю: ${command.take(45)}")
                val answer = executeCommand(command)
                if (overlay.hasPermission()) overlay.update(if (isKazakh()) "Иә, мырза" else "Да, сэр")
                val spokenAnswer = localizeAnswer(VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(command)), answer)
                speak(if (isKazakh()) "Иә, мырза. $spokenAnswer" else "Да, сэр. $answer")
                updateNotification("Сессия активна — говори следующую команду")
            }
            else -> Unit
        }
    }

    private fun speak(text: String) {
        speaking = true
        try {
            val kazakh = isKazakh()
            val bluetoothCommunication = audioRouter?.isBluetoothRouteActive() == true
            val offline = tts
            val prefs = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
            val selectedProfile = prefs.getString("voice_profile", "piper") ?: "piper"
            val speed = prefs.getFloat("voice_speed", 1.0f).coerceIn(0.8f, 1.2f)
            val pitch = prefs.getFloat("voice_pitch", 0.92f).coerceIn(0.75f, 1.15f)
            val kazakhOffline = kazakhTts
            if (kazakh && selectedProfile == "piper" && kazakhOffline?.isReady() == true) {
                kazakhOffline.speak(text, speed, bluetoothCommunication)
            } else if (!kazakh && selectedProfile == "piper" && offline?.isReady() == true) {
                offline?.speak(text, speed, bluetoothCommunication)
            } else {
                val system = systemTts
                if (!systemTtsReady || system == null) {
                    updateNotification(if (kazakh) "Қазақша дауыс қолжетімсіз" else "Русский голос не готов. Загрузи офлайн-голос Piper в приложении")
                    return
                }
                system.setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(if (bluetoothCommunication) android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION else android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
                val localeResult = system.setLanguage(if (kazakh) java.util.Locale("kk", "KZ") else java.util.Locale("ru", "RU"))
                val selectedVoiceName = prefs.getString("system_voice_name", "") ?: ""
                val expectedLanguage = if (kazakh) "kk" else "ru"
                val languageVoices = system.voices.orEmpty().filter { it.locale.language == expectedLanguage }
                val selectedVoice = languageVoices.firstOrNull { it.name == selectedVoiceName }
                if (localeResult == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
                    localeResult == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
                    if (VoiceProfilePolicy.shouldUsePiperFallback(kazakh, offline?.isReady() == true, true)) {
                        prefs.edit().putString("voice_profile", "piper").apply()
                        updateNotification("Русский голос Android недоступен · переключаюсь на JARVIS Classic")
                        offline?.speak(text, speed, bluetoothCommunication)
                    } else {
                        updateNotification(if (kazakh) "Бұл құрылғыда қазақша TTS дауысы жоқ" else "На устройстве нет русского голоса TTS и офлайн-голос не установлен")
                    }
                    return
                }
                if (selectedVoiceName.isNotBlank() && selectedVoice == null) {
                    if (VoiceProfilePolicy.shouldUsePiperFallback(kazakh, offline?.isReady() == true, true)) {
                        prefs.edit().putString("voice_profile", "piper").apply()
                        updateNotification("Сохранённый голос Android больше недоступен · переключаюсь на JARVIS Classic")
                        offline?.speak(text, speed, bluetoothCommunication)
                    } else {
                        updateNotification("Сохранённый голос недоступен. Выбери другой голос в настройках.")
                    }
                    return
                }
                (selectedVoice ?: languageVoices.firstOrNull())?.let { system.voice = it }
                system.setSpeechRate(speed)
                system.setPitch(pitch)
                val completed = java.util.concurrent.CountDownLatch(1)
                val utteranceId = "car-jarvis-${android.os.SystemClock.elapsedRealtime()}"
                system.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) { completed.countDown() }
                    @Deprecated("Deprecated by Android")
                    override fun onError(id: String?) { completed.countDown() }
                    override fun onError(id: String?, errorCode: Int) { completed.countDown() }
                })
                val result = system.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (result == android.speech.tts.TextToSpeech.ERROR) {
                    updateNotification("Системный голос не смог произнести ответ")
                } else {
                    completed.await(15, java.util.concurrent.TimeUnit.SECONDS)
                }
            }
        } catch (error: Throwable) {
            updateNotification("Ошибка голосового ответа: ${error.message ?: "TTS"}")
        } finally {
            discardBufferedAudio()
            vad?.reset()
            speaking = false
        }
    }


    private fun isKazakh(): Boolean =
        getSharedPreferences("car_jarvis_settings", MODE_PRIVATE).getString("assistant_language", "ru") == "kk"

    private fun localizeAnswer(action: VoiceCommandAction?, answer: String): String {
        if (answer.contains("не удалось", true) || answer.contains("не найден", true) ||
            answer.contains("недоступ", true) || answer.contains("не разреш", true) ||
            answer.contains("не подключ", true) || answer.contains("разреши", true) ||
            answer.contains("не поддерж", true)) return "Бұл әрекетті орындау мүмкін болмады."
        return when (action) {
            VoiceCommandAction.RADIO_ON -> "Радионы ашып жатырмын."
            VoiceCommandAction.RADIO_OFF -> "Радионы тоқтату командасы жіберілді."
            VoiceCommandAction.BLUETOOTH_MUSIC_ON -> "Bluetooth музыкасын ашып жатырмын."
            VoiceCommandAction.BLUETOOTH_MUSIC_OFF -> "Bluetooth музыкасын тоқтату командасы жіберілді."
            VoiceCommandAction.PHONE_ON -> "Телефон қосулы."
            VoiceCommandAction.PHONE_OFF -> "Android қолданбасы телефонның қуатын өшіре алмайды."
            VoiceCommandAction.NAVIGATOR_ON -> "Навигаторды ашып жатырмын."
            VoiceCommandAction.NAVIGATOR_OFF, VoiceCommandAction.YOUTUBE_OFF, VoiceCommandAction.HOME -> "Басты экранға қайтып жатырмын."
            VoiceCommandAction.YOUTUBE_ON -> "YouTube ашып жатырмын."
            VoiceCommandAction.TV_ON -> "Телеарналарды ашып жатырмын."
            VoiceCommandAction.MOVIES_ON -> "Кино қолданбасын ашып жатырмын."
            VoiceCommandAction.SPLIT_SCREEN -> "Экранды бөлу режимін қосып жатырмын."
            VoiceCommandAction.PREVIOUS_TRACK -> "Алдыңғы әнге ауыстырамын."
            VoiceCommandAction.NEXT_TRACK -> "Келесі әнге ауыстырамын."
            VoiceCommandAction.NEXT_CHANNEL -> "Келесі арнаға ауыстыру командасын жібердім."
            VoiceCommandAction.PREVIOUS_CHANNEL -> "Алдыңғы арнаға ауыстыру командасын жібердім."
            VoiceCommandAction.MUSIC_ON, VoiceCommandAction.PLAY -> "Музыканы ойнатып жатырмын."
            VoiceCommandAction.MUSIC_OFF, VoiceCommandAction.STOP -> "Музыканы тоқтату командасы жіберілді."
            VoiceCommandAction.VOLUME_UP -> "Дыбыс деңгейін көтердім."
            VoiceCommandAction.VOLUME_DOWN -> "Дыбыс деңгейін азайттым."
            VoiceCommandAction.SOUND_ON -> "Дыбыс қосылды."
            VoiceCommandAction.SOUND_OFF -> "Дыбыс өшірілді."
            VoiceCommandAction.SCREEN_OFF -> "Экранды құлыптап жатырмын."
            VoiceCommandAction.SCREEN_ON -> "Экранды ояту командасы жіберілді."
            VoiceCommandAction.CAMERA_ON -> "Камераны ашып жатырмын."
            VoiceCommandAction.CAMERA_OFF -> "Камераны жауып жатырмын."
            VoiceCommandAction.ACCEPT -> "Қабылдадым."
            VoiceCommandAction.CANCEL -> "Болдырмадым."
            VoiceCommandAction.BRIGHTNESS_UP -> "Экран жарықтығын арттырдым."
            VoiceCommandAction.BRIGHTNESS_DOWN -> "Экран жарықтығын азайттым."
            VoiceCommandAction.BRIGHTNESS_MAX -> "Жарықтық ең жоғары деңгейге қойылды."
            VoiceCommandAction.BRIGHTNESS_MIN -> "Жарықтық ең төмен деңгейге қойылды."
            VoiceCommandAction.TIRE_PRESSURE -> "Шиналардың қысымы TPMS немесе OBD құрылғысы қосылғанда көрсетіледі."
            null -> "Бұл пәрменді түсінбедім. Қайталап айтыңызшы."
            // Never leak the Russian execution-layer text into Kazakh mode.
            // Every action not explicitly translated above gets a neutral Kazakh reply.
            else -> "Әрекетті орындадым."
        }
    }

    private fun discardBufferedAudio() {
        val audio = recorder ?: return
        val discard = ShortArray(FRAME_SIZE)
        while (runCatching {
            audio.read(discard, 0, discard.size, AudioRecord.READ_NON_BLOCKING)
        }.getOrDefault(0) > 0) {
            // Drop buffered assistant playback so it is not mistaken for a new wake phrase.
        }
    }

    private fun executeCommand(command: String): String {
        return when (VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(command))) {
            VoiceCommandAction.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            VoiceCommandAction.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            VoiceCommandAction.SOUND_ON -> setMute(false)
            VoiceCommandAction.SOUND_OFF -> setMute(true)
            VoiceCommandAction.MUSIC_ON -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Включаю музыку в активном медиаплеере")
            VoiceCommandAction.MUSIC_OFF -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Останавливаю музыку в активном медиаплеере")
            VoiceCommandAction.PREVIOUS_TRACK -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Переключаю на предыдущую песню")
            VoiceCommandAction.NEXT_TRACK -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Переключаю на следующую песню")
            VoiceCommandAction.NEXT_CHANNEL -> mediaKey(KeyEvent.KEYCODE_CHANNEL_UP, "Отправляю OttPlayer команду следующего канала")
            VoiceCommandAction.PREVIOUS_CHANNEL -> mediaKey(KeyEvent.KEYCODE_CHANNEL_DOWN, "Отправляю OttPlayer команду предыдущего канала")
            VoiceCommandAction.PLAY -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Воспроизвожу")
            VoiceCommandAction.STOP -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена активному медиаплееру")
            VoiceCommandAction.BLUETOOTH_MUSIC_OFF -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Отправила команду паузы Bluetooth-медиасессии; прошивка может её не поддерживать")
            VoiceCommandAction.RADIO_OFF -> controlRadio(false)
            VoiceCommandAction.HOME, VoiceCommandAction.YOUTUBE_OFF, VoiceCommandAction.NAVIGATOR_OFF -> returnHomeScreen()
            VoiceCommandAction.YOUTUBE_ON -> launch("com.google.android.youtube", "Открываю YouTube")
            VoiceCommandAction.TV_ON -> launchInstalledApp(
                listOf("es.ottplayer.tv", "com.ottplayer.tv", "com.ottplayer"),
                listOf("ottplayer"),
                "OttPlayer",
                "Открываю OttPlayer"
            )
            VoiceCommandAction.MOVIES_ON -> launchInstalledApp(
                listOf("ru.zona.app", "com.zona", "ru.zona"),
                listOf("zona", "зона", "лифт", "lift"),
                "Zona или Лифт",
                "Открываю приложение для фильмов"
            )
            VoiceCommandAction.NAVIGATOR_ON -> launchSelectedNavigation()
            VoiceCommandAction.CAMERA_ON -> launchCamera()
            VoiceCommandAction.CAMERA_OFF -> if (JarvisAccessibilityService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)) "Закрываю камеру" else "Не удалось закрыть камеру"
            VoiceCommandAction.ACCEPT -> if (JarvisAccessibilityService.clickVisibleChoice(true)) "Подтверждаю" else "Не нашла кнопку принятия"
            VoiceCommandAction.CANCEL -> if (JarvisAccessibilityService.clickVisibleChoice(false)) "Отменяю" else "Не нашла кнопку отмены"
            VoiceCommandAction.SPLIT_SCREEN -> if (Build.VERSION.SDK_INT >= 24 && JarvisAccessibilityService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) "Включаю разделение экрана" else "Разделение экрана недоступно"
            VoiceCommandAction.SCREEN_OFF -> if (Build.VERSION.SDK_INT >= 28 && JarvisAccessibilityService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) "Блокирую экран" else "Не удалось выключить экран"
            VoiceCommandAction.SCREEN_ON -> wakeScreen()
            VoiceCommandAction.PHONE_ON -> "Телефон уже включён"
            VoiceCommandAction.PHONE_OFF -> "Обычное приложение Android не может выключить питание телефона"
            VoiceCommandAction.RADIO_ON -> controlRadio(true)
            VoiceCommandAction.BLUETOOTH_MUSIC_ON -> openMusic()
            VoiceCommandAction.BRIGHTNESS_UP -> changeBrightness(30)
            VoiceCommandAction.BRIGHTNESS_DOWN -> changeBrightness(-30)
            VoiceCommandAction.BRIGHTNESS_MAX -> setBrightness(255)
            VoiceCommandAction.BRIGHTNESS_MIN -> setBrightness(10)
            VoiceCommandAction.TIRE_PRESSURE -> "Давление в шинах появится после подключения совместимого TPMS или OBD"
            null -> "Не распознала эту команду. Повтори её короче"
            else -> "Эту команду пока нельзя выполнить."
        }
    }

    private fun controlRadio(enable: Boolean): String {
        if (!enable) {
            return mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Команда паузы отправлена. Остановка FM-радио зависит от прошивки магнитолы")
        }
        val candidates = listOf("com.android.car.radio", "com.google.android.car.radio", "com.syu.radio", "com.ts.MainUI")
        val target = candidates.firstNotNullOfOrNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)
        } ?: return "Приложение радио не найдено. Нужен пакет радио именно этой магнитолы"
        return runCatching {
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(target)
            "Открываю радио магнитолы"
        }.getOrElse { "Android не разрешил открыть приложение радио" }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen(): String {
        val power = getSystemService(POWER_SERVICE) as PowerManager
        if (power.isInteractive) return "Экран уже включён"
        return runCatching {
            val wake = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "CarJarvis:WakeScreen"
            )
            try {
                wake.acquire(3_000L)
                val awake = power.isInteractive
                if (awake) "Экран включён" else "Android или прошивка не разрешили включить экран голосом"
            } finally {
                if (wake.isHeld) wake.release()
            }
        }.getOrElse { "Android не разрешил разбудить экран" }
    }

    private fun launchInstalledApp(
        preferredPackages: List<String>,
        labelMatches: List<String>,
        displayName: String,
        successMessage: String
    ): String {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = packageManager.queryIntentActivities(launcherIntent, 0)
        val preferred = installed.firstOrNull { it.activityInfo.packageName in preferredPackages }
        val byLabel = labelMatches.firstNotNullOfOrNull { wanted ->
            installed.firstOrNull { info ->
                val label = packageManager.getApplicationLabel(info.activityInfo.applicationInfo)
                    .toString().lowercase(java.util.Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]"), "")
                val expected = wanted.lowercase(java.util.Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]"), "")
                label == expected
            }
        }
        val target = preferred ?: byLabel
            ?: return "$displayName не найдено. Установи приложение и повтори команду"
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(target.activityInfo.packageName, target.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            startActivity(intent)
            successMessage
        }.getOrElse { "Android не разрешил открыть $displayName" }
    }

    private fun launch(packageName: String, message: String): String {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return "Приложение не найдено"
        return runCatching { intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(intent); message }
            .getOrElse { "Android не разрешил открыть приложение" }
    }

    /** Opens Android's HOME activity directly; this basic navigation must not require Accessibility access. */
    private fun returnHomeScreen(): String {
        val homeIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            startActivity(homeIntent)
            "Возвращаюсь на главный экран"
        }.getOrElse {
            "Android не разрешил открыть главный экран"
        }
    }

    private fun launchSelectedNavigation(): String {
        val selectedId = getSharedPreferences("car_jarvis_settings", MODE_PRIVATE)
            .getString("navigation_app", "google_maps") ?: "google_maps"
        val option = NavigationAppCatalog.get(selectedId)
        return launchInstalledApp(
            option.packageNames,
            option.launcherLabels,
            option.label,
            "Открываю ${option.label}"
        )
    }

    private fun launchCamera(): String {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { startActivity(intent); "Открываю камеру" }.getOrElse { "Камера недоступна" }
    }

    private fun openMusic(): String {
        val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (intent.resolveActivity(packageManager) != null) {
            runCatching {
                startActivity(intent)
                "Открываю музыкальное приложение. Для Bluetooth выбери соответствующий источник"
            }.getOrElse { "Android не разрешил открыть музыкальное приложение" }
        } else {
            runCatching {
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Открываю настройки Bluetooth. Подключи аудиоустройство"
            }.getOrElse { "Не удалось открыть музыкальное приложение или настройки Bluetooth" }
        }
    }

    private fun mediaKey(code: Int, message: String): String {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        return runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            message
        }.getOrElse { "Не удалось передать команду медиаплееру" }
    }

    private fun adjustVolume(direction: Int): String {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val after = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        return if (after == before) "Громкость уже на пределе" else "Громкость изменена"
    }

    private fun setMute(mute: Boolean): String {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
        return if (audio.isStreamMute(AudioManager.STREAM_MUSIC) == mute) {
            if (mute) "Звук выключен" else "Звук включён"
        } else "Android не подтвердил изменение звука"
    }

    private fun changeBrightness(delta: Int): String {
        if (!Settings.System.canWrite(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setData(android.net.Uri.parse("package:$packageName"))
            runCatching { startActivity(intent) }
            return "Разреши Jarvis изменять системные настройки"
        }
        val current = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return setBrightness((current + delta).coerceIn(10, 255))
    }

    private fun setBrightness(value: Int): String {
        if (!Settings.System.canWrite(this)) return "Разреши Jarvis изменять системные настройки"
        val ok = Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(10, 255))
        return if (ok) "Яркость изменена" else "Не удалось изменить яркость"
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "CAR JARVIS VOICE", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, VoiceListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis KZ")
            .setContentText(status)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Выключить микрофон", stopIntent)
            .build()
    }

    private fun updateNotification(status: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun stopListening() {
        running.set(false)
        utteranceQueue.clear()
        utteranceWorker?.interrupt()
        runCatching { recorder?.stop() }
    }

    @Suppress("DEPRECATION")
    private fun releaseAudio() {
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null
        audioRouter?.stop()
        audioRouter = null
        vad?.release()
        vad = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        asr?.close()
        asr = null
        kazakhAsr?.close()
        kazakhAsr = null
        tts?.close()
        tts = null
        kazakhTts?.close()
        kazakhTts = null
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        if (::overlay.isInitialized) overlay.hide()
        stopListening()
        runCatching { systemTts?.stop() }
        runCatching { systemTts?.shutdown() }
        systemTts = null
        super.onDestroy()
    }
}
