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
 * 悬浮胶囊 Dock —— 液态玻璃（按 Kyant 的 backdrop / AndroidLiquidGlass 与 HiSchedule 的
 * LiquidBottomTabs 原样移植，不是自己「描个边 + 加层模糊」的近似版）：
 *
 *   1. 整颗胶囊是一块透镜：背后页面按 1/2 分辨率截成快照（饱和度 1.5 → 8dp 模糊 →
 *      AGSL 圆角矩形折射着色器，边缘 24dp 高的弯曲区域把背景「弯」进来），
 *      外面再叠 40% 玻璃底色和 45° 方向的高光描边（DefaultHighlight 着色器，PLUS 混合）。
 *   2. 选中块是一颗水滴：静止时只是 10% 黑的淡选中块；按下 / 切换时
 *      （78/56 比例鼓起 + 速度形变）叠上 10dp/14dp 的折射 + 色散着色器、44° 高光、
 *      10% 投影、8dp 内阴影；停稳后渐隐，回到 10% 淡选中块。
 *   3. 图标文字平时是次级灰；水滴滑过哪一项，哪一项就在水滴裁剪范围内变成正文色 + 加粗 + 放大到 1.2 倍。
 *
 * AGSL 着色器来自 kyant0/AndroidLiquidGlass（Apache-2.0）；API 33 以下或着色器创建失败时
 * 退回「模糊快照 + 亮边」的简化版，API 31 以下退回白胶囊，保证任何机器都不崩。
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

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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

    private val icons = arrayOfNulls<Drawable>(ICONS.size)
    private val tmp = RectFCompat()
    private val capsuleRect = RectFCompat()
    private val pillRect = RectFCompat()
    private val clipPath = Path()

    // ---- 背景快照 ----
    private var source: View? = null
    /**
     * 页面容器录进 RenderNode 的硬件快照（而不是把 View 重绘到软件 Bitmap）：
     * Compose 页面里的 graphicsLayer / couiBackdrop / Scaffold 等图层只有在硬件画布上
     * 才会完整绘制，软件 Canvas 重绘会丢掉这些嵌套图层（旧版 View 页面没有这个问题）。
     */
    private var srcNode: RenderNode? = null
    private var snapReady = false
    private var snapDirty = true
    private var lastSnapNs = 0L
    private val snapMargin = 20f * density
    private var satEffect: RenderEffect? = null

    // ---- RenderNode / 着色器 ----
    private var glassNode: RenderNode? = null
    private var pillNode: RenderNode? = null
    private var shadowNode: RenderNode? = null
    private var innerNode: RenderNode? = null
    private var blurEffect: RenderEffect? = null
    private var pillBlurEffect: RenderEffect? = null
    private var pillBlurSigma = -1f
    private var capsuleEffect: RenderEffect? = null
    private var lensShader: RuntimeShader? = null
    private var pillShader: RuntimeShader? = null
    private var highlightShader: RuntimeShader? = null
    private var nodesReady = false
    private var lensReady = false
    private var effectSize = ""

    private var selected = 0
    /** 排布方向：false = 底部横排胶囊；true = 左侧竖排胶囊（宽屏 / 横屏设备）。 */
    private var vertical = false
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
            step(dt, frameTimeNanos)
            snapDirty = true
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
        contentDescription = (if (vertical) "侧边导航，当前：" else "底部导航，当前：") + LABELS[selected] +
                (if (vertical) "。上下拖动或点按切换：首页、课表、成绩、我的"
                 else "。左右拖动或点按切换：首页、课表、成绩、我的")
    }

    /**
     * 切换排布方向：false = 底部横排胶囊；true = 左侧竖排胶囊（宽屏 / 横屏设备）。
     * 只改几何与命中方向，液态玻璃、水滴形变、拖动切换逻辑完全共用。
     */
    fun setVertical(v: Boolean) {
        if (vertical == v) return
        vertical = v
        dragging = false
        fingerDown = false
        pressedSlot = -1
        panelShift = 0f
        panelShiftVel = 0f
        panelShiftTarget = 0f
        effectSize = ""
        setSelected(selected, false)
        invalidateOutline()
        invalidate()
    }

    fun isVertical(): Boolean = vertical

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

    /** 长轴（排布方向）第一个格子的起点：短轴边距 vMargin 之后，再留长轴边距 hMargin + padding。 */
    private fun capsuleLeft(): Float = hMargin + pad()

    /** 长轴长度：横排 = 视图宽；竖排 = 视图高。 */
    private fun longSize(): Float = (if (vertical) height else width).toFloat()

    /** 单个格子沿长轴的长度。 */
    private fun cellSize(): Float = (longSize() - hMargin * 2f - pad() * 2f) / LABELS.size

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cell = cellSize()
        val left = capsuleLeft()
        // 沿排布方向的坐标：横排取 x，竖排取 y
        fun along(ev: MotionEvent): Float = if (vertical) ev.y else ev.x
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                touchX = e.x
                touchY = e.y
                dragging = false
                panelShiftTarget = 0f
                fingerDown = true
                lastHoverTab = selected
                pressedSlot = Math.round(slotAt(along(e), left, cell, LABELS.size))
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
                val longMove = if (vertical) dy else dx
                val crossMove = if (vertical) dx else dy
                if (!dragging && longMove > 12f * density && longMove > crossMove * 1.5f) {
                    dragging = true
                    pressedSlot = -1
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    val next = slotAt(along(e), left, cell, LABELS.size)
                    posVel = ((next - pos) / 0.016f).coerceIn(-14f, 14f)
                    pos = next
                    val longDelta = if (vertical) e.y - downY else e.x - downX
                    val longMax = longSize() * 0.25f
                    panelShiftTarget = longDelta.coerceIn(-longMax, longMax) * 0.02f * density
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
                else (if (pressedSlot >= 0) pressedSlot else Math.round(slotAt(along(e), left, cell, LABELS.size)))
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
            val vertical = (view as? CapsuleDock)?.isVertical() == true
            // 长轴两端留 hMargin(12dp)，短轴两侧留 vMargin(10dp)
            val longGap = Math.round(12f * d)
            val shortGap = Math.round(10f * d)
            val l = if (vertical) shortGap else longGap
            val t = if (vertical) longGap else shortGap
            val r = Math.max(l + 1, view.width - (if (vertical) shortGap else longGap))
            val b = Math.max(t + 1, view.height - (if (vertical) longGap else shortGap))
            val radius = min(r - l, b - t) / 2f
            outline.setRoundRect(l, t, r, b, radius)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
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
                    24f * density, 24f * density, Shader.TileMode.CLAMP)
                satEffect = RenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.5f) }))
                pillBlurEffect = null
                pillBlurSigma = -1f
                nodesReady = true
            } catch (t: Throwable) {
                nodesReady = false
                glassNode = null
                pillNode = null
                shadowNode = null
                innerNode = null
                blurEffect = null
                pillBlurEffect = null
                pillBlurSigma = -1f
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
        val shapeL = (if (vertical) vMargin else hMargin) + m
        val shapeT = (if (vertical) hMargin else vMargin) + m
        val shapeW = width - (if (vertical) vMargin else hMargin) * 2f
        val shapeH = height - (if (vertical) hMargin else vMargin) * 2f
        val r = min(shapeW, shapeH) / 2f
        val key = "$width-$height-${if (vertical) 1 else 0}"
        if (key == effectSize) return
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
            effectSize = key
        } catch (t: Throwable) {
            capsuleEffect = null
            lensReady = false
        }
    }

    /** 截取 Dock 背后那块页面内容（含四周一圈余量供模糊 / 折射采样）。 */
    private fun captureIfNeeded() {
        if (Build.VERSION.SDK_INT < 31) return
        if (!snapDirty) return
        val src = source ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || src.width <= 0 || src.height <= 0) return
        val now = System.nanoTime()
        if (lastSnapNs != 0L && now - lastSnapNs < 8_000_000L) return
        lastSnapNs = now
        try {
            val margin = snapMargin
            val nw = Math.round(w + margin * 2f)
            val nh = Math.round(h + margin * 2f)
            var node = srcNode
            if (node == null) {
                node = RenderNode("dockSrc")
                node.setRenderEffect(satEffect)
                srcNode = node
            }
            val locD = IntArray(2)
            getLocationInWindow(locD)
            val locS = IntArray(2)
            src.getLocationInWindow(locS)
            val dx = (locD[0] - locS[0]).toFloat()
            val dy = (locD[1] - locS[1]).toFloat()
            node.setPosition(0, 0, nw, nh)
            val c = node.beginRecording(nw, nh)
            // 垫一层不透明页面底色，快照边缘 / 空隙处不会透出透明像素
            c.drawColor(ThemeColors.color(context, R.color.bg_page))
            c.save()
            c.translate(-(dx - margin), -(dy - margin))
            c.translate(-src.scrollX.toFloat(), -src.scrollY.toFloat())
            // RecordingCanvas 是硬件画布：Compose 的分层与背景材质按真实渲染路径录进显示列表
            src.draw(c)
            c.restore()
            node.endRecording()
            snapReady = true
            snapDirty = false
        } catch (t: Throwable) {
            snapReady = false
            snapDirty = false
        }
    }

    /** 选中块的模糊：静止时糊得和胶囊一样开（背后文字不会透成灰线），按压时变清亮做透镜。 */
    private fun pillBlur(sigmaPx: Float): RenderEffect? {
        if (pillBlurSigma > 0f && abs(pillBlurSigma - sigmaPx) < 0.6f) return pillBlurEffect
        try {
            pillBlurEffect = RenderEffect.createBlurEffect(
                sigmaPx, sigmaPx, Shader.TileMode.CLAMP)
            pillBlurSigma = sigmaPx
        } catch (t: Throwable) {
            pillBlurEffect = null
            pillBlurSigma = -1f
        }
        return pillBlurEffect
    }

    /** 把快照画进 RenderNode（节点坐标 = 视图坐标外扩 margin）。 */
    private fun recordSnap(node: RenderNode, w: Int, h: Int) {
        val m = snapMargin
        val nw = Math.round(w + m * 2f)
        val nh = Math.round(h + m * 2f)
        node.setPosition(0, 0, nw, nh)
        val c = node.beginRecording(nw, nh)
        val sn = srcNode
        if (sn != null) c.drawRenderNode(sn)
        node.endRecording()
    }

    private fun drawHighlight(canvas: Canvas, rect: RectFCompat, radius: Float, alpha: Float, night: Boolean) {
        if (alpha <= 0.01f) return
        val sh = highlightShader
        if (lensReady && sh != null) {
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
            val m = snapMargin
            node.setPosition(0, 0, w, h)
            val c = node.beginRecording(w, h)
            shadowPaint.color = ((0.10f * min(1f, p) * 255f).toInt().coerceIn(0, 255) shl 24)
            val sr = min(pillRect.width, pillRect.height) / 2f
            c.save()
            c.translate(0f, 5f * density)
            c.drawRoundRect(toRect(pillRect), sr, sr, shadowPaint)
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
            val pr = min(pillRect.width, pillRect.height) / 2f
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

        val ink = ThemeColors.color(context, R.color.text_primary)
        val sub = ThemeColors.color(context, R.color.text_tertiary)

        ensureGlass()
        captureIfNeeded()
        if (snapDirty && source != null) postInvalidateOnAnimation()

        // 胶囊轮廓：横排是横躺的胶囊（长轴 x）；竖排（左侧栏）是竖立的胶囊（长轴 y）
        if (vertical) {
            capsuleRect.set(vMargin, hMargin, w - vMargin, h - hMargin)
        } else {
            capsuleRect.set(hMargin, vMargin, w - hMargin, h - vMargin)
        }
        val r = min(capsuleRect.width, capsuleRect.height) / 2f
        val ccx = capsuleRect.centerX
        val cy = capsuleRect.centerY

        val save = canvas.save()
        if (panelShift != 0f) {
            if (vertical) canvas.translate(0f, panelShift) else canvas.translate(panelShift, 0f)
        }

        // ── 1. 胶囊底：背景快照 → 8dp 模糊 → 24dp 边缘折射（透镜），再叠 40% 玻璃色 ──
        val haveSnap = nodesReady && snapReady && srcNode != null && Build.VERSION.SDK_INT >= 31
        var glassDrawn = false
        if (haveSnap) {
            val node = glassNode
            if (node != null) {
                try {
                    recordSnap(node, width, height)
                    node.setRenderEffect(capsuleEffect ?: blurEffect)
                    clipPath.reset()
                    clipPath.addRoundRect(toRect(capsuleRect), r, r, Path.Direction.CW)
                    canvas.save()
                    canvas.clipPath(clipPath)
                    // 节点坐标 = 视图坐标外扩 snapMargin，必须平移回去与胶囊对齐；
                    // 否则透镜 SDF 的边界会比胶囊低 20dp，在胶囊里切出一条横线。
                    canvas.translate(-snapMargin, -snapMargin)
                    canvas.drawRenderNode(node)
                    canvas.restore()
                    glassDrawn = true
                } catch (t: Throwable) {
                    glassDrawn = false
                }
            }
        }
        if (glassDrawn) {
            // 玻璃容器底色：静止时保持原来的 40% 玻璃色（浅 #FAFAFA / 深 #121212），
            // 只是背后模糊加重了一些，路过底栏的文字不会糊成一条明显的灰线。
            fillPaint.color = if (night) 0x66121212 else 0x66FAFAFA
            canvas.drawRoundRect(toRect(capsuleRect), r, r, fillPaint)
        } else {
            bgPaint.color = if (night) 0xF21C222E.toInt() else 0xFAFFFFFF.toInt()
            canvas.drawRoundRect(toRect(capsuleRect), r, r, bgPaint)
        }

        // 玻璃高光描边（45° 右上打光，PLUS 混合）
        drawHighlight(canvas, capsuleRect, r, 1f, night)

        // 图标文字（次级灰）先画在水滴下面：水滴透镜采样层里带着一份正文色图标，
        // 透镜结果不透明，正好盖住水滴范围内的灰图标；水滴外的灰图标保持原样。
        // 每个入口都是「图标在上、文字在下」：横排按列在长轴上均分，竖排按行均分，
        // 短轴方向都居中对齐到胶囊中线。
        val cell0 = cellSize()
        val p0 = pad()
        val press0 = min(1f, max(0f, press))
        val iconSize = 20f * density
        val gap = 2f * density
        val contentScale = 1f + 0.2f * press0
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val inkColor = ThemeColors.color(context, R.color.text_primary)
        val longBase = if (vertical) capsuleRect.top else capsuleRect.left
        fun itemX(i: Int, p: Float, cell: Float): Float =
            if (vertical) ccx else longBase + p + cell * (i + 0.5f)
        fun itemY(i: Int, p: Float, cell: Float): Float =
            if (vertical) longBase + p + cell * (i + 0.5f) else cy
        textPaint.setColor(sub)
        textPaint.setTypeface(Typeface.DEFAULT)
        for (i in LABELS.indices) {
            val icx = itemX(i, p0, cell0)
            val icy = itemY(i, p0, cell0)
            val top = icy - (iconSize + gap + textH) / 2f
            // 按压 / 切换时所有底栏元素一起随 press 放大（与旧版 drawContent 一致）
            canvas.save()
            canvas.scale(contentScale, contentScale, icx, icy)
            val d = icons[i]
            if (d != null) {
                val left = Math.round(icx - iconSize / 2f)
                val t = Math.round(top)
                d.setBounds(left, t, Math.round(left + iconSize), Math.round(t + iconSize))
                d.setTint(sub)
                d.draw(canvas)
            }
            canvas.drawText(LABELS[i], icx, top + iconSize + gap - fm.ascent, textPaint)
            canvas.restore()
        }

        // ── 2. 选中块：水滴（静止 = 淡选中块；按下 / 滑动 = 透镜 + 色散 + 高光 + 投影 + 内阴影） ──
        val cell = cellSize()
        val p = pad()
        val pressClamp = min(1f, max(0f, press))
        val vNorm = (posVel / 10f).coerceIn(-0.2f, 0.2f)
        // 沿排布方向（长轴）随速度拉长、短轴收窄
        val effLong = scaleX / (1f - vNorm * 0.75f)
        val effShort = scaleY * (1f - vNorm * 0.25f)
        val posLong = longBase + p + cell * (pos + 0.5f)
        if (vertical) {
            val baseHalfW = (capsuleRect.width - p * 2f) / 2f
            val halfW = baseHalfW * effShort
            val halfH = cell / 2f * effLong
            pillRect.set(ccx - halfW, posLong - halfH, ccx + halfW, posLong + halfH)
        } else {
            val baseHalfH = (capsuleRect.height - p * 2f) / 2f
            val halfW = cell / 2f * effLong
            val halfH = baseHalfH * effShort
            pillRect.set(posLong - halfW, cy - halfH, posLong + halfW, cy + halfH)
        }
        val pr = min(pillRect.width, pillRect.height) / 2f

        // 水滴透镜采样时要把「图标文字层」一起采进去，这样水滴里的图标和文字
        // 会跟着背景一起被折射、边缘带色散（HiSchedule 同款做法）。
        fun drawTabContent(c: Canvas, color: Int, bold: Boolean) {
            textPaint.setColor(color)
            textPaint.setTypeface(if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            for (i in LABELS.indices) {
                val icx = itemX(i, p, cell)
                val icy = itemY(i, p, cell)
                val top = icy - (iconSize + gap + textH) / 2f
                c.save()
                c.scale(contentScale, contentScale, icx, icy)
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

        // 选中块：静止时与之前一致，只有一层淡选中色（10% 黑/白）；
        // 只有按压 / 切换（pressClamp > 0）时才叠透镜、高光、投影、内阴影、镜面反光。
        if (pressClamp > 0.01f && haveSnap) drawDropShadow(canvas, pressClamp)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(toRect(pillRect), pr, pr, Path.Direction.CW)
        canvas.clipPath(clipPath)

        // 水滴里的画面：只在按压 / 滑动时走色散透镜（15dp/22dp × 按压进度），
        // 只做向内弯折与色散，不再叠模糊（模糊会把水滴里的图标文字糊掉）
        var lensDrawn = false
        val ps = pillShader
        val pnode = pillNode
        if (haveSnap && lensReady && ps != null && pnode != null && pressClamp > 0.01f) {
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
                // 采样层 = 页面快照 + 图标文字层（正文色、加粗、随按压缩放）：
                // 水滴折射时把图标一起弯折并带色散，而不是在透镜上方再盖一层清晰的图标
                val m = snapMargin
                val nw = Math.round(width + m * 2f)
                val nh = Math.round(height + m * 2f)
                pnode.setPosition(0, 0, nw, nh)
                val sn = srcNode ?: throw IllegalStateException("no snap")
                val pc = pnode.beginRecording(nw, nh)
                pc.drawRenderNode(sn)
                pc.save()
                pc.translate(m, m)
                drawTabContent(pc, inkColor, true)
                pc.restore()
                pnode.endRecording()
                pnode.setRenderEffect(pe)
                canvas.save()
                canvas.translate(-snapMargin, -snapMargin)
                canvas.drawRenderNode(pnode)
                canvas.restore()
                lensDrawn = true
            } catch (t: Throwable) {
                lensDrawn = false
            }
        }
        if (!lensDrawn) {
            // 回退：没有着色器时水滴里只叠一层淡淡的玻璃色
            pillPaint.color = if (night) 0x14FFFFFF else 0x0A14203A
            canvas.drawRoundRect(toRect(pillRect), pr, pr, pillPaint)
        }

        // 水滴表面：静止 10%，按下后降到 3%（HiSchedule：1 - progress 渐隐 + 3% × progress）
        val surface = if (night) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        fillPaint.color = (surface and 0x00FFFFFF) or
                ((0.10f * (1f - pressClamp) * 255f).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRoundRect(toRect(pillRect), pr, pr, fillPaint)
        if (pressClamp > 0.01f) {
            fillPaint.color = (surface and 0x00FFFFFF) or
                    ((0.03f * pressClamp * 255f).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(toRect(pillRect), pr, pr, fillPaint)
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

        if (pressClamp > 0.01f && haveSnap) {
            drawInnerShadow(canvas, pressClamp)
            drawHighlight(canvas, pillRect, pr, pressClamp, night)
        }

        // 按着别的格：先在目标格浮出淡胶囊预告落点
        if (pressedSlot >= 0 && pressedSlot != Math.round(pos)) {
            val pl = longBase + p + cell * (pressedSlot + 0.5f)
            if (vertical) {
                tmp.set(capsuleRect.left + p, pl - cell / 2f,
                    capsuleRect.right - p, pl + cell / 2f)
            } else {
                tmp.set(pl - cell / 2f, capsuleRect.top + p, pl + cell / 2f, capsuleRect.bottom - p)
            }
            pillPaint.color = if (night) 0x14FFFFFF else 0x0A14203A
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
            drawTabContent(canvas, inkColor, true)
            canvas.restore()
        }

        canvas.restoreToCount(save)
    }

    private fun toRect(r: RectFCompat): android.graphics.RectF {
        return android.graphics.RectF(r.left, r.top, r.right, r.bottom)
    }

    private fun getColor(id: Int): Int = resources.getColor(id, null)

    companion object {
        private val LABELS = arrayOf("首页", "课表", "成绩", "我的")
        private val ICONS = intArrayOf(
            R.drawable.ic_nav_home,
            // 课表 / 成绩与首页宫格使用同一套 Lucide 图标（table-2 / chart-column）
            R.drawable.ic_lucide_table_2,
            R.drawable.ic_lucide_chart_column,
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
