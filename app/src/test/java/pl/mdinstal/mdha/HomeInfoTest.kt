package pl.mdinstal.mdha

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeInfoTest {
    private fun entity(id: String, state: String, attributes: String = "{}") =
        Entity(id, state, JSONObject(attributes))

    @Test
    fun sunDecidesAboutNightAndClockIsTheFallback() {
        assertFalse(HomeInfo.isNight("above_horizon", 23))
        assertTrue(HomeInfo.isNight("below_horizon", 12))
        assertTrue(HomeInfo.isNight(null, 5))
        assertFalse(HomeInfo.isNight(null, 6))
        assertFalse(HomeInfo.isNight("unavailable", 19))
        assertTrue(HomeInfo.isNight(null, 20))
    }

    @Test
    fun temperaturePrefersThermostatThenTemperatureSensor() {
        val humidity = entity("sensor.humidity", "55", """{"unit_of_measurement":"%"}""")
        val sensor = entity(
            "sensor.hall", "19.5",
            """{"device_class":"temperature","unit_of_measurement":"°C"}""",
        )
        val climate = entity("climate.dom", "heat", """{"current_temperature":21.5}""")
        assertEquals("21,5°C", HomeInfo.temperature(listOf(humidity, sensor, climate)))
        assertEquals("19,5°C", HomeInfo.temperature(listOf(humidity, sensor)))
        assertNull(HomeInfo.temperature(listOf(humidity)))
    }

    @Test
    fun outsideReadsWeatherAndSkipsUnavailable() {
        val broken = entity("sensor.out", "unavailable", """{"unit_of_measurement":"°C"}""")
        val weather = entity(
            "weather.home", "cloudy", """{"temperature":3,"temperature_unit":"°C"}"""
        )
        val sensor = entity(
            "sensor.garden", "1.5",
            """{"device_class":"temperature","unit_of_measurement":"°C"}""",
        )
        assertEquals("3°C", HomeInfo.outside(listOf(broken, weather)))
        assertEquals("1,5°C", HomeInfo.outside(listOf(weather, sensor)))
        assertNull(HomeInfo.outside(listOf(broken)))
        assertEquals("1,5°", HomeInfo.short("1,5°C"))
        assertEquals("40 %", HomeInfo.short("40 %"))
    }
}
