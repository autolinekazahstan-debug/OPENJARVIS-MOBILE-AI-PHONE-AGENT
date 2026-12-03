package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovieSearchRequestParserTest {
    @Test fun parsesTitleFromRussianVoiceSearch() {
        assertEquals(MovieSearchRequest("интерстеллар"), MovieSearchRequestParser.parse("Джарвис, найди фильм Интерстеллар"))
    }

    @Test fun parsesOptionalAppChoiceInRussianAndEnglish() {
        assertEquals(MovieSearchRequest("дюна", MovieApp.ZONA), MovieSearchRequestParser.parse("Найди мне фильм Дюна в Zona"))
        assertEquals(MovieSearchRequest("матрица", MovieApp.LIFT), MovieSearchRequestParser.parse("Поищи кино Матрица в Lift"))
        assertEquals(MovieSearchRequest("интерстеллар", MovieApp.LIFT), MovieSearchRequestParser.parse("Найди фильм Интерстеллар в лифте"))
    }

    @Test fun rejectsIncompleteOrUnrelatedPhrases() {
        assertNull(MovieSearchRequestParser.parse("Найди фильм"))
        assertNull(MovieSearchRequestParser.parse("Открой настройки"))
        assertNull(MovieSearchRequestParser.parse("найди фильм я"))
    }
}
