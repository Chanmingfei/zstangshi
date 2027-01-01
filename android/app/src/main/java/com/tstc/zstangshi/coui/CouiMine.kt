package com.tstc.zstangshi.coui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.picker.CalendarPicker
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.CouiTextFieldDefaults
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.tstc.zstangshi.BuildConfig
import com.tstc.zstangshi.CampusCardActivity
import com.tstc.zstangshi.LegalActivity
import com.tstc.zstangshi.LoginActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.WebViewActivity
import com.tstc.zstangshi.data.AcademicCalendar
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.jw.JwClient
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.notif.Api36
import com.tstc.zstangshi.notif.BathCodeNotification
import com.tstc.zstangshi.notif.FocusController
import com.tstc.zstangshi.notif.FocusPlan
import com.tstc.zstangshi.notif.HarmonyLive
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.TimetableBackup
import com.tstc.zstangshi.wanxiao.WanxiaoClient
import com.tstc.zstangshi.widget.TodayWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** 同步课表时从教务抓到的新课表 + 它没有开学日时的兜底开学日。 */
private class SyncFresh(val fresh: Timetable, val fallbackStart: String)

/** 「我的」页一次读取的全部本地展示快照（与旧版 MinePage.build / refreshAccount 同源）。 */
private class MineSnapshot(
    val logged: Boolean,
    val name: String,
    val subline: String,
    val tag: String,
    val initial: String,
    val meta: String,
    val autoLogin: Boolean,
    val timetableLabel: String,
    val hasTimetable: Boolean,
    val startDate: String,
    val totalWeeks: Int,
    val sectionCount: Int,
    val xgRemember: Boolean,
    val xgUserLabel: String,
    val wxLogged: Boolean,
    val wxWho: String,
)

private fun loadMineSnapshot(store: Store): MineSnapshot {
    val logged = store.user().isNotEmpty() && store.pass().isNotEmpty()
    val studentName = store.studentName(store.user())
    val masked = maskMineNo(store.user())
    val title = if (logged) {
        if (studentName.isEmpty()) (if (masked.isEmpty()) "已登录" else masked) else studentName
    } else "未登录"
    val sub = if (logged) {
        if (studentName.isEmpty()) "教务会话已登录" else masked
    } else "登录后可同步课表与成绩"

    val t = store.loadTimetable()
    // 自动校正开学日：只针对教务学期（2026-2027-1 这类 id）且用户没手动改过的，
    // 自建 / 复制课表（custom_ 开头）的开学日由用户在课表管理里定，校历不能覆盖（同旧版）
    if (t != null && !t.semester.id.startsWith("custom_") && !t.semester.startDateTouched) {
        var term = AcademicCalendar.termById(t.semester.id)
        if (term == null) term = AcademicCalendar.termFor(WeekMath.todayDateLabel())
        if (term != null && term.classStart.isNotEmpty() && term.classStart != t.semester.startDate) {
            t.semester.startDate = WeekMath.normalizeToMonday(term.classStart)
            store.setStartDate(t.semester.id, t.semester.startDate)
        }
    }
    val last = store.lastSync()
    val meta = when {
        t != null && t.courses.isNotEmpty() ->
            "本地课表 ${t.courses.size} 门 · " + (if (last > 0) "上次同步 " + mineAgo(last) else "从未同步")
        t != null ->
            "当前课表「${if (t.semester.name.isEmpty()) "未命名课表" else t.semester.name}」暂无课程，可在课表页添加"
        else -> "还没有课表，登录教务同步"
    }
    val sch = store.schedule()
    val wxLogged = store.wanxiaoLoggedIn()
    val wxWho = if (wxLogged) {
        val n = store.wanxiaoName()
        val m = store.wanxiaoMobile()
        if (n.isNotEmpty()) n else if (m.length == 11) maskMineNo(m) else "已绑定"
    } else "未绑定"
    return MineSnapshot(
        logged = logged,
        name = title,
        subline = sub,
        tag = if (logged) "已登录" else "访客",
        initial = if (studentName.isEmpty()) "唐" else studentName.substring(0, 1),
        meta = meta,
        autoLogin = store.autoLogin(),
        timetableLabel = when {
            t == null -> "未创建"
            t.semester.name.isEmpty() -> "未命名课表"
            else -> t.semester.name
        },
        hasTimetable = t != null,
        startDate = mineCnDate(t?.semester?.startDate),
        totalWeeks = t?.semester?.totalWeeks ?: 20,
        sectionCount = sch.sectionCount(),
        xgRemember = store.xuegongAutoLogin(),
        xgUserLabel = store.xuegongUser().let { if (it.isEmpty()) "未设置" else maskMineNo(it) },
        wxLogged = wxLogged,
        wxWho = wxWho,
    )
}

private fun maskMineNo(no: String): String {
    if (no.length < 8) return no
    return no.substring(0, 4) + "****" + no.substring(no.length - 4)
}

private fun mineCnDate(ymd: String?): String {
    if (!Dates.valid(ymd)) return "未设置"
    val p = (ymd ?: "").split("-")
    return try {
        p[0].toInt().toString() + "年" + p[1].toInt() + "月" + p[2].toInt() + "日"
    } catch (_: Exception) {
        "未设置"
    }
}

private fun mineAgo(ts: Long): String {
    val min = (System.currentTimeMillis() - ts) / 60000
    if (min < 1) return "刚刚"
    if (min < 60) return "$min 分钟前"
    val h = min / 60
    if (h < 24) return "$h 小时前"
    return "${h / 24} 天前"
}

