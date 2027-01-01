package com.tstc.zstangshi.coui

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.BottomSheet
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.BuildConfig
import com.tstc.zstangshi.data.Dates
import com.tstc.zstangshi.data.DemoSeeder
import com.tstc.zstangshi.data.ScheduleSettings
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.Timetable
import com.tstc.zstangshi.data.WeekRange
import com.tstc.zstangshi.data.TimetableMerge
import com.tstc.zstangshi.data.WeekMath
import com.tstc.zstangshi.jw.JwApi
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.ui.PageSlide

/**
 * COUI 版「班级课表」（推荐课表）页 —— 三级：筛选 → 班级列表 → 周课表。
 *
 * 数据口径沿用旧版 FeatureActivity 的 T_RECOMMEND：
 *  - JwApi.recommendContext() 拉学年/学期 + 年级/院系/专业/班级四级字典
 *  - JwApi.recommendQuery(picked) 按条件查班级列表
 *  - JwApi.recommendKb(index) 拉某个班的课表 JSON → JwglxtFetcher.parse 成 Timetable
 *
 * 课表级直接复用主页课表的 [TimetableBoard]（周次条 + 网格 + 选周弹层 + 课程详情 + 回到本周）。
 */
class CouiRecommendActivity : ComponentActivity() {
    private var slide: PageSlide? = null

    /** 页面内当前层级（0/1/2），由 Composable 同步过来。 */
    var currentLevel: Int = 0

    /** 页面自己实现的「退一级」（由 Composable 注入）。 */
    var backOneLevel: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        setContent {
            CouiZstsTheme(state) {
                CouiHost { CouiRecommendScreen(onBack = { closePage() }) }
            }
        }
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        s.enter()
        s.attachBack()
        // 返回分级：筛选(0) → 班级列表(1) → 课表(2)。
        // 2/1 级时把返回手势拦下来交给页面自己退一级，只有第 0 级才真的退出页面。
        s.backInterceptor = { currentLevel > 0 }
        s.backAction = { backOneLevel?.invoke() }
    }

    override fun onResume() {
        super.onResume()
        JwSession.runPending()
    }

    override fun onDestroy() {
        slide?.detachBack()
        slide = null
        super.onDestroy()
    }

    private fun currentScheme(state: CouiAppState): CouiColorScheme {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(state.paletteKey), state.isDark(night))
    }

    private fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    companion object {
        @JvmStatic
        fun open(host: Activity) {
            host.startActivity(Intent(host, CouiRecommendActivity::class.java))
        }
    }
}

/**
 * 班级课表页控制器：拉筛选字典、查班级、拉课表。
 * 三个状态用 level 表示：0=筛选，1=班级列表，2=课表。
 */
