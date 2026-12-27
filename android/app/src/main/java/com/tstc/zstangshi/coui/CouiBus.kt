package com.tstc.zstangshi.coui

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets as ComposeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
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
import com.itos.coui.topappbar.CouiTopAppBarScrollBehavior
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.tstc.zstangshi.bus.BusClient
import com.tstc.zstangshi.bus.BusModels
import com.tstc.zstangshi.bus.TransitCode
import kotlin.math.roundToInt

/**
 * 实时公交的 COUI 局部替换件：
 *  - [CouiBusOverlay]    公交页的 COUI 弹窗 / 单选 / 底部面板宿主（标准弹窗、月份 / 城市单选、时刻表与乘车码面板）
 */

/** 数据源菜单按钮：点一下在按钮原地弹出 COUI 菜单（参考项目普通菜单样式，选中项带勾）。 */
@Composable
internal fun BusSourceMenuButton(
    source: Int,
    dark: Boolean,
    onPick: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberCouiMenuAnchor()
    val label = if (source == BusClient.SRC_MYGOLBS) "掌上公交" else "车来了"
    Box {
        TopAppBarButton(
            modifier = Modifier.couiMenuAnchor(anchor),
            onClick = { anchor.open { expanded = true } },
            text = true,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, kind = CouiTextKind.Button)
                Icon(
                    imageVector = CouiIcons.Filled.Popup,
                    contentDescription = "切换数据源",
                    modifier = Modifier.padding(start = 2.dp).size(width = 14.dp, height = 18.dp),
                )
            }
        }
        val neutral = if (dark) Color(0xFF1E1E1E) else Color.White
        val menuStyle = CouiMenuDefaults.style(dark, themeTint = Color.Transparent).let { st ->
            st.copy(colors = st.colors.copy(surface = neutral, container = neutral))
        }
        val items = remember(source) {
            listOf(
                CouiMenuItem(value = 0, text = "车来了", selected = source == 0),
                CouiMenuItem(value = 1, text = "掌上公交", selected = source == 1),
            )
        }
        Menu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = items,
            onItemClick = { item ->
                expanded = false
                if (item.value != source) onPick(item.value)
            },
            anchor = anchor,
            showSelectionCheckmark = true,
            style = menuStyle,
        )
    }
}

internal class BusAlert(
    val title: String,
    val message: String,
    val confirmText: String,
    val dismissText: String?,
    val onConfirm: (() -> Unit)?,
    val onDismiss: (() -> Unit)?,
)

internal class BusChoice(
    val title: String,
    val options: List<String>,
    val selected: Int,
    val onPick: (Int) -> Unit,
)

internal class BusCityPick(
    val cities: List<BusModels.City>,
    val selectedId: String,
    val onPick: (BusModels.City) -> Unit,
)

internal class BusTimetable(
    val head: String,
    val sub: String,
    val t: BusModels.Timetable,
)

/**
 * View 版公交页面（首页 / 线路详情）的 COUI 弹窗宿主控制器。
 * 弹窗用 COUI 标准弹窗（中性黑白底 + 模糊玻璃材质），单选 / 面板用 COUI
 * SingleChoiceDialog / BottomSheet；宿主 Activity 只需在根布局挂一个 1×1 的
 * ComposeView 渲染 [CouiBusOverlayHost]。
 */
internal class CouiBusOverlay(internal val host: Activity) {

    var alertData by mutableStateOf<BusAlert?>(null)
        private set
    var alertVisible by mutableStateOf(false)
        private set

    var choiceData by mutableStateOf<BusChoice?>(null)
        private set
    var choiceVisible by mutableStateOf(false)

    var timetableData by mutableStateOf<BusTimetable?>(null)
        private set
    val timetableSheet: MutableState<Boolean> = mutableStateOf(false)

    var transitDefault by mutableStateOf(TransitCode.ASK)
        private set
    var transitCallback: ((String, Boolean) -> Unit)? = null
    val transitSheet: MutableState<Boolean> = mutableStateOf(false)

    var cityData by mutableStateOf<BusCityPick?>(null)
        private set
    val citySheet: MutableState<Boolean> = mutableStateOf(false)

    /** 弹窗材质模糊采样用的页面快照（PixelCopy 异步回填）；未就绪时退回纯页面底色。 */
    var snapshot by mutableStateOf<ImageBitmap?>(null)
        private set
    var snapshotVersion by mutableIntStateOf(0)
        private set

