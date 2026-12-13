package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.mdinstal.mdha.web.PanelBackend
import pl.mdinstal.mdha.web.PanelRouter
import pl.mdinstal.mdha.web.PasswordStore
import pl.mdinstal.mdha.web.Request
import pl.mdinstal.mdha.web.WebAuth

class CameraRouterTest {
    private val auth = WebAuth(object : PasswordStore {
        override var hash = ""
    }, iterations = 10)
    private val frame = byteArrayOf(1, 2, 3)
    private val router = PanelRouter(auth, object : PanelBackend {
        override fun config() = JSONObject()
        override fun save(changes: JSONObject): String? = null
        override fun entities() = JSONObject()
        override fun diagnostics() = JSONObject()
        override fun logs() = ""
        override fun action(name: String): String? = null
        override fun cameras() = listOf("Drzwi", "Garaż")
        override fun camera(index: Int) = if (index == 1) frame else null
    }) { it.toByteArray() }

    private fun get(path: String, cookie: String? = null) = router.handle(
        Request("GET", path, buildMap {
            put("host", "192.168.1.20:8765")
            if (cookie != null) put("cookie", cookie)
        }, "")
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
    fun cameraNeedsLogin() {
        assertEquals(401, get("/api/cameras").status)
        assertEquals(401, get("/api/camera/1").status)
    }

    @Test
    fun listsCamerasAndServesFrames() {
        val cookie = signIn()
        val list = JSONObject(String(get("/api/cameras", cookie).body))
        assertEquals(2, list.getJSONArray("cameras").length())
        val reply = get("/api/camera/1", cookie)
        assertEquals(200, reply.status)
        assertEquals("image/jpeg", reply.type)
        assertTrue(frame.contentEquals(reply.body))
    }

    @Test
    fun unknownOrBrokenNumbersGiveNoPicture() {
        val cookie = signIn()
        assertEquals(404, get("/api/camera/0", cookie).status)
        assertEquals(404, get("/api/camera/7", cookie).status)
        assertEquals(404, get("/api/camera/abc", cookie).status)
    }
}
