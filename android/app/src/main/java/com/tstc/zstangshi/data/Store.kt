package com.tstc.zstangshi.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import com.tstc.zstangshi.widget.TodayWidget
import org.json.JSONObject

/**
 * 课表与设置的本地存储（SharedPreferences + JSON）。
 *
 * 设计要点（沿用旧版踩过的坑）：
 *   - 按学期分 key（`tt_2026-2027-1`），换学期不互相覆盖；
 *   - 只推进先写本地、再动 UI：教务抓回来的第一件事落盘，进程被杀也不丢；
 *   - 读的时候如果当前学期没有，就回退到「最近更新的一份」——这样冷启动
 *     即使不知道当前学期是哪个，也能直接进课表，不需要登录；
 *   - 开学日期（startDate）跟课表存在一起，不依赖内置校历。
 */
class Store(c: Context) {

    private val app: Context = c.applicationContext
    private val sp: SharedPreferences = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------- 课表 ----------

    fun saveTimetable(t: Timetable?) {
        if (t?.semester == null) return
        // 空 semester id 会写进 tt_ 这个 key，并让「当前课表」指针指向空——补一个兜底 id
        if (t.semester.id.isEmpty()) {
            t.semester.id = "custom_" + System.currentTimeMillis()
            if (t.semester.name.isEmpty()) t.semester.name = "我的课表"
        }
        try {
            val json = t.toJson().toString()
            sp.edit()
                .putString(keyOf(t.semester.id), json)
                .putString(KEY_ACTIVE, t.semester.id)
                .putString(KEY_START + t.semester.id, t.semester.startDate)
                .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                .apply()
        } catch (ignored: Exception) {
        }
        notifyWidget()
    }

    /**
     * 课表/作息一有改动就立刻重画桌面小组件（4×2 与 2×2 一起）。
     * 所有写入口都收口在这里，编辑、删除、切换学期、导入、改作息后
     * 行和「后面还有 N 节课」都同时刷新，不用等下一个整分钟。
     * 小组件刷新失败绝不能影响保存主流程，所以整体吞掉异常。
     */
    private fun notifyWidget() {
        try {
            TodayWidget.refreshAll(app)
        } catch (_: Throwable) {
        }
    }

    /**
     * 当前课表：只要 active 指向的那份读得出来就返回它（哪怕还是空课表 ——
     * 新建的自定义课表就是空的，不能因为没课就偷偷换回别的课表）；
     * active 没记录 / 读不出来时才回退到「最近更新的一份」。
     */
    fun loadTimetable(): Timetable? {
        val active = sp.getString(KEY_ACTIVE, "")
        val t = read(active)
        if (t != null) return t
        return loadLatest()
    }

    fun loadTimetable(semesterId: String?): Timetable? = read(semesterId)

    private fun read(semesterId: String?): Timetable? {
        if (semesterId.isNullOrEmpty()) return null
        val json = sp.getString(keyOf(semesterId), null) ?: return null
        return try {
            val t = Timetable.fromJson(JSONObject(json))
            val start = sp.getString(KEY_START + semesterId, "") ?: ""
            if (start.isNotEmpty()) t.semester.startDate = start
            t
        } catch (e: Exception) {
            null
        }
    }

    /** 所有存过的学期 id（按 key 排序，方便做学期切换）。 */
    fun semesters(): MutableList<String> {
        val out = ArrayList<String>()
        for (key in sp.all.keys) {
            if (key.startsWith(KEY_PREFIX)) {
                out.add(key.substring(KEY_PREFIX.length))
            }
        }
        out.sort()
        out.reverse()
        return out
    }

    /** 最近更新的一份（跨学期兜底：冷启动不知道当前学期时用它）。 */
    fun loadLatest(): Timetable? {
        var best: Timetable? = null
        var bestId: String? = null
        for (id in semesters()) {
            val t = read(id)
            if (t == null || t.courses.isEmpty()) continue
            if (best == null || (bestId != null && id > bestId)) {
                best = t
                bestId = id
            }
        }
        return best
    }

    fun hasLocal(): Boolean {
        val t = loadTimetable()
        return t != null && t.courses.isNotEmpty()
    }

