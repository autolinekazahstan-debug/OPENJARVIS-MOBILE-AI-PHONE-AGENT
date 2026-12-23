package com.openjarvis.mobile

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAudioDevicePolicyTest {
    @Test
    fun handsFreeAndBleHeadsetsAreCommunicationEndpoints() {
        assertTrue(BluetoothAudioDevicePolicy.isCommunicationHeadset(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertTrue(BluetoothAudioDevicePolicy.isCommunicationHeadset(AudioDeviceInfo.TYPE_BLE_HEADSET))
    }

    @Test
    fun a2dpPlaybackOnlyDeviceIsNotMistakenForAMicrophone() {
        assertFalse(BluetoothAudioDevicePolicy.isCommunicationHeadset(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
    }

    @Test
    fun builtInAndWiredAudioDevicesAreNotClassifiedAsBluetoothHeadsets() {
        assertFalse(BluetoothAudioDevicePolicy.isCommunicationHeadset(AudioDeviceInfo.TYPE_BUILTIN_MIC))
        assertFalse(BluetoothAudioDevicePolicy.isCommunicationHeadset(AudioDeviceInfo.TYPE_WIRED_HEADSET))
    }
}
