package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordParserTest {
    @Test fun ignoresSpeechWithoutWakeWord() {
        val result = WakeWordParser.parse("включи музыку")
        assertFalse(result.detected)
        assertEquals("", result.command)
    }

    @Test fun detectsWakeWordAlone() {
        val result = WakeWordParser.parse("Джарвис!")
        assertTrue(result.detected)
        assertEquals("", result.command)
    }

    @Test fun preservesCommandAfterWakeWordInSameUtterance() {
        val result = WakeWordParser.parse("Джарвис, включи YouTube!")
        assertTrue(result.detected)
        assertEquals("включи youtube", result.command)
    }

    @Test fun normalizesYoAndExtraWhitespace() {
        val result = WakeWordParser.parse("  ДЖАРВИС   включи   радио ")
        assertEquals("включи радио", result.command)
    }
}
