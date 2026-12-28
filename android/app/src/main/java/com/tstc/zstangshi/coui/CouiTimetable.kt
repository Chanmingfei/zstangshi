package com.tstc.zstangshi.coui

import android.app.Activity
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.data.WeekOverlay
import com.tstc.zstangshi.ui.ThemeColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.LinkedHashMap
import java.util.Locale
import java.util.regex.Pattern

private val WEEK_DAY_NAMES = arrayOf("一", "二", "三", "四", "五", "六", "日")

private val COURSE_MAIN_IDS = intArrayOf(
    R.color.course_0, R.color.course_1, R.color.course_2, R.color.course_3,
    R.color.course_4, R.color.course_5, R.color.course_6, R.color.course_7,
)
private val COURSE_SOFT_IDS = intArrayOf(
    R.color.course_0_soft, R.color.course_1_soft, R.color.course_2_soft, R.color.course_3_soft,
    R.color.course_4_soft, R.color.course_5_soft, R.color.course_6_soft, R.color.course_7_soft,
)

private class GridBlock(
    val rect: RectF,
    val course: Timetable.Course,
    val session: Timetable.Session,
)

internal class GridPalette(
    val bgPage: Int,
    val surface: Int,
    val line: Int,
    val textMain: Int,
    val textSub: Int,
    val accent: Int,
    val night: Boolean,
    val courseMain: IntArray,
    val courseSoft: IntArray,
)

internal class CourseDetail(
    val course: Timetable.Course,
    val session: Timetable.Session,
)

/**
 * COUI 版课表页：周次切换 + 固定表头网格 + 课程详情 / 选周底部弹层，
 * 业务数据（本地课表 / 作息 / 调停课叠加）沿用 v4 的 Store / WeekOverlay。
 */
