package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.net.InetAddress

class PanelRouterTest {
    private val auth = WebAuth(object : PasswordStore {
        override var hash = ""
    }, iterations = 10)
    private var saved = 0
    private val router = PanelRouter(auth, object : PanelBackend {
        override fun config() = JSONObject().put("ha_url", "x")
        override fun save(changes: JSONObject): String? {
            saved++
            return null
        }
        override fun entities() = JSONObject()
        override fun diagnostics() = JSONObject()
        override fun logs() = ""
        override fun action(name: String) = if (name == "reconnect") "ok" else null
    }) { it.toByteArray() }

    private fun send(
        method: String,
        path: String,
        body: String = "",
        cookie: String? = null,
        host: String = "192.168.1.20:8765",
        csrf: Boolean = true,
    ) = router.handle(
        Request(
            method, path,
            buildMap {
                put("host", host)
                if (cookie != null) put("cookie", cookie)
                if (csrf) put(PanelRouter.CSRF_HEADER, "1")
            },
            body,
        )
    )

    private fun signIn(): String {
        auth.setFromMonitor("tajnehaslo")
        val reply = send("POST", "/api/login", """{"password":"tajnehaslo"}""")
        assertEquals(200, reply.status)
        val cookie = reply.headers.getValue("Set-Cookie")
        assertTrue("HttpOnly" in cookie && "SameSite=Strict" in cookie)
        return cookie.substringBefore(';')
    }

    @Test
    fun dataNeedsLogin() {
        for (path in listOf("config", "entities", "diagnostics", "logs")) {
            assertEquals(401, send("GET", "/api/$path").status)
        }
        assertEquals(401, send("POST", "/api/config", "{}").status)
        assertEquals(401, send("POST", "/api/plan").status)
        assertEquals(401, send("POST", "/api/action", """{"name":"reconnect"}""").status)
        assertEquals(0, saved)
        val cookie = signIn()
        assertEquals(200, send("GET", "/api/config", cookie = cookie).status)
        assertEquals(200, send("POST", "/api/config", "{}", cookie).status)
        assertEquals(400, send("POST", "/api/action", """{"name":"zle"}""", cookie).status)
        send("POST", "/api/logout", cookie = cookie)
        assertEquals(401, send("GET", "/api/config", cookie = cookie).status)
    }

    @Test
    fun foreignPagesAreRejected() {
        val cookie = signIn()
        assertEquals(403, send("POST", "/api/config", "{}", cookie, csrf = false).status)
        assertEquals(403, send("GET", "/api/config", cookie = cookie, host = "zla.example:8765").status)
        assertEquals(400, send("POST", "/api/config", "nie json", cookie).status)
        assertEquals(0, saved)
    }

    @Test
    fun openPanelStillRejectsForeignPages() {
        assertEquals(200, send("POST", "/api/setup", """{"password":""}""").status)
        assertEquals(200, send("GET", "/api/config").status)
        assertEquals(403, send("POST", "/api/config", "{}", csrf = false).status)
        assertEquals(403, send("GET", "/api/config", host = "zla.example").status)
    }

    @Test
    fun secretsDoNotFollowNewAddress() {
        val current = mapOf("ha_url" to "dom:8123", "token" to "tajny", "door_host" to "")
        fun check(json: String) = ConfigJson.redirects(JSONObject(json), current)
        assertNotNull(check("""{"ha_url":"obcy:8123"}"""))
        assertNull(check("""{"ha_url":"obcy:8123","token":"nowy"}"""))
        assertNull(check("""{"ha_url":"dom:8123","token":""}"""))
        assertNull(check("""{"door_host":"192.168.1.5"}"""))
    }

    @Test
    fun secondStationPasswordDoesNotFollowNewAddress() {
        val current = mapOf("door2_host" to "192.168.1.6", "door2_password" to "tajne")
        fun check(json: String) = ConfigJson.redirects(JSONObject(json), current)
        assertNotNull(check("""{"door2_host":"192.168.1.66"}"""))
        // Hasło pierwszej stacji nie potwierdza adresu drugiej
        assertNotNull(check("""{"door2_host":"192.168.1.66","door_password":"inne"}"""))
        assertNull(check("""{"door2_host":"192.168.1.66","door2_password":"tajne"}"""))
        assertNull(check("""{"door2_host":"192.168.1.6"}"""))
    }

    @Test
    fun onlyKnownFilesAreServed() {
        assertEquals("index.html", String(send("GET", "/").body))
        assertEquals(404, send("GET", "/../shared_prefs/mdha.xml").status)
    }

    @Test
    fun onlyHomeNetwork() {
        fun local(address: String) = HttpServer.isLocal(InetAddress.getByName(address))
        assertTrue(local("192.168.1.5"))
        assertTrue(local("10.0.0.1"))
        assertTrue(local("100.100.1.1"))
        assertTrue(local("127.0.0.1"))
        assertTrue(local("fd00::1"))
        assertFalse(local("8.8.8.8"))
        assertFalse(local("100.200.0.1"))
    }

    @Test
    fun configIsChecked() {
        val groups = mapOf("lights" to listOf("light"))
        fun check(json: String) = ConfigJson.check(JSONObject(json), groups)
        assertNull(check("""{"ha_url":"a","door_number":2,"selection":{"lights":["light.salon"]}}"""))
        assertNotNull(check("""{"door_number":"2"}"""))
        assertNotNull(check("""{"ring_volume":101}"""))
        assertNull(check("""{"ring_sound":"gong"}"""))
        assertNotNull(check("""{"ring_sound":"syrena"}"""))
        assertNull(check("""{"door2_name":"Brama","door2_number":2,"door2_ring_sound":"gong"}"""))
        assertNotNull(check("""{"door2_number":0}"""))
        assertNotNull(check("""{"door2_ring_sound":"syrena"}"""))
        assertNotNull(check("""{"door2_password":"a\nb"}"""))
        assertNotNull(check("""{"sub_stream":1}"""))
        assertNotNull(check("""{"ha_url":"a\nb"}"""))
        assertNotNull(check("""{"selection":{"lights":["switch.pompa"]}}"""))
        assertNotNull(check("""{"selection":{"lights":["light.a\nlight.b"]}}"""))
        assertNotNull(check("""{"selection":{"inne":[]}}"""))
    }
}
