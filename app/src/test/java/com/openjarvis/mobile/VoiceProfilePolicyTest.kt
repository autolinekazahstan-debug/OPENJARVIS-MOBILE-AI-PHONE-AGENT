package com.openjarvis.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceProfilePolicyTest {
    @Test
    fun russianFallsBackToPiperWhenSavedAndroidVoiceIsUnavailable() {
        assertTrue(VoiceProfilePolicy.shouldUsePiperFallback(
            isKazakh = false,
            piperReady = true,
            androidVoiceUnavailable = true
        ))
    }

    @Test
    fun fallbackIsNotSelectedWhenPiperIsMissingOrKazakhIsSelected() {
        assertFalse(VoiceProfilePolicy.shouldUsePiperFallback(false, false, true))
        assertFalse(VoiceProfilePolicy.shouldUsePiperFallback(true, true, true))
        assertFalse(VoiceProfilePolicy.shouldUsePiperFallback(false, true, false))
    }
}
