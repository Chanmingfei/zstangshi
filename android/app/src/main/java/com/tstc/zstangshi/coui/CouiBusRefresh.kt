package com.tstc.zstangshi.coui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView

import com.tstc.zstangshi.R
import com.tstc.zstangshi.ui.ThemeColors

/**
 * COUI 风格下拉刷新容器（View 页面用，外观与 Compose 版 [CouiPullRefreshBox] 对齐）：
 * 顶部继续下拉 0.5 阻尼、56dp 触发、100dp 封顶；指示器是「圆环进度 + 文案」
 * （下拉刷新 · 松手刷新 · 正在刷新…），刷新中圆环旋转 270° 弧。
 *
 * 只给实时公交这类「正文仍是旧 View 结构、只局部替换」的页面用，与旧
 * [com.tstc.zstangshi.ui.PullRefreshLayout] 接口保持一致（scrollView / setOnRefresh /
 * setRefreshing / setRefreshText）。
 */
class CouiBusRefreshLayout(c: Context) : LinearLayout(c) {

    private val header: LinearLayout
    private val indicator: IndicatorView
    private val scroll: ScrollView
    private val trigger: Int
    private val maxPull: Int
    private val busyHeight: Int

    private var downY = 0f
    private var downX = 0f
    private var dragging = false
    /** 折叠大标题未收起时禁止下拉刷新（与普通 COUI 页的 canPull 一致）。 */
    var pullEnabled = true
    private var refreshing = false
    private var onRefresh: Runnable? = null
    private var busyText = "正在刷新…"

    init {
        orientation = LinearLayout.VERTICAL
        val d = c.resources.displayMetrics.density
        trigger = Math.round(56 * d)
        maxPull = Math.round(100 * d)
        busyHeight = Math.round(56 * d)

        header = LinearLayout(c)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER
        header.isClickable = true

        indicator = IndicatorView(c)
        header.addView(
            indicator,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))

        scroll = ScrollView(c)
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
    }

    fun scrollView(): ScrollView {
        return scroll
    }

    /** 兼容旧接口：本布局不再需要避让顶栏，保留为空操作。 */
    fun setRefreshHeaderOffset(px: Int) {
    }

    fun setOnRefresh(r: Runnable?) {
        onRefresh = r
    }

    /** 换数据源时改一句提示语；与 COUI 指示器一致，刷新中固定显示「正在刷新…」。 */
    fun setRefreshText(busy: String?) {
        if (busy != null && busy.isNotEmpty()) busyText = busy
    }

    fun setRefreshing(on: Boolean) {
        refreshing = on
        dragging = false
        if (on) indicator.startSpin() else indicator.stopSpin()
        setHeader(if (on) busyHeight else 0)
    }

    private fun setHeader(h: Int) {
        val lp = header.layoutParams as LinearLayout.LayoutParams
        lp.height = Math.max(0, h)
        header.layoutParams = lp
        header.alpha = if (refreshing) 1f
        else (h / (trigger * 0.6f)).coerceIn(0f, 1f)
        indicator.pullHeight = h
        indicator.refreshing = refreshing
        indicator.busyLabel = busyText
        indicator.invalidate()
    }

    private fun headerHeight(): Int {
        return (header.layoutParams as LinearLayout.LayoutParams).height
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (refreshing || !pullEnabled) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = ev.y
                downX = ev.x
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - downY
                val dx = ev.x - downX
                if (dy > 12 && dy > Math.abs(dx) * 1.4f && scroll.scrollY <= 0) {
                    dragging = true
                    return true
                }
            }
            else -> {
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!dragging) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val h = Math.min(maxPull.toFloat(), (ev.y - downY) * 0.5f).toInt()
                setHeader(Math.max(0, h))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val fire = headerHeight() >= trigger
                dragging = false
                val r = onRefresh
                if (fire && r != null) {
                    setRefreshing(true)
                    post(r)
                } else {
                    setHeader(0)
                }
                return true
            }
            else -> return true
        }
    }

    /** 圆环进度 + 文案，和 Compose 版 [CouiPullRefreshIndicator] 同一套尺寸与配色。 */
    private class IndicatorView(c: Context) : View(c) {
        private val ctx = c
        private val density = c.resources.displayMetrics.density
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 13f, c.resources.displayMetrics
            )
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val ringSize = 20f * density
        private val gap = 8f * density
        private val triggerPx = 56f * density
        private var spin = 0f
        private var animator: ValueAnimator? = null
        private val rect = RectF()

        var pullHeight = 0
        var refreshing = false
        var busyLabel = "正在刷新…"

        fun startSpin() {
            if (animator?.isRunning == true) return
            animator = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener {
                    spin = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopSpin() {
            animator?.cancel()
            animator = null
            spin = 0f
        }

        override fun onDetachedFromWindow() {
            stopSpin()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val label = if (refreshing) busyLabel else if (pullHeight >= triggerPx) "松手刷新" else "下拉刷新"
            val textW = textPaint.measureText(label)
            val total = ringSize + gap + textW
            val startX = (width - total) / 2f
            val cy = height / 2f
            val inset = ringPaint.strokeWidth / 2f
            rect.set(startX + inset, cy - ringSize / 2f + inset, startX + ringSize - inset, cy + ringSize / 2f - inset)
            val progress = if (refreshing) 1f else (pullHeight / triggerPx).coerceIn(0f, 1f)

            ringPaint.color = ThemeColors.color(ctx, R.color.border_subtle)
            canvas.drawArc(rect, 0f, 360f, false, ringPaint)
            ringPaint.color = ThemeColors.resolve(ctx, R.color.brand)
            if (refreshing) {
                canvas.drawArc(rect, spin, 270f, false, ringPaint)
            } else if (progress > 0f) {
                canvas.drawArc(rect, -90f, 360f * progress, false, ringPaint)
            }

            textPaint.color = ThemeColors.color(ctx, R.color.text_secondary)
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, startX + ringSize + gap, baseline, textPaint)
        }
    }
}
