package com.tstc.zstangshi.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider

import com.tstc.zstangshi.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 底栏与选中水滴共用同一张磨砂背景。先模糊页面，再放入图标和文字，最后做水滴折射。
 * API 33+ 使用 kyant0/AndroidLiquidGlass 的 AGSL（Apache-2.0），API 31–32 仅 GPU 模糊，
 * 更早的设备使用小尺寸快照做盒式模糊。
 */
open class CapsuleDock @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    fun interface OnTabSelectedListener {
        fun onTabSelected(index: Int)
    }

    private val density: Float = resources.displayMetrics.density

    /** 胶囊四周预留给水滴鼓起 / 投影 / 模糊采样的空间。 */
    private val hMargin = 12f * density
    private val vMargin = 10f * density

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerClearPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val touchGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    private val snapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.5f) })
    }

    private val icons = arrayOfNulls<Drawable>(ICONS.size)
    private val tmp = RectFCompat()
    private val capsuleRect = RectFCompat()
    private val pillRect = RectFCompat()
    private val clipPath = Path()

    // ---- 背景快照 ----
    private var source: View? = null
    private var snap: Bitmap? = null
    private var snapDirty = true
    private var lastSnapNs = 0L
    private val snapScale: Float get() = if (nodesReady) 2f else 8f
    private val softwareBlur = BackdropBlur()
    private val dockLocation = IntArray(2)
    private val sourceLocation = IntArray(2)
    private var recordedShift = Float.NaN
    private val blurRadius = 24f * density
    private val snapMargin = 20f * density

    // ---- RenderNode / 着色器 ----
    private var glassNode: RenderNode? = null
    private var pillNode: RenderNode? = null
    private var shadowNode: RenderNode? = null
    private var innerNode: RenderNode? = null
    private var blurEffect: RenderEffect? = null
    private var capsuleEffect: RenderEffect? = null
    private var lensShader: RuntimeShader? = null
    private var pillShader: RuntimeShader? = null
    private var highlightShader: RuntimeShader? = null
    private var nodesReady = false
    private var lensReady = false
    private var effectWidth = 0
    private var effectHeight = 0

    private var selected = 0
    /** 选中块中心位置，单位「格」（0..n-1，可为小数）。 */
    private var pos = 0f
    private var posVel = 0f

    /** 液态形变：按压进度、选中块两轴缩放（都带弹簧速度）。 */
    private var press = 0f
    private var pressVel = 0f
    private var pressTarget = 0f
    private var scaleX = 1f
    private var scaleXVel = 0f
    private var scaleY = 1f
    private var scaleYVel = 0f

    /** 拖动时整条 dock 的轻微跟手偏移，松手弹回 0。 */
    private var panelShift = 0f
    private var panelShiftVel = 0f
    private var panelShiftTarget = 0f

    private var listener: OnTabSelectedListener? = null
    private var reselect: OnTabSelectedListener? = null

    private var dragging = false
    private var fingerDown = false
    private var downX = 0f
    private var downY = 0f
    private var touchX = 0f
    private var touchY = 0f
    private var pressedSlot = -1
    private var lastHoverTab = -1
    private var pressStartedAt = 0L

    private var running = false
    private var lastFrameNs = 0L
    private val springTmp = FloatArray(2)
    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val dt = if (lastFrameNs == 0L) 0.016f
            else min(0.032f, max(0.001f, (frameTimeNanos - lastFrameNs) / 1_000_000_000f))
            lastFrameNs = frameTimeNanos
            // 滑块自身在动时复用背景。页面平移、滚动和换肤由 refreshBackdrop 通知。
            step(dt, frameTimeNanos)
            invalidate()
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** 极简 RectF 包装（避免额外 import；沿用 android.graphics.RectF 的能力）。 */
    private class RectFCompat {
        var left = 0f
        var top = 0f
        var right = 0f
        var bottom = 0f
        fun set(l: Float, t: Float, r: Float, b: Float) {
            left = l; top = t; right = r; bottom = b
        }
        val width: Float get() = right - left
        val height: Float get() = bottom - top
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
    }

    init {
        textPaint.setTextAlign(Paint.Align.CENTER)
        textPaint.setTextSize(10.5f * resources.displayMetrics.scaledDensity)
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeWidth = max(1f, density * 0.8f)
        fillPaint.style = Paint.Style.FILL
        shadowPaint.style = Paint.Style.FILL
        innerPaint.style = Paint.Style.FILL
        highlightPaint.style = Paint.Style.STROKE
        highlightPaint.strokeWidth = max(1f, ceil(0.5f * density)) * 2f
        if (Build.VERSION.SDK_INT >= 29) {
            highlightPaint.blendMode = BlendMode.PLUS
            innerClearPaint.blendMode = BlendMode.CLEAR
        }
        for (i in ICONS.indices) {
            val d = context.getDrawable(ICONS[i])
            icons[i] = d?.mutate()
        }
        setClickable(true)
        setElevation(7f * density)
        setOutlineProvider(CapsuleOutline())
        updateDescription()
    }

    /** 采样源：底栏背后的页面容器（PageDeck）。 */
    fun setBackdropSource(v: View?) {
        source = v
        snap = null
        snapDirty = true
        invalidate()
    }

    /** 背后内容滚动了 / 切页平移了：下一帧重截快照。 */
    fun refreshBackdrop() {
        snapDirty = true
        if (isAttachedToWindow) invalidate()
    }

    fun setOnTabSelectedListener(l: OnTabSelectedListener?) {
        this.listener = l
    }

    fun setOnTabReselectedListener(l: OnTabSelectedListener?) {
        this.reselect = l
    }

    /** 外部切页时同步选中块（animate=false 或还没布局时直接就位）。 */
    fun setSelected(index: Int, animate: Boolean) {
        val i = max(0, min(LABELS.size - 1, index))
        val changed = i != selected
        selected = i
        updateDescription()
        if (!animate || width == 0) {
            stopLoop()
            pos = i.toFloat()
            posVel = 0f
            press = 0f
            pressVel = 0f
            pressTarget = 0f
            scaleX = 1f
            scaleXVel = 0f
            scaleY = 1f
            scaleYVel = 0f
            panelShift = 0f
            panelShiftVel = 0f
            panelShiftTarget = 0f
            snapDirty = true
            invalidate()
            return
        }
        if (changed) {
            pressTarget = 1f
            pressStartedAt = System.nanoTime()
        }
        snapDirty = true
        startLoop()
    }

    private fun updateDescription() {
        contentDescription = "底部导航，当前：" + LABELS[selected] + "。左右拖动或点按切换：首页、课表、成绩、我的"
    }

    fun selectedTab(): Int = selected

    private fun startLoop() {
        if (!running) {
            running = true
            lastFrameNs = 0L
            Choreographer.getInstance().postFrameCallback(frameCb)
        }
    }

    private fun stopLoop() {
        running = false
    }

    private fun step(dt: Float, nowNs: Long) {
        val h = dt / 4f
        // 松手 / 自动切换后：选中块滑到目标附近才「收水滴」（对应 HiSchedule 的 release 时机）
        if (!fingerDown && !dragging && pressTarget > 0.5f) {
            val dist = abs(pos - selected.toFloat())
            val settled = dist < 0.025f && abs(posVel) < 1f
            val timedOut = (nowNs - pressStartedAt) > 900_000_000L
            if (settled || timedOut) pressTarget = 0f
        }
        val scaleTarget = if (pressTarget > 0.5f) PRESSED_SCALE else 1f
        for (i in 0 until 4) {
            if (!dragging) {
                integrate(pos, posVel, selected.toFloat(), 1000f, 1f, h)
                pos = springTmp[0]
                posVel = springTmp[1]
            }
            integrate(press, pressVel, pressTarget, 1000f, 1f, h)
            press = springTmp[0]
            pressVel = springTmp[1]
            integrate(scaleX, scaleXVel, scaleTarget, 250f, 0.6f, h)
            scaleX = springTmp[0]
            scaleXVel = springTmp[1]
            integrate(scaleY, scaleYVel, scaleTarget, 250f, 0.7f, h)
            scaleY = springTmp[0]
            scaleYVel = springTmp[1]
            integrate(panelShift, panelShiftVel, panelShiftTarget, 300f, 0.85f, h)
            panelShift = springTmp[0]
            panelShiftVel = springTmp[1]
        }
        val done = abs(pos - selected.toFloat()) < 0.002f && abs(posVel) < 0.03f &&
                abs(press - pressTarget) < 0.002f && abs(pressVel) < 0.03f &&
                abs(scaleX - 1f) < 0.002f && abs(scaleXVel) < 0.03f &&
                abs(scaleY - 1f) < 0.002f && abs(scaleYVel) < 0.03f &&
                abs(panelShift) < 0.01f && abs(panelShiftVel) < 0.1f
        if (done) {
            pos = selected.toFloat()
            posVel = 0f
            press = 0f
            pressVel = 0f
            pressTarget = 0f
            scaleX = 1f
            scaleXVel = 0f
            scaleY = 1f
            scaleYVel = 0f
            panelShift = 0f
            panelShiftVel = 0f
            panelShiftTarget = 0f
            running = false
            lastFrameNs = 0L
            snapDirty = true
        }
    }

    private fun integrate(value: Float, velocity: Float, target: Float,
                          stiffness: Float, zeta: Float, h: Float) {
        val c = 2f * zeta * sqrt(stiffness)
        val a = -stiffness * (value - target) - c * velocity
        val v = velocity + a * h
        springTmp[0] = value + v * h
        springTmp[1] = v
    }

    private fun pad(): Float = 5f * density

    private fun capsuleLeft(): Float = hMargin + pad()

    private fun cellWidth(): Float {
        return (width - hMargin * 2f - pad() * 2f) / LABELS.size
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cell = cellWidth()
        val left = capsuleLeft()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapDirty = true
                downX = e.x
                downY = e.y
                touchX = e.x
                touchY = e.y
                dragging = false
                panelShiftTarget = 0f
                fingerDown = true
                lastHoverTab = selected
                pressedSlot = Math.round(slotAt(e.x, left, cell, LABELS.size))
                pressTarget = 1f
                pressStartedAt = System.nanoTime()
                startLoop()
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                touchX = e.x
                touchY = e.y
                val dx = Math.abs(e.x - downX)
                val dy = Math.abs(e.y - downY)
                if (!dragging && dx > 12f * density && dx > dy * 1.5f) {
                    dragging = true
                    pressedSlot = -1
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    val next = slotAt(e.x, left, cell, LABELS.size)
                    posVel = ((next - pos) / 0.016f).coerceIn(-14f, 14f)
                    pos = next
                    panelShiftTarget = (e.x - downX).coerceIn(-width * 0.25f, width * 0.25f) *
                            0.02f * density
                    val hover = Math.round(pos)
                    if (hover != lastHoverTab) {
                        lastHoverTab = hover
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    startLoop()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasDrag = dragging
                val target = if (wasDrag) Math.round(pos)
                else (if (pressedSlot >= 0) pressedSlot else Math.round(slotAt(e.x, left, cell, LABELS.size)))
                dragging = false
                fingerDown = false
                pressedSlot = -1
                panelShiftTarget = 0f
                parent?.requestDisallowInterceptTouchEvent(false)
                val changed = target != selected
                if (changed) {
                    selected = target
                    updateDescription()
                    pressTarget = 1f
                    pressStartedAt = System.nanoTime()
                    if (!wasDrag) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    listener?.onTabSelected(target)
                } else {
                    pressTarget = 0f
                    performClick()
                    if (!wasDrag) reselect?.onTabSelected(target)
                }
                startLoop()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                fingerDown = false
                pressedSlot = -1
                pressTarget = 0f
                panelShiftTarget = 0f
                parent?.requestDisallowInterceptTouchEvent(false)
                startLoop()
                return true
            }
            else -> return super.onTouchEvent(e)
        }
    }

    override fun performClick(): Boolean = super.performClick()

    private class CapsuleOutline : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val d = view.resources.displayMetrics.density
            val hi = 12f * d
            val vi = 10f * d
            val l = Math.round(hi)
            val t = Math.round(vi)
            val r = Math.max(l + 1, Math.round(view.width - hi))
            val b = Math.max(t + 1, Math.round(view.height - vi))
            outline.setRoundRect(l, t, r, b, (b - t) / 2f)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        snapDirty = true
        recordedShift = Float.NaN
        if (w > 0 && h > 0) ensureGlass()
        invalidate()
    }

    // ---------- 快照与着色器 ----------

    private fun ensureGlass() {
        if (Build.VERSION.SDK_INT < 31) return
        if (!nodesReady) {
            try {
                glassNode = RenderNode("dockGlass")
                pillNode = RenderNode("dockPill")
                shadowNode = RenderNode("dockShadow")
                innerNode = RenderNode("dockInner")
                blurEffect = RenderEffect.createBlurEffect(
                    blurRadius, blurRadius, Shader.TileMode.CLAMP)
                nodesReady = true
                snapDirty = true
                snap = null
            } catch (t: Throwable) {
                nodesReady = false
                glassNode = null
                pillNode = null
                shadowNode = null
                innerNode = null
                blurEffect = null
                return
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && !lensReady) {
            try {
                lensShader = RuntimeShader(LENS_SHADER)
                pillShader = RuntimeShader(LENS_DISPERSION_SHADER)
                highlightShader = RuntimeShader(HIGHLIGHT_SHADER)
                lensReady = true
            } catch (t: Throwable) {
                lensReady = false
                lensShader = null
                pillShader = null
                highlightShader = null
                capsuleEffect = null
            }
        }
        if (lensReady) buildCapsuleEffect()
    }

    /** 胶囊透镜参数只跟尺寸有关：尺寸不变就不重建设备侧 RenderEffect。 */
    private fun buildCapsuleEffect() {
        val sh = lensShader ?: return
        if (width <= 0 || height <= 0) return
        val m = snapMargin
        val shapeL = hMargin + m
        val shapeT = vMargin + m
        val shapeW = width - hMargin * 2f
        val shapeH = height - vMargin * 2f
        val r = shapeH / 2f
        if (width == effectWidth && height == effectHeight) return
        try {
            sh.setFloatUniform("size", shapeW, shapeH)
            sh.setFloatUniform("offset", -shapeL, -shapeT)
            sh.setFloatUniform("cornerRadii", floatArrayOf(r, r, r, r))
            sh.setFloatUniform("refractionHeight", 24f * density)
            sh.setFloatUniform("refractionAmount", -24f * density)
            sh.setFloatUniform("depthEffect", 0f)
            val b = blurEffect ?: return
            val lensEffect = RenderEffect.createRuntimeShaderEffect(sh, "content")
            capsuleEffect = RenderEffect.createChainEffect(lensEffect, b)
            effectWidth = width
            effectHeight = height
            recordedShift = Float.NaN
        } catch (t: Throwable) {
            capsuleEffect = null
            lensReady = false
        }
    }

    /** 截取 Dock 背后那块页面内容（含四周一圈余量供模糊 / 折射采样）。 */
    private fun captureIfNeeded() {
        if (!snapDirty) return
        val src = source ?: return
        if (width <= 0 || height <= 0 || src.width <= 0 || src.height <= 0) return
        val now = System.nanoTime()
        if (snap != null && now - lastSnapNs < 8_000_000L) return
        lastSnapNs = now
        snapDirty = false
        recordedShift = Float.NaN
        try {
            val scale = snapScale
            val bw = max(1, ceil((width + snapMargin * 2f) / scale).toInt())
            val bh = max(1, ceil((height + snapMargin * 2f) / scale).toInt())
            val bmp = snap?.takeIf { it.width == bw && it.height == bh }
                ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            bmp.density = Bitmap.DENSITY_NONE
            // 页面间隙必须不透明，否则底下的原文会穿透磨砂。
            bmp.eraseColor(ThemeColors.color(context, R.color.bg_page))
            getLocationInWindow(dockLocation)
            src.getLocationInWindow(sourceLocation)
            val c = Canvas(bmp)
            c.scale(1f / scale, 1f / scale)
            c.translate(
                snapMargin - dockLocation[0] + sourceLocation[0] - src.scrollX,
                snapMargin - dockLocation[1] + sourceLocation[1] - src.scrollY
            )
            src.draw(c)
            if (!nodesReady) softwareBlur.apply(bmp, max(1, (blurRadius / scale).toInt()))
            snap = bmp
        } catch (_: RuntimeException) {
            snap = null
        }
    }

    /** 整条底栏跟手微移时反向补偿取样位置，背景仍对齐页面。 */
    private fun recordGlass(node: RenderNode, bmp: Bitmap) {
        if (node.hasDisplayList() && recordedShift == panelShift) return
        val nw = Math.round(width + snapMargin * 2f)
        val nh = Math.round(height + snapMargin * 2f)
        node.setPosition(0, 0, nw, nh)
        val c = node.beginRecording(nw, nh)
        try {
            c.translate(-panelShift, 0f)
            c.scale(snapScale, snapScale)
            c.drawBitmap(bmp, 0f, 0f, snapPaint)
        } finally {
            node.endRecording()
        }
        node.setRenderEffect(capsuleEffect ?: blurEffect)
        recordedShift = panelShift
    }

    private fun drawHighlight(canvas: Canvas, rect: RectFCompat, radius: Float, alpha: Float, night: Boolean) {
        if (alpha <= 0.01f) return
        val sh = highlightShader
        if (canvas.isHardwareAccelerated && lensReady && sh != null) {
            try {
                sh.setFloatUniform("size", rect.width, rect.height)
                sh.setFloatUniform("cornerRadii", floatArrayOf(radius, radius, radius, radius))
                sh.setFloatUniform("angle", 45f * Math.PI.toFloat() / 180f)
                sh.setFloatUniform("falloff", 1f)
                sh.setFloatUniform("alpha", 0.5f * min(1f, alpha))
                highlightPaint.shader = sh
                highlightPaint.alpha = 255
                canvas.save()
                clipPath.reset()
                clipPath.addRoundRect(toRect(rect), radius, radius, Path.Direction.CW)
                canvas.clipPath(clipPath)
                canvas.translate(rect.left, rect.top)
                canvas.drawRoundRect(0f, 0f, rect.width, rect.height, radius, radius, highlightPaint)
                canvas.restore()
                highlightPaint.shader = null
                return
            } catch (t: Throwable) {
                highlightPaint.shader = null
            }
        }
        // 回退：上亮下暗的细描边
        val hs = strokePaint.strokeWidth / 2f
        tmp.set(rect.left + hs, rect.top + hs, rect.right - hs, rect.bottom - hs)
        strokePaint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom,
            intArrayOf(
                if (night) 0x66FFFFFF else (0xE6FFFFFF.toInt()),
                if (night) 0x1AFFFFFF else 0x55FFFFFF,
                if (night) 0x0DFFFFFF else 0x66FFFFFF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        strokePaint.alpha = (255 * min(1f, alpha)).toInt()
        canvas.drawRoundRect(toRect(tmp), max(0f, radius - hs), max(0f, radius - hs), strokePaint)
        strokePaint.shader = null
        strokePaint.alpha = 255
    }

    private fun drawDropShadow(canvas: Canvas, p: Float) {
        val node = shadowNode ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || p <= 0.01f) return
        try {
            node.setPosition(0, 0, w, h)
            val c = node.beginRecording(w, h)
            shadowPaint.color = ((0.10f * min(1f, p) * 255f).toInt().coerceIn(0, 255) shl 24)
            c.save()
            c.translate(0f, 5f * density)
            c.drawRoundRect(toRect(pillRect), pillRect.height / 2f, pillRect.height / 2f, shadowPaint)
            c.restore()
            node.endRecording()
            node.setRenderEffect(RenderEffect.createBlurEffect(
                12f * density, 12f * density, Shader.TileMode.DECAL))
            canvas.drawRenderNode(node)
        } catch (t: Throwable) {
        }
    }

    private fun drawInnerShadow(canvas: Canvas, p: Float) {
        val node = innerNode ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || p <= 0.01f) return
        val radius = 8f * density * min(1f, p)
        try {
            node.setPosition(0, 0, w, h)
            val c = node.beginRecording(w, h)
            val pr = pillRect.height / 2f
            clipPath.reset()
            clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
            c.save()
            c.clipPath(clipPath)
            innerPaint.color = ((0.15f * min(1f, p) * 255f).toInt().coerceIn(0, 255) shl 24)
            c.drawRoundRect(toRect(pillRect), pr, pr, innerPaint)
            // 往下挪一个 radius 再清掉：留下的就是贴着上沿的内阴影（光从上方来）
            c.translate(0f, radius)
            c.drawRoundRect(toRect(pillRect), pr, pr, innerClearPaint)
            c.restore()
            node.endRecording()
            node.setRenderEffect(RenderEffect.createBlurEffect(
                radius, radius, Shader.TileMode.DECAL))
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
            canvas.clipPath(clipPath)
            canvas.drawRenderNode(node)
            canvas.restore()
        } catch (t: Throwable) {
        }
    }

    // ---------- 绘制 ----------

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val night = ThemeColors.isNight(context)

        val ink = ThemeColors.color(context, R.color.brand)
        val sub = ThemeColors.color(context, R.color.text_secondary)

        ensureGlass()
        // 其他控件截取软件快照时不向软件 Canvas 提交 RenderNode，也不替换屏幕上的缓存。
        if (!nodesReady || canvas.isHardwareAccelerated) {
            captureIfNeeded()
            if (snapDirty && source != null) postInvalidateOnAnimation()
        }

        capsuleRect.set(hMargin, vMargin, w - hMargin, h - vMargin)
        val r = capsuleRect.height / 2f
        val cy = capsuleRect.centerY
        val cell = cellWidth()
        val p = pad()
        val pressClamp = press.coerceIn(0f, 1f)
        val vNorm = (posVel / 10f).coerceIn(-0.2f, 0.2f)
        val effScaleX = scaleX / (1f - vNorm * 0.75f)
        val effScaleY = scaleY * (1f - vNorm * 0.25f)
        val cx = capsuleRect.left + p + cell * (pos + 0.5f)
        val baseHalfH = (capsuleRect.height - p * 2f) / 2f
        val halfW = cell / 2f * effScaleX
        val halfH = baseHalfH * effScaleY
        pillRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        val pr = halfH

        val save = canvas.save()
        canvas.translate(panelShift, 0f)

        // 磨砂底覆盖整个胶囊和鼓出边界的水滴。无论能否做色散，都不会露出清晰的页面。
        val glassTint = if (night) 0x66121212 else 0x66FAFAFA
        val bmp = snap
        val glass = glassNode
        var gpuGlass = false
        val backgroundSave = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(toRect(capsuleRect), r, r, Path.Direction.CW)
        clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
        canvas.clipPath(clipPath)
        if (bmp != null && glass != null && canvas.isHardwareAccelerated) {
            val beforeGlass = canvas.save()
            try {
                recordGlass(glass, bmp)
                canvas.translate(-snapMargin, -snapMargin)
                canvas.drawRenderNode(glass)
                gpuGlass = true
            } catch (_: RuntimeException) {
                recordedShift = Float.NaN
            } finally {
                canvas.restoreToCount(beforeGlass)
            }
        }
        if (gpuGlass) {
            canvas.drawColor(glassTint)
        } else if (bmp != null && !nodesReady) {
            canvas.translate(-snapMargin - panelShift, -snapMargin)
            canvas.scale(snapScale, snapScale)
            canvas.drawBitmap(bmp, 0f, 0f, snapPaint)
            canvas.drawColor(glassTint)
        } else {
            canvas.drawColor(ThemeColors.color(context, R.color.bg_surface))
        }
        canvas.restoreToCount(backgroundSave)
        drawHighlight(canvas, capsuleRect, r, 1f, night)

        val iconSize = 20f * density
        val gap = 2f * density
        val fm = textPaint.fontMetrics
        val top = cy - (iconSize + gap + fm.descent - fm.ascent) / 2f
        fun drawTabContent(c: Canvas, color: Int, bold: Boolean) {
            val contentScale = if (bold) 1f + 0.2f * pressClamp else 1f
            textPaint.setColor(color)
            textPaint.setTypeface(if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            for (i in LABELS.indices) {
                val icx = capsuleRect.left + p + cell * (i + 0.5f)
                c.save()
                c.scale(contentScale, contentScale, icx, cy)
                val d = icons[i]
                if (d != null) {
                    val left = Math.round(icx - iconSize / 2f)
                    val t = Math.round(top)
                    d.setBounds(left, t, Math.round(left + iconSize), Math.round(t + iconSize))
                    d.setTint(color)
                    d.draw(c)
                }
                c.drawText(LABELS[i], icx, top + iconSize + gap - fm.ascent, textPaint)
                c.restore()
            }
        }

        // 水滴内外分别绘制，压住时只放大镜内的图文，边缘不会出现双影。
        clipPath.reset()
        clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
        canvas.save()
        canvas.clipOutPath(clipPath)
        drawTabContent(canvas, sub, false)
        canvas.restore()
        if (pressClamp > 0.01f && gpuGlass) drawDropShadow(canvas, pressClamp)

        canvas.save()
        canvas.clipPath(clipPath)
        var lensDrawn = false
        val ps = pillShader
        val pnode = pillNode
        if (gpuGlass && glass != null && lensReady && ps != null && pnode != null && pressClamp > 0.01f) {
            try {
                ps.setFloatUniform("size", pillRect.width, pillRect.height)
                ps.setFloatUniform("offset",
                    -(pillRect.left + snapMargin), -(pillRect.top + snapMargin))
                ps.setFloatUniform("cornerRadii", floatArrayOf(pr, pr, pr, pr))
                ps.setFloatUniform("refractionHeight", 15f * density * pressClamp)
                ps.setFloatUniform("refractionAmount", -22f * density * pressClamp)
                ps.setFloatUniform("depthEffect", 0f)
                ps.setFloatUniform("chromaticAberration", 1.15f)
                val pe = RenderEffect.createRuntimeShaderEffect(ps, "content")
                // 复用已经做完模糊和边缘折射的节点，原始快照只进入 recordGlass。
                // 图标在模糊之后绘入，随水滴折射，仍然清晰。
                val nw = glass.width
                val nh = glass.height
                pnode.setPosition(0, 0, nw, nh)
                val pc = pnode.beginRecording(nw, nh)
                try {
                    pc.drawRenderNode(glass)
                    pc.drawColor(glassTint)
                    pc.translate(snapMargin, snapMargin)
                    drawTabContent(pc, ink, true)
                } finally {
                    pnode.endRecording()
                }
                pnode.setRenderEffect(pe)
                val beforeLens = canvas.save()
                try {
                    canvas.translate(-snapMargin, -snapMargin)
                    canvas.drawRenderNode(pnode)
                    lensDrawn = true
                } finally {
                    canvas.restoreToCount(beforeLens)
                }
            } catch (_: RuntimeException) {
                lensDrawn = false
            }
        }

        // 同一条连续的染色曲线，避免启停透镜时额外叠一层 16% 选中色。
        val pressedTint = if (lensReady && gpuGlass) 0.03f else 0.16f
        fillPaint.color = alphaOf(ink, 0.12f + (pressedTint - 0.12f) * pressClamp)
        canvas.drawRoundRect(toRect(pillRect), pr, pr, fillPaint)
        if (pressClamp > 0.01f) {
            // 柔白高亮（对应 HiSchedule 的 InteractiveHighlight：整块 +8% 白、
            // 触点周围 +15% 白，ADD 叠加），被水滴裁剪，看起来像水珠里透出的柔光
            touchGlowPaint.color = ((0.08f * pressClamp * 255f).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            canvas.drawRoundRect(toRect(pillRect), pr, pr, touchGlowPaint)
            val radius = min(pillRect.width, pillRect.height) * 1.5f
            val txc = touchX.coerceIn(pillRect.left, pillRect.right)
            val tyc = touchY.coerceIn(pillRect.top, pillRect.bottom)
            touchGlowPaint.shader = RadialGradient(txc, tyc, radius,
                intArrayOf(
                    (((0.15f * pressClamp) * 255f).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF,
                    (((0.075f * pressClamp) * 255f).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF,
                    0x00FFFFFF),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(toRect(pillRect), pr, pr, touchGlowPaint)
            touchGlowPaint.shader = null
        }
        canvas.restore()

        if (pressClamp > 0.01f && gpuGlass) {
            drawInnerShadow(canvas, pressClamp)
            drawHighlight(canvas, pillRect, pr, pressClamp, night)
        }

        // 按着别的格：先在目标格浮出淡胶囊预告落点
        if (pressedSlot >= 0 && pressedSlot != Math.round(pos)) {
            val pcx = capsuleRect.left + p + cell * (pressedSlot + 0.5f)
            tmp.set(pcx - cell / 2f, capsuleRect.top + p, pcx + cell / 2f, capsuleRect.bottom - p)
            pillPaint.color = alphaOf(ink, 0.12f)
            canvas.drawRoundRect(toRect(tmp), pr, pr, pillPaint)
        }

        // ── 3. 水滴内的图标：按压时水滴的采样层里已经带了一份折射后的图标（lensDrawn），
        // 不再叠清晰的，否则会盖住边缘的弯折和色散；静止时透镜不启用，剪出水滴形状
        // 重画一份正文色 + 加粗 + 放大。 ──
        if (!lensDrawn) {
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
            canvas.clipPath(clipPath)
            drawTabContent(canvas, ink, true)
            canvas.restore()
        }

        canvas.restoreToCount(save)
    }

    private fun toRect(r: RectFCompat): android.graphics.RectF {
        return android.graphics.RectF(r.left, r.top, r.right, r.bottom)
    }

    companion object {
        private val LABELS = arrayOf("首页", "课表", "成绩", "我的")
        private val ICONS = intArrayOf(
            R.drawable.ic_nav_home,
            R.drawable.ic_nav_timetable,
            R.drawable.ic_nav_grades,
            R.drawable.ic_nav_mine,
        )

        /** HiSchedule 的按压比例 78/56：水滴鼓起而不是简单放大。 */
        private const val PRESSED_SCALE = 78f / 56f

        /** 圆角矩形 SDF + 边缘折射（来自 kyant0/AndroidLiquidGlass，Apache-2.0）。 */
        private const val SDF = """
float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

        private const val LENS_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
""" + SDF + """

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

        private const val LENS_DISPERSION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;
""" + SDF + """

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""

        /** 45° 方向的高光描边（来自 kyant0/AndroidLiquidGlass，Apache-2.0；alpha 改成 uniform）。 */
        private const val HIGHLIGHT_SHADER = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float angle;
uniform float falloff;
uniform float alpha;
""" + SDF + """

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return half4(1.0, 1.0, 1.0, 1.0) * intensity * alpha;
}
"""

        @JvmStatic
        fun slotAt(x: Float, left: Float, cell: Float, n: Int): Float {
            if (cell <= 0) return 0f
            val p = (x - left) / cell - 0.5f
            return max(0f, min((n - 1).toFloat(), p))
        }
    }
}
