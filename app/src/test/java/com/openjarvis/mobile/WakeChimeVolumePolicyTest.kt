package com.openjarvis.mobile

import android.media.AudioAttributes
import org.junit.Assert.assertEquals
import org.junit.Test

class WakeChimeVolumePolicyTest {
    @Test
    fun volumeIsClampedToSupportedRange() {
        assertEquals(0.0f, WakeChimeVolumePolicy.normalize(-0.5f), 0.0001f)
        assertEquals(1.0f, WakeChimeVolumePolicy.normalize(1.5f), 0.0001f)
        assertEquals(0.42f, WakeChimeVolumePolicy.normalize(0.42f), 0.0001f)
    }

    @Test
    fun invalidVolumeFallsBackToSafeDefault() {
        assertEquals(0.7f, WakeChimeVolumePolicy.normalize(Float.NaN), 0.0001f)
        assertEquals(0.7f, WakeChimeVolumePolicy.normalize(Float.POSITIVE_INFINITY), 0.0001f)
    }
}

class WakeChimeAudioPolicyTest {
    @Test
    fun bluetoothAcknowledgementUsesCommunicationUsage() {
        assertEquals(AudioAttributes.USAGE_VOICE_COMMUNICATION, WakeChimeAudioPolicy.usage(true))
    }

    @Test
    fun normalAcknowledgementDoesNotLookLikeMediaPlayback() {
        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, WakeChimeAudioPolicy.usage(false))
    }
}
