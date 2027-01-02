package com.tstc.zstangshi.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.tstc.zstangshi.coui.CouiMainActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.WidgetDay
import java.util.Calendar

/**
 * 「今日课程」小组件。
 *
 * 刷新策略：
 *   - 系统那 30 分钟的 updatePeriodMillis 只当兜底；
 *   - 倒计时是静态的「距上课 N 分钟 / 距下课 N 分钟」，自己排一个 AlarmManager
 *     每分钟整点重算一次：分钟数自然往下走，上下课边界（第三门下课后第四门顶上来）也在同一刷新里换掉。
 *
 * 内容由 [WidgetData] 算，4×2 用固定三行静态布局渲染（不再走 ListView /
 * RemoteViewsService），标题、课程行、倒计时与右下角「后面还有 N 节课」
 * 都在同一次 updateAppWidget 里刷新，避免部分桌面缓存列表导致文字不同步。
 */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        render(c, mgr, ids)
    }

    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c, intent)
        if (ACTION_TICK == intent.action) {
            refreshAll(c)
        }
    }

    override fun onEnabled(c: Context) {
        refreshAll(c)
    }

    override fun onAppWidgetOptionsChanged(c: Context, mgr: AppWidgetManager, id: Int, opts: Bundle?) {
        render(c, mgr, intArrayOf(id))
    }

    override fun onDisabled(c: Context) {
        // 还有 2×2 小组件在桌面上时别取消闹钟，它还要靠每分钟刷新走倒计时
        if (!anyWidgetLeft(c)) cancelTick(c)
    }

    companion object {
        internal const val ACTION_TICK = "com.tstc.zstangshi.widget.TICK"

        /**
         * 4×2 卡片里能放下的课程行数：第 4 门起不再渲染，改在右下角提示「后面还有 N 节课」。
         * 已上完的课由 [WidgetDay.remaining] 过滤掉，所以第一节下课后后面的课会自动顶上来。
         */
        internal const val VISIBLE_ROWS = 3

        /** 全量重画 + 重排下一个闹钟（4×2 与 2×2 两种尺寸一起刷新）。 */
        @JvmStatic
        fun refreshAll(c: Context) {
            // 鸿蒙兼容层可能没有 AppWidgetManager（NoClassDefFoundError 是 Error，不是 Exception）：
            // 小组件刷新失败绝不能影响登录、同步、保存课表这些主流程。
            try {
                val mgr = AppWidgetManager.getInstance(c) ?: return
                val ids = mgr.getAppWidgetIds(ComponentName(c, TodayWidget::class.java))
                if (ids != null && ids.isNotEmpty()) render(c, mgr, ids)
                val smallIds = mgr.getAppWidgetIds(ComponentName(c, TodayWidgetSmall::class.java))
                if (smallIds != null && smallIds.isNotEmpty()) TodayWidgetSmall.render(c, mgr, smallIds)
            } catch (_: Throwable) {
            }
        }

        /** 桌面上是否还挂着任一种「今日课程」小组件。 */
        internal fun anyWidgetLeft(c: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(c) ?: return false
            val big = mgr.getAppWidgetIds(ComponentName(c, TodayWidget::class.java))
            if (big != null && big.isNotEmpty()) return true
            val small = mgr.getAppWidgetIds(ComponentName(c, TodayWidgetSmall::class.java))
            return small != null && small.isNotEmpty()
        }

        /** 点击小组件直达课表页（复用已有任务栈里的唯一实例）。 */
        internal fun openPendingIntent(c: Context): PendingIntent {
            val open = Intent(c, CouiMainActivity::class.java)
                .putExtra(com.tstc.zstangshi.jw.GradeReminder.EXTRA_OPEN_TAB, 1)
                // 复用已有任务栈里唯一的 CouiMainActivity（否则会再叠一个实例，返回时首页跳两次）
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                c, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun render(c: Context, mgr: AppWidgetManager, ids: IntArray?) {
            if (ids == null || ids.isEmpty()) return
            val snap = WidgetData.load(c, VISIBLE_ROWS)
            Log.d(
                "ZSTS-WIDGET", "rows=" + snap.card.chips.size +
                    " more=" + snap.card.more + " nextMin=" + snap.nextRefreshMin +
                    " title=" + snap.card.title
            )

            val v = RemoteViews(c.packageName, R.layout.widget_today)
            v.setTextViewText(R.id.w_title, snap.card.title)
            v.setTextViewText(R.id.w_meta, snap.card.sub)

            val pi = openPendingIntent(c)
            val accent = com.tstc.zstangshi.ui.ThemeColors.swatch(
                c, com.tstc.zstangshi.data.Store(c).themeColor()
            )

            val chips = snap.card.chips
            val noRows = chips.isEmpty()
            v.setViewVisibility(R.id.w_rows, if (noRows) View.GONE else View.VISIBLE)
            // 没有课程条时，用一句话占住中间，而不是留一片空白
            var note = snap.card.note
            if (noRows && note.isEmpty()) note = c.getString(R.string.widget_none)
            v.setTextViewText(R.id.w_none, note)
            v.setViewVisibility(R.id.w_none, if (noRows) View.VISIBLE else View.GONE)

            // 固定三行课程（静态布局，与标题/更多提示同一次 updateAppWidget 生效）
            val rows = arrayOf(
                intArrayOf(R.id.w_row1, R.id.w_name1, R.id.w_line1, R.id.w_bar1, R.id.w_cd1),
                intArrayOf(R.id.w_row2, R.id.w_name2, R.id.w_line2, R.id.w_bar2, R.id.w_cd2),
                intArrayOf(R.id.w_row3, R.id.w_name3, R.id.w_line3, R.id.w_bar3, R.id.w_cd3),
            )
            for (i in 0 until VISIBLE_ROWS) {
                val rowId = rows[i][0]
                val nameId = rows[i][1]
                val lineId = rows[i][2]
                val barId = rows[i][3]
                val cdId = rows[i][4]
                val ch = chips.getOrNull(i)
                if (ch == null) {
                    v.setViewVisibility(rowId, View.GONE)
                    continue
                }
                v.setViewVisibility(rowId, View.VISIBLE)
                v.setTextViewText(nameId, ch.name)
                v.setTextViewText(lineId, ch.line)
                v.setViewVisibility(lineId, if (ch.line.isEmpty()) View.GONE else View.VISIBLE)
                v.setInt(barId, "setBackgroundResource", WidgetData.barColorRes(ch.colorIndex))
                // 正在上的课显示「距下课 N 分钟」，下一门显示「距上课 N 分钟」，其余无
                val cdText = if (ch.cdKind != WidgetDay.Chip.CD_NONE)
                    WidgetDay.countdownText(ch.cdKind, ch.cdMin, WidgetData.nowMinute()) else ""
                val tag = if (cdText.isNotEmpty()) cdText else ch.tag
                v.setTextViewText(cdId, tag)
                v.setViewVisibility(cdId, if (tag.isEmpty()) View.GONE else View.VISIBLE)
                v.setTextColor(cdId, accent)
                v.setOnClickPendingIntent(rowId, pi)
            }

            // 装不下的课：右下角一行小字「后面还有 N 节课」
            val more = snap.card.more
            if (more > 0) {
                v.setTextViewText(R.id.w_more, c.getString(R.string.widget_more, more))
                v.setViewVisibility(R.id.w_more, View.VISIBLE)
            } else {
                v.setTextViewText(R.id.w_more, "")
                v.setViewVisibility(R.id.w_more, View.GONE)
            }

            v.setOnClickPendingIntent(R.id.w_title, pi)
            v.setOnClickPendingIntent(R.id.w_meta, pi)
            v.setOnClickPendingIntent(R.id.w_none, pi)

            mgr.updateAppWidget(ids, v)

            scheduleTick(c)
        }

        /**
         * 倒计时是静态的「距上课 N 分钟 / 距下课 N 分钟」，所以每分钟整点重算一次：
         * 分钟数会自然往下走，上课 / 下课边界也会在这一分钟内被换掉。
         */
        internal fun scheduleTick(c: Context) {
            val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            cancelTick(c)

            val cal = Calendar.getInstance()
            cal.add(Calendar.MINUTE, 1)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val at = cal.timeInMillis

            // 精确闹钟需要权限且部分 ROM 会拦；用 set() 即可（亮屏时基本准时，息屏可能被系统顺延一点）
            am.set(AlarmManager.RTC_WAKEUP, at, tickIntent(c))
        }

        private fun tickIntent(c: Context): PendingIntent {
            val i = Intent(c, TodayWidget::class.java)
            i.action = ACTION_TICK
            return PendingIntent.getBroadcast(
                c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun cancelTick(c: Context) {
            val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(tickIntent(c))
        }
    }
}
