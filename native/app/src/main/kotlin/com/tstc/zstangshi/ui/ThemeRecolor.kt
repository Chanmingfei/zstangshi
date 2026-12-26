package com.tstc.zstangshi.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.tstc.zstangshi.R

/**
 * 原地换肤：把 View 树里的语义色直接重映射成当前主题的目标色，
 * 不重建任何页面、不打断胶囊动画、不动滚动位置和焦点。
 *
 * 映射表由全部 84 套调色板（7 个种子 × 鲜明/氛围/柔和/单色 × 明暗 / 纯黑）的
 * 19 个语义色反查生成：
 * 「任意旧主题里的某个具体色 → 当前主题下同一语义的值」。因此不依赖上一次生效的
 * 调色板状态，后台 Activity、新创建的 View、深浅色交叉切换都不会错位。
 *
 * 注意：Drawable.mutate() 在共享 ConstantState 时会返回新实例，必须把结果写回 View，
 * 否则卡片背景会停留在旧主题而文字已换色（这正是偶发错乱的根因）。
 */
object ThemeRecolor {

    /** 必须通过「按当前主题重新 inflate」来换色的 XML drawable（内部含 ?attr/color*）。 */
    private val THEME_DRAWABLES = setOf(
        R.drawable.card_bg_themed, R.drawable.btn_primary, R.drawable.btn_outline,
        R.drawable.pill_on, R.drawable.pill_off, R.drawable.input_bg, R.drawable.sheet_bg
    )

    /** RippleDrawable 套 card_bg_themed 的特殊标记。 */
    private const val RIPPLE_CARD = -1

    /**
     * 按 res 把 drawable 的填充/描边直接写成当前主题的具体色（不依赖 Resources 的
     * theme drawable 缓存 —— `Resources.Theme.applyStyle()` 原地改属性后，缓存
     * 里按旧主题解析的 `?attr` 仍可能被命中，造成「文字已换、卡片仍深底」）。
     */
    fun themedDrawable(context: Context, res: Int): Drawable? {
        val d = (context.getDrawable(res) ?: return null).mutate()
        val g = d as? GradientDrawable ?: return d
        val oneDp = Math.max(1, Math.round(context.resources.displayMetrics.density))
        when (res) {
            R.drawable.card_bg_themed ->
                g.setColor(ThemeColors.color(context, R.color.bg_surface))
            R.drawable.btn_primary, R.drawable.pill_on ->
                g.setColor(ThemeColors.color(context, R.color.brand))
            R.drawable.btn_outline -> {
                g.setColor(android.graphics.Color.TRANSPARENT)
                g.setStroke(oneDp, ThemeColors.color(context, R.color.brand))
            }
            R.drawable.pill_off ->
                g.setColor(ThemeColors.color(context, R.color.bg_sunken))
            R.drawable.input_bg -> {
                g.setColor(ThemeColors.color(context, R.color.bg_surface))
                g.setStroke(oneDp, ThemeColors.color(context, R.color.border_subtle))
            }
            R.drawable.sheet_bg ->
                g.setColor(ThemeColors.color(context, R.color.bg_surface))
        }
        return g
    }

    /**
     * 设置来自 ?attr 的 XML 背景并打标；换肤时按当前主题色直接重写填充/描边，
     * 不再依赖「旧色 → 新色」反查或资源缓存是否刷新。
     */
    fun setBackground(v: View, context: Context, res: Int) {
        v.background = themedDrawable(context, res)
        v.setTag(R.id.theme_drawable_res, res)
    }

    fun setBackgroundResource(v: View, res: Int) = setBackground(v, v.context, res)

    /** 带卡片底色的涟漪背景，换肤时同步重建其内层的卡片底。 */
    fun setRippleCard(v: View, context: Context) {
        v.background = RippleDrawable(
            ColorStateList.valueOf(0x14000000),
            themedDrawable(context, R.drawable.card_bg_themed), null
        )
        v.setTag(R.id.theme_drawable_res, RIPPLE_CARD)
    }

    /**
     * 参与「旧色 → 新色」反查的语义色。
     *
     * 刻意不包含 `brand_deep`：苹果风浅色里的 `brand_deep` 与晴空蓝浅色的 `brand`
     * 同为 #0062CC，放进反查表会覆盖晴空蓝主色的映射，导致切到苹果风时旧主色
     * 被映射回 #0062CC（看起来没换色）、切到其他主题时又偏成深色。界面上没有
     * 元素直接用 brand_deep，去掉它即可彻底避开这处同色冲突。
     * `brand` 排在 `brand_on_soft` 之后：浅色主题里两者同色，优先按主色处理。
     */
    private val IDS = intArrayOf(
        R.color.course_0_soft, R.color.course_1_soft, R.color.course_2_soft,
        R.color.course_3_soft, R.color.course_4_soft, R.color.course_5_soft,
        R.color.course_6_soft, R.color.course_7_soft,
        R.color.border_subtle, R.color.text_tertiary, R.color.text_secondary,
        R.color.text_primary, R.color.bg_sunken, R.color.bg_surface, R.color.bg_page,
        R.color.brand_on_soft, R.color.brand_soft, R.color.brand
    )

