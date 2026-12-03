package com.openjarvis.mobile

/**
 * Conversation gate for CAR JARVIS VOICE.
 *
 * This class deliberately does not access the microphone. A wake-word engine must
 * call onRecognizedText() with its recognition result; the audio engine remains
 * responsible for continuous low-power wake-word detection.
 */
class VoiceSessionGate(
    private val commandWindowMs: Long = DEFAULT_COMMAND_WINDOW_MS
) {
    enum class State { WAITING_FOR_WAKE_WORD, WAITING_FOR_COMMAND }

    sealed class Event {
        object Ignore : Event()
        object WakeAcknowledged : Event()
        data class CommandCandidate(val text: String) : Event()
        object TimedOut : Event()
    }

    @Volatile
    var state: State = State.WAITING_FOR_WAKE_WORD
        private set

    private var commandDeadlineMs: Long = 0L

    init {
        require(commandWindowMs in 1_000L..15_000L)
    }

    @Synchronized
    fun onRecognizedText(text: String, nowMs: Long): Event {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return Event.Ignore

        return when (state) {
            State.WAITING_FOR_WAKE_WORD -> {
                if (normalized == WAKE_PHRASE) {
                    state = State.WAITING_FOR_COMMAND
                    commandDeadlineMs = nowMs + commandWindowMs
                    Event.WakeAcknowledged
                } else {
                    Event.Ignore
                }
            }
            State.WAITING_FOR_COMMAND -> {
                if (nowMs >= commandDeadlineMs) {
                    reset()
                    Event.TimedOut
                } else {
                    // Consume the one-shot command window even for unrelated speech.
                    // Only exact commands from the fixed allowlist may reach execution.
                    reset()
                    if (VoiceCommandRouter.resolve(normalized) != null) {
                        Event.CommandCandidate(normalized)
                    } else {
                        Event.Ignore
                    }
                }
            }
        }
    }

    @Synchronized
    fun poll(nowMs: Long): Event {
        if (state == State.WAITING_FOR_COMMAND && nowMs >= commandDeadlineMs) {
            reset()
            return Event.TimedOut
        }
        return Event.Ignore
    }

    @Synchronized
    fun reset() {
        state = State.WAITING_FOR_WAKE_WORD
        commandDeadlineMs = 0L
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    companion object {
        const val WAKE_PHRASE = "привет джарвис"
        const val DEFAULT_COMMAND_WINDOW_MS = 7_000L
    }
}
