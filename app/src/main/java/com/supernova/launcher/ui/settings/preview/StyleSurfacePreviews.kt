package com.supernova.launcher.ui.settings.preview

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isNotEmpty
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.ui.FadingTextView
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.textSizeOf
import com.supernova.launcher.ui.theme.ResolvedSurface
import com.supernova.launcher.ui.theme.SurfaceShapes

// Dedicated live preview cards for the Style surfaces that don't have a
// settings-section preview of their own: Cards and Settings. (Popup reuses
// SettingsPreviewView's SupernovaPopupMenu preview directly.)
internal object StyleSurfacePreviews {

    private const val OPAQUE = 0xFF000000.toInt()
    private const val HALF = 0.5
    private const val CARD_LIFT_LIGHT = 0.7f
    private const val CARD_LIFT_DARK = 0.06f
    private const val CARD_RADIUS_DP = 20
    private const val TILE_SIZE_DP = 36
    private const val TILE_RADIUS_DP = 10
    private const val TILE_ICON_DP = 20
    private const val TILE_ALPHA = 38
    private const val SUBTITLE_ALPHA = 0xB3
    private const val DIVIDER_ALPHA = 0x1F
    private const val PILL_ALPHA = 28
    private const val PILL_RADIUS_DP = 16
    private const val PILL_ICON_DP = 22
    private const val ACCENT_DOT_DP = 10
    private const val CHEVRON_DP = 16
    private const val SWITCH_W_DP = 40
    private const val SWITCH_H_DP = 24
    private const val SWITCH_THUMB_DP = 18
    private const val SWITCH_PAD_DP = 3
    private const val ON_LIGHT_ACCENT = 0xFF11161D.toInt()
    private const val PAD_H_DP = 14
    private const val PAD_V_DP = 12
    private const val GAP_SM_DP = 8
    private const val GAP_MS_DP = 10
    private const val GAP_XS_DP = 4
    private const val CAPTION_SP = 12f
    private const val CARD_SAMPLE_APPS = 2

    data class CardPreview(val view: View, val background: Drawable)

