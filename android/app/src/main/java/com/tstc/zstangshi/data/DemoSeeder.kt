package com.tstc.zstangshi.data

import android.content.Context
import com.tstc.zstangshi.BuildConfig
import com.tstc.zstangshi.jw.JwApi
import org.json.JSONArray
import org.json.JSONObject

/**
 * README 截图专用的「演示账号」数据（仅 ZSTS_DEMO=1 构建时生效）。
 *
 * 全部为虚构数据：姓名、学号、成绩、校园卡余额与流水、班级课表均不对应任何真实用户；
 * 演示版使用独立 applicationId（com.tstc.zstangshi.demo），与正式版数据完全隔离。
 */
object DemoSeeder {

    const val NAME = "林知夏"
    const val STUDENT_NO = "2024010812"
    const val SEMESTER_ID = "2026-2027-1"
    const val SEMESTER_NAME = "2026-2027 学年第一学期"

    /** 演示版首次启动写入本地快照；已写入过则不重复覆盖。 */
    @JvmStatic
    fun ensure(context: Context) {
        if (!BuildConfig.DEMO_MODE) return
        val app = context.applicationContext
        val flag = app.getSharedPreferences("zsts_demo", Context.MODE_PRIVATE)
        if (flag.getBoolean("seeded", false)) return

        val store = Store(app)
        store.acceptLegal()
        store.saveLogin(STUDENT_NO, "demo-only-password")
        store.setStudentName(NAME, STUDENT_NO)
        store.setAutoLogin(false)
        store.setRememberPwd(true)
        store.setThemeMode(Store.THEME_LIGHT)
        store.setThemeColor("sky_blue")
        // 快照时间晚于登录时间，进页只读本地缓存，不会拿虚构账号去打真实教务接口
        store.setLoginAt(0L)
        store.setXuegongDenied(true)

        store.saveTimetable(demoTimetable())
        store.saveFeature("grades", gradesJson())
        store.saveFeature("gpa", gpaJson())
        store.saveFeature("selection", selectionJson())

        store.saveWanxiaoSession("demo-session", "demo-key", "demo-device", "138****0000")
        store.markWanxiaoBound()
        store.saveWanxiaoCardIds("2104081201", "04120108")
        store.saveWanxiaoProfile(NAME, STUDENT_NO, "唐山师范学院", "2104081201", 126.50, 20.00)
        store.saveWanxiaoTrades(tradesJson())

        flag.edit().putBoolean("seeded", true).apply()
    }

    // ---------- 课表 ----------

    @JvmStatic
    fun demoTimetable(): Timetable {
        val t = Timetable()
        t.semester = Timetable.Semester(SEMESTER_ID, SEMESTER_NAME, "2026-08-31", 20)
        t.semester.startDateTouched = true
        val allWeeks = (1..20).toMutableList()

        fun course(
            key: String, name: String, teacher: String, credit: Double, color: Int,
            vararg slots: Array<Any>,
        ) {
            val c = Timetable.Course()
            c.key = key
            c.name = name
            c.teacher = teacher
            c.credit = credit
            c.category = "主修"
            c.examType = "考试"
            c.colorIndex = color
            c.source = Timetable.SOURCE_JWGLXT
            for (s in slots) {
                val session = Timetable.Session()
                session.dayOfWeek = s[0] as Int
                session.startSection = s[1] as Int
                session.endSection = s[2] as Int
                session.location = s[3] as String
                session.campus = "主校区"
                session.weeks.addAll(allWeeks)
                session.weeksRaw = "1-20周"
                c.sessions.add(session)
            }
            t.courses.add(c)
        }

        course("demo-1", "高等数学 A(1)", "周明远", 5.0, 0,
            arrayOf(1, 1, 2, "3-518"),
            arrayOf(3, 1, 2, "3-518"),
            arrayOf(5, 1, 2, "3-518"))
        course("demo-2", "大学英语（一）", "李思涵", 3.5, 1,
            arrayOf(1, 3, 4, "2-206"),
            arrayOf(3, 3, 4, "2-206"))
        course("demo-3", "数据结构与算法", "陈嘉禾", 4.0, 2,
            arrayOf(2, 1, 2, "9-机房"),
            arrayOf(4, 3, 4, "9-机房"))
        course("demo-4", "无机化学(1)", "王砚青", 3.0, 3,
            arrayOf(2, 3, 4, "1-402"),
            arrayOf(4, 1, 2, "1-402"))
        course("demo-5", "大学体育（一）", "赵一帆", 1.0, 4,
            arrayOf(1, 5, 6, "体育馆"))
        course("demo-6", "思想道德与法治", "孙语桐", 3.0, 5,
            arrayOf(2, 7, 8, "2-108"))
        course("demo-7", "计算机导论", "刘清扬", 2.5, 6,
            arrayOf(3, 5, 6, "9-机房"))
        course("demo-8", "线性代数", "何景行", 3.0, 7,
            arrayOf(4, 5, 6, "3-312"))
        course("demo-9", "军事理论", "郑安宁", 2.0, 2,
            arrayOf(5, 7, 8, "1-205"))
        course("demo-10", "程序设计实践", "陈嘉禾", 2.0, 0,
            arrayOf(5, 3, 4, "9-机房"))
        return t
    }

