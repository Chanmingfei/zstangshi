package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import com.tstc.zstangshi.BuildConfig
import com.tstc.zstangshi.LoginActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.update.AutoCheck
import com.tstc.zstangshi.update.Updater
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.ui.TimetableBackup
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.CapsuleDock
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.ThemeRuntime

/**
 * COUI（Compose）版主界面入口。
 *
 * 页面主体走 COUI（Compose），底栏直接复用 v4 的原版 [CapsuleDock]（View 叠加在
 * ComposeView 之上，采样源就是 ComposeView），因此选中水滴、跟手拖动、透镜折射
 * 与旧版完全一致。两者共用同一份 tab 状态。
 *
 * 返回逻辑与旧版一致：非首页 tab 返回先回首页（Android 13+ 用预测性返回跟手，
 * 当前页像圆角卡片一样右移露出首页）；首页返回交给系统做退到桌面的动画。
 */
class CouiMainActivity : ComponentActivity() {

    private val tabState = mutableIntStateOf(0)
    /** 宽窗口（窗口宽 > 高）→ 底栏竖排贴左；由 [applyDockLayout] 与 Activity 配置同步更新。 */
    private val sideNavState = mutableStateOf(false)
    private var appState: CouiAppState? = null
    private val store by lazy { Store(applicationContext) }
    private val backState = CouiBackState()
    private var composeView: ComposeView? = null
    private var dock: CapsuleDock? = null
    private var dockBox: FrameLayout? = null
    /** 系统栏 insets（px）：底部导航条 / 左侧导航条，用于给底栏或侧栏让位。 */
    private var navBottomInset = 0
    private var navLeftInset = 0
    private var themeListener: (() -> Unit)? = null
    private var updater: CouiUpdateController? = null

    /** API 33 以下（不支持 OnBackInvokedDispatcher）走 OnBackPressedCallback。 */
    private var legacyBack: OnBackPressedCallback? = null

