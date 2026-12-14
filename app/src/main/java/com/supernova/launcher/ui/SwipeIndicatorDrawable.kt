package com.supernova.launcher.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.IconNormalizer
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.BoundDirections
import kotlin.math.sqrt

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
    private var visible = 1f
    private var round = false
    private var bars: List<IndicatorGeometry.Bar> = emptyList()

    // Sets the marks on `icon`'s visible edge; no icon (not rendered yet)
    // leaves them on the view's.
    fun fit(icon: Drawable?) {
        val footprint = icon?.let { IconNormalizer.footprint(it, MEASURE_PX, SOLID_ALPHA) }
        visible = footprint?.box?.coerceIn(MIN_VISIBLE, 1f) ?: 1f
        round = footprint?.round == true
        layout(bounds)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        layout(bounds)
    }

    private fun layout(b: Rect) {
        bars = if (b.isEmpty) {
            emptyList()
        } else {
            IndicatorGeometry.bars(
                b.exactCenterX(), b.exactCenterY(), minOf(b.width(), b.height()).toFloat(),
                directions, thickness, inset, visible, round
            )
        }
    }

    override fun draw(canvas: Canvas) {
        for (bar in bars) {
            rect.set(bar.left, bar.top, bar.right, bar.bottom)
            val radius = thickness / 2f
            canvas.drawRoundRect(
                rect.left, rect.top + inset, rect.right, rect.bottom + inset, radius, radius, shadow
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
        // The color picked for the mark, or the label's where none is.
        fun color(prefs: LauncherPrefs?, labelColor: Int): Int =
            LabelStyler.parseColor(prefs?.iconSwipeIndicatorColor.orEmpty(), labelColor)

        private const val SHADOW_ALPHA = 90
        private const val THICKNESS_DP = 2f
        private const val INSET_DP = 1f
        // Measuring draws the icon this small; a soft shadow under 50% opaque
        // is not the icon's edge.
        private const val MEASURE_PX = 48
        private const val SOLID_ALPHA = 128
        private const val MIN_VISIBLE = 0.3f
    }
}

// Where the bars go, as plain numbers so a test can check them. The art spans
// `visible` of a `side` square centred on (cx, cy); one that is `round` falls
// away from a bar's ends, so the bar sits that much further in.
internal object IndicatorGeometry {
    class Bar(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private const val BAR_FRACTION = 3f

    @Suppress("LongParameterList")
    fun bars(
        cx: Float,
        cy: Float,
        side: Float,
        directions: BoundDirections,
        thickness: Float,
        inset: Float,
        visible: Float,
        round: Boolean
    ): List<Bar> {
        val art = side * visible
        val half = art / 2f
        val span = art / BAR_FRACTION
        val reach = span / 2f
        val edge = inset + if (round) half - sqrt(half * half - reach * reach) else 0f
        return buildList {
            if (directions.up) {
                val top = cy - half + edge
                add(Bar(cx - span / 2f, top, cx + span / 2f, top + thickness))
            }
            if (directions.down) {
                val bottom = cy + half - edge
                add(Bar(cx - span / 2f, bottom - thickness, cx + span / 2f, bottom))
            }
            if (directions.left) {
                val left = cx - half + edge
                add(Bar(left, cy - span / 2f, left + thickness, cy + span / 2f))
            }
            if (directions.right) {
                val right = cx + half - edge
                add(Bar(right - thickness, cy - span / 2f, right, cy + span / 2f))
            }
        }
    }
}
