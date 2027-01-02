package com.tstc.zstangshi.coui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tstc.zstangshi.data.Store

/**
 * 主题状态：读写仍走 [Store] 与 [com.tstc.zstangshi.ui.ThemeRuntime]，
 * 保证老界面与新 COUI 界面共享同一份主题偏好。
 */
@Stable
class CouiAppState(private val store: Store) {
    var mode by mutableIntStateOf(store.themeMode())
        private set
    var paletteKey by mutableStateOf(store.themeColor())
        private set

    /** 壁纸取色版本：「跟随壁纸」下颜色变化而 key 不变时，靠它驱动重组。 */
    var wallpaperEpoch by mutableIntStateOf(com.tstc.zstangshi.ui.ThemeRuntime.wallpaperEpoch)
        private set

    /** 课表 / 作息等本地数据版本：导入备份、设置页返回后可主动 +1 让页面重读。 */
    var dataVersion by mutableIntStateOf(0)
        private set

    fun bumpData() {
        dataVersion++
    }

    fun isDark(systemDark: Boolean): Boolean = when (mode) {
        Store.THEME_DARK -> true
        Store.THEME_LIGHT -> false
        else -> systemDark
    }

    /** 0=浅色 1=深色 2=跟随系统 */
    fun modeIndex(): Int = when (mode) {
        Store.THEME_LIGHT -> 0
        Store.THEME_DARK -> 1
        else -> 2
    }

    fun setModeByIndex(index: Int) {
        val m = when (index) {
            0 -> Store.THEME_LIGHT
            1 -> Store.THEME_DARK
            else -> Store.THEME_SYSTEM
        }
        changeMode(m)
    }

    fun changeMode(m: Int) {
        mode = m
        store.setThemeMode(m)
    }

    fun setPalette(key: String) {
        paletteKey = key
        store.setThemeColor(key)
    }

    /** 把外部（旧界面 / 系统 / 壁纸取色）改动同步到 Compose 状态。 */
    fun sync() {
        mode = store.themeMode()
        paletteKey = store.themeColor()
        wallpaperEpoch = com.tstc.zstangshi.ui.ThemeRuntime.wallpaperEpoch
    }
}
