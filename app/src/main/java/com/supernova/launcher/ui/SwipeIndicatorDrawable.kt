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
import com.supernova.launcher.data.IconNormalizer
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.BoundDirections

// Directional marks around an icon that has 4-way swipe actions bound to it,
// drawn as its foreground so they cost no layout and never shift labels.
// Each bound direction draws a short rounded bar just outside that edge (top,
// bottom, left, right), in the padding the icon's tile keeps. Defaulting to
// bottom preserves the single-bar preview look.
//
// The bars are placed from the icon's visible edge, not its view's: the art
// rarely fills the view (a shape's footprint, an icon pack's plate). fit()
// measures the art once it is known.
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
    private val rect = RectF()
    private var visible = 1f
    private var bars: List<IndicatorGeometry.Bar> = emptyList()

    // Sets the marks on `icon`'s visible edge; no icon (not rendered yet)
    // leaves them on the view's.
    fun fit(icon: Drawable?) {
        val footprint = icon?.let { IconNormalizer.footprint(it, MEASURE_PX, SOLID_ALPHA) }
        visible = footprint?.box?.coerceIn(MIN_VISIBLE, 1f) ?: 1f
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
                directions, thickness, gap, visible
            )
        }
    }

    override fun draw(canvas: Canvas) {
        for (bar in bars) {
            rect.set(bar.left, bar.top, bar.right, bar.bottom)
            val radius = thickness / 2f
            canvas.drawRoundRect(
                rect.left, rect.top + gap, rect.right, rect.bottom + gap, radius, radius, shadow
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
        private const val THICKNESS_DP = 2f
        // Clear of the art, inside the 4dp the icon's tile keeps round it.
        private const val GAP_DP = 1.5f
        // Measuring draws the icon this small; a soft shadow under 50% opaque
        // is not the icon's edge.
        private const val MEASURE_PX = 48
        private const val SOLID_ALPHA = 128
        private const val MIN_VISIBLE = 0.3f
    }
}

// Where the bars go, as plain numbers so a test can check them. The art spans
// `visible` of a `side` square centred on (cx, cy); each bar lies `gap` clear
// of its edge, outside it.
internal object IndicatorGeometry {
    class Bar(val left: Float, val top: Float, val right: Float, val bottom: Float)

    // A nuance longer than a third of the art.
    private const val BAR_FRACTION = 2.5f

    @Suppress("LongParameterList")
    fun bars(
        cx: Float,
        cy: Float,
        side: Float,
        directions: BoundDirections,
        thickness: Float,
        gap: Float,
        visible: Float
    ): List<Bar> {
        val art = side * visible
        val half = art / 2f
        val span = art / BAR_FRACTION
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
