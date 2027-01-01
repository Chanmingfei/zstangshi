package com.tstc.zstangshi.coui

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.BuildConfig
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.notif.Api36
import com.tstc.zstangshi.notif.BathCodeNotification
import com.tstc.zstangshi.wanxiao.BathClient
import com.tstc.zstangshi.wanxiao.IcbcRecharge
import com.tstc.zstangshi.wanxiao.WanxiaoClient
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * 校园卡（完美校园 + 智慧用水 / 约澡）数据控制器：业务口径与旧版 CampusCardActivity 完全一致。
 *
 * - 绑定：手机号 + 短信验证码登录完美校园（内存兜底会话 + 本地保存）；
 * - 卡面：余额 / 补助 / 姓名 / 学号 / 卡号来自本地快照，刷新时拉最新；
 * - 约澡：浴室列表、当前预约验证码、洗浴限时限额，不走缓存，进页即联网刷新；
 * - 交易明细：默认近一个月，可按月份查最近 36 个自然月，结果按月份落缓存；
 * - 登录过期时弹出重新绑定提示，确认后清空本地凭据回到绑定页。
 */
internal class CouiCampusCardController(
    private val host: Activity,
    private val store: Store,
) {
    private val main = Handler(Looper.getMainLooper())
    private var disposed = false

    // ── 账号 / 卡面 ──
    var loggedIn by mutableStateOf(store.wanxiaoLoggedIn())
        private set
    var balance by mutableStateOf(store.wanxiaoBalance())
        private set
    var subsidy by mutableStateOf(store.wanxiaoSubsidy())
        private set
    var holderName by mutableStateOf(store.wanxiaoName())
        private set
    var studentNo by mutableStateOf(store.wanxiaoStudentNo())
        private set
    var cardNo by mutableStateOf(store.wanxiaoCardNo())
        private set

    // ── 刷新 ──
    var busy by mutableStateOf(false)
        private set
    var pulling by mutableStateOf(false)
        private set
    private var tradesSeq = 0

    // ── 登录绑定 ──
    var phone by mutableStateOf(store.wanxiaoMobile())
    var code by mutableStateOf("")
    var loginStatus by mutableStateOf("")
    var sendingCode by mutableStateOf(false)
        private set
    var loggingIn by mutableStateOf(false)
        private set
    var cdLeft by mutableStateOf(0)
        private set
    private var pending: WanxiaoClient.Session? = null
    private var cdTask: Runnable? = null

    val codeBtnLabel: String
        get() = when {
            sendingCode -> "发送中…"
            cdLeft > 0 -> "重新获取(${cdLeft}s)"
            else -> "获取验证码"
        }
    val canSendCode: Boolean
        get() = !sendingCode && cdLeft <= 0 && !loggingIn

    // ── 约澡 ──
    var bathRooms by mutableStateOf<List<BathClient.Room>>(emptyList())
        private set
    var bathOrders by mutableStateOf<List<BathClient.Order>>(emptyList())
        private set
    var bathLimit by mutableStateOf<BathClient.Limit?>(null)
        private set
    var bathLoaded by mutableStateOf(false)
        private set
    var bathLoading by mutableStateOf(false)
        private set
    var bathErr by mutableStateOf("")
        private set
    private var bathBusy = false
    private var bathNotifyAsked = false

    // ── 交易明细 ──
    var selMonth by mutableStateOf("")
        private set
    var trades by mutableStateOf<List<WanxiaoClient.Trade>>(emptyList())
        private set
    var tradesLoading by mutableStateOf(false)
        private set

    var expiredVisible by mutableStateOf(false)
        private set

    init {
        trades = parseTrades(store.wanxiaoTrades(selMonth))
        if (loggedIn) reload(true)
    }

    private fun alive(): Boolean = !disposed && !host.isFinishing && !host.isDestroyed

    private fun toast(msg: String) {
        if (alive() && msg.isNotEmpty()) Toast.makeText(host, msg, Toast.LENGTH_SHORT).show()
    }

    private fun readProfile() {
        balance = store.wanxiaoBalance()
        subsidy = store.wanxiaoSubsidy()
        holderName = store.wanxiaoName()
        studentNo = store.wanxiaoStudentNo()
        cardNo = store.wanxiaoCardNo()
    }

    // ---------- 刷新 ----------

    fun refresh() {
        reload(true)
    }

    fun pullRefresh() {
        if (disposed) return
        if (!loggedIn || BuildConfig.DEMO_MODE) {
            pulling = false
            if (!loggedIn) toast("请先绑定校园卡")
            return
        }
        pulling = true
        // 已有刷新在跑：等本轮结束再收起指示器（reload 完成时统一清 pulling）
        if (busy) return
        reload(false)
    }

    /** @param silent 仅刷新失败时静默保留缓存 */
    private fun reload(silent: Boolean) {
        if (busy || !loggedIn || BuildConfig.DEMO_MODE) {
            pulling = false
            return
        }
        busy = true
        val month = selMonth
        val seq = ++tradesSeq
        tradesLoading = true
        bathLoading = true
        Thread({
            val s = storeSession()
            var msg = ""
            var expired = false
            var bathErrMsg = ""
            var st: BathClient.State? = null
            var cfg: BathClient.Config? = null
            try {
                val base = WanxiaoClient.loadBaseInfo(s)
                if (base.ok) {
                    store.saveWanxiaoProfile(s.name, s.studentNo, s.school,
                        s.cardNo, s.balance, s.subsidy)
                    markHome()
                } else {
                    msg = base.message
                    if (msg.contains("过期")) expired = true
                }
                if (!expired) {
                    val r = tradeRange(month)
                    val tr = WanxiaoClient.loadTrades(s, r.first, r.second, 0, 100)
                    if (tr.ok) {
                        store.saveWanxiaoTrades(encodeTrades(tr.items), month)
                    } else if (msg.isEmpty()) {
                        msg = tr.message
                        if (msg.contains("过期")) expired = true
                    }
                }
                // 约澡数据：浴室列表 / 当前预约 / 洗浴限额
                try {
                    val c = bathConfig()
                    cfg = c
                    st = BathClient.fetch(c)
                } catch (e: Exception) {
                    bathErrMsg = e.message ?: "网络异常"
                }
            } catch (e: Exception) {
                if (msg.isEmpty()) msg = e.message ?: "网络异常"
            }
            val state = st
            val usedCfg = cfg
            main.post {
                if (disposed) return@post
                busy = false
                bathLoading = false
                pulling = false
                if (seq == tradesSeq) tradesLoading = false
                readProfile()
                if (seq == tradesSeq) trades = parseTrades(store.wanxiaoTrades(selMonth))
                if (usedCfg != null) {
                    store.saveWanxiaoCardIds(usedCfg.customerId, usedCfg.customerCode)
                }
                if (state != null) {
                    if (state.ok) {
                        applyBath(state)
                    } else {
                        bathErr = state.message.ifEmpty { "加载失败" }
                        if (state.expired) expired = true
                    }
                } else if (bathErrMsg.isNotEmpty()) {
                    bathErr = bathErrMsg
                }
                if (expired) showExpired()
                else if (msg.isNotEmpty() && !silent) toast(msg)
            }
        }, "coui-wx-reload").start()
    }

    fun selectMonth(month: String) {
        if (month == selMonth) return
        selMonth = month
        tradesLoading = true
        trades = parseTrades(store.wanxiaoTrades(month))
        fetchTrades(month, false)
    }

    /** 切换月份后单独拉取该月流水（结果按月份落缓存）。 */
    private fun fetchTrades(month: String, silent: Boolean) {
        if (!loggedIn || BuildConfig.DEMO_MODE) return
        val seq = ++tradesSeq
        tradesLoading = true
        Thread({
            val s = storeSession()
            var msg = ""
            var expired = false
            var ok = false
            try {
                val r = tradeRange(month)
                val tr = WanxiaoClient.loadTrades(s, r.first, r.second, 0, 100)
                if (tr.ok) {
                    store.saveWanxiaoTrades(encodeTrades(tr.items), month)
                    ok = true
                } else {
                    msg = tr.message
                    if (msg.contains("过期")) expired = true
                }
            } catch (e: Exception) {
                msg = e.message ?: "网络异常"
            }
            main.post {
                if (disposed || seq != tradesSeq) return@post
                tradesLoading = false
                if (selMonth == month) trades = parseTrades(store.wanxiaoTrades(month))
                if (expired) showExpired()
                else if (!ok && msg.isNotEmpty() && !silent) toast(msg)
            }
        }, "coui-wx-trades").start()
    }

    // ---------- 约澡 ----------

    private fun refreshBath(silent: Boolean) {
        if (!loggedIn) return
        bathLoading = true
        Thread({
            val cfg = bathConfig()
            var st: BathClient.State? = null
            var err = ""
            try {
                st = BathClient.fetch(cfg)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            main.post {
                if (disposed) return@post
                store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
                bathLoading = false
                if (st != null) {
                    if (st.ok) {
                        applyBath(st)
                    } else {
                        bathErr = st.message.ifEmpty { "加载失败" }
                        if (st.expired) showExpired()
                    }
                } else {
                    bathErr = err
                    if (!silent && err.isNotEmpty()) toast(err)
                }
            }
        }, "coui-bath-refresh").start()
    }

    private fun applyBath(st: BathClient.State) {
        bathRooms = st.rooms
        bathOrders = st.orders
        if (st.limit != null) bathLimit = st.limit
        bathErr = ""
        bathLoaded = true
        syncBathNotify()
        if (st.outid.isNotEmpty() && st.outid != studentNo) {
            store.saveWanxiaoProfile(holderName, st.outid, store.wanxiaoSchool(),
                cardNo, balance, subsidy)
            readProfile()
        }
    }

    private fun bathConfig(): BathClient.Config = BathClient.Config().apply {
        token = store.wanxiaoSession()
        outid = store.wanxiaoStudentNo()
        customerId = store.wanxiaoCustomerId()
        customerCode = store.wanxiaoCustomerCode()
    }

    private fun bathReset() {
        BathCodeNotification.cancelAll(host)
        bathRooms = emptyList()
        bathOrders = emptyList()
        bathLimit = null
        bathLoaded = false
        bathErr = ""
        bathLoading = false
        bathBusy = false
    }

    fun book(room: BathClient.Room) {
        if (bathBusy) return
        bathBusy = true
        toast("正在预约…")
        Thread({
            val cfg = bathConfig()
            val lim = bathLimit
            val tmin = lim?.maxTime ?: 30
            val fareFen = lim?.maxFareFen ?: 200
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                val dt = BathClient.bookDatetime()
                res = BathClient.book(cfg, room.code, dt, fareFen, tmin)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            main.post {
                if (disposed) return@post
                store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
                bathBusy = false
                if (res != null && res.ok) {
                    val code = res.verificationCode
                    toast(if (code.isNotEmpty()) "预约成功，验证码 $code" else "预约成功")
                    refreshBath(true)
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    toast(res?.message?.takeIf { it.isNotEmpty() } ?: err)
                }
            }
        }, "coui-bath-book").start()
    }

    fun cancelOrder(o: BathClient.Order) {
        if (bathBusy) return
        bathBusy = true
        Thread({
            val cfg = bathConfig()
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                res = BathClient.cancel(cfg, o.orderNo)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            main.post {
                if (disposed) return@post
                store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
                bathBusy = false
                if (res != null && res.ok) {
                    toast("已取消预约")
                    refreshBath(true)
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    toast(res?.message?.takeIf { it.isNotEmpty() } ?: err)
                }
            }
        }, "coui-bath-cancel").start()
    }

    fun saveLimit(fen: Int, timeMin: Int) {
        if (bathBusy) return
        bathBusy = true
        Thread({
            val cfg = bathConfig()
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                res = BathClient.saveLimit(cfg, fen, timeMin)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            main.post {
                if (disposed) return@post
                store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
                bathBusy = false
                if (res != null && res.ok) {
                    val l = BathClient.Limit()
                    l.maxFareFen = fen
                    l.maxTime = timeMin
                    bathLimit = l
                    toast("已保存")
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    toast(res?.message?.takeIf { it.isNotEmpty() } ?: err)
                }
            }
        }, "coui-bath-limit").start()
    }

    // ---------- 登录绑定 ----------

    fun sendCode() {
        val p = phone.trim()
        if (p.length != 11 || !p.startsWith("1")) {
            toast("请输入 11 位手机号")
            return
        }
        if (sendingCode || loggingIn) return
        sendingCode = true
        Thread({
            var sent = false
            var errMsg = ""
            try {
                val s = WanxiaoClient.newSession(store.wanxiaoDeviceId())
                if (store.wanxiaoDeviceId().isEmpty()) store.saveWanxiaoDeviceId(s.deviceId)
                val r = WanxiaoClient.sendCode(s, p)
                if (r.ok) {
                    sent = true
                    s.mobile = p
                    pending = s
                    store.saveWanxiaoSession(s.session, s.key, s.deviceId, p)
                } else {
                    errMsg = r.message
                }
            } catch (e: Exception) {
                errMsg = e.message ?: "网络异常"
            }
            val ok = sent
            main.post {
                if (disposed) return@post
                sendingCode = false
                if (ok) {
                    toast("验证码已发送")
                    loginStatus = "验证码已发送，请输入短信验证码登录"
                    startCountdown()
                } else {
                    toast(errMsg)
                    loginStatus = "发送失败：$errMsg"
                }
            }
        }, "coui-wx-send-code").start()
    }

    private fun startCountdown() {
        cdLeft = 60
        val task = object : Runnable {
            override fun run() {
                if (disposed) return
                cdLeft--
                if (cdLeft <= 0) return
                main.postDelayed(this, 1000L)
            }
        }
        cdTask = task
        main.postDelayed(task, 1000L)
    }

    fun doLogin() {
        val p = phone.trim()
        val c = code.trim()
        if (p.length != 11 || c.length < 4) {
            toast("请输入手机号和验证码")
            return
        }
        if (loggingIn) return
        val ps = pending
        val hasSession = (ps != null && ps.session.isNotEmpty() && ps.key.isNotEmpty()) ||
                store.wanxiaoSession().isNotEmpty()
        if (!hasSession) {
            toast("验证码会话已失效，正在重新发送验证码，请查收新验证码后再登录")
            sendCode()
            return
        }
        val savedPhone = if (ps != null && ps.mobile.isNotEmpty()) ps.mobile else store.wanxiaoMobile()
        if (savedPhone.isNotEmpty() && savedPhone != p) {
            toast("手机号已更换，请重新点「获取验证码」")
            return
        }
        loggingIn = true
        toast("登录中…")
        Thread({
            val cur = pending
            val s = WanxiaoClient.Session().apply {
                session = if (cur != null && cur.session.isNotEmpty()) cur.session else store.wanxiaoSession()
                key = if (cur != null && cur.key.isNotEmpty()) cur.key else store.wanxiaoKey()
                deviceId = if (cur != null && cur.deviceId.isNotEmpty()) cur.deviceId else store.wanxiaoDevice()
                mobile = p
            }
            var res: WanxiaoClient.Result? = null
            var err = ""
            try {
                res = WanxiaoClient.submitCode(s, p, c)
                if (res.ok) {
                    pending = null
                    store.saveWanxiaoSession(s.session, s.key, s.deviceId, p)
                    store.saveWanxiaoCardIds(s.customerId, s.customerCode)
                    store.markWanxiaoBound()
                    markHome()
                }
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            val r = res
            main.post {
                if (disposed) return@post
                loggingIn = false
                if (r != null && r.ok) {
                    toast("绑定成功")
                    loggedIn = true
                    code = ""
                    loginStatus = ""
                    readProfile()
                    reload(true)
                } else {
                    val msg = r?.message?.takeIf { it.isNotEmpty() } ?: err
                    toast(msg)
                    loginStatus = "登录失败：$msg"
                }
            }
        }, "coui-wx-login").start()
    }

    // ---------- 其它操作 ----------

    fun unbind() {
        store.clearWanxiao()
        markHome()
        selMonth = ""
        bathReset()
        expiredVisible = false
        loggedIn = false
        phone = ""
        code = ""
        loginStatus = ""
        trades = emptyList()
        tradesLoading = false
        pulling = false
        readProfile()
    }

    private fun showExpired() {
        expiredVisible = true
    }

    fun confirmExpired() {
        expiredVisible = false
        unbind()
    }

    fun openCampusCode() {
        WanxiaoClient.openAlipayCampusCode(host)
    }

    fun openIcbc() {
        IcbcRecharge.open(host)
    }

    /** 预约有验证码时推常驻通知；首次缺通知权限时申请一次。 */
    fun syncBathNotify() {
        if (!alive()) return
        val orders = bathOrders
        BathCodeNotification.sync(host, orders)
        val active = orders.any { it.code.trim().isNotEmpty() }
        if (active && Build.VERSION.SDK_INT >= 33 && !bathNotifyAsked
            && !Api36.notificationsPermissionGranted(host)) {
            bathNotifyAsked = true
            try {
                host.requestPermissions(arrayOf(Api36.PERM_NOTIFICATIONS), REQ_BATH_NOTIFY)
            } catch (_: Throwable) {
            }
        }
    }

    fun onResume() {
        if (loggedIn && bathLoaded) syncBathNotify()
    }

    fun dispose() {
        disposed = true
        cdTask?.let { main.removeCallbacks(it) }
        cdTask = null
    }

    private fun markHome() {
        LegacyKeys.markWanxiaoDirty()
    }

    private fun storeSession(): WanxiaoClient.Session = WanxiaoClient.Session().apply {
        session = store.wanxiaoSession()
        key = store.wanxiaoKey()
        deviceId = store.wanxiaoDevice()
        mobile = store.wanxiaoMobile()
        name = store.wanxiaoName()
        studentNo = store.wanxiaoStudentNo()
        school = store.wanxiaoSchool()
        cardNo = store.wanxiaoCardNo()
        balance = store.wanxiaoBalance()
        subsidy = store.wanxiaoSubsidy()
        customerId = store.wanxiaoCustomerId()
        customerCode = store.wanxiaoCustomerCode()
    }

    /** 查询区间：[month] 为空 = 近一个月（今天往前 30 天）；否则为该自然月 1 号至月末（不晚于今天）。 */
    private fun tradeRange(month: String): Pair<String, String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        val today = Calendar.getInstance()
        val endToday = fmt.format(today.time)
        if (month.isEmpty()) {
            val from = Calendar.getInstance()
            from.add(Calendar.DAY_OF_MONTH, -30)
            return Pair(fmt.format(from.time), endToday)
        }
        val p = month.split("-")
        val y = p.getOrNull(0)?.toIntOrNull() ?: today.get(Calendar.YEAR)
        val m = p.getOrNull(1)?.toIntOrNull() ?: (today.get(Calendar.MONTH) + 1)
        val first = Calendar.getInstance()
        first.set(y, m - 1, 1)
        val last = Calendar.getInstance()
        last.set(y, m - 1, first.getActualMaximum(Calendar.DAY_OF_MONTH))
        val end = if (last.timeInMillis > today.timeInMillis) endToday else fmt.format(last.time)
        return Pair(fmt.format(first.time), end)
    }

    private fun encodeTrades(items: List<WanxiaoClient.Trade>): String {
        val arr = JSONArray()
        for (t in items) {
            arr.put(JSONObject()
                .put("time", t.time)
                .put("desc", t.desc)
                .put("place", t.place)
                .put("amount", t.amount)
                .put("flag", t.flag))
        }
        return arr.toString()
    }

    private fun parseTrades(json: String): List<WanxiaoClient.Trade> {
        val out = ArrayList<WanxiaoClient.Trade>()
        if (json.isEmpty()) return out
        return try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val j = arr.optJSONObject(i) ?: continue
                val t = WanxiaoClient.Trade()
                t.time = j.optString("time", "")
                t.desc = j.optString("desc", "")
                t.place = j.optString("place", "")
                t.amount = j.optDouble("amount", 0.0)
                t.flag = j.optString("flag", "")
                out.add(t)
            }
            out
        } catch (e: Exception) {
            out
        }
    }

    companion object {
        const val REQ_BATH_NOTIFY = 47302
    }
}

