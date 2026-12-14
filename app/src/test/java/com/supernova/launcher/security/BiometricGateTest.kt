package com.supernova.launcher.security

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BiometricGateTest {

    @Before
    fun setUp() {
        BiometricGate.clearUnlocks()
    }

    @After
    fun tearDown() {
        BiometricGate.clearUnlocks()
    }

    @Test
    fun `evaluate covers all combinations of required, deviceSecure, and unlockedRecently`() {
        assertEquals(BiometricGate.Decision.ALLOWED, BiometricGate.evaluate(false, false, false))
        assertEquals(BiometricGate.Decision.ALLOWED, BiometricGate.evaluate(false, false, true))
        assertEquals(BiometricGate.Decision.ALLOWED, BiometricGate.evaluate(false, true, false))
        assertEquals(BiometricGate.Decision.ALLOWED, BiometricGate.evaluate(false, true, true))

        assertEquals(BiometricGate.Decision.NO_DEVICE_LOCK, BiometricGate.evaluate(true, false, false))
        assertEquals(BiometricGate.Decision.NO_DEVICE_LOCK, BiometricGate.evaluate(true, false, true))

        assertEquals(BiometricGate.Decision.PROMPT_REQUIRED, BiometricGate.evaluate(true, true, false))
        assertEquals(BiometricGate.Decision.ALLOWED, BiometricGate.evaluate(true, true, true))
    }

    @Test
    fun `only Android 9 with nothing enrolled is let through`() {
        val none = android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
        val canceled = android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
        val lockout = android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT

        assertTrue(BiometricGate.failsOpen(none, android.os.Build.VERSION_CODES.P))
        assertFalse(BiometricGate.failsOpen(none, android.os.Build.VERSION_CODES.Q))
        assertFalse(BiometricGate.failsOpen(none, android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE))
        assertFalse(BiometricGate.failsOpen(canceled, android.os.Build.VERSION_CODES.P))
        assertFalse(BiometricGate.failsOpen(lockout, android.os.Build.VERSION_CODES.P))
    }

    @Test
    fun `grace window allows access up to UNLOCK_GRACE_MS and expires strictly after`() {
        val t0 = 1_000_000L
        BiometricGate.markUnlocked("folder:secret", t0)

        assertTrue(BiometricGate.isUnlockedRecently("folder:secret", t0))
        assertTrue(BiometricGate.isUnlockedRecently("folder:secret", t0 + BiometricGate.UNLOCK_GRACE_MS))
        assertFalse(BiometricGate.isUnlockedRecently("folder:secret", t0 + BiometricGate.UNLOCK_GRACE_MS + 1L))
    }

    @Test
    fun `clock rewind invalidates cached unlock rather than extending it`() {
        val t0 = 5_000_000L
        BiometricGate.markUnlocked("hidden_apps", t0)

        assertFalse(BiometricGate.isUnlockedRecently("hidden_apps", t0 - 1L))
    }

    @Test
    fun `unlock scopes are isolated from each other and cleared together`() {
        val t0 = 2_000_000L
        BiometricGate.markUnlocked("folder:a", t0)

        assertTrue(BiometricGate.isUnlockedRecently("folder:a", t0 + 1_000L))
        assertFalse(BiometricGate.isUnlockedRecently("folder:b", t0 + 1_000L))
        assertFalse(BiometricGate.isUnlockedRecently("desktop_unlock", t0 + 1_000L))

        BiometricGate.clearUnlocks()
        assertFalse(BiometricGate.isUnlockedRecently("folder:a", t0 + 1_000L))
    }
}
