package com.tstc.zstangshi.coui

import androidx.compose.ui.unit.dp

/**
 * 平板 / 大屏适配工具（按窗口尺寸而非设备型号判断）。
 *
 * 主界面导航形态只看「当前窗口的形状」：
 *  - 宽度 > 高度（横屏 / 宽窗口）：底栏改成左侧竖排液态玻璃胶囊（[TabletRailWidth] 宽），
 *    页面在右侧按正常宽度铺满；
 *  - 高度 ≥ 宽度（竖屏 / 窄窗口）：底栏在底部横排，页面按手机样式全宽铺满。
 *
 * 所有页面（主界面与二级页）一律按窗口宽度铺满，不再做居中的 760dp 限宽：
 * 限宽会让两侧留白区域收不到手势（侧边滑动页面无反应），也与主界面 / 实时公交不一致。
 * 平板上唯一保留的自适应是日历选择弹窗按屏高增高（见 CouiDialogWindow 的 expandHeight）。
 */

/** 主界面左侧竖排胶囊底栏占用的宽度（横屏 / 宽窗口时页面从它右侧开始）。 */
internal val TabletRailWidth = 84.dp
