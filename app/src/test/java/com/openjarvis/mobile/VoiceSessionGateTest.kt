package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceSessionGateTest {
    @Test
    fun ignoresSpeechUntilExactWakePhrase() {
        val gate = VoiceSessionGate()
        assertEquals(VoiceSessionGate.Event.Ignore, gate.onRecognizedText("включи радио", 100L))
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
        assertEquals(
            VoiceSessionGate.Event.WakeAcknowledged,
            gate.onRecognizedText("Привет, Джарвис!", 200L)
        )
        assertEquals(VoiceSessionGate.State.WAITING_FOR_COMMAND, gate.state)
    }

    @Test
    fun acceptsOneCommandInsideSevenSecondWindowAndReturnsToStandby() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 1_000L)
        assertEquals(
            VoiceSessionGate.Event.CommandCandidate("включить радио"),
            gate.onRecognizedText("Включить радио", 7_999L)
        )
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
        assertEquals(VoiceSessionGate.Event.Ignore, gate.onRecognizedText("следующая песня", 8_000L))
    }

    @Test
    fun unrelatedSpeechConsumesSessionWithoutProducingAnErrorReply() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 0L)
        assertEquals(
            VoiceSessionGate.Event.CommandCandidate("сегодня хорошая погода"),
            gate.onRecognizedText("Сегодня хорошая погода", 1_000L)
        )
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
    }

    @Test
    fun commandAfterDeadlineTimesOutAndIsNotAccepted() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 1_000L)
        assertEquals(VoiceSessionGate.Event.TimedOut, gate.onRecognizedText("Включить радио", 8_000L))
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
    }

    @Test
    fun pollTimesOutWhenNoCommandArrives() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 1_000L)
        assertEquals(VoiceSessionGate.Event.Ignore, gate.poll(7_999L))
        assertEquals(VoiceSessionGate.Event.TimedOut, gate.poll(8_000L))
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
    }

    @Test
    fun unknownSpeechIsSilentlyIgnoredAndDoesNotBecomeCommandCandidate() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 0L)
        assertEquals(VoiceSessionGate.Event.Ignore, gate.onRecognizedText("Сегодня хорошая погода", 1_000L))
        assertEquals(VoiceSessionGate.State.WAITING_FOR_WAKE_WORD, gate.state)
    }

    @Test
    fun supportedCommandIsPassedOnlyAfterWakePhrase() {
        val gate = VoiceSessionGate()
        assertEquals(VoiceSessionGate.Event.Ignore, gate.onRecognizedText("Включить радио", 0L))
        gate.onRecognizedText("Привет, Джарвис", 1_000L)
        assertEquals(
            VoiceSessionGate.Event.CommandCandidate("включить радио"),
            gate.onRecognizedText("Включить радио", 2_000L)
        )
    }

    @Test
    fun wakePhraseIsRequiredAgainAfterReset() {
        val gate = VoiceSessionGate()
        gate.onRecognizedText("Привет, Джарвис", 0L)
        gate.reset()
        assertEquals(VoiceSessionGate.Event.Ignore, gate.onRecognizedText("включи радио", 1L))
    }
}
