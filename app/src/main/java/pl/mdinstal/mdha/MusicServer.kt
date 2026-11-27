package pl.mdinstal.mdha

import org.json.JSONObject
import java.net.URI

/** Adresy serwera Music Assistant i dobór odmiany protokołu do jego wersji. */
data class MusicServer(val host: String, val webPort: Int) {
    val infoUrl get() = "http://$host:$webPort/info"
    val playerUrl get() = "ws://$host:$PLAYER_PORT/sendspin"

    companion object {
        const val PLAYER_PORT = 8927
        private const val WEB_PORT = 8095

        /** Pusty adres oznacza ten sam komputer co Home Assistant (dodatek w HA). */
        fun parse(address: String, haUrl: String): MusicServer? {
            val own = address.trim()
            val text = own.ifEmpty { haUrl.trim() }
            if (text.isEmpty()) return null
            val uri = try {
                URI(if ("://" in text) text else "http://$text")
            } catch (error: Exception) {
                return null
            }
            val host = uri.host ?: return null
            // Port z adresu HA dotyczy HA, nie Music Assistant
            val port = if (own.isNotEmpty() && uri.port > 0) uri.port else WEB_PORT
            return MusicServer(host, port)
        }

        /**
         * Czy serwer mówi nowszą odmianą Sendspin (MA 2.10.7 i nowsze). Tak samo wybiera
         * oficjalna aplikacja Music Assistant. `null`: odpowiedź nie jest z Music Assistant.
         */
        fun newWire(info: JSONObject): Boolean? {
            if (!info.has("server_version")) return null
            if (info.optInt("schema_version") >= 96) return true
            val patch = Regex("""^2\.10\.(\d+)""")
                .find(info.optString("server_version"))?.groupValues?.get(1)?.toIntOrNull()
            return patch != null && patch >= 7
        }
    }
}
