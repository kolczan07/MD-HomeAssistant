package pl.mdinstal.mdha

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Dziennik w pamięci, widoczny w ustawieniach. Nie zapisujemy tu haseł ani tokenu. */
object AppLog {
    private const val LIMIT = 150
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(text: String) {
        Log.i("MDHA", text)
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
        lines.addLast("$time  $text")
        while (lines.size > LIMIT) lines.removeFirst()
    }

    @Synchronized
    fun dump(): String = lines.reversed().joinToString("\n")
}
