package com.openjarvis.mobile.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordSessionControllerTest {
    @Test fun brotherWakeWordOpensSession() {
        val controller = WakeWordSessionController()
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Братуха", 1_000L).type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test fun brotherWakeWordAndCommandCanBeSpokenTogether() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Братуха, следующая песня", 1_000L) {
            it == "следующая песня"
        }
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, event.type)
        assertEquals("следующая песня", event.command)
    }

    @Test fun legacyJarvisWakeWordRemainsSupported() {
        val controller = WakeWordSessionController()
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 1_000L).type)
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            WakeWordSessionController().onUtterance("Jarvis", 1_000L).type)
    }

    @Test fun everyRecognizedCommandRefreshesExactTwoMinuteWindow() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Братуха", 1_000L)
        controller.onUtterance("увеличить громкость", 20_000L)
        assertEquals(WakeWordSessionController.EventType.WAITING, controller.tick(139_999L).type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(140_000L).type)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test fun laterCommandRefreshesDeadlineAgain() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Братуха", 0L)
        controller.onUtterance("увеличить громкость", 30_000L)
        controller.onUtterance("следующая песня", 100_000L)
        assertEquals(WakeWordSessionController.EventType.WAITING, controller.tick(219_999L).type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(220_000L).type)
    }

    @Test fun unknownSpeechDoesNotExtendTheSession() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Братуха", 1_000L)
        val unknown = controller.onUtterance("Сегодня хорошая погода", 60_000L) { false }
        assertEquals(WakeWordSessionController.EventType.IGNORED, unknown.type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(121_000L).type)
    }

    @Test fun commandAtExactDeadlineDoesNotExecute() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Братуха", 1_000L)
        val late = controller.onUtterance("следующая песня", 121_000L)
        assertEquals(WakeWordSessionController.EventType.IGNORED, late.type)
        assertNull(late.command)
    }

    @Test fun wakeWordCanStartAgainAfterTimeout() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Братуха", 1_000L)
        val event = controller.onUtterance("Братуха", 121_000L)
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, event.type)
    }
}
