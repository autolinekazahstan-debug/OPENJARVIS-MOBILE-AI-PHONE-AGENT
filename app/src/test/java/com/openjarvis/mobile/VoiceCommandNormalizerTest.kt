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
    fun preservesNormalizedFreeFormTextForAgent() {
        assertEquals("открой калькулятор", VoiceCommandNormalizer.normalize(" Открой   калькулятор! "))
    }
}
