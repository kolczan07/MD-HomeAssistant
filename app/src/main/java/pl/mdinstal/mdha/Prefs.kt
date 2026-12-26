package pl.mdinstal.mdha

import android.content.Context
import org.json.JSONException
import org.json.JSONObject

/** Ustawienia zapisane tylko na tym urządzeniu. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("mdha", Context.MODE_PRIVATE)

    var haUrl: String
        get() = text("ha_url")
        set(value) = put("ha_url", normalizeUrl(value))

    var token: String
        get() = text("token")
        set(value) = put("token", value.filterNot { it.isWhitespace() })

    /** Ustawienia jednego wejścia; pierwsze korzysta z dawnych kluczy. */
    inner class Door(private val slot: Int) {
        private val prefix = if (slot == 0) "door" else "door${slot + 1}"

        var name: String
            get() = text("${prefix}_name").ifEmpty { Lang.tr(Doors.defaultName(slot)) }
            set(value) = put("${prefix}_name", value.trim().take(20))

        var host: String
            get() = text("${prefix}_host")
            set(value) = put("${prefix}_host", value.trim())

        var user: String
            get() = text("${prefix}_user").ifEmpty { "admin" }
            set(value) = put("${prefix}_user", value.trim())

        var password: String
            get() = text("${prefix}_password")
            set(value) = put("${prefix}_password", value)

        /** Numer zamka otwieranego przyciskiem. */
        var number: Int
            get() = store.getInt("${prefix}_number", 1)
            set(value) = store.edit().putInt("${prefix}_number", value.coerceAtLeast(1)).apply()

        /** Klucz dzwonka tego wejścia, patrz [Chime]. */
        var chime: String
            get() = text(chimeKey).ifEmpty {
                if (slot == 0) Chime.DING_DONG.key else Chime.WESTMINSTER.key
            }
            set(value) = put(chimeKey, value)

        private val chimeKey get() = if (slot == 0) "ring_sound" else "${prefix}_ring_sound"

        /** Przypisany wpis integracji w HA. */
        var entry: String
            get() = text("${prefix}_entry")
            set(value) = put("${prefix}_entry", value)
    }

    private val doors = List(Doors.COUNT) { Door(it) }

    fun door(slot: Int): Door = doors[slot]

    /** true: strumień pomocniczy (102), false: główny (101). */
    var subStream: Boolean
        get() = store.getBoolean("sub_stream", false)
        set(value) = store.edit().putBoolean("sub_stream", value).apply()

    var ringVolume: Int
        get() = store.getInt("ring_volume", 90)
        set(value) = store.edit().putInt("ring_volume", value.coerceIn(0, 100)).apply()

    /** true: źródło „rozmowa” (z usuwaniem echa), false: zwykły mikrofon. */
    var voiceMic: Boolean
        get() = store.getBoolean("voice_mic", true)
        set(value) = store.edit().putBoolean("voice_mic", value).apply()

    /** true: rozmowa bez przycisku, false: „przytrzymaj i mów”. */
    var autoTalk: Boolean
        get() = store.getBoolean("auto_talk", true)
        set(value) = store.edit().putBoolean("auto_talk", value).apply()

    var micSensitivity: Int
        get() = store.getInt("mic_sensitivity", 50)
        set(value) = store.edit().putInt("mic_sensitivity", value.coerceIn(0, 100)).apply()

    /** Wybrane encje grupy, w kolejności zaznaczania. */
    fun selection(group: Group): List<String> =
        text("selection_${group.key}").split('\n').filter { it.isNotEmpty() }

    fun setSelection(group: Group, ids: List<String>) =
        put("selection_${group.key}", ids.joinToString("\n"))

    /** Motyw kolorystyczny, patrz [Themes.Base]. */
    /** Język interfejsu: „pl” (domyślnie) albo „en”. */
    var language: String
        get() = if (text("language") == "en") "en" else "pl"
        set(value) {
            put("language", value)
            Lang.code = value
        }

    var theme: String
        get() = text("theme").ifEmpty { Themes.Base.NAVY.key }
        set(value) = put("theme", value)

    /** Kolor akcentu, patrz [Themes.Accent]. */
    var accent: String
        get() = text("accent").ifEmpty { Themes.Accent.ORANGE.key }
        set(value) = put("accent", value)

    /** Tapeta ekranu głównego: „scene” (scena w aplikacji) albo „photo” (własne zdjęcie). */
    var wallpaperMode: String
        get() = text("wallpaper_mode").ifEmpty { "scene" }
        set(value) = put("wallpaper_mode", value)

    /** Klucz sceny, patrz [Scenes.Scene]. */
    var wallpaperScene: String
        get() = text("wallpaper_scene").ifEmpty { Scenes.Scene.HILLS.key }
        set(value) = put("wallpaper_scene", value)

    /** true: tapeta, przyciemniona, także na pozostałych ekranach. */
    var wallpaperEverywhere: Boolean
        get() = store.getBoolean("wallpaper_everywhere", false)
        set(value) = store.edit().putBoolean("wallpaper_everywhere", value).apply()

    /** Plan domu: „off”, „tile” albo „lights”, patrz [Plan]. */
    var planMode: String
        get() = text("plan_mode").ifEmpty { Plan.OFF }
        set(value) = put("plan_mode", value)

    /** Encje przypisane do pomieszczeń planu. */
    var planConfig: JSONObject
        get() = try {
            JSONObject(text("plan_config").ifEmpty { "{}" })
        } catch (error: JSONException) {
            JSONObject()
        }
        set(value) = put("plan_config", value.toString())

    /** Monitor jako głośnik Music Assistant. */
    var playerEnabled: Boolean
        get() = store.getBoolean("player_enabled", false)
        set(value) = store.edit().putBoolean("player_enabled", value).apply()

    /** commit: używane tuż przed zakończeniem procesu po awarii. */
    fun disablePlayerNow() {
        store.edit().putBoolean("player_enabled", false).commit()
    }

    var playerName: String
        get() = text("player_name").ifEmpty { "Monitor" }
        set(value) = put("player_name", value.trim())

    /** Pusty: ten sam adres co Home Assistant. */
    var maAddress: String
        get() = text("ma_address")
        set(value) = put("ma_address", value.trim())

    /** Skrót hasła panelu WWW; pusty: jeszcze nie ustawione. */
    var webPassword: String
        get() = text("web_password")
        set(value) = put("web_password", value)

    var pairingToken: String
        get() = text("pairing_token")
        set(value) = put("pairing_token", value)

    var currentPlayer: String
        get() = text("current_player")
        set(value) = put("current_player", value)

    /** Czasy ostatnich awarii, do samoczynnego wyłączenia trybu ekranu startowego. */
    var crashTimes: List<Long>
        get() = text("crash_times").split(',').mapNotNull { it.toLongOrNull() }
        set(value) {
            store.edit().putString("crash_times", value.joinToString(",")).commit()
        }

    var lastUpdateCheck: Long
        get() = store.getLong("last_update_check", 0)
        set(value) = store.edit().putLong("last_update_check", value).apply()

    var lastCrash: String
        get() = text("last_crash")
        // commit: proces zaraz się zakończy
        set(value) {
            store.edit().putString("last_crash", value).commit()
        }

    val configured: Boolean
        get() = haUrl.isNotEmpty() && token.isNotEmpty()

    private fun text(key: String): String = store.getString(key, "") ?: ""

    private fun put(key: String, value: String) = store.edit().putString(key, value).apply()

    companion object {
        fun normalizeUrl(raw: String): String {
            val url = raw.trim().trimEnd('/')
            return when {
                url.isEmpty() -> ""
                url.startsWith("http://") || url.startsWith("https://") -> url
                else -> "http://$url"
            }
        }
    }
}
