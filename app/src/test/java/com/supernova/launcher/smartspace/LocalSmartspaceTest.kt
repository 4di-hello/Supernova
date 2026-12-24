package com.supernova.launcher.smartspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSmartspaceTest {

    @Test
    fun `parses Gadgetbridge weather JSON in Kelvin and converts to Celsius`() {
        val raw = """{"currentTemp":293,"currentCondition":"Partly cloudy",""" +
            """"location":"Berlin","timestamp":1700000000}"""
        val snap = BreezyWeatherBridge.parseGadgetbridgeWeather(raw, nowMs = 5_000L)

        assertNotNull(snap)
        assertEquals(20, snap!!.tempCelsius)
        assertEquals("Partly cloudy", snap.condition)
        assertEquals("Berlin", snap.location)
        assertEquals(5_000L, snap.receivedAtMs)
        assertEquals("20°C · Partly cloudy", BreezyWeatherBridge.formatSummary(snap, fahrenheit = false))
        assertEquals("68°F · Partly cloudy", BreezyWeatherBridge.formatSummary(snap, fahrenheit = true))
    }

    @Test
    fun `parses Celsius temp fallback and strips control characters`() {
        val raw = """{"temp":18.4,"condition":"Clear\n\tSky","location":"Munich"}"""
        val snap = BreezyWeatherBridge.parseGadgetbridgeWeather(raw, nowMs = 1_000L)

        assertNotNull(snap)
        assertEquals(18, snap!!.tempCelsius)
        assertEquals("Clear Sky", snap.condition)
    }

    @Test
    fun `rejects oversized, malformed, and out-of-range weather payloads`() {
        val pad = "a".repeat(BreezyWeatherBridge.MAX_WEATHER_JSON_CHARS)
        val huge = """{"currentTemp":290,"location":"$pad"}"""
        assertNull(BreezyWeatherBridge.parseGadgetbridgeWeather(huge))
        assertNull(BreezyWeatherBridge.parseGadgetbridgeWeather("not json"))
        assertNull(BreezyWeatherBridge.parseGadgetbridgeWeather("""{"currentTemp":9999}"""))
        assertNull(BreezyWeatherBridge.parseGadgetbridgeWeather("""{"currentTemp":-200}"""))
        assertNull(BreezyWeatherBridge.parseGadgetbridgeWeather("""{"location":"NoTemp"}"""))
    }

    @Test
    fun `weather freshness enforces 6-hour limit and rejects clock rewind`() {
        val snap = BreezyWeatherBridge.WeatherSnapshot(15, "Rain", "Hamburg", receivedAtMs = 10_000L)
        assertTrue(BreezyWeatherBridge.isFresh(snap, 10_000L))
        assertTrue(BreezyWeatherBridge.isFresh(snap, 10_000L + BreezyWeatherBridge.MAX_WEATHER_AGE_MS))
        assertFalse(BreezyWeatherBridge.isFresh(snap, 10_000L + BreezyWeatherBridge.MAX_WEATHER_AGE_MS + 1L))
        assertFalse(BreezyWeatherBridge.isFresh(snap, 9_999L))
    }

    @Test
    fun `compose prioritizes media over calendar and respects all feature toggles`() {
        val input = LocalSmartspace.SmartspaceInput(
            dateLine = "Mon, Dec 14",
            weatherText = "12°C · Cloudy",
            nextEvent = LocalSmartspace.EventLine("Standup", "10:00"),
            media = LocalSmartspace.MediaLine("Nightcall", "Kavinsky")
        )

        val full = LocalSmartspace.compose(input)
        assertEquals("Mon, Dec 14 · 12°C · Cloudy", full.primary)
        assertEquals("♪ Nightcall — Kavinsky", full.secondary)
        assertEquals(LocalSmartspace.SecondaryKind.MEDIA, full.kind)

        val noMedia = LocalSmartspace.compose(
            input.copy(options = LocalSmartspace.Options(showWeather = true, showCalendar = true, showMedia = false))
        )
        assertEquals("Standup · 10:00", noMedia.secondary)
        assertEquals(LocalSmartspace.SecondaryKind.CALENDAR, noMedia.kind)

        val dateOnly = LocalSmartspace.compose(
            input.copy(options = LocalSmartspace.Options(showWeather = false, showCalendar = false, showMedia = false))
        )
        assertEquals("Mon, Dec 14", dateOnly.primary)
        assertNull(dateOnly.secondary)
        assertEquals(LocalSmartspace.SecondaryKind.NONE, dateOnly.kind)
    }

    @Test
    fun `usesFahrenheit matches country conventions`() {
        assertTrue(LocalSmartspace.usesFahrenheit("US"))
        assertTrue(LocalSmartspace.usesFahrenheit("us"))
        assertFalse(LocalSmartspace.usesFahrenheit("DE"))
        assertFalse(LocalSmartspace.usesFahrenheit("GB"))
    }
}