/** 教务没给开学日时，用教务处校历第 1 周周一兜底（校历没覆盖再到今天所在周周一）。 */
private fun mineGuessStart(t: Timetable): String {
    var term = AcademicCalendar.termById(t.semester.id)
    if (term == null) term = AcademicCalendar.termFor(WeekMath.todayDateLabel())
    if (term != null && term.classStart.isNotEmpty()) return WeekMath.normalizeToMonday(term.classStart)
    return WeekMath.normalizeToMonday(WeekMath.todayDateLabel())
}

/**
 * COUI 版「我的」页：账号卡（登录 / 同步 / 自动登录）、课表设置、课表备份、学工系统、
 * 校园卡（完美校园）、外观与主题配色、桌面小组件、课程焦点通知、关于。
 *
 * 业务动作全部沿用旧版已有实现（JwClient / TimetableMerge / FocusController / Api36 /
 * TimetableBackup / UpdateSheet），界面、弹层、选择器全部走 COUI 组件。
 */
@Composable
internal fun CouiMinePage(
    state: CouiAppState,
    onContentScroll: () -> Unit,
    update: CouiUpdateController? = null,
) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val store = remember { Store(ctx.applicationContext) }
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val density = LocalDensity.current
    val palette = CouiPalettes.of(state.paletteKey)
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "5.0.0"
    }
    val scrollState = rememberCouiScrollRefresh(onContentScroll)
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { scrollState.maxValue > 0 })
    val scope = rememberCoroutineScope()

    // ── 本地数据快照：进入页面、ON_RESUME（登录 / 设置 / 校园卡 / 系统设置页返回）、数据版本变化时重读 ──
    var tick by remember { mutableIntStateOf(0) }
    val dataVer = state.dataVersion
    val snap = remember(tick, dataVer) { loadMineSnapshot(store) }

    // ── 弹窗状态（统一用 COUI Dialog；草稿值放父级，退场动画期间不会被重置） ──
    var showDateDialog by remember { mutableStateOf(false) }
    var dateDraft by remember { mutableStateOf(LocalDate.now()) }
    var dateSession by remember { mutableIntStateOf(0) }
    var showWeeksDialog by remember { mutableStateOf(false) }
    var weeksIndex by remember { mutableIntStateOf(0) }
    var showXgDialog by remember { mutableStateOf(false) }
    var showUnbindDialog by remember { mutableStateOf(false) }
    var paletteMenuExpanded by remember { mutableStateOf(false) }
    var xgUserDraft by remember { mutableStateOf("") }
    var xgPassDraft by remember { mutableStateOf("") }
    var xgPassVisible by remember { mutableStateOf(false) }

    // ── 同步课表 ──
    var syncing by remember { mutableStateOf(false) }
    var showSyncChoice by remember { mutableStateOf(false) }
    var syncTargetName by remember { mutableStateOf("") }
    var pendingSync by remember { mutableStateOf<SyncFresh?>(null) }
    val syncItems = remember {
        listOf(CouiSingleChoiceItem(0, "覆盖导入"), CouiSingleChoiceItem(1, "合并导入"))
    }

    // ── 课程焦点通知（鸿蒙专版为「课程实况窗」） ──
    val harmonyEdition = BuildConfig.HARMONY
    val focusSupported = FocusController.liveSupported(ctx)
    // 鸿蒙常驻倒计时形态没有「实况窗权限」这个开关，设置页不展示该行
    val liveMode = !harmonyEdition || HarmonyLive.mode(ctx) == HarmonyLive.MODE_LIVE
    val fc = remember { FocusController(ctx) }
    var focusEnabled by remember { mutableStateOf(FocusController.isEnabled(ctx)) }
    var notifyOk by remember { mutableStateOf(focusSupported && fc.notifyPermissionOk()) }
    var promotedOk by remember { mutableStateOf(focusSupported && notifyOk && fc.canPostPromoted()) }
    var alarmOk by remember { mutableStateOf(focusSupported && fc.exactAlarmOk()) }
    var leadMin by remember { mutableIntStateOf(FocusController.leadMinutes(ctx)) }
    var hasHidden by remember { mutableStateOf(focusSupported && fc.hasHidden()) }
    var focusPending by remember { mutableStateOf(false) }
    var showPromotedGuide by remember { mutableStateOf(false) }
    var showLeadDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    val leadItems = remember {
        FocusController.LEAD_OPTIONS.map { CouiSingleChoiceItem(it, FocusController.leadLabel(it)) }
    }
    val previewItems = remember {
        listOf(
            CouiSingleChoiceItem(0, "还没上课（课程名 + 地点）"),
            CouiSingleChoiceItem(1, "已上课（倒计时）"),
        )
    }

    fun reloadFocus() {
        if (!focusSupported) return
        focusEnabled = FocusController.isEnabled(ctx)
        notifyOk = fc.notifyPermissionOk()
        promotedOk = notifyOk && fc.canPostPromoted()
        alarmOk = fc.exactAlarmOk()
        leadMin = FocusController.leadMinutes(ctx)
        hasHidden = fc.hasHidden()
    }

    fun toastAlarmHint() {
        if (!alarmOk) Toast.makeText(ctx, "未允许精确闹钟，提醒可能晚几分钟", Toast.LENGTH_LONG).show()
    }

    // 普通通知运行时权限：授权回来后若还缺「焦点通知（AppOp）」就弹引导去系统设置
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifyOk = fc.notifyPermissionOk()
        if (granted && focusSupported) {
            promotedOk = fc.canPostPromoted()
            if (promotedOk) {
                fc.setEnabled(true)
                focusEnabled = true
                focusPending = false
                toastAlarmHint()
            } else {
                showPromotedGuide = true
            }
        } else {
            focusPending = false
        }
    }

    fun onFocusToggle(enable: Boolean = !focusEnabled) {
        if (!focusSupported) return
        if (!enable) {
            focusPending = false
            fc.setEnabled(false)
            focusEnabled = false
            return
        }
        when {
            !notifyOk -> {
                focusPending = true
                permLauncher.launch(Api36.PERM_NOTIFICATIONS)
            }
            !promotedOk -> {
                focusPending = true
                showPromotedGuide = true
            }
            else -> {
                focusPending = false
                fc.setEnabled(true)
                focusEnabled = true
                toastAlarmHint()
            }
        }
    }

    // ── 同步课表（与旧版 MinePage.doSync 一致：登录校验 → 抓课表 → 覆盖 / 合并导入） ──
    fun applySync(mode: Int) {
        val f = pendingSync ?: return
        showSyncChoice = false
        syncing = true
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    val current = store.loadTimetable()
                    val count: Int
                    if (current == null) {
                        if (f.fresh.semester.startDate.isEmpty()) f.fresh.semester.startDate = f.fallbackStart
                        store.saveTimetable(f.fresh)
                        count = f.fresh.courses.size
                    } else {
                        if (current.semester.startDate.isEmpty()) current.semester.startDate = f.fallbackStart
                        count = if (mode == 0) {
                            TimetableMerge.overwriteCourses(current, f.fresh)
                        } else {
                            TimetableMerge.mergeCourses(current, f.fresh)
                        }
                        store.saveTimetableKeepActive(current)
                    }
                    try {
                        TodayWidget.refreshAll(ctx)
                        FocusController(ctx).reconcile()
                    } catch (_: Throwable) {
                    }
                    if (mode == 0) "已覆盖导入 $count 门课" else "已合并导入，新增 $count 门课"
                } catch (e: Exception) {
                    "导入失败：${e.message}"
                }
            }
            syncing = false
            pendingSync = null
            tick++
            reloadFocus()
            // 导入完成：让主页课表 tab 等其它页面立刻重读（不用等回前台）
            TimetableMerge.markDirty()
            state.bumpData()
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun doSync() {
        val u = store.user()
        val p = store.pass()
        syncing = true
        Toast.makeText(ctx, "正在同步课表…", Toast.LENGTH_SHORT).show()
        scope.launch {
            val out: Any = withContext(Dispatchers.IO) {
                try {
                    val c = JwClient(store)
                    val login = c.login(u, p)
                    if (!login.ok) return@withContext (login.message.ifEmpty { "登录失败" })
                    if (login.studentName.isNotEmpty()) store.setStudentName(login.studentName, store.user())
                    val tt = c.fetchTimetable()
                    if (!tt.ok) return@withContext (tt.message.ifEmpty { "同步失败" })
                    val fresh = tt.timetable ?: return@withContext "没有拿到课表"
                    val oldStart = store.startDate(tt.semesterId)
                    val fallback = if (oldStart.isEmpty()) mineGuessStart(fresh) else oldStart
                    SyncFresh(fresh, fallback)
                } catch (e: Exception) {
                    "同步出错：${e.message}"
                }
            }
            if (out is SyncFresh) {
                syncing = false
                pendingSync = out
                val current = store.loadTimetable()
                syncTargetName = current?.semester?.name?.takeIf { it.isNotEmpty() }
                    ?: out.fresh.semester.name.takeIf { it.isNotEmpty() } ?: "当前课表"
                showSyncChoice = true
            } else {
                syncing = false
                Toast.makeText(ctx, out as String, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun beginSync() {
        if (syncing) return
        // 会话没就绪：开了自动登录就在「同步中」里后台登录并等待，不跳登录页；
        // 没开自动登录才走原登录页流程（后台登录完成后由 onResume 的 runPending 续上）。
        if (!JwSession.isReady()) {
            if (host != null && JwSession.ensureAutoLogin(ctx.applicationContext, store)) {
                syncing = true
                Toast.makeText(ctx, "正在登录教务并同步课表…", Toast.LENGTH_SHORT).show()
                scope.launch {
                    while (!JwSession.isReady() && JwSession.isLoggingIn()) delay(150L)
                    if (!JwSession.isReady()) {
                        syncing = false
                        Toast.makeText(
                            ctx,
                            JwSession.message.takeIf { it.isNotEmpty() } ?: "教务登录失败，请到「我的」重新登录",
                            Toast.LENGTH_LONG,
                        ).show()
                        return@launch
                    }
                    doSync()
                }
                return
            }
            if (host == null) {
                Toast.makeText(ctx, "教务登录状态已失效，请稍后重试", Toast.LENGTH_SHORT).show()
                return
            }
            JwSession.request(host, Runnable { beginSync() })
            return
        }
        doSync()
    }

    // 从登录页 / 课表设置 / 校园卡 / 系统通知设置回来：续上焦点通知授权并重读本地数据
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (focusPending) {
            focusPending = false
            if (focusSupported && fc.notifyPermissionOk() && fc.canPostPromoted()) {
                fc.setEnabled(true)
                Toast.makeText(ctx, "课程焦点通知已开启", Toast.LENGTH_SHORT).show()
            }
        }
        tick++
        reloadFocus()
    }

    fun onLoginClick() {
        if (host == null) return
        host.startActivity(Intent(host, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_RETURN, true))
    }

    fun onToggleAutoLogin(enable: Boolean = !snap.autoLogin) {
        if (enable && store.pass().isEmpty()) {
            Toast.makeText(ctx, "先登录一次并记住密码，才能自动登录", Toast.LENGTH_SHORT).show()
            return
        }
        store.setAutoLogin(enable)
        Toast.makeText(
            ctx,
            if (enable) "下次打开直接自动登录" else "已关闭自动登录，下次要先登录",
            Toast.LENGTH_SHORT,
        ).show()
        tick++
    }

    fun onToggleXuegong(enable: Boolean = !snap.xgRemember) {
        if (!enable) {
            store.setXuegongRemember(false)
            store.setXuegongDenied(true)
            store.clearXuegongPass()
            Toast.makeText(ctx, "已关闭，不再自动填写学工密码", Toast.LENGTH_SHORT).show()
            tick++
            return
        }
        if (store.xuegongUser().isEmpty() || store.xuegongPass().isEmpty()) {
            xgUserDraft = store.xuegongUser()
            xgPassDraft = store.xuegongPass()
            xgPassVisible = false
            showXgDialog = true
            return
        }
        store.setXuegongRemember(true)
        store.setXuegongDenied(false)
        Toast.makeText(ctx, "已开启，打开学工系统将自动登录", Toast.LENGTH_SHORT).show()
        tick++
    }

    fun pinWidget() {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            if (mgr == null || !mgr.isRequestPinAppWidgetSupported) {
                Toast.makeText(ctx, "请在桌面长按 → 小组件里添加「今日课程」", Toast.LENGTH_LONG).show()
                return
            }
            val cn = ComponentName(ctx, TodayWidget::class.java)
            if (!mgr.requestPinAppWidget(cn, null, null)) {
                Toast.makeText(ctx, "请在桌面长按 → 小组件里添加「今日课程」", Toast.LENGTH_LONG).show()
            }
        } catch (_: Throwable) {
            Toast.makeText(ctx, "请在桌面长按 → 小组件里添加「今日课程」", Toast.LENGTH_LONG).show()
        }
    }

    CouiCollapsingScrollPage(
        title = "我的",
        dark = dark,
        background = scheme.background,
        scrollState = scrollState,
        behavior = behavior,
        density = density,
    ) {
        // ── 账号卡 ──
        Group(footer = snap.meta) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(scheme.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = snap.initial, kind = CouiTextKind.ItemTitle, color = scheme.onAccent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(text = snap.name, kind = CouiTextKind.ItemTitle, color = scheme.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text(text = snap.subline, kind = CouiTextKind.ItemSummary, color = scheme.onSurfaceVariant)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.accent.copy(alpha = if (dark) 0.20f else 0.10f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(text = snap.tag, kind = CouiTextKind.GroupFooter, color = scheme.accent)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        text = if (snap.logged) "重新登录" else "登录教务",
                        onClick = { onLoginClick() },
                        style = CouiButtonStyle.Secondary,
                        dark = dark,
                    )
                    Button(
                        modifier = Modifier.weight(1f),
                        text = if (syncing) "同步中…" else "同步课表",
                        onClick = { beginSync() },
                        enabled = !syncing,
                        style = CouiButtonStyle.Primary,
                        dark = dark,
                    )
                }
            }
            Divider()
            MineSwitchRow(title = "自动登录", checked = snap.autoLogin) { onToggleAutoLogin(it) }
        }

        // ── 课表设置（与课表页右上角「⋯」打开的同一个「课表管理」页） ──
        Group(title = "课表设置") {
            MineNavItem(title = "课表管理", value = snap.timetableLabel) {
                host?.let { CouiTimetableSettingsActivity.open(it, CouiTimetableSettingsActivity.MODE_MANAGER) }
            }
            if (snap.hasTimetable) {
                Divider()
                MineNavItem(title = "开学日期", value = snap.startDate) {
                    dateDraft = parseMineDate(store.loadTimetable()?.semester?.startDate)
                    dateSession++
                    showDateDialog = true
                }
                Divider()
                MineNavItem(title = "教学周数", value = "共 ${snap.totalWeeks} 周") {
                    weeksIndex = (snap.totalWeeks.coerceIn(1, 30)) - 1
                    showWeeksDialog = true
                }
                Divider()
                MineNavItem(title = "上课时间", value = "共 ${snap.sectionCount} 节") {
                    host?.let { CouiTimetableSettingsActivity.open(it, CouiTimetableSettingsActivity.MODE_SCHEDULE) }
                }
            } else {
                Divider()
                MineNavItem(title = "上课时间", value = "共 ${snap.sectionCount} 节") {
                    host?.let { CouiTimetableSettingsActivity.open(it, CouiTimetableSettingsActivity.MODE_SCHEDULE) }
                }
            }
        }

        // ── 课表备份 ──
        Group(title = "课表备份") {
            MineNavItem(title = "导出全部课表", value = "JSON") {
                host?.let { TimetableBackup.startExport(it, store) }
            }
            Divider()
            MineNavItem(title = "导入课表", value = "从备份文件恢复") {
                host?.let { TimetableBackup.startImport(it) }
            }
        }

        // ── 学工系统设置 ──
        Group(title = "学工系统设置") {
            MineSwitchRow(title = "记住密码", checked = snap.xgRemember) { onToggleXuegong(it) }
            Divider()
            MineNavItem(title = "更新学工账号密码", value = snap.xgUserLabel) {
                xgUserDraft = store.xuegongUser()
                xgPassDraft = store.xuegongPass()
                xgPassVisible = false
                showXgDialog = true
            }
        }

        // ── 校园卡（完美校园） ──
        Group(title = "校园卡（完美校园）") {
            MineNavItem(title = "余额与消费记录", value = snap.wxWho) {
                CampusCardActivity.open(ctx)
            }
            Divider()
            MineNavItem(title = "打开支付宝校园码", value = "与官方 App 并存") {
                WanxiaoClient.openAlipayCampusCode(ctx)
            }
            if (snap.wxLogged) {
                Divider()
                MineNavItem(title = "解绑完美校园", value = "清除本地凭据") { showUnbindDialog = true }
            }
        }

        // ── 外观：深浅模式 + 主题配色同一板块；配色用参考项目普通弹出菜单（每项前带该主题色点） ──
        Group(title = "外观") {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth(),
                    labels = listOf("浅色", "深色", "跟随系统"),
                    selectedIndex = state.modeIndex(),
                    onSelected = { state.setModeByIndex(it) },
                    // 抬手才提交：拖动过程中不立刻切主题，松手才切
                    commitOnRelease = true,
                )
            }
            Divider()
            MineMenuPreference(
                title = "主题配色",
                value = palette.name,
                expanded = paletteMenuExpanded,
                onExpandedChange = { paletteMenuExpanded = it },
                items = CouiPalettes.all.map { p ->
                    CouiMenuItem(
                        value = p.key,
                        text = p.name,
                        icon = PaletteDotIcon,
                        iconTint = if (dark) p.darkBrand else p.lightBrand,
                        selected = p.key == state.paletteKey,
                    )
                },
                onItemClick = { item -> state.setPalette(item.value) },
            )
        }

        // ── 桌面小组件 ──
        Group(title = "桌面小组件") {
            MineNavItem(title = "添加今日课程", value = "钉到桌面") { pinWidget() }
            Divider()
            MineNavItem(title = "刷新小组件") {
                try {
                    TodayWidget.refreshAll(ctx)
                    Toast.makeText(ctx, "已刷新", Toast.LENGTH_SHORT).show()
                } catch (_: Throwable) {
                    Toast.makeText(ctx, "当前系统不支持桌面小组件刷新", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // ── 课程焦点通知（超级岛 / 流体云；鸿蒙版为「课程实况窗」） ──
        if (!focusSupported) {
            Group(title = if (harmonyEdition) "课程实况窗" else "课程焦点通知") {
                if (harmonyEdition) {
                    MineNavItem(title = "当前不可用", value = "请先允许通知")
                } else {
                    MineNavItem(title = "当前系统不支持", value = "需 Android 16+")
                }
            }
        } else {
            Group(title = if (harmonyEdition) "课程实况窗" else "课程焦点通知") {
                MineSwitchRow(
                    title = if (harmonyEdition) "启用课程实况窗" else "启用课程焦点通知",
                    checked = focusEnabled,
                ) { onFocusToggle(it) }
                Divider()
                if (harmonyEdition) {
                    // 鸿蒙兼容层不一定有实况协议：把当前「协议直连 / 常驻倒计时」写清楚，免得用户以为没生效
                    MineNavItem(title = "显示形态", value = HarmonyLive.modeName(ctx))
                    Text(
                        text = HarmonyLive.modeHint(ctx),
                        kind = CouiTextKind.GroupFooter,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                    )
                    Divider()
                }
                MineNavItem(
                    title = "通知权限",
                    value = if (notifyOk) "已允许" else "未允许 · 去开启",
                    valueAccent = !notifyOk,
                ) {
                    if (notifyOk) {
                        host?.let { Api36.openNotificationSettings(it, it.packageName) }
                    } else {
                        focusPending = true
                        permLauncher.launch(Api36.PERM_NOTIFICATIONS)
                    }
                }
                if (liveMode) {
                    Divider()
                    MineNavItem(
                        title = if (harmonyEdition) "实况窗权限" else "焦点通知权限",
                        value = if (promotedOk) "已允许" else "未允许 · 去开启",
                        valueAccent = !promotedOk,
                    ) {
                        if (promotedOk) {
                            host?.let { Api36.openNotificationSettings(it, it.packageName) }
                        } else {
                            focusPending = true
                            showPromotedGuide = true
                        }
                    }
                }
                Divider()
                MineNavItem(
                    title = "精确提醒",
                    value = if (alarmOk) "已允许" else "会晚几分钟 · 去允许",
                    valueAccent = !alarmOk,
                ) {
                    if (!alarmOk) host?.let { Api36.openExactAlarmSettings(it, it.packageName) }
                }
                Divider()
                MineNavItem(
                    title = "提前提醒",
                    value = FocusController.leadLabel(leadMin),
                ) { showLeadDialog = true }
                Divider()
                MineNavItem(title = "预览效果") { showPreviewDialog = true }
                if (hasHidden) {
                    Divider()
                    MineNavItem(title = "恢复已划掉的提醒") {
                        fc.restoreAll()
                        hasHidden = fc.hasHidden()
                        Toast.makeText(ctx, "已恢复", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        // ── 关于 ──
        Group(title = "关于") {
            MineNavItem(title = "版本", value = versionName)
            if (harmonyEdition) {
                Divider()
                // 与标准版明确区分（检查更新也各走各的通道）
                MineNavItem(title = "版本类型", value = "鸿蒙专版 · HarmonyOS 适配")
            }
            Divider()
            MineNavItem(
                title = "检查更新",
                value = update?.label ?: "检查是否有新版本",
                valueAccent = update?.labelHot == true,
            ) {
                update?.open()
            }
            Divider()
            MineNavItem(title = "数据来源", value = "正方教务系统 · 教务处校历")
            Divider()
            MineLinkRow(
                title = "开发者",
                prefix = "陈铭霏",
                links = listOf(
                    MineLink("GitHub主页", R.drawable.ic_github) {
                        host?.let { WebViewActivity.open(it, GITHUB_HOME, "GitHub") }
                    },
                    MineLink("Gitee主页", R.drawable.ic_gitee) {
                        host?.let { WebViewActivity.open(it, GITEE_HOME, "Gitee") }
                    },
                ),
            )
            Divider()
            MineNavItem(title = "荣誉出品", value = "百度唐山师范学院贴吧吧务组")
            Divider()
            MineLinkRow(
                title = "项目地址",
                links = listOf(
                    MineLink("GitHub仓库", R.drawable.ic_github) {
                        host?.let { WebViewActivity.open(it, REPO_GITHUB, "GitHub 仓库") }
                    },
                    MineLink("Gitee仓库", R.drawable.ic_gitee) {
                        host?.let { WebViewActivity.open(it, REPO_GITEE, "Gitee 仓库") }
                    },
                ),
            )
            Divider()
            MineLinkRow(
                title = "协议",
                links = listOf(
                    MineLink("用户协议") { LegalActivity.open(ctx, LegalActivity.TERMS) },
                    MineLink("隐私政策") { LegalActivity.open(ctx, LegalActivity.PRIVACY) },
                ),
            )
        }
    }

    // ── 弹窗：开学日期（标准选择弹窗 + COUI 月历选择器，选完自动归到当周周一） ──
    CouiZstsDialog(
        visible = showDateDialog,
        expandHeight = true,
        onDismissRequest = { showDateDialog = false },
        title = "开学日期",
        confirmAction = CouiDialogAction(
            text = "确定",
            onClick = {
                showDateDialog = false
                val t = store.loadTimetable() ?: return@CouiDialogAction
                val monday = WeekMath.normalizeToMonday(dateDraft.toString())
                if (store.updateStartDate(t.semester.id, monday)) {
                    Toast.makeText(ctx, "开学日期已改为 " + mineCnDate(monday), Toast.LENGTH_SHORT).show()
                    tick++
                    // 课表页 / 今日课程立刻重读（不用冷启动）
                    state.bumpData()
                }
            },
            style = CouiButtonStyle.Primary,
        ),
    ) {
        key(dateSession) {
            CalendarPicker(
                value = dateDraft.coerceIn(MINE_MIN_DATE, MINE_MAX_DATE),
                onValueChange = { dateDraft = it },
                dark = dark,
                minDate = MINE_MIN_DATE,
                maxDate = MINE_MAX_DATE,
            )
        }
    }

    // ── 弹窗：教学周数（标准选择弹窗 + 单列滚轮，与参考项目 PickerSamples 同一布局） ──
    CouiZstsDialog(
        visible = showWeeksDialog,
        onDismissRequest = { showWeeksDialog = false },
        title = "教学周数",
        confirmAction = CouiDialogAction(
            text = "确定",
            onClick = {
                showWeeksDialog = false
                val t = store.loadTimetable() ?: return@CouiDialogAction
                if (store.setTotalWeeks(t.semester.id, weeksIndex + 1)) {
                    tick++
                    // 课表页 / 今日课程立刻重读（不用冷启动）
                    state.bumpData()
                }
            },
            style = CouiButtonStyle.Primary,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                WheelPicker(
                    // 触摸区放大到整个弹窗宽度（数字仍收在 120dp 视觉列内），不再只有手指压在文字上才能滑动
                    modifier = Modifier.fillMaxWidth(),
                    value = weeksIndex.coerceIn(0, WEEKS_OPTIONS.size - 1),
                    onValueChange = { weeksIndex = it },
                    valueRange = 0 until WEEKS_OPTIONS.size,
                    label = "教学周数",
                    dark = dark,
                    visualWidth = 120.dp,
                    formatter = { WEEKS_OPTIONS.getOrElse(it) { "" } },
                )
            }
        }
    }

    // ── 弹窗：学工系统账号密码（标准输入弹窗：COUI 下划线输入框，不再自造卡片） ──
    CouiZstsDialog(
        visible = showXgDialog,
        onDismissRequest = {
            showXgDialog = false
            xgPassVisible = false
        },
        title = "学工系统账号密码",
        confirmAction = CouiDialogAction(
            text = "保存",
            onClick = {
                store.saveXuegong(xgUserDraft.trim(), xgPassDraft)
                showXgDialog = false
                tick++
                Toast.makeText(ctx, "已保存，下次打开学工系统自动登录", Toast.LENGTH_SHORT).show()
            },
            style = CouiButtonStyle.Primary,
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                value = xgUserDraft,
                onValueChange = { xgUserDraft = it },
                dark = dark,
                title = "学工账号",
                placeholder = "学号 / 手机号",
            )
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 18.dp),
                value = xgPassDraft,
                onValueChange = { xgPassDraft = it },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                visualTransformation = if (xgPassVisible) VisualTransformation.None
                else PasswordVisualTransformation(),
                dark = dark,
                title = "学工密码",
                placeholder = "学工系统登录密码",
                trailing = {
                    PasswordVisibilityButton(
                        visible = xgPassVisible,
                        dark = dark,
                        tint = CouiTextFieldDefaults.underlinedColors(dark).placeholder,
                        onToggle = { xgPassVisible = !xgPassVisible },
                    )
                },
            )
        }
    }

    // ── 弹窗：解绑完美校园 ──
    CouiZstsDialog(
        visible = showUnbindDialog,
        onDismissRequest = { showUnbindDialog = false },
        title = "解绑完美校园",
        message = "解绑后本地余额与消费记录会清空，确定吗？",
        confirmAction = CouiDialogAction(
            text = "解绑",
            onClick = {
                showUnbindDialog = false
                store.clearWanxiao()
                BathCodeNotification.cancelAll(ctx)
                tick++
                Toast.makeText(ctx, "已解绑", Toast.LENGTH_SHORT).show()
            },
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(Color(0xFFE0533F)),
        ),
    )

    // ── 弹窗：引导去系统设置开「焦点通知」 ──
    CouiZstsDialog(
        visible = showPromotedGuide,
        onDismissRequest = { showPromotedGuide = false },
        title = if (harmonyEdition) "还要单独开「实况窗权限」" else "还要单独开「焦点通知」",
        message = if (harmonyEdition) {
            "实况窗权限需在系统设置里单独打开。\n\n在通知设置页打开「实况通知」「流体云」或「实况窗」，返回即生效。"
        } else {
            "焦点通知需在系统设置里单独打开。\n\n在通知设置页打开「实况通知」「流体云」或「焦点通知」，返回即生效。"
        },
        confirmAction = CouiDialogAction(
            text = "去开启",
            onClick = {
                showPromotedGuide = false
                val a = host
                if (a == null || !Api36.openNotificationSettings(a, a.packageName)) {
                    focusPending = false
                    Toast.makeText(
                        ctx,
                        if (harmonyEdition) {
                            "请手动进入「设置 → 应用 → 掌上唐师 → 通知」打开实况窗 / 实况通知"
                        } else {
                            "请手动进入「设置 → 应用 → 掌上唐师 → 通知」打开实况通知 / 焦点通知"
                        },
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    focusPending = true
                }
            },
            style = CouiButtonStyle.Primary,
        ),
        dismissAction = CouiDialogAction(text = "稍后", onClick = { showPromotedGuide = false }),
    )

    // ── 弹窗：同步方式（覆盖 / 合并） ──
    SingleChoiceDialog(
        visible = showSyncChoice,
        title = "同步到：$syncTargetName",
        items = syncItems,
        selectedValue = null,
        onItemSelected = { mode -> applySync(mode) },
        onDismissRequest = { showSyncChoice = false },
        message = "覆盖导入：清空当前课表，只留教务课程\n合并导入：保留本地课程，与教务课重合的合并、不重合的并列",
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        themeTint = Color.Transparent,
    )

    // ── 弹窗：提前提醒时长 ──
    SingleChoiceDialog(
        visible = showLeadDialog,
        title = "提前多久显示",
        items = leadItems,
        selectedValue = null,
        onItemSelected = { minutes ->
            showLeadDialog = false
            fc.setLead(minutes)
            leadMin = FocusController.leadMinutes(ctx)
        },
        onDismissRequest = { showLeadDialog = false },
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        themeTint = Color.Transparent,
    )

    // ── 弹窗：预览效果 ──
    SingleChoiceDialog(
        visible = showPreviewDialog,
        title = "预览哪种形态",
        items = previewItems,
        selectedValue = null,
        onItemSelected = { idx ->
            showPreviewDialog = false
            val phase = if (idx == 0) FocusPlan.Phase.UPCOMING else FocusPlan.Phase.IN_CLASS
            if (fc.preview(phase)) {
                Toast.makeText(ctx, "已发送示例通知", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, "发送失败，请检查通知权限", Toast.LENGTH_SHORT).show()
            }
        },
        onDismissRequest = { showPreviewDialog = false },
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        themeTint = Color.Transparent,
    )
}

/** 我的页里的普通可点行：标题 + 右侧当前值（+ 箭头）；onClick 为空时只展示。 */
@Composable
private fun MineNavItem(
    title: String,
    value: String = "",
    valueAccent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = CouiTheme.colorScheme
    Item(
        onClick = onClick,
        title = { Text(text = title, kind = CouiTextKind.ItemTitle) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value.isNotEmpty()) {
                    Text(
                        text = value,
                        kind = CouiTextKind.ItemValue,
                        color = if (valueAccent) scheme.accent else scheme.onSurfaceVariant,
                    )
                }
                if (onClick != null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = CouiIcons.Filled.Next,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

/** 品牌链接：可选前置品牌图标（GitHub / Gitee）。 */
private class MineLink(val label: String, val iconRes: Int? = null, val action: () -> Unit)

/** 同一行放多个品牌色文字链接的行（开发者主页 / 项目仓库 / 协议），可带一段前置灰字。 */
@Composable
private fun MineLinkRow(
    title: String,
    prefix: String? = null,
    links: List<MineLink>,
) {
    val scheme = CouiTheme.colorScheme
    Item(
        title = { Text(text = title, kind = CouiTextKind.ItemTitle) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (prefix != null) {
                    Text(text = prefix, kind = CouiTextKind.ItemValue, color = scheme.onSurfaceVariant)
                }
                links.forEach { link -> MineLinkChip(link.label, link.iconRes, link.action) }
            }
        },
    )
}

@Composable
private fun MineLinkChip(text: String, iconRes: Int? = null, onClick: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .couiButtonFeedback(dark = CouiTheme.isDark, interactionSource = interaction, list = true)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = scheme.accent,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = text,
            kind = CouiTextKind.ItemValue,
            color = scheme.accent,
            maxLines = 1,
        )
    }
}

/**
 * 参考项目 DemoSwitchPreference 的开关行：
 * - 整行（含开关本体）可点，Role.Switch；
 * - 开关本体可左右拖动（onDragCheckedChange），拖动松手由 Switch 内部提交并触发 Switch 触感；
 * - 行与开关共享同一个 interactionSource，按压反馈与点击/拖动状态一致，不会重复提交。
 */
@Composable
private fun MineSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val dark = CouiTheme.isDark
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val change by rememberUpdatedState(onCheckedChange)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
            .couiButtonFeedback(dark = dark, interactionSource = source, enabled = enabled, list = true)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
            ) { target ->
                view.performCouiHapticFeedback(CouiHapticFeedback.Switch, enabled)
                change(target)
            }
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = CouiPageDefaults.contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, modifier = Modifier.weight(1f))
        Switch(
            modifier = Modifier.padding(start = 16.dp),
            checked = checked,
            onCheckedChange = null,
            dark = dark,
            enabled = enabled,
            interactionSource = source,
            // onCheckedChange = null 关掉开关自身的点击识别，点击由整行 toggleable 负责；
            // 仅打开拖动：松手提交时 Switch 内部已触发一次 Switch 触感，这里只回传目标状态。
            onDragCheckedChange = { target -> change(target) },
        )
    }
}

