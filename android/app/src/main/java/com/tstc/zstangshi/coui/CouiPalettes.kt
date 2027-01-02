package com.tstc.zstangshi.coui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.itos.coui.theme.CouiColorScheme

/** 当前生效的配色 key（如 apple），供首页等需要按主题切换多色图标的地方读取。 */
val LocalCouiPaletteKey = compositionLocalOf<String?> { null }

/**
 * 掌上唐师主题配色 → COUI 主题桥接。
 *
 * 保留原有 7 套配色 key（与 [com.tstc.zstangshi.data.Store.themeColor] 一致），
 * 把语义色映射到 [CouiColorScheme]，所有 COUI 组件与页面跟随同一套色板。
 */
data class CouiPalette(
    val key: String,
    val name: String,
    val lightBrand: Color,
    val darkBrand: Color,
)

object CouiPalettes {
    val all = listOf(
        CouiPalette("sky_blue", "晴空蓝", Color(0xFF0062CC), Color(0xFF2E86E8)),
        CouiPalette("tang_red", "唐师红", Color(0xFF761419), Color(0xFFF08B8E)),
        CouiPalette("dusk_purple", "暮山紫", Color(0xFF6750A4), Color(0xFFC4ADEB)),
        CouiPalette("sakura", "樱花粉", Color(0xFFB2456B), Color(0xFFF5A3BE)),
        CouiPalette("sunset", "落日橙", Color(0xFFA95000), Color(0xFFFFB46E)),
        CouiPalette("forest", "森野绿", Color(0xFF38693C), Color(0xFF8FD18F)),
        CouiPalette("apple", "苹果风", Color(0xFF007AFF), Color(0xFF0A84FF)),
    )

    /** 「跟随壁纸」：品牌色取 ThemeRuntime 里最新提取的壁纸色（未取到时为晴空蓝兜底）。 */
    fun wallpaper(): CouiPalette = CouiPalette(
        com.tstc.zstangshi.ui.ThemeColors.WALLPAPER, "跟随壁纸",
        Color(com.tstc.zstangshi.ui.ThemeRuntime.wallpaperLight),
        Color(com.tstc.zstangshi.ui.ThemeRuntime.wallpaperDark),
    )

    fun of(key: String?): CouiPalette {
        if (key == com.tstc.zstangshi.ui.ThemeColors.WALLPAPER) return wallpaper()
        return all.firstOrNull { it.key == key } ?: all[0]
    }
}

/** 浅色 / 深色页面语义色（与旧 Palette* 调色板数值保持一致）。 */
private object PageColors {
    val lightBgPage = Color(0xFFF3F5F9)
    val lightSurface = Color(0xFFFFFFFF)
    val lightTextPrimary = Color(0xFF141821)
    val lightTextSecondary = Color(0xFF5A6273)
    val lightBorder = Color(0xFFE3E7EF)

    val darkBgPage = Color(0xFF0F1520)
    val darkSurface = Color(0xFF1A2230)
    val darkTextPrimary = Color(0xFFF2F5FA)
    val darkTextSecondary = Color(0xFFB6BECD)
    val darkBorder = Color(0xFF2A3446)
}

fun couiSchemeFor(palette: CouiPalette, dark: Boolean): CouiColorScheme =
    if (!dark) {
        CouiColorScheme(
            accent = palette.lightBrand,
            onAccent = Color.White,
            surface = PageColors.lightSurface,
            container = PageColors.lightSurface,
            onSurface = PageColors.lightTextPrimary,
            onSurfaceVariant = PageColors.lightTextSecondary,
            outlineVariant = PageColors.lightBorder,
            background = PageColors.lightBgPage,
            card = PageColors.lightSurface,
            menuSurface = PageColors.lightSurface,
            barMaterialBase = PageColors.lightBgPage,
        )
    } else {
        CouiColorScheme(
            accent = palette.darkBrand,
            onAccent = Color(0xFF0E1420),
            surface = PageColors.darkSurface,
            container = PageColors.darkSurface,
            onSurface = PageColors.darkTextPrimary,
            onSurfaceVariant = PageColors.darkTextSecondary,
            outlineVariant = PageColors.darkBorder,
            background = PageColors.darkBgPage,
            card = PageColors.darkSurface,
            menuSurface = PageColors.darkSurface,
            barMaterialBase = PageColors.darkBgPage,
        )
    }