    private val cslStatesField by lazy {
        try {
            ColorStateList::class.java.getDeclaredField("mStates").apply { isAccessible = true }
        } catch (t: Throwable) {
            null
        }
    }
    private val cslColorsField by lazy {
        try {
            ColorStateList::class.java.getDeclaredField("mColors").apply { isAccessible = true }
        } catch (t: Throwable) {
            null
        }
    }

    /** 主题已通过 theme.applyStyle 切到新调色板后调用。 */
    fun refresh(root: View, context: Context) {
        val target = snapshot(context)
        val sources = sourceIndex(context)
        val map = HashMap<Int, Int>(sources.size)
        for ((color, index) in sources) {
            map[color] = target[index] and 0xFFFFFF
        }
        walk(root, map)
    }

    /**
     * 所有调色板里出现过的具体色 → 在 IDS 中的语义下标。
     * 调色板是静态资源，首次换肤时建一次即可；本次切主题只重新读取 target。
     */
    private var sourceIndex: HashMap<Int, Int>? = null

    private fun sourceIndex(context: Context): HashMap<Int, Int> {
        sourceIndex?.let { return it }
        val out = HashMap<Int, Int>()
        for (p in ThemeColors.presets()) {
            for (style in ThemeColors.STYLE_KEYS) {
                for (night in booleanArrayOf(false, true)) {
                    addSource(context, out, ThemeStyles.styleRes(p.key, style, night, false))
                    if (night) {
                        addSource(context, out, ThemeStyles.styleRes(p.key, style, true, true))
                    }
                }
            }
        }
        sourceIndex = out
        return out
    }

    private fun addSource(context: Context, out: HashMap<Int, Int>, styleRes: Int) {
        val wrapped = ContextThemeWrapper(context, styleRes)
        val colors = snapshot(wrapped)
        for (i in IDS.indices) {
            out[colors[i] and 0xFFFFFF] = i
        }
    }

    private fun snapshot(context: Context): IntArray = ThemeColors.colors(context, IDS)

    private fun remap(color: Int, map: HashMap<Int, Int>): Int {
        val to = map[color and 0xFFFFFF] ?: return color
        return (color and (-0x1000000)) or to
    }

    /** 返回新 ColorStateList；若没有任何颜色变化则返回原对象（调用方据此判断要不要 set）。 */
    private fun remapList(csl: ColorStateList?, map: HashMap<Int, Int>): ColorStateList? {
        if (csl == null) return null
        val sf = cslStatesField
        val cf = cslColorsField
        if (sf != null && cf != null) {
            try {
                val states = sf.get(csl) as Array<IntArray>
                val colors = cf.get(csl) as IntArray
                var changed = false
                val out = IntArray(colors.size)
                for (i in colors.indices) {
                    out[i] = remap(colors[i], map)
                    if (out[i] != colors[i]) changed = true
                }
                return if (changed) ColorStateList(states, out) else csl
            } catch (ignored: Throwable) {
            }
        }
        val def = csl.defaultColor
        val next = remap(def, map)
        return if (next != def) ColorStateList.valueOf(next) else csl
    }

