package pl.mdinstal.mdha

import kotlin.math.abs

private const val KEEP_EVERY_MS = 10 * 60 * 1000L
private const val KEEP_CHANGE_MB = 20

/**
 * Historia pomiarów pamięci. Na stałe zostają tylko istotne wiersze (co 10 minut, większa
 * zmiana, inny obraz), a ostatni pomiar zawsze, żeby było widać stan tuż przed zabiciem
 * aplikacji. Najstarsze wiersze są na początku.
 */
class MemoryHistory(private val limit: Int) {
    private class Kept(val time: Long, val megabytes: Int, val context: String)

    private val kept = ArrayDeque<String>()
    private var latest: String? = null
    private var last: Kept? = null

    /** Wiersze z poprzedniego uruchomienia. */
    fun load(lines: List<String>) {
        lines.filter { it.isNotBlank() }.forEach { keep(it) }
    }

    /** Zwykły pomiar. [time] to czas w milisekundach, który się nie cofa. */
    fun add(line: String, time: Long, megabytes: Int, context: String) {
        val previous = last
        if (previous == null || time - previous.time >= KEEP_EVERY_MS ||
            abs(megabytes - previous.megabytes) >= KEEP_CHANGE_MB || context != previous.context
        ) {
            latest = null
            last = Kept(time, megabytes, context)
            keep(line)
        } else {
            latest = line
        }
    }

    /** Zdarzenie; pomiar sprzed niego też zostaje. */
    fun note(line: String) {
        latest?.let { keep(it) }
        latest = null
        keep(line)
    }

    fun lines(): List<String> = (kept + listOfNotNull(latest)).takeLast(limit)

    private fun keep(line: String) {
        kept.addLast(line)
        while (kept.size > limit) kept.removeFirst()
    }
}
