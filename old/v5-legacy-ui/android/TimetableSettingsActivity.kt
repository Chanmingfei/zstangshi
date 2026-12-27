package com.tstc.zstangshi

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tstc.zstangshi.data.AcademicCalendar
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.ui.ConfirmDialog
import com.tstc.zstangshi.ui.HeaderBar
import com.tstc.zstangshi.ui.PageSlide
import com.tstc.zstangshi.ui.Sheet
import com.tstc.zstangshi.ui.TopBlurOverlay
import com.tstc.zstangshi.ui.WheelSheet
import java.util.Calendar
import java.util.Locale
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.ThemeRecolor

/**
 * 课表设置二级页（学习 HiSchedule 的交互：以「选」为主，不用键盘填表单；
 * 外观沿用 App 自己的 HeaderBar + 卡片 + 品牌蓝按钮，不另起一套配色）：
 *
 *   · 课表管理：按学年分组的卡片列表，点一行打开这张课表的设置（开学日期 / 教学周数 / 设为当前）；
 *     顶栏「管理」进入多选删除；底部「＋ 新建」用滚轮选学年 + 学期创建空课表。
 *   · 上课时间：每节时长 / 课间时长用滚轮选；上午 / 下午 / 晚上节数用 − 数字 + 调；
 *     每一节的起止时间点开四列滚轮 (时:分 — 时:分) 联动选择；顶栏「保存」落盘。
 */
class TimetableSettingsActivity : BaseActivity() {

    private lateinit var store: Store
    private var mode = MODE_MANAGER

    private lateinit var headerTitle: TextView
    private lateinit var actionBtn: TextView
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private lateinit var headerWrap: FrameLayout
    private var topBlur: TopBlurOverlay? = null
    private var bottomPill: TextView? = null
    private var slide: PageSlide? = null
    private var changed = false

    // ── 课表管理状态 ──
    private var selecting = false
    private val selected = LinkedHashSet<String>()

