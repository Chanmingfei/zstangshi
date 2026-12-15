package com.tstc.zstangshi.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.data.TimetableBundle
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 课表整体备份 / 恢复（JSON 文件，走系统文件选择器，无需 FileProvider）。
 * 入口在「我的 → 课表备份」。
 */
object TimetableBackup {

    const val REQ_IMPORT = 9201
    const val REQ_EXPORT = 9202

    /** 导出内容暂存：SAF 的 CREATE_DOCUMENT 回调里再写进用户选的文件。 */
    private var pendingExport = ""

    @JvmStatic
    fun startExport(host: Activity, store: Store) {
        try {
            pendingExport = TimetableBundle.fromStore(store).toJson()
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, "掌上唐师课表备份.json")
            host.startActivityForResult(i, REQ_EXPORT)
        } catch (e: Exception) {
            Toast.makeText(host, "导出失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @JvmStatic
    fun startImport(host: Activity) {
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
            host.startActivityForResult(i, REQ_IMPORT)
        } catch (e: Exception) {
            Toast.makeText(host, "无法打开文件选择器", Toast.LENGTH_SHORT).show()
        }
    }

    @JvmStatic
    fun onActivityResult(host: Activity, store: Store, requestCode: Int,
                         resultCode: Int, data: Intent?, onChange: Runnable?) {
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri: Uri = data.data ?: return
        try {
            when (requestCode) {
                REQ_EXPORT -> {
                    host.contentResolver.openOutputStream(uri)?.use {
                        it.write(pendingExport.toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(host, "已导出全部课表与作息", Toast.LENGTH_SHORT).show()
                }
                REQ_IMPORT -> {
                    val text = host.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                    } ?: throw Exception("读不到文件")
                    val count = TimetableBundle.fromJson(text).apply(store)
                    Toast.makeText(host, "已导入 $count 份课表", Toast.LENGTH_SHORT).show()
                    onChange?.run()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(host, "操作失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
