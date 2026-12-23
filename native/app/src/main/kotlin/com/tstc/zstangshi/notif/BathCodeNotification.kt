package com.tstc.zstangshi.notif

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.tstc.zstangshi.CampusCardActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.wanxiao.BathClient
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * 约澡（智慧用水）预约验证码的常驻通知，排版对齐约澡 App：
 *   - 标题 / 大文本首行：验证码（6 位数字，锁屏上最显眼）；
 *   - 副行：浴室名 + 「· 当日有效」；
 *   - 常驻、划不掉，当日结束（验证码失效）自动消失，不显示倒计时；
 *   - API 36+ 尝试提升为实况通知（超级岛 / 流体云）：`shortCriticalText` + BigTextStyle。
 *
 * 取消预约、验证码为空或已过期时撤掉对应通知。所有异常吞掉，不能影响预约主流程。
 */
object BathCodeNotification {

    const val CHANNEL_ID = "bath_code"
    const val NOTIFY_ID = 47301
    private const val TAG_PREFIX = "bath_code:"
    private const val PREFS = "bath_code_notif"
    private const val KEY_TAGS = "tags"
    private const val BRAND_COLOR = 0xFF761519.toInt()

    private fun nm(ctx: Context): NotificationManager? =
        ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val m = nm(ctx) ?: return
        val ch = NotificationChannel(CHANNEL_ID, "洗浴验证码",
            NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "浴室预约的洗浴验证码，锁屏上可直接查看"
        ch.setShowBadge(false)
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC)
        m.createNotificationChannel(ch)
    }

    /**
     * 按当前预约列表对齐通知：有码的发常驻通知，已取消 / 失效 / 过期的撤掉。
     * 没有通知权限时只清理旧通知，不发新的（等授权后再次 sync 补发）。
     */
    fun sync(ctx: Context, orders: List<BathClient.Order>) {
        try {
            val m = nm(ctx)
            val p = prefs(ctx)
            val old = HashSet(p.getStringSet(KEY_TAGS, emptySet()) ?: emptySet())

            val desired = LinkedHashMap<String, BathClient.Order>()
            val now = System.currentTimeMillis()
            for (o in orders) {
                val code = o.code.trim()
                if (code.isEmpty()) continue
                if (expireAt(o) <= now) continue
                val key = o.orderNo.ifEmpty {
                    (o.bathroomCode.ifEmpty { "room" }) + "_" + code
                }
                desired[key] = o
            }

            // 撤掉不再需要的旧通知
            for (k in old) {
                if (!desired.containsKey(k)) {
                    try { m?.cancel(TAG_PREFIX + k, NOTIFY_ID) } catch (_: Throwable) {}
                }
            }

            if (desired.isEmpty()) {
                p.edit().putStringSet(KEY_TAGS, emptySet()).apply()
                return
            }
            if (!Api36.notificationsPermissionGranted(ctx)) {
                p.edit().putStringSet(KEY_TAGS, emptySet()).apply()
                return
            }

            ensureChannel(ctx)
            for ((k, o) in desired) {
                try {
                    m?.notify(TAG_PREFIX + k, NOTIFY_ID, build(ctx, o))
                } catch (_: Throwable) {}
            }
            p.edit().putStringSet(KEY_TAGS, HashSet(desired.keys)).apply()
        } catch (_: Throwable) {
        }
    }

    /** 撤掉全部洗浴验证码通知（取消预约 / 解绑 / 登录过期）。 */
    fun cancelAll(ctx: Context) {
        try {
            val m = nm(ctx)
            val p = prefs(ctx)
            val old = HashSet(p.getStringSet(KEY_TAGS, emptySet()) ?: emptySet())
            for (k in old) {
                try { m?.cancel(TAG_PREFIX + k, NOTIFY_ID) } catch (_: Throwable) {}
            }
            // 兜底：首次安装前残留的同 id 通知（tag 未知）按包内全部通知扫描太侵入，
            // 这里只清自己记录过的 tag。
            p.edit().putStringSet(KEY_TAGS, emptySet()).apply()
        } catch (_: Throwable) {
        }
    }

    /** 验证码「当日有效」：按预约时间所在自然日的 23:59:59 失效；解析不了就按今天。 */
    private fun expireAt(o: BathClient.Order): Long {
        val cal = Calendar.getInstance()
        val raw = o.orderDatetime.trim()
        if (raw.length >= 10) {
            try {
                val d = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).parse(raw.substring(0, 10))
                if (d != null) cal.time = d
            } catch (_: Throwable) {
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    private fun contentIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, CampusCardActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(Uri.parse("zstangshi://bath-code"))
        return PendingIntent.getActivity(ctx, NOTIFY_ID, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun build(ctx: Context, o: BathClient.Order): Notification {
        val code = o.code.trim()
        val room = o.bathroomName.trim().ifEmpty { "已预约" }
        val text = room + " · 当日有效"
        val left = Math.max(1000L, expireAt(o) - System.currentTimeMillis())
        val b = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(ctx, CHANNEL_ID)
        } else {
            Notification.Builder(ctx)
        }
        b.setSmallIcon(R.drawable.ic_focus_emblem)
            .setContentTitle(code)
            .setContentText(text)
            .setColor(BRAND_COLOR)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setTimeoutAfter(left)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(contentIntent(ctx))
            .setStyle(Notification.BigTextStyle()
                .setBigContentTitle(code)
                .bigText(text))
        val extras = Bundle()
        extras.putBoolean("android.requestPromotedOngoing", true)
        b.addExtras(extras)
        Api36.setShortCriticalText(b, code)

        val n = b.build()
        if (Build.VERSION.SDK_INT < Api36.MIN_API || Api36.hasPromotableCharacteristics(n)) {
            return n
        }
        // API 36 初版要求 colorized 才认（与 FocusNotification 同样的兜底）
        try {
            b.setColorized(true)
            return b.build()
        } catch (_: Throwable) {
            return n
        }
    }
}
