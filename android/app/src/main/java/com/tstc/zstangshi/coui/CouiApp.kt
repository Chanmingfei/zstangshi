package com.tstc.zstangshi.coui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.DayPlan
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.jw.Auth
import com.tstc.zstangshi.jw.JwSession
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.view.WindowInsetsControllerCompat
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.CouiTopAppBarScrollBehavior
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarSurface
import com.tstc.zstangshi.BusActivity
import com.tstc.zstangshi.CampusCardActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.WebViewActivity
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.ThemeRuntime

/** 教务 / 学工原站点与取件码 scheme（与旧版 HomePage 保持一致）。 */
private const val JWXT_URL = "http://jwxt.tstc.edu.cn/xtgl/index_initMenu.html"
private const val XUEGONG_URL = "http://sws.tstc.edu.cn/XGTSTC/Phone/#/login"
private const val PDD_PICKUP = "pinduoduo://com.xunmeng.pinduoduo/mdkd/package"
private const val PDD_PACKAGE = "com.xunmeng.pinduoduo"
private const val TUXI_PICKUP = "alipays://platformapi/startapp?appId=2021002175698278" +
        "&page=alipay%2Fpages%2Fmy%2Fpicker-code%2Fpicker-code%3F__id__%3D5%26__appxPageId%3D12"
private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

/**
 * 主界面页面带状态（与旧版 PageDeck 同一套模型）：
 * 四个页面按底栏顺序横向排开，[position] 是整条页面带的当前位置（可小数，单位 = 一屏宽）。
 * 0 = 首页在位，1 = 课表，2 = 成绩，3 = 我的；切页动画与返回手势都只改它。
 */
@Stable
class CouiBackState {
    /** 页面带当前位置：切页动画 / 返回手势跟手都会实时改它，各页按 (槽位 - position) 摆放。 */
    var position by mutableFloatStateOf(0f)

    /** 预测性返回手势跟手中：暂停切页动画，位置由手势直接驱动。 */
    var dragging by mutableStateOf(false)
}

/** COUI 版应用根：主题桥接 + 四页容器（底栏由 Activity 叠加原版 CapsuleDock）。 */
@Composable
internal fun CouiApp(
    state: CouiAppState,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onContentScroll: () -> Unit = {},
    backState: CouiBackState = remember { CouiBackState() },
    update: CouiUpdateController? = null,
    /** 宽窗口（窗口宽 > 高）：底栏为左侧竖排胶囊，页面留出左侧胶囊位后按正常宽度铺满。 */
    sideNav: Boolean = false,
) {
    CouiZstsTheme(state) {
        CouiRoot(state, tab, onTabChange, onContentScroll, backState, update, sideNav)
    }
}

/** 主题壳：把旧 7 套配色 / 深浅模式桥接进 COUI 主题，并同步状态栏图标明暗。 */
@Composable
fun CouiZstsTheme(state: CouiAppState, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val systemDark = isSystemInDarkTheme()
    val dark = state.isDark(systemDark)
    val palette = CouiPalettes.of(state.paletteKey)
    val scheme = remember(palette, dark, state.wallpaperEpoch) { couiSchemeFor(palette, dark) }

    DisposableEffect(state) {
        val listener: () -> Unit = { state.sync() }
        ThemeRuntime.register(listener)
        onDispose { ThemeRuntime.unregister(listener) }
    }

    SideEffect {
        try {
            val window = (context as? Activity)?.window ?: return@SideEffect
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        } catch (_: Throwable) {
            // 鸿蒙兼容层不支持时忽略，避免整个主界面组合中断
        }
    }

    CompositionLocalProvider(LocalCouiPaletteKey provides palette.key) {
        // 弹窗 / 面板 / 菜单材质不按主题强调色染色：与参考 demo 默认（CouiTheme 默认 materialTint = 透明）一致
        CouiTheme(darkTheme = dark, colorScheme = scheme) {
            content()
        }
    }
}

