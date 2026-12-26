package com.tstc.zstangshi.pages

import android.app.Activity
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tstc.zstangshi.LegalActivity
import com.tstc.zstangshi.LoginActivity
import com.tstc.zstangshi.TimetableSettingsActivity
import com.tstc.zstangshi.MainActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.WebViewActivity
import com.tstc.zstangshi.data.AcademicCalendar
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.jw.JwClient
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.notif.Api36
import com.tstc.zstangshi.notif.FocusController
import com.tstc.zstangshi.notif.FocusPlan
import com.tstc.zstangshi.ui.ConfirmDialog
import com.tstc.zstangshi.ui.OptionSheet
import com.tstc.zstangshi.ui.PaletteSheet
import com.tstc.zstangshi.ui.SegmentedControl
import com.tstc.zstangshi.ui.ThemeColors
import com.tstc.zstangshi.ui.alphaBrand
import com.tstc.zstangshi.ui.Sheet
import com.tstc.zstangshi.ui.StylePopup
import com.tstc.zstangshi.ui.TimetableBackup
import com.tstc.zstangshi.ui.WheelSheet
import com.tstc.zstangshi.ui.UpdateSheet
import com.tstc.zstangshi.ui.XuegongSheet
import com.tstc.zstangshi.widget.TodayWidget
import java.util.Calendar
import com.tstc.zstangshi.ui.ThemeRecolor

/**
 * 我的：登录教务、同步课表、开学日期、深色模式、关于。
 *
 * 登录与同步放在这里而不是首屏，是为了兑现「没登录也能看课表」：
 * 首屏直接进课表，需要更新时才来这里按一下。
 */
