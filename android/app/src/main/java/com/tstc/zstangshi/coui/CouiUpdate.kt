package com.tstc.zstangshi.coui

import android.app.Activity
import android.app.DownloadManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.Dialog
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.progressbar.ProgressBar
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.tstc.zstangshi.WebViewActivity
import com.tstc.zstangshi.update.Updater

/**
 * COUI 版「检查更新」/「发现新版本」弹层（底部面板）。
 *
 * 业务逻辑与旧版 `ui.UpdateSheet` / `ui.UpdatePrompt` 完全一致（Updater + zsts_update
 * 偏好记录），界面、材质、动效全部用 COUI：BottomSheet 面板（中性黑白底 + 模糊玻璃
 * 材质 + 拖拽手柄 + 舍入标题）、COUI 胶囊按钮、COUI 文字排版。
 *
 * 由 [CouiUpdateController] 持有状态，宿主（CouiMainActivity）在 CouiHost 内渲染
 * [CouiUpdateLayers]；「我的 → 检查更新」与启动自动检查共用同一个控制器。
 */
internal enum class UpdatePhase { IDLE, CHECKING, LATEST, UPDATE, PICKING, DOWNLOADING, ERROR }

internal class CouiUpdateController(
    private val host: Activity,
    val versionName: String,
    private val onLabel: ((String, Boolean) -> Unit)? = null,
) {
    private val main = Handler(Looper.getMainLooper())

    val sheetVisible = mutableStateOf(false)
    val promptVisible = mutableStateOf(false)
    /** 「我的」页菜单右侧的状态文案（null = 默认文案）。 */
    var label by mutableStateOf<String?>(null)
    var labelHot by mutableStateOf(false)

    var phase by mutableStateOf(UpdatePhase.IDLE)
    var release by mutableStateOf<Updater.Release?>(null)
    var downloaded by mutableStateOf(false)
    var errorMessage by mutableStateOf("")
    var progressPct by mutableStateOf(0)
    var progressText by mutableStateOf("")
    var promptRelease by mutableStateOf<Updater.Release?>(null)
    var permissionGuide by mutableStateOf(false)

    private var downloadId = -1L
    private var polling = false
    private var destroyed = false
    private val prefs get() = host.getSharedPreferences("zsts_update", android.content.Context.MODE_PRIVATE)

    private fun alive() = !destroyed && !host.isFinishing && !host.isDestroyed

    private fun emitLabel(text: String, hot: Boolean) {
        label = text
        labelHot = hot
        onLabel?.invoke(text, hot)
    }

    fun dispose() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
    }

    // ──────────────── 打开 / 关闭 ────────────────

    /** 「检查更新」：打开面板并立刻开始查。 */
    fun open() {
        if (!alive()) return
        promptVisible.value = false
        sheetVisible.value = true
        release = null
        downloaded = false
        startCheck()
    }

    /** 自动检查已拿到版本：直接展示更新说明（不再查一次）。 */
    fun showPrompt(r: Updater.Release) {
        if (!alive()) return
        if (sheetVisible.value || promptVisible.value) return
        promptRelease = r
        promptVisible.value = true
    }

    fun openPromptRelease(r: Updater.Release) {
        promptVisible.value = false
        sheetVisible.value = true
        release = r
        downloaded = false
        emitLabel("v" + r.version + " 可更新", true)
        resumeOrOffer(r)
    }

    fun dismissSheet() {
        sheetVisible.value = false
        polling = false
    }

    fun dismissPrompt() {
        promptVisible.value = false
    }

    fun ignorePromptVersion() {
        promptRelease?.let { com.tstc.zstangshi.update.AutoCheck.ignore(host, it.version) }
        promptVisible.value = false
    }

    // ──────────────── 检查 ────────────────

    fun startCheck() {
        if (!sheetVisible.value) return
        phase = UpdatePhase.CHECKING
        Thread({
            val r = Updater.check(versionName)
            main.post {
                if (!alive() || !sheetVisible.value) return@post
                onChecked(r)
            }
        }, "update-check").start()
    }

    private fun onChecked(r: Updater.Result) {
        val err = r.error
        if (err != null) {
            emitLabel("检查失败", false)
            errorMessage = err
            phase = UpdatePhase.ERROR
            return
        }
        val rel = r.release
        if (r.hasUpdate && rel != null) {
            release = rel
            emitLabel("v" + rel.version + " 可更新", true)
            resumeOrOffer(rel)
        } else {
            emitLabel("已是最新", false)
            phase = UpdatePhase.LATEST
        }
    }

    /** 上次可能已把这个版本下好了：先认领回来，已下好直接给「安装」，下载中续上进度。 */
    private fun resumeOrOffer(r: Updater.Release) {
        val id = prefs.getLong("id", -1L)
        val ver = prefs.getString("ver", "")
        if (id <= 0 || ver != r.version) {
            downloaded = false
            phase = UpdatePhase.UPDATE
            return
        }
        val p = Updater.query(host, id)
        when {
            p == null -> {
                downloaded = false
                phase = UpdatePhase.UPDATE
            }
            p.state == DownloadManager.STATUS_SUCCESSFUL -> {
                downloadId = id
                downloaded = true
                phase = UpdatePhase.UPDATE
            }
            p.state == DownloadManager.STATUS_RUNNING || p.state == DownloadManager.STATUS_PENDING -> {
                downloadId = id
                phase = UpdatePhase.DOWNLOADING
                paintProgress(p)
                poll()
            }
            else -> {
                downloaded = false
                phase = UpdatePhase.UPDATE
            }
        }
    }

    // ──────────────── 下载 ────────────────

    fun startDownload() {
        val r = release ?: return
        if (!Updater.canInstall(host)) {
            permissionGuide = true
            return
        }
        if (r.urls.isEmpty()) {
            errorMessage = "这个版本没有挂安装包，请到发布页下载"
            phase = UpdatePhase.ERROR
            return
        }
        phase = UpdatePhase.PICKING
        Thread({
            val url = Updater.pickFastest(r.urls)
            main.post {
                if (!alive() || !sheetVisible.value) return@post
                if (url == null) {
                    errorMessage = "几个下载源都连不上，请稍后重试或到发布页下载"
                    phase = UpdatePhase.ERROR
                } else {
                    enqueue(r, url)
                }
            }
        }, "update-pick").start()
    }

    private fun enqueue(r: Updater.Release, url: String) {
        val id = Updater.startDownload(host, r, url)
        if (id < 0) {
            errorMessage = "下载没能启动，请稍后重试"
            phase = UpdatePhase.ERROR
            return
        }
        downloadId = id
        prefs.edit().putLong("id", id).putString("ver", r.version).apply()
        phase = UpdatePhase.DOWNLOADING
        progressPct = 0
        progressText = "0%"
        poll()
    }

    private fun poll() {
        if (polling) return
        polling = true
        val tick = object : Runnable {
            override fun run() {
                if (!alive() || !sheetVisible.value) {
                    polling = false
                    return
                }
                val p = Updater.query(host, downloadId)
                if (p == null) {
                    main.postDelayed(this, 800)
                    return
                }
                when (p.state) {
                    DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING -> {
                        paintProgress(p)
                        main.postDelayed(this, 400)
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        polling = false
                        paintProgress(p)
                        emitLabel("下载完成", true)
                        doInstall()
                    }
                    DownloadManager.STATUS_FAILED -> {
                        polling = false
                        prefs.edit().remove("id").remove("ver").apply()
                        errorMessage = "下载失败，请检查网络后重试"
                        phase = UpdatePhase.ERROR
                    }
                    else -> main.postDelayed(this, 600)
                }
            }
        }
        main.postDelayed(tick, 300)
    }

    private fun paintProgress(p: Updater.Progress) {
        val total = if (p.total > 0) p.total else (release?.size ?: 0)
        val pct = if (total > 0) Math.min(100, Math.round(p.downloaded * 100f / total)) else 0
        progressPct = pct
        val sb = StringBuilder()
        sb.append(pct).append('%')
        if (total > 0) sb.append(" · ").append(Updater.sizeText(p.downloaded))
            .append(" / ").append(Updater.sizeText(total))
        progressText = sb.toString()
    }

    fun cancelDownload() {
        if (downloadId > 0) Updater.cancel(host, downloadId)
        downloadId = -1
        prefs.edit().remove("id").remove("ver").apply()
        polling = false
        sheetVisible.value = false
    }

    // ──────────────── 安装 ────────────────

    fun doInstall() {
        if (!Updater.canInstall(host)) {
            permissionGuide = true
            return
        }
        val uri = Updater.downloadedUri(host, downloadId)
        if (uri == null) {
            errorMessage = "安装包已经不在本地了，请重新下载"
            phase = UpdatePhase.ERROR
            return
        }
        if (Updater.install(host, uri)) {
            dismissSheet()
        } else {
            errorMessage = "打不开系统安装程序，请到「我的 → 关于 → 项目地址」手动下载"
            phase = UpdatePhase.ERROR
        }
    }

    fun openInstallSettings() {
        if (!Updater.openInstallSettings(host)) {
            Toast.makeText(host, "请手动进入「设置 → 应用 → 掌上唐师 → 安装未知应用」", Toast.LENGTH_LONG).show()
        }
    }

    fun openReleasesPage() {
        dismissSheet()
        WebViewActivity.open(host, Updater.RELEASES_PAGE, "版本发布页")
    }

    /** 旧版 Release 正文土豆味 Markdown 清理，与旧版 UpdateSheet.plainNotes 一致。 */
    fun plainNotes(src: String): String {
        if (src.isBlank()) return "这个版本没有写更新说明。"
        var t = src.replace("\r\n", "\n").replace("\r", "\n")
        t = t.replace(Regex("<!--[\\s\\S]*?-->"), "")
        t = t.replace(Regex("<[^>]+>"), "")
        t = t.replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
        t = t.replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        t = t.replace(Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE), "")
        t = t.replace(Regex("^\\s*>\\s?", RegexOption.MULTILINE), "")
        t = t.replace(Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE), "· ")
        t = t.replace(Regex("\\*\\*|__"), "")
        t = t.replace(Regex("`+"), "")
        t = t.replace(Regex("\n{3,}"), "\n\n")
        return t.trim()
    }
}