    /** 宿主窗口尺寸：弹窗背景源节点按全窗尺寸铺（1×1 宿主里 requiredSize 撑出去）。 */
    var windowWidthPx: Int = 0
    var windowHeightPx: Int = 0

    /** 每次打开弹窗前让宿主抓一张当前页面截图作为窗口背景源。 */
    var onPrepareBackdrop: (() -> Unit)? = null

    private fun prepareBackdrop() {
        onPrepareBackdrop?.invoke()
    }

    fun applySnapshot(img: ImageBitmap?) {
        if (img == null) return
        snapshot = img
        snapshotVersion++
    }

    fun alert(title: String, message: String, onDismiss: (() -> Unit)? = null) {
        prepareBackdrop()
        alertData = BusAlert(title, message, "知道了", null, null, onDismiss)
        alertVisible = true
    }

    fun confirm(
        title: String,
        message: String,
        confirmText: String,
        dismissText: String,
        onConfirm: () -> Unit,
        onDismiss: (() -> Unit)? = null,
    ) {
        prepareBackdrop()
        alertData = BusAlert(title, message, confirmText, dismissText, onConfirm, onDismiss)
        alertVisible = true
    }

    fun dismissAlert() {
        alertVisible = false
        alertData?.onDismiss?.invoke()
    }

    fun confirmAlert() {
        val ad = alertData
        alertVisible = false
        ad?.onConfirm?.invoke()
    }

    fun choose(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        prepareBackdrop()
        choiceData = BusChoice(title, options, selected, onPick)
        choiceVisible = true
    }

    fun pickCity(cities: List<BusModels.City>, selectedId: String, onPick: (BusModels.City) -> Unit) {
        prepareBackdrop()
        cityData = BusCityPick(cities, selectedId, onPick)
        citySheet.value = true
    }

    fun showTimetable(data: BusTimetable) {
        prepareBackdrop()
        timetableData = data
        timetableSheet.value = true
    }

    fun showTransit(defaultId: String, onPick: (String, Boolean) -> Unit) {
        prepareBackdrop()
        transitDefault = defaultId
        transitCallback = onPick
        transitSheet.value = true
    }

    fun dismissTransit() {
        transitSheet.value = false
        transitCallback = null
    }
}

@Composable
internal fun CouiBusOverlayHost(o: CouiBusOverlay) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme

    // ── 标准提示 / 确认弹窗 ──
    val ad = o.alertData
    if (ad != null) {
        CouiZstsDialog(
            visible = o.alertVisible,
            title = ad.title,
            message = ad.message,
            onDismissRequest = { o.dismissAlert() },
            confirmAction = CouiDialogAction(
                text = ad.confirmText,
                style = CouiButtonStyle.Primary,
                onClick = { o.confirmAlert() },
            ),
            dismissAction = if (ad.dismissText != null) {
                CouiDialogAction(text = ad.dismissText, onClick = { o.dismissAlert() })
            } else null,
        )
    }

    // ── 单选弹窗（城市等） ──
    val ch = o.choiceData
    if (ch != null) {
        SingleChoiceDialog(
            visible = o.choiceVisible,
            title = ch.title,
            items = ch.options.mapIndexed { i, s -> CouiSingleChoiceItem(i, s) },
            selectedValue = ch.selected,
            onItemSelected = { key ->
                o.choiceVisible = false
                ch.onPick(key as Int)
            },
            onDismissRequest = { o.choiceVisible = false },
            dark = dark,
            colors = CouiDialogDefaults.colors(dark),
            themeTint = Color.Transparent,
        )
    }

    // ── 首站时刻表面板（半屏高度，内容多了在面板内滚动） ──
    val td = o.timetableData
    if (td != null) {
        BottomSheet(
            visible = o.timetableSheet,
            onDismissRequest = { o.timetableSheet.value = false },
            dark = dark,
            colors = CouiSheetDefaults.colors(dark),
            themeTint = Color.Transparent,
            showDragHandle = true,
            sheetHeight = with(LocalDensity.current) { (LocalConfiguration.current.screenHeightDp * 0.6f).dp },
            leadingButton = CouiSheetButton(
                label = "关闭",
                onClick = { o.timetableSheet.value = false },
            ),
            titleContent = {
                Text(
                    text = "首站发车时刻表",
                    kind = CouiTextKind.SheetTitle,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            },
        ) {
            CouiTimetableBody(td)
        }
    }

    // ── 城市选择面板（带搜索框，只在输入后列出匹配城市） ──
    CouiCitySheet(o)

    // ── 乘车码渠道面板 ──
    CouiTransitSheet(o)
}

