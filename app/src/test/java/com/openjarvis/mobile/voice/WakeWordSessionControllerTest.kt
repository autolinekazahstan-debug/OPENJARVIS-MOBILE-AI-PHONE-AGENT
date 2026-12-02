package com.openjarvis.mobile.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordSessionControllerTest {
    @Test
    fun wakeWordOpensCommandWindowAndNextPhraseBecomesCommand() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)

        val wake = controller.onUtterance("Джарвис!", 1_000L)
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, wake.type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)

        val command = controller.onUtterance("Включи YouTube", 2_000L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, command.type)
        assertEquals("включи youtube", command.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun greetingBeforeRussianWakeWordOpensCommandWindow() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Привет, Джарвис!", 500L)

        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, event.type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun greetingBeforeLatinJarvisAndCommandExecutesInOnePhrase() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Привет, Jarvis, включи музыку", 500L)

        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, event.type)
        assertEquals("включи музыку", event.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun latinJarvisAloneOpensCommandWindow() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Jarvis", 500L)

        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, event.type)
    }

    @Test
    fun commandWindowExpiresAtDeadline() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 100L)

        val event = controller.tick(7_100L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, event.type)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun wakeWordAndCommandInOnePhraseAreSupported() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Джарвис, включи музыку!", 500L)

        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, event.type)
        assertEquals("включи музыку", event.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun ordinaryPhraseDoesNotWakeAssistant() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Включи музыку", 500L)

        assertEquals(WakeWordSessionController.EventType.IGNORED, event.type)
        assertNull(event.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun unrelatedSpeechBeforeWakeWordDoesNotWakeAssistant() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Сегодня привет Джарвис", 500L)

        assertEquals(WakeWordSessionController.EventType.IGNORED, event.type)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun commandAtExactDeadlineIsRejectedAndSessionExpires() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 1_000L)

        val lateCommand = controller.onUtterance("Включи YouTube", 8_000L)

        assertEquals(WakeWordSessionController.EventType.IGNORED, lateCommand.type)
        assertNull(lateCommand.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun wakeWordCanStartANewSessionAfterPreviousWindowExpires() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 1_000L)

        val nextWake = controller.onUtterance("Джарвис", 8_000L)

        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, nextWake.type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }
}
