package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.mdinstal.mdha.web.ConfigJson
import pl.mdinstal.mdha.web.HttpServer
import pl.mdinstal.mdha.web.PanelBackend
import pl.mdinstal.mdha.web.PanelRouter
import pl.mdinstal.mdha.web.PasswordStore
import pl.mdinstal.mdha.web.Request
import pl.mdinstal.mdha.web.WebAuth

class LookConfigTest {
    private fun check(vararg pairs: Pair<String, Any>) =
        ConfigJson.check(JSONObject(mapOf(*pairs)), emptyMap())

    @Test
    fun knownThemesAccentsAndScenesPass() {
        assertNull(check("theme" to "amoled", "accent" to "blue", "wallpaper_scene" to "city"))
        assertNull(check("wallpaper_mode" to "photo", "wallpaper_everywhere" to true))
    }

    @Test
    fun unknownChoicesAreRejected() {
        assertNotNull(check("theme" to "neon"))
        assertNotNull(check("accent" to "szary"))
        assertNotNull(check("wallpaper_scene" to "kosmos"))
        assertNotNull(check("wallpaper_mode" to "film"))
        assertNotNull(check("wallpaper_everywhere" to "tak"))
    }

    private val auth = WebAuth(object : PasswordStore {
        override var hash = ""
    }, iterations = 10)
    private var photo: ByteArray? = null
    private val router = PanelRouter(auth, object : PanelBackend {
        override fun config() = JSONObject()
        override fun save(changes: JSONObject): String? = null
        override fun entities() = JSONObject()
        override fun diagnostics() = JSONObject()
        override fun logs() = ""
        override fun action(name: String): String? = null
        override fun wallpaperSave(data: ByteArray): String? {
            if (data.size < 4) return "To nie jest obraz"
            photo = data
            return null
        }

        override fun wallpaper() = photo
    }) { it.toByteArray() }

    private fun send(
        method: String,
        bytes: ByteArray = ByteArray(0),
        cookie: String? = null,
        csrf: Boolean = true,
    ) = router.handle(
        Request(
            method, "/api/wallpaper",
            buildMap {
                put("host", "192.168.1.20:8765")
                if (cookie != null) put("cookie", cookie)
                if (csrf) put(PanelRouter.CSRF_HEADER, "1")
            },
            "", bytes,
        )
    )

    private fun signIn(): String {
        auth.setFromMonitor("tajnehaslo")
        val reply = router.handle(
            Request(
                "POST", "/api/login",
                mapOf("host" to "192.168.1.20:8765", PanelRouter.CSRF_HEADER to "1"),
                """{"password":"tajnehaslo"}""",
            )
        )
        return reply.headers.getValue("Set-Cookie").substringBefore(';')
    }

    @Test
    fun photoNeedsLoginAndCsrfHeader() {
        val data = byteArrayOf(1, 2, 3, 4, 5)
        assertEquals(401, send("POST", data).status)
        assertEquals(401, send("GET").status)
        val cookie = signIn()
        assertEquals(403, send("POST", data, cookie, csrf = false).status)
        assertNull(photo)
    }

    @Test
    fun uploadedPhotoIsStoredAndServed() {
        val cookie = signIn()
        assertEquals(404, send("GET", cookie = cookie).status)
        assertEquals(400, send("POST", cookie = cookie).status)
        assertEquals(400, send("POST", byteArrayOf(1), cookie).status)
        val data = byteArrayOf(9, 8, 7, 6, 5)
        assertEquals(200, send("POST", data, cookie).status)
        val reply = send("GET", cookie = cookie)
        assertEquals(200, reply.status)
        assertEquals("image/jpeg", reply.type)
        assertTrue(data.contentEquals(reply.body))
    }

    @Test
    fun uploadsMayBeLargerThanOrdinaryRequests() {
        assertTrue(HttpServer.MAX_UPLOAD > HttpServer.MAX_BODY)
        assertEquals(setOf("/api/wallpaper", "/api/plan"), HttpServer.UPLOAD_PATHS)
    }
}