@Composable
private fun CouiRoot(
    state: CouiAppState,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onContentScroll: () -> Unit,
    backState: CouiBackState,
    update: CouiUpdateController? = null,
    sideNav: Boolean = false,
) {
    val scheme = CouiTheme.colorScheme
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 首页 / 课表页不显示顶栏标题：内容直接从状态栏下方开始，省出原来的顶栏高度
    val homeTopPad = statusTop + 8.dp
    val timetableTopPad = statusTop + 6.dp
    // 宽窗口（宽 > 高）底栏改为左侧竖排胶囊：页面从左侧留出胶囊位后按正常宽度铺满右侧，
    // 底部只避开系统导航条；竖窗口（高 ≥ 宽）仍是底部悬浮胶囊：
    // 胶囊以上 12dp + 胶囊 64dp + 以下 14dp = 90dp（与 v4 dockBand 一致）
    val bottomPad = if (sideNav) navBottom + 12.dp else navBottom + 90.dp

    // ── 页面带（复用旧版 PageDeck 动画）：所有页面按槽位横向排开，整条带平移 -position 屏宽 ──
    // 首页→我的时课表、成绩会真的依次掠过屏幕；页面一旦创建就保留在带子里，滚动位置不丢。
    val band = backState
    val composedTabs = remember { mutableStateListOf(tab) }
    var currentTab by remember { mutableIntStateOf(tab) }
    LaunchedEffect(tab, band.dragging) {
        if (band.dragging) return@LaunchedEffect
        if (currentTab == tab && kotlin.math.abs(band.position - tab) < 0.001f) return@LaunchedEffect
        val old = currentTab
        currentTab = tab
        // 把起点到终点之间的槽位都补出来，否则跨格平移时中间是空白（与旧版 show() 一致）
        val lo = minOf(old, tab)
        val hi = maxOf(old, tab)
        for (k in lo..hi) if (!composedTabs.contains(k)) composedTabs.add(k)
        val startPos = band.position
        val remain = kotlin.math.abs(tab - startPos)
        val dur = (290 + 45 * Math.max(0f, remain - 1f)).toLong().coerceIn(160L, 400L)
        if (remain > 0.01f) {
            val ease = Easing { DecelerateInterpolator(1.1f).getInterpolation(it) }
            // 与旧版 PageDeck.animateTo 一致：DecelerateInterpolator(1.1f)，每帧通知底栏重采玻璃
            animate(
                initialValue = startPos,
                targetValue = tab.toFloat(),
                animationSpec = tween(durationMillis = dur.toInt(), easing = ease),
            ) { value, _ ->
                band.position = value
                onContentScroll()
            }
        }
        band.position = tab.toFloat()
        withFrameNanos { }
        onContentScroll()
    }

    // 冷启动预热：首帧显示后，把尚未组合的页面逐帧提前组合好。
    // 页面一旦进入带子就常驻，第一次切底栏只需纯平移，不会在动画途中临时组合整个课表页而掉帧。
    LaunchedEffect(Unit) {
        withFrameNanos { }
        for (k in 0..3) {
            if (!composedTabs.contains(k)) composedTabs.add(k)
            withFrameNanos { }
        }
        onContentScroll()
    }

    // 页面带：四页按槽位横向排开。平板上它铺满「侧栏右侧」的内容区，手机铺满整屏；
    // 每页的 translationX 用自身宽度（= 内容区宽度）计算，切页动画 / 预测性返回在两种布局下都成立。
    val pages: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().clipToBounds().background(scheme.background)) {
            composedTabs.forEach { index ->
                key(index) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // 与旧版 PageDeck 相同：(槽位 - 当前位置) × 内容区宽度；绘制层读状态不触发重组
                                translationX = (index - band.position) * size.width
                            }
                            .background(scheme.background),
                    ) {
                        CouiTabPage(
                            index = index,
                            state = state,
                            active = index == tab,
                            homeTopPad = homeTopPad,
                            timetableTopPad = timetableTopPad,
                            bottomPad = bottomPad,
                            onSelectTab = onTabChange,
                            onContentScroll = onContentScroll,
                            update = update,
                        )
                    }
                }
            }
        }
    }
    if (sideNav) {
        // 左侧竖排胶囊由 Activity 的 CapsuleDock（同一颗液态玻璃 View）绘制，这里只留出占位；
        // 页面带在右侧按正常宽度铺满
        Row(Modifier.fillMaxSize().background(scheme.background)) {
            Spacer(Modifier.width(TabletRailWidth))
            Box(Modifier.weight(1f).fillMaxHeight()) { pages() }
        }
    } else {
        pages()
    }
}

