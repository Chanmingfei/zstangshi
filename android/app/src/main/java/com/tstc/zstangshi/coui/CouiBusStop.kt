package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabItem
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
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.BusActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.bus.BusClient
import com.tstc.zstangshi.bus.BusModels
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.PageSlide

/**
 * 实时公交 · 站点详情（COUI 版）。
 *
 * 原本 BusActivity 里的 STOP 模式整页重写为 COUI 页面：大标题折叠顶栏 + 返回 / 刷新 +
 * [CouiPullRefreshBox] 下拉刷新；站台切换用参考项目的 [ChipTabRow]（API 34+，低版本
 * 退回同风格胶囊行）；途经线路走 Group / Item 分组卡片；站点图标用 Lucide `bus`。
 * 业务口径与旧版一致：同站名下的多个物理站台各自独立查询、到站预测按统一口径补算、
 * 每 20 秒静默刷新。
 */
internal class CouiBusStopController(
    host: Activity,
    private val cityId: String,
    initialPhysicalId: String,
    private val namesakeId: String,
    private val stationId: String,
    private val lat: Double,
    private val lng: Double,
    initialName: String,
) {
    var physicalId by mutableStateOf(initialPhysicalId)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var disposed = false
    private var fetching = false
    /** 进场卡片动画是否已落位：未落位时网络照发，回包后的界面提交先排队。 */
    private var slideSettled = true
    private val deferredUi = ArrayDeque<() -> Unit>()
    private val openedAt = System.currentTimeMillis()

    var title by mutableStateOf(initialName)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var pulling by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var platforms by mutableStateOf<List<BusModels.Platform>>(emptyList())
        private set
    var arrivals by mutableStateOf<List<BusModels.Arrival>>(emptyList())
        private set

    /** 到站预测逐条回来时自增，触发列表原地重读同一个 Arrival 对象。 */
    var tick by mutableIntStateOf(0)
        private set

    private val autoTick: Runnable = Runnable {
        if (!disposed && !fetching && loaded) load(true)
        if (!disposed) main.postDelayed(autoTick, AUTO_MS)
    }

    /**
     * 进入页面就立即拉取（网络在后台线程）；回包后的界面提交会先暂存，等
     * [onSlideSettled] 在卡片滑入动画落位后统一执行 —— 动画期间不抢帧，也不拖慢加载。
     */
    fun onShown(awaitSlide: Boolean = false) {
        if (awaitSlide) slideSettled = false
        if (!loaded && !fetching) load(false)
    }

    /** 卡片滑入动画落位（或被返回手势打断）：把排队中的界面提交一次性落到界面。 */
    fun onSlideSettled() {
        slideSettled = true
        while (deferredUi.isNotEmpty()) deferredUi.removeFirst()()
    }

    /** 网络回包后的界面提交：动画未落位先排队，落位后执行。 */
    private fun commitUi(block: () -> Unit) {
        if (slideSettled) block() else deferredUi.addLast(block)
    }

    fun onResume() {
        main.removeCallbacks(autoTick)
        main.postDelayed(autoTick, AUTO_MS)
        if (!fetching && loaded && System.currentTimeMillis() - openedAt > 3000) load(true)
    }

    fun onPause() {
        main.removeCallbacks(autoTick)
    }

    fun refresh() {
        if (fetching) return
        load(loaded)
    }

    fun pullRefresh() {
        if (disposed) return
        pulling = true
        // 已有请求在跑：等它回来再收起（完成时统一清 pulling），不提前收起指示器
        if (fetching) return
        load(true)
    }

    fun pickPlatform(id: String) {
        if (id == physicalId) return
        physicalId = id
        error = null
        arrivals = emptyList()
        loaded = false
        loading = true
        load(false)
    }

    private fun load(silent: Boolean) {
        if (fetching || disposed) return
        fetching = true
        busy = true
        if (!silent) {
            loading = true
            error = null
        }
        val phys = physicalId
        Thread({
            var s: BusModels.Station? = null
            var err: String? = null
            try {
                s = BusClient.stopDetail(cityId, phys, namesakeId, stationId, lat, lng)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            val data = s
            val errMsg = err
            main.post {
                commitUi {
                    fetching = false
                    busy = false
                    pulling = false
                    loading = false
                    if (disposed) return@commitUi
                    if (errMsg != null) {
                        if (arrivals.isEmpty()) error = errMsg
                        return@commitUi
                    }
                    if (data == null) {
                        if (arrivals.isEmpty()) error = "加载失败，请稍后重试"
                        return@commitUi
                    }
                    mergePlatforms(data.platforms, phys)
                    if (title.isEmpty() && data.name.isNotEmpty()) title = data.name
                    error = null
                    loaded = true
                    if (data.arrivals.isEmpty()) {
                        arrivals = emptyList()
                        return@commitUi
                    }
                    arrivals = ArrayList(data.arrivals)
                    tick++
                    primeEta(ArrayList(data.arrivals))
                }
            }
        }, "coui-bus-stop").start()
    }

    private fun mergePlatforms(incoming: List<BusModels.Platform>, current: String) {
        val merged = ArrayList(platforms)
        for (p in incoming) {
            if (merged.none { it.id == p.id }) merged.add(p)
        }
        if (merged.none { it.id == current }) {
            merged.add(0, BusModels.Platform(current, ""))
        }
        platforms = merged
    }

    /** 到站预测统一走 BusClient.refreshEta，和首页 / 线路详情同一个口径。 */
    private fun primeEta(list: MutableList<BusModels.Arrival>) {
        if (list.isEmpty()) return
        for (a in list) if (a.orderInLine <= 0) a.pending = false
        if (lat <= 0 || lng <= 0) {
            tick++
            return
        }
        BusClient.refreshEta(cityId, list, lat, lng, Math.min(ETA_PER_PRIME, list.size), true) { a ->
            main.post { if (!disposed) tick++ }
        }
        tick++
    }

    fun dispose() {
        disposed = true
        main.removeCallbacks(autoTick)
    }

    companion object {
        private const val AUTO_MS = 20000L
        private const val ETA_PER_PRIME = 36
    }
}

/** COUI 版实时公交站点详情（独立 Activity，带返回顶栏，不显示底栏）。 */
class CouiBusStopActivity : ComponentActivity() {

    private var slide: PageSlide? = null
    private lateinit var controller: CouiBusStopController

    private var cityId = BusClient.DEFAULT_CITY_ID
    private var lat = 0.0
    private var lng = 0.0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val itt = intent
        cityId = itt.getStringExtra(EXTRA_CITY) ?: BusClient.DEFAULT_CITY_ID
        lat = itt.getDoubleExtra(EXTRA_LAT, 0.0)
        lng = itt.getDoubleExtra(EXTRA_LNG, 0.0)
        val state = CouiAppState(Store(applicationContext))
        controller = CouiBusStopController(
            host = this,
            cityId = cityId,
            initialPhysicalId = itt.getStringExtra(EXTRA_PHYSICAL) ?: "",
            namesakeId = itt.getStringExtra(EXTRA_NAMESAKE) ?: "",
            stationId = itt.getStringExtra(EXTRA_STATION) ?: "",
            lat = lat,
            lng = lng,
            initialName = itt.getStringExtra(EXTRA_NAME) ?: "",
        )
        setContent {
            CouiZstsTheme(state) {
                CouiHost {
                    CouiBusStopScreen(
                        c = controller,
                        onBack = { closePage() },
                        onOpenLine = { a ->
                            BusActivity.openLine(
                                this, cityId, a.lineId, a.lineName, a.direction,
                                a.orderInLine, a.stopId, lat, lng,
                            )
                        },
                    )
                }
            }
        }
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        // 立刻开始拉取；回包后的界面提交等卡片滑入动画落位再执行，动画不卡、数据也不迟到
        controller.onShown(awaitSlide = true)
        s.enter {
            if (!isFinishing && !isDestroyed) controller.onSlideSettled()
        }
        s.attachBack()
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }

    override fun onPause() {
        controller.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        controller.dispose()
        super.onDestroy()
    }

    private fun currentScheme(state: CouiAppState): com.itos.coui.theme.CouiColorScheme {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(state.paletteKey), state.isDark(night))
    }

    private fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    companion object {
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PHYSICAL = "physical_id"
        private const val EXTRA_NAMESAKE = "namesake_id"
        private const val EXTRA_STATION = "station_id"
        private const val EXTRA_CITY = "city_id"
        private const val EXTRA_LAT = "lat"
        private const val EXTRA_LNG = "lng"

        @JvmStatic
        fun open(host: Activity, s: BusModels.Station, cityId: String, lat: Double, lng: Double) {
            host.startActivity(
                Intent(host, CouiBusStopActivity::class.java)
                    .putExtra(EXTRA_NAME, s.name)
                    .putExtra(EXTRA_PHYSICAL, s.physicalId)
                    .putExtra(EXTRA_NAMESAKE, s.namesakeId)
                    .putExtra(EXTRA_STATION, s.id)
                    .putExtra(EXTRA_CITY, cityId)
                    .putExtra(EXTRA_LAT, lat)
                    .putExtra(EXTRA_LNG, lng)
            )
        }
    }
}

