package com.supernova.launcher.search

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.runLogged

// Matches standard Android system settings screens (Wi-Fi, Bluetooth, Display,
// Battery, Apps, Storage, etc.) completely offline from an in-memory table,
// separate from Supernova's own SettingsSearchProvider.
class SystemSettingsSearchProvider(
    entries: () -> List<Entry>
) : SearchProvider {

    data class Entry(
        val action: String,
        val label: String,
        val category: String,
        val keywords: List<String> = emptyList()
    )

    override val id: String = ID

    private val catalog by lazy(entries)

    override fun search(query: String): List<SearchResult> {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY) return emptyList()
        return catalog
            .mapNotNull { entry -> score(entry, trimmed)?.let { entry to it } }
            .sortedWith(
                compareBy<Pair<Entry, Int>> { it.second }
                    .then(LabelOrder.by { it.first.label })
            )
            .distinctBy { it.first.action }
            .take(MAX_RESULTS)
            .map { (entry, _) ->
                SearchResult.SystemSetting(
                    action = entry.action,
                    label = entry.label,
                    category = entry.category
                )
            }
    }

    private fun score(entry: Entry, query: String): Int? =
        AppMatcher.match(entry.label, query)?.tier
            ?: entry.keywords.mapNotNull { AppMatcher.match(it, query)?.tier }.minOrNull()
                ?.let { TIER_KEYWORD_OFFSET + it }
            ?: AppMatcher.match(entry.category, query)?.tier?.let { TIER_CATEGORY_OFFSET + it }

    private data class Spec(
        val action: String,
        @StringRes val labelRes: Int,
        @StringRes val categoryRes: Int,
        val keywords: List<String>
    )

    companion object {
        const val ID = "system_settings"
        const val MIN_QUERY = 2
        const val MAX_RESULTS = 4
        private const val TIER_KEYWORD_OFFSET = AppMatcher.TIER_TYPO + 1
        private const val TIER_CATEGORY_OFFSET = TIER_KEYWORD_OFFSET * 2

        private val SPECS = listOf(
            Spec(
                Settings.ACTION_WIFI_SETTINGS,
                R.string.sys_setting_wifi,
                R.string.sys_cat_network,
                listOf("wifi", "wi-fi", "wlan", "wireless", "internet")
            ),
            Spec(
                Settings.ACTION_BLUETOOTH_SETTINGS,
                R.string.sys_setting_bluetooth,
                R.string.sys_cat_connected,
                listOf("bluetooth", "bt", "headphones", "kopfhörer", "pairing", "koppeln")
            ),
            Spec(
                Settings.ACTION_WIRELESS_SETTINGS,
                R.string.sys_setting_network,
                R.string.sys_cat_network,
                listOf("network", "netzwerk", "mobile", "mobilfunk", "airplane", "flugmodus", "sim")
            ),
            Spec(
                Settings.ACTION_NFC_SETTINGS,
                R.string.sys_setting_nfc,
                R.string.sys_cat_connected,
                listOf("nfc", "contactless", "kontaktlos", "pay", "bezahlen")
            ),
            Spec(
                Settings.ACTION_VPN_SETTINGS,
                R.string.sys_setting_vpn,
                R.string.sys_cat_network,
                listOf("vpn", "tunnel", "wireguard")
            ),
            Spec(
                Settings.ACTION_DISPLAY_SETTINGS,
                R.string.sys_setting_display,
                R.string.sys_cat_device,
                listOf("display", "screen", "bildschirm", "brightness", "helligkeit", "dark", "dunkel", "font")
            ),
            Spec(
                Settings.ACTION_SOUND_SETTINGS,
                R.string.sys_setting_sound,
                R.string.sys_cat_device,
                listOf("sound", "audio", "ton", "töne", "volume", "lautstärke", "ringtone", "klingelton", "vibration")
            ),
            Spec(
                Settings.ACTION_BATTERY_SAVER_SETTINGS,
                R.string.sys_setting_battery,
                R.string.sys_cat_device,
                listOf("battery", "akku", "power", "energie", "energiesparmodus", "charging", "laden")
            ),
            Spec(
                Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                R.string.sys_setting_storage,
                R.string.sys_cat_device,
                listOf("storage", "speicher", "disk", "space", "platz", "cache")
            ),
            Spec(
                Settings.ACTION_APPLICATION_SETTINGS,
                R.string.sys_setting_apps,
                R.string.sys_cat_device,
                listOf("apps", "applications", "anwendungen", "default apps", "standard-apps", "permissions")
            ),
            Spec(
                Settings.ACTION_SECURITY_SETTINGS,
                R.string.sys_setting_security,
                R.string.sys_cat_privacy,
                listOf("security", "sicherheit", "lock", "sperre", "fingerprint", "fingerabdruck", "biometric", "pin")
            ),
            Spec(
                Settings.ACTION_PRIVACY_SETTINGS,
                R.string.sys_setting_privacy,
                R.string.sys_cat_privacy,
                listOf("privacy", "datenschutz", "permissions", "berechtigungen")
            ),
            Spec(
                Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                R.string.sys_setting_location,
                R.string.sys_cat_privacy,
                listOf("location", "standort", "gps", "ortung")
            ),
            Spec(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                R.string.sys_setting_accessibility,
                R.string.sys_cat_system,
                listOf("accessibility", "bedienungshilfen", "barrierefreiheit", "talkback", "magnification")
            ),
            Spec(
                Settings.ACTION_DATE_SETTINGS,
                R.string.sys_setting_date_time,
                R.string.sys_cat_system,
                listOf("date", "time", "datum", "uhrzeit", "clock", "timezone", "zeitzone")
            ),
            Spec(
                Settings.ACTION_INPUT_METHOD_SETTINGS,
                R.string.sys_setting_language_input,
                R.string.sys_cat_system,
                listOf("language", "sprache", "keyboard", "tastatur", "input", "eingabe")
            ),
            Spec(
                Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
                R.string.sys_setting_developer,
                R.string.sys_cat_system,
                listOf("developer", "entwickler", "adb", "usb debugging", "debugging")
            ),
            Spec(
                Settings.ACTION_SETTINGS,
                R.string.sys_setting_android_all,
                R.string.sys_cat_system,
                listOf("android settings", "system settings", "systemeinstellungen", "device settings")
            )
        )

        fun defaultEntries(context: Context): List<Entry> = SPECS.map { spec ->
            Entry(
                action = spec.action,
                label = context.getString(spec.labelRes),
                category = context.getString(spec.categoryRes),
                keywords = spec.keywords
            )
        }

        fun open(context: Context, setting: SearchResult.SystemSetting) {
            val opened = runLogged("open system setting") {
                context.startActivity(Intent(setting.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (!opened && setting.action != Settings.ACTION_SETTINGS) {
                val fallback = runLogged("open fallback system settings") {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                if (!fallback) {
                    Toast.makeText(context, R.string.system_setting_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
