package pl.mdinstal.mdha

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Co pół minuty zapisuje, ile pamięci i procesora zużywa aplikacja. Zapis jest w pliku,
 * więc po zabiciu aplikacji przez monitor zostaje ślad (bez ADB nie ma innego).
 */
class MemoryMonitor(private val context: Context, private val prefs: Prefs) {
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private val file = File(context.filesDir, "memory.log")
    private val history = MemoryHistory(80)
    private var cpuBefore = 0L
    private var timeBefore = 0L
    private var lastEvent = ""
    private var lastEventTime = 0L

    /** Co teraz pokazuje ekran domofonu; puste, gdy nic. */
    @Volatile
    var video = ""
        set(value) {
            if (field == value) return
            field = value
            // Po chwili, gdy obraz zdąży zająć albo zwolnić pamięć
            executor.schedule(Runnable { sample() }, 3, TimeUnit.SECONDS)
        }

    /** Pomiary do pokazania w ustawieniach, najstarsze na początku. */
    @Volatile
    var lines: List<String> = emptyList()
        private set

    /** Najwyższe zużycie od uruchomienia, w MB. */
    @Volatile
    var highest = 0
        private set

    fun start() {
        executor.execute {
            runCatching { if (file.exists()) history.load(file.readLines()) }
            history.note("— start aplikacji ${now("dd.MM HH:mm")} —")
            save()
        }
        executor.scheduleWithFixedDelay(Runnable { sample() }, 5, 30, TimeUnit.SECONDS)
    }

    /** System prosi o zwolnienie pamięci. */
    fun systemWarning(level: Int) {
        executor.execute {
            val event = "system prosi o zwolnienie pamięci (poziom $level)"
            val time = SystemClock.elapsedRealtime()
            if (event == lastEvent && time - lastEventTime < 5 * 60 * 1000L) return@execute
            lastEvent = event
            lastEventTime = time
            history.note("${now("dd.MM HH:mm")}  $event")
            save()
        }
    }

    private fun sample() {
        // Wyjątek zatrzymałby kolejne pomiary
        runCatching {
            val own = Debug.MemoryInfo()
            Debug.getMemoryInfo(own)
            fun part(name: String) = (own.getMemoryStat("summary.$name")?.toIntOrNull() ?: 0) / 1024
            val total = own.totalPss / 1024
            highest = maxOf(highest, total)
            val system = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
                .getMemoryInfo(system)

            val cpu = Process.getElapsedCpuTime()
            val time = SystemClock.elapsedRealtime()
            val cores = Runtime.getRuntime().availableProcessors()
            val load = if (timeBefore == 0L || time <= timeBefore) null
            else (cpu - cpuBefore) * 100 / ((time - timeBefore) * cores)
            cpuBefore = cpu
            timeBefore = time

            val state = listOfNotNull(
                video.ifEmpty { null },
                if (prefs.playerEnabled) "głośnik" else null,
            ).joinToString(", ")
            val line = buildString {
                append("${now("dd.MM HH:mm")}  $total MB (Java ${part("java-heap")}, ")
                append("natywna ${part("native-heap")}, grafika ${part("graphics")})")
                if (load != null) append(" · CPU $load%")
                append(" · wolne ${system.availMem / 1_048_576} MB")
                if (system.lowMemory) append(" (MAŁO)")
                if (state.isNotEmpty()) append(" · $state")
            }
            history.add(line, time, total, state)
            save()
        }.onFailure { AppLog.add("Pomiar pamięci: ${it.message}") }
    }

    private fun save() {
        val current = history.lines()
        lines = current
        runCatching { file.writeText(current.joinToString("\n")) }
    }

    private fun now(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).format(Date())
}
