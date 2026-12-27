package com.tstc.zstangshi.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import kotlin.math.ceil
import kotlin.math.max

/**
 * 长页面下滑时的顶部毛玻璃带（按 HiSchedule 的 `ScrollPage` / `PageTopBlur` 移植）。
 *
 * 结构：可滚动内容铺满整个窗口并给 ScrollView 设置「顶栏高度」的 paddingTop，
 * 静止时内容仍在顶栏下方；上拖后内容滑进顶栏 / 状态栏底下，这层 Overlay 把
 * 顶栏 + 下方 64dp 渐变段的内容按 9dp 高斯模糊糊开，并用 smoothstep 蒙版把
 * 模糊段渐隐到 0（只糊不压暗，顶栏文字照常清楚）。没滚动时 alpha = 0，不占绘制。
 *
 * 实现与底栏一致：
 *   · 取 ScrollView 当前可见区域 1/3 分辨率的快照（四周留 20dp 余量供模糊采样）；
 *   · 快照画进 RenderNode 并挂 `RenderEffect.createBlurEffect(9dp)`；
 *   · 再通过 saveLayer + DstIn 竖向渐变蒙版裁出「顶栏全糊 → 64dp 内渐变到清晰」。
 *   · API 31 以下没有 RenderEffect：回退成竖向页面底色渐变，保证标题仍然可读。
 */
class TopBlurOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val tailPx = 64f * density
    private val snapScale = 3f
    private val snapMargin = 20f * density

    private var source: View? = null
    private var snap: Bitmap? = null
    private var snapDirty = true
    private var lastSnapNs = 0L

    private var node: RenderNode? = null
    private var blurEffect: RenderEffect? = null

    private val snapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var fallbackColor = Color.WHITE
    private var shown = false
    private var layerReady = false

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        alpha = 0f
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                node = RenderNode("pageTopBlur")
                blurEffect = RenderEffect.createBlurEffect(
                    9f * density, 9f * density, Shader.TileMode.CLAMP
                )
                layerReady = true
            } catch (t: Throwable) {
                layerReady = false
                node = null
                blurEffect = null
            }
        }
    }

    /** 被采样的内容视图（通常是铺满整屏的 ScrollView）。 */
    fun setSource(v: View?) {
        source = v
        snapDirty = true
        invalidate()
    }

    /** API 31 以下回退渐变使用的底色。 */
    fun setFallbackColor(color: Int) {
        fallbackColor = color
        rebuildShaders()
        invalidate()
    }

    /** 内容滚动了 / 重建了：下一帧重截快照。 */
    fun refreshBackdrop() {
        snapDirty = true
        if (isAttachedToWindow) invalidate()
    }

    /** 内容已经滑到顶栏下面：慢慢浮出模糊带（240ms，与参考项目同一节奏）。 */
    fun showBlur() {
        if (shown) return
        shown = true
        // 整层命中范围含下方 64dp 渐隐带，顶栏按钮在更上层。
        isClickable = true
        snapDirty = true
        animate().cancel()
        animate().alpha(1f).setDuration(240).start()
        invalidate()
    }

    /** 回到顶部：淡出。 */
    fun hideBlur() {
        if (!shown) return
        shown = false
        animate().cancel()
        animate().alpha(0f).setDuration(140).withEndAction {
            // 完全透明后让出首行内容（例如公交搜索框）。
            if (!shown) isClickable = false
        }.start()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders()
    }

    /**
     * 蒙版：顶栏那一截不透明（全糊），下方 tail 段按 smoothstep 收到 0。
     * 末端用 smoothstep 而不是直线，避免出现一道「糊到这里为止」的硬边。
     */
    private fun rebuildShaders() {
        val h = height
        if (h <= 0) return
        val tail = tailPx.coerceAtMost(h * 0.85f)
        val fullUntil = max(0.05f, (h - tail) / h.toFloat())
        val steps = 24
        val maskColors = IntArray(steps + 1)
        val fallbackColors = IntArray(steps + 1)
        val pos = FloatArray(steps + 1)
        val baseR = Color.red(fallbackColor)
        val baseG = Color.green(fallbackColor)
        val baseB = Color.blue(fallbackColor)
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val v: Float = if (t <= fullUntil) 1f else {
                val u = (t - fullUntil) / (1f - fullUntil)
                1f - u * u * (3f - 2f * u)
            }
            val a = (v * 255f).toInt().coerceIn(0, 255)
            maskColors[i] = Color.argb(a, 0, 0, 0)
            fallbackColors[i] = Color.argb((a * 0.94f).toInt().coerceIn(0, 255), baseR, baseG, baseB)
            pos[i] = t
        }
        maskPaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), maskColors, pos, Shader.TileMode.CLAMP)
        if (Build.VERSION.SDK_INT >= 29) {
            maskPaint.blendMode = android.graphics.BlendMode.DST_IN
        } else {
            maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        fallbackPaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), fallbackColors, pos, Shader.TileMode.CLAMP)
    }

    private fun captureIfNeeded() {
        if (Build.VERSION.SDK_INT < 31 || !layerReady) return
        if (!snapDirty) return
        val src = source ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || src.width <= 0 || src.height <= 0) return
        val now = System.nanoTime()
        if (lastSnapNs != 0L && now - lastSnapNs < 8_000_000L) return
        lastSnapNs = now
        try {
            val m = snapMargin
            val nw = Math.round(w + m * 2f)
            val nh = Math.round(h + m * 2f)
            val bw = max(1, ceil(nw / snapScale).toInt())
            val bh = max(1, ceil(nh / snapScale).toInt())
            var bmp = snap
            if (bmp == null || bmp.width != bw || bmp.height != bh) {
                bmp?.recycle()
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                snap = bmp
            }
            // 必须垫一层不透明页面底色：内容层的卡片/文字之间是透明的，
            // 只录内容的话糊出来是「透明底的虚影」，压在下面的清晰原文上根本盖不住。
            bmp.eraseColor(fallbackColor)
            val locD = IntArray(2)
            getLocationInWindow(locD)
            val locS = IntArray(2)
            src.getLocationInWindow(locS)
            val dx = (locD[0] - locS[0]).toFloat()
            val dy = (locD[1] - locS[1]).toFloat()
            val c = Canvas(bmp)
            c.scale(1f / snapScale, 1f / snapScale)
            c.translate(-(dx - m), -(dy - m))
            // 直接对 ScrollView 调 draw(Canvas) 不会套用它自身的滚动位移（那是父容器
            // 绘制子 View 时平移的），这里手动补上 -scrollX/-scrollY，快照才和屏幕对齐。
            c.translate(-src.scrollX.toFloat(), -src.scrollY.toFloat())
            src.draw(c)
            snapDirty = false
        } catch (t: Throwable) {
            snapDirty = false
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || alpha <= 0.001f) return

        if (Build.VERSION.SDK_INT < 31 || !layerReady || !canvas.isHardwareAccelerated) {
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fallbackPaint)
            return
        }
        captureIfNeeded()
        if (snapDirty) postInvalidateOnAnimation()

        val n = node ?: return
        val fx = blurEffect ?: return
        val bmp = snap ?: return
        val m = snapMargin
        val nw = Math.round(w + m * 2f)
        val nh = Math.round(h + m * 2f)
        try {
            n.setPosition(0, 0, nw, nh)
            val c = n.beginRecording(nw, nh)
            c.drawBitmap(bmp, null, RectF(0f, 0f, nw.toFloat(), nh.toFloat()), snapPaint)
            n.endRecording()
            n.setRenderEffect(fx)

            canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
            canvas.save()
            canvas.translate(-m, -m)
            canvas.drawRenderNode(n)
            canvas.restore()
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)
            canvas.restore()
        } catch (t: Throwable) {
            // 硬件绘制异常时退回渐变，不让一页内容因为装饰层画不出来
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fallbackPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animate().cancel()
        super.onDetachedFromWindow()
    }
}