    /** 切「当前学期」但不改数据（只挪 active 指针）。 */
    fun setActiveSemester(semesterId: String?) {
        if (semesterId.isNullOrEmpty()) return
        sp.edit().putString(KEY_ACTIVE, semesterId).apply()
        notifyWidget()
    }

    /**
     * 保存课表但不抢「当前课表」指针（同步到用户选中的那份时用）。
     * @param markSync 是否同时记一次「上次同步时间」；改名 / 改开学日期这类本地编辑传 false。
     */
    @JvmOverloads
    fun saveTimetableKeepActive(t: Timetable?, markSync: Boolean = true) {
        if (t?.semester == null) return
        // 同上：空 id 兜底，避免写到 tt_ 这个 key
        if (t.semester.id.isEmpty()) {
            t.semester.id = "custom_" + System.currentTimeMillis()
            if (t.semester.name.isEmpty()) t.semester.name = "我的课表"
        }
        try {
            val e = sp.edit()
                .putString(keyOf(t.semester.id), t.toJson().toString())
                .putString(KEY_START + t.semester.id, t.semester.startDate)
            if (markSync) e.putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            e.apply()
        } catch (ignored: Exception) {
        }
        notifyWidget()
    }

    /** 所有本地课表（含教务同步来的和自建的），按 id 倒序。 */
    fun timetableList(): MutableList<Timetable> {
        val out = ArrayList<Timetable>()
        for (id in semesters()) {
            val t = read(id) ?: continue
            out.add(t)
        }
        return out
    }

    /** 新建一份本地课表；id 用时间戳保证不和教务学期撞。 */
    fun createTimetable(name: String, startDate: String, totalWeeks: Int): Timetable {
        val t = Timetable()
        t.semester.id = "custom_" + System.currentTimeMillis()
        t.semester.name = name.ifEmpty { "我的课表" }
        t.semester.startDate = startDate
        t.semester.totalWeeks = Math.max(1, Math.min(30, totalWeeks))
        t.semester.startDateTouched = startDate.isNotEmpty()
        saveTimetable(t)
        return t
    }

    fun duplicateTimetable(id: String?, newName: String): Timetable? {
        val src = read(id) ?: return null
        val t = Timetable.fromJson(src.toJson().toString())
        t.semester.id = "custom_" + System.currentTimeMillis()
        t.semester.name = newName.ifEmpty { src.semester.name + " 副本" }
        // 复制出来的是独立的自定义课表：开学日期按原样保留，不再让校历覆盖
        t.semester.startDateTouched = true
        saveTimetable(t)
        return t
    }

    fun renameTimetable(id: String?, name: String) {
        val t = read(id) ?: return
        t.semester.name = name
        saveTimetableKeepActive(t, false)
    }

    /** 修改课表名称 / 第一周周一 / 教学周数（不改 active 指针与课程）。 */
    fun updateTimetableInfo(id: String?, name: String, startDate: String, totalWeeks: Int): Boolean {
        val t = read(id) ?: return false
        if (name.isNotEmpty()) t.semester.name = name
        t.semester.startDate = startDate
        t.semester.totalWeeks = Math.max(1, Math.min(30, totalWeeks))
        t.semester.startDateTouched = true
        saveTimetableKeepActive(t, false)
        return true
    }

    /** 删除一份本地课表（允许删到一份不剩：课表页回到空态，用户可重新新建或同步）。 */
    fun deleteTimetable(id: String?): Boolean {
        if (id.isNullOrEmpty()) return false
        if (timetableList().none { it.semester.id == id }) return false
        val rest = timetableList().filter { it.semester.id != id }
        val e = sp.edit().remove(keyOf(id)).remove(KEY_START + id)
        if (activeSemester() == id) {
            val next = rest.firstOrNull()?.semester?.id ?: ""
            if (next.isEmpty()) e.remove(KEY_ACTIVE) else e.putString(KEY_ACTIVE, next)
        }
        e.apply()
        notifyWidget()
        return true
    }

    /** 用户手动改开学日期（记为手动改过，校历自动校正不再覆盖）。 */
    fun updateStartDate(id: String?, ymd: String?): Boolean {
        val t = read(id) ?: return false
        t.semester.startDate = ymd ?: ""
        t.semester.startDateTouched = true
        saveTimetableKeepActive(t, false)
        return true
    }

