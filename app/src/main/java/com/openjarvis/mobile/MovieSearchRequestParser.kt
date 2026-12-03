package com.openjarvis.mobile

import java.text.Normalizer
import java.util.Locale

/** Parses explicit movie-search requests without guessing titles from arbitrary speech. */
data class MovieSearchRequest(val title: String, val preferredApp: MovieApp? = null)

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
        var text = Normalizer.normalize(input, Normalizer.Form.NFKC).trim()
        text = text.replace(Regex("^[\\s,!.?]*джарвис[\\s,!.?]+", RegexOption.IGNORE_CASE), "").trim()
        val prefix = prefixes.firstOrNull {
            text.equals(it, ignoreCase = true) ||
                text.startsWith("$it ", ignoreCase = true)
        } ?: return null
        text = text.drop(prefix.length).trim().trim(',', '.', '!', '?')
        if (text.isBlank()) return null

        var preferred: MovieApp? = null
        val appSuffixes = listOf(
            Regex("\\s+в\\s+лифте?$", RegexOption.IGNORE_CASE) to MovieApp.LIFT,
            Regex("\\s+в\\s+lift$", RegexOption.IGNORE_CASE) to MovieApp.LIFT,
            Regex("\\s+в\\s+зоне?$", RegexOption.IGNORE_CASE) to MovieApp.ZONA,
            Regex("\\s+в\\s+zona$", RegexOption.IGNORE_CASE) to MovieApp.ZONA
        )
        for ((pattern, app) in appSuffixes) {
            if (pattern.containsMatchIn(text)) {
                preferred = app
                text = text.replace(pattern, "").trim()
                break
            }
        }
        val title = text.replace(Regex("^(фильм|кино)\\s+", RegexOption.IGNORE_CASE), "")
            .trim().trim(',', '.', '!', '?')
        if (title.length < 2 || title.length > 120) return null
        return MovieSearchRequest(title, preferred)
    }
}