@Composable
private fun CouiTabPage(
    index: Int,
    state: CouiAppState,
    active: Boolean,
    homeTopPad: Dp,
    timetableTopPad: Dp,
    bottomPad: Dp,
    onSelectTab: (Int) -> Unit,
    onContentScroll: () -> Unit,
    update: CouiUpdateController? = null,
) {
    when (index) {
        0 -> CouiHomePage(
            topPad = homeTopPad,
            bottomPad = bottomPad,
            onSelectTab = onSelectTab,
            onContentScroll = onContentScroll,
            dataVersion = state.dataVersion,
        )
        1 -> CouiTimetablePage(
            topPad = timetableTopPad,
            bottomPad = bottomPad,
            onContentScroll = onContentScroll,
            dataVersion = state.dataVersion,
        )
        2 -> CouiGradesPage(active = active, onContentScroll = onContentScroll)
        else -> CouiMinePage(
            state = state,
            onContentScroll = onContentScroll,
            update = update,
        )
    }
}

/** 苹果风彩色图标的 iOS 系统色（与旧版 ThemeColors.ICON_LIGHT / ICON_DARK 一致）。 */
private val APPLE_TONES_LIGHT = listOf(
    Color(0xFF007AFF), // 蓝
    Color(0xFFFF9500), // 橙
    Color(0xFF34C759), // 绿
    Color(0xFFAF52DE), // 紫
    Color(0xFFFF2D55), // 粉红
    Color(0xFF30B0C7), // 青
    Color(0xFF5856D6), // 靛
    Color(0xFFFF3B30), // 红
)
private val APPLE_TONES_DARK = listOf(
    Color(0xFF0A84FF),
    Color(0xFFFF9F0A),
    Color(0xFF30D158),
    Color(0xFFBF5AF2),
    Color(0xFFFF375F),
    Color(0xFF40C8E0),
    Color(0xFF5E5CE6),
    Color(0xFFFF453A),
)

/**
 * 首页图标配色（tone 对应旧版 HomePage 的色位）：
 * 苹果风取彩色且底色取同色低透明；其余主题一律取当前主题色 brand_soft。
 * 返回 (图标前景色, 圆角底色)。
 */
@Composable
private fun homeToneColors(tone: Int): Pair<Color, Color> {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val key = LocalCouiPaletteKey.current
    if (key == "apple") {
        val arr = if (dark) APPLE_TONES_DARK else APPLE_TONES_LIGHT
        val tint = arr[((tone % arr.size) + arr.size) % arr.size]
        return tint to tint.copy(alpha = if (dark) 0.18f else 0.12f)
    }
    if (key == com.tstc.zstangshi.ui.ThemeColors.WALLPAPER) {
        // 跟随壁纸：宫格图标用壁纸色圆底，不用强调色软底（色相随时可能变）
        val tint = if (dark) CouiPalettes.wallpaper().darkBrand else CouiPalettes.wallpaper().lightBrand
        return tint to tint.copy(alpha = if (dark) 0.18f else 0.12f)
    }
    return scheme.accent to scheme.accent.copy(alpha = 0.10f)
}

/** 带低透明圆角底的着色图标（常用功能宫格 / 校园服务列表共用）。 */
@Composable
private fun ToneSwatch(
    tone: Int,
    size: Dp = 44.dp,
    corner: Dp = 14.dp,
    iconSize: Dp = 22.dp,
    icon: @Composable (Color) -> Unit,
) {
    val (tint, soft) = homeToneColors(tone)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(soft),
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

/** 顶栏 / 页脚统一的「常用功能」宫格大卡片（v4 首页布局：4 列 × 2 行）。 */
@Composable
private fun QuickGridCard(
    onSelectTab: (Int) -> Unit,
    onOpenCalendar: () -> Unit,
) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = "常用功能",
            kind = CouiTextKind.GroupTitle,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(CouiPageDefaults.shape)
                .background(scheme.card)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                QuickCell(Modifier.weight(1f), "我的课表", tone = 0, onClick = { onSelectTab(1) }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_table_2, tint)
                }
                QuickCell(Modifier.weight(1f), "成绩", tone = 1, onClick = { onSelectTab(2) }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_chart_column, tint)
                }
                QuickCell(Modifier.weight(1f), "学分绩点", tone = 2, onClick = {
                    host?.let { CouiGpaActivity.open(it) }
                }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_graduation_cap, tint)
                }
                QuickCell(Modifier.weight(1f), "校历", tone = 3, onClick = onOpenCalendar) { tint ->
                    LucideIcon(R.drawable.ic_lucide_calendar_days, tint)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                QuickCell(Modifier.weight(1f), "选课", tone = 4, onClick = {
                    host?.let { CouiSelectionActivity.open(it) }
                }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_clipboard_list, tint)
                }
                QuickCell(Modifier.weight(1f), "班级课表", tone = 5, onClick = {
                    host?.let { CouiRecommendActivity.open(it) }
                }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_folder_plus_corner, tint)
                }
                QuickCell(Modifier.weight(1f), "实时公交", tone = 6, onClick = {
                    host?.let { BusActivity.open(it) }
                }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_bus_front, tint)
                }
                QuickCell(Modifier.weight(1f), "更多功能", tone = 7, onClick = {
                    host?.let { WebViewActivity.open(it, JWXT_URL, "教务系统") }
                }) { tint ->
                    LucideIcon(R.drawable.ic_lucide_layout_grid, tint)
                }
            }
        }
    }
}

