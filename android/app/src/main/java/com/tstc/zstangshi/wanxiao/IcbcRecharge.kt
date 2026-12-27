package com.tstc.zstangshi.wanxiao

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * 跳转工商银行 App（com.icbc）的微应用「一卡通」充值。
 *
 * 工银行 App 的 Manifest 注册了 `com.icbc.androidclient` scheme（由 NewLoadingActivity 接收），
 * 其 dex 里可见两条深链模板：
 *   `com.icbc.androidclient://startType=microprogram&miniId=`  （微应用直达）
 *   `com.icbc.androidclient://startType=PORTALINJECT&menuId=...`
 * 其中 miniId 是工行侧为每个微应用分配的编号，唐山师范学院的「一卡通」编号未公开；
 * 拿不到真实的 miniId 时不硬猜，退化为拉起工行首页，由 App 内的说明卡片指引用户
 * 搜索「微应用 → 一卡通」（首页搜索 / 话题入口都能到）。
 */
object IcbcRecharge {

    private const val PKG = "com.icbc"
    private const val SCHEME_MAIN = "com.icbc.androidclient://"
    private const val SCHEME_MICRO = "com.icbc.androidclient://startType=microprogram&miniId="

    /** 已知的工行微应用「一卡通」miniId（如有）；为空则打开工行首页并给出指引。 */
    private const val MINI_ID = ""

    @JvmStatic
    fun open(host: Activity) {
        val url = if (MINI_ID.isNotEmpty()) SCHEME_MICRO + MINI_ID else SCHEME_MAIN
        val uri = Uri.parse(url)
        try {
            host.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(PKG)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // 落到无包名重试
        } catch (e: SecurityException) {
            Toast.makeText(host, "无法打开工商银行 App", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            host.startActivity(Intent(Intent.ACTION_VIEW, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(host, "未安装工商银行 App", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(host, "无法打开工商银行 App", Toast.LENGTH_SHORT).show()
        }
    }
}
