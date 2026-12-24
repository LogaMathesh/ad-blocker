package app.adblocker

/** Recent lookups, kept in memory only and never written to disk. */
object RequestLog {
    class Entry(val domain: String, val app: String?, val blocked: Boolean, val time: Long, val count: Int)

    private const val MAX = 500
    private const val MERGE_WINDOW_MS = 10_000L
    private val entries = ArrayDeque<Entry>()

    var blocked = 0; private set
    var total = 0; private set
    /** Changes whenever the log does, so screens know when to redraw. */
    @Volatile var version = 0; private set

    @Synchronized
    fun add(domain: String, app: String?, isBlocked: Boolean) {
        total++
        if (isBlocked) blocked++
        val now = System.currentTimeMillis()
        // One page load asks for the same name several times (IPv4, IPv6, retries): show it once.
        val i = entries.take(20).indexOfFirst {
            it.domain == domain && it.app == app && it.blocked == isBlocked && now - it.time < MERGE_WINDOW_MS
        }
        val count = if (i >= 0) entries.removeAt(i).count + 1 else 1
        entries.addFirst(Entry(domain, app, isBlocked, now, count))
        if (entries.size > MAX) entries.removeLast()
        version++
    }

    @Synchronized fun snapshot(): List<Entry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
        blocked = 0
        total = 0
        version++
    }
}
