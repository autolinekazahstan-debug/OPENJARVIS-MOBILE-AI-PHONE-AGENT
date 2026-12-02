package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandNormalizerTest {
    @Test
    fun allApprovedCommandsAreRecognized() {
        val commands = listOf(
            "Включить радио", "Включить Bluetooth музыку", "Включить телефон",
            "Включить навигатор", "Выключить радио", "Выключить Bluetooth музыку",
            "Выключить телефон", "Выключить навигатор", "Включить YouTube",
            "Выключить YouTube", "Главный экран", "Разделение экрана",
            "Предыдущая песня", "Следующая песня", "Увеличить громкость",
            "Уменьшить громкость", "Воспроизвести", "Остановить воспроизведение",
            "Выключить экран", "Включить экран", "Включить камеру",
            "Выключить камеру", "Принять", "Отменить", "Включить звук",
            "Выключить звук", "Увеличить яркость", "Уменьшить яркость",
            "Максимальная яркость", "Минимальная яркость", "Давление в шинах"
        )
        assertEquals(31, commands.size)
        commands.forEach { command ->
            assertEquals(command.lowercase().replace('ё', 'е'), VoiceCommandNormalizer.normalize(command))
        }
    }

    @Test
    fun normalizesCommonRussianSpeechVariants() {
        assertEquals("включить bluetooth музыку", VoiceCommandNormalizer.normalize("  ВКЛЮЧИТЬ   блютуз музыку!!! "))
        assertEquals("включить youtube", VoiceCommandNormalizer.normalize("Открой ютуб"))
        assertEquals("главный экран", VoiceCommandNormalizer.normalize("ДОМОЙ"))
        assertEquals("уменьшить громкость", VoiceCommandNormalizer.normalize("Тише"))
        assertEquals("отменить", VoiceCommandNormalizer.normalize("ОТМЕНА"))
    }

    @Test
    fun naturalMusicAndYoutubePhrasesResolveToApprovedActions() {
        assertEquals(
            VoiceCommandAction.BLUETOOTH_MUSIC_ON,
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, включи музыку"))
        )
        assertEquals(
            VoiceCommandAction.YOUTUBE_ON,
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включи ютуб"))
        )
    }

    @Test
    fun stripsWakeWordBeforeResolvingNaturalCommand() {
        assertEquals("включить bluetooth музыку", VoiceCommandNormalizer.normalize("Джарвис, включи музыку"))
        assertEquals(VoiceCommandAction.BLUETOOTH_MUSIC_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, включи музыку")))
    }

    @Test
    fun preservesUnknownCommandTextWithoutInventingAnAction() {
        val normalized = VoiceCommandNormalizer.normalize(" Открой   калькулятор! ")
        assertEquals("открой калькулятор", normalized)
        assertEquals(null, VoiceCommandRouter.resolve(normalized))
    }
    @Test
    fun everyApprovedCommandHasExactlyOneAction() {
        val commands = listOf(
            "Включить радио", "Включить Bluetooth музыку", "Включить телефон",
            "Включить навигатор", "Выключить радио", "Выключить Bluetooth музыку",
            "Выключить телефон", "Выключить навигатор", "Включить YouTube",
            "Выключить YouTube", "Главный экран", "Разделение экрана",
            "Предыдущая песня", "Следующая песня", "Увеличить громкость",
            "Уменьшить громкость", "Воспроизвести", "Остановить воспроизведение",
            "Выключить экран", "Включить экран", "Включить камеру",
            "Выключить камеру", "Принять", "Отменить", "Включить звук",
            "Выключить звук", "Увеличить яркость", "Уменьшить яркость",
            "Максимальная яркость", "Минимальная яркость", "Давление в шинах"
        )
        val actions = commands.map { command ->
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(command))
        }
        assertEquals(33, VoiceCommandRouter.supportedCommands().size)
        assertEquals(31, actions.toSet().size)
        assertEquals(31, actions.count { it != null })
    }

    @Test
    fun approvedCommandAliasesReachTheSameAction() {
        assertEquals(
            VoiceCommandRouter.resolve("включить bluetooth музыку"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включи музыку по блютуз"))
        )
        assertEquals(
            VoiceCommandRouter.resolve("включить youtube"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Открой ютуб"))
        )
        assertEquals(
            VoiceCommandRouter.resolve("выключить экран"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Погаси экран"))
        )
    }

}


class AddedMusicVoiceCommandsTest {
    @Test fun newMusicCommandsResolveToMediaActions() {
        assertEquals(VoiceCommandAction.MUSIC_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включить музыку")))
        assertEquals(VoiceCommandAction.MUSIC_OFF, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Выключить музыку")))
        assertEquals(VoiceCommandAction.NEXT_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Следующая песня")))
        assertEquals(VoiceCommandAction.PREVIOUS_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Предыдущая песня")))
    }
}
