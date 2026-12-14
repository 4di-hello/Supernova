package com.supernova.launcher.smartspace

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateUtils
import com.supernova.launcher.AppFormat
import com.supernova.launcher.AppLanguage
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.feed.CalendarCardSource
import com.supernova.launcher.feed.MediaCardSource
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.SmartspaceBannerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// Drives SmartspaceBannerView from offline sources only: system date, Breezy
// Weather local broadcasts, local CalendarContract events (via CalendarCardSource),
// and active MediaSessions (via MediaCardSource). Dormant when disabled or stopped.
class SmartspaceController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val banner: SmartspaceBannerView
) {
    private val calendarSource = CalendarCardSource(context, scope)
    private val mediaSource = MediaCardSource(context)

    private var started = false
    private var active = false
    private var prefs = LauncherPrefs()
    private var weather: BreezyWeatherBridge.WeatherSnapshot? = null
    private var weatherReceiver: BroadcastReceiver? = null
    private var collectJob: Job? = null
    private var lastDisplay = LocalSmartspace.SmartspaceDisplay("", null, LocalSmartspace.SecondaryKind.NONE)

    init {
        banner.setOnClickListener { handleTap() }
    }

    fun onStart() {
        started = true
        reconcile()
        if (active) render()
    }

    fun onStop() {
        started = false
        reconcile()
    }

    fun sync(next: LauncherPrefs) {
        prefs = next
        reconcile()
        if (prefs.smartspaceEnabled) render()
    }

    fun refreshDate() {
        if (active) render()
    }

    fun refreshCalendar() {
        if (active) calendarSource.refresh()
    }

    private fun reconcile() {
        val wantActive = started && prefs.smartspaceEnabled
        if (wantActive == active) return
        active = wantActive
        if (wantActive) {
            calendarSource.onShown()
            mediaSource.onShown()
            weatherReceiver = runLogged("register weather bridge") {
                BreezyWeatherBridge.register(context) { snapshot ->
                    weather = snapshot
                    render()
                }
            }.getOrNull()
            collectJob = scope.launch {
                combine(calendarSource.state, mediaSource.state) { _, _ -> Unit }.collect {
                    render()
                }
            }
            render()
        } else {
            collectJob?.cancel()
            collectJob = null
            weatherReceiver?.let { runCatching { context.unregisterReceiver(it) } }
            weatherReceiver = null
            calendarSource.onHidden()
            mediaSource.onHidden()
        }
    }

    private fun render() {
        val now = System.currentTimeMillis()
        val fahrenheit = LocalSmartspace.usesFahrenheit(AppLanguage.locale(context).country)
        val weatherText = weather
            ?.takeIf { BreezyWeatherBridge.isFresh(it, now) }
            ?.let { BreezyWeatherBridge.formatSummary(it, fahrenheit) }

        val mediaState = mediaSource.state.value
        val mediaLine = mediaState?.let { LocalSmartspace.MediaLine(it.title, it.artist) }

        val calState = calendarSource.state.value as? CalendarCardSource.CalendarState.Events
        val nextEvent = calState?.events?.firstOrNull()?.let { ev ->
            LocalSmartspace.EventLine(ev.title, formatEventTime(context, ev))
        }

        val display = LocalSmartspace.compose(
            LocalSmartspace.SmartspaceInput(
                dateLine = formatSmartspaceDate(context, now),
                weatherText = weatherText,
                nextEvent = nextEvent,
                media = mediaLine,
                options = LocalSmartspace.Options(
                    showWeather = prefs.smartspaceShowWeather,
                    showCalendar = prefs.smartspaceShowCalendar,
                    showMedia = prefs.smartspaceShowMedia
                )
            )
        )
        lastDisplay = display
        banner.render(display)
    }

    private fun handleTap() {
        if (lastDisplay.kind == LocalSmartspace.SecondaryKind.MEDIA) {
            val pending = mediaSource.state.value?.controller?.sessionActivity
            if (pending != null) {
                runLogged("open smartspace media") { pending.send() }
                return
            }
        }
        openCalendarApp(context)
    }
}

private const val SMARTSPACE_DATE_SKELETON = "EEELLLd"

private fun formatSmartspaceDate(context: Context, nowMs: Long): String =
    AppFormat.date(context, nowMs, SMARTSPACE_DATE_SKELETON)

private fun formatEventTime(context: Context, event: CalendarCardSource.Event): String? = when {
    event.allDay && DateUtils.isToday(event.beginMs) -> null
    event.allDay -> AppFormat.date(context, event.beginMs, AppFormat.WEEKDAY)
    DateUtils.isToday(event.beginMs) -> AppFormat.time(context, event.beginMs)
    else -> "${AppFormat.date(context, event.beginMs, AppFormat.WEEKDAY)} ${AppFormat.time(context, event.beginMs)}"
}

private fun openCalendarApp(context: Context) {
    val now = System.currentTimeMillis()
    val uri = CalendarContract.CONTENT_URI.buildUpon()
        .appendPath("time")
        .appendPath(now.toString())
        .build()
    val viewIntent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val launched = runLogged("open smartspace calendar") { context.startActivity(viewIntent) }.isSuccess
    if (!launched) {
        val fallback = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runLogged("open calendar fallback") { context.startActivity(fallback) }
    }
}