internal class CouiRecommendController(
    private val store: Store,
    private val activity: Activity? = null,
) {
    var level by mutableStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var needLogin by mutableStateOf(false)

    /** 筛选字典（来自 recommendContext） */
    var ctx by mutableStateOf<JwApi.Data?>(null)
    var xnmPicked by mutableStateOf(0)
    var xqmPicked by mutableStateOf(0)

    /** 四级级联当前选中项（0=年级 1=院系 2=专业 3=班级） */
    var picked by mutableStateOf(intArrayOf(0, 0, 0, 0))

    /** 级联选项（每级 id/name 两组） */
    var options by mutableStateOf<List<Array<Array<String>>>>(emptyList())

    /** 班级列表 */
    var list by mutableStateOf<JwApi.Data?>(null)

    /** 课表 */
    var kb by mutableStateOf<JwApi.Data?>(null)
    var timetable by mutableStateOf<Timetable?>(null)
    var week by mutableStateOf(1)
    var totalWeeks by mutableStateOf(20)
    var loadingKb by mutableStateOf(false)

    /** 级联选择弹窗：当前编辑哪一级 + 是否显示 */
    var pickGroup by mutableStateOf(0)
    var sheetVisible by mutableStateOf(false)

    /** 本次查看推荐课表所用的学年码 / 学期码（导入新课时用来定学期，老版同口径）。 */
    var kbXnm: String = ""
    var kbXqm: String = ""

    private val api = JwApi(store)
    private var disposed = false

    // 会话门禁状态（与成绩 / 选课 / 自主选课页的 CouiJwFeatureController 同一口径）：
    // 后台自动登录中轮询等待；未登录交给 JwSession.request，登录成功返回后自动续跑挂起操作。
    private val main = Handler(Looper.getMainLooper())
    private val loginPoll = Runnable { pollLogin() }
    private var awaitingLogin = false
    private var pendingAction: (() -> Unit)? = null

    fun dispose() {
        disposed = true
        main.removeCallbacks(loginPoll)
    }

    /**
     * 教务会话门禁：已就绪直接执行；开了自动登录就在当前加载/刷新流程里后台登录并轮询等待
     * （不再跳登录页）；未开启自动登录才交给 JwSession.request 手动登录。
     */
    private fun gateSession(action: () -> Unit) {
        if (disposed) return
        if (JwSession.isReady()) {
            action()
            return
        }
        val act = activity
        if (act != null && JwSession.ensureAutoLogin(act.applicationContext, store)) {
            pendingAction = action
            main.removeCallbacks(loginPoll)
            main.postDelayed(loginPoll, 150L)
            return
        }
        if (act == null) {
            loading = false
            loadingKb = false
            needLogin = true
            error = "登录教务后才能查看班级课表"
            return
        }
        if (JwSession.isLoggingIn()) {
            // 后台自动登录进行中：静默轮询等待，登录结束后继续
            pendingAction = action
            main.removeCallbacks(loginPoll)
            main.postDelayed(loginPoll, 150L)
            return
        }
        awaitingLogin = true
        JwSession.request(act, Runnable {
            awaitingLogin = false
            if (!disposed) action()
        })
    }

    private fun pollLogin() {
        if (disposed) return
        if (JwSession.isReady()) {
            val a = pendingAction
            pendingAction = null
            a?.invoke()
        } else if (JwSession.isLoggingIn()) {
            main.postDelayed(loginPoll, 150L)
        } else {
            pendingAction = null
            loading = false
            loadingKb = false
            needLogin = true
            error = JwSession.message.takeIf { it.isNotEmpty() } ?: "登录教务后才能查看班级课表"
        }
    }

    /** 从登录页返回 / 页面回到前台时衔接会话：放弃登录给提示，登录成功后自动继续。 */
    fun onResume() {
        if (disposed) return
        if (awaitingLogin) {
            awaitingLogin = false
            if (!JwSession.isReady() && !JwSession.isLoggingIn() && ctx == null) {
                loading = false
                loadingKb = false
                needLogin = true
                error = "登录教务后才能查看班级课表"
            }
        }
        // 从「我的」登录回来后：之前停在登录提示且现在会话已就绪，自动继续读取
        if (JwSession.isReady() && ctx == null && !loading && needLogin && !awaitingLogin) {
            loadContext()
        }
    }

    /** 线程内先重新登录教务（刷新过期会话 / 校验账密），与其它教务二级页一致；成功返回 null。 */
    private fun reloginError(): String? {
        val u = store.user()
        val p = store.pass()
        if (u.isEmpty() || p.isEmpty()) return "还没有登录教务，请先到「我的」登录"
        if (!api.login(u, p)) return api.loginMessage().ifEmpty { "登录教务失败" }
        return null
    }

    /** 会话半路失效时的强制重登（跳过免探测窗口，清会话后重新登录）。 */
    private fun forceRelogin(): Boolean {
        val u = store.user()
        val p = store.pass()
        if (u.isEmpty() || p.isEmpty()) return false
        return try {
            val c = com.tstc.zstangshi.jw.JwClient(store)
            c.clearSession()
            c.login(u, p, true).ok
        } catch (e: Exception) {
            false
        }
    }

    /** 进页：拉筛选字典。会话未就绪先走门禁，请求前重新登录教务刷新会话。 */
    fun loadContext() {
        if (loading || disposed) return
        if (BuildConfig.DEMO_MODE) {
            if (ctx == null) {
                val res = DemoSeeder.recommendContext()
                ctx = res
                xnmPicked = res.xnmIndex.coerceIn(0, (res.xnmNames.size - 1).coerceAtLeast(0))
                xqmPicked = res.xqmIndex.coerceIn(0, (res.xqmNames.size - 1).coerceAtLeast(0))
                picked = intArrayOf(0, 0, 0, 0)
                options = (0..3).map { g ->
                    arrayOf(
                        res.filterIds.getOrNull(g) ?: arrayOf(""),
                        res.filterNames.getOrNull(g) ?: arrayOf("全部"),
                    )
                }
            }
            return
        }
        loading = true
        error = null
        needLogin = false
        gateSession {
            Thread({
                var err = reloginError()
                var res: JwApi.Data? = null
                if (err == null) {
                    res = try {
                        api.recommendContext()
                    } catch (e: Exception) {
                        android.util.Log.e("ZSTS-JW", "推荐课表字典失败", e)
                        null
                    }
                    // 会话半路失效兜底（同 JwApi.gpa() 的 relogin）：强制重登后重试一次
                    if ((res == null || !res.ok) && forceRelogin()) {
                        res = try {
                            api.recommendContext()
                        } catch (e: Exception) {
                            android.util.Log.e("ZSTS-JW", "推荐课表字典重试失败", e)
                            null
                        }
                    }
                }
                if (disposed) return@Thread
                main.post {
                    if (disposed) return@post
                    loading = false
                    if (res != null && res.ok) {
                        ctx = res
                        xnmPicked = res.xnmIndex.coerceIn(0, (res.xnmNames.size - 1).coerceAtLeast(0))
                        xqmPicked = res.xqmIndex.coerceIn(0, (res.xqmNames.size - 1).coerceAtLeast(0))
                        picked = intArrayOf(0, 0, 0, 0)
                        options = (0..3).map { g ->
                            arrayOf(
                                res.filterIds.getOrNull(g) ?: arrayOf(""),
                                res.filterNames.getOrNull(g) ?: arrayOf("全部"),
                            )
                        }
                    } else {
                        val e = err.orEmpty()
                        needLogin = e.contains("登录")
                        error = e.ifEmpty { res?.message?.ifEmpty { "读取筛选条件失败" } ?: "读取筛选条件失败" }
                    }
                }
            }, "coui-rec-ctx").start()
        }
    }

    /** 选了一级后刷新下一级选项。 */
    fun refreshOptions(group: Int) {
        if (BuildConfig.DEMO_MODE || ctx == null) return
        Thread({
            try {
                val o = api.recommendOptions(picked, group)
                if (disposed) return@Thread
                val cur = options.toMutableList()
                while (cur.size <= group) cur.add(arrayOf(arrayOf(""), arrayOf("全部")))
                cur[group] = o
                options = cur
            } catch (ignored: Exception) {
            }
        }, "coui-rec-opt").start()
    }

    /** 点查询：按当前条件查班级。 */
    fun query() {
        if (loading || disposed) return
        loading = true
        error = null
        needLogin = false
        val p = picked
        val xnm = ctx?.xnmIds?.getOrNull(xnmPicked) ?: ""
        val xqm = ctx?.xqmIds?.getOrNull(xqmPicked) ?: ""
        // 记下本次查询的学年学期（导入新课时用来定学期 id）
        kbXnm = xnm
        kbXqm = xqm
        if (BuildConfig.DEMO_MODE) {
            loading = false
            error = null
            list = DemoSeeder.recommendList()
            level = 1
            return
        }
        gateSession {
            Thread({
                var err = reloginError()
                val res = if (err == null) try {
                    api.recommendQuery(p, xnm, xqm)
                } catch (e: Exception) {
                    android.util.Log.e("ZSTS-JW", "推荐课表查询失败", e)
                    null
                } else null
                if (disposed) return@Thread
                main.post {
                    if (disposed) return@post
                    loading = false
                    if (res != null && res.ok) {
                        if (res.kbJson.isNotEmpty()) {
                            // 只命中一个班：直接把课表带回来了
                            kb = res
                            timetable = parseKb(res.kbJson)
                            level = 2
                            week = 1
                            totalWeeks = timetable?.semester?.totalWeeks?.takeIf { it > 0 } ?: 20
                        } else {
                            list = res
                            level = 1
                        }
                    } else {
                        val e = err.orEmpty()
                        needLogin = e.contains("登录")
                        error = e.ifEmpty { res?.message?.ifEmpty { "没有符合条件的班级" } ?: "没有符合条件的班级" }
                    }
                }
            }, "coui-rec-query").start()
        }
    }

    /** 点班级：拉该班课表。 */
    fun pickClass(pos: Int) {
        if (loadingKb || disposed) return
        if (BuildConfig.DEMO_MODE) {
            loadingKb = false
            error = null
            kb = JwApi.Data().apply { ok = true }
            timetable = DemoSeeder.recommendTimetable()
            level = 2
            week = 1
            totalWeeks = 20
            return
        }
        loadingKb = true
        error = null
        needLogin = false
        gateSession {
            Thread({
                var err = reloginError()
                val res = if (err == null) try {
                    api.recommendKb(pos)
                } catch (e: Exception) {
                    android.util.Log.e("ZSTS-JW", "班级课表失败", e)
                    null
                } else null
                if (disposed) return@Thread
                main.post {
                    if (disposed) return@post
                    loadingKb = false
                    if (res != null && res.ok) {
                        kb = res
                        timetable = parseKb(res.kbJson)
                        level = 2
                        week = 1
                        totalWeeks = timetable?.semester?.totalWeeks?.takeIf { it > 0 } ?: 20
                    } else {
                        val e = err.orEmpty()
                        needLogin = e.contains("登录")
                        error = e.ifEmpty { res?.message?.ifEmpty { "班级课表读取失败" } ?: "班级课表读取失败" }
                    }
                }
            }, "coui-rec-kb").start()
        }
    }

    private fun parseKb(json: String): Timetable? {
        if (json.isEmpty()) return null
        return try {
            val parsed = com.tstc.zstangshi.data.JwglxtFetcher.parse(json)
            // 班级没排课：kbList 存在但 0 条（或全是实践/未排时间课程）→ 仍算解析成功，
            // 给一个空 Timetable，页面显示「暂无课程」而不是「解析失败」。
            val structurallyValid = parsed.rawRecords > 0 || !parsed.warnings.contains("响应中没有 kbList")
            if (parsed.ok() || structurallyValid) {
                val t = parsed.timetable
                // 推荐课表周次写法杂：解析失败的兜底成「全周」，否则画不出来
                val total = t.semester.totalWeeks.takeIf { it > 0 } ?: 20
                for (c in t.courses) {
                    for (s in c.sessions) {
                        if (s.weeks.isNotEmpty()) continue
                        for (w in 1..total) s.weeks.add(w)
                        if (s.weeksRaw.isEmpty()) s.weeksRaw = "全周"
                    }
                }
                // 其他课程（没排时间的：毕业论文 / 第二课堂 / 经典背诵…）：从 qtkcgsList 变成 dayOfWeek=0 的课程，
                // 网格画不出来，TimetableBoard 会用「未排时间课程」卡片列出来。
                runCatching {
                    val qt = org.json.JSONObject(json).optJSONArray("qtkcgsList")
                    if (qt != null) {
                        for (i in 0 until qt.length()) {
                            val raw = qt.optString(i, "").trim()
                            if (raw.isEmpty()) continue
                            // 格式举例：毕业论文●张启惠(共15周)/1-15周、形势与政策（八）★李新洛(共4周)/3-6周
                            // 也有不带分隔符、名/师/周次连写的条目，统一按结构拆：
                            //   教师 + (共N周) + / + 周次范围 —— 以「(共N周)」为锚点，教师是它前面那段，课程名是再前面那段。
                            var name = raw
                            var teacher = ""
                            var weeksRaw = ""
                            val slash = raw.lastIndexOf('/')
                            if (slash >= 0) weeksRaw = raw.substring(slash + 1).trim()
                            val beforeSlash = if (slash >= 0) raw.substring(0, slash) else raw
                            val weeksRe = Regex("[（(]\\s*共\\s*\\d+\\s*周\\s*[)）]")
                            val wm = weeksRe.find(beforeSlash)
                            if (wm != null) {
                                val cut = wm.range.first
                                val headPart = beforeSlash.substring(0, cut).trim()
                                // 前面可能还有分隔符（● / ★ / ○ 实验 / ◆ 讨论 …），有就按最后一个分隔符切出教师
                                val sepIdx = headPart.indexOfLast { it in "●★○◆◇☆※" }
                                if (sepIdx >= 0) {
                                    name = headPart.substring(0, sepIdx).trim()
                                    teacher = headPart.substring(sepIdx + 1).trim()
                                } else {
                                    // 没分隔符：教师名是 headPart 末尾几个字（中文姓名 2~4 字）
                                    // 用「名里一般没有空格」的规律：从末尾切 3 个字当教师
                                    val tLen = when {
                                        headPart.length > 4 -> 3
                                        headPart.length > 2 -> 2
                                        else -> 0
                                    }
                                    if (tLen > 0) {
                                        name = headPart.substring(0, headPart.length - tLen).trim()
                                        teacher = headPart.substring(headPart.length - tLen).trim()
                                    } else {
                                        name = headPart
                                    }
                                }
                            }
                            if (name.isEmpty()) continue
                            val course = Timetable.Course()
                            course.key = "qtk_" + name + "_" + teacher
                            course.name = name
                            course.teacher = teacher
                            course.source = Timetable.SOURCE_JWGLXT
                            course.colorIndex = Math.abs(course.key.hashCode()) % 8
                            val ses = Timetable.Session()
                            ses.dayOfWeek = 0  // 未排时间
                            ses.weeksRaw = weeksRaw
                            val w = WeekRange.parse(weeksRaw)
                            ses.weeks.addAll(w.weeks)
                            if (ses.weeks.isEmpty()) for (wk in 1..total) ses.weeks.add(wk)
                            course.sessions.add(ses)
                            t.courses.add(course)
                        }
                    }
                }
                t
            } else null
        } catch (e: Exception) {
            android.util.Log.e("ZSTS-JW", "推荐课表解析失败", e)
            null
        }
    }

    /**
     * 课表起始周一：教务给的优先。推荐课表解析出来的 Timetable 不带学期信息，
     * 兜底依次取「我的」本地已同步课表的起始日（同校同学期口径一致）→ 官方校历
     * → 今天所在周周一。与老版 FeatureActivity.kbStartDate() 完全一致。
     */
    fun startDate(): String {
        val t = timetable ?: return WeekMath.normalizeToMonday(WeekMath.todayDateLabel())
        if (Dates.valid(t.semester.startDate)) return t.semester.startDate
        val local = store.loadTimetable()
        if (local != null && Dates.valid(local.semester.startDate)) {
            return local.semester.startDate
        }
        val term = com.tstc.zstangshi.data.AcademicCalendar.termFor(WeekMath.todayDateLabel())
        if (term != null && Dates.valid(term.classStart)) {
            return WeekMath.normalizeToMonday(term.classStart)
        }
        return WeekMath.normalizeToMonday(WeekMath.todayDateLabel())
    }

    /** 教务「本周」的规范值（学期外由 WeekMath 夹到 1 / 总周数）。 */
    fun currentWeek(): Int {
        if (timetable == null) return 1
        return Math.max(1, Math.min(totalWeeks, WeekMath.currentWeek(startDate(), totalWeeks)))
    }
}