    // ── 上课时间状态（本地草稿，点「保存」才落盘） ──
    private var sched: ScheduleSettings? = null
    private var classMinutes = ScheduleSettings.DEFAULT_CLASS_MINUTES
    private var breakMinutes = ScheduleSettings.DEFAULT_BREAK_MINUTES
    private var groups = intArrayOf(4, 4, 4)
    /** 1 起下标；starts[i] / ends[i] = 第 i 节的当天分钟数。 */
    private var starts = IntArray(1)
    private var ends = IntArray(1)
    private var scrollYBeforeRebuild = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)
        mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_MANAGER

        val root = FrameLayout(this)
        root.setBackgroundColor(pageColor())

        // 内容铺满整屏：静止时用 paddingTop 把内容推到顶栏下方，滚动时内容滑到顶栏底下，
        // 由 TopBlurOverlay 在顶栏高度范围内糊开并向下 64dp 渐隐（参考 HiSchedule ScrollPage）。
        scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        scroll.addView(body, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val overlay = TopBlurOverlay(this)
        overlay.setSource(scroll)
        overlay.setFallbackColor(pageColor())
        topBlur = overlay
        root.addView(overlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52f + 64f)))

        val bar = buildHeader()
        headerWrap = FrameLayout(this)
        headerWrap.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52f)))
        root.addView(headerWrap, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        if (mode == MODE_MANAGER) {
            val pill = buildBottomPill()
            bottomPill = pill
            root.addView(pill, bottomPillLayoutParams())
        }

        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            val o = topBlur ?: return@setOnScrollChangeListener
            if (scrollY > 0) o.showBlur() else o.hideBlur()
            o.refreshBackdrop()
        }

        setContentView(root)
        applyInsets(root)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        val sld = PageSlide(this, pageColor())
        slide = sld
        sld.enter()
        sld.attachBack()

        if (mode == MODE_SCHEDULE) initScheduleDraft()
        refresh()
    }

    override fun finish() {
        setResult(if (changed) RESULT_OK else RESULT_CANCELED)
        super.finish()
    }

    private fun applyInsets(root: View) {
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                applyTopInset(bars.top)
                v.setPadding(0, 0, 0, bars.bottom)
                insets
            }
        } else {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            applyTopInset(if (id > 0) resources.getDimensionPixelSize(id) else 0)
        }
    }

    /** 状态栏 + 顶栏 52dp 让出来：ScrollView 用 paddingTop 推下去，模糊带多留 64dp 渐隐段。 */
    private fun applyTopInset(top: Int) {
        val barH = dp(52f)
        headerWrap.setPadding(0, top, 0, 0)
        val hlp = headerWrap.layoutParams
        if (hlp != null) {
            hlp.height = top + barH
            headerWrap.layoutParams = hlp
        }
        scroll.setPadding(0, top + barH, 0, 0)
        val o = topBlur
        if (o != null) {
            val olp = o.layoutParams
            if (olp != null) {
                olp.height = top + barH + dp(64f)
                o.layoutParams = olp
            }
            o.requestLayout()
        }
    }

    // ---------- 顶栏：与其它二级页同一套 HeaderBar（‹ 返回 + 标题 + 品牌色文字按钮） ----------

    private fun buildHeader(): View {
        val bar = HeaderBar.create(this, "课表管理") { closePage() }
        val t = bar.getChildAt(1)
        if (t is TextView) headerTitle = t
        actionBtn = HeaderBar.action(this, "") { onHeaderAction() }
        bar.addView(actionBtn)
        return bar
    }

    private fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    private fun paintAction(text: String) {
        actionBtn.text = text
        actionBtn.visibility = if (text.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    private fun onHeaderAction() {
        if (mode == MODE_MANAGER) {
            if (selecting) {
                selecting = false
                selected.clear()
                refresh()
            } else if (store.timetableList().isNotEmpty()) {
                selecting = true
                selected.clear()
                refresh()
            }
        } else {
            saveSchedule()
        }
    }

    // ---------- 底部悬浮按钮（与 App 主按钮同款：品牌蓝底 + 白色加粗字） ----------

    private fun buildBottomPill(): TextView {
        val btn = TextView(this)
        btn.textSize = 14.5f
        btn.typeface = Typeface.DEFAULT_BOLD
        btn.gravity = Gravity.CENTER
        btn.includeFontPadding = false
        btn.setTextColor(0xFFFFFFFF.toInt())
        ThemeRecolor.setBackground(btn, this, R.drawable.btn_primary)
        btn.elevation = dp(6f).toFloat()
        btn.setOnClickListener { onPillClick() }
        return btn
    }

    private fun bottomPillLayoutParams(): FrameLayout.LayoutParams {
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(46f))
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.bottomMargin = dp(24f)
        return lp
    }

    private fun onPillClick() {
        if (selecting) deleteSelected() else openCreateSheet()
    }

    private fun paintPill() {
        val pill = bottomPill ?: return
        pill.text = if (selecting) "移除所选" else "＋ 新建课表"
        val enabled = !selecting || selected.isNotEmpty()
        pill.alpha = if (enabled) 1f else 0.42f
        pill.isClickable = enabled
        // 文字按钮按内容自适应宽度：改字后重新量一次
        pill.setPadding(dp(26f), 0, dp(26f), 0)
    }

    // ---------- 刷新总入口 ----------

    private fun refresh() {
        if (mode == MODE_MANAGER) refreshManager() else refreshSchedule()
        topBlur?.refreshBackdrop()
    }

    // ================= 课表管理 =================

    private fun refreshManager() {
        val keepY = scroll.scrollY
        body.removeAllViews()
        body.setPadding(dp(16f), dp(10f), dp(16f), dp(150f))
        headerTitle.text = "课表管理"
        paintAction(when {
            selecting -> "取消"
            store.timetableList().isEmpty() -> ""
            else -> "管理"
        })

        val list = store.timetableList()
        val active = store.activeSemester()
        if (list.isEmpty()) {
            val hint = TextView(this)
            hint.text = "还没有课表"
            hint.setTextSize(14.5f)
            hint.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
            hint.gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(96f)
            body.addView(hint, lp)
        } else {
            // 按学年分组：2026-2027 学年这样的年份倒序在前，没有年份的归到「其他课表」
            val groupsMap = LinkedHashMap<String, ArrayList<Timetable>>()
            for (t in list) {
                val y = yearKeyOf(t)
                var g = groupsMap[y]
                if (g == null) {
                    g = ArrayList()
                    groupsMap[y] = g
                }
                g.add(t)
            }
            val keys = groupsMap.keys.sortedWith(object : java.util.Comparator<String> {
                override fun compare(a: String, b: String): Int {
                    if (a.isEmpty() && b.isEmpty()) return 0
                    if (a.isEmpty()) return 1
                    if (b.isEmpty()) return -1
                    return b.compareTo(a)
                }
            })
            for (key in keys) {
                val arr = groupsMap[key] ?: continue
                val card = card()
                val head = TextView(this)
                head.text = if (key.isEmpty()) "其他课表" else "${key}学年"
                head.setTextSize(13f)
                head.typeface = Typeface.DEFAULT_BOLD
                head.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
                head.setPadding(dp(16f), dp(14f), dp(16f), dp(6f))
                card.addView(head)
                for (i in arr.indices) {
                    if (i > 0) card.addView(hairline(16))
                    card.addView(managerRow(arr[i], arr[i].semester.id == active))
                }
            }
        }
        paintPill()
        if (keepY > 0) scroll.post { scroll.scrollTo(0, keepY) }
    }

    private fun managerRow(t: Timetable, active: Boolean): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16f), dp(13f), dp(14f), dp(13f))
        row.minimumHeight = dp(64f)

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL

        val line1 = LinearLayout(this)
        line1.orientation = LinearLayout.HORIZONTAL
        line1.gravity = Gravity.CENTER_VERTICAL
        val name = TextView(this)
        name.text = semesterLabel(t)
        name.setTextSize(15.5f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setTextColor(ThemeColors.color(this, R.color.text_primary))
        name.includeFontPadding = false
        line1.addView(name)
        if (active) {
            val badge = TextView(this)
            badge.text = "当前"
            badge.setTextSize(10.5f)
            badge.typeface = Typeface.DEFAULT_BOLD
            badge.setTextColor(ThemeColors.resolve(this, R.color.brand))
            badge.gravity = Gravity.CENTER
            badge.includeFontPadding = false
            val bg = GradientDrawable()
            bg.setColor(ThemeColors.resolve(this, R.color.brand_soft))
            bg.cornerRadius = dp(6f).toFloat()
            badge.background = bg
            badge.setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
            val blp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            blp.leftMargin = dp(8f)
            line1.addView(badge, blp)
        }
        left.addView(line1)

        val meta = TextView(this)
        meta.text = semesterMeta(t)
        meta.setTextSize(12f)
        meta.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        meta.setPadding(0, dp(6f), 0, 0)
        left.addView(meta)
        row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (selecting) {
            val check = TextView(this)
            val on = t.semester.id in selected
            val g = GradientDrawable()
            g.setShape(GradientDrawable.OVAL)
            if (on) {
                g.setColor(ThemeColors.resolve(this, R.color.brand))
                check.text = "✓"
                check.setTextSize(12f)
                check.typeface = Typeface.DEFAULT_BOLD
                check.setTextColor(0xFFFFFFFF.toInt())
            } else {
                g.setColor(android.graphics.Color.TRANSPARENT)
                g.setStroke(Math.max(2, dp(1.5f)), ThemeColors.color(this, R.color.border_subtle))
                check.text = ""
            }
            check.gravity = Gravity.CENTER
            check.includeFontPadding = false
            check.background = g
            val clp = LinearLayout.LayoutParams(dp(22f), dp(22f))
            clp.leftMargin = dp(10f)
            row.addView(check, clp)
        } else {
            val arrow = TextView(this)
            arrow.text = "›"
            arrow.setTextSize(20f)
            arrow.includeFontPadding = false
            arrow.gravity = Gravity.CENTER_VERTICAL
            arrow.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
            val alp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            alp.leftMargin = dp(8f)
            row.addView(arrow, alp)
        }

        row.setOnClickListener {
            val id = t.semester.id
            if (selecting) {
                if (id in selected) selected.remove(id) else selected.add(id)
                refreshManager()
            } else {
                openTimetableSheet(t)
            }
        }
        return row
    }

    /** 点开某张课表的设置：开学日期 / 教学周数 / 设为当前课表，全部走滚轮选择。 */
    private fun openTimetableSheet(t: Timetable) {
        val isActive = t.semester.id == store.activeSemester()
        val holder = arrayOfNulls<Sheet.Handle>(1)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18f), dp(6f), dp(18f), dp(16f))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = (if (t.semester.name.isEmpty()) "未命名课表" else t.semester.name)
        title.setTextSize(17f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(this, R.color.text_primary))
        head.addView(title)
        if (isActive) {
            val badge = TextView(this)
            badge.text = "当前"
            badge.setTextSize(10.5f)
            badge.typeface = Typeface.DEFAULT_BOLD
            badge.setTextColor(ThemeColors.resolve(this, R.color.brand))
            badge.gravity = Gravity.CENTER
            badge.includeFontPadding = false
            val bg = GradientDrawable()
            bg.setColor(ThemeColors.resolve(this, R.color.brand_soft))
            bg.cornerRadius = dp(6f).toFloat()
            badge.background = bg
            badge.setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
            val blp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            blp.leftMargin = dp(8f)
            head.addView(badge, blp)
        }
        box.addView(head)

        val meta = TextView(this)
        meta.text = semesterMeta(t)
        meta.setTextSize(12f)
        meta.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        meta.setPadding(0, dp(6f), 0, dp(10f))
        box.addView(meta)
        box.addView(hairline(0))

        var rows = 2
        box.addView(sheetRow("开学日期", cnDate(t.semester.startDate), View.OnClickListener {
            if (holder[0] != null) holder[0]!!.dismiss()
            openDateFor(t)
        }))
        box.addView(hairline(0))
        box.addView(sheetRow("教学周数", "共 " + t.semester.totalWeeks + " 周", View.OnClickListener {
            if (holder[0] != null) holder[0]!!.dismiss()
            openWeeksFor(t)
        }))

        if (!isActive) {
            val use = TextView(this)
            use.text = "设为当前课表"
            use.setTextSize(14.5f)
            use.typeface = Typeface.DEFAULT_BOLD
            use.gravity = Gravity.CENTER
            use.includeFontPadding = false
            use.setTextColor(0xFFFFFFFF.toInt())
            ThemeRecolor.setBackground(use, this, R.drawable.btn_primary)
            use.setOnClickListener {
                store.setActiveSemester(t.semester.id)
                changed = true
                if (holder[0] != null) holder[0]!!.dismiss()
                refreshManager()
            }
            val ulp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44f))
            ulp.topMargin = dp(16f)
            box.addView(use, ulp)
        }
        val h = dp(118f) + rows * dp(52f) + (if (isActive) 0 else dp(60f))
        holder[0] = Sheet.show(this, box, h)
    }

    private fun sheetRow(label: String, value: String, click: View.OnClickListener): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(15f), 0, dp(15f))
        val l = TextView(this)
        l.text = label
        l.setTextSize(14.5f)
        l.setTextColor(ThemeColors.color(this, R.color.text_primary))
        row.addView(l, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val v = TextView(this)
        v.text = value
        v.setTextSize(13.5f)
        v.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        row.addView(v)
        val arrow = TextView(this)
        arrow.text = "›"
        arrow.setTextSize(19f)
        arrow.includeFontPadding = false
        arrow.gravity = Gravity.CENTER_VERTICAL
        arrow.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        val alp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        alp.leftMargin = dp(6f)
        row.addView(arrow, alp)
        row.setOnClickListener(click)
        return row
    }

    private fun cnDate(ymd: String?): String {
        if (!Dates.valid(ymd)) return "未设置"
        val p = (ymd ?: "").split("-")
        return try {
            p[0].toInt().toString() + "年" + p[1].toInt() + "月" + p[2].toInt() + "日"
        } catch (e: Exception) {
            "未设置"
        }
    }

    private fun openDateFor(t: Timetable) {
        val cur = if (Dates.valid(t.semester.startDate)) t.semester.startDate else WeekMath.todayDateLabel()
        val totalWeeks = Math.max(1, t.semester.totalWeeks)
        WheelSheet.showDate(this, cur, { picked ->
            val monday = WeekMath.normalizeToMonday(picked)
            val w = WeekMath.currentWeek(monday, totalWeeks)
            when {
                w < 1 -> "按这个日期算，还没开学 · 第 1 周从 " + monday + " 开始"
                w > totalWeeks -> "按这个日期算已过本学期（共 $totalWeeks 周）"
                else -> "按这个日期算，现在是第 $w 周"
            }
        }) { picked ->
            val monday = WeekMath.normalizeToMonday(picked)
            store.updateStartDate(t.semester.id, monday)
            changed = true
            Toast.makeText(this, "开学日期已改为 " + cnDate(monday), Toast.LENGTH_SHORT).show()
            refreshManager()
        }
    }

    private fun openWeeksFor(t: Timetable) {
        val cur = Math.max(1, Math.min(30, t.semester.totalWeeks))
        val opts = (1..30).map { "${it}周" }
        WheelSheet.pick(this, "教学周数", "超出周次的课暂不显示",
            opts, cur - 1, "确定", 64) { idx ->
            store.setTotalWeeks(t.semester.id, idx + 1)
            changed = true
            refreshManager()
        }
    }

    private fun openCreateSheet() {
        val now = Calendar.getInstance()
        val yearNow = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1
        val defYear = if (month >= 8) yearNow else yearNow - 1
        val defTerm = if (month in 2..7) 2 else 1
        val years = (defYear - 10..defYear + 10).toList()
        val specs = listOf(
            WheelSheet.Spec(years.map { "${it}-${it + 1}学年" }, years.indexOf(defYear), 1.35f, false),
            WheelSheet.Spec(listOf("第1学期", "第2学期"), defTerm - 1, 1f, false)
        )
        WheelSheet.show(this, "新建课表", null, specs, 46, 5, 4, "创建") { idx ->
            val year = years[idx[0]]
            val term = idx[1] + 1
            val yearKey = "$year-${year + 1}"
            val label = "第${term}学期"
            val dup = store.timetableList().firstOrNull {
                yearKeyOf(it) == yearKey && semesterLabel(it) == label
            }
            if (dup != null) {
                ConfirmDialog.show(this, "课表已存在",
                    "「$yearKey $label」已经存在，请先删除后再创建。",
                    null, "知道了", null)
                return@show
            }
            val termId = "$yearKey-$term"
            val cal = AcademicCalendar.termById(termId)
            val defStart = if (term == 1)
                String.format(Locale.US, "%04d-09-01", year)
            else String.format(Locale.US, "%04d-03-01", year + 1)
            val rawStart = if (cal != null && cal.classStart.isNotEmpty()) cal.classStart else defStart
            val monday = WeekMath.normalizeToMonday(rawStart)
            val weeks = 20
            val name = "$yearKey $label"
            val created = store.createTimetable(name, monday, weeks)
            created.semester.startDateTouched = true
            store.saveTimetable(created)
            changed = true
            selecting = false
            selected.clear()
            refreshManager()
        }
    }

    private fun deleteSelected() {
        if (selected.isEmpty()) return
        val all = store.timetableList()
        val targets = all.filter { it.semester.id in selected }
        if (targets.isEmpty()) return
        val count = targets.size
        val title = if (count == 1) "删除「${semesterLabel(targets[0])}」？" else "删除 $count 张课表？"
        val courseCount = targets.sumOf { it.courses.size }
        val allGone = targets.size == all.size
        val msg = when {
            allGone && courseCount > 0 -> "所有课表都会删除，共 $courseCount 门课程，删完就没有课表了。"
            allGone -> "所有课表都会删除，删完就没有课表了。"
            else -> "删除后无法恢复。"
        }
        ConfirmDialog.show(this, title, msg, "取消", "删除", Runnable {
            for (t in targets) store.deleteTimetable(t.semester.id)
            selected.clear()
            selecting = false
            changed = true
            refreshManager()
        })
    }

    // ================= 上课时间 =================

    private fun initScheduleDraft() {
        val s0 = store.schedule()
        val copy = ScheduleSettings.fromJson(s0.toJson())
        sched = copy
        classMinutes = copy.classMinutes
        breakMinutes = copy.breakMinutes
        groups = intArrayOf(copy.morningCount, copy.afternoonCount, copy.eveningCount)
        ensureGroupTotal()
        rebuildTimesFromSched()
    }

    private fun ensureGroupTotal() {
        var total = groups[0] + groups[1] + groups[2]
        if (total < ScheduleSettings.MIN_SECTIONS) {
            groups[2] += ScheduleSettings.MIN_SECTIONS - total
        }
        total = groups[0] + groups[1] + groups[2]
        if (total > ScheduleSettings.MAX_SECTIONS) {
            var over = total - ScheduleSettings.MAX_SECTIONS
            for (i in 2 downTo 0) {
                val cut = Math.min(over, groups[i])
                groups[i] -= cut
                over -= cut
                if (over <= 0) break
            }
        }
    }

    private fun rebuildTimesFromSched() {
        val s = sched ?: return
        val n = groups[0] + groups[1] + groups[2]
        starts = IntArray(n + 1)
        ends = IntArray(n + 1)
        for (i in 1..n) {
            starts[i] = s.startMinutes(i)
            ends[i] = s.endMinutes(i)
        }
    }

    private fun refreshSchedule() {
        val keepY = scroll.scrollY
        body.removeAllViews()
        body.setPadding(dp(16f), dp(12f), dp(16f), dp(30f))
        headerTitle.text = "上课时间"
        paintAction("保存")
        bottomPill?.visibility = View.GONE

        val c1 = card()
        c1.addView(valueRow("每节课时长", "$classMinutes 分钟", View.OnClickListener { pickDuration(true) }))
        c1.addView(hairline(16, 16))
        c1.addView(valueRow("课间休息时长", "$breakMinutes 分钟", View.OnClickListener { pickDuration(false) }))

        val labels = arrayOf("上午课程节数", "下午课程节数", "晚上课程节数")
        for (g in 0..2) {
            val card = card()
            card.addView(groupHeader(g, labels[g]))
            val startSec = groupStartSec(g)
            for (k in 0 until groups[g]) {
                val sec = startSec + k
                card.addView(hairline(16, 16))
                val range = ScheduleSettings.formatHm(starts[sec]) + " - " +
                        ScheduleSettings.formatHm(ends[sec])
                val idx = sec
                card.addView(valueRow("第${sec}节", range, View.OnClickListener { openTimeSheet(idx) }))
            }
        }

        val reset = TextView(this)
        reset.text = "恢复学校默认作息"
        reset.setTextSize(13.5f)
        reset.gravity = Gravity.CENTER
        reset.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        reset.setPadding(0, dp(18f), 0, dp(8f))
        reset.setOnClickListener { confirmResetSchedule() }
        val rlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rlp.topMargin = dp(4f)
        body.addView(reset, rlp)

        if (keepY > 0) scroll.post { scroll.scrollTo(0, keepY) }
    }

    private fun groupStartSec(g: Int): Int {
        return when (g) {
            0 -> 1
            1 -> groups[0] + 1
            else -> groups[0] + groups[1] + 1
        }
    }

    private fun pickDuration(isClass: Boolean) {
        if (isClass) {
            val opts = (listOf(30, 40, 45, 50, 55, 60) + classMinutes).distinct().sorted()
            WheelSheet.pick(this, "每节课时长", null, opts.map { "$it 分钟" },
                opts.indexOf(classMinutes).coerceAtLeast(0), "确定", 64) { idx ->
                classMinutes = opts[idx]
                sched?.classMinutes = classMinutes
                refreshSchedule()
            }
        } else {
            val opts = (listOf(0, 5, 10, 15, 20) + breakMinutes).distinct().sorted()
            WheelSheet.pick(this, "课间休息时长", null, opts.map { "$it 分钟" },
                opts.indexOf(breakMinutes).coerceAtLeast(0), "确定", 64) { idx ->
                breakMinutes = opts[idx]
                sched?.breakMinutes = breakMinutes
                refreshSchedule()
            }
        }
    }

    private fun openTimeSheet(sec: Int) {
        val n = groups[0] + groups[1] + groups[2]
        if (sec < 1 || sec > n) return
        val minStart = if (sec > 1) ends[sec - 1] else 0
        val maxEnd = if (sec < n) starts[sec + 1] else 23 * 60 + 59
        val curStart = starts[sec]
        val curEnd = ends[sec]
        val gap = Math.max(1, Math.min(classMinutes, Math.max(1, curEnd - curStart)))
        WheelSheet.showTimeRange(this, "第${sec}节课", curStart, curEnd, gap, minStart, maxEnd) { ns, ne ->
            starts[sec] = ns
            ends[sec] = ne
            refreshSchedule()
        }
    }

    private fun addToGroup(g: Int) {
        val total = groups[0] + groups[1] + groups[2]
        if (total >= ScheduleSettings.MAX_SECTIONS) {
            Toast.makeText(this, "最多支持 ${ScheduleSettings.MAX_SECTIONS} 节", Toast.LENGTH_SHORT).show()
            return
        }
        // 插在这一组最后一节之后（也就是下一组第一节之前）
        val insertAt = groupStartSec(g) + groups[g]
        val n = total
        val prevEnd = if (insertAt > 1) ends[insertAt - 1] else 8 * 60
        var st = if (insertAt > 1) prevEnd + breakMinutes else 8 * 60
        st = Math.max(0, Math.min(23 * 60 + 59, st))
        val en = Math.min(23 * 60 + 59, st + classMinutes)
        var shift = 0
        if (insertAt <= n && en > starts[insertAt]) shift = en - starts[insertAt]
        val newN = n + 1
        val ns = IntArray(newN + 1)
        val ne = IntArray(newN + 1)
        if (ends[n] + shift > 23 * 60 + 59) {
            Toast.makeText(this, "后面的节次时间超出当天范围，先在对应节次调整时间", Toast.LENGTH_SHORT).show()
            return
        }
        var k = 1
        for (i in 1..newN) {
            if (i == insertAt) {
                ns[k] = st
                ne[k] = en
            } else {
                val src = if (i < insertAt) i else i - 1
                val d = if (i > insertAt) shift else 0
                ns[k] = starts[src] + d
                ne[k] = ends[src] + d
            }
            k++
        }
        starts = ns
        ends = ne
        groups[g] += 1
        refreshSchedule()
    }

    private fun removeFromGroup(g: Int) {
        val total = groups[0] + groups[1] + groups[2]
        if (groups[g] <= 0) return
        if (total <= ScheduleSettings.MIN_SECTIONS) {
            Toast.makeText(this, "至少保留 ${ScheduleSettings.MIN_SECTIONS} 节课", Toast.LENGTH_SHORT).show()
            return
        }
        val removeAt = groupStartSec(g) + groups[g] - 1
        val newN = total - 1
        val ns = IntArray(newN + 1)
        val ne = IntArray(newN + 1)
        var k = 1
        for (i in 1..total) {
            if (i == removeAt) continue
            ns[k] = starts[i]
            ne[k] = ends[i]
            k++
        }
        starts = ns
        ends = ne
        groups[g] -= 1
        refreshSchedule()
    }

    private fun saveSchedule() {
        val n = groups[0] + groups[1] + groups[2]
        if (n < ScheduleSettings.MIN_SECTIONS || n > ScheduleSettings.MAX_SECTIONS) {
            Toast.makeText(this, "节数需在 ${ScheduleSettings.MIN_SECTIONS}-${ScheduleSettings.MAX_SECTIONS} 之间",
                Toast.LENGTH_SHORT).show()
            return
        }
        val base = store.schedule()
        val out = ScheduleSettings.fromJson(base.toJson())
        out.classMinutes = classMinutes
        out.breakMinutes = breakMinutes
        val sa = IntArray(n + 1)
        val ea = IntArray(n + 1)
        for (i in 1..n) {
            sa[i] = starts[i]
            ea[i] = ends[i]
        }
        out.applyRanges(sa, ea)
        if (!out.setGroupCounts(groups[0], groups[1], groups[2])) {
            Toast.makeText(this, "节数设置无效", Toast.LENGTH_SHORT).show()
            return
        }
        store.saveSchedule(out)
        changed = true
        Toast.makeText(this, "上课时间已更新", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun confirmResetSchedule() {
        ConfirmDialog.show(this, "恢复学校默认作息",
            "将覆盖当前自定义作息。", "取消", "恢复", Runnable {
                val def = ScheduleSettings.createDefault()
                sched = def
                classMinutes = def.classMinutes
                breakMinutes = def.breakMinutes
                groups = intArrayOf(def.morningCount, def.afternoonCount, def.eveningCount)
                rebuildTimesFromSched()
                refreshSchedule()
                Toast.makeText(this, "已恢复默认，点右上角「保存」生效", Toast.LENGTH_SHORT).show()
            })
    }

    // ---------- 页面小控件 ----------

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        ThemeRecolor.setBackground(c, this, R.drawable.card_bg_themed)
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(12f)
        body.addView(c, lp)
        return c
    }

    private fun hairline(marginHorizontalDp: Int, marginHorizontalDp2: Int = marginHorizontalDp): View {
        val v = View(this)
        v.setBackgroundColor(ThemeColors.color(this, R.color.border_subtle))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)))
        lp.leftMargin = dp(marginHorizontalDp.toFloat())
        lp.rightMargin = dp(marginHorizontalDp2.toFloat())
        v.layoutParams = lp
        return v
    }

    private fun valueRow(title: String, value: String, click: View.OnClickListener?): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        row.minimumHeight = dp(52f)
        val l = TextView(this)
        l.text = title
        l.setTextSize(15.5f)
        l.setTextColor(ThemeColors.color(this, R.color.text_primary))
        row.addView(l, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val v = TextView(this)
        v.text = value
        v.setTextSize(13.5f)
        v.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        row.addView(v)
        if (click != null) row.setOnClickListener(click)
        return row
    }

    private fun groupHeader(g: Int, label: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16f), dp(11f), dp(10f), dp(11f))
        row.minimumHeight = dp(52f)

        // 与 HiSchedule 同款线条图标：上午=日出（地平线 + 半轮太阳 + 向上箭头），
        // 下午=当顶的太阳（圆 + 八道光芒），晚上=弯月。
        val icon = ImageView(this)
        icon.setImageResource(when (g) {
            0 -> R.drawable.ic_sunrise
            1 -> R.drawable.ic_sun
            else -> R.drawable.ic_moon
        })
        icon.setColorFilter(ThemeColors.color(this, R.color.text_primary))
        val ilp = LinearLayout.LayoutParams(dp(21f), dp(21f))
        ilp.rightMargin = dp(10f)
        row.addView(icon, ilp)

        val t = TextView(this)
        t.text = label
        t.setTextSize(15.5f)
        t.setTextColor(ThemeColors.color(this, R.color.text_primary))
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val minus = TextView(this)
        minus.text = "−"
        minus.setTextSize(21f)
        minus.includeFontPadding = false
        minus.gravity = Gravity.CENTER
        val canMinus = groups[g] > 0 && (groups[0] + groups[1] + groups[2]) > ScheduleSettings.MIN_SECTIONS
        minus.setTextColor(getColor(if (canMinus) R.color.text_secondary else R.color.border_subtle))
        minus.setPadding(dp(6f), 0, dp(6f), 0)
        minus.contentDescription = "减少"
        minus.setOnClickListener { removeFromGroup(g) }
        row.addView(minus, LinearLayout.LayoutParams(dp(30f), dp(34f)))

        val count = TextView(this)
        count.text = groups[g].toString()
        count.setTextSize(15.5f)
        count.gravity = Gravity.CENTER
        count.includeFontPadding = false
        count.setTextColor(ThemeColors.color(this, R.color.text_primary))
        row.addView(count, LinearLayout.LayoutParams(dp(26f), dp(34f)))

        val plus = TextView(this)
        plus.text = "＋"
        plus.setTextSize(19f)
        plus.includeFontPadding = false
        plus.gravity = Gravity.CENTER
        val canPlus = (groups[0] + groups[1] + groups[2]) < ScheduleSettings.MAX_SECTIONS
        plus.setTextColor(getColor(if (canPlus) R.color.text_secondary else R.color.border_subtle))
        plus.setPadding(dp(6f), 0, dp(6f), 0)
        plus.contentDescription = "增加"
        plus.setOnClickListener { addToGroup(g) }
        row.addView(plus, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        return row
    }

    // ---------- 学期名称解析 ----------

    private fun semesterLabel(t: Timetable): String {
        val n = t.semester.name
        return when {
            n.contains("第一学期") || n.contains("第1学期") -> "第1学期"
            n.contains("第二学期") || n.contains("第2学期") -> "第2学期"
            else -> n.ifEmpty { "未命名课表" }
        }
    }

    private fun yearKeyOf(t: Timetable): String {
        val m = YEAR_RE.matcher(t.semester.name)
        if (m.find()) return m.group(1) + "-" + m.group(2)
        val m2 = YEAR_RE.matcher(t.semester.id)
        if (m2.find()) return m2.group(1) + "-" + m2.group(2)
        return ""
    }

    private fun semesterMeta(t: Timetable): String {
        val sd = t.semester.startDate
        val datePart = if (Dates.valid(sd)) {
            val p = sd.split("-")
            try {
                "${p[1].toInt()}月${p[2].toInt()}日开学"
            } catch (ignored: Exception) {
                "未设开学日"
            }
        } else "未设开学日"
        val coursePart = if (t.courses.isEmpty()) "暂无课程" else "${t.courses.size} 门课程"
        return "$datePart · 共${t.semester.totalWeeks}周 · $coursePart"
    }

    companion object {
        const val REQ = 9411
        const val EXTRA_MODE = "mode"
        const val MODE_MANAGER = "manager"
        const val MODE_SCHEDULE = "schedule"

        private val YEAR_RE = java.util.regex.Pattern.compile("(\\d{4})-(\\d{4})")

        @JvmStatic
        fun open(host: android.app.Activity, mode: String) {
            val i = android.content.Intent(host, TimetableSettingsActivity::class.java)
            i.putExtra(EXTRA_MODE, mode)
            host.startActivityForResult(i, REQ)
        }
    }
}
