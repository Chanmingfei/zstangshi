package com.tstc.zstangshi

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.jw.Auth
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.ui.LegalGate
import com.tstc.zstangshi.ui.ThemeColors

/**
 * 冷启动的第一屏（加载页）——只做品牌展示，不再在这里等教务。
 *
 * 已保存密码并登录过的设备：立刻进主界面，自动登录转到后台；
 * 没保存密码：亮一下去登录页。这样校园网再慢也不耽误看本地课表、实时公交。
 * 用户真点到需要教务的功能时，才由 [JwSession] 决定直接放行还是弹登录页。
 */
class SplashActivity : BaseActivity() {

    private val ui = Handler(Looper.getMainLooper())
    private var left = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val store = Store(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(pageColor())

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        val pad = dp(24)
        box.setPadding(pad, pad, pad, pad)

        val logo = ImageView(this)
        logo.setImageResource(R.drawable.login_badge)
        logo.adjustViewBounds = true
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        box.addView(
            logo, LinearLayout.LayoutParams(dp(200), ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        breathe(logo)

        val name = TextView(this)
        name.setText(R.string.app_name)
        name.setTextSize(22f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setTextColor(ThemeColors.color(this, R.color.text_primary))
        name.gravity = Gravity.CENTER
        name.letterSpacing = 0.04f
        val nlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        nlp.topMargin = dp(16)
        box.addView(name, nlp)

        val slogan = TextView(this)
        slogan.text = "唐山师范学院 · 教务数据随身看"
        slogan.setTextSize(12.5f)
        slogan.setTextColor(ThemeColors.color(this, R.color.text_secondary))
        slogan.gravity = Gravity.CENTER
        val slp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        slp.topMargin = dp(8)
        box.addView(slogan, slp)

        val dots = LinearLayout(this)
        dots.orientation = LinearLayout.HORIZONTAL
        dots.gravity = Gravity.CENTER
        for (i in 0 until 3) {
            val dot = View(this)
            val c = GradientDrawable()
            c.shape = GradientDrawable.OVAL
            c.setColor(ThemeColors.resolve(this, R.color.brand))
            dot.background = c
            dot.alpha = 0.24f
            val dlp2 = LinearLayout.LayoutParams(dp(6), dp(6))
            if (i > 0) dlp2.leftMargin = dp(8)
            dots.addView(dot, dlp2)
            pulse(dot, i * 160L)
        }
        val dlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dlp.topMargin = dp(32)
        box.addView(dots, dlp)

        val hasSaved = store.user().isNotEmpty() && store.pass().isNotEmpty()
        val status = TextView(this)
        status.setTextSize(11.5f)
        status.setTextColor(ThemeColors.color(this, R.color.text_tertiary))
        status.gravity = Gravity.CENTER
        status.text = when {
            !LegalGate.accepted(this) -> "请先阅读并同意协议"
            !hasSaved -> "正在进入…"
            Auth.canAutoLogin(store) -> "正在进入 · 教务将在后台登录"
            else -> "正在进入…"
        }
        val stlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        stlp.topMargin = dp(14)
        box.addView(status, stlp)

        val boxLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        boxLp.gravity = Gravity.CENTER
        root.addView(box, boxLp)
        setContentView(root)

        // 首次启动：先同意《用户协议》《隐私政策》，同意前不进入任何业务页面、不发起联网请求；
        // 同意一次后本地记住，之后启动不再弹出。
        val enter = Runnable { enterApp(store) }
        if (LegalGate.accepted(this)) {
            enter.run()
        } else {
            LegalGate.show(this, root, enter)
        }
    }

    private fun enterApp(store: Store) {
        val hasSaved = store.user().isNotEmpty() && store.pass().isNotEmpty()
        if (hasSaved) {
            // 存过密码的设备一律直接进主界面：开了自动登录就在后台登录，
            // 没开也绝不拿登录页挡住本地课表 / 实时公交；真用到教务功能时再由
            // JwSession 统一弹登录页（后台登好了就直接放行）
            if (Auth.canAutoLogin(store)) {
                JwSession.startBackground(applicationContext, store)
            } else {
                JwSession.reset()
            }
            ui.postDelayed({ goMain() }, 320)
        } else {
            JwSession.reset()
            ui.postDelayed({ goLogin("") }, 350)
        }
    }

    private fun breathe(v: View) {
        val a = ObjectAnimator.ofPropertyValuesHolder(
            v,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.86f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.995f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.995f)
        )
        a.duration = 1300
        a.repeatMode = ValueAnimator.REVERSE
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = AccelerateDecelerateInterpolator()
        a.start()
    }

    private fun pulse(dot: View, delayMs: Long) {
        val alpha = PropertyValuesHolder.ofKeyframe(
            View.ALPHA,
            Keyframe.ofFloat(0f, 0.24f),
            Keyframe.ofFloat(0.4f, 1f),
            Keyframe.ofFloat(1f, 0.24f)
        )
        val sx = PropertyValuesHolder.ofKeyframe(
            View.SCALE_X,
            Keyframe.ofFloat(0f, 0.86f),
            Keyframe.ofFloat(0.4f, 1f),
            Keyframe.ofFloat(1f, 0.86f)
        )
        val sy = PropertyValuesHolder.ofKeyframe(
            View.SCALE_Y,
            Keyframe.ofFloat(0f, 0.86f),
            Keyframe.ofFloat(0.4f, 1f),
            Keyframe.ofFloat(1f, 0.86f)
        )
        val a = ObjectAnimator.ofPropertyValuesHolder(dot, alpha, sx, sy)
        a.duration = 1200
        a.startDelay = delayMs
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = AccelerateDecelerateInterpolator()
        a.start()
    }

    private fun dp(v: Int): Int = Math.round(v * resources.displayMetrics.density)

    private fun goLogin(message: String) {
        val i = Intent(this, LoginActivity::class.java)
        i.putExtra(LoginActivity.EXTRA_MESSAGE, message)
        startActivity(i)
        left = true
        finish()
        overridePendingTransition(0, 0)
    }

    private fun goMain() {
        if (left) return
        val i = Intent(this, com.tstc.zstangshi.coui.CouiMainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        left = true
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
