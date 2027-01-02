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
    /** 快捷方式冷启动直达二级页：主界面先隐藏构建垫在下面，二级页关闭返回时再显示。 */
    private var shortcutBackstack = false
    private var shortcutPaused = false
    private var rootView: View? = null
    private var backAnim: ValueAnimator? = null
    /** 返回手势开始前页面带的位置（取消时滑回这里，与旧版 PageDeck backFromX 一致）。 */
    private var backFromX = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeRuntime.init(this)
        com.tstc.zstangshi.ui.WallpaperTheme.register(applicationContext)
        if (ThemeRuntime.paletteKey() == ThemeColors.WALLPAPER) {
            com.tstc.zstangshi.ui.WallpaperTheme.refresh(this)
        }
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

        // 桌面快捷方式直达二级页（实时公交 / 校园卡 / 学分绩点）：主界面仍在任务栈里垫底，
        // 但先隐藏构建；目标页直接落位盖在上面，返回时再露出主界面（返回 = 上一级首页）。
        val coldShortcutPage = if (savedInstanceState == null) secondaryShortcutIntent(intent) else null
        if (coldShortcutPage != null) shortcutBackstack = true

        // 直达页签（桌面快捷方式 / 小组件 / 成绩通知）：作为首帧初始落点，
        // 首屏直接画目标页，不经过首页，也不播横向切页动画。
        val directTab = directTabOf(intent)
        if (directTab != null) {
            tabState.intValue = directTab
            backState.position = directTab.toFloat()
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
        // 首帧直达目标页签时，底栏选中态一开始就落在目标位置，避免从首页图标滑过去
        if (directTab != null) capsule.setSelected(directTab, false)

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
        rootView = root
        if (shortcutBackstack) {
            // 目标二级页马上盖上来：主界面先全透明，避免进入瞬间先闪一下首页
            root.alpha = 0f
            try {
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            } catch (_: Throwable) {
            }
        }
        setContentView(root)

        // 说明：冷启动的快捷方式 / 深链已在上面按「初始落点」处理（首帧即目标页）；
        // 这里不再调用 handleOpenIntent，否则会触发一次首页→目标页的切页动画。
        // onNewIntent（App 已在运行时再点快捷方式）仍走 handleOpenIntent。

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
        // 冷启动直达页签时首帧就落在非首页，需要立刻挂上返回=回首页的处理
        syncBackGesture()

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

        // 主界面在下面构建好后，再把快捷方式目标二级页直接盖上来（不结束自己，保留返回的上一级）
        if (coldShortcutPage != null) {
            startActivity(coldShortcutPage)
            overridePendingTransition(0, 0)
        }
    }

    override fun onPause() {
        super.onPause()
        if (shortcutBackstack) {
            shortcutPaused = true
            // 等目标页盖稳后再把底下的主界面显出来：进入时不闪首页，返回滑出时底下已经是首页
            rootView?.postDelayed({ if (shortcutPaused) rootView?.alpha = 1f }, 120L)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从快捷方式直达的二级页返回：主界面已在下面构建好，直接显示（上一级 = 首页）
        if (shortcutBackstack && shortcutPaused) {
            shortcutBackstack = false
            shortcutPaused = false
            rootView?.alpha = 1f
        }
        // 课表设置页 / 导入 / 推荐课表改过课表：通知页面数据版本 +1 重读
        if (TimetableMerge.consumeDirty()) appState?.bumpData()
        if (!store.legalAccepted()) return
        // 无论从哪个入口回到主界面，只要还没开始登录就补一次后台自动登录
        JwSession.ensureBackground(applicationContext, store)
        // 后台自动登录完成后，用户原本想点的教务功能（如「同步课表」）在这里接着执行
        JwSession.runPending()
        composeView?.postDelayed({ dock?.refreshBackdrop() }, 64L)
    }

    /** 已在任务栈顶时（SINGLE_TOP 命中）也处理直达页签。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenIntent(intent)
    }

    /** 解析启动 Intent 里的直达页签（快捷方式 action / zsts.open_tab extra），无则 null。 */
    private fun directTabOf(intent: Intent?): Int? {
        if (intent == null) return null
        when (intent.action) {
            "${SHORTCUT_ACTION_PREFIX}TIMETABLE" -> return 1
            "${SHORTCUT_ACTION_PREFIX}GRADES" -> return 2
        }
        val tab = intent.getIntExtra("zsts.open_tab", -1)
            .takeIf { it != -1 }
            ?: intent.getStringExtra("zsts.open_tab")?.toIntOrNull()
            ?: -1
        return tab.takeIf { it in 1..3 }
    }

    /**
     * 冷启动时把快捷方式指向的二级页构造出来（尚未启动）。
     * 目标页会跳过卡片滑入动画（EXTRA_SHORTCUT_COLD），直接落位；主界面保留在任务栈里作为上一级。
     */
    private fun secondaryShortcutIntent(intent: Intent?): Intent? {
        val target = when (intent?.action) {
            "${SHORTCUT_ACTION_PREFIX}BUS" -> Intent(this, com.tstc.zstangshi.BusActivity::class.java)
            "${SHORTCUT_ACTION_PREFIX}CAMPUS" -> Intent(this, com.tstc.zstangshi.CampusCardActivity::class.java)
            "${SHORTCUT_ACTION_PREFIX}GPA" -> Intent(this, CouiGpaActivity::class.java)
            else -> return null
        }
        target.putExtra(EXTRA_SHORTCUT_COLD, true)
        return target
    }

    /** 解析深链入口：桌面长按快捷方式走 action，小组件 / 成绩通知走 zsts.open_tab extra。 */
    private fun handleOpenIntent(intent: Intent?) {
        if (intent == null || !store.legalAccepted()) return
        // ── 桌面长按快捷方式（res/xml/shortcuts.xml，action 区分落点）──
        when (intent.action) {
            "${SHORTCUT_ACTION_PREFIX}TIMETABLE" -> {
                selectTab(1, fromDeepLink = true)
                return
            }
            "${SHORTCUT_ACTION_PREFIX}GRADES" -> {
                selectTab(2, fromDeepLink = true)
                return
            }
            "${SHORTCUT_ACTION_PREFIX}BUS" -> {
                startActivity(Intent(this, com.tstc.zstangshi.BusActivity::class.java))
                return
            }
            "${SHORTCUT_ACTION_PREFIX}CAMPUS" -> {
                startActivity(Intent(this, com.tstc.zstangshi.CampusCardActivity::class.java))
                return
            }
            "${SHORTCUT_ACTION_PREFIX}GPA" -> {
                CouiGpaActivity.open(this)
                return
            }
        }
        // ── 小组件 / 成绩通知：直达页签 1=课表 2=成绩（超出范围则保持首页）──
        val tab = intent.getIntExtra("zsts.open_tab", -1)
            .takeIf { it != -1 }
            ?: intent.getStringExtra("zsts.open_tab")?.toIntOrNull()
            ?: -1
        if (tab in 1..3) selectTab(tab, fromDeepLink = true)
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
    private fun selectTab(i: Int, fromDeepLink: Boolean = false) {
        val target = i.coerceIn(0, 3)
        // 深链直达页签：不做横向滑页动画，直接把页面带落到目标槽位（与冷启动首帧直达一致）
        if (fromDeepLink && target != 0) {
            cancelBackAnim()
            backState.dragging = false
            backState.position = target.toFloat()
        }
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

/** 桌面长按快捷方式的 action 前缀（与 res/xml/shortcuts.xml 保持一致，后缀直接拼接）。 */
private const val SHORTCUT_ACTION_PREFIX = "com.tstc.zstangshi.action.SHORTCUT_"

/** 快捷方式冷启动直达二级页：目标页跳过圆角卡片滑入动画，直接落位。 */
internal const val EXTRA_SHORTCUT_COLD = "zsts.shortcut_cold"
