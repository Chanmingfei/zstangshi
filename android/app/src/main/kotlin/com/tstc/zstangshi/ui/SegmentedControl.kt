package com.tstc.zstangshi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

import com.tstc.zstangshi.R

/**
 * 三联段控（浅色 / 深色 / 跟随系统）。
 *
 * 点击、拖动和回落都从当前画面里的 pos 继续，文字颜色和胶囊共用这一位置。
 *
 * 外框保持原来的圆角矩形（不是纯胶囊），胶囊按 R-3dp 收缩，四角才不会顶出来。
 */
open class SegmentedControl(c: Context, labels: Array<String>, initial: Int) : View(c) {

    fun interface OnChange {
        fun onChanged(index: Int)
    }

    private val labels = labels
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val rect = RectF()
    private val density: Float
    private val radius: Float
    private val inset: Float

    /** 胶囊当前停在第几段（带小数，动画中） */
    private var pos = 0f
    private var selected = 0
    private var onChange: OnChange? = null
    private var anim: ValueAnimator? = null
    private val easing = PathInterpolator(0.25f, 0.05f, 0.2f, 1f)
    private val touchSlop = ViewConfiguration.get(c).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var downPos = 0f
    private var dragging = false
    private var tracking = false

    // 整窗淡变时只混合段控的配色，位置仍然由自己的动画和手势驱动。
    private var previousColors: IntArray? = null
    private var oldOpacity = 0f
    private val drawnColors = IntArray(4)

    internal fun excludeFromSnapshot(canvas: Canvas) {
        val location = IntArray(2)
        getLocationInWindow(location)
        val x = location[0].toFloat()
        val y = location[1].toFloat()
        canvas.drawRoundRect(x, y, x + width, y + height, radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        previousColors = drawnColors.copyOf()
    }

    internal fun fadeOldColors(opacity: Float) {
        oldOpacity = opacity
        if (opacity <= 0f) previousColors = null
        invalidate()
    }

    init {
        this.selected = Math.max(0, Math.min(labels.size - 1, initial))
        this.pos = this.selected.toFloat()
        density = c.resources.displayMetrics.density
        radius = 13 * density
        inset = 3 * density

        borderPaint.setStyle(Paint.Style.STROKE)
        borderPaint.setStrokeWidth(Math.max(1f, density * 0.8f))
        textPaint.setTextAlign(Paint.Align.CENTER)
        textPaint.setTextSize(13 * c.resources.displayMetrics.scaledDensity)
        textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setClickable(true)
    }

    fun setOnChange(l: OnChange?) {
        this.onChange = l
    }

    fun setSelected(i: Int, animate: Boolean) {
        val target = i.coerceIn(labels.indices)
        if (animate && target == selected && anim?.isRunning == true) return
        stopAnimation()
        selected = target
        if (!animate || pos == target.toFloat()) {
            pos = target.toFloat()
            invalidate()
            return
        }
        val a = ValueAnimator.ofFloat(pos, target.toFloat())
        anim = a
        a.duration = 250L
        a.interpolator = easing
        a.addUpdateListener { x ->
            pos = x.animatedValue as Float
            invalidate()
        }
        a.start()
    }

    private fun stopAnimation() {
        anim?.cancel()
        anim = null
    }

    fun onClicked(index: Int) {
        val target = index.coerceIn(labels.indices)
        val changed = selected != target
        setSelected(target, true)
        if (changed) onChange?.onChanged(target)
        performClick()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = View.MeasureSpec.getSize(wSpec)
        val h = Math.round(40 * density)
        setMeasuredDimension(w, View.resolveSize(h, hSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = Math.min(radius, h / 2f)

        drawnColors[0] = ThemeColors.color(context, R.color.bg_sunken)
        drawnColors[1] = if (ThemeColors.isNight(context)) 0x1FFFFFFF else 0x1C14203A
        drawnColors[2] = ThemeColors.resolve(context, R.color.brand)
        drawnColors[3] = ThemeColors.color(context, R.color.text_secondary)
        previousColors?.let { old ->
            for (i in drawnColors.indices) drawnColors[i] = mix(drawnColors[i], old[i], oldOpacity)
        }

        // 轨道
        rect.set(0f, 0f, w, h)
        trackPaint.color = drawnColors[0]
        canvas.drawRoundRect(rect, r, r, trackPaint)
        borderPaint.color = drawnColors[1]
        val hs = borderPaint.strokeWidth / 2f
        rect.set(hs, hs, w - hs, h - hs)
        canvas.drawRoundRect(rect, r, r, borderPaint)

        // 滑动的胶囊
        val seg = w / labels.size.toFloat()
        val left = pos * seg + inset
        val right = (pos + 1) * seg - inset
        rect.set(left, inset, right, h - inset)
        pillPaint.color = drawnColors[2]
        val pr = Math.min(r - inset, (h - inset * 2) / 2f)
        canvas.drawRoundRect(rect, pr, pr, pillPaint)

        // 文字：离胶囊越近越白，越远越是次级灰
        val fm = textPaint.fontMetrics
        val cy = h / 2f - (fm.ascent + fm.descent) / 2f
        val on = 0xFFFFFFFF.toInt()
        val off = drawnColors[3]
        for (i in labels.indices) {
            val near = (1f - abs(i - pos)).coerceAtLeast(0f)
            textPaint.setColor(mix(off, on, near))
            canvas.drawText(labels[i], seg * (i + 0.5f), cy, textPaint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!isEnabled || width == 0) return false
        val segment = width / labels.size.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopAnimation()
                tracking = true
                dragging = false
                downX = e.x
                downY = e.y
                downPos = pos
            }
            MotionEvent.ACTION_MOVE -> if (tracking) {
                val dx = e.x - downX
                if (!dragging && abs(dx) > touchSlop && abs(dx) > abs(e.y - downY)) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    pos = (downPos + dx / segment).coerceIn(0f, labels.lastIndex.toFloat())
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> if (tracking) {
                tracking = false
                parent?.requestDisallowInterceptTouchEvent(false)
                onClicked(if (dragging) pos.roundToInt() else (e.x / segment).toInt())
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                tracking = false
                parent?.requestDisallowInterceptTouchEvent(false)
                setSelected(selected, true)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        tracking = false
        setSelected(selected, false)
        super.onDetachedFromWindow()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    companion object {
        private fun mix(a: Int, b: Int, t: Float): Int {
            val ar = (a shr 16) and 0xFF
            val ag = (a shr 8) and 0xFF
            val ab = a and 0xFF
            val br = (b shr 16) and 0xFF
            val bg = (b shr 8) and 0xFF
            val bb = b and 0xFF
            val r = Math.round(ar + (br - ar) * t)
            val g = Math.round(ag + (bg - ag) * t)
            val bl = Math.round(ab + (bb - ab) * t)
            val alpha = Math.round((a ushr 24) + ((b ushr 24) - (a ushr 24)) * t)
            return (alpha shl 24) or (r shl 16) or (g shl 8) or bl
        }
    }
}
