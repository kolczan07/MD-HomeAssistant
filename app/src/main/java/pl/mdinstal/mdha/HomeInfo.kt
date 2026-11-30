package pl.mdinstal.mdha

/** Co pokazać na ekranie głównym. */
object HomeInfo {
    /** Pora dnia według słońca z HA, a bez niego według zegara. */
    fun isNight(sun: String?, hour: Int): Boolean = when (sun) {
        "above_horizon" -> false
        "below_horizon" -> true
        else -> hour < 6 || hour >= 20
    }

    /** Temperatura w domu lub wody: z termostatu, a bez niego z czujnika temperatury. */
    fun temperature(known: List<Entity>): String? =
        known.filter { it.isThermostat }.firstNotNullOfOrNull { it.reading() }
            ?: known.filter { it.text("device_class") == "temperature" }
                .firstNotNullOfOrNull { it.reading() }

    /** Na dworze: własny czujnik temperatury, potem pogoda, na końcu dowolny odczyt. */
    fun outside(known: List<Entity>): String? =
        known.filter { it.text("device_class") == "temperature" }
            .firstNotNullOfOrNull { it.reading() }
            ?: known.filter { it.domain == "weather" }.firstNotNullOfOrNull { it.reading() }
            ?: known.firstNotNullOfOrNull { it.reading() }

    /** Na ekranie głównym wystarczy sam stopień. */
    fun short(reading: String): String =
        if (reading.endsWith("°C")) reading.dropLast(1) else reading
}
