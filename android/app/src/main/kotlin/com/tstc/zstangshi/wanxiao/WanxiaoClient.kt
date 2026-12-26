package com.tstc.zstangshi.wanxiao

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 完美校园（新开普）短信登录 + 校园卡 H5 接口，纯 Android framework 实现。
 *
 * 协议来源：`wanxiao-campus`（Rust）与 `wanmei-bath-android`（Java），
 * 并在 PC 直连服务端实测通过（不依赖手机代理/用户 CA）：
 *   1. exchangeSecretkey：客户端生成 RSA-1024 密钥对，把公钥 DER 的 base64 发给服务端，
 *      服务端用公钥加密 {"session":..., "key":...} 返回，客户端用私钥解开；
 *   2. cam_iface46 系列 .action：请求体 JSON 用 key 做 3DES-CBC(IV="66666666") 加密并 base64，
 *      外层 {"data":..., "session":...} + campusSign = SHA256(紧凑 JSON)，
 *      响应里的 data 字段同样是 3DES 密文；
 *   3. 校园卡 H5：POST /YKT_Interface/xyk，表单 token/method/param，
 *      **token 用第 1 步的 sessionId，不是登录返回的 user.token**。
 */
object WanxiaoClient {

    /** 支付宝「完美校园」小程序 appId + page，取自官方分享短链的 302 跳转地址。 */
    private const val ALIPAY_MINI = "alipays://platformapi/startapp?appId=2019030163398604" +
            "&page=pages%2Findex%2Findex"
    private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

