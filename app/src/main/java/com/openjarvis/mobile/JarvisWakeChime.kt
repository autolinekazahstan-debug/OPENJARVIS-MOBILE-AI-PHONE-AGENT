package com.openjarvis.mobile

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Locally generated, original two-pulse wake acknowledgement.
 * Two distinct short beeps make it clear that Jarvis has heard the wake word.
 * Playback is asynchronous so the microphone/session worker is not blocked.
 */
object JarvisWakeChime {
    fun play(context: Context, respectPreference: Boolean = true, bluetoothCommunication: Boolean = false, onComplete: (() -> Unit)? = null) {
        val prefs = context.getSharedPreferences("car_jarvis_settings", Context.MODE_PRIVATE)
        if (respectPreference && !prefs.getBoolean("wake_chime_enabled", true)) {
            onComplete?.invoke()
            return
        }
        val volume = WakeChimeVolumePolicy.normalize(prefs.getFloat("wake_chime_volume", 0.7f))

        val sampleRate = 22050
        val beepDurationSeconds = 0.105
        val gapSeconds = 0.075
        val secondBeepStart = beepDurationSeconds + gapSeconds
        val totalDurationSeconds = secondBeepStart + beepDurationSeconds + 0.045
        val samples = ShortArray((sampleRate * totalDurationSeconds).toInt())
        for (i in samples.indices) {
            val time = i.toDouble() / sampleRate
            val inFirstBeep = time >= 0.0 && time < beepDurationSeconds
            val inSecondBeep = time >= secondBeepStart && time < secondBeepStart + beepDurationSeconds
            if (!inFirstBeep && !inSecondBeep) continue
            val localTime = if (inFirstBeep) time else time - secondBeepStart
            val fadeIn = (localTime / 0.009).coerceIn(0.0, 1.0)
            val fadeOut = ((beepDurationSeconds - localTime) / 0.025).coerceIn(0.0, 1.0)
            val envelope = minOf(fadeIn, fadeOut)
            val frequency = if (inFirstBeep) 740.0 else 880.0
            samples[i] = (kotlin.math.sin(2.0 * Math.PI * frequency * localTime) *
                Short.MAX_VALUE * 0.24 * volume * envelope).toInt().toShort()
        }

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()

        val callbackThread = HandlerThread("JarvisWakeChime").apply { start() }
        val callbackHandler = Handler(callbackThread.looper)
        var completed = false
        fun finish() {
            if (completed) return
            completed = true
            runCatching { track.stop() }
            track.release()
            callbackThread.quitSafely()
            onComplete?.invoke()
        }

        try {
            val written = track.write(samples, 0, samples.size)
            check(written == samples.size) { "Не удалось подготовить сигнал пробуждения: $written" }
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(player: AudioTrack) = finish()
                override fun onPeriodicNotification(player: AudioTrack) = Unit
            }, callbackHandler)
            check(track.setNotificationMarkerPosition(samples.size) == AudioTrack.SUCCESS) {
                "Не удалось установить маркер завершения сигнала"
            }
            track.play()
        } catch (error: Throwable) {
            finish()
            throw error
        }
    }
}


internal object WakeChimeVolumePolicy {
    fun normalize(value: Float): Float =
        if (value.isFinite()) value.coerceIn(0.0f, 1.0f) else 0.7f
}
