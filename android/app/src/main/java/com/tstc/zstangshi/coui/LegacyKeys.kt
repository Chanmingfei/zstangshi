package com.tstc.zstangshi.coui

/**
 * 从旧版 FeatureActivity / TimetableSettingsActivity / HomePage 抽出来的常量与脏标记：
 * 这些 key 被 COUI 成绩 / 学分绩点 / 选课页以及课表设置页共用，旧版页面归档到 old/ 后仍需要它们。
 */
object LegacyKeys {

    // ── 教务功能页的本地快照 key（原 FeatureActivity.T_*） ──
    const val T_GRADES = "grades"
    const val T_GPA = "gpa"
    const val T_SELECTION = "selection"
    const val T_RECOMMEND = "recommend"

    /** 旧课表设置页的 requestCode（原 TimetableSettingsActivity.REQ）。 */
    const val REQ_TIMETABLE_SETTINGS = 9411

    // ── 校园卡余额 / 绑定状态变化后的脏标记（原 HomePage.markWanxiaoDirty） ──
    @Volatile
    private var wxDirty = false

    @JvmStatic
    fun markWanxiaoDirty() {
        wxDirty = true
    }

    @JvmStatic
    fun consumeWanxiaoDirty(): Boolean {
        val v = wxDirty
        wxDirty = false
        return v
    }
}