@Composable
fun CouiTimetablePage(
    topPad: Dp,
    bottomPad: Dp,
    onContentScroll: () -> Unit,
    /** 主界面数据版本号：在别的页面（我的页同步 / 班级课表导入 / 课表管理）改过课表后 +1，这里据此立刻重读。 */
    dataVersion: Int = 0,
) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val store = remember { Store(ctx.applicationContext) }

    var reloadTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reloadTick++ }

    // 定时器/版本号任一变化都重读：别的页面改完课表（dataVersion 变化）不用等回到前台
    val timetable = remember(reloadTick, dataVersion) { store.loadTimetable() }
    val schedule = remember(reloadTick, dataVersion) {
        store.schedule().also { it.ensureCovers(ScheduleSettings.maxSectionUsed(timetable)) }
    }

    val startDate = timetable?.semester?.startDate ?: ""
    val totalWeeks = timetable?.semester?.totalWeeks?.let { if (it <= 0) 20 else it } ?: 20
    val semesterKey = timetable?.semester?.id ?: ""
    val currentWeek = remember(semesterKey, startDate, totalWeeks) {
        if (timetable == null) return@remember 1
        val w = if (Dates.valid(startDate)) WeekMath.currentWeek(startDate, totalWeeks) else 1
        w.coerceIn(1, totalWeeks)
    }
    var week by remember(semesterKey, startDate, totalWeeks) { mutableIntStateOf(currentWeek) }

    // 新增 / 编辑课程：COUI 全屏 Sheet 面板
    var editRequest by remember { mutableStateOf<CourseEditRequest?>(null) }
    val editVisible = remember { mutableStateOf(false) }
    fun openEditor(req: CourseEditRequest) {
        if (timetable == null) {
            Toast.makeText(ctx, "先同步一次课表，再手工加课", Toast.LENGTH_SHORT).show()
            return
        }
        editRequest = req
        editVisible.value = true
    }

    val backdrop = rememberCouiBackdrop()
    val fabRenderer: CouiFloatingRenderer? =
        if (Build.VERSION.SDK_INT >= 34) rememberCouiRoundFabRenderer() else null

    LaunchedEffect(week, reloadTick) {
        withFrameNanos { }
        onContentScroll()
    }

    // 学期短名（为空时留空，不再回退显示「课表」）
    val titleText = timetable?.semester?.name?.takeIf { it.isNotEmpty() }?.let { shortName(it) } ?: ""

    // 本页自己录制背景源：正文在源节点内，悬浮按钮在源节点外（避免自采样）
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().couiBackdrop(backdrop)) {
            Box(Modifier.fillMaxSize().background(scheme.background)) {
                TimetableBoard(
                    timetable = timetable,
                    schedule = schedule,
                    week = week,
                    totalWeeks = totalWeeks,
                    currentWeek = currentWeek,
                    onWeekChange = { w -> week = w.coerceIn(1, totalWeeks) },
                    backdrop = backdrop,
                    fabRenderer = fabRenderer,
                    topPad = topPad,
                    bottomPad = bottomPad,
                    showFab = false,
                    title = {
                        Text(
                            text = titleText,
                            kind = CouiTextKind.ItemTitle,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    },
                    headerActions = {
                        HeaderIconButton(
                            icon = CouiIcons.Filled.Add,
                            description = "新增课程",
                            onClick = {
                                val day = Math.max(1, Math.min(7, WeekMath.todayDayOfWeek()))
                                openEditor(CourseEditRequest(day = day))
                            },
                        )
                        HeaderIconButton(
                            icon = CouiIcons.Filled.More,
                            description = "课表管理",
                            onClick = {
                                host?.let { CouiTimetableSettingsActivity.open(it, CouiTimetableSettingsActivity.MODE_MANAGER) }
                            },
                        )
                    },
                    emptyHint = "点右上角「＋」新建，或去「我的」同步",
                    onEmptyCell = { day, section ->
                        openEditor(CourseEditRequest(day = day, sectionAt = section))
                    },
                    onEditDetail = { d ->
                        openEditor(CourseEditRequest(course = d.course, session = d.session))
                    },
                )
            }
        }

        // 课表「回到本周」悬浮按钮：翻到非当前周才显示，放在 couiBackdrop 源节点外（避免自采样）
        val showTodayFab = timetable != null && timetable.courses.isNotEmpty() && week != currentWeek
        if (showTodayFab) {
            val fabModifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = bottomPad + 12.dp)
            if (fabRenderer != null) {
                CouiRoundFab(
                    modifier = fabModifier,
                    backdrop = backdrop,
                    renderer = fabRenderer,
                    label = "本",
                    onClick = { week = currentWeek },
                )
            } else {
                Button(
                    modifier = fabModifier,
                    onClick = { week = currentWeek },
                    backdrop = backdrop,
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    Text(text = "本周", kind = CouiTextKind.Button)
                }
            }
        }
    }

    // ── 新增 / 编辑课程：COUI 全屏 Sheet 面板 ──
    val req = editRequest
    if (req != null && timetable != null) {
        CouiCourseEditorSheet(
            request = req,
            visible = editVisible,
            store = store,
            timetable = timetable,
            onDismiss = { editVisible.value = false },
            onSaved = { reloadTick++ },
        )
    }
}

/**
 * 课表「板」—— 班级课表页与主页课表共用的那套控件：
 * 周次条（上一周 / 第 N 周胶囊 / 下一周）+ 周次切换动画网格 + 选周弹层 +
 * 课程详情弹层 + 「本」回到本周悬浮按钮。
 *
 * 调用方只负责给数据和标题：
 *  - [title] 左侧标题（主页=学期短名，班级课表=班级名）
 *  - [headerActions] 右侧额外按钮（主页的＋/⋯；班级课表传空）
 *  - [onEmptyCell] 点空格（主页→新建课程；班级课表传 null）
 *  - [onEditDetail] 详情弹层里的「编辑」（主页→编辑；班级课表传 null）
 *  - [emptyHint] 没课表时的提示语
 */