    /** 只改当前课表的教学周数（不动名称、开学日期与课程）。 */
    fun setTotalWeeks(id: String?, weeks: Int): Boolean {
        val t = read(id) ?: return false
        t.semester.totalWeeks = Math.max(1, Math.min(30, weeks))
        saveTimetableKeepActive(t, false)
        return true
    }

    fun activeSemester(): String = sp.getString(KEY_ACTIVE, "") ?: ""

    fun setStartDate(semesterId: String?, ymd: String?) {
        if (semesterId.isNullOrEmpty()) return
        sp.edit().putString(KEY_START + semesterId, ymd ?: "").apply()
        val t = read(semesterId)
        if (t != null) {
            t.semester.startDate = ymd ?: ""
            saveTimetable(t)
        }
    }

    fun startDate(semesterId: String?): String =
        sp.getString(KEY_START + (semesterId ?: ""), "") ?: ""

    fun lastSync(): Long = sp.getLong(KEY_LAST_SYNC, 0)

    // ---------- 设置 ----------

    fun sectionCount(): Int = sp.getInt(KEY_SECTION_COUNT, ScheduleSettings.DEFAULT_SECTION_COUNT)

    fun setSectionCount(n: Int) {
        val tmp = ScheduleSettings.createDefault()
        tmp.setSectionCount(n)
        sp.edit().putInt(KEY_SECTION_COUNT, tmp.sectionCount()).apply()
    }

    fun firstStart(): String =
        sp.getString(KEY_FIRST_START, ScheduleSettings.DEFAULT_FIRST_CLASS_START)
            ?: ScheduleSettings.DEFAULT_FIRST_CLASS_START

    fun setFirstStart(hm: String?) {
        sp.edit().putString(KEY_FIRST_START, hm).apply()
    }

    /** 完整作息配置（含每节时长/课间），没保存过时回落到旧的两个字段。 */
    fun saveSchedule(s: ScheduleSettings?) {
        if (s == null) return
        try {
            sp.edit().putString(KEY_SCHEDULE, s.toJson().toString())
                .putString(KEY_FIRST_START, s.firstClassStart)
                .putInt(KEY_SECTION_COUNT, s.sectionCount())
                .apply()
        } catch (ignored: Exception) {
        }
        notifyWidget()
    }

    fun scheduleJson(): String = sp.getString(KEY_SCHEDULE, "") ?: ""

    fun schedule(): ScheduleSettings {
        val json = scheduleJson()
        if (json.isNotEmpty()) {
            try {
                val s = ScheduleSettings.fromJson(json)
                s.ensureCovers(ScheduleSettings.maxSectionUsed(loadTimetable()))
                return s
            } catch (ignored: Exception) {
            }
        }
        val s = ScheduleSettings.createDefault()
        s.firstClassStart = firstStart()
        s.setSectionCount(sectionCount())
        s.ensureCovers(s.sectionCount())
        return s
    }

    fun nightMode(): Boolean = sp.getBoolean(KEY_NIGHT, false)

    fun setNightMode(on: Boolean) {
        sp.edit().putBoolean(KEY_NIGHT, on).apply()
    }

    // ---------- 外观（浅色 / 深色 / 跟随系统） ----------

    /** 是否要看深色那套资源：明确选深色 → 深；明确选浅色 → 浅；跟随系统 → 看系统 uiMode。 */
    fun darkNow(): Boolean = com.tstc.zstangshi.ui.ThemeRuntime.isNight(app)

    fun themeMode(): Int {
        if (!sp.contains(KEY_THEME)) {
            // 老版本只有一个「深色模式」开关，升级上来按它落位，不跳变
            return if (sp.getBoolean(KEY_NIGHT, false)) THEME_DARK else THEME_SYSTEM
        }
        return sp.getInt(KEY_THEME, THEME_SYSTEM)
    }

    fun setThemeMode(mode: Int) {
        val m = if (mode == THEME_LIGHT || mode == THEME_DARK) mode else THEME_SYSTEM
        sp.edit().putInt(KEY_THEME, m)
            .putBoolean(KEY_NIGHT, m == THEME_DARK)
            .apply()
        com.tstc.zstangshi.ui.ThemeRuntime.setModeFromStore(m)
    }

    /** 主题配色 key（见 ui/ThemeColors.kt），未设置时是默认晴空蓝。 */
    fun themeColor(): String = sp.getString(KEY_THEME_COLOR, "sky_blue") ?: "sky_blue"

