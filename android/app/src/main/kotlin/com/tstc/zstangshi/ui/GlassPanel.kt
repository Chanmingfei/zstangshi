package com.tstc.zstangshi.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.widget.LinearLayout
import com.tstc.zstangshi.R
import kotlin.math.max
import kotlin.math.min

/** 菜单和居中弹窗共用的玻璃卡片。只截取卡片周围的背景，缩放时反向校正采样位置。 */
internal class GlassPanel(private val host: Activity, radiusDp: Int) : LinearLayout(host) {
    private val density = resources.displayMetrics.density
    private val radius = radiusDp * density
    private val clip = Path()
    private val matrix = Matrix()
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.5f) })
    }
    private val night = ThemeColors.isNight(host)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, density)
        color = alphaOf(Color.WHITE, if (night) 0.25f else 0.74f)
    }
    private val fallback = ThemeColors.color(host, R.color.bg_surface)
    private val tint = alphaOf(fallback, if (night) 0.69f else 0.73f)
    private var backdropX = 0f
    private var backdropY = 0f
    var rounding = 0f

    init {
        orientation = VERTICAL
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        elevation = 10f * density
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, width, height, radius)
                outline.alpha = 0.52f
            }
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (!changed && glass.shader != null) return
        val screen = IntArray(2)
        val decor = host.window.decorView
        decor.getLocationOnScreen(screen)
        val root = IntArray(2)
        rootView.getLocationOnScreen(root)
        val local = IntArray(2)
        getLocationInWindow(local)
        val x = local[0] + root[0] - screen[0] - Math.round(translationX + pivotX * (1f - scaleX))
        val y = local[1] + root[1] - screen[1] - Math.round(translationY + pivotY * (1f - scaleY))
        val margin = Math.round(48 * density)
        val sx = max(0, x - margin)
        val sy = max(0, y - margin)
        val w = min(decor.width, x + width + margin) - sx
        val h = min(decor.height, y + height + margin) - sy
        if (w <= 0 || h <= 0) return
        try {
            val bmp = Bitmap.createBitmap((w + 7) / 8, (h + 7) / 8, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(fallback)
            val c = Canvas(bmp)
            c.scale(0.125f, 0.125f)
            c.translate(-sx.toFloat(), -sy.toFloat())
            decor.draw(c)
            BackdropBlur().apply(bmp, max(1, (18f * density / 8f).toInt()))
            backdropX = (sx - x).toFloat()
            backdropY = (sy - y).toFloat()
            glass.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        } catch (_: RuntimeException) {
            glass.shader = null
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val maxRadius = min(w * scaleX, h * scaleY) / 2f
        val corner = min(radius, maxRadius) + (maxRadius - min(radius, maxRadius)) * rounding
        val rx = corner / scaleX
        val ry = corner / scaleY
        canvas.save()
        clip.reset()
        clip.addRoundRect(0f, 0f, w, h, rx, ry, Path.Direction.CW)
        canvas.clipPath(clip)
        if (glass.shader != null) {
            matrix.setScale(8f / scaleX, 8f / scaleY)
            matrix.postTranslate(
                (backdropX - translationX - pivotX * (1f - scaleX)) / scaleX,
                (backdropY - translationY - pivotY * (1f - scaleY)) / scaleY
            )
            glass.shader?.setLocalMatrix(matrix)
            canvas.drawRect(0f, 0f, w, h, glass)
            canvas.drawColor(tint)
        } else {
            canvas.drawColor(fallback)
        }
        super.dispatchDraw(canvas)
        canvas.drawRoundRect(0f, 0f, w, h, rx, ry, border)
        canvas.restore()
    }
}
