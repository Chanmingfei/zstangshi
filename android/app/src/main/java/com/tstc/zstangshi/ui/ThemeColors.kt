package com.tstc.zstangshi.ui

import android.content.Context
import com.tstc.zstangshi.R

/**
 * 主题配色（外观 → 主题配色 + 浅色/深色/跟随系统）。
 *
 * 调色板本体放在 res/values/styles.xml 的 14 套 Palette* 中（浅色 7 套 + *Night 7 套），
 * BaseActivity 在 onCreate 前 applyStyle 选中的调色板；切换时用 ThemeRuntime 原地
 * applyStyle + 通知页面重绘，既不改 Configuration 也不 recreate Activity。
 *
 * @color/brand* 与其他语义色在资源表里保持具体色值（保证 Activity.setTheme 阶段
 * 系统读取 android:colorPrimary 不会闪退），运行时统一由 [color] 读主题属性。
 */
object ThemeColors {

    const val SKY_BLUE = "sky_blue"
    const val TANG_RED = "tang_red"
    const val DUSK_PURPLE = "dusk_purple"
    const val SAKURA = "sakura"
    const val SUNSET = "sunset"
    const val FOREST = "forest"
    const val APPLE = "apple"

    /** 跟随壁纸：品牌色由 WallpaperTheme 从系统壁纸实时派生。 */
    const val WALLPAPER = "wallpaper"

    /** 顺序即「主题配色」选择列表里的展示顺序（跟随壁纸在列表最前单独加项）。 */
    val KEYS = arrayOf(SKY_BLUE, TANG_RED, DUSK_PURPLE, SAKURA, SUNSET, FOREST, APPLE)

    data class Preset(
        val key: String,
        val name: String,
        val styleRes: Int,
        val nightStyleRes: Int,
        val lightBrand: Int,
        val darkBrand: Int
    )

    fun presets(): List<Preset> = listOf(
        Preset(SKY_BLUE, "晴空蓝", R.style.PaletteSkyBlue, R.style.PaletteSkyBlueNight,
            0xFF0062CC.toInt(), 0xFF2E86E8.toInt()),
        Preset(TANG_RED, "唐师红", R.style.PaletteTangRed, R.style.PaletteTangRedNight,
            0xFF761419.toInt(), 0xFFF08B8E.toInt()),
        Preset(DUSK_PURPLE, "暮山紫", R.style.PaletteDuskPurple, R.style.PaletteDuskPurpleNight,
            0xFF6750A4.toInt(), 0xFFC4ADEB.toInt()),
        Preset(SAKURA, "樱花粉", R.style.PaletteSakura, R.style.PaletteSakuraNight,
            0xFFB2456B.toInt(), 0xFFF5A3BE.toInt()),
        Preset(SUNSET, "落日橙", R.style.PaletteSunset, R.style.PaletteSunsetNight,
            0xFFA95000.toInt(), 0xFFFFB46E.toInt()),
        Preset(FOREST, "森野绿", R.style.PaletteForest, R.style.PaletteForestNight,
            0xFF38693C.toInt(), 0xFF8FD18F.toInt()),
        Preset(APPLE, "苹果风", R.style.PaletteApple, R.style.PaletteAppleNight,
            0xFF007AFF.toInt(), 0xFF0A84FF.toInt())
    )

    /**
     * 取预设调色板。「跟随壁纸」没有固定 style，View 层用**色相最近**的预设
     * style 兜底（中性色一致，品牌色再由 [color] 按壁纸色覆盖）。
     */
    fun preset(key: String?): Preset {
        if (key == WALLPAPER) return nearestWallpaperPreset()
        return presets().firstOrNull { it.key == key } ?: presets()[0]
    }

