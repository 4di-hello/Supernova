package com.supernova.launcher.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoredIntentsTest {

    private val own = "com.supernova.launcher"

    @Test
    fun theLaunchersPrivateActivitiesAreRefused() {
        // SettingsActivity, WallpaperCropActivity, OnboardingActivity.
        assertTrue(StoredIntents.refuses(own, exported = false, ownPackage = own))
        // Unresolved but named for this package: refused too.
        assertTrue(StoredIntents.refuses(own, exported = null, ownPackage = own))
    }

    @Test
    fun theHomeScreenAndOtherAppsStart() {
        assertFalse(StoredIntents.refuses(own, exported = true, ownPackage = own))
        assertFalse(StoredIntents.refuses("com.android.dialer", exported = false, ownPackage = own))
        assertFalse(StoredIntents.refuses("com.android.dialer", exported = true, ownPackage = own))
        // Nothing resolved and no package named: left to the system's chooser.
        assertFalse(StoredIntents.refuses(null, exported = null, ownPackage = own))
    }

    @Test
    fun theDebugBuildIsItsOwnPackage() {
        val debug = "$own.debug"
        assertTrue(StoredIntents.refuses(debug, exported = false, ownPackage = debug))
        assertFalse(StoredIntents.refuses(own, exported = false, ownPackage = debug))
    }

    @Test
    fun theLaunchersOwnFilesAreNeverHandedOut() {
        assertTrue(StoredIntents.ownsAuthority("$own.fileprovider", own))
        assertTrue(StoredIntents.ownsAuthority(own, own))
        assertFalse(StoredIntents.ownsAuthority("com.android.contacts", own))
        // A look-alike authority is someone else's.
        assertFalse(StoredIntents.ownsAuthority("${own}x.fileprovider", own))
        assertFalse(StoredIntents.ownsAuthority(null, own))
    }

    @Test
    fun aDirectDialFromAFileOpensTheDialer() {
        assertEquals(
            "intent:123#Intent;scheme=tel;action=android.intent.action.DIAL;end",
            StoredIntents.dialInsteadOfCall("intent:123#Intent;scheme=tel;action=android.intent.action.CALL;end")
        )
        assertEquals(
            "intent:#Intent;action=android.intent.action.DIAL;S.x=1;end",
            StoredIntents.dialInsteadOfCall("intent:#Intent;action=android.intent.action.CALL;S.x=1;end")
        )
    }

    @Test
    fun otherActionsAreLeftAlone() {
        listOf(
            "intent:#Intent;action=android.intent.action.CALL_BUTTON;end",
            "intent:#Intent;action=android.intent.action.CALL_PRIVILEGED;end",
            "intent:123#Intent;scheme=tel;action=android.intent.action.DIAL;end",
            "intent:#Intent;component=com.x/.Act;end",
            // An extra that only names the action is no action.
            "intent:#Intent;S.note=action%3Dandroid.intent.action.CALL;end",
            "supernova://action/OPEN_DRAWER"
        ).forEach { assertEquals(it, StoredIntents.dialInsteadOfCall(it)) }
    }

    @Test
    fun everyDirectDialInABackupIsTurned() {
        val call = "intent:5550100#Intent;scheme=tel;action=android.intent.action.CALL;end"
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val payload = BackupPayload(
            exportedAtEpochMs = 1L,
            model = LauncherModel(
                items = listOf(
                    LauncherItem(
                        id = "a", itemType = ItemType.SHORTCUT,
                        intentUri = call, swipeAction = call, swipeActionDown = call
                    )
                )
            ),
            prefs = LauncherPrefs(gestureBindings = setOf("DOUBLE_TAP:LAUNCH_INTENT:$call"))
        )
        val raw = json.encodeToString(BackupPayload.serializer(), payload)
        val turned = json.decodeFromString(BackupPayload.serializer(), StoredIntents.dialInsteadOfCall(raw))
        val dial = call.replace(".CALL;", ".DIAL;")
        val item = turned.model.items.single()
        assertEquals(dial, item.intentUri)
        assertEquals(dial, item.swipeAction)
        assertEquals(dial, item.swipeActionDown)
        assertEquals(setOf("DOUBLE_TAP:LAUNCH_INTENT:$dial"), turned.prefs.gestureBindings)
        assertFalse(StoredIntents.dialInsteadOfCall(raw).contains("action.CALL;"))
    }

    @Test
    fun anImportedItemsSidewaysSwipesDialToo() {
        val call = "intent:5550100#Intent;scheme=tel;action=android.intent.action.CALL;end"
        val dial = call.replace(".CALL;", ".DIAL;")
        val item = StoredIntents.dialInsteadOfCall(
            LauncherItem(
                id = "a", itemType = ItemType.SHORTCUT, swipeActionLeft = call, swipeActionRight = call
            )
        )

        assertEquals(dial, item.swipeActionLeft)
        assertEquals(dial, item.swipeActionRight)
    }

    @Test
    fun anAppDefaultSwipeInABackupDialsToo() {
        val call = "intent:5550100#Intent;scheme=tel;action=android.intent.action.CALL;end"
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val payload = BackupPayload(
            exportedAtEpochMs = 1L,
            model = LauncherModel(appOverrides = mapOf("0/a/b" to AppOverride(swipeLeft = call, swipeUp = call))),
            prefs = LauncherPrefs()
        )

        val turned = StoredIntents.dialInsteadOfCall(payload, json).model.appOverrides.getValue("0/a/b")

        assertEquals(call.replace(".CALL;", ".DIAL;"), turned.swipeLeft)
        assertEquals(call.replace(".CALL;", ".DIAL;"), turned.swipeUp)
    }

    @Test
    fun theSystemsCallPlacerIsRefusedWhenNamedButNotWhenResolved() {
        val telecom = "com.android.server.telecom"

        assertTrue(StoredIntents.namesCallPlacer(telecom, null))
        assertTrue(StoredIntents.namesCallPlacer(null, telecom))
        assertFalse(StoredIntents.namesCallPlacer(null, null))
        assertFalse(StoredIntents.namesCallPlacer("com.google.android.dialer", "com.google.android.dialer"))
    }

    @Test
    fun anEscapedActionIsReadAsTheIntentReadsIt() {
        // Intent.parseUri decodes %-escapes; a gesture binding escapes '%' once more.
        listOf(
            "intent:1#Intent;scheme=tel;action=android.intent.action.%43ALL;end",
            "intent:1#Intent;scheme=tel;action=android.intent.action.%2543ALL;end",
            "intent:1#Intent;scheme=tel;action=%61ndroid.intent.action.CALL;end"
        ).forEach {
            assertEquals(
                "intent:1#Intent;scheme=tel;action=android.intent.action.DIAL;end",
                StoredIntents.dialInsteadOfCall(it)
            )
        }
    }

    @Test
    fun aSecondActionFieldIsReadToo() {
        assertEquals(
            "#Intent;action=android.intent.action.VIEW;action=android.intent.action.DIAL;end",
            StoredIntents.dialInsteadOfCall(
                "#Intent;action=android.intent.action.VIEW;action=android.intent.action.CALL;end"
            )
        )
    }

    @Test
    fun aJsonEscapeInTheFileHidesNoCall() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        // "C" written as a JSON escape: the text has no CALL in it.
        val raw = """{"exportedAtEpochMs":1,"model":{"items":[{"id":"a","itemType":"SHORTCUT",""" +
            """"intentUri":"intent:1#Intent;scheme=tel;action=android.intent.action.CALL;end"}]},"prefs":{}}"""
        val read = json.decodeFromString(BackupPayload.serializer(), raw)

        val turned = StoredIntents.dialInsteadOfCall(read, json)

        assertEquals(
            "intent:1#Intent;scheme=tel;action=android.intent.action.DIAL;end",
            turned.model.items.single().intentUri
        )
    }

    @Test
    fun anItemsIntentsAreTurnedAndNothingElse() {
        val call = "intent:1#Intent;scheme=tel;action=android.intent.action.CALL;end"
        val dial = call.replace(".CALL;", ".DIAL;")
        val item = LauncherItem(
            id = "a", itemType = ItemType.SHORTCUT, label = "action=android.intent.action.CALL;",
            intentUri = call, swipeAction = call, swipeActionDown = "com.a/com.a.Main@0"
        )

        val turned = StoredIntents.dialInsteadOfCall(item)

        assertEquals(item.copy(intentUri = dial, swipeAction = dial), turned)
    }
}