@Composable
internal fun TimetableBoard(
    timetable: Timetable?,
    schedule: ScheduleSettings,
    week: Int,
    totalWeeks: Int,
    currentWeek: Int,
    onWeekChange: (Int) -> Unit,
    backdrop: CouiBackdrop,
    fabRenderer: CouiFloatingRenderer?,
    topPad: Dp,
    bottomPad: Dp,
    title: @Composable RowScope.() -> Unit,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    emptyHint: String = "",
    onEmptyCell: ((Int, Int) -> Unit)? = null,
    onEditDetail: ((CourseDetail) -> Unit)? = null,
    /** 是否在板内画「本周」悬浮按钮。主页课表把它放在 couiBackdrop 源节点外（避免自采样），传 false；班级课表没有源节点，传 true。 */
    showFab: Boolean = true,
    /** 是否在网格下方显示「未排时间课程」卡片（只有班级课表传 true；个人课表不显示、不动排版）。 */
    showUnscheduled: Boolean = false,
) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val chevronLeft = painterResource(R.drawable.ic_lucide_chevron_left)
    val chevronRight = painterResource(R.drawable.ic_lucide_chevron_right)

    val startDate = timetable?.semester?.startDate ?: ""
    val palette = GridPalette(
        bgPage = ThemeColors.color(ctx, R.color.bg_page),
        surface = ThemeColors.color(ctx, R.color.bg_surface),
        line = ThemeColors.color(ctx, R.color.border_subtle),
        textMain = ThemeColors.color(ctx, R.color.text_primary),
        textSub = ThemeColors.color(ctx, R.color.text_tertiary),
        accent = scheme.accent.toArgb(),
        night = dark,
        courseMain = IntArray(8) { ThemeColors.color(ctx, COURSE_MAIN_IDS[it]) },
        courseSoft = IntArray(8) { ThemeColors.color(ctx, COURSE_SOFT_IDS[it]) },
    )

    // 底部弹层状态
    val weekSheet = remember { mutableStateOf(false) }
    val detailSheet = remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<CourseDetail?>(null) }

    val showTodayFab = showFab && timetable != null && timetable.courses.isNotEmpty() && week != currentWeek

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPad, bottom = bottomPad),
        ) {
            // ── 页头：标题 + 周次切换 + 额外按钮 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                title()
                if (timetable != null) {
                    HeaderIconButton(
                        painter = chevronLeft,
                        description = "上一周",
                        enabled = week > 1,
                        onClick = { if (week > 1) onWeekChange(week - 1) },
                    )
                    val pillInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .height(34.dp)
                            .clip(CouiCapsuleShape)
                            .background(scheme.accent.copy(alpha = 0.12f))
                            .couiButtonFeedback(dark = dark, interactionSource = pillInteraction)
                            .clickable(
                                interactionSource = pillInteraction,
                                indication = null,
                                onClick = { weekSheet.value = true },
                            )
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "第 $week 周",
                            kind = CouiTextKind.ItemValue,
                            color = scheme.onSurface,
                        )
                    }
                    HeaderIconButton(
                        painter = chevronRight,
                        description = "下一周",
                        enabled = week < totalWeeks,
                        onClick = { if (week < totalWeeks) onWeekChange(week + 1) },
                    )
                    Spacer(Modifier.width(2.dp))
                }
                headerActions?.invoke(this)
            }

            if (timetable == null) {
                // ── 空态 ──
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(text = "还没有课表", kind = CouiTextKind.ItemTitle, color = scheme.onSurface)
                    if (emptyHint.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = emptyHint,
                            kind = CouiTextKind.ItemSummary,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(60.dp))
                }
            } else {
                // ── 课表网格（周次切换时轻微滑动 + 淡入淡出）──
                androidx.compose.animation.AnimatedContent(
                    targetState = week,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    transitionSpec = {
                        val forward = targetState > initialState
                        val slideIn = androidx.compose.animation.slideInHorizontally(
                            animationSpec = androidx.compose.animation.core.tween(220),
                        ) { width -> if (forward) width / 5 else -width / 5 }
                        val slideOut = androidx.compose.animation.slideOutHorizontally(
                            animationSpec = androidx.compose.animation.core.tween(180),
                        ) { width -> if (forward) -width / 5 else width / 5 }
                        val fadeIn = androidx.compose.animation.fadeIn(
                            animationSpec = androidx.compose.animation.core.tween(200),
                        )
                        val fadeOut = androidx.compose.animation.fadeOut(
                            animationSpec = androidx.compose.animation.core.tween(140),
                        )
                        (slideIn + fadeIn) togetherWith (slideOut + fadeOut)
                    },
                    label = "timetable-week",
                ) { shownWeek ->
                    val shownOverlay = remember(timetable, startDate, shownWeek) {
                        WeekOverlay.build(timetable, startDate, shownWeek)
                    }
                    val shownDates = remember(startDate, shownWeek) {
                        WeekMath.weekDates(startDate, shownWeek)
                    }
                    TimetableCanvas(
                        modifier = Modifier.fillMaxSize(),
                        timetable = timetable,
                        schedule = schedule,
                        overlay = shownOverlay,
                        week = shownWeek,
                        weekDates = shownDates,
                        palette = palette,
                        onCourse = { c, s ->
                            detail = CourseDetail(c, s)
                            detailSheet.value = true
                        },
                        onEmpty = { day, section ->
                            onEmptyCell?.invoke(day, section)
                        },
                        onSwipeWeek = { delta ->
                            val target = week + delta
                            if (target in 1..totalWeeks) onWeekChange(target)
                        },
                    )
                }
                // ── 实践课与未排时间的课程：网格画不出来（不是按节排的真课），在网格下方用一张卡片列出来 ──
                val unscheduled = remember(timetable, showUnscheduled) {
                    if (!showUnscheduled) emptyList()
                    else timetable?.courses?.filter { c -> c.sessions.none { s -> s.dayOfWeek in 1..7 } } ?: emptyList()
                }
                if (unscheduled.isNotEmpty()) {
                    // 右侧给「回到本周」悬浮按钮让位，避免卡片右下角被按钮遮住。
                    // 班级课表把 FAB 画在 board 外（showFab=false），所以这里还要看 showUnscheduled。
                    val fabVisible = showTodayFab || (showUnscheduled && week != currentWeek && timetable.courses.isNotEmpty())
                    val fabRoom = if (fabVisible) 64.dp else 0.dp
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp + fabRoom)
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.card)
                            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        Text(
                            text = "实践课与未排时间课程 · ${unscheduled.size} 门",
                            kind = CouiTextKind.GroupFooter,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        for (c in unscheduled) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = c.name,
                                    kind = CouiTextKind.ItemSummary,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                val sub = listOfNotNull(
                                    c.teacher.takeIf { it.isNotEmpty() },
                                    c.sessions.firstOrNull()?.location?.takeIf { it.isNotEmpty() },
                                ).joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        kind = CouiTextKind.GroupFooter,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 课表「回到本周」悬浮按钮：翻到非当前周才显示，样式与校历「今」一致
        if (showTodayFab) {
            val fabModifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = bottomPad + 12.dp)
            if (fabRenderer != null) {
                CouiRoundFab(
                    modifier = fabModifier,
                    backdrop = backdrop,
                    renderer = fabRenderer,
                    label = "本",
                    onClick = { onWeekChange(currentWeek) },
                )
            } else {
                Button(
                    modifier = fabModifier,
                    onClick = { onWeekChange(currentWeek) },
                    backdrop = backdrop,
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    Text(text = "本周", kind = CouiTextKind.Button)
                }
            }
        }

        // ── 周次选择弹层：COUI 半屏面板样式（拖动条 + 关闭 / 标题工具栏 + 卡片正文）──
        if (timetable != null) {
            val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp
            BottomSheet(
                visible = weekSheet,
                onDismissRequest = { weekSheet.value = false },
                placement = if (wide) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom,
                sheetHeight = LocalConfiguration.current.screenHeightDp.dp / 2,
                showDragHandle = true,
                dark = dark,
                colors = CouiSheetDefaults.colors(dark),
                themeTint = Color.Transparent,
                leadingButton = CouiSheetButton(
                    label = "关闭",
                    onClick = { weekSheet.value = false },
                ),
                titleContent = {
                    Text(
                        text = "选择周次",
                        kind = CouiTextKind.SheetTitle,
                        color = scheme.onSurface,
                    )
                },
            ) {
                WeekPickerContent(
                    week = week,
                    totalWeeks = totalWeeks,
                    onPick = { w ->
                        onWeekChange(w.coerceIn(1, totalWeeks))
                        weekSheet.value = false
                    },
                )
            }
        }

        // ── 课程详情弹层 ──
        val d = detail
        if (d != null) {
            CourseDetailSheet(
                detail = d,
                schedule = schedule,
                week = week,
                visible = detailSheet,
                onEdit = {
                    detailSheet.value = false
                    onEditDetail?.invoke(d)
                },
            )
        }
    }
}