@Composable
private fun QuickCell(
    modifier: Modifier,
    label: String,
    tone: Int,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .couiButtonFeedback(dark = CouiTheme.isDark, interactionSource = interaction, list = true)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ToneSwatch(tone = tone) { tint -> icon(tint) }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            kind = CouiTextKind.GroupFooter,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun LucideIcon(res: Int, tint: Color) {
    Icon(
        painter = painterResource(res),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun CouiHomePage(
    topPad: Dp,
    bottomPad: Dp,
    onSelectTab: (Int) -> Unit,
    onContentScroll: () -> Unit,
    dataVersion: Int = 0,
) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val store = remember { Store(ctx.applicationContext) }
    var campusSummary by remember { mutableStateOf(campusCardSummary(store)) }
    // 从校园卡 / 完美校园 / 其它页面返回时同步余额与当天课程（与旧首页 onResume 刷新一致）
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumeTick++
        campusSummary = campusCardSummary(store)
    }
    LaunchedEffect(resumeTick, campusSummary) {
        withFrameNanos { }
        onContentScroll()
    }
    val today = remember(resumeTick, dataVersion) { loadHomeToday(store) }

    // ── 下拉刷新（与旧版 HomePage 一致：本地立刻重算 + 静默向教务核对一次登录态） ──
    val density = LocalDensity.current
    val triggerPx = with(density) { 56.dp.toPx() }
    val maxPullPx = with(density) { 100.dp.toPx() }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    // 用状态对象而不是委托属性：跟手阶段只在绘制层 / 回调用，不触发整页重组
    val pullPx = remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    fun settlePull(to: Float) {
        val from = pullPx.floatValue
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = from,
                targetValue = to,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
            ) { value, _ ->
                pullPx.floatValue = value
                onContentScroll()
            }
        }
    }

    fun startRefresh() {
        if (refreshing) return
        refreshing = true
        // 本地部分立刻重画（日期 / 今日课程 / 校园卡余额）
        resumeTick++
        campusSummary = campusCardSummary(store)
        scope.launch {
            val start = SystemClock.elapsedRealtime()
            // 下拉刷新就是主动确认教务会话：只要有账号密码就强制探测一次（不受 30 秒去重限制）
            val canCheck = store.user().isNotEmpty() && store.pass().isNotEmpty()
            var loginOk = true
            if (canCheck) {
                withContext(Dispatchers.IO) {
                    try {
                        // 只登录不同步课表：会话被踢时这里会走完整 RSA 重登
                        val r = Auth.loginOnlyForce(store.user(), store.pass(), store)
                        loginOk = r.ok
                        if (!r.ok) {
                            Log.d("ZSTS", "首页刷新：教务会话失效，重登失败 ${r.message}")
                        }
                    } catch (e: Exception) {
                        loginOk = false
                        Log.d("ZSTS", "首页刷新核对登录态失败: $e")
                    }
                }
            }
            // 核对一瞬就完时保底转满（旧版会话正常 2s / 未就绪 0.6s），关掉动画后再刷新一次本地数据
            val wait = (if (canCheck) 2000L else 600L) - (SystemClock.elapsedRealtime() - start)
            if (wait > 0) delay(wait)
            resumeTick++
            campusSummary = campusCardSummary(store)
            refreshing = false
            settlePull(0f)
            // 刷新成功不弹提示（静默）；只有教务会话失效且重登失败时才提醒
            if (canCheck && !loginOk) {
                android.widget.Toast.makeText(ctx, "教务会话已失效，请到「我的」重新登录", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    val pullConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && pullPx.floatValue > 0f && !refreshing) {
                    settleJob?.cancel()
                    val next = (pullPx.floatValue + available.y).coerceAtLeast(0f)
                    val consumed = next - pullPx.floatValue
                    pullPx.floatValue = next
                    onContentScroll()
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !refreshing) {
                    settleJob?.cancel()
                    // 顶部继续下拉：带 0.5 阻尼，封顶 maxPullPx；剩余位移全部吃掉，不让列表拉伸
                    pullPx.floatValue = (pullPx.floatValue + available.y * 0.5f).coerceAtMost(maxPullPx)
                    onContentScroll()
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val px = pullPx.floatValue
                if (px > 0f && !refreshing) {
                    if (px >= triggerPx) {
                        startRefresh()
                        settlePull(triggerPx)
                    } else {
                        settlePull(0f)
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    // 校园服务统一行高：以「校园卡」（标题 + 余额小字两行）的自然高度为基准，
    // 学工系统与两个取件码行只往上对齐到它，不压缩校园卡本身。
    var cardRowH by remember { mutableIntStateOf(0) }
    val matchCardH: Modifier = if (cardRowH > 0) Modifier.height(with(density) { cardRowH.toDp() }) else Modifier

    val scrollState = rememberCouiScrollRefresh(onContentScroll)
    // 参考 COUI 长页面：标准 Column + couiVerticalScroll（COUI 越界阻尼 + 回弹，不再整屏拉伸），
    // 顶部下拉刷新仍由 nestedScroll 接管，底部越界交给 COUI OverscrollEffect。
    val overscroll = rememberCouiOverscrollEffect()
    // 首页正文单独作为顶栏渐隐模糊的采样源；模糊层是兄弟节点，不进入自身采样树（避免 RenderNode 成环）
    val homeBackdrop = rememberCouiBackdrop()

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiBackdrop(homeBackdrop)
                .nestedScroll(pullConnection)
                .graphicsLayer { translationY = pullPx.floatValue }
                .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                .padding(top = topPad, bottom = bottomPad),
        ) {
            // ── 顶部：问候语 + 今天周X · 日期 · 第 N 周 ──
            HomeGreeting(today)
            // ── 今日课程：正在上 / 下一节 / 今天没课（沿用旧首页 HomePage 顶部） ──
            HomeTodayCourses(today)
            QuickGridCard(
                onSelectTab = onSelectTab,
                onOpenCalendar = { ctx.startActivity(Intent(ctx, CouiCalendarActivity::class.java)) },
            )
            run {
                // 校园服务：图标纯着色不垫色块；其余三行与校园卡（两行）的真实高度对齐
                Group(title = "校园服务") {
                    Item(
                        modifier = Modifier.onSizeChanged { cardRowH = it.height },
                        icon = {
                            val tint = homeToneColors(0).first
                            Icon(imageVector = CouiIcons.Filled.Wallet, contentDescription = null, tint = tint)
                        },
                        trailing = { Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted) },
                        onClick = { ctx.startActivity(Intent(ctx, CampusCardActivity::class.java)) },
                        title = { Text(text = "校园卡", kind = CouiTextKind.ItemTitle) },
                        summary = { Text(text = campusSummary, kind = CouiTextKind.ItemSummary) },
                    )
                    Divider()
                    Item(
                        modifier = matchCardH,
                        icon = {
                            val tint = homeToneColors(5).first
                            Icon(imageVector = CouiIcons.Filled.Users, contentDescription = null, tint = tint)
                        },
                        trailing = { Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted) },
                        onClick = { host?.let { WebViewActivity.openXuegong(it, XUEGONG_URL, "学工系统") } },
                        title = { Text(text = "学工系统", kind = CouiTextKind.ItemTitle) },
                    )
                    Divider()
                    Row(Modifier.fillMaxWidth().then(matchCardH)) {
                        PickupCell(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            label = "兔喜取件码",
                            tone = 1,
                            iconRes = R.drawable.ic_quick_tuxi,
                            onClick = { openScheme(ctx, TUXI_PICKUP, ALIPAY_PACKAGE, "未安装支付宝") },
                        )
                        PickupCell(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            label = "拼多多取件码",
                            tone = 7,
                            iconRes = R.drawable.ic_quick_pickup,
                            onClick = { openScheme(ctx, PDD_PICKUP, PDD_PACKAGE, "未安装拼多多") },
                        )
                    }
                }
            }
            // ── 页脚：校园建筑线稿（透明底 + 主题品牌色染色，深浅色共用一张图） ──
            CampusSkyline()
        }
        // 向下滚动时顶部渐隐浮出 COUI 渐进模糊（与参考 demo 首页 CollapsingTopAppBar 同一口径），
        // 不占位、不改正文排版与滚动/点击手感
        HomeScrollFadeBlur(
            backdrop = homeBackdrop,
            scrollState = scrollState,
            height = topPad + 44.dp,
            dark = CouiTheme.isDark,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        )
        // 下拉时内容整体下移，指示器浮在露出的顶部空隙正中
        HomeRefreshIndicator(
            pullPx = { pullPx.floatValue },
            triggerPx = triggerPx,
            refreshing = refreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val band = if (refreshing) triggerPx else pullPx.floatValue
                    translationY = topPad.toPx() + ((band - 22.dp.toPx()) / 2f).coerceAtLeast(0f)
                },
        )
    }
}

