package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.ui.PageSlide
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * COUI 版「自主选课」页（独立 Activity，带返回顶栏，不显示底栏）。
 *
 * 数据口径沿用旧版 FeatureActivity 的 T_SELECTION：
 * - JwApi.selection() → Data { ok, headline, note, rows }
 * - rows 里是已选课程 / 选课结果，一行一条（title=课程名，sub=说明）
 * - 整页走 PageSlide 圆角卡片进出场，返回手势跟手右移（与其它 COUI 二级页一致）
 */
class CouiSelectionActivity : ComponentActivity() {
    private var slide: PageSlide? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        setContent {
            CouiZstsTheme(state) {
                CouiHost { CouiSelectionScreen(onBack = { closePage() }) }
            }
        }
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        s.enter()
        s.attachBack()
    }

    override fun onResume() {
        super.onResume()
        // 从登录页返回：会话已就绪就继续执行挂起的数据加载
        JwSession.runPending()
    }

    override fun onDestroy() {
        slide?.detachBack()
        slide = null
        super.onDestroy()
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
            host.startActivity(Intent(host, CouiSelectionActivity::class.java))
        }
    }
}

/** COUI 自主选课页：顶栏大字 + 概览 + 课程列表。 */
@Composable
private fun CouiSelectionScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val store = remember { Store(ctx.applicationContext) }
    val controller = remember(host, store) {
        CouiJwFeatureController(host, store, LegacyKeys.T_SELECTION)
    }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    LaunchedEffect(Unit) { if (!SELECTION_DEMO) controller.onShown(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (!SELECTION_DEMO) controller.onResume() }

    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { scrollState.maxValue > 0 })
    val overscroll = rememberCouiOverscrollEffect()
    val data = if (SELECTION_DEMO) remember { demoSelectionData() } else controller.data
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }

    // 选课 / 退选动作：调 JwApi 的提交接口，成功后刷新列表
    fun runAction(block: () -> String) {
        if (busy) return
        busy = true
        toast = ""
        Thread({
            val msg = try {
                block()
            } catch (e: Exception) {
                "操作失败：" + (e.message ?: "未知错误")
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false
                if (msg.isEmpty()) {
                    toast = "操作成功"
                    controller.refresh()
                } else {
                    toast = msg
                }
            }
        }, "coui-sel-action").start()
    }

    fun onPick(d: com.tstc.zstangshi.jw.JwApi.Data, p: com.tstc.zstangshi.jw.JwApi.Data.PoolRow) {
        val api = com.tstc.zstangshi.jw.JwApi(store)
        runAction { api.selectCourseMessage(d, p) }
    }

    fun onDrop(d: com.tstc.zstangshi.jw.JwApi.Data, c: com.tstc.zstangshi.jw.JwApi.Data.ChosenRow) {
        val api = com.tstc.zstangshi.jw.JwApi(store)
        runAction { api.dropCourseMessage(d, c) }
    }

    fun onDropFromPool(d: com.tstc.zstangshi.jw.JwApi.Data, p: com.tstc.zstangshi.jw.JwApi.Data.PoolRow) {
        // 课池行没有 jxb_id 对应的已选明细时，按 kch_id 找已选行再退
        val c = d.chosen.firstOrNull { it.kch_id == p.kch_id && it.jxb_id.isNotEmpty() }
            ?: d.chosen.firstOrNull { it.kcmc == p.kcmc }
        if (c == null) {
            toast = "找不到这条已选记录，请刷新后重试"
            return
        }
        val api = com.tstc.zstangshi.jw.JwApi(store)
        runAction { api.dropCourseMessage(d, c) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "自主选课",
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
        // 下拉刷新：顶栏未展开时下拉先交给折叠顶栏行为展开标题，完全展开后才开始下拉刷新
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
                SelectionStateGroup(
                    message = err,
                    summary = if (controller.needLogin) "先到登录页登录教务，登录成功后会自动继续读取"
                    else "检查网络后再试一次，或稍后在教务系统网页查看",
                    actionText = if (controller.needLogin) "去登录教务" else "重新读取",
                    onAction = { controller.refresh() },
                )
                return@Column
            }
            if (data == null) {
                SelectionStateGroup(
                    message = "正在读取选课信息…",
                    summary = "首次读取或刷新时会从教务拉取最新数据，之后直接读本地缓存",
                    actionText = null,
                    onAction = null,
                )
                return@Column
            }

            // ── 概览：headline + note（与旧版 headCard 同口径） ──
            Group {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = data.headline.ifEmpty { "自主选课" },
                        kind = CouiTextKind.GroupTitle,
                        color = scheme.onSurface,
                    )
                    if (data.note.isNotEmpty()) {
                        Text(
                            text = data.note,
                            kind = CouiTextKind.GroupFooter,
                            color = muted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            // ── 操作结果提示 ──
            if (toast.isNotEmpty() || busy) {
                Text(
                    text = if (busy) "正在提交…" else toast,
                    kind = CouiTextKind.GroupFooter,
                    color = if (toast == "操作成功") scheme.accent else muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
            }

            // ── 两个视图切换：已选课程 / 全部课程（课池） ──
            // 已选：data.chosen；全部：data.pool
            if (data.pool.isNotEmpty() || data.chosen.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TabChip(
                        label = "已选课程 · ${data.chosen.size}",
                        selected = tab == 0,
                        onClick = { tab = 0 },
                    )
                    TabChip(
                        label = "全部课程 · ${data.pool.size}",
                        selected = tab == 1,
                        onClick = { tab = 1 },
                    )
                }
            }

            // ── 已选课程列表 ──
            if (tab == 0) {
                if (data.chosen.isEmpty()) {
                    SelectionStateGroup(
                        message = "还没有选课",
                        summary = "切到「全部课程」看看有哪些课可以选",
                        actionText = null,
                        onAction = null,
                    )
                } else {
                    Group(title = "已选课程 · ${data.chosen.size} 门") {
                        data.chosen.forEachIndexed { index, c ->
                            if (index > 0) Divider()
                            Item(
                                title = { Text(text = c.kcmc, kind = CouiTextKind.ItemTitle) },
                                summary = {
                                    val bits = listOfNotNull(
                                        c.jsxm.takeIf { it.isNotEmpty() },
                                        c.sksj.takeIf { it.isNotEmpty() },
                                        c.xf.takeIf { it.isNotEmpty() }?.let { "学分 $it" },
                                    )
                                    if (bits.isNotEmpty()) {
                                        Text(
                                            text = bits.joinToString(" · "),
                                            kind = CouiTextKind.ItemSummary,
                                            color = muted,
                                        )
                                    }
                                },
                                trailing = {
                                    if (c.jxb_id.isNotEmpty()) {
                                        TextButton(
                                            text = "退选",
                                            onClick = { onDrop(data, c) },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                // ── 全部课程（课池）列表 ──
                if (data.pool.isEmpty()) {
                    SelectionStateGroup(
                        message = "没有可选课程",
                        summary = if (data.note.isNotEmpty()) data.note else "可能不在选课时间窗，或尚未开放",
                        actionText = null,
                        onAction = null,
                    )
                } else {
                    Group(title = "全部课程 · ${data.pool.size} 门") {
                        data.pool.forEachIndexed { index, p ->
                            if (index > 0) Divider()
                            Item(
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = p.kcmc,
                                            kind = CouiTextKind.ItemTitle,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (p.picked) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "已选",
                                                kind = CouiTextKind.GroupFooter,
                                                color = scheme.accent,
                                            )
                                        }
                                    }
                                },
                                summary = {
                                    val bits = listOfNotNull(
                                        p.jsxm.takeIf { it.isNotEmpty() },
                                        p.sksj.takeIf { it.isNotEmpty() },
                                        p.jxdd.takeIf { it.isNotEmpty() },
                                        p.jxbrl.takeIf { it.isNotEmpty() }?.let { "容量 $it" },
                                    )
                                    if (bits.isNotEmpty()) {
                                        Text(
                                            text = bits.joinToString(" · "),
                                            kind = CouiTextKind.ItemSummary,
                                            color = muted,
                                        )
                                    }
                                },
                                trailing = {
                                    if (p.picked) {
                                        TextButton(
                                            text = "退选",
                                            onClick = { onDropFromPool(data, p) },
                                        )
                                    } else {
                                        TextButton(
                                            text = "选课",
                                            onClick = { onPick(data, p) },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // ── 数据时间 ──
            val at = data.at.takeIf { it > 0 } ?: store.featureAt(LegacyKeys.T_SELECTION)
            if (at > 0) {
                Text(
                    text = "更新于 " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(at)),
                    kind = CouiTextKind.GroupFooter,
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                )
            }
            }
        }
    }
}

/** 空态 / 加载中 / 错误态卡片（与成绩页 StateGroup 同一套圆角卡片样式）。 */
@Composable
private fun SelectionStateGroup(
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
 * 演示开关：true 时用本地假数据渲染「有选课」的页面，便于看视觉效果。
 * 交付前改回 false（或删掉本段）。
 */
private const val SELECTION_DEMO = false

/** 演示数据：模拟一次选课开放、有可选课程的状态。 */
private fun demoSelectionData(): com.tstc.zstangshi.jw.JwApi.Data {
    val d = com.tstc.zstangshi.jw.JwApi.Data()
    d.ok = true
    d.headline = "2025-2026 学年 第 1 学期"
    d.note = "已选 2 门 · 课池 4 门 · 点课程行可选 / 退选"
    d.at = System.currentTimeMillis()
    d.xkkz_id = "demo"
    d.kklxdm = "01"
    d.xklc = "1"
    d.xkxnm = "2025"
    d.xkxqm = "16"

    // 已选
    fun chosen(kcmc: String, kch: String, jxb: String, js: String, sj: String, xf: String) {
        val c = com.tstc.zstangshi.jw.JwApi.Data.ChosenRow()
        c.kcmc = kcmc; c.kch_id = kch; c.jxb_id = jxb; c.jsxm = js; c.sksj = sj; c.xf = xf
        d.chosen.add(c)
    }
    chosen("计算机应用基础", "K001", "JXB001", "李老师", "周一 1-2 节 · 教1-101", "2.0")
    chosen("中国近现代史纲要", "K002", "JXB002", "王老师", "周二 3-4 节 · 教2-203", "3.0")

    // 课池（全部课程）
    fun pool(kcmc: String, kch: String, jxb: String, js: String, sj: String, dd: String, cap: String, picked: Boolean) {
        val p = com.tstc.zstangshi.jw.JwApi.Data.PoolRow()
        p.kcmc = kcmc; p.kch_id = kch; p.jxb_id = jxb; p.jsxm = js; p.sksj = sj; p.jxdd = dd
        p.jxbrl = cap; p.picked = picked; p.cxbj = "0"; p.sxbj = "0"; p.xxkbj = "0"; p.qz = "1"
        d.pool.add(p)
    }
    pool("大学英语（三）", "K003", "JXB003", "张老师", "周三 5-6 节 · 教3-305", "3-1", "40", false)
    pool("计算机应用基础", "K001", "JXB001", "李老师", "周一 1-2 节 · 教1-101", "2-1", "60", true)
    pool("中国近现代史纲要", "K002", "JXB002", "王老师", "周二 3-4 节 · 教2-203", "2-1", "60", true)
    pool("创新创业实践", "K004", "JXB004", "赵老师", "周四 7-8 节 · 创1-201", "3-1", "20", false)
    return d
}
/** 选课页的 tab 切换胶囊（已选 / 全部）。 */
@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    Text(
        text = label,
        kind = CouiTextKind.ItemTitle,
        color = if (selected) scheme.onAccent else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) scheme.accent else scheme.outlineVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** 行内文字按钮（选课 / 退选）。 */
@Composable
private fun TextButton(text: String, onClick: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    Text(
        text = text,
        kind = CouiTextKind.Button,
        color = scheme.accent,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}