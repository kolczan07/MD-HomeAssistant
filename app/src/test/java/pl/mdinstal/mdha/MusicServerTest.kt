package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicServerTest {
    @Test
    fun emptyAddressUsesHaHostWithMusicAssistantPorts() {
        val server = MusicServer.parse("", "http://192.168.1.10:8123")!!
        assertEquals("http://192.168.1.10:8095/info", server.infoUrl)
        assertEquals("ws://192.168.1.10:8927/sendspin", server.playerUrl)
    }

    @Test
    fun ownAddressWins() {
        assertEquals(MusicServer("10.0.0.5", 8095), MusicServer.parse(" 10.0.0.5 ", "http://ha:8123"))
        assertEquals(MusicServer("ma.local", 9000), MusicServer.parse("http://ma.local:9000", ""))
        assertNull(MusicServer.parse("", ""))
    }

    @Test
    fun wireFollowsServerVersion() {
        fun wire(version: String, schema: Int) = MusicServer.newWire(
            JSONObject().put("server_version", version).put("schema_version", schema)
        )
        assertEquals(false, wire("2.10.6", 45))
        assertEquals(true, wire("2.10.13", 45))
        assertEquals(true, wire("2.11.0b11", 96))
        assertNull(MusicServer.newWire(JSONObject()))
    }
}
