package com.tstc.zstangshi.coui

import androidx.annotation.RequiresApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.floatingactionbutton.Fab

/** 圆形文字悬浮按钮的渲染器：提前 remember，避免按钮首次出现时现场编译材质着色器。 */
@RequiresApi(34)
@Composable
fun rememberCouiRoundFabRenderer(): CouiFloatingRenderer =
    remember { CouiFloatingRenderer.standalone() }

@Composable
private fun RoundFabLabel(label: String) {
    BasicText(
        text = label,
        style = TextStyle(
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
}

/** 主题色圆形 COUI 悬浮按钮：内部放一个放大的单字标签（如「今」「本」）。 */
@RequiresApi(34)
@Composable
fun CouiRoundFab(
    modifier: Modifier = Modifier,
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    label: String,
    onClick: () -> Unit,
) {
    Fab(
        modifier = modifier,
        backdrop = backdrop,
        renderer = renderer,
        onClick = onClick,
    ) {
        RoundFabLabel(label)
    }
}

/**
 * 不显式传 backdrop 的重载：在 COUI `Scaffold` 的 `floatingActionButton` 槽位（或其它
 * 提供 `ProvideCouiBackdrop` 的作用域）内使用，由作用域提供页面背景源。
 */
@RequiresApi(34)
@Composable
fun CouiRoundFab(
    modifier: Modifier = Modifier,
    renderer: CouiFloatingRenderer,
    label: String,
    onClick: () -> Unit,
) {
    Fab(
        modifier = modifier,
        renderer = renderer,
        onClick = onClick,
    ) {
        RoundFabLabel(label)
    }
}
