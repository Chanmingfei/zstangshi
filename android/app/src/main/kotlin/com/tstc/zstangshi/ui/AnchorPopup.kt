package com.tstc.zstangshi.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.tstc.zstangshi.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 全窗透明触摸层，只有锚点边的小面板可见。返回和外部点击由弹窗自己消化。 */
object AnchorPopup {
    private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun show(host: Activity, anchor: View, labels: List<String>, selected: Int? = null,
             above: Boolean = false, hint: String? = null, descriptions: List<String>? = null,
             themeMenu: Boolean = false, preview: ((Int) -> View)? = null,
             onPick: (Int) -> Unit) {
        if (!anchor.isAttachedToWindow || host.isFinishing || host.isDestroyed) return
        val density = host.resources.displayMetrics.density
        fun dp(n: Int) = Math.round(n * density)
        val panel = GlassPanel(host, 24).apply {
            setPadding(dp(7), dp(7), dp(7), dp(7))
            alpha = 0f
        }
        val widthDp = when {
            // 数据源说明需要完整显示两行文案，给它比普通菜单更多的横向空间。
            descriptions != null -> 280
            preview != null -> 186
            themeMenu -> 154
            else -> 162
        }
        val root = PopupRoot(host, anchor, panel, dp(widthDp), above, themeMenu)
        val win = object : PopupWindow(root, MATCH, MATCH, true) {
            var close: () -> Unit = {}
            override fun dismiss() = close()
            fun finishClose() = super.dismiss()
        }
        win.isOutsideTouchable = false
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.animationStyle = 0
        val list = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        val scroller = ScrollView(host).apply {
            isVerticalScrollBarEnabled = false
            addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        panel.addView(scroller, LinearLayout.LayoutParams(MATCH, WRAP))

        var closing = false
        var chosen: Int? = null
        var animator: ValueAnimator? = null
        fun close(index: Int? = null) {
            if (closing) return
            closing = true
            chosen = index?.takeIf { it != selected }
            animator?.cancel()
            if (!themeMenu || panel.alpha == 0f) {
                win.finishClose()
                return
            }
            val from = root.progress
            val opacity = panel.alpha
            val textOpacity = scroller.alpha
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (340 * from.coerceIn(0.35f, 1f)).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val t = it.animatedFraction
                    root.transform(from * (1f - smooth(0.04f, 0.91f, t)),
                        opacity * (1f - smooth(0.45f, 1f, t)),
                        textOpacity * (1f - smooth(0f, 0.34f, t)))
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = win.finishClose()
                })
                start()
            }
        }
        win.close = { close() }
        root.setOnClickListener { close() }

        val ink = ThemeColors.color(host, R.color.text_primary)
        val brand = ThemeColors.color(host, R.color.brand)
        val secondary = ThemeColors.color(host, R.color.text_secondary)
        for ((index, name) in labels.withIndex()) {
            val active = index == selected
            val row = LinearLayout(host).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(46)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                isFocusable = true
                isSelected = active
                val shape = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(if (active) alphaOf(brand, 0.12f) else Color.TRANSPARENT)
                }
                val mask = GradientDrawable().apply {
                    cornerRadius = shape.cornerRadius
                    setColor(Color.WHITE)
                }
                background = RippleDrawable(ColorStateList.valueOf(alphaOf(brand, 0.15f)), shape, mask)
                setOnClickListener { close(index) }
            }
            if (preview != null) row.addView(preview(index))
            val column = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
            column.addView(TextView(host).apply {
                text = name
                textSize = 15f
                setTextColor(if (active) brand else ink)
                if (active) typeface = Typeface.DEFAULT_BOLD
                gravity = if (selected == null) Gravity.CENTER else Gravity.START
            })
            descriptions?.getOrNull(index)?.let { description ->
                column.addView(TextView(host).apply {
                    text = description
                    textSize = 12f
                    setTextColor(secondary)
                    setPadding(0, dp(3), 0, 0)
                })
            }
            row.addView(column, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (active) {
                row.addView(TextView(host).apply {
                    text = "✓"
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setTextColor(brand)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(19), WRAP))
            }
            list.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        if (hint != null) {
            list.addView(TextView(host).apply {
                text = hint
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(secondary)
                setPadding(0, dp(4), 0, dp(6))
            })
        }

        val reposition = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> root.requestLayout() }
        val attachment = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                chosen = null
                win.finishClose()
            }
        }
        win.setOnDismissListener {
            animator?.removeAllListeners()
            animator?.cancel()
            anchor.removeOnLayoutChangeListener(reposition)
            anchor.removeOnAttachStateChangeListener(attachment)
            if (!host.isFinishing && !host.isDestroyed) chosen?.let(onPick)
        }
        root.onPlaced = {
            if (!closing) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = if (themeMenu) 450L else 230L
                    interpolator = if (themeMenu) LinearInterpolator() else DecelerateInterpolator(1.5f)
                    addUpdateListener {
                        val t = it.animatedFraction
                        if (themeMenu) {
                            // 参考录屏中约 200ms 展开，远端轻微回弹，文字随玻璃逐渐变清晰。
                            val p = if (t == 1f) 1f else
                                1f - exp(-6.8f * t) * (cos(5.9f * t) + 6.8f / 5.9f * sin(5.9f * t))
                            root.transform(p, smooth(0f, 0.30f, t), smooth(0.08f, 0.51f, t))
                        } else {
                            root.transform(t, smooth(0f, 0.65f, t), smooth(0.25f, 1f, t))
                        }
                    }
                    start()
                }
            }
        }
        win.showAtLocation(anchor, Gravity.NO_GRAVITY, 0, 0)
        anchor.addOnLayoutChangeListener(reposition)
        anchor.addOnAttachStateChangeListener(attachment)
    }

    private fun smooth(start: Float, end: Float, t: Float): Float {
        val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private class PopupRoot(
        host: Activity,
        private val anchor: View,
        private val panel: GlassPanel,
        private val preferredWidth: Int,
        private val above: Boolean,
        private val themeMenu: Boolean
    ) : FrameLayout(host) {
        private val density = resources.displayMetrics.density
        private var startY = 0f
        private var startX = 0f
        private var maxScaleX = 1f
        private var maxScaleY = 1f
        private var lastBlur = 0
        var progress = 0f
        var onPlaced: (() -> Unit)? = null

        init {
            addView(panel, LayoutParams(WRAP, WRAP))
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val root = IntArray(2)
            val value = IntArray(2)
            getLocationOnScreen(root)
            anchor.getLocationOnScreen(value)
            val frame = Rect()
            anchor.getWindowVisibleDisplayFrame(frame)
            frame.offset(-root[0], -root[1])
            if (!frame.intersect(0, 0, width, height)) frame.set(0, 0, width, height)
            val gap = Math.round(8 * density)
            val capW = if (themeMenu) frame.width() / 2 else frame.width()
            val capH = if (themeMenu) frame.height() / 2 else frame.height()
            frame.inset(gap, gap)
            val w = minOf(preferredWidth, frame.width(), capW).coerceAtLeast(1)
            val anchorTop = value[1] - root[1]
            val centerY = anchorTop + anchor.height / 2
            val overlap = Math.round(30 * density)
            val below = if (themeMenu) centerY - overlap else anchorTop + anchor.height + gap
            val aboveEnd = if (themeMenu) centerY + overlap else anchorTop - gap
            val upSpace = aboveEnd - frame.top
            val downSpace = frame.bottom - below
            fun measurePanel(limit: Int) {
                panel.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(max(1, limit), MeasureSpec.AT_MOST))
            }
            measurePanel(min(capH, frame.height()))
            val up = above || (panel.measuredHeight > downSpace && upSpace > downSpace)
            val room = if (up) upSpace else downSpace
            if (room in 1 until panel.measuredHeight) measurePanel(room)
            val h = panel.measuredHeight.coerceAtLeast(1)
            val end = value[0] - root[0] + anchor.width
            val x = (end - w + if (themeMenu) Math.round(14 * density) else 0)
                .coerceIn(frame.left, max(frame.left, frame.right - w))
            val y = (if (up) aboveEnd - h else below).coerceIn(frame.top, max(frame.top, frame.bottom - h))
            panel.layout(x, y, x + w, y + h)
            panel.pivotX = w.toFloat()
            panel.pivotY = if (up) h.toFloat() else 0f
            startX = if (themeMenu) (end - x - w).toFloat() else 0f
            startY = if (themeMenu) centerY - y - panel.pivotY +
                (if (up) 1 else -1) * min(anchor.height, h) / 2f else 0f
            maxScaleX = min(capW, x + w - frame.left).toFloat() / w
            maxScaleY = min(capH, if (up) y + h - frame.top else frame.bottom - y).toFloat() / h
            transform(progress, panel.alpha, panel.getChildAt(0).alpha)
            onPlaced?.invoke()
            onPlaced = null
        }

        fun transform(p: Float, opacity: Float, textOpacity: Float) {
            progress = p
            val remain = 1f - p
            val sx = anchor.width.coerceIn(1, panel.width).toFloat() / panel.width
            val sy = anchor.height.coerceIn(1, panel.height).toFloat() / panel.height
            panel.scaleX = min(maxScaleX, 1f - (1f - sx) * remain)
            panel.scaleY = min(maxScaleY, 1f - (1f - sy) * remain)
            panel.translationX = startX * remain.coerceAtLeast(0f)
            panel.translationY = startY * remain.coerceAtLeast(0f)
            panel.alpha = opacity
            panel.rounding = 1f - smooth(0.38f, 1f, p)
            val content = panel.getChildAt(0)
            content.alpha = textOpacity
            if (themeMenu && Build.VERSION.SDK_INT >= 31) {
                val blur = Math.round(4 * density * (1f - textOpacity))
                if (lastBlur != blur) {
                    lastBlur = blur
                    content.setRenderEffect(if (blur == 0) null else
                        RenderEffect.createBlurEffect(blur.toFloat(), blur.toFloat(), Shader.TileMode.CLAMP))
                }
            }
            panel.invalidate()
        }
    }
}