@Composable
internal fun HeaderIconButton(
    icon: ImageVector? = null,
    painter: Painter? = null,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .couiButtonFeedback(dark = dark, interactionSource = interaction, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f)
        if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun WeekPickerContent(
    week: Int,
    totalWeeks: Int,
    onPick: (Int) -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val cols = 5
    val rows = (totalWeeks + cols - 1) / cols
    Group(footer = "当前第 $week 周 · 点按周次直接跳转") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (c in 0 until cols) {
                        val w = r * cols + c + 1
                        if (w <= totalWeeks) {
                            val selected = w == week
                            val interaction = remember(w) { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) scheme.accent
                                        else scheme.accent.copy(alpha = 0.10f),
                                    )
                                    .couiButtonFeedback(
                                        dark = dark,
                                        interactionSource = interaction,
                                        enabled = !selected,
                                    )
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        onClick = { onPick(w) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = w.toString(),
                                    kind = CouiTextKind.ItemTitle,
                                    color = if (selected) scheme.onAccent else scheme.onSurface,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f).height(44.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseDetailSheet(
    detail: CourseDetail,
    schedule: ScheduleSettings,
    week: Int,
    visible: androidx.compose.runtime.MutableState<Boolean>,
    onEdit: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val s = detail.session
    val c = detail.course
    val dowIdx = ((s.dayOfWeek - 1) % 7 + 7) % 7
    val sectionText = if (s.endSection != s.startSection) "${s.startSection}-${s.endSection}" else "${s.startSection}"
    val teacher = s.teacherFor(week, c.teacher)
    val subtitle = buildString {
        append("周").append(WEEK_DAY_NAMES[dowIdx]).append("  ·  第").append(sectionText).append(" 节")
        if (teacher.isNotEmpty()) append("  ·  ").append(teacher)
    }
    val color = courseMainColor(ctx, c.colorIndex)

    BottomSheet(
        visible = visible,
        onDismissRequest = { visible.value = false },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = c.name,
                    kind = CouiTextKind.SheetTitle,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                kind = CouiTextKind.ItemSummary,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CouiPageDefaults.shape)
                    .background(scheme.card)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                DetailField("时间", schedule.startTime(s.startSection) + " - " + schedule.endTime(s.endSection))
                if (s.campus.isNotEmpty()) DetailField("校区", s.campus)
                if (s.location.isNotEmpty()) DetailField("地点", s.location)
                if (s.weeksRaw.isNotEmpty()) DetailField("周次", s.weeksRaw)
                if (c.credit > 0) DetailField("学分", trimZero(c.credit))
                if (c.note.isNotEmpty()) DetailField("备注", c.note)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = onEdit,
                dark = dark,
                style = CouiButtonStyle.Primary,
            ) {
                Text(text = "编辑这门课", kind = CouiTextKind.Button)
            }
        }
    }
}

@Composable
private fun DetailField(label: String, value: String) {
    val scheme = CouiTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text = value,
            kind = CouiTextKind.ItemValue,
            color = scheme.onSurface,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f),
        )
    }
}

