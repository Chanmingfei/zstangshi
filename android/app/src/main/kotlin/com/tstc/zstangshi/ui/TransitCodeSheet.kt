package com.tstc.zstangshi.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import com.tstc.zstangshi.R
import com.tstc.zstangshi.bus.BusStore
import com.tstc.zstangshi.bus.TransitCode

/** 长按乘车码。关闭记忆立即生效，开启时在本弹层里选择默认渠道。 */
object TransitCodeSheet {
    fun show(host: Activity, store: BusStore) {
        if (host.isFinishing || host.isDestroyed) return
        fun dp(n: Int) = Math.round(host.resources.displayMetrics.density * n)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val box = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(16))
        }
        box.addView(TextView(host).apply {
            text = "乘车码"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(ThemeColors.color(host, R.color.text_primary))
        })
        val remember = Checks.create(host, "记住选择，下次直接打开", store.transitCode() != TransitCode.ASK)
        remember.minimumHeight = dp(46)
        box.addView(remember)
        val status = TextView(host).apply {
            textSize = 12.5f
            setTextColor(ThemeColors.color(host, R.color.text_secondary))
            setPadding(dp(8), 0, dp(8), dp(10))
        }
        box.addView(status)
        lateinit var handle: Sheet.Handle
        lateinit var refresh: () -> Unit
        val brand = ThemeColors.color(host, R.color.brand)
        val secondary = ThemeColors.color(host, R.color.text_secondary)
        val choices = TransitCode.ids().associateWith { id ->
            val installed = TransitCode.installed(host, id)
            val row = LinearLayout(host).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(11), dp(10), dp(11))
                isFocusable = true
            }
            val labels = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(host).apply {
                text = TransitCode.label(id)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeColors.color(host, R.color.text_primary))
            })
            labels.addView(TextView(host).apply {
                text = TransitCode.desc(id) + if (installed) "" else "（未安装）"
                textSize = 12f
                setPadding(0, dp(3), 0, 0)
                setTextColor(secondary)
            })
            row.addView(labels, LinearLayout.LayoutParams(0, wrap, 1f))
            val radio = RadioButton(host).apply {
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                buttonTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(brand, secondary)
                )
            }
            row.addView(radio)
            row.setOnClickListener {
                if (!installed) {
                    Toast.makeText(host, if (id == TransitCode.ALIPAY) "未安装支付宝，无法打开乘车码"
                        else "未安装云闪付客户端，无法打开乘车码", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (remember.isChecked) {
                    // 记住选择模式下，渠道行是默认项选择器。保留弹层让用户
                    // 看到当前勾选结果，也可以继续改选后再点「完成」。
                    store.setTransitCode(id)
                    radio.isChecked = true
                    refresh()
                    return@setOnClickListener
                }
                // 关闭记住选择后，渠道行恢复为一次性跳转入口。
                handle.dismiss()
                TransitCode.open(host, id)
            }
            box.addView(row, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(8) })
            row to radio
        }

        refresh = {
            val current = store.transitCode()
            status.text = when {
                !remember.isChecked -> "每次询问，点选渠道仅本次打开"
                current == TransitCode.ASK -> "选择下次默认打开的乘车码"
                else -> "默认使用" + TransitCode.label(current)
            }
            for ((id, choice) in choices) {
                val (row, radio) = choice
                radio.visibility = if (remember.isChecked) View.VISIBLE else View.GONE
                radio.isChecked = current == id
                row.isSelected = radio.isChecked
                val fill = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(if (radio.isChecked) alphaOf(brand, 0.18f) else
                        alphaOf(if (ThemeColors.isNight(host)) Color.WHITE else Color.BLACK, 0.08f))
                }
                row.background = RippleDrawable(ColorStateList.valueOf(alphaOf(brand, 0.16f)), fill, null)
            }
        }
        remember.setOnCheckedChangeListener { _, on ->
            if (!on) store.setTransitCode(TransitCode.ASK)
            refresh()
        }
        refresh()
        box.addView(TextView(host).apply {
            text = "由于微信限制，暂不提供微信乘车码跳转"
            textSize = 12f
            setTextColor(secondary)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(16))
        })
        box.addView(Sheet.dialogAction(host, "完成", true) { handle.dismiss() },
            LinearLayout.LayoutParams(match, wrap))
        handle = Sheet.showCentered(host, box)
    }
}
