package com.tstc.zstangshi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import com.tstc.zstangshi.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 一列可拖动的滚轮（iOS / ColorOS 日期时间选择器那种）：
 * 正中间一行是选中项，字号更大、颜色更深，两侧逐渐缩小变淡；松手吸附到整行。
 *
 * 纯 framework 自绘：不依赖 RecyclerView / Compose。拖动跟手，甩动带惯性（OverScroller），
 * 轻点上下行也能把它滚到中间。
 */
class WheelView(context: Context) : View(context) {

    var itemHeight: Float = dp(52f)
        set(v) { field = max(1f, v); requestLayout(); invalidate() }
    var visibleRows: Int = 3
        set(v) { field = max(1, v); requestLayout() }

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val centerSize = 19f * scaled
    private val sideSize = 14.5f * scaled
    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFling = 450f * density
    private val maxFling = 9000f * density

    private var values: List<String> = emptyList()
    /** 正中项下标（小数：拖动过程中处于两行之间）。 */
    private var pos = 0f
    private var lastReported = 0
    private var dragging = false
    private var downY = 0f
    private var lastY = 0f
    private var downAt = 0L
    private var moved = false
    private var velocity: VelocityTracker? = null
    private var animator: ValueAnimator? = null
    private var flingRunning = false

    /** 用户亲手滚出来的选中项变化时回调（程序 setIndex 不会触发）。 */
    var onChanged: ((index: Int, fromUser: Boolean) -> Unit)? = null

