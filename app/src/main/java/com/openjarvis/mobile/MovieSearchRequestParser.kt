package com.openjarvis.mobile

import java.text.Normalizer
import java.util.Locale

/**
 * Parses explicit movie-search requests without guessing a title from arbitrary speech.
 * Examples: "найди фильм Интерстеллар", "поищи кино Дюна в Zona".
 */
data class MovieSearchRequest(
    val title: String,
    val preferredApp: MovieApp? = null
)

enum class MovieApp(val displayName: String, val label: String) {
    LIFT("LIFT", "Lift"),
    ZONA("ZONA", "Zona")
}

object MovieSearchRequestParser {
    private val prefixes = listOf(
        "найди мне фильм", "найди фильм", "поищи фильм", "ищи фильм",
        "найди мне кино", "найди кино", "поищи кино", "ищи кино",
        "поиск фильма", "поиск кино"
    )

    fun parse(input: String): MovieSearchRequest? {
        var text = canonicalize(input)
        text = text.replace(Regex("^джарвис\\s+"), "").trim()
        val prefix = prefixes.firstOrNull { text == it || text.startsWith("$it ") } ?: return null
        text = text.removePrefix(prefix).trim()
        if (text.isBlank()) return null

        var preferred: MovieApp? = null
        val appSuffixes = listOf(
            Regex("\\s+в\\s+лифте?$") to MovieApp.LIFT,
            Regex("\\s+в\\s+lift$") to MovieApp.LIFT,
            Regex("\\s+в\\s+зоне?$") to MovieApp.ZONA,
            Regex("\\s+в\\s+zona$") to MovieApp.ZONA
        )
        for ((pattern, app) in appSuffixes) {
            if (pattern.containsMatchIn(text)) {
                preferred = app
                text = text.replace(pattern, "").trim()
                break
            }
        }
        val title = text.replace(Regex("^(фильм|кино)\\s+"), "").trim()
        if (title.length < 2 || title.length > 120) return null
        return MovieSearchRequest(title, preferred)
    }

    private fun canonicalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
