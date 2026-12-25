package com.openjarvis.mobile

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Routes communication audio to a real Bluetooth HFP/BLE endpoint when Android exposes one.
 * A2DP playback-only devices are never treated as microphones. Disconnects release the route.
 */
class BluetoothAudioRouter(
    context: Context,
    private val onRouteChanged: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var callback: AudioDeviceCallback? = null
    private var playbackCallback: AudioManager.AudioPlaybackCallback? = null
    private var originalMode: Int = AudioManager.MODE_NORMAL
    @Volatile private var started = false
    @Volatile private var bluetoothRouteRequested = false
    @Volatile private var initialRouteWaitConsumed = false
    private val legacyWaitInProgress = AtomicBoolean(false)
    private val legacyPlaybackPoll = object : Runnable {
        override fun run() {
            if (!started) return
            refreshRoute()
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    fun start() {
        if (started) return
        started = true
        originalMode = audioManager.mode
        val deviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshRoute()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refreshRoute()
        }
        callback = deviceCallback
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mediaCallback = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>) {
                    refreshRoute()
                }
            }
            playbackCallback = mediaCallback
            audioManager.registerAudioPlaybackCallback(mediaCallback, mainHandler)
        }
        refreshRoute()
        // Android 7.x has no AudioPlaybackCallback; poll the legacy music-active state.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            mainHandler.postDelayed(legacyPlaybackPoll, 1_000L)
        }
    }

    @Suppress("DEPRECATION")
    private fun refreshRoute() {
        if (!started) return
        // Classic Bluetooth cannot keep A2DP stereo output and HFP microphone active
        // at the same time. Prefer stereo music while a media session is playing;
        // capture commands from the phone mic until playback stops.
        if (BluetoothAudioDevicePolicy.shouldPreserveA2dpStereo(isMediaPlaybackActive(), hasA2dpOutput())) {
            releaseBluetoothCommunicationRoute()
            publishRoute("Стерео Bluetooth · во время музыки использую микрофон телефона")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val headset = audioManager.availableCommunicationDevices.firstOrNull {
                BluetoothAudioDevicePolicy.isCommunicationHeadset(it.type)
            }
            if (headset == null) {
                if (bluetoothRouteRequested) runCatching { audioManager.clearCommunicationDevice() }
                bluetoothRouteRequested = false
                restoreModeIfOwned()
                publishRoute("Микрофон телефона · Bluetooth-гарнитура не выбрана")
                return
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            val selected = runCatching { audioManager.setCommunicationDevice(headset) }.getOrDefault(false)
            bluetoothRouteRequested = selected
            if (!selected) restoreModeIfOwned()
            publishRoute(
                if (selected) "Bluetooth-гарнитура · " + headset.productName
                else "Bluetooth обнаружен, но маршрут не принят · резервный микрофон телефона"
            )
            return
        }

        val hasScoEndpoint = audioManager.getDevices(
            AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS
        ).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        if (!hasScoEndpoint) {
            if (bluetoothRouteRequested) runCatching { audioManager.stopBluetoothSco() }
            bluetoothRouteRequested = false
            restoreModeIfOwned()
            publishRoute("Микрофон телефона · Bluetooth-микрофон недоступен")
            return
        }
        if (bluetoothRouteRequested) {
            val active = audioManager.isBluetoothScoOn
            publishRoute(
                if (active) "Bluetooth-гарнитура · микрофон HFP активен"
                else "Bluetooth-гарнитура обнаружена · подключаю микрофон HFP"
            )
            if (!active && initialRouteWaitConsumed) startLegacyScoWait()
            return
        }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        runCatching { audioManager.startBluetoothSco() }
        bluetoothRouteRequested = true
        publishRoute("Bluetooth-гарнитура обнаружена · подключаю микрофон HFP")
        if (initialRouteWaitConsumed) startLegacyScoWait()
    }

    private fun startLegacyScoWait() {
        if (legacyWaitInProgress.get()) return
        Thread({ awaitLegacySco() }, "JarvisBluetoothScoWait").start()
    }

    fun awaitLegacySco(timeoutMs: Long = 5_000L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) initialRouteWaitConsumed = true
        if (!bluetoothRouteRequested) return false

        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            while (started && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (isBluetoothRouteActive()) return true
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            if (started && !isBluetoothRouteActive()) {
                publishRoute("Bluetooth-маршрут не активировался · использую микрофон телефона")
                runCatching { audioManager.clearCommunicationDevice() }
                bluetoothRouteRequested = false
                restoreModeIfOwned()
            }
            return false
        }

        if (!legacyWaitInProgress.compareAndSet(false, true)) return audioManager.isBluetoothScoOn
        try {
            while (started && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (audioManager.isBluetoothScoOn) {
                    publishRoute("Bluetooth-гарнитура · микрофон HFP активен")
                    return true
                }
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            if (started && !audioManager.isBluetoothScoOn) {
                publishRoute("Bluetooth-микрофон не ответил · использую микрофон телефона")
                runCatching { audioManager.stopBluetoothSco() }
                bluetoothRouteRequested = false
                restoreModeIfOwned()
            }
            return false
        } finally {
            legacyWaitInProgress.set(false)
        }
    }

    private fun isMediaPlaybackActive(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return audioManager.isMusicActive
        return runCatching {
            audioManager.activePlaybackConfigurations.any {
                it.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA
            }
        }.getOrDefault(false)
    }

    private fun hasA2dpOutput(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        }

    @Suppress("DEPRECATION")
    private fun releaseBluetoothCommunicationRoute() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (bluetoothRouteRequested) runCatching { audioManager.clearCommunicationDevice() }
        } else if (bluetoothRouteRequested) {
            runCatching { audioManager.stopBluetoothSco() }
        }
        bluetoothRouteRequested = false
        restoreModeIfOwned()
    }

    private fun publishRoute(message: String) {
        onRouteChanged(message)
    }

    fun isMediaPlaybackActiveNow(): Boolean = isMediaPlaybackActive()

    fun hasBluetoothHeadsetInput(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }

    /** Returns the actual input endpoint when Android exposes a Bluetooth headset mic. */
    fun preferredBluetoothInput(): AudioDeviceInfo? {
        if (!isBluetoothRouteActive()) return null
        val inputTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
        } else {
            setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        }
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.type in inputTypes }
    }

    fun isBluetoothRouteActive(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.communicationDevice?.type in setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET
            )
        } else audioManager.isBluetoothScoOn

    fun currentRouteDescription(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.communicationDevice?.let { device ->
                if (BluetoothAudioDevicePolicy.isCommunicationHeadset(device.type)) {
                    "Bluetooth-гарнитура · " + device.productName
                } else "Микрофон телефона"
            } ?: "Микрофон телефона"
        } else if (audioManager.isBluetoothScoOn) {
            "Bluetooth-гарнитура · микрофон HFP активен"
        } else "Микрофон телефона"

    @Suppress("DEPRECATION")
    fun stop() {
        if (!started) return
        started = false
        mainHandler.removeCallbacks(legacyPlaybackPoll)
        callback?.let { runCatching { audioManager.unregisterAudioDeviceCallback(it) } }
        callback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            playbackCallback?.let { runCatching { audioManager.unregisterAudioPlaybackCallback(it) } }
        }
        playbackCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (bluetoothRouteRequested) runCatching { audioManager.clearCommunicationDevice() }
        } else if (bluetoothRouteRequested) {
            runCatching { audioManager.stopBluetoothSco() }
        }
        bluetoothRouteRequested = false
        restoreModeIfOwned()
    }

    private fun restoreModeIfOwned() {
        if (audioManager.mode == AudioManager.MODE_IN_COMMUNICATION) {
            audioManager.mode = originalMode
        }
    }
}

/** Keeps A2DP output-only devices out of microphone selection. */
internal object BluetoothAudioDevicePolicy {
    fun shouldPreserveA2dpStereo(mediaPlaybackActive: Boolean, a2dpOutputAvailable: Boolean): Boolean =
        mediaPlaybackActive && a2dpOutputAvailable

    fun isCommunicationHeadset(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_BLE_HEADSET
}