// ──────────────────────────── 界面 ────────────────────────────

/** COUI 版校园卡页（独立 Activity，带返回顶栏，不显示底栏）。 */
@Composable
internal fun CouiCampusCardScreen(
    c: CouiCampusCardController,
    onBack: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val density = LocalDensity.current

    val scrollState = rememberScrollState()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 },
    )
    val overscroll = rememberCouiOverscrollEffect()

    var showUnbind by remember { mutableStateOf(false) }
    var showRechargeGuide by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var pendingCancel by remember { mutableStateOf<BathClient.Order?>(null) }
    var pendingBook by remember { mutableStateOf<BathClient.Room?>(null) }
    val limitSheet = remember { mutableStateOf(false) }
    val monthOptions = remember { buildMonthOptions() }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = "校园卡",
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TopAppBarButton(onClick = onBack) {
                        Icon(imageVector = CouiIcons.Filled.Back, contentDescription = "返回")
                    }
                },
                actions = {
                    TopAppBarButton(
                        onClick = { c.refresh() },
                        enabled = c.loggedIn && !c.busy,
                        text = true,
                    ) {
                        Text(
                            text = if (c.busy) "刷新中" else "刷新",
                            kind = CouiTextKind.Button,
                        )
                    }
                },
                scrollBehavior = behavior,
                dark = dark,
            )
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CouiPullRefreshBox(
            refreshing = c.pulling,
            onRefresh = { c.pullRefresh() },
            modifier = Modifier.fillMaxSize(),
            indicatorTop = { contentPadding.calculateTopPadding() },
            canPull = { behavior.state.collapsedFraction <= 0.001f },
        ) { m ->
            Column(
                modifier = m
                    .fillMaxSize()
                    .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                    .padding(contentPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(bottom = 24.dp + navBottom),
            ) {
                if (!c.loggedIn) {
                    LoginSection(c)
                } else {
                    CardSection(c, onUnbind = { showUnbind = true }, onRecharge = { showRechargeGuide = true })
                    BathSection(
                        c = c,
                        onLimit = { limitSheet.value = true },
                        onCancelOrder = { pendingCancel = it },
                        onBook = { pendingBook = it },
                    )
                    TradesSection(c, onMonth = { showMonthPicker = true })
                }
            }
        }
    }

    // ── 月份单选弹窗 ──
    SingleChoiceDialog(
        visible = showMonthPicker,
        title = "选择月份",
        items = remember(monthOptions) {
            monthOptions.map { CouiSingleChoiceItem(it.first, it.second) }
        },
        selectedValue = c.selMonth,
        onItemSelected = { key ->
            showMonthPicker = false
            c.selectMonth(key)
        },
        onDismissRequest = { showMonthPicker = false },
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        themeTint = Color.Transparent,
    )

    // ── 洗浴限时 / 限额面板 ──
    CouiBathLimitSheet(visible = limitSheet, limit = c.bathLimit, onSave = { fen, t -> c.saveLimit(fen, t) })

    // ── 弹窗：解绑完美校园 ──
    CouiZstsDialog(
        visible = showUnbind,
        onDismissRequest = { showUnbind = false },
        title = "解绑完美校园",
        message = "解绑后本地余额与消费记录会清空，确定吗？",
        confirmAction = CouiDialogAction(
            text = "解绑",
            onClick = {
                showUnbind = false
                c.unbind()
            },
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(Color(0xFFE0533F)),
        ),
        dismissAction = CouiDialogAction(text = "取消", onClick = { showUnbind = false }),
    )

    // ── 弹窗：一卡通充值说明 ──
    CouiZstsDialog(
        visible = showRechargeGuide,
        onDismissRequest = { showRechargeGuide = false },
        title = "一卡通充值（工商银行）",
        message = "打开工商银行 App 后：\n" +
                "1. 首页搜索「微应用」→ 打开「一卡通」\n" +
                "2. 地区选「唐山」，收费单位选「唐山师范学院」\n" +
                "3. 输入学号（工号）→ 选择金额充值\n\n" +
                "提示：23:00–次日 1:00 为对账时间不能充值；实体卡消费前需在消费机贴卡领款。",
        confirmAction = CouiDialogAction(
            text = "打开工商银行",
            onClick = {
                showRechargeGuide = false
                c.openIcbc()
            },
            style = CouiButtonStyle.Primary,
        ),
        dismissAction = CouiDialogAction(text = "取消", onClick = { showRechargeGuide = false }),
    )

    // ── 弹窗：登录已过期 ──
    CouiZstsDialog(
        visible = c.expiredVisible,
        onDismissRequest = { c.confirmExpired() },
        title = "登录已过期",
        message = "完美校园登录状态失效，请重新绑定手机号获取验证码。",
        confirmAction = CouiDialogAction(
            text = "重新绑定",
            onClick = { c.confirmExpired() },
            style = CouiButtonStyle.Primary,
        ),
        dismissAction = null,
    )

    // ── 弹窗：确认预约 ──
    val booking = pendingBook
    if (booking != null) {
        val lim = c.bathLimit
        val tmin = lim?.maxTime ?: 30
        val fareFen = lim?.maxFareFen ?: 200
        CouiZstsDialog(
            visible = true,
            onDismissRequest = { pendingBook = null },
            title = "预约 · ${booking.name}",
            message = "浴室：${booking.name}（空闲 ${booking.free} / ${booking.total}）\n" +
                    "本次限额：限时 $tmin 分钟 · 限额 ${BathClient.fareText(fareFen)} 元\n\n" +
                    "提交后立刻生成洗浴验证码，当日有效；限时和限额从开阀那一刻起累计。需要调整限额请点本页「洗浴限额」。",
            confirmAction = CouiDialogAction(
                text = "预约",
                onClick = {
                    pendingBook = null
                    c.book(booking)
                },
                style = CouiButtonStyle.Primary,
            ),
            dismissAction = CouiDialogAction(text = "取消", onClick = { pendingBook = null }),
        )
    }

    // ── 弹窗：确认取消预约 ──
    val cancelling = pendingCancel
    if (cancelling != null) {
        CouiZstsDialog(
            visible = true,
            onDismissRequest = { pendingCancel = null },
            title = "取消预约",
            message = "确定取消「${cancelling.bathroomName.ifEmpty { "已预约" }}」的预约吗？取消后验证码失效。",
            confirmAction = CouiDialogAction(
                text = "取消预约",
                onClick = {
                    pendingCancel = null
                    c.cancelOrder(cancelling)
                },
                style = CouiButtonStyle.Primary,
            ),
            dismissAction = CouiDialogAction(text = "再想想", onClick = { pendingCancel = null }),
        )
    }
}

