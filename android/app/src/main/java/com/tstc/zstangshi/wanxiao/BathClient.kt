package com.tstc.zstangshi.wanxiao

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 完美校园「智慧用水」（约澡）接口，纯 Android framework 实现。
 *
 * 协议取自 `wanmei-bath-android`（Api.java）：
 *   1. 换取会话：GET /api/use-water/entrance?...&token=<session>，不跟随跳转，
 *      从 302 的 Location 里拿 uuid（以及 outid / customerid / customerCode）；
 *   2. 所有业务走同一个入口：POST /api/use/water/h5/WXInvokFront/，
 *      表单 param=<紧凑 JSON>&source=wx，请求头 uuid / timestamp / encrypt，
 *      encrypt = Base64( AES-128-ECB-PKCS5( uuid + "-" + timestamp_ms , "wanmeixiaoyuan11" ) )；
 *   3. 响应外层 {"code_":0,"result_":"true","body":"{...}"}，body 里 result == "0" 表示成功。
 *
 * 这里只做数据层，UI 在 [com.tstc.zstangshi.CampusCardActivity]。
 */
object BathClient {

    private const val BASE = "https://vwater.59wanmei.com/usewater"
    private const val H5_ORIGIN = "https://xqh5.17wanxiao.com"
    private const val SIGN_KEY = "wanmeixiaoyuan11"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/138.0.0.0 Mobile Safari/537.36 wanxiao/5.8.36"

    /** 登录后与完美校园共享的账号凭据。 */
    class Config {
        var token: String = ""
        var outid: String = ""
        var customerId: String = ""
        var customerCode: String = ""
    }

    class Room {
        var code: String = ""
        var name: String = ""
        /** 1 = 男，0 = 女（接口实测：学院路男浴室 sex=1，女浴室 sex=0） */
        var sex: Int = 1
        var free: Int = 0
        var total: Int = 0
        var openTime: String = ""
        var closeTime: String = ""
    }

    class Order {
        var orderNo: String = ""
        var bathroomCode: String = ""
        var bathroomName: String = ""
        var orderDatetime: String = ""
        var maxTime: Int = 30
        var maxFareFen: Int = 0
        var code: String = ""
    }

    class Limit {
        var maxTime: Int = 30
        var maxFareFen: Int = 200
    }

    class State {
        var ok: Boolean = false
        var message: String = ""
        var expired: Boolean = false
        var rooms: MutableList<Room> = ArrayList()
        var orders: MutableList<Order> = ArrayList()
        var limit: Limit? = null
        var outid: String = ""
        var customerId: String = ""
        var customerCode: String = ""
        /** 从 entrance 跳转地址里学到的姓名（可选）。 */
        var name: String = ""
    }

    class ActionResult {
        var ok: Boolean = false
        var expired: Boolean = false
        var message: String = ""
        var obj: JSONObject? = null
        var verificationCode: String = ""
        var orderDatetime: String = ""
        var outid: String = ""
        var customerId: String = ""
        var customerCode: String = ""
    }

    // ---------- 会话与 cookie（进程内） ----------

    private var uuid: String = ""
    private var page: String = ""
    private var uuidAt: Long = 0L
    private val cookies = HashMap<String, String>()

    /** 最近一次响应 Date 头解析出的服务器时刻与本机时刻。 */
    @Volatile private var srvClockMs: Long = 0L
    @Volatile private var srvClockLocalMs: Long = 0L

    /** 服务器「现在」的毫秒（用 Date 头外推）；没测到或快照过旧时退回本机时间。 */
    @JvmStatic
    fun nowMs(): Long {
        val s = srvClockMs
        val l = srvClockLocalMs
        if (s <= 0L || l <= 0L) return System.currentTimeMillis()
        val elapsed = System.currentTimeMillis() - l
        if (elapsed < 0 || elapsed > 86400000L) return System.currentTimeMillis()
        return s + elapsed
    }