/**
 * 旧 View 公交页的弹窗宿主：先用一个 1×1 位置、全屏尺寸的不可见节点把页面快照录成
 * 窗口背景源（[ProvideCouiMenuBackdrop]），再渲染 COUI 弹窗/面板，这样弹窗 / 单选 /
 * 底部面板就能拿到和参考项目一致的模糊玻璃材质与质感，而不是纯色平面。
 */
@Composable
internal fun CouiBusBackdropAndOverlay(o: CouiBusOverlay) {
    val density = LocalDensity.current
    val scheme = CouiTheme.colorScheme
    val snap = o.snapshot
    val version = o.snapshotVersion
    val backdrop = rememberCouiBackdrop(
        diagnosticName = "bus-window",
        drawSource = {
            val img = snap
            if (img != null) {
                drawImage(
                    image = img,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(img.width, img.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(
                        size.width.roundToInt().coerceAtLeast(1),
                        size.height.roundToInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Low,
                )
            } else {
                drawRect(scheme.background)
            }
        },
    )
    val w = o.windowWidthPx
    val h = o.windowHeightPx
    if (w > 0 && h > 0) {
        Box(
            Modifier
                .requiredSize(with(density) { w.toDp() }, with(density) { h.toDp() })
                .drawBehind { version }
                .couiBackdrop(backdrop),
        )
    }
    ProvideCouiMenuBackdrop(backdrop) {
        CouiBusOverlayHost(o)
    }
}

@Composable
private fun CouiCitySheet(o: CouiBusOverlay) {
    val pick = o.cityData ?: return
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    var query by remember { mutableStateOf("") }
    LaunchedEffect(o.citySheet.value) {
        if (o.citySheet.value) query = ""
    }
    val keyword = query.trim()
    // 打开就依次列出全部城市；输入了才按名字筛 —— 与旧版 View 弹窗同一行为
    val filtered = remember(pick, keyword) {
        if (keyword.isEmpty()) pick.cities
        else pick.cities.filter { it.name.contains(keyword, ignoreCase = true) }
    }
    BottomSheet(
        visible = o.citySheet,
        onDismissRequest = { o.citySheet.value = false },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        showDragHandle = true,
        scrollableContent = false,
        sheetHeight = 540.dp,
        titleContent = {
            Text(
                text = "切换城市",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().weight(1f)) {
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp),
                value = query,
                onValueChange = { query = it },
                dark = dark,
                title = "搜索城市",
                placeholder = "输入城市名称，例如：唐山、北京",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (keyword.isEmpty()) "城市列表为空" else "没有找到「" + keyword + "」相关的城市",
                        kind = CouiTextKind.ItemSummary,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(filtered.size) { index ->
                        val c = filtered[index]
                        if (index > 0) Divider()
                        Item(
                            title = { Text(text = c.name, kind = CouiTextKind.ItemTitle) },
                            trailing = {
                                if (c.id == pick.selectedId) {
                                    Text(text = "当前", kind = CouiTextKind.ItemValue, color = scheme.accent)
                                }
                            },
                            onClick = {
                                o.citySheet.value = false
                                pick.onPick(c)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CouiTimetableBody(data: BusTimetable) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        BasicText(
            text = data.head,
            style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                fontWeight = FontWeight.Bold,
                // 深色模式下这行不传 color 会沿用 BasicText 的默认黑字，在深底上几乎看不见
                color = scheme.onSurface,
            ),
        )
        if (data.sub.isNotEmpty()) {
            Text(
                text = data.sub,
                kind = CouiTextKind.ItemSummary,
                color = muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        val t = data.t
        if (t.today.isNotEmpty()) {
            TimetableSection("今日发车预测", "按当前时刻估算", t.today, t.nextDep)
        }
        if (t.history.isNotEmpty()) {
            TimetableSection(t.historyTitle, "实际发车记录", t.history, "")
        }
        if (t.tip.isNotEmpty()) {
            Text(
                text = t.tip,
                kind = CouiTextKind.GroupFooter,
                color = muted,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun TimetableSection(
    title: String,
    hint: String,
    segs: List<BusModels.TtSegment>,
    highlight: String,
) {
    val scheme = CouiTheme.colorScheme
    val muted = scheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(
            text = title,
            kind = CouiTextKind.ItemTitle,
            color = scheme.onSurface,
            modifier = Modifier.padding(bottom = 2.dp),
        )
        if (hint.isNotEmpty()) {
            Text(text = hint, kind = CouiTextKind.GroupFooter, color = muted)
        }
        for (seg in segs) {
            val lab = seg.label()
            if (lab.isNotEmpty()) {
                Text(
                    text = lab,
                    kind = CouiTextKind.ItemSummary,
                    color = muted,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                )
            }
            TimetableGrid(seg.times, highlight)
            if (seg.tips.isNotEmpty()) {
                Text(
                    text = seg.tips,
                    kind = CouiTextKind.GroupFooter,
                    color = muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun TimetableGrid(times: List<String>, highlight: String) {
    val scheme = CouiTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        for (chunk in times.chunked(4)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                for (i in 0 until 4) {
                    val time = chunk.getOrNull(i)
                    if (time == null) {
                        Spacer(Modifier.weight(1f).padding(horizontal = 3.dp))
                    } else {
                        val hit = highlight.isNotEmpty() && highlight == time
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (hit) scheme.accent
                                    else scheme.onSurface.copy(alpha = 0.06f),
                                )
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = time,
                                kind = CouiTextKind.ItemSummary,
                                color = if (hit) scheme.onAccent else scheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiTransitSheet(o: CouiBusOverlay) {
    val host = o.host
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    val muted = scheme.onSurfaceVariant
    val rememberState = remember { mutableStateOf(true) }
    LaunchedEffect(o.transitSheet.value) {
        if (o.transitSheet.value) rememberState.value = o.transitDefault != TransitCode.ASK
    }
    val ids = remember { TransitCode.ids() }
    BottomSheet(
        visible = o.transitSheet,
        onDismissRequest = { o.dismissTransit() },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        showDragHandle = true,
        titleContent = {
            Text(
                text = "打开哪个乘车码",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            ids.forEach { id ->
                val on = id == o.transitDefault
                val ok = TransitCode.installed(host, id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (on) scheme.accent.copy(alpha = 0.12f)
                            else scheme.onSurface.copy(alpha = 0.05f),
                        )
                        .clickable {
                            if (!ok) {
                                Toast.makeText(host, notInstalledMsg(id), Toast.LENGTH_SHORT).show()
                            } else {
                                val cb = o.transitCallback
                                o.transitSheet.value = false
                                o.transitCallback = null
                                cb?.invoke(id, rememberState.value)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = TransitCode.label(id),
                            kind = CouiTextKind.ItemTitle,
                            color = if (on) scheme.accent else scheme.onSurface,
                        )
                        Text(
                            text = TransitCode.desc(id) + if (ok) "" else "（未安装）",
                            kind = CouiTextKind.ItemSummary,
                            color = muted,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                if (on) scheme.accent
                                else scheme.onSurface.copy(alpha = 0.12f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }
                }
            }
            Text(
                text = "由于微信限制，暂不提供微信乘车码跳转",
                kind = CouiTextKind.GroupFooter,
                color = muted,
                modifier = Modifier
                    .padding(top = 2.dp, bottom = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.onSurface.copy(alpha = 0.05f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clickable { rememberState.value = !rememberState.value }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = rememberState.value)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "记住选择，下次直接打开",
                    kind = CouiTextKind.ItemTitle,
                    color = scheme.onSurface,
                )
            }
            Text(
                text = "（可长按乘车码按钮随时切换）",
                kind = CouiTextKind.GroupFooter,
                color = muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun notInstalledMsg(id: String): String {
    return when (id) {
        TransitCode.ALIPAY -> "未安装支付宝，无法打开乘车码"
        TransitCode.UNIONPAY -> "未安装云闪付客户端，无法打开乘车码"
        else -> "该应用未安装"
    }
}

/** 空态 / 错误 / 加载分组卡（COUI Group 内居中，与成绩页 StateGroup 同一写法）。 */
@Composable
internal fun BusStateGroup(
    message: String,
    summary: String?,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val scheme = CouiTheme.colorScheme
    com.itos.coui.layout.Group {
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
                com.itos.coui.button.Button(
                    modifier = Modifier.fillMaxWidth(),
                    text = actionText,
                    onClick = onAction,
                    style = CouiButtonStyle.Secondary,
                )
            }
        }
    }
}
