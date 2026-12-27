package com.tstc.zstangshi.ui

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView

/**
 * 二级页的统一骨架：透明顶栏 + 整屏滚动内容 + 顶部毛玻璃渐隐带。
 *
 * 内容和 HiSchedule 的 `ScrollPage` 同一套结构：
 *   1. 滚动区铺满整个窗口（从状态栏下面就开始画），静止时靠 ScrollView 的
 *      paddingTop 把内容推到「状态栏 + 顶栏」下方；往上滑时内容一路滑进顶栏与状态栏底下；
 *   2. [TopBlurOverlay] 把这一截内容做 9dp 高斯模糊，顶栏高度内全糊、下方 64dp 渐隐；
 *   3. 顶栏最后画，所以标题 / 返回 / 操作按钮永远压在模糊带上面保持清晰；
 *   4. 如果滚动区套在 [PullRefreshLayout] 里，顺手把下拉刷新提示条也挪到顶栏下方，
 *      不然全屏化之后提示条会被状态栏和顶栏挡住。
 */
class TopBlurScaffold(
    host: Activity,
    root: FrameLayout,
    private val scroll: ScrollView,
    header: View?,
    private var barHeightPx: Int,
    pageColor: Int
) {

    private val density = host.resources.displayMetrics.density
    private val tailPx = Math.round(64f * density)
    private val overlay = TopBlurOverlay(host)
    private var headerWrap: FrameLayout? = null
    private var baseScrollTop = 0
    private var topInset = 0

    init {
        overlay.setSource(scroll)
        overlay.setFallbackColor(pageColor)
        scroll.clipToPadding = false
        baseScrollTop = scroll.paddingTop

        root.addView(overlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, barHeightPx + tailPx, Gravity.TOP
        ))

        if (header != null) {
            val wrap = FrameLayout(host)
            // 顶栏始终在磨砂层之上，子按钮优先响应，空白区也不能穿透。
            wrap.isClickable = true
            wrap.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            wrap.addView(header, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            headerWrap = wrap
            root.addView(wrap, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
            ))
            // 公交首页的提示文字可随字号、窗口宽度换行。
            header.addOnLayoutChangeListener { _, _, t, _, b, _, _, _, _ ->
                if (b - t != barHeightPx) {
                    barHeightPx = b - t
                    setInsets(topInset)
                }
            }
        }

        // 用 ViewTreeObserver 而不是 setOnScrollChangeListener：页面自己可能已经挂了
        // 滚动监听（实时公交要跟着收放乘车码、翻周要接管滚动），这里不能把它顶掉。
        scroll.viewTreeObserver.addOnScrollChangedListener {
            if (scroll.scrollY > 0) overlay.showBlur() else overlay.hideBlur()
            overlay.refreshBackdrop()
        }
    }

    /** 系统栏 insets：为状态栏让位；模糊带高度 = 状态栏 + 顶栏 + 64dp 渐隐段。 */
    fun setInsets(top: Int) {
        topInset = top
        val contentTop = top + barHeightPx
        scroll.setPadding(
            scroll.paddingLeft, baseScrollTop + contentTop,
            scroll.paddingRight, scroll.paddingBottom
        )
        headerWrap?.setPadding(0, top, 0, 0)
        val olp = overlay.layoutParams
        if (olp != null) {
            olp.height = contentTop + tailPx
            overlay.layoutParams = olp
        }
        val parent = scroll.parent
        if (parent is PullRefreshLayout) parent.setRefreshHeaderOffset(contentTop)
        syncState()
    }

    /** 内容重建 / 回到页面时调用：滚动可能被重置，模糊带显隐跟着更新。 */
    fun syncState() {
        if (scroll.scrollY > 0) overlay.showBlur() else overlay.hideBlur()
        overlay.refreshBackdrop()
    }
}
