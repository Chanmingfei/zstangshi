package com.tstc.zstangshi.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.tstc.zstangshi.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** “我的 → 配色风格”。气泡从当前值展开，靠近锚点的一行回弹到原文字的高度。 */
object StylePopup {
    private const val PANEL_WIDTH_DP = 96
    private const val ROW_HEIGHT_DP = 46
    private const val PANEL_PAD_DP = 8
    private const val PANEL_RADIUS_DP = 22
    private const val OPEN_MS = 440L
    private const val CLOSE_MS = 340L

    fun show(host: Activity, anchor: View, selected: Int, onPick: (Int) -> Unit) {
        if (!anchor.isAttachedToWindow || host.isFinishing || host.isDestroyed) return
        val density = host.resources.displayMetrics.density
        val panel = GlassPanel(host, density)
        val root = PopupRoot(host, anchor, panel, density)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val win = object : PopupWindow(root, match, match, true) {
            var requestClose: () -> Unit = {}
            override fun dismiss() = requestClose()
            fun finishClose() = super.dismiss()
        }
        win.isOutsideTouchable = false
        win.isClippingEnabled = false
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.elevation = 0f
        win.animationStyle = 0

        var animator: ValueAnimator? = null
        var closing = false
        var pending: Int? = null
        fun close(style: Int? = null) {
            if (closing) return
            closing = true
            pending = style?.takeIf { it != selected }
            animator?.cancel()
            val from = panel.frame
            if (from.opacity == 0f) {
                win.finishClose()
                return
            }
            // 从打断的那一帧收回，文字先隐去，玻璃到达锚点后再消散。
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (CLOSE_MS * from.expansion.coerceIn(0.4f, 1f)).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener { panel.frame = from.closing(it.animatedFraction) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = win.finishClose()
                })
                start()
            }
        }
        win.requestClose = { close() }
        win.setOnDismissListener {
            animator?.removeAllListeners()
            animator?.cancel()
            // 主题刷新会遍历整个页面，留到动画结束后做，避免收起中途换色或掉帧。
            if (!host.isFinishing && !host.isDestroyed) pending?.let(onPick)
        }

        val ink = ThemeColors.color(host, R.color.text_primary)
        val brand = ThemeColors.color(host, R.color.brand)
        val night = ThemeColors.isNight(host)
        for (style in ThemeColors.STYLE_KEYS) {
            val selectedRow = style == selected
            val row = LinearLayout(host)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(density, 14), 0, dp(density, 10), 0)
            row.isClickable = true
            row.isFocusable = true

            val label = TextView(host)
            label.text = ThemeColors.styleLabel(style)
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            label.setTextColor(if (selectedRow) brand else ink)
            label.typeface = if (selectedRow) {
                Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            } else {
                Typeface.DEFAULT
            }
            label.maxLines = 1
            row.addView(label, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ))

            val mark = TextView(host)
            mark.text = if (selectedRow) "✓" else ""
            mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            mark.setTextColor(brand)
            mark.gravity = Gravity.CENTER
            row.addView(mark, LinearLayout.LayoutParams(
                dp(density, 18), dp(density, 20)
            ))

            val shape = GradientDrawable()
            shape.cornerRadius = dp(density, 14).toFloat()
            shape.setColor(
                if (selectedRow) {
                    alphaOf(brand, if (night) 0.22f else 0.14f)
                } else {
                    Color.TRANSPARENT
                }
            )
            val mask = GradientDrawable()
            mask.cornerRadius = dp(density, 14).toFloat()
            mask.setColor(Color.WHITE)
            row.background = RippleDrawable(
                ColorStateList.valueOf(
                    alphaOf(if (selectedRow) brand else ink, 0.10f)
                ),
                shape,
                mask
            )
            row.alpha = 0f
            panel.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(density, ROW_HEIGHT_DP)
            ))
            row.setOnClickListener { close(style) }
        }

        root.setOnClickListener { close() }
        root.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                close()
                true
            } else {
                false
            }
        }
        root.onPlaced = {
            if (!closing) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = OPEN_MS
                    interpolator = LinearInterpolator()
                    addUpdateListener { panel.frame = opening(it.animatedFraction) }
                    start()
                }
            }
        }

        win.showAtLocation(anchor, Gravity.NO_GRAVITY, 0, 0)
        root.requestFocus()
    }

    private fun dp(density: Float, value: Int): Int =
        (value * density + 0.5f).toInt()

    private fun blend(from: Int, to: Int, amount: Float): Int {
        val f = amount.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(from) * (1f - f) + Color.red(to) * f).toInt(),
            (Color.green(from) * (1f - f) + Color.green(to) * f).toInt(),
            (Color.blue(from) * (1f - f) + Color.blue(to) * f).toInt()
        )
    }

    // 录屏中四行同时出现。前 200ms 展到全尺寸，远端短暂越过终点，随后回稳。
    private data class Frame(
        val expansion: Float, val drift: Float, val opacity: Float, val textOpacity: Float
    ) {
        fun closing(t: Float): Frame {
            val remain = 1f - smooth(0f, 0.85f, t)
            return Frame(
                expansion * remain, drift * remain,
                opacity * (1f - smooth(0.36f, 1f, t)),
                textOpacity * (1f - smooth(0f, 0.36f, t))
            )
        }
    }

    private fun opening(t: Float): Frame {
        // 欠阻尼阶跃响应，位移和初速度都从零开始，峰值约 1.02。
        val size = if (t >= 1f) 1f else
            1f - exp(-7.2f * t) * (cos(5.8f * t) + (7.2f / 5.8f) * sin(5.8f * t))
        val u = (t / 0.68f).coerceIn(0f, 1f)
        val wave = 4f * u * (1f - u)
        return Frame(size, wave * wave, smooth(0f, 0.34f, t), smooth(0.14f, 0.4f, t))
    }

    private fun smooth(start: Float, end: Float, t: Float): Float {
        val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private class PopupRoot(
        private val host: Activity,
        private val anchor: View,
        private val panel: GlassPanel,
        private val density: Float
    ) : FrameLayout(host) {
        var onPlaced: (() -> Unit)? = null

        init {
            clipChildren = false
            addView(panel)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = MeasureSpec.getSize(heightMeasureSpec)
            setMeasuredDimension(width, height)
            val panelWidth = min(dp(density, PANEL_WIDTH_DP), max(1, width - dp(density, 24)))
            panel.measure(
                MeasureSpec.makeMeasureSpec(panelWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(max(1, height - dp(density, 16)), MeasureSpec.AT_MOST)
            )
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val root = IntArray(2)
            val value = IntArray(2)
            getLocationOnScreen(root)
            anchor.getLocationOnScreen(value)
            val frame = Rect()
            anchor.getWindowVisibleDisplayFrame(frame)
            frame.offset(-root[0], -root[1])
            val margin = dp(density, 6)
            val minY = max(0, frame.top) + margin
            val maxY = min(height, frame.bottom) - margin
            val w = panel.measuredWidth
            val h = panel.measuredHeight
            val centerY = value[1] - root[1] + anchor.height / 2
            val rowCenter = panel.paddingTop + panel.getChildAt(0).measuredHeight / 2
            // 文字和右侧箭头都落在气泡内。放不下时向上展开，保持菜单的阅读顺序。
            val endX = value[0] - root[0] + anchor.width + dp(density, 14)
            val x = (endX - w).coerceIn(margin, max(margin, width - w - margin))
            val below = centerY - rowCenter
            val above = centerY + rowCenter - h
            val down = below + h <= maxY || (above < minY && maxY - centerY >= centerY - minY)
            val y = (if (down) below else above).coerceIn(minY, max(minY, maxY - h))
            panel.layout(x, y, x + w, y + h)
            panel.place(host, root[0] + x, root[1] + y, anchor, centerY - y, down,
                if (down) maxY - y - h else y - minY)
            onPlaced?.invoke()
            onPlaced = null
        }
    }

    private class GlassPanel(context: Context, private val density: Float) : LinearLayout(context) {
        private val clip = Path()
        private val matrix = Matrix()
        private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.25f) })
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, density)
            color = alphaOf(ThemeColors.color(context, R.color.border_subtle), 0.65f)
        }
        private val overlay: Int
        private val fallback: Int
        private val radius = dp(density, PANEL_RADIUS_DP).toFloat()
        private var startWidth = 0f
        private var startHeight = 0f
        private var startY = 0f
        private var travel = 0f
        private var backdropX = 0f
        private var backdropY = 0f

        var frame = opening(0f)
            set(value) {
                field = value
                updateTransform()
            }

        init {
            orientation = VERTICAL
            val pad = dp(density, PANEL_PAD_DP)
            setPadding(pad, pad, pad, pad)
            isClickable = true
            alpha = 0f
            val night = ThemeColors.isNight(context)
            val surface = ThemeColors.color(context, R.color.bg_surface)
            val brand = ThemeColors.color(context, R.color.brand)
            val tinted = blend(surface, brand, if (night) 0.10f else 0.06f)
            overlay = alphaOf(tinted, if (night) 0.66f else 0.70f)
            fallback = tinted
        }

        fun place(host: Activity, x: Int, y: Int, anchor: View, centerY: Int, down: Boolean, room: Int) {
            pivotX = width.toFloat()
            pivotY = if (down) 0f else height.toFloat()
            startWidth = min(width.toFloat(), anchor.width + 28f * density)
            startHeight = min(height.toFloat(), anchor.height + 12f * density)
            val direction = if (down) 1f else -1f
            startY = centerY - pivotY - direction * startHeight / 2f
            travel = direction * min(14f * density, max(0f, room - 5f * density))
            if (glassPaint.shader == null) capture(host, x, y)
            updateTransform()
        }

        // 只取面板附近区域，额外留出模糊核和弹性位移的边距。动画期间不再抓屏。
        private fun capture(host: Activity, x: Int, y: Int) {
            val decor = host.window.decorView
            val location = IntArray(2)
            decor.getLocationOnScreen(location)
            val margin = dp(density, 68)
            val sx = max(0, x - location[0] - margin)
            val sy = max(0, y - location[1] - margin)
            val w = min(decor.width, x - location[0] + width + margin) - sx
            val h = min(decor.height, y - location[1] + height + margin) - sy
            if (w <= 0 || h <= 0) return
            try {
                val bmp = Bitmap.createBitmap((w + 7) / 8, (h + 7) / 8, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(fallback)
                val c = Canvas(bmp)
                c.scale(0.125f, 0.125f)
                c.translate(-sx.toFloat(), -sy.toFloat())
                decor.draw(c)
                BackdropBlur().apply(bmp, max(1, (24f * density / 8f).toInt()))
                backdropX = (location[0] + sx - x).toFloat()
                backdropY = (location[1] + sy - y).toFloat()
                glassPaint.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            } catch (_: RuntimeException) {
                glassPaint.shader = null
            }
        }

        private fun updateTransform() {
            if (width == 0 || height == 0) return
            val remaining = 1f - frame.expansion
            scaleX = 1f - (1f - startWidth / width) * remaining
            scaleY = 1f - (1f - startHeight / height) * remaining
            translationY = startY * remaining + travel * frame.drift
            alpha = frame.opacity
            for (i in 0 until childCount) getChildAt(i).alpha = frame.textOpacity
            // 反变换采样矩阵，让玻璃下的页面在屏幕坐标中保持静止。
            matrix.setScale(8f / scaleX, 8f / scaleY)
            matrix.postTranslate(
                (backdropX - pivotX * (1f - scaleX)) / scaleX,
                (backdropY - pivotY * (1f - scaleY) - translationY) / scaleY
            )
            glassPaint.shader?.setLocalMatrix(matrix)
            invalidate()
        }

        override fun dispatchDraw(canvas: Canvas) {
            val maxRadius = min(width * scaleX, height * scaleY) / 2f
            val corner = maxRadius + (min(radius, maxRadius) - maxRadius) *
                smooth(0.3f, 1f, frame.expansion)
            val rx = corner / scaleX
            val ry = corner / scaleY
            val w = width.toFloat()
            val h = height.toFloat()
            val save = canvas.save()
            clip.reset()
            clip.addRoundRect(0f, 0f, w, h, rx, ry, Path.Direction.CW)
            canvas.clipPath(clip)
            if (glassPaint.shader != null) {
                canvas.drawRect(0f, 0f, w, h, glassPaint)
                canvas.drawColor(overlay)
            } else {
                canvas.drawColor(fallback)
            }
            super.dispatchDraw(canvas)
            canvas.drawRoundRect(0f, 0f, w, h, rx, ry, borderPaint)
            canvas.restoreToCount(save)
        }
    }
}