// ───────────────────────── 课表网格绘制 ─────────────────────────

@Composable
internal fun TimetableCanvas(
    modifier: Modifier,
    timetable: Timetable,
    schedule: ScheduleSettings,
    overlay: WeekOverlay,
    week: Int,
    weekDates: Array<String>,
    palette: GridPalette,
    onCourse: (Timetable.Course, Timetable.Session) -> Unit,
    onEmpty: (Int, Int) -> Unit,
    onSwipeWeek: (Int) -> Unit,
) {
    val density = LocalDensity.current.density
    val p = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val text = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val nowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { isAntiAlias = true } }
    val rect = remember { RectF() }
    val headH = 34f * density
    val slotW = 46f * density

    // 必须裁剪到画布边界：下方用 nativeCanvas.drawColor 铺底色，DrawScope 默认不裁剪，
    // 不裁剪时底色会溢出整个窗口、把上方的页头（顶栏）盖掉（只在滚动动画带图层时被裁住）。
    Canvas(
        modifier = modifier.clipToBounds().pointerInput(timetable, schedule, overlay, week, weekDates) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downPos = down.position
                var totalX = 0f
                var totalY = 0f
                var dragging = false
                var lastChange = down
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    lastChange = change
                    if (!change.pressed) break
                    totalX += change.positionChange().x
                    totalY += change.positionChange().y
                    if (!dragging && kotlin.math.abs(totalX) > viewConfiguration.touchSlop &&
                        kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.3f
                    ) {
                        dragging = true
                    }
                    if (dragging) change.consume()
                }
                if (dragging) {
                    if (kotlin.math.abs(totalX) > 56.dp.toPx()) {
                        onSwipeWeek(if (totalX < 0f) 1 else -1)
                    }
                } else if (lastChange.pressed.not()) {
                    // 普通点击：命中课程块 → 详情；否则落空格 → 新增课程
                    val w = size.width
                    val h = size.height
                    if (w > 0 && h > 0) {
                        val n = schedule.sectionCount().coerceAtLeast(1)
                        val blocks = computeBlocks(
                            timetable, overlay, week, w, h, density, headH, slotW, n,
                        )
                        val hit = blocks.lastOrNull { it.rect.contains(downPos.x, downPos.y) }
                        if (hit != null) {
                            onCourse(hit.course, hit.session)
                        } else if (downPos.x >= slotW && downPos.y >= headH) {
                            val cw = (w - slotW) / 7f
                            val ch = (h - headH) / n.toFloat()
                            val day = ((downPos.x - slotW) / cw).toInt() + 1
                            val section = ((downPos.y - headH) / ch).toInt() + 1
                            if (day in 1..7 && section in 1..n) onEmpty(day, section)
                        }
                    }
                }
            }
        },
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 0 || h <= 0) return@Canvas
        val canvas = drawContext.canvas.nativeCanvas
        val cw = (w - slotW) / 7f
        val n = schedule.sectionCount().coerceAtLeast(1)
        val ch = (h - headH) / n.toFloat()
        val gridTop = headH

        // 背景
        canvas.drawColor(palette.bgPage)

        // 星期表头
        p.color = palette.surface
        rect.set(0f, 0f, w.toFloat(), headH)
        canvas.drawRect(rect, p)
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        val todayDow = Dates.dayOfWeek(WeekMath.todayDateLabel())
        for (i in 1..7) {
            val cx = slotW + (i - 0.5f) * cw
            val isToday = i == todayDow
            text.textSize = 12f * density
            text.color = if (isToday) palette.accent else palette.textMain
            canvas.drawText("周" + WEEK_DAY_NAMES[i - 1], cx, headH * 0.52f, text)
            text.textSize = 9.5f * density
            text.color = if (isToday) palette.accent else palette.textSub
            val d = if (weekDates.size >= i) weekDates[i - 1] else ""
            if (d.isNotEmpty()) canvas.drawText(d, cx, headH * 0.86f, text)
        }

        // 斑马纹
        p.color = if (palette.night) 0x0DFFFFFF else 0x08000000
        for (i in 0 until n) {
            if (i % 2 == 1) continue
            val top = gridTop + i * ch
            canvas.drawRect(slotW, top, w.toFloat(), top + ch, p)
        }

        // 网格线
        p.color = palette.line
        p.style = Paint.Style.FILL
        p.strokeWidth = Math.max(1f, density * 0.6f)
        for (i in 0..n) {
            val y = gridTop + i * ch
            canvas.drawLine(0f, y, w.toFloat(), y, p)
        }
        for (i in 0..7) {
            val x = slotW + i * cw
            canvas.drawLine(x, gridTop, x, h.toFloat(), p)
        }

        // 节次栏
        text.typeface = Typeface.DEFAULT
        for (s in 1..n) {
            val top = gridTop + (s - 1) * ch
            text.textSize = 11f * density
            text.color = palette.textMain
            canvas.drawText(s.toString(), slotW / 2f, top + ch * 0.42f, text)
            text.textSize = 7.5f * density
            text.color = palette.textSub
            canvas.drawText(schedule.startTime(s), slotW / 2f, top + ch * 0.68f, text)
            canvas.drawText(schedule.endTime(s), slotW / 2f, top + ch * 0.86f, text)
        }

        // 课程块
        val blocks = computeBlocks(timetable, overlay, week, w, h, density, headH, slotW, n)
        val radius = 9f * density
        for (b in blocks) {
            val r = b.rect
            val idx = Math.abs(b.course.colorIndex) % 8
            val main = palette.courseMain[idx]
            val softRaw = palette.courseSoft[idx]
            p.color = if (palette.night) withAlpha(softRaw, 0x2E) else softRaw
            canvas.drawRoundRect(r, radius, radius, p)
            // 左侧色条
            p.color = main
            rect.set(r.left, r.top, r.left + 2.5f * density, r.bottom)
            canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, p)

            // 课程名
            text.textAlign = Paint.Align.LEFT
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = 10f * density
            text.color = main
            val tx = r.left + 6f * density
            val maxW = r.width() - 9f * density
            val lines = wrapText(text, b.course.name, maxW, 2)
            var ty = r.top + 12f * density
            for (ln in lines) {
                canvas.drawText(ln, tx, ty, text)
                ty += 11f * density
            }
            // 教室
            if (r.height() > 34f * density && b.session.location.isNotEmpty()) {
                text.typeface = Typeface.DEFAULT
                text.textSize = 8.5f * density
                text.color = palette.textSub
                val loc = wrapText(text, b.session.location, maxW, 1)
                if (loc.isNotEmpty()) canvas.drawText(loc[0], tx, ty + 1f * density, text)
            }
            text.textAlign = Paint.Align.CENTER
        }

        // 当日时间指针
        drawNowLine(canvas, nowPaint, schedule, palette.accent, density, weekDates, gridTop, slotW, cw, ch, n, w, h)
    }
}

