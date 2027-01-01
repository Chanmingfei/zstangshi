package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.picker.CalendarPicker
import com.itos.coui.picker.CouiCalendarDefaults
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
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.PageSlide
import java.time.LocalDate

/**
 * COUI 版校历页（独立 Activity，带返回顶栏，不显示底栏）。
 * 整页走 PageSlide 圆角卡片进出场，返回手势跟手右移（与旧版二级页一致）。
 */
class CouiCalendarActivity : ComponentActivity() {

    private var slide: PageSlide? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        setContent {
            CouiZstsTheme(state) {
                CouiHost { CouiCalendarPage(onBack = { closePage() }) }
            }
        }

        // 整页圆角卡片进场：与系统预测性返回动画同一个圆角半径
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        s.enter()
        s.attachBack()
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
}

private const val WEEKDAY_CN = "一二三四五六日"

@Composable
private fun CouiCalendarPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val store = remember { Store(ctx.applicationContext) }

    // 学期信息来自本地课表设置（与旧版 CalendarPage 一致）
    val timetable = remember { store.loadTimetable() }
    val semesterName = timetable?.semester?.name?.takeIf { it.isNotEmpty() } ?: "本学期"
    val startDate = timetable?.semester?.startDate ?: ""
    val totalWeeks = timetable?.semester?.totalWeeks?.let { if (it <= 0) 20 else it } ?: 20
    val hasStart = Dates.valid(startDate)
    val currentWeek = if (hasStart) WeekMath.currentWeek(startDate, totalWeeks) else -1
    val semesterSummary = if (!hasStart) {
        "先到「我的」设置开学日期"
    } else {
        "第 1 周始于 $startDate · $totalWeeks 周" +
                if (currentWeek in 1..totalWeeks) " · 当前第 $currentWeek 周" else ""
    }

    val today = remember { LocalDate.now() }
    var picked by remember { mutableStateOf(today) }
    val ymd = picked.toString()
    val dow = Dates.dayOfWeek(ymd)
    val weekdayText = if (dow in 1..7) "周" + WEEKDAY_CN[dow - 1] else ""
    val weekText = if (!hasStart) {
        "未设置开学日期，无法推算教学周"
    } else {
        val w = Dates.weekOf(startDate, ymd)
        when {
            w < 1 -> "未开学"
            w > totalWeeks -> "学期已结束"
            else -> "第 $w 周" + (if (w == currentWeek) " · 本周" else "")
        }
    }

    // 提前创建 FAB 渲染器（API 34+），避免「今」按钮首次出现时现场编译材质着色器卡顿
    val fabRenderer: CouiFloatingRenderer? =
        if (Build.VERSION.SDK_INT >= 34) rememberCouiRoundFabRenderer() else null
    val calendarBase = CouiCalendarDefaults.colors(dark)
    val calendarColors = calendarBase.copy(
        foreground = scheme.onSurface,
        secondary = scheme.onSurfaceVariant,
        divider = scheme.outlineVariant,
        onAccent = scheme.onAccent,
    )

    // 大标题折叠顶栏：下滑内容时「校历」跟手缩小并移到左上角
    val scroll = rememberScrollState()
    val overscroll = rememberCouiOverscrollEffect()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(scroll)
    val density = LocalDensity.current

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "校历",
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
                scrollBehavior = behavior,
                dark = dark,
            )
        },
        floatingActionButton = {
            if (picked != today) {
                val fabModifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 24.dp)
                if (fabRenderer != null) {
                    CouiRoundFab(
                        modifier = fabModifier,
                        renderer = fabRenderer,
                        label = "今",
                        onClick = { picked = today },
                    )
                } else {
                    Button(
                        modifier = fabModifier,
                        onClick = { picked = today },
                        dark = dark,
                        style = CouiButtonStyle.Primary,
                    ) {
                        Text(text = "今", kind = CouiTextKind.Button)
                    }
                }
            }
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(scroll, overscrollEffect = overscroll)
                .padding(contentPadding)
                .consumeWindowInsets(innerPadding)
                .padding(bottom = 24.dp),
        ) {
            // 学期信息
            Group(title = "学期") {
                Item(
                    icon = {
                        Icon(
                            imageVector = CouiIcons.Filled.Certificate,
                            contentDescription = null,
                        )
                    },
                    title = { Text(text = semesterName, kind = CouiTextKind.ItemTitle) },
                    summary = { Text(text = semesterSummary, kind = CouiTextKind.ItemSummary) },
                )
            }

            // 月历（月历 + 点标题切换年月滚轮，翻月 / 选日都带 COUI 动效）
            Group(title = "月历") {
                CalendarPicker(
                    modifier = Modifier.fillMaxWidth(),
                    value = picked,
                    onValueChange = { picked = it },
                    dark = dark,
                    accent = scheme.accent,
                    today = today,
                    colors = calendarColors,
                )
            }

            // 选中那天：与原版一样只展示能推得出来的信息（星期 + 教学周）
            Group(title = "选中日期", footer = "教学周按学期开始日期推算") {
                Item(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_lucide_calendar_days),
                            contentDescription = null,
                        )
                    },
                    title = {
                        Text(
                            text = "$ymd" + (if (weekdayText.isEmpty()) "" else " · $weekdayText"),
                            kind = CouiTextKind.ItemTitle,
                        )
                    },
                    summary = { Text(text = weekText, kind = CouiTextKind.ItemSummary) },
                )
            }
        }
    }
}
