package com.openjarvis.mobile

import android.content.Context
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class OfflineModelPackage(
    val archiveName: String,
    val archiveRoot: String,
    val releaseTag: String,
    val downloadUrl: String,
    val relativeFolder: String,
    val expectedArchiveBytes: Long,
    val expectedArchiveSha256: String? = null
) {
    RUSSIAN_ASR(
        "sherpa-onnx-small-zipformer-ru-2024-09-18.tar.bz2",
        "sherpa-onnx-small-zipformer-ru-2024-09-18",
        "asr-models",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-small-zipformer-ru-2024-09-18.tar.bz2",
        "models/asr/sherpa-onnx-small-zipformer-ru-2024-09-18",
        109_906_654L
    ),
    RUSSIAN_TTS(
        "vits-piper-ru_RU-denis-medium.tar.bz2",
        "vits-piper-ru_RU-denis-medium",
        "tts-models",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ru_RU-denis-medium.tar.bz2",
        "models/tts/vits-piper-ru_RU-denis-medium",
        67_190_991L,
        "efa4c18e0b5e32b81d1b6df36b9d312831e5d545200e27848ef926a4cd930300"
    )
}

/** Downloads official model archives without accounts/API keys and extracts only allowlisted files. */
class OfflineModelInstaller(context: Context) {
    private val appContext = context.applicationContext

    fun install(
        model: OfflineModelPackage,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): String {
        val archive = File(appContext.cacheDir, model.archiveName + ".part")
        val tempDir = File(appContext.filesDir, "models/.install-${model.name.lowercase()}")
        val targetDir = File(appContext.filesDir, model.relativeFolder)
        val backupDir = File(targetDir.parentFile, targetDir.name + ".previous")
        tempDir.deleteRecursively()
        archive.delete()
        try {
            val expectedArchiveSha256 = model.expectedArchiveSha256
                ?: fetchReleaseAssetSha256(model.releaseTag, model.archiveName)
            val extraSpace = if (model == OfflineModelPackage.RUSSIAN_ASR) 80L else 100L
            val fallbackSpace = if (model == OfflineModelPackage.RUSSIAN_ASR) 350L else 200L
            download(
                model.downloadUrl,
                archive,
                extraSpace * 1024L * 1024L,
                fallbackSpace * 1024L * 1024L,
                model.expectedArchiveBytes,
                onProgress
            )
            require(archive.length() == model.expectedArchiveBytes) {
                "Размер архива ${model.archiveName} не совпадает: получено ${archive.length()} байт, ожидалось ${model.expectedArchiveBytes} байт"
            }
            val actualArchiveSha256 = sha256(archive)
            if (expectedArchiveSha256 != null) require(actualArchiveSha256 == expectedArchiveSha256) {
                "SHA-256 архива ${model.archiveName} не совпадает: получено $actualArchiveSha256, ожидалось $expectedArchiveSha256"
            } else if (model == OfflineModelPackage.RUSSIAN_TTS) {
                error("Для русской модели Denis не задана закреплённая SHA-256")
            }
            extractAllowedFiles(archive, tempDir, model)
            if (model == OfflineModelPackage.RUSSIAN_ASR) installVadModel(tempDir)
            if (model == OfflineModelPackage.RUSSIAN_TTS) verifyCurrentDenisVoice(tempDir)
            validateInstalledFiles(tempDir, model)
            writeManifest(tempDir, archive, actualArchiveSha256, expectedArchiveSha256 != null)
            targetDir.parentFile?.mkdirs()
            backupDir.deleteRecursively()
            if (targetDir.exists() && !targetDir.renameTo(backupDir)) {
                error("Не удалось сохранить предыдущую версию модели")
            }
            if (!tempDir.renameTo(targetDir)) {
                if (backupDir.exists()) backupDir.renameTo(targetDir)
                error("Не удалось установить файлы модели")
            }
            backupDir.deleteRecursively()
            return targetDir.absolutePath
        } catch (error: Throwable) {
            tempDir.deleteRecursively()
            throw error
        } finally {
            archive.delete()
        }
    }

