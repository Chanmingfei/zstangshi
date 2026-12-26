package com.tstc.zstangshi.ui

import android.content.Context
import android.content.res.Configuration
import com.tstc.zstangshi.data.Store
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 主题状态（内存中的唯一真相）：明暗模式 + 主题配色 key + 配色风格 + 纯黑开关。
 *
 * 关键点：切换主题**不改 Configuration 的 uiMode、也不 recreate Activity**。
 * 调色板由 84 套无资源限定符的 Palette* 显式提供（7 个种子 × 4 种风格 × 明暗 / 纯黑），
 * BaseActivity 通过 theme.applyStyle() 原地换色，各页面收到通知后原地重绘，
 * 因此不会出现「重新进入 / 页面跳动 / 滚动位置丢失」。
 */
object ThemeRuntime {

    @Volatile private var mode = Store.THEME_SYSTEM
    @Volatile private var palette = ThemeColors.SKY_BLUE
    @Volatile private var colorStyle = ThemeColors.STYLE_VIVID
    @Volatile private var pureBlack = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** 冷启动时从偏好初始化一次；之后所有切换都经 setMode / setPalette 等。 */
    fun init(context: Context) {
        val s = Store(context)
        mode = s.themeMode()
        palette = s.themeColor()
        colorStyle = s.colorStyle()
        pureBlack = s.pureBlack()
    }

    fun mode(): Int = mode

    fun paletteKey(): String = palette

    fun colorStyle(): Int = colorStyle

    fun pureBlack(): Boolean = pureBlack

    fun isNight(context: Context): Boolean = when (mode) {
        Store.THEME_DARK -> true
        Store.THEME_LIGHT -> false
        else -> {
            val sys = context.applicationContext.resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK
            sys == Configuration.UI_MODE_NIGHT_YES
        }
    }

    /** Store 落盘后调用：同步内存状态并通知所有界面原地换色。 */
    fun setModeFromStore(m: Int) {
        mode = m
        notifyChanged()
    }

    /** Store 落盘后调用：同步内存状态并通知所有界面原地换色。 */
    fun setPaletteFromStore(key: String) {
        palette = key
        notifyChanged()
    }

    /** Store 落盘后调用：同步内存状态并通知所有界面原地换色。 */
    fun setColorStyleFromStore(style: Int) {
        colorStyle = style
        notifyChanged()
    }

    /** Store 落盘后调用：同步内存状态并通知所有界面原地换色。 */
    fun setPureBlackFromStore(enabled: Boolean) {
        pureBlack = enabled
        notifyChanged()
    }

    /** 跟随系统时系统明暗变了：只通知原地刷新。 */
    fun onSystemUiModeChanged() {
        if (mode == Store.THEME_SYSTEM) notifyChanged()
    }

    fun register(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unregister(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        for (l in listeners) {
            try {
                l()
            } catch (t: Throwable) {
                android.util.Log.e("ThemeRuntime", "apply theme in place failed", t)
            }
        }
    }
}
