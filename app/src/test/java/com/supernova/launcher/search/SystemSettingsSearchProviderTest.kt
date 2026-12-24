package com.supernova.launcher.search

import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SystemSettingsSearchProviderTest {

    private val sampleEntries = listOf(
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_WIFI_SETTINGS,
            "Wi-Fi",
            "Network & internet",
            listOf("wifi", "wlan", "wireless")
        ),
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_BLUETOOTH_SETTINGS,
            "Bluetooth",
            "Connected devices",
            listOf("bluetooth", "bt", "kopfhörer")
        ),
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_BATTERY_SAVER_SETTINGS,
            "Battery",
            "Device",
            listOf("battery", "akku", "energie")
        ),
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            "Developer options",
            "System",
            listOf("developer", "entwickler", "adb")
        ),
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            "Storage",
            "Device",
            listOf("storage", "speicher", "disk")
        ),
        SystemSettingsSearchProvider.Entry(
            Settings.ACTION_SOUND_SETTINGS,
            "Sound & vibration",
            "Device",
            listOf("sound", "töne", "volume")
        )
    )

    @Test
    fun `ignores single-letter and blank queries`() {
        val provider = SystemSettingsSearchProvider { sampleEntries }
        assertTrue(provider.search("").isEmpty())
        assertTrue(provider.search(" ").isEmpty())
        assertTrue(provider.search("w").isEmpty())
    }

    @Test
    fun `matches localized labels and bilingual keywords`() {
        val provider = SystemSettingsSearchProvider { sampleEntries }

        val wlan = provider.search("wlan").filterIsInstance<SearchResult.SystemSetting>()
        assertEquals(listOf(Settings.ACTION_WIFI_SETTINGS), wlan.map { it.action })

        val akku = provider.search("akku").filterIsInstance<SearchResult.SystemSetting>()
        assertEquals(listOf(Settings.ACTION_BATTERY_SAVER_SETTINGS), akku.map { it.action })

        val adb = provider.search("adb").filterIsInstance<SearchResult.SystemSetting>()
        assertEquals(listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), adb.map { it.action })
    }

    @Test
    fun `direct label match outranks keyword and category matches`() {
        val entries = listOf(
            SystemSettingsSearchProvider.Entry(
                Settings.ACTION_WIFI_SETTINGS,
                "Wi-Fi",
                "Network",
                listOf("device")
            ),
            SystemSettingsSearchProvider.Entry(
                Settings.ACTION_SETTINGS,
                "Device settings",
                "System",
                emptyList()
            ),
            SystemSettingsSearchProvider.Entry(
                Settings.ACTION_BATTERY_SAVER_SETTINGS,
                "Battery",
                "Device",
                emptyList()
            )
        )
        val provider = SystemSettingsSearchProvider { entries }

        val hits = provider.search("device").filterIsInstance<SearchResult.SystemSetting>()
        assertEquals(
            listOf(
                Settings.ACTION_SETTINGS,
                Settings.ACTION_WIFI_SETTINGS,
                Settings.ACTION_BATTERY_SAVER_SETTINGS
            ),
            hits.map { it.action }
        )
    }

    @Test
    fun `deduplicates actions and caps results at MAX_RESULTS`() {
        val many = (1..8).map { i ->
            SystemSettingsSearchProvider.Entry(
                action = "android.settings.ACTION_$i",
                label = "Device item $i",
                category = "Device"
            )
        } + SystemSettingsSearchProvider.Entry(
            action = "android.settings.ACTION_1",
            label = "Device duplicate",
            category = "Device"
        )
        val provider = SystemSettingsSearchProvider { many }
        val hits = provider.search("device").filterIsInstance<SearchResult.SystemSetting>()

        assertEquals(SystemSettingsSearchProvider.MAX_RESULTS, hits.size)
        assertEquals(hits.size, hits.map { it.action }.distinct().size)
    }

    @Test
    fun `orchestrator orders SystemSetting after Supernova Setting and before Web`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val setting = SearchResult.Setting(1, 2, "Theme", "Appearance")
        val sysSetting = SearchResult.SystemSetting(Settings.ACTION_DISPLAY_SETTINGS, "Display", "Device")
        val web = SearchResult.Web("disp", WebEngine.of(com.supernova.launcher.data.LauncherPrefs()))
        val immediate = listOf(
            object : SearchProvider {
                override val id = "web"
                override fun search(query: String) = listOf(web)
            },
            object : SearchProvider {
                override val id = SystemSettingsSearchProvider.ID
                override fun search(query: String) = listOf(sysSetting)
            },
            object : SearchProvider {
                override val id = SettingsSearchProvider.ID
                override fun search(query: String) = listOf(setting)
            }
        )
        val orchestrator = SearchOrchestrator(
            immediateProviders = immediate,
            asyncProviders = emptyList(),
            scope = this,
            backgroundDispatcher = dispatcher,
            mainDispatcher = Dispatchers.Unconfined
        )
        var delivered: List<SearchResult> = emptyList()
        orchestrator.search("disp") { delivered = it }

        assertEquals(listOf(setting, sysSetting, web), delivered)
    }
}
