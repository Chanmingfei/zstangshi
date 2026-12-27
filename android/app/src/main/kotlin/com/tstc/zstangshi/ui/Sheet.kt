package com.tstc.zstangshi.ui

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

import com.tstc.zstangshi.R

/**
 * 底部弹层（旧版 sheet 的原生复刻）。
 *
 * 旧版是 CSS 的 translate3d + 遮罩淡入，这边用同一套节奏：
 *   · 遮罩从 0 淡到 0.38，220ms；
 *   · 卡片从底下 40dp 处滑上来，上滑用 Decelerate（先快后停），300ms；
 *   · 关闭时反过来，等动画跑完再 dismiss，所以不会「啪」一下消失。
 *
 * 顶部那条小横杠既是最像原版的一处细节，也顺手当了可以下拉关闭的手势区。
 */
object Sheet {

    /** 当前开着的弹层数量：自动更新提醒靠它判断「现在弹会不会叠在别的弹层上」。 */
    private val openCount = java.util.concurrent.atomic.AtomicInteger(0)

    /** 有没有弹层正开着。 */
    @JvmStatic
    fun anyShowing(): Boolean {
        return openCount.get() > 0
    }

    class Handle internal constructor(
        private val dialog: Dialog,
        private val card: View,
        private val scrim: View,
        private val height: Int,
        private val centered: Boolean = false
    ) {
        private var closing = false

        fun dismiss() {
            if (closing) return
            closing = true
            if (centered) {
                card.animate().cancel()
                card.animate().alpha(0f).setDuration(155)
                    .withEndAction { if (dialog.isShowing) dialog.dismiss() }.start()
                scrim.animate().alpha(0f).setDuration(155).start()
                return
            }
            val h = if (card.height > 0) card.height else height
            card.animate()
                .translationY(h.toFloat())
                .setDuration(200)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .withEndAction {
                    try {
                        dialog.dismiss()
                    } catch (ignored: Exception) {
                    }
                }
                .start()
            scrim.animate().alpha(0f).setDuration(180).start()
        }

        fun isShowing(): Boolean {
            return dialog.isShowing
        }

        /**
         * 弹层里有输入框时用：让弹层随软键盘上推，输入框和下方按钮不会被键盘盖住。
         * API 30+ 半透明弹窗的 adjustResize 不可靠（和 WebViewActivity 一样），
         * 改为窗口不自己缩放，按下发下来的 IME inset 在根布局底部留白。
         */
        fun adjustResize() {
            try {
                val win = dialog.window
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    win?.setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                    )
                    win?.decorView?.requestApplyInsets()
                } else {
                    win?.setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    )
                }
            } catch (ignored: Throwable) {
            }
        }
    }

    internal fun dialogAction(host: Activity, label: String, primary: Boolean, action: () -> Unit) =
        TextView(host).apply {
            val density = resources.displayMetrics.density
            val brand = ThemeColors.color(host, R.color.brand)
            val ink = ThemeColors.color(host, R.color.text_primary)
            text = label
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            minimumHeight = Math.round(48 * density)
            setTextColor(if (primary) Color.WHITE else ink)
            val fill = GradientDrawable().apply {
                cornerRadius = 32 * density
                setColor(if (primary) brand else alphaOf(ink, 0.11f))
            }
            background = RippleDrawable(ColorStateList.valueOf(alphaOf(currentTextColor, 0.18f)), fill, null)
            setOnClickListener { action() }
        }

    /** 浮在窗口中央，按内容高度布局。小窗或大字号下卡片内部可滚动。 */
    internal fun showCentered(host: Activity, content: View, widthDp: Int = 328): Handle {
        val density = host.resources.displayMetrics.density
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val dialog = Dialog(host, android.R.style.Theme_Translucent_NoTitleBar)
        val card = GlassPanel(host, 32)
        val scrim = View(host).apply {
            setBackgroundColor(Color.BLACK)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val root = object : FrameLayout(host) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                val w = MeasureSpec.getSize(widthSpec)
                val margin = Math.round(16 * density)
                card.layoutParams.width = minOf(Math.round(widthDp * density),
                    maxOf((w * 0.82f).toInt(), minOf(w - 2 * margin, Math.round(282 * density))))
                super.onMeasure(widthSpec, heightSpec)
            }
        }
        root.addView(scrim, FrameLayout.LayoutParams(match, match))
        card.addView(ScrollView(host).apply {
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(match, wrap))
        }, LinearLayout.LayoutParams(match, wrap))
        root.addView(card, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER).apply {
            topMargin = Math.round(14 * density)
            bottomMargin = topMargin
        })
        dialog.setContentView(root)
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.setLayout(match, match)
            win.setWindowAnimations(0)
            syncSystemBars(host, win)
        }
        val handle = Handle(dialog, card, scrim, 0, centered = true)
        scrim.setOnClickListener { handle.dismiss() }
        card.scaleX = 1.12f
        card.scaleY = 1.12f
        card.alpha = 0f
        scrim.alpha = 0f
        dialog.setOnShowListener {
            card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320)
                .setInterpolator(DecelerateInterpolator(2f)).start()
            scrim.animate().alpha(if (ThemeColors.isNight(host)) 0.48f else 0.22f)
                .setDuration(210).start()
        }
        dialog.setOnDismissListener { openCount.decrementAndGet() }
        openCount.incrementAndGet()
        dialog.show()
        return handle
    }

    /**
     * @param content 已经填好内容的卡片（宽度会撑满，高度按内容）
     * @param height  卡片高度（px）。传 0 用默认上限高度；传负数表示完全按内容自适应（不留底部空白）
     */
    @JvmStatic
    fun show(host: Activity, content: View, height: Int): Handle {
        val d = host.resources.displayMetrics.density
        val dp = Math.round(d)
        val screenH = host.resources.displayMetrics.heightPixels
        val wrap = height < 0
        val cardH = if (height > 0) height else Math.min(screenH * 3 / 4, dp * 420)

        val dlg = Dialog(host, android.R.style.Theme_Translucent_NoTitleBar)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = FrameLayout(host)
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        // 遮罩：点一下关掉（旧版点空白处也是关）
        val scrim = View(host)
        scrim.setBackgroundColor(0x00000000)
        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val card = LinearLayout(host)
        card.orientation = LinearLayout.VERTICAL
        ThemeRecolor.setBackground(card, host, R.drawable.sheet_bg)
        card.setElevation((dp * 12).toFloat())

        // 顶部小横杠
        val barWrap = FrameLayout(host)
        barWrap.setPadding(0, dp * 8, 0, dp * 6)
        val bar = View(host)
        val g = GradientDrawable()
        g.setColor(ThemeColors.color(host, R.color.border_subtle))
        g.setCornerRadius((dp * 2).toFloat())
        bar.background = g
        val blp = FrameLayout.LayoutParams(dp * 36, Math.max(3, dp * 3))
        blp.gravity = Gravity.CENTER_HORIZONTAL
        barWrap.addView(bar, blp)
        card.addView(
            barWrap,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        card.addView(
            content,
            if (wrap) LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val clp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            if (wrap) ViewGroup.LayoutParams.WRAP_CONTENT else cardH
        )
        clp.gravity = Gravity.BOTTOM
        root.addView(card, clp)

        // 有输入框的弹层：跟 WebViewActivity 同一套手动让出输入法高度
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                try {
                    val ime = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom
                    v.setPadding(0, 0, 0, ime)
                } catch (ignored: Throwable) {
                }
                insets
            }
        }
        dlg.setContentView(root)
        // 卡片先自己拿住焦点：不这样的话，弹层里第一个 EditText 会抢焦点，
        // ScrollView 跟着滚一屏，用户看到的就不是「刚打开时那个位置」了
        card.isFocusableInTouchMode = true
        card.requestFocus()
        // 卡片先自己拿住焦点：不这样的话，弹层里第一个 EditText 会抢焦点，
        // ScrollView 跟着滚一屏，用户看到的就不是「刚打开时那个位置」了
        card.isFocusableInTouchMode = true
        card.requestFocus()
        val win = dlg.window
        if (win != null) {
            win.setBackgroundDrawable(ColorDrawable(0x00000000))
            win.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            win.setGravity(Gravity.BOTTOM)
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    win.setDecorFitsSystemWindows(false)
                } catch (ignored: Throwable) {
                }
            }
            syncSystemBars(host, win)
        }

        val handle = Handle(dlg, card, scrim, cardH)
        // 遮罩和横杠都关弹层；卡片内部不吞事件
        scrim.setOnClickListener { handle.dismiss() }
        barWrap.setOnClickListener { handle.dismiss() }

        dlg.setOnShowListener {
            card.translationY = cardH.toFloat()
            card.animate()
                .translationY(0f)
                .setDuration(300)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
            scrim.alpha = 0f
            scrim.animate().alpha(0.38f).setDuration(220).start()
        }

        // 下拉横杠也能关：手指往下拖过 90dp 就松手关闭
        val downY = floatArrayOf(0f)
        barWrap.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downY[0] = e.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = Math.max(0f, e.rawY - downY[0])
                    card.translationY = dy
                    val baseH = if (card.height > 0) card.height.toFloat() else cardH.toFloat()
                    scrim.alpha = Math.max(0f, 0.38f * (1 - dy / baseH))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dy = e.rawY - downY[0]
                    if (dy > dp * 90) {
                        handle.dismiss()
                    } else {
                        card.animate().translationY(0f).setDuration(180)
                            .setInterpolator(DecelerateInterpolator(1.4f)).start()
                        scrim.animate().alpha(0.38f).setDuration(180).start()
                    }
                    true
                }
                else -> false
            }
        }

        dlg.setOnDismissListener { openCount.decrementAndGet() }
        openCount.incrementAndGet()
        dlg.show()
        return handle
    }

    /**
     * 弹窗状态栏修复：Dialog 用的 Theme_Translucent_NoTitleBar 是全屏半透明主题，
     * 弹窗窗口会接管状态栏/导航栏的装饰，而该主题默认不带夜间图标位、状态栏底色是黑的
     * —— 表现为弹层一开，顶部状态栏整条变黑，关掉又恢复。
     * 这里把宿主 Activity 当前的状态栏/导航栏颜色与亮暗图标位原样抄给弹窗窗口，
     * 让弹窗期间的系统栏观感与弹层打开前完全一致。
     */
    private fun syncSystemBars(host: Activity, win: Window) {
        val hostWin = host.window ?: return
        // setStatusBarColor 生效的前提：窗口自己画系统栏背景
        win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        win.setStatusBarColor(hostWin.statusBarColor)
        win.setNavigationBarColor(hostWin.navigationBarColor)
        val hostDecor = hostWin.decorView
        val decor = win.decorView
        val lightMask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        var vis = decor.systemUiVisibility
        vis = (vis and lightMask.inv()) or (hostDecor.systemUiVisibility and lightMask)
        decor.systemUiVisibility = vis
    }
}
