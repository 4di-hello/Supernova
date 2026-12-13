package com.supernova.launcher.ui

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

// Holds parent scrolling/paging off an icon with bound swipes until the finger
// moves past touchSlop: a move in a claimed direction stays on the icon so its
// swipe fires instead of being cancelled by a folder grid or ViewPager2; an
// unbound direction immediately releases back to the parent.
class FolderTileSwipeHold(
    view: View,
    private val claimsUp: Boolean,
    private val claimsDown: Boolean,
    private val claimsLeft: Boolean = false,
    private val claimsRight: Boolean = false
) {
    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var settled = false

    fun onTouch(v: View, event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(v, event.rawX, event.rawY)
            MotionEvent.ACTION_MOVE -> onMove(v, event.rawX, event.rawY)
        }
    }

    private fun onDown(v: View, rawX: Float, rawY: Float) {
        startX = rawX
        startY = rawY
        settled = false
        v.parent?.requestDisallowInterceptTouchEvent(true)
    }

    private fun onMove(v: View, rawX: Float, rawY: Float) {
        if (settled) return
        val dx = rawX - startX
        val dy = rawY - startY
        if (abs(dx) <= slop && abs(dy) <= slop) return
        settled = true
        if (!keeps(dx, dy, claimsUp, claimsDown, claimsLeft, claimsRight)) {
            v.parent?.requestDisallowInterceptTouchEvent(false)
        }
    }

    companion object {
        // dx, dy: finger travel in screen pixels (right positive, down positive).
        @Suppress("LongParameterList")
        fun keeps(
            dx: Float,
            dy: Float,
            claimsUp: Boolean,
            claimsDown: Boolean,
            claimsLeft: Boolean = false,
            claimsRight: Boolean = false
        ): Boolean {
            val vertical = (claimsUp && -dy > abs(dx)) || (claimsDown && dy > abs(dx))
            val horizontal = (claimsLeft && -dx > abs(dy)) || (claimsRight && dx > abs(dy))
            return vertical || horizontal
        }
    }
}