    // A Feed card over the wallpaper: title, accent caption, and real app
    // shortcut pills so background, opacity, text and accent all show live.
    fun card(
        context: Context,
        resolved: ResolvedSurface,
        apps: List<Pair<LaunchableApp, Drawable>>
    ): CardPreview {
        val bg = SurfaceShapes.background(resolved.surface, null, context.dp(CARD_RADIUS_DP).toFloat())
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            val padH = context.dp(PAD_H_DP)
            val padV = context.dp(PAD_V_DP)
            setPadding(padH, padV, padH, padV)
        }
        card.addView(cardHeader(context, resolved))
        val pills = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        apps.take(CARD_SAMPLE_APPS).forEachIndexed { index, (app, icon) ->
            pills.addView(
                cardActionPill(context, app.label, icon, resolved),
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (index > 0) marginStart = context.dp(GAP_SM_DP) }
            )
        }
        if (pills.isNotEmpty()) {
            card.addView(
                pills,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = context.dp(GAP_MS_DP) }
            )
        }
        return CardPreview(card, bg)
    }

    private fun cardHeader(context: Context, resolved: ResolvedSurface): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                FadingTextView(context).apply {
                    setText(R.string.style_cards)
                    setTextColor(resolved.text)
                    textSizeOf(R.dimen.text_body)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(
                FadingTextView(context).apply {
                    setText(R.string.settings_section_feed)
                    setTextColor(resolved.accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, CAPTION_SP)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
            )
        }

    private fun cardActionPill(
        context: Context,
        label: String,
        icon: Drawable,
        resolved: ResolvedSurface
    ): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = context.dp(GAP_MS_DP)
        val padV = context.dp(GAP_XS_DP)
        setPadding(padH, padV, padH, padV)
        background = GradientDrawable().apply {
            cornerRadius = context.dp(PILL_RADIUS_DP).toFloat()
            setColor(ColorUtils.setAlphaComponent(resolved.text, PILL_ALPHA))
        }
        val iconPx = context.dp(PILL_ICON_DP)
        addView(
            ImageView(context).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(iconPx, iconPx)
        )
        addView(
            FadingTextView(context).apply {
                text = label
                setTextColor(resolved.text)
                textSizeOf(R.dimen.text_secondary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = context.dp(GAP_SM_DP) }
        )
    }

    // Miniature Settings screen mirroring SettingsActivity.applySettingsSurface:
    // page background, group label, lifted card with an accented section row
    // and an active toggle row so Background, Text and Accent preview accurately.
    fun settings(context: Context, resolved: ResolvedSurface): View {
        val surface = resolved.surface
        val secondary = ColorUtils.setAlphaComponent(resolved.text, SUBTITLE_ALPHA)
        val cardColor = settingsCardColor(context, surface)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = context.dp(PAD_H_DP)
            val padV = context.dp(PAD_V_DP)
            setPadding(padH, padV, padH, padV)
        }
        container.addView(
            FadingTextView(context).apply {
                setText(R.string.settings_title)
                setTextColor(secondary)
                textSizeOf(R.dimen.text_secondary)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(context.dp(PAD_H_DP), 0, context.dp(PAD_H_DP), context.dp(GAP_SM_DP))
            }
        )
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = context.dp(CARD_RADIUS_DP).toFloat()
                setColor(cardColor)
            }
            val padV = context.dp(GAP_XS_DP)
            setPadding(0, padV, 0, padV)
        }
        card.addView(settingsAccentRow(context, resolved, secondary))
        card.addView(
            View(context).apply {
                setBackgroundColor(ColorUtils.setAlphaComponent(resolved.text, DIVIDER_ALPHA))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                marginStart = context.dp(PAD_H_DP)
                marginEnd = context.dp(PAD_H_DP)
            }
        )
        card.addView(settingsToggleRow(context, resolved, secondary))
        container.addView(card)
        return container
    }

    private fun settingsCardColor(context: Context, surface: Int): Int {
        if (surface == context.getColor(R.color.background)) return context.getColor(R.color.surface)
        val light = ColorUtils.calculateLuminance(surface or OPAQUE) > HALF
        val lift = if (light) CARD_LIFT_LIGHT else CARD_LIFT_DARK
        return ColorUtils.blendARGB(surface, Color.WHITE, lift)
    }

    private fun settingsAccentRow(context: Context, resolved: ResolvedSurface, secondary: Int): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = context.dp(PAD_H_DP)
            val padV = context.dp(GAP_MS_DP)
            setPadding(padH, padV, padH, padV)
            val tileSize = context.dp(TILE_SIZE_DP)
            val iconSize = context.dp(TILE_ICON_DP)
            addView(
                FrameLayout(context).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = context.dp(TILE_RADIUS_DP).toFloat()
                        setColor(ColorUtils.setAlphaComponent(resolved.accent, TILE_ALPHA))
                    }
                    addView(
                        ImageView(context).apply {
                            setImageResource(R.drawable.ic_tab_style)
                            setColorFilter(resolved.accent)
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        },
                        FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                    )
                },
                LinearLayout.LayoutParams(tileSize, tileSize)
            )
            addView(
                FadingTextView(context).apply {
                    setText(R.string.accent_color)
                    setTextColor(resolved.text)
                    textSizeOf(R.dimen.text_body)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = context.dp(PAD_H_DP)
                }
            )
            val dotPx = context.dp(ACCENT_DOT_DP)
            addView(
                View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(resolved.accent)
                    }
                },
                LinearLayout.LayoutParams(dotPx, dotPx).apply { marginEnd = context.dp(GAP_SM_DP) }
            )
            val chevronPx = context.dp(CHEVRON_DP)
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_settings_chevron)
                    setColorFilter(secondary)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(chevronPx, chevronPx)
            )
        }

    private fun settingsToggleRow(context: Context, resolved: ResolvedSurface, secondary: Int): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = context.dp(PAD_H_DP)
            val padV = context.dp(GAP_MS_DP)
            setPadding(padH, padV, padH, padV)
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        FadingTextView(context).apply {
                            setText(R.string.settings)
                            setTextColor(resolved.text)
                            textSizeOf(R.dimen.text_body)
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        }
                    )
                    addView(
                        FadingTextView(context).apply {
                            setText(R.string.style_preview_sample)
                            setTextColor(secondary)
                            textSizeOf(R.dimen.text_secondary)
                        }
                    )
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(accentSwitchPreview(context, resolved.accent))
        }

    // Compact ON switch pill drawn directly from resolved.accent so accent
    // edits preview immediately without recreating SettingsActivity.
    private fun accentSwitchPreview(context: Context, accent: Int): View {
        val w = context.dp(SWITCH_W_DP)
        val h = context.dp(SWITCH_H_DP)
        val thumb = context.dp(SWITCH_THUMB_DP)
        val pad = context.dp(SWITCH_PAD_DP)
        val opaqueAccent = accent or OPAQUE
        val thumbColor = if (ColorUtils.calculateContrast(Color.WHITE, opaqueAccent) >=
            ColorUtils.calculateContrast(Color.BLACK, opaqueAccent)
        ) {
            Color.WHITE
        } else {
            ON_LIGHT_ACCENT
        }
        return FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(w, h)
            background = GradientDrawable().apply {
                cornerRadius = h / 2f
                setColor(accent)
            }
            addView(
                View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(thumbColor)
                    }
                },
                FrameLayout.LayoutParams(thumb, thumb, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                    marginEnd = pad
                }
            )
        }
    }
}
