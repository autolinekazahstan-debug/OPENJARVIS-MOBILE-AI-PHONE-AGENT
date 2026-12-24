package com.openjarvis.mobile

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import android.media.AudioAttributes
import android.media.AudioTrack

/**
 * Local Russian ASR using the sherpa-onnx small Zipformer model.
 * The model is installed separately in the app's private files directory.
 */
class SherpaOfflineAsr(context: Context) {
    private val appContext = context.applicationContext

    companion object {
        const val SAMPLE_RATE = 16000
        private const val MODEL_FOLDER = "models/asr/sherpa-onnx-small-zipformer-ru-2024-09-18"
    }

    private val modelDir = java.io.File(appContext.filesDir, MODEL_FOLDER)
    @Volatile private var recognizer: OfflineRecognizer? = null

    /** Copies the Russian ASR model shipped inside the APK to private storage. */
    @Synchronized
    fun installBundledModel(): Boolean {
        if (isReady()) return true
        val assetRoot = "models/asr/sherpa-onnx-small-zipformer-ru-2024-09-18"
        val names = listOf("encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx", "tokens.txt", "silero_vad.onnx")
        val tempDir = java.io.File(modelDir.parentFile, modelDir.name + ".bundled-install")
        val backupDir = java.io.File(modelDir.parentFile, modelDir.name + ".previous")
        tempDir.deleteRecursively()
        check(tempDir.mkdirs() || tempDir.isDirectory) { "Не удалось подготовить встроенную модель" }
        try {
            for (name in names) {
                appContext.assets.open("$assetRoot/$name").use { input ->
                    java.io.File(tempDir, name).outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(java.io.File(tempDir, "encoder.int8.onnx").length() > 10L * 1024L * 1024L)
            check(java.io.File(tempDir, "decoder.onnx").length() > 500L * 1024L)
            check(java.io.File(tempDir, "joiner.int8.onnx").length() > 100L * 1024L)
            check(java.io.File(tempDir, "tokens.txt").length() > 1000L)
            check(java.io.File(tempDir, "silero_vad.onnx").length() in 100_000L..10_000_000L)
            modelDir.parentFile?.mkdirs()
            backupDir.deleteRecursively()
            if (modelDir.exists()) check(modelDir.renameTo(backupDir)) { "Не удалось сохранить предыдущую модель" }
            if (!tempDir.renameTo(modelDir)) {
                if (backupDir.exists()) backupDir.renameTo(modelDir)
                error("Не удалось установить встроенную русскую модель")
            }
            backupDir.deleteRecursively()
            return isReady()
        } catch (error: Throwable) {
            tempDir.deleteRecursively()
            throw error
        }
    }

    fun isReady(): Boolean =
        java.io.File(modelDir, "encoder.int8.onnx").isFile &&
        java.io.File(modelDir, "decoder.onnx").isFile &&
        java.io.File(modelDir, "joiner.int8.onnx").isFile &&
        java.io.File(modelDir, "tokens.txt").isFile &&
        java.io.File(modelDir, "silero_vad.onnx").isFile

    fun recordSamples(maxDurationMs: Int): FloatArray {
        require(maxDurationMs in 1000..15000) { "Длительность записи должна быть от 1 до 15 секунд" }
        val vadFile = java.io.File(modelDir, "silero_vad.onnx")
        check(vadFile.isFile) { "Модель определения речи не установлена" }

        val vad = Vad(
            config = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = vadFile.absolutePath,
                    threshold = 0.5f,
                    minSilenceDuration = 0.5f,
                    minSpeechDuration = 0.2f,
                    windowSize = 512
                ),
                sampleRate = SAMPLE_RATE,
                numThreads = 1,
                provider = "cpu"
            )
        )

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        require(minBuffer > 0) {
            vad.release()
            "Микрофон не поддерживает нужный формат записи"
        }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer * 2, SAMPLE_RATE / 2)
        )
        require(recorder.state == AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            vad.release()
            "Не удалось открыть микрофон"
        }

        val frameSize = 512
        val maxFrames = (SAMPLE_RATE * maxDurationMs / 1000) / frameSize
        val recorded = FloatArray(maxFrames * frameSize)
        val pcmFrame = ShortArray(frameSize)
        var recordedSamples = 0
        var speechStarted = false
        var trailingSilentFrames = 0

        try {
            recorder.startRecording()
            for (frameIndex in 0 until maxFrames) {
                var frameRead = 0
                while (frameRead < frameSize) {
                    val count = recorder.read(pcmFrame, frameRead, frameSize - frameRead)
                    if (count < 0) error("Ошибка чтения микрофона: $count")
                    if (count > 0) frameRead += count
                }

                val frame = FloatArray(frameSize) { pcmFrame[it] / 32768.0f }
                vad.acceptWaveform(frame)
                if (vad.isSpeechDetected()) {
                    speechStarted = true
                    trailingSilentFrames = 0
                } else if (speechStarted) {
                    trailingSilentFrames += 1
                }
                System.arraycopy(frame, 0, recorded, recordedSamples, frameSize)
                recordedSamples += frameSize

                // Silero handles the initial silence; stop shortly after speech ends.
                if (speechStarted && trailingSilentFrames >= 8) break
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            vad.release()
        }

        require(recordedSamples > 0) { "Микрофон не передал аудиоданные" }
        return recorded.copyOf(recordedSamples)
    }

    @Synchronized
    fun transcribe(samples: FloatArray): String {
        require(samples.isNotEmpty()) { "Нет аудиоданных для распознавания" }
        check(isReady()) { "Русская модель распознавания не установлена" }
        val active = recognizer ?: createRecognizer().also { recognizer = it }
        val stream = active.createStream()
        return try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            active.decode(stream)
            active.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    private fun createRecognizer(): OfflineRecognizer {
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = java.io.File(modelDir, "encoder.int8.onnx").absolutePath,
                    decoder = java.io.File(modelDir, "decoder.onnx").absolutePath,
                    joiner = java.io.File(modelDir, "joiner.int8.onnx").absolutePath
                ),
                tokens = java.io.File(modelDir, "tokens.txt").absolutePath,
                numThreads = 2,
                provider = "cpu",
                modelType = "transducer"
            )
        )
        return OfflineRecognizer(config = config)
    }

    @Synchronized
    fun close() {
        recognizer?.release()
        recognizer = null
    }
}

