package com.tstc.zstangshi

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.tstc.zstangshi.coui.CouiAppState
import com.tstc.zstangshi.coui.CouiHost
import com.tstc.zstangshi.coui.CouiPalettes
import com.tstc.zstangshi.coui.CouiZstsTheme
import com.tstc.zstangshi.coui.couiSchemeFor
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.PageSlide
import com.tstc.zstangshi.ui.ThemeColors

/**
 * COUI 版应用内阅读《用户协议》/《隐私政策》。
 *
 * 正文由 `_tools/build_legal_assets.py` 从 `docs/legal/` 下的 Markdown 生成并打包进
 * `res/raw/legal_terms.html` / `legal_privacy.html`，离线可看、不依赖网络；
 * 颜色占位符按当前浅色 / 深色主题替换。界面与动效对齐参考项目：`CouiZstsTheme` +
 * `CouiHost` + COUI `Scaffold` + `TopAppBar`（渐进模糊顶栏 + 胶囊返回按钮）+
 * `PageSlide` 圆角卡片进出场 / 预测性返回。
 */
class LegalActivity : ComponentActivity() {

    /** 整页的圆角卡片进出场（见 ui/PageSlide）。 */
    private var slide: PageSlide? = null
    private var pageBg = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent?.getStringExtra(EXTRA_KIND) ?: TERMS
        val terms = kind != PRIVACY
        val raw = if (terms) R.raw.legal_terms else R.raw.legal_privacy
        val pageTitle = if (terms) "用户协议" else "隐私政策"

        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        pageBg = currentScheme(state).background.toArgb()

        setContent {
            CouiZstsTheme(state) {
                CouiHost {
                    CouiLegalPage(
                        title = pageTitle,
                        html = render(raw),
                        onBack = { closePage() },
                    )
                }
            }
        }

        slide = PageSlide(this, pageBg)
        slide!!.enter()
        slide!!.attachBack()
    }

    private fun currentScheme(state: CouiAppState): com.itos.coui.theme.CouiColorScheme {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(state.paletteKey), state.isDark(night))
    }

    /** 读 res/raw 里的 HTML，把主题色占位符换成当前深浅色的实际颜色。 */
    private fun render(resId: Int): String {
        val html = resources.openRawResource(resId).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return html
            .replace("__BG__", hex(pageBg))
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

    /** 系统返回（无预测性回调的旧系统 / 硬件返回键）走 PageSlide 的滑出动画。 */
    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        if (slide != null && !BackGestures.supported()) {
            slide!!.finish()
            return
        }
        super.onBackPressed()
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

@Composable
private fun CouiLegalPage(
    title: String,
    html: String,
    onBack: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val bg = scheme.background.toArgb()

    Column(Modifier.fillMaxSize().background(scheme.background)) {
        CouiWebTopBar(title = title, dark = dark, onBack = onBack)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(
                    androidx.compose.foundation.layout.WindowInsets.systemBars
                        .only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom),
                ),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(bg)
                        val s = settings
                        s.javaScriptEnabled = false
                        s.domStorageEnabled = false
                        s.databaseEnabled = false
                        s.allowFileAccess = false
                        s.setSupportZoom(false)
                        s.builtInZoomControls = false
                        s.textZoom = 100
                        isVerticalScrollBarEnabled = false
                        overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
                        loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                    }
                },
            )
        }
    }
}
