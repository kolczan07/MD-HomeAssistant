package pl.mdinstal.mdha

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * Plan domu z pliku wgranego przez użytkownika. Aplikacja nie zawiera żadnego planu: plik i przypisane
 * encje są tylko na tym urządzeniu.
 *
 * Plik to skrypt karty Lovelace, którego pierwszy wiersz opisuje plan:
 * komentarz `MD-PLAN` z danymi `{"tag":"nazwa-elementu","title":"Plan","rooms":[{"key":"salon","name":"Salon"}]}`.
 * Pokój z `"only":"light"` ma tylko światła, a z `"tv":true` także telewizor.
 */
object Plan {
    const val OFF = "off"

    /** Osobny przycisk na ekranie głównym. */
    const val TILE = "tile"

    /** Plan otwiera się przyciskiem „Światła”; lista zostaje pod przyciskiem w planie. */
    const val LIGHTS = "lights"
    val MODES = listOf(OFF, TILE, LIGHTS)

    /** Pole pokoju → dozwolone rodzaje encji. */
    val FIELDS = linkedMapOf(
        "light" to listOf("light", "switch", "input_boolean"),
        "temperature" to listOf("sensor"),
        "humidity" to listOf("sensor"),
        "motion" to listOf("binary_sensor"),
        "window" to listOf("binary_sensor"),
        "tv" to listOf("media_player", "image", "sensor"),
    )

    /** Pola, w których można podać kilka encji. */
    val LISTS = setOf("light", "window")

    /** Dane, które plan może dołączyć do włączenia światła. */
    private val LIGHT_DATA = listOf("brightness_pct", "hs_color", "color_temp_kelvin", "effect")
    private val SERVICES = mapOf(
        "homeassistant" to setOf("turn_on", "turn_off", "toggle"),
        "light" to setOf("turn_on", "turn_off"),
    )

    private const val FILE = "plan.js"
    private const val HEAD = "/*MD-PLAN "
    private const val MAX_HEAD = 16 * 1024
    private val KEY = Regex("[a-z][a-z0-9_]{0,39}")
    private val TAG = Regex("[a-z][a-z0-9]*(-[a-z0-9]+)+")
    private val ENTITY = Regex("[a-z0-9_]+\\.[a-z0-9_]+")

    fun file(context: Context) = File(context.filesDir, FILE)

    /** Opis zapisanego planu; null, gdy go nie ma. */
    @Synchronized
    fun info(context: Context): JSONObject? {
        val file = file(context)
        if (!file.isFile) return null
        val head = ByteArray(MAX_HEAD)
        val length = file.inputStream().use { it.read(head) }
        return describe(head, length)
    }

    /** true: plan jest wgrany i włączony. */
    fun active(context: Context, prefs: Prefs) = prefs.planMode != OFF && file(context).isFile

    /** Zapisuje przesłany plik. Zwraca opis błędu albo null. */
    @Synchronized
    fun save(context: Context, data: ByteArray): String? {
        if (describe(data, data.size) == null) return "To nie jest plik planu"
        val target = file(context)
        val temporary = File(target.parentFile, "$FILE.tmp")
        try {
            temporary.writeBytes(data)
            if (!temporary.renameTo(target)) {
                target.delete()
                if (!temporary.renameTo(target)) return "Nie można zapisać planu"
            }
        } finally {
            temporary.delete()
        }
        return null
    }

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }

    /** Czyta opis z pierwszego wiersza pliku; null, gdy to nie jest plan. */
    fun describe(data: ByteArray, length: Int): JSONObject? {
        val end = minOf(length, MAX_HEAD, data.size)
        if (end <= 0) return null
        val line = String(data, 0, end, Charsets.UTF_8).substringBefore('\n').trim()
        if (!line.startsWith(HEAD) || !line.endsWith("*/")) return null
        val source = try {
            JSONObject(line.removePrefix(HEAD).removeSuffix("*/"))
        } catch (error: JSONException) {
            return null
        }
        val tag = source.optString("tag")
        if (!tag.matches(TAG)) return null
        val list = source.optJSONArray("rooms") ?: return null
        val rooms = JSONArray()
        for (i in 0 until minOf(list.length(), 60)) {
            val room = list.optJSONObject(i) ?: return null
            val key = room.optString("key")
            if (!key.matches(KEY)) return null
            rooms.put(
                JSONObject().put("key", key)
                    .put("name", room.optString("name").ifEmpty { key }.take(40))
                    .put("only", if (room.optString("only") == "light") "light" else "")
                    .put("tv", room.optBoolean("tv"))
            )
        }
        return JSONObject().put("tag", tag)
            .put("title", source.optString("title").ifEmpty { "Plan" }.take(40))
            .put("rooms", rooms)
    }

    /** Sprawdza przypisania z przeglądarki. Zwraca opis błędu albo null. */
    fun check(config: JSONObject): String? {
        if (config.length() > 60) return "Niepoprawny plan"
        for (key in config.keys()) {
            val room = config.opt(key) as? JSONObject
            if (!key.matches(KEY) || room == null) return "Niepoprawny plan"
            for (field in room.keys()) {
                val domains = FIELDS[field] ?: return "Niepoprawny plan"
                val value = room.opt(field)
                val ids = when {
                    field in LISTS && value is JSONArray && value.length() <= 20 ->
                        (0 until value.length()).map { value.opt(it) }
                    field !in LISTS && value is String -> listOf(value)
                    else -> return "Niepoprawny plan"
                }
                for (id in ids) {
                    if (id !is String || !id.matches(ENTITY) || id.substringBefore('.') !in domains) {
                        return "Niedozwolona encja w planie"
                    }
                }
            }
        }
        return null
    }

    /** Wszystkie encje przypisane na planie; z [field] tylko z tego pola. */
    fun entities(config: JSONObject, field: String? = null): Set<String> {
        val result = LinkedHashSet<String>()
        for (key in config.keys()) {
            val room = config.optJSONObject(key) ?: continue
            for (name in room.keys()) {
                if (field != null && name != field) continue
                when (val value = room.opt(name)) {
                    is JSONArray -> for (i in 0 until value.length()) result += value.optString(i)
                    is String -> result += value
                }
            }
        }
        result.remove("")
        return result
    }

    /** Polecenie z planu, które aplikacja może przekazać do Home Assistanta. */
    class Command(val domain: String, val service: String, val ids: List<String>, val data: JSONObject)

    /**
     * Plan to obcy skrypt, więc przepuszczamy tylko sterowanie światłami przypisanymi na planie.
     * null: polecenie odrzucone.
     */
    fun command(domain: String, service: String, data: JSONObject, allowed: Set<String>): Command? {
        if (SERVICES[domain]?.contains(service) != true) return null
        val ids = when (val target = data.opt("entity_id")) {
            is String -> listOf(target)
            is JSONArray -> (0 until target.length()).map { target.optString(it) }
            else -> return null
        }
        if (ids.isEmpty() || ids.any { it !in allowed }) return null
        if (domain == "light" && ids.any { !it.startsWith("light.") }) return null
        val passed = JSONObject()
        if (domain == "light" && service == "turn_on") {
            for (key in LIGHT_DATA) if (data.has(key)) passed.put(key, data.get(key))
        }
        return Command(domain, service, ids, passed)
    }
}
