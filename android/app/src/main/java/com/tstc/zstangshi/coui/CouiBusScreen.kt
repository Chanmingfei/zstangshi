package com.tstc.zstangshi.coui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Scaffold
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.BusActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.bus.BusModels
import com.tstc.zstangshi.bus.BusStore
import com.tstc.zstangshi.bus.BusText
import com.tstc.zstangshi.ui.ThemeColors

/**
 * 公交页的 Compose 侧状态。BusActivity 只写状态，页面只读状态——
 * 取数、定位、预测轮询这些链路留在 Activity，渲染全部走这里。
 */
internal class BusUi {
    var mode by mutableStateOf("home")
    var title by mutableStateOf("实时公交")
    var cityName by mutableStateOf("")
    var hasFix by mutableStateOf(false)
    var locating by mutableStateOf(false)
    var pulling by mutableStateOf(false)
    var favorites = mutableStateListOf<BusStore.Fav>()

    // ── 首页 ──
    var nearList = mutableStateListOf<BusModels.Station>()
    var nearError by mutableStateOf<String?>(null)
    var nearEmpty by mutableStateOf(false)
    var nearFooter by mutableStateOf("")
    var noPermission by mutableStateOf(false)
    val expandedIds = mutableStateListOf<String>()
    /** 到站预测回来一次就 +1，行里读它触发重组。 */
    var etaV by mutableIntStateOf(0)

    // ── 搜索 ──
    var showingSearch by mutableStateOf(false)
    var searchExpanded by mutableStateOf(false)
    var searchKey by mutableStateOf("")
    var searchLoading by mutableStateOf(false)
    var searchError by mutableStateOf<String?>(null)
    var searchStations = mutableStateListOf<BusModels.Station>()
    var searchStationCount by mutableIntStateOf(0)
    var searchLineCount by mutableIntStateOf(0)
    var searchTruncated by mutableStateOf(false)
    var searchLines = mutableStateListOf<BusModels.Line>()
    var searchFooter by mutableStateOf("")

    // ── 线路详情 ──
    /** 0 加载中 1 就绪 2 出错 3 无站表 */
    var lineState by mutableIntStateOf(0)
    var lineError by mutableStateOf("")
    var detail by mutableStateOf<BusModels.LineDetail?>(null)
    var panel by mutableIntStateOf(0)
    var selectedOrder by mutableIntStateOf(-1)
    var selectedStopId by mutableStateOf("")
    var followedBusId by mutableStateOf("")
    var tt by mutableStateOf<BusModels.Timetable?>(null)
    var ttValid by mutableStateOf(false)
    var favOn by mutableStateOf(false)
    var source by mutableIntStateOf(0)
}

internal val LocalBusActivity = staticCompositionLocalOf<BusActivity> {
    error("LocalBusActivity 未提供")
}

/** 主题语义色（与旧版 View 页同一套取色，明暗跟 ThemeColors 走）。 */
private fun tc(act: BusActivity, r: Int): Color = Color(ThemeColors.color(act, r))
private fun trs(act: BusActivity, r: Int): Color = Color(ThemeColors.resolve(act, r))

@Composable
internal fun CouiBusScreen(act: BusActivity, ov: CouiBusOverlay, ui: BusUi) {
    CompositionLocalProvider(LocalBusActivity provides act) {
        CouiBusScreenBody(act, ov, ui)
    }
}

@Composable
private fun CouiBusScreenBody(act: BusActivity, ov: CouiBusOverlay, ui: BusUi) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val scrollState = rememberScrollState()
    val overscroll = rememberCouiOverscrollEffect()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 }
    )
    val density = LocalDensity.current
    // 往下翻收成只有图标、往上翻再展开 —— 与旧版 onPageScrolled 同一口径
    var fabExpanded by remember { mutableStateOf(true) }
    LaunchedEffect(ui.mode) {
        fabExpanded = true
        var last = scrollState.value
        snapshotFlow { scrollState.value }.collect { y ->
            val dy = y - last
            last = y
            val t4 = with(density) { 4.dp.toPx() }
            if (y <= 0) fabExpanded = true
            else if (dy > t4) fabExpanded = false
            else if (dy < -t4) fabExpanded = true
            // 滚到离底部 260dp 以内就继续加载（与旧版 attachScrollPager 同口径）：
            // 首页按距离往外扩站点，搜索页继续放线路。
            val viewport = scrollState.viewportSize
            val max = scrollState.maxValue
            if (max > 0 && viewport > 0) {
                val nearBottom = with(density) { 260.dp.toPx() }
                if (y >= max - nearBottom) act.maybeLoadMore()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BusLabel(
                        text = ui.title,
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                // 返回箭头：与站点详情页同一个 TopAppBarButton + CouiIcons.Filled.Back 写法
                navigationIcon = {
                    TopAppBarButton(onClick = { act.onNavBack() }) {
                        Icon(
                            imageVector = CouiIcons.Filled.Back,
                            contentDescription = "返回",
                        )
                    }
                },
                actions = {
                    if (ui.mode == "home") {
                        BusSourceMenuButton(source = ui.source, dark = dark, onPick = { act.switchSource(it) })
                        Spacer(Modifier.width(8.dp))
                        TopAppBarButton(onClick = { act.reload() }, text = true) {
                            Text(text = "刷新", kind = CouiTextKind.Button)
                        }
                    } else if (ui.mode == "line") {
                        TopAppBarButton(onClick = { act.toggleTrack() }, text = true) {
                            Text(text = if (ui.favOn) "已收藏" else "收藏", kind = CouiTextKind.Button)
                        }
                    }
                },
                scrollBehavior = behavior,
                dark = dark,
            )
        },
        floatingActionButton = {
            if (ui.mode != "stop") {
                Box(
                    Modifier.fillMaxSize().padding(end = 16.dp, bottom = 16.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) { CodeFab(act, fabExpanded) }
            }
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        CouiPullRefreshBox(
            refreshing = ui.pulling,
            onRefresh = { act.reload() },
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
                    // 旧版 body 的内边距：左右 16、上 12；底部给乘车码 FAB 留位
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp)
                    .padding(bottom = if (ui.mode == "stop") 28.dp else 90.dp + com.itos.coui.layout.CouiPageDefaults.groupSpacing),
            ) {
                if (ui.mode == "home") BusHomeContent(act, ov, ui)
                else BusLineContent(act, ov, ui)
            }
        }
    }

    // 弹窗宿主：PixelCopy 整窗快照 + ProvideCouiMenuBackdrop 的透明玻璃材质（沿用 alpha30）
}

// ──────────────────────────── 首页 ────────────────────────────

@Composable
private fun BusHomeContent(act: BusActivity, ov: CouiBusOverlay, ui: BusUi) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val searchExpanded = ui.searchExpanded
    val searchState = rememberCouiSearchBarState(searchExpanded)
    val backdrop = rememberCouiBackdrop()

    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().couiBackdrop(backdrop).background(scheme.background))
        ProvideCouiBackdrop(backdrop) {
            SearchBar(
                state = searchState,
                query = query,
                onQueryChange = { query = it },
                onExpandedChange = { expanded ->
                    ui.searchExpanded = expanded
                    if (!expanded) query = ""
                },
                placeholder = "搜索线路、站点",
                cancelText = "取消",
                clearDescription = "清除",
                dark = dark,
                themeTint = Color.Transparent,
                onSearch = { val k = query.trim(); if (k.isNotEmpty()) act.doSearch(k) },
            )
        }
    }
    Spacer(Modifier.height(4.dp))

    if (ui.showingSearch) {
        BusSearchResults(act, ui)
    } else {
        CityRow(act, ui)
        FavoritesSection(act, ui)
        SectionTitle(if (ui.locating) "附近站点 · 正在定位…" else "附近站点")
        if (ui.noPermission) {
            InfoCard("没有定位权限", "不授权也可直接搜线路")
        } else if (!ui.hasFix && ui.nearError == null && ui.nearList.isEmpty()) {
            InfoCard("还没有定位", "点「重新定位」获取附近站点，或直接搜线路")
        } else if (ui.nearError != null) {
            ErrorCard(act, ui.nearError!!)
        } else if (ui.nearEmpty) {
            InfoCard("附近没有查到站点", "换个城市，或直接搜索线路")
        } else {
            for (s in ui.nearList) StationCard(act, ui, s)
            if (ui.nearFooter.isNotEmpty()) FooterHint(ui.nearFooter)
        }
    }
}

