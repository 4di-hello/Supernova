package com.supernova.launcher.smartspace

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.supernova.launcher.runLogged
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

// Offline weather receiver for Breezy Weather / Gadgetbridge local broadcasts.
// Zero network access: Breezy Weather pushes weather JSON on-device through
// ACTION_GENERIC_WEATHER, and Supernova only parses a bounded snapshot.
object BreezyWeatherBridge {

    const val ACTION_GENERIC_WEATHER = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER"
    const val EXTRA_WEATHER_JSON = "WeatherJson"
    const val MAX_WEATHER_JSON_CHARS = 16_384
    const val MAX_WEATHER_AGE_MS = 6L * 60L * 60L * 1000L

    private const val MAX_FIELD_CHARS = 48
    private const val KELVIN_THRESHOLD = 170.0
    private const val KELVIN_OFFSET = 273.15
    private const val MIN_REASONABLE_CELSIUS = -100
    private const val MAX_REASONABLE_CELSIUS = 80
    private const val FAHRENHEIT_SCALE = 9.0 / 5.0
    private const val FAHRENHEIT_OFFSET = 32.0

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    data class WeatherSnapshot(
        val tempCelsius: Int,
        val condition: String,
        val location: String,
        val receivedAtMs: Long
    )

    fun parseGadgetbridgeWeather(
        rawJson: String?,
        nowMs: Long = System.currentTimeMillis()
    ): WeatherSnapshot? {
        val obj = rawJson
            ?.takeIf { it.isNotBlank() && it.length <= MAX_WEATHER_JSON_CHARS }
            ?.let { raw -> runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() }
        val tempCelsius = obj?.let(::extractTempCelsius)
        return if (obj != null && tempCelsius != null) {
            WeatherSnapshot(
                tempCelsius = tempCelsius,
                condition = extractText(obj, "currentCondition", "condition"),
                location = extractText(obj, "location"),
                receivedAtMs = nowMs
            )
        } else {
            null
        }
    }

    fun isFresh(snapshot: WeatherSnapshot, nowMs: Long = System.currentTimeMillis()): Boolean {
        val age = nowMs - snapshot.receivedAtMs
        return age in 0..MAX_WEATHER_AGE_MS
    }

    fun formatTemp(tempCelsius: Int, fahrenheit: Boolean): String = if (fahrenheit) {
        val f = (tempCelsius * FAHRENHEIT_SCALE + FAHRENHEIT_OFFSET).roundToInt()
        "${f}°F"
    } else {
        "${tempCelsius}°C"
    }

    fun formatSummary(snapshot: WeatherSnapshot, fahrenheit: Boolean): String {
        val temp = formatTemp(snapshot.tempCelsius, fahrenheit)
        return if (snapshot.condition.isNotEmpty()) "$temp · ${snapshot.condition}" else temp
    }

    fun register(context: Context, onWeather: (WeatherSnapshot) -> Unit): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_GENERIC_WEATHER) return
                val raw = runLogged("read weather broadcast") {
                    intent.getStringExtra(EXTRA_WEATHER_JSON)
                }.getOrNull()
                parseGadgetbridgeWeather(raw)?.let(onWeather)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_GENERIC_WEATHER),
            ContextCompat.RECEIVER_EXPORTED
        )
        return receiver
    }

    private fun extractTempCelsius(obj: JsonObject): Int? {
        val raw = (obj["currentTemp"] as? JsonPrimitive)?.doubleOrNull
            ?: (obj["temp"] as? JsonPrimitive)?.doubleOrNull
        return raw?.takeIf { it.isFinite() }?.let { value ->
            val celsius = if (value > KELVIN_THRESHOLD) (value - KELVIN_OFFSET).roundToInt() else value.roundToInt()
            celsius.takeIf { it in MIN_REASONABLE_CELSIUS..MAX_REASONABLE_CELSIUS }
        }
    }

    private fun extractText(obj: JsonObject, vararg keys: String): String {
        val raw = keys.firstNotNullOfOrNull { key ->
            val primitive = obj[key] as? JsonPrimitive
            if (primitive != null && primitive.isString) primitive.content else null
        }.orEmpty()
        return raw.replace(Regex("[\\p{Cntrl}]+"), " ").trim().take(MAX_FIELD_CHARS)
    }
}