/**
 * 首页下滑渐隐模糊：复刻 COUI 参考 demo 首页 CollapsingTopAppBar 的渐进模糊背景，
 * 滚动前 30dp 内从全透明渐显到完全（backgroundAlpha = contentOffsetPx / 30dp），
 * 使用原厂全高渐进曲线（gradientSpeed = 3f、参考半径 30px、底部延伸 14dp）。
 * 只绘制背景，不提供标题/搜索内容，也不改变正文布局。
 */
@Composable
private fun HomeScrollFadeBlur(
    backdrop: CouiBackdrop,
    scrollState: ScrollState,
    height: Dp,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val alpha by remember(scrollState, density.density) {
        derivedStateOf { (scrollState.value / (30f * density.density)).coerceIn(0f, 1f) }
    }
    if (alpha <= 0f) return
    TopAppBarSurface(
        modifier = modifier,
        backdrop = backdrop,
        referenceBlurRadius = with(density) { 30f.toDp() },
        bottomExtension = 14.dp,
        gradientSpeed = 3f,
        backgroundAlpha = alpha,
        dark = dark,
    ) {
        Spacer(Modifier.height(height))
    }
}

/**
 * 首页下拉刷新指示：圆环进度 / 旋转 + 文案（下拉刷新 · 松手刷新 · 正在刷新…）。
 *
 * 跟手阶段进度只在 graphicsLayer / Canvas 绘制回调里读状态，不重组整页；
 * 只有「是否露出」「是否达到松手阈值」「是否正在刷新」这些布尔切换才触发重组。
 */