    // ---------- 成绩 / 绩点 / 选课 快照（JwApi.Data.toJson 格式） ----------

    private fun dataJson(
        headline: String, note: String, rows: List<Array<String>>,
        extra: JSONObject.() -> Unit = {},
    ): String {
        val o = JSONObject()
        o.put("ok", true)
        o.put("message", "")
        o.put("headline", headline)
        o.put("note", note)
        o.put("at", System.currentTimeMillis())
        val a = JSONArray()
        for (r in rows) {
            a.put(JSONObject()
                .put("t", r.getOrNull(0) ?: "")
                .put("s", r.getOrNull(1) ?: "")
                .put("v", r.getOrNull(2) ?: "")
                .put("e", r.getOrNull(3) ?: "")
                .put("g", r.getOrNull(4) ?: ""))
        }
        o.put("rows", a)
        o.apply(extra)
        return o.toString()
    }

    private fun gradesJson(): String = dataJson("12", "教务数据 · 演示账号虚构成绩", listOf(
        arrayOf("数据结构与算法", "2026-2027 学年第一学期 · 4.0 学分 · 考试", "92", "4.20", "2026-2027 学年第一学期"),
        arrayOf("高等数学 A(1)", "2026-2027 学年第一学期 · 5.0 学分 · 考试", "88", "3.80", "2026-2027 学年第一学期"),
        arrayOf("大学英语（一）", "2026-2027 学年第一学期 · 3.5 学分 · 考试", "90", "4.00", "2026-2027 学年第一学期"),
        arrayOf("计算机导论", "2026-2027 学年第一学期 · 2.5 学分 · 考查", "95", "4.50", "2026-2027 学年第一学期"),
        arrayOf("无机化学(1)", "2026-2027 学年第一学期 · 3.0 学分 · 考试", "85", "3.50", "2026-2027 学年第一学期"),
        arrayOf("大学体育（一）", "2026-2027 学年第一学期 · 1.0 学分 · 考查", "89", "3.90", "2026-2027 学年第一学期"),
        arrayOf("程序设计基础", "2025-2026 学年第二学期 · 4.0 学分 · 考试", "94", "4.40", "2025-2026 学年第二学期"),
        arrayOf("线性代数", "2025-2026 学年第二学期 · 3.0 学分 · 考试", "87", "3.70", "2025-2026 学年第二学期"),
        arrayOf("思想道德与法治", "2025-2026 学年第二学期 · 3.0 学分 · 考查", "91", "4.10", "2025-2026 学年第二学期"),
        arrayOf("军事理论", "2025-2026 学年第二学期 · 2.0 学分 · 考查", "86", "3.60", "2025-2026 学年第二学期"),
        arrayOf("语文阅读与写作", "2025-2026 学年第一学期 · 2.0 学分 · 考查", "93", "4.30", "2025-2026 学年第一学期"),
        arrayOf("大学英语（预备）", "2025-2026 学年第一学期 · 3.0 学分 · 考试", "84", "3.40", "2025-2026 学年第一学期"),
    ))

    private fun gpaJson(): String = dataJson("3.96", "按全部 12 门课程学分加权计算 · 演示数据", listOf(
        arrayOf("计算公式", "学分加权平均，保留两位小数"),
        arrayOf("统计范围", "已取得成绩的全部课程（12 门）"),
    ))

