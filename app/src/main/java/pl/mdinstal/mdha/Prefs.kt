package pl.mdinstal.mdha

import android.content.Context

/** Ustawienia zapisane tylko na tym urządzeniu. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("mdha", Context.MODE_PRIVATE)

    var haUrl: String
        get() = text("ha_url")
        set(value) = put("ha_url", normalizeUrl(value))

    var token: String
        get() = text("token")
        set(value) = put("token", value.filterNot { it.isWhitespace() })

    var doorHost: String
        get() = text("door_host")
        set(value) = put("door_host", value.trim())

    var doorUser: String
        get() = text("door_user").ifEmpty { "admin" }
        set(value) = put("door_user", value.trim())

    var doorPassword: String
        get() = text("door_password")
        set(value) = put("door_password", value)

    /** true: strumień pomocniczy (102), false: główny (101). */
    var subStream: Boolean
        get() = store.getBoolean("sub_stream", false)
        set(value) = store.edit().putBoolean("sub_stream", value).apply()

    var doorNumber: Int
        get() = store.getInt("door_number", 1)
        set(value) = store.edit().putInt("door_number", value.coerceAtLeast(1)).apply()

    var ringVolume: Int
        get() = store.getInt("ring_volume", 90)
        set(value) = store.edit().putInt("ring_volume", value.coerceIn(0, 100)).apply()

    /** Klucz wybranego dzwonka, patrz [Chime]. */
    var ringSound: String
        get() = text("ring_sound").ifEmpty { Chime.DING_DONG.key }
        set(value) = put("ring_sound", value)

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
