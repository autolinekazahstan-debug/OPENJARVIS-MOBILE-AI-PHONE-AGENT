package com.openjarvis.mobile

import java.util.Locale

data class WakeWordMatch(val detected: Boolean, val command: String)

/** Parses a wake phrase and preserves any command spoken in the same utterance. */
object WakeWordParser {
    private const val WAKE_WORD = "джарвис"

    fun parse(transcript: String): WakeWordMatch {
        val normalized = transcript.lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        val index = normalized.indexOf(WAKE_WORD)
        if (index < 0) return WakeWordMatch(detected = false, command = "")
        return WakeWordMatch(
            detected = true,
            command = normalized.substring(index + WAKE_WORD.length).trim()
        )
    }
}
