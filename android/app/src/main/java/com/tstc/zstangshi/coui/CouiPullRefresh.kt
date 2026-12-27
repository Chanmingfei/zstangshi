package com.tstc.zstangshi.coui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * COUI 风格下拉刷新容器（与首页 HomePage 同一套手感，供成绩 / 学分绩点等长页面复用）。
 *
 * - 顶部继续下拉带 0.5 阻尼、封顶 100dp、56dp 触发；下拉时整块内容随手指下移，
 *   指示器浮在露出的空隙中（圆环进度 + 文案：下拉刷新 · 松手刷新 · 正在刷新…）。
 * - 松手达到阈值调用 [onRefresh]，指示器由外部 [refreshing] 驱动旋转；外部刷新结束
 *   （[refreshing] 变回 false）后内容自动回弹。
 * - [canPull] 用于大标题折叠顶栏：顶栏未展开（collapsedFraction > 0）时下拉先交给外层
 *   顶栏折叠行为把标题展开，完全展开后才开始积累下拉距离。
 * - [indicatorTop] 是指示器的基准位置（内容区顶部留白，通常是顶栏当前高度），用 lambda 在绘制阶段读取。
 */
@Composable
internal fun CouiPullRefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTop: () -> Dp = { 0.dp },
    canPull: () -> Boolean = { true },
    onContentScroll: () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val triggerPx = with(density) { 56.dp.toPx() }
    val maxPullPx = with(density) { 100.dp.toPx() }
    val pullPx = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val refreshingState = rememberUpdatedState(refreshing)
    val canPullState = rememberUpdatedState(canPull)
    val refreshState = rememberUpdatedState(onRefresh)
    val scrollState = rememberUpdatedState(onContentScroll)
    val indicatorTopState = rememberUpdatedState(indicatorTop)

    fun settle(to: Float) {
        val from = pullPx.floatValue
        settleJob?.cancel()
        if (from == to) return
        settleJob = scope.launch {
            animate(
                initialValue = from,
                targetValue = to,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
            ) { value, _ ->
                pullPx.floatValue = value
                scrollState.value()
            }
        }
    }

    // 外部刷新结束：指示器收起 + 内容回弹
    LaunchedEffect(refreshing) {
        if (!refreshing) settle(0f)
    }

    val pullConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f &&
                    pullPx.floatValue > 0f && !refreshingState.value
                ) {
                    settleJob?.cancel()
                    val next = (pullPx.floatValue + available.y).coerceAtLeast(0f)
                    val consumed = next - pullPx.floatValue
                    pullPx.floatValue = next
                    scrollState.value()
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f &&
                    !refreshingState.value && canPullState.value()
                ) {
                    settleJob?.cancel()
                    pullPx.floatValue = (pullPx.floatValue + available.y * 0.5f).coerceAtMost(maxPullPx)
                    scrollState.value()
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val px = pullPx.floatValue
                if (px > 0f && !refreshingState.value) {
                    if (px >= triggerPx && canPullState.value()) {
                        settle(triggerPx)
                        refreshState.value()
                        // 兜底：外部没有进入刷新态（例如正在加载中被忽略）时自动回弹
                        scope.launch {
                            delay(600L)
                            if (!refreshingState.value) settle(0f)
                        }
                    } else {
                        settle(0f)
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Box(modifier) {
        content(
            Modifier
                .nestedScroll(pullConnection)
                .graphicsLayer { translationY = pullPx.floatValue },
        )
        CouiPullRefreshIndicator(
            pullPx = { pullPx.floatValue },
            triggerPx = triggerPx,
            refreshing = refreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val band = if (refreshing) triggerPx else pullPx.floatValue
                    translationY = indicatorTopState.value().toPx() +
                        ((band - 22.dp.toPx()) / 2f).coerceAtLeast(0f)
                },
        )
    }
}

/**
 * 下拉刷新指示：圆环进度 / 旋转 + 文案（下拉刷新 · 松手刷新 · 正在刷新…），与首页同款。
 *
 * 跟手阶段进度只在 graphicsLayer / Canvas 绘制回调里读状态，不重组整页；
 * 只有「是否露出」「是否达到松手阈值」「是否正在刷新」这些布尔切换才触发重组。
 */
@Composable
internal fun CouiPullRefreshIndicator(
    pullPx: () -> Float,
    triggerPx: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val shown by remember { derivedStateOf { refreshing || pullPx() > 0.5f } }
    if (!shown) return
    val armed by remember { derivedStateOf { !refreshing && pullPx() >= triggerPx } }
    val scheme = CouiTheme.colorScheme
    val rotate = if (refreshing) {
        rememberInfiniteTransition(label = "pull_refresh").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "pull_refresh_rotate",
        ).value
    } else 0f
    Row(
        modifier = modifier.graphicsLayer {
            alpha = if (refreshing) 1f else (pullPx() / (triggerPx * 0.6f)).coerceIn(0f, 1f)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val progress = if (refreshing) 1f else (pullPx() / triggerPx).coerceIn(0f, 1f)
            val stroke = 2.2.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = scheme.outlineVariant,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            drawArc(
                color = scheme.accent,
                startAngle = if (refreshing) rotate else -90f,
                sweepAngle = if (refreshing) 270f else 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (refreshing) "正在刷新…" else if (armed) "松手刷新" else "下拉刷新",
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
        )
    }
}