/** 参考项目设置行 + 普通弹出 Menu（不限制高度、不滚动；选中项带勾，项前可带图标 / 主题色点）。 */
@Composable
private fun <T> MineMenuPreference(
    title: String,
    value: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<CouiMenuItem<T>>,
    onItemClick: (CouiMenuItem<T>) -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val anchor = rememberCouiMenuAnchor()
    Box {
        Item(
            modifier = Modifier.couiMenuAnchor(anchor),
            onClick = { anchor.open { onExpandedChange(true) } },
            title = { Text(text = title, kind = CouiTextKind.ItemTitle) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!value.isNullOrEmpty()) {
                        Text(text = value, kind = CouiTextKind.ItemValue, color = scheme.onSurfaceVariant)
                    }
                    Icon(
                        imageVector = CouiIcons.Outlined.Popup,
                        contentDescription = null,
                        tint = if (dark) Color(0x4DFFFFFF) else Color(0x42000000),
                        modifier = Modifier.padding(start = 4.dp).size(width = 14.dp, height = 24.dp),
                    )
                }
            },
        )
        // 菜单面板用中性黑白底色（不跟随主题色），材质染色关闭，只保留模糊与质感
        val neutral = if (dark) Color(0xFF1E1E1E) else Color.White
        val menuStyle = CouiMenuDefaults.style(dark, themeTint = Color.Transparent).let { st ->
            st.copy(colors = st.colors.copy(surface = neutral, container = neutral))
        }
        Menu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            items = items,
            onItemClick = { item ->
                onItemClick(item)
                onExpandedChange(false)
            },
            anchor = anchor,
            showSelectionCheckmark = true,
            style = menuStyle,
        )
    }
}