// ──────────────────────────── 界面 ────────────────────────────

/** 宿主在 CouiHost 内渲染：检查更新面板 + 自动检查提醒面板 + 安装权限引导弹窗。 */
@Composable
internal fun CouiUpdateLayers(c: CouiUpdateController) {
    CouiUpdateSheet(c)
    CouiUpdatePrompt(c)
    CouiUpdatePermissionDialog(c)
}

@Composable
private fun CouiUpdateSheet(c: CouiUpdateController) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val visible = c.sheetVisible
    BottomSheet(
        visible = visible,
        onDismissRequest = { c.dismissSheet() },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        showDragHandle = true,
        leadingButton = CouiSheetButton(
            onClick = { c.dismissSheet() },
            icon = { Icon(imageVector = CouiIcons.Filled.Close, contentDescription = "关闭") },
        ),
        titleContent = {
            Text(
                text = "软件更新",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp)) {
            Text(
                text = "当前版本 " + c.versionName,
                kind = CouiTextKind.GroupFooter,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            when (c.phase) {
                UpdatePhase.CHECKING -> {
                    Text(
                        text = "正在连接 GitHub…",
                        kind = CouiTextKind.ItemSummary,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                    SheetButtons(
                        primary = "检查中…", primaryEnabled = false, onPrimary = {},
                        secondary = "取消", onSecondary = { c.dismissSheet() },
                    )
                }
                UpdatePhase.LATEST -> {
                    Text(
                        text = "已是最新版本",
                        kind = CouiTextKind.SheetTitle,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                    )
                    Text(
                        text = "当前 " + c.versionName + "，不用更新。新版本发布后会在这里提示。",
                        kind = CouiTextKind.ItemSummary,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 18.dp),
                    )
                    SheetButtons(
                        primary = "重新检查", primaryEnabled = true, onPrimary = { c.startCheck() },
                        secondary = "知道了", onSecondary = { c.dismissSheet() },
                    )
                }
                UpdatePhase.UPDATE, UpdatePhase.DOWNLOADING, UpdatePhase.PICKING, UpdatePhase.ERROR -> {
                    val r = c.release
                    if (c.phase == UpdatePhase.ERROR && r == null) {
                        Text(
                            text = "检查失败",
                            kind = CouiTextKind.SheetTitle,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                        )
                        Text(
                            text = c.errorMessage,
                            kind = CouiTextKind.ItemSummary,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 18.dp),
                        )
                        SheetButtons(
                            primary = "重试", primaryEnabled = true, onPrimary = { c.startCheck() },
                            secondary = "去发布页", onSecondary = { c.openReleasesPage() },
                        )
                    } else {
                        if (r != null) {
                            Text(
                                text = "v" + r.version,
                                kind = CouiTextKind.HomeTitle,
                                color = scheme.accent,
                            )
                            ReleaseMeta(r)
                        }
                        when (c.phase) {
                            UpdatePhase.PICKING -> {
                                Text(
                                    text = "正在选择下载线路\n\n会自动挑 Gitee 与 GitHub 里响应最快的一条，不用你选。",
                                    kind = CouiTextKind.ItemSummary,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                                SheetButtons(
                                    primary = "请稍候…", primaryEnabled = false, onPrimary = {},
                                    secondary = "取消", onSecondary = { c.dismissSheet() },
                                )
                            }
                            UpdatePhase.DOWNLOADING -> {
                                if (r != null) {
                                    Text(
                                        text = "正在下载 v" + r.version,
                                        kind = CouiTextKind.ItemTitle,
                                        color = scheme.onSurface,
                                        modifier = Modifier.padding(vertical = 12.dp),
                                    )
                                }
                                // 下载进度条：直接套 COUI ProgressBar（参考项目同款样式），不再自绘
                                if (Build.VERSION.SDK_INT >= 33) {
                                    ProgressBar(
                                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                        progress = c.progressPct / 100f,
                                        playing = true,
                                        showConicLight = true,
                                        dark = dark,
                                        color = scheme.accent,
                                    )
                                } else {
                                    // Android 12（API 31/32）没有 COUI ProgressBar 依赖的接口 → 简易条兜底
                                    Box(
                                        Modifier.fillMaxWidth().height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(scheme.outlineVariant),
                                    ) {
                                        Box(
                                            Modifier.fillMaxWidth(c.progressPct / 100f).height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(scheme.accent),
                                        )
                                    }
                                }
                                Text(
                                    text = c.progressText,
                                    kind = CouiTextKind.GroupFooter,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                )
                                Text(
                                    text = "下载在后台进行，关掉这个面板也不会中断；完成后会直接打开安装程序。",
                                    kind = CouiTextKind.GroupFooter,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 16.dp),
                                )
                                SheetButtons(
                                    primary = "后台下载", primaryEnabled = true, onPrimary = { c.dismissSheet() },
                                    secondary = "取消下载", onSecondary = { c.cancelDownload() },
                                )
                            }
                            UpdatePhase.ERROR -> {
                                Text(
                                    text = c.errorMessage,
                                    kind = CouiTextKind.ItemSummary,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 16.dp),
                                )
                                SheetButtons(
                                    primary = "重试", primaryEnabled = true,
                                    onPrimary = {
                                        if (r != null) c.startDownload() else c.startCheck()
                                    },
                                    secondary = "去发布页", onSecondary = { c.openReleasesPage() },
                                )
                            }
                            else -> { // UPDATE
                                if (r != null) NotesBox(c.plainNotes(r.notes))
                                SheetButtons(
                                    primary = if (c.downloaded) "安装更新" else "立即更新",
                                    primaryEnabled = true,
                                    onPrimary = { if (c.downloaded) c.doInstall() else c.startDownload() },
                                    secondary = "稍后", onSecondary = { c.dismissSheet() },
                                )
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    }
}

/** 版本号 / 元信息 / 分割线 / 更新说明。 */
@Composable
private fun ReleaseMeta(r: Updater.Release) {
    val scheme = CouiTheme.colorScheme
    val bits = ArrayList<String>()
    val date = Updater.dateText(r.publishedAt)
    if (date.isNotEmpty()) bits.add(date)
    val size = Updater.sizeText(r.size)
    if (size.isNotEmpty()) bits.add(size)
    Text(
        text = bits.joinToString(" · "),
        kind = CouiTextKind.GroupFooter,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.6f)))
}

@Composable
private fun NotesBox(notes: String) {
    val scheme = CouiTheme.colorScheme
    Text(
        text = notes,
        kind = CouiTextKind.ItemSummary,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 18.dp),
    )
}

@Composable
private fun SheetButtons(
    primary: String,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
    secondary: String,
    onSecondary: () -> Unit,
) {
    val dark = CouiTheme.isDark
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = onPrimary,
            enabled = primaryEnabled,
            dark = dark,
            style = CouiButtonStyle.Primary,
        ) {
            Text(text = primary, kind = CouiTextKind.Button)
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = onSecondary,
            dark = dark,
            style = CouiButtonStyle.Secondary,
        ) {
            Text(text = secondary, kind = CouiTextKind.Button)
        }
    }
}

