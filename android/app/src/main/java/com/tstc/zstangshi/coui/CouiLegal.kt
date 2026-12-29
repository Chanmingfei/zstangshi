package com.tstc.zstangshi.coui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.tstc.zstangshi.LegalActivity

/**
 * 首次打开 App 的《用户协议》《隐私政策》确认弹窗（COUI 居中主题色确认弹窗）。
 *
 * 未同意前不进入主界面、不发起任何联网请求；弹窗不能通过点外部或返回关闭：
 * 只能点「同意并继续」（写本地标记后转去登录页，可登录或「先不登录」）或
 * 「不同意并退出」（关闭整个 App）。同意一次后本地记住，之后启动不再弹出。
 */
@Composable
internal fun CouiLegalGate(
    visible: Boolean,
    onAccept: () -> Unit,
    onExit: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = CouiTheme.colorScheme
    CouiZstsDialog(
        visible = visible,
        title = "用户协议与隐私政策",
        placement = CouiDialogPlacement.Center,
        message = "欢迎使用掌上唐师。\n\n" +
                "本应用是个人开发者制作的开源校园辅助工具，与学校及任何第三方均无官方关联。" +
                "我们非常重视你的个人信息：不设服务器，你的数据仅保存在本机，不上传、不出售。" +
                "涉及的成绩、一卡通等数据均来自你本人有权访问的学校系统或第三方平台，仅作本地查询展示。\n\n" +
                "使用前，请你阅读并同意以下文档：",
        onDismissRequest = {},
        confirmAction = CouiDialogAction(
            text = "同意并继续",
            style = CouiButtonStyle.Primary,
            onClick = onAccept,
        ),
        dismissAction = CouiDialogAction(
            text = "不同意并退出",
            onClick = onExit,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LegalLinkRow(text = "查看《用户协议》") { LegalActivity.open(ctx, LegalActivity.TERMS) }
            LegalLinkRow(text = "查看《隐私政策》") { LegalActivity.open(ctx, LegalActivity.PRIVACY) }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "点击「同意并继续」即表示你已阅读并同意上述协议的全部内容；如不同意，请点击「不同意并退出」。",
                kind = CouiTextKind.GroupFooter,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )
        }
    }
}

/** 带底色的文档入口方框：左侧文字、右侧 COUI 统一 Next 箭头。 */
@Composable
private fun LegalLinkRow(text: String, onClick: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.accent.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            kind = CouiTextKind.ItemTitle,
            color = scheme.accent,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = CouiIcons.Filled.Next,
            contentDescription = null,
            tint = scheme.accent,
            modifier = Modifier.size(20.dp),
        )
    }
}
