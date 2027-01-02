package com.tstc.zstangshi

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistryOwner
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import com.tstc.zstangshi.bus.BusClient
import com.tstc.zstangshi.bus.BusModels
import com.tstc.zstangshi.bus.BusStore
import com.tstc.zstangshi.bus.TransitCode
import com.tstc.zstangshi.coui.CouiBusStopActivity
import com.tstc.zstangshi.coui.CouiAppState
import com.tstc.zstangshi.coui.CouiBusBackdropAndOverlay
import com.tstc.zstangshi.coui.CouiBusOverlay
import com.tstc.zstangshi.coui.CouiBusScreen
import com.tstc.zstangshi.coui.BusTimetable
import com.tstc.zstangshi.coui.CouiPalettes
import com.tstc.zstangshi.coui.CouiZstsTheme
import com.tstc.zstangshi.coui.BusUi
import com.tstc.zstangshi.coui.couiSchemeFor
import com.tstc.zstangshi.coui.displayLineName
import com.tstc.zstangshi.data.Store

/**
 * 实时公交：取数 / 定位 / 预测轮询都留在 Activity，界面全部交给 [CouiBusScreen]
 * （全 Compose + COUI 标准折叠大标题页，与成绩 / 学分绩点页同一套骨架）。
 */
class BusActivity : BaseActivity(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    @Suppress("LeakingThis")
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: LifecycleRegistry = lifecycleRegistry
    override val savedStateRegistry: androidx.savedstate.SavedStateRegistry = savedStateController.savedStateRegistry

    private lateinit var couiState: CouiAppState
    private var overlay: CouiBusOverlay? = null
    /** 圆角卡片进出场 + 预测性返回（与其它二级页同一套 ui.PageSlide）。 */
    private var slide: com.tstc.zstangshi.ui.PageSlide? = null
    private lateinit var ui: BusUi
    private lateinit var store: BusStore

    private val ticker = Handler(Looper.getMainLooper())
    private var fetching = false
    private var lastTouchAt = 0L
    private var openedAt = System.currentTimeMillis()
    /** 进场卡片动画是否已落位：落位之前网络照发，但回包后的界面提交先排队，避免和动画抢帧。 */
    private var slideSettled = false
    /** 进场动画期间暂存的界面提交（数据回包后不立刻改 ui，等动画结束一次性落到界面）。 */
    private val deferredUi = ArrayDeque<() -> Unit>()

    /** 当前真正画在屏幕上的那些到站行，20 秒一轮只重算这一批。 */
    private val shownEta: MutableSet<BusModels.Arrival> = java.util.LinkedHashSet()
    private var etaCursor = 0
    private var etaRefreshAt = 0L
    /** 防抖：registerEta 一次一屏注册几十条，只排一次 prime。 */
    private val primeQueued = java.util.concurrent.atomic.AtomicBoolean(false)

    private val autoTick: Runnable = Runnable { autoStep() }

    private fun autoStep() {
        quietRefresh()
        ticker.postDelayed(autoTick, AUTO_MS)
    }

    private var mode = MODE_HOME
    private var pageTitle = "实时公交"
    private var cityId = BusClient.DEFAULT_CITY_ID
    private var lat = 0.0
    private var lng = 0.0

    private var stationId = ""
    private var lineId = ""
    private var lineName = ""
    private var direction = 0
    private var targetOrder = 0
    /** 换向后要按站名找回的候车站名（新方向里同一站）。 */
    private var pendingWaitingName = ""
    /** 换向前候车站的 physicalId（单向站按物理站 id 找）。 */
    private var pendingWaitingPhysical = ""
    /** 换向前候车站的坐标（找不到时用它在新方向里找最近站）。 */
    private var pendingWaitingLat = 0.0
    private var pendingWaitingLng = 0.0

    /** 线路详情里的首站发车时刻表；换线路 / 换向就作废。 */
    private var tt: BusModels.Timetable? = null
    private var ttKey = ""
    private var ttAt = 0L
    private var ttLoading = false

    private var showingSearch = false
    private var loading = false
    private var locating = false
    private var lastFixAt = 0L
    private var lastLocateAt = 0L
    private var forceReload = false
    private var nearGen = 0

    private val nearList: MutableList<BusModels.Station> = ArrayList()
    private var nearRing = 0
    private var nearDone = false
    private var nearLoading = false
    private var nearMiss = 0

    private var searchKey = ""
    private val searchAll: MutableList<BusModels.Line> = ArrayList()
    private var searchShown = 0
    private var searchMoreLoading = false
    private var searchMoreDone = false

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        savedStateController.performRestore(saved)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        store = BusStore(this)
        cityId = store.cityId()
        lat = store.lastLat()
        lng = store.lastLng()

        val itt = intent
        mode = itt.getStringExtra(EXTRA_MODE) ?: MODE_HOME
        stationId = safe(itt.getStringExtra(EXTRA_STATION))
        lineId = safe(itt.getStringExtra(EXTRA_LINE))
        lineName = safe(itt.getStringExtra(EXTRA_NAME))
        direction = itt.getIntExtra(EXTRA_DIRECTION, 0)
        targetOrder = itt.getIntExtra(EXTRA_ORDER, 0)
        val c = itt.getStringExtra(EXTRA_CITY)
        if (c != null && c.isNotEmpty()) cityId = c
        if (itt.hasExtra(EXTRA_LAT)) lat = itt.getDoubleExtra(EXTRA_LAT, lat)
        if (itt.hasExtra(EXTRA_LNG)) lng = itt.getDoubleExtra(EXTRA_LNG, lng)

        if (MODE_LINE == mode) pageTitle = displayLineName(lineName)

        couiState = CouiAppState(Store(applicationContext))
        val ov = CouiBusOverlay(this)
        overlay = ov
        val wmBounds = windowManager.currentWindowMetrics.bounds
        ov.windowWidthPx = wmBounds.width()
        ov.windowHeightPx = wmBounds.height()
        ov.onPrepareBackdrop = { captureBackdrop(ov) }

        val u = BusUi()
        u.mode = mode
        u.title = pageTitle
        u.cityName = store.cityName()
        u.hasFix = lat > 0 && lng > 0
        u.source = BusClient.source()
        u.favOn = store.isFavorite(cityId, lineId)
        ui = u
        refreshFavorites()

        val root = android.widget.FrameLayout(this)
        root.setBackgroundColor(couiPageColor())
        root.setViewTreeLifecycleOwner(this)
        root.setViewTreeSavedStateRegistryOwner(this)
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)

        val host = ComposeView(this)
        host.setContent {
            CouiZstsTheme(couiState) {
                CouiBusScreen(act = this, ov = ov, ui = u)
            }
        }
        root.addView(host, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        // 弹窗宿主：1×1 ComposeView，里面用 requiredSize 撑出全窗尺寸的背景源节点
        //（沿用 alpha30 验证过的接法，弹窗才有模糊玻璃材质，且不占页面布局）
        val dialogHost = ComposeView(this)
        dialogHost.setContent {
            CouiZstsTheme(couiState) {
                CouiBusBackdropAndOverlay(ov)
            }
        }
        // 1×1 宿主必须钉在左上（TOP|START）：FrameLayout 默认 gravity=CENTER，
        // 用 ViewGroup.LayoutParams(1,1) 会让它在容器里居中 → 里面的 requiredSize
        // 背景源节点从屏幕中心开始画，弹窗透出来的背景图整体偏移半个屏（「错位」）。
        root.addView(
            dialogHost,
            android.widget.FrameLayout.LayoutParams(1, 1, android.view.Gravity.TOP or android.view.Gravity.START),
        )
        setContentView(root)
        applyWindowInsets()

        // 二级页面的圆角卡片进出场 + 预测性返回手势（与其它二级页同一套）。
        // 没有它的话：进页面是直角硬切、返回时没有跟手滑出，用户会觉得「少了惯用的手感」。
        val sld = com.tstc.zstangshi.ui.PageSlide(this, couiPageColor())
        slide = sld
        sld.attachBack()
        if (MODE_LINE == mode) {
            // 卡片里退一级（车辆列表 / 单车跟随 → 站点卡）先问页面再决定关不关页。
            // 面板层级在 BusUi 里（alpha34 把它搬进了 ui），用活状态读取。
            sld.backInterceptor = { ui.panel != PANEL_STATION }
            sld.backAction = { backOneLevel() }
        } else if (MODE_HOME == mode) {
            // 首页搜索态：返回先收搜索（与成绩页等其它页面一致），不直接退出页面。
            // 一次返回只退一层：先收搜索框，再退搜索结果。
            sld.backInterceptor = { ui.searchExpanded || ui.showingSearch }
            sld.backAction = {
                if (ui.searchExpanded) {
                    ui.searchExpanded = false
                    if (!ui.showingSearch) ui.showingSearch = false
                } else if (ui.showingSearch) {
                    exitSearch()
                }
            }
        }

        openedAt = System.currentTimeMillis()
        lastTouchAt = openedAt
        // 首次请求立刻发出（网络在后台线程，不占主线程帧），但回包后的界面提交会先暂存在
        // deferredUi 里，等 300ms 卡片滑入动画落位再一次性落到界面：
        // 动画期间不抢主线程帧，动画一结束数据就已经在了，总耗时 = max(动画, 网络) 而不是两者相加。
        if (MODE_LINE == mode) {
            ui.lineState = 0
            fetchLine(false, false)
        } else {
            // 首页：先要位置；手里的旧点先铺一屏，新帧回来再静默重铺
            ensureLocation(true)
        }
        // 快捷方式冷启动直达：跳过卡片滑入动画，直接落位并立刻提交已回包的数据
        val onEntered: () -> Unit = {
            slideSettled = true
            if (!isFinishing && !isDestroyed) flushDeferredUi()
        }
        if (intent.getBooleanExtra(com.tstc.zstangshi.coui.EXTRA_SHORTCUT_COLD, false)) {
            sld.enterInstant(onEntered)
        } else {
            sld.enter(onEntered)
        }
    }

    /** 网络回包后的界面提交：动画未落位先排队，落位后统一执行。 */
    private fun commitUi(block: () -> Unit) {
        if (slideSettled) block() else deferredUi.addLast(block)
    }

    private fun flushDeferredUi() {
        while (deferredUi.isNotEmpty()) deferredUi.removeFirst()()
    }

    private fun applyWindowInsets() {
        // 全屏布局：内容延伸到状态栏底下，Compose 的 Scaffold 自己处理内边距
        try {
            val w = window
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
        } catch (_: Throwable) {
            // 鸿蒙兼容层窗口属性缺失时让 Compose 兜底
        }
    }

    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    /** 顶栏返回箭头（UI 层回调）。 */
    fun onNavBack() = closePage()

    /** 顶栏返回 / 系统返回手势的统一入口（与 CouiBusStopActivity 同款）。 */
    private fun closePage() {
        if (isFinishing || isDestroyed) return
        lastTouchAt = System.currentTimeMillis()
        // 搜索态先退搜索，不关页
        if (MODE_HOME == mode && ui.searchExpanded) {
            ui.searchExpanded = false
            if (!ui.showingSearch) ui.showingSearch = false
            return
        }
        if (MODE_HOME == mode && ui.showingSearch) {
            exitSearch()
            return
        }
        // 线路详情：卡片里退一级不关页
        if (MODE_LINE == mode && backOneLevel()) return
        val s = slide
        if (s != null) s.finish() else finish()
    }

    override fun onResume() {
        super.onResume()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        ticker.removeCallbacks(autoTick)
        ticker.postDelayed(autoTick, AUTO_MS)
        onEnter()
    }

    override fun onPause() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        super.onPause()
        ticker.removeCallbacks(autoTick)
    }

    override fun onDestroy() {
        ticker.removeCallbacks(autoTick)
        slide?.detachBack()
        slide = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    /** 回到这一页：首页重新定位（位置变了整套重铺），线路页只静默刷新实时。 */
    private fun onEnter() {
        // 进场动画未落位，或刚进页（首次加载已在 onCreate 发起）：这里不重复拉取
        if (!slideSettled) return
        if (System.currentTimeMillis() - openedAt < 1500) return
        if (MODE_HOME != mode) {
            quietRefresh()
            return
        }
        if (showingSearch) return
        // 从线路详情返回首页时收藏可能变了，进页先刷一次收藏列表
        refreshFavorites()
        ensureLocation(true)
    }

    /** 20 秒一轮的静默刷新：只更新到站 / 车辆位置，不动列表和滚动位置。 */
    private fun quietRefresh() {
        if (isFinishing || isDestroyed || fetching) return
        if (System.currentTimeMillis() - openedAt < 3000) return
        if (System.currentTimeMillis() - lastTouchAt < 2500) return
        if (MODE_LINE == mode) {
            if (ui.detail != null) fetchLine(true, true)
        } else if (MODE_HOME == mode) {
            if (showingSearch) return
            refreshShownEta(ETA_PER_TICK)
            if (System.currentTimeMillis() - lastLocateAt > RELOCATE_EVERY_MS) {
                ensureLocation(true)
            }
        }
    }

    // ──────────────────────────── 到站预测调度 ────────────────────────────

    fun registerEta(a: BusModels.Arrival) {
        shownEta.add(a)
        ui.etaV++
        // Compose 首次组合 / 数据刷新后，到站行是异步注册进来的：
        // 这时如果还没补过预测，就排一次 prime（防抖，避免一屏几十条各触发一次）。
        // 旧 View 版是同步建行 + 同步 prime，不存在这个时序问题。
        if (!a.refreshed && !a.arrived && a.minutes < 0 && primeQueued.compareAndSet(false, true)) {
            ticker.postDelayed({
                primeQueued.set(false)
                if (!isFinishing && !isDestroyed) primeShownEta()
            }, 60L)
        }
    }

    fun unregisterEta(a: BusModels.Arrival) {
        shownEta.remove(a)
    }

    /** 刚铺好一屏站点：立刻把这一屏的到站整体算一遍。 */
    private fun primeShownEta() {
        etaRefreshAt = 0
        etaCursor = 0
        refreshShownEta(ETA_PER_PRIME)
    }

    /**
     * 下滑加载出新站点后：把「还没算过」的那些到站行全部补一遍。
     *
     * 不能只调一次 refreshShownEta —— 它一次只算 limit 条，而 shownEta 里可能
     * 已经压着上百条（翻过好几屏）。只算一批就会出现「同一屏里有的显示
     * 不在运营时间、有的还挂着…」。
     *
     * 每轮 refreshShownEta 内部有 ETA_GAP_MS 节流，这里把节流时间清零，
     * 让它每轮都立刻发。请求本身在后台线程、并发 3 条，不占 UI。
     */
    private fun primePendingEta() {
        if (isFinishing || isDestroyed) return
        val pendingCount = shownEta.count { it.pending && it.orderInLine > 0 }
        if (pendingCount == 0) return
        // 一轮最多 36 条，最多补 6 轮（216 条）—— 翻 8 圈也就这么多
        var rounds = 0
        val runOne = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed || rounds >= 6) return
                rounds++
                etaRefreshAt = 0
                refreshShownEta(ETA_PER_PRIME)
                // 下一轮等后台线程把第一批 pending 清掉再跑
                ticker.postDelayed(this, 1200L)
            }
        }
        ticker.post(runOne)
    }

    /**
     * 首页的静默刷新：把当前显示着的到站行按线路详情同一个口径重算。
     * 每轮只算 limit 条、从上次停下的地方接着轮，一条回来就 bump 一次 etaV。
     */
    private fun refreshShownEta(limit: Int) {
        if (shownEta.isEmpty()) return
        if (lat <= 0 || lng <= 0) {
            for (a in shownEta) a.pending = false
            ui.etaV++
            return
        }
        val now = System.currentTimeMillis()
        if (now - etaRefreshAt < ETA_GAP_MS) return
        etaRefreshAt = now
        val all = ArrayList(shownEta)
        val n = all.size
        val take = Math.min(limit, n)
        val start = etaCursor % n
        val batch = ArrayList<BusModels.Arrival>(take)
        for (i in 0 until take) batch.add(all[(start + i) % n])
        etaCursor = (start + take) % n
        BusClient.refreshEta(cityId, batch, lat, lng, take, true) { _ ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                ui.etaV++
            }
        }
        // 没数据的那几条先把「…」挂出来
        for (a in batch) {
            if (!a.pending) continue
            ui.etaV++
        }
        ui.etaV++
    }

    // ──────────────────────────── 首页数据 ────────────────────────────

    private fun renderHome() {
        val u = ui
        u.noPermission = false
        u.nearError = null
        u.nearEmpty = false
        u.nearList.clear()
        u.nearFooter = ""
        nearList.clear()
        nearRing = 0
        nearDone = false
        nearLoading = false
        nearMiss = 0
        if (lat > 0 && lng > 0) {
            nearGen++
            loading = false
            loadNearby()
        } else {
            u.hasFix = false
        }
    }

    private fun loadNearby() {
        if (loading) return
        loading = true
        val cid = cityId
        val la = lat
        val ln = lng
        nearGen++
        val gen = nearGen
        Thread({
            var list: List<BusModels.Station>? = null
            try {
                list = BusClient.nearby(cid, la, ln, 8)
            } catch (e: Exception) {
                val error = friendly(e)
                runOnUiThread {
                    commitUi {
                    if (gen != nearGen) return@commitUi
                    loading = false
                    if (isFinishing || isDestroyed) return@commitUi
                    ui.pulling = false
                    if (showingSearch) return@commitUi
                    ui.nearError = error
                    }
                }
                return@Thread
            }
            val first: List<BusModels.Station> = list ?: return@Thread
            runOnUiThread {
                commitUi {
                if (gen != nearGen) return@commitUi
                loading = false
                if (isFinishing || isDestroyed) return@commitUi
                ui.pulling = false
                if (showingSearch) return@commitUi
                ui.nearError = null
                ui.nearEmpty = first.isEmpty()
                ui.nearList.clear()
                ui.nearList.addAll(first)
                nearList.clear()
                nearList.addAll(first)
                ui.nearFooter = if (nearDone) "附近站点就这些了" else "继续下滑加载更多"
                primeShownEta()
                }
            }
            // 附近接口只给最近两三站算实时，其余站补一次详情
            val details = BusClient.stationDetails(cid, first, la, ln)
            if (details.isEmpty()) return@Thread
            runOnUiThread {
                commitUi {
                if (gen != nearGen) return@commitUi
                if (isFinishing || isDestroyed) return@commitUi
                if (showingSearch) return@commitUi
                var any = false
                for (s in nearList) {
                    val full = details[s.id]
                    if (full != null) {
                        BusClient.mergeDetail(s, full)
                        any = true
                    }
                }
                if (!any) return@commitUi
                // 合并换了 Arrival 对象：旧的行绑定要一起换掉；
                // 重画之后必须补一次预测 —— 详情里没实时数据的线路是带 pending 的，
                // 不补就一直挂着「…」。对齐 alpha30 BusActivity 里的同一段处理。
                shownEta.clear()
                etaCursor = 0
                ui.etaV++
                // Compose 重组是异步的：等 UI 用新对象重新 registerEta 之后再 prime，
                // 否则 shownEta 还是空的，prime 会直接 return（旧 View 版是同步重建，没这个问题）。
                ticker.postDelayed({ if (!isFinishing && !isDestroyed) primeShownEta() }, 120L)
                }
            }
        }, "bus-nearby").start()
    }

    private fun loadMoreNear() {
        if (showingSearch) return
        if (nearLoading || nearDone || nearList.isEmpty() || lat <= 0 || lng <= 0) return
        nearLoading = true
        nearRing++
        ui.nearFooter = "正在加载更远的站点…"
        val ring = nearRing
        val la = lat
        val ln = lng
        val cid = cityId
        val have: MutableSet<String> = HashSet()
        for (s in nearList) have.add(s.id)
        Thread({
            var more: List<BusModels.Station> = ArrayList()
            try {
                more = BusClient.fartherStations(cid, la, ln, ring, have)
            } catch (ignored: Exception) {
            }
            val data = more
            runOnUiThread {
                nearLoading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                // 先在本地算好新列表再一次性赋值 ——
                // ui.nearList 是 mutableStateListOf，逐个 add 会让 Compose 每加一条
                // 就重组一次整个列表（下滑加载时的卡顿来源）。旧 View 版是一次
                // nearBox.addView 循环后不再通知，没有这个问题。
                val merged = ArrayList<BusModels.Station>(nearList)
                var added = 0
                for (s in data) {
                    if (have.contains(s.id)) continue
                    have.add(s.id)
                    // 按距离插进去，别让后翻出来的近站排到远站后头
                    var at = merged.size
                    for (i in 0 until merged.size) {
                        if (s.distanceMeters < merged[i].distanceMeters) {
                            at = i
                            break
                        }
                    }
                    merged.add(at, s)
                    nearList.add(at, s)
                    added++
                }
                if (added == 0) {
                    nearMiss++
                    if (nearMiss >= 2 || nearRing >= 8) finishNear()
                    else ui.nearFooter = "继续下滑加载更多"
                } else {
                    nearMiss = 0
                    // 一次性提交，只触发一次重组
                    ui.nearList.clear()
                    ui.nearList.addAll(merged)
                    ui.etaV++
                    // 新加载出来的站也要补到站预测 —— 和 alpha30 的
                    // primeShownEtaFrom(before) 同一个目的：新站的 arrival 带 pending，
                    // 不补就一直显示「…」。
                    // 一次 refreshShownEta 只算 limit 条；翻了几屏后 shownEta 可能有
                    // 上百条，只算一批会出现「有的有、有的没有」。这里把新增那批
                    // 全部算完：循环 prime 直到没有 pending 的行为止（每轮有节流，
                    // 用 etaRefreshAt=0 放开，但仍在后台线程批量请求，不会卡 UI）。
                    ticker.postDelayed({
                        if (!isFinishing && !isDestroyed) primePendingEta()
                    }, 120L)
                    if (nearRing >= 8) finishNear()
                    else ui.nearFooter = "继续下滑加载更多"
                }
            }
        }, "bus-more").start()
    }

    private fun finishNear() {
        nearDone = true
        ui.nearFooter = "附近站点就这些了"
    }

    /** 滚到接近底部：搜索页继续放线路，首页继续按距离往外扩站点。 */
    fun maybeLoadMore() {
        if (showingSearch) loadMoreSearch()
        else loadMoreNear()
    }

    // ──────────────────────────── 搜索 ────────────────────────────

    fun doSearch(key: String) {
        if (key.isEmpty()) return
        showingSearch = true
        searchKey = key
        searchAll.clear()
        searchShown = 0
        searchMoreLoading = false
        searchMoreDone = false
        val u = ui
        u.showingSearch = true
        u.searchKey = key
        u.searchError = null
        u.searchLoading = true
        u.searchStations.clear()
        u.searchLines.clear()
        u.searchTruncated = false
        u.searchFooter = ""
        lastTouchAt = System.currentTimeMillis()
        val kw = key
        Thread({
            var hit: BusModels.SearchHit? = null
            var err: String? = null
            try {
                hit = BusClient.search(cityId, kw, lat, lng)
            } catch (e: Exception) {
                err = friendly(e)
            }
            val data = hit
            val error = err
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!showingSearch || kw != searchKey) return@runOnUiThread
                renderSearch(data, error)
            }
        }, "bus-search").start()
    }

    private fun renderSearch(data: BusModels.SearchHit?, error: String?) {
        val u = ui
        u.pulling = false
        u.searchLoading = false
        if (error != null) {
            u.searchError = error
            return
        }
        if (data == null || data.empty()) {
            u.searchError = null
            u.searchStations.clear()
            u.searchLines.clear()
            return
        }
        u.searchStations.clear()
        u.searchStations.addAll(data.stations)
        u.searchStationCount = data.stationCount
        u.searchLineCount = data.lineCount
        u.searchTruncated = data.stationsTruncated()
        searchAll.clear()
        searchAll.addAll(dedupe(data.lines))
        searchMoreDone = !data.linesTruncated()
        appendSearchLines(SEARCH_PAGE)
        updateSearchFooter()
        if (searchShown < SEARCH_PAGE && !searchMoreDone) loadMoreSearch()
    }

    private fun appendSearchLines(count: Int) {
        val end = Math.min(searchAll.size, searchShown + count)
        for (i in searchShown until end) ui.searchLines.add(searchAll[i])
        searchShown = end
    }

    private fun updateSearchFooter() {
        val f = when {
            searchMoreLoading -> "正在加载更多线路…"
            searchShown < searchAll.size -> "继续下滑加载更多"
            !searchMoreDone -> "继续下滑加载更多"
            else -> "已显示全部 " + searchShown + " 条线路"
        }
        ui.searchFooter = f
    }

    private fun loadMoreSearch() {
        if (!showingSearch || searchMoreLoading) return
        if (searchShown < searchAll.size) {
            appendSearchLines(SEARCH_PAGE)
            updateSearchFooter()
            return
        }
        if (searchMoreDone) return
        searchMoreLoading = true
        updateSearchFooter()
        val kw = searchKey
        Thread({
            var more: List<BusModels.Line>? = null
            try {
                more = BusClient.searchMore(cityId, kw, lat, lng)
            } catch (ignored: Exception) {
            }
            val got = more
            runOnUiThread {
                if (isFinishing || isDestroyed || !showingSearch) return@runOnUiThread
                if (kw != searchKey) return@runOnUiThread
                searchMoreLoading = false
                searchMoreDone = true
                if (got != null && got.isNotEmpty()) searchAll.addAll(dedupe(got))
                appendSearchLines(SEARCH_PAGE)
                updateSearchFooter()
            }
        }, "bus-search-more").start()
    }

    /** 上游每条线的正反方向已在上层合并成一行，按 lineNo（没有就用名字）去重。 */
    private fun dedupe(input: List<BusModels.Line>): List<BusModels.Line> {
        val seen: MutableSet<String> = HashSet()
        for (l in searchAll) seen.add(lineKey(l))
        val out = ArrayList<BusModels.Line>()
        for (l in input) {
            if (seen.add(lineKey(l))) out.add(l)
        }
        return out
    }

    fun exitSearch() {
        showingSearch = false
        searchKey = ""
        searchAll.clear()
        searchShown = 0
        ui.showingSearch = false
        // 收起搜索框：SearchBar 的 onExpandedChange 会联动把输入清掉
        ui.searchExpanded = false
        renderHome()
    }

    // ──────────────────────────── 线路详情数据 ────────────────────────────

    private fun fetchLine(silent: Boolean, keepScroll: Boolean) {
        if (fetching) return
        fetching = true
        if (!silent) ui.lineState = 0
        val lid = lineId
        val order = targetOrder
        Thread({
            var d: BusModels.LineDetail? = null
            var err: String? = null
            try {
                d = BusClient.lineDetail(cityId, lid, order, stationId, lat, lng)
            } catch (e: Exception) {
                err = friendly(e)
            }
            val data = d
            val error = err
            runOnUiThread {
                commitUi {
                fetching = false
                if (isFinishing || isDestroyed) return@commitUi
                ui.pulling = false
                if (error != null) {
                    ui.lineState = 2
                    ui.lineError = error
                    return@commitUi
                }
                if (data == null || data.stops.isEmpty()) {
                    ui.lineState = 3
                    return@commitUi
                }
                // 换向回来：按站名 → physicalId → 坐标最近 三级找回候车站，
                // 别让单向站退化成「离我最近」那一站。
                val wantName = pendingWaitingName
                val wantPhys = pendingWaitingPhysical
                val wantLat = pendingWaitingLat
                val wantLng = pendingWaitingLng
                pendingWaitingName = ""
                pendingWaitingPhysical = ""
                pendingWaitingLat = 0.0
                pendingWaitingLng = 0.0
                if (wantName.isNotEmpty() || wantPhys.isNotEmpty() || wantLat != 0.0) {
                    var hit: BusModels.Stop? = null
                    // 1) 同名站
                    if (wantName.isNotEmpty()) {
                        hit = data.stops.firstOrNull { it.name == wantName }
                    }
                    // 2) 同一物理站（physicalId）
                    if (hit == null && wantPhys.isNotEmpty()) {
                        hit = data.stops.firstOrNull { it.physicalId == wantPhys }
                    }
                    // 3) 按坐标找新方向里最近的一站（单向站被删掉的兜底）
                    if (hit == null && wantLat != 0.0 && wantLng != 0.0) {
                        var best = Double.MAX_VALUE
                        for (s in data.stops) {
                            if (s.lat == 0.0 && s.lng == 0.0) continue
                            val m = BusClient.distanceMeters(wantLat, wantLng, s.lat, s.lng)
                            if (m < best) { best = m; hit = s }
                        }
                    }
                    if (hit != null) {
                        data.waitingStopName = hit.name
                        data.waitingOrder = hit.order
                        data.waitingStopId = hit.id
                        // stationId 也换成新方向的站 id：
                        // 否则 20 秒轮询再查一次又会拿旧 id 找不到站、跳回去
                        stationId = hit.id
                        targetOrder = hit.order
                    }
                }
                ui.detail = data
                ui.selectedOrder = data.waitingOrder
                ui.selectedStopId = data.waitingStopId
                // 不重置 panel / followedBusId：与旧版 renderLine 一致 ——
                // 换候车站、20 秒轮询都是「原地换数据」，面板层级和跟随的车要保留，
                // 否则每点一次站点画面就跳回站点卡。
                ui.lineState = 1
                loadTimetable(data)
                }
            }
        }, "bus-line").start()
    }

    /** 拉首站发车时刻表。5 分钟内的不重复拉（它变化慢）。 */
    private fun loadTimetable(d: BusModels.LineDetail) {
        val key = lineId + "#" + d.line.direction
        if (key == ttKey && tt != null) {
            fillTimetableSlot()
            if (System.currentTimeMillis() - ttAt < TT_TTL_MS) return
        }
        if (ttLoading) return
        if (d.line.lineNo.isEmpty() && d.line.name.isEmpty()) return
        ttLoading = true
        val cid = cityId
        val lid = lineId
        val dir = d.line.direction
        val no = d.line.lineNo
        Thread({
            var got: BusModels.Timetable? = null
            try {
                got = BusClient.timetable(cid, lid, dir, no)
            } catch (ignored: Exception) {
            }
            val data = got
            runOnUiThread {
                ttLoading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (data == null || data.empty()) return@runOnUiThread
                val cur = ui.detail
                if (cur != null) {
                    if (cur.line.firstTime.isNotEmpty()) data.firstDep = cur.line.firstTime
                    if (cur.line.lastTime.isNotEmpty()) data.lastDep = cur.line.lastTime
                }
                tt = data
                ttKey = key
                ttAt = System.currentTimeMillis()
                fillTimetableSlot()
            }
        }, "bus-tt").start()
    }

    private fun fillTimetableSlot() {
        val cur = ui.detail
        val ok = tt != null && ttKey == lineId + "#" + (if (cur == null) -1 else cur.line.direction)
        ui.tt = tt
        ui.ttValid = ok
    }

    /** 完整时刻表：COUI 底部面板（今日预测 + 昨日实际）。 */
    fun showTimetableSheet() {
        val t = tt ?: return
        val d = ui.detail
        var head = if (d == null || d.line.name.isEmpty()) displayLineName(t.lineName) else displayLineName(d.line.name)
        if (t.startName.isNotEmpty()) head += " · 首站 " + t.startName
        val bits = ArrayList<String>()
        if (t.firstDep.isNotEmpty() || t.lastDep.isNotEmpty()) {
            bits.add("首班 " + t.firstDep + " · 末班 " + t.lastDep)
        }
        if (t.interval > 0) bits.add("约 " + t.interval + " 分钟一班")
        overlay?.showTimetable(BusTimetable(head, bits.joinToString(" · "), t))
    }

    // ──────────────────────────── 线路详情交互 ────────────────────────────

    /** 点站名：没选中就切换候车站（本页原地换），已选中就问要不要去看站点详情。 */
    fun onStopTap(s: BusModels.Stop) {
        if (isPicked(s)) {
            if (s.physicalId.isEmpty()) {
                overlay?.alert("这一站是附带小站", "已切换到该站候车")
            } else {
                overlay?.confirm(
                    title = "跳转到「" + s.name + "」站点详情？",
                    message = "查看途经线路和到站时间",
                    confirmText = "跳转",
                    dismissText = "留在本页",
                    onConfirm = { openStop(this, s.toStation(), cityId, lat, lng) },
                )
            }
            return
        }
        targetOrder = s.order
        ui.selectedOrder = s.order
        ui.selectedStopId = s.id
        stationId = s.id
        fetchLine(true, true)
    }

    /** 当前候车站是不是这一站。站序可能重复（999 的虚拟站组），优先按 id 认。 */
    fun isPicked(s: BusModels.Stop): Boolean {
        if (ui.selectedStopId.isNotEmpty()) return ui.selectedStopId == s.id
        return s.order == ui.selectedOrder
    }

    /** 换向：反方向线路 id 上游已经给了，本页重新拉一次即可。 */
    fun swapDirection() {
        val d = ui.detail
        if (d == null || !d.reversible()) return
        // 换向也要保住候车站：
        //  1) 新方向有同名站 → 用它；
        //  2) 没有同名站（单向站）→ 用 physicalId 找同一个物理站；
        //  3) 都没有 → 用旧候车站的坐标在新方向里找最近的一个站，
        //     而不是直接退化成「离我最近」（那是用户的位置，不是他正在看的站）。
        pendingWaitingName = d.waitingStopName
        // 找到当前候车站对象，取它的 physicalId / 坐标
        val cur = d.stops.firstOrNull { it.id == d.waitingStopId }
            ?: d.stops.firstOrNull { it.name == d.waitingStopName }
        if (cur != null) {
            pendingWaitingPhysical = cur.physicalId
            pendingWaitingLat = cur.lat
            pendingWaitingLng = cur.lng
        }
        lineId = d.reverseId
        direction = 1 - direction
        targetOrder = 0
        ui.selectedOrder = -1
        ui.selectedStopId = ""
        fetchLine(true, false)
    }

    fun openBusList() {
        ui.panel = PANEL_BUS_LIST
        ui.followedBusId = ""
    }

    fun openFollow(v: BusModels.Vehicle) {
        ui.followedBusId = v.id
        ui.panel = PANEL_BUS_FOLLOW
    }

    /** 主卡里退一级：单车跟随 → 全部车辆 → 站点卡。@return true 表示返回被卡片消化了 */
    fun backOneLevel(): Boolean {
        when (ui.panel) {
            PANEL_BUS_FOLLOW -> {
                ui.panel = PANEL_BUS_LIST
                ui.followedBusId = ""
                return true
            }
            PANEL_BUS_LIST -> {
                ui.panel = PANEL_STATION
                ui.followedBusId = ""
                return true
            }
        }
        return false
    }

    fun followedVehicle(d: BusModels.LineDetail): BusModels.Vehicle? {
        val id = ui.followedBusId
        for (v in d.vehicles) if (v.id == id) return v
        for (v in d.vehicles) if (v.plate.isNotEmpty() && v.plate == id) return v
        return null
    }

    fun toggleExpanded(id: String) {
        if (ui.expandedIds.contains(id)) ui.expandedIds.remove(id)
        else ui.expandedIds.add(id)
    }

    // ──────────────────────────── 通用动作 ────────────────────────────

    fun reload() {
        lastTouchAt = System.currentTimeMillis()
        if (MODE_HOME == mode) {
            if (showingSearch) {
                if (searchKey.isNotEmpty()) doSearch(searchKey)
                else ui.pulling = false
                return
            }
            nearDone = false
            nearRing = 0
            forceReload = true
            ui.pulling = true
            if (lat <= 0 || lng <= 0) renderHome()
            ensureLocation(true)
        } else {
            ui.pulling = true
            fetchLine(true, true)
        }
    }

    fun toggleTrack() {
        val d = ui.detail
        val f = BusStore.Fav()
        f.cityId = cityId
        f.lineId = lineId
        f.name = lineName
        f.direction = direction
        if (d != null) {
            f.startName = d.line.startName
            f.endName = d.line.endName
        }
        val on = store.toggle(f)
        ui.favOn = store.isFavorite(cityId, lineId)
        // 收藏状态变了：首页的「收藏线路」立即刷新（否则返回首页还是旧列表）。
        refreshFavorites()
        Toast.makeText(this, if (on) "已收藏，可在首页查看" else "已取消收藏", Toast.LENGTH_SHORT).show()
    }

    private fun refreshFavorites() {
        val u = ui
        u.favorites.clear()
        u.favorites.addAll(store.favoritesOf(cityId))
        u.cityName = store.cityName()
    }

    fun openTransitCode() {
        val id = store.transitCode()
        if (TransitCode.ASK == id) {
            pickTransitCode()
            return
        }
        if (!TransitCode.open(this, id)) pickTransitCode()
    }

    fun pickTransitCode() {
        overlay?.showTransit(store.transitCode()) { id, remember ->
            if (remember) store.setTransitCode(id)
            TransitCode.open(this, id)
        }
    }

    fun pickCity() {
        Toast.makeText(this, "正在加载城市列表…", Toast.LENGTH_SHORT).show()
        Thread({
            var cities: List<BusModels.City>? = null
            try {
                cities = BusClient.cities()
            } catch (ignored: Exception) {
            }
            val data = cities
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (data == null || data.isEmpty()) {
                    overlay?.alert("城市列表加载失败", "请检查网络后重试；也可以直接搜索线路，默认城市是唐山")
                    return@runOnUiThread
                }
                overlay?.pickCity(data, cityId) { c ->
                    store.setCity(c.id, c.name)
                    cityId = c.id
                    showingSearch = false
                    ui.showingSearch = false
                    refreshFavorites()
                    renderHome()
                }
            }
        }, "bus-cities").start()
    }

    fun switchSource(src: Int) {
        store.setSource(src)
        cityId = store.cityId()
        ui.source = BusClient.source()
        ui.expandedIds.clear()
        showingSearch = false
        ui.showingSearch = false
        Toast.makeText(this, "已切换为「" + BusClient.sourceName() + "」", Toast.LENGTH_SHORT).show()
        Thread({
            try {
                val want = normCity(store.cityName())
                for (c in BusClient.cities()) {
                    if (normCity(c.name) == want) {
                        store.setCity(c.id, c.name)
                        cityId = c.id
                        break
                    }
                }
            } catch (ignored: Exception) {
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                refreshFavorites()
                renderHome()
            }
        }, "bus-switch-src").start()
    }

    /** 与 COUI 页面完全同源的页面底色（参考项目调色板 + 当前明暗）。 */
    private fun couiPageColor(): Int {
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        return couiSchemeFor(CouiPalettes.of(couiState.paletteKey), couiState.isDark(night))
            .background.toArgb()
    }

    // ──────────────────────────── 定位 ────────────────────────────

    private fun hasLocationPermission(): Boolean {
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        return coarse == PackageManager.PERMISSION_GRANTED || fine == PackageManager.PERMISSION_GRANTED
    }

    fun ensureLocation(force: Boolean) {
        lastTouchAt = System.currentTimeMillis()
        if (!force && lat > 0 && lng > 0) {
            loadNearby()
            return
        }
        if (!hasLocationPermission()) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ), 7
            )
            return
        }
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager?
        if (lm == null) {
            ui.pulling = false
            return
        }
        val now = System.currentTimeMillis()
        if (locating || now - lastFixAt < FIX_DEDUPE_MS) {
            // 手动下拉时不能因为「刚定位过」就把这次刷新吞掉
            if (!locating && forceReload && MODE_HOME == mode) renderHome()
            return
        }
        val last = lastKnown(lm)
        // 先把手里的点当下「现在的位置」立刻铺一屏；同时照样去要一帧新的
        if (last != null && now - last.time < PROVISIONAL_AGE_MS) {
            useLocation(last, true)
        }
        requestFix(lm, last, 0)
    }

    private fun requestFix(lm: LocationManager, fallback: Location?, attempt: Int) {
        locating = true
        lastLocateAt = System.currentTimeMillis()
        ui.locating = true
        val l = LocListener(this, lm)
        try {
            for (p in arrayOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
                try {
                    lm.requestLocationUpdates(p, 0L, 0f, l)
                } catch (ignored: Exception) {
                }
            }
        } catch (ignored: Exception) {
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (l.finished()) return@postDelayed
            l.stop()
            locating = false
            if (isFinishing || isDestroyed) return@postDelayed
            val best = newer(fallback, lastKnown(lm))
            val age = if (best == null) Long.MAX_VALUE else System.currentTimeMillis() - best.time
            if (attempt == 0 && age > FALLBACK_MAX_AGE_MS) {
                requestFix(lm, best, 1)
                return@postDelayed
            }
            if (best != null) {
                useLocation(best)
            } else {
                ui.locating = false
                ui.pulling = false
                if (MODE_HOME == mode && (lat <= 0 || lng <= 0)) renderHome()
            }
        }, LOC_TIMEOUT_MS)
    }

    private fun useLocation(l: Location) {
        useLocation(l, false)
    }

    /** @param provisional 只是先拿系统缓存的点把页面铺出来，不算「定位完成」。 */
    private fun useLocation(l: Location, provisional: Boolean) {
        val prevLat = lat
        val prevLng = lng
        lat = l.latitude
        lng = l.longitude
        store.setLastLocation(lat, lng)
        ui.hasFix = true
        if (!provisional) {
            locating = false
            ui.locating = false
            lastFixAt = System.currentTimeMillis()
        }
        if (MODE_HOME != mode) return
        showingSearch = false
        val moved = prevLat <= 0 || prevLng <= 0 ||
                BusClient.distanceMeters(prevLat, prevLng, lat, lng) > 50
        val reloadList = forceReload || moved || (!loading && nearList.isEmpty())
        forceReload = false
        if (reloadList) {
            renderHome()
        } else {
            refreshShownEta(ETA_PER_PRIME)
        }
    }

    override fun onRequestPermissionsResult(req: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(req, perms, results)
        if (req != 7) return
        if (hasLocationPermission()) {
            ensureLocation(true)
        } else if (MODE_HOME == mode) {
            ui.noPermission = true
            ui.pulling = false
        }
    }

    /** 只收第一帧定位结果就注销，避免持续定位。 */
    private class LocListener(private val host: BusActivity, private val lm: LocationManager) :
        LocationListener {
        private var done = false

        override fun onLocationChanged(location: Location) {
            if (done) return
            done = true
            stop()
            host.runOnUiThread { host.useLocation(location) }
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        fun stop() {
            try {
                lm.removeUpdates(this)
            } catch (ignored: Exception) {
            }
        }

        fun finished(): Boolean = done
    }

    // ──────────────────────────── 弹窗背景快照 ────────────────────────────

    /** 抓当前窗口截图，作为 COUI 弹窗模糊玻璃材质的窗口背景源。 */
    private fun captureBackdrop(ov: CouiBusOverlay) {
        val bounds = windowManager.currentWindowMetrics.bounds
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return
        try {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, bmp, { result ->
                if (result == PixelCopy.SUCCESS && !isFinishing && !isDestroyed) {
                    ov.applySnapshot(bmp.asImageBitmap())
                }
            }, Handler(Looper.getMainLooper()))
        } catch (ignored: Throwable) {
        }
    }

    // ──────────────────────────── 页面跳转辅助 ────────────────────────────

    fun openStopSelf(s: BusModels.Station) {
        openStop(this, s, cityId, lat, lng)
    }

    fun openLineSelf(cityId: String, lineId: String, name: String, direction: Int, order: Int, stopId: String) {
        openLine(this, cityId, lineId, name, direction, order, stopId, lat, lng)
    }

    fun currentCityId(): String = cityId

    fun nowMinutes(): Int {
        val c = java.util.Calendar.getInstance()
        return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
    }

    // ──────────────────────────── 常量与工具 ────────────────────────────

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_STATION = "station_id"
        private const val EXTRA_LINE = "line_id"
        private const val EXTRA_DIRECTION = "direction"
        private const val EXTRA_ORDER = "order"
        private const val EXTRA_CITY = "city_id"
        private const val EXTRA_LAT = "lat"
        private const val EXTRA_LNG = "lng"

        private const val MODE_HOME = "home"
        private const val MODE_LINE = "line"

        /** 实时位置定时刷新：20 秒一轮，静默更新，不动下拉动画。 */
        private const val AUTO_MS = 20000L

        /** 线路详情主卡的三态：站点到站 / 全部车辆 / 单车跟随 */
        private const val PANEL_STATION = 0
        private const val PANEL_BUS_LIST = 1
        private const val PANEL_BUS_FOLLOW = 2

        /** 一轮最多重算几条（3 并发 + 每条间隔 70ms，12 条约 3~4 秒）。 */
        private const val ETA_PER_TICK = 12

        /** 刚进页面 / 刚铺完一屏时先整体算一遍，多给一些名额。 */
        private const val ETA_PER_PRIME = 36

        /** 一轮还没走完就不再起新一轮，免得自己把自己限流。 */
        private const val ETA_GAP_MS = 8000L

        /** 时刻表 5 分钟内不重复拉。 */
        private const val TT_TTL_MS = 5 * 60 * 1000L

        /** 一屏先给 12 条线路，滑到底再补 12 条。 */
        private const val SEARCH_PAGE = 12

        /** 系统里那个「最后已知位置」多旧还愿意先拿来铺一屏。 */
        private const val PROVISIONAL_AGE_MS = 3 * 60 * 1000L

        /** 兜底用的旧点超过这个年龄就再要一帧。 */
        private const val FALLBACK_MAX_AGE_MS = 60000L

        /** 主动定位最多等这么久，超时就用最后一次已知位置兜底。 */
        private const val LOC_TIMEOUT_MS = 7000L

        /** 连着两次要定位的间隔。 */
        private const val FIX_DEDUPE_MS = 2000L

        /** 首页停留时每隔这么久自动对一次位置。 */
        private const val RELOCATE_EVERY_MS = 60000L

        /** 从首页宫格进入。 */
        @JvmStatic
        fun open(host: Activity) {
            host.startActivity(Intent(host, BusActivity::class.java).putExtra(EXTRA_MODE, MODE_HOME))
        }

        private fun openStop(
            host: Activity,
            s: BusModels.Station,
            cityId: String,
            lat: Double,
            lng: Double
        ) {
            CouiBusStopActivity.open(host, s, cityId, lat, lng)
        }

        internal fun openLine(
            host: Activity, cityId: String, lineId: String, name: String,
            direction: Int, order: Int, stopId: String?, lat: Double, lng: Double
        ) {
            host.startActivity(
                Intent(host, BusActivity::class.java)
                    .putExtra(EXTRA_MODE, MODE_LINE)
                    .putExtra(EXTRA_LINE, lineId)
                    .putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_DIRECTION, direction)
                    .putExtra(EXTRA_ORDER, order)
                    .putExtra(EXTRA_STATION, stopId ?: "")
                    .putExtra(EXTRA_CITY, cityId)
                    .putExtra(EXTRA_LAT, lat)
                    .putExtra(EXTRA_LNG, lng)
            )
        }

        private fun safe(s: String?): String = s ?: ""

        /** 「唐山市」「唐山」「迁西县」都折成可比较的名字。 */
        private fun normCity(s: String?): String {
            var v = if (s == null) "" else s.trim()
            while (v.endsWith("市") || v.endsWith("县")) {
                v = v.substring(0, v.length - 1)
            }
            return v
        }

        private fun newer(a: Location?, b: Location?): Location? {
            if (a == null) return b
            if (b == null) return a
            return if (b.time > a.time) b else a
        }

        /** 系统里最近一次已知位置（GPS / 网络取时间较新的那条）。 */
        private fun lastKnown(lm: LocationManager): Location? {
            var best: Location? = null
            for (p in arrayOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                try {
                    val l = lm.getLastKnownLocation(p) ?: continue
                    if (best == null || l.time > best.time) best = l
                } catch (ignored: Exception) {
                }
            }
            return best
        }

        private fun lineKey(l: BusModels.Line): String {
            return if (l.lineNo.isEmpty()) l.name + "#" + l.lineId else l.lineNo
        }

        /** 网络异常翻译成人话，别把 IOException 甩给用户。 */
        private fun friendly(e: Exception?): String {
            val m = if (e == null) "" else e.message.toString()
            if (e is java.net.SocketTimeoutException) return "网络超时，换个网络再试一次"
            if (e is java.net.UnknownHostException) return "连不上服务器，检查一下网络"
            if (m.contains("HTTP 5")) return "服务器暂时不可用，稍后再试"
            if (m.contains("HTTP 4")) return "请求被拒绝，稍后再试"
            return "获取实时数据失败，稍后重试"
        }
    }
}
