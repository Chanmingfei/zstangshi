package com.tstc.zstangshi

import com.tstc.zstangshi.ui.safeEnableEdgeToEdge
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import com.tstc.zstangshi.coui.CouiAppState
import com.tstc.zstangshi.coui.CouiCampusCardController
import com.tstc.zstangshi.coui.CouiCampusCardScreen
import com.tstc.zstangshi.coui.CouiHost
import com.tstc.zstangshi.coui.CouiZstsTheme
import com.tstc.zstangshi.coui.EXTRA_SHORTCUT_COLD
import com.tstc.zstangshi.coui.couiSchemeFor
import com.tstc.zstangshi.coui.CouiPalettes
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.ui.PageSlide

/**
 * 校园卡（完美校园 + 智慧用水 / 约澡）二级页 —— v5 COUI 重写版。
 *
 * 页面结构、组件与动效全部走 COUI：大标题折叠顶栏 + 下拉刷新 + 分组卡片；
 * 业务逻辑（短信登录、余额 / 流水、约澡预约 / 取消 / 限时限额、通知同步）与旧版一致，
 * 由 [CouiCampusCardController] 持有。
 */
class CampusCardActivity : ComponentActivity() {

    private var slide: PageSlide? = null
    private lateinit var controller: CouiCampusCardController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        safeEnableEdgeToEdge()
        val state = CouiAppState(Store(applicationContext))
        controller = CouiCampusCardController(this, Store(applicationContext))
        setContent {
            CouiZstsTheme(state) {
                CouiHost { CouiCampusCardScreen(controller, onBack = { closePage() }) }
            }
        }
        val pageColor = currentScheme(state).background.toArgb()
        val s = PageSlide(this, pageColor)
        slide = s
        if (intent.getBooleanExtra(EXTRA_SHORTCUT_COLD, false)) s.enterInstant() else s.enter()
        s.attachBack()
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CouiCampusCardController.REQ_BATH_NOTIFY) controller.syncBathNotify()
    }

    override fun onDestroy() {
        controller.dispose()
        super.onDestroy()
    }

    private fun currentScheme(state: CouiAppState) =
        couiSchemeFor(
            CouiPalettes.of(state.paletteKey),
            state.isDark(
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES,
            ),
        )

    private fun closePage() {
        val s = slide
        if (s != null) s.finish() else finish()
    }

    /** 系统返回（无预测性回调的旧系统 / 硬件返回键）走 PageSlide 的滑出动画。 */
    @Deprecated("PageSlide 自行处理返回滑出")
    override fun onBackPressed() {
        closePage()
    }

    companion object {
        @JvmStatic
        fun open(host: android.content.Context) {
            host.startActivity(android.content.Intent(host, CampusCardActivity::class.java))
        }
    }
}