    fun setThemeColor(key: String) {
        sp.edit().putString(KEY_THEME_COLOR, key).apply()
        com.tstc.zstangshi.ui.ThemeRuntime.setPaletteFromStore(key)
    }

    // ---------- 跟随壁纸取色（记忆上次从壁纸提取的品牌色） ----------

    fun wallpaperLight(): Int = sp.getInt(KEY_WP_LIGHT, 0xFF0062CC.toInt())

    fun wallpaperDark(): Int = sp.getInt(KEY_WP_DARK, 0xFF2E86E8.toInt())

    fun saveWallpaperColors(light: Int, dark: Int) {
        sp.edit().putInt(KEY_WP_LIGHT, light).putInt(KEY_WP_DARK, dark).apply()
    }

    // ---------- 新成绩提醒 ----------

    /** 「出新成绩时通知我」开关（默认开）。 */
    fun gradeNotifyOn(): Boolean = sp.getBoolean(KEY_GRADE_NOTIFY, true)

    fun setGradeNotifyOn(on: Boolean) {
        sp.edit().putBoolean(KEY_GRADE_NOTIFY, on).apply()
    }

    /** 上次核对时已见过的成绩签名（每行「课名|分数」，换行分隔）。 */
    fun gradeSeenSig(): String = sp.getString(KEY_GRADE_SEEN, "") ?: ""

    fun saveGradeSeenSig(sig: String) {
        sp.edit().putString(KEY_GRADE_SEEN, sig).apply()
    }

    /** 上次成绩核对时间（节流用，避免每次进 App 都多打两个教务接口）。 */
    fun gradeCheckedAt(): Long = sp.getLong(KEY_GRADE_CHECKED_AT, 0L)

    fun setGradeCheckedAt(ts: Long) {
        sp.edit().putLong(KEY_GRADE_CHECKED_AT, ts).apply()
    }

    // ---------- 登录信息 ----------

    fun user(): String = sp.getString(KEY_LOGIN_USER, "") ?: ""

    fun pass(): String = sp.getString(KEY_LOGIN_PASS, "") ?: ""

    fun saveLogin(user: String?, pass: String?) {
        sp.edit().putString(KEY_LOGIN_USER, user).putString(KEY_LOGIN_PASS, pass).apply()
    }

    /** 只记学号不记密码（「记住密码」没勾时用），下次打开登录页只预填学号。 */
    fun saveUser(user: String?) {
        sp.edit().putString(KEY_LOGIN_USER, user).remove(KEY_LOGIN_PASS).apply()
    }

    fun clearLogin() {
        sp.edit().remove(KEY_LOGIN_USER).remove(KEY_LOGIN_PASS)
            .remove(KEY_STUDENT_NAME).remove(KEY_NAME_OWNER).apply()
    }

    /**
     * 教务个人信息页抓到的姓名。姓名绑定学号存取：
     * 换了账号旧姓名一律视为不存在，界面回退显示学号，登录时再重新抓。
     */
    fun studentName(owner: String?): String {
        val n = sp.getString(KEY_STUDENT_NAME, "") ?: ""
        return if (owner != null && owner == (sp.getString(KEY_NAME_OWNER, "") ?: "")) n else ""
    }

    fun setStudentName(name: String?, owner: String?) {
        if (name == null || name.trim().isEmpty()) return
        sp.edit().putString(KEY_STUDENT_NAME, name.trim())
            .putString(KEY_NAME_OWNER, owner ?: "").apply()
    }

    /**
     * 最近一次教务登录成功的时间。功能页用它判断「本次登录会话抓过没有」：
     * 快照时间早于登录时间 = 这个会话还没抓过，进页面时补一次，之后只认下拉刷新。
     */
    fun loginAt(): Long = sp.getLong(KEY_LOGIN_AT, 0L)

    fun setLoginAt(t: Long) {
        sp.edit().putLong(KEY_LOGIN_AT, t).apply()
    }

    /**
     * 上次真正连得上的教务协议（"http" / "https"）。
     * 校外移动数据下 443 常常直接超时，每次都从 https 试会白等一轮超时。
     */
    fun originScheme(): String = sp.getString(KEY_ORIGIN, "") ?: ""

