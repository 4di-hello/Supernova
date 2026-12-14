package com.supernova.launcher.smartspace

import java.util.Locale

// Pure presentation composer for the offline At-a-Glance / Smartspace banner.
// Keeps formatting, toggle gating, and priority (active media > next calendar
// event) completely deterministic and JVM-testable.
object LocalSmartspace {

    enum class SecondaryKind { NONE, MEDIA, CALENDAR }

    data class EventLine(val title: String, val timeText: String? = null)

    data class MediaLine(val title: String, val artist: String? = null)

    data class Options(
        val showWeather: Boolean = true,
        val showCalendar: Boolean = true,
        val showMedia: Boolean = true
    )

    data class SmartspaceInput(
        val dateLine: String,
        val weatherText: String? = null,
        val nextEvent: EventLine? = null,
        val media: MediaLine? = null,
        val options: Options = Options()
    )

    data class SmartspaceDisplay(
        val primary: String,
        val secondary: String?,
        val kind: SecondaryKind
    )

    private val FAHRENHEIT_COUNTRIES = setOf("US", "BS", "BZ", "KY", "PW", "PR", "GU", "VI", "LR")

    fun compose(input: SmartspaceInput): SmartspaceDisplay {
        val date = input.dateLine.trim()
        val weather = input.weatherText?.trim()?.takeIf { input.options.showWeather && it.isNotEmpty() }
        val primary = when {
            date.isEmpty() -> weather.orEmpty()
            weather != null -> "$date · $weather"
            else -> date
        }

        val mediaTitle = input.media?.title?.trim()?.takeIf { input.options.showMedia && it.isNotEmpty() }
        val eventTitle = input.nextEvent?.title?.trim()?.takeIf { input.options.showCalendar && it.isNotEmpty() }
        val (secondary, kind) = when {
            mediaTitle != null -> {
                val artist = input.media.artist?.trim()?.takeIf { it.isNotEmpty() }
                val line = if (artist != null) "♪ $mediaTitle — $artist" else "♪ $mediaTitle"
                line to SecondaryKind.MEDIA
            }
            eventTitle != null -> {
                val time = input.nextEvent.timeText?.trim()?.takeIf { it.isNotEmpty() }
                val line = if (time != null) "$eventTitle · $time" else eventTitle
                line to SecondaryKind.CALENDAR
            }
            else -> null to SecondaryKind.NONE
        }
        return SmartspaceDisplay(primary = primary, secondary = secondary, kind = kind)
    }

    fun usesFahrenheit(countryCode: String): Boolean =
        countryCode.uppercase(Locale.ROOT) in FAHRENHEIT_COUNTRIES
}
