package com.tstc.zstangshi.data

/**
 * 教务课表与本地数据的合并。
 *
 * 口径（与「我的 → 同步课表」的说明一致）：
 *   - **教务是权威**：教务返回的课程一律以新数据为准，本地对教务课的修改会被覆盖；
 *   - **手工添加的课程永不删除**：`source=custom`（key 前缀 `custom_`）的课是用户自己录的，
 *     教务里本来就没有，同步时追加回去；
 *   - **手动调整（停课 / 调课 / 放假 / 补课）保留**：教务接口不返回这些，属于纯本地数据。
 *
 * 只用于「同一份账号的课表刷新」（同步按钮、开机自动同步）。
 * **切换账号是另一种口径：整体覆盖，不保留任何本地课程** —— 那种场景不要调这里。
 */
object TimetableMerge {

    /** 课表在功能页被导入 / 改过后置脏；主界面 onResume 消费它刷新各页。 */
    @Volatile
    private var dirty = false

    @JvmStatic
    fun markDirty() {
        dirty = true
    }

    @JvmStatic
    fun consumeDirty(): Boolean {
        val d = dirty
        dirty = false
        return d
    }

    /**
     * 把 [local] 里的手工课程与手动调整并进 [fresh]（教务新抓的课表），原地修改 [fresh]。
     *
     * @return 保留的手工课程数量（用于提示文案）
     */
    @JvmStatic
    fun keepManual(fresh: Timetable, local: Timetable?): Int {
        if (local == null) return 0

        val knownKeys = HashSet<String>()
        for (c in fresh.courses) {
            if (c.key.isNotEmpty()) knownKeys.add(c.key)
        }

        var kept = 0
        for (c in local.courses) {
            if (!isManual(c)) continue
            // 同一个 key 已存在（理论上不会，防御）
            if (c.key.isNotEmpty() && knownKeys.contains(c.key)) continue
            // 教务里已经有完全一样的课（同名 + 同节次），不再重复铺一份
            if (duplicatedIn(fresh, c)) continue
            fresh.courses.add(c)
            if (c.key.isNotEmpty()) knownKeys.add(c.key)
            kept++
        }

        // 停课 / 调课 / 放假 / 补课：教务不返回，属于本地数据，同步时保留
        for (a in local.adjusts) {
            if (fresh.adjusts.any { it.sameAs(a) }) continue
            if (a.id.isNotEmpty() && fresh.adjusts.any { it.id == a.id }) continue
            fresh.adjusts.add(a)
        }

        return kept
    }

    /**
     * 覆盖导入：把目标课表清空后换成教务课程（ semester 信息保留，用户选的课表不变）。
     */
    @JvmStatic
    fun overwriteCourses(target: Timetable, fresh: Timetable): Int {
        target.courses.clear()
        target.adjusts.clear()
        for (c in fresh.courses) target.courses.add(copyCourse(c))
        for (a in fresh.adjusts) target.adjusts.add(a)
        return target.courses.size
    }

    /**
     * 合并导入：保留本地课程；教务课与本地课 key / 同名同时段重合时合并显示，
     * 不重合的并列追加。返回实际新增的教务课数量。
     */
    @JvmStatic
    fun mergeCourses(target: Timetable, fresh: Timetable): Int {
        var added = 0
        for (incoming in fresh.courses) {
            val existing = target.courses.firstOrNull { sameCourse(it, incoming) }
            if (existing == null) {
                target.courses.add(copyCourse(incoming))
                added++
                continue
            }
            // 同一门课：把教务带来的时段并进去，重复的节次不铺两份
            for (s in incoming.sessions) {
                val dup = existing.sessions.any {
                    it.dayOfWeek == s.dayOfWeek && it.startSection == s.startSection &&
                        it.endSection == s.endSection
                }
                if (!dup) existing.sessions.add(s.copy())
            }
            if (existing.teacher.isEmpty()) existing.teacher = incoming.teacher
            if (existing.credit == 0.0) existing.credit = incoming.credit
        }
        for (a in fresh.adjusts) {
            if (target.adjusts.any { it.sameAs(a) }) continue
            target.adjusts.add(a)
        }
        return added
    }

    private fun sameCourse(a: Timetable.Course, b: Timetable.Course): Boolean {
        if (a.key.isNotEmpty() && a.key == b.key) return true
        if (a.name != b.name) return false
        for (sa in a.sessions) {
            for (sb in b.sessions) {
                if (sa.dayOfWeek == sb.dayOfWeek && sa.startSection == sb.startSection &&
                    sa.endSection == sb.endSection
                ) return true
            }
        }
        return false
    }

    private fun copyCourse(c: Timetable.Course): Timetable.Course {
        return try {
            Timetable.Course.fromJson(c.toJson())
        } catch (ignored: Exception) {
            c
        }
    }

    /** 用户手工录入的课程（兼容早期数据只写了 key 没写 source 的情况）。 */
    @JvmStatic
    fun isManual(c: Timetable.Course): Boolean {
        return c.source == Timetable.SOURCE_CUSTOM || c.key.startsWith("custom_")
    }

    /** [fresh] 里是否已有同名且同时段的课。 */
    private fun duplicatedIn(fresh: Timetable, c: Timetable.Course): Boolean {
        if (c.sessions.isEmpty()) return false
        for (g in fresh.courses) {
            if (g.name != c.name) continue
            for (gs in g.sessions) {
                for (cs in c.sessions) {
                    if (gs.dayOfWeek == cs.dayOfWeek &&
                        gs.startSection == cs.startSection &&
                        gs.endSection == cs.endSection
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }
}