private fun computeBlocks(
    timetable: Timetable?,
    overlay: WeekOverlay?,
    week: Int,
    w: Int,
    h: Int,
    density: Float,
    headH: Float,
    slotW: Float,
    sectionCount: Int,
): List<GridBlock> {
    if (timetable == null || w <= 0 || h <= 0) return emptyList()
    val cw = (w - slotW) / 7f
    val ch = (h - headH) / sectionCount.coerceAtLeast(1).toFloat()
    val inset = 1.5f * density
    val grouped = LinkedHashMap<String, MutableList<Pair<Timetable.Course, Timetable.Session>>>()
    for (c in timetable.courses) {
        for (s in c.sessions) {
            // 未排时间的课（dayOfWeek=0）不上网格（会画到左侧屏幕外）
            if (s.dayOfWeek !in 1..7) continue
            if (!s.isActive(week)) continue
            if (overlay != null && overlay.cancelled[s] != null) continue
            val key = "${s.dayOfWeek}:${s.startSection}-${s.endSection}"
            grouped.getOrPut(key) { ArrayList() }.add(c to s)
        }
    }
    val out = ArrayList<GridBlock>()
    for (list in grouped.values) {
        val count = list.size
        for (i in 0 until count) {
            val (c, s) = list[i]
            val left0 = slotW + (s.dayOfWeek - 1) * cw
            val top0 = headH + (s.startSection - 1) * ch
            val right0 = left0 + cw
            val bottom0 = headH + s.endSection * ch
            val partW = (right0 - left0) / count
            val left = left0 + i * partW + inset
            val r = RectF(left, top0 + inset, left + partW - inset * 2f, bottom0 - inset)
            out.add(GridBlock(r, c, s))
        }
    }
    return out
}

