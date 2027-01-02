package com.tstc.zstangshi.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.WidgetDay

/**
 * 「今日课程」2×2 紧凑版小组件。
 *
 * 与 4×2 版共用同一套数据与刷新机制（[WidgetData] / [TodayWidget.refreshAll]）：
 *   - 顶部一行：标题 + 日期/周次；
 *   - 中间：当前正在上（或下一门）课程起最多两门的色条、课名、时间与教室；
 *     第一门课下面显示「距上课 N 分钟」/「距下课 N 分钟」，由每分钟整点的刷新走字；
 *   - 底部右下角：装不下时提示「后面还有 N 节课」；
 *   - 没有课 / 没课表 / 未开学等状态直接显示一句话提示。
 */
class TodayWidgetSmall : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        render(c, mgr, ids)
    }

    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c, intent)
        if (intent.action == TodayWidget.ACTION_TICK) {
            TodayWidget.refreshAll(c)
        }
    }

    override fun onEnabled(c: Context) {
        TodayWidget.refreshAll(c)
    }

    override fun onDisabled(c: Context) {
        // 4×2 版还在桌面时闹钟不能撤：两者共用同一个边界闹钟
        if (!TodayWidget.anyWidgetLeft(c)) TodayWidget.cancelTick(c)
    }

    companion object {

        /** 2×2 空间能放下两门课（正在上的优先，其余按时间顺序补上）。 */
        private const val MAX_COURSES = 2

        internal fun render(c: Context, mgr: AppWidgetManager, ids: IntArray?) {
            if (ids == null || ids.isEmpty()) return
            val snap = WidgetData.load(c, MAX_COURSES)
            val card = snap.card
            val chips = card.chips

            val v = RemoteViews(c.packageName, R.layout.widget_today_small)

            val title: String
            val meta = if (snap.state == WidgetDay.OK) card.sub else ""
            val accent = com.tstc.zstangshi.ui.ThemeColors.swatch(
                c, com.tstc.zstangshi.data.Store(c).themeColor()
            )
            if (chips.isNotEmpty()) {
                title = when {
                    chips[0].tag == "明天" -> "明日课程"
                    chips[0].ongoing -> "正在上课"
                    else -> "今日课程"
                }
                v.setViewVisibility(R.id.ws_course, View.VISIBLE)
                v.setViewVisibility(R.id.ws_none, View.GONE)
                bindRow(
                    v, chips[0],
                    rowId = R.id.ws_course,
                    nameId = R.id.ws_name,
                    lineId = R.id.ws_line,
                    barId = R.id.ws_bar,
                    cdId = R.id.ws_cd,
                    accent = accent,
                )
                val second = chips.getOrNull(1)
                v.setViewVisibility(R.id.ws_course2, if (second == null) View.GONE else View.VISIBLE)
                if (second != null) {
                    bindRow(
                        v, second,
                        rowId = R.id.ws_course2,
                        nameId = R.id.ws_name2,
                        lineId = R.id.ws_line2,
                        barId = R.id.ws_bar2,
                        cdId = R.id.ws_cd2,
                        accent = accent,
                    )
                }
                // 装不下的课：右下角一行小字「后面还有 N 节课」
                val more = card.more
                if (more > 0) {
                    v.setTextViewText(R.id.ws_more, c.getString(R.string.widget_more, more))
                    v.setViewVisibility(R.id.ws_more, View.VISIBLE)
                } else {
                    v.setTextViewText(R.id.ws_more, "")
                    v.setViewVisibility(R.id.ws_more, View.GONE)
                }
            } else {
                title = card.title
                v.setViewVisibility(R.id.ws_course, View.GONE)
                v.setViewVisibility(R.id.ws_course2, View.GONE)
                v.setViewVisibility(R.id.ws_more, View.GONE)
                val note = if (card.note.isEmpty()) c.getString(R.string.widget_none) else card.note
                v.setTextViewText(R.id.ws_none, note)
                v.setViewVisibility(R.id.ws_none, View.VISIBLE)
            }
            v.setTextViewText(R.id.ws_title, title)
            v.setTextViewText(R.id.ws_meta, meta)
            v.setViewVisibility(R.id.ws_meta, if (meta.isEmpty()) View.GONE else View.VISIBLE)

            v.setOnClickPendingIntent(R.id.ws_root, TodayWidget.openPendingIntent(c))
            mgr.updateAppWidget(ids, v)
            TodayWidget.scheduleTick(c)
        }

        /** 把一门课填进指定行（色条颜色 / 课名 / 时间教室 / 倒计时）。 */
        private fun bindRow(
            v: RemoteViews,
            chip: WidgetDay.Chip,
            rowId: Int,
            nameId: Int,
            lineId: Int,
            barId: Int,
            cdId: Int,
            accent: Int,
        ) {
            v.setTextViewText(nameId, chip.name)
            v.setTextViewText(lineId, chip.line)
            v.setViewVisibility(lineId, if (chip.line.isEmpty()) View.GONE else View.VISIBLE)
            v.setInt(barId, "setBackgroundResource", WidgetData.barColorRes(chip.colorIndex))
            // 该课程下方显示「距下课 N 分钟」（正在上）或「距上课 N 分钟」（下一门）
            val cdText = if (chip.cdKind != WidgetDay.Chip.CD_NONE)
                WidgetDay.countdownText(chip.cdKind, chip.cdMin, WidgetData.nowMinute()) else ""
            v.setTextViewText(cdId, cdText)
            v.setViewVisibility(cdId, if (cdText.isEmpty()) View.GONE else View.VISIBLE)
            v.setTextColor(cdId, accent)
        }
    }
}
