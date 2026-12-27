package com.tstc.zstangshi.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.view.PixelCopy
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.animation.AccelerateDecelerateInterpolator
import com.tstc.zstangshi.R
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 从已经合成的窗口取上一帧，保留硬件绘制的模糊和液态玻璃。遮罩不参与触摸。 */
internal class WindowThemeFade(private val window: Window) {
    private val decor get() = window.decorView
    private var pending: ViewTreeObserver.OnPreDrawListener? = null
    private var mask: BitmapDrawable? = null
    private var animation: ValueAnimator? = null

    /** 在 applyStyle 之前调用。换色仍同步完成，只在复制窗口时暂缓提交新帧。 */
    fun capture(oldNight: Boolean) {
        val view = decor
        if (!view.isLaidOut || !view.isShown || view.windowVisibility != View.VISIBLE ||
            !ValueAnimator.areAnimatorsEnabled()) return
        // 同一帧内的多次请求共用已提交的旧画面，回调按最终明暗决定是否淡变。
        if (pending != null) return
        val reuse = mask?.bitmap
        cancel()
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) return
        // 超高分辨率窗口限制约 10 MiB。反向切换时重用同一块内存，复制当前混合帧。
        val scale = minOf(1.0, sqrt(2_600_000.0 / w / h))
        val bw = (w * scale).roundToInt().coerceAtLeast(1)
        val bh = (h * scale).roundToInt().coerceAtLeast(1)
        val bitmap = try {
            reuse?.takeIf { it.width == bw && it.height == bh }
                ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return
        }
        val fallback = ThemeColors.color(view.context, R.color.bg_page)
        val deadline = SystemClock.uptimeMillis() + 100L
        val gate = ViewTreeObserver.OnPreDrawListener {
            // 异常的设备或正在销毁的 Surface 不能一直阻止绘制。
            if (SystemClock.uptimeMillis() >= deadline) releaseFrame()
            pending == null
        }
        pending = gate
        view.viewTreeObserver.addOnPreDrawListener(gate)
        try {
            PixelCopy.request(window, bitmap, { result ->
                if (pending !== gate) return@request
                releaseFrame()
                if (!view.isAttachedToWindow || view.width != w || view.height != h ||
                    ThemeColors.isNight(view.context) == oldNight) return@request
                if (result != PixelCopy.SUCCESS) bitmap.eraseColor(fallback)
                fade(view, bitmap)
            }, view.handler)
        } catch (_: IllegalArgumentException) {
            releaseFrame()
        }
    }

    private fun releaseFrame() {
        val gate = pending ?: return
        pending = null
        val observer = decor.viewTreeObserver
        if (observer.isAlive) observer.removeOnPreDrawListener(gate)
        decor.invalidate()
    }

    private fun fade(view: View, bitmap: Bitmap) {
        val segment = view.findViewById<SegmentedControl>(R.id.theme_mode_control)
            ?.takeIf { it.getGlobalVisibleRect(Rect()) }
        // 快照中不保留静止的旧胶囊，避免和下面跟手移动的胶囊重影。
        if (segment != null) {
            val canvas = Canvas(bitmap)
            canvas.scale(bitmap.width.toFloat() / view.width, bitmap.height.toFloat() / view.height)
            segment.excludeFromSnapshot(canvas)
        }
        val layer = BitmapDrawable(view.resources, bitmap)
        layer.setBounds(0, 0, view.width, view.height)
        mask = layer
        view.overlay.add(layer)
        val anim = ValueAnimator.ofFloat(1f, 0f)
        animation = anim
        anim.duration = 250L
        anim.interpolator = AccelerateDecelerateInterpolator()
        anim.addUpdateListener {
            val opacity = it.animatedValue as Float
            layer.alpha = (255 * opacity).roundToInt()
            segment?.fadeOldColors(opacity)
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                view.overlay.remove(layer)
                segment?.fadeOldColors(0f)
                mask = null
                this@WindowThemeFade.animation = null
            }
        })
        anim.start()
    }

    fun cancel() {
        releaseFrame()
        animation?.cancel()  // 同步触发 onAnimationEnd，释放遮罩和快照引用
    }
}