    fun setOriginScheme(scheme: String?) {
        if (scheme == null) return
        sp.edit().putString(KEY_ORIGIN, scheme).apply()
    }

    /** 记住密码（勾了才会把密码落盘）。 */
    fun rememberPwd(): Boolean = sp.getBoolean(KEY_REMEMBER, pass().isNotEmpty())

    fun setRememberPwd(on: Boolean) {
        sp.edit().putBoolean(KEY_REMEMBER, on).apply()
    }

    /** 自动登录：冷启动直接进加载页，登录成功后跳主界面。 */
    fun autoLogin(): Boolean = sp.getBoolean(KEY_AUTO_LOGIN, false)

    fun setAutoLogin(on: Boolean) {
        sp.edit().putBoolean(KEY_AUTO_LOGIN, on).apply()
    }

    // ---------- 学工系统（记住账号密码，进学工页自动填充并登录） ----------

    fun xuegongUser(): String = sp.getString(KEY_XG_USER, "") ?: ""

    fun xuegongPass(): String = sp.getString(KEY_XG_PASS, "") ?: ""

    /** 「记住密码」开关：打开且账号密码齐全时才会自动填充 / 登录。 */
    fun xuegongRemember(): Boolean = sp.getBoolean(KEY_XG_REMEMBER, false)

    /**
     * 用户是否在首次弹窗里点过「拒绝且不再询问」。
     * 置位后进学工页不再弹首次设置框，直到用户在「我的 → 学工系统设置」里手动开启 / 更新。
     */
    fun xuegongDenied(): Boolean = sp.getBoolean(KEY_XG_DENIED, false)

    /** 保存学工账号密码：同时打开记住密码，并清掉「不再询问」。 */
    fun saveXuegong(user: String?, pass: String?) {
        sp.edit()
            .putString(KEY_XG_USER, user ?: "")
            .putString(KEY_XG_PASS, pass ?: "")
            .putBoolean(KEY_XG_REMEMBER, true)
            .putBoolean(KEY_XG_DENIED, false)
            .apply()
    }

    fun setXuegongRemember(on: Boolean) {
        sp.edit().putBoolean(KEY_XG_REMEMBER, on).apply()
    }

    fun setXuegongDenied(on: Boolean) {
        sp.edit().putBoolean(KEY_XG_DENIED, on).apply()
    }

    /** 关闭记住密码时把已存的学工密码一起清掉，不留在本地。 */
    fun clearXuegongPass() {
        sp.edit().remove(KEY_XG_PASS).apply()
    }

    fun xuegongAutoLogin(): Boolean {
        return xuegongRemember() && xuegongUser().isNotEmpty() && xuegongPass().isNotEmpty()
    }

    // ---------- 完美校园（校园卡余额 / 消费流水 / 支付宝校园码） ----------

    /** 已保存的完美校园登录会话（session/3DES key/设备号/手机号）。 */
    fun wanxiaoSession(): String = sp.getString(KEY_WX_SESSION, "") ?: ""
    fun wanxiaoKey(): String = sp.getString(KEY_WX_KEY, "") ?: ""
    fun wanxiaoDevice(): String = sp.getString(KEY_WX_DEVICE, "") ?: ""
    fun wanxiaoMobile(): String = sp.getString(KEY_WX_MOBILE, "") ?: ""
    /** 设备号：首装生成一次、之后不变（与约澡方案一致）；解绑不清除。 */
    fun wanxiaoDeviceId(): String = sp.getString(KEY_WX_DEV_ID, "") ?: ""
    fun saveWanxiaoDeviceId(id: String) {
        sp.edit().putString(KEY_WX_DEV_ID, id).commit()
    }
    /**
     * 是否已真正登录完美校园。
     * 注意：获取验证码时也会把 session/key/device 存下来（提交验证码必须用同一个会话），
     * 此时还没有登录。必须再用「已绑定标志」或已拉取过资料（姓名非空）来区分，
     * 否则发完码一旦页面重建会被误判为已登录，去刷新接口失败后把验证码会话清掉。
     */
    fun wanxiaoLoggedIn(): Boolean {
        if (wanxiaoSession().isEmpty() || wanxiaoKey().isEmpty() ||
            wanxiaoDevice().isEmpty()) return false
        // 只认登录成功时置位的 wx_bound；不能拿“已有资料”当登录态，发码阶段也可能残留旧资料
        return sp.getBoolean(KEY_WX_BOUND, false)
    }

