package com.supernova.launcher.ui

import com.supernova.launcher.ui.PickerAppRows.Group
import org.junit.Assert.assertEquals
import org.junit.Test

// Which group an app's shortcut is listed under in the gesture picker.
class PickerAppRowsTest {

    @Test fun anAppsOwnShortcutsComeFirstWhateverElseTheyAre() {
        assertEquals(Group.FIXED, PickerAppRows.groupOf(declaredInManifest = true, dynamic = false))
        assertEquals(Group.FIXED, PickerAppRows.groupOf(declaredInManifest = true, dynamic = true))
    }

    @Test fun aPublishedButNotFixedShortcutIsRecent() {
        assertEquals(Group.RECENT, PickerAppRows.groupOf(declaredInManifest = false, dynamic = true))
    }

    // An installed web app: pinned here, published by nobody.
    @Test fun aShortcutOnlyPinnedHereIsPinned() {
        assertEquals(Group.PINNED, PickerAppRows.groupOf(declaredInManifest = false, dynamic = false))
    }
}
