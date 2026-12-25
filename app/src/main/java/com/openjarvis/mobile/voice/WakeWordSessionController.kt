package com.openjarvis.mobile.voice

/**
 * Wake-word session state machine.
 * A wake phrase opens a hands-free command session. Every recognized command
 * refreshes the four-minute inactivity deadline; silence then returns to standby.
 * Time values must use a monotonic clock (SystemClock.elapsedRealtime()).
 */
class WakeWordSessionController(
    private val wakeWord: String = "джарвис",
    private val commandWindowMs: Long = 240_000L
) {
    enum class State { IDLE, WAITING_FOR_COMMAND }
    enum class EventType {
        WAKE_WORD_DETECTED,
        COMMAND_READY,
        COMMAND_WINDOW_EXPIRED,
        IGNORED,
        WAITING
    }
    data class Event(val type: EventType, val command: String? = null)

    @get:Synchronized
    var state: State = State.IDLE
        private set
    private var inactivityDeadlineMs: Long = 0L

    private val greetingWords = setOf(
        "привет", "здравствуй", "здравствуйте", "эй", "хей", "ну", "а", "слушай",
        "сәлем", "сәлеметсіз", "қайырлы", "hello", "hi", "доброе", "утро", "добрый", "день", "вечер"
    )

    init {
        require(wakeWord.isNotBlank()) { "Wake word must not be blank" }
        require(commandWindowMs > 0L) { "Inactivity window must be positive" }
    }

    @Synchronized
    fun onUtterance(
        phrase: String,
        nowMs: Long,
        isKnownCommand: (String) -> Boolean = { true }
    ): Event {
        if (expireIfNeeded(nowMs)) {
            // The phrase that arrives after expiry is not treated as a command.
            // It can only start a fresh session if it contains the wake word.
            return detectWakeWord(phrase, nowMs, isKnownCommand)
        }
        val normalized = normalize(phrase)
        if (normalized.isEmpty()) return Event(EventType.WAITING)

        if (state == State.WAITING_FOR_COMMAND) {
            if (!isKnownCommand(normalized)) return Event(EventType.IGNORED)
            inactivityDeadlineMs = nowMs + commandWindowMs
            return Event(EventType.COMMAND_READY, normalized)
        }
        return detectWakeWord(normalized, nowMs, isKnownCommand)
    }

    private fun detectWakeWord(
        phrase: String,
        nowMs: Long,
        isKnownCommand: (String) -> Boolean
    ): Event {
        val normalized = normalize(phrase)
        if (normalized.isEmpty()) return Event(EventType.IGNORED)
        val words = normalized.split(" ")
        // Offline ASR can confuse the unstressed vowel or soften the initial consonant.
        // Accept only close phonetic spellings of the assistant name, not arbitrary speech.
        val wakeWords = setOf(normalize(wakeWord), "джарвис", "жарвис", "джервис", "джарвес", "jarvis")
        val wakeIndex = words.indexOfFirst { it in wakeWords }
        if (wakeIndex < 0) return Event(EventType.IGNORED)
        if (words.take(wakeIndex).any { it !in greetingWords }) return Event(EventType.IGNORED)

        val command = words.drop(wakeIndex + 1).joinToString(" ").trim()
        state = State.WAITING_FOR_COMMAND
        inactivityDeadlineMs = nowMs + commandWindowMs
        return if (command.isNotEmpty() && isKnownCommand(command)) {
            Event(EventType.COMMAND_READY, command)
        } else {
            Event(EventType.WAKE_WORD_DETECTED)
        }
    }

    @Synchronized
    fun tick(nowMs: Long): Event =
        if (expireIfNeeded(nowMs)) Event(EventType.COMMAND_WINDOW_EXPIRED)
        else Event(if (state == State.WAITING_FOR_COMMAND) EventType.WAITING else EventType.IGNORED)

    @Synchronized
    fun reset() {
        state = State.IDLE
        inactivityDeadlineMs = 0L
    }

    private fun expireIfNeeded(nowMs: Long): Boolean {
        if (state == State.WAITING_FOR_COMMAND && nowMs >= inactivityDeadlineMs) {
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
