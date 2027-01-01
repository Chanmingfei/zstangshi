package com.tstc.zstangshi

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Insets
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets as ComposeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.CouiTextFieldDefaults
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarButton
import com.itos.coui.theme.LocalCouiTextStyle
import com.tstc.zstangshi.coui.CouiAppState
import com.tstc.zstangshi.coui.CouiPalettes
import com.tstc.zstangshi.coui.CouiWindowBackdropHost
import com.tstc.zstangshi.coui.CouiZstsDialog
import com.tstc.zstangshi.coui.CouiZstsTheme
import com.tstc.zstangshi.coui.couiSchemeFor
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.PageSlide
import org.json.JSONObject

/**
 * 内置浏览器（教务 / 学工 / 项目地址 / 版本发布页）。
 *
 * WebView 与页面布局沿用重写前的 View 结构（LinearLayout：顶栏 + 细进度条 +
 * 权重填充的 WebView，页面 inset 由根布局自己处理）——WebView 的测量、滚动、
 * 学工 SPA 的整页高度都按原来那套工作，不会受 Compose 图层 / 测量影响。
 *
 * 只把原来的 HeaderBar 换成 COUI 顶栏组件：页面底色实色顶栏（不做模糊）+ COUI
 * 胶囊返回 / 刷新按钮（保留按压反馈与胶囊外观）。学工账号密码弹窗仍是 COUI 标准
 * 弹窗 + 下划线输入框 + 眼睛显隐。圆角卡片进出场 / 预测性返回沿用 PageSlide。
 *
 * 和 App 共享 Cookie（教务登录态），UA 追加 `ZSTS/3.0`，https 主框架失败静默降级 http；
 * 学工系统页继续注入自动填充登录脚本。
 */
class WebViewActivity : ComponentActivity() {

    internal var web: WebView? = null
    private var bar: ProgressBar? = null

    /** 学工系统入口：记住密码 / 首次弹窗 / 自动填充登录只对它生效 */
    private var xuegong = false
    private var xgStore: Store? = null
    private var xgPrompted = false

    /** 整页的圆角卡片进出场（见 ui/PageSlide）。 */
    private var slide: PageSlide? = null
    private var backRoot: View? = null