// ── 未绑定：手机号 + 短信验证码 ──

@Composable
private fun LoginSection(c: CouiCampusCardController) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    Group(
        title = "绑定完美校园",
        footer = "完美校园不支持多端登录，绑定后官方 App 会被挤下线；校园码从本页跳转支付宝小程序使用。",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 10.dp, bottom = 8.dp),
        ) {
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = c.phone,
                onValueChange = { c.phone = it.filter { ch -> ch.isDigit() }.take(11) },
                dark = dark,
                title = "手机号",
                placeholder = "11 位手机号",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnderlinedTextField(
                    modifier = Modifier.weight(1f),
                    value = c.code,
                    onValueChange = { c.code = it.filter { ch -> ch.isDigit() }.take(6) },
                    dark = dark,
                    title = "短信验证码",
                    placeholder = "短信验证码",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    modifier = Modifier.padding(end = 12.dp),
                    text = c.codeBtnLabel,
                    onClick = { c.sendCode() },
                    enabled = c.canSendCode,
                    dark = dark,
                    style = CouiButtonStyle.Secondary,
                )
            }
            if (c.loginStatus.isNotEmpty()) {
                Text(
                    text = c.loginStatus,
                    kind = CouiTextKind.GroupFooter,
                    color = scheme.accent,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
                )
            }
            Button(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 10.dp),
                text = if (c.loggingIn) "登录中…" else "登录并绑定",
                onClick = { c.doLogin() },
                enabled = !c.loggingIn,
                dark = dark,
                style = CouiButtonStyle.Primary,
            )
        }
    }
}

// ── 已绑定：一卡通卡面 + 操作 ──

@Composable
private fun CardSection(
    c: CouiCampusCardController,
    onUnbind: () -> Unit,
    onRecharge: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val dark = CouiTheme.isDark

    // 卡面（圆角裁剪 + 余额叠在左侧纯色区）
    Box(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp)
            .fillMaxWidth()
            .aspectRatio(1621f / 1024f)
            .clip(RoundedCornerShape(16.dp)),
    ) {
        Image(
            painter = painterResource(R.drawable.campus_card_bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp)
                .offset(y = (-6).dp),
        ) {
            BasicText(
                text = "校园卡余额",
                style = rememberCouiTextStyle(CouiTextKind.GroupFooter).copy(
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.8f),
                ),
            )
            BasicText(
                text = if (c.balance >= 0) "¥ " + String.format(Locale.CHINA, "%.2f", c.balance) else "—",
                style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                ),
                modifier = Modifier.padding(top = 2.dp),
                maxLines = 1,
            )
        }
    }

    val parts = ArrayList<String>()
    if (c.subsidy >= 0) parts.add("补助 ¥" + String.format(Locale.CHINA, "%.2f", c.subsidy))
    if (c.holderName.isNotEmpty()) parts.add(c.holderName)
    if (c.studentNo.isNotEmpty()) parts.add(c.studentNo)
    if (c.cardNo.isNotEmpty()) parts.add("卡号 " + c.cardNo)
    if (parts.isNotEmpty()) {
        Text(
            text = parts.joinToString(" · "),
            kind = CouiTextKind.GroupFooter,
            color = muted,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp),
        )
    }

    Group {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                modifier = Modifier.weight(1f),
                text = "打开校园码",
                onClick = { c.openCampusCode() },
                dark = dark,
                style = CouiButtonStyle.Primary,
            )
            Button(
                modifier = Modifier.weight(1f),
                text = "一卡通充值",
                onClick = onRecharge,
                dark = dark,
                style = CouiButtonStyle.Secondary,
            )
        }
    }

    Text(
        text = "校园码走支付宝「完美校园」小程序，可与官方 App 登录态并存；充值走工商银行 App 微应用「一卡通」。",
        kind = CouiTextKind.GroupFooter,
        color = muted,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp),
    )

    Group {
        Item(
            title = { Text(text = "解绑完美校园", kind = CouiTextKind.ItemTitle) },
            summary = {
                Text(text = "清除本地余额与消费记录", kind = CouiTextKind.ItemSummary, color = muted)
            },
            onClick = onUnbind,
        )
    }
}

// ── 约澡 · 智慧用水 ──

@Composable
private fun BathSection(
    c: CouiCampusCardController,
    onLimit: () -> Unit,
    onCancelOrder: (BathClient.Order) -> Unit,
    onBook: (BathClient.Room) -> Unit,
) {
    val muted = CouiTheme.colorScheme.onSurfaceVariant
    val lim = c.bathLimit
    val limitLabel = if (lim != null) {
        "限时${lim.maxTime}分 · 限额¥${BathClient.fareText(lim.maxFareFen)}"
    } else "未设置"
    Group(title = "约澡 · 智慧用水") {
        Item(
            title = { Text(text = "洗浴限时 / 限额", kind = CouiTextKind.ItemTitle) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = limitLabel, kind = CouiTextKind.ItemValue, color = muted)
                    Spacer(Modifier.width(4.dp))
                    Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
                }
            },
            onClick = onLimit,
        )
        c.bathOrders.forEach { o ->
            Divider()
            BathOrderRow(o, onCancel = { onCancelOrder(o) })
        }
        when {
            c.bathRooms.isNotEmpty() -> c.bathRooms.forEach { r ->
                Divider()
                BathRoomRow(
                    r = r,
                    booked = c.bathOrders.any { it.bathroomCode == r.code },
                    onBook = { onBook(r) },
                )
            }
            c.bathLoading -> {
                Divider()
                EmptyHint("正在获取澡堂使用情况…")
            }
            else -> {
                Divider()
                EmptyHint(c.bathErr.ifEmpty { "暂无澡堂信息，点右上角刷新重试" })
            }
        }
        if (c.bathRooms.isNotEmpty() && c.bathErr.isNotEmpty()) {
            Divider()
            EmptyHint("使用情况可能不是最新：" + c.bathErr)
        }
    }
}

@Composable
private fun BathOrderRow(o: BathClient.Order, onCancel: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val dark = CouiTheme.isDark
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = o.bathroomName.ifEmpty { "已预约" },
                kind = CouiTextKind.ItemTitle,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(scheme.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(text = "当日有效", kind = CouiTextKind.GroupFooter, color = scheme.accent)
            }
        }
        val metaBits = ArrayList<String>()
        if (o.orderDatetime.isNotEmpty()) metaBits.add("预约时间 " + o.orderDatetime)
        if (o.maxTime > 0) metaBits.add("限时 " + o.maxTime + " 分钟")
        if (o.maxFareFen > 0) metaBits.add("限额 " + BathClient.fareText(o.maxFareFen) + " 元")
        if (metaBits.isNotEmpty()) {
            Text(
                text = metaBits.joinToString(" · "),
                kind = CouiTextKind.ItemSummary,
                color = muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        // 验证码条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "验证码", kind = CouiTextKind.ItemSummary, color = muted)
            BasicText(
                text = o.code.ifEmpty { "------" },
                style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.accent,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "到浴室设备上按任意键 → 输入验证码 → 按“确认”即可开阀。\n" +
                    "限时和限额从开阀那一刻起累计；用完后重新输入同一个验证码可以再开。",
            kind = CouiTextKind.GroupFooter,
            color = muted,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            text = "取消预约",
            onClick = onCancel,
            dark = dark,
            style = CouiButtonStyle.Secondary,
        )
    }
}

@Composable
private fun BathRoomRow(
    r: BathClient.Room,
    booked: Boolean,
    onBook: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val dark = CouiTheme.isDark
    val total = max(1, r.total)
    val free = max(0, min(r.free, total))
    val pct = if (r.total > 0) Math.round(r.free * 100f / r.total) else 0
    val open = isRoomOpen(r)

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = r.name.ifEmpty { "浴室 " + r.code },
                    kind = CouiTextKind.ItemTitle,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(scheme.accent.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = if (r.sex == 1) "男" else "女",
                        kind = CouiTextKind.GroupFooter,
                        color = scheme.accent,
                    )
                }
            }
            Text(
                text = "空闲 $free / ${r.total} · 空闲率 $pct%",
                kind = CouiTextKind.ItemSummary,
                color = if (r.free > 0) muted else muted.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(scheme.outlineVariant),
            ) {
                if (free > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(free.toFloat() / total)
                            .fillMaxHeight()
                            .background(scheme.accent),
                    )
                }
            }
            Text(
                text = "营业 " + hoursText(r),
                kind = CouiTextKind.GroupFooter,
                color = muted,
                modifier = Modifier.padding(top = 5.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        when {
            booked -> Button(
                text = "已预约",
                onClick = {},
                enabled = false,
                dark = dark,
                style = CouiButtonStyle.Secondary,
            )
            !open -> Button(
                text = "已关门",
                onClick = {},
                enabled = false,
                dark = dark,
                style = CouiButtonStyle.Secondary,
            )
            else -> Button(
                text = "预约",
                onClick = onBook,
                dark = dark,
                style = CouiButtonStyle.Primary,
            )
        }
    }
}

private fun hoursText(r: BathClient.Room): String {
    val o = if (r.openTime.length >= 5) r.openTime.substring(0, 5) else ""
    val c = if (r.closeTime.length >= 5) r.closeTime.substring(0, 5) else ""
    if (o.isEmpty() || c.isEmpty()) return "以现场为准"
    if (o <= "00:00" && c >= "23:59") return "全天 00:00–24:00"
    return "$o–$c"
}

private fun isRoomOpen(r: BathClient.Room): Boolean {
    val now = BathClient.serverHms()
    val o = if (r.openTime.length >= 8) r.openTime else "00:00:00"
    val c = if (r.closeTime.length >= 8) r.closeTime else "23:59:59"
    return now >= o && now <= c
}

// ── 交易明细 ──