/** 主题配色菜单项前的色点：实心圆，颜色由 CouiMenuItem.iconTint 上成对应主题色。 */
private val PaletteDotIcon: ImageVector = ImageVector.Builder(
    name = "PaletteDot",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathString("M12 5a7 7 0 1 0 0 14a7 7 0 1 0 0 -14z").toNodes(),
    fill = SolidColor(Color.Black),
).build()

/** 解析开学日期字符串为 LocalDate；非法或为空时回落到今天。 */
private fun parseMineDate(ymd: String?): LocalDate {
    if (Dates.valid(ymd) && ymd != null) {
        try {
            return LocalDate.of(ymd.substring(0, 4).toInt(), ymd.substring(5, 7).toInt(), ymd.substring(8, 10).toInt())
        } catch (_: Exception) {
        }
    }
    return LocalDate.now()
}

private val MINE_MIN_DATE: LocalDate = LocalDate.of(1900, 1, 1)
private val MINE_MAX_DATE: LocalDate = LocalDate.of(2100, 12, 31)

private val WEEKS_OPTIONS: List<String> = (1..30).map { "${it}周" }

private const val GITHUB_HOME = "https://github.com/Chanmingfei/"
private const val GITEE_HOME = "https://gitee.com/mingfei123/"
private const val REPO_GITHUB = "https://github.com/Chanmingfei/zstangshi"
private const val REPO_GITEE = "https://gitee.com/mingfei123/zstangshi"


/** 参考项目 DemoTextField.PasswordVisibilityButton：24×44dp 命中区 + 24dp 圆形按压反馈，眼睛图标切换显隐。 */
@Composable
private fun PasswordVisibilityButton(
    visible: Boolean,
    dark: Boolean,
    tint: Color,
    onToggle: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 44.dp)
            .clickable(source, indication = null, role = Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .couiButtonFeedback(dark, source),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye),
                contentDescription = if (visible) "隐藏密码" else "显示密码",
                tint = tint,
            )
        }
    }
}
