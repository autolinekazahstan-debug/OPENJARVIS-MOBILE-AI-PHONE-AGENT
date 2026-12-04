package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandNormalizerTest {
    @Test fun previousAndNextTrackAreDistinctActions() {
        assertEquals(VoiceCommandAction.PREVIOUS_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Предыдущая песня")))
        assertEquals(VoiceCommandAction.NEXT_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Следующая песня")))
    }

    @Test fun pauseAndResumeResolveToMediaActions() {
        listOf("Пауза", "Поставь на паузу", "Поставь музыку на паузу").forEach {
            assertEquals(VoiceCommandAction.MUSIC_OFF, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
        listOf("Продолжай", "Продолжить", "Сними с паузы").forEach {
            assertEquals(VoiceCommandAction.PLAY, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
    }

    @Test fun maximumAndMinimumVolumeResolve() {
        listOf("Максимальная громкость", "Громкость на максимум").forEach {
            assertEquals(VoiceCommandAction.VOLUME_MAX, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
        listOf("Минимальная громкость", "Громкость на минимум").forEach {
            assertEquals(VoiceCommandAction.VOLUME_MIN, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
    }

    @Test fun allRouterEntriesAreUniqueAndReachable() {
        assertTrue(VoiceCommandRouter.supportedCommands().isNotEmpty())
        VoiceCommandRouter.supportedCommands().forEach { command ->
            assertEquals(command, VoiceCommandNormalizer.normalize(command))
            assertTrue(VoiceCommandRouter.resolve(command) != null)
        }
    }

    @Test fun wakeWordPrefixesAreRemovedBeforeCommandResolution() {
        assertEquals("следующая песня", VoiceCommandNormalizer.normalize("Братуха, следующая песня"))
        assertEquals("следующая песня", VoiceCommandNormalizer.normalize("Джарвис, следующая песня"))
    }

    @Test fun unknownCommandDoesNotInventAnAction() {
        val unknown = VoiceCommandNormalizer.normalize("Открой калькулятор")
        assertEquals("открой калькулятор", unknown)
        assertNull(VoiceCommandRouter.resolve(unknown))
    }

    @Test fun televisionAndMovieAliasesRemainSupported() {
        assertEquals(VoiceCommandAction.TV_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Открой OTTPlayer")))
        assertEquals(VoiceCommandAction.MOVIES_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Открой Zona")))
    }
}
