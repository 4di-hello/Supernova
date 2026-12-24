package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.BoundDirections

// Directional marks around an icon that has 4-way swipe actions bound to it,
// drawn as its foreground so they cost no layout and never shift labels.
// Each bound direction draws a short rounded bar just outside that edge (top,
// bottom, left, right), in the padding the icon's tile keeps. Defaulting to
// bottom preserves the single-bar preview look.
//
// The bars lie off the icon view's edge, which the art never passes, so they
// stay clear of it whatever its shape or plate.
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
    private val gap = GAP_DP * density
    private val shadowOffset = SHADOW_OFFSET_DP * density
    private val rect = RectF()
    private var bars: List<IndicatorGeometry.Bar> = emptyList()

    override fun onBoundsChange(bounds: Rect) {
        layout(bounds)
    }

    private fun layout(b: Rect) {
        bars = if (b.isEmpty) {
            emptyList()
        } else {
            IndicatorGeometry.bars(
                b.exactCenterX(), b.exactCenterY(), minOf(b.width(), b.height()).toFloat(),
                directions, thickness, gap
            )
        }
    }

    override fun draw(canvas: Canvas) {
        for (bar in bars) {
            rect.set(bar.left, bar.top, bar.right, bar.bottom)
            val radius = thickness / 2f
            canvas.drawRoundRect(
                rect.left, rect.top + shadowOffset, rect.right, rect.bottom + shadowOffset, radius, radius, shadow
            )
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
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
        // The stored color that means black or white, whichever shows on the
        // wallpaper.
        const val AUTO = "auto"

        // The color picked for the mark: the label's where none is, black or
        // white by the wallpaper for AUTO (`context` tells which; without it,
        // white), else what was picked.
        fun color(prefs: LauncherPrefs?, labelColor: Int, context: Context? = null): Int =
            resolve(prefs?.iconSwipeIndicatorColor.orEmpty(), labelColor) {
                context?.let(WallpaperTone::isLight) ?: false
            }

        internal fun resolve(stored: String, labelColor: Int, wallpaperIsLight: () -> Boolean): Int = when (stored) {
            AUTO -> if (wallpaperIsLight()) Color.BLACK else Color.WHITE
            else -> LabelStyler.parseColor(stored, labelColor)
        }

        private const val SHADOW_ALPHA = 90
        private const val THICKNESS_DP = 1.5f
        // Clear of the art, with the bar still inside the 4dp the icon's tile keeps round it.
        private const val GAP_DP = 2.25f
        private const val SHADOW_OFFSET_DP = 1f
    }
}

// Where the bars go, as plain numbers so a test can check them: each lies
// `gap` clear of the edge of a `side` square centred on (cx, cy), outside it.
internal object IndicatorGeometry {
    class Bar(val left: Float, val top: Float, val right: Float, val bottom: Float)

    // A quarter of the side, less a nuance: the length Lawnchair's marks have.
    private const val LENGTH_FACTOR = 0.24f

    @Suppress("LongParameterList")
    fun bars(
        cx: Float,
        cy: Float,
        side: Float,
        directions: BoundDirections,
        thickness: Float,
        gap: Float
    ): List<Bar> {
        val half = side / 2f
        val span = side * LENGTH_FACTOR
        return buildList {
            if (directions.up) {
                val bottom = cy - half - gap
                add(Bar(cx - span / 2f, bottom - thickness, cx + span / 2f, bottom))
            }
            if (directions.down) {
                val top = cy + half + gap
                add(Bar(cx - span / 2f, top, cx + span / 2f, top + thickness))
            }
            if (directions.left) {
                val right = cx - half - gap
                add(Bar(right - thickness, cy - span / 2f, right, cy + span / 2f))
            }
            if (directions.right) {
                val left = cx + half + gap
                add(Bar(left, cy - span / 2f, left + thickness, cy + span / 2f))
            }
        }
    }
}