private fun drawNowLine(
    canvas: android.graphics.Canvas,
    paint: Paint,
    schedule: ScheduleSettings,
    accent: Int,
    density: Float,
    weekDates: Array<String>,
    gridTop: Float,
    slotW: Float,
    cw: Float,
    ch: Float,
    n: Int,
    w: Int,
    h: Int,
) {
    val today = SimpleDateFormat("MM/dd", Locale.US).format(java.util.Date())
    var dayIndex = -1
    for (i in weekDates.indices) {
        if (weekDates[i] == today) {
            dayIndex = i + 1
            break
        }
    }
    if (dayIndex < 0) return
    val now = Calendar.getInstance()
    val minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    var section = 0
    for (s in 1..n) {
        if (minutes >= schedule.startMinutes(s) && minutes < schedule.endMinutes(s)) {
            section = s
            break
        }
    }
    if (section == 0) return
    val span = Math.max(1, schedule.endMinutes(section) - schedule.startMinutes(section))
    val progress = (minutes - schedule.startMinutes(section)).toFloat() / span.toFloat()
    val y = gridTop + (section - 1 + progress) * ch
    val left = slotW + (dayIndex - 1) * cw
    val right = left + cw
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f * density
    paint.color = accent
    canvas.drawLine(left, y, right, y, paint)
    paint.style = Paint.Style.FILL
    canvas.drawCircle(left + 1f * density, y, 3.5f * density, paint)
}