    /** 与当前壁纸品牌色色相最近的预设（供 View 层 applyStyle 用）。 */
    private fun nearestWallpaperPreset(): Preset {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(ThemeRuntime.wallpaperLight, hsv)
        var best = presets()[0]
        var bestD = Float.MAX_VALUE
        val h2 = FloatArray(3)
        for (p in presets()) {
            android.graphics.Color.colorToHSV(p.lightBrand, h2)
            val dh = Math.abs(hsv[0] - h2[0])
            val d = Math.min(dh, 360f - dh) +
                    Math.abs(hsv[1] - h2[1]) * 30f +
                    Math.abs(hsv[2] - h2[2]) * 10f
            if (d < bestD) {
                bestD = d
                best = p
            }
        }
        return best
    }

    fun isNight(context: Context): Boolean = ThemeRuntime.isNight(context)

    fun isApple(context: Context): Boolean = ThemeRuntime.paletteKey() == APPLE

    /** 当前明暗 + 配色对应的 style：浅深两套各自独立，不依赖 Configuration 夜间位。 */
    fun styleOf(context: Context): Int {
        val p = preset(ThemeRuntime.paletteKey())
        return if (isNight(context)) p.nightStyleRes else p.styleRes
    }

    /** 色卡圆点用的主色，随明暗切。 */
    fun swatch(context: Context, key: String): Int {
        if (key == WALLPAPER) {
            return if (isNight(context)) ThemeRuntime.wallpaperDark else ThemeRuntime.wallpaperLight
        }
        val p = preset(key)
        return if (isNight(context)) p.darkBrand else p.lightBrand
    }

    /** 语义色 id → 主题属性 id。未列出的（如课程主色）返回 0，走具体色兜底。 */
    private fun attrOf(id: Int): Int = when (id) {
        R.color.brand -> R.attr.colorBrand
        R.color.brand_deep -> R.attr.colorBrandDeep
        R.color.brand_soft -> R.attr.colorBrandSoft
        R.color.brand_on_soft -> R.attr.colorBrandOnSoft
        R.color.bg_page -> R.attr.colorBgPage
        R.color.bg_surface -> R.attr.colorBgSurface
        R.color.bg_sunken -> R.attr.colorBgSunken
        R.color.text_primary -> R.attr.colorTextPrimary
        R.color.text_secondary -> R.attr.colorTextSecondary
        R.color.text_tertiary -> R.attr.colorTextTertiary
        R.color.border_subtle -> R.attr.colorBorderSubtle
        R.color.course_0_soft -> R.attr.colorCourse0Soft
        R.color.course_1_soft -> R.attr.colorCourse1Soft
        R.color.course_2_soft -> R.attr.colorCourse2Soft
        R.color.course_3_soft -> R.attr.colorCourse3Soft
        R.color.course_4_soft -> R.attr.colorCourse4Soft
        R.color.course_5_soft -> R.attr.colorCourse5Soft
        R.color.course_6_soft -> R.attr.colorCourse6Soft
        R.color.course_7_soft -> R.attr.colorCourse7Soft
        else -> 0
    }

    /**
     * 全 App 的取色入口：语义色从当前 theme 的 Palette* 属性解析，
     * 其余（课程主色等固定色）回退到具体颜色资源。
     *
     * 「跟随壁纸」模式下，品牌系语义色不读 style，改由壁纸品牌色实时计算：
     * brand = 壁纸色；brand_deep = 加深；brand_soft = 在表面色上混 12% 品牌；
     * brand_on_soft = 与 brand 相同。其余中性色仍走色相最近的预设 style。
     */
    fun color(context: Context, id: Int): Int {
        val wp = wallpaperOverride(context, id)
        if (wp != null) return wp
        val attr = attrOf(id)
        if (attr == 0) return context.resources.getColor(id, null)
        val ta = context.theme.obtainStyledAttributes(intArrayOf(attr))
        return try {
            ta.getColor(0, context.resources.getColor(id, null))
        } finally {
            ta.recycle()
        }
    }

