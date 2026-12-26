package com.tstc.zstangshi.ui

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.ThemeColors

/** 「主题配色」底部色卡：选中立即落盘并重建当前页，全 App 一起换色。 */
object PaletteSheet {

    fun show(host: Activity, current: String, onPick: (String) -> Unit) {
        val dp = Math.round(host.resources.displayMetrics.density)
        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp * 20, 0, dp * 20, dp * 18)

        val title = TextView(host)
        title.text = "主题配色"
        title.setTextSize(15f)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(host, R.color.text_primary))
        title.setPadding(dp * 2, dp * 4, 0, dp * 10)
        box.addView(title)

        val handle = arrayOfNulls<Sheet.Handle>(1)
        for (p in ThemeColors.presets()) {
            val on = p.key == current
            val row = LinearLayout(host)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp * 12, dp * 11, dp * 12, dp * 11)

            val g = GradientDrawable()
            g.setColor(if (on) ThemeColors.resolve(host, R.color.brand_soft) else ThemeColors.color(host, R.color.bg_sunken))
            g.cornerRadius = (dp * 12).toFloat()
            row.background = g

            // 色点：苹果风用四色小块表示「彩色图标」，其余主题用单色圆点
            val swatchWrap = LinearLayout(host)
            swatchWrap.orientation = LinearLayout.HORIZONTAL
            swatchWrap.gravity = Gravity.CENTER_VERTICAL
            if (p.key == ThemeColors.APPLE) {
                val dots = intArrayOf(
                    0xFF007AFF.toInt(), 0xFFFF9500.toInt(),
                    0xFF34C759.toInt(), 0xFFAF52DE.toInt()
                )
                for ((i, col) in dots.withIndex()) {
                    val dot = View(host)
                    val dg = GradientDrawable()
                    dg.setColor(col)
                    dg.cornerRadius = (dp * 5).toFloat()
                    dot.background = dg
                    val lp = LinearLayout.LayoutParams(dp * 10, dp * 10)
                    if (i > 0) lp.leftMargin = dp * 2
                    swatchWrap.addView(dot, lp)
                }
            } else {
                val dot = View(host)
                val dg = GradientDrawable()
                dg.setColor(ThemeColors.swatch(host, p.key))
                dg.cornerRadius = (dp * 11).toFloat()
                dot.background = dg
                swatchWrap.addView(dot, LinearLayout.LayoutParams(dp * 22, dp * 22))
            }
            row.addView(swatchWrap, LinearLayout.LayoutParams(dp * 48, dp * 24))

            val text = LinearLayout(host)
            text.orientation = LinearLayout.VERTICAL
            val name = TextView(host)
            name.text = p.name
            name.setTextSize(14.5f)
            name.setTextColor(if (on) ThemeColors.resolve(host, R.color.brand_on_soft) else ThemeColors.color(host, R.color.text_primary))
            if (on) name.typeface = android.graphics.Typeface.DEFAULT_BOLD
            text.addView(name)
            row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            if (on) {
                val tick = TextView(host)
                tick.text = "✓"
                tick.setTextSize(15f)
                tick.typeface = android.graphics.Typeface.DEFAULT_BOLD
                tick.setTextColor(ThemeColors.resolve(host, R.color.brand))
                row.addView(tick)
            }

            row.setOnClickListener {
                handle[0]?.dismiss()
                if (p.key != Store(host).themeColor()) {
                    Store(host).setThemeColor(p.key)
                    onPick(p.key)
                }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp * 7
            box.addView(row, lp)
        }

        handle[0] = Sheet.show(host, box, -1)
    }
}
