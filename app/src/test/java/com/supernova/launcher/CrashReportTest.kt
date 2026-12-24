package com.supernova.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportTest {
    @Test fun `only crashes since the last offer are new`() {
        assertEquals(0, CrashReport.unoffered(count = 0, offered = 0))
        assertEquals(2, CrashReport.unoffered(count = 3, offered = 1))
        assertEquals(0, CrashReport.unoffered(count = 3, offered = 3))
    }

    @Test fun `a cleared log never counts below none`() {
        assertEquals(0, CrashReport.unoffered(count = 0, offered = 4))
    }
}
