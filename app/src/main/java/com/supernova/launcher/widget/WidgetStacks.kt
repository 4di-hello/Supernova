package com.supernova.launcher.widget

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import java.util.Calendar

// Pure widget-stack resolution and mutation rules: multiple widgets share one
// workspace slot (stackId), only the active member renders at a time, manual
// cycling takes priority over optional "HH:MM-HH:MM" time-window schedules,
// and unstacking a 2-widget stack dissolves the remaining singleton cleanly.
object WidgetStacks {

    const val MAX_STACK_MEMBERS = 6
    private const val MINUTES_PER_HOUR = 60
    private const val MAX_HOUR = 23
    private const val MAX_MINUTE = 59
    private const val GROUP_END_HOUR = 3
    private const val GROUP_END_MINUTE = 4
    private val SCHEDULE_REGEX = Regex("""^(\d{2}):(\d{2})-(\d{2}):(\d{2})$""")

    data class TimeWindow(val startMinute: Int, val endMinute: Int) {
        // Inclusive of start, exclusive of end; supports overnight ranges such
        // as 22:00-06:00 where startMinute > endMinute.
        fun contains(minuteOfDay: Int): Boolean = when {
            startMinute == endMinute -> true
            startMinute < endMinute -> minuteOfDay in startMinute until endMinute
            else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
    }

    fun parseSchedule(raw: String?): TimeWindow? =
        raw?.trim()?.let(SCHEDULE_REGEX::matchEntire)?.let { match ->
            val sh = match.groupValues[1].toIntOrNull()
            val sm = match.groupValues[2].toIntOrNull()
            val eh = match.groupValues[GROUP_END_HOUR].toIntOrNull()
            val em = match.groupValues[GROUP_END_MINUTE].toIntOrNull()
            val hoursOk = sh in 0..MAX_HOUR && eh in 0..MAX_HOUR
            val minsOk = sm in 0..MAX_MINUTE && em in 0..MAX_MINUTE
            if (hoursOk && minsOk) {
                TimeWindow(sh!! * MINUTES_PER_HOUR + sm!!, eh!! * MINUTES_PER_HOUR + em!!)
            } else {
                null
            }
        }

    fun currentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * MINUTES_PER_HOUR + cal.get(Calendar.MINUTE)
    }

    fun membersOf(items: List<LauncherItem>, stackId: String): List<LauncherItem> =
        items.filter {
            it.container == ContainerType.WORKSPACE && it.itemType == ItemType.WIDGET && it.stackId == stackId
        }.sortedWith(compareBy<LauncherItem> { it.stackIndex }.thenBy { it.id })

    fun activeMember(
        members: List<LauncherItem>,
        manualIndex: Int?,
        nowMinute: Int
    ): LauncherItem? = when {
        members.isEmpty() -> null
        manualIndex != null -> members[Math.floorMod(manualIndex, members.size)]
        else -> members.firstOrNull { parseSchedule(it.stackSchedule)?.contains(nowMinute) == true }
            ?: members.first()
    }

    // Filters one workspace page's items so each multi-widget stack contributes
    // only its currently active widget while leaving all unstacked items intact.
    fun visiblePageItems(
        pageItems: List<LauncherItem>,
        activeByStack: Map<String, Int>,
        nowMinute: Int
    ): List<LauncherItem> {
        val grouped = pageItems
            .filter { it.itemType == ItemType.WIDGET && it.stackId != null }
            .groupBy { requireNotNull(it.stackId) }
        if (grouped.isEmpty()) return pageItems
        val activeIds = grouped.mapNotNull { (stackId, rawMembers) ->
            val ordered = rawMembers.sortedWith(compareBy<LauncherItem> { it.stackIndex }.thenBy { it.id })
            activeMember(ordered, activeByStack[stackId], nowMinute)?.id
        }.toHashSet()
        return pageItems.filter { item ->
            item.itemType != ItemType.WIDGET || item.stackId == null || item.id in activeIds
        }
    }

    fun nextIndex(members: List<LauncherItem>, currentId: String): Int {
        if (members.size <= 1) return 0
        val idx = members.indexOfFirst { it.id == currentId }
        return if (idx < 0) 0 else (idx + 1) % members.size
    }

    // Moves `guestId` into `hostId`'s stack, adopting the host's page and cell
    // geometry so both widgets occupy the same slot.
    fun stackTogether(
        items: List<LauncherItem>,
        hostId: String,
        guestId: String,
        newStackId: String
    ): List<LauncherItem> {
        val host = findWidget(items, hostId)
        val guest = findWidget(items, guestId)
        val targetStackId = host?.stackId ?: newStackId
        val existing = if (host?.stackId != null) membersOf(items, host.stackId) else listOfNotNull(host)
        if (!canJoinStack(host, guest, targetStackId, existing.size)) return items
        val nextSlot = (existing.maxOfOrNull { it.stackIndex } ?: 0) + 1
        val oldGuestStack = guest!!.stackId
        val stacked = items.map { item ->
            when (item.id) {
                host!!.id -> if (item.stackId == null) item.copy(stackId = targetStackId, stackIndex = 0) else item
                guest.id -> adoptHostSlot(item, host, targetStackId, nextSlot)
                else -> item
            }
        }
        return if (oldGuestStack != null) dissolveSingleton(stacked, oldGuestStack) else stacked
    }

    // Removes `itemId` from its stack and dissolves any 1-member stack left behind.
    fun unstack(items: List<LauncherItem>, itemId: String): List<LauncherItem> {
        val target = items.firstOrNull { it.id == itemId && it.itemType == ItemType.WIDGET }
        val oldStack = target?.stackId ?: return items
        val updated = items.map { item ->
            if (item.id == itemId) {
                item.copy(stackId = null, stackIndex = 0, stackSchedule = null)
            } else {
                item
            }
        }
        return dissolveSingleton(updated, oldStack)
    }

    fun setSchedule(items: List<LauncherItem>, itemId: String, schedule: String?): List<LauncherItem> {
        val clean = schedule?.trim()?.takeIf { parseSchedule(it) != null }
        return items.map { item ->
            if (item.id == itemId && item.itemType == ItemType.WIDGET) item.copy(stackSchedule = clean) else item
        }
    }

    private fun dissolveSingleton(items: List<LauncherItem>, stackId: String): List<LauncherItem> {
        val remaining = membersOf(items, stackId)
        if (remaining.size != 1) return items
        val soleId = remaining.single().id
        return items.map { item ->
            if (item.id == soleId) item.copy(stackId = null, stackIndex = 0, stackSchedule = null) else item
        }
    }
}

private fun findWidget(items: List<LauncherItem>, id: String): LauncherItem? =
    items.firstOrNull { it.id == id && it.itemType == ItemType.WIDGET }

private fun canJoinStack(
    host: LauncherItem?,
    guest: LauncherItem?,
    targetStackId: String,
    existingSize: Int
): Boolean {
    val distinctPair = host != null && guest != null && host.id != guest.id
    val hasRoom = guest?.stackId != targetStackId && existingSize < WidgetStacks.MAX_STACK_MEMBERS
    return distinctPair && hasRoom
}

private fun adoptHostSlot(
    guest: LauncherItem,
    host: LauncherItem,
    targetStackId: String,
    slot: Int
): LauncherItem = guest.copy(
    container = ContainerType.WORKSPACE,
    page = host.page,
    cellX = host.cellX,
    cellY = host.cellY,
    spanX = host.spanX,
    spanY = host.spanY,
    halfCells = host.halfCells,
    widgetPadding = host.widgetPadding,
    stackId = targetStackId,
    stackIndex = slot
)
