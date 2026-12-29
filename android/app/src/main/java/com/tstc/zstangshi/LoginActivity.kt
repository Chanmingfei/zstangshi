package com.tstc.zstangshi

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tstc.zstangshi.coui.CouiAppState
import com.tstc.zstangshi.coui.CouiHost
import com.tstc.zstangshi.coui.CouiLegalGate
import com.tstc.zstangshi.coui.CouiLoginScreen
import com.tstc.zstangshi.coui.CouiMainActivity
import com.tstc.zstangshi.coui.CouiZstsTheme
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.jw.JwSession

/**
 * 登录页。
 *
 * 界面由 COUI（Compose）实现，见 [CouiLoginScreen]：
 * 整屏居中 —— 上面是 Logo + 校名标语，下面一张卡片装表单（学号、密码、记住密码 / 自动登录、
 * 错误条、登录按钮），卡片外面是「仅登录学工系统」、「仅使用实时公交」和一行隐私说明。
 *
 * 本 Activity 只保留壳与调用方约定：
 *   · EXTRA_RETURN：从「我的」进来补登录，成功后原地返回；
 *   · EXTRA_AUTO_WAIT：后台自动登录还在跑，本页先等结果，失败才交回表单；
 *   · EXTRA_MESSAGE：预置错误提示。
 *
 * 交互口径（与旧版一致）：
 *   · 勾了「自动登录」就一定要记住密码，两个勾互相咬住；
 *   · 登录成功才写盘，失败的输入留在框里不丢；
 *   · 底部的「先看看课表」是逃生门：教务连不上时，本地已有的课表不该被挡住。
 */
class LoginActivity : ComponentActivity() {

    private var store: Store? = null

    /** true = 从「我的」进来补登录，成功后原地返回，而不是再开一个 MainActivity。 */
    private var returnMode = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        store = Store(this)
        returnMode = intent != null && intent.getBooleanExtra(EXTRA_RETURN, false)
        val autoWait = intent != null && intent.getBooleanExtra(EXTRA_AUTO_WAIT, false)
        val initialMessage = intent?.getStringExtra(EXTRA_MESSAGE)
        setContent {
            val s = store!!
            val state = remember { CouiAppState(s) }
            // 首次打开：协议确认弹窗直接浮在登录页上方；同意后原地消失，露出下面的登录页（可登录或先不登录）
            var legalOk by remember { mutableStateOf(s.legalAccepted()) }
            CouiZstsTheme(state) {
                CouiHost {
                    Box(Modifier.fillMaxSize()) {
                        CouiLoginScreen(
                            autoWait = autoWait,
                            returnMode = returnMode,
                            initialMessage = initialMessage,
                            onFinish = { finish() },
                            onGoMain = { goMain() },
                        )
                        CouiLegalGate(
                            visible = !legalOk,
                            onAccept = {
                                s.acceptLegal()
                                legalOk = true
                            },
                            onExit = { finishAffinity() },
                        )
                    }
                }
            }
        }
    }

    private fun goMain() {
        if (returnMode) {
            // 从「我的」进来的：回到原来的主界面，界面自己刷新
            finish()
            return
        }
        val i = Intent(this, CouiMainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        finish()
    }

    override fun onDestroy() {
        // 从功能页 / 同步按钮弹进来的登录页：用户直接返回或没登成功就离开时，
        // 把挂起的动作清掉，避免以后在别的入口登录成功时突然跳到旧功能
        if (returnMode && !JwSession.isReady()) JwSession.clearPending()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_RETURN = "return_to_caller"
        /** 后台自动登录中：本页先等结果，失败再交给用户手动填。 */
        const val EXTRA_AUTO_WAIT = "auto_wait"
    }
}
