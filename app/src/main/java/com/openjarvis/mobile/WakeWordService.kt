package com.openjarvis.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-started foreground wake-word loop.
 *
 * This first implementation uses the installed offline Russian ASR + VAD in short
 * windows. A dedicated lightweight KWS model is a later optimization; do not
 * describe this ASR-based detector as a dedicated keyword-spotting engine.
 */
class WakeWordService : Service() {
    companion object {
        const val ACTION_START = "com.openjarvis.mobile.action.START_WAKE"
        const val ACTION_STOP = "com.openjarvis.mobile.action.STOP_WAKE"
        const val EXTRA_COMMAND = "com.openjarvis.mobile.extra.WAKE_COMMAND"
        private const val CHANNEL_ID = "jarvis_wake_word"
        private const val NOTIFICATION_ID = 4102
        private const val WAKE_PHRASE = "джарвис"
    }

    private val running = AtomicBoolean(false)
    @Volatile private var worker: Thread? = null
    private lateinit var asr: SherpaOfflineAsr
    private lateinit var tts: SherpaOfflineTts

    override fun onCreate() {
        super.onCreate()
        asr = SherpaOfflineAsr(applicationContext)
        tts = SherpaOfflineTts(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            if (worker == null) stopSelf()
            return START_NOT_STICKY
        }
        if (!asr.isReady()) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (running.compareAndSet(false, true)) {
            worker = Thread({ listenLoop() }, "JarvisWakeWord").apply {
                isDaemon = true
                start()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("CAR JARVIS VOICE")
            .setContentText("Ожидаю слово «Джарвис»")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun listenLoop() {
        while (running.get()) {
            try {
                val phrase = asr.transcribe(asr.recordSamples(maxDurationMs = 2500))
                val normalized = normalizeForWake(phrase)
                val wakeIndex = normalized.indexOf(WAKE_PHRASE)
                if (wakeIndex < 0) continue

                // Keep a command spoken in the same utterance as the wake phrase.
                var command = normalized.substring(wakeIndex + WAKE_PHRASE.length).trim()
                runCatching { tts.speak("Слушаю") }
                if (command.isBlank()) {
                    command = asr.transcribe(asr.recordSamples(maxDurationMs = 8000))
                }
                if (command.isNotBlank() && running.get()) {
                    val launch = Intent(this, MainActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        putExtra(EXTRA_COMMAND, command)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(launch)
                }
                // Avoid immediately interpreting the assistant's own spoken reply as a wake word.
                Thread.sleep(900)
            } catch (_: InterruptedException) {
                break
            } catch (_: SecurityException) {
                stopListening()
                stopSelf()
                break
            } catch (_: Exception) {
                // Recover from a transient microphone/decoder failure without spinning.
                try { Thread.sleep(700) } catch (_: InterruptedException) { break }
            }
        }
        stopSelf()
    }

    private fun normalizeForWake(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun stopListening() {
        running.set(false)
        worker?.interrupt()
        worker = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CAR JARVIS — голосовое ожидание",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Показывает, что CAR JARVIS ожидает ключевое слово" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopListening()
        runCatching { asr.close() }
        runCatching { tts.close() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
