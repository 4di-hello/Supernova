package com.supernova.launcher.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgeReportTest {

    private fun seen(
        pkg: String,
        counted: Boolean,
        canShowBadge: Boolean = true,
        ongoing: Boolean = false,
        dnd: Boolean = false
    ) = BadgeReport.Seen(
        packageName = pkg,
        userId = 0,
        candidate = BadgeCounting.Candidate(
            appKey = "0/$pkg",
            number = 0,
            isGroupSummary = false,
            canShowBadge = canShowBadge,
            ongoing = ongoing,
            defaultChannel = true,
            hasContent = true
        ),
        counted = counted,
        ranked = true,
        dndHidesBadge = dnd
    )

    @Test
    fun namesWhyEachAppsNotificationsDontBadge() {
        val report = BadgeReport.format(
            enabled = true,
            connected = true,
            systemBadging = 1,
            refreshedAgoMs = 3000,
            all = listOf(
                seen("a.self", counted = true),
                seen("b.chat", counted = false, canShowBadge = false),
                seen("b.chat", counted = false, canShowBadge = false),
                seen("c.music", counted = false, ongoing = true)
            ),
            scope = BadgeReport.Scope("a.self")
        )
        assertTrue(
            report.startsWith("access on, listener connected, system badging on, last read 3s ago, 4 notifications")
        )
        assertTrue(report.contains("0/a.self: 1 seen, 1 badged\n"))
        val chat = BadgeReport.token("b.chat", "a.self", ByteArray(0))
        val music = BadgeReport.token("c.music", "a.self", ByteArray(0))
        assertTrue(report.contains("0/$chat: 2 seen, 0 badged (system says no badge 2)"))
        assertTrue(report.contains("0/$music: 1 seen, 0 badged (ongoing, no channel 1)"))
    }

    @Test
    fun noOtherAppIsNamed() {
        val report = BadgeReport.format(
            enabled = true, connected = true, systemBadging = 1, refreshedAgoMs = 0,
            all = listOf(seen("com.mybank.app", counted = true), seen("org.health.tracker", counted = false)),
            scope = BadgeReport.Scope("com.supernova.launcher")
        )
        assertFalse(report.contains("mybank"))
        assertFalse(report.contains("health"))
    }

    @Test
    fun anAppsTokenIsTheSameInEveryReportFromOneInstall() {
        val salt = byteArrayOf(1, 2, 3)
        val own = "com.supernova.launcher"
        val token = BadgeReport.token("com.whatsapp", own, salt)
        assertEquals(token, BadgeReport.token("com.whatsapp", own, salt.copyOf()))
        assertTrue(token.matches(Regex("app-[0-9a-f]{8}")))
        assertNotEquals(token, BadgeReport.token("com.whatsapp.w4b", own, salt))
        // Another install's salt: a list of hashed package names matches nothing.
        assertNotEquals(token, BadgeReport.token("com.whatsapp", own, byteArrayOf(9)))
        assertEquals(own, BadgeReport.token(own, own, salt))
    }

    @Test
    fun theSaltIsMadeOnceAndKept() {
        val dir = java.nio.file.Files.createTempDirectory("salt").toFile()
        try {
            val first = BadgeReport.salt(dir)
            assertEquals(16, first.size)
            assertTrue(first.contentEquals(BadgeReport.salt(dir)))
            val other = java.nio.file.Files.createTempDirectory("salt").toFile()
            assertFalse(first.contentEquals(BadgeReport.salt(other)))
            other.deleteRecursively()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun onlyTheProfilesShownAreCounted() {
        val hidden = seen("com.secret", counted = true).copy(userId = 11)
        val report = BadgeReport.format(
            enabled = true, connected = true, systemBadging = 1, refreshedAgoMs = 0,
            all = listOf(seen("a.self", counted = true), hidden),
            scope = BadgeReport.Scope("a.self", shownUsers = setOf(0))
        )
        assertTrue(report.contains(", 1 notifications, 1 from other profiles left out\n"))
        assertFalse(report.contains("11/"))
    }

    @Test
    fun doNotDisturbIsNamed() {
        assertEquals(
            listOf("dnd hides badge"),
            BadgeReport.reasons(seen("x", counted = false, canShowBadge = false, dnd = true))
        )
    }
}
