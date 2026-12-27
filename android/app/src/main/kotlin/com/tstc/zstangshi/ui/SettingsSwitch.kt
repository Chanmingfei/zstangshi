package com.tstc.zstangshi.ui

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.Switch
import com.tstc.zstangshi.R

/** 原生 Switch 负责滑动、动画打断、按压反馈和无障碍。整行共用它的 checked 状态。 */
class SettingsSwitch(context: Context, label: String, initial: Boolean,
                     onRequest: (Boolean) -> Boolean) : Switch(context) {
    // Switch 的构造过程也会调用 setChecked，初始化完毕后才处理用户请求。
    private var requestChange: ((Boolean) -> Boolean)? = null

    init {
        text = label
        textSize = 14f
        showText = false
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        val density = resources.displayMetrics.density
        minimumHeight = Math.round(48 * density)
        switchPadding = Math.round(12 * density)
        refreshColors()
        syncChecked(initial)
        requestChange = onRequest
    }

    override fun setChecked(checked: Boolean) {
        val current = isChecked
        val accepted = checked == current || requestChange?.invoke(checked) != false
        // 拖动松手时，即使请求被拒也要让原生滑块从当前位置滑回。
        super.setChecked(if (accepted) checked else current)
    }

    /** 弹层保存、权限回调或外部回滚，直接同步，不再发起用户请求。 */
    fun syncChecked(checked: Boolean) = super.setChecked(checked)

    fun refreshColors() {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val brand = ThemeColors.color(context, R.color.brand)
        val off = ThemeColors.color(context, R.color.text_tertiary)
        setTextColor(ThemeColors.color(context, R.color.text_primary))
        thumbTintList = ColorStateList(states, intArrayOf(brand, off))
        trackTintList = ColorStateList(states, intArrayOf(alphaOf(brand, 0.48f), alphaOf(off, 0.38f)))
    }
}