    /** 服务器「现在」的 HH:mm:ss，用来判断浴室是否在营业时间内。 */
    @JvmStatic
    fun serverHms(): String = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date(nowMs()))

    /** 预约用时间：服务端当前时刻，秒位补 0（官方前端因带真实秒数会被判「早于当前时间」）。 */
    @JvmStatic
    fun bookDatetime(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:00", Locale.CHINA).format(Date(nowMs()))

    @JvmStatic
    fun reset() {
        synchronized(BathClient) {
            uuid = ""
            page = ""
            uuidAt = 0L
            cookies.clear()
        }
    }

    // ---------- 业务入口 ----------

    /** 一次拉齐：浴室列表 + 当前预约 + 洗浴限额（余额以校园卡余额为准，不单独取）。 */
    @JvmStatic
    fun fetch(cfg: Config): State {
        val st = State()
        synchronized(BathClient) {
            val err = ensureSession(cfg)
            if (err != null) {
                st.message = err
                st.expired = true
                return st
            }
            st.outid = cfg.outid
            st.customerId = cfg.customerId
            st.customerCode = cfg.customerCode

            val roomRes = invoke(cfg, "zfbgetbathroomlist", JSONObject().put("outid", cfg.outid), true)
            if (!roomRes.ok) {
                st.message = roomRes.message
                st.expired = roomRes.expired
                return st
            }
            st.outid = cfg.outid
            st.customerId = cfg.customerId
            st.customerCode = cfg.customerCode
            val roomObj = roomRes.obj
            val data = roomObj?.optJSONObject("data")
            val arr = data?.optJSONArray("bathroomlist")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val j = arr.optJSONObject(i) ?: continue
                    val r = Room()
                    r.code = j.optString("bathroomcode", "")
                    r.name = j.optString("bathroomname", "")
                    r.sex = j.optInt("sex", 1)
                    r.free = j.optInt("freetermnums", 0)
                    r.total = j.optInt("sumtermnums", 0)
                    r.openTime = j.optString("businessopentime", "")
                    r.closeTime = j.optString("businessclosetime", "")
                    if (r.code.isNotEmpty()) st.rooms.add(r)
                }
            }
            val oarr = data?.optJSONArray("orderbathroomlist")
            if (oarr != null) {
                for (i in 0 until oarr.length()) {
                    val j = oarr.optJSONObject(i) ?: continue
                    st.orders.add(parseOrder(j))
                }
            }

            val limRes = invoke(cfg, "zfbquerylimit",
                JSONObject().put("outid", cfg.outid).put("limittype", 1).put("timestamp", ts14()), true)
            if (limRes.ok) {
                val limObj = limRes.obj
                val ld = limObj?.optJSONObject("data")
                if (ld != null) {
                    val lim = Limit()
                    lim.maxFareFen = ld.optInt("max_fare_limit", 200)
                    lim.maxTime = ld.optInt("max_time_limit", 30)
                    if (lim.maxFareFen <= 0) lim.maxFareFen = 200
                    if (lim.maxTime <= 0) lim.maxTime = 30
                    st.limit = lim
                }
            } else if (limRes.expired) {
                st.message = limRes.message
                st.expired = true
                return st
            }
            st.ok = true
        }
        return st
    }

    /** 预约浴室。成功时 [ActionResult.verificationCode] 为洗浴验证码。 */
    @JvmStatic
    fun book(cfg: Config, bathroomCode: String, datetime: String, maxFareFen: Int, maxTimeMin: Int): ActionResult {
        val out = ActionResult()
        synchronized(BathClient) {
            val err = ensureSession(cfg)
            if (err != null) {
                out.message = err
                out.expired = true
                return out
            }
            val extra = JSONObject()
                .put("orderno", "")
                .put("bathroomcode", bathroomCode)
                .put("outid", cfg.outid)
                .put("orderdatetime", datetime)
                .put("verificationtype", "2")
                .put("timetype", "0")
                .put("ecard_customerid", cfg.customerId)
                .put("verificationtelephone", cfg.outid)
                .put("max_fare_limit", maxFareFen)
                .put("max_time_limit", maxTimeMin)
                .put("timestamp", ts14())
                .put("ordertype", 0)
            val r = invoke(cfg, "zfbskorderbathroom", extra, true)
            out.outid = cfg.outid
            out.customerId = cfg.customerId
            out.customerCode = cfg.customerCode
            if (!r.ok) {
                out.message = r.message
                out.expired = r.expired
                return out
            }
            val obj = r.obj
            out.obj = obj
            val ok = obj != null && obj.optString("result", "") == "0"
            if (ok && obj != null) {
                val d = obj.optJSONObject("data")
                out.verificationCode = d?.optString("verificationcode", "") ?: ""
                out.orderDatetime = d?.optString("orderdatetime", datetime) ?: datetime
                out.ok = true
                out.message = "预约成功"
            } else if (!ok) {
                val m = obj?.optString("message", "") ?: ""
                out.message = m.ifEmpty { "预约失败" }
                if (isExpiredMsg(m)) out.expired = true
            }
        }
        return out
    }

    /** 取消预约（按订单号）。 */
    @JvmStatic
    fun cancel(cfg: Config, orderNo: String): ActionResult {
        val out = ActionResult()
        synchronized(BathClient) {
            val err = ensureSession(cfg)
            if (err != null) {
                out.message = err
                out.expired = true
                return out
            }
            val extra = JSONObject()
                .put("outid", cfg.outid)
                .put("closetype", 0)
                .put("orderno", orderNo)
                .put("timestamp", ts14())
            val r = invoke(cfg, "zfbrevokeorderbathroom", extra, true)
            out.outid = cfg.outid
            out.customerId = cfg.customerId
            out.customerCode = cfg.customerCode
            if (!r.ok) {
                out.message = r.message
                out.expired = r.expired
                return out
            }
            val obj = r.obj
            out.obj = obj
            val ok = obj != null && obj.optString("result", "") == "0"
            out.ok = ok
            out.message = if (ok) "已取消预约" else (obj?.optString("message", "") ?: "").ifEmpty { "取消失败" }
            return out
        }
    }

    /** 保存洗浴限时 / 限额（fareFen 单位：分；500000 = 不限）。 */
    @JvmStatic
    fun saveLimit(cfg: Config, fareFen: Int, timeMin: Int): ActionResult {
        val out = ActionResult()
        synchronized(BathClient) {
            val err = ensureSession(cfg)
            if (err != null) {
                out.message = err
                out.expired = true
                return out
            }
            val extra = JSONObject()
                .put("outid", cfg.outid)
                .put("timestamp", ts14())
                .put("limittype", 1)
                .put("max_fare_limit", fareFen)
                .put("max_time_limit", timeMin)
            val r = invoke(cfg, "zfbsavelimit", extra, true)
            out.outid = cfg.outid
            out.customerId = cfg.customerId
            out.customerCode = cfg.customerCode
            if (!r.ok) {
                out.message = r.message
                out.expired = r.expired
                return out
            }
            val obj = r.obj
            out.ok = obj != null && obj.optString("result", "") == "0"
            out.message = if (out.ok) "已保存" else (obj?.optString("message", "") ?: "").ifEmpty { "保存失败" }
            return out
        }
    }

    // ---------- 会话 ----------

    /** 确保 uuid 有效（240 秒）；返回错误文案或 null。 */
    private fun ensureSession(cfg: Config): String? {
        if (uuid.isNotEmpty() && System.currentTimeMillis() - uuidAt <= 240000L) return null
        if (cfg.token.length < 30) return "登录状态已过期，请重新绑定"
        val q = "source=wx&tVer=20260918&versionnum=1050836101" +
                "&customerId=" + enc(cfg.customerCode) +
                "&systemType=Android&UAinfo=wanxiao&versioncode=10589101" +
                "&token=" + enc(cfg.token)
        val r = call("/api/use-water/entrance?" + q, null, null, false)
        val loc = r.location
        if (loc.isEmpty()) return "登录状态已过期，请重新绑定"
        val p = parseQuery(loc)
        val u = p["uuid"] ?: ""
        if (u.isEmpty()) return "登录状态已过期，请重新绑定"
        val o = p["outid"] ?: ""
        if (o.isNotEmpty()) cfg.outid = o
        val cid = p["customerid"] ?: ""
        if (cid.isNotEmpty()) cfg.customerId = cid
        val cc = p["customerCode"] ?: ""
        if (cc.isNotEmpty()) cfg.customerCode = cc
        uuid = u
        page = loc
        uuidAt = System.currentTimeMillis()
        return null
    }

    // ---------- 传输层 ----------

    private class Resp {
        var status: Int = 0
        var body: String = ""
        var location: String = ""
        var date: String = ""
    }

    private fun call(path: String, formBody: String?, extra: Map<String, String>?, follow: Boolean): Resp {
        val out = Resp()
        var c: HttpURLConnection? = null
        try {
            c = URL(BASE + path).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 25000
            c.instanceFollowRedirects = follow
            c.requestMethod = if (formBody == null) "GET" else "POST"
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Origin", H5_ORIGIN)
            c.setRequestProperty("Accept", "application/json, text/plain, */*")
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
            if (page.isNotEmpty()) c.setRequestProperty("Referer", page)
            if (cookies.isNotEmpty()) {
                val sb = StringBuilder()
                for ((k, v) in cookies) {
                    if (sb.isNotEmpty()) sb.append("; ")
                    sb.append(k).append('=').append(v)
                }
                c.setRequestProperty("Cookie", sb.toString())
            }
            if (formBody != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            }
            if (extra != null) {
                for ((k, v) in extra) c.setRequestProperty(k, v)
            }
            if (formBody != null) {
                c.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            }
            out.status = c.responseCode
            out.location = c.getHeaderField("Location") ?: ""
            out.date = c.getHeaderField("Date") ?: ""
            val stream: InputStream? = if (out.status >= 400) c.errorStream else c.inputStream
            if (stream != null) {
                val raw = readAll(stream)
                out.body = String(raw, Charsets.UTF_8)
            }
            // 收集 cookie（Set-Cookie 有多条时 getHeaderFields 会合并，按逗号拆）
            try {
                val hf = c.headerFields
                for ((k, list) in hf) {
                    if (k == null || !k.equals("Set-Cookie", true) || list == null) continue
                    for (s in list) {
                        val semi = s.indexOf(';')
                        val kv = if (semi > 0) s.substring(0, semi) else s
                        val eq = kv.indexOf('=')
                        if (eq > 0) cookies[kv.substring(0, eq).trim()] = kv.substring(eq + 1).trim()
                    }
                }
            } catch (ignored: Exception) {
            }
            if (out.date.isNotEmpty()) {
                val parsed = parseHttpDate(out.date)
                if (parsed > 0) {
                    srvClockMs = parsed
                    srvClockLocalMs = System.currentTimeMillis()
                }
            }
        } catch (e: Exception) {
            out.status = 0
        } finally {
            c?.disconnect()
        }
        return out
    }

    private class InvokeResult {
        var ok: Boolean = false
        var expired: Boolean = false
        var message: String = ""
        var obj: JSONObject? = null
    }

    private fun invoke(cfg: Config, cmd: String, extra: JSONObject?, retry: Boolean): InvokeResult {
        val payload = JSONObject()
        payload.put("cmd", cmd)
        payload.put("ver", "2.0")
        payload.put("source", "wx")
        if (extra != null) {
            val it = extra.keys()
            while (it.hasNext()) {
                val k = it.next()
                payload.put(k, extra.get(k))
            }
        }
        val ts = System.currentTimeMillis().toString()
        val h = HashMap<String, String>()
        h["uuid"] = uuid
        h["timestamp"] = ts
        h["encrypt"] = sign(uuid, ts)
        val body = "param=" + enc(payload.toString()) + "&source=wx"
        val r = call("/api/use/water/h5/WXInvokFront/", body, h, false)
        val out = InvokeResult()
        if (r.status != 200 || r.body.isEmpty()) {
            if (retry) {
                reset()
                val err = ensureSession(cfg)
                if (err != null) {
                    out.message = err
                    out.expired = true
                    return out
                }
                return invoke(cfg, cmd, extra, false)
            }
            out.message = "接口无响应（HTTP " + r.status + "）"
            return out
        }
        val outer = try {
            JSONObject(r.body)
        } catch (e: Exception) {
            out.message = "返回格式异常"
            return out
        }
        val inner = outer.opt("body")
        var j: JSONObject? = null
        if (inner is JSONObject) {
            j = inner
        } else if (inner is String) {
            try {
                j = JSONObject(inner)
            } catch (ignored: Exception) {
            }
        }
        if (j == null) {
            val msg = str(outer, "message_").ifEmpty { str(outer, "msg") }
            out.message = msg.ifEmpty { "返回数据异常" }
            return out
        }
        val result = str(j, "result")
        if (result.isNotEmpty() && result != "0") {
            val msg = str(j, "message").ifEmpty { str(outer, "message_") }
            out.message = msg.ifEmpty { "操作失败" }
            if (isExpiredMsg(msg)) out.expired = true
            out.obj = j
            return out
        }
        out.ok = true
        out.message = str(j, "message")
        out.obj = j
        return out
    }

    private fun isExpiredMsg(m: String): Boolean {
        return m.contains("登录") || m.contains("用户信息") || m.contains("过期") || m.contains("失效")
    }

    private fun parseOrder(j: JSONObject): Order {
        val o = Order()
        o.orderNo = j.optString("orderno", "")
        o.bathroomCode = j.optString("bathroomcode", "")
        o.bathroomName = j.optString("bathroomname", "")
        o.orderDatetime = j.optString("orderdatetime", "")
        o.maxTime = j.optInt("max_time_limit", 30)
        o.maxFareFen = j.optInt("max_fare_limit", 0)
        o.code = j.optString("verificationcode", "")
        return o
    }

    // ---------- 工具 ----------

    private fun sign(u: String, ts: String): String {
        val c = Cipher.getInstance("AES/ECB/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(SIGN_KEY.toByteArray(Charsets.UTF_8), "AES"))
        return Base64.encodeToString(c.doFinal((u + "-" + ts).toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun enc(s: String?): String {
        return try {
            URLEncoder.encode(s ?: "", "UTF-8")
        } catch (e: Exception) {
            ""
        }
    }

    private fun str(o: JSONObject?, k: String): String {
        if (o == null || !o.has(k) || o.isNull(k)) return ""
        val v = o.optString(k, "")
        return if (v == "null") "" else v
    }

    private fun ts14(): String = SimpleDateFormat("yyyyMMddHHmmss", Locale.CHINA).format(Date())

    private fun parseQuery(url: String): Map<String, String> {
        val m = HashMap<String, String>()
        val i = url.indexOf('?')
        if (i < 0) return m
        val q = url.substring(i + 1)
        for (kv in q.split("&")) {
            val eq = kv.indexOf('=')
            if (eq <= 0) continue
            try {
                val k = URLDecoder.decode(kv.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(kv.substring(eq + 1), "UTF-8")
                m[k] = v
            } catch (ignored: Exception) {
            }
        }
        return m
    }

    /** RFC1123 Date 头（"Sat, 08 Nov 2026 16:47:32 GMT"）→ UTC 毫秒；失败返回 0。 */
    private fun parseHttpDate(s: String): Long {
        var t = s.trim()
        val comma = t.indexOf(',')
        if (comma > 0) t = t.substring(comma + 1).trim()
        val p = t.split(Regex("\\s+"))
        if (p.size < 4) return 0L
        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        return try {
            val day = p[0].toInt()
            val mon = months.indexOfFirst { it.equals(p[1], true) }
            val year = p[2].toInt()
            val hms = p[3].split(":")
            if (mon < 0 || hms.size < 3) return 0L
            val c = Calendar.getInstance(TimeZone.getTimeZone("GMT"))
            c.clear()
            c.set(year, mon, day, hms[0].toInt(), hms[1].toInt(), hms[2].toInt())
            c.timeInMillis
        } catch (e: Exception) {
            0L
        }
    }

    private fun readAll(input: InputStream): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            bos.write(buf, 0, n)
        }
        try {
            input.close()
        } catch (ignored: Exception) {
        }
        return bos.toByteArray()
    }

    /** 预约 / 余额等页面展示时，把分转成元文本（去掉无用的 .00）。 */
    @JvmStatic
    fun fareText(fen: Int): String {
        if (fen >= 500000) return "不限"
        val yuan = fen / 100.0
        val s = if (fen % 100 == 0) String.format(Locale.CHINA, "%.0f", yuan)
        else String.format(Locale.CHINA, "%.2f", yuan)
        return s
    }
}
