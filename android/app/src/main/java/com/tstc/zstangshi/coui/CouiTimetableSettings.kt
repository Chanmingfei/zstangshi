package com.tstc.zstangshi.coui

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.picker.CalendarPicker
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.data.AcademicCalendar
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.ui.PageSlide
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

/**
 * COUI 版「课表管理 / 上课时间」二级页（替代旧 View 版 TimetableSettingsActivity 的新入口）。
 *
 * - 课表管理：按学年分组的课表列表；行点击弹出 COUI BottomSheet（开学日期 / 教学周数 / 设为当前），
 *   顶栏「管理 / 取消」进入多选删除，底部 COUI 主按钮「新建课表 / 移除所选」；
 *   新建课表用 COUI BottomSheet + 双列 WheelPicker（学年 / 学期）。
 * - 上课时间：每节时长、课间时长用 COUI 滚轮弹窗选；上午 / 下午 / 晚上节数在分组标题行 −/＋ 调节；
 *   每一节起止时间用 4 列 COUI WheelPicker 面板联动选择；右上角「保存」落盘。
 * - 整页走 PageSlide 圆角卡片进出场，与校历 / 课程编辑保持一致；所有弹窗 / 面板使用 COUI 模糊玻璃材质。
 */
class CouiTimetableSettingsActivity : ComponentActivity() {

    private var slide: PageSlide? = null
    private var changed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_MANAGER
        setContent {
            CouiZstsTheme(state) {
                CouiHost {
                    Box(Modifier.fillMaxSize()) {
                        if (mode == MODE_SCHEDULE) {
                            CouiScheduleSettingsPage(
                                onBack = { closePage() },
                                onChanged = {
                                    changed = true
                                    // 改完课表设置立刻通知主界面重读（不用等冷启动）
                                    TimetableMerge.markDirty()
                                },
                                onDone = { closePage() },
                            )
                        } else {
                            CouiTimetableManagerPage(
                                onBack = { closePage() },
                                onChanged = {
                                    changed = true
                                    // 改完课表设置（开学日期 / 教学周数 / 新建 / 删除）立刻通知主界面重读
                                    TimetableMerge.markDirty()
                                },
                            )
                        }
                    }
                }
            }
        }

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

    override fun finish() {
        setResult(if (changed) RESULT_OK else RESULT_CANCELED)
        super.finish()
    }

    /** 系统返回（无预测性回调的旧系统 / 硬件返回键）走 PageSlide 的滑出动画。 */
    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_MANAGER = "manager"
        const val MODE_SCHEDULE = "schedule"

        /** 与旧版共用同一个 requestCode，宿主 onActivityResult 无需区分新旧页面。 */
        const val REQ = LegacyKeys.REQ_TIMETABLE_SETTINGS

        fun open(host: Activity, mode: String) {
            val i = Intent(host, CouiTimetableSettingsActivity::class.java)
            i.putExtra(EXTRA_MODE, mode)
            host.startActivityForResult(i, REQ)
        }
    }
}

// ======================= 课表管理 =======================

private val MGR_MIN_DATE: LocalDate = LocalDate.of(1900, 1, 1)
private val MGR_MAX_DATE: LocalDate = LocalDate.of(2100, 12, 31)
private val YEAR_RE: Regex = Regex("(\\d{4})-(\\d{4})")

