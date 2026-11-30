package pl.mdinstal.mdha

/** Zasady dotyczące wejść (stacji bramowych), bez zależności od Androida. */
object Doors {
    /** Obsługiwane są dwa wejścia. */
    const val COUNT = 2

    fun defaultName(slot: Int): String = if (slot == 0) "Drzwi" else "Furtka"

    fun openLabel(name: String): String = when (name.trim().lowercase()) {
        "drzwi" -> "Otwórz drzwi"
        "furtka" -> "Otwórz furtkę"
        "brama" -> "Otwórz bramę"
        else -> "Otwórz: ${name.trim()}"
    }

    /**
     * Przypisuje wpisy integracji do wejść. [saved]: poprzednie przypisanie, [found]: wpisy z HA.
     * Znana stacja zostaje na swoim miejscu, a nowa zajmuje pierwsze wolne, więc dołożenie
     * drugiej nie zamienia ustawień pierwszej. Miejsce po usuniętej stacji (także dodanej
     * w HA od nowa) jest wolne dopiero wtedy, gdy pojawi się inna.
     */
    fun bind(saved: List<String>, found: List<String>): List<String> {
        val slots = MutableList(COUNT) { saved.getOrElse(it) { "" } }
        val free = found.filter { it !in slots }.toMutableList()
        for (slot in slots.indices) {
            if (free.isEmpty()) break
            if (slots[slot] !in found) slots[slot] = free.removeAt(0)
        }
        return slots
    }

    /**
     * Wejście, którego dotyczy ekran i przyciski: to, z którym trwa rozmowa, potem dzwoniące
     * (wybrane albo pierwsze w kolejce), a bez nich to, które wybrał użytkownik.
     */
    fun focus(mine: Int?, ringing: List<Int>, chosen: Int, present: List<Int>): Int = when {
        mine != null -> mine
        ringing.isNotEmpty() -> if (chosen in ringing) chosen else ringing.first()
        chosen in present -> chosen
        else -> present.firstOrNull() ?: 0
    }
}
