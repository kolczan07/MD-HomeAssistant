package pl.mdinstal.mdha

/** Grupy elementów wybieranych w ustawieniach i dozwolone w nich rodzaje encji. */
enum class Group(val key: String, private val polish: String, val domains: List<String>) {
    LIGHTS("lights", "Światła", listOf("light")),
    SWITCHES("switches", "Przełączniki", listOf("switch", "input_boolean")),
    WATER(
        "water", "CWU",
        listOf("water_heater", "climate", "number", "input_number", "sensor", "switch", "input_boolean"),
    ),
    HEATING(
        "heating", "Ogrzewanie",
        listOf("climate", "number", "input_number", "sensor", "switch", "input_boolean"),
    ),
    MUSIC("music", "Odtwarzacze", listOf("media_player")),
    CAMERAS("cameras", "Kamery", listOf("camera")),
    OUTSIDE("outside", "Na dworze", listOf("weather", "sensor"));

    val title: String get() = Lang.tr(polish)
}
