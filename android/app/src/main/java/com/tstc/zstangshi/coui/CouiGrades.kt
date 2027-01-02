package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.jw.JwApi
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.PageSlide
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

/**
 * 成绩 / 学分绩点的数据控制器：沿用旧版 GradesPage / FeatureActivity 的口径。
 *
 * - 进页先读本地快照（store.feature(type)），秒开不联网；
 * - 快照缺失或早于本次登录时间才后台拉取，成功后落盘；
 * - 教务会话未就绪时走 JwSession：后台正在登录就静默轮询等待，否则拉起登录页，
 *   登录成功返回后 pending 动作自动继续加载；
 * - force=true 只由「刷新」按钮触发，才会真的重新打教务接口。
 */
internal class CouiJwFeatureController(
    private val activity: Activity?,
    private val store: Store,
    val type: String,
) {
    var data by mutableStateOf<JwApi.Data?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var needLogin by mutableStateOf(false)
        private set
    /** 下拉刷新进行中（驱动下拉指示器；顶部刷新按钮 / 自动加载不进入此状态）。 */
    var pulling by mutableStateOf(false)
        private set

    private var started = false
    private var awaitingLogin = false
    private var disposed = false
    /** 当前这次加载结束后是否还要再强制拉一次（加载中用户又下拉刷新）。 */
    private var refreshAfterLoad = false
    /** 正在等待后台自动登录：登录完成后是否用 force 拉数据。 */
    private var waitingForce = false
    private val main = Handler(Looper.getMainLooper())
    private val loginPoll = Runnable { pollLogin() }

    init {
        readCache()
    }

    private fun readCache() {
        if (data != null) return
        val cached = store.feature(type)
        if (cached.isNotEmpty()) {
            val d = JwApi.Data.fromJson(cached)
            if (d.ok) data = d
        }
    }

    /** 页面第一次可见 / 再次切回本页时调用。 */
    fun onShown(userTap: Boolean = true) {
        if (disposed) return
        started = true
        readCache()
        val cachedMissing = data == null
        val stale = store.featureAt(type) < store.loginAt()
        if (!loading && (cachedMissing || stale) && (userTap || JwSession.isLoggingIn() || JwSession.canAutoLogin(store))) {
            load(false)
        }
    }

    /** 顶部「刷新」/ 错误重试：强制重新拉一次最新数据。 */
    fun refresh() {
        load(true)
    }

    /**
     * 页面下拉刷新：强制重新拉取，并让下拉指示器一直保持到本轮（含后台自动登录与取数）真正结束。
     * 若此刻已有加载在跑，不丢弃这次刷新：标记本轮结束后立刻再强制拉一次。
     */
    fun pullRefresh() {
        if (disposed) return
        pulling = true
        if (loading) {
            refreshAfterLoad = true
            return
        }
        load(true)
    }

    /** 从登录页返回（未登录成功直接返回）时给回可重试提示。 */
    fun onResume() {
        if (disposed || !started) return
        if (awaitingLogin) {
            awaitingLogin = false
            loading = false
            pulling = false
            if (!JwSession.isReady() && !JwSession.isLoggingIn() && data == null) {
                error = when (type) {
                LegacyKeys.T_GPA -> "登录教务后才能查看学分绩点"
                LegacyKeys.T_SELECTION -> "登录教务后才能查看选课"
                else -> "登录教务后才能查看成绩"
            }
                needLogin = true
            }
        }
        // 从「我的」登录回来后，若之前因未登录停在提示页且现在会话已就绪，自动继续读取
        if (JwSession.isReady() && data == null && !loading && needLogin && !awaitingLogin) {
            load(false)
        }
    }

    private fun load(force: Boolean) {
        if (disposed) return
        val act = activity
        if (act == null) {
            loading = false
            pulling = false
            return
        }
        if (!JwSession.isReady()) {
            // 开了自动登录：不跳登录页，就在本轮刷新/加载里后台登录，登录完成后自动继续取数。
            if (JwSession.ensureAutoLogin(act.applicationContext, store)) {
                waitingForce = waitingForce || force
                loading = true
                error = null
                needLogin = false
                awaitingLogin = false
                main.removeCallbacks(loginPoll)
                main.postDelayed(loginPoll, 150L)
                return
            }
            // 未开启自动登录（或没有账号密码）：维持原手动登录流程
            if (JwSession.isLoggingIn() && !force) {
                waitingForce = false
                loading = true
                error = null
                needLogin = false
                main.removeCallbacks(loginPoll)
                main.postDelayed(loginPoll, 150L)
                return
            }
            awaitingLogin = true
            loading = true
            error = null
            needLogin = false
            JwSession.request(act, Runnable {
                awaitingLogin = false
                loading = false
                load(force)
            })
            return
        }
        if (loading) {
            if (force) refreshAfterLoad = true
            return
        }
        loading = true
        error = null
        needLogin = false
        Thread({
            val api = JwApi(store)
            var d: JwApi.Data? = null
            var err = ""
            if (store.user().isEmpty() || store.pass().isEmpty()) {
                err = "还没有登录教务，请先到「我的」登录"
            } else if (!api.login(store.user(), store.pass())) {
                err = api.loginMessage().ifEmpty { "登录教务失败" }
            } else {
                d = when (type) {
                    LegacyKeys.T_GPA -> api.gpa()
                    LegacyKeys.T_SELECTION -> api.selection()
                    else -> api.grades(force)
                }
            }
            val res = d
            if (res != null && res.ok) {
                val json = res.toJson()
                if (json.isNotEmpty()) store.saveFeature(type, json)
            }
            val msg = when {
                err.isNotEmpty() -> err
                res == null || !res.ok -> res?.message?.takeIf { it.isNotEmpty() }
                    ?: (when (type) {
                        LegacyKeys.T_GPA -> "学分绩点读取失败"
                        LegacyKeys.T_SELECTION -> "选课读取失败"
                        else -> "成绩读取失败"
                    })
                else -> ""
            }
            main.post {
                if (disposed) return@post
                loading = false
                if (res != null && res.ok) {
                    data = res
                    error = null
                    needLogin = false
                } else {
                    error = msg
                    needLogin = err.contains("登录")
                }
                if (refreshAfterLoad) {
                    // 加载期间用户下拉过：接着再强制拉一次，指示器保持到这一轮结束
                    refreshAfterLoad = false
                    load(true)
                } else {
                    pulling = false
                }
            }
        }, "coui-jw-$type").start()
    }

    /** 后台自动登录进行中：静默轮询等待（期间保持加载/刷新态），登录结束再继续读取。 */
    private fun pollLogin() {
        if (disposed) return
        if (JwSession.isReady()) {
            loading = false
            val force = waitingForce
            waitingForce = false
            load(force)
        } else if (JwSession.isLoggingIn()) {
            main.postDelayed(loginPoll, 150L)
        } else {
            loading = false
            pulling = false
            waitingForce = false
            refreshAfterLoad = false
            error = JwSession.message.takeIf { it.isNotEmpty() } ?: when (type) {
                LegacyKeys.T_GPA -> "学分绩点读取失败"
                LegacyKeys.T_SELECTION -> "选课读取失败"
                else -> "成绩读取失败"
            }
            needLogin = true
        }
    }

    fun dispose() {
        disposed = true
        main.removeCallbacks(loginPoll)
    }
}