    /** 学工弹窗状态（Compose 侧读取）。 */
    internal val xgDialog = mutableStateOf(false)
    internal val xgUser = mutableStateOf("")
    internal val xgPass = mutableStateOf("")
    internal val xgPassVisible = mutableStateOf(false)
    /** 学工弹窗模糊玻璃材质用的窗口快照（PixelCopy 异步回填）。 */
    internal val xgSnapshot = mutableStateOf<ImageBitmap?>(null)
    internal val xgSnapshotVersion = mutableIntStateOf(0)
    private var xgSnapW = 0
    private var xgSnapH = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val url = intent?.getStringExtra(EXTRA_URL)
        val title = intent?.getStringExtra(EXTRA_TITLE)
        if (url.isNullOrEmpty()) {
            finish()
            return
        }
        xuegong = intent?.getBooleanExtra(EXTRA_XUEGONG, false) == true
        if (xuegong) xgStore = Store(this)

        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        val scheme = currentScheme(state)
        val pageBg = scheme.background.toArgb()
        val accentColor = scheme.accent.toArgb()
        val pageTitle = if (title.isNullOrEmpty()) "教务系统" else title

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pageBg)

        // ── 顶栏：COUI 实色顶栏（状态栏区域同底色，无模糊）+ 胶囊返回 / 刷新按钮 ──
        val barHost = ComposeView(this)
        barHost.setContent {
            CouiZstsTheme(state) {
                CouiWebTopBar(
                    title = pageTitle,
                    dark = CouiTheme.isDark,
                    onBack = { closePage() },
                    onRefresh = { web?.reload() },
                )
            }
        }
        root.addView(
            barHost,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            progressTintList = ColorStateList.valueOf(accentColor)
            progressBackgroundTintList = ColorStateList.valueOf(0x00000000)
        }
        root.addView(
            bar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2f)
            )
        )

        // ── WebView：与旧版逐项一致的配置 ──
        val w = WebView(this)
        val s: WebSettings = w.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.userAgentString = s.userAgentString + " ZSTS/3.0"

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(w, true)

        // 具名内部类而不是匿名类：d8 遇到「匿名类 + @Override 框架方法」会内部报错
        w.webViewClient = PlainClient(this)
        w.webChromeClient = ProgressClient(bar!!)
        web = w

        root.addView(
            w, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        // 学工账号密码弹窗宿主：Dialog 自己开窗口，这里只提供组合上下文，不占位不拦截触摸。
        // 页面本体是原生 WebView，Compose 采样不到，所以用 PixelCopy 页面快照当窗口背景源，
        // 弹窗才能启用 COUI 的模糊玻璃材质（CouiZstsDialog 的 material）。
        val dialogHost = ComposeView(this)
        dialogHost.setContent {
            CouiZstsTheme(state) {
                CouiWindowBackdropHost(
                    snapshot = xgSnapshot.value,
                    version = xgSnapshotVersion.intValue,
                    widthPx = xgSnapW,
                    heightPx = xgSnapH,
                ) {
                    CouiXuegongDialog(this)
                }
            }
        }
        // 背景源节点用 requiredSize 撑出整窗尺寸，必须钉在内容根左上角；
        // 直接放进纵向 LinearLayout 会落在页面底部导致快照错位。
        val outer = FrameLayout(this)
        outer.addView(
            root,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        outer.addView(
            dialogHost,
            FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.START),
        )

        setContentView(outer)
        applyInsets(root)

        // 整页圆角卡片进场：与系统预测性返回动画同一个圆角半径
        val sl = PageSlide(this, pageBg)
        slide = sl
        sl.enter()

        backRoot = root
        syncBack()
        w.loadUrl(url)
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun currentScheme(state: CouiAppState): com.itos.coui.theme.CouiColorScheme {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(state.paletteKey), state.isDark(night))
    }

    internal fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    // ---------- 学工系统：首次设置 / 自动填充并登录 ----------

    /** 页面加载完成：有账号密码就直接填充并登录；首次进入且没拒绝过就弹设置框。 */
    private fun onXuegongFinished() {
        val store = xgStore ?: return
        if (store.xuegongAutoLogin()) {
            injectXuegongAuto()
        }
        if (!xgPrompted) {
            xgPrompted = true
            if (!store.xuegongAutoLogin() && !store.xuegongDenied()) {
                xgUser.value = store.xuegongUser()
                xgPass.value = store.xuegongPass()
                xgPassVisible.value = false
                captureXgBackdrop()
                xgDialog.value = true
            }
        }
    }

    /** 抓当前窗口截图，作为学工弹窗模糊玻璃材质的窗口背景源。 */
    private fun captureXgBackdrop() {
        val bounds = windowManager.currentWindowMetrics.bounds
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return
        xgSnapW = w
        xgSnapH = h
        try {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, bmp, { result ->
                if (result == PixelCopy.SUCCESS && !isFinishing && !isDestroyed) {
                    xgSnapshot.value = bmp.asImageBitmap()
                    xgSnapshotVersion.intValue++
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Throwable) {
        }
    }

    internal fun saveXuegongAndLogin(user: String, pass: String) {
        val store = xgStore ?: return
        store.saveXuegong(user, pass)
        xgDialog.value = false
        xgPassVisible.value = false
        Toast.makeText(this, "已保存，下次打开学工系统自动登录", Toast.LENGTH_SHORT).show()
        injectXuegongAuto()
    }

    internal fun rejectXuegong() {
        val store = xgStore ?: return
        store.setXuegongRemember(false)
        store.setXuegongDenied(true)
        xgDialog.value = false
        xgPassVisible.value = false
        Toast.makeText(this, "已拒绝，不再提示", Toast.LENGTH_SHORT).show()
    }

    /**
     * 学工前端是 Vue SPA：登录页是 input[placeholder=请输入账号/请输入密码] + button.submit-btn。
     * 这里注入一个轮询，等登录表单渲染出来后用原生 setter 写值并派发 input 让 v-model 收到，
     * 再点登录按钮；同一次登录页只自动提交一次。
     */
    private fun injectXuegongAuto() {
        val store = xgStore ?: return
        val user = store.xuegongUser()
        val pass = store.xuegongPass()
        val w = web ?: return
        if (user.isEmpty() || pass.isEmpty()) return
        val u = JSONObject.quote(user)
        val p = JSONObject.quote(pass)
        val js = "(function(){" +
                "var U=" + u + ",P=" + p + ";" +
                "if(window.__zstsXgAuto){" +
                "if(window.__zstsXgAuto.user!==U||window.__zstsXgAuto.pass!==P){" +
                "window.__zstsXgAuto.user=U;window.__zstsXgAuto.pass=P;window.__zstsXgAuto.had=false;}" +
                "return;}" +
                "var S=window.__zstsXgAuto={user:U,pass:P,had:false};" +
                "function setVal(el,v){" +
                "try{var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');" +
                "d.set.call(el,v);}catch(e){el.value=v;}" +
                "el.dispatchEvent(new Event('input',{bubbles:true}));" +
                "el.dispatchEvent(new Event('change',{bubbles:true}));}" +
                "function tick(){" +
                "if(!S.user||!S.pass)return;" +
                "var u=document.querySelector('input[placeholder=\"请输入账号\"]');" +
                "var p=document.querySelector('input[placeholder=\"请输入密码\"]');" +
                "if(!u||!p){S.had=false;return;}" +
                "if(S.had)return;S.had=true;" +
                "setVal(u,S.user);setVal(p,S.pass);" +
                "setTimeout(function(){" +
                "var b=document.querySelector('button.submit-btn');" +
                "if(!b){var bs=document.querySelectorAll('button');" +
                "for(var i=0;i<bs.length;i++){if((bs[i].textContent||'').indexOf('登')>=0){b=bs[i];break;}}}" +
                "if(b){try{b.click();}catch(e){}}},400);}" +
                "setInterval(tick,500);tick();" +
                "})();"
        w.evaluateJavascript(js, null)
    }

    // ---------- 预测性返回 ----------
    //
    // 分两种情况，两者都用 framework 的 OnBackInvokedCallback：
    //   · 网页还能后退 → 网页自己跟手右移，松手 goBack；
    //   · 网页已到栈底（要真正关掉这个页面）→ 把返回交给 PageSlide，整张圆角卡片
    //     跟手滑出、松手 finish。

    private var backToken: Any? = null

    /** 有历史时接管给网页，退到栈底再交给整页滑动出场。 */
    fun syncBack() {
        if (!BackGestures.supported()) return
        val want = web != null && web!!.canGoBack()
        try {
            if (want && backToken == null) {
                slide?.detachBack()
                backToken = BackGestures.install(this, BackHandler(this))
            } else if (!want && backToken != null) {
                BackGestures.uninstall(this, backToken)
                backToken = null
            }
            if (!want) slide?.attachBack()
        } catch (ignored: Throwable) {
        }
    }

    fun backStart() {
        val root = backRoot ?: return
        root.animate().cancel()
        root.translationX = 0f
    }

    /** 跟手：整页随手指右移（纯位移，不改变不透明度）。 */
    fun backProgress(p: Float) {
        val root = backRoot ?: return
        var w = root.width
        if (w <= 0) w = resources.displayMetrics.widthPixels
        root.translationX = p * w * 0.3f
    }

    fun backCommit() {
        val root = backRoot
        if (root == null) {
            if (web != null && web!!.canGoBack()) web!!.goBack()
            return
        }
        root.animate().cancel()
        if (web != null && web!!.canGoBack()) web!!.goBack()
        root.animate().translationX(0f)
            .setDuration(180)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun backCancel() {
        val root = backRoot ?: return
        root.animate().cancel()
        root.animate().translationX(0f)
            .setDuration(190)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    /** 静态嵌套类（d8 不允许非静态内部类）。 */
    private class BackHandler(private val host: WebViewActivity) : BackGestures.Handler {
        override fun onStart() {
            host.backStart()
        }

        override fun onProgress(progress: Float) {
            host.backProgress(progress)
        }

        override fun onCommit() {
            host.backCommit()
        }

        override fun onCancel() {
            host.backCancel()
        }
    }

    private fun applyInsets(root: View) {
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                // 顶栏 Compose 自己吃状态栏高度，这里只让底部避开导航栏和输入法
                try {
                    val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars())
                    val ime: Insets = insets.getInsets(WindowInsets.Type.ime())
                    v.setPadding(0, 0, 0, Math.max(bars.bottom, ime.bottom))
                } catch (_: Throwable) {
                    // 鸿蒙兼容层可能没有 WindowInsets.Type：退回旧接口只避让底部导航栏
                    try {
                        @Suppress("DEPRECATION")
                        v.setPadding(0, 0, 0, insets.systemWindowInsetBottom)
                    } catch (_: Throwable) {
                    }
                }
                insets
            }
        } else {
            root.setPadding(0, 0, 0, 0)
        }
    }

    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        if (web != null && web!!.canGoBack()) {
            web!!.goBack()
            return
        }
        // 13 起由系统的预测性返回负责退场，别叠我们自己的滑动
        if (slide != null && !BackGestures.supported()) {
            slide!!.finish()
            return
        }
        super.onBackPressed()
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        slide = null
        super.onDestroy()
    }

    /**
     * 主框架加载失败时，https 自动换 http 再试一次。
     *
     * 唐师的教务在移动数据下 443 不通、只有 80 —— 旧版就是靠这个探测活下来的，
     * 这里保留：不弹错误页，静默降级。
     */
    private class PlainClient(private val host: WebViewActivity) : WebViewClient() {
        private var retried = false

        /** 每翻一页都重新判断「还能不能后退」，手势接管与否跟着变。 */
        override fun doUpdateVisitedHistory(v: WebView, u: String?, isReload: Boolean) {
            host.syncBack()
        }

        override fun onPageFinished(v: WebView, url: String?) {
            super.onPageFinished(v, url)
            host.onXuegongFinished()
        }

        override fun shouldOverrideUrlLoading(v: WebView, u: String?): Boolean {
            return false
        }

        override fun onReceivedError(v: WebView, req: WebResourceRequest, err: WebResourceError) {
            if (!req.isForMainFrame || retried) return
            val u = req.url.toString()
            if (!u.startsWith("https://")) return
            retried = true
            v.loadUrl("http://" + u.substring("https://".length))
        }
    }

    private class ProgressClient(private val bar: ProgressBar) : WebChromeClient() {
        override fun onProgressChanged(v: WebView, p: Int) {
            bar.visibility = if (p >= 100) View.GONE else View.VISIBLE
            bar.progress = p
        }
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_XUEGONG = "xuegong"

        @JvmStatic
        fun open(host: Activity, url: String, title: String) {
            val i = Intent(host, WebViewActivity::class.java)
            i.putExtra(EXTRA_URL, url)
            i.putExtra(EXTRA_TITLE, title)
            host.startActivity(i)
        }

        /** 学工系统入口：在普通内置浏览器基础上启用记住密码 / 自动填充登录。 */
        @JvmStatic
        fun openXuegong(host: Activity, url: String, title: String) {
            val i = Intent(host, WebViewActivity::class.java)
            i.putExtra(EXTRA_URL, url)
            i.putExtra(EXTRA_TITLE, title)
            i.putExtra(EXTRA_XUEGONG, true)
            host.startActivity(i)
        }
    }
}