private fun wrapText(paint: Paint, s: String?, maxW: Float, max: Int): MutableList<String> {
    val out = ArrayList<String>()
    if (s.isNullOrEmpty() || maxW <= 0f) return out
    val cur = StringBuilder()
    var acc = 0f
    for (i in s.indices) {
        val ch = s[i]
        val cwid = paint.measureText(ch.toString())
        if (acc + cwid > maxW && cur.isNotEmpty()) {
            out.add(cur.toString())
            if (out.size == max) {
                val last = out[max - 1]
                out[max - 1] = last.substring(0, Math.max(1, last.length - 1)) + "…"
                return out
            }
            cur.setLength(0)
            acc = 0f
        }
        cur.append(ch)
        acc += cwid
    }
    if (cur.isNotEmpty()) out.add(cur.toString())
    return out
}

private fun withAlpha(color: Int, alpha: Int): Int = (alpha shl 24) or (color and 0x00FFFFFF)

private fun courseMainColor(ctx: android.content.Context, idx: Int): Color =
    Color(ThemeColors.color(ctx, COURSE_MAIN_IDS[Math.abs(idx) % 8]))

private fun shortName(name: String): String {
    var s = name.replace("学年", "").replace(" ", "")
    val m = Pattern.compile("(\\d{4})-(\\d{4})").matcher(s)
    if (m.find()) {
        val a = m.group(1).orEmpty()
        val b = m.group(2).orEmpty()
        if (a.length >= 4 && b.length >= 4) {
            s = m.replaceFirst(a.substring(2) + "-" + b.substring(2))
        }
    }
    return s
}

private fun trimZero(v: Double): String =
    if (v == Math.floor(v)) v.toInt().toString() else v.toString()
