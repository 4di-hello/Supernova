package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.SwipeDirection

// What an icon does when its 4-way swipe fires (#455): the icon nudges 8dp in
// the swipe direction (Y for up/down, X for left/right), runs its action, and
// settles cleanly back to rest.
object IconSwipeNudge {
    const val OFFSET_DP = 8f
    const val OUT_MS = 125L
    const val BACK_MS = 100L

    // Up is toward the top of the screen.
    fun offsetPx(density: Float, up: Boolean): Float =
        offsetPx(density, if (up) SwipeDirection.UP else SwipeDirection.DOWN)

    // Negative for up/left, positive for down/right.
    fun offsetPx(density: Float, direction: SwipeDirection): Float {
        val sign = when (direction) {
            SwipeDirection.UP, SwipeDirection.LEFT -> -1f
            SwipeDirection.DOWN, SwipeDirection.RIGHT -> 1f
        }
        return OFFSET_DP * density * sign
    }

    fun play(view: View, up: Boolean, prefs: LauncherPrefs, atRest: Boolean = false, then: () -> Unit) =
        play(view, if (up) SwipeDirection.UP else SwipeDirection.DOWN, prefs, atRest, then)

    fun play(
        view: View,
        direction: SwipeDirection,
        prefs: LauncherPrefs,
        atRest: Boolean = false,
        then: () -> Unit
    ) {
        // A swipe still nudging from the last flick finishes first.
        (view.getTag(R.id.tag_swipe_nudge) as? Animator)?.end()
        if (!Animations.enabled(prefs) || !view.isAttachedToWindow) {
            then()
            return
        }
        var ran = false
        val runOnce = {
            if (!ran) {
                ran = true
                then()
            }
        }
        val horizontal = direction == SwipeDirection.LEFT || direction == SwipeDirection.RIGHT
        val property = if (horizontal) View.TRANSLATION_X else View.TRANSLATION_Y
        val start = if (horizontal) view.translationX else view.translationY
        val offset = offsetPx(view.resources.displayMetrics.density, direction)
        val out = ObjectAnimator.ofFloat(view, property, start, offset)
            .setDuration(Animations.duration(prefs, OUT_MS))
        out.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (!atRest) runOnce()
            }
        })
        val back = ObjectAnimator.ofFloat(view, property, offset, 0f)
            .setDuration(Animations.duration(prefs, BACK_MS))
        val set = AnimatorSet()
        set.play(out).before(back)
        set.interpolator = DecelerateInterpolator()
        set.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (horizontal) view.translationX = 0f else view.translationY = 0f
                if (view.getTag(R.id.tag_swipe_nudge) === set) view.setTag(R.id.tag_swipe_nudge, null)
                runOnce()
            }
        })
        view.setTag(R.id.tag_swipe_nudge, set)
        set.start()
    }
}
