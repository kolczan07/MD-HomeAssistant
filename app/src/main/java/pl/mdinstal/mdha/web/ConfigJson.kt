package pl.mdinstal.mdha.web

import pl.mdinstal.mdha.Lang
import org.json.JSONArray
import org.json.JSONObject
import pl.mdinstal.mdha.Chime
import pl.mdinstal.mdha.Doors
import pl.mdinstal.mdha.Plan
import pl.mdinstal.mdha.Scenes
import pl.mdinstal.mdha.Themes

/** Sprawdzanie danych z przeglądarki, zanim cokolwiek zostanie zapisane. */
object ConfigJson {
    /** Przedrostek pól wejścia: „door”, „door2”. */
    fun door(slot: Int): String = if (slot == 0) "door" else "door${slot + 1}"

    fun chime(slot: Int): String = if (slot == 0) "ring_sound" else "${door(slot)}_ring_sound"

    private val SLOTS = 0 until Doors.COUNT

    val TEXTS = listOf("ha_url", "player_name", "ma_address") +
        SLOTS.flatMap { listOf("${door(it)}_name", "${door(it)}_host", "${door(it)}_user") }

    /** Puste pole zostawia zapisany sekret bez zmian. */
    val SECRETS = listOf("token") + SLOTS.map { "${door(it)}_password" }
    val SWITCHES = listOf(
        "sub_stream", "voice_mic", "auto_talk", "player_enabled", "wallpaper_everywhere",
    )
    val NUMBERS = mapOf("ring_volume" to 0..100, "mic_sensitivity" to 0..100) +
        SLOTS.associate { "${door(it)}_number" to 1..99 }

    /** Pola z listą dozwolonych wartości. */
    val CHOICES = SLOTS.associate { slot -> chime(slot) to Chime.entries.map { it.key } } +
        mapOf(
            "theme" to Themes.Base.entries.map { it.key },
            "accent" to Themes.Accent.entries.map { it.key },
            "wallpaper_scene" to Scenes.Scene.entries.map { it.key },
            "wallpaper_mode" to listOf("scene", "photo"),
            "plan_mode" to Plan.MODES,
        )

    private val ENTITY = Regex("[a-z0-9_]+\\.[a-z0-9_]+")

    /**
     * Zwraca opis pierwszego błędu albo null. [groups]: klucz grupy → dozwolone rodzaje encji.
     * Nieznane pola są pomijane przy zapisie.
     */
    fun check(changes: JSONObject, groups: Map<String, List<String>>): String? {
        for (key in TEXTS + SECRETS) {
            if (!changes.has(key)) continue
            val value = changes.get(key)
            if (value !is String || value.length > 1024 || value.any { it == '\n' || it == '\r' }) {
                return "Niepoprawne pole: $key"
            }
        }
        for (key in SWITCHES) {
            if (changes.has(key) && changes.get(key) !is Boolean) return "Niepoprawne pole: $key"
        }
        for ((key, range) in NUMBERS) {
            if (!changes.has(key)) continue
            val value = changes.get(key)
            if (value !is Int || value !in range) {
                return Lang.tr("Pole %s musi być liczbą od %d do %d", key, range.first, range.last)
            }
        }
        for ((key, allowed) in CHOICES) {
            if (changes.has(key) && changes.get(key) !in allowed) return "Niepoprawne pole: $key"
        }
        if (changes.has("plan_config")) {
            val plan = changes.opt("plan_config") as? JSONObject ?: return "Niepoprawny plan"
            Plan.check(plan)?.let { return it }
        }
        if (!changes.has("selection")) return null
        val selection = changes.opt("selection") as? JSONObject ?: return "Niepoprawny wybór encji"
        for (group in selection.keys()) {
            val domains = groups[group] ?: return "Nieznana grupa: $group"
            val ids = selection.opt(group) as? JSONArray ?: return Lang.tr("Niepoprawny wybór: %s", group)
            if (ids.length() > 200) return Lang.tr("Za dużo elementów w grupie %s", group)
            for (i in 0 until ids.length()) {
                val id = ids.opt(i) as? String
                if (id == null || !id.matches(ENTITY) || id.substringBefore('.') !in domains) {
                    return "Niedozwolona encja w grupie $group"
                }
            }
        }
        return null
    }

    /** Adres → sekret, który aplikacja na ten adres wysyła. */
    private val SENT_TO = mapOf("ha_url" to "token") +
        (0 until Doors.COUNT).associate { "${door(it)}_host" to "${door(it)}_password" }

    /**
     * Bez hasła do panelu zmiana adresu wymaga ponownego wpisania sekretu. Inaczej każdy w sieci
     * mógłby przekierować monitor na swój serwer i przechwycić token albo hasło stacji.
     * [current]: zapisane adresy i sekrety.
     */
    fun redirects(changes: JSONObject, current: Map<String, String>): String? {
        for ((address, secret) in SENT_TO) {
            if (!changes.has(address) || current[secret].isNullOrEmpty()) continue
            val value = changes.getString(address)
            if (value.isBlank() || value.trim() == current[address].orEmpty().trim()) continue
            if (changes.optString(secret).isBlank()) {
                val name = if (secret == "token") "token" else "hasło stacji"
                return Lang.tr("Panel działa bez hasła, więc przy zmianie adresu wpisz też ponownie: %s", Lang.tr(name))
            }
        }
        return null
    }

    fun ids(array: JSONArray): List<String> =
        (0 until array.length()).map { array.getString(it) }.distinct()
}