    private fun fetchReleaseAssetSha256(releaseTag: String, assetName: String): String? {
        val address = "https://api.github.com/repos/k2-fsa/sherpa-onnx/releases/tags/$releaseTag"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "OpenJarvis-Mobile/0.1")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val assets = org.json.JSONObject(body).getJSONArray("assets")
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.optString("name") == assetName) {
                    val digest = asset.optString("digest")
                    if (!digest.startsWith("sha256:")) return null
                    val hash = digest.substringAfter(':').lowercase(java.util.Locale.ROOT)
                    require(hash.matches(Regex("[0-9a-f]{64}"))) {
                        "GitHub вернул некорректную контрольную сумму модели"
                    }
                    return hash
                }
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun download(
        address: String,
        destination: File,
        minimumExtraBytes: Long,
        fallbackFreeSpaceBytes: Long,
        maxDownloadBytes: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "OpenJarvis-Mobile/0.1")
        }
        try {
            connection.connect()
            require(connection.responseCode in 200..299) {
                "Сервер моделей вернул HTTP ${connection.responseCode}"
            }
            val total = connection.contentLengthLong
            require(total <= 0L || total <= maxDownloadBytes) {
                "Размер файла превышает установленный предел загрузки"
            }
            val requiredSpace = if (total > 0L) total + minimumExtraBytes else fallbackFreeSpaceBytes
            require(appContext.filesDir.usableSpace >= requiredSpace) {
                "Недостаточно свободной памяти для загрузки и установки модели. Освободи место и повтори."
            }
            FileOutputStream(destination).use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        downloaded += count
                        require(downloaded <= maxDownloadBytes) {
                            "Загрузка превысила установленный предел размера"
                        }
                        output.write(buffer, 0, count)
                        onProgress(downloaded, total)
                    }
                    output.fd.sync()
                    if (total > 0) require(downloaded == total) {
                        "Загрузка завершилась не полностью"
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractAllowedFiles(archive: File, destination: File, model: OfflineModelPackage) {
        destination.mkdirs()
        var extractedBytes = 0L
        val rootCanonical = destination.canonicalFile
        BufferedInputStream(archive.inputStream()).use { buffered ->
            BZip2CompressorInputStream(buffered, true).use { bzip ->
                TarArchiveInputStream(bzip).use { tar ->
                    var entry = tar.nextTarEntry
                    val buffer = ByteArray(32 * 1024)
                    while (entry != null) {
                        require(!entry.isSymbolicLink && !entry.isLink) {
                            "Символические ссылки в архиве модели запрещены"
                        }
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        val root = normalizedName.substringBefore('/')
                        require(root == model.archiveRoot) { "В архиве обнаружен неожиданный корневой каталог" }
                        val relative = normalizedName.substringAfter('/', "")
                        if (relative.isNotBlank() && isAllowed(relative, model)) {
                            val outputFile = File(destination, relative)
                            val canonical = outputFile.canonicalFile
                            require(canonical.path.startsWith(rootCanonical.path + File.separator)) {
                                "Недопустимый путь в архиве модели"
                            }
                            if (entry.isDirectory) {
                                outputFile.mkdirs()
                            } else {
                                outputFile.parentFile?.mkdirs()
                                FileOutputStream(outputFile).use { output ->
                                    while (true) {
                                        val count = tar.read(buffer)
                                        if (count < 0) break
                                        extractedBytes += count
                                        require(extractedBytes <= 300L * 1024L * 1024L) {
                                            "Архив модели превышает допустимый размер"
                                        }
                                        output.write(buffer, 0, count)
                                    }
                                    output.fd.sync()
                                }
                            }
                        } else if (!entry.isDirectory) {
                            while (tar.read(buffer) >= 0) { /* skip non-allowlisted entry */ }
                        }
                        entry = tar.nextTarEntry
                    }
                }
            }
        }
    }

    private fun isAllowed(path: String, model: OfflineModelPackage): Boolean = when (model) {
        OfflineModelPackage.RUSSIAN_ASR -> path in setOf(
            "encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx", "tokens.txt", "bpe.model"
        )
        OfflineModelPackage.RUSSIAN_TTS ->
            path == "ru_RU-denis-medium.onnx" ||
            path == "tokens.txt" ||
            path == "README.md" ||
            path == "MODEL_CARD"
    }

    private fun installVadModel(directory: File) {
        val name = "silero_vad.onnx"
        val destination = File(directory, name)
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$name"
        val expectedSha256 = fetchReleaseAssetSha256("asr-models", name)
        download(url, destination, 10L * 1024L * 1024L, 30L * 1024L * 1024L, 643_854L) { _, _ -> }
        require(destination.length() == 643_854L) {
            "Файл VAD имеет неожиданный размер"
        }
        if (expectedSha256 != null) require(sha256(destination) == expectedSha256) {
            "Контрольная сумма модели VAD не совпадает с GitHub"
        }
    }

    private fun validateInstalledFiles(directory: File, model: OfflineModelPackage) {
        when (model) {
            OfflineModelPackage.RUSSIAN_ASR -> {
                require(File(directory, "encoder.int8.onnx").length() > 10L * 1024L * 1024L)
                require(File(directory, "decoder.onnx").length() > 500L * 1024L)
                require(File(directory, "joiner.int8.onnx").length() > 100L * 1024L)
                require(File(directory, "tokens.txt").length() > 1000L)
                require(File(directory, "silero_vad.onnx").length() in 100_000L..10_000_000L)
            }
            OfflineModelPackage.RUSSIAN_TTS -> {
                require(File(directory, "ru_RU-denis-medium.onnx").length() == 63_221_984L)
                require(md5(File(directory, "ru_RU-denis-medium.onnx")) == "0fdddcfaf23c01e9804bab8004e7d725")
                require(File(directory, "MODEL_CARD").readText().contains("rdh base model", ignoreCase = true))
                require(File(directory, "MODEL_CARD").readText().contains("CC0"))
                require(File(directory, "tokens.txt").length() > 1000L)
            }
        }
    }

    private fun verifyCurrentDenisVoice(directory: File) {
        // The Sherpa archive contains an older Denis ONNX file. Replace it with
        // the exact CC0 retrained voice from this pinned Piper revision so that
        // model weights and license card always come from the same source.
        val revision = "cf910fb59f1d79ab3b625a63993a108751c6c25d"
        val base = "https://huggingface.co/rhasspy/piper-voices/resolve/$revision/ru/ru_RU/denis/medium"
        val voiceFile = File(directory, "ru_RU-denis-medium.onnx")
        val downloadedVoice = File(directory, "ru_RU-denis-medium.onnx.download")
        downloadedVoice.delete()
        download(
            "$base/ru_RU-denis-medium.onnx",
            downloadedVoice,
            12L * 1024L * 1024L,
            100L * 1024L * 1024L,
            70L * 1024L * 1024L
        ) { _, _ -> }
        require(downloadedVoice.length() == 63_221_984L) {
            "Размер файла русской модели Denis не совпадает: получено ${downloadedVoice.length()} байт, ожидалось 63221984 байт"
        }
        require(md5(downloadedVoice) == "0fdddcfaf23c01e9804bab8004e7d725") {
            "Контрольная сумма русской модели голоса Denis не совпадает с закреплённой версией"
        }
        require(voiceFile.delete() && downloadedVoice.renameTo(voiceFile)) {
            "Не удалось заменить устаревшую русскую модель голоса Denis"
        }

        downloadSmallFile("$base/MODEL_CARD", File(directory, "MODEL_CARD"), maxBytes = 4096L)
        val cardFile = File(directory, "MODEL_CARD")
        require(cardFile.length() == 418L && md5(cardFile) == "73e83feade9efaf4a342c62c0d84cae0") {
            "Карточка лицензии Denis не совпадает с закреплённой версией"
        }
        val card = cardFile.readText(Charsets.UTF_8)
        require(card.contains("rdh base model", ignoreCase = true) && card.contains("CC0")) {
            "У модели голоса не подтверждено происхождение CC0"
        }
    }

    private fun downloadSmallFile(address: String, destination: File, maxBytes: Long) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "OpenJarvis-Mobile/0.1")
        }
        try {
            connection.connect()
            require(connection.responseCode in 200..299) {
                "Не удалось проверить карточку лицензии голоса (HTTP ${connection.responseCode})"
            }
            require(connection.contentLengthLong in 1..maxBytes) {
                "Карточка лицензии голоса имеет неожиданный размер"
            }
            destination.outputStream().use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    var copied = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        require(copied <= maxBytes) { "Карточка лицензии голоса превысила допустимый размер" }
                        output.write(buffer, 0, count)
                    }
                    require(copied == connection.contentLengthLong) { "Карточка лицензии голоса загружена не полностью" }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun md5(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun writeManifest(directory: File, archive: File, verifiedSha256: String, upstreamVerified: Boolean) {
        File(directory, "INSTALL_MANIFEST.txt").writeText(
            "archive=${archive.name}\nsize=${archive.length()}\nsha256=$verifiedSha256\nupstream_sha256_verified=$upstreamVerified\n",
            Charsets.UTF_8
        )
    }
}
