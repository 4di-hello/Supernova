package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateLaunchesTest {

    @Test
    fun aProfilesLaunchesAreDroppedAndNoOtherOnes() {
        val entries = setOf(
            "0/com.a/com.a.Main=3",
            "11/com.secret/com.secret.Main=5",
            "11/com.other/com.other.Main=1712345678901",
            // Profile 1 is not profile 11.
            "1/com.b/com.b.Main=2",
            "110/com.c/com.c.Main=4"
        )
        assertEquals(
            setOf("0/com.a/com.a.Main=3", "1/com.b/com.b.Main=2", "110/com.c/com.c.Main=4"),
            LauncherPreferences.withoutProfile(entries, 11L)
        )
    }

    @Test
    fun nothingOfTheProfileLeavesEverythingAsItWas() {
        val entries = setOf("0/com.a/com.a.Main=3")
        assertEquals(entries, LauncherPreferences.withoutProfile(entries, 11L))
        assertEquals(emptySet<String>(), LauncherPreferences.withoutProfile(emptySet(), 11L))
    }
}