    private fun walk(v: View, map: HashMap<Int, Int>) {
        val tag = v.getTag(R.id.theme_drawable_res) as? Int
        if (tag == RIPPLE_CARD) {
            setRippleCard(v, v.context)
        } else if (tag != null && tag in THEME_DRAWABLES) {
            // 形状沿用原 drawable，填充/描边强制写成当前主题具体色
            v.background = themedDrawable(v.context, tag)
        } else {
            val bg = v.background
            val newBg = recolorDrawable(bg, map)
            if (newBg !== null && newBg !== bg) v.background = newBg
        }

        when (v) {
            is TextView -> {
                val tc = remapList(v.textColors, map)
                if (tc != null && tc !== v.textColors) v.setTextColor(tc)
                val hc = remapList(v.hintTextColors, map)
                if (hc != null && hc !== v.hintTextColors) v.setHintTextColor(hc)
                val lc = remapList(v.linkTextColors, map)
                if (lc != null && lc !== v.linkTextColors) v.setLinkTextColor(lc)
                val cd = v.compoundDrawables
                val cdR = v.compoundDrawablesRelative
                var changed = false
                for (i in cd.indices) {
                    val r = recolorDrawable(cd[i], map)
                    if (r != null && r !== cd[i]) { cd[i] = r; changed = true }
                }
                if (changed) v.setCompoundDrawables(cd[0], cd[1], cd[2], cd[3])
                changed = false
                for (i in cdR.indices) {
                    val r = recolorDrawable(cdR[i], map)
                    if (r != null && r !== cdR[i]) { cdR[i] = r; changed = true }
                }
                if (changed) v.setCompoundDrawablesRelative(cdR[0], cdR[1], cdR[2], cdR[3])
            }
            is ImageView -> {
                val ic = remapList(v.imageTintList, map)
                if (ic != null && ic !== v.imageTintList) v.imageTintList = ic
            }
            is android.widget.ProgressBar -> {
                // 下拉刷新 / 加载中的转圈是 indeterminateTint 写死的初始主色，必须跟着换
                val it1 = remapList(v.indeterminateTintList, map)
                if (it1 != null && it1 !== v.indeterminateTintList) v.indeterminateTintList = it1
                val pt = remapList(v.progressTintList, map)
                if (pt != null && pt !== v.progressTintList) v.progressTintList = pt
                val bt = remapList(v.progressBackgroundTintList, map)
                if (bt != null && bt !== v.progressBackgroundTintList) {
                    v.progressBackgroundTintList = bt
                }
                val st = remapList(v.secondaryProgressTintList, map)
                if (st != null && st !== v.secondaryProgressTintList) {
                    v.secondaryProgressTintList = st
                }
            }
        }
        // 自绘控件（底栏、段控、课表网格、日历等）在 onDraw 里读 ThemeColors，
        // invalidate 即可用新主题重画，无需重建。
        v.invalidate()
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) walk(v.getChildAt(i), map)
        }
    }

    /** 返回可能经过 mutate 的新 Drawable；调用方必须写回 View，否则共享背景不会变色。 */
    private fun recolorDrawable(d: Drawable?, map: HashMap<Int, Int>): Drawable? {
        when (d) {
            null -> return null
            is ColorDrawable -> {
                val m = d.mutate() as ColorDrawable
                val c = remap(m.color, map)
                if (c != m.color) m.color = c
                return m
            }
            is GradientDrawable -> {
                val g = d.mutate() as GradientDrawable
                val csl = g.getColor()
                val next = remapList(csl, map)
                if (next != null && next !== csl) g.setColor(next)
                recolorStroke(g, map)
                return g
            }
            is RippleDrawable -> {
                try {
                    val ec = d.effectColor
                    val nextEc = remapList(ec, map)
                    if (nextEc != null && nextEc !== ec) d.effectColor = nextEc
                } catch (ignored: Throwable) {
                }
                for (i in 0 until d.numberOfLayers) {
                    val child = d.getDrawable(i) ?: continue
                    val r = recolorDrawable(child, map)
                    if (r != null && r !== child) {
                        try {
                            d.setDrawable(i, r)
                        } catch (ignored: Throwable) {
                        }
                    }
                }
                return d
            }
            is LayerDrawable -> {
                for (i in 0 until d.numberOfLayers) {
                    val child = d.getDrawable(i) ?: continue
                    val r = recolorDrawable(child, map)
                    if (r != null && r !== child) d.setDrawable(i, r)
                }
                return d
            }
            is InsetDrawable -> {
                val child = d.drawable
                val r = recolorDrawable(child, map)
                if (r != null && r !== child) {
                    try {
                        d.setDrawable(r)
                    } catch (ignored: Throwable) {
                    }
                }
                return d
            }
            else -> return null
        }
    }

    /** GradientDrawable 的 stroke 没有公开 getter，反射读取当前描边色与宽度后重设。 */
    private fun recolorStroke(g: GradientDrawable, map: HashMap<Int, Int>) {
        try {
            val cf = GradientDrawable::class.java.getDeclaredField("mStrokeColor")
            val wf = GradientDrawable::class.java.getDeclaredField("mStrokeWidth")
            cf.isAccessible = true
            wf.isAccessible = true
            val width = wf.get(g) as Int
            val stroke = cf.get(g)
            if (stroke is ColorStateList) {
                val next = remapList(stroke, map)
                if (next != null && next !== stroke) g.setStroke(width, next)
            } else if (stroke is Int) {
                val next = remap(stroke, map)
                if (next != stroke) g.setStroke(width, next)
            }
        } catch (ignored: Throwable) {
        }
    }
}
