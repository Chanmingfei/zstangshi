package com.tstc.zstangshi.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tstc.zstangshi.LegalActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.ThemeColors

/**
 * 首次启动的《用户协议》《隐私政策》同意弹窗。
 *
 * 规则：未同意前不进入任何业务页面、不发起任何联网请求；弹窗不可通过点外部 / 下拉关闭，
 * 只能点「同意并继续」或「不同意并退出」。同意后写入本地标记，以后启动不再弹出
 * （协议版本升级时把 Store.LEGAL_VERSION 加一即可重新征得同意）。
 */
object LegalGate {

    @JvmStatic
    fun accepted(c: Context): Boolean = Store(c).legalAccepted()

    /**
     * 在 [root]（Splash 的整页 FrameLayout）上盖一层遮罩 + 卡片。
     * 同意 → 写标记、移除遮罩并回调 [onAccept]；不同意 → 关闭整个 App。
     */
    @JvmStatic
    fun show(host: Activity, root: FrameLayout, onAccept: Runnable) {
        val dp = Math.round(host.resources.displayMetrics.density)

        val overlay = FrameLayout(host)
        overlay.setBackgroundColor(0x99000000.toInt())
        overlay.isClickable = true
        overlay.isFocusable = true

        val card = LinearLayout(host)
        card.orientation = LinearLayout.VERTICAL
        card.isClickable = true
        card.setPadding(dp * 22, dp * 22, dp * 22, dp * 16)
        val bg = GradientDrawable()
        bg.setColor(ThemeColors.color(host, R.color.bg_surface))
        bg.cornerRadius = dp * 20f
        card.background = bg
        card.elevation = dp * 12f

        // 标题
        val title = TextView(host)
        title.text = "用户协议与隐私政策"
        title.setTextSize(18f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(ThemeColors.color(host, R.color.text_primary))
        title.includeFontPadding = false
        card.addView(title)

        // 说明
        val body = TextView(host)
        body.text = "欢迎使用掌上唐师。\n\n" +
                "本应用是个人开发者制作的开源校园辅助工具，与学校及任何第三方均无官方关联。" +
                "我们非常重视你的个人信息：不设服务器，你的数据仅保存在本机，不上传、不出售。" +
                "涉及的成绩、一卡通等数据均来自你本人有权访问的学校系统或第三方平台，仅作本地查询展示。\n\n" +
                "使用前，请你阅读并同意以下文档："
        body.setTextSize(13.5f)
        body.setTextColor(ThemeColors.color(host, R.color.text_secondary))
        body.setLineSpacing(dp * 3.5f, 1f)
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        blp.topMargin = dp * 12
        card.addView(body, blp)

        // 两份文档入口
        val links = LinearLayout(host)
        links.orientation = LinearLayout.VERTICAL
        links.addView(linkRow(host, dp, "查看《用户协议》", LegalActivity.TERMS))
        links.addView(linkRow(host, dp, "查看《隐私政策》", LegalActivity.PRIVACY))
        val llp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        llp.topMargin = dp * 10
        card.addView(links, llp)

        // 同意指引小字
        val note = TextView(host)
        note.text = "点击「同意并继续」即表示你已阅读并同意上述协议的全部内容；如不同意，请点击「不同意并退出」。"
        note.setTextSize(11.5f)
        note.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        note.setLineSpacing(dp * 2.5f, 1f)
        val nlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        nlp.topMargin = dp * 10
        card.addView(note, nlp)

        // 主按钮：同意并继续
        val ok = button(host, dp, "同意并继续",
            ThemeColors.resolve(host, R.color.brand), 0xFFFFFFFF.toInt(), true)
        ok.setOnClickListener {
            Store(host).acceptLegal()
            root.removeView(overlay)
            onAccept.run()
        }
        val okLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        okLp.topMargin = dp * 16
        card.addView(ok, okLp)

        // 次按钮：不同意并退出
        val no = button(host, dp, "不同意并退出",
            ThemeColors.color(host, R.color.bg_sunken), ThemeColors.color(host, R.color.text_secondary), false)
        no.setOnClickListener { host.finishAffinity() }
        val noLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        noLp.topMargin = dp * 8
        card.addView(no, noLp)

        val clp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        )
        clp.leftMargin = dp * 22
        clp.rightMargin = dp * 22
        clp.topMargin = dp * 16
        clp.bottomMargin = dp * 16
        overlay.addView(card, clp)

        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** 打开文档：跳到应用内 LegalActivity 阅读，返回后弹窗仍在。 */
    private fun linkRow(host: Activity, dp: Int, label: String, kind: String): TextView {
        val v = TextView(host)
        v.text = "$label  ›"
        v.setTextSize(14f)
        v.typeface = Typeface.DEFAULT_BOLD
        v.setTextColor(ThemeColors.resolve(host, R.color.brand))
        v.gravity = Gravity.CENTER_VERTICAL
        v.setPadding(dp * 14, dp * 11, dp * 14, dp * 11)
        val g = GradientDrawable()
        g.setColor(ThemeColors.resolve(host, R.color.brand_soft))
        g.cornerRadius = dp * 12f
        v.background = g
        v.isClickable = true
        v.setOnClickListener { LegalActivity.open(host, kind) }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        if (kind == LegalActivity.PRIVACY) lp.topMargin = dp * 8
        v.layoutParams = lp
        return v
    }

    private fun button(host: Activity, dp: Int, text: String, bgColor: Int, fgColor: Int,
                       bold: Boolean): TextView {
        val v = TextView(host)
        v.text = text
        v.setTextSize(14.5f)
        v.gravity = Gravity.CENTER
        v.setTextColor(fgColor)
        if (bold) v.typeface = Typeface.DEFAULT_BOLD
        v.setPadding(dp * 14, dp * 13, dp * 14, dp * 13)
        v.includeFontPadding = false
        val g = GradientDrawable()
        g.setColor(bgColor)
        g.cornerRadius = dp * 14f
        v.background = g
        v.isClickable = true
        return v
    }
}