@Composable
private fun HomeRefreshIndicator(
    pullPx: () -> Float,
    triggerPx: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val shown by remember { derivedStateOf { refreshing || pullPx() > 0.5f } }
    if (!shown) return
    val armed by remember { derivedStateOf { !refreshing && pullPx() >= triggerPx } }
    val scheme = CouiTheme.colorScheme
    val rotate = if (refreshing) {
        rememberInfiniteTransition(label = "home_refresh").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "home_refresh_rotate",
        ).value
    } else 0f
    Row(
        modifier = modifier.graphicsLayer {
            alpha = if (refreshing) 1f else (pullPx() / (triggerPx * 0.6f)).coerceIn(0f, 1f)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val progress = if (refreshing) 1f else (pullPx() / triggerPx).coerceIn(0f, 1f)
            val stroke = 2.2.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = scheme.outlineVariant,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            drawArc(
                color = scheme.accent,
                startAngle = if (refreshing) rotate else -90f,
                sweepAngle = if (refreshing) 270f else 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (refreshing) "正在刷新…" else if (armed) "松手刷新" else "下拉刷新",
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 取件码并排选项：纯着色图标 + 单行标题；左内边距 / 图标 / 间距与上方 Item 行完全一致，保证图标和文字纵向对齐。 */
@Composable
private fun PickupCell(
    modifier: Modifier,
    label: String,
    tone: Int,
    iconRes: Int,
    onClick: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .couiButtonFeedback(dark = CouiTheme.isDark, interactionSource = interaction, list = true)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = homeToneColors(tone).first
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            kind = CouiTextKind.ItemTitle,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 首页当天概览：问候语、日期行、今日课程（数据同旧版 HomePage.build）。 */
private class HomeToday(
    val greeting: String,
    val subline: String,
    val hasTimetable: Boolean,
    val items: List<DayPlan.Item>,
    val nowMin: Int,
)

private fun loadHomeToday(store: Store): HomeToday {
    val cal = Calendar.getInstance()
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val today = WeekMath.todayDateLabel()
    val dow = Dates.dayOfWeek(today)
    val t = store.loadTimetable()
    var weekLabel = ""
    if (t != null && Dates.valid(t.semester.startDate)) {
        val w = WeekMath.currentWeek(t.semester.startDate, t.semester.totalWeeks)
        if (w >= 1) weekLabel = " · 第 $w 周"
    }
    val dayName = "一二三四五六日"[Math.max(0, Math.min(6, dow - 1))]
    val subline = "今天周" + dayName + " · " + shortHomeDate(today) + weekLabel
    val hasTimetable = t != null && t.courses.isNotEmpty()
    val items: List<DayPlan.Item> = if (t == null || !hasTimetable) {
        emptyList()
    } else {
        val sch = store.schedule()
        sch.ensureCovers(ScheduleSettings.maxSectionUsed(t))
        val n = ScheduleSettings.MAX_SECTIONS
        val ss = IntArray(n + 1)
        val se = IntArray(n + 1)
        for (i in 1..n) {
            ss[i] = sch.startMinutes(i)
            se[i] = sch.endMinutes(i)
        }
        DayPlan.of(t, t.semester.startDate, today, ss, se).toList()
    }
    val h = cal.get(Calendar.HOUR_OF_DAY)
    val greeting = when {
        h < 6 -> "夜深了"
        h < 11 -> "早上好"
        h < 14 -> "中午好"
        h < 18 -> "下午好"
        else -> "晚上好"
    }
    return HomeToday(greeting, subline, hasTimetable, items, nowMin)
}

private fun shortHomeDate(ymd: String): String {
    val p = ymd.split("-")
    if (p.size != 3) return ymd
    return p[1].toInt().toString() + " 月 " + p[2].toInt() + " 日"
}

@Composable
private fun HomeGreeting(today: HomeToday) {
    val scheme = CouiTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
    ) {
        BasicText(
            text = today.greeting,
            style = TextStyle(
                color = scheme.onSurface,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = today.subline,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeTodayCourses(today: HomeToday) {
    val scheme = CouiTheme.colorScheme
    if (!today.hasTimetable) {
        HomeEmptyCard("还没有课表", "去「我的」同步课表")
        return
    }
    val items = today.items
    if (items.isEmpty()) {
        HomeEmptyCard("今天没课", "好好休息，或者预习一下明天的")
        return
    }
    val nowMin = today.nowMin
    var current: DayPlan.Item? = null
    var next: DayPlan.Item? = null
    for (item in items) {
        if (item.startMin <= nowMin && nowMin < item.endMin) {
            current = item
            break
        }
        if (item.startMin > nowMin) {
            next = item
            break
        }
    }
    val focus: DayPlan.Item? = current ?: next
    if (focus != null) {
        HomeFocusCard(focus, ongoing = current != null, nowMin = nowMin)
    }
    Text(
        text = "今天的课 · ${items.size} 门",
        kind = CouiTextKind.GroupTitle,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp, bottom = 8.dp),
    )
    items.forEach { item -> HomeCourseRow(item, nowMin) }
}

@Composable
private fun HomeEmptyCard(title: String, sub: String) {
    val scheme = CouiTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            .clip(CouiPageDefaults.shape)
            .background(scheme.card)
            .padding(horizontal = 16.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = scheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(text = sub, kind = CouiTextKind.ItemSummary, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun HomeFocusCard(item: DayPlan.Item, ongoing: Boolean, nowMin: Int) {
    val scheme = CouiTheme.colorScheme
    val place = item.placeLabel()
    val mins = if (ongoing) item.endMin - nowMin else item.startMin - nowMin
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            .clip(CouiPageDefaults.shape)
            .background(scheme.card)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(
            text = if (ongoing) "正在上" else "下一节",
            kind = CouiTextKind.GroupTitle,
            color = scheme.accent,
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = item.name,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = scheme.onSurface,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.timeLabel() + if (place.isEmpty()) "" else " · " + place,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (ongoing) "还剩 $mins 分钟下课" else "$mins 分钟后上课",
            kind = CouiTextKind.ItemSummary,
            color = scheme.accent,
        )
    }
}

private val HOME_COURSE_COLOR_IDS = intArrayOf(
    R.color.course_0, R.color.course_1, R.color.course_2, R.color.course_3,
    R.color.course_4, R.color.course_5, R.color.course_6, R.color.course_7,
)

@Composable
private fun HomeCourseRow(item: DayPlan.Item, nowMin: Int) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val done = item.endMin <= nowMin
    val barColor = Color(ThemeColors.color(ctx, HOME_COURSE_COLOR_IDS[Math.abs(item.colorIndex) % 8]))
    val place = item.placeLabel()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.card)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = item.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = if (done) FontWeight.Normal else FontWeight.Bold,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.timeLabel() + if (place.isEmpty()) "" else "  " + place,
                kind = CouiTextKind.GroupFooter,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val state = if (done) "已上完" else if (item.startMin <= nowMin) "进行中" else ""
        if (state.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(text = state, kind = CouiTextKind.GroupFooter, color = scheme.onSurfaceVariant)
        }
    }
}

/** 原版首页页脚的校园建筑线稿：透明底纯白线，按当前主题品牌色染色。 */
@Composable
internal fun CampusSkyline(modifier: Modifier = Modifier) {
    val scheme = CouiTheme.colorScheme
    Image(
        painter = painterResource(R.drawable.home_campus),
        contentDescription = "唐山师范学院校园",
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
            .aspectRatio(1920f / 454f),
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(scheme.accent, BlendMode.SrcIn),
    )
}

/** 校园卡小字：与旧首页 campusCard() 的展示规则一致（已登录显示余额，否则提示绑定）。 */
private fun campusCardSummary(store: Store): String {
    val bal = store.wanxiaoBalance()
    return when {
        store.wanxiaoLoggedIn() && bal >= 0 ->
            "余额 ¥" + String.format(Locale.CHINA, "%.2f", bal) + " · 完美校园"
        store.wanxiaoLoggedIn() -> "点击查看余额与消费记录"
        else -> "点击绑定完美校园"
    }
}

/**
 * 长页面滚动（Column + couiVerticalScroll）时逐帧通知底栏刷新玻璃快照：
 * 与旧版 View 的 addOnScrollChangedListener 一样实时，滚到哪玻璃就跟着变。
 */
@Composable
internal fun rememberCouiScrollRefresh(onContentScroll: () -> Unit): ScrollState {
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollState, onContentScroll) {
        snapshotFlow { scrollState.value }.collect { onContentScroll() }
    }
    return scrollState
}

/** 列表滚动时逐帧通知底栏刷新玻璃快照（首页等 Lazy 列表使用）。 */
@Composable
internal fun rememberScrollRefresh(onContentScroll: () -> Unit): LazyListState {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, onContentScroll) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { onContentScroll() }
    }
    return listState
}

/** 拉起第三方 App 的私有 scheme：先限定包名，拉不起再去掉包名兜底（与旧版一致）。 */
private fun openScheme(ctx: Context, uri: String, pkg: String, missing: String) {
    val u = Uri.parse(uri)
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, u).setPackage(pkg))
        return
    } catch (_: ActivityNotFoundException) {
        // 落到无包名重试
    } catch (_: SecurityException) {
        Toast.makeText(ctx, missing, Toast.LENGTH_SHORT).show()
        return
    }
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, u))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, missing, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(ctx, missing, Toast.LENGTH_SHORT).show()
    }
}

