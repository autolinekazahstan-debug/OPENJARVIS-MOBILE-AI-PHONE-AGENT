package com.openjarvis.mobile

/** Keeps voice fallback decisions deterministic and independently testable. */
internal object VoiceProfilePolicy {
    fun shouldUsePiperFallback(
        isKazakh: Boolean,
        piperReady: Boolean,
        androidVoiceUnavailable: Boolean
    ): Boolean = !isKazakh && piperReady && androidVoiceUnavailable
}
