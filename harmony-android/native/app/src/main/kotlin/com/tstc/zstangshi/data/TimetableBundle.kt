package com.tstc.zstangshi.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 课表备份包：一个 JSON 文件装下所有本地课表 + 当前选中的那份 + 作息时间。
 *
 * 用系统文件选择器导出 / 导入（SAF），不依赖第三方库，也不需要 FileProvider。
 * 导入时按 id 覆盖同名课表，其余保留 —— 用户可以把备份发到另一台设备接着用。
 */
class TimetableBundle {

    @JvmField var activeId: String = ""
    @JvmField var schedule: ScheduleSettings? = null
    @JvmField var timetables: MutableList<Timetable> = ArrayList()

    @Throws(Exception::class)
    fun toJson(): String {
        val root = JSONObject()
        root.put("app", "zstangshi")
        root.put("schemaVersion", VERSION)
        root.put("activeId", activeId)
        root.put("exportedAt", System.currentTimeMillis())
        schedule?.let { root.put("schedule", it.toJson()) }
        val arr = JSONArray()
        for (t in timetables) arr.put(t.toJson())
        root.put("timetables", arr)
        return root.toString(2)
    }

    /** 写入本地存储，返回导入的课表份数。 */
    fun apply(store: Store): Int {
        for (t in timetables) {
            if (t.semester.id.isEmpty()) continue
            store.saveTimetableKeepActive(t, false)
        }
        if (schedule != null) store.saveSchedule(schedule)
        var active = activeId
        if (active.isEmpty() || timetables.none { it.semester.id == active }) {
            active = timetables.firstOrNull()?.semester?.id ?: ""
        }
        if (active.isNotEmpty()) store.setActiveSemester(active)
        return timetables.size
    }

    companion object {
        const val VERSION = 1

        @JvmStatic
        @Throws(Exception::class)
        fun fromJson(json: String): TimetableBundle {
            val root = JSONObject(json)
            val ver = root.optInt("schemaVersion", 0)
            if (ver > VERSION) throw Exception("备份版本 $ver 高于当前 App 支持版本")
            val b = TimetableBundle()
            b.activeId = root.optString("activeId", "")
            val so = root.optJSONObject("schedule")
            if (so != null) b.schedule = ScheduleSettings.fromJson(so)
            val arr = root.optJSONArray("timetables") ?: throw Exception("文件里没有课表数据")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                b.timetables.add(Timetable.fromJson(o))
            }
            if (b.timetables.isEmpty()) throw Exception("文件里没有有效课表")
            return b
        }

        @JvmStatic
        @Throws(Exception::class)
        fun fromStore(store: Store): TimetableBundle {
            val b = TimetableBundle()
            b.activeId = store.activeSemester()
            b.schedule = store.schedule()
            b.timetables = store.timetableList()
            return b
        }
    }
}
