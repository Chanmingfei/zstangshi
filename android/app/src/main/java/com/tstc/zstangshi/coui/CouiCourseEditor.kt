package com.tstc.zstangshi.coui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.chip.Chip
import com.itos.coui.chip.CouiChipDefaults
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.Dialog
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Item
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.WeekRange
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.widget.TodayWidget
import java.util.Collections

/** 打开课程编辑器时带的上下文：要编辑的课程 / 时段，或新增时的星期与节次。 */
data class CourseEditRequest(
    val course: Timetable.Course? = null,
    val session: Timetable.Session? = null,
    val day: Int = 1,
    val sectionAt: Int = 0,
)

private val EDITOR_WEEK_DAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

private val EDITOR_COURSE_MAIN_IDS = intArrayOf(
    R.color.course_0, R.color.course_1, R.color.course_2, R.color.course_3,
    R.color.course_4, R.color.course_5, R.color.course_6, R.color.course_7,
)

/**
 * COUI 版课程编辑器：全屏 Sheet 面板（与 COUI 示例里的「添加闹钟」面板同款结构）。
 *
 * 顶部工具栏：取消 / 新增课程（编辑课程） / 保存；正文由面板负责滚动：
 *   1. 概况一行（周几 · 第几节 · 起止时间）；
 *   2. 课程名 / 教师 / 教室 / 校区 输入行（COUI TextField）；
 *   3. 星期 + 开始节 + 结束节 三个滚轮（COUI WheelPicker，选择线同款），下方实时预览上课 / 下课时间（如 08:00 - 09:35）；
 *   4. 上课周次 7 列格子 + 全选 / 单周 / 双周 芯片（再次点击已命中的芯片即反选清空）；
 *   5. 课程颜色 8 个色点；
 *   6. 编辑时底部「删除这门课」→ COUI Dialog 二次确认。
 * 保存后写回 Store 并刷新桌面小组件。
 */
