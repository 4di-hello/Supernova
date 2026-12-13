package com.supernova.launcher.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.BoundDirections

// Directional marks around an icon that has 4-way swipe actions bound to it,
// drawn as its foreground so they cost no layout and never shift labels.
// Each bound direction draws a short rounded bar along that edge (top, bottom,
// left, right). Defaulting to bottom preserves the single-bar preview look.
class SwipeIndicatorDrawable(
    density: Float,
    color: Int,
    private val directions: BoundDirections = BoundDirections(down = true)
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    // A subtle shadow keeps light marks legible over pale wallpapers.
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = Color.argb(SHADOW_ALPHA, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val thickness = THICKNESS_DP * density
    private val inset = INSET_DP * density
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val span = minOf(b.width(), b.height()) / BAR_FRACTION
        if (directions.up) {
            drawBar(canvas, b.exactCenterX() - span / 2f, b.top + inset, span, thickness)
        }
        if (directions.down) {
            drawBar(canvas, b.exactCenterX() - span / 2f, b.bottom - thickness - inset, span, thickness)
        }
        if (directions.left) {
            drawBar(canvas, b.left + inset, b.exactCenterY() - span / 2f, thickness, span)
        }
        if (directions.right) {
            drawBar(canvas, b.right - thickness - inset, b.exactCenterY() - span / 2f, thickness, span)
        }
    }

    private fun drawBar(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        rect.set(left, top, left + width, top + height)
        val radius = thickness / 2f
        canvas.drawRoundRect(
            rect.left, rect.top + inset, rect.right, rect.bottom + inset, radius, radius, shadow
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Drawable", ReplaceWith("PixelFormat.TRANSLUCENT"))
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        // The color picked for the mark, or the label's where none is.
        fun color(prefs: LauncherPrefs?, labelColor: Int): Int =
            LabelStyler.parseColor(prefs?.iconSwipeIndicatorColor.orEmpty(), labelColor)

        private const val SHADOW_ALPHA = 90
        private const val THICKNESS_DP = 2f
        private const val INSET_DP = 1f
        private const val BAR_FRACTION = 3f
    }
}