@Composable
private fun CouiRecommendScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val host = ctx as? Activity
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val store = remember { Store(ctx.applicationContext) }
    val controller = remember(host, store) { CouiRecommendController(store, host) }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    LaunchedEffect(Unit) {
        if (controller.ctx == null) controller.loadContext()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        controller.onResume()
        JwSession.runPending()
    }

    // 把页面层级 / 退一级动作同步给 Activity，供系统返回手势用
    val recommendAct = host as? CouiRecommendActivity
    SideEffect {
        recommendAct?.currentLevel = controller.level
        recommendAct?.backOneLevel = {
            when (controller.level) {
                2 -> controller.level = 1
                1 -> controller.level = 0
            }
        }
    }

    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = { scrollState.maxValue > 0 })
    val overscroll = rememberCouiOverscrollEffect()
    val backdrop = rememberCouiBackdrop()
    val fabRenderer: CouiFloatingRenderer? =
        if (Build.VERSION.SDK_INT >= 34) rememberCouiRoundFabRenderer() else null

    // 标题随层级变化
    val title = when (controller.level) {
        2 -> controller.kb?.headline?.ifEmpty { "班级课表" } ?: "班级课表"
        else -> "班级课表"
    }

    // 返回：2 → 1 → 0 → 退出（系统返回 / 手势 / 顶栏箭头统一走这里）
    fun goBack() {
        when (controller.level) {
            2 -> controller.level = 1
            1 -> controller.level = 0
            else -> onBack()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize()
            .then(if (controller.level == 2) Modifier else Modifier.nestedScroll(behavior.nestedScrollConnection)),
        containerColor = scheme.background,
        topBar = {
            if (controller.level == 2) {
                // 课表级：顶栏保持收起态，把整个屏幕让给课表控件（与主页课表观感一致）
                TopAppBar(
                    title = {
                        BasicText(
                            text = title,
                            style = LocalCouiTextStyle.current,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        TopAppBarButton(onClick = { goBack() }) {
                            Icon(imageVector = CouiIcons.Filled.Back, contentDescription = "返回")
                        }
                    },
                    actions = {
                        TopAppBarButton(
                            onClick = { controller.level = 0 },
                            text = true,
                        ) { Text(text = "重新筛选", kind = CouiTextKind.Button) }
                    },
                    dark = dark,
                )
            } else {
                LargeTopAppBar(
                    title = {
                        BasicText(
                            text = title,
                            style = LocalCouiTextStyle.current,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        TopAppBarButton(onClick = { goBack() }) {
                            Icon(imageVector = CouiIcons.Filled.Back, contentDescription = "返回")
                        }
                    },
                    scrollBehavior = behavior,
                    dark = dark,
                )
            }
        },
    ) { innerPadding ->
        val contentPadding = remember(behavior.state, innerPadding, density) {
            behavior.state.contentPadding(innerPadding, density)
        }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        if (controller.level == 2) {
            // ── 第 3 级：周课表（整页，复用主页课表的 TimetableBoard）──
            val data = controller.kb
            val t = controller.timetable
            if (t == null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(contentPadding),
                ) {
                    RecommendStateGroup(
                        message = "课表解析失败",
                        summary = "教务返回的课表格式无法识别",
                        actionText = "重新筛选",
                        onAction = { controller.level = 0 },
                    )
                }
                return@Scaffold
            }
            val schedule = remember(t) {
                ScheduleSettings().also { it.ensureCovers(ScheduleSettings.maxSectionUsed(t)) }
            }
            // 起始日 / 本周：走老版 kbStartDate() 的兜底链路（本地课表 → 校历 → 今天）
            val startDate = controller.startDate()
            val total = t.semester.totalWeeks.takeIf { it > 0 } ?: 20
            val curWeek = remember(t, startDate, total) { controller.currentWeek() }
            // 导入弹窗状态：null = 未弹
            var importMode by remember { mutableStateOf<Int?>(null) }

            // 与主页课表同一套结构：正文在 couiBackdrop 源节点内，悬浮按钮在源节点外（避免自采样白块）
            Box(Modifier.fillMaxSize().padding(contentPadding)) {
                Box(Modifier.matchParentSize().couiBackdrop(backdrop)) {
                    Box(Modifier.fillMaxSize().background(scheme.background)) {
                        Column(Modifier.fillMaxSize()) {
                            TimetableBoard(
                                timetable = t,
                                schedule = schedule,
                                week = controller.week,
                                totalWeeks = total,
                                currentWeek = curWeek,
                                onWeekChange = { controller.week = it },
                                backdrop = backdrop,
                                fabRenderer = fabRenderer,
                                topPad = 0.dp,
                                bottomPad = navBottom,
                                showFab = false,
                                showUnscheduled = true,
                                title = {
                                    Text(
                                        text = data?.headline?.ifEmpty { "班级课表" } ?: "班级课表",
                                        kind = CouiTextKind.ItemTitle,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                },
                                // 原「＋」「⋯」的位置换成导入按钮（班级课表不提供加课 / 课表管理）
                                headerActions = {
                                    if (t.courses.isNotEmpty()) {
                                        HeaderIconButton(
                                            icon = CouiIcons.Filled.Add,
                                            description = "导入到我的课表",
                                            onClick = { importMode = 0 },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
                // 课表「回到本周」悬浮按钮：翻到非当前周才显示，放在 couiBackdrop 源节点外
                val showTodayFab = t.courses.isNotEmpty() && controller.week != curWeek
                if (showTodayFab) {
                    val fabModifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = navBottom + 12.dp)
                    if (fabRenderer != null) {
                        CouiRoundFab(
                            modifier = fabModifier,
                            backdrop = backdrop,
                            renderer = fabRenderer,
                            label = "本",
                            onClick = { controller.week = curWeek },
                        )
                    } else {
                        Button(
                            modifier = fabModifier,
                            onClick = { controller.week = curWeek },
                            backdrop = backdrop,
                            dark = dark,
                            style = CouiButtonStyle.Primary,
                        ) {
                            Text(text = "本周", kind = CouiTextKind.Button)
                        }
                    }
                }
            }
            // ── 导入弹窗：与「我的」页同步课表弹窗同款（覆盖导入 / 合并导入）──
            val mode = importMode
            if (mode != null) {
                val cur = store.loadTimetable()
                val targetName = cur?.semester?.name?.takeIf { it.isNotEmpty() }
                    ?: t.semester.name.takeIf { it.isNotEmpty() } ?: "当前课表"
                SingleChoiceDialog(
                    visible = true,
                    title = "同步到：$targetName",
                    items = remember {
                        listOf(
                            CouiSingleChoiceItem(0, "覆盖导入"),
                            CouiSingleChoiceItem(1, "合并导入"),
                        )
                    },
                    selectedValue = null,
                    onItemSelected = { m ->
                        importMode = null
                        doImport(ctx, store, controller, t, m)
                    },
                    onDismissRequest = { importMode = null },
                    message = "覆盖导入：清空当前课表，只留教务课程\n合并导入：保留本地课程，与教务课重合的合并、不重合的并列",
                    dark = dark,
                    colors = CouiDialogDefaults.colors(dark),
                    themeTint = Color.Transparent,
                )
            }
            return@Scaffold
        }

        if (controller.level == 1 && controller.list != null) {
            // 班级列表：用 LazyColumn（130 个班时 Column 太长了，滚动后点击会失效）
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .consumeWindowInsets(innerPadding),
                // 底部留白走 contentPadding，不用 modifier padding（否则最后一项会被裁掉）
                contentPadding = PaddingValues(bottom = 24.dp + navBottom),
            ) {
                recommendListLevel(controller, muted, scheme.card)
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(scrollState, overscrollEffect = overscroll)
                .padding(contentPadding)
                .consumeWindowInsets(innerPadding)
                .padding(bottom = 24.dp + navBottom),
        ) {
            if (controller.loading && controller.ctx == null) {
                RecommendStateGroup("正在读取筛选条件…", null, null, null)
                return@Column
            }
            when (controller.level) {
                0 -> FilterLevel(controller)
                else -> {}
            }
        }
    }

    // ── 错误提示：弹窗，不占整页；只保留「知道了」──
    val err = controller.error
    if (err != null) {
        CouiZstsDialog(
            visible = true,
            title = err,
            message = if (controller.needLogin) "先到「我的」登录教务" else "换个筛选条件再试，或稍后重试",
            onDismissRequest = { controller.error = null },
            confirmAction = com.itos.coui.dialog.CouiDialogAction(text = "知道了", onClick = {
                controller.error = null
                // 关掉弹窗后如果还没拿到筛选字典，重新拉一次（否则页面会空着）
                if (controller.ctx == null) controller.loadContext()
            }),
            dismissAction = null,
        )
    }
}

// ──────────────────────────── 第 1 级：筛选 ────────────────────────────

@Composable
private fun FilterLevel(c: CouiRecommendController) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    val data = c.ctx ?: return

    // 学年 / 学期：滚轮弹窗
    Group(title = "学期") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TermPicker(
                label = "学年",
                options = data.xnmNames,
                picked = c.xnmPicked,
                onPick = { c.xnmPicked = it },
                modifier = Modifier.weight(1f),
            )
            TermPicker(
                label = "学期",
                options = data.xqmNames,
                picked = c.xqmPicked,
                onPick = { c.xqmPicked = it },
                modifier = Modifier.weight(1f),
            )
        }
    }

    // 四级级联：滚轮弹窗
    Group(title = "筛选条件") {
        for (g in 0..3) {
            if (g > 0) Divider()
            val opt = c.options.getOrNull(g) ?: continue
            val names = opt[1]
            val idx = c.picked.getOrNull(g) ?: 0
            Item(
                title = { Text(text = data.filterLabels.getOrNull(g) ?: "", kind = CouiTextKind.ItemTitle) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = names.getOrNull(idx.coerceIn(0, (names.size - 1).coerceAtLeast(0)))
                                ?: "全部",
                            kind = CouiTextKind.ItemValue,
                            color = muted,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
                    }
                },
                onClick = {
                    // 点哪一级：弹滚轮，选完刷新下一级
                    c.pickGroup = g
                    c.sheetVisible = true
                },
            )
        }
    }

    // 查询按钮：不再套圆角卡片，独立居中、宽度合适
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            modifier = Modifier.width(220.dp),
            text = if (c.loading) "正在查询…" else "查询课表",
            onClick = { c.query() },
            style = CouiButtonStyle.Primary,
            enabled = !c.loading,
        )
    }

    // ── 级联选择滚轮弹窗 ──
    if (c.sheetVisible) {
        val g = c.pickGroup
        val opt = c.options.getOrNull(g)
        val names = opt?.get(1) ?: arrayOf("全部")
        val cur = c.picked.getOrNull(g)?.coerceIn(0, (names.size - 1).coerceAtLeast(0)) ?: 0
        var draft by remember(g, names) { mutableStateOf(cur) }
        CouiWheelDialog(
            visible = true,
            title = data.filterLabels.getOrNull(g) ?: "选择",
            options = names,
            selected = draft,
            onSelect = { idx ->
                val newPicked = c.picked.copyOf()
                newPicked[g] = idx.coerceIn(0, (names.size - 1).coerceAtLeast(0))
                // 下级全部重置为 0
                for (k in g + 1..3) newPicked[k] = 0
                c.picked = newPicked
                c.sheetVisible = false
                if (g < 3) c.refreshOptions(g + 1)
            },
            onDismiss = { c.sheetVisible = false },
        )
    }
}

@Composable
private fun TermPicker(
    label: String,
    options: Array<String>,
    picked: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(text = label, kind = CouiTextKind.GroupFooter, color = muted)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.outlineVariant)
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = options.getOrNull(picked) ?: "",
                kind = CouiTextKind.ItemValue,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
        }
    }
    if (open) {
        var draft by remember(picked, options) {
            mutableStateOf(picked.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
        }
        CouiWheelDialog(
            visible = true,
            title = label,
            options = options,
            selected = draft,
            onSelect = { idx ->
                onPick(idx.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

/** COUI 滚轮选择弹窗：半屏面板 + WheelPicker（与「课表管理 → 新建课表」同款）。 */
@Composable
private fun CouiWheelDialog(
    visible: Boolean,
    title: String,
    options: Array<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    if (options.isEmpty()) return
    val start = selected.coerceIn(0, options.size - 1)
    var draft by remember(start, options.size) { mutableStateOf(start) }
    // BottomSheet 的 visible 需要 MutableState<Boolean>：用 remember 包一层，保持受控
    val visibleState = remember { mutableStateOf(visible) }
    visibleState.value = visible
    BottomSheet(
        visible = visibleState,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        leadingButton = CouiSheetButton(
            label = "取消",
            onClick = onDismiss,
            modifier = Modifier.widthIn(max = 104.dp),
        ),
        titleContent = {
            Text(text = title, kind = CouiTextKind.SheetTitle, color = scheme.onSurface)
        },
        trailingButton = CouiSheetButton(
            label = "确定",
            onClick = { onSelect(draft) },
            modifier = Modifier.widthIn(max = 104.dp),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp)
                        .couiPickerSelectionLines(scheme.outlineVariant)
                        .padding(vertical = CouiPickerDefaults.padding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelPicker(
                        modifier = Modifier.fillMaxWidth(),
                        value = draft,
                        onValueChange = { draft = it },
                        valueRange = options.indices,
                        label = title,
                        dark = dark,
                        wrap = false,
                        formatter = { options.getOrElse(it) { "" } },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ──────────────────────────── 第 2 级：班级列表 ────────────────────────────

private fun LazyListScope.recommendListLevel(c: CouiRecommendController, muted: Color, cardColor: Color) {
    val data = c.list ?: return
    val radius = CouiPageDefaults.shape.radius
    item(key = "rec-head") {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.horizontalMargin)
                .padding(top = 10.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(radius))
                .background(cardColor)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = data.headline.ifEmpty { "班级" },
                    kind = CouiTextKind.ItemTitle,
                    color = muted,
                )
                if (data.note.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = data.note,
                        kind = CouiTextKind.GroupFooter,
                        color = muted,
                    )
                }
            }
        }
    }
    itemsIndexed(data.rows) { index, r ->
        val last = index == data.rows.size - 1
        val top = if (index == 0) RoundedCornerShape(topStart = radius, topEnd = radius) else RoundedCornerShape(0.dp)
        val bottom = if (last) RoundedCornerShape(bottomStart = radius, bottomEnd = radius) else RoundedCornerShape(0.dp)
        val itemShape = if (index == 0 && last) RoundedCornerShape(radius) else if (index == 0) top else bottom
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.horizontalMargin)
                .clip(itemShape)
                .background(cardColor),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Item(
                    title = { Text(text = r.title, kind = CouiTextKind.ItemTitle) },
                    summary = if (r.sub.isNotEmpty()) {
                        { Text(text = r.sub, kind = CouiTextKind.ItemSummary, color = muted) }
                    } else null,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.value.isNotEmpty()) {
                                Text(text = r.value, kind = CouiTextKind.ItemValue, color = muted)
                                Spacer(Modifier.width(4.dp))
                            }
                            Icon(imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = muted)
                        }
                    },
                    onClick = { c.pickClass(index) },
                )
                if (!last) {
                    Divider()
                }
            }
        }
    }
}

