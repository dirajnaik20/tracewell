package io.github.dirajnaik20.tracewell.core

/**
 * Takes lines from a log source into the ring buffer. The platform log replays recent history each
 * time capture restarts (the app returns to the foreground), so lines already taken are skipped.
 *
 * Identical lines in the same millisecond are real repeats and are all kept; only lines we have
 * already counted at the newest timestamp are dropped.
 */
class LogIntake(capacity: Int = 5_000) {
    private val buffer = LogRingBuffer(capacity)
    private val seen = HashMap<String, Int>()
    private var replay = HashMap<String, Int>()

    var lastTimeMillis: Long = 0L
        private set

    val size: Int get() = buffer.size

    /** Call each time a source starts, before its first line. */
    fun startSession() {
        replay = HashMap()
    }

    /** Returns true if the line was new and was added. */
    fun accept(event: LogEvent): Boolean {
        val key = "${event.level.ordinal}|${event.thread}|${event.tag}|${event.message}"
        when {
            event.timeMillis < lastTimeMillis -> return false
            event.timeMillis == lastTimeMillis -> {
                val nth = (replay[key] ?: 0) + 1
                replay[key] = nth
                if (nth <= (seen[key] ?: 0)) return false
                seen[key] = nth
            }
            else -> {
                lastTimeMillis = event.timeMillis
                seen.clear()
                seen[key] = 1
                replay = hashMapOf(key to 1)
            }
        }
        buffer.add(event)
        return true
    }

    fun snapshot(): List<LogEvent> = buffer.snapshot()

    /** Empties the buffer but remembers how far we got, so replayed history does not come back. */
    fun clear() = buffer.clear()
}