@Composable
private fun TradesSection(c: CouiCampusCardController, onMonth: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    Group(title = "交易明细") {
        Item(
            title = { Text(text = "月份", kind = CouiTextKind.ItemTitle) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = monthLabel(c.selMonth) + if (c.tradesLoading) " · 加载中" else "",
                        kind = CouiTextKind.ItemValue,
                        color = muted,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
                }
            },
            onClick = onMonth,
        )
        if (c.trades.isEmpty()) {
            Divider()
            EmptyHint(
                when {
                    c.tradesLoading -> "加载中…"
                    c.selMonth.isEmpty() -> "近一个月暂无交易记录，点右上角刷新"
                    else -> "该月暂无交易记录"
                },
            )
        } else {
            c.trades.forEach { t ->
                Divider()
                val bits = ArrayList<String>()
                if (t.place.isNotEmpty()) bits.add(t.place.trim())
                if (t.time.isNotEmpty()) bits.add(t.time)
                Item(
                    title = { Text(text = t.desc.ifEmpty { "校园卡交易" }, kind = CouiTextKind.ItemTitle) },
                    summary = if (bits.isNotEmpty()) {
                        {
                            Text(
                                text = bits.joinToString(" · "),
                                kind = CouiTextKind.ItemSummary,
                                color = muted,
                            )
                        }
                    } else null,
                    trailing = {
                        val sign = if (t.flag == "1") "-" else "+"
                        BasicText(
                            text = sign + "¥" + String.format(Locale.CHINA, "%.2f", t.amount),
                            style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                                fontWeight = FontWeight.Bold,
                                color = if (t.flag == "1") scheme.onSurface else scheme.accent,
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = CouiTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
    )
}

/** "近一个月" 或 "2026年12月"。 */
private fun monthLabel(month: String): String {
    if (month.isEmpty()) return "近一个月"
    val p = month.split("-")
    val y = p.getOrNull(0) ?: return month
    val m = p.getOrNull(1)?.toIntOrNull()
    return if (m != null) y + "年" + m + "月" else month
}

/** 月份选项：第一项是默认的近一个月，其后是按月倒序的最近 36 个自然月。 */
private fun buildMonthOptions(): List<Pair<String, String>> {
    val now = Calendar.getInstance()
    val fmt = SimpleDateFormat("yyyy-MM", Locale.CHINA)
    val out = ArrayList<Pair<String, String>>()
    out.add(Pair("", "近一个月"))
    for (i in 0 until 36) {
        val c = Calendar.getInstance()
        c.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1)
        c.add(Calendar.MONTH, -i)
        val ym = fmt.format(c.time)
        val label = monthLabel(ym) + if (i == 0) "（本月）" else ""
        out.add(Pair(ym, label))
    }
    return out
}

// ── 洗浴限时 / 限额面板 ──

private fun fareDraftOf(fen: Int): String =
    if (fen >= 500000) "0"
    else if (fen % 100 == 0) (fen / 100).toString()
    else String.format(Locale.CHINA, "%.2f", fen / 100.0)

@Composable
private fun CouiBathLimitSheet(
    visible: MutableState<Boolean>,
    limit: BathClient.Limit?,
    onSave: (Int, Int) -> Unit,
) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val curTime = limit?.maxTime ?: 30
    val curFen = limit?.maxFareFen ?: 200

    // 限时：5 分钟一档（5,10,...,120）；限额：1 元一档（1..20 元 + 不限）
    val timeOptions = remember { (1..24).map { it * 5 } }
    val fareOptions = remember { (1..20).toList() }
    fun timeIndexOf(min: Int): Int {
        val idx = timeOptions.indexOf(min)
        return if (idx >= 0) idx else 0
    }
    fun fareIndexOf(fen: Int): Int {
        if (fen >= 500000) return fareOptions.size
        val yuan = Math.round(fen / 100.0).toInt().coerceIn(1, 20)
        return yuan - 1
    }

    var timeIdx by remember { mutableIntStateOf(timeIndexOf(curTime)) }
    var fareIdx by remember { mutableIntStateOf(fareIndexOf(curFen)) }

    LaunchedEffect(visible.value) {
        if (visible.value) {
            timeIdx = timeIndexOf(curTime)
            fareIdx = fareIndexOf(curFen)
        }
    }

    fun submit() {
        val t = timeOptions.getOrElse(timeIdx) { 30 }
        val fen = if (fareIdx >= fareOptions.size) 500000 else fareOptions[fareIdx] * 100
        visible.value = false
        onSave(fen, t)
    }

    BottomSheet(
        visible = visible,
        onDismissRequest = { visible.value = false },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        showDragHandle = true,
        leadingButton = CouiSheetButton(
            label = "取消",
            onClick = { visible.value = false },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
        titleContent = {
            Text(
                text = "洗浴限时 / 限额",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
        trailingButton = CouiSheetButton(
            label = "保存",
            onClick = { submit() },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp),
        ) {
            Text(
                text = "限时和限额从开阀那一刻起累计，超限后重新输入同一验证码可以再开。修改后需要重新预约，只对新的预约生效。",
                kind = CouiTextKind.GroupFooter,
                color = muted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            // ── 两个并排滚轮：限时（5 分钟一档）与限额（1 元一档） ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .couiPickerSelectionLines(scheme.outlineVariant)
                    .padding(vertical = CouiPickerDefaults.padding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "限时",
                        kind = CouiTextKind.GroupFooter,
                        color = muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        WheelPicker(
                            modifier = Modifier.fillMaxWidth(),
                            value = timeIdx,
                            onValueChange = { timeIdx = it },
                            valueRange = timeOptions.indices,
                            label = "限时",
                            dark = dark,
                            wrap = true,
                            formatter = { "${timeOptions.getOrElse(it) { 5 }} 分钟" },
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "限额",
                        kind = CouiTextKind.GroupFooter,
                        color = muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        WheelPicker(
                            modifier = Modifier.fillMaxWidth(),
                            value = fareIdx,
                            onValueChange = { fareIdx = it },
                            valueRange = 0..fareOptions.size,
                            label = "限额",
                            dark = dark,
                            wrap = true,
                            formatter = { idx ->
                                if (idx >= fareOptions.size) "不限" else "${fareOptions[idx]} 元"
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "限时 5 分钟一档（5–120 分钟）；限额 1 元一档（1–20 元），选「不限」则不限金额。",
                kind = CouiTextKind.GroupFooter,
                color = muted,
            )
        }
    }
}
