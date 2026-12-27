package com.tstc.zstangshi.ui

import android.content.Context
import com.tstc.zstangshi.R

/**
 * 主题配色（外观 → 主题配色 + 浅色/深色/跟随系统）。
 *
 * 调色板本体放在 res/values/styles.xml 的 Palette* 中（7 个种子 × 4 种风格 × 明暗 / 纯黑），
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

    const val STYLE_VIVID = 0
    const val STYLE_TINTED = 1
    const val STYLE_SOFT = 2
    const val STYLE_MONO = 3
    val STYLE_KEYS = intArrayOf(STYLE_VIVID, STYLE_TINTED, STYLE_SOFT, STYLE_MONO)

    /** 顺序即「主题配色」选择列表里的展示顺序。 */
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

    fun preset(key: String?): Preset = presets().firstOrNull { it.key == key } ?: presets()[0]

    fun isNight(context: Context): Boolean = ThemeRuntime.isNight(context)

    fun isApple(context: Context): Boolean = ThemeRuntime.paletteKey() == APPLE

    /** 当前配色来源 + 风格 + 明暗 + 纯黑 对应的 style。 */
    fun styleOf(context: Context): Int {
        return ThemeStyles.styleRes(
            ThemeRuntime.paletteKey(),
            ThemeRuntime.colorStyle(),
            isNight(context),
            ThemeRuntime.pureBlack()
        )
    }

    /** 风格名，弹出层与设置行共用。 */
    fun styleLabel(style: Int): String = when (style) {
        STYLE_TINTED -> "氛围"
        STYLE_SOFT -> "柔和"
        STYLE_MONO -> "单色"
        else -> "鲜明"
    }

    /** 未实际切换 style 时，给风格选择层预览一个近似主色。 */
    fun styledBrand(context: Context, key: String, style: Int): Int {
        val p = preset(key)
        val base = if (isNight(context)) p.darkBrand else p.lightBrand
        return when (style) {
            STYLE_SOFT -> {
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(base, hsv)
                hsv[1] *= 0.58f
                android.graphics.Color.HSVToColor(0xFF, hsv)
            }
            STYLE_MONO -> {
                val gray = (0.2126f * android.graphics.Color.red(base) +
                    0.7152f * android.graphics.Color.green(base) +
                    0.0722f * android.graphics.Color.blue(base)).toInt()
                android.graphics.Color.rgb(gray, gray, gray)
            }
            else -> base
        }
    }

    /** 色卡圆点用的主色，随明暗切。 */
    fun swatch(context: Context, key: String): Int {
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
     */
    fun color(context: Context, id: Int): Int {
        val attr = attrOf(id)
        if (attr == 0) return context.resources.getColor(id, null)
        val ta = context.theme.obtainStyledAttributes(intArrayOf(attr))
        return try {
            ta.getColor(0, context.resources.getColor(id, null))
        } finally {
            ta.recycle()
        }
    }

    /**
     * 批量取语义色，ThemeRecolor 用它一次读完整套主题，避免 19 次 TypedArray。
     * 非语义色仍回落到具体颜色资源。
     */
    internal fun colors(context: Context, ids: IntArray): IntArray {
        val attrs = IntArray(ids.size) { attrOf(ids[it]) }
        val ta = context.theme.obtainStyledAttributes(attrs)
        return try {
            IntArray(ids.size) { i ->
                val fallback = context.resources.getColor(ids[i], null)
                if (attrs[i] == 0) fallback else ta.getColor(i, fallback)
            }
        } finally {
            ta.recycle()
        }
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
        if (!isApple(context) || ThemeRuntime.colorStyle() == STYLE_MONO) return color(context, R.color.brand)
        val arr = if (isNight(context)) ICON_DARK else ICON_LIGHT
        return arr[((tone % arr.size) + arr.size) % arr.size]
    }

    /** 图标圆角底：苹果风取对应彩色的低透明底，其余主题取 brand_soft。 */
    fun iconSoft(context: Context, tone: Int): Int {
        return if (isApple(context) && ThemeRuntime.colorStyle() != STYLE_MONO) {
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