@Composable
private fun CityRow(act: BusActivity, ui: BusUi) {
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BusLabel("●", style = TextStyle(fontSize = 9.sp, color = Color(0xFF3FA37A)))
        BusLabel(
            ui.cityName + " · 实时公交",
            style = TextStyle(fontSize = 12.5.sp, color = tc(act, R.color.text_secondary)),
            modifier = Modifier.padding(start = 6.dp),
        )
        Spacer(Modifier.weight(1f))
        BusLabel(
            "切换城市",
            style = TextStyle(fontSize = 12.5.sp, color = trs(act, R.color.brand)),
            modifier = Modifier
                .clickable { act.pickCity() }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        BusLabel(
            "重新定位",
            style = TextStyle(fontSize = 12.5.sp, color = tc(act, R.color.text_tertiary)),
            modifier = Modifier
                .clickable { act.ensureLocation(true) }
                .padding(start = 8.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun FavoritesSection(act: BusActivity, ui: BusUi) {
    if (ui.favorites.isEmpty()) return
    SectionTitle("收藏线路")
    for (f in ui.favorites) {
        Card(Modifier.padding(bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        act.openLineSelf(f.cityId, f.lineId, f.name, f.direction, 0, "")
                    }
                    .padding(horizontal = 0.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineBadge(act, f.name)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    BusLabel(
                        displayLineName(f.name),
                        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                    )
                    val t = f.terminus()
                    if (t.isNotEmpty()) {
                        BusLabel(
                            t,
                            style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                BusLabel("›", style = TextStyle(fontSize = 20.sp, color = tc(act, R.color.text_tertiary)))
            }
        }
    }
}

/** 附近站点卡：站头一行进站点详情，下面每条线路一行进线路详情。 */
@Composable
private fun StationCard(act: BusActivity, ui: BusUi, s: BusModels.Station) {
    // Station 是普通 Kotlin 类，platforms 在详情合并时被原地修改，
    // Compose 感知不到；读一次 etaV 让「站台数」这类字段在合并后能刷新。
    // 旧 View 版是 fillNearCards() 整块重建，没这个问题。
    @Suppress("UNUSED_VARIABLE") val refreshTick = ui.etaV
    Card(Modifier.padding(bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clickable { act.openStopSelf(s) }
                // 卡片自带 14dp 内边距，行内只补 2dp —— 与旧版 head.setPadding(2,13,0,11) 对齐
                .padding(start = 2.dp, end = 0.dp, top = 13.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(trs(act, R.color.brand_soft)),
                contentAlignment = Alignment.Center,
            ) {
                BusIcon(act, Modifier.size(16.dp), trs(act, R.color.brand))
            }
            BusLabel(
                s.name,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                maxLines = 1,
                modifier = Modifier.padding(start = 9.dp),
            )
            val meta = buildString {
                if (s.platforms.size > 1) append(" ").append(s.platforms.size).append(" 个站台")
                if (s.distanceLabel().isNotEmpty()) append(" ").append(s.distanceLabel())
            }
            if (meta.isNotBlank()) {
                BusLabel(
                    meta,
                    style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            BusLabel("›", style = TextStyle(fontSize = 19.sp, color = tc(act, R.color.text_tertiary)))
        }
        val open = ui.expandedIds.contains(s.id)
        val arrivals = s.arrivals
        if (arrivals.isEmpty()) {
            BusLabel(
                "暂无实时数据",
                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                modifier = Modifier.padding(start = 2.dp, bottom = 12.dp),
            )
        } else {
            val show = if (open) arrivals.size else minOf(3, arrivals.size)
            for (i in 0 until show) {
                HDivider(act)
                LineRow(act, ui, arrivals[i])
            }
            if (arrivals.size > 3) {
                BusLabel(
                    if (open) "收起" else "展开全部",
                    style = TextStyle(fontSize = 12.5.sp, color = tc(act, R.color.text_tertiary)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { act.toggleExpanded(s.id) }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}

/** 一条线路：左边线路名 + 开往，右边「23分钟·14站」+「下辆…」。 */
@Composable
private fun LineRow(act: BusActivity, ui: BusUi, a: BusModels.Arrival) {
    // 在屏的到站行登记给 20 秒轮询；划出去就注销
    DisposableEffect(a) {
        act.registerEta(a)
        onDispose { act.unregisterEta(a) }
    }
    val v = ui.etaV // 预测补回来 / 轮询到点时整体重读
    Row(
        Modifier.fillMaxWidth()
            .clickable {
                act.openLineSelf(
                    act.currentCityId(), a.lineId, a.lineName, a.direction,
                    a.orderInLine, a.stopId,
                )
            }
            .padding(horizontal = 2.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BusLabel(
                displayLineName(a.lineName),
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BusLabel(
                "开往 " + (if (a.destination().isEmpty()) "—" else a.destination()),
                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        val big = a.etaCompact()
        val numeric = v > Int.MIN_VALUE && (
            big == "…" || big == "到站了" || big == "即将到站" ||
                big.contains("分钟") || big.contains("站")
            )
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp)) {
            BusLabel(
                big,
                style = TextStyle(
                    fontSize = when {
                        numeric -> 16.sp
                        else -> 14.sp
                    },
                    fontWeight = FontWeight.Bold,
                    color = etaColor(act, a),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val nx = a.nextLabel()
            if (nx.isNotEmpty()) {
                BusLabel(
                    nx,
                    style = TextStyle(fontSize = 12.sp, color = tc(act, R.color.text_tertiary)),
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 大字颜色：常态品牌蓝；真到站暖色提醒；完全没数据压灰。 */
private fun etaColor(act: BusActivity, a: BusModels.Arrival): Color {
    if (a.arrived) return Color(0xFFE8734A)
    if (a.minutes < 0 && a.stopsAway < 0) return tc(act, R.color.text_tertiary)
    return trs(act, R.color.brand)
}

// ──────────────────────────── 搜索结果 ────────────────────────────

@Composable
private fun BusSearchResults(act: BusActivity, ui: BusUi) {
    if (ui.searchError != null) {
        ErrorCard(act, ui.searchError!!)
        return
    }
    if (ui.searchLoading && ui.searchStations.isEmpty() && ui.searchLines.isEmpty()) {
        LoadingCard(act)
        return
    }
    SectionTitle("「" + ui.searchKey + "」的搜索结果")
    if (ui.searchStations.isEmpty() && ui.searchLines.isEmpty()) {
        InfoCard("没有找到相关站点或线路", "站名写全（如「大学公寓」），线路写「60」或「60路」")
        return
    }
    if (ui.searchStations.isNotEmpty()) {
        SectionTitle("站点")
        for (s in ui.searchStations) {
            Card(Modifier.padding(bottom = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { act.openStopSelf(s) }
                        .padding(horizontal = 0.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(trs(act, R.color.brand_soft)),
                        contentAlignment = Alignment.Center,
                    ) { BusIcon(act, Modifier.size(16.dp), trs(act, R.color.brand)) }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        BusLabel(
                            s.name,
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                        )
                        BusLabel(
                            if (s.distanceLabel().isEmpty()) "公交站点" else "公交站点 · 距你 " + s.distanceLabel(),
                            style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    BusLabel("›", style = TextStyle(fontSize = 20.sp, color = tc(act, R.color.text_tertiary)))
                }
            }
        }
        if (ui.searchTruncated) {
            FooterHint("共 " + ui.searchStationCount + " 个站点，只列最近的 " + ui.searchStations.size + " 个")
        }
    }
    if (ui.searchLines.isNotEmpty()) {
        SectionTitle(if (ui.searchStationCount > 0) "线路 · 共 " + ui.searchStationCount + " 条" else "线路")
        for (l in ui.searchLines) {
            Card(Modifier.padding(bottom = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { act.openLineSelf(act.currentCityId(), l.lineId, l.name, l.direction, 0, "") }
                        .padding(horizontal = 0.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LineBadge(act, l.name)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        BusLabel(
                            displayLineName(l.name),
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                        )
                        val t = l.terminusLabel()
                        if (t.isNotEmpty()) {
                            BusLabel(
                                t,
                                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                    BusLabel("›", style = TextStyle(fontSize = 20.sp, color = tc(act, R.color.text_tertiary)))
                }
            }
        }
        if (ui.searchFooter.isNotEmpty()) FooterHint(ui.searchFooter)
    }
}

// ──────────────────────────── 线路详情 ────────────────────────────

@Composable
private fun BusLineContent(act: BusActivity, ov: CouiBusOverlay, ui: BusUi) {
    when (ui.lineState) {
        0 -> LoadingCard(act)
        2 -> ErrorCard(act, ui.lineError)
        3 -> InfoCard("这条线路没有站表数据", "可能是新开线路")
        else -> {
            val d = ui.detail ?: return
            Column {
                // 换面板时只有主卡自己在长高/缩矮 + 淡入，下面的滚动区跟着平移 —— 旧版 swapHero 同一观感
                AnimatedContent(
                    targetState = ui.panel,
                    transitionSpec = {
                        (fadeIn(tween(200, delayMillis = 30)) togetherWith fadeOut(tween(90)))
                            .using(SizeTransform(clip = false) { _, _ -> tween(200) })
                    },
                    label = "heroSwap",
                ) { p ->
                    when (p) {
                        1 -> BusListPanel(act, ui, d)
                        2 -> FollowPanel(act, ui, d)
                        else -> StationPanel(act, ov, ui, d)
                    }
                }
                SectionTitle("线路图 · 左右滑动查看")
                StopStrip(act, ui, d)
                TimetableCard(act, ov, ui, d)
                SectionTitle("全部站点 · 点站名切换候车站")
                StationListCard(act, ui, d)
            }
        }
    }
}

/** 主卡外壳：与全站卡片同一套底色 18dp 圆角。 */
@Composable
private fun HeroCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val act = LocalBusActivity.current
    Card(Modifier.padding(bottom = 10.dp), padH = 16.dp, padTop = 14.dp, padBottom = 12.dp, content = content)
}

@Composable
private fun StationPanel(act: BusActivity, ov: CouiBusOverlay, ui: BusUi, d: BusModels.LineDetail) {
    val order = if (ui.selectedOrder > 0) ui.selectedOrder else d.waitingOrder
    val name = if (d.waitingStopName.isEmpty()) "选择候车站" else d.waitingStopName
    HeroCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 站名胶囊的宽度上限：旧版是「屏幕宽 55%」(TextView.maxWidth)，
            // 不是 weight —— 两个 weight 在同一行会平分剩余空间，导致
            // 「第 N 站」对不齐右上角（短站名时被拉走、长站名时被挤到中间）。
            val screenW = LocalConfiguration.current.screenWidthDp.dp
            BusLabel(
                name,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = trs(act, R.color.brand)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = screenW * 0.55f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(trs(act, R.color.brand_soft))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            if (order > 0) {
                BusLabel(
                    "第 $order 站",
                    style = TextStyle(fontSize = 12.sp, color = tc(act, R.color.text_tertiary)),
                )
            }
        }
        Column(Modifier.padding(top = 10.dp)) { ArrivalHeadline(act, d) }
        val facts = arrivalFacts(d, order)
        if (facts.isNotEmpty()) {
            BusLabel(
                facts,
                style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        HDivider(act, topPad = 12.dp, bottomPad = 10.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val next = followingText(d, order)
            if (next.isNotEmpty()) {
                BusLabel(
                    next,
                    style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else Spacer(Modifier.weight(1f))
            val count = if (d.vehicles.isNotEmpty()) d.vehicles.size else d.busCount
            val look = if (count > 0) "全线 $count 辆车在途 · 查看" else "全线暂无在途车辆"
            BusLabel(
                look,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (count > 0) trs(act, R.color.brand) else tc(act, R.color.text_tertiary),
                ),
                modifier = Modifier
                    .padding(start = 8.dp, top = 6.dp, bottom = 6.dp)
                    .then(if (count > 0) Modifier.clickable { act.openBusList() } else Modifier),
            )
        }
        LineInfoFooter(act, ui, d)
    }
}

/** 大字：到站了 / N 分钟 / N 站 / 下一班 19:34 / 状态文案。 */
@Composable
private fun ArrivalHeadline(act: BusActivity, d: BusModels.LineDetail) {
    Row(verticalAlignment = Alignment.Bottom) {
        var value = ""
        var unit: String? = null
        var size = 40.sp
        val unitSize = 17.sp
        var tone = tc(act, R.color.text_primary)
        when {
            d.etaArrived -> {
                value = "到站了"; size = 28.sp; tone = toneGo(act)
            }
            d.etaMinutes == 0 -> {
                value = "即将到站"; size = 28.sp; tone = toneGo(act)
            }
            d.etaMinutes in 1..59 -> {
                value = d.etaMinutes.toString()
                unit = "分钟"
                tone = if (d.etaMinutes <= 3) toneGo(act) else tc(act, R.color.text_primary)
            }
            d.etaMinutes >= 60 -> {
                value = BusModels.minutesText(d.etaMinutes); size = 28.sp
            }
            d.etaStops > 0 -> {
                value = d.etaStops.toString()
                unit = "站"
                tone = if (d.etaStops <= 1) toneGo(act) else tc(act, R.color.text_primary)
            }
            d.estArrival.isNotEmpty() -> {
                value = "下一班 " + d.estArrival; size = 24.sp; tone = tc(act, R.color.text_secondary)
            }
            else -> {
                value = if (d.status.isEmpty()) "暂无预测" else d.status
                size = if (d.status.length > 8) 16.sp else 22.sp
                tone = tc(act, R.color.text_secondary)
            }
        }
        BusLabel(value, style = TextStyle(fontSize = size, fontWeight = FontWeight.Bold, color = tone))
        if (unit != null) {
            BusLabel(
                unit,
                style = TextStyle(fontSize = unitSize, fontWeight = FontWeight.Bold, color = tone),
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }
    }
}

/** 「下一辆 28 分钟 · 12 站」；只有一样就只说一样；都没有就「后面还有车」。 */
private fun followingText(d: BusModels.LineDetail, order: Int): String {
    var v: BusModels.Vehicle? = null
    if (d.etaNextBusId.isNotEmpty()) {
        for (x in d.vehicles) if (x.id == d.etaNextBusId) { v = x; break }
    }
    if (v == null) v = BusModels.followingVehicle(d, order, BusModels.displayVehicle(d, order))
    val f = v ?: return ""
    val mins = if (f.etaSeconds > 0) Math.round(f.etaSeconds / 60.0).toInt().coerceAtLeast(1) else null
    val stops = if (order > 0 && f.order > 0 && order - f.order >= 0) order - f.order else null
    return when {
        mins != null && stops != null -> "下一辆 $mins 分钟 · $stops 站"
        mins != null -> "下一辆 $mins 分钟"
        stops != null -> "下一辆还有 $stops 站"
        else -> "后面还有车"
    }
}

/** 大字下面那行小字：快去上车 / 还有几站 · 车牌 · 距本站 · 几点到 · 时速。 */
private fun arrivalFacts(d: BusModels.LineDetail, order: Int): String {
    val bits = ArrayList<String>()
    if (d.etaArrived) bits.add("快去上车")
    val v = BusModels.displayVehicle(d, order)
    if (v != null) {
        if (!d.etaArrived && order > 0 && v.order > 0) {
            val left = order - v.order
            bits.add(if (left <= 0) "下一站就到" else "还有 $left 站")
        }
        if (v.plate.isNotEmpty()) bits.add(v.plate)
        if (!d.etaArrived) {
            if (order <= 0 || v.order <= order) {
                val dist = BusText.distanceText(v.distanceMeters)
                if (dist.isNotEmpty()) bits.add("距本站 " + dist)
            }
            val clock = BusText.clockAfter(v.etaSeconds, System.currentTimeMillis())
            if (clock.isNotEmpty()) bits.add(clock + " 到")
        }
        if (v.speedKmh > 0) bits.add(v.speedKmh.toInt().toString() + " km/h")
    }
    if (bits.isEmpty()) {
        val detail = d.etaDetail()
        if (detail.isNotEmpty()) bits.add(detail)
    }
    return bits.joinToString(" · ")
}

/** 主卡底部：方向（右侧换向）+ 运营时间 / 票价 / 全程。 */
@Composable
private fun LineInfoFooter(act: BusActivity, ui: BusUi, d: BusModels.LineDetail, showDirection: Boolean = true) {
    Column(Modifier.padding(top = 11.dp)) {
        HDivider(act, topPad = 0.dp, bottomPad = 9.dp)
        if (showDirection) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val from = d.line.startName
                val to = d.line.endName
                val dir = when {
                    from.isNotEmpty() && to.isNotEmpty() -> "$from → $to"
                    to.isNotEmpty() -> "开往 $to"
                    from.isNotEmpty() -> "开往 $from"
                    else -> "—"
                }
                BusLabel(
                    dir,
                    style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (d.reversible()) {
                    BusLabel(
                        "⇄  换向",
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = trs(act, R.color.brand)),
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(trs(act, R.color.brand_soft))
                            .border(1.dp, trs(act, R.color.brand), RoundedCornerShape(16.dp))
                            .pressClickable { act.swapDirection() }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }
        val bits = ArrayList<String>()
        val first = d.line.firstTime
        val last = d.line.lastTime
        when {
            first.isNotEmpty() && last.isNotEmpty() -> bits.add("$first - $last")
            first.isNotEmpty() -> bits.add("$first 起")
            last.isNotEmpty() -> bits.add("至 $last")
        }
        if (d.line.price.isNotEmpty()) bits.add(d.line.price)
        val total = if (d.line.stationsNum > 0) d.line.stationsNum else d.stops.size
        if (total > 0) bits.add("全程 $total 站")
        if (bits.isNotEmpty()) {
            BusLabel(
                bits.joinToString(" · "),
                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun BusListPanel(act: BusActivity, ui: BusUi, d: BusModels.LineDetail) {
    val order = if (ui.selectedOrder > 0) ui.selectedOrder else d.waitingOrder
    val name = if (d.waitingStopName.isEmpty()) "当前站" else d.waitingStopName
    HeroCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackChip(act) { act.backOneLevel() }
            BusLabel(
                "到「" + name + "」的全部车辆",
                style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                maxLines = 2,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            BusLabel(
                "共 " + d.vehicles.size + " 辆",
                style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
            )
        }
        if (d.vehicles.isEmpty()) {
            BusLabel(
                "线路上暂无在途车辆",
                style = TextStyle(fontSize = 14.sp, color = tc(act, R.color.text_secondary)),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            )
        } else {
            val sorted = d.vehicles.sortedWith(
                compareBy<BusModels.Vehicle> { if (order > 0 && it.order > order) 1 else 0 }
                    .thenBy { if (it.etaSeconds > 0) it.etaSeconds else Int.MAX_VALUE }
                    .thenBy { order - it.order }
            )
            for (v in sorted) {
                Box(Modifier.padding(top = 8.dp)) { BusRow(act, v, order) }
            }
        }
        LineInfoFooter(act, ui, d)
    }
}

@Composable
private fun BusRow(act: BusActivity, v: BusModels.Vehicle, order: Int) {
    val passed = order > 0 && v.order > order
    val atStop = order > 0 && v.order == order && v.isArrived
    val stopsLeft = if (order > 0 && v.order > 0) order - v.order else -1
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tc(act, R.color.bg_surface))
            .border(1.dp, tc(act, R.color.border_subtle), RoundedCornerShape(12.dp))
            .pressClickable { act.openFollow(v) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(
                    if (passed) tc(act, R.color.bg_sunken) else trs(act, R.color.brand_soft)
                )
            )
            BusIcon(act, Modifier.size(20.dp), if (passed) tc(act, R.color.text_tertiary) else trs(act, R.color.brand))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BusLabel(
                    if (v.plate.isNotEmpty()) v.plate else when {
                        passed -> "已过站车辆"
                        atStop -> "已到站车辆"
                        else -> "在途车辆"
                    },
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (passed) tc(act, R.color.text_tertiary) else tc(act, R.color.text_primary),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!passed && v.speedKmh > 0) {
                    BusLabel(
                        v.speedKmh.toInt().toString() + " km/h",
                        style = TextStyle(fontSize = 11.sp, color = tc(act, R.color.text_secondary)),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            BusLabel(
                when {
                    passed -> "已过该站"
                    atStop -> "已到站"
                    stopsLeft > 0 -> "还有 $stopsLeft 站 · 正在接近第 " + v.order + " 站"
                    else -> "正在进站"
                },
                style = TextStyle(
                    fontSize = 12.sp,
                    color = if (passed) tc(act, R.color.text_tertiary) else tc(act, R.color.text_secondary),
                ),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            val hot = atStop || (!passed && stopsLeft == 1)
            val badgeText = when {
                passed -> "已过站"
                atStop -> "已到站"
                v.etaSeconds > 0 -> BusText.etaText(v.etaSeconds, false) ?: "暂无预测"
                BusText.distanceText(v.distanceMeters).isNotEmpty() ->
                    "距本站 " + BusText.distanceText(v.distanceMeters)
                else -> "暂无预测"
            }
            StatusBadge(act, badgeText, hot && !passed)
            if (!passed && v.etaSeconds > 0) {
                val clock = BusText.clockAfter(v.etaSeconds, System.currentTimeMillis())
                if (clock.isNotEmpty()) {
                    BusLabel(
                        clock + " 到",
                        style = TextStyle(fontSize = 11.sp, color = tc(act, R.color.text_secondary)),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        BusLabel(
            "›",
            style = TextStyle(fontSize = 18.sp, color = tc(act, R.color.text_tertiary)),
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun FollowPanel(act: BusActivity, ui: BusUi, d: BusModels.LineDetail) {
    val v = act.followedVehicle(d)
    HeroCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackChip(act) { act.backOneLevel() }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                BusLabel(
                    "单车跟随 · " + if (v != null && v.plate.isNotEmpty()) v.plate else "指定车辆",
                    style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BusLabel(
                    "开往  " + (if (d.line.endName.isEmpty()) "终点站" else d.line.endName),
                    style = TextStyle(fontSize = 12.sp, color = tc(act, R.color.text_secondary)),
                )
            }
        }
        if (v == null) {
            BusLabel(
                "这辆车已不在线上（可能已收班或到站）。",
                style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
            )
            LineInfoFooter(act, ui, d, showDirection = false)
            return@HeroCard
        }
        val toTerminus = if (d.stops.isNotEmpty()) Math.max(0, d.stops.size - v.order) else 0
        Row(
            Modifier.fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tc(act, R.color.bg_sunken))
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.weight(1f)) { SummaryColumn(act, "距终点", toTerminus.toString() + " 站", null) }
            if (v.speedKmh > 0) {
                Box(Modifier.weight(1f)) { SummaryColumn(act, "时速", v.speedKmh.toInt().toString() + " km/h", null) }
            }
            // 第三个也必须包在 weight(1f) 里：SummaryColumn 内部是 fillMaxWidth()，
            // 直接放进 Row 会占满整行宽，把前两个 Box 挤成 0 宽（单车跟随页左侧
            // 「时速 / 还有 N 站」竖排叠在一起的崩坏就是这个原因）。
            Box(Modifier.weight(1f)) {
                SummaryColumn(
                    act,
                    "到候车站预测",
                    null,
                    if (v.etaSeconds > 0) BusText.etaText(v.etaSeconds, false) else "无预测",
                )
            }
        }
        val dist = BusText.distanceText(v.distanceMeters)
        if (dist.isNotEmpty()) {
            BusLabel(
                "距候车站 " + dist,
                style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        BusLabel(
            "全线途经站行程流：",
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_secondary)),
            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
        )
        val flowView = remember { androidx.compose.runtime.mutableStateOf<FlowScrollView?>(null) }
        // 行程流手势：照搬 alpha30 的 FlowScroll —— 内层还能滚时手势归内层，
        // 滚到顶/底才把剩余量交回外层页面。用 AndroidView 包一个自定义 ScrollView，
        // 靠 requestDisallowInterceptTouchEvent 决定归属，和旧版完全一致。
        // （Compose 没有等价 API：nestedScroll / pointerInput 都拦不住外层
        //  couiVerticalScroll 的 scrollable(canScroll* 恒 true)。）
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { ctx ->
                FlowScrollView(ctx).also { sv ->
                    flowView.value = sv
                    // setContent 只在 factory 里设一次：update 里重复 setContent
                    // 会重建整个 composition（闪烁 + 丢滚动位置）。
                    sv.setContent {
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalBusActivity provides act,
                        ) {
                            // ComposeView 的 composition 独立于外层重组：这里读会变的状态，
                            // 车辆位置变了/刷新 tick 变了才重组。
                            val liveDetail = ui.detail ?: d
                            val liveVehicle = act.followedVehicle(liveDetail) ?: v
                            Column {
                                val lastIdx = liveDetail.stops.size - 1
                                for (i in liveDetail.stops.indices) {
                                    FlowRowItem(act, liveDetail.stops[i], liveVehicle, i == 0, i == lastIdx)
                                }
                            }
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clipToBounds(),
            update = { },
        )
        // 点进跟随这一下把车辆所在站滚到窗口中间偏上（旧版 flowScrollPending 同款：
        // (v.order - 3) * 行高）。之后车辆位置变化只跟着走一屏内，不反复跳。
        val fleDensity = LocalDensity.current
        val rowH = 40.dp
        androidx.compose.runtime.LaunchedEffect(ui.followedBusId, d.stops.size) {
            val sv = flowView.value ?: return@LaunchedEffect
            val idx = d.stops.indexOfFirst { it.order == v.order }
            if (idx < 0) return@LaunchedEffect
            val target = with(fleDensity) { (Math.max(0, idx - 3) * rowH.toPx()).toInt() }
            sv.post { sv.scrollTo(0, target.coerceAtLeast(0)) }
        }
        LineInfoFooter(act, ui, d, showDirection = false)
    }
}

@Composable
private fun SummaryColumn(act: BusActivity, label: String, value: String?, badge: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        BusLabel(label, style = TextStyle(fontSize = 11.sp, color = tc(act, R.color.text_tertiary)))
        if (value != null) {
            BusLabel(
                value,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (badge != null) {
            Box(Modifier.padding(top = 2.dp)) { StatusBadge(act, badge, true) }
        }
    }
}

/** 行程流里的一行：竖轨 + 节点 + 站序 + 站名 + 右侧状态。 */
@Composable
private fun FlowRowItem(act: BusActivity, s: BusModels.Stop, v: BusModels.Vehicle, first: Boolean, last: Boolean) {
    val passed = s.order < v.order
    val current = s.order == v.order
    val next = s.order == v.order + 1
    // 行高固定：竖轨要「撑满整行」才能连续，heightIn 只给最小高度时
    // fillMaxHeight 拿到的是父约束而不是行高（会 0 高或叠成一条）。
    Row(
        Modifier.fillMaxWidth().height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val lineColor = if (s.order <= v.order) tc(act, R.color.text_tertiary).copy(alpha = 0.35f)
            else trs(act, R.color.brand)
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val mid = size.height / 2f
                // 与旧版 TimelineRail 一致：首站不画上半段、末站不画下半段
                if (!first) drawLine(lineColor, Offset(cx, 0f), Offset(cx, mid), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Butt)
                if (!last) drawLine(lineColor, Offset(cx, mid), Offset(cx, size.height), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Butt)
            }
            if (current) {
                val t = rememberInfiniteTransition(label = "halo")
                val sc by t.animateFloat(
                    initialValue = 1f, targetValue = 1.25f,
                    animationSpec = infiniteRepeatable(
                        tween(800, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                    ),
                    label = "haloS",
                )
                // 只让光晕呼吸，绿色圆本身不缩放（与旧版 PulseHalo 一致）
                Box(
                    Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.fillMaxSize().scale(sc).clip(CircleShape)
                            .background(toneGo(act).copy(alpha = 0.22f))
                    )
                    Box(Modifier.size(20.dp).clip(CircleShape).background(toneGo(act)), contentAlignment = Alignment.Center) {
                        BusIcon(act, Modifier.size(12.dp), Color.White)
                    }
                }
            } else {
                Box(
                    Modifier.size(8.dp).clip(CircleShape).background(
                        if (passed) tc(act, R.color.text_tertiary).copy(alpha = 0.45f) else trs(act, R.color.brand)
                    )
                )
            }
        }
        BusLabel(
            if (s.orderLabel.isEmpty()) s.order.toString() else s.orderLabel,
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    current -> toneGo(act)
                    passed -> tc(act, R.color.text_tertiary).copy(alpha = 0.6f)
                    else -> trs(act, R.color.brand)
                },
            ),
            modifier = Modifier.width(30.dp).padding(start = 6.dp),
        )
        BusLabel(
            s.name,
            style = TextStyle(
                fontSize = if (current) 14.sp else 13.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    current -> toneGo(act)
                    passed -> tc(act, R.color.text_tertiary)
                    else -> tc(act, R.color.text_primary)
                },
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 6.dp),
        )
        when {
            current -> StatusBadge(act, if (v.isArrived) "已到站停靠" else "正在接近", true)
            next -> StatusBadge(act, "下一站", false)
            passed -> BusLabel(
                "已过",
                style = TextStyle(fontSize = 11.sp, color = tc(act, R.color.text_tertiary).copy(alpha = 0.6f)),
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

// ──────────────────────────── 线路图 / 站表 ────────────────────────────

/** 站线每一列的宽度。 */
private const val STRIP_COL_DP = 54
private const val NAME_COL_MAX = 7

@Composable
private fun StopStrip(act: BusActivity, ui: BusUi, d: BusModels.LineDetail) {
    val stripScroll = rememberScrollState()
    Card(Modifier.padding(bottom = 10.dp), padH = 0.dp, padTop = 0.dp, padBottom = 0.dp) {
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(stripScroll)
                .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            val n = d.stops.size
            for (i in 0 until n) StripColumn(act, ui, d.stops[i], i == 0, i == n - 1)
        }
    }
    // 首进页面把候车站（或离我最近那站）滚到中间。
    // 旧版规则（stopStrip centerMode）：只在首进页面居中一次；之后不论换候车站、
    // 例行刷新还是换向，都恢复用户当前的滚动位置 —— 用户能点到那站说明它在屏幕里，
    // 擅自居中只会产生「跳」的感觉。
    val density = LocalDensity.current
    var centered by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(d.stops.size, d.line.lineId) {
        // 换向（lineId 变了）时按旧版 centerMode=1 的语义：重新居中到新方向的候车站
        // （旧版 swapDirection 调 fetchLine(true, false) → keepX=-1 → 居中）。
        // 换候车站 / 例行刷新（lineId 没变）不重启本 effect → 保持原滚动位置，不跳。
        centered = false
        snapshotFlow {
            Triple(stripScroll.maxValue, stripScroll.viewportSize, ui.selectedOrder)
        }.collect { (max, viewport, _) ->
            if (centered || max <= 0 || viewport <= 0) return@collect
            val n = d.stops.size
            var idx = -1
            for (i in 0 until n) {
                if (act.isPicked(d.stops[i])) { idx = i; break }
            }
            if (idx < 0) {
                for (i in 0 until n) if (d.stops[i].nearest) { idx = i; break }
            }
            if (idx < 0) return@collect   // 还没有候车站，等下一轮
            centered = true
            val colW = with(density) { STRIP_COL_DP.dp.toPx() }
            // 旧版是 anchor.left + anchor.width/2 - hs.width/2，
            // 这里等价于 idx*colW + colW/2 - viewport/2。
            // 之前误用 max/2（那是总可滚距离，不是视野宽度）导致 target 被夹成 0。
            val target = (idx * colW + colW / 2 - viewport / 2f).toInt().coerceIn(0, max)
            stripScroll.scrollTo(target)
        }
    }
}

@Composable
private fun StripColumn(act: BusActivity, ui: BusUi, s: BusModels.Stop, first: Boolean, last: Boolean) {
    val picked = act.isPicked(s)
    Column(
        Modifier.width(STRIP_COL_DP.dp).clickable { act.onStopTap(s) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 车辆槽
        Box(Modifier.fillMaxWidth().height(21.dp), contentAlignment = Alignment.Center) {
            if (s.busRatio >= 0) {
                val off = STRIP_COL_DP.dp * (-(1 - s.busRatio).toFloat())
                BusIcon(act, Modifier.size(19.dp).offset(x = off), Color(0xFFE8734A))
            }
        }
        // 横线 + 圆点
        // 高度 24dp：给候车站的呼吸光晕留出放大空间（24dp * 1.25 = 30dp，
        // 上下各超出 3dp，旧版靠 clipChildren=false 放行；这里让容器本身够高）
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                // 旧版 stopStrip 的线宽是 max(2, dp(5f)) = 5dp —— alpha34 误写成 2.5dp，
                // 只有旧版一半，看起来太细像条虚线。这里恢复 5dp。
                val railH = 5.dp.toPx()
                val y = size.height / 2f - railH / 2f
                var x0 = 0f
                var x1 = size.width
                if (first) x0 = size.width / 2f
                if (last) x1 = size.width / 2f
                drawRect(tc(act, R.color.border_subtle), topLeft = Offset(x0, y), size = androidx.compose.ui.geometry.Size(x1 - x0, railH))
            }
            if (picked) {
                val t = rememberInfiniteTransition(label = "halo")
                val sc by t.animateFloat(
                    initialValue = 1f, targetValue = 1.25f,
                    // 旧版 PulseHalo 用 DecelerateInterpolator：起步快、收尾缓，呼吸感更柔。
                    animationSpec = infiniteRepeatable(
                        tween(800, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                    ),
                    label = "haloS",
                )
                // 关键：只有「光晕」在呼吸，箭头圆本身不缩放 —— 旧版 PulseHalo 只对
                // 光晕 View 做 scaleX/scaleY，箭头 badge 是另一个固定尺寸的 FrameLayout。
                // 之前把两者包在同一个 Box 里一起 scale，导致圆圈跟着变大变小。
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxSize().scale(sc).clip(CircleShape)
                            .background(trs(act, R.color.brand).copy(alpha = 0.20f))
                    )
                    Box(
                        Modifier.size(19.dp).clip(CircleShape).background(trs(act, R.color.brand)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(10.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = size.minDimension * 0.2f
                            val p = Path().apply {
                                moveTo(cx - r * 0.55f, cy - r)
                                lineTo(cx + r * 0.55f, cy)
                                lineTo(cx - r * 0.55f, cy + r)
                            }
                            drawPath(p, Color.White, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            } else {
                if (s.nearest) {
                    Box(
                        Modifier.size(13.dp).clip(CircleShape)
                            .background(CouiTheme.colorScheme.background)
                            .border(2.dp, trs(act, R.color.brand), CircleShape)
                    )
                } else {
                    Box(
                        Modifier.size(9.dp).clip(CircleShape).background(
                            if (CouiTheme.isDark) Color(0xFF39424F) else Color(0xFFD7DCE5)
                        )
                    )
                }
            }
        }
        BusLabel(
            s.orderLabel,
            style = TextStyle(
                fontSize = 10.5.sp,
                color = if (s.nearest || picked) trs(act, R.color.brand) else tc(act, R.color.text_tertiary),
            ),
            modifier = Modifier.padding(top = 4.dp),
        )
        val nameColor = if (s.nearest || picked) trs(act, R.color.brand)
        else if (s.busHere) tc(act, R.color.text_primary) else tc(act, R.color.text_secondary)
        VerticalStopName(act, s.name, nameColor, s.nearest || picked)
        if (picked) TinyTag(act, "候车", trs(act, R.color.brand), trs(act, R.color.brand_soft))
        if (s.nearest) TinyTag(act, "离我最近", Color(0xFFE8734A), Color(0x1FE8734A))
    }
}

/** 站名竖排：一列最多 7 字，再长折第二列。 */
@Composable
private fun VerticalStopName(act: BusActivity, name: String, color: Color, bold: Boolean) {
    Row(horizontalArrangement = Arrangement.Center) {
        if (name.isEmpty()) return@Row
        val seg1 = if (name.length <= NAME_COL_MAX) name else name.substring(0, NAME_COL_MAX)
        val seg2 = if (name.length <= NAME_COL_MAX) "" else name.substring(NAME_COL_MAX)
        NameColumn(seg1, color, bold)
        if (seg2.isNotEmpty()) NameColumn(seg2, color, bold, padStart = 1.dp)
    }
}

@Composable
private fun NameColumn(seg: String, color: Color, bold: Boolean, padStart: androidx.compose.ui.unit.Dp = 0.dp) {
    BusLabel(
        verticalText(seg),
        style = TextStyle(
            fontSize = if (seg.length > 4) 11.5.sp else 12.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color,
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(start = padStart),
    )
}

@Composable
private fun TinyTag(act: BusActivity, text: String, fg: Color, bg: Color) {
    BusLabel(
        text,
        style = TextStyle(fontSize = 9.sp, color = fg),
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 3.dp, vertical = 2.dp),
    )
}

@Composable
private fun StationListCard(act: BusActivity, ui: BusUi, d: BusModels.LineDetail) {
    // 旧版这张卡本身不带内边距：行自带 16/12/14/12，分隔线左缩进 16
    Card(Modifier.padding(bottom = 10.dp), padH = 0.dp) {
        for (i in d.stops.indices) {
            if (i > 0) HDivider(act, startPad = 16.dp)
            StationRowItem(act, ui, d.stops[i])
        }
    }
}

@Composable
private fun StationRowItem(act: BusActivity, ui: BusUi, s: BusModels.Stop) {
    val picked = act.isPicked(s)
    Row(
        Modifier.fillMaxWidth()
            .clickable { act.onStopTap(s) }
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BusLabel(
            s.orderLabel,
            style = TextStyle(
                fontSize = 11.5.sp,
                color = if (s.nearest || picked) trs(act, R.color.brand) else tc(act, R.color.text_tertiary),
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(26.dp),
        )
        BusLabel(
            s.name,
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = if (s.nearest || picked) FontWeight.Bold else FontWeight.Normal,
                color = if (s.nearest || picked) trs(act, R.color.brand) else tc(act, R.color.text_primary),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 6.dp),
        )
        var hasPill = false
        if (picked) { SmallPill(act, "候车", trs(act, R.color.brand), trs(act, R.color.brand_soft)); hasPill = true }
        if (s.nearest) {
            if (hasPill) SmallPill(act, "离我最近", Color(0xFFE8734A), Color(0x1FE8734A), padStart = 5.dp)
            else SmallPill(act, "离我最近", Color(0xFFE8734A), Color(0x1FE8734A))
            hasPill = true
        }
        if (s.busHere && !hasPill) {
            SmallPill(act, "车辆在此", Color(0xFFE8734A), Color(0x1FE8734A))
        }
    }
}

@Composable
private fun SmallPill(act: BusActivity, text: String, fg: Color, bg: Color, padStart: androidx.compose.ui.unit.Dp = 0.dp) {
    BusLabel(
        text,
        style = TextStyle(fontSize = 9.5.sp, color = fg),
        modifier = Modifier
            .padding(start = padStart)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

// ──────────────────────────── 首站发车时刻表 ────────────────────────────

@Composable
private fun TimetableCard(act: BusActivity, ov: CouiBusOverlay, ui: BusUi, d: BusModels.LineDetail) {
    val t = ui.tt
    if (t == null || !ui.ttValid) return
    Card(Modifier.padding(bottom = 10.dp), padH = 16.dp, padTop = 13.dp, padBottom = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BusLabel(
                "首站发车",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
            )
            if (t.startName.isNotEmpty()) {
                BusLabel(
                    " " + t.startName,
                    style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                )
            }
            Spacer(Modifier.weight(1f))
            BusLabel(
                "完整时刻表 ›",
                style = TextStyle(fontSize = 12.5.sp, color = trs(act, R.color.brand)),
                modifier = Modifier
                    .clickable { act.showTimetableSheet() }
                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
            if (t.nextDep.isEmpty()) {
                BusLabel(
                    "今日已收班",
                    style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_secondary)),
                )
            } else {
                BusLabel(
                    t.nextDep,
                    style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = trs(act, R.color.brand)),
                )
                if (t.nextFrom.isNotEmpty()) {
                    var wait = ""
                    val nowMin = act.nowMinutes()
                    val dep = BusModels.minutesOf(t.nextDep)
                    if (nowMin >= 0 && dep >= 0 && dep >= nowMin && dep - nowMin <= 120) {
                        wait = "还有 " + (dep - nowMin) + " 分钟发车"
                    }
                    BusLabel(
                        if (wait.isEmpty()) "  下一班 · " + t.nextFrom else "  " + wait + " · " + t.nextFrom,
                        style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
        }
        val meta = ArrayList<String>()
        if (t.firstDep.isNotEmpty() || t.lastDep.isNotEmpty()) {
            meta.add("首班 " + t.firstDep + " · 末班 " + t.lastDep)
        }
        if (t.interval > 0) meta.add("约 " + t.interval + " 分钟一班")
        if (meta.isNotEmpty()) {
            BusLabel(
                meta.joinToString(" · "),
                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (t.today.isEmpty() && t.history.isNotEmpty()) {
            BusLabel(
                "今日暂无发车预测，按" + t.historyTitle + "推算",
                style = TextStyle(fontSize = 11.5.sp, color = tc(act, R.color.text_tertiary)),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ──────────────────────────── 通用小件 ────────────────────────────

/** 页面卡片：bg_surface 18dp 圆角（与旧版 card_bg_themed 同款）。 */
@Composable
private fun Card(
    modifier: Modifier = Modifier,
    padH: androidx.compose.ui.unit.Dp = 14.dp,
    padTop: androidx.compose.ui.unit.Dp = 0.dp,
    padBottom: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val act = LocalBusActivity.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(trs(act, R.color.bg_surface))
            .padding(start = padH, end = padH, top = padTop, bottom = padBottom),
        content = content,
    )
}

@Composable
private fun HDivider(act: BusActivity, startPad: androidx.compose.ui.unit.Dp = 0.dp, topPad: androidx.compose.ui.unit.Dp = 0.dp, bottomPad: androidx.compose.ui.unit.Dp = 0.dp) {
    Box(
        Modifier
            .padding(start = startPad, top = topPad, bottom = bottomPad)
            .fillMaxWidth()
            .height(0.7.dp)
            .background(tc(act, R.color.border_subtle)),
    )
}

/** 按下缩到 0.985、松开回弹 —— 旧版 pressScale 同款节奏（110ms / 140ms）。 */
@Composable
private fun Modifier.pressClickable(onClick: () -> Unit): Modifier {
    val itr = remember { MutableInteractionSource() }
    val pressed by itr.collectIsPressedAsState()
    val sc by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = if (pressed) 110 else 140),
        label = "pressScale",
    )
    return this
        .scale(sc)
        .clickable(interactionSource = itr, indication = null, onClick = onClick)
}

@Composable
private fun SectionTitle(s: String) {
    val act = LocalBusActivity.current
    BusLabel(
        s,
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_tertiary)),
        modifier = Modifier.padding(start = 4.dp, top = 13.dp, bottom = 7.dp),
    )
}

@Composable
private fun FooterHint(text: String) {
    val act = LocalBusActivity.current
    BusLabel(
        text,
        style = TextStyle(fontSize = 12.sp, color = tc(act, R.color.text_tertiary)),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun LineBadge(act: BusActivity, name: String) {
    // 12.5sp Bold、圆角 8dp、内边距 7/4/7/4、文字居中（旧版 badge() 同款）。
    // 框完全贴合文字：不再设 minWidth —— 旧版 36dp 最小宽度会把「2 路」这类短名
    // 撑出一个比字宽很多的蓝框；长名（通医专线2路）则刚好贴着。
    BusLabel(
        name ?: "",
        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = trs(act, R.color.brand)),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(trs(act, R.color.brand_soft))
            .padding(horizontal = 7.dp, vertical = 4.dp),
    )
}

@Composable
private fun StatusBadge(act: BusActivity, text: String, hot: Boolean) {
    BusLabel(
        text,
        style = TextStyle(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (hot) trs(act, R.color.brand) else tc(act, R.color.text_secondary),
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (hot) trs(act, R.color.brand_soft) else tc(act, R.color.bg_sunken))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun BackChip(act: BusActivity, onClick: () -> Unit) {
    // 用 Box + contentAlignment=Center 让「←」在 32dp 圆里真正居中。
    // 之前直接把 BusLabel 塞进 size(32.dp) 里：BasicText 的 textAlign 只管水平，
    // 垂直方向默认顶部 —— 箭头偏上，和旧版 TextView(gravity=CENTER) 对不上。
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(tc(act, R.color.bg_sunken))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BusLabel(
            "←",
            style = TextStyle(fontSize = 18.sp, color = tc(act, R.color.text_secondary)),
        )
    }
}

@Composable
private fun LoadingCard(act: BusActivity) {
    Card(padH = 16.dp, padTop = 30.dp, padBottom = 30.dp) {
        val spin = rememberInfiniteTransition(label = "spin")
        val angle by spin.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.LinearEasing)),
            label = "spinA",
        )
        Canvas(Modifier.size(22.dp).align(Alignment.CenterHorizontally)) {
            val strokeW = 2.5.dp.toPx()
            val inset = strokeW
            drawArc(
                color = trs(act, R.color.brand),
                startAngle = angle,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(strokeW, cap = StrokeCap.Round),
            )
        }
        BusLabel(
            "正在获取实时数据…",
            style = TextStyle(fontSize = 12.5.sp, color = tc(act, R.color.text_tertiary)),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun InfoCard(title: String, sub: String) {
    val act = LocalBusActivity.current
    Card(padH = 16.dp, padTop = 28.dp, padBottom = 28.dp) {
        BusLabel(
            title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = tc(act, R.color.text_primary)),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        BusLabel(
            sub,
            style = TextStyle(fontSize = 12.sp, color = tc(act, R.color.text_tertiary)),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorCard(act: BusActivity, msg: String) {
    Card(padH = 16.dp, padTop = 26.dp, padBottom = 26.dp) {
        BusLabel(
            msg,
            style = TextStyle(fontSize = 13.sp, color = tc(act, R.color.text_secondary)),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        BusLabel(
            "重试",
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = trs(act, R.color.brand)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { act.reload() }
                .padding(top = 10.dp, bottom = 6.dp),
            textAlign = TextAlign.Center,
        )
    }
}

/** 悬浮「乘车码」按钮（品牌底白字，点按打开 / 长按换渠道）。
 *  expanded=false 时收成只剩二维码图标，文字宽度随动画收放 —— 旧版 setCodeFabExpanded 同款。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CodeFab(act: BusActivity, expanded: Boolean) {
    val f by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (expanded) 260 else 220,
            easing = FastOutSlowInEasing,
        ),
        label = "fabExpand",
    )
    // 文字展开宽度只量一次：动画中每帧改约束会抖，先按样式量出「乘车码」的宽
    val density = LocalDensity.current
    val tm = rememberTextMeasurer()
    val labelW = remember(density) {
        with(density) {
            tm.measure(
                AnnotatedString("乘车码"),
                TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            ).size.width.toDp()
        }
    }
    Row(
        Modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(trs(act, R.color.brand))
            .combinedClickable(onClick = { act.openTransitCode() }, onLongClick = { act.pickTransitCode() })
            .padding(start = 16.dp, end = (16f + 4f * f).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(24.dp)) { drawQr(act, this) }
        if (f > 0.01f) {
            BusLabel(
                "乘车码",
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .padding(start = (12f * f).dp)
                    .width(labelW * f)
                    .graphicsLayer { alpha = f },
            )
        }
    }
}

private fun drawQr(act: BusActivity, scope: androidx.compose.ui.graphics.drawscope.DrawScope) {
    val u = scope.size.minDimension / 24f
    fun finder(x: Float, y: Float) {
        scope.drawRect(Color.White, topLeft = Offset(x, y), size = androidx.compose.ui.geometry.Size(8f * u, 8f * u))
        // 内挖空直接画按钮的品牌底色，等效挖空
        scope.drawRect(trs(act, R.color.brand), topLeft = Offset(x + 2f * u, y + 2f * u), size = androidx.compose.ui.geometry.Size(4f * u, 4f * u))
    }
    finder(3f * u, 3f * u)
    finder(13f * u, 3f * u)
    finder(3f * u, 13f * u)
    val dots = floatArrayOf(
        13f, 13f, 15f, 15f, 13f, 17f, 17f, 17f,
        19f, 19f, 15f, 19f, 17f, 13f, 19f, 15f
    )
    var i = 0
    while (i < dots.size) {
        scope.drawRect(
            Color.White,
            topLeft = Offset(dots[i] * u, dots[i + 1] * u),
            size = androidx.compose.ui.geometry.Size(2f * u, 2f * u),
        )
        i += 2
    }
}

/** 公交 Icon（lucide bus 矢量，换色渲染）。 */
@Composable
private fun BusIcon(act: BusActivity, modifier: Modifier, tint: Color) {
    com.itos.coui.icon.Icon(
        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_lucide_bus),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

@Composable
private fun toneGo(act: BusActivity): Color = tc(act, R.color.course_2)

/** 17 → 17 路；B1 → B1（带字母的不加「路」）。 */
internal fun displayLineName(name: String?): String {
    if (name == null || name.isEmpty()) return "线路"
    var digits = true
    for (i in name.indices) {
        if (!Character.isDigit(name[i])) { digits = false; break }
    }
    return if (digits) "$name 路" else name
}

/** 站名竖排：逐字换行。 */
private fun verticalText(s: String): String {
    if (s.isEmpty()) return ""
    val sb = StringBuilder()
    for (i in s.indices) {
        if (i > 0) sb.append('\n')
        sb.append(s[i])
    }
    return sb.toString()
}

/** 页面统一的文本入口：封装 textAlign / 溢出裁剪，样式与旧版 View 页逐项对齐。 */
@Composable
private fun BusLabel(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
) {
    val st = if (textAlign != null) style.copy(textAlign = textAlign) else style
    BasicText(text = text, modifier = modifier, style = st, maxLines = maxLines, overflow = overflow)
}

/**
 * 行程流的滚动容器 —— 照搬 alpha30 的 FlowScroll。
 *
 * 关键在 [onInterceptTouchEvent]：手指往下（想看上面）且内层已在顶部、或手指往上
 * 且内层已到底时，才把 requestDisallowInterceptTouchEvent 放开让外层页面接手；
 * 否则一律 disallow = true，让外层 couiVerticalScroll 的 scrollable 不参与
 * 这次手势 —— 旧版「里面滑不会带动页面」就是靠这一行。
 *
 * 内容用 ComposeView 承载，setContent 由调用方（FlowRowItem 的列表）提供。
 */
internal class FlowScrollView(c: android.content.Context) : android.widget.ScrollView(c) {
    private var lastY = 0f
    private val cv: androidx.compose.ui.platform.ComposeView =
        androidx.compose.ui.platform.ComposeView(c).also { v ->
            v.layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

    init {
        isVerticalScrollBarEnabled = false
        overScrollMode = android.view.View.OVER_SCROLL_NEVER
        addView(cv)
    }

    /** 供调用方设置 Compose 内容（重组时替换，ComposeView 自己 diff）。 */
    fun setContent(content: @androidx.compose.runtime.Composable () -> Unit) {
        cv.setContent(content)
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> lastY = ev.y
            android.view.MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - lastY
                lastY = ev.y
                // dy > 0 = 手指往下走（想看上面的内容）
                val handOver = (dy > 0f && scrollY <= 0) || (dy < 0f && atBottom())
                parent?.requestDisallowInterceptTouchEvent(!handOver)
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return super.onTouchEvent(ev)
    }

    /** 内容已经滚到底（内容不足一屏时恒为 true，整块交给页面滚）。 */
    private fun atBottom(): Boolean {
        val child = getChildAt(0) ?: return true
        return scrollY >= child.height - height
    }
}