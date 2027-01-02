package com.tstc.zstangshi.jw

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.tstc.zstangshi.LoginActivity
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.widget.TodayWidget

/**
 * 教务会话的全局状态。
 *
 * 冷启动不再卡在自动登录页：有账号密码的设备先进主界面，登录在后台跑。
 * 用户真点到需要教务的功能（成绩 / 选课 / 同步等）时：
 *   · 后台已经登好 → 直接放行；
 *   · 还在登 → 打开登录页等待，完成后自动回到原功能；
 *   · 登失败 / 根本没开自动登录 → 走原来的手动登录流程。
 *
 * 待办动作只存一个（用户不会同时点两个教务功能），存的是 Runnable，
 * 由 MainActivity 回到前台时消费 —— 避免 Activity 重建后丢失上下文。
 */
object JwSession {

    const val IDLE = 0
    const val LOGGING_IN = 1
    const val OK = 2
    const val FAILED = 3

    @Volatile
    var state: Int = IDLE
        private set

    @Volatile
    var message: String = ""
        private set

    private var pending: Runnable? = null
    private val ui = Handler(Looper.getMainLooper())

    @JvmStatic
    fun isLoggingIn(): Boolean = state == LOGGING_IN

    @JvmStatic
    fun isReady(): Boolean = state == OK

    /** 冷启动后台登录：只碰 Store 与全局状态，不持有任何 Activity。 */
    @Synchronized
    @JvmStatic
    fun startBackground(app: Context, store: Store) {
        if (!Auth.canAutoLogin(store)) return
        if (state == LOGGING_IN || state == OK) return
        state = LOGGING_IN
        message = ""
        val appCtx = app.applicationContext
        Thread {
            val o = Auth.loginAndMaybeSync(store.user(), store.pass(), store, false, true, true)
            state = if (o.ok) OK else FAILED
            message = if (o.ok) "" else o.message
            try {
                TodayWidget.refreshAll(appCtx)
            } catch (ignored: Throwable) {
            }
            // 登录成功顺手核对一次成绩：出新分就发通知（内部自带节流与异常兜底）
            if (o.ok) {
                try {
                    GradeReminder.maybeCheck(appCtx)
                } catch (ignored: Throwable) {
                }
            }
        }.start()
    }

    /**
     * 进主界面时兜底：除了启动页，从桌面小组件、最近任务恢复等入口直接进
     * MainActivity 时也要在后台把教务登好，不必等用户点到成绩 / 选课才登录。
     */
    @JvmStatic
    fun ensureBackground(app: Context, store: Store) {
        if (state == IDLE && Auth.canAutoLogin(store)) startBackground(app, store)
    }

    /** 是否开启自动登录且本地有学号密码（可在后台自动完成教务登录）。 */
    @JvmStatic
    fun canAutoLogin(store: Store): Boolean = Auth.canAutoLogin(store)

    /**
     * 需要教务会话的页面在刷新 / 读取时调用：
     *  - 会话已就绪 → 返回 true（直接继续）；
     *  - 开了自动登录且有学号密码 → 确保后台登录已启动并返回 true，调用方轮询等待，
     *    期间保持「刷新中」状态（不再跳登录页）；
     *  - 否则返回 false，由调用方走原来的手动登录提示 / 登录页流程。
     */
    @JvmStatic
    fun ensureAutoLogin(app: Context, store: Store): Boolean {
        if (state == OK) return true
        if (!Auth.canAutoLogin(store)) return false
        if (state != LOGGING_IN) startBackground(app, store)
        return true
    }

    /** 手动登录成功后调用：后台可能还在跑，这里直接把状态顶成成功。 */
    @JvmStatic
    fun markManualLogin() {
        state = OK
        message = ""
    }

    /** 用户主动退出 / 清除账号时调用。 */
    @JvmStatic
    fun reset() {
        state = IDLE
        message = ""
        pending = null
    }

    /**
     * 需要教务会话的功能统一走这里。
     * @param action 登录可用后要执行的动作（主线程）。
     */
    @JvmStatic
    fun request(host: Activity, action: Runnable?) {
        if (state == OK) {
            action?.run()
            return
        }
        pending = action
        val i = Intent(host, LoginActivity::class.java)
        i.putExtra(LoginActivity.EXTRA_RETURN, true)
        i.putExtra(LoginActivity.EXTRA_MESSAGE,
                if (state == FAILED && message.isNotEmpty()) message else "")
        host.startActivity(i)
    }

    /**
     * LoginActivity 轮询到后台登录结束时调用：成功就关掉自己，让 MainActivity
     * 的 onResume 去执行待办动作；失败则留在登录页让用户手动填。
     */
    @JvmStatic
    fun backgroundSettled(): Boolean = state != LOGGING_IN

    @JvmStatic
    fun takePending(): Runnable? {
        val r = pending
        pending = null
        return r
    }

    /** 用户在登录页直接返回 / 放弃登录：清掉挂起的动作，别等下次登录成功时突然触发。 */
    @JvmStatic
    fun clearPending() {
        pending = null
    }

    /** MainActivity 回到前台时消费待办动作。 */
    @JvmStatic
    fun runPending() {
        ui.post {
            if (state != OK) return@post
            takePending()?.run()
        }
    }

    @JvmStatic
    fun toastFailure(host: Activity) {
        if (message.isNotEmpty()) Toast.makeText(host, message, Toast.LENGTH_LONG).show()
    }
}