    /** 验证码登录成功，标记为已绑定。 */
    fun markWanxiaoBound() {
        sp.edit().putBoolean(KEY_WX_BOUND, true).apply()
    }

    fun saveWanxiaoSession(session: String, key: String, device: String, mobile: String) {
        sp.edit()
            .putString(KEY_WX_SESSION, session)
            .putString(KEY_WX_KEY, key)
            .putString(KEY_WX_DEVICE, device)
            .putString(KEY_WX_MOBILE, mobile)
            .commit()
    }

    /** 一卡通客户号（登录返回 ecardCustomerid）与学校客户码（customId），约澡接口用。 */
    fun wanxiaoCustomerId(): String = sp.getString(KEY_WX_CUST_ID, "") ?: ""
    fun wanxiaoCustomerCode(): String = sp.getString(KEY_WX_CUST_CODE, "") ?: ""
    fun saveWanxiaoCardIds(customerId: String, customerCode: String) {
        if (customerId.isEmpty() && customerCode.isEmpty()) return
        val e = sp.edit()
        if (customerId.isNotEmpty()) e.putString(KEY_WX_CUST_ID, customerId)
        if (customerCode.isNotEmpty()) e.putString(KEY_WX_CUST_CODE, customerCode)
        e.apply()
    }

    fun wanxiaoName(): String = sp.getString(KEY_WX_NAME, "") ?: ""
    fun wanxiaoStudentNo(): String = sp.getString(KEY_WX_NO, "") ?: ""
    fun wanxiaoSchool(): String = sp.getString(KEY_WX_SCHOOL, "") ?: ""
    fun wanxiaoCardNo(): String = sp.getString(KEY_WX_CARD, "") ?: ""
    fun wanxiaoBalance(): Double = sp.getFloat(KEY_WX_BALANCE, -1f).toDouble()
    fun wanxiaoSubsidy(): Double = sp.getFloat(KEY_WX_SUBSIDY, -1f).toDouble()

    fun saveWanxiaoProfile(name: String, studentNo: String, school: String,
                           cardNo: String, balance: Double, subsidy: Double) {
        val e = sp.edit()
            .putString(KEY_WX_NAME, name)
            .putString(KEY_WX_NO, studentNo)
            .putString(KEY_WX_SCHOOL, school)
            .putString(KEY_WX_CARD, cardNo)
        if (balance >= 0) e.putFloat(KEY_WX_BALANCE, balance.toFloat())
        if (subsidy >= 0) e.putFloat(KEY_WX_SUBSIDY, subsidy.toFloat())
        e.apply()
    }

    /**
     * 校园卡消费流水本地快照（JSON 字符串），进页先显示缓存再联网刷新。
     * [month] 为空 = 近一个月（默认视图）；"yyyy-MM" = 指定自然月的历史流水，按月分别缓存。
     */
    fun wanxiaoTrades(month: String = ""): String =
        sp.getString(tradesKey(month), "") ?: ""
    fun wanxiaoTradesAt(month: String = ""): Long =
        sp.getLong(tradesKey(month) + "_at", 0L)
    fun saveWanxiaoTrades(json: String, month: String = "") {
        val k = tradesKey(month)
        sp.edit().putString(k, json)
            .putLong(k + "_at", System.currentTimeMillis()).apply()
    }
    private fun tradesKey(month: String): String =
        if (month.isEmpty()) KEY_WX_TRADES else KEY_WX_TRADES + "_" + month

    fun clearWanxiao() {
        val e = sp.edit()
            .remove(KEY_WX_SESSION).remove(KEY_WX_KEY).remove(KEY_WX_DEVICE)
            .remove(KEY_WX_MOBILE).remove(KEY_WX_NAME).remove(KEY_WX_NO)
            .remove(KEY_WX_SCHOOL).remove(KEY_WX_CARD)
            .remove(KEY_WX_BALANCE).remove(KEY_WX_SUBSIDY)
            .remove(KEY_WX_CUST_ID).remove(KEY_WX_CUST_CODE)
            .remove(KEY_WX_BOUND)
        for (k in sp.all.keys) {
            if (k == KEY_WX_TRADES || k.startsWith(KEY_WX_TRADES + "_")) e.remove(k)
        }
        e.apply()
    }