/** 启动自动检查发现新版本后的提醒面板（立即更新 / 稍后 / 忽略此版本）。 */
@Composable
private fun CouiUpdatePrompt(c: CouiUpdateController) {
    val dark = CouiTheme.isDark
    val scheme = CouiTheme.colorScheme
    val visible = c.promptVisible
    val r = c.promptRelease
    BottomSheet(
        visible = visible,
        onDismissRequest = { c.dismissPrompt() },
        dark = dark,
        colors = CouiSheetDefaults.colors(dark),
        themeTint = Color.Transparent,
        showDragHandle = true,
        titleContent = {
            Text(
                text = "发现新版本",
                kind = CouiTextKind.SheetTitle,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
    ) {
        if (r != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "v" + r.version, kind = CouiTextKind.HomeTitle, color = scheme.accent)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "当前 " + c.versionName,
                        kind = CouiTextKind.GroupFooter,
                        color = scheme.onSurfaceVariant,
                    )
                }
                val bits = ArrayList<String>()
                val date = Updater.dateText(r.publishedAt)
                if (date.isNotEmpty()) bits.add(date)
                val size = Updater.sizeText(r.size)
                if (size.isNotEmpty()) bits.add(size)
                if (bits.isNotEmpty()) {
                    Text(
                        text = bits.joinToString(" · "),
                        kind = CouiTextKind.GroupFooter,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                    )
                }
                Text(
                    text = c.plainNotes(r.notes),
                    kind = CouiTextKind.ItemSummary,
                    color = scheme.onSurfaceVariant,
                    maxLines = 6,
                    modifier = Modifier.padding(bottom = 18.dp),
                )
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { c.openPromptRelease(r) },
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    Text(text = "立即更新", kind = CouiTextKind.Button)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = { c.dismissPrompt() },
                        dark = dark,
                        style = CouiButtonStyle.Secondary,
                    ) {
                        Text(text = "稍后", kind = CouiTextKind.Button)
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = { c.ignorePromptVersion() },
                        dark = dark,
                        style = CouiButtonStyle.Secondary,
                    ) {
                        Text(text = "忽略此版本", kind = CouiTextKind.Button)
                    }
                }
            }
        }
    }
}

/** 安装未知应用权限引导：套用统一的中性配色 COUI Dialog。 */
@Composable
private fun CouiUpdatePermissionDialog(c: CouiUpdateController) {
    val dark = CouiTheme.isDark
    val windowBackdrop = rememberCouiWindowBackdrop()
    val material: CouiDialogMaterial? = if (
        windowBackdrop != null && CouiDialogDefaults.isMaterialSupported()
    ) CouiDialogDefaults.material(dark) else null
    Dialog(
        visible = c.permissionGuide,
        onDismissRequest = { c.permissionGuide = false },
        title = "还要允许安装应用",
        message = "系统里得先允许「掌上唐师」安装应用，装更新时才不会卡住。\n\n点「去开启」打开开关，回到这里再点一次即可。",
        confirmAction = CouiDialogAction(
            text = "去开启",
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(dark),
            onClick = {
                c.permissionGuide = false
                c.openInstallSettings()
            },
        ),
        dismissAction = CouiDialogAction(
            text = "稍后",
            onClick = { c.permissionGuide = false },
        ),
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        material = material,
        backdrop = windowBackdrop,
        themeTint = Color.Transparent,
        properties = DialogProperties(usePlatformDefaultWidth = false, windowTitle = "安装权限"),
    )
}