class MinePage(private val host: Activity, private val store: Store,
               private val callback: OnTimetableChanged?) : ScrollView(host) {

    fun interface OnTimetableChanged {
        fun onChanged()
    }

    private val body: LinearLayout

    private lateinit var accountTitle: TextView
    private lateinit var accountSub: TextView
    private lateinit var accountMeta: TextView
    private lateinit var accountAvatar: TextView
    private lateinit var accountTag: TextView
    private var awaitingLogin = false
    /** 刚去课表设置 / 上课时间二级页改过东西，返回时重建本页。 */
    private var awaitingSettings = false

    /** 用户点了「启用焦点通知」但权限还没齐，等从授权弹窗 / 系统设置页回来再续上。 */
    private var focusPending = false

    /** 「检查更新」这一行上次查到的结果，退出重进页面也还留着。 */
    private var updateLabel: String? = null
    private var updateHot = false
    private var updateValue: TextView? = null

    init {
        setBackgroundColor(ThemeColors.color(host, R.color.bg_page))
        setFillViewport(true)

        body = LinearLayout(host)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(16), dp(12), dp(16), dp(24))
        addView(body, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))

        build()
    }

    private fun build() {
        body.removeAllViews()

        // ── 账号卡（旧版：圆形头像 + 姓名主体 + 打码学号 + 状态标签） ──
        val accountCard = card()
        val hero = LinearLayout(host)
        hero.orientation = LinearLayout.HORIZONTAL
        hero.gravity = Gravity.CENTER_VERTICAL

        accountAvatar = TextView(host)
        accountAvatar.setTextSize(20f)
        accountAvatar.typeface = Typeface.DEFAULT_BOLD
        accountAvatar.gravity = Gravity.CENTER
        accountAvatar.setTextColor(0xFFFFFFFF.toInt())
        val avBg = GradientDrawable()
        avBg.setShape(GradientDrawable.OVAL)
        avBg.setColor(ThemeColors.resolve(host, R.color.brand))
        accountAvatar.background = avBg
        hero.addView(accountAvatar, LinearLayout.LayoutParams(dp(46), dp(46)))

        val who = LinearLayout(host)
        who.orientation = LinearLayout.VERTICAL
        val whoLp = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        whoLp.leftMargin = dp(12)

        accountTitle = TextView(host)
        accountTitle.setTextSize(16f)
        accountTitle.typeface = Typeface.DEFAULT_BOLD
        accountTitle.setTextColor(ThemeColors.color(host, R.color.text_primary))
        who.addView(accountTitle)

        accountSub = TextView(host)
        accountSub.setTextSize(12f)
        accountSub.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        accountSub.setPadding(0, dp(3), 0, 0)
        who.addView(accountSub)
        hero.addView(who, whoLp)

        accountTag = TextView(host)
        accountTag.setTextSize(11f)
        accountTag.typeface = Typeface.DEFAULT_BOLD
        accountTag.setTextColor(ThemeColors.resolve(host, R.color.brand))
        accountTag.setPadding(dp(10), dp(5), dp(10), dp(5))
        val tagBg = GradientDrawable()
        tagBg.cornerRadius = dp(9).toFloat()
        tagBg.setColor(alphaBrand(host, if (store.darkNow()) 0.20f else 0.10f))
        accountTag.background = tagBg
        hero.addView(accountTag)
        accountCard.addView(hero)

        accountMeta = TextView(host)
        accountMeta.setTextSize(11.5f)
        accountMeta.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        accountMeta.setPadding(0, dp(10), 0, 0)
        accountCard.addView(accountMeta)

        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(14), 0, 0)

        val loginBtn = btn(if (isLoggedIn()) "重新登录" else "登录教务", false)
        loginBtn.setOnClickListener { showLogin() }
        row.addView(loginBtn, LinearLayout.LayoutParams(0, dp(44), 1f))

        val syncBtn = btn("同步课表", true)
        syncBtn.setOnClickListener { doSync(syncBtn) }
        val slp = LinearLayout.LayoutParams(0, dp(44), 1f)
        slp.leftMargin = dp(10)
        row.addView(syncBtn, slp)
        accountCard.addView(row)

        // 自动登录：冷启动跳过登录页。没有存密码就开不了，引导先登录一次
        accountCard.addView(switchItem("自动登录", store.autoLogin(), object : SwitchChange {
            override fun onChanged(sw: View, on: Boolean) {
                if (on && store.pass().isEmpty()) {
                    store.setAutoLogin(false)
                    paintSwitch(sw, false)
                    Toast.makeText(host, "先登录一次并记住密码，才能自动登录", Toast.LENGTH_SHORT).show()
                    return
                }
                store.setAutoLogin(on)
                Toast.makeText(host, if (on) "下次打开直接自动登录" else "已关闭自动登录，下次要先登录",
                        Toast.LENGTH_SHORT).show()
            }
        }))

        // ── 课表设置：课表管理 / 开学日期 / 教学周数 / 上课时间，全部走二级页或滚轮选择，
        //    和课表页右上角「⋯」打开的是同一个「课表管理」页，两处不再各做一套 ──
        val set = card()
        set.addView(sectionTitle("课表设置"))

        val t = store.loadTimetable()
        val sem = if (t == null) "未创建" else
            (if (t.semester.name.isEmpty()) "未命名课表" else t.semester.name)
        set.addView(item("课表管理", sem, View.OnClickListener {
            TimetableSettingsActivity.open(host, TimetableSettingsActivity.MODE_MANAGER)
            awaitingSettings = true
        }))
        if (t != null) {
            set.addView(item("开学日期", cnDate(t.semester.startDate), View.OnClickListener {
                openStartDateSheet(t)
            }))
            set.addView(item("教学周数", "共 " + t.semester.totalWeeks + " 周", View.OnClickListener {
                openWeeksSheet(t)
            }))
        }
        val sch = store.schedule()
        set.addView(item("上课时间", "共 " + sch.sectionCount() + " 节", View.OnClickListener {
            TimetableSettingsActivity.open(host, TimetableSettingsActivity.MODE_SCHEDULE)
            awaitingSettings = true
        }))

        // ── 课表备份：整体导出 / 导入全部课表与作息 ──
        val backup = card()
        backup.addView(sectionTitle("课表备份"))
        backup.addView(item("导出全部课表", "JSON", View.OnClickListener {
            TimetableBackup.startExport(host, store)
        }))
        backup.addView(item("导入课表", "", View.OnClickListener {
            TimetableBackup.startImport(host)
        }))

        // ── 学工系统设置：学工是独立账号，记住密码后进学工页自动填充并登录 ──
        val xg = card()
        xg.addView(sectionTitle("学工系统设置"))
        xg.addView(switchItem("记住密码", store.xuegongAutoLogin(), object : SwitchChange {
            override fun onChanged(sw: View, on: Boolean) {
                if (on) {
                    if (store.xuegongUser().isEmpty() || store.xuegongPass().isEmpty()) {
                        paintSwitch(sw, false)
                        showXuegongDialog()
                        return
                    }
                    store.setXuegongRemember(true)
                    store.setXuegongDenied(false)
                    Toast.makeText(host, "已开启，打开学工系统将自动登录", Toast.LENGTH_SHORT).show()
                } else {
                    store.setXuegongRemember(false)
                    store.setXuegongDenied(true)
                    store.clearXuegongPass()
                    Toast.makeText(host, "已关闭，不再自动填写学工密码", Toast.LENGTH_SHORT).show()
                }
            }
        }))
        val xgUser = store.xuegongUser()
        val xgVal = if (xgUser.isEmpty()) "未设置" else maskNo(xgUser)
        xg.addView(item("更新学工账号密码", xgVal, View.OnClickListener {
            showXuegongDialog()
        }))

        // ── 校园卡（完美校园）：余额 / 消费流水 / 支付宝校园码直达 ──
        val wxCard = card()
        wxCard.addView(sectionTitle("校园卡（完美校园）"))
        val wxLogged = store.wanxiaoLoggedIn()
        val wxWho = if (wxLogged) {
            val n = store.wanxiaoName()
            val m = store.wanxiaoMobile()
            if (n.isNotEmpty()) n else if (m.length == 11) maskNo(m) else "已绑定"
        } else "未绑定"
        wxCard.addView(item("余额与消费记录", wxWho, View.OnClickListener {
            com.tstc.zstangshi.CampusCardActivity.open(host)
        }))
        wxCard.addView(item("打开支付宝校园码", "与官方 App 并存", View.OnClickListener {
            com.tstc.zstangshi.wanxiao.WanxiaoClient.openAlipayCampusCode(host)
        }))
        if (wxLogged) {
            wxCard.addView(item("解绑完美校园", "清除本地凭据", View.OnClickListener {
                ConfirmDialog.show(host, "解绑完美校园",
                    "解绑后本地余额与消费记录会清空，确定吗？", "取消", "解绑",
                    Runnable {
                        store.clearWanxiao()
                        com.tstc.zstangshi.notif.BathCodeNotification.cancelAll(host)
                        build()
                        Toast.makeText(host, "已解绑", Toast.LENGTH_SHORT).show()
                    })
            }))
        }

        // ── 外观（三联段控，跟底栏一套胶囊动效） ──
        val look = card()
        look.addView(sectionTitle("外观"))
        val seg = SegmentedControl(host,
                arrayOf("浅色", "深色", "跟随系统"), store.themeMode())
        val segLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
        segLp.topMargin = dp(4)
        look.addView(seg, segLp)
        seg.setOnChange(object : SegmentedControl.OnChange {
            override fun onChanged(index: Int) {
                // 落盘后 ThemeRuntime 通知所有界面原地换色，不重建页面、不打断胶囊动画
                store.setThemeMode(index)
            }
        })
        // 主题配色行：右侧当前主题名在配色弹层里选完后原地改，不必等切页重建再刷新
        lateinit var themeRowValue: TextView
        val themeRow = item("主题配色", ThemeColors.preset(store.themeColor()).name,
                View.OnClickListener {
                    PaletteSheet.show(host, store.themeColor()) { key ->
                        themeRowValue.text = ThemeColors.preset(key).name
                    }
                })
        themeRowValue = themeRow.getChildAt(1) as TextView
        look.addView(themeRow)

        // 配色风格：鲜明保留原配色，氛围/柔和/单色按 FlClash 的配色思路派生
        lateinit var styleRowValue: TextView
        val styleRow = item("配色风格", ThemeColors.styleLabel(store.colorStyle()),
                View.OnClickListener {
                    StylePopup.show(host, styleRowValue, store.colorStyle()) { index ->
                        store.setColorStyle(index)
                        styleRowValue.text = ThemeColors.styleLabel(index)
                    }
                })
        styleRowValue = styleRow.getChildAt(1) as TextView
        look.addView(styleRow)

        // 纯黑只作用在深色资源；浅色下开关状态仍保留
        look.addView(switchItem("纯黑模式（仅深色生效）", store.pureBlack()) { _, on ->
            store.setPureBlack(on)
        })

        // ── 桌面小组件（独立板块，和「关于」区分开） ──
        val widgetCard = card()
        widgetCard.addView(sectionTitle("桌面小组件"))
        widgetCard.addView(item("添加今日课程", "", View.OnClickListener { pinWidget() }))
        widgetCard.addView(item("刷新小组件", "", View.OnClickListener {
            TodayWidget.refreshAll(host)
            Toast.makeText(host, "已刷新", Toast.LENGTH_SHORT).show()
        }))

        // ── 课程焦点通知（超级岛 / 灵动岛） ──
        // 注意：不做「显不显示地点」开关，一律显示地点；图标固定用校徽。
        val focus = card()
        focus.addView(sectionTitle("课程焦点通知"))
        val fc = FocusController(host)
        if (!FocusController.liveSupported()) {
            focus.addView(item("当前系统不支持", "需 Android 16+", null))
        } else {
            val notifyOk = fc.notifyPermissionOk()
            val promotedOk = notifyOk && fc.canPostPromoted()
            val alarmOk = fc.exactAlarmOk()

            focus.addView(switchItem("启用课程焦点通知",
                    FocusController.isEnabled(host)) { btn, on ->
                if (!on) {
                    focusPending = false
                    fc.setEnabled(false)
                    build()
                    return@switchItem
                }
                // 三步走：普通通知 → 焦点通知（AppOp，只能去系统里开）→ 精确闹钟（缺了只降级不阻断）
                when {
                    !notifyOk -> {
                        focusPending = true
                        paintSwitch(btn, false)
                        askNotifyPermission()
                    }
                    !promotedOk -> {
                        focusPending = true
                        paintSwitch(btn, false)
                        guidePromoted()
                    }
                    else -> {
                        focusPending = false
                        fc.setEnabled(true)
                        if (!alarmOk) toastAlarmHint()
                        build()
                    }
                }
            })

            // 两个权限必须分开显示：焦点通知权限不是普通通知权限的一部分，
            // 很多人只点了「允许通知」，结果永远上不了岛。
            focus.addView(statusRow("通知权限", notifyOk, "未允许 · 去开启") {
                if (notifyOk) {
                    Api36.openNotificationSettings(host, host.packageName)
                } else {
                    focusPending = true
                    askNotifyPermission()
                }
            })
            focus.addView(statusRow("焦点通知权限", promotedOk, "未允许 · 去开启") {
                if (promotedOk) {
                    Api36.openNotificationSettings(host, host.packageName)
                } else {
                    focusPending = true
                    guidePromoted()
                }
            })
            focus.addView(statusRow("精确提醒", alarmOk, "会晚几分钟 · 去允许") {
                if (!alarmOk) Api36.openExactAlarmSettings(host, host.packageName)
            })

            val leadRow = item("提前提醒",
                    FocusController.leadLabel(FocusController.leadMinutes(host)), null)
            val leadValue = leadRow.getChildAt(1) as? TextView
            leadRow.setOnClickListener {
                val opts = FocusController.LEAD_OPTIONS
                val labels = Array(opts.size) { i -> FocusController.leadLabel(opts[i]) }
                var sel = 0
                for (i in opts.indices) if (opts[i] == FocusController.leadMinutes(host)) sel = i
                OptionSheet.show(host, "提前多久显示", labels, sel, OptionSheet.OnPick { idx ->
                    fc.setLead(opts[idx])
                    leadValue?.text = labels[idx]
                })
            }
            focus.addView(leadRow)

            focus.addView(item("预览效果", "",
                    View.OnClickListener {
                        OptionSheet.show(host, "预览哪种形态",
                                arrayOf("还没上课（课程名 + 地点）", "已上课（倒计时）"),
                                0, OptionSheet.OnPick { idx ->
                                    val phase = if (idx == 0) FocusPlan.Phase.UPCOMING
                                                else FocusPlan.Phase.IN_CLASS
                                    if (fc.preview(phase)) {
                                        Toast.makeText(host, "已发送示例通知", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(host, "发送失败，请检查通知权限", Toast.LENGTH_SHORT).show()
                                    }
                                })
                    }))

            if (fc.hasHidden()) {
                focus.addView(item("恢复已划掉的提醒", "",
                        View.OnClickListener {
                            fc.restoreAll()
                            Toast.makeText(host, "已恢复", Toast.LENGTH_SHORT).show()
                        }))
            }
        }

        // ── 关于 ──
        val about = card()
        about.addView(sectionTitle("关于"))
        about.addView(item("版本", versionName(), null))
        // 检查更新：读 GitHub Releases，标准版 / 鸿蒙版各看各的通道，
        // 查到新版本后这一行会变成品牌色的「v4.0.6 可更新」，点进去能一键下载安装
        val updateRow = item("检查更新", updateLabel ?: "检查是否有新版本",
                View.OnClickListener { openUpdate() })
        updateValue = updateRow.getChildAt(1) as? TextView
        paintUpdateLabel()
        about.addView(updateRow)
        about.addView(item("数据来源", "正方教务系统 · 教务处校历", null))

        // 开发者后面直接挂两个平台主页（logo 与文字等大，走 App 内置浏览器）
        val devName = TextView(host)
        devName.text = "陈铭霏"
        devName.setTextSize(12.5f)
        devName.setTextColor(ThemeColors.color(host, R.color.text_secondary))
        devName.setSingleLine(true)
        val devLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        devLp.rightMargin = dp(4)
        devName.layoutParams = devLp
        about.addView(customItem("开发者", devName,
                linkChip(R.drawable.ic_github, "GitHub主页", GITHUB_HOME, "GitHub"),
                linkChip(R.drawable.ic_gitee, "Gitee主页", GITEE_HOME, "Gitee")))

        about.addView(item("荣誉出品", "百度唐山师范学院贴吧吧务组", null))

        // 项目地址：GitHub 与 Gitee 两个仓库，同样应用内打开
        about.addView(customItem("项目地址",
                linkChip(R.drawable.ic_github, "GitHub仓库", REPO_GITHUB, "GitHub 仓库"),
                linkChip(R.drawable.ic_gitee, "Gitee仓库", REPO_GITEE, "Gitee 仓库")))

        // 协议与政策：同一行两个入口，放卡片最下面；点开在应用内离线阅读
        about.addView(customItem("协议",
                legalChip("用户协议", LegalActivity.TERMS),
                legalChip("隐私政策", LegalActivity.PRIVACY)))

        refreshAccount()
    }

    // ---------- 开发者主页 / 项目仓库 ----------

    /** 左边标题、右边一串自定义控件的行（纯文本行用 item()）。 */
    private fun customItem(label: String, vararg right: View): LinearLayout {
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(12), 0, dp(12))

        val l = TextView(host)
        l.text = label
        l.setTextSize(14f)
        l.setTextColor(ThemeColors.color(host, R.color.text_primary))
        l.setSingleLine(true)
        l.ellipsize = TextUtils.TruncateAt.END
        row.addView(l, LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        for (v in right) row.addView(v)
        return row
    }

    /** 平台链接：小 logo + 品牌色文字，点开走 App 内置浏览器。 */
    private fun linkChip(iconRes: Int, text: String, url: String, title: String): LinearLayout {
        val chip = LinearLayout(host)
        chip.orientation = LinearLayout.HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.isClickable = true
        chip.background = linkRipple()
        chip.setPadding(dp(6), dp(5), dp(6), dp(5))

        val logo = ImageView(host)
        logo.setImageResource(iconRes)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        // 矢量图标内部是 ?attr/colorBrand，只在首次加载时取到主题色；
        // 用 imageTintList 交给 ThemeRecolor 在切换配色时原地重映射
        logo.imageTintList = ColorStateList.valueOf(ThemeColors.resolve(host, R.color.brand))
        // 与文字等大：按 12.5sp 的实际像素高度取正方形
        val side = Math.round(12.5f * resources.displayMetrics.scaledDensity)
        chip.addView(logo, LinearLayout.LayoutParams(side, side))

        val tv = TextView(host)
        tv.text = text
        tv.setTextSize(12.5f)
        tv.setTextColor(ThemeColors.resolve(host, R.color.brand))
        tv.setSingleLine(true)
        val tlp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        tlp.leftMargin = dp(4)
        chip.addView(tv, tlp)

        chip.setOnClickListener { WebViewActivity.open(host, url, title) }

        val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.leftMargin = dp(2)
        chip.layoutParams = lp
        return chip
    }

    /** 应用内文档链接（用户协议 / 隐私政策）：品牌色文字 + 按压水波纹，不走网页。 */
    private fun legalChip(text: String, kind: String): LinearLayout {
        val chip = LinearLayout(host)
        chip.orientation = LinearLayout.HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.isClickable = true
        chip.background = linkRipple()
        chip.setPadding(dp(6), dp(5), dp(6), dp(5))

        val tv = TextView(host)
        tv.text = text
        tv.setTextSize(12.5f)
        tv.setTextColor(ThemeColors.resolve(host, R.color.brand))
        tv.setSingleLine(true)
        chip.addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        chip.setOnClickListener { LegalActivity.open(host, kind) }

        val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.leftMargin = dp(2)
        chip.layoutParams = lp
        return chip
    }

    /** 链接的按压水波纹：内容透明，只留一层圆角涟漪。 */
    private fun linkRipple(): Drawable {
        val mask = GradientDrawable()
        mask.setColor(0xFFFFFFFF.toInt())
        mask.cornerRadius = dp(9).toFloat()
        return RippleDrawable(ColorStateList.valueOf(alphaBrand(host, 0.13f)), null, mask)
    }

    // ---------- 学期与教学周（旧版那张「学期与教学周设置」表单） ----------

    /**
     * 学年 / 学期 / 第一周周一 —— 这三个才是「第几周」的真正输入。
     * 保存后立刻切到该学期并落盘，课表、首页、小组件都跟着重算。
     */
    private fun openTermSheet() {
        val t = store.loadTimetable()
        val curId = if (t == null) store.activeSemester() else t.semester.id
        val activeId = curId
        var curStart = if (t == null) "" else t.semester.startDate
        if (curStart.isEmpty()) curStart = store.startDate(curId)

        // 学年候选：8 月起算新学年，前后各留两年
        val now = Calendar.getInstance()
        val base = if (now.get(Calendar.MONTH) + 1 >= 8)
            now.get(Calendar.YEAR) else now.get(Calendar.YEAR) - 1
        val years = Array(4) { i -> (base - 2 + i).toString() + "-" + (base - 1 + i) }

        val year = arrayOf(if (curId.length >= 9) curId.substring(0, 9) else years[2])
        val term = arrayOf(if (curId.endsWith("-2")) "第二学期" else "第一学期")
        val start = arrayOf(curStart)

        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18), dp(4), dp(18), dp(12))

        val title = TextView(host)
        title.text = "学期与教学周"
        title.setTextSize(16f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(host, R.color.text_primary))
        title.setPadding(0, 0, 0, dp(4))
        box.addView(title)

        val yearRow = item("学年", year[0] + " 学年", null)
        yearRow.setOnClickListener {
            OptionSheet.show(host, "选择学年",
                    years, indexOf(years, year[0]), object : OptionSheet.OnPick {
                        override fun onPick(index: Int) {
                            year[0] = years[index]
                            (yearRow.getChildAt(1) as TextView).text = year[0] + " 学年"
                        }
                    })
        }
        box.addView(yearRow)

        val termOpts = arrayOf("第一学期", "第二学期")
        val termRow = item("学期", term[0], null)
        termRow.setOnClickListener {
            OptionSheet.show(host, "选择学期",
                    termOpts, if (term[0] == "第二学期") 1 else 0, object : OptionSheet.OnPick {
                        override fun onPick(index: Int) {
                            term[0] = termOpts[index]
                            (termRow.getChildAt(1) as TextView).text = term[0]
                        }
                    })
        }
        box.addView(termRow)

        val startRow = item("第一周周一", if (start[0].isEmpty()) "选一个日期" else start[0], null)
        startRow.setOnClickListener {
            val c = Calendar.getInstance()
            if (Dates.valid(start[0])) {
                val p = start[0].split("-")
                try {
                    c.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt())
                } catch (ignored: Exception) {
                }
            }
            DatePickerDialog(host, { picker, y, m, d ->
                start[0] = String.format("%04d-%02d-%02d", y, m + 1, d)
                (startRow.getChildAt(1) as TextView).text = start[0]
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH),
                    c.get(Calendar.DAY_OF_MONTH)).show()
        }
        box.addView(startRow)

        val hint = TextView(host)
        hint.text = "非周一自动归到当周周一"
        hint.setTextSize(11.5f)
        hint.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        hint.setLineSpacing(dp(2).toFloat(), 1f)
        hint.setPadding(0, dp(8), 0, dp(14))
        box.addView(hint)

        // ── 底部：取消 / 保存并生效 ──
        val actions = LinearLayout(host)
        actions.orientation = LinearLayout.HORIZONTAL

        val cancel = TextView(host)
        cancel.text = "取消"
        cancel.setTextSize(14f)
        cancel.gravity = Gravity.CENTER
        cancel.setTextColor(ThemeColors.color(host, R.color.text_secondary))
        ThemeRecolor.setBackground(cancel, host, R.drawable.btn_outline)

        val save = TextView(host)
        save.text = "保存并生效"
        save.setTextSize(14f)
        save.typeface = Typeface.DEFAULT_BOLD
        save.gravity = Gravity.CENTER
        save.setTextColor(0xFFFFFFFF.toInt())
        ThemeRecolor.setBackground(save, host, R.drawable.btn_primary)

        val halfLp = LinearLayout.LayoutParams(0, dp(44), 1f)
        actions.addView(cancel, halfLp)
        val saveLp = LinearLayout.LayoutParams(0, dp(44), 1f)
        saveLp.leftMargin = dp(10)
        actions.addView(save, saveLp)
        box.addView(actions)

        val sheet = Sheet.show(host, box, dp(360))
        cancel.setOnClickListener { sheet.dismiss() }
        save.setOnClickListener {
            val id = year[0] + (if (term[0] == "第二学期") "-2" else "-1")
            if (start[0].isEmpty() || !Dates.valid(start[0])) {
                Toast.makeText(host, "先选第一周周一的日期", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val monday = WeekMath.normalizeToMonday(start[0])
            if (id != activeId && store.loadTimetable(id) == null) {
                Toast.makeText(host, "这个学期还没有课表，先登录教务同步一次", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.setActiveSemester(id)
            store.setStartDate(id, monday)
            sheet.dismiss()
            callback?.onChanged()
            build()
            Toast.makeText(host, "已按第 1 周 " + monday + " 生效", Toast.LENGTH_SHORT).show()
        }
    }

    /** 系统支持的话直接弹「添加小组件」确认框，省得用户去桌面长按翻列表。 */
    private fun pinWidget() {
        val mgr = AppWidgetManager.getInstance(host)
        if (mgr == null || !mgr.isRequestPinAppWidgetSupported) {
            Toast.makeText(host, "请在桌面长按 → 小组件里添加「今日课程」", Toast.LENGTH_LONG).show()
            return
        }
        val cn = ComponentName(
                host, com.tstc.zstangshi.widget.TodayWidget::class.java)
        try {
            mgr.requestPinAppWidget(cn, null, null)
        } catch (e: Exception) {
            Toast.makeText(host, "请在桌面长按 → 小组件里添加「今日课程」", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshAccount() {
        val logged = isLoggedIn()
        val name = store.studentName(store.user())
        val masked = maskNo(store.user())

        // 姓名是主体，学号弱化成第二行；抓不到姓名时回退展示学号（旧版口径）
        accountTitle.text = if (logged)
            (if (name.isEmpty()) (if (masked.isEmpty()) "已登录" else masked) else name)
        else "未登录"
        accountSub.text = if (logged)
            (if (name.isEmpty()) "教务会话已登录" else masked)
        else "登录后可同步课表与成绩"
        accountTag.text = if (logged) "已登录" else "访客"
        accountAvatar.text = if (name.isEmpty()) "唐" else name.substring(0, 1)

        val last = store.lastSync()
        val t = store.loadTimetable()
        // 自动校正开学日：只针对教务学期（2026-2027-1 这种 id）、且用户没手动改过。
        // 自建 / 复制的课表（custom_ 开头）开学日由用户在课表管理里定，校历不能覆盖它。
        if (t != null && !t.semester.id.startsWith("custom_") && !t.semester.startDateTouched) {
            var term: AcademicCalendar.Term? = AcademicCalendar.termById(t.semester.id)
            if (term == null) term = AcademicCalendar.termFor(WeekMath.todayDateLabel())
            if (term != null && term.classStart.isNotEmpty() &&
                    term.classStart != t.semester.startDate) {
                t.semester.startDate = WeekMath.normalizeToMonday(term.classStart)
                store.setStartDate(t.semester.id, t.semester.startDate)
            }
        }
        if (t != null && t.courses.isNotEmpty()) {
            accountMeta.text = "本地课表 " + t.courses.size + " 门 · " +
                    (if (last > 0) "上次同步 " + ago(last) else "从未同步")
        } else if (t != null) {
            accountMeta.text = "当前课表「" + (if (t.semester.name.isEmpty()) "未命名课表" else t.semester.name) +
                    "」暂无课程，可在课表页添加"
        } else {
            accountMeta.text = "还没有课表，登录教务同步"
        }
    }

    /** 学号只露前 4 后 4，跟旧版一致。 */
    private fun maskNo(no: String): String {
        if (no.length < 8) return no
        return no.substring(0, 4) + "****" + no.substring(no.length - 4)
    }

    private fun isLoggedIn(): Boolean {
        return store.user().isNotEmpty() && store.pass().isNotEmpty()
    }

    // ---------- 登录 ----------

    /** 学工账号密码弹层：首次开启记住密码 / 手动更新账号密码都走这里。 */
    private fun showXuegongDialog() {
        XuegongSheet.show(
            host, "学工系统账号密码", "保存后下次打开学工系统会自动填充并登录。",
            store.xuegongUser(), store.xuegongPass(), "保存", "取消",
            object : XuegongSheet.OnSave {
                override fun onSave(user: String, pass: String) {
                    store.saveXuegong(user, pass)
                    Toast.makeText(host, "已保存，下次打开学工系统自动登录", Toast.LENGTH_SHORT).show()
                    build()
                }
            }, null
        )
    }

    private fun showLogin() {
        // 不再在这里弹系统输入框：登录页是独立页面（品牌图 + 记住密码 + 自动登录），
        // 从「我的」进去登录成功后原地回到本页，不再新开一个 MainActivity。
        awaitingLogin = true
        host.startActivity(Intent(host, LoginActivity::class.java)
                .putExtra(LoginActivity.EXTRA_RETURN, true))
    }

    /** 登录页回来时叫一次：走了登录流程才重建，正常切页不白白刷一遍。 */
    fun onReturned() {
        var rebuild = false
        if (awaitingLogin) {
            awaitingLogin = false
            rebuild = true
        }
        if (awaitingSettings) {
            awaitingSettings = false
            rebuild = true
        }
        if (focusPending) {
            // 从授权弹窗 / 系统设置页回来：两项权限都齐了就自动把开关打开
            focusPending = false
            rebuild = true
            try {
                val fc = FocusController(host)
                if (FocusController.liveSupported() && fc.notifyPermissionOk() && fc.canPostPromoted()) {
                    fc.setEnabled(true)
                    Toast.makeText(host, "课程焦点通知已开启", Toast.LENGTH_SHORT).show()
                }
            } catch (t: Throwable) {
            }
        }
        if (rebuild) build()
    }

    // ---------- 同步 ----------

    private fun doSync(btn: View?) {
        if (!JwSession.isReady()) {
            // 后台登录还在跑 / 没开自动登录 / 上次失败：统一走会话门禁弹登录页（或等待页），
            // 成功回来后由 MainActivity.onResume 消费 pending 继续同步
            awaitingLogin = true
            JwSession.request(host, Runnable { doSync(btn) })
            return
        }
        if (btn != null) btn.isEnabled = false
        Toast.makeText(host, "正在同步课表…", Toast.LENGTH_SHORT).show()
        Thread(work@{
            val c = JwClient(store)
            val login = c.login(store.user(), store.pass())
            if (!login.ok) {
                host.runOnUiThread {
                    if (btn != null) btn.isEnabled = true
                    Toast.makeText(host, login.message, Toast.LENGTH_LONG).show()
                }
                return@work
            }
            if (login.studentName.isNotEmpty()) store.setStudentName(login.studentName, store.user())
            val tt = c.fetchTimetable()
            if (!tt.ok) {
                host.runOnUiThread {
                    if (btn != null) btn.isEnabled = true
                    Toast.makeText(host, tt.message, Toast.LENGTH_LONG).show()
                }
                return@work
            }
            // 同步到「当前课表」而不是教务那个固定学期：用户可能正在用自建课表
            val fresh = tt.timetable ?: return@work
            val current = store.loadTimetable()
            val oldStart = store.startDate(tt.semesterId)
            val fallbackStart = if (oldStart.isEmpty()) guessStart(fresh) else oldStart

            host.runOnUiThread {
                if (btn != null) btn.isEnabled = true
                val targetName = current?.semester?.name ?: fresh.semester.name
                val opts = arrayOf(
                        "覆盖导入\n清空当前课表，只留教务课程",
                        "合并导入\n保留本地课程，与教务课重合的合并、不重合的并列")
                OptionSheet.show(host, "同步到：$targetName", opts, -1,
                        OptionSheet.OnPick { mode ->
                    Thread(sync@{
                        val count: Int
                        if (current == null) {
                            if (fresh.semester.startDate.isEmpty()) {
                                fresh.semester.startDate = fallbackStart
                            }
                            store.saveTimetable(fresh)
                            count = fresh.courses.size
                        } else {
                            if (current.semester.startDate.isEmpty()) {
                                current.semester.startDate = fallbackStart
                            }
                            count = if (mode == 0) {
                                TimetableMerge.overwriteCourses(current, fresh)
                            } else {
                                TimetableMerge.mergeCourses(current, fresh)
                            }
                            store.saveTimetableKeepActive(current)
                        }
                        try {
                            TodayWidget.refreshAll(host)
                            FocusController(host).reconcile()
                        } catch (t: Throwable) {
                        }
                        host.runOnUiThread {
                            refreshAccount()
                            Toast.makeText(host,
                                    if (mode == 0) "已覆盖导入 $count 门课"
                                    else "已合并导入，新增 $count 门课",
                                    Toast.LENGTH_SHORT).show()
                            callback?.onChanged()
                        }
                    }).start()
                })
            }
        }).start()
    }

    /**
     * 开学日期：教务接口不给，第一次同步时用「教务处校历」的开学日（第 1 周周一）。
     * 唐山师范学院 2026-2027-1 校历为 2026-08-31 正式上课；若校历未覆盖当前学期，
     * 再退回「今天所在周周一」保底（用户手动改过会记住 startDateTouched）。
     */
    private fun guessStart(t: Timetable): String {
        var term: AcademicCalendar.Term? = AcademicCalendar.termById(t.semester.id)
        if (term == null) {
            term = AcademicCalendar.termFor(WeekMath.todayDateLabel())
        }
        if (term != null && term.classStart.isNotEmpty()) {
            return WeekMath.normalizeToMonday(term.classStart)
        }
        // 兜底：仍按今天所在周周一（极端情况下校历未覆盖）
        return WeekMath.normalizeToMonday(WeekMath.todayDateLabel())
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

    /** 开学日期：年 / 月 / 日三列滚轮，选完自动归到那一周的周一，并提示按它算是第几周。 */
    private fun openStartDateSheet(t: Timetable) {
        val cur = if (Dates.valid(t.semester.startDate)) t.semester.startDate else WeekMath.todayDateLabel()
        val totalWeeks = Math.max(1, t.semester.totalWeeks)
        WheelSheet.showDate(host, cur, { picked ->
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
            Toast.makeText(host, "开学日期已改为 " + cnDate(monday), Toast.LENGTH_SHORT).show()
            callback?.onChanged()
            build()
        }
    }

    /** 教学周数：单列滚轮 1..30。 */
    private fun openWeeksSheet(t: Timetable) {
        val cur = Math.max(1, Math.min(30, t.semester.totalWeeks))
        val opts = (1..30).map { "${it}周" }
        WheelSheet.pick(host, "教学周数", "超出周次的课暂不显示",
                opts, cur - 1, "确定", 64) { idx ->
            val weeks = idx + 1
            store.setTotalWeeks(t.semester.id, weeks)
            callback?.onChanged()
            build()
        }
    }

    fun onShown() {
        build()
    }

    // ---------- 小工具 ----------

    /** 造一张卡片并**已经挂到 body 上**（返回它只是为了往里加内容，别再 addView 一次）。 */
    private fun card(): LinearLayout {
        val l = LinearLayout(host)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(16), dp(16), dp(16), dp(16))
        ThemeRecolor.setBackground(l, host, R.drawable.card_bg_themed)
        val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(12)
        body.addView(l, lp)
        return l
    }

    private fun sectionTitle(s: String): TextView {
        val v = TextView(host)
        v.text = s
        v.setTextSize(13f)
        v.typeface = Typeface.DEFAULT_BOLD
        v.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        v.setPadding(0, 0, 0, dp(8))
        return v
    }

    private fun item(label: String, value: String, click: View.OnClickListener?): LinearLayout {
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(12), 0, dp(12))

        val l = TextView(host)
        l.text = label
        l.setTextSize(14f)
        l.setTextColor(ThemeColors.color(host, R.color.text_primary))
        row.addView(l, LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val v = TextView(host)
        v.text = value
        v.setTextSize(13f)
        v.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        row.addView(v)

        if (click != null) {
            val arrow = TextView(host)
            arrow.text = "›"
            arrow.setTextSize(18f)
            arrow.includeFontPadding = false
            arrow.gravity = Gravity.CENTER_VERTICAL
            arrow.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
            arrow.setPadding(dp(6), 0, 0, 0)
            row.addView(arrow)
            row.setOnClickListener(click)
        }
        return row
    }

    private fun interface SwitchChange {
        fun onChanged(btn: View, on: Boolean)
    }

    /** 开关的「开/关」胶囊外观。toggle 与外部回滚（比如没密码不让开自动登录）共用一份。 */
    private fun paintSwitch(view: View, on: Boolean) {
        val sw = view as TextView
        sw.text = if (on) "开" else "关"
        sw.setTextSize(13f)
        sw.gravity = Gravity.CENTER
        sw.setPadding(dp(14), dp(6), dp(14), dp(6))
        ThemeRecolor.setBackground(sw, host, if (on) R.drawable.pill_on else R.drawable.pill_off)
        sw.setTextColor(if (on) 0xFFFFFFFF.toInt() else ThemeColors.color(host, R.color.text_secondary))
    }

    // ---------- 焦点通知权限 ----------

    /**
     * 权限状态行。满足时右灰字「已允许」，不满足时品牌色提示并可直接点击去开。
     * 焦点通知权限只能在系统里开，所以这一行本身就是入口。
     */
    private fun statusRow(label: String, ok: Boolean, badText: String,
                          click: View.OnClickListener?): LinearLayout {
        val row = item(label, if (ok) "已允许" else badText, click)
        val v = row.getChildAt(1) as? TextView
        if (!ok) v?.setTextColor(ThemeColors.resolve(host, R.color.brand))
        return row
    }

    /** 请求普通通知权限（Android 13+）。结果回到 [onReturned] 里续上。 */
    private fun askNotifyPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        try {
            host.requestPermissions(arrayOf(Api36.PERM_NOTIFICATIONS), REQ_NOTIFY)
        } catch (t: Throwable) {
            ConfirmDialog.alert(host, "无法弹出授权窗口",
                    "请到「系统设置 → 应用 → 掌上唐师 → 通知」里手动允许通知")
            Api36.openNotificationSettings(host, host.packageName)
        }
    }

    /**
     * 焦点通知（实况通知 / 超级岛）权限的引导。
     * 它不是运行时权限 —— `protectionLevel` 是 `normal|appop`，运行时申请根本弹不出框，
     * 只能把用户送到系统的应用通知设置页里手动打开。
     */
    private fun guidePromoted() {
        ConfirmDialog.show(host, "还要单独开「焦点通知」",
                "焦点通知需在系统设置里单独打开。\n\n" +
                        "在通知设置页打开「实况通知」「流体云」或「焦点通知」，返回即生效。",
                "稍后", "去开启") {
            if (!Api36.openNotificationSettings(host, host.packageName)) {
                ConfirmDialog.alert(host, "打不开系统设置",
                        "请手动进入「设置 → 应用 → 掌上唐师 → 通知」，打开实况通知 / 焦点通知")
            }
        }
    }

    private fun toastAlarmHint() {
        Toast.makeText(host, "未允许精确闹钟，提醒可能晚几分钟", Toast.LENGTH_LONG).show()
    }

    private fun switchItem(label: String, on: Boolean, cb: SwitchChange): LinearLayout {
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(8))

        val l = TextView(host)
        l.text = label
        l.setTextSize(14f)
        l.setTextColor(ThemeColors.color(host, R.color.text_primary))
        row.addView(l, LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val state = booleanArrayOf(on)
        val sw = TextView(host)
        paintSwitch(sw, on)
        sw.setOnClickListener {
            state[0] = !state[0]
            paintSwitch(sw, state[0])
            cb.onChanged(sw, state[0])
        }
        row.addView(sw)
        return row
    }

    private fun btn(s: String, primary: Boolean): TextView {
        val v = TextView(host)
        v.text = s
        v.setTextSize(14f)
        v.typeface = Typeface.DEFAULT_BOLD
        v.gravity = Gravity.CENTER
        ThemeRecolor.setBackground(v, host, if (primary) R.drawable.btn_primary else R.drawable.btn_outline)
        v.setTextColor(if (primary) 0xFFFFFFFF.toInt() else ThemeColors.resolve(host, R.color.brand))
        return v
    }

    private fun versionName(): String {
        return try {
            host.packageManager.getPackageInfo(host.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            "—"
        }
    }

    /** 打开更新弹层；查到的结果回写到「检查更新」这一行的右侧文字。 */
    private fun openUpdate() {
        UpdateSheet.show(host) { text, hot ->
            updateLabel = text
            updateHot = hot
            paintUpdateLabel()
        }
    }

    private fun paintUpdateLabel() {
        val v = updateValue ?: return
        v.text = updateLabel ?: "检查是否有新版本"
        v.setTextColor(if (updateHot) ThemeColors.resolve(host, R.color.brand) else ThemeColors.color(host, R.color.text_tertiary))
    }

    private fun ago(ts: Long): String {
        val min = (System.currentTimeMillis() - ts) / 60000
        if (min < 1) return "刚刚"
        if (min < 60) return min.toString() + " 分钟前"
        val h = min / 60
        if (h < 24) return h.toString() + " 小时前"
        return (h / 24).toString() + " 天前"
    }

    private fun dp(v: Int): Int {
        return Math.round(v * resources.displayMetrics.density)
    }

    companion object {
        private const val GITHUB_HOME = "https://github.com/Chanmingfei/"
        private const val GITEE_HOME = "https://gitee.com/mingfei123/"
        private const val REPO_GITHUB = "https://github.com/Chanmingfei/zstangshi"
        private const val REPO_GITEE = "https://gitee.com/mingfei123/zstangshi"

        /** 通知运行时权限请求码（Android 13+） */
        private const val REQ_NOTIFY = 9001

        private fun indexOf(arr: Array<String>, v: String): Int {
            for (i in arr.indices) {
                if (arr[i] == v) return i
            }
            return 0
        }
    }
}
