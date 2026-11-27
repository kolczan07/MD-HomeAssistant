package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityTest {
    // Kształt zdarzeń polecenia subscribe_entities z Home Assistanta
    @Test
    fun appliesAddChangeAndRemove() {
        val states = HashMap<String, Entity>()
        Entity.apply(
            states,
            JSONObject(
                """{"a":{"climate.dom":{"s":"heat","a":{"temperature":21,
                "current_temperature":20.5,"hvac_action":"heating"},"c":"x","lc":1}}}"""
            ),
        )
        assertEquals("20,5°C", states["climate.dom"]!!.reading())
        Entity.apply(
            states,
            JSONObject(
                """{"c":{"climate.dom":{"+":{"a":{"temperature":22},"lu":2},
                "-":{"a":["hvac_action"]}}}}"""
            ),
        )
        val changed = states["climate.dom"]!!
        assertEquals("heat", changed.state)
        assertEquals(22.0, changed.setpoint()!!.value, 0.0)
        assertNull(changed.text("hvac_action"))
        Entity.apply(states, JSONObject("""{"r":["climate.dom"]}"""))
        assertTrue(states.isEmpty())
    }

    @Test
    fun setpointStaysInRange() {
        val entity = Entity(
            "number.cwu", "54", JSONObject("""{"min":30,"max":55,"step":0.5,"unit_of_measurement":"°C"}""")
        )
        val setpoint = entity.setpoint()!!
        assertEquals(54.5, setpoint.moved(54.0, 1), 0.0)
        assertEquals(55.0, setpoint.moved(55.0, 1), 0.0)
        assertEquals(30.0, setpoint.moved(30.0, -1), 0.0)
        assertEquals("54°C", entity.reading())
    }

    @Test
    fun unavailableHasNoValues() {
        val entity = Entity("climate.dom", "unavailable", JSONObject("""{"temperature":21}"""))
        assertNull(entity.setpoint())
        assertNull(entity.reading())
    }

    @Test
    fun formatsPolishNumbers() {
        assertEquals("21,4", Format.number(21.4))
        assertEquals("46", Format.number(46.0))
        assertEquals("0,25", Format.number(0.25))
        assertEquals("1,2 kW", Format.value(1.2, "kW"))
    }
}
