package com.tstc.zstangshi.coui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.theme.CouiTheme
import kotlin.math.roundToInt

/**
 * 参考项目「标准弹窗」：与 demo 的 DemoPickerDialog / DialogSample 同一写法。
 *
 * - 圆角、标题字重、内容留白、按钮排布与按钮材质全部交给 COUI [Dialog] 默认值，
 *   不再自造卡片、自加背景或内边距；
 * - 背景使用 COUI 原生中性配色 [CouiDialogDefaults.colors]（浅色白 / 深色 #1E1E1E），
 *   不再跟随主题色 surface；材质染色关闭（themeTint 透明），模糊只压暗 + 模糊宿主窗口，
 *   不叠加主题强调色；
 * - 与参考项目一致：API 33+ 且宿主提供了窗口背景源（[CouiHost] 的 ProvideCouiMenuBackdrop）时
 *   启用 [CouiDialogDefaults.material] 模糊玻璃材质（mix + blend 叠色），否则退回中性纯色；
 * - 宿主通过 [visible] 控制显隐，库负责保留退场动画窗口；草稿值由调用方持有。
 */
@Composable
internal fun CouiZstsDialog(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    confirmAction: CouiDialogAction,
    modifier: Modifier = Modifier,
    placement: CouiDialogPlacement = CouiDialogPlacement.Bottom,
    message: String? = null,
    dismissAction: CouiDialogAction? = CouiDialogAction(text = "取消", onClick = onDismissRequest),
    /** 平板上按屏幕高度自动增高（宽度不变）；仅日历选择这类高内容弹窗传 true。 */
    expandHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val dark = CouiTheme.isDark
    val windowBackdrop = rememberCouiWindowBackdrop()
    val material: CouiDialogMaterial? = if (
        windowBackdrop != null && CouiDialogDefaults.isMaterialSupported()
    ) CouiDialogDefaults.material(dark) else null
    Dialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        visible = visible,
        placement = placement,
        title = title,
        message = message,
        confirmAction = confirmAction,
        dismissAction = dismissAction,
        dark = dark,
        colors = CouiDialogDefaults.colors(dark),
        material = material,
        backdrop = windowBackdrop,
        themeTint = Color.Transparent,
        properties = DialogProperties(usePlatformDefaultWidth = false, windowTitle = title),
        expandHeight = expandHeight,
        content = content,
    )
}


/**
 * 页面是原生 View / WebView、又需要 COUI 弹窗模糊玻璃材质时的窗口背景源宿主。
 *
 * 在 1×1 的 ComposeView 里用 [requiredSize] 撑出整窗大小的背景源节点，把调用方用
 * PixelCopy 抓到的页面快照画进 [rememberCouiBackdrop]，再通过 [ProvideCouiMenuBackdrop]
 * 提供给里面的 Dialog / BottomSheet / SingleChoiceDialog（它们的默认参数就会启用
 * CouiDialogDefaults.material / CouiSheetDefaults.material）。
 * 注意：`.couiBackdrop(...)` 必须在 `.drawBehind { version }` 外面，先录快照再画自己；
 * 反过来写的话录到的是空内容，弹窗材质会退化成纯色表面。
 */
@Composable
internal fun CouiWindowBackdropHost(
    snapshot: ImageBitmap?,
    version: Int,
    widthPx: Int,
    heightPx: Int,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val scheme = CouiTheme.colorScheme
    val backdrop = rememberCouiBackdrop(
        diagnosticName = "window-snapshot",
        drawSource = {
            val img = snapshot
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
    if (widthPx > 0 && heightPx > 0) {
        Box(
            Modifier
                .requiredSize(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
                .couiBackdrop(backdrop)
                .drawBehind { version },
        )
    }
    ProvideCouiMenuBackdrop(backdrop) {
        content()
    }
}
