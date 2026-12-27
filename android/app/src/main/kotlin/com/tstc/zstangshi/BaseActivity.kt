package com.tstc.zstangshi

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.ThemeRecolor
import com.tstc.zstangshi.ui.ThemeRuntime
import com.tstc.zstangshi.ui.WindowThemeFade

/**
 * 所有界面的基类：统一套用当前主题调色板，并在主题 / 明暗变化时原地换色。
 *
 * 与旧版的关键区别：不再往 Configuration 注入 uiMode 夜间位，也不再调用 recreate()。
 * 84 套调色板都是无资源限定符的 Palette*，由 ThemeColors.styleOf() 按 ThemeRuntime
 * 的明暗状态显式选择，theme.applyStyle() 可原地生效；随后 [ThemeRecolor] 把整棵
 * View 树的语义色就地重映射，窗口状态栏同步刷新，不重建页面、不丢滚动位置、不跳动。
 */
open class BaseActivity : Activity() {

    private var themeListener: (() -> Unit)? = null
    private var lastUiMode = -1
    private var appliedNight = false
    private lateinit var themeFade: WindowThemeFade

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeRuntime.init(this)
        theme.applyStyle(ThemeColors.styleOf(this), true)
        super.onCreate(savedInstanceState)
        appliedNight = ThemeRuntime.isNight(this)
        themeFade = WindowThemeFade(window)
        lastUiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        syncWindowColors()
        val listener = { applyThemeInPlace() }
        themeListener = listener
        ThemeRuntime.register(listener)
    }

    /** 主题切换的唯一入口：换调色板 + 原地重映射颜色 + 通知页面补充刷新，绝不重建 Activity。 */
    private fun applyThemeInPlace() {
        if (isFinishing || isDestroyed) return
        // ThemeRuntime 的通知发生在 mode 更新之后，比较的是此窗口上次实际应用的明暗。
        val nextNight = ThemeRuntime.isNight(this)
        if (appliedNight != nextNight && hasWindowFocus()) themeFade.capture(appliedNight)
        theme.applyStyle(ThemeColors.styleOf(this), true)
        appliedNight = nextNight
        syncWindowColors()
        ThemeRecolor.refresh(window.decorView, this)
        onThemeChanged()
    }

    /** 窗口级颜色不会随 theme.applyStyle 自动刷新：状态栏、导航栏、图标明暗要手动同步。 */
    private fun syncWindowColors() {
        val w = window
        val flags = w.attributes.flags
        val translucent = flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS != 0
        val bg = ThemeColors.color(this, R.color.bg_page)
        if (!translucent) {
            if (w.statusBarColor != Color.TRANSPARENT) w.statusBarColor = bg
            if (w.navigationBarColor != Color.TRANSPARENT) w.navigationBarColor = bg
            val light = !ThemeColors.isNight(this)
            // Sheet.syncSystemBars 会读宿主 decorView 的 systemUiVisibility，
            // 所以两种 API 都同步写一遍，避免弹层期间状态栏图标反色。
            if (Build.VERSION.SDK_INT >= 23) {
                val v = w.decorView.systemUiVisibility
                w.decorView.systemUiVisibility = if (light)
                    v or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                else
                    v and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
            if (Build.VERSION.SDK_INT >= 30) {
                w.insetsController?.setSystemBarsAppearance(
                    if (light) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                )
            }
        }
    }

    /** 子类覆盖此处做原地补充刷新（如底栏快照、顶栏模糊底色）。 */
    protected open fun onThemeChanged() {
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val sys = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (sys != lastUiMode) {
            lastUiMode = sys
            if (ThemeRuntime.mode() == Store.THEME_SYSTEM) applyThemeInPlace()
        }
    }

    override fun onStart() {
        super.onStart()
        if (ThemeRuntime.mode() == Store.THEME_SYSTEM) {
            try {
                registerReceiver(
                    uiModeReceiver,
                    IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED)
                )
            } catch (ignored: Exception) {
            }
        }
    }

    override fun onStop() {
        themeFade.cancel()
        super.onStop()
        try {
            unregisterReceiver(uiModeReceiver)
        } catch (ignored: Exception) {
        }
    }

    private val uiModeReceiver: UiModeReceiver = UiModeReceiver(this)

    /** 静态嵌套类（d8 不允许非静态内部类）。 */
    private class UiModeReceiver(private val host: BaseActivity) : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            host.onSystemUiModeMaybeChanged()
        }
    }

    private fun onSystemUiModeMaybeChanged() {
        if (isFinishing) return
        val sys = applicationContext.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
        if (sys != lastUiMode) {
            lastUiMode = sys
            if (ThemeRuntime.mode() == Store.THEME_SYSTEM) applyThemeInPlace()
        }
    }

    override fun onDestroy() {
        themeFade.cancel()
        themeListener?.let { ThemeRuntime.unregister(it) }
        themeListener = null
        super.onDestroy()
    }

    protected fun night(): Boolean = ThemeColors.isNight(this)

    protected fun pageColor(): Int = ThemeColors.color(this, R.color.bg_page)

    protected fun dp(v: Float): Int = Math.round(v * resources.displayMetrics.density)
}
