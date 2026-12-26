package com.tstc.zstangshi

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.notif.Api36
import com.tstc.zstangshi.notif.BathCodeNotification
import com.tstc.zstangshi.ui.BackGestures
import com.tstc.zstangshi.ui.ConfirmDialog
import com.tstc.zstangshi.ui.HeaderBar
import com.tstc.zstangshi.ui.OptionSheet
import com.tstc.zstangshi.ui.PageSlide
import com.tstc.zstangshi.ui.PullRefreshLayout
import com.tstc.zstangshi.ui.Sheet
import com.tstc.zstangshi.ui.TopBlurScaffold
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
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.ThemeRecolor

/**
 * 校园卡（完美校园 + 智慧用水/约澡）二级页。
 *
 * 数据全部走 PC 直连实测通过的接口（不需要手机证书 / 代理）：
 *   · 短信登录拿 sessionId / 3DES key（RSA-1024 交换），并保存一卡通客户号；
 *   · WX_BASE_INFO / XYK_BASE_INFO 取学校、姓名、学号、卡号与余额；
 *   · XYK_TRADE_DETAIL 取消费流水（默认近一个月，可按月份查历史）；
 *   · 智慧用水（约澡）：浴室列表与空闲数、当前预约/验证码、预约/取消、洗浴限时/限额；
 *   · 校园码一键拉起支付宝「完美校园」小程序（与官方 App 登录态并存）；
 *   · 充值跳转工商银行 App 的一卡通微应用（见 [IcbcRecharge]）。
 *
 * 页面是长页面，套 [TopBlurScaffold]，上滑时顶栏与状态栏下方出现毛玻璃渐隐带。
 */
class CampusCardActivity : BaseActivity() {

    private var slide: PageSlide? = null
    private var topBlur: TopBlurScaffold? = null
    private var pull: PullRefreshLayout? = null
    private lateinit var store: Store
    private lateinit var body: LinearLayout
    private var busy = false
    private var phoneInput: EditText? = null
    private var codeInput: EditText? = null
    private var codeBtn: TextView? = null
    private var codeStatus: TextView? = null
    private var cdLeft = 0
    private var cdTask: Runnable? = null
    /** 本轮获取验证码得到的会话：内存兜底，即使本地存储读不到也能提交验证码。 */
    private var pending: WanxiaoClient.Session? = null
    /** "" = 近一个月（默认）；"yyyy-MM" = 指定历史月份。 */
    private var selMonth = ""
    private var tradesLoading = false
    private var tradesSeq = 0

    // 约澡（智慧用水）状态：不走本地缓存，进页即联网刷新（使用情况时刻在变）
    private var bathRooms: MutableList<BathClient.Room> = ArrayList()
    private var bathOrders: MutableList<BathClient.Order> = ArrayList()
    private var bathLimit: BathClient.Limit? = null
    private var bathLoaded = false
    private var bathLoading = false
    private var bathErr = ""
    private var bathBusy = false
    private var bathNotifyAsked = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(pageColor())

        val bar = HeaderBar.create(this, "校园卡") { closePage() }
        bar.addView(HeaderBar.action(this, "刷新") { reload(true) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))

        val p = PullRefreshLayout(this)
        p.setBackgroundColor(pageColor())
        p.setRefreshText("正在刷新余额、约澡与消费明细…")
        p.setOnRefresh {
            if (busy || !store.wanxiaoLoggedIn()) {
                p.setRefreshing(false)
            } else {
                reload(false)
            }
        }
        pull = p
        val sc = p.scrollView()
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(16f), dp(12f), dp(16f), dp(28f))
        sc.addView(body, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(p, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        setContentView(root)
        // 内容铺满整屏、上滑时滑进顶栏和状态栏下面；顶栏透明压在毛玻璃带上
        topBlur = TopBlurScaffold(this, root, sc, bar, dp(52f), pageColor())
        applyInsets(root)
        window.statusBarColor = Color.TRANSPARENT

        slide = PageSlide(this, pageColor())
        slide!!.enter()
        slide!!.attachBack()

        build()
        if (store.wanxiaoLoggedIn()) reload(true)
    }

    private fun build() {
        body.removeAllViews()
        if (!store.wanxiaoLoggedIn()) {
            buildLogin()
            topBlur?.syncState()
            return
        }
        buildCard()
        buildBath()
        buildTrades()
        topBlur?.syncState()
    }

    /** 未绑定：手机号 + 短信验证码登录完美校园。 */
    private fun buildLogin() {
        val card = cardBox()
        val title = TextView(this)
        title.text = "绑定完美校园"
        title.setTextSize(17f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(this, R.color.text_primary))
        card.addView(title)

        val desc = TextView(this)
        desc.text = "绑定后可查余额、交易明细，并预约浴室。"
        desc.setTextSize(12f)
        desc.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        desc.setPadding(0, dp(6f), 0, dp(14f))
        card.addView(desc)

        phoneInput = EditText(this)
        phoneInput!!.hint = "手机号"
        phoneInput!!.inputType = InputType.TYPE_CLASS_PHONE
        phoneInput!!.setTextSize(15f)
        phoneInput!!.setTextColor(ThemeColors.color(this, R.color.text_primary))
        phoneInput!!.setHintTextColor(ThemeColors.color(this, R.color.text_tertiary))
        ThemeRecolor.setBackgroundResource(phoneInput!!, R.drawable.input_bg)
        phoneInput!!.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        phoneInput!!.setText(store.wanxiaoMobile())
        card.addView(phoneInput!!, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val codeRow = LinearLayout(this)
        codeRow.orientation = LinearLayout.HORIZONTAL
        codeRow.setPadding(0, dp(10f), 0, 0)
        codeInput = EditText(this)
        codeInput!!.hint = "短信验证码"
        codeInput!!.inputType = InputType.TYPE_CLASS_NUMBER
        codeInput!!.setTextSize(15f)
        codeInput!!.setTextColor(ThemeColors.color(this, R.color.text_primary))
        codeInput!!.setHintTextColor(ThemeColors.color(this, R.color.text_tertiary))
        ThemeRecolor.setBackgroundResource(codeInput!!, R.drawable.input_bg)
        codeInput!!.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        codeRow.addView(codeInput!!, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        codeBtn = TextView(this)
        codeBtn!!.text = "获取验证码"
        codeBtn!!.setTextSize(13f)
        codeBtn!!.typeface = Typeface.DEFAULT_BOLD
        codeBtn!!.gravity = Gravity.CENTER
        codeBtn!!.setTextColor(ThemeColors.resolve(this, R.color.brand))
        codeBtn!!.background = round(ThemeColors.resolve(this, R.color.brand_soft), dp(10f))
        codeBtn!!.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        codeBtn!!.setOnClickListener { sendCode() }
        val blp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT)
        blp.leftMargin = dp(8f)
        codeRow.addView(codeBtn!!, blp)
        card.addView(codeRow)

        val status = TextView(this)
        status.setTextSize(11.5f)
        status.setTextColor(ThemeColors.resolve(this, R.color.brand))
        status.setPadding(dp(2f), dp(8f), 0, 0)
        val hasPendingSession = store.wanxiaoSession().isNotEmpty() && store.wanxiaoMobile().isNotEmpty()
        status.text = if (hasPendingSession) "验证码已获取，请输入短信验证码登录" else ""
        status.visibility = if (hasPendingSession) View.VISIBLE else View.GONE
        codeStatus = status
        card.addView(status)

        val loginBtn = TextView(this)
        loginBtn.text = "登录并绑定"
        loginBtn.setTextSize(15f)
        loginBtn.typeface = Typeface.DEFAULT_BOLD
        loginBtn.gravity = Gravity.CENTER
        loginBtn.setTextColor(Color.WHITE)
        ThemeRecolor.setBackground(loginBtn, this, R.drawable.btn_primary)
        loginBtn.setPadding(0, dp(12f), 0, dp(12f))
        loginBtn.setOnClickListener { doLogin() }
        val llp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        llp.topMargin = dp(16f)
        card.addView(loginBtn, llp)
        body.addView(card)

        val tip = TextView(this)
        tip.text = "完美校园不支持多端登录，绑定后官方 App 会被挤下线；校园码从本页跳转支付宝小程序使用。"
        tip.setTextSize(11.5f)
        tip.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        tip.setPadding(dp(4f), dp(12f), dp(4f), 0)
        body.addView(tip)
    }

    /** 已绑定：一卡通卡面（余额白色加粗）+ 校园码 / 充值 / 解绑入口。 */
    private fun buildCard() {
        val wpx = resources.displayMetrics.widthPixels - dp(32f)
        val hpx = (wpx * 1024f / 1621f).toInt()

        val frame = FrameLayout(this)
        // 圆角矩形裁剪卡面（含叠加的余额文字）
        frame.clipToOutline = true
        frame.outlineProvider = RoundOutline(dp(16f).toFloat())
        val img = ImageView(this)
        img.setImageResource(R.drawable.campus_card_bg)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        frame.addView(img, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 余额放在卡面中部左侧的纯色区域，避开校名、竖排校训与建筑线稿
        val overlay = LinearLayout(this)
        overlay.orientation = LinearLayout.VERTICAL
        overlay.setPadding(dp(22f), (hpx * 0.345f).toInt(), dp(22f), 0)
        val label = TextView(this)
        label.text = "校园卡余额"
        label.setTextSize(11f)
        label.setTextColor(0xCCFFFFFF.toInt())
        overlay.addView(label)

        val bal = store.wanxiaoBalance()
        val money = TextView(this)
        money.text = if (bal >= 0) "¥ " + String.format(Locale.CHINA, "%.2f", bal) else "—"
        money.setTextSize(27f)
        money.typeface = Typeface.DEFAULT_BOLD
        money.setTextColor(Color.WHITE)
        money.setPadding(0, dp(2f), 0, 0)
        money.isSingleLine = true
        overlay.addView(money)
        frame.addView(overlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        body.addView(frame, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, hpx))

        val sub = store.wanxiaoSubsidy()
        val who = store.wanxiaoName()
        val no = store.wanxiaoStudentNo()
        val cardNo = store.wanxiaoCardNo()
        val parts = ArrayList<String>()
        if (sub >= 0) parts.add("补助 ¥" + String.format(Locale.CHINA, "%.2f", sub))
        if (who.isNotEmpty()) parts.add(who)
        if (no.isNotEmpty()) parts.add(no)
        if (cardNo.isNotEmpty()) parts.add("卡号 " + cardNo)
        val meta = TextView(this)
        meta.text = parts.joinToString(" · ")
        meta.setTextSize(11.5f)
        meta.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        meta.setPadding(dp(4f), dp(10f), dp(4f), 0)
        body.addView(meta, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 主操作：打开校园码（支付宝小程序）｜一卡通充值（工商银行微应用）
        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        val codeBtn = TextView(this)
        codeBtn.text = "打开校园码"
        codeBtn.setTextSize(14f)
        codeBtn.typeface = Typeface.DEFAULT_BOLD
        codeBtn.gravity = Gravity.CENTER
        codeBtn.setTextColor(Color.WHITE)
        ThemeRecolor.setBackground(codeBtn, this, R.drawable.btn_primary)
        codeBtn.setPadding(0, dp(11f), 0, dp(11f))
        codeBtn.setOnClickListener { WanxiaoClient.openAlipayCampusCode(this) }
        actions.addView(codeBtn, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val recharge = TextView(this)
        recharge.text = "一卡通充值"
        recharge.setTextSize(14f)
        recharge.typeface = Typeface.DEFAULT_BOLD
        recharge.gravity = Gravity.CENTER
        recharge.setTextColor(ThemeColors.resolve(this, R.color.brand))
        ThemeRecolor.setBackground(recharge, this, R.drawable.btn_outline)
        recharge.setPadding(0, dp(11f), 0, dp(11f))
        recharge.setOnClickListener { showRechargeGuide() }
        val rlp = LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        rlp.leftMargin = dp(10f)
        actions.addView(recharge, rlp)
        val alp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        alp.topMargin = dp(14f)
        body.addView(actions, alp)

        val tip = TextView(this)
        tip.text = "校园码走支付宝「完美校园」小程序，可与官方 App 登录态并存；充值走工商银行 App 微应用「一卡通」。"
        tip.setTextSize(11f)
        tip.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        tip.setPadding(dp(4f), dp(10f), dp(4f), 0)
        body.addView(tip)

        val unbind = TextView(this)
        unbind.text = "解绑完美校园"
        unbind.setTextSize(12f)
        unbind.gravity = Gravity.CENTER
        unbind.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        unbind.setPadding(0, dp(12f), 0, dp(4f))
        unbind.setOnClickListener {
            ConfirmDialog.show(this, "解绑完美校园",
                "解绑后本地余额与消费记录会清空，确定吗？", "取消", "解绑",
                Runnable { store.clearWanxiao(); markHome(); selMonth = ""; bathReset(); build() })
        }
        body.addView(unbind, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** 工行一卡通充值：说明步骤后拉起工商银行 App。 */
    private fun showRechargeGuide() {
        val msg = "打开工商银行 App 后：\n" +
                "1. 首页搜索「微应用」→ 打开「一卡通」\n" +
                "2. 地区选「唐山」，收费单位选「唐山师范学院」\n" +
                "3. 输入学号（工号）→ 选择金额充值\n\n" +
                "提示：23:00–次日 1:00 为对账时间不能充值；实体卡消费前需在消费机贴卡领款。"
        ConfirmDialog.show(this, "一卡通充值（工商银行）", msg, "取消", "打开工商银行",
            Runnable { IcbcRecharge.open(this) })
    }

    // ---------- 约澡（智慧用水） ----------

    private fun buildBath() {
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL

        val title = TextView(this)
        title.text = "约澡 · 智慧用水"
        title.setTextSize(14f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(this, R.color.text_primary))
        head.addView(title, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val lim = bathLimit
        val pill = TextView(this)
        pill.text = if (lim != null)
            "限时${lim.maxTime}分 · 限额¥${BathClient.fareText(lim.maxFareFen)} ▾"
        else "洗浴限额 ▾"
        pill.setTextSize(12.5f)
        pill.typeface = Typeface.DEFAULT_BOLD
        pill.gravity = Gravity.CENTER
        pill.setTextColor(ThemeColors.resolve(this, R.color.brand))
        pill.background = round(ThemeColors.resolve(this, R.color.brand_soft), dp(10f))
        pill.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        pill.setOnClickListener { showLimitSheet() }
        head.addView(pill)

        val hlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        hlp.topMargin = dp(18f)
        hlp.bottomMargin = dp(10f)
        body.addView(head, hlp)

        // 当前预约（含洗浴验证码）
        for (o in bathOrders) {
            body.addView(orderCard(o))
        }

        when {
            bathRooms.isNotEmpty() -> {
                for (r in bathRooms) body.addView(roomRow(r))
                if (bathErr.isNotEmpty()) {
                    val err = TextView(this)
                    err.text = "使用情况可能不是最新：" + bathErr
                    err.setTextSize(11f)
                    err.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
                    err.setPadding(dp(4f), dp(2f), dp(4f), dp(6f))
                    body.addView(err)
                }
            }
            bathLoading -> body.addView(hintBox("正在获取澡堂使用情况…"))
            else -> body.addView(hintBox(bathErr.ifEmpty { "暂无澡堂信息，点右上角刷新重试" }))
        }
    }

    /** 当前预约卡片：浴室名、预约时间、验证码、使用提示、取消预约。 */
    private fun orderCard(o: BathClient.Order): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        ThemeRecolor.setBackground(card, this, R.drawable.card_bg_themed)
        card.setPadding(dp(14f), dp(14f), dp(14f), dp(14f))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val name = TextView(this)
        name.text = o.bathroomName.ifEmpty { "已预约" }
        name.setTextSize(15f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setTextColor(ThemeColors.color(this, R.color.text_primary))
        top.addView(name, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val valid = TextView(this)
        valid.text = "当日有效"
        valid.setTextSize(11f)
        valid.setTextColor(ThemeColors.resolve(this, R.color.brand))
        valid.background = round(ThemeColors.resolve(this, R.color.brand_soft), dp(8f))
        valid.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        top.addView(valid)
        card.addView(top)

        val metaBits = ArrayList<String>()
        if (o.orderDatetime.isNotEmpty()) metaBits.add("预约时间 " + o.orderDatetime)
        if (o.maxTime > 0) metaBits.add("限时 " + o.maxTime + " 分钟")
        if (o.maxFareFen > 0) metaBits.add("限额 " + BathClient.fareText(o.maxFareFen) + " 元")
        val meta = TextView(this)
        meta.text = metaBits.joinToString(" · ")
        meta.setTextSize(11.5f)
        meta.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        meta.setPadding(0, dp(4f), 0, 0)
        card.addView(meta)

        // 验证码条
        val codeBox = LinearLayout(this)
        codeBox.orientation = LinearLayout.HORIZONTAL
        codeBox.gravity = Gravity.CENTER_VERTICAL
        codeBox.background = round(ThemeColors.color(this, R.color.bg_sunken), dp(12f))
        codeBox.setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        val codeLabel = TextView(this)
        codeLabel.text = "验证码"
        codeLabel.setTextSize(12f)
        codeLabel.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        codeBox.addView(codeLabel)
        val codeVal = TextView(this)
        codeVal.text = o.code.ifEmpty { "------" }
        codeVal.setTextSize(26f)
        codeVal.typeface = Typeface.DEFAULT_BOLD
        codeVal.setTextColor(ThemeColors.resolve(this, R.color.brand))
        codeVal.letterSpacing = 0.12f
        codeVal.gravity = Gravity.CENTER
        codeBox.addView(codeVal, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dp(10f)
        card.addView(codeBox, clp)

        val note = TextView(this)
        note.text = "到浴室设备上按任意键 → 输入验证码 → 按“确认”即可开阀。\n" +
                "限时和限额从开阀那一刻起累计；用完后重新输入同一个验证码可以再开。"
        note.setTextSize(11f)
        note.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        note.setLineSpacing(dp(2f).toFloat(), 1f)
        note.setPadding(0, dp(8f), 0, 0)
        card.addView(note)

        val cancelBtn = TextView(this)
        cancelBtn.text = "取消预约"
        cancelBtn.setTextSize(13f)
        cancelBtn.gravity = Gravity.CENTER
        cancelBtn.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        ThemeRecolor.setBackground(cancelBtn, this, R.drawable.btn_outline)
        cancelBtn.setPadding(0, dp(9f), 0, dp(9f))
        cancelBtn.setOnClickListener {
            if (bathBusy) return@setOnClickListener
            ConfirmDialog.show(this, "取消预约",
                "确定取消「" + o.bathroomName.ifEmpty { "已预约" } + "」的预约吗？取消后验证码失效。",
                "再想想", "取消预约", Runnable { doCancel(o) })
        }
        val clp2 = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        clp2.topMargin = dp(10f)
        card.addView(cancelBtn, clp2)

        val cardLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        cardLp.bottomMargin = dp(10f)
        card.layoutParams = cardLp
        return card
    }

    /** 浴室行：名称、性别、空闲数/总数、空闲率进度条、营业时间、预约按钮。 */
    private fun roomRow(r: BathClient.Room): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        ThemeRecolor.setBackground(row, this, R.drawable.card_bg_themed)
        row.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL

        val nameRow = LinearLayout(this)
        nameRow.orientation = LinearLayout.HORIZONTAL
        nameRow.gravity = Gravity.CENTER_VERTICAL
        val name = TextView(this)
        name.text = r.name.ifEmpty { "浴室 " + r.code }
        name.setTextSize(14f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setTextColor(ThemeColors.color(this, R.color.text_primary))
        nameRow.addView(name)
        val tag = TextView(this)
        tag.text = if (r.sex == 1) "男" else "女"
        tag.setTextSize(10.5f)
        tag.setTextColor(ThemeColors.resolve(this, R.color.brand))
        tag.background = round(ThemeColors.resolve(this, R.color.brand_soft), dp(6f))
        tag.setPadding(dp(6f), dp(1f), dp(6f), dp(1f))
        val tlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        tlp.leftMargin = dp(6f)
        nameRow.addView(tag, tlp)
        left.addView(nameRow)

        val total = max(1, r.total)
        val free = max(0, min(r.free, total))
        val pct = if (r.total > 0) Math.round(r.free * 100f / r.total) else 0
        val info = TextView(this)
        info.text = "空闲 " + r.free + " / " + r.total + " · 空闲率 " + pct + "%"
        info.setTextSize(11.5f)
        info.setTextColor(if (r.free > 0) ThemeColors.color(this, R.color.text_secondary)
        else ThemeColors.color(this, R.color.text_tertiary))
        info.setPadding(0, dp(4f), 0, 0)
        left.addView(info)

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = total
        bar.progress = free
        bar.progressTintList = ColorStateList.valueOf(
            if (r.free > 0) ThemeColors.resolve(this, R.color.brand) else ThemeColors.color(this, R.color.border_subtle))
        bar.progressBackgroundTintList = ColorStateList.valueOf(ThemeColors.color(this, R.color.border_subtle))
        bar.minHeight = dp(5f)
        bar.maxHeight = dp(5f)
        val blp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5f))
        blp.topMargin = dp(6f)
        left.addView(bar, blp)

        val hours = TextView(this)
        hours.text = "营业 " + hoursText(r)
        hours.setTextSize(11f)
        hours.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        hours.setPadding(0, dp(5f), 0, 0)
        left.addView(hours)

        row.addView(left, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val booked = bathOrders.any { it.bathroomCode == r.code }
        val open = isRoomOpen(r)
        val btn = TextView(this)
        btn.setTextSize(13f)
        btn.typeface = Typeface.DEFAULT_BOLD
        btn.gravity = Gravity.CENTER
        btn.setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        if (booked) {
            btn.text = "已预约"
            btn.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
            ThemeRecolor.setBackground(btn, this, R.drawable.btn_outline)
            btn.isEnabled = false
        } else if (!open) {
            btn.text = "已关门"
            btn.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
            ThemeRecolor.setBackground(btn, this, R.drawable.btn_outline)
            btn.isEnabled = false
        } else {
            btn.text = "预约"
            btn.setTextColor(Color.WHITE)
            ThemeRecolor.setBackground(btn, this, R.drawable.btn_primary)
            btn.setOnClickListener { confirmBook(r) }
        }
        val brp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        brp.leftMargin = dp(10f)
        row.addView(btn, brp)

        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(8f)
        row.layoutParams = lp
        return row
    }

    private fun hoursText(r: BathClient.Room): String {
        val o = if (r.openTime.length >= 5) r.openTime.substring(0, 5) else ""
        val c = if (r.closeTime.length >= 5) r.closeTime.substring(0, 5) else ""
        if (o.isEmpty() || c.isEmpty()) return "以现场为准"
        if (o <= "00:00" && c >= "23:59") return "全天 00:00–24:00"
        return o + "–" + c
    }

    private fun isRoomOpen(r: BathClient.Room): Boolean {
        val now = BathClient.serverHms()
        val o = if (r.openTime.length >= 8) r.openTime else "00:00:00"
        val c = if (r.closeTime.length >= 8) r.closeTime else "23:59:59"
        return now >= o && now <= c
    }

    private fun confirmBook(r: BathClient.Room) {
        if (bathBusy) return
        val lim = bathLimit
        val tmin = lim?.maxTime ?: 30
        val fareFen = lim?.maxFareFen ?: 200
        val msg = "浴室：" + r.name + "（空闲 " + r.free + " / " + r.total + "）\n" +
                "本次限额：限时 " + tmin + " 分钟 · 限额 " + BathClient.fareText(fareFen) + " 元\n\n" +
                "提交后立刻生成洗浴验证码，当日有效；限时和限额从开阀那一刻起累计。需要调整限额请点本页「洗浴限额」。"
        ConfirmDialog.show(this, "预约 · " + r.name, msg, "取消", "预约", Runnable { doBook(r) })
    }

    private fun doBook(r: BathClient.Room) {
        if (bathBusy) return
        bathBusy = true
        Toast.makeText(this, "正在预约…", Toast.LENGTH_SHORT).show()
        Thread(Runnable {
            val cfg = bathConfig()
            val lim = bathLimit
            val tmin = lim?.maxTime ?: 30
            val fareFen = lim?.maxFareFen ?: 200
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                val dt = BathClient.bookDatetime()
                res = BathClient.book(cfg, r.code, dt, fareFen, tmin)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            persistBathIds(cfg)
            runOnUiThread {
                bathBusy = false
                if (res != null && res.ok) {
                    val code = res.verificationCode
                    Toast.makeText(this,
                        if (code.isNotEmpty()) "预约成功，验证码 " + code else "预约成功",
                        Toast.LENGTH_LONG).show()
                    refreshBath(true)
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    Toast.makeText(this, res?.message?.takeIf { it.isNotEmpty() } ?: err,
                        Toast.LENGTH_SHORT).show()
                }
            }
        }, "bath-book").start()
    }

    private fun doCancel(o: BathClient.Order) {
        if (bathBusy) return
        bathBusy = true
        Thread(Runnable {
            val cfg = bathConfig()
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                res = BathClient.cancel(cfg, o.orderNo)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            persistBathIds(cfg)
            runOnUiThread {
                bathBusy = false
                if (res != null && res.ok) {
                    Toast.makeText(this, "已取消预约", Toast.LENGTH_SHORT).show()
                    refreshBath(true)
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    Toast.makeText(this, res?.message?.takeIf { it.isNotEmpty() } ?: err,
                        Toast.LENGTH_SHORT).show()
                }
            }
        }, "bath-cancel").start()
    }

    /** 洗浴限时 / 限额设置弹层（1–120 分钟；1.00–20.00 元或 0 = 不限）。 */
    private fun showLimitSheet() {
        val lim = bathLimit
        val curTime = lim?.maxTime ?: 30
        val curFen = lim?.maxFareFen ?: 200
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20f), 0, dp(20f), dp(16f))

        val title = TextView(this)
        title.text = "洗浴限时 / 限额"
        title.setTextSize(15f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(this, R.color.text_primary))
        title.setPadding(dp(2f), dp(4f), 0, dp(8f))
        box.addView(title)

        val desc = TextView(this)
        desc.text = "限时和限额从开阀那一刻起累计，超限后重新输入同一验证码可以再开。修改后需要重新预约，只对新的预约生效。"
        desc.setTextSize(12f)
        desc.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        desc.setLineSpacing(dp(2f).toFloat(), 1f)
        desc.setPadding(dp(2f), 0, dp(2f), dp(12f))
        box.addView(desc)

        val lbTime = TextView(this)
        lbTime.text = "限时（分钟，1–120）"
        lbTime.setTextSize(12f)
        lbTime.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        lbTime.setPadding(dp(2f), 0, 0, dp(6f))
        box.addView(lbTime)

        val timeInput = EditText(this)
        timeInput.hint = "如 30"
        timeInput.inputType = InputType.TYPE_CLASS_NUMBER
        timeInput.setTextSize(15f)
        timeInput.setTextColor(ThemeColors.color(this, R.color.text_primary))
        timeInput.setHintTextColor(ThemeColors.color(this, R.color.text_tertiary))
        ThemeRecolor.setBackgroundResource(timeInput, R.drawable.input_bg)
        timeInput.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        timeInput.setText(curTime.toString())
        box.addView(timeInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val lbFare = TextView(this)
        lbFare.text = "限额（元，1.00–20.00，0.05 的整数倍；填 0 表示不限）"
        lbFare.setTextSize(12f)
        lbFare.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        lbFare.setPadding(dp(2f), dp(12f), 0, dp(6f))
        box.addView(lbFare)

        val fareInput = EditText(this)
        fareInput.hint = "如 2.35，填 0 表示不限"
        fareInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        fareInput.setTextSize(15f)
        fareInput.setTextColor(ThemeColors.color(this, R.color.text_primary))
        fareInput.setHintTextColor(ThemeColors.color(this, R.color.text_tertiary))
        ThemeRecolor.setBackgroundResource(fareInput, R.drawable.input_bg)
        fareInput.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        fareInput.setText(if (curFen >= 500000) "0"
        else if (curFen % 100 == 0) (curFen / 100).toString()
        else String.format(Locale.CHINA, "%.2f", curFen / 100.0))
        box.addView(fareInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val handleBox = arrayOfNulls<Sheet.Handle>(1)

        val save = TextView(this)
        save.text = "保存"
        save.setTextSize(15f)
        save.typeface = Typeface.DEFAULT_BOLD
        save.gravity = Gravity.CENTER
        save.setTextColor(Color.WHITE)
        ThemeRecolor.setBackground(save, this, R.drawable.btn_primary)
        save.setPadding(0, dp(11f), 0, dp(11f))
        save.setOnClickListener {
            val t = timeInput.text.toString().trim().toIntOrNull()
            if (t == null || t < 1 || t > 120) {
                Toast.makeText(this, "限时需在 1–120 分钟", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val f = fareInput.text.toString().trim().toDoubleOrNull()
            if (f == null || f < 0) {
                Toast.makeText(this, "请输入正确的限额", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            var fen = Math.round(f * 100).toInt()
            if (fen == 0) fen = 500000
            if (fen != 500000 && (fen < 100 || fen > 2000)) {
                Toast.makeText(this, "限额需在 1.00–20.00 元，或填 0 表示不限",
                    Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (fen != 500000 && fen % 5 != 0) {
                Toast.makeText(this, "金额需为 0.05 元的整数倍（如 2.35）",
                    Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            handleBox[0]?.dismiss()
            doSaveLimit(fen, t)
        }
        val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        slp.topMargin = dp(16f)
        box.addView(save, slp)

        val cancel = TextView(this)
        cancel.text = "取消"
        cancel.setTextSize(13.5f)
        cancel.gravity = Gravity.CENTER
        cancel.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        ThemeRecolor.setBackground(cancel, this, R.drawable.btn_outline)
        cancel.setPadding(0, dp(10f), 0, dp(10f))
        cancel.setOnClickListener { handleBox[0]?.dismiss() }
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dp(8f)
        box.addView(cancel, clp)

        val h = Sheet.show(this, box, -1)
        h.adjustResize()
        handleBox[0] = h
    }

    private fun doSaveLimit(fen: Int, timeMin: Int) {
        if (bathBusy) return
        bathBusy = true
        Thread(Runnable {
            val cfg = bathConfig()
            var res: BathClient.ActionResult? = null
            var err = ""
            try {
                res = BathClient.saveLimit(cfg, fen, timeMin)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            persistBathIds(cfg)
            runOnUiThread {
                bathBusy = false
                if (res != null && res.ok) {
                    val l = BathClient.Limit()
                    l.maxFareFen = fen
                    l.maxTime = timeMin
                    bathLimit = l
                    Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
                    build()
                } else if (res != null && res.expired) {
                    showExpired()
                } else {
                    Toast.makeText(this, res?.message?.takeIf { it.isNotEmpty() } ?: err,
                        Toast.LENGTH_SHORT).show()
                }
            }
        }, "bath-limit").start()
    }

    /** 约澡单独刷新（预约 / 取消 / 改限额后调用），不重复拉校园卡流水。 */
    private fun refreshBath(silent: Boolean) {
        if (!store.wanxiaoLoggedIn()) return
        bathLoading = true
        Thread(Runnable {
            val cfg = bathConfig()
            var st: BathClient.State? = null
            var err = ""
            try {
                st = BathClient.fetch(cfg)
            } catch (e: Exception) {
                err = e.message ?: "网络异常"
            }
            persistBathIds(cfg)
            val expired = st != null && st.expired
            runOnUiThread {
                bathLoading = false
                if (st != null) {
                    if (st.ok) {
                        applyBath(st)
                    } else {
                        bathErr = st.message.ifEmpty { "加载失败" }
                    }
                } else {
                    bathErr = err
                }
                build()
                if (expired) showExpired()
                else if (!silent && err.isNotEmpty()) {
                    Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
                }
            }
        }, "bath-refresh").start()
    }

    private fun applyBath(st: BathClient.State) {
        bathRooms = st.rooms
        bathOrders = st.orders
        if (st.limit != null) bathLimit = st.limit
        bathErr = ""
        bathLoaded = true
        syncBathNotify()
        if (st.outid.isNotEmpty() && st.outid != store.wanxiaoStudentNo()) {
            store.saveWanxiaoProfile(store.wanxiaoName(), st.outid, store.wanxiaoSchool(),
                store.wanxiaoCardNo(), store.wanxiaoBalance(), store.wanxiaoSubsidy())
        }
    }

    private fun bathConfig(): BathClient.Config = BathClient.Config().apply {
        token = store.wanxiaoSession()
        outid = store.wanxiaoStudentNo()
        customerId = store.wanxiaoCustomerId()
        customerCode = store.wanxiaoCustomerCode()
    }

    private fun persistBathIds(cfg: BathClient.Config) {
        store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
    }

    private fun bathReset() {
        BathCodeNotification.cancelAll(this)
        bathRooms = ArrayList()
        bathOrders = ArrayList()
        bathLimit = null
        bathLoaded = false
        bathErr = ""
        bathLoading = false
        bathBusy = false
    }

    // ---------- 交易明细 ----------

    /** 交易明细（全部展示，不分栏；右上角按月切换查历史，默认近一个月）。 */
    private fun buildTrades() {
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL

        val title = TextView(this)
        title.text = "交易明细"
        title.setTextSize(14f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(this, R.color.text_primary))
        head.addView(title, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val pill = TextView(this)
        pill.text = monthLabel(selMonth) + " ▾"
        pill.setTextSize(12.5f)
        pill.typeface = Typeface.DEFAULT_BOLD
        pill.gravity = Gravity.CENTER
        pill.setTextColor(ThemeColors.resolve(this, R.color.brand))
        pill.background = round(ThemeColors.resolve(this, R.color.brand_soft), dp(10f))
        pill.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        pill.setOnClickListener { pickMonth() }
        head.addView(pill)

        val tlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        tlp.topMargin = dp(18f)
        tlp.bottomMargin = dp(8f)
        body.addView(head, tlp)

        val cached = parseTrades(store.wanxiaoTrades(selMonth))
        if (cached.isEmpty()) {
            val empty = TextView(this)
            empty.text = when {
                tradesLoading -> "加载中…"
                selMonth.isEmpty() -> "近一个月暂无交易记录，点右上角刷新"
                else -> "该月暂无交易记录"
            }
            empty.setTextSize(12.5f)
            empty.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
            empty.gravity = Gravity.CENTER
            empty.setPadding(0, dp(28f), 0, dp(28f))
            ThemeRecolor.setBackground(empty, this, R.drawable.card_bg_themed)
            val elp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT)
            elp.topMargin = dp(10f)
            body.addView(empty, elp)
            return
        }
        for (t in cached) {
            body.addView(tradeRow(t))
        }
    }

    /** "近一个月" 或 "2026年12月"。 */
    private fun monthLabel(month: String): String {
        if (month.isEmpty()) return "近一个月"
        val p = month.split("-")
        val y = p.getOrNull(0) ?: return month
        val m = p.getOrNull(1)?.toIntOrNull()
        return if (m != null) y + "年" + m + "月" else month
    }

    /** 弹出月份选择：第一项是默认的近一个月，其后是按月倒序的最近 36 个自然月。 */
    private fun pickMonth() {
        val now = Calendar.getInstance()
        val fmt = SimpleDateFormat("yyyy-MM", Locale.CHINA)
        val opts = ArrayList<String>()
        val keys = ArrayList<String>()
        opts.add("近一个月")
        keys.add("")
        var sel = 0
        for (i in 0 until 36) {
            val c = Calendar.getInstance()
            c.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1)
            c.add(Calendar.MONTH, -i)
            val ym = fmt.format(c.time)
            val label = monthLabel(ym) + if (i == 0) "（本月）" else ""
            opts.add(label)
            keys.add(ym)
            if (ym == selMonth) sel = i + 1
        }
        OptionSheet.show(this, "选择月份", opts.toTypedArray(), sel) { idx ->
            if (idx < 0 || idx >= keys.size) return@show
            val m = keys[idx]
            if (m == selMonth) return@show
            selMonth = m
            tradesLoading = true
            build()
            fetchTrades(m, false)
        }
    }

    private fun tradeRow(t: WanxiaoClient.Trade): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        ThemeRecolor.setBackground(row, this, R.drawable.card_bg_themed)

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        val name = TextView(this)
        name.text = t.desc.ifEmpty { "校园卡交易" }
        name.setTextSize(14f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setTextColor(ThemeColors.color(this, R.color.text_primary))
        left.addView(name)
        val sub = TextView(this)
        val bits = ArrayList<String>()
        if (t.place.isNotEmpty()) bits.add(t.place.trim())
        if (t.time.isNotEmpty()) bits.add(t.time)
        sub.text = bits.joinToString(" · ")
        sub.setTextSize(11f)
        sub.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        sub.setPadding(0, dp(3f), 0, 0)
        left.addView(sub)
        row.addView(left, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val amt = TextView(this)
        val sign = if (t.flag == "1") "-" else "+"
        amt.text = sign + "¥" + String.format(Locale.CHINA, "%.2f", t.amount)
        amt.setTextSize(14f)
        amt.typeface = Typeface.DEFAULT_BOLD
        amt.setTextColor(if (t.flag == "1") ThemeColors.color(this, R.color.text_primary) else ThemeColors.resolve(this, R.color.brand))
        row.addView(amt)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(8f)
        row.layoutParams = lp
        return row
    }

    // ---------- 网络与状态 ----------

    private fun sendCode() {
        val phone = phoneInput?.text?.toString()?.trim() ?: ""
        if (phone.length != 11 || !phone.startsWith("1")) {
            Toast.makeText(this, "请输入 11 位手机号", Toast.LENGTH_SHORT).show()
            return
        }
        if (busy) return
        busy = true
        codeBtn?.isEnabled = false
        codeBtn?.text = "发送中…"
        Thread(Runnable {
            var sent = false
            try {
                val s = WanxiaoClient.newSession(store.wanxiaoDeviceId())
                if (store.wanxiaoDeviceId().isEmpty()) store.saveWanxiaoDeviceId(s.deviceId)
                val r = WanxiaoClient.sendCode(s, phone)
                if (r.ok) {
                    sent = true
                    s.mobile = phone
                    pending = s
                    store.saveWanxiaoSession(s.session, s.key, s.deviceId, phone)
                    runOnUiThread {
                        Toast.makeText(this, "验证码已发送", Toast.LENGTH_SHORT).show()
                        setStatus("验证码已发送，请输入短信验证码登录")
                        codeInput?.requestFocus()
                        startCountdown()
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                        setStatus("发送失败：" + r.message)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, e.message ?: "网络异常", Toast.LENGTH_SHORT).show() }
            } finally {
                runOnUiThread {
                    busy = false
                    // 发送成功时按钮保持禁用并进入 60s 倒计时，避免重复发送覆盖验证码会话
                    if (!sent) {
                        codeBtn?.isEnabled = true
                        codeBtn?.text = "获取验证码"
                    }
                }
            }
        }, "wx-send-code").start()
    }

    /** 获取验证码成功后 60 秒倒计时，期间禁用按钮，防止连点导致旧验证码失效。 */
    private fun startCountdown() {
        cdLeft = 60
        val task = object : Runnable {
            override fun run() {
                cdLeft--
                val b = codeBtn ?: return
                if (cdLeft <= 0) {
                    b.isEnabled = true
                    b.text = "获取验证码"
                    return
                }
                b.text = "重新获取(" + cdLeft + "s)"
                b.postDelayed(this, 1000L)
            }
        }
        cdTask = task
        codeBtn?.postDelayed(task, 1000L)
    }

    private fun doLogin() {
        val phone = phoneInput?.text?.toString()?.trim() ?: ""
        val code = codeInput?.text?.toString()?.trim() ?: ""
        if (phone.length != 11 || code.length < 4) {
            Toast.makeText(this, "请输入手机号和验证码", Toast.LENGTH_SHORT).show()
            return
        }
        if (busy) return
        val ps = pending
        val hasSession = (ps != null && ps.session.isNotEmpty() && ps.key.isNotEmpty()) ||
                store.wanxiaoSession().isNotEmpty()
        if (!hasSession) {
            // 本地验证码会话丢失（如旧版本发码后被误清）时不卡死：自动重发一条新验证码
            Toast.makeText(this, "验证码会话已失效，正在重新发送验证码，请查收新验证码后再登录",
                Toast.LENGTH_LONG).show()
            sendCode()
            return
        }
        val savedPhone = if (ps != null && ps.mobile.isNotEmpty()) ps.mobile else store.wanxiaoMobile()
        if (savedPhone.isNotEmpty() && savedPhone != phone) {
            Toast.makeText(this, "手机号已更换，请重新点「获取验证码」", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        Toast.makeText(this, "登录中…", Toast.LENGTH_SHORT).show()
        Thread(Runnable {
            val cur = pending
            val s = WanxiaoClient.Session().apply {
                session = if (cur != null && cur.session.isNotEmpty()) cur.session else store.wanxiaoSession()
                key = if (cur != null && cur.key.isNotEmpty()) cur.key else store.wanxiaoKey()
                deviceId = if (cur != null && cur.deviceId.isNotEmpty()) cur.deviceId else store.wanxiaoDevice()
                mobile = phone
            }
            try {
                val r = WanxiaoClient.submitCode(s, phone, code)
                if (r.ok) {
                    pending = null
                    store.saveWanxiaoSession(s.session, s.key, s.deviceId, phone)
                    store.saveWanxiaoCardIds(s.customerId, s.customerCode)
                    store.markWanxiaoBound()
                    markHome()
                    runOnUiThread {
                        Toast.makeText(this, "绑定成功", Toast.LENGTH_SHORT).show()
                        build()
                        reload(true)
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, r.message, Toast.LENGTH_SHORT).show()
                        setStatus("登录失败：" + r.message)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, e.message ?: "网络异常", Toast.LENGTH_SHORT).show() }
            } finally {
                busy = false
            }
        }, "wx-login").start()
    }

    /** @param silent 仅刷新失败时静默保留缓存 */
    private fun reload(silent: Boolean) {
        if (busy || !store.wanxiaoLoggedIn()) return
        busy = true
        val month = selMonth
        val seq = ++tradesSeq
        tradesLoading = true
        bathLoading = true
        Thread(Runnable {
            val s = storeSession()
            var msg = ""
            var expired = false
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
                    val cfg = bathConfig()
                    val st = BathClient.fetch(cfg)
                    store.saveWanxiaoCardIds(cfg.customerId, cfg.customerCode)
                    if (st.ok) {
                        applyBath(st)
                    } else {
                        bathErr = st.message.ifEmpty { "加载失败" }
                        if (st.expired) expired = true
                    }
                } catch (e: Exception) {
                    bathErr = e.message ?: "网络异常"
                }
            } catch (e: Exception) {
                if (msg.isEmpty()) msg = e.message ?: "网络异常"
            }
            runOnUiThread {
                busy = false
                bathLoading = false
                if (seq == tradesSeq) tradesLoading = false
                build()
                pull?.setRefreshing(false)
                if (expired) showExpired()
                else if (msg.isNotEmpty() && !silent) {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }, "wx-reload").start()
    }

    /** 切换月份后单独拉取该月流水（结果按月份落缓存）。 */
    private fun fetchTrades(month: String, silent: Boolean) {
        if (!store.wanxiaoLoggedIn()) return
        val seq = ++tradesSeq
        tradesLoading = true
        Thread(Runnable {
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
            runOnUiThread {
                if (seq != tradesSeq) return@runOnUiThread
                tradesLoading = false
                build()
                if (expired) showExpired()
                else if (!ok && msg.isNotEmpty() && !silent) {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }, "wx-trades").start()
    }

    private fun showExpired() {
        ConfirmDialog.show(this, "登录已过期",
            "完美校园登录状态失效，请重新绑定手机号获取验证码。", null, "重新绑定",
            Runnable { store.clearWanxiao(); markHome(); selMonth = ""; bathReset(); build() })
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

    private fun parseTrades(json: String): MutableList<WanxiaoClient.Trade> {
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

    private fun cardBox(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        ThemeRecolor.setBackground(c, this, R.drawable.card_bg_themed)
        c.setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(12f)
        c.layoutParams = lp
        return c
    }

    /** 居中提示框（加载中 / 空状态 / 错误）。 */
    private fun hintBox(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(12.5f)
        tv.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(12f), dp(20f), dp(12f), dp(20f))
        ThemeRecolor.setBackground(tv, this, R.drawable.card_bg_themed)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(10f)
        tv.layoutParams = lp
        return tv
    }

    private fun round(color: Int, radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = radius.toFloat()
        return g
    }

    private fun setStatus(msg: String) {
        val st = codeStatus ?: return
        st.text = msg
        st.visibility = if (msg.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun markHome() {
        com.tstc.zstangshi.pages.HomePage.markWanxiaoDirty()
    }

    /** 预约有验证码时推常驻通知；首次缺通知权限时申请一次。 */
    private fun syncBathNotify() {
        BathCodeNotification.sync(this, bathOrders)
        val active = bathOrders.any { it.code.trim().isNotEmpty() }
        if (active && Build.VERSION.SDK_INT >= 33 && !bathNotifyAsked
            && !Api36.notificationsPermissionGranted(this)) {
            bathNotifyAsked = true
            try {
                requestPermissions(arrayOf(Api36.PERM_NOTIFICATIONS), REQ_BATH_NOTIFY)
            } catch (_: Throwable) {
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (store.wanxiaoLoggedIn() && bathLoaded) syncBathNotify()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_BATH_NOTIFY) syncBathNotify()
    }

    override fun onDestroy() {
        val t = cdTask
        if (t != null) codeBtn?.removeCallbacks(t)
        cdTask = null
        super.onDestroy()
    }

    private fun closePage() {
        if (slide != null) slide!!.finish() else finish()
    }

    override fun onBackPressed() {
        if (slide != null && !BackGestures.supported()) {
            slide!!.finish()
            return
        }
        super.onBackPressed()
    }

    private fun applyInsets(root: View) {
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, 0, 0, bars.bottom)
                topBlur?.setInsets(bars.top)
                insets
            }
        } else {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            topBlur?.setInsets(if (id > 0) resources.getDimensionPixelSize(id) else 0)
        }
    }

    /** 圆角矩形轮廓，配合 clipToOutline 把卡面裁成圆角。 */
    private class RoundOutline(private val radius: Float) : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
    }

    companion object {
        private const val REQ_BATH_NOTIFY = 47302

        @JvmStatic
        fun open(host: android.content.Context) {
            host.startActivity(android.content.Intent(host, CampusCardActivity::class.java))
        }
    }
}