@Composable
private fun CouiTimetableManagerPage(
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val store = remember { Store(ctx.applicationContext) }

    var reloadTick by remember { mutableIntStateOf(0) }
    val list = remember(reloadTick) { store.timetableList() }
    val activeId = remember(reloadTick) { store.activeSemester() }

    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    fun reload() {
        reloadTick++
    }

    // 某张课表的设置面板
    val detailVisible = remember { mutableStateOf(false) }
    var detailTarget by remember { mutableStateOf<Timetable?>(null) }

    // 开学日期月历弹窗
    var showDateDialog by remember { mutableStateOf(false) }
    var dateDraft by remember { mutableStateOf(LocalDate.now()) }
    var dateSession by remember { mutableIntStateOf(0) }
    var dateTarget by remember { mutableStateOf<Timetable?>(null) }

    // 教学周数滚轮弹窗
    var showWeeksDialog by remember { mutableStateOf(false) }
    var weeksTarget by remember { mutableStateOf<Timetable?>(null) }
    var weeksInitial by remember { mutableIntStateOf(0) }

    // 新建课表面板
    val createVisible = remember { mutableStateOf(false) }
    var createYears by remember { mutableStateOf<List<Int>>(emptyList()) }
    var createYearIndex by remember { mutableIntStateOf(0) }
    var createTermIndex by remember { mutableIntStateOf(0) }

    // 删除确认 / 课表已存在提示
    var showDeleteDialog by remember { mutableStateOf(false) }
    var noticeText by remember { mutableStateOf<String?>(null) }

    fun openDetail(t: Timetable) {
        detailTarget = t
        detailVisible.value = true
    }

    fun openCreateSheet() {
        val now = Calendar.getInstance()
        val yearNow = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1
        val defYear = if (month >= 8) yearNow else yearNow - 1
        val defTerm = if (month in 2..7) 2 else 1
        val years = (defYear - 10..defYear + 10).toList()
        createYears = years
        createYearIndex = years.indexOf(defYear)
        createTermIndex = defTerm - 1
        createVisible.value = true
    }

    fun confirmCreate() {
        val years = createYears
        if (years.isEmpty()) return
        val year = years[createYearIndex.coerceIn(years.indices)]
        val term = createTermIndex.coerceIn(0, 1) + 1
        createVisible.value = false
        val yearKey = "$year-${year + 1}"
        val label = "第${term}学期"
        val dup = store.timetableList().firstOrNull {
            yearKeyOf(it) == yearKey && semesterLabel(it) == label
        }
        if (dup != null) {
            noticeText = "「$yearKey $label」已经存在，请先删除后再创建。"
            return
        }
        val termId = "$yearKey-$term"
        val cal = AcademicCalendar.termById(termId)
        val defStart = if (term == 1) {
            String.format(Locale.US, "%04d-09-01", year)
        } else {
            String.format(Locale.US, "%04d-03-01", year + 1)
        }
        val rawStart = if (cal != null && cal.classStart.isNotEmpty()) cal.classStart else defStart
        val monday = WeekMath.normalizeToMonday(rawStart)
        val created = store.createTimetable("$yearKey $label", monday, 20)
        created.semester.startDateTouched = true
        store.saveTimetable(created)
        onChanged()
        selecting = false
        selected = emptySet()
        reload()
    }

    val scrollState = rememberScrollState()
    val overscroll = rememberCouiOverscrollEffect()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 },
    )
    val density = LocalDensity.current

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "课表管理",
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
                    val actionText = when {
                        selecting -> "取消"
                        list.isEmpty() -> ""
                        else -> "管理"
                    }
                    if (actionText.isNotEmpty()) {
                        TopAppBarButton(
                            text = true,
                            onClick = {
                                selecting = !selecting
                                selected = emptySet()
                            },
                        ) {
                            Text(text = actionText, kind = CouiTextKind.Button, color = scheme.accent)
                        }
                    }
                },
                scrollBehavior = behavior,
                dark = dark,
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 32.dp, vertical = 14.dp),
            ) {
                if (selecting) {
                    Button(
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        onClick = { showDeleteDialog = true },
                        enabled = selected.isNotEmpty(),
                        dark = dark,
                        style = CouiButtonStyle.Primary,
                        colors = CouiButtonDefaults.primaryColors(Color(0xFFE0533F)),
                    ) {
                        Text(text = "移除所选", kind = CouiTextKind.Button)
                    }
                } else {
                    Button(
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        onClick = { openCreateSheet() },
                        dark = dark,
                        style = CouiButtonStyle.Primary,
                    ) {
                        Text(text = "＋ 新建课表", kind = CouiTextKind.Button)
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
                .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                .padding(contentPadding)
                .consumeWindowInsets(innerPadding)
                .padding(bottom = 12.dp),
        ) {
            if (list.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = "还没有课表", kind = CouiTextKind.ItemTitle, color = scheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "点下方「新建课表」创建，或去「我的」同步课表",
                        kind = CouiTextKind.ItemSummary,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                val groupsMap = LinkedHashMap<String, MutableList<Timetable>>()
                for (t in list) {
                    val y = yearKeyOf(t)
                    groupsMap.getOrPut(y) { ArrayList() }.add(t)
                }
                val keys = groupsMap.keys.sortedWith { a, b ->
                    when {
                        a.isEmpty() && b.isEmpty() -> 0
                        a.isEmpty() -> 1
                        b.isEmpty() -> -1
                        else -> b.compareTo(a)
                    }
                }
                for (key in keys) {
                    val arr = groupsMap[key] ?: continue
                    Group(title = if (key.isEmpty()) "其他课表" else "${key}学年") {
                        arr.forEachIndexed { i, t ->
                            if (i > 0) Divider()
                            val id = t.semester.id
                            ManagerRow(
                                timetable = t,
                                active = id == activeId,
                                selecting = selecting,
                                checked = id in selected,
                                onClick = {
                                    if (selecting) {
                                        selected = if (id in selected) selected - id else selected + id
                                    } else {
                                        openDetail(t)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // ── 某张课表的设置面板 ──
    detailTarget?.let { t ->
        val isActive = t.semester.id == activeId
        BottomSheet(
            visible = detailVisible,
            onDismissRequest = { detailVisible.value = false },
            dark = dark,
            colors = CouiSheetDefaults.colors(dark),
            themeTint = Color.Transparent,
            titleContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (t.semester.name.isEmpty()) "未命名课表" else t.semester.name,
                        kind = CouiTextKind.SheetTitle,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CouiCapsuleShape)
                                .background(scheme.accent.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(text = "当前", kind = CouiTextKind.GroupFooter, color = scheme.accent)
                        }
                    }
                }
            },
            leadingButton = CouiSheetButton(
                onClick = { detailVisible.value = false },
                icon = {
                    Icon(
                        imageVector = CouiIcons.Filled.Close,
                        contentDescription = "关闭",
                    )
                },
            ),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = semesterMeta(t),
                        kind = CouiTextKind.ItemSummary,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Group(
                    modifier = Modifier.padding(top = 4.dp),
                    title = null,
                ) {
                    SheetValueRow(
                        title = "开学日期",
                        value = cnDate(t.semester.startDate),
                        onClick = {
                            detailVisible.value = false
                            detailTarget = t
                            dateTarget = t
                            val initial = if (Dates.valid(t.semester.startDate)) {
                                runCatching { LocalDate.parse(t.semester.startDate) }.getOrNull()
                            } else null
                            dateDraft = (initial ?: LocalDate.now()).coerceIn(MGR_MIN_DATE, MGR_MAX_DATE)
                            dateSession++
                            showDateDialog = true
                        },
                    )
                    Divider()
                    SheetValueRow(
                        title = "教学周数",
                        value = "共 ${t.semester.totalWeeks} 周",
                        onClick = {
                            detailVisible.value = false
                            weeksTarget = t
                            weeksInitial = t.semester.totalWeeks.coerceIn(1, 30) - 1
                            showWeeksDialog = true
                        },
                    )
                }
                if (!isActive) {
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(top = 16.dp)
                            .height(44.dp),
                        onClick = {
                            store.setActiveSemester(t.semester.id)
                            onChanged()
                            detailVisible.value = false
                            reload()
                        },
                        dark = dark,
                        style = CouiButtonStyle.Primary,
                    ) {
                        Text(text = "设为当前课表", kind = CouiTextKind.Button)
                    }
                }
            }
        }
    }

    // ── 新建课表（双列滚轮面板） ──
    BottomSheet(
        visible = createVisible,
        onDismissRequest = { createVisible.value = false },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        leadingButton = CouiSheetButton(
            label = "取消",
            onClick = { createVisible.value = false },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
        titleContent = {
            Text(text = "新建课表", kind = CouiTextKind.SheetTitle, color = scheme.onSurface)
        },
        trailingButton = CouiSheetButton(
            label = "创建",
            onClick = { confirmCreate() },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
    ) {
        val years = createYears
        if (years.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp)
                        .couiPickerSelectionLines(scheme.outlineVariant)
                        .padding(vertical = CouiPickerDefaults.padding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelPicker(
                        modifier = Modifier.weight(1.35f),
                        value = createYearIndex.coerceIn(years.indices),
                        onValueChange = { createYearIndex = it },
                        valueRange = years.indices,
                        label = "学年",
                        dark = dark,
                        wrap = false,
                        formatter = { years.getOrElse(it) { 0 }.let { y -> "$y-${y + 1}学年" } },
                    )
                    WheelPicker(
                        modifier = Modifier.weight(1f),
                        value = createTermIndex.coerceIn(0, 1),
                        onValueChange = { createTermIndex = it },
                        valueRange = 0..1,
                        label = "学期",
                        dark = dark,
                        wrap = false,
                        formatter = { if (it == 0) "第1学期" else "第2学期" },
                    )
                }
            }
            Text(
                text = "创建后会自动设为当前课表，开学日期与周数可随时调整",
                kind = CouiTextKind.GroupFooter,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 8.dp),
            )
        }
    }

    // ── 弹窗：开学日期（COUI 月历选择器，选完自动归到当周周一） ──
    CouiZstsDialog(
        visible = showDateDialog,
        onDismissRequest = { showDateDialog = false },
        title = "开学日期",
        confirmAction = CouiDialogAction(
            text = "确定",
            onClick = {
                showDateDialog = false
                val target = dateTarget ?: return@CouiDialogAction
                val monday = WeekMath.normalizeToMonday(dateDraft.toString())
                if (store.updateStartDate(target.semester.id, monday)) {
                    onChanged()
                    Toast.makeText(ctx, "开学日期已改为 " + cnDate(monday), Toast.LENGTH_SHORT).show()
                    reload()
                }
            },
            style = CouiButtonStyle.Primary,
        ),
    ) {
        key(dateSession) {
            CalendarPicker(
                value = dateDraft.coerceIn(MGR_MIN_DATE, MGR_MAX_DATE),
                onValueChange = { dateDraft = it },
                dark = dark,
                minDate = MGR_MIN_DATE,
                maxDate = MGR_MAX_DATE,
            )
        }
    }

    // ── 弹窗：教学周数（单列滚轮，触摸区整宽） ──
    CouiWheelPickerDialog(
        visible = showWeeksDialog,
        title = "教学周数",
        message = "超出周次的课暂不显示",
        options = WEEKS_OPTIONS,
        initialIndex = weeksInitial,
        onDismissRequest = { showWeeksDialog = false },
        onConfirm = { idx ->
            showWeeksDialog = false
            val target = weeksTarget ?: return@CouiWheelPickerDialog
            if (store.setTotalWeeks(target.semester.id, idx + 1)) {
                onChanged()
                reload()
            }
        },
    )

    // ── 弹窗：删除所选课表 ──
    val deleteTargets = list.filter { it.semester.id in selected }
    val deleteTitle = if (deleteTargets.size == 1) {
        "删除「${semesterLabel(deleteTargets[0])}」？"
    } else {
        "删除 ${deleteTargets.size} 张课表？"
    }
    val courseCount = deleteTargets.sumOf { it.courses.size }
    val allGone = list.isNotEmpty() && deleteTargets.size == list.size
    val deleteMsg = when {
        allGone && courseCount > 0 -> "所有课表都会删除，共 $courseCount 门课程，删完就没有课表了。"
        allGone -> "所有课表都会删除，删完就没有课表了。"
        else -> "删除后无法恢复。"
    }
    CouiZstsDialog(
        visible = showDeleteDialog && deleteTargets.isNotEmpty(),
        onDismissRequest = { showDeleteDialog = false },
        title = deleteTitle,
        message = deleteMsg,
        confirmAction = CouiDialogAction(
            text = "删除",
            onClick = {
                showDeleteDialog = false
                for (t in deleteTargets) store.deleteTimetable(t.semester.id)
                selected = emptySet()
                selecting = false
                onChanged()
                reload()
            },
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(Color(0xFFE0533F)),
        ),
    )

    // ── 弹窗：课表已存在 ──
    val notice = noticeText
    CouiZstsDialog(
        visible = notice != null,
        onDismissRequest = { noticeText = null },
        title = "课表已存在",
        message = notice ?: "",
        confirmAction = CouiDialogAction(
            text = "知道了",
            onClick = { noticeText = null },
            style = CouiButtonStyle.Primary,
        ),
        dismissAction = null,
    )
}

@Composable
private fun ManagerRow(
    timetable: Timetable,
    active: Boolean,
    selecting: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    Item(
        onClick = onClick,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = semesterLabel(timetable), kind = CouiTextKind.ItemTitle, color = scheme.onSurface)
                if (active) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(scheme.accent.copy(alpha = 0.12f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(text = "当前", kind = CouiTextKind.GroupFooter, color = scheme.accent)
                    }
                }
            }
        },
        summary = {
            Text(text = semesterMeta(timetable), kind = CouiTextKind.ItemSummary, color = scheme.onSurfaceVariant)
        },
        trailing = {
            if (selecting) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .then(
                            if (checked) {
                                Modifier.background(scheme.accent)
                            } else {
                                Modifier.border(1.5.dp, scheme.outlineVariant, CircleShape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Text(text = "✓", kind = CouiTextKind.Chip, color = scheme.onAccent)
                    }
                }
            } else {
                Icon(
                    imageVector = CouiIcons.Filled.Next,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun SheetValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    Item(
        onClick = onClick,
        title = { Text(text = title, kind = CouiTextKind.ItemTitle) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = value, kind = CouiTextKind.ItemValue, color = scheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = CouiIcons.Filled.Next,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
        },
    )
}

private fun semesterLabel(t: Timetable): String {
    val n = t.semester.name
    return when {
        n.contains("第一学期") || n.contains("第1学期") -> "第1学期"
        n.contains("第二学期") || n.contains("第2学期") -> "第2学期"
        else -> n.ifEmpty { "未命名课表" }
    }
}

private fun yearKeyOf(t: Timetable): String {
    YEAR_RE.find(t.semester.name)?.let { return it.groupValues[1] + "-" + it.groupValues[2] }
    YEAR_RE.find(t.semester.id)?.let { return it.groupValues[1] + "-" + it.groupValues[2] }
    return ""
}

private fun semesterMeta(t: Timetable): String {
    val sd = t.semester.startDate
    val datePart = if (Dates.valid(sd)) {
        try {
            val p = sd.split("-")
            "${p[1].toInt()}月${p[2].toInt()}日开学"
        } catch (_: Exception) {
            "未设开学日"
        }
    } else {
        "未设开学日"
    }
    val coursePart = if (t.courses.isEmpty()) "暂无课程" else "${t.courses.size} 门课程"
    return "$datePart · 共${t.semester.totalWeeks}周 · $coursePart"
}

private fun cnDate(ymd: String?): String {
    if (!Dates.valid(ymd)) return "未设置"
    val p = (ymd ?: "").split("-")
    return try {
        p[0].toInt().toString() + "年" + p[1].toInt() + "月" + p[2].toInt() + "日"
    } catch (_: Exception) {
        "未设置"
    }
}

private val WEEKS_OPTIONS: List<String> = (1..30).map { "${it}周" }

// ======================= 通用滚轮选择弹窗 =======================

@Composable
private fun CouiWheelPickerDialog(
    visible: Boolean,
    title: String,
    options: List<String>,
    initialIndex: Int,
    onDismissRequest: () -> Unit,
    onConfirm: (Int) -> Unit,
    message: String? = null,
) {
    val dark = CouiTheme.isDark
    var index by remember(visible, initialIndex, options.size) {
        mutableIntStateOf(initialIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
    }
    CouiZstsDialog(
        visible = visible,
        title = title,
        message = message,
        onDismissRequest = onDismissRequest,
        confirmAction = CouiDialogAction(
            text = "确定",
            onClick = { onConfirm(index) },
            style = CouiButtonStyle.Primary,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                WheelPicker(
                    modifier = Modifier.fillMaxWidth(),
                    value = index.coerceIn(0, (options.size - 1).coerceAtLeast(0)),
                    onValueChange = { index = it },
                    valueRange = options.indices,
                    label = title,
                    dark = dark,
                    wrap = false,
                    visualWidth = 120.dp,
                    formatter = { options.getOrElse(it) { "" } },
                )
            }
        }
    }
}

// ======================= 上课时间 =======================

/** 上课时间草稿：group[0..2] = 上午 / 下午 / 晚上节数；starts/ends 以 1 为起始节次下标（0 占位）。 */
private class ScheduleDraft(
    val classMinutes: Int,
    val breakMinutes: Int,
    val groups: List<Int>,
    val starts: IntArray,
    val ends: IntArray,
) {
    val total: Int get() = groups[0] + groups[1] + groups[2]

    fun groupStartSec(g: Int): Int = when (g) {
        0 -> 1
        1 -> groups[0] + 1
        else -> groups[0] + groups[1] + 1
    }

    fun with(
        classMinutes: Int = this.classMinutes,
        breakMinutes: Int = this.breakMinutes,
        groups: List<Int> = this.groups,
        starts: IntArray = this.starts,
        ends: IntArray = this.ends,
    ): ScheduleDraft = ScheduleDraft(classMinutes, breakMinutes, groups, starts, ends)
}

/** 时间区间草稿：start / end 为当天分钟数，gap = 最短时长（默认一节课的分钟数）。 */
private data class TimeRangeDraft(
    val start: Int,
    val end: Int,
    val gap: Int,
    val lo: Int,
    val hi: Int,
) {
    fun pickStart(picked: Int): TimeRangeDraft {
        var ns = picked.coerceIn(lo, hi - gap)
        var ne = end
        if (ne < ns + gap) ne = minOf(hi, ns + gap)
        if (ne > hi) {
            ne = hi
            ns = minOf(ns, hi - gap)
        }
        return copy(start = ns, end = ne)
    }

    fun pickEnd(picked: Int): TimeRangeDraft {
        var ne = picked.coerceIn(start + gap, hi)
        var ns = start
        if (ns > ne - gap) ns = maxOf(lo, ne - gap)
        if (ne < ns + gap) ne = minOf(hi, ns + gap)
        return copy(start = ns, end = ne)
    }
}

private fun initialScheduleDraft(store: Store): ScheduleDraft {
    val s = store.schedule()
    var morning = s.morningCount
    var afternoon = s.afternoonCount
    var evening = s.eveningCount
    var total = morning + afternoon + evening
    if (total < ScheduleSettings.MIN_SECTIONS) {
        evening += ScheduleSettings.MIN_SECTIONS - total
    }
    total = morning + afternoon + evening
    if (total > ScheduleSettings.MAX_SECTIONS) {
        var over = total - ScheduleSettings.MAX_SECTIONS
        val arr = intArrayOf(morning, afternoon, evening)
        for (i in 2 downTo 0) {
            val cut = minOf(over, arr[i])
            arr[i] -= cut
            over -= cut
            if (over <= 0) break
        }
        morning = arr[0]
        afternoon = arr[1]
        evening = arr[2]
    }
    val groups = listOf(morning, afternoon, evening)
    val n = groups.sum()
    val starts = IntArray(n + 1)
    val ends = IntArray(n + 1)
    for (i in 1..n) {
        starts[i] = s.startMinutes(i)
        ends[i] = s.endMinutes(i)
    }
    return ScheduleDraft(s.classMinutes, s.breakMinutes, groups, starts, ends)
}

/** 在某一组（0 上午 / 1 下午 / 2 晚上）末尾插入一节；返回 null 表示后面的节次会超出当天 23:59。 */
private fun addSection(d: ScheduleDraft, g: Int): ScheduleDraft? {
    val total = d.total
    if (total >= ScheduleSettings.MAX_SECTIONS) return null
    val n = total
    val insertAt = d.groupStartSec(g) + d.groups[g]
    val prevEnd = if (insertAt > 1) d.ends[insertAt - 1] else 8 * 60
    var st = if (insertAt > 1) prevEnd + d.breakMinutes else 8 * 60
    st = st.coerceIn(0, 23 * 60 + 59)
    val en = minOf(23 * 60 + 59, st + d.classMinutes)
    var shift = 0
    if (insertAt <= n && en > d.starts[insertAt]) shift = en - d.starts[insertAt]
    val lastEnd = if (n > 0) d.ends[n] else 0
    if (lastEnd + shift > 23 * 60 + 59) return null
    val newN = n + 1
    val ns = IntArray(newN + 1)
    val ne = IntArray(newN + 1)
    var k = 1
    for (i in 1..newN) {
        if (i == insertAt) {
            ns[k] = st
            ne[k] = en
        } else {
            val src = if (i < insertAt) i else i - 1
            val delta = if (i > insertAt) shift else 0
            ns[k] = d.starts[src] + delta
            ne[k] = d.ends[src] + delta
        }
        k++
    }
    val ng = d.groups.toMutableList()
    ng[g] = ng[g] + 1
    return d.with(groups = ng, starts = ns, ends = ne)
}

/** 删除某组最后一节（不移动其他节次时间）。返回 null 表示已到最少节数或该组为空。 */
private fun removeSection(d: ScheduleDraft, g: Int): ScheduleDraft? {
    if (d.groups[g] <= 0) return null
    if (d.total <= ScheduleSettings.MIN_SECTIONS) return null
    val total = d.total
    val removeAt = d.groupStartSec(g) + d.groups[g] - 1
    val newN = total - 1
    val ns = IntArray(newN + 1)
    val ne = IntArray(newN + 1)
    var k = 1
    for (i in 1..total) {
        if (i == removeAt) continue
        ns[k] = d.starts[i]
        ne[k] = d.ends[i]
        k++
    }
    val ng = d.groups.toMutableList()
    ng[g] = ng[g] - 1
    return d.with(groups = ng, starts = ns, ends = ne)
}

private fun makeTimeRangeDraft(d: ScheduleDraft, sec: Int): TimeRangeDraft {
    val n = d.total
    if (sec < 1 || sec > n) {
        return TimeRangeDraft(8 * 60, 8 * 60 + d.classMinutes, d.classMinutes.coerceAtLeast(1), 0, 23 * 60 + 59)
    }
    val minStart = if (sec > 1) d.ends[sec - 1] else 0
    val maxEnd = if (sec < n) d.starts[sec + 1] else 23 * 60 + 59
    val curStart = d.starts[sec]
    val curEnd = d.ends[sec]
    val gap = maxOf(1, minOf(d.classMinutes, maxOf(1, curEnd - curStart)))
    val lo = minStart.coerceIn(0, 23 * 60 + 59)
    var hi = maxEnd.coerceIn(0, 23 * 60 + 59)
    if (hi < lo + gap) hi = minOf(23 * 60 + 59, lo + gap)
    val s = maxOf(lo, minOf(hi - gap, curStart))
    val e = maxOf(s + gap, minOf(hi, curEnd))
    return TimeRangeDraft(s, e, gap, lo, hi)
}

private fun applyTimeRange(d: ScheduleDraft, sec: Int, start: Int, end: Int): ScheduleDraft {
    if (sec < 1 || sec > d.total) return d
    val ns = d.starts.copyOf()
    val ne = d.ends.copyOf()
    ns[sec] = start
    ne[sec] = end
    return d.with(starts = ns, ends = ne)
}

@Composable
private fun CouiScheduleSettingsPage(
    onBack: () -> Unit,
    onChanged: () -> Unit,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val store = remember { Store(ctx.applicationContext) }

    var draft by remember { mutableStateOf(initialScheduleDraft(store)) }

    var showClassDuration by remember { mutableStateOf(false) }
    var showBreakDuration by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }

    val timeVisible = remember { mutableStateOf(false) }
    var timeSec by remember { mutableIntStateOf(1) }
    var timeDraft by remember { mutableStateOf(TimeRangeDraft(8 * 60, 8 * 60 + 45, 45, 0, 23 * 60 + 59)) }

    val classMinutesOptions = remember(draft.classMinutes) {
        (listOf(30, 40, 45, 50, 55, 60) + draft.classMinutes).distinct().sorted()
    }
    val breakMinutesOptions = remember(draft.breakMinutes) {
        (listOf(0, 5, 10, 15, 20) + draft.breakMinutes).distinct().sorted()
    }

    fun save() {
        val n = draft.total
        if (n < ScheduleSettings.MIN_SECTIONS || n > ScheduleSettings.MAX_SECTIONS) {
            Toast.makeText(
                ctx,
                "节数需在 ${ScheduleSettings.MIN_SECTIONS}-${ScheduleSettings.MAX_SECTIONS} 之间",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val base = store.schedule()
        val out = ScheduleSettings.fromJson(base.toJson())
        out.classMinutes = draft.classMinutes
        out.breakMinutes = draft.breakMinutes
        val sa = IntArray(n + 1)
        val ea = IntArray(n + 1)
        for (i in 1..n) {
            sa[i] = draft.starts[i]
            ea[i] = draft.ends[i]
        }
        out.applyRanges(sa, ea)
        if (!out.setGroupCounts(draft.groups[0], draft.groups[1], draft.groups[2])) {
            Toast.makeText(ctx, "节数设置无效", Toast.LENGTH_SHORT).show()
            return
        }
        store.saveSchedule(out)
        onChanged()
        Toast.makeText(ctx, "上课时间已更新", Toast.LENGTH_SHORT).show()
        onDone()
    }

    val scrollState = rememberScrollState()
    val overscroll = rememberCouiOverscrollEffect()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 },
    )
    val density = LocalDensity.current

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "上课时间",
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
                        text = true,
                        onClick = { save() },
                    ) {
                        Text(text = "保存", kind = CouiTextKind.Button, color = scheme.accent)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                .padding(contentPadding)
                .consumeWindowInsets(innerPadding)
                .padding(bottom = 24.dp),
        ) {
            Group(title = "时长") {
                Item(
                    title = { Text(text = "每节课时长", kind = CouiTextKind.ItemTitle) },
                    trailing = { ValueChevron("${draft.classMinutes} 分钟") },
                    onClick = { showClassDuration = true },
                )
                Divider()
                Item(
                    title = { Text(text = "课间休息时长", kind = CouiTextKind.ItemTitle) },
                    trailing = { ValueChevron("${draft.breakMinutes} 分钟") },
                    onClick = { showBreakDuration = true },
                )
            }

            val labels = listOf("上午课程节数", "下午课程节数", "晚上课程节数")
            for (g in 0..2) {
                val count = draft.groups[g]
                val startSec = draft.groupStartSec(g)
                val canMinus = count > 0 && draft.total > ScheduleSettings.MIN_SECTIONS
                val canPlus = draft.total < ScheduleSettings.MAX_SECTIONS
                Group(
                    title = labels[g],
                    headerActions = {
                        SectionStepper(
                            count = count,
                            canMinus = canMinus,
                            canPlus = canPlus,
                            onMinus = {
                                val next = removeSection(draft, g)
                                if (next == null) {
                                    Toast.makeText(
                                        ctx,
                                        "至少保留 ${ScheduleSettings.MIN_SECTIONS} 节课",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    draft = next
                                }
                            },
                            onPlus = {
                                if (draft.total >= ScheduleSettings.MAX_SECTIONS) {
                                    Toast.makeText(
                                        ctx,
                                        "最多支持 ${ScheduleSettings.MAX_SECTIONS} 节",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    val next = addSection(draft, g)
                                    if (next == null) {
                                        Toast.makeText(
                                            ctx,
                                            "后面的节次时间超出当天范围，先在对应节次调整时间",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        draft = next
                                    }
                                }
                            },
                        )
                    },
                ) {
                    if (count == 0) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = "暂无课程节次，点上方「＋」添加",
                                kind = CouiTextKind.ItemSummary,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    for (k in 0 until count) {
                        val sec = startSec + k
                        if (k > 0) Divider()
                        val range = ScheduleSettings.formatHm(draft.starts[sec]) + " - " +
                                ScheduleSettings.formatHm(draft.ends[sec])
                        Item(
                            title = { Text(text = "第${sec}节", kind = CouiTextKind.ItemTitle) },
                            trailing = { ValueChevron(range) },
                            onClick = {
                                timeSec = sec
                                timeDraft = makeTimeRangeDraft(draft, sec)
                                timeVisible.value = true
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = { showReset = true },
                    dark = dark,
                    style = CouiButtonStyle.Transparent,
                ) {
                    Text(text = "恢复学校默认作息", kind = CouiTextKind.Button)
                }
            }
        }
    }

    // ── 每节课时长 ──
    CouiWheelPickerDialog(
        visible = showClassDuration,
        title = "每节课时长",
        options = classMinutesOptions.map { "$it 分钟" },
        initialIndex = classMinutesOptions.indexOf(draft.classMinutes).coerceAtLeast(0),
        onDismissRequest = { showClassDuration = false },
        onConfirm = { idx ->
            showClassDuration = false
            val minutes = classMinutesOptions.getOrElse(idx) { draft.classMinutes }
            if (minutes != draft.classMinutes) draft = draft.with(classMinutes = minutes)
        },
    )

    // ── 课间休息时长 ──
    CouiWheelPickerDialog(
        visible = showBreakDuration,
        title = "课间休息时长",
        options = breakMinutesOptions.map { "$it 分钟" },
        initialIndex = breakMinutesOptions.indexOf(draft.breakMinutes).coerceAtLeast(0),
        onDismissRequest = { showBreakDuration = false },
        onConfirm = { idx ->
            showBreakDuration = false
            val minutes = breakMinutesOptions.getOrElse(idx) { draft.breakMinutes }
            if (minutes != draft.breakMinutes) draft = draft.with(breakMinutes = minutes)
        },
    )

    // ── 恢复默认作息确认 ──
    CouiZstsDialog(
        visible = showReset,
        onDismissRequest = { showReset = false },
        title = "恢复学校默认作息",
        message = "将覆盖当前自定义作息。",
        confirmAction = CouiDialogAction(
            text = "恢复",
            onClick = {
                showReset = false
                val def = ScheduleSettings.createDefault()
                val n = def.sectionCount()
                val starts = IntArray(n + 1)
                val ends = IntArray(n + 1)
                for (i in 1..n) {
                    starts[i] = def.startMinutes(i)
                    ends[i] = def.endMinutes(i)
                }
                draft = ScheduleDraft(
                    classMinutes = def.classMinutes,
                    breakMinutes = def.breakMinutes,
                    groups = listOf(def.morningCount, def.afternoonCount, def.eveningCount),
                    starts = starts,
                    ends = ends,
                )
                Toast.makeText(ctx, "已恢复默认，点右上角「保存」生效", Toast.LENGTH_SHORT).show()
            },
            style = CouiButtonStyle.Primary,
        ),
    )

    // ── 某一节的起止时间（4 列滚轮联动选择） ──
    BottomSheet(
        visible = timeVisible,
        onDismissRequest = { timeVisible.value = false },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        leadingButton = CouiSheetButton(
            label = "取消",
            onClick = { timeVisible.value = false },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
        titleContent = {
            Text(text = "第${timeSec}节课", kind = CouiTextKind.SheetTitle, color = scheme.onSurface)
        },
        trailingButton = CouiSheetButton(
            label = "确定",
            onClick = {
                draft = applyTimeRange(draft, timeSec, timeDraft.start, timeDraft.end)
                timeVisible.value = false
            },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
    ) {
        val td = timeDraft
        Text(
            text = "开始与结束时刻直接滚动选择，结束会自动晚于开始至少 ${td.gap} 分钟",
            kind = CouiTextKind.GroupFooter,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 2.dp, bottom = 2.dp),
        )
        val fmt: (Int) -> String = { String.format(Locale.US, "%02d", it) }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(top = 6.dp)
                    .couiPickerSelectionLines(scheme.outlineVariant, horizontalInset = 8.dp)
                    .padding(vertical = CouiPickerDefaults.padding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelPicker(
                    modifier = Modifier.weight(1f),
                    value = td.start / 60,
                    onValueChange = { h ->
                        timeDraft = timeDraft.pickStart(h * 60 + timeDraft.start % 60)
                    },
                    valueRange = 0..23,
                    label = "开始小时",
                    dark = dark,
                    wrap = false,
                    formatter = fmt,
                )
                Text(
                    text = ":",
                    kind = CouiTextKind.TopBar,
                    color = scheme.onSurface,
                    modifier = Modifier.width(10.dp),
                    textAlign = TextAlign.Center,
                )
                WheelPicker(
                    modifier = Modifier.weight(1f),
                    value = td.start % 60,
                    onValueChange = { m ->
                        timeDraft = timeDraft.pickStart(timeDraft.start / 60 * 60 + m)
                    },
                    valueRange = 0..59,
                    label = "开始分钟",
                    dark = dark,
                    wrap = false,
                    repeatIntervalMillis = 100,
                    formatter = fmt,
                )
                Text(
                    text = "—",
                    kind = CouiTextKind.TopBar,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.width(22.dp),
                    textAlign = TextAlign.Center,
                )
                WheelPicker(
                    modifier = Modifier.weight(1f),
                    value = td.end / 60,
                    onValueChange = { h ->
                        timeDraft = timeDraft.pickEnd(h * 60 + timeDraft.end % 60)
                    },
                    valueRange = 0..23,
                    label = "结束小时",
                    dark = dark,
                    wrap = false,
                    formatter = fmt,
                )
                Text(
                    text = ":",
                    kind = CouiTextKind.TopBar,
                    color = scheme.onSurface,
                    modifier = Modifier.width(10.dp),
                    textAlign = TextAlign.Center,
                )
                WheelPicker(
                    modifier = Modifier.weight(1f),
                    value = td.end % 60,
                    onValueChange = { m ->
                        timeDraft = timeDraft.pickEnd(timeDraft.end / 60 * 60 + m)
                    },
                    valueRange = 0..59,
                    label = "结束分钟",
                    dark = dark,
                    wrap = false,
                    repeatIntervalMillis = 100,
                    formatter = fmt,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ValueChevron(value: String) {
    val scheme = CouiTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = value, kind = CouiTextKind.ItemValue, color = scheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = CouiIcons.Filled.Next,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
        )
    }
}

/** 分组标题右侧的「− 数量 ＋」步进器（用于上午 / 下午 / 晚上课程节数）。 */
@Composable
private fun SectionStepper(
    count: Int,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    Row(
        modifier = Modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        StepperButton(label = "−", description = "减少", enabled = canMinus, dark = dark, onClick = onMinus)
        Text(
            text = count.toString(),
            kind = CouiTextKind.ItemTitle,
            color = if (count > 0) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(28.dp),
        )
        StepperButton(label = "＋", description = "增加", enabled = canPlus, dark = dark, onClick = onPlus)
    }
}

@Composable
private fun StepperButton(
    label: String,
    description: String,
    enabled: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .couiButtonFeedback(dark = dark, interactionSource = source, enabled = enabled)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            kind = CouiTextKind.TopBar,
            color = if (enabled) scheme.onSurfaceVariant else scheme.outlineVariant.copy(alpha = 0.5f),
        )
    }
}
