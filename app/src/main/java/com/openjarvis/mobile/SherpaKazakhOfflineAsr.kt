package com.openjarvis.mobile

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

/**
 * Offline Kazakh ASR using the multilingual Whisper-tiny ONNX model.
 * The language is fixed to Kazakh so short assistant commands are decoded consistently.
 */
class SherpaKazakhOfflineAsr(context: Context) {
    companion object {
        private const val SAMPLE_RATE = 16000
        private const val ASSET_ROOT = "models/asr/sherpa-onnx-whisper-tiny-kk"
    }

    private val appContext = context.applicationContext
    private val modelDir = File(appContext.filesDir, ASSET_ROOT)
    @Volatile private var recognizer: OfflineRecognizer? = null

    fun isReady(): Boolean =
        File(modelDir, "tiny-encoder.int8.onnx").isFile &&
            File(modelDir, "tiny-decoder.int8.onnx").isFile &&
            File(modelDir, "tiny-tokens.txt").isFile

    @Synchronized
    fun installBundledModel(): Boolean {
        if (isReady()) return true
        val tempDir = File(modelDir.parentFile, modelDir.name + ".installing")
        val backupDir = File(modelDir.parentFile, modelDir.name + ".previous")
        tempDir.deleteRecursively()
        check(tempDir.mkdirs() || tempDir.isDirectory) { "Не удалось подготовить казахскую ASR-модель" }
        try {
            listOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt").forEach { name ->
                appContext.assets.open("$ASSET_ROOT/$name").use { input ->
                    File(tempDir, name).outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(File(tempDir, "tiny-encoder.int8.onnx").length() > 5L * 1024L * 1024L)
            check(File(tempDir, "tiny-decoder.int8.onnx").length() > 20L * 1024L * 1024L)
            check(File(tempDir, "tiny-tokens.txt").length() > 100_000L)
            modelDir.parentFile?.mkdirs()
            backupDir.deleteRecursively()
            if (modelDir.exists()) check(modelDir.renameTo(backupDir)) { "Не удалось сохранить предыдущую казахскую ASR-модель" }
            if (!tempDir.renameTo(modelDir)) {
                if (backupDir.exists()) backupDir.renameTo(modelDir)
                error("Не удалось установить казахскую ASR-модель")
            }
            backupDir.deleteRecursively()
            return isReady()
        } catch (error: Throwable) {
            tempDir.deleteRecursively()
            throw error
        }
    }

    @Synchronized
    fun transcribe(samples: FloatArray): String {
        require(samples.isNotEmpty()) { "Нет аудиоданных для казахского распознавания" }
        check(isReady()) { "Казахская модель распознавания не установлена" }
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
                whisper = OfflineWhisperModelConfig(
                    encoder = File(modelDir, "tiny-encoder.int8.onnx").absolutePath,
                    decoder = File(modelDir, "tiny-decoder.int8.onnx").absolutePath,
                    language = "kk",
                    task = "transcribe"
                ),
                tokens = File(modelDir, "tiny-tokens.txt").absolutePath,
                numThreads = 2,
                provider = "cpu",
                modelType = "whisper"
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
