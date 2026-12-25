package com.openjarvis.mobile.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordSessionControllerTest {
    @Test
    fun wakeWordOpensSessionAndFirstCommandKeepsItActive() {
        val controller = WakeWordSessionController(commandWindowMs = 240_000L)
        val wake = controller.onUtterance("Джарвис!", 1_000L)
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, wake.type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)

        val command = controller.onUtterance("Включи YouTube", 2_000L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, command.type)
        assertEquals("включи youtube", command.command)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun severalCommandsAreAcceptedWithoutRepeatingWakeWord() {
        val controller = WakeWordSessionController()
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 1_000L).type)
        assertEquals("включи youtube",
            controller.onUtterance("Включи YouTube", 2_000L).command)
        assertEquals("увеличь громкость",
            controller.onUtterance("Увеличь громкость", 20_000L).command)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun commandRefreshesFourMinuteInactivityDeadline() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Jarvis", 1_000L)
        controller.onUtterance("Включи музыку", 100_000L)
        assertEquals(WakeWordSessionController.EventType.WAITING, controller.tick(339_999L).type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(340_000L).type)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun defaultCommandWindowIsFourMinutes() {
        val controller = WakeWordSessionController()
        controller.onUtterance("Джарвис", 10_000L)
        assertEquals(WakeWordSessionController.EventType.WAITING, controller.tick(249_999L).type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(250_000L).type)
    }

    @Test
    fun greetingBeforeRussianWakeWordOpensSession() {
        val controller = WakeWordSessionController()
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис!", 500L).type)
    }

    @Test
    fun greetingBeforeLatinJarvisAndCommandExecutesInOnePhrase() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Привет, Jarvis, включи музыку", 500L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, event.type)
        assertEquals("включи музыку", event.command)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun latinJarvisAloneOpensSession() {
        val controller = WakeWordSessionController()
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Jarvis", 500L).type)
    }

    @Test
    fun wakeWordAndCommandInOnePhraseAreSupported() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Джарвис, включи музыку!", 500L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, event.type)
        assertEquals("включи музыку", event.command)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun unknownSpeechDuringActiveSessionIsIgnoredAndDoesNotExtendDeadline() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 1_000L)
        val unknown = controller.onUtterance("Сегодня хорошая погода", 6_000L) { false }
        assertEquals(WakeWordSessionController.EventType.IGNORED, unknown.type)
        assertEquals(WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED, controller.tick(8_000L).type)
    }

    @Test
    fun unknownTailAfterExplicitWakeOnlyOpensListeningSession() {
        val controller = WakeWordSessionController()
        val event = controller.onUtterance("Джарвис открой калькулятор", 1_000L) { false }
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED, event.type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }

    @Test
    fun commonRussianAsrVariantsOfJarvisWakeTheAssistant() {
        val variants = listOf("Привет, Жарвис", "Привет, Джервис", "Ну, Джарвес")
        variants.forEachIndexed { index, phrase ->
            val controller = WakeWordSessionController()
            assertEquals(
                WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
                controller.onUtterance(phrase, 500L + index).type
            )
        }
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
    fun phraseAtExactDeadlineIsNotTreatedAsCommand() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 1_000L)
        val lateCommand = controller.onUtterance("Включи YouTube", 8_000L)
        assertEquals(WakeWordSessionController.EventType.IGNORED, lateCommand.type)
        assertNull(lateCommand.command)
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
    }

    @Test
    fun wakePhraseRearmsAfterAssistantSaysGoodbyeAtSessionTimeout() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        assertEquals(
            WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 1_000L).type
        )
        assertEquals(
            WakeWordSessionController.EventType.COMMAND_WINDOW_EXPIRED,
            controller.tick(8_000L).type
        )
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)

        // After the goodbye response finishes, the same running loop must accept a new wake phrase.
        assertEquals(
            WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 9_000L).type
        )
        assertEquals(
            WakeWordSessionController.EventType.COMMAND_READY,
            controller.onUtterance("Включи музыку", 10_000L).type
        )
    }

    @Test
    fun wakingPhraseWorksAgainAfterSessionIsResetForRest() {
        val controller = WakeWordSessionController()
        assertEquals(
            WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 1_000L).type
        )
        controller.reset()
        assertEquals(WakeWordSessionController.State.IDLE, controller.state)
        assertEquals(
            WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Привет, Джарвис", 5_000L).type
        )
        val command = controller.onUtterance("Включи музыку", 6_000L)
        assertEquals(WakeWordSessionController.EventType.COMMAND_READY, command.type)
        assertEquals("включи музыку", command.command)
    }

    @Test
    fun wakeWordCanStartNewSessionAfterTimeout() {
        val controller = WakeWordSessionController(commandWindowMs = 7_000L)
        controller.onUtterance("Джарвис", 1_000L)
        assertEquals(WakeWordSessionController.EventType.WAKE_WORD_DETECTED,
            controller.onUtterance("Джарвис", 8_000L).type)
        assertEquals(WakeWordSessionController.State.WAITING_FOR_COMMAND, controller.state)
    }
}
