package com.openjarvis.mobile.voice

/**
 * Pure state machine for the Jarvis wake-word conversation.
 *
 * Audio capture and the offline wake-word model are deliberately kept outside this class.
 * The caller feeds recognized utterances and monotonic timestamps, making the session logic
 * deterministic and unit-testable.
 */
class WakeWordSessionController(
    private val wakeWord: String = "джарвис",
    private val commandWindowMs: Long = 7_000L
) {
    enum class State { IDLE, WAITING_FOR_COMMAND }

    enum class EventType {
        WAKE_WORD_DETECTED,
        COMMAND_READY,
        COMMAND_WINDOW_EXPIRED,
        IGNORED,
        WAITING
    }

    data class Event(
        val type: EventType,
        val command: String? = null
    )

    var state: State = State.IDLE
        private set

    private var commandDeadlineMs: Long = 0L

    init {
        require(wakeWord.isNotBlank()) { "Wake word must not be blank" }
        require(commandWindowMs > 0L) { "Command window must be positive" }
    }

    /**
     * Feed one recognized phrase. nowMs must come from a monotonic clock
     * (for Android, SystemClock.elapsedRealtime()).
     */
    fun onUtterance(phrase: String, nowMs: Long): Event {
        expireIfNeeded(nowMs)

        val normalized = normalize(phrase)
        if (normalized.isEmpty()) return Event(EventType.WAITING)

        if (state == State.WAITING_FOR_COMMAND) {
            state = State.IDLE
            commandDeadlineMs = 0L
            return Event(EventType.COMMAND_READY, normalized)
        }

        if (normalized == wakeWord) {
            state = State.WAITING_FOR_COMMAND
            commandDeadlineMs = nowMs + commandWindowMs
            return Event(EventType.WAKE_WORD_DETECTED)
        }

        val prefix = "$wakeWord "
        if (normalized.startsWith(prefix)) {
            val command = normalized.removePrefix(prefix).trim()
            if (command.isNotEmpty()) return Event(EventType.COMMAND_READY, command)
            state = State.WAITING_FOR_COMMAND
            commandDeadlineMs = nowMs + commandWindowMs
            return Event(EventType.WAKE_WORD_DETECTED)
        }

        return Event(EventType.IGNORED)
    }

    /** Call periodically while waiting for the command to expire the listening window. */
    fun tick(nowMs: Long): Event {
        return if (expireIfNeeded(nowMs)) {
            Event(EventType.COMMAND_WINDOW_EXPIRED)
        } else {
            Event(if (state == State.WAITING_FOR_COMMAND) EventType.WAITING else EventType.IGNORED)
        }
    }

    fun reset() {
        state = State.IDLE
        commandDeadlineMs = 0L
    }

    private fun expireIfNeeded(nowMs: Long): Boolean {
        if (state == State.WAITING_FOR_COMMAND && nowMs >= commandDeadlineMs) {
            reset()
            return true
        }
        return false
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
