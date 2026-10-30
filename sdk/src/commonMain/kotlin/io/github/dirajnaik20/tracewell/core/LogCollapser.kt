package io.github.dirajnaik20.tracewell.core

object LogCollapser {
    const val DEFAULT_WINDOW_MILLIS = 2_000L

    /**
     * Collapses consecutive identical lines (same level, tag and message) that arrive within
     * [windowMillis] of the previous repeat into one group with a count.
     */
    fun collapse(events: List<LogEvent>, windowMillis: Long = DEFAULT_WINDOW_MILLIS): List<LogGroup> {
        val groups = ArrayList<LogGroup>()
        for (event in events) {
            val last = groups.lastOrNull()
            if (last != null && last.first.isSameLine(event) && event.timeMillis - last.lastTimeMillis <= windowMillis) {
                groups[groups.lastIndex] = last.copy(lastTimeMillis = event.timeMillis, count = last.count + 1)
            } else {
                groups += LogGroup(first = event, lastTimeMillis = event.timeMillis, count = 1)
            }
        }
        return groups
    }

    private fun LogEvent.isSameLine(other: LogEvent) =
        level == other.level && tag == other.tag && message == other.message
}

/** Fixed-size buffer that keeps only the newest [capacity] lines. */
class LogRingBuffer(private val capacity: Int = 5_000) {
    private val items = ArrayDeque<LogEvent>()

    val size: Int get() = items.size

    fun add(event: LogEvent) {
        if (items.size == capacity) items.removeFirst()
        items.addLast(event)
    }

    fun snapshot(): List<LogEvent> = items.toList()

    fun clear() = items.clear()
}
