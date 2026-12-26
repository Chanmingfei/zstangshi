package com.tstc.zstangshi

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Insets
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.WebView
import android.widget.LinearLayout
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.HeaderBar
import com.tstc.zstangshi.ui.PageSlide
import com.tstc.zstangshi.ui.ThemeColors

/**
 * 应用内阅读《用户协议》/《隐私政策》。
 *
 * 正文由 `_tools/build_legal_assets.py` 从 `docs/legal/` 下的 Markdown 生成并打包进
 * `res/raw/legal_terms.html` / `legal_privacy.html`，离线可看、不依赖网络；
 * 颜色占位符在这里按当前浅色 / 深色主题替换，和 App 外观保持一致。
 */
class LegalActivity : BaseActivity() {

    /** 整页的圆角卡片进出场（见 ui/PageSlide）。 */
    private var slide: PageSlide? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val kind = intent?.getStringExtra(EXTRA_KIND) ?: TERMS
        val terms = kind != PRIVACY
        val raw = if (terms) R.raw.legal_terms else R.raw.legal_privacy

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pageColor())

        val bar = HeaderBar.create(this, if (terms) "用户协议" else "隐私政策") { closePage() }
        root.addView(
            bar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val web = WebView(this)
        web.setBackgroundColor(pageColor())
        val s = web.settings
        s.javaScriptEnabled = false
        s.domStorageEnabled = false
        s.databaseEnabled = false
        s.allowFileAccess = false
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.textZoom = 100
        web.isVerticalScrollBarEnabled = false
        web.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        root.addView(
            web, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )

        setContentView(root)
        applyInsets(root)
        window.statusBarColor = Color.TRANSPARENT

        web.loadDataWithBaseURL(null, render(raw), "text/html", "utf-8", null)

        slide = PageSlide(this, pageColor())
        slide!!.enter()
        slide!!.attachBack()
    }

    /** 读 res/raw 里的 HTML，把主题色占位符换成当前深浅色的实际颜色。 */
    private fun render(resId: Int): String {
        val html = resources.openRawResource(resId).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return html
            .replace("__BG__", hex(pageColor()))
            .replace("__SURFACE__", hex(ThemeColors.color(this, R.color.bg_surface)))
            .replace("__SUNKEN__", hex(ThemeColors.color(this, R.color.bg_sunken)))
            .replace("__BORDER__", hex(ThemeColors.color(this, R.color.border_subtle)))
            .replace("__TEXT_SECONDARY__", hex(ThemeColors.color(this, R.color.text_secondary)))
            .replace("__TEXT__", hex(ThemeColors.color(this, R.color.text_primary)))
            .replace("__BRAND__", hex(ThemeColors.resolve(this, R.color.brand)))
    }

    private fun hex(c: Int): String = String.format("#%06X", 0xFFFFFF and c)

    private fun closePage() {
        if (slide != null) slide!!.finish() else finish()
    }

    /**
     * 13 起返回手势由系统接管（系统自己把页面缩成圆角卡片退场）；
     * 老系统才用我们自己的滑动出场（与 CalendarActivity 一致）。
     */
    override fun onBackPressed() {
        if (slide != null && !BackGestures.supported()) {
            slide!!.finish()
            return
        }
        super.onBackPressed()
    }

    private fun applyInsets(root: View) {
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        } else {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            root.setPadding(0, if (id > 0) resources.getDimensionPixelSize(id) else 0, 0, 0)
        }
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val TERMS = "terms"
        const val PRIVACY = "privacy"

        @JvmStatic
        fun open(host: Context, kind: String) {
            val i = Intent(host, LegalActivity::class.java)
            i.putExtra(EXTRA_KIND, kind)
            host.startActivity(i)
        }
    }
}
