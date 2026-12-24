package com.openjarvis.mobile

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Locally generated, original two-tone wake acknowledgement.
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

        val sampleRate = if (bluetoothCommunication) 16000 else 22050
        val durationMs = 260
        val samples = ShortArray(sampleRate * durationMs / 1000)
        for (i in samples.indices) {
            val time = i.toDouble() / sampleRate
            val frequency = if (time < 0.115) 660.0 else 880.0
            val localTime = if (time < 0.115) time else time - 0.115
            val fadeIn = (localTime / 0.012).coerceIn(0.0, 1.0)
            val fadeOut = ((durationMs / 1000.0 - time) / 0.035).coerceIn(0.0, 1.0)
            val envelope = minOf(fadeIn, fadeOut)
            samples[i] = (kotlin.math.sin(2.0 * Math.PI * frequency * time) *
                Short.MAX_VALUE * 0.22 * volume * envelope).toInt().toShort()
        }

        val attributes = AudioAttributes.Builder()
            .setUsage(if (bluetoothCommunication) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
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

        var completed = false
        fun finish() {
            if (completed) return
            completed = true
            runCatching { track.stop() }
            track.release()
            onComplete?.invoke()
        }

        try {
            val written = track.write(samples, 0, samples.size)
            check(written == samples.size) { "Не удалось подготовить сигнал пробуждения: $written" }
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(player: AudioTrack) = finish()
                override fun onPeriodicNotification(player: AudioTrack) = Unit
            })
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
