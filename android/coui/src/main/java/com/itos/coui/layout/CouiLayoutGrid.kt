package com.itos.coui.layout

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** 原厂 LayoutGridSystem。矮横窗和较窄的竖屏折叠窗口仍使用八列。 */
internal enum class CouiLayoutGrid(val columns: Int, val margin: Dp, val gutter: Dp) {
    Compact(4, 16.dp, 8.dp),
    Medium(8, 24.dp, 8.dp),
    Expanded(12, 40.dp, 12.dp);

    companion object {
        fun forWindow(window: DpSize): CouiLayoutGrid = when {
            window.width < 600.dp -> Compact
            window.width < 840.dp || window.height < 480.dp -> Medium
            window.height >= 900.dp && window.height > window.width && window.width < 960.dp -> Medium
            else -> Expanded
        }
    }
}