    /**
     * 一键拉起支付宝完美校园小程序（首页即校园码卡片，与官方 App 登录态并存、不挤下线）。
     * 先限定支付宝包名，拉不起再去掉包名兜底；仍失败给一句提示。
     */
    @JvmStatic
    fun openAlipayCampusCode(host: android.content.Context) {
        val uri = android.net.Uri.parse(ALIPAY_MINI)
        try {
            host.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    .setPackage(ALIPAY_PACKAGE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: android.content.ActivityNotFoundException) {
            // 落到无包名重试
        } catch (e: SecurityException) {
            android.widget.Toast.makeText(host, "无法打开支付宝", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        try {
            host.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(host, "未安装支付宝", android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            android.widget.Toast.makeText(host, "无法打开支付宝", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private const val UA = "Dalvik/2.1.0 (Linux; U; Android 5.1.1; HUAWEI MLA-AL10 Build/HUAWEIMLA-AL10)"
    private const val EXCHANGE = "https://app.17wanxiao.com/campus/cam_iface46/exchangeSecretkey.action"
    private const val API = "https://app.59wanmei.com/campus/cam_iface46/"
    private const val H5 = "https://server.59wanmei.com/YKT_Interface/xyk"
    private val IV = "66666666".toByteArray(Charsets.UTF_8)

    /** 一次登录会话所需的全部凭据。 */
    class Session {
        var session: String = ""
        var key: String = ""
        var deviceId: String = ""
        var mobile: String = ""
        var name: String = ""
        var studentNo: String = ""
        var school: String = ""
        var cardNo: String = ""
        var balance: Double = -1.0
        var subsidy: Double = -1.0
        var userToken: String = ""
        /** 一卡通客户号（登录返回 ecardCustomerid），约澡接口的 customerid。 */
        var customerId: String = ""
        /** 学校客户码（登录返回 customId），约澡 entrance 的 customerId 参数。 */
        var customerCode: String = ""
    }

    class Result {
        var ok: Boolean = false
        var message: String = ""
        var obj: JSONObject? = null
    }

    /** 校园卡消费流水中的一条。 */
    class Trade {
        var time: String = ""
        var desc: String = ""
        var place: String = ""
        var amount: Double = 0.0
        var flag: String = ""
        var orderNo: String = ""
        var type: String = ""

        fun isShower(): Boolean {
            val s = (desc + " " + place).lowercase()
            return s.contains("淋浴") || s.contains("洗澡") || s.contains("浴室") || s.contains("水控")
        }
    }

    class TradeResult {
        var ok: Boolean = false
        var message: String = ""
        var total: Int = 0
        var items: MutableList<Trade> = ArrayList()
    }

    /**
     * 生成 RSA-1024 密钥对并向服务端换取 session / 3DES key。
     * [deviceId] 传入持久化的设备号（与约澡方案一致：首装生成一次、之后不变）；为空时新生成。
     */
    @JvmStatic
    @JvmOverloads
    fun newSession(deviceId: String = ""): Session {
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(1024)
        val pair: KeyPair = gen.generateKeyPair()
        val pubB64 = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
        val resp = postJson(EXCHANGE, JSONObject().put("key", pubB64).toString(), null)
        if (!resp.ok) throw IllegalStateException("交换密钥失败：" + resp.message)
        val plain = rsaDecrypt(pair.private, Base64.decode(resp.text.trim(), Base64.DEFAULT))
        val o = JSONObject(plain)
        val s = Session()
        s.session = o.optString("session", "")
        s.key = o.optString("key", "")
        s.deviceId = if (deviceId.isNotEmpty()) deviceId else UUID.randomUUID().toString()
        if (s.session.isEmpty() || s.key.isEmpty()) {
            throw IllegalStateException("密钥响应缺少 session/key")
        }
        return s
    }

    /** 发送短信验证码。 */
    @JvmStatic
    fun sendCode(s: Session, phone: String): Result {
        val p = JSONObject()
            .put("action", "registAndLogin")
            .put("confirm", false)
            .put("deviceId", s.deviceId)
            .put("mobile", phone)
            .put("requestMethod", "cam_iface46/gainMatrixCaptcha543.action")
            .put("type", "sms")
        val r1 = encrypted(s, "checkBeforeSendRegisterCode.action", p)
        val r2 = encrypted(s, "gainMatrixCaptcha543.action", p)
        if (!r2.ok) return r2
        return Result().apply {
            ok = true
            message = if (r1.ok) "验证码已发送" else r2.message
        }
    }

    /** 提交短信验证码登录，成功时把 user.token / ecardCustomerid 填进 [s]。 */
    @JvmStatic
    fun submitCode(s: Session, phone: String, code: String): Result {
        val p = JSONObject()
            .put("appCode", "M002")
            .put("deviceId", s.deviceId)
            .put("mobile", phone)
            .put("netWork", "wifi")
            .put("qudao", "tencent")
            .put("requestMethod", "cam_iface46/registerUsersByTelAndLoginNew.action")
            .put("shebeixinghao", "LGE-AN10")
            .put("sms", code)
            .put("systemType", "android")
            .put("telephoneInfo", "12")
            .put("telephoneModel", "LGE-AN10")
            .put("wanxiaoVersion", 10552101)
        val r = encrypted(s, "registerUsersByTelAndLoginNew.action", p)
        if (!r.ok) return r
        val u = r.obj?.optJSONObject("user")
        if (u == null) {
            return Result().apply {
                ok = false
                message = "登录响应缺少用户信息"
            }
        }
        s.userToken = u.optString("token", "")
        s.customerId = u.optString("ecardCustomerid", "")
        s.customerCode = u.optString("customId", "")
        s.mobile = phone
        return Result().apply {
            ok = true
            message = "登录成功"
            obj = u
        }
    }

    /** 拉取校园卡基础信息（学校、学号、姓名、卡号、余额）。 */
    @JvmStatic
    fun loadBaseInfo(s: Session): Result {
        val wx = h5(s, "WX_BASE_INFO", JSONObject())
        if (!wx.ok) return wx
        val w = unwrap(wx.obj)
        if (w != null) {
            if (s.school.isEmpty()) s.school = w.optString("customerName", w.optString("schoolName", ""))
            if (s.name.isEmpty()) s.name = w.optString("name", w.optString("userName", ""))
            if (s.studentNo.isEmpty()) s.studentNo = w.optString("outid",
                w.optString("stuNo", w.optString("studentNo", w.optString("account", ""))))
            if (s.mobile.isEmpty()) s.mobile = w.optString("userAccount", "")
        }
        val card = h5(s, "XYK_BASE_INFO", JSONObject())
        if (card.ok) {
            val c = unwrap(card.obj)
            if (c != null) {
                val nm = c.optString("name", "")
                if (nm.isNotEmpty()) s.name = nm
                val outid = c.optString("outid", "")
                if (outid.isNotEmpty()) s.studentNo = outid
                s.cardNo = c.optString("cardNo", c.optString("scardsnr", s.cardNo))
                val main = numOf(c, "mainFare", "balance")
                val sub = numOf(c, "subsidyFare", "cardsuboddfare")
                if (main != null) s.balance = main
                if (sub != null) s.subsidy = sub
            }
        }
        return Result().apply { ok = true; message = "已更新"; obj = card.obj ?: wx.obj }
    }

    /** 拉取校园卡消费流水（按日期区间，最多 count 条）。 */
    @JvmStatic
    fun loadTrades(s: Session, beginDate: String, endDate: String, beginIndex: Int, count: Int): TradeResult {
        val p = JSONObject()
            .put("beginDate", beginDate)
            .put("endDate", endDate)
            .put("beginIndex", beginIndex)
            .put("count", count)
        val r = h5(s, "XYK_TRADE_DETAIL", p)
        val out = TradeResult()
        if (!r.ok) {
            out.message = r.message
            return out
        }
        val root = r.obj ?: return out.apply { message = "流水格式异常" }
        val body = unwrap(root) ?: root
        // 注意：_result 可能是布尔 true 或数字/字符串 1，不能只按 "1" 比较
        val resOk: Boolean? = when (val rawRes = body.opt("_result")) {
            is Boolean -> rawRes
            is Number -> rawRes.toInt() == 1
            is String -> rawRes == "1" || rawRes.equals("true", true)
            else -> null
        }
        if (resOk == false) {
            val m = strOf(body, "_message").ifEmpty { "数据获取失败" }
            if (m.contains("失败") || m.contains("为空") || m.contains("无数据")) {
                out.ok = true
                return out
            }
            out.message = m
            return out
        }
        out.total = body.optInt("totalCount", 0)
        val arr = body.optJSONArray("data") ?: body.optJSONArray("list")
        if (arr == null) {
            out.ok = true
            return out
        }
        for (i in 0 until arr.length()) {
            val j = arr.optJSONObject(i) ?: continue
            val t = Trade()
            t.time = j.optString("opdt", j.optString("time", ""))
            val d1 = j.optString("accdscrp", "")
            t.desc = d1.ifEmpty { j.optString("description", "") }
            t.place = j.optString("termName", j.optString("termname", "")).trim()
            val raw = j.optString("opfare", j.optString("amount", "0")).trim()
            val cleaned = raw.replace("+-", "").replace("-", "").replace("+", "")
            t.amount = cleaned.toDoubleOrNull() ?: 0.0
            val flag = j.optString("flag", "")
            t.flag = if (flag.isNotEmpty()) flag
            else if (raw.startsWith("-") || raw.startsWith("+-")) "1" else "0"
            t.orderNo = j.optString("orderno", "")
            t.type = j.optString("type", "")
            out.items.add(t)
        }
        out.ok = true
        return out
    }

    // ---------- 传输层 ----------

    private fun fail(msg: String): Result = Result().apply {
        ok = false
        message = msg
    }

    private fun rsaDecrypt(priv: java.security.PrivateKey, data: ByteArray): String {
        val c = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        c.init(Cipher.DECRYPT_MODE, priv)
        return String(c.doFinal(data), Charsets.UTF_8)
    }

    private fun des3(data: ByteArray, key: String, encrypt: Boolean): ByteArray {
        val k = ByteArray(24)
        val kb = key.toByteArray(Charsets.UTF_8)
        System.arraycopy(kb, 0, k, 0, Math.min(kb.size, 24))
        val c = Cipher.getInstance("DESede/CBC/PKCS5Padding")
        c.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
            SecretKeySpec(k, "DESede"), IvParameterSpec(IV))
        return c.doFinal(data)
    }

    private fun encrypted(s: Session, action: String, params: JSONObject): Result {
        val plain = params.toString().toByteArray(Charsets.UTF_8)
        val data = Base64.encodeToString(des3(plain, s.key, true), Base64.NO_WRAP)
        val payload = JSONObject().put("data", data).put("session", s.session)
        val sign = sha256(payload.toString())
        val resp = postJson(API + action, payload.toString(), mapOf("campusSign" to sign))
        if (!resp.ok) return fail(resp.message)
        val root = try {
            JSONObject(resp.text)
        } catch (e: Exception) {
            return fail("响应解析失败：" + resp.text.take(80))
        }
        // 注意：data 可能是 JSON null（optString 会返回字符串 "null"），统一用 strOf 取
        val enc = strOf(root, "data").trim()
        if (enc.isNotEmpty() && enc != "null") {
            return try {
                val dec = String(des3(Base64.decode(enc, Base64.DEFAULT), s.key, false), Charsets.UTF_8)
                val obj = JSONObject(dec)
                Result().apply { ok = true; this.obj = obj }
            } catch (e: Exception) {
                fail("解密失败：" + e.message)
            }
        }
        // 部分动作（如 gainMatrixCaptcha543 发送验证码）成功时只返回
        // {"code_":0,"result_":true,"message_":"聚合验证码发送成功"}，没有 data 字段，
        // 不能再因为没有 data 就当成失败，否则短信已发出去、客户端却不保存会话。
        val okFlag: Boolean? = when (val r = root.opt("result_")) {
            is Boolean -> r
            is String -> r.equals("true", true)
            else -> null
        }
        val codeOk: Boolean = when (val c = root.opt("code_")) {
            is Number -> c.toInt() == 0
            is String -> c == "0"
            else -> false
        }
        if (okFlag == true || (okFlag == null && codeOk)) {
            return Result().apply {
                ok = true
                message = strOf(root, "message_").ifEmpty { "操作成功" }
                obj = root
            }
        }
        return fail(errorOf(root))
    }

    private fun h5(s: Session, method: String, param: JSONObject): Result {
        val form = "token=" + urlEncode(s.session) +
                "&method=" + urlEncode(method) +
                "&param=" + urlEncode(param.toString())
        val resp = postRaw(H5, form.toByteArray(Charsets.UTF_8),
            "application/x-www-form-urlencoded; charset=UTF-8", null)
        if (!resp.ok) return fail(resp.message)
        val root = try {
            JSONObject(resp.text)
        } catch (e: Exception) {
            return fail("响应解析失败：" + resp.text.take(80))
        }
        // 外层通用响应：{"code_":0,"message_":"操作成功","body":"{...}"}
        val topMsg = strOf(root, "message_")
        if (root.has("code_") && root.optInt("code_", -1) != 0) {
            val m = topMsg.ifEmpty { errorOf(root) }
            if (m.contains("token") || m.contains("会话") || m.contains("登录")) {
                return fail("登录状态已过期，请重新绑定")
            }
            return fail(m)
        }
        val rawBody = root.opt("body")
        val parsed: JSONObject = when (rawBody) {
            is JSONObject -> rawBody
            is String -> try { JSONObject(rawBody) } catch (e: Exception) { root }
            else -> root
        }
        val allMsg = topMsg + " " + strOf(parsed, "_message") + " " +
                strOf(parsed, "msg") + " " + strOf(parsed, "message")
        if (allMsg.contains("token验证失败") || allMsg.contains("会话失效") ||
            allMsg.contains("登录失效") || allMsg.contains("token无效")) {
            return fail("登录状态已过期，请重新绑定")
        }
        val code = root.optString("code", "")
        if (code == "55") return fail("登录状态已过期，请重新绑定")
        return Result().apply { ok = true; message = "ok"; obj = parsed }
    }

    /** 读字符串字段：值为 JSON null 时返回空串（optString 会把 null 变成 "null"）。 */
    private fun strOf(o: JSONObject, k: String): String {
        if (!o.has(k) || o.isNull(k)) return ""
        return o.optString(k, "")
    }

    /** 剥掉 body / data 外壳，拿到业务对象本身；遇到数组型 data 时原样返回当前层。 */
    private fun unwrap(o: JSONObject?): JSONObject? {
        if (o == null) return null
        val body = o.opt("body")
        if (body is JSONObject) return unwrap(body)
        if (body is String && body.isNotEmpty()) {
            try { return unwrap(JSONObject(body)) } catch (ignored: Exception) {}
        }
        val data = o.opt("data")
        if (data is JSONObject) return unwrap(data)
        return o
    }

    private fun numOf(o: JSONObject?, vararg keys: String): Double? {
        if (o == null) return null
        for (k in keys) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.opt(k)
            val d = when (v) {
                is Number -> v.toDouble()
                is String -> v.trim().toDoubleOrNull()
                else -> null
            }
            if (d != null) return d
        }
        return null
    }

    /**
     * 提取错误文案。服务端两类响应：
     *  - 业务动作（cam_iface46）：`{"code_":"800114003","result_":false,"message_":"短信验证码错误..."}`
     *  - H5 接口：`message_` / `_message` / `msg`
     * 注意 message_ 等字段可能是 JSON null，需要跳过。
     */
    private fun errorOf(o: JSONObject): String {
        for (k in arrayOf("message_", "msg_", "_message", "message", "msg",
                "resultMsg", "errMsg", "errorMsg", "errorMessage", "error_message")) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.optString(k, "")
            if (v.isNotEmpty() && v != "null") return v
        }
        val code = o.optString("code_", o.optString("code", ""))
        if (code.isNotEmpty() && code != "0" && code != "null") return "请求失败（错误码 " + code + "）"
        return "请求失败"
    }

    private fun sha256(s: String): String {
        val b = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (x in b) sb.append(String.format("%02x", x.toInt() and 0xff))
        return sb.toString()
    }

    private fun urlEncode(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private class RawResp {
        var ok = false
        var status = 0
        var text = ""
        var message = ""
    }

    private fun postJson(url: String, body: String, headers: Map<String, String>?): RawResp =
        postRaw(url, body.toByteArray(Charsets.UTF_8), "application/json;charset=UTF-8", headers)

    private fun postRaw(url: String, body: ByteArray, contentType: String,
                        headers: Map<String, String>?): RawResp {
        val out = RawResp()
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.doOutput = true
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Content-Type", contentType)
            conn.setRequestProperty("Accept-Encoding", "gzip, deflate")
            if (headers != null) {
                for ((k, v) in headers) conn.setRequestProperty(k, v)
            }
            conn.outputStream.use { it.write(body) }
            out.status = conn.responseCode
            val stream: InputStream = conn.inputStream ?: conn.errorStream
            val bytes = readAll(stream)
            val enc = conn.contentEncoding ?: ""
            val raw = when {
                enc.contains("gzip", true) || (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) ->
                    GZIPInputStream(bytes.inputStream()).use { readAll(it) }
                enc.contains("deflate", true) ->
                    InflaterInputStream(bytes.inputStream()).use { readAll(it) }
                else -> bytes
            }
            out.text = String(raw, Charsets.UTF_8)
            out.ok = out.status in 200..299
            if (!out.ok) out.message = "HTTP " + out.status
        } catch (e: Exception) {
            out.message = e.message ?: "网络异常"
        } finally {
            conn?.disconnect()
        }
        return out
    }

    private fun readAll(input: InputStream): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            bos.write(buf, 0, n)
        }
        return bos.toByteArray()
    }
}
