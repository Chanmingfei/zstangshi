package com.itos.coui.chip

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiStateProgress
import com.itos.coui.effect.couiControlFeedback
import com.itos.coui.effect.couiFocusOutline
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.ProvideCouiContent

/**
 * 轻点标签调用 [onClick]，拖动达到触摸阈值后接管手势，松手回弹。
 * 背景、按压蒙层、内容裁剪和焦点描边共用 [shape]，默认使用 [CouiCapsuleShape]。
 * [icon] 与 [label] 共享内容色，默认排版由 [CouiChipDefaults.textStyle] 提供。
 * COUI 文字可使用 [CouiTextKind.Chip] 获得单行省略。
 */
@Composable
fun Chip(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
    dark: Boolean = CouiTheme.isDark,
    colors: CouiChipColors = CouiChipDefaults.colors(dark),
    shape: Shape = CouiCapsuleShape,
    icon: (@Composable () -> Unit)? = null,
    label: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val mask = remember(enabled) { CouiStateProgress() }
    DisposableEffect(mask) { onDispose { mask.dispose() } }
    Row(
        modifier = modifier
            .sizeIn(minWidth = 52.dp, minHeight = 32.dp, maxWidth = 300.dp)
            .couiTouchMotion(motion, enabled, cancelOnConsumedMove = false, consumeDrag = true)
            .couiPressMotion(press, enabled, cancelOnConsumedMove = false) { pressed ->
                mask.setActive(pressed, minimumPress = true)
            }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled,
                role = Role.Button, onClick = onClick)
            .graphicsLayer {
                scaleX = motion.scaleX.value + press.scale.value - 1f
                scaleY = motion.scaleY.value + press.scale.value - 1f
                translationX = motion.translationX.value
                translationY = motion.translationY.value
            }
            .couiFocusOutline(interaction, enabled, colors.focusOutline, shape)
            .clip(shape)
            .background(if (enabled) colors.container else colors.disabledContainer)
            .couiControlFeedback(dark, interaction, enabled, mask.progress)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProvideCouiContent(
            color = if (enabled) colors.content else colors.disabledContent,
            textStyle = CouiChipDefaults.textStyle(),
        ) {
            if (icon != null) Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { icon() }
            Box(Modifier.widthIn(max = 200.dp), contentAlignment = Alignment.Center) { label() }
        }
    }
}

/** [Chip] 的常规、禁用和焦点配色。 */
@Immutable
data class CouiChipColors(
    val container: Color,
    val content: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
    val focusOutline: Color,
)

/** 搜索历史文字标签的主题配色与排版。 */
object CouiChipDefaults {
    @Composable
    fun colors(dark: Boolean = CouiTheme.isDark): CouiChipColors {
        val theme = CouiTheme.colorSchemeFor(dark)
        // 保留原厂 Container4 和禁用态 Container8 的透明度，色相跟随宿主。
        return CouiChipColors(
            container = theme.onSurface.copy(alpha = if (dark) 0x1A / 255f else 0x0A / 255f),
            content = theme.onSurface,
            disabledContainer = theme.onSurface.copy(alpha = if (dark) 0x1A / 255f else 0x14 / 255f),
            disabledContent = theme.onSurface.copy(alpha = if (dark) 0x29 / 255f else 0x42 / 255f),
            focusOutline = theme.accentOnSurface.copy(alpha = .4f),
        )
    }

    @Composable
    fun textStyle(): TextStyle = rememberCouiTextStyle(CouiTextKind.Chip)
}