    /** 预测性返回回调凭据；null = 当前没有接管（首页交给系统退出）。 */
    private var backToken: Any? = null
    private var backActive = false
    private var backAnim: ValueAnimator? = null
    /** 返回手势开始前页面带的位置（取消时滑回这里，与旧版 PageDeck backFromX 一致）。 */
    private var backFromX = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeRuntime.init(this)
        theme.applyStyle(ThemeColors.styleOf(this), true)
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEMO_MODE) {
            com.tstc.zstangshi.data.DemoSeeder.ensure(this)
            JwSession.markManualLogin()
        }
        // 首次打开还没同意《用户协议》《隐私政策》：直接去登录页，协议弹窗浮在登录页上方
        if (!store.legalAccepted()) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            overridePendingTransition(0, 0)
            return
        }
        safeEnableEdgeToEdge()

        val density = resources.displayMetrics.density
        val root = FrameLayout(this)
        root.setBackgroundColor(ThemeColors.color(this, R.color.bg_page))

        val compose = ComposeView(this)
        compose.setBackgroundColor(Color.TRANSPARENT)
        composeView = compose

        val capsule = CapsuleDock(this)
        dock = capsule

        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: ""
        val update = CouiUpdateController(this, versionName)
        updater = update

        compose.setContent {
            val state = remember { CouiAppState(Store(applicationContext)) }
            appState = state
            // 与参考 demo 同一套根装配：整页窗口采样源（弹窗 / 面板 / 菜单的模糊玻璃材质）+
            // 顶栏 Compose 渐进模糊作用域
            CouiHost {
                CouiApp(
                    state = state,
                    tab = tabState.intValue,
                    onTabChange = { i -> selectTab(i) },
                    onContentScroll = { capsule.refreshBackdrop() },
                    backState = backState,
                    update = update,
                    sideNav = sideNavState.value,
                )
                // 检查更新面板 / 自动检查提醒面板 / 安装权限引导（COUI BottomSheet + Dialog）
                // 必须在 CouiZstsTheme 里渲染，按钮/文字才会跟随 App 主题色（否则 COUI 默认蓝）
                CouiZstsTheme(state) {
                    CouiUpdateLayers(update)
                }
            }
            LaunchedEffect(tabState.intValue) {
                capsule.setSelected(tabState.intValue, true)
                capsule.refreshBackdrop()
            }
        }
        root.addView(
            compose,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        val dockBox = FrameLayout(this)
        dockBox.elevation = 100f
        this.dockBox = dockBox
        val dlp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.round(84 * density),
        ).apply {
            leftMargin = Math.round(10 * density)
            rightMargin = Math.round(10 * density)
            topMargin = Math.round(2 * density)
            bottomMargin = Math.round(4 * density)
        }
        dockBox.addView(capsule, dlp)
        root.addView(
            dockBox,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
        )
        applyDockLayout()

        capsule.setOnTabSelectedListener { i -> selectTab(i) }
        capsule.setBackdropSource(compose)

        root.setOnApplyWindowInsetsListener { _, insets ->
            // 鸿蒙兼容层上 WindowInsets.Type 可能不存在（NoClassDefFoundError），
            // 先试新接口，失败退回已废弃的旧字段，保证底栏 / 侧栏避让仍然生效。
            try {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                navBottomInset = bars.bottom
                navLeftInset = bars.left
            } catch (_: Throwable) {
                try {
                    @Suppress("DEPRECATION")
                    navBottomInset = insets.systemWindowInsetBottom
                    @Suppress("DEPRECATION")
                    navLeftInset = insets.systemWindowInsetLeft
                } catch (_: Throwable) {
                }
            }
            applyDockLayout()
            insets
        }
        setContentView(root)

        // API 31/32 没有预测性返回回调：非首页 tab 时由 OnBackPressedCallback 退回首页。
        // Android 13+ 只注册 BackGestures 一个回调，避免拦截系统「退到桌面」的预测性动画。
        if (!BackGestures.supported()) {
            val legacy = object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() {
                    selectTab(0)
                }
            }
            onBackPressedDispatcher.addCallback(this, legacy)
            legacyBack = legacy
        }

        val listener: () -> Unit = {
            if (!isFinishing && !isDestroyed) {
                theme.applyStyle(ThemeColors.styleOf(this), true)
                root.setBackgroundColor(ThemeColors.color(this, R.color.bg_page))
                capsule.invalidate()
                compose.postDelayed({ capsule.refreshBackdrop() }, 32L)
            }
        }
        themeListener = listener
        ThemeRuntime.register(listener)

        // 启动自动检查更新：发现新版本用 COUI 提醒面板（发现新版本 → 立即更新 / 稍后 / 忽略此版本）
        // 演示截图版不需要弹更新提醒
        if (!BuildConfig.DEMO_MODE) {
            AutoCheck.maybeCheck(this) { rel: Updater.Release -> update.showPrompt(rel) }
        }
    }

    override fun onResume() {
        super.onResume()
        // 课表设置页 / 导入 / 推荐课表改过课表：通知页面数据版本 +1 重读
        if (TimetableMerge.consumeDirty()) appState?.bumpData()
        if (!store.legalAccepted()) return
        // 无论从哪个入口回到主界面，只要还没开始登录就补一次后台自动登录
        JwSession.ensureBackground(applicationContext, store)
        // 后台自动登录完成后，用户原本想点的教务功能（如「同步课表」）在这里接着执行
        JwSession.runPending()
        composeView?.postDelayed({ dock?.refreshBackdrop() }, 64L)
    }

    /** 课表备份导入 / 导出、课表设置二级页结果交回各页刷新。 */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == LegacyKeys.REQ_TIMETABLE_SETTINGS) {
            appState?.bumpData()
            return
        }
        TimetableBackup.onActivityResult(this, store, requestCode, resultCode, data, Runnable { appState?.bumpData() })
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 横竖屏 / 折叠屏展开收起 / 分屏：重新按「窗口宽 > 高」决定底栏在左侧竖排还是在底部横排
        applyDockLayout()
        if (ThemeRuntime.mode() == Store.THEME_SYSTEM) {
            theme.applyStyle(ThemeColors.styleOf(this), true)
        }
        dock?.invalidate()
        composeView?.postDelayed({ dock?.refreshBackdrop() }, 32L)
    }

    /**
     * 底栏形态自适应（只看当前窗口形状，不区分手机 / 平板设备类型）：
     *  - 宽窗口（窗口宽 > 高，横屏手机或平板）：同一颗液态玻璃胶囊竖排贴在左侧，
     *    页面从左侧留出 [TabletRailWidth] 后按正常宽度铺满右侧；
     *  - 竖窗口（高 ≥ 宽，竖屏）：胶囊在底部横排，页面按手机样式全宽铺满。
     */
    private fun applyDockLayout() {
        val box = dockBox ?: return
        val capsule = dock ?: return
        val density = resources.displayMetrics.density
        val config = resources.configuration
        val side = config.screenWidthDp > config.screenHeightDp
        if (sideNavState.value != side) sideNavState.value = side
        val lp = box.layoutParams as? FrameLayout.LayoutParams ?: return
        val clp = capsule.layoutParams as? FrameLayout.LayoutParams
        capsule.setVertical(side)
        if (side) {
            // 竖排胶囊：宽 = 64dp 胶囊厚 + 两侧各 10dp 边距；高 = 4 格 × 64dp + 两端 12dp + 内部 5dp×2
            lp.width = Math.round(84 * density)
            lp.height = Math.round(290 * density)
            lp.leftMargin = navLeftInset
            lp.rightMargin = 0
            lp.topMargin = 0
            lp.bottomMargin = 0
            lp.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            if (clp != null) {
                clp.width = ViewGroup.LayoutParams.MATCH_PARENT
                clp.height = ViewGroup.LayoutParams.MATCH_PARENT
                clp.setMargins(0, 0, 0, 0)
                capsule.layoutParams = clp
            }
        } else {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = Math.round(84 * density)
            lp.leftMargin = Math.round(10 * density)
            lp.rightMargin = Math.round(10 * density)
            lp.topMargin = Math.round(2 * density)
            lp.bottomMargin = navBottomInset
            lp.gravity = Gravity.BOTTOM
            if (clp != null) {
                clp.width = ViewGroup.LayoutParams.MATCH_PARENT
                clp.height = Math.round(84 * density)
                clp.setMargins(
                    Math.round(10 * density), Math.round(2 * density),
                    Math.round(10 * density), Math.round(4 * density),
                )
                capsule.layoutParams = clp
            }
        }
        box.layoutParams = lp
        if (box.visibility != View.VISIBLE) box.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        cancelBackAnim()
        updater?.dispose()
        updater = null
        themeListener?.let { ThemeRuntime.unregister(it) }
        themeListener = null
        super.onDestroy()
    }

    /** 统一的 tab 切换入口：Compose 底栏 / 点击胶囊 / 返回手势都走这里。 */
    private fun selectTab(i: Int) {
        val target = i.coerceIn(0, 3)
        if (tabState.intValue != target) {
            tabState.intValue = target
            val capsule = dock
            val compose = composeView
            if (capsule != null && compose != null) {
                capsule.setSelected(target, true)
                compose.post { capsule.refreshBackdrop() }
            }
        }
        if (target == 0) {
            cancelBackAnim()
            backActive = false
            backState.dragging = false
        }
        syncBackGesture()
    }

    // ---------- 预测性返回（Android 13+ / 跟手动画 Android 14+） ----------

    /**
     * 只有不在首页时才接管返回（返回 = 回首页）。回到首页就注销，让系统做
     * 标准的退出动画（back-to-home），自己不掺和。
     */
    private fun syncBackGesture() {
        val want = tabState.intValue != 0 && !isFinishing && !isDestroyed
        legacyBack?.isEnabled = want
        if (!BackGestures.supported()) return
        try {
            if (want && backToken == null) {
                backToken = BackGestures.install(this, TabBackHandler(this))
            } else if (!want && backToken != null) {
                BackGestures.uninstall(this, backToken)
                backToken = null
                cancelBackAnim()
                backActive = false
                backState.dragging = false
            }
        } catch (_: Throwable) {
        }
    }

    private fun backStart() {
        if (tabState.intValue == 0) return
        cancelBackAnim()
        backFromX = backState.position
        backState.dragging = true
        backActive = true
        dock?.refreshBackdrop()
    }

    /**
     * 跟手：progress 0→1 表示「从当前页退到首页」的完成度。
     * 整条页面带按比例往回走（与旧版 PageDeck 一致：backFromX * (1 - progress)），
     * 课表 / 成绩会依次掠过屏幕，不缩放、不淡出。
     */
    private fun backProgress(p: Float) {
        if (!backActive) return
        backState.position = backFromX * (1f - Math.max(0f, Math.min(1f, p)))
        // 跟手滑动时页面位置每帧都在变：底栏玻璃实时重采（与切页动画同一套）
        dock?.refreshBackdrop()
    }

    private fun backCommit() {
        if (!backActive) {
            selectTab(0)
            return
        }
        backActive = false
        cancelBackAnim()
        // 松手后从当前位置继续滑到首页（复用切页动画：时长按剩余距离算、DecelerateInterpolator(1.1f)）
        backState.dragging = false
        selectTab(0)
    }

    private fun backCancel() {
        if (!backActive) return
        backActive = false
        val from = backState.position
        val target = backFromX
        if (Math.abs(from - target) <= 0.001f) {
            backState.position = target
            backState.dragging = false
            return
        }
        cancelBackAnim()
        val v = ValueAnimator.ofFloat(from, target)
        v.duration = 200L
        v.interpolator = DecelerateInterpolator(1.1f)
        v.addUpdateListener { a ->
            backState.position = a.animatedValue as Float
            dock?.refreshBackdrop()
        }
        backAnim = v
        v.start()
        // 动画结束再放开 dragging，让页面带回到手势开始时的槽位（旧版 PageDeck.animateTo）
        composeView?.postDelayed({
            if (backAnim === v) {
                backAnim = null
                backState.dragging = false
                dock?.refreshBackdrop()
            }
        }, 210L)
    }

    private fun cancelBackAnim() {
        val v = backAnim
        backAnim = null
        if (v != null) {
            v.removeAllUpdateListeners()
            v.cancel()
        }
    }

    private class TabBackHandler(private val host: CouiMainActivity) : BackGestures.Handler {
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
}