@Composable
private fun CouiBusStopScreen(
    c: CouiBusStopController,
    onBack: () -> Unit,
    onOpenLine: (BusModels.Arrival) -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant

    val scrollState = rememberScrollState()
    val overscroll = rememberCouiOverscrollEffect()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = {
                    BasicText(
                        text = c.title.ifEmpty { "站点详情" },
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
                    TopAppBarButton(onClick = { c.refresh() }, enabled = !c.busy, text = true) {
                        Text(text = if (c.busy) "刷新中" else "刷新", kind = CouiTextKind.Button)
                    }
                },
                dark = dark,
            )
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CouiPullRefreshBox(
            refreshing = c.pulling,
            onRefresh = { c.pullRefresh() },
            modifier = Modifier.fillMaxSize(),
            indicatorTop = { innerPadding.calculateTopPadding() },
            canPull = { true },
        ) { m ->
            Column(
                modifier = m
                    .fillMaxSize()
                    .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(bottom = 24.dp + navBottom),
            ) {
                // 订阅到站预测更新：Arrival 是普通对象，靠 tick 触发整块重读
                c.tick
                val err = c.error
                if (err != null) {
                    BusStateGroup(
                        message = err,
                        summary = "检查网络后再试一次",
                        actionText = "重新加载",
                        onAction = { c.refresh() },
                    )
                } else if (c.loading && c.arrivals.isEmpty()) {
                    BusStateGroup(
                        message = "正在读取到站信息…",
                        summary = "正在获取该站点的途经线路与实时到站",
                    )
                } else if (c.loaded && c.arrivals.isEmpty()) {
                    BusStateGroup(
                        message = "这个站点暂时没有实时数据",
                        summary = "可能已停用或未接入实时调度",
                        actionText = "刷新",
                        onAction = { c.refresh() },
                    )
                } else {
                    StopHeader(c)
                    if (c.platforms.size > 1) BusPlatformTabs(c)
                    Group(title = "途经 ${c.arrivals.size} 条线路") {
                        c.arrivals.forEachIndexed { index, a ->
                            if (index > 0) Divider()
                            StopLineItem(a, c.tick, onOpenLine = { onOpenLine(a) })
                        }
                    }
                    Text(
                        text = "每 20 秒自动刷新 · 也可下拉手动刷新",
                        kind = CouiTextKind.GroupFooter,
                        color = muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StopHeader(c: CouiBusStopController) {
    val scheme = CouiTheme.colorScheme
    val sub = buildString {
        if (c.platforms.size > 1) append(c.platforms.size).append(" 个站台 · ")
        append("途经 ").append(c.arrivals.size).append(" 条线路")
    }
    Group {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lucide_bus),
                    contentDescription = null,
                    tint = scheme.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = c.title.ifEmpty { "公交站点" },
                    style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                        fontWeight = FontWeight.Bold,
                        // 深色模式下不传 color 会沿用 BasicText 默认黑字，在深底上看不清
                        color = scheme.onSurface,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sub,
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun StopLineItem(a: BusModels.Arrival, tick: Int, onOpenLine: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    // Arrival 是普通类：refreshEta 原地改 pending/minutes，
    // 若只在外层 Column 读 tick，本函数参数 a 引用没变 → Compose 会跳过它。
    // 把 tick 作为参数传进来，tick 变 → 本函数必重组。
    @Suppress("UNUSED_VARIABLE") val refreshTick = tick
    val eta = a.etaCompact()
    val numeric = eta == "…" || eta == "到站了" || eta == "即将到站" ||
            eta.contains("分钟") || eta.contains("站")
    val etaColor = when {
        a.arrived -> Color(0xFFE8734A)
        a.minutes < 0 && a.stopsAway < 0 -> muted
        else -> scheme.accent
    }
    val next = a.nextLabel()
    Item(
        title = { Text(text = busDisplayLine(a.lineName), kind = CouiTextKind.ItemTitle) },
        summary = {
            Column {
                Text(
                    text = "开往 " + (if (a.destination().isEmpty()) "—" else a.destination()),
                    kind = CouiTextKind.ItemSummary,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (next.isNotEmpty()) {
                    Text(
                        text = next,
                        kind = CouiTextKind.ItemSummary,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        },
        trailing = {
            Text(
                text = eta,
                kind = if (numeric) CouiTextKind.ItemTitle else CouiTextKind.ItemSummary,
                color = etaColor,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        },
        onClick = onOpenLine,
    )
}

/** 同站名多站台切换：API 34+ 用参考项目的 ChipTabRow；低版本退回同风格胶囊行。 */
@Composable
private fun BusPlatformTabs(c: CouiBusStopController) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val items = remember(c.platforms) {
        c.platforms.mapIndexed { i, p -> CouiChipTabItem(key = p.id, label = "站台 ${i + 1}") }
    }
    val backdrop = rememberCouiBackdrop()
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().couiBackdrop(backdrop).background(scheme.background))
        ProvideCouiBackdrop(backdrop) {
            if (Build.VERSION.SDK_INT >= 34) {
                BusPlatformChipTabs(
                    items = items,
                    selectedKey = c.physicalId,
                    onSelected = { c.pickPlatform(it as String) },
                    backdrop = backdrop,
                    dark = dark,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items.forEach { item ->
                        val on = item.key == c.physicalId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (on) scheme.accent
                                    else scheme.onSurface.copy(alpha = 0.08f),
                                )
                                .clickable { if (!on) c.pickPlatform(item.key as String) }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = item.label,
                                kind = CouiTextKind.Chip,
                                color = if (on) scheme.onAccent else scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@RequiresApi(34)
@Composable
private fun BusPlatformChipTabs(
    items: List<CouiChipTabItem>,
    selectedKey: Any?,
    onSelected: (Any) -> Unit,
    backdrop: com.itos.coui.backdrop.CouiBackdrop,
    dark: Boolean,
) {
    ChipTabRow(
        modifier = Modifier.fillMaxWidth(),
        items = items,
        selectedKey = selectedKey,
        onSelectedKeyChange = onSelected,
        backdrop = backdrop,
        dark = dark,
    )
}

private fun busDisplayLine(name: String?): String {
    if (name == null || name.isEmpty()) return "线路"
    var digits = true
    for (i in name.indices) {
        if (!Character.isDigit(name[i])) {
            digits = false
            break
        }
    }
    return if (digits) "$name 路" else name
}
