package com.supernova.launcher.data

import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskerTasksTest {
    @Test fun `tasks are named, unique and sorted`() {
        val tasks = TaskerTasks.tasks(
            listOf("Zuhause" to "Home", null to "x", "  " to null, "Arbeit" to null, "Zuhause" to "Other")
        )
        assertEquals(listOf("Arbeit", "Zuhause"), tasks.map { it.name })
        assertEquals("Home", tasks[1].project)
    }

    @Test fun `both Tasker builds are recognised`() {
        assertTrue(TaskerTasks.isTasker("net.dinglisch.android.taskerm"))
        assertTrue(TaskerTasks.isTasker("net.dinglisch.android.tasker"))
        assertFalse(TaskerTasks.isTasker("com.example"))
    }

    @Test fun `a task survives an icon swipe's stored form`() {
        val stored = ActionShortcut.encode(GestureAction.RUN_TASKER_TASK, "Licht: an?p=1")
        assertEquals(GestureBinding(GestureAction.RUN_TASKER_TASK, "Licht: an?p=1"), ActionShortcut.decode(stored))
    }

    @Test fun `a task survives a gesture's stored form`() {
        val binding = GestureBinding(GestureAction.RUN_TASKER_TASK, "Licht: an", "Tasker: Licht: an")
        assertEquals(binding, GestureDefaults.decodeBinding(GestureDefaults.encodeBinding(binding)))
    }

    @Test fun `a task with no name is nothing, and is not a plain picker action`() {
        assertNull(ActionShortcut.decode(ActionShortcut.PREFIX + GestureAction.RUN_TASKER_TASK.name))
        assertFalse(GestureAction.RUN_TASKER_TASK in GestureDefaults.pickerActions)
    }
}
