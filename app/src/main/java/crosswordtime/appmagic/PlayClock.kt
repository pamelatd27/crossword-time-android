package crosswordtime.appmagic

/** Only foreground puzzle time counts. Reaching the limit never opens an ad by itself. */
internal class PlayClock(savedMs: Long, private val now: () -> Long) {
    private val interval = 4 * 60_000L
    private var accumulated = savedMs.coerceIn(0L, interval)
    private var started: Long? = null

    fun running(active: Boolean) {
        if (active == (started != null)) return
        val time = now()
        started?.let { accumulated = (accumulated + time - it).coerceAtMost(interval) }
        started = if (active) time else null
    }

    val remainingMs: Long
        get() {
            val elapsed = started?.let { now() - it } ?: 0L
            return (interval - accumulated - elapsed).coerceAtLeast(0L)
        }

    val savedMs get() = accumulated
    val due get() = started == null && accumulated >= interval

    fun shown() {
        accumulated = 0L
        started = null
    }
}
