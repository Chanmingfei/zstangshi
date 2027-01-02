package com.tstc.zstangshi.ui

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import com.tstc.zstangshi.data.Store

/**
 * 「跟随壁纸」主题模式的取色实现。
 *
 * 思路：从系统桌面壁纸（FLAG_SYSTEM）取 WallpaperColors 主色，
 * 派生出浅色 / 深色两档品牌色（浅色模式用深色当强调色，深色模式用亮色），
 * 存进 Store 与 [ThemeRuntime]，所有界面经主题通知原地换色。
 *
 * 旧 View 层页面没有动态 style 可套，改由 [ThemeColors] 在取色入口按壁纸色
 * 直接计算 brand / brand_deep / brand_soft / brand_on_soft 四个语义色，
 * 其余中性色沿用最接近的预设调色板 style（按色相挑最近的一套）。
 *
 * 兼容性：WallpaperColors 需要 API 27+（本应用 minSdk 31）；鸿蒙兼容层若缺
 * 相关类，全部走 catch Throwable，退回上次记忆的取色结果（默认晴空蓝）。
 */
object WallpaperTheme {

    /**
     * 从系统壁纸提取主色，派生浅 / 深两档品牌色并落盘生效。
     * 返回是否取到有效颜色（取不到时保留原值，不通知）。
     */
    fun refresh(context: Context): Boolean {
        val c = context.applicationContext
        val pair = try {
            extract(c)
        } catch (_: Throwable) {
            null
        } ?: return false
        val light = pair.first
        val dark = pair.second
        if (light == ThemeRuntime.wallpaperLight && dark == ThemeRuntime.wallpaperDark) {
            return true
        }
        try {
            Store(c).saveWallpaperColors(light, dark)
        } catch (_: Throwable) {
        }
        ThemeRuntime.setWallpaperColors(light, dark)
        return true
    }

    /** 壁纸主色 → (浅色模式品牌色, 深色模式品牌色)。 */
    fun extract(c: Context): Pair<Int, Int>? {
        val wm = WallpaperManager.getInstance(c)
        val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
        val primary = colors.primaryColor
        val argb = primary.toArgb()
        if (Color.alpha(argb) < 255) return null
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val hue = hsv[0]
        // 浅色模式：品牌色要压暗（白字可读、浅底有对比）；深色模式：提亮。
        val sLight = hsv[1].coerceIn(0.45f, 0.85f)
        val vLight = hsv[2].coerceIn(0.30f, 0.52f)
        val sDark = hsv[1].coerceIn(0.35f, 0.80f)
        val vDark = hsv[2].coerceIn(0.62f, 0.88f)
        val light = Color.HSVToColor(floatArrayOf(hue, sLight, vLight))
        val dark = Color.HSVToColor(floatArrayOf(hue, sDark, vDark))
        return light to dark
    }

    /**
     * 应用级注册「壁纸变了」监听：更换壁纸后自动重新取色（只在当前主题是
     * 跟随壁纸时才会通知界面换色）。应用上下文注册、进程内只注册一次。
     */
    fun register(context: Context) {
        if (registered) return
        try {
            val c = context.applicationContext
            c.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (intent.action != Intent.ACTION_WALLPAPER_CHANGED) return
                    // applyStyle / ThemeRecolor 必须在主线程跑
                    Handler(Looper.getMainLooper()).post {
                        try {
                            refresh(ctx)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED))
            registered = true
        } catch (_: Throwable) {
        }
    }

    @Volatile
    private var registered = false
}
