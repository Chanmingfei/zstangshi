package com.tstc.zstangshi.jw

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tstc.zstangshi.R
import com.tstc.zstangshi.coui.CouiMainActivity
import com.tstc.zstangshi.data.Store

/**
 * 新成绩提醒：冷启动后台自动登录成功后，静默核对一次成绩；
 * 与上次核对时的成绩签名（课名|分数）对比，发现新出分的课就发一条系统通知，
 * 点通知直达「成绩」页。
 *
 * 节流：距上次核对不足 30 分钟不重复打接口（成绩页自身的 30 分钟进程缓存独立于此）。
 * 首次使用（还没有签名）只记录不提醒，避免装机后第一下就弹一堆旧成绩。
 */
object GradeReminder {

    const val EXTRA_OPEN_TAB = "zsts.open_tab"

    private const val CHANNEL_ID = "grade_alert"
    private const val NOTIFY_ID = 2001
    private const val MIN_INTERVAL = 30 * 60_000L

    /** 后台线程调用；任何异常都不外抛（提醒失败不影响登录 / 同步主流程）。 */
    @JvmStatic
    fun maybeCheck(context: Context) {
        try {
            val c = context.applicationContext
            val store = Store(c)
            if (!store.gradeNotifyOn()) return
            val now = System.currentTimeMillis()
            if (now - store.gradeCheckedAt() < MIN_INTERVAL) return
            store.setGradeCheckedAt(now)

            val d = JwApi(store).grades()
            if (!d.ok || d.rows.isEmpty()) return

            val sig = d.rows.joinToString("\n") { it.title + "|" + it.value }
            val prev = store.gradeSeenSig()
            store.saveGradeSeenSig(sig)
            if (prev.isEmpty() || prev == sig) return

            val prevSet = prev.split("\n").toHashSet()
            val fresh = d.rows.filter { (it.title + "|" + it.value) !in prevSet }
            if (fresh.isEmpty()) return
            notify(c, fresh)
        } catch (_: Throwable) {
        }
    }

    private fun notify(c: Context, fresh: List<JwApi.Row>) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "成绩提醒", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "教务出新成绩时提醒（可在「我的」关闭）" }
            )
        }
        val names = fresh.take(3).joinToString("、") { it.title }
        val text = if (fresh.size > 3) "$names 等 ${fresh.size} 门" else names

        val open = Intent(c, CouiMainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_TAB, 2)
        val pi = PendingIntent.getActivity(
            c, 21, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = Notification.Builder(c, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_focus_emblem)
            .setContentTitle("出新成绩啦")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
        try {
            nm.notify(NOTIFY_ID, b.build())
        } catch (_: Throwable) {
        }
    }
}