/**
 * 实色顶栏：页面底色铺满状态栏区域（不做模糊），返回 / 刷新按钮直接使用参考项目的
 * COUI `TopAppBarButton`（胶囊材质、按压缩放、悬浮高光、文字按钮最小 60×40dp）。
 * 顶栏自身垫一层 backdrop 源让按钮采样，采样到的只是纯页面底色，所以不会引入模糊。
 */
@Composable
internal fun CouiWebTopBar(
    title: String,
    dark: Boolean,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null,
) {
    val scheme = CouiTheme.colorScheme
    val barBg = scheme.background
    val backdrop = rememberCouiBackdrop()
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().couiBackdrop(backdrop).background(barBg))
        ProvideCouiBackdrop(backdrop) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 先吃状态栏 / 挖孔安全区，再定 52dp 内容高度，否则 52dp 会被状态栏挤掉变矮
                    .windowInsetsPadding(
                        ComposeWindowInsets.systemBars.union(ComposeWindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .height(52.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopAppBarButton(onClick = onBack) {
                    Icon(imageVector = CouiIcons.Filled.Back, contentDescription = "返回")
                }
                BasicText(
                    text = title,
                    style = LocalCouiTextStyle.current,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                if (onRefresh != null) {
                    TopAppBarButton(onClick = onRefresh, text = true) {
                        Text(text = "刷新", kind = CouiTextKind.Button)
                    }
                }
            }
        }
    }
}