/**
 * 「大标题滚动折叠」长页面壳（与参考项目 DemoSettingsPage 同一套）：
 * COUI Scaffold + LargeTopAppBar（exitUntilCollapsedScrollBehavior）+ Column.couiVerticalScroll，
 * 用 COUI 的越界阻尼 / 回弹替代系统拉伸，滑到顶和底都顺滑。
 */
@Composable
internal fun CouiCollapsingScrollPage(
    title: String,
    dark: Boolean,
    background: Color,
    scrollState: ScrollState,
    behavior: CouiTopAppBarScrollBehavior,
    density: Density,
    actions: @Composable RowScope.() -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onContentScroll: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val overscroll = rememberCouiOverscrollEffect()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = title,
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = actions,
                scrollBehavior = behavior,
                dark = dark,
            )
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        val columnModifier = Modifier
            .fillMaxSize()
            .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
            .padding(contentPadding)
            .consumeWindowInsets(innerPadding)
            .padding(bottom = 90.dp + CouiPageDefaults.groupSpacing)
        if (onRefresh != null) {
            // 下拉刷新：顶栏未展开时下拉先交给折叠顶栏行为展开标题，完全展开后才开始下拉刷新
            CouiPullRefreshBox(
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
                indicatorTop = { contentPadding.calculateTopPadding() },
                canPull = { behavior.state.collapsedFraction <= 0.001f },
                onContentScroll = onContentScroll,
            ) { m ->
                Column(modifier = m.then(columnModifier), content = content)
            }
        } else {
            Column(modifier = columnModifier, content = content)
        }
    }
}

@Composable
private fun CouiGradesPage(active: Boolean, onContentScroll: () -> Unit) {
    CouiGradesScreen(active = active, onContentScroll = onContentScroll)
}
