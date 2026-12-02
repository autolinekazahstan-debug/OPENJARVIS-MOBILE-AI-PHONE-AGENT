package com.openjarvis.mobile

import java.text.Normalizer
import java.util.Locale

/** Pure Kotlin normalization for the 31 user-approved Russian voice commands. */
object VoiceCommandNormalizer {
    private val aliases: Map<String, String> = buildMap {
        fun command(canonical: String, vararg variants: String) {
            val target = canonicalize(canonical)
            put(target, target)
            variants.forEach { put(canonicalize(it), target) }
        }
        command("Включить радио", "запусти радио", "открой радио")
        command("Включить Bluetooth музыку", "включить блютуз музыку", "включить блютус музыку", "включить музыку по bluetooth", "включить музыку по блютуз", "включи блютуз музыку", "включи блютус музыку", "включи музыку по bluetooth", "включи музыку по блютуз", "запусти bluetooth музыку", "включи музыку", "запусти музыку", "открой музыку")
        command("Включить телефон", "включи телефон")
        command("Включить навигатор", "запусти навигатор", "открой навигатор", "включи навигацию")
        command("Выключить радио", "останови радио", "выключи радио")
        command("Выключить Bluetooth музыку", "выключить блютуз музыку", "выключить блютус музыку", "выключить музыку по bluetooth", "выключить музыку по блютуз", "останови bluetooth музыку")
        command("Выключить телефон", "выключи телефон")
        command("Выключить навигатор", "закрой навигатор", "выключи навигацию")
        command("Включить YouTube", "включить ютуб", "открой youtube", "открой ютуб", "запусти youtube", "запусти ютуб", "включи ютуб")
        command("Выключить YouTube", "выключить ютуб", "закрой youtube", "закрой ютуб")
        command("Главный экран", "на главный экран", "домой", "открой главный экран")
        command("Разделение экрана", "раздели экран", "режим разделения экрана", "включи разделение экрана")
        command("Предыдущая песня", "предыдущий трек", "прошлая песня", "предыдущая композиция")
        command("Следующая песня", "следующий трек", "дальше песню", "следующая композиция")
        command("Увеличить громкость", "громче", "сделай громче")
        command("Уменьшить громкость", "тише", "сделай тише")
        command("Воспроизвести", "продолжить воспроизведение", "играй", "запусти воспроизведение")
        command("Остановить воспроизведение", "пауза", "останови музыку", "останови воспроизведение")
        command("Выключить экран", "погаси экран", "заблокируй экран")
        command("Включить экран", "разбуди экран", "активируй экран")
        command("Включить камеру", "открой камеру", "запусти камеру")
        command("Выключить камеру", "закрой камеру", "останови камеру")
        command("Принять", "подтвердить", "прими")
        command("Отменить", "отмена", "отмени")
        command("Включить звук", "включи звук", "сними беззвучный режим музыки")
        command("Выключить звук", "выключи звук", "без звука", "заглуши музыку")
        command("Увеличить яркость", "ярче", "сделай ярче")
        command("Уменьшить яркость", "темнее", "сделай темнее")
        command("Максимальная яркость", "максимум яркости", "яркость на максимум")
        command("Минимальная яркость", "минимум яркости", "яркость на минимум")
        command("Давление в шинах", "проверь давление в шинах", "покажи давление в шинах")
    }

    fun normalize(input: String): String {
        // Strip a spoken wake-word prefix even when ASR emits punctuation or extra spaces.
        val normalized = canonicalize(input)
            .replace(Regex("^джарвис\\s+"), "")
            .trim()
        return aliases[normalized] ?: normalized
    }

    private fun canonicalize(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