private fun formatUpdatedAt(at: Long): String =
    if (at > 0) SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(at)) else "刚刚"

/** COUI 成绩页（底栏第 3 个 tab）：大标题折叠顶栏 + 课程搜索 + 成绩概览 / 学期筛选 / 课程成绩列表。 */
@Composable
internal fun CouiGradesScreen(
    active: Boolean,
    onContentScroll: () -> Unit,
) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val store = remember { Store(ctx.applicationContext) }
    val controller = remember(host, store) {
        CouiJwFeatureController(host, store, LegacyKeys.T_GRADES)
    }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    LaunchedEffect(active) { if (active) controller.onShown(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (active) controller.onResume() }

    val data = controller.data
    val semesterOptions = remember(data) {
        val uniq = ArrayList<String>()
        if (data != null) {
            for (r in data.rows) {
                if (r.tag.isNotEmpty() && !uniq.contains(r.tag)) uniq.add(r.tag)
            }
        }
        Collections.sort(uniq)
        Collections.reverse(uniq) // 倒序：最新学期在最上面
        uniq.add(0, "全部学期")
        uniq
    }
    var semesterPicked by remember { mutableStateOf(0) }
    val picked = semesterPicked.coerceIn(0, (semesterOptions.size - 1).coerceAtLeast(0))
    var showSemesterDialog by remember { mutableStateOf(false) }

    // ── 课程搜索：参考项目常驻搜索胶囊；只按课程名匹配，范围为所有学期的本地数据 ──
    var searchExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchState = rememberCouiSearchBarState(searchExpanded)
    val keyword = query.trim()
    val searching = keyword.isNotEmpty()
    val searchBackdrop = rememberCouiBackdrop()
    BackHandler(enabled = searchExpanded) {
        searchExpanded = false
        query = ""
    }

    val density = LocalDensity.current
    val scrollState = rememberCouiScrollRefresh(onContentScroll)
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { scrollState.maxValue > 0 })

    CouiCollapsingScrollPage(
        title = "成绩",
        dark = dark,
        background = scheme.background,
        scrollState = scrollState,
        behavior = behavior,
        density = density,
        actions = {
            TopAppBarButton(
                onClick = { controller.refresh() },
                enabled = !controller.loading,
                text = true,
            ) {
                Text(text = if (controller.loading) "读取中" else "刷新", kind = CouiTextKind.Button)
            }
        },
        refreshing = controller.pulling,
        onRefresh = { controller.pullRefresh() },
        onContentScroll = onContentScroll,
    ) {
        val err = controller.error
        if (err != null) {
            StateGroup(
                message = err,
                summary = if (controller.needLogin) "先到登录页登录教务，登录成功后会自动继续读取"
                else "检查网络后再试一次，或稍后在教务系统网页查看",
                actionText = if (controller.needLogin) "去登录教务" else "重新读取",
                onAction = { controller.refresh() },
            )
            return@CouiCollapsingScrollPage
        }
        if (data == null) {
            StateGroup(
                message = "正在读取成绩…",
                summary = "首次读取或刷新时会从教务拉取最新数据，之后直接读本地缓存",
                actionText = null,
                onAction = null,
            )
            return@CouiCollapsingScrollPage
        }

        // ── 搜索框（COUI 常驻搜索胶囊）：垫一层只画页面底色的独立采样源，不采样搜索自身 ──
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .matchParentSize()
                    .couiBackdrop(searchBackdrop)
                    .background(scheme.background),
            )
            ProvideCouiBackdrop(searchBackdrop) {
                SearchBar(
                    state = searchState,
                    query = query,
                    onQueryChange = { query = it },
                    onExpandedChange = { expanded ->
                        searchExpanded = expanded
                        if (!expanded) query = ""
                    },
                    placeholder = "搜索课程名称",
                    cancelText = "取消",
                    clearDescription = "清除",
                    dark = dark,
                    themeTint = Color.Transparent,
                )
            }
        }

        if (!searching) {
            // ── 成绩概览 ──
            Group(title = "成绩概览") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(
                            text = data.headline,
                            style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = scheme.accent,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "课程",
                            kind = CouiTextKind.ItemSummary,
                            color = muted,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    val at = data.at.takeIf { it > 0 } ?: store.featureAt(LegacyKeys.T_GRADES)
                    Text(
                        text = "更新于 ${formatUpdatedAt(at)}",
                        kind = CouiTextKind.GroupFooter,
                        color = muted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            // ── 学期筛选（多学期才出现，纯本地过滤） ──
            if (semesterOptions.size > 2) {
                Group {
                    Item(
                        title = { Text(text = "学期", kind = CouiTextKind.ItemTitle) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = semesterOptions[picked],
                                    kind = CouiTextKind.ItemValue,
                                    color = muted,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
                            }
                        },
                        onClick = { showSemesterDialog = true },
                    )
                }
            }
        }

        // ── 课程成绩列表：搜索时跨所有学期只匹配课程名，否则按所选学期过滤 ──
        val rows = when {
            searching -> data.rows.filter { it.title.contains(keyword, ignoreCase = true) }
            picked > 0 -> data.rows.filter { it.tag == semesterOptions[picked] }
            else -> data.rows
        }
        if (searching && rows.isEmpty()) {
            StateGroup(
                message = "没有找到匹配的课程",
                summary = "只按课程名称搜索，范围为所有学期的本地成绩数据",
                actionText = null,
                onAction = null,
            )
        } else {
            Group(
                title = when {
                    searching -> "搜索结果 · ${rows.size} 门"
                    picked > 0 -> "课程成绩 · ${rows.size} 门"
                    else -> "课程成绩"
                },
            ) {
                rows.forEachIndexed { index, r ->
                    if (index > 0) Divider()
                    Item(
                        title = { Text(text = r.title, kind = CouiTextKind.ItemTitle) },
                        summary = if (r.sub.isNotEmpty()) {
                            {
                                Text(
                                    text = r.sub,
                                    kind = CouiTextKind.ItemSummary,
                                    color = muted,
                                )
                            }
                        } else null,
                        trailing = {
                            Column(horizontalAlignment = Alignment.End) {
                                BasicText(
                                    text = if (r.value.isEmpty()) "—" else r.value,
                                    style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.accent,
                                    ),
                                )
                                if (r.extra.isNotEmpty()) {
                                    Text(
                                        text = "绩点 ${r.extra}",
                                        kind = CouiTextKind.GroupFooter,
                                        color = muted,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    // ── 学期单选弹窗（COUI 标准单选：中性黑白底 + 模糊材质） ──
    SingleChoiceDialog(
        visible = showSemesterDialog,
        title = "选择学期",
        items = remember(semesterOptions) {
            semesterOptions.map { CouiSingleChoiceItem(it, it) }
        },
        selectedValue = semesterOptions.getOrNull(picked),
        onItemSelected = { value ->
            semesterPicked = semesterOptions.indexOf(value).coerceAtLeast(0)
            showSemesterDialog = false
        },
        onDismissRequest = { showSemesterDialog = false },
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        themeTint = Color.Transparent,
    )
}

/** 空态 / 加载中 / 错误态卡片（与页面分组同一套圆角卡片样式）。 */
@Composable
private fun StateGroup(
    message: String,
    summary: String?,
    actionText: String?,
    onAction: (() -> Unit)?,
) {
    val scheme = CouiTheme.colorScheme
    Group {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                kind = CouiTextKind.ItemTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!summary.isNullOrEmpty()) {
                Text(
                    text = summary,
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    text = actionText,
                    onClick = onAction,
                    style = CouiButtonStyle.Secondary,
                )
            }
        }
    }
}

/**
 * COUI 版学分绩点页（独立 Activity，带返回顶栏，不显示底栏）。
 * 整页走 PageSlide 圆角卡片进出场，返回手势跟手右移（与其它 COUI 二级页一致）。
 */
class CouiGpaActivity : ComponentActivity() {

    private var slide: PageSlide? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        setContent {
            CouiZstsTheme(state) {
                CouiHost { CouiGpaScreen(onBack = { closePage() }) }
            }
        }
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        if (intent.getBooleanExtra(EXTRA_SHORTCUT_COLD, false)) s.enterInstant() else s.enter()
        s.attachBack()
    }

    override fun onResume() {
        super.onResume()
        // 从登录页返回：会话已就绪就继续执行挂起的数据加载
        JwSession.runPending()
    }

    private fun currentScheme(state: CouiAppState): CouiColorScheme {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(state.paletteKey), state.isDark(night))
    }

    private fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    /** 系统返回（无预测性回调的旧系统 / 硬件返回键）走 PageSlide 的滑出动画。 */
    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    companion object {
        @JvmStatic
        fun open(host: Activity) {
            host.startActivity(android.content.Intent(host, CouiGpaActivity::class.java))
        }
    }
}

/** COUI 学分绩点页：大号 GPA 卡片 + 教务口径说明，顶栏缓存返回与刷新按钮。 */
@Composable
private fun CouiGpaScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val store = remember { Store(ctx.applicationContext) }
    val controller = remember(host, store) {
        CouiJwFeatureController(host, store, LegacyKeys.T_GPA)
    }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    LaunchedEffect(Unit) { controller.onShown(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { controller.onResume() }

    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { scrollState.maxValue > 0 })
    val overscroll = rememberCouiOverscrollEffect()
    val data = controller.data

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "学分绩点",
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TopAppBarButton(onClick = onBack) {
                        Icon(imageVector = CouiIcons.Filled.Back, contentDescription = "返回")
                    }
                },
                actions = {
                    TopAppBarButton(
                        onClick = { controller.refresh() },
                        enabled = !controller.loading,
                        text = true,
                    ) {
                        Text(text = if (controller.loading) "读取中" else "刷新", kind = CouiTextKind.Button)
                    }
                },
                scrollBehavior = behavior,
                dark = dark,
            )
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CouiPullRefreshBox(
            refreshing = controller.pulling,
            onRefresh = { controller.pullRefresh() },
            modifier = Modifier.fillMaxSize(),
            indicatorTop = { contentPadding.calculateTopPadding() },
            canPull = { behavior.state.collapsedFraction <= 0.001f },
        ) { m ->
        Column(
            modifier = m
                .fillMaxSize()
                .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                .padding(contentPadding)
                .consumeWindowInsets(innerPadding)
                .padding(bottom = 24.dp + navBottom),
        ) {
            val err = controller.error
            if (err != null) {
                StateGroup(
                    message = err,
                    summary = if (controller.needLogin) "先到登录页登录教务，登录成功后会自动继续读取"
                    else "检查网络后再试一次，或稍后在教务系统网页查看",
                    actionText = if (controller.needLogin) "去登录教务" else "重新读取",
                    onAction = { controller.refresh() },
                )
                return@Column
            }
            if (data == null) {
                StateGroup(
                    message = "正在读取学分绩点…",
                    summary = "首次读取或刷新时会从教务拉取最新数据，之后直接读本地缓存",
                    actionText = null,
                    onAction = null,
                )
                return@Column
            }

            // ── 大号 GPA 卡片 ──
            Group {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "平均学分绩点（GPA）",
                        kind = CouiTextKind.ItemSummary,
                        color = muted,
                    )
                    BasicText(
                        text = data.headline,
                        style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.accent,
                        ),
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                    )
                    if (data.note.isNotEmpty()) {
                        Text(
                            text = data.note,
                            kind = CouiTextKind.GroupFooter,
                            color = muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // ── 教务口径说明（接口随数据带回的 rows） ──
            if (data.rows.isNotEmpty()) {
                Group(title = "说明") {
                    data.rows.forEachIndexed { index, r ->
                        if (index > 0) Divider()
                        Item(
                            title = { Text(text = r.title, kind = CouiTextKind.ItemTitle) },
                            summary = if (r.sub.isNotEmpty() || r.value.isNotEmpty()) {
                                {
                                    Text(
                                        text = listOf(r.sub, r.value).filter { it.isNotEmpty() }.joinToString(" "),
                                        kind = CouiTextKind.ItemSummary,
                                        color = muted,
                                    )
                                }
                            } else null,
                        )
                    }
                }
            }

            val at = data.at.takeIf { it > 0 } ?: store.featureAt(LegacyKeys.T_GPA)
            Text(
                text = "更新于 ${formatUpdatedAt(at)}",
                kind = CouiTextKind.GroupFooter,
                color = muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
        }
        }
    }
}