    private fun selectionJson(): String {
        val o = JSONObject()
        o.put("ok", true)
        o.put("headline", "2026-2027 学年第一学期")
        o.put("note", "演示课池")
        o.put("at", System.currentTimeMillis())
        val pool = JSONArray()
        val items = listOf(
            arrayOf("人工智能导论", "2.0", "36", "周明远", "周二 3-4 节", "9-机房", "通识选修"),
            arrayOf("网页设计与制作", "2.0", "40", "李思涵", "周四 7-8 节", "9-机房", "通识选修"),
            arrayOf("摄影与影像表达", "1.5", "30", "孙语桐", "周五 9-10 节", "2-104", "美育选修"),
            arrayOf("数据库系统原理", "3.0", "45", "陈嘉禾", "周一 5-6 节", "9-机房", "专业选修"),
        )
        for (it in items) {
            pool.put(JSONObject()
                .put("kcmc", it[0]).put("xf", it[1]).put("jxbrl", it[2])
                .put("jsxm", it[3]).put("sksj", it[4]).put("jxdd", it[5])
                .put("kklxdm", it[6]).put("picked", false))
        }
        o.put("pool", pool)
        o.put("chosen", JSONArray())
        return o.toString()
    }

    /** 校园卡消费流水快照（与 CouiCampusCardController.parseTrades 一致）。 */
    private fun tradesJson(): String {
        val a = JSONArray()
        val rows = listOf(
            arrayOf("2026-12-28 12:18", "午餐消费", "学院餐厅一层", "-13.50"),
            arrayOf("2026-12-27 18:42", "晚餐消费", "清真餐厅", "-11.00"),
            arrayOf("2026-12-27 07:35", "早餐消费", "学院餐厅二层", "-6.50"),
            arrayOf("2026-12-26 15:20", "超市购物", "校园生活超市", "-18.80"),
            arrayOf("2026-12-25 12:05", "午餐消费", "学院餐厅一层", "-14.00"),
            arrayOf("2026-12-24 19:10", "洗浴消费", "学院路男浴室", "-3.00"),
        )
        for (r in rows) {
            a.put(JSONObject()
                .put("time", r[0]).put("desc", r[1])
                .put("place", r[2]).put("amount", kotlin.math.abs(r[3].toDouble()))
                .put("flag", if (r[3].startsWith("-")) "1" else ""))
        }
        return a.toString()
    }

    // ---------- 班级课表（推荐课表）演示数据 ----------

    @JvmStatic
    fun recommendContext(): JwApi.Data {
        val d = JwApi.Data()
        d.ok = true
        d.xnmIds = arrayOf("2026-2027", "2025-2026")
        d.xnmNames = arrayOf("2026-2027", "2025-2026")
        d.xqmIds = arrayOf("1", "2")
        d.xqmNames = arrayOf("第1学期", "第2学期")
        d.xnmIndex = 0
        d.xqmIndex = 0
        d.filterKeys.addAll(listOf("njdm_id", "yxsh", "zyh_id", "bh_id"))
        d.filterLabels.addAll(listOf("年级", "院系", "专业", "班级"))
        d.filterIds.add(arrayOf("", "2024", "2025", "2026"))
        d.filterNames.add(arrayOf("全部", "2024 级", "2025 级", "2026 级"))
        d.filterIds.add(arrayOf("", "08", "03", "01"))
        d.filterNames.add(arrayOf("全部", "计算机科学与技术学院", "数学与统计学院", "文学院"))
        d.filterIds.add(arrayOf("", "0801", "0802", "0803"))
        d.filterNames.add(arrayOf("全部", "计算机科学与技术", "软件工程", "数据科学与大数据技术"))
        d.filterIds.add(arrayOf("", "080101", "080102", "080103"))
        d.filterNames.add(arrayOf("全部", "2024级1班", "2024级2班", "2024级3班"))
        return d
    }

    @JvmStatic
    fun recommendList(): JwApi.Data {
        val d = JwApi.Data()
        d.ok = true
        val rows = listOf(
            arrayOf("计算机科学与技术 2024级1班", "2024 级 · 计算机科学与技术学院 · 42 人", "查看课表"),
            arrayOf("计算机科学与技术 2024级2班", "2024 级 · 计算机科学与技术学院 · 41 人", "查看课表"),
            arrayOf("软件工程 2024级1班", "2024 级 · 计算机科学与技术学院 · 38 人", "查看课表"),
            arrayOf("数据科学与大数据技术 2024级1班", "2024 级 · 计算机科学与技术学院 · 40 人", "查看课表"),
            arrayOf("数学与应用数学 2024级1班", "2024 级 · 数学与统计学院 · 36 人", "查看课表"),
        )
        for (r in rows) {
            d.rows.add(JwApi.Row(r[0], r[1], r[2], "", ""))
        }
        return d
    }

    /** 班级课表展示用：在演示课表基础上稍作调整，代表「班级推荐课表」。 */
    @JvmStatic
    fun recommendTimetable(): Timetable {
        val t = demoTimetable()
        t.semester.name = "计算机科学与技术 2024级1班 · $SEMESTER_NAME"
        return t
    }
}
