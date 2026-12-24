package com.openjarvis.mobile

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File

/**
 * Bundled Kazakh Piper voice using sherpa-onnx's native text frontend.
 * No Android language pack, network access, or phonemizer download is required.
 */
class SherpaKazakhOfflineTts(context: Context) {
    private val appContext = context.applicationContext
    private val modelDir = File(appContext.filesDir, "models/tts/vits-piper-kk_KZ-iseke-x_low")

    @Volatile private var engine: OfflineTts? = null
    @Volatile private var activeTrack: AudioTrack? = null

    fun isReady(): Boolean {
        val model = File(modelDir, "kk_KZ-iseke-x_low.onnx")
        val tokens = File(modelDir, "tokens.txt")
        val phonemeData = File(modelDir, "espeak-ng-data")
        return model.isFile && model.length() > 20L * 1024L * 1024L &&
            tokens.isFile && tokens.length() > 0L && phonemeData.isDirectory
    }

    @Synchronized
    fun installBundledModel(): Boolean {
        if (isReady()) return true
        val assetRoot = "models/tts/vits-piper-kk_KZ-iseke-x_low"
        val tempDir = File(modelDir.parentFile, modelDir.name + ".bundled-install")
        val backupDir = File(modelDir.parentFile, modelDir.name + ".previous")
        tempDir.deleteRecursively()
        check(tempDir.mkdirs() || tempDir.isDirectory) { "Не удалось подготовить казахскую модель голоса" }
        try {
            copyAssetTree(assetRoot, tempDir)
            check(File(tempDir, "kk_KZ-iseke-x_low.onnx").length() > 20L * 1024L * 1024L) {
                "Встроенная казахская модель голоса отсутствует или повреждена"
            }
            check(File(tempDir, "tokens.txt").isFile && File(tempDir, "tokens.txt").length() > 0L) { "Не найдены токены казахского голоса" }
            check(File(tempDir, "espeak-ng-data").isDirectory) { "Не найдены фонетические данные казахского голоса" }

            modelDir.parentFile?.mkdirs()
            backupDir.deleteRecursively()
            if (modelDir.exists()) check(modelDir.renameTo(backupDir)) { "Не удалось сохранить предыдущую казахскую модель" }
            if (!tempDir.renameTo(modelDir)) {
                if (backupDir.exists()) backupDir.renameTo(modelDir)
                error("Не удалось установить встроенную казахскую модель")
            }
            backupDir.deleteRecursively()
            return isReady()
        } catch (error: Throwable) {
            tempDir.deleteRecursively()
            throw error
        }
    }

    private fun copyAssetTree(assetPath: String, destination: File) {
        val children = appContext.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            destination.parentFile?.mkdirs()
            appContext.assets.open(assetPath).use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }
        check(destination.mkdirs() || destination.isDirectory) { "Не удалось создать папку файлов голоса" }
        children.forEach { child -> copyAssetTree("$assetPath/$child", File(destination, child)) }
    }

    @Synchronized
    fun speak(text: String, speed: Float = 1.0f, bluetoothCommunication: Boolean = false) {
        if (text.isBlank()) return
        check(isReady()) { "Казахская офлайн-модель голоса не установлена" }
        val active = engine ?: createEngine().also { engine = it }
        val audio = active.generateWithConfig(
            text = text,
            config = GenerationConfig(sid = 0, speed = speed.coerceIn(0.8f, 1.2f))
        )
        val sampleRate = audio.sampleRate
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val attributes = AudioAttributes.Builder()
            .setUsage(
                if (bluetoothCommunication) AudioAttributes.USAGE_VOICE_COMMUNICATION
                else AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
            )
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val minBufferBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        check(minBufferBytes > 0) { "Устройство не поддерживает формат казахской озвучки" }
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBufferBytes, audio.samples.size * 4))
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
            while (offset < audio.samples.size) {
                val written = track.write(
                    audio.samples,
                    offset,
                    audio.samples.size - offset,
                    AudioTrack.WRITE_BLOCKING
                )
                if (written < 0) error("Ошибка воспроизведения казахской речи: $written")
                if (written > 0) offset += written
            }
            track.stop()
        } finally {
            track.release()
            if (activeTrack === track) activeTrack = null
        }
    }

    private fun createEngine(): OfflineTts {
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(modelDir, "kk_KZ-iseke-x_low.onnx").absolutePath,
                    tokens = File(modelDir, "tokens.txt").absolutePath,
                    dataDir = File(modelDir, "espeak-ng-data").absolutePath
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
        engine?.release()
        engine = null
    }
}
