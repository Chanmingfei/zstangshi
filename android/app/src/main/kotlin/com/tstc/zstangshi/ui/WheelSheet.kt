package com.tstc.zstangshi.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tstc.zstangshi.R
import java.util.Calendar
import com.tstc.zstangshi.ui.ThemeColors

/**
 * 滚轮选择面板（学习 HiSchedule 的「以选为主」）：
 * 教学周数和开学日期使用居中弹窗，其余选择保留底部弹层。
 *
 * 单列（时长 / 教学周数）、多列（新建课表的学年 + 学期）、日期（开学日期）、
 * 起止时间（第 N 节课）全部叠在这一套上。
 */
object WheelSheet {

    /** 一列滚轮的规格。 */
    class Spec(
        @JvmField val values: List<String>,
        @JvmField val initialIndex: Int = 0,
        @JvmField val weight: Float = 1f,
        /** 钉住不滚的一列（只显示文字，不参与取值）。 */
        @JvmField val fixed: Boolean = false
    )

    class Picker internal constructor(
        private val handle: Sheet.Handle,
        private val noteView: TextView
    ) {
        fun setNote(text: CharSequence?) {
            val s = text?.toString() ?: ""
            noteView.text = s
            noteView.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        }

        fun dismiss() {
            handle.dismiss()
        }

        fun isShowing(): Boolean = handle.isShowing()
    }

    private fun dp(c: Context, v: Int): Int = Math.round(v * c.resources.displayMetrics.density)

    /** 两条发丝分割线标出正中选中行；不拦截触摸。 */
    class WheelFrame(context: Context) : FrameLayout(context) {
        var itemHeight: Float = 52f * resources.displayMetrics.density
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ThemeColors.color(context, R.color.border_subtle)
            strokeWidth = Math.max(1f, resources.displayMetrics.density * 0.5f)
        }

