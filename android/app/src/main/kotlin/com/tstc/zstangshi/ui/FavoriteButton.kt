package com.tstc.zstangshi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.AccelerateDecelerateInterpolator
import com.tstc.zstangshi.R
import kotlin.math.min
import kotlin.math.sin

/** 线路收藏。爱心的描边保持连续，填充与缩放可在连点时反向。 */
class FavoriteButton(context: Context, initial: Boolean) : View(context) {
    private val heart = Path().apply {
        moveTo(12f, 21f)
        cubicTo(10f, 19.4f, 2f, 14.5f, 2f, 8.5f)
        cubicTo(2f, 3f, 8.4f, 0.9f, 12f, 5.8f)
        cubicTo(15.6f, 0.9f, 22f, 3f, 22f, 8.5f)
        cubicTo(22f, 14.5f, 14f, 19.4f, 12f, 21f)
        close()
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.9f
        strokeJoin = Paint.Join.ROUND
    }
    private var fill = if (initial) 1f else 0f
    private var animator: ValueAnimator? = null

    init {
        isFocusable = true
        setFavorite(initial, false)
    }

    fun setFavorite(on: Boolean, animate: Boolean) {
        if (animate && isSelected == on) return
        isSelected = on
        contentDescription = if (on) "取消收藏" else "收藏线路"
        animator?.cancel()
        val target = if (on) 1f else 0f
        if (!animate || !isLaidOut) {
            fill = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(fill, target).apply {
            duration = 260L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                fill = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height) * 0.6f
        val scale = size / 24f * (1f + 0.17f * sin(Math.PI * fill).toFloat()) *
            if (isPressed) 0.89f else 1f
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.translate(-12f, -12f)
        paint.color = ThemeColors.color(context, R.color.brand)
        paint.style = Paint.Style.STROKE
        // 填充态会改写 Paint.alpha。每帧先恢复描边不透明度，
        // 否则从已收藏切回空心后描边会继承 0 透明度。
        paint.alpha = 255
        canvas.drawPath(heart, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = Math.round(fill * 255)
        canvas.drawPath(heart, paint)
        canvas.restore()
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.ToggleButton"
        info.isCheckable = true
        info.isChecked = isSelected
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
