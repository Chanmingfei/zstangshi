package com.tstc.zstangshi.coui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.topappbar.ProvideCouiTopAppBarBlur

/**
 * COUI 页面宿主壳：与参考项目 DemoHostActivity 的根装配逐项一致。
 *
 * - [ProvideCouiTopAppBarBlur]：顶栏渐隐模糊默认走 Compose 渐进模糊（与参考 demo 默认一致，
 *   `composeProgressiveBlur = true`）；换后端可改这里的参数。
 * - [ProvideCouiMenuBackdrop]（isolateContent = false）：把整页内容录成窗口采样源，
 *   弹窗、BottomSheet、菜单与顶栏按钮通过 `rememberCouiWindowBackdrop()` 采样宿主窗口，
 *   在 API 33+ 上呈现参考项目的模糊玻璃材质（mix + blend 叠色）。
 *   内容根挂上 `windowSource` 修饰符；页面自身仍须保持不透明底色。
 */
@Composable
internal fun CouiHost(content: @Composable () -> Unit) {
    ProvideCouiTopAppBarBlur(useComposeBlur = true) {
        ProvideCouiMenuBackdrop(isolateContent = false) { windowSource ->
            Box(Modifier.fillMaxSize().then(windowSource)) { content() }
        }
    }
}