/** 学工账号密码弹窗：COUI 标准弹窗（中性黑白底 + 模糊玻璃材质）+ 下划线输入框 + 密码显隐。 */
@Composable
private fun CouiXuegongDialog(host: WebViewActivity) {
    val dark = CouiTheme.isDark
    val app = host.applicationContext
    CouiZstsDialog(
        visible = host.xgDialog.value,
        onDismissRequest = {
            host.xgDialog.value = false
            host.xgPassVisible.value = false
        },
        title = "学工系统自动登录",
        message = "填写学工系统账号密码并保存，下次打开学工系统会自动填充并登录。",
        confirmAction = CouiDialogAction(
            text = "保存并登录",
            style = com.itos.coui.button.CouiButtonStyle.Primary,
            onClick = {
                val u = host.xgUser.value.trim()
                val p = host.xgPass.value
                if (u.isEmpty()) {
                    Toast.makeText(app, "请填写学工账号", Toast.LENGTH_SHORT).show()
                } else if (p.isEmpty()) {
                    Toast.makeText(app, "请填写学工密码", Toast.LENGTH_SHORT).show()
                } else {
                    host.saveXuegongAndLogin(u, p)
                }
            },
        ),
        dismissAction = CouiDialogAction(
            text = "拒绝且不再询问",
            onClick = { host.rejectXuegong() },
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                value = host.xgUser.value,
                onValueChange = { host.xgUser.value = it },
                dark = dark,
                title = "学工账号",
                placeholder = "请输入学工账号",
            )
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 18.dp),
                value = host.xgPass.value,
                onValueChange = { host.xgPass.value = it },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                visualTransformation = if (host.xgPassVisible.value) VisualTransformation.None
                else PasswordVisualTransformation(),
                dark = dark,
                title = "密码",
                placeholder = "请输入学工密码",
                trailing = {
                    XgPasswordEye(
                        visible = host.xgPassVisible.value,
                        dark = dark,
                        tint = CouiTextFieldDefaults.underlinedColors(dark).placeholder,
                        onToggle = { host.xgPassVisible.value = !host.xgPassVisible.value },
                    )
                },
            )
        }
    }
}

/** 参考项目 PasswordVisibilityButton：24×44dp 命中区 + 圆形按压反馈的眼睛显隐按钮。 */
@Composable
private fun XgPasswordEye(
    visible: Boolean,
    dark: Boolean,
    tint: ComposeColor,
    onToggle: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 44.dp)
            .clickable(source, indication = null, role = Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .couiButtonFeedback(dark, source),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye),
                contentDescription = if (visible) "隐藏密码" else "显示密码",
                tint = tint,
            )
        }
    }
}
