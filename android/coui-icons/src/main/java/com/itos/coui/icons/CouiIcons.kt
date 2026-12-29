package com.itos.coui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.itos.coui.R as CouiR

/**
 * COUI 的矢量图标（按掌上唐师实际用到的子集精简，原完整图标集见 COUI-Kit 上游）。
 * 使用 [com.itos.coui.icon.Icon] 显示，传入 `tint = Color.Unspecified` 可保留图标原色。
 * 需要新图标时：从上游 coui-icons 模块补回对应 `coui_*.xml`（含 drawable-night 变体）
 * 与这里 getter 即可。
 */
object CouiIcons {

    private object Monochrome {
        val Back: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_back_filled)

        val Next: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_next_filled)

        val Popup: ImageVector
            @Composable get() = couiIconResource(CouiR.drawable.coui_pop_up_next)

        val Close: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_close_filled)

        val Add: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_add_filled)

        val More: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_more_outlined)
    }

    object Filled {
        /** com.android.settings:drawable/coui_back_arrow_normal。 */
        val Back: ImageVector
            @Composable get() = Monochrome.Back

        /** com.android.settings:drawable/coui_btn_next_normal。 */
        val Next: ImageVector
            @Composable get() = Monochrome.Next

        /** 设置选择行和子菜单使用的上下双箭头。颜色由调用方指定。 */
        val Popup: ImageVector
            @Composable get() = Monochrome.Popup

        /** com.android.settings:drawable/ic_close。 */
        val Close: ImageVector
            @Composable get() = Monochrome.Close

        /** com.coloros.alarmclock:drawable/color_floating_button_icon_add。 */
        val Add: ImageVector
            @Composable get() = Monochrome.Add

        val Wallet: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_wallet_filled)

        /** com.oplus.securitypermission:drawable/permission_list_ic_contactsgroup_default。 */
        val Users: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_users_filled)

        val Certificate: ImageVector
            @Composable get() = couiIconResource(R.drawable.coui_certificate_filled)

        val More: ImageVector
            @Composable get() = Monochrome.More
    }

    object Outlined {
        /** 设置选择行和子菜单使用的上下双箭头。颜色由调用方指定。 */
        val Popup: ImageVector
            @Composable get() = Monochrome.Popup
    }
}