/**
 * Local Russian Piper TTS through sherpa-onnx. Piper text must first be
 * converted to phoneme codepoints; passing raw text to this VITS model is
 * not sufficient because its dataDir is ignored by sherpa-onnx 2.x.
 */
class SherpaOfflineTts(context: Context) {
    private val appContext = context.applicationContext
    private val modelDir = java.io.File(appContext.filesDir, "models/tts/vits-piper-ru_RU-denis-medium")
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var phonemizerInitialized = false

    fun isReady(): Boolean {
        val voice = java.io.File(modelDir, "ru_RU-denis-medium.onnx")
        val tokens = java.io.File(modelDir, "tokens.txt")
        val modelCard = java.io.File(modelDir, "MODEL_CARD")
        if (!voice.isFile || voice.length() != 63_221_984L || !tokens.isFile || tokens.length() <= 1000L || !modelCard.isFile) {
            return false
        }
        val license = runCatching { modelCard.readText(Charsets.UTF_8) }.getOrDefault("")
        return license.contains("rdh base model", ignoreCase = true) && license.contains("CC0")
    }

    /** Installs the checksum-verified Russian voice shipped as an APK asset. */
    @Synchronized
    fun installBundledModel(): Boolean {
        if (isReady()) return true
        val assetRoot = "models/tts/vits-piper-ru_RU-denis-medium"
        val names = listOf("ru_RU-denis-medium.onnx", "tokens.txt", "MODEL_CARD")
        val tempDir = java.io.File(modelDir.parentFile, modelDir.name + ".bundled-install")
        val backupDir = java.io.File(modelDir.parentFile, modelDir.name + ".previous")
        tempDir.deleteRecursively()
        check(tempDir.mkdirs() || tempDir.isDirectory) { "Не удалось подготовить встроенный русский голос" }
        try {
            for (name in names) {
                appContext.assets.open("$assetRoot/$name").use { input ->
                    java.io.File(tempDir, name).outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(java.io.File(tempDir, "ru_RU-denis-medium.onnx").length() == 63_221_984L) {
                "Встроенная модель русского голоса имеет неверный размер"
            }
            check(java.io.File(tempDir, "tokens.txt").length() > 1000L) { "Не найдены токены русского голоса" }
            val card = java.io.File(tempDir, "MODEL_CARD").readText(Charsets.UTF_8)
            check(card.contains("rdh base model", ignoreCase = true) && card.contains("CC0")) {
                "Не подтверждена лицензия встроенного русского голоса"
            }
            modelDir.parentFile?.mkdirs()
            backupDir.deleteRecursively()
            if (modelDir.exists()) check(modelDir.renameTo(backupDir)) { "Не удалось сохранить предыдущую русскую модель" }
            if (!tempDir.renameTo(modelDir)) {
                if (backupDir.exists()) backupDir.renameTo(modelDir)
                error("Не удалось установить встроенный русский голос")
            }
            backupDir.deleteRecursively()
            return isReady()
        } catch (error: Throwable) {
            tempDir.deleteRecursively()
            throw error
        }
    }

    @Synchronized
    fun speak(text: String, speed: Float = 1.0f, bluetoothCommunication: Boolean = false) {
        if (text.isBlank() || !isReady()) return
        val engine = tts ?: createTts().also { tts = it }
        val voice = engine.lang().ifBlank { "ru-ru" }
        val phonemes = piperPhonemizeText(text, voice)
            ?: error("Не удалось преобразовать русский текст в фонемы")
        val phonemeCodepoints = try {
            Array(phonemes.numSentences) { index -> phonemes.getPhonemes(index) }
        } finally {
            phonemes.close()
        }
        check(phonemeCodepoints.isNotEmpty()) { "Фонемизатор не вернул текст для озвучивания" }
        val generationConfig = GenerationConfig(
            sid = 0,
            speed = speed.coerceIn(0.8f, 1.2f),
            phonemeCodepoints = phonemeCodepoints
        )
        val audio = engine.generateWithConfig(text = "", config = generationConfig)
        val playbackRate = if (bluetoothCommunication) 16000 else audio.sampleRate
        val playbackSamples = if (playbackRate == audio.sampleRate) audio.samples else resample(audio.samples, audio.sampleRate, playbackRate)
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(playbackRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val attributes = AudioAttributes.Builder()
            .setUsage(if (bluetoothCommunication) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val minBufferBytes = AudioTrack.getMinBufferSize(
            playbackRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        check(minBufferBytes > 0) { "Устройство не поддерживает формат аудио для озвучивания" }
        val bufferBytes = maxOf(minBufferBytes, playbackSamples.size * 4)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        activeTrack?.let { previous ->
            runCatching { previous.stop() }
            previous.release()
        }
        activeTrack = track
        try {
            track.play()
            var offset = 0
            while (offset < playbackSamples.size) {
                val written = track.write(
                    playbackSamples,
                    offset,
                    playbackSamples.size - offset,
                    AudioTrack.WRITE_BLOCKING
                )
                if (written < 0) error("Ошибка воспроизведения синтезированной речи: $written")
                if (written == 0) continue
                offset += written
            }
            track.stop()
        } finally {
            track.release()
            if (activeTrack === track) activeTrack = null
        }
    }

    private fun resample(input: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        if (input.isEmpty() || sourceRate == targetRate) return input
        val outputSize = (input.size.toLong() * targetRate / sourceRate).toInt().coerceAtLeast(1)
        return FloatArray(outputSize) { index ->
            val sourcePosition = index.toDouble() * sourceRate / targetRate
            val left = sourcePosition.toInt().coerceIn(0, input.lastIndex)
            val right = (left + 1).coerceAtMost(input.lastIndex)
            val fraction = (sourcePosition - left).toFloat()
            input[left] * (1f - fraction) + input[right] * fraction
        }
    }

    private fun createTts(): OfflineTts {
        if (!phonemizerInitialized) {
            piperPhonemizeInitialize(appContext)
            phonemizerInitialized = true
        }
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = java.io.File(modelDir, "ru_RU-denis-medium.onnx").absolutePath,
                    tokens = java.io.File(modelDir, "tokens.txt").absolutePath
                ),
                numThreads = 1,
                debug = false,
                provider = "cpu"
            ),
            maxNumSentences = 1
        )
        return OfflineTts(config = config)
    }

    @Synchronized
    fun close() {
        activeTrack?.let { track ->
            runCatching { track.stop() }
            track.release()
            activeTrack = null
        }
        tts?.release()
        tts = null
    }
}
