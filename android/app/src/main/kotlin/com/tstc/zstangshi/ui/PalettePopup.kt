package com.tstc.zstangshi.ui

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

object PalettePopup {
    fun show(host: Activity, anchor: View, current: String, onPick: (String) -> Unit) {
        val presets = ThemeColors.presets()
        AnchorPopup.show(host, anchor, presets.map { it.name },
            selected = presets.indexOfFirst { it.key == current }, themeMenu = true,
            preview = { swatch(host, presets[it].key) }
        ) { onPick(presets[it].key) }
    }

    private fun swatch(host: Activity, key: String): View {
        fun dp(n: Int) = Math.round(host.resources.displayMetrics.density * n)
        val apple = key == ThemeColors.APPLE
        val colors = if (apple) intArrayOf(
            0xFF007AFF.toInt(), 0xFFFF9500.toInt(), 0xFF34C759.toInt(), 0xFFAF52DE.toInt()
        ) else intArrayOf(ThemeColors.swatch(host, key))
        val size = dp(if (apple) 9 else 21)
        return LinearLayout(host).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(49), dp(24))
            for ((i, color) in colors.withIndex()) {
                val dot = View(host)
                dot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                }
                addView(dot, LinearLayout.LayoutParams(size, size).apply {
                    if (i > 0) leftMargin = dp(2)
                })
            }
        }
    }
}
