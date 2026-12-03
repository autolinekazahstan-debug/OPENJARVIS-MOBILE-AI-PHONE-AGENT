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
        assertEquals(35, VoiceCommandRouter.supportedCommands().size)
        assertEquals(31, actions.toSet().size)
        assertEquals(31, actions.count { it != null })
    }

    @Test
    fun newTvAndMovieCommandsAreRoutedAndNormalized() {
        val cases = mapOf(
            "Открой телевизор" to VoiceCommandAction.TV_OPEN,
            "Выключи телевизор" to VoiceCommandAction.TV_CLOSE,
            "Запусти фильмы" to VoiceCommandAction.MOVIES_OPEN,
            "Закрой фильмы" to VoiceCommandAction.MOVIES_CLOSE
        )
        assertEquals(35, VoiceCommandRouter.supportedCommands().size)
        cases.forEach { (spoken, expectedAction) ->
            val normalized = VoiceCommandNormalizer.normalize(spoken)
            assertEquals(expectedAction.name.lowercase().replace("_", " "), normalized)
            assertEquals(expectedAction, VoiceCommandRouter.resolve(normalized))
        }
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
