package pl.mdinstal.mdha.web

import pl.mdinstal.mdha.Lang
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** To, co panel potrafi odczytać i zmienić w aplikacji. Wywoływane z wątków serwera. */
interface PanelBackend {
    fun config(): JSONObject

    /** Zapisuje podane pola. Zwraca opis błędu albo null. */
    fun save(changes: JSONObject): String?

    /** Lista encji z Home Assistant: `{"entities": [...]}` albo `{"error": "..."}`. */
    fun entities(): JSONObject

    fun diagnostics(): JSONObject

    fun logs(): String

    /** Wykonuje czynność i zwraca komunikat dla użytkownika; null: nie ma takiej. */
    fun action(name: String): String?

    /** Zapisuje zdjęcie tapety (bajty obrazu). Zwraca opis błędu albo null. */
    fun wallpaperSave(data: ByteArray): String? = "Tapeta ze zdjęcia jest niedostępna"

    /** Zapisane zdjęcie tapety jako JPEG; null, gdy go nie ma. */
    fun wallpaper(): ByteArray? = null

    /** Zapisuje plik planu domu. Zwraca opis błędu albo null. */
    fun planSave(data: ByteArray): String? = "Plan domu jest niedostępny"

    /** Nazwy kamer do podglądu w panelu, w kolejności numerów. */
    fun cameras(): List<String> = emptyList()

    /** Aktualne zdjęcie kamery o podanym numerze jako JPEG; null, gdy go nie ma. */
    fun camera(index: Int): ByteArray? = null
}

/** Adresy panelu WWW, logowanie i zabezpieczenia przed obcymi stronami. */
class PanelRouter(
    private val auth: WebAuth,
    private val backend: PanelBackend,
    /** Plik strony z zasobów aplikacji. */
    private val asset: (String) -> ByteArray,
) {
    fun handle(request: Request): Response {
        // Obca domena wskazująca na adres monitora (DNS rebinding) nie przejdzie
        if (!allowedHost(request.headers["host"])) {
            return text(403, "Otwórz panel po adresie IP monitora.")
        }
        if (request.method == "GET") {
            FILES[request.path]?.let { (name, type) ->
                var content = asset(name)
                // Panel czyta język z <html lang>; polski jest domyślny
                if (name == "index.html" && Lang.isEnglish) {
                    content = String(content, Charsets.UTF_8)
                        .replace("<html lang=\"pl\">", "<html lang=\"en\">").toByteArray()
                }
                return Response(200, type, content)
            }
        }
        if (!request.path.startsWith("/api/")) return text(404, "Nie ma takiej strony")
        val session = request.cookie(COOKIE)
        // Numer kamery jest w adresie, bo zapytania (?t=) nie trafiają do routera
        val cameraIndex = request.path.removePrefix("/api/camera/").toIntOrNull()
            .takeIf { request.path.startsWith("/api/camera/") }
        val route = if (cameraIndex != null) "${request.method} camera"
        else "${request.method} ${request.path.removePrefix("/api/")}"
        var body = JSONObject()
        if (request.method == "POST") {
            // Nagłówek, którego obca strona nie wyśle bez zgody (CORS)
            if (request.headers[CSRF_HEADER] != "1") return error(403, "Odrzucone żądanie")
            if (request.body.isNotBlank()) {
                body = try {
                    JSONObject(request.body)
                } catch (error: JSONException) {
                    return error(400, "Niepoprawne dane")
                }
            }
        }
        when (route) {
            "GET state" -> return json(
                JSONObject().put("configured", auth.configured).put("open", auth.open)
                    .put("logged", auth.valid(session))
            )
            "POST setup" -> return signIn(auth.setup(body.optString("password")))
            "POST login" -> return signIn(auth.login(body.optString("password")))
        }
        if (!auth.valid(session)) return error(401, "Zaloguj się")
        return when (route) {
            "POST logout" -> {
                auth.logout(session)
                json(JSONObject(), cookie("", 0))
            }
            "POST password" -> signIn(auth.change(body.optString("old"), body.optString("password")))
            "GET config" -> json(backend.config())
            "POST config" -> backend.save(body)?.let { error(400, it) }
                ?: json(JSONObject().put("message", Lang.tr("Zapisano")))
            "GET entities" -> json(backend.entities())
            "GET wallpaper" -> backend.wallpaper()
                ?.let { Response(200, "image/jpeg", it) } ?: error(404, "Nie ma zdjęcia")
            "POST wallpaper" -> if (request.bytes.isEmpty()) error(400, "Nie wysłano zdjęcia")
            else backend.wallpaperSave(request.bytes)?.let { error(400, it) }
                ?: json(JSONObject().put("message", Lang.tr("Zdjęcie zapisane")))
            "POST plan" -> if (request.bytes.isEmpty()) error(400, "Nie wysłano pliku")
            else backend.planSave(request.bytes)?.let { error(400, it) }
                ?: json(JSONObject().put("message", Lang.tr("Plan zapisany")))
            "GET cameras" -> json(JSONObject().put("cameras", JSONArray(backend.cameras())))
            "GET camera" -> backend.camera(cameraIndex ?: -1)
                ?.let { Response(200, "image/jpeg", it) } ?: error(404, "Brak obrazu")
            "GET diagnostics" -> json(backend.diagnostics())
            "GET logs" -> Response(
                200, "text/plain; charset=utf-8", backend.logs().toByteArray(),
                mapOf("Content-Disposition" to "attachment; filename=\"md-home-dziennik.txt\""),
            )
            "POST action" -> backend.action(body.optString("name"))
                ?.let { json(JSONObject().put("message", it)) }
                ?: error(400, "Nieznana czynność")
            else -> error(404, "Nie ma takiego adresu")
        }
    }

    private fun signIn(result: WebAuth.Result): Response = when (result) {
        is WebAuth.Result.Ok -> json(JSONObject(), cookie(result.session, 12 * 3600))
        // 400, a nie 401: strona pokazuje komunikat zamiast wracać do logowania
        is WebAuth.Result.Error -> error(400, result.message)
    }

    private fun cookie(value: String, seconds: Int) = mapOf(
        "Set-Cookie" to "$COOKIE=$value; Path=/; Max-Age=$seconds; HttpOnly; SameSite=Strict"
    )

    private fun json(data: JSONObject, headers: Map<String, String> = emptyMap()) = Response(
        200, "application/json; charset=utf-8", data.toString().toByteArray(), headers
    )

    private fun error(status: Int, message: String) = Response(
        status, "application/json; charset=utf-8",
        JSONObject().put("error", Lang.tr(message)).toString().toByteArray(),
    )

    private fun text(status: Int, message: String) =
        Response(status, "text/plain; charset=utf-8", Lang.tr(message).toByteArray())

    companion object {
        const val COOKIE = "mdh_session"
        const val CSRF_HEADER = "x-md-home"

        private val FILES = mapOf(
            "/" to ("index.html" to "text/html; charset=utf-8"),
            "/panel.css" to ("panel.css" to "text/css; charset=utf-8"),
            "/panel.js" to ("panel.js" to "text/javascript; charset=utf-8"),
        )

        /** Tylko adres IP albo localhost, z portem lub bez. */
        fun allowedHost(host: String?): Boolean {
            if (host.isNullOrEmpty()) return false
            val name = if (host.startsWith("[")) {
                return host.substringAfter(']').matches(Regex("(:\\d{1,5})?"))
            } else {
                host.substringBefore(':')
            }
            return name == "localhost" || name.matches(Regex("(\\d{1,3}\\.){3}\\d{1,3}"))
        }
    }
}
