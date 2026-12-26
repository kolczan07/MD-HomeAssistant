package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.mdinstal.mdha.web.ConfigJson

class PlanTest {
    private val head = """/*MD-PLAN {"tag":"moj-plan","title":"Parter","rooms":[""" +
        """{"key":"salon","name":"Salon","tv":true},{"key":"lampki","name":"Lampki","only":"light"}]}*/"""

    private fun describe(text: String) = text.toByteArray().let { Plan.describe(it, it.size) }

    @Test
    fun planIsRecognisedByItsFirstLine() {
        val plan = describe("$head\n(()=>{})();")!!
        assertEquals("moj-plan", plan.getString("tag"))
        assertEquals("Parter", plan.getString("title"))
        assertEquals(2, plan.getJSONArray("rooms").length())
        assertTrue(plan.getJSONArray("rooms").getJSONObject(0).getBoolean("tv"))
        assertTrue(!plan.getJSONArray("rooms").getJSONObject(1).getBoolean("tv"))
        assertEquals("light", plan.getJSONArray("rooms").getJSONObject(1).getString("only"))
    }

    @Test
    fun otherFilesAreRejected() {
        assertNull(describe(""))
        assertNull(describe("alert(1)"))
        assertNull(describe("/*MD-PLAN zle*/"))
        assertNull(describe("""/*MD-PLAN {"tag":"x\" onload","rooms":[]}*/"""))
        assertNull(describe("""/*MD-PLAN {"tag":"moj-plan"}*/"""))
        assertNull(describe("""/*MD-PLAN {"tag":"moj-plan","rooms":[{"key":"A B"}]}*/"""))
    }

    @Test
    fun assignedEntitiesAreChecked() {
        fun check(plan: String) = ConfigJson.check(JSONObject("""{"plan_config":$plan}"""), emptyMap())
        assertNull(check("""{"salon":{"light":["light.a","switch.b"],"temperature":"sensor.t"}}"""))
        assertNull(check("""{"salon":{"tv":"media_player.telewizor"}}"""))
        assertNotNull(check("""{"salon":{"tv":"light.a"}}"""))
        assertNull(check("{}"))
        assertNotNull(check("""{"salon":{"light":["lock.drzwi"]}}"""))
        assertNotNull(check("""{"salon":{"light":"light.a"}}"""))
        assertNotNull(check("""{"salon":{"inne":["light.a"]}}"""))
        assertNotNull(check("""{"salon":{"temperature":"sensor.a\nsensor.b"}}"""))
        assertNotNull(check("""{"SALON":{}}"""))
        assertNotNull(check("[]"))
        assertNotNull(ConfigJson.check(JSONObject("""{"plan_mode":"inny"}"""), emptyMap()))
        assertNull(ConfigJson.check(JSONObject("""{"plan_mode":"tile"}"""), emptyMap()))
    }

    @Test
    fun entitiesAreCollectedFromAllRooms() {
        val config = JSONObject(
            """{"salon":{"light":["light.a"],"temperature":"sensor.t"},"hol":{"light":["light.a","switch.b"]}}"""
        )
        assertEquals(setOf("light.a", "switch.b", "sensor.t"), Plan.entities(config))
        assertEquals(setOf("light.a", "switch.b"), Plan.entities(config, "light"))
    }

    @Test
    fun planControlsOnlyItsOwnLights() {
        val allowed = setOf("light.a", "switch.b")
        fun send(domain: String, service: String, data: String) =
            Plan.command(domain, service, JSONObject(data), allowed)

        val command = send("light", "turn_on", """{"entity_id":"light.a","brightness_pct":40,"flash":"long"}""")!!
        assertEquals(listOf("light.a"), command.ids)
        assertEquals(40, command.data.getInt("brightness_pct"))
        assertTrue(!command.data.has("flash") && !command.data.has("entity_id"))
        assertEquals(2, send("homeassistant", "turn_off", """{"entity_id":["light.a","switch.b"]}""")!!.ids.size)

        assertNull(send("homeassistant", "turn_on", """{"entity_id":["light.a","lock.drzwi"]}"""))
        assertNull(send("homeassistant", "restart", """{"entity_id":"light.a"}"""))
        assertNull(send("lock", "unlock", """{"entity_id":"light.a"}"""))
        assertNull(send("light", "turn_on", """{"entity_id":"switch.b"}"""))
        assertNull(send("light", "turn_on", "{}"))
    }
}
