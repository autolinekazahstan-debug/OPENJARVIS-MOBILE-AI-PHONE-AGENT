package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandRouterTest {
    @Test
    fun televisionAndCinemaPhrasesResolveToTheirApps() {
        assertEquals(VoiceCommandAction.TV_ON, VoiceCommandRouter.resolve("включить телевидение"))
        assertEquals(VoiceCommandAction.TV_ON, VoiceCommandRouter.resolve("открыть телевизор"))
        assertEquals(VoiceCommandAction.TV_ON, VoiceCommandRouter.resolve("включить каналы"))
        assertEquals(VoiceCommandAction.MOVIES_ON, VoiceCommandRouter.resolve("включить кино"))
        assertEquals(VoiceCommandAction.MOVIES_ON, VoiceCommandRouter.resolve("открыть кино"))
    }

    @Test
    fun musicPlayerPhrasesResolveToMusicApp() {
        listOf(
            "включить музыку",
            "включи музыку",
            "открой музыку",
            "включить музыкальный плеер",
            "включи музыкальный плеер",
            "открой музыкальный плеер",
            "запусти музыкальный плеер",
            "музыкальный плеер"
        ).forEach { phrase ->
            assertEquals(phrase, VoiceCommandAction.MUSIC_ON, VoiceCommandRouter.resolve(phrase))
        }
    }

    @Test
    fun nextSongPhraseResolvesToMediaNext() {
        assertEquals(VoiceCommandAction.NEXT_TRACK, VoiceCommandRouter.resolve("следующая песня"))
    }
}
