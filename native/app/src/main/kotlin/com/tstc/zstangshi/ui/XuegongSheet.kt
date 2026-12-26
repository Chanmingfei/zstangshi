package com.tstc.zstangshi.ui

import android.app.Activity
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import com.tstc.zstangshi.R

/**
 * 学工系统账号密码弹层：首次进入学工页的设置提示，以及「我的 → 学工系统设置」里的更新入口共用。
 *
 * 学工系统是独立的一套账号密码（和教务不是同一个登录态），所以单独存取、单独提示。
 */
object XuegongSheet {

    fun interface OnSave {
        fun onSave(user: String, pass: String)
    }

    fun interface OnAction {
        fun run()
    }

    @JvmStatic
    fun show(
        host: Activity,
        title: String,
        message: String,
        user: String,
        pass: String,
        saveLabel: String,
        otherLabel: String?,
        onSave: OnSave,
        onOther: OnAction?
    ) {
        val dp = Math.round(host.resources.displayMetrics.density)

        val box = LinearLayout(host)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp * 20, 0, dp * 20, dp * 16)

        val t = TextView(host)
        t.text = title
        t.textSize = 16f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(ThemeColors.color(host, R.color.text_primary))
        t.setPadding(dp * 2, dp * 4, 0, dp * 6)
        box.addView(t)

        if (message.isNotEmpty()) {
            val m = TextView(host)
            m.text = message
            m.textSize = 12.5f
            m.setTextColor(ThemeColors.color(host, R.color.text_secondary))
            m.setLineSpacing(dp * 3f, 1f)
            m.setPadding(dp * 2, 0, dp * 2, dp * 12)
            box.addView(m)
        }

        box.addView(fieldLabel(host, "学工账号", dp))
        val userInput = EditText(host)
        userInput.hint = "请输入学工账号"
        userInput.setHintTextColor(ThemeColors.color(host, R.color.text_tertiary))
        userInput.setTextColor(ThemeColors.color(host, R.color.text_primary))
        userInput.textSize = 15f
        userInput.isSingleLine = true
        userInput.inputType = InputType.TYPE_CLASS_TEXT
        userInput.imeOptions = EditorInfo.IME_ACTION_NEXT
        ThemeRecolor.setBackground(userInput, host, R.drawable.input_bg)
        userInput.setPadding(dp * 14, dp * 11, dp * 14, dp * 11)
        if (user.isNotEmpty()) userInput.setText(user)
        box.addView(
            userInput, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        box.addView(fieldLabel(host, "密码", dp))
        val passInput = EditText(host)
        passInput.hint = "请输入学工密码"
        passInput.setHintTextColor(ThemeColors.color(host, R.color.text_tertiary))
        passInput.setTextColor(ThemeColors.color(host, R.color.text_primary))
        passInput.textSize = 15f
        // setSingleLine 会重置 inputType，必须先单行再设密码类型
        passInput.isSingleLine = true
        passInput.imeOptions = EditorInfo.IME_ACTION_DONE
        passInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        ThemeRecolor.setBackground(passInput, host, R.drawable.input_bg)
        passInput.setPadding(dp * 14, dp * 11, dp * 14, dp * 11)
        if (pass.isNotEmpty()) passInput.setText(pass)
        box.addView(
            passInput, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val tip = TextView(host)
        tip.text = "账号密码提示：默认密码为身份证号后六位 + 姓名首字母（其中第一个字母大写）+@，比如王菲璐：123456Wfl@，登录账号为学号。"
        tip.textSize = 11.5f
        tip.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        tip.setLineSpacing(dp * 2.5f, 1f)
        tip.setPadding(dp * 2, dp * 4, dp * 2, 0)
        box.addView(tip)

        val actions = LinearLayout(host)
        actions.orientation = LinearLayout.HORIZONTAL
        val alp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        alp.topMargin = dp * 18
        box.addView(actions, alp)

        val handle = arrayOfNulls<Sheet.Handle>(1)

        if (otherLabel != null) {
            val other = TextView(host)
            other.text = otherLabel
            other.textSize = 14f
            other.gravity = Gravity.CENTER
            other.setTextColor(ThemeColors.color(host, R.color.text_secondary))
            ThemeRecolor.setBackground(other, host, R.drawable.btn_outline)
            other.setPadding(dp * 8, 0, dp * 8, 0)
            other.setOnClickListener {
                handle[0]?.dismiss()
                onOther?.run()
            }
            actions.addView(
                other, LinearLayout.LayoutParams(0, dp * 44, 1f)
            )
        }

        val save = TextView(host)
        save.text = saveLabel
        save.textSize = 14f
        save.typeface = Typeface.DEFAULT_BOLD
        save.gravity = Gravity.CENTER
        save.setTextColor(0xFFFFFFFF.toInt())
        ThemeRecolor.setBackground(save, host, R.drawable.btn_primary)
        save.setOnClickListener {
            val u = userInput.text.toString().trim()
            val p = passInput.text.toString()
            if (u.isEmpty()) {
                Toast.makeText(host, "请填写学工账号", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (p.isEmpty()) {
                Toast.makeText(host, "请填写学工密码", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            handle[0]?.dismiss()
            onSave.onSave(u, p)
        }
        val slp = LinearLayout.LayoutParams(
            if (otherLabel != null) 0 else ViewGroup.LayoutParams.MATCH_PARENT, dp * 44,
            if (otherLabel != null) 1f else 0f
        )
        if (otherLabel != null) slp.leftMargin = dp * 10
        actions.addView(save, slp)

        // 高度按内容自适应，不留底部空白
        handle[0] = Sheet.show(host, box, -1)
        handle[0]?.adjustResize()
    }

    private fun fieldLabel(host: Activity, text: String, dp: Int): TextView {
        val v = TextView(host)
        v.text = text
        v.textSize = 12.5f
        v.typeface = Typeface.DEFAULT_BOLD
        v.setTextColor(ThemeColors.color(host, R.color.text_tertiary))
        v.setPadding(dp * 2, dp * 8, 0, dp * 6)
        return v
    }
}
