package com.tstc.zstangshi.ui

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/**
 * 安全版 edge-to-edge：鸿蒙兼容层上个别窗口 API 缺失时不让 Activity 启动直接崩，
 * 失败就退回普通全屏（页面内容仍能正常显示）。标准版行为与原 `enableEdgeToEdge()` 完全一致。
 */
internal fun ComponentActivity.safeEnableEdgeToEdge() {
    try {
        enableEdgeToEdge()
    } catch (_: Throwable) {
    }
}