// ──────────────────────────── 公共小件 ────────────────────────────

@Composable
private fun RecommendStateGroup(
    message: String,
    summary: String?,
    actionText: String?,
    onAction: (() -> Unit)?,
) {
    val scheme = CouiTheme.colorScheme
    Group {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                kind = CouiTextKind.ItemTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!summary.isNullOrEmpty()) {
                Text(
                    text = summary,
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    text = actionText,
                    onClick = onAction,
                    style = CouiButtonStyle.Secondary,
                )
            }
        }
    }
}

/**
 * 推荐课表 → 我的课表。完全对齐老版 FeatureActivity.doImport：
 *  - 本地没有课表：按推荐学期新建一份（学期 id 取推荐课表 id，没有就用 kbXnm/kbXqm 拼；
 *    再没有就用 custom_时间戳），起始日按校历兜底；
 *  - 本地已有课表：直接覆盖 / 合并到本地课表；
 *  - 收尾：刷新今日小组件 + 专注通知 + TimetableMerge.markDirty + Toast。
 */
private fun doImport(
    ctx: android.content.Context,
    store: Store,
    controller: CouiRecommendController,
    fresh: Timetable,
    mode: Int,
) {
    val cur = store.loadTimetable()
    val count: Int
    if (cur == null) {
        val target = Timetable()
        var id = fresh.semester.id
        if (id.isEmpty() && controller.kbXnm.isNotEmpty() && controller.kbXqm.isNotEmpty()) {
            id = com.tstc.zstangshi.data.JwglxtFetcher.buildSemesterId(
                controller.kbXnm, controller.kbXqm,
            )
        }
        if (id.isEmpty()) {
            target.semester.id = "custom_" + System.currentTimeMillis()
            target.semester.name = "推荐课表"
        } else {
            target.semester.id = id
            target.semester.name = if (fresh.semester.name.isNotEmpty())
                fresh.semester.name else termNameForId(id)
        }
        target.semester.totalWeeks = if (fresh.semester.totalWeeks > 0) fresh.semester.totalWeeks else 20
        val term = com.tstc.zstangshi.data.AcademicCalendar.termById(target.semester.id)
            ?: com.tstc.zstangshi.data.AcademicCalendar.termFor(
                com.tstc.zstangshi.data.WeekMath.todayDateLabel(),
            )
        if (term != null && Dates.valid(term.classStart)) {
            target.semester.startDate = WeekMath.normalizeToMonday(term.classStart)
        }
        count = if (mode == 0) TimetableMerge.overwriteCourses(target, fresh)
                else TimetableMerge.mergeCourses(target, fresh)
        store.saveTimetable(target)
    } else {
        count = if (mode == 0) TimetableMerge.overwriteCourses(cur, fresh)
                else TimetableMerge.mergeCourses(cur, fresh)
        store.saveTimetableKeepActive(cur)
    }
    try {
        com.tstc.zstangshi.widget.TodayWidget.refreshAll(ctx)
        com.tstc.zstangshi.notif.FocusController(ctx).reconcile()
    } catch (t: Throwable) {
    }
    TimetableMerge.markDirty()
    android.widget.Toast.makeText(
        ctx,
        if (mode == 0) "已覆盖导入 $count 门课" else "已合并导入，新增 $count 门课",
        android.widget.Toast.LENGTH_SHORT,
    ).show()
}

private fun termNameForId(id: String): String {
    val i = id.lastIndexOf('-')
    if (i <= 0) return id
    return id.substring(0, i) + " 学年第" + id.substring(i + 1) + "学期"
}
