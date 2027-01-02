package com.tstc.zstangshi.ui

import android.content.Context
import android.content.res.Configuration
import com.tstc.zstangshi.data.Store
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 主题状态（内存中的唯一真相）：明暗模式 + 主题配色 key。
 *
 * 关键点：切换主题**不改 Configuration 的 uiMode、也不 recreate Activity**。
 * 调色板由 14 套无资源限定符的 Palette* 显式提供（浅色 7 套 + *Night 7 套），
 * BaseActivity 通过 theme.applyStyle() 原地换色，各页面收到通知后原地重绘，
 * 因此不会出现「重新进入 / 页面跳动 / 滚动位置丢失」。
 */
object ThemeRuntime {

    @Volatile private var mode = Store.THEME_SYSTEM
    @Volatile private var palette = ThemeColors.SKY_BLUE

    /** 「跟随壁纸」模式下记忆的品牌色（浅 / 深两档）；init 时从 Store 恢复。 */
    @Volatile var wallpaperLight: Int = 0xFF0062CC.toInt()
        private set
    @Volatile var wallpaperDark: Int = 0xFF2E86E8.toInt()
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** 冷启动时从偏好初始化一次；之后所有切换都经 setMode / setPalette。 */
    fun init(context: Context) {
        val s = Store(context)
        mode = s.themeMode()
        palette = s.themeColor()
        try {
            wallpaperLight = s.wallpaperLight()
            wallpaperDark = s.wallpaperDark()
        } catch (_: Throwable) {
        }
    }

    fun mode(): Int = mode

    fun paletteKey(): String = palette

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

    /** 壁纸取色更新（Store 已落盘）：当前是「跟随壁纸」时才通知界面原地换色。 */
    fun setWallpaperColors(light: Int, dark: Int) {
        wallpaperLight = light
        wallpaperDark = dark
        wallpaperEpoch++
        if (palette == ThemeColors.WALLPAPER) notifyChanged()
    }

    /** 壁纸取色版本号：Compose 侧据此重组（paletteKey 不变时颜色也会变）。 */
    @Volatile var wallpaperEpoch: Int = 0
        private set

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
