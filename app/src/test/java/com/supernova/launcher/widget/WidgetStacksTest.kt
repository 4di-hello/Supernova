package com.supernova.launcher.widget

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStacksTest {

    private fun widget(
        id: String,
        stackId: String? = null,
        stackIndex: Int = 0,
        schedule: String? = null
    ) = LauncherItem(
        id = id,
        itemType = ItemType.WIDGET,
        container = ContainerType.WORKSPACE,
        page = 0,
        cellX = 0,
        cellY = 0,
        spanX = 4,
        spanY = 2,
        appWidgetId = id.hashCode(),
        stackId = stackId,
        stackIndex = stackIndex,
        stackSchedule = schedule
    )

    @Test
    fun `parseSchedule handles daytime and overnight windows and rejects invalid values`() {
        val morning = WidgetStacks.parseSchedule("06:30-12:00")
        assertNotNull(morning)
        assertTrue(morning!!.contains(6 * 60 + 30))
        assertTrue(morning.contains(11 * 60 + 59))
        assertFalse(morning.contains(12 * 60))
        assertFalse(morning.contains(6 * 60 + 29))

        val night = WidgetStacks.parseSchedule("22:00-06:00")
        assertNotNull(night)
        assertTrue(night!!.contains(23 * 60 + 30))
        assertTrue(night.contains(0))
        assertTrue(night.contains(5 * 60 + 59))
        assertFalse(night.contains(6 * 60))
        assertFalse(night.contains(14 * 60))

        assertNull(WidgetStacks.parseSchedule(null))
        assertNull(WidgetStacks.parseSchedule(""))
        assertNull(WidgetStacks.parseSchedule("25:00-06:00"))
        assertNull(WidgetStacks.parseSchedule("08:99-12:00"))
        assertNull(WidgetStacks.parseSchedule("morning"))
    }

    @Test
    fun `activeMember honors manual cycle first then active schedule then first member`() {
        val w1 = widget("w1", stackId = "s1", stackIndex = 0, schedule = "06:00-12:00")
        val w2 = widget("w2", stackId = "s1", stackIndex = 1, schedule = "18:00-23:00")
        val members = listOf(w1, w2)

        assertEquals(w2, WidgetStacks.activeMember(members, manualIndex = null, nowMinute = 20 * 60))
        assertEquals(w1, WidgetStacks.activeMember(members, manualIndex = null, nowMinute = 15 * 60))
        assertEquals(w1, WidgetStacks.activeMember(members, manualIndex = 0, nowMinute = 20 * 60))
        assertEquals(w2, WidgetStacks.activeMember(members, manualIndex = 3, nowMinute = 9 * 60))
    }

    @Test
    fun `visiblePageItems keeps unstacked items and only one active widget per stack`() {
        val app = LauncherItem(id = "a1", itemType = ItemType.APP, page = 0, cellX = 0, cellY = 4)
        val w1 = widget("w1", stackId = "s1", stackIndex = 0)
        val w2 = widget("w2", stackId = "s1", stackIndex = 1)
        val solo = widget("w3").copy(cellY = 2)

        val visible = WidgetStacks.visiblePageItems(listOf(app, w1, w2, solo), mapOf("s1" to 1), nowMinute = 10 * 60)
        assertEquals(listOf("a1", "w2", "w3"), visible.map { it.id })
    }

    @Test
    fun `stackTogether inherits host geometry and enforces MAX_STACK_MEMBERS`() {
        val host = widget("w1").copy(page = 1, cellX = 1, cellY = 2, spanX = 4, spanY = 2)
        val guest = widget("w2").copy(page = 0, cellX = 0, cellY = 0, spanX = 2, spanY = 1)
        val stacked = WidgetStacks.stackTogether(listOf(host, guest), "w1", "w2", "stk")

        val h = stacked.first { it.id == "w1" }
        val g = stacked.first { it.id == "w2" }
        assertEquals("stk", h.stackId)
        assertEquals("stk", g.stackId)
        assertEquals(1, g.page)
        assertEquals(1, g.cellX)
        assertEquals(2, g.cellY)
        assertEquals(4, g.spanX)
        assertEquals(2, g.spanY)

        var items = stacked
        for (i in 3..(WidgetStacks.MAX_STACK_MEMBERS + 3)) {
            val extra = widget("w$i")
            items = WidgetStacks.stackTogether(items + extra, "w1", "w$i", "stk")
        }
        assertEquals(WidgetStacks.MAX_STACK_MEMBERS, WidgetStacks.membersOf(items, "stk").size)
    }

    @Test
    fun `unstack clears removed widget and dissolves remaining singleton stack`() {
        val w1 = widget("w1", stackId = "s1", stackIndex = 0, schedule = "06:00-12:00")
        val w2 = widget("w2", stackId = "s1", stackIndex = 1, schedule = "18:00-23:00")
        val unstacked = WidgetStacks.unstack(listOf(w1, w2), "w1")

        assertTrue(unstacked.all { it.stackId == null && it.stackIndex == 0 && it.stackSchedule == null })
    }

    @Test
    fun `nextIndex wraps around stack members cleanly`() {
        val members = listOf(widget("w1", stackId = "s1", stackIndex = 0), widget("w2", stackId = "s1", stackIndex = 1))
        assertEquals(1, WidgetStacks.nextIndex(members, "w1"))
        assertEquals(0, WidgetStacks.nextIndex(members, "w2"))
        assertEquals(0, WidgetStacks.nextIndex(listOf(members.first()), "w1"))
    }
}
