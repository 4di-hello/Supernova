package com.supernova.launcher.security

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import com.supernova.launcher.R
import com.supernova.launcher.runLogged
import java.util.concurrent.ConcurrentHashMap

// Platform biometric / device-credential gate (Android 9+, zero third-party
// libraries). Protects locked folders, Hidden apps settings, and desktop
// unlock. Falls back gracefully if the device has no lock screen configured so
// the user is never locked out of their launcher.
object BiometricGate {

    enum class Decision { ALLOWED, PROMPT_REQUIRED, NO_DEVICE_LOCK }

    const val UNLOCK_GRACE_MS = 15_000L

    private val unlockedAtMs = ConcurrentHashMap<String, Long>()

    fun evaluate(required: Boolean, deviceSecure: Boolean, unlockedRecently: Boolean): Decision = when {
        !required -> Decision.ALLOWED
        !deviceSecure -> Decision.NO_DEVICE_LOCK
        unlockedRecently -> Decision.ALLOWED
        else -> Decision.PROMPT_REQUIRED
    }

    // Android 9's prompt takes fingerprints and faces only, no PIN or pattern:
    // on a phone with a screen lock but none enrolled it answers "nothing
    // enrolled", and the folder (and the switch that unlocks it) could never
    // be opened. That one answer, on that one version, is let through like a
    // phone with no screen lock. Nobody can bring it about without first
    // unlocking the phone and removing their fingerprints.
    internal fun failsOpen(errorCode: Int, sdk: Int): Boolean =
        sdk < Build.VERSION_CODES.Q && errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS

    fun isUnlockedRecently(scopeKey: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val stamp = unlockedAtMs[scopeKey] ?: return false
        val age = nowMs - stamp
        return age in 0..UNLOCK_GRACE_MS
    }

    fun markUnlocked(scopeKey: String, nowMs: Long = System.currentTimeMillis()) {
        unlockedAtMs[scopeKey] = nowMs
    }

    fun clearUnlocks() {
        unlockedAtMs.clear()
    }

    fun isDeviceSecure(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    @Suppress("LongParameterList")
    fun authenticate(
        context: Context,
        title: CharSequence,
        subtitle: CharSequence,
        scopeKey: String,
        required: Boolean,
        onAllowed: () -> Unit
    ) {
        if (!intercept(context, title, subtitle, scopeKey, required, onAllowed)) onAllowed()
    }

    // Returns true when authentication is required and the system prompt was
    // started ([onAllowed] runs after unlock); false when the caller may
    // proceed synchronously right now.
    @Suppress("LongParameterList")
    fun intercept(
        context: Context,
        title: CharSequence,
        subtitle: CharSequence,
        scopeKey: String,
        required: Boolean,
        onAllowed: () -> Unit
    ): Boolean = when (evaluate(required, isDeviceSecure(context), isUnlockedRecently(scopeKey))) {
        Decision.ALLOWED -> false
        Decision.NO_DEVICE_LOCK -> {
            Toast.makeText(context, R.string.biometric_no_lock_screen, Toast.LENGTH_SHORT).show()
            false
        }
        Decision.PROMPT_REQUIRED -> {
            showPrompt(context, title, subtitle, scopeKey, onAllowed)
            true
        }
    }

    private fun showPrompt(
        context: Context,
        title: CharSequence,
        subtitle: CharSequence,
        scopeKey: String,
        onAllowed: () -> Unit
    ) {
        val shown = runLogged("biometric prompt") {
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
            configureAuthenticators(context, builder)
            builder.build().authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        markUnlocked(scopeKey)
                        onAllowed()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (failsOpen(errorCode, Build.VERSION.SDK_INT)) {
                            Toast.makeText(context, R.string.biometric_no_lock_screen, Toast.LENGTH_SHORT).show()
                            onAllowed()
                            return
                        }
                        val userCancel = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        if (!userCancel && !errString.isNullOrBlank()) {
                            Toast.makeText(context, errString, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }.isSuccess
        if (!shown) {
            Toast.makeText(context, R.string.biometric_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun configureAuthenticators(context: Context, builder: BiometricPrompt.Builder) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            else -> {
                builder.setNegativeButton(context.getString(R.string.cancel), context.mainExecutor) { _, _ -> }
            }
        }
    }
}