        init {
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cy = height / 2f
            val top = cy - itemHeight / 2f
            val bottom = cy + itemHeight / 2f
            val inset = 4f * resources.displayMetrics.density
            val sw = linePaint.strokeWidth
            canvas.drawRect(inset, top - sw / 2f, width - inset, top + sw / 2f, linePaint)
            canvas.drawRect(inset, bottom - sw / 2f, width - inset, bottom + sw / 2f, linePaint)
        }
    }

    private fun titleView(host: Activity, title: String): TextView {
        val t = TextView(host)
        t.text = title
        t.setTextSize(16.5f)
        t.typeface = android.graphics.Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER_HORIZONTAL
        t.setTextColor(ThemeColors.color(host, R.color.text_primary))
        t.setPadding(0, dp(host, 2), 0, 0)
        return t
    }

    private fun noteView(host: Activity, note: String?): TextView {
        val n = TextView(host)
        n.text = note ?: ""
        n.setTextSize(12.5f)
        n.gravity = Gravity.CENTER_HORIZONTAL
        n.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        n.setPadding(dp(host, 4), dp(host, 6), dp(host, 4), 0)
        n.visibility = if (note.isNullOrEmpty()) View.GONE else View.VISIBLE
        return n
    }

    private fun buttons(host: Activity, cancelText: String, okText: String,
                        onCancel: () -> Unit, onOk: () -> Unit,
                        centered: Boolean = false): LinearLayout {
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        if (centered) {
            row.addView(Sheet.dialogAction(host, cancelText, false, onCancel),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Sheet.dialogAction(host, okText, true, onOk),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = dp(host, 8)
                })
            return row
        }
        val cancel = TextView(host)
        cancel.text = cancelText
        cancel.setTextSize(15.5f)
        cancel.gravity = Gravity.CENTER
        cancel.setTextColor(ThemeColors.color(host, R.color.text_secondary))
        cancel.setOnClickListener { onCancel() }
        row.addView(cancel, LinearLayout.LayoutParams(0, dp(host, 46), 1f))

        val ok = TextView(host)
        ok.text = okText
        ok.setTextSize(15.5f)
        ok.typeface = android.graphics.Typeface.DEFAULT_BOLD
        ok.gravity = Gravity.CENTER
        ok.setTextColor(ThemeColors.resolve(host, R.color.brand))
        ok.setOnClickListener { onOk() }
        row.addView(ok, LinearLayout.LayoutParams(0, dp(host, 46), 1f))
        return row
    }

    private fun fixedColumn(host: Activity, text: String): TextView {
        val v = TextView(host)
        v.text = text
        v.gravity = Gravity.CENTER
        v.includeFontPadding = false
        v.typeface = android.graphics.Typeface.DEFAULT_BOLD
        v.setTextColor(ThemeColors.color(host, R.color.text_primary))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f)
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        return v
    }

    private fun showPanel(host: Activity, box: LinearLayout, measuredH: Int): Sheet.Handle {
        val w = host.resources.displayMetrics.widthPixels
        box.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val h = Math.max(box.measuredHeight, measuredH) + dp(host, 30)
        return Sheet.show(host, box, h)
    }

    // ---------- 通用多列滚轮 ----------

    @JvmStatic
    @JvmOverloads
    fun show(
        host: Activity,
        title: String,
        note: String?,
        columns: List<Spec>,
        itemHeightDp: Int = 52,
        visibleRows: Int = 3,
        padHDp: Int = 4,
        confirmText: String = "确定",
        centered: Boolean = false,
        onConfirm: (IntArray) -> Unit
    ): Picker {
        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        if (centered) box.setPadding(dp(host, 16), dp(host, 20), dp(host, 16), dp(host, 16))
        else box.setPadding(dp(host, 20), 0, dp(host, 20), dp(host, 12))
        box.addView(titleView(host, title))
        val noteView = noteView(host, note)
        box.addView(noteView)

        val itemH = itemHeightDp * host.resources.displayMetrics.density
        val frame = WheelFrame(host)
        frame.itemHeight = itemH
        val frameLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.round(itemH * visibleRows)
        )
        frameLp.topMargin = dp(host, 8)
        frame.setPadding(dp(host, padHDp), 0, dp(host, padHDp), 0)

        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        val wheels = arrayOfNulls<WheelView>(columns.size)
        for (i in columns.indices) {
            val spec = columns[i]
            if (spec.fixed) {
                val fixed = fixedColumn(host,
                    spec.values.getOrElse(spec.initialIndex) { "" })
                row.addView(fixed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, spec.weight))
            } else {
                val wv = WheelView(host)
                wv.itemHeight = itemH
                wv.visibleRows = visibleRows
                wv.setItems(spec.values, spec.initialIndex)
                wheels[i] = wv
                row.addView(wv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, spec.weight))
            }
        }
        frame.addView(row, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        box.addView(frame, frameLp)

        val pickerHolder = arrayOfNulls<Picker>(1)
        val btnRow = buttons(host, "取消", confirmText,
            { pickerHolder[0]?.dismiss() },
            {
                val out = IntArray(columns.size)
                for (i in columns.indices) {
                    val wv = wheels[i]
                    out[i] = if (wv != null) wv.selectedIndex()
                    else columns[i].initialIndex.coerceIn(columns[i].values.indices)
                }
                pickerHolder[0]?.dismiss()
                onConfirm(out)
            }, centered)
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.topMargin = dp(host, 6)
        box.addView(btnRow, blp)

        val h = if (centered) Sheet.showCentered(host, box, 284) else showPanel(host, box, 0)
        val p = Picker(h, noteView)
        pickerHolder[0] = p
        return p
    }

    fun pickWeeks(host: Activity, current: Int, onPick: (Int) -> Unit) {
        val weeks = (1..30).map { "${it}周" }
        show(host, "教学周数", "超出周次的课暂不显示",
            listOf(Spec(weeks, current.coerceIn(1, 30) - 1)), padHDp = 36, centered = true
        ) { onPick(it[0] + 1) }
    }

    /** 单列滚轮（时长）。 */
    @JvmStatic
    @JvmOverloads
    fun pick(host: Activity, title: String, note: String?, options: List<String>,
             initialIndex: Int, confirmText: String = "确定",
             padHDp: Int = 64, onPick: (Int) -> Unit) {
        val idx = if (options.isEmpty()) 0 else initialIndex.coerceIn(0, options.size - 1)
        show(host, title, note,
            listOf(Spec(options, idx)), 52, 3, padHDp, confirmText
        ) { idxs -> onPick(idxs[0]) }
    }

    // ---------- 开学日期：年 / 月 / 日 ----------

    @JvmStatic
    fun showDate(host: Activity, ymd: String, preview: ((String) -> String)?,
                 onConfirm: (String) -> Unit) {
        val cal = Calendar.getInstance()
        val parts = ymd.split("-")
        if (parts.size == 3) {
            try {
                val y = parts[0].toInt()
                val m = parts[1].toInt()
                val d = parts[2].toInt()
                if (y in 2000..2100 && m in 1..12 && d in 1..31) cal.set(y, m - 1, d)
            } catch (ignored: Exception) {
            }
        }
        val baseYear = cal.get(Calendar.YEAR)
        val initMonth = cal.get(Calendar.MONTH) + 1
        val initDay = cal.get(Calendar.DAY_OF_MONTH)
        val minYear = baseYear - 5
        val years = (minYear..baseYear + 5).map { "${it}年" }
        val months = (1..12).map { "${it}月" }

        fun daysOf(y: Int, m: Int): Int {
            val c = Calendar.getInstance()
            c.set(y, m - 1, 1)
            return c.getActualMaximum(Calendar.DAY_OF_MONTH)
        }

        fun fmt(y: Int, m: Int, d: Int): String =
            String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m, d)

        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(host, 16), dp(host, 20), dp(host, 16), dp(host, 16))
        box.addView(titleView(host, "开学日期"))
        val noteView = noteView(host, preview?.invoke(fmt(baseYear, initMonth, initDay)))
        box.addView(noteView)

        val itemH = 52f * host.resources.displayMetrics.density
        val frame = WheelFrame(host)
        frame.itemHeight = itemH
        frame.setPadding(dp(host, 8), 0, dp(host, 8), 0)
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL

        val wy = WheelView(host); wy.itemHeight = itemH; wy.visibleRows = 3
        wy.setItems(years, baseYear - minYear)
        val wm = WheelView(host); wm.itemHeight = itemH; wm.visibleRows = 3
        wm.setItems(months, initMonth - 1)
        val wd = WheelView(host); wd.itemHeight = itemH; wd.visibleRows = 3
        wd.setItems((1..daysOf(baseYear, initMonth)).map { "${it}日" }, initDay - 1)
        row.addView(wy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f))
        row.addView(wm, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        row.addView(wd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        frame.addView(row, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val flp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.round(itemH * 3))
        flp.topMargin = dp(host, 8)
        box.addView(frame, flp)

        var day = initDay
        fun current(): String {
            val y = minYear + wy.selectedIndex()
            val m = wm.selectedIndex() + 1
            val maxD = daysOf(y, m)
            if (day > maxD) day = maxD
            return fmt(y, m, day)
        }

        fun refreshAfterMonth(animate: Boolean) {
            val y = minYear + wy.selectedIndex()
            val m = wm.selectedIndex() + 1
            val maxD = daysOf(y, m)
            if (day > maxD) day = maxD
            wd.setItems((1..maxD).map { "${it}日" }, day - 1, false)
            if (animate) {
                // 月/年变了，日的可选范围跟着变；不播整列动画，直接落到夹过的位置
                wd.setIndex(day - 1, false)
            } else {
                wd.setIndex(day - 1, false)
            }
            noteView.text = preview?.invoke(current()) ?: ""
            noteView.visibility = if (noteView.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }

        // 用户选完后我们才更新日列，避免程序 setItems 触发回调套娃
        var syncing = false
        wy.onChanged = { _, fromUser ->
            if (fromUser && !syncing) {
                syncing = true; refreshAfterMonth(false); syncing = false
            }
        }
        wm.onChanged = { _, fromUser ->
            if (fromUser && !syncing) {
                syncing = true; refreshAfterMonth(false); syncing = false
            }
        }
        wd.onChanged = { idx, fromUser ->
            if (fromUser && !syncing) {
                day = idx + 1
                noteView.text = preview?.invoke(current()) ?: ""
                noteView.visibility = if (noteView.text.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
        }

        val pickerHolder = arrayOfNulls<Picker>(1)
        val btnRow = buttons(host, "取消", "确定",
            { pickerHolder[0]?.dismiss() },
            {
                val value = current()
                pickerHolder[0]?.dismiss()
                onConfirm(value)
            }, centered = true)
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.topMargin = dp(host, 6)
        box.addView(btnRow, blp)

        val handle = Sheet.showCentered(host, box)
        pickerHolder[0] = Picker(handle, noteView)
    }

    // ---------- 第 N 节起止时间：四列滚轮联动 ----------

    @JvmStatic
    fun showTimeRange(
        host: Activity,
        title: String,
        startMin: Int,
        endMin: Int,
        gapMinutes: Int,
        minStart: Int,
        maxEnd: Int,
        onConfirm: (Int, Int) -> Unit
    ) {
        val gap = Math.max(1, gapMinutes)
        val lo = Math.max(0, Math.min(23 * 60 + 59, minStart))
        var hi = Math.max(0, Math.min(23 * 60 + 59, maxEnd))
        if (hi < lo + gap) hi = Math.min(23 * 60 + 59, lo + gap)
        if (hi < lo + gap) return
        var s = Math.max(lo, Math.min(hi - gap, startMin))
        var e = Math.max(s + gap, Math.min(hi, endMin))

        val hours = (0..23).map { String.format(java.util.Locale.US, "%02d", it) }
        val minutes = (0..59).map { String.format(java.util.Locale.US, "%02d", it) }

        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(host, 18), 0, dp(host, 18), dp(host, 12))
        box.addView(titleView(host, title))
        val noteTv = noteView(host, "开始与结束时刻直接滚动选择，结束会自动晚于开始至少 $gap 分钟")
        box.addView(noteTv)

        val itemH = 52f * host.resources.displayMetrics.density
        val timeRow = LinearLayout(host)
        timeRow.orientation = LinearLayout.HORIZONTAL
        timeRow.gravity = Gravity.CENTER_VERTICAL

        fun makeFrame(w1: WheelView, w2: WheelView): WheelFrame {
            val f = WheelFrame(host)
            f.itemHeight = itemH
            val inner = LinearLayout(host)
            inner.orientation = LinearLayout.HORIZONTAL
            inner.gravity = Gravity.CENTER_VERTICAL
            inner.addView(w1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            val colon = TextView(host)
            colon.text = ":"
            colon.setTextSize(20f)
            colon.includeFontPadding = false
            colon.gravity = Gravity.CENTER
            colon.typeface = android.graphics.Typeface.DEFAULT_BOLD
            colon.setTextColor(ThemeColors.color(host, R.color.text_primary))
            inner.addView(colon, LinearLayout.LayoutParams(dp(host, 12),
                ViewGroup.LayoutParams.MATCH_PARENT))
            inner.addView(w2, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            f.addView(inner, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return f
        }

        val sh = WheelView(host).apply { itemHeight = itemH; visibleRows = 3; setItems(hours, s / 60) }
        val sm = WheelView(host).apply { itemHeight = itemH; visibleRows = 3; setItems(minutes, s % 60) }
        val eh = WheelView(host).apply { itemHeight = itemH; visibleRows = 3; setItems(hours, e / 60) }
        val em = WheelView(host).apply { itemHeight = itemH; visibleRows = 3; setItems(minutes, e % 60) }

        val f1 = makeFrame(sh, sm)
        timeRow.addView(f1, LinearLayout.LayoutParams(0, Math.round(itemH * 3), 1f))

        val dash = TextView(host)
        dash.text = "—"
        dash.setTextSize(17f)
        dash.includeFontPadding = false
        dash.gravity = Gravity.CENTER
        dash.setTextColor(ThemeColors.color(host, R.color.text_primary))
        val dlp = LinearLayout.LayoutParams(dp(host, 22), Math.round(itemH * 3))
        timeRow.addView(dash, dlp)

        val f2 = makeFrame(eh, em)
        timeRow.addView(f2, LinearLayout.LayoutParams(0, Math.round(itemH * 3), 1f))

        val trLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        trLp.topMargin = dp(host, 6)
        box.addView(timeRow, trLp)

        var syncing = false
        fun applyWheels() {
            syncing = true
            sh.setIndex(s / 60, true)
            sm.setIndex(s % 60, true)
            eh.setIndex(e / 60, true)
            em.setIndex(e % 60, true)
            syncing = false
        }

        fun onStartPicked() {
            if (syncing) return
            var ns = Math.max(lo, Math.min(hi - gap, sh.selectedIndex() * 60 + sm.selectedIndex()))
            var ne = e
            if (ne < ns + gap) ne = Math.min(hi, ns + gap)
            if (ne > hi) { ne = hi; ns = Math.min(ns, hi - gap) }
            if (ns != s || ne != e) {
                s = ns
                e = ne
                applyWheels()
            } else {
                // 用户把开始滚出了边界：回弹到合法值
                if (sh.selectedIndex() * 60 + sm.selectedIndex() != s) applyWheels()
            }
        }

        fun onEndPicked() {
            if (syncing) return
            var ne = Math.max(s + gap, Math.min(hi, eh.selectedIndex() * 60 + em.selectedIndex()))
            var ns = s
            if (ns > ne - gap) ns = Math.max(lo, ne - gap)
            if (ne < ns + gap) ne = Math.min(hi, ns + gap)
            if (ns != s || ne != e) {
                s = ns
                e = ne
                applyWheels()
            } else {
                if (eh.selectedIndex() * 60 + em.selectedIndex() != e) applyWheels()
            }
        }

        sh.onChanged = { _, u -> if (u) onStartPicked() }
        sm.onChanged = { _, u -> if (u) onStartPicked() }
        eh.onChanged = { _, u -> if (u) onEndPicked() }
        em.onChanged = { _, u -> if (u) onEndPicked() }

        val pickerHolder = arrayOfNulls<Picker>(1)
        val btnRow = buttons(host, "取消", "确定",
            { pickerHolder[0]?.dismiss() },
            {
                val a = s
                val b = e
                pickerHolder[0]?.dismiss()
                onConfirm(a, b)
            })
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.topMargin = dp(host, 4)
        box.addView(btnRow, blp)

        val handle = showPanel(host, box, 0)
        pickerHolder[0] = Picker(handle, noteTv)
    }
}
