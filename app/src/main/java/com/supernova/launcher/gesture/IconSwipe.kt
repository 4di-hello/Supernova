package com.supernova.launcher.gesture

import com.supernova.launcher.data.AppItemEdits
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import kotlin.math.abs

// Direction of a per-icon or folder swipe gesture.
enum class SwipeDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

// A resolved swipe binding on a placed icon or folder, indicating whether it
// came from the item itself or was inherited from the app's drawer default.
data class BoundSwipe(
    val action: String,
    val label: String?,
    val fromAppDefault: Boolean = false
)

// Which of the four directions an icon claims for touch handling and visual marks.
data class BoundDirections(
    val up: Boolean = false,
    val down: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false
) {
    val any: Boolean get() = up || down || left || right
    val sideways: Boolean get() = left || right

    fun claims(direction: SwipeDirection): Boolean = when (direction) {
        SwipeDirection.UP -> up
        SwipeDirection.DOWN -> down
        SwipeDirection.LEFT -> left
        SwipeDirection.RIGHT -> right
    }
}

// Pure-Kotlin resolution and classification for 4-way icon/dock/folder swipes
// and app-wide default swipes.
object IconSwipe {

    // Classifies a finger drag (dx, dy in screen pixels: right positive, down positive)
    // against the icon's claimed directions. Dominant axis wins.
    fun classify(dx: Float, dy: Float, minDistance: Float, bound: BoundDirections): SwipeDirection? {
        val absX = abs(dx)
        val absY = abs(dy)
        return when {
            absY >= absX && absY >= minDistance -> classifyVertical(dy, bound)
            absX > absY && absX >= minDistance -> classifyHorizontal(dx, bound)
            else -> null
        }
    }

    private fun classifyVertical(dy: Float, bound: BoundDirections): SwipeDirection? = when {
        dy < 0f && bound.up -> SwipeDirection.UP
        dy > 0f && bound.down -> SwipeDirection.DOWN
        else -> null
    }

    private fun classifyHorizontal(dx: Float, bound: BoundDirections): SwipeDirection? = when {
        dx < 0f && bound.left -> SwipeDirection.LEFT
        dx > 0f && bound.right -> SwipeDirection.RIGHT
        else -> null
    }

    // Resolves the effective swipe action for a placed item in [direction]:
    // item-specific binding wins; otherwise an APP item inherits from its AppOverride.
    fun resolve(
        item: LauncherItem,
        direction: SwipeDirection,
        appOverrides: Map<String, AppOverride> = emptyMap()
    ): BoundSwipe? = ownSwipe(item, direction) ?: item
        .takeIf { it.itemType == ItemType.APP }
        ?.let(AppItemEdits::appKey)
        ?.let(appOverrides::get)
        ?.let { appDefaultSwipe(it, direction) }

    fun ownSwipe(item: LauncherItem, direction: SwipeDirection): BoundSwipe? {
        val pair = when (direction) {
            SwipeDirection.UP -> item.swipeAction to item.swipeLabel
            SwipeDirection.DOWN -> item.swipeActionDown to item.swipeLabelDown
            SwipeDirection.LEFT -> item.swipeActionLeft to item.swipeLabelLeft
            SwipeDirection.RIGHT -> item.swipeActionRight to item.swipeLabelRight
        }
        return pair.first?.let { BoundSwipe(it, pair.second, fromAppDefault = false) }
    }

    fun appDefaultSwipe(override: AppOverride, direction: SwipeDirection): BoundSwipe? {
        val pair = when (direction) {
            SwipeDirection.UP -> override.swipeUp to override.swipeUpLabel
            SwipeDirection.DOWN -> override.swipeDown to override.swipeDownLabel
            SwipeDirection.LEFT -> override.swipeLeft to override.swipeLeftLabel
            SwipeDirection.RIGHT -> override.swipeRight to override.swipeRightLabel
        }
        return pair.first?.let { BoundSwipe(it, pair.second, fromAppDefault = true) }
    }

    // All directions claimed by [item], accounting for swipe-to-open folders and app defaults.
    fun boundDirections(
        item: LauncherItem,
        appOverrides: Map<String, AppOverride> = emptyMap()
    ): BoundDirections {
        val opensUp = item.itemType == ItemType.FOLDER && item.swipeToOpen
        return BoundDirections(
            up = opensUp || resolve(item, SwipeDirection.UP, appOverrides) != null,
            down = resolve(item, SwipeDirection.DOWN, appOverrides) != null,
            left = resolve(item, SwipeDirection.LEFT, appOverrides) != null,
            right = resolve(item, SwipeDirection.RIGHT, appOverrides) != null
        )
    }

    // Compact signature key for workspace/dock diffing so editing an item or
    // app-default swipe refreshes both the mark and the touch listener.
    fun signature(item: LauncherItem, appOverrides: Map<String, AppOverride>): String =
        SwipeDirection.entries.joinToString(",") { dir ->
            resolve(item, dir, appOverrides)?.action.orEmpty()
        } + ",${item.swipeToOpen}"

    fun withItemSwipe(
        item: LauncherItem,
        direction: SwipeDirection,
        target: String?,
        label: String?
    ): LauncherItem = when (direction) {
        SwipeDirection.UP -> item.copy(swipeAction = target, swipeLabel = label)
        SwipeDirection.DOWN -> item.copy(swipeActionDown = target, swipeLabelDown = label)
        SwipeDirection.LEFT -> item.copy(swipeActionLeft = target, swipeLabelLeft = label)
        SwipeDirection.RIGHT -> item.copy(swipeActionRight = target, swipeLabelRight = label)
    }

    fun withAppDefaultSwipe(
        override: AppOverride,
        direction: SwipeDirection,
        target: String?,
        label: String?
    ): AppOverride = when (direction) {
        SwipeDirection.UP -> override.copy(swipeUp = target, swipeUpLabel = label)
        SwipeDirection.DOWN -> override.copy(swipeDown = target, swipeDownLabel = label)
        SwipeDirection.LEFT -> override.copy(swipeLeft = target, swipeLeftLabel = label)
        SwipeDirection.RIGHT -> override.copy(swipeRight = target, swipeRightLabel = label)
    }
}