    /** 跟随壁纸模式下品牌系语义色的实时计算；非品牌色或非壁纸模式返回 null。 */
    private fun wallpaperOverride(context: Context, id: Int): Int? {
        if (ThemeRuntime.paletteKey() != WALLPAPER) return null
        val night = isNight(context)
        val brand = if (night) ThemeRuntime.wallpaperDark else ThemeRuntime.wallpaperLight
        return when (id) {
            R.color.brand -> brand
            R.color.brand_deep -> shade(brand, if (night) 0.82f else 0.68f)
            R.color.brand_on_soft -> brand
            R.color.brand_soft -> blend(
                if (night) 0xFF1A2230.toInt() else 0xFFFFFFFF.toInt(), brand, 0.12f)
            else -> null
        }
    }

    /** RGB 等比压暗（保持透明度）。 */
    private fun shade(color: Int, factor: Float): Int {
        val r = Math.round(((color shr 16) and 0xFF) * factor).coerceAtMost(255)
        val g = Math.round(((color shr 8) and 0xFF) * factor).coerceAtMost(255)
        val b = Math.round((color and 0xFF) * factor).coerceAtMost(255)
        return (color and -0x1000000) or (r shl 16) or (g shl 8) or b
    }

    /** base 与 top 按 fraction 混合（保持 base 透明度）。 */
    private fun blend(base: Int, top: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        fun ch(c: Int, shift: Int): Int {
            val b = ((base shr shift) and 0xFF).toFloat()
            val t = ((top shr shift) and 0xFF).toFloat()
            return Math.round(b + (t - b) * f).coerceIn(0, 255)
        }
        val r = ch(top, 16)
        val g = ch(top, 8)
        val b = ch(top, 0)
        return (base and -0x1000000) or (r shl 16) or (g shl 8) or b
    }

    /** 兼容旧名字。 */
    fun resolve(context: Context, id: Int): Int = color(context, id)

    /** 苹果风彩色图标的 iOS 系统色，浅/深各一套。 */
    private val ICON_LIGHT = intArrayOf(
        0xFF007AFF.toInt(), // 蓝
        0xFFFF9500.toInt(), // 橙
        0xFF34C759.toInt(), // 绿
        0xFFAF52DE.toInt(), // 紫
        0xFFFF2D55.toInt(), // 粉红
        0xFF30B0C7.toInt(), // 青
        0xFF5856D6.toInt(), // 靛
        0xFFFF3B30.toInt()  // 红
    )
    private val ICON_DARK = intArrayOf(
        0xFF0A84FF.toInt(),
        0xFFFF9F0A.toInt(),
        0xFF30D158.toInt(),
        0xFFBF5AF2.toInt(),
        0xFFFF375F.toInt(),
        0xFF40C8E0.toInt(),
        0xFF5E5CE6.toInt(),
        0xFFFF453A.toInt()
    )

    /** 图标前景色：苹果风按 tone 取彩色，其余主题一律取当前主题色。 */
    fun iconColor(context: Context, tone: Int): Int {
        if (!isApple(context)) return color(context, R.color.brand)
        val arr = if (isNight(context)) ICON_DARK else ICON_LIGHT
        return arr[((tone % arr.size) + arr.size) % arr.size]
    }

    /** 图标圆角底：苹果风取对应彩色的低透明底，其余主题取 brand_soft。 */
    fun iconSoft(context: Context, tone: Int): Int {
        return if (isApple(context)) {
            alphaOf(iconColor(context, tone), if (isNight(context)) 0.18f else 0.12f)
        } else {
            color(context, R.color.brand_soft)
        }
    }
}

/** 给任意颜色套一个透明度，常用于 brand 的软底 / 波纹 / 轻描边。 */
fun alphaOf(color: Int, fraction: Float): Int {
    val a = Math.max(0, Math.min(255, Math.round(fraction * 255f)))
    return (a shl 24) or (color and 0x00FFFFFF)
}

fun alphaBrand(context: Context, fraction: Float): Int =
    alphaOf(ThemeColors.color(context, R.color.brand), fraction)