    init {
        paint.setTextAlign(Paint.Align.CENTER)
        setWillNotDraw(false)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun items(): List<String> = values

    fun selectedIndex(): Int {
        if (values.isEmpty()) return 0
        return pos.roundToInt().coerceIn(0, values.size - 1)
    }

    /** 替换整列选项（比如换月后日数变化），尽量保住当前下标。 */
    fun setItems(items: List<String>, index: Int, animate: Boolean = false) {
        values = items
        val target = if (items.isEmpty()) 0 else index.coerceIn(0, items.size - 1)
        lastReported = target
        if (animate) animateTo(target, false) else {
            cancelMotion()
            pos = target.toFloat()
            invalidate()
        }
    }

    /** 程序设置选中项（联动校正用），不会回调 [onChanged]。 */
    fun setIndex(index: Int, animate: Boolean = false) {
        if (values.isEmpty()) return
        val target = index.coerceIn(0, values.size - 1)
        if (target == selectedIndex() && !animate && !dragging && !flingRunning) {
            // 已经停在整行上，仍把亚像素余量收干净
            if (pos != target.toFloat()) { cancelMotion(); pos = target.toFloat(); invalidate() }
            return
        }
        lastReported = target
        if (animate) animateTo(target, false) else {
            cancelMotion()
            pos = target.toFloat()
            invalidate()
        }
    }

    private fun cancelMotion() {
        animator?.cancel(); animator = null
        if (!scroller.isFinished()) scroller.abortAnimation()
        flingRunning = false
    }

    private fun animateTo(target: Int, fromUser: Boolean) {
        val t = if (values.isEmpty()) 0 else target.coerceIn(0, values.size - 1)
        animator?.cancel()
        flingRunning = false
        if (pos == t.toFloat()) {
            if (fromUser) report(fromUser)
            return
        }
        val from = pos
        val a = ValueAnimator.ofFloat(from, t.toFloat())
        a.duration = 200L
        a.interpolator = DecelerateInterpolator(1.8f)
        a.addUpdateListener {
            pos = it.animatedValue as Float
            if (fromUser) report(true)
            invalidate()
        }
        a.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (animator === animation) {
                    pos = t.toFloat()
                    if (fromUser) report(true)
                    invalidate()
                }
            }
        })
        animator = a
        a.start()
    }

    private fun report(fromUser: Boolean) {
        if (values.isEmpty()) return
        val idx = pos.roundToInt().coerceIn(0, values.size - 1)
        if (idx != lastReported) {
            lastReported = idx
            onChanged?.invoke(idx, fromUser)
        }
    }

    private val flingFrame = object : Runnable {
        override fun run() {
            if (!flingRunning) return
            if (scroller.computeScrollOffset()) {
                pos = (scroller.currY / itemHeight).coerceIn(0f, max(0, values.size - 1).toFloat())
                report(true)
                invalidate()
                postOnAnimation(this)
            } else {
                flingRunning = false
                snapToNearest(true)
            }
        }
    }

    private fun snapToNearest(fromUser: Boolean) {
        if (values.isEmpty()) return
        val target = pos.roundToInt().coerceIn(0, values.size - 1)
        if (abs(pos - target) > 0.001f) animateTo(target, fromUser) else {
            pos = target.toFloat()
            if (fromUser) report(true)
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        val h = (itemHeight * visibleRows).roundToInt()
        setMeasuredDimension(w, h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (values.isEmpty() || values.size == 1) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelMotion()
                dragging = true
                moved = false
                downY = e.y
                lastY = e.y
                downAt = System.currentTimeMillis()
                velocity?.recycle()
                velocity = VelocityTracker.obtain()
                velocity?.addMovement(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return true
                velocity?.addMovement(e)
                val dy = lastY - e.y
                if (!moved && abs(e.y - downY) > touchSlop) moved = true
                if (moved) {
                    val maxPos = (values.size - 1).toFloat()
                    var next = pos + dy / itemHeight
                    // 两端略微阻尼，不出硬边
                    if (next < 0f) next *= 0.35f
                    if (next > maxPos) next = maxPos + (next - maxPos) * 0.35f
                    pos = next
                    report(true)
                    invalidate()
                }
                lastY = e.y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return true
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                velocity?.addMovement(e)
                var vy = 0f
                try {
                    velocity?.computeCurrentVelocity(1000, maxFling)
                    vy = velocity?.yVelocity ?: 0f
                } catch (ignored: Exception) {
                }
                velocity?.recycle()
                velocity = null
                val maxPos = (values.size - 1).toFloat()
                if (!moved && e.actionMasked == MotionEvent.ACTION_UP &&
                        System.currentTimeMillis() - downAt < 260L) {
                    // 轻点：把点到的那一行滚到正中
                    val tapIdx = (pos + (e.y - height / 2f) / itemHeight).roundToInt()
                        .coerceIn(0, values.size - 1)
                    if (tapIdx != pos.roundToInt()) animateTo(tapIdx, true)
                    else snapToNearest(true)
                    return true
                }
                if (e.actionMasked == MotionEvent.ACTION_UP && abs(vy) > minFling) {
                    val startY = (pos.coerceIn(0f, maxPos) * itemHeight).roundToInt()
                    val maxY = (maxPos * itemHeight).roundToInt()
                    scroller.fling(0, startY, 0, (-vy).roundToInt(), 0, 0, 0, maxY,
                            0, max(1, (itemHeight * 0.8f).roundToInt()))
                    flingRunning = true
                    postOnAnimation(flingFrame)
                } else {
                    snapToNearest(true)
                }
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelMotion()
        velocity?.recycle()
        velocity = null
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || values.isEmpty()) return
        val centerY = h / 2f
        val ink = ThemeColors.color(context, R.color.text_primary)
        val sub = ThemeColors.color(context, R.color.text_tertiary)
        val limit = visibleRows / 2f + 0.9f
        for (i in values.indices) {
            val d = i - pos
            val ad = abs(d)
            if (ad > limit) continue
            val y = centerY + d * itemHeight
            val t = min(1f, ad)
            val size = centerSize + (sideSize - centerSize) * t
            paint.setTextSize(size)
            paint.setTypeface(if (ad < 0.45f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            // 正中墨色 → 两侧次级灰；离中心越远越淡
            val alphaT = min(1f, ad)
            paint.setColor(blendColor(ink, sub, alphaT, 1f - 0.45f * alphaT))
            val fm = paint.fontMetrics
            val base = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText(values[i], w / 2f, base, paint)
        }
    }

    private fun blendColor(a: Int, b: Int, t: Float, alphaMul: Float): Int {
        val tt = max(0f, min(1f, t))
        val aa = (a ushr 24) and 0xFF
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val ba = (b ushr 24) and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = Math.round(ar + (br - ar) * tt)
        val g = Math.round(ag + (bg - ag) * tt)
        val bl = Math.round(ab + (bb - ab) * tt)
        val alpha = Math.round((aa + (ba - aa) * tt) * alphaMul)
        return (max(0, min(255, alpha)) shl 24) or (r shl 16) or (g shl 8) or bl
    }
}
