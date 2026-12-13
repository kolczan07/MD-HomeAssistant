package pl.mdinstal.mdha

import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToLong

/** Stan jednej encji z Home Assistanta. */
data class Entity(val id: String, val state: String, val attributes: JSONObject) {
    val domain: String get() = id.substringBefore('.')
    val name: String get() = text("friendly_name") ?: id
    val unit: String get() = text("unit_of_measurement") ?: ""
    val available: Boolean get() = state != "unavailable" && state != "unknown"
    val isOn: Boolean get() = state == "on"
    val isThermostat: Boolean get() = domain == "climate" || domain == "water_heater"
    val isNumber: Boolean get() = domain == "number" || domain == "input_number"
    val isToggle: Boolean get() = domain == "light" || domain == "switch" || domain == "input_boolean"

    fun text(key: String): String? =
        if (attributes.isNull(key)) null else attributes.optString(key).ifEmpty { null }

    fun number(key: String): Double? =
        if (attributes.isNull(key)) null else attributes.optDouble(key).takeUnless { it.isNaN() }

    fun list(key: String): List<String> {
        val array = attributes.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).map { array.optString(it) }
    }

    /** Światło, któremu można ustawić jasność. */
    val dimmable: Boolean
        get() = domain == "light" &&
            list("supported_color_modes").any { it != "onoff" && it != "unknown" }

    /** Wartość zadana, jeśli encję można nastawiać. */
    fun setpoint(): Setpoint? {
        if (!available) return null
        return when {
            isThermostat -> number("temperature")?.let {
                Setpoint(
                    value = it,
                    min = number("min_temp") ?: -Double.MAX_VALUE,
                    max = number("max_temp") ?: Double.MAX_VALUE,
                    step = number("target_temp_step") ?: if (domain == "climate") 0.5 else 1.0,
                    unit = "°C",
                )
            }
            isNumber -> state.toDoubleOrNull()?.let {
                Setpoint(
                    value = it,
                    min = number("min") ?: -Double.MAX_VALUE,
                    max = number("max") ?: Double.MAX_VALUE,
                    step = number("step") ?: 1.0,
                    unit = unit,
                )
            }
            else -> null
        }
    }

    /** Odczyt do pokazania: temperatura bieżąca, wartość czujnika lub liczby. */
    fun reading(): String? {
        if (!available) return null
        return when {
            isThermostat -> number("current_temperature")?.let { Format.value(it, "°C") }
            domain == "sensor" || isNumber ->
                state.toDoubleOrNull()?.let { Format.value(it, unit) }
                    ?: Format.value(state, unit)
            domain == "weather" -> number("temperature")?.let {
                Format.value(it, text("temperature_unit") ?: "°C")
            }
            else -> null
        }
    }

    companion object {
        /** Nanosi zdarzenie polecenia subscribe_entities na mapę stanów. */
        fun apply(states: MutableMap<String, Entity>, event: JSONObject) {
            event.optJSONObject("a")?.let { added ->
                for (id in added.keys()) {
                    val data = added.getJSONObject(id)
                    states[id] = Entity(id, data.optString("s"), data.optJSONObject("a") ?: JSONObject())
                }
            }
            event.optJSONObject("c")?.let { changed ->
                for (id in changed.keys()) {
                    val old = states[id] ?: continue
                    val diff = changed.getJSONObject(id)
                    val plus = diff.optJSONObject("+")
                    val attributes = JSONObject(old.attributes.toString())
                    plus?.optJSONObject("a")?.let { for (key in it.keys()) attributes.put(key, it.get(key)) }
                    diff.optJSONObject("-")?.optJSONArray("a")?.let {
                        for (i in 0 until it.length()) attributes.remove(it.getString(i))
                    }
                    val state = if (plus != null && plus.has("s")) plus.getString("s") else old.state
                    states[id] = Entity(id, state, attributes)
                }
            }
            event.optJSONArray("r")?.let {
                for (i in 0 until it.length()) states.remove(it.getString(i))
            }
        }
    }
}

data class Setpoint(
    val value: Double,
    val min: Double,
    val max: Double,
    val step: Double,
    val unit: String,
) {
    /** Wartość o jeden krok w górę (1) lub w dół (-1), w dozwolonym zakresie. */
    fun moved(from: Double, direction: Int): Double {
        val next = ((from + direction * step) * 100).roundToLong() / 100.0
        return next.coerceIn(min, max)
    }
}

object Format {
    fun number(value: Double): String {
        val text = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
        return (if (text == "-0") "0" else text).replace('.', ',')
    }

    fun value(value: Double, unit: String): String = value(number(value), unit)

    fun value(text: String, unit: String): String = when {
        unit.isEmpty() -> text
        unit.startsWith("°") || unit == "%" -> "$text$unit"
        else -> "$text $unit"
    }

    /** Polskie nazwy trybów termostatu i bojlera; nieznane zostają bez zmian. */
    fun mode(mode: String): String = when (mode) {
        "off" -> Lang.tr("Wyłączone")
        "on" -> Lang.tr("Włączone")
        "heat" -> Lang.tr("Grzanie")
        "cool" -> Lang.tr("Chłodzenie")
        "heat_cool" -> Lang.tr("Grzanie i chłodzenie")
        "auto" -> "Auto"
        "dry" -> Lang.tr("Osuszanie")
        "fan_only" -> Lang.tr("Wentylator")
        "eco" -> Lang.tr("Eko")
        "electric" -> Lang.tr("Elektryczny")
        "gas" -> Lang.tr("Gaz")
        "heat_pump" -> Lang.tr("Pompa ciepła")
        "high_demand" -> Lang.tr("Duże zużycie")
        "performance" -> Lang.tr("Wydajny")
        else -> mode
    }
}