    /** 清课表（保留登录与设置）。 */
    fun clearTimetable() {
        val e = sp.edit()
        for (id in semesters()) e.remove(keyOf(id))
        e.remove(KEY_ACTIVE).apply()
    }

    // ---------- 教务功能页缓存（成绩 / 绩点 / 选课） ----------

    /**
     * 进页先显示本地快照，不联网；只有下拉刷新或第一次没快照才去教务取数。
     * 这样「单次页面只加载一次」，返回、重进、切页都不会重复打接口。
     */
    fun saveFeature(type: String, json: String?) {
        sp.edit().putString("feature_$type", json)
            .putLong("feature_${type}_at", System.currentTimeMillis()).apply()
    }

    fun feature(type: String): String = sp.getString("feature_$type", "") ?: ""

    fun featureAt(type: String): Long = sp.getLong("feature_${type}_at", 0L)

    // ---------- 用户协议 / 隐私政策同意状态 ----------

    /** 是否已同意当前版本的《用户协议》与《隐私政策》（同意过一次后不再弹窗）。 */
    fun legalAccepted(): Boolean = sp.getInt(KEY_LEGAL_ACCEPT, 0) >= LEGAL_VERSION

    fun acceptLegal() {
        sp.edit().putInt(KEY_LEGAL_ACCEPT, LEGAL_VERSION).apply()
    }

    companion object {
        /** 协议版本：修改协议正文并需要重新征得同意时 +1。 */
        const val LEGAL_VERSION = 1

        private const val FILE = "zsts"
        private const val KEY_PREFIX = "tt_"
        private const val KEY_ACTIVE = "active_semester"
        private const val KEY_START = "startDate_"
        private const val KEY_LOGIN_USER = "login_user"
        private const val KEY_LOGIN_PASS = "login_pass"
        private const val KEY_STUDENT_NAME = "student_name"
        private const val KEY_NAME_OWNER = "student_name_owner"
        private const val KEY_LOGIN_AT = "login_at"
        private const val KEY_ORIGIN = "origin_scheme"
        private const val KEY_REMEMBER = "remember_pwd"
        private const val KEY_AUTO_LOGIN = "auto_login"
        private const val KEY_WP_LIGHT = "wallpaper_light"
        private const val KEY_WP_DARK = "wallpaper_dark"
        private const val KEY_GRADE_NOTIFY = "grade_notify"
        private const val KEY_GRADE_SEEN = "grade_seen_sig"
        private const val KEY_GRADE_CHECKED_AT = "grade_checked_at"
        private const val KEY_XG_USER = "xg_user"
        private const val KEY_XG_PASS = "xg_pass"
        private const val KEY_XG_REMEMBER = "xg_remember"
        private const val KEY_XG_DENIED = "xg_denied"
        private const val KEY_WX_SESSION = "wx_session"
        private const val KEY_WX_KEY = "wx_key"
        private const val KEY_WX_DEVICE = "wx_device"
        private const val KEY_WX_MOBILE = "wx_mobile"
        private const val KEY_WX_NAME = "wx_name"
        private const val KEY_WX_NO = "wx_no"
        private const val KEY_WX_SCHOOL = "wx_school"
        private const val KEY_WX_CARD = "wx_card"
        private const val KEY_WX_BALANCE = "wx_balance"
        private const val KEY_WX_SUBSIDY = "wx_subsidy"
        private const val KEY_WX_TRADES = "wx_trades"
        private const val KEY_WX_TRADES_AT = "wx_trades_at"
        private const val KEY_WX_BOUND = "wx_bound"
        private const val KEY_WX_DEV_ID = "wx_dev_id"
        private const val KEY_WX_CUST_ID = "wx_cust_id"
        private const val KEY_WX_CUST_CODE = "wx_cust_code"
        private const val KEY_SECTION_COUNT = "section_count"
        private const val KEY_FIRST_START = "first_start"
        private const val KEY_SCHEDULE = "schedule_json"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LEGAL_ACCEPT = "legal_accept_ver"

        const val THEME_LIGHT = 0
        const val THEME_DARK = 1
        const val THEME_SYSTEM = 2

        private fun keyOf(semesterId: String?): String = KEY_PREFIX + (semesterId ?: "")
    }
}