@Composable
fun CouiCourseEditorSheet(
    request: CourseEditRequest,
    visible: MutableState<Boolean>,
    store: Store,
    timetable: Timetable,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val ctx = LocalContext.current
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val creating = request.course == null
    val totalWeeks = timetable.semester.totalWeeks.let { if (it <= 0) 20 else it }
    val schedule = remember(request) {
        store.schedule().also { it.ensureCovers(ScheduleSettings.maxSectionUsed(timetable)) }
    }
    // 节次上限跟随「我的 → 上课时间」里设置的每天节数（默认 12 节），不再写死 16 节；
    // store.schedule() 已按现有课表 ensureCovers 过，编辑超出当前节数的旧课时仍能保住原值。
    val maxSection = schedule.sectionCount().coerceAtLeast(1)

    // 目标课程 / 时段（编辑时指向原对象，新增时现场创建）
    val target: Timetable.Course = remember(request) {
        request.course ?: Timetable.Course().apply {
            key = "custom_" + System.currentTimeMillis()
            source = Timetable.SOURCE_CUSTOM
            colorIndex = timetable.courses.size % 8
        }
    }
    val ses: Timetable.Session = remember(request) {
        request.session ?: request.course?.sessions?.firstOrNull() ?: Timetable.Session()
    }

    var name by remember(request) { mutableStateOf(target.name) }
    var teacher by remember(request) {
        mutableStateOf(if (ses.teacher.isNotEmpty()) ses.teacher else target.teacher)
    }
    var room by remember(request) { mutableStateOf(ses.location) }
    var campus by remember(request) { mutableStateOf(ses.campus) }
    var colorIndex by remember(request) { mutableIntStateOf(Math.abs(target.colorIndex) % 8) }
    var day by remember(request) {
        mutableIntStateOf(
            // 新增时用点中的那一列（request.day）；Timetable.Session() 的 dayOfWeek 默认是 1，
            // 之前误读了新 Session 的默认值，导致点任意空格都默认成周一
            if (creating) request.day.coerceIn(1, 7)
            else (if (ses.dayOfWeek in 1..7) ses.dayOfWeek else request.day).coerceIn(1, 7),
        )
    }
    val start0 = if (creating) {
        (if (request.sectionAt > 0) request.sectionAt else 1).coerceIn(1, maxSection)
    } else ses.startSection.coerceIn(1, maxSection)
    var startSec by remember(request) { mutableIntStateOf(start0) }
    var endSec by remember(request) {
        mutableIntStateOf(
            (if (creating) Math.min(maxSection, start0 + 1) else ses.endSection.coerceIn(1, maxSection)),
        )
    }
    var weeks by remember(request) {
        mutableStateOf(
            if (ses.weeks.isEmpty()) {
                if (creating) (1..Math.min(16, totalWeeks)).toSet() else emptySet()
            } else ses.weeks.toSet(),
        )
    }
    var showDelete by remember(request) { mutableStateOf(false) }

    fun persist(savedMessage: String) {
        store.saveTimetable(timetable)
        // Compose 面板里的 LocalContext 可能是 ContextThemeWrapper 而非 Activity，
        // 之前 `ctx as? Activity` 为 null 时这里根本没刷新；直接用 applicationContext
        TodayWidget.refreshAll(ctx.applicationContext)
        Toast.makeText(ctx, savedMessage, Toast.LENGTH_SHORT).show()
        onSaved()
        onDismiss()
    }

    fun doSave() {
        val nm = name.trim()
        if (nm.isEmpty()) {
            Toast.makeText(ctx, "课程名不能空着", Toast.LENGTH_SHORT).show()
            return
        }
        if (weeks.isEmpty()) {
            Toast.makeText(ctx, "至少勾一周", Toast.LENGTH_SHORT).show()
            return
        }
        val s0 = Math.min(startSec, endSec)
        val s1 = Math.max(startSec, endSec)
        target.name = nm
        target.colorIndex = colorIndex
        target.colorTouched = true
        val t = teacher.trim()
        ses.teacher = t
        if (creating) target.teacher = t
        ses.location = room.trim()
        ses.campus = campus.trim()
        ses.dayOfWeek = day
        ses.startSection = s0
        ses.endSection = s1
        ses.weeks = ArrayList(weeks)
        Collections.sort(ses.weeks)
        ses.weeksRaw = WeekRange.compress(ses.weeks) + "周"
        if (creating) {
            target.sessions.add(ses)
            timetable.courses.add(target)
        }
        persist("已保存")
    }

    val s0 = Math.min(startSec, endSec)
    val s1 = Math.max(startSec, endSec)
    val allWeeks = remember(totalWeeks) { (1..totalWeeks).toSet() }
    val oddWeeks = remember(totalWeeks) { (1..totalWeeks).filter { it % 2 == 1 }.toSet() }
    val evenWeeks = remember(totalWeeks) { (1..totalWeeks).filter { it % 2 == 0 }.toSet() }

    BottomSheet(
        visible = visible,
        onDismissRequest = { onDismiss() },
        sheetHeight = LocalConfiguration.current.screenHeightDp.dp,
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        leadingButton = CouiSheetButton(
            label = "取消",
            onClick = { onDismiss() },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
        titleContent = {
            Text(
                text = if (creating) "新增课程" else "编辑课程",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
            )
        },
        trailingButton = CouiSheetButton(
            label = "保存",
            onClick = { doSave() },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
    ) {
        // 概况一行（和「添加闹钟」面板的倒计时提示同一位置与样式）
        val sectionText = if (s1 != s0) "$s0-$s1" else "$s0"
        Text(
            text = EDITOR_WEEK_DAYS[day - 1] + " · 第 " + sectionText + " 节 · " +
                    schedule.startTime(s0) + " - " + schedule.endTime(s1),
            kind = CouiTextKind.GroupFooter,
            color = scheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 12.dp),
        )

        // ── 基本信息 ──
        EditorCard(dark) {
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = name,
                onValueChange = { name = it },
                title = "课程名",
                placeholder = "如：高等数学",
                dark = dark,
            )
            Divider()
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = teacher,
                onValueChange = { teacher = it },
                title = "教师",
                placeholder = "可不填",
                dark = dark,
            )
            Divider()
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = room,
                onValueChange = { room = it },
                title = "教室",
                placeholder = "如：文8阶梯",
                dark = dark,
            )
            Divider()
            TextField(
                modifier = Modifier.fillMaxWidth(),
                value = campus,
                onValueChange = { campus = it },
                title = "校区",
                placeholder = "可不填",
                dark = dark,
            )
        }

        Spacer(Modifier.height(8.dp))

        // ── 星期 / 开始节 / 结束节：三个滚轮 ──
        EditorCard(dark) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .couiPickerSelectionLines(scheme.outlineVariant)
                        .padding(vertical = CouiPickerDefaults.padding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelPicker(
                        modifier = Modifier.weight(1f),
                        value = day - 1,
                        onValueChange = { day = it + 1 },
                        valueRange = 0..6,
                        label = "星期",
                        dark = dark,
                        formatter = { EDITOR_WEEK_DAYS[it] },
                    )
                    WheelPicker(
                        modifier = Modifier.weight(1f),
                        value = startSec - 1,
                        onValueChange = { v ->
                            startSec = v + 1
                            if (endSec < startSec) endSec = startSec
                        },
                        valueRange = 0 until maxSection,
                        label = "开始节次",
                        dark = dark,
                        formatter = { (it + 1).toString() },
                    )
                    WheelPicker(
                        modifier = Modifier.weight(1f),
                        value = endSec - 1,
                        onValueChange = { v ->
                            endSec = v + 1
                            if (startSec > endSec) startSec = endSec
                        },
                        valueRange = 0 until maxSection,
                        label = "结束节次",
                        dark = dark,
                        formatter = { (it + 1).toString() },
                    )
                }
            }
            // 上课 / 下课时间实时预览（随滚轮联动，例如 08:00 - 09:35）
            Text(
                text = schedule.startTime(s0) + " - " + schedule.endTime(s1),
                kind = CouiTextKind.ItemTitle,
                color = scheme.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "星期",
                    kind = CouiTextKind.GroupFooter,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "开始节",
                    kind = CouiTextKind.GroupFooter,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "结束节",
                    kind = CouiTextKind.GroupFooter,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // ── 上课周次 ──
        EditorCard(dark) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WeekQuickChip("全选", active = weeks == allWeeks, dark = dark) {
                        // 反选：已经全选时再点一次就全部取消
                        weeks = if (weeks == allWeeks) emptySet() else allWeeks
                    }
                    WeekQuickChip("单周", active = weeks == oddWeeks, dark = dark) {
                        weeks = if (weeks == oddWeeks) emptySet() else oddWeeks
                    }
                    WeekQuickChip("双周", active = weeks == evenWeeks, dark = dark) {
                        weeks = if (weeks == evenWeeks) emptySet() else evenWeeks
                    }
                }
                Spacer(Modifier.height(10.dp))
                val cols = 7
                val rows = (totalWeeks + cols - 1) / cols
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (c in 0 until cols) {
                            val w = r * cols + c + 1
                            if (w <= totalWeeks) {
                                val selected = weeks.contains(w)
                                val interaction = remember(w) { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                                            onClick = {
                                                weeks = if (selected) weeks - w else weeks + w
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = w.toString(),
                                        kind = CouiTextKind.ItemValue,
                                        color = if (selected) scheme.onAccent else scheme.onSurface,
                                    )
                                }
                            } else {
                                Spacer(Modifier.weight(1f).height(36.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = editorWeeksSummary(weeks),
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // ── 颜色 ──
        EditorCard(dark) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "颜色",
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (i in 0 until 8) {
                        val color = Color(ThemeColors.color(ctx, EDITOR_COURSE_MAIN_IDS[i]))
                        val selected = colorIndex == i
                        val interaction = remember(i) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .then(
                                    if (selected) Modifier.border(2.5.dp, scheme.onSurface, CircleShape)
                                    else Modifier,
                                )
                                .couiButtonFeedback(dark = dark, interactionSource = interaction)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { colorIndex = i },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(if (selected) 26.dp else 30.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                        }
                    }
                }
            }
        }

        if (!creating) {
            Spacer(Modifier.height(8.dp))
            EditorCard(dark) {
                Item(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { showDelete = true },
                    title = {
                        Text(
                            text = "删除这门课",
                            kind = CouiTextKind.ItemTitle,
                            color = Color(0xFFE0533F),
                            textAlign = TextAlign.Start,
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    CouiZstsDialog(
        visible = showDelete,
        onDismissRequest = { showDelete = false },
        title = "删除这门课？",
        message = target.name + "\n只会删掉当前的这一个时段，其他时段的课还在。",
        confirmAction = CouiDialogAction(
            text = "删除这个时段",
            onClick = {
                showDelete = false
                target.sessions.remove(ses)
                if (target.sessions.isEmpty()) timetable.courses.remove(target)
                persist("已删除")
            },
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(Color(0xFFE0533F)),
        ),
    )
}

/** 全屏面板里与「添加闹钟」页一致的圆角卡片外壳。 */
@Composable
private fun EditorCard(
    dark: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.horizontalMargin)
            .clip(CouiPageDefaults.shape)
            .background(CouiPageDefaults.themeColors(dark).card),
        content = content,
    )
}

/** 周次快捷芯片：命中对应周次集合时高亮，再点一次取消（反选）。 */
@Composable
private fun WeekQuickChip(label: String, active: Boolean, dark: Boolean, onClick: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val colors = CouiChipDefaults.colors(dark).copy(
        container = if (active) scheme.accent else scheme.accent.copy(alpha = 0.12f),
        content = if (active) scheme.onAccent else scheme.accent,
    )
    Chip(onClick = onClick, dark = dark, colors = colors) {
        Text(
            text = label,
            kind = CouiTextKind.Chip,
            color = if (active) scheme.onAccent else scheme.accent,
        )
    }
}

private fun editorWeeksSummary(picked: Set<Int>): String {
    if (picked.isEmpty()) return "还没有选周次"
    val sorted = ArrayList(picked)
    Collections.sort(sorted)
    return "已选 " + sorted.size + " 周 · " + WeekRange.compress(sorted) + "周"
}
