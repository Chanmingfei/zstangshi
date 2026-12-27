package com.tstc.zstangshi.coui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.Dialog
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.theme.CouiTheme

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
    message: String? = null,
    dismissAction: CouiDialogAction? = CouiDialogAction(text = "取消", onClick = onDismissRequest),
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
        content = content,
    )
}
