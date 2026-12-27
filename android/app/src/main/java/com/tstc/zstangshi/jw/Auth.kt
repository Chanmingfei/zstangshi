package com.tstc.zstangshi.jw

import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.data.WeekMath

/**
 * 登录 + 同步的共用流程。
 *
 * 以前这段逻辑散在「我的」页里，加自动登录之后冷启动也要走一遍，所以抽出来：
 *   - 登录成功不代表课表是新的，只有「本地没有 / 超过 12 小时 / 用户主动点同步」才去抓；
 *   - 抓回来的课表先落盘，再让 UI 刷新（进程被杀也不丢）；
 *   - 开学日期教务不给，第一次同步用「今天所在周的周一」兜底，用户改过就用改过的。
 */
class Auth private constructor() {

    class Outcome {
        /** 登录成功 */
        @JvmField
        var ok: Boolean = false

        /** 顺带同步了课表 */
        @JvmField
        var synced: Boolean = false

        @JvmField
        var courses: Int = 0

        @JvmField
        var message: String = ""
    }

    companion object {

        /** 本地多久没同步就认为该刷一次 */
        private const val STALE_MS = 12 * 3600_000L

        /** 冷启动能不能直接自动登录：开关打开 + 账号密码都在本地。 */
        @JvmStatic
        fun canAutoLogin(s: Store): Boolean {
            return s.autoLogin() && s.user().isNotEmpty() && s.pass().isNotEmpty()
        }

        @JvmStatic
        fun loginAndMaybeSync(user: String, pass: String, store: Store, forceSync: Boolean): Outcome {
            return loginAndMaybeSync(user, pass, store, forceSync, false, false)
        }

        @JvmStatic
        fun loginAndMaybeSync(
            user: String, pass: String, store: Store, forceSync: Boolean, preserveManual: Boolean
        ): Outcome {
            return loginAndMaybeSync(user, pass, store, forceSync, preserveManual, false)
        }

        /**
         * @param preserveManual 拉回教务课表时是否保留本地手工添加的课与手动停课/调课。
         *   `true` = 同一账号刷新（开机自动同步），手工课不能丢；
         *   `false` = **切换账号**，口径是整体覆盖，必须传 false。
         */
        @JvmStatic
        fun loginAndMaybeSync(
            user: String,
            pass: String,
            store: Store,
            forceSync: Boolean,
            preserveManual: Boolean,
            keepActive: Boolean
        ): Outcome {
            val o = Outcome()
            val c = JwClient(store)
            val r = c.login(user, pass)
            if (!r.ok) {
                o.message = r.message
                return o
            }
            o.ok = true
            // 姓名是登录顺带抓回来的，写进本地（绑定学号，换账号不串）
            if (r.studentName.isNotEmpty()) store.setStudentName(r.studentName, user)

            val stale = System.currentTimeMillis() - store.lastSync() > STALE_MS
            if (!forceSync && store.hasLocal() && !stale) return o

            val t = c.fetchTimetable()
            val tt = t.timetable
            if (t.ok && tt != null) {
                val old = store.startDate(t.semesterId)
                tt.semester.startDate = if (old.isEmpty()) guessStart() else old
                if (preserveManual) {
                    // 教务覆盖本地，但手工课与手动调课要留住
                    TimetableMerge.keepManual(tt, store.loadTimetable(tt.semester.id))
                }
                // 后台自动登录只刷新数据，不抢用户自己选中的课表
                if (keepActive && store.activeSemester().isNotEmpty()) {
                    store.saveTimetableKeepActive(tt)
                } else {
                    store.saveTimetable(tt)
                }
                o.synced = true
                o.courses = tt.courses.size
            } else {
                // 登录成功但抓课表失败：把原因带出去，别静默失败
                o.message = t.message
            }
            return o
        }

        /**
         * 教务不返回开学日期。第一次同步时按「今天所在周 = 第 1 周」倒推，
         * 用户可以在「我的 → 开学第一周周一」里改，改过就记住。
         */
        @JvmStatic
        fun guessStart(): String {
            return WeekMath.normalizeToMonday(WeekMath.todayDateLabel())
        }

        /** 只判断密码对不对，不动课表（「我的」里改密码、登录页点登录都用它）。 */
        @JvmStatic
        fun loginOnly(user: String, pass: String, store: Store): JwClient.Result {
            return JwClient(store).login(user, pass)
        }

        /** 首页下拉刷新用：强制探测会话是否还活着（不等 30 秒免探测窗口）。 */
        @JvmStatic
        fun loginOnlyForce(user: String, pass: String, store: Store): JwClient.Result {
            return JwClient(store).login(user, pass, true)
        }

        @JvmStatic
        fun courseCount(t: Timetable?): Int {
            return if (t == null) 0 else t.courses.size
        }
    }
}
