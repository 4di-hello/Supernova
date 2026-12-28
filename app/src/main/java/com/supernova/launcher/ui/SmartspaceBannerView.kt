package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.smartspace.LocalSmartspace

// Compact wallpaper-safe At-a-Glance header showing the current date, optional
// local Breezy Weather summary, and either active media or the next calendar
// event. Hidden (GONE) by default until enabled in Home screen settings.
class SmartspaceBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val primaryView = FadingTextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, PRIMARY_TEXT_SP)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(SHADOW_RADIUS, 0f, SHADOW_DY, SHADOW_COLOR)
    }

    private val secondaryView = FadingTextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, SECONDARY_TEXT_SP)
        alpha = SECONDARY_ALPHA
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(SHADOW_RADIUS, 0f, SHADOW_DY, SHADOW_COLOR)
        visibility = View.GONE
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        val padH = dp(PAD_H_DP)
        val padV = dp(PAD_V_DP)
        setPadding(padH, padV, padH, padV)
        val ripple = TypedValue()
        if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
            setBackgroundResource(ripple.resourceId)
        }
        isClickable = true
        isFocusable = true
        addView(primaryView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(
            secondaryView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(LINE_GAP_DP)
            }
        )
    }

    fun render(display: LocalSmartspace.SmartspaceDisplay) {
        primaryView.text = display.primary
        val secondary = display.secondary
        if (secondary.isNullOrBlank()) {
            secondaryView.visibility = View.GONE
            contentDescription = display.primary
        } else {
            secondaryView.text = secondary
            secondaryView.visibility = View.VISIBLE
            contentDescription = "${display.primary}. $secondary"
        }
    }

    fun applyTextColor(color: Int) {
        primaryView.setTextColor(color)
        secondaryView.setTextColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val PRIMARY_TEXT_SP = 17f
        const val SECONDARY_TEXT_SP = 13f
        const val SECONDARY_ALPHA = 0.88f
        const val SHADOW_RADIUS = 3f
        const val SHADOW_DY = 1f
        const val SHADOW_COLOR = 0x80000000.toInt()
        const val PAD_H_DP = 4
        const val PAD_V_DP = 4
        const val LINE_GAP_DP = 2
    }
}
