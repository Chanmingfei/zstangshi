package com.tstc.zstangshi.coui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardActions
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.CouiTheme
import com.tstc.zstangshi.BusActivity
import com.tstc.zstangshi.R
import com.tstc.zstangshi.WebViewActivity
import com.tstc.zstangshi.data.Store
import com.tstc.zstangshi.jw.Auth
import com.tstc.zstangshi.jw.JwSession
import com.tstc.zstangshi.widget.TodayWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * COUI 版登录页。
 *
 * 版式沿用原 LoginActivity：整屏居中 —— 品牌区（校徽 + 应用名 + 标语）+ 表单卡片
 * （学号、密码、记住密码 / 自动登录、错误条、登录按钮），卡片外是「仅登录学工系统」、
 * 「仅使用实时公交」、「先看看课表」和隐私说明。
 *
 * 交互口径（与原版一致）：
 *   · 勾了「自动登录」就一定要记住密码，两个勾互相咬住；
 *   · 登录成功才写盘，失败的输入留在框里不丢；
 *   · 自动登录等待页：只显示校徽 + 校名 + 三颗呼吸圆点 + 「自动登录中」；
 *   · 底部「先看看课表」是逃生门。
 */
@Composable
fun CouiLoginScreen(
    autoWait: Boolean,
    returnMode: Boolean,
    initialMessage: String?,
    onFinish: () -> Unit,
    onGoMain: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx.applicationContext) }
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark

    // autoWait：等后台自动登录结束；结束后如果是 OK 就 finish，失败交给表单
    var waiting by remember { mutableStateOf(autoWait) }
    var error by remember { mutableStateOf(initialMessage ?: "") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(autoWait) {
        if (!autoWait) return@LaunchedEffect
        while (waiting) {
            if (JwSession.backgroundSettled()) {
                if (JwSession.isReady()) {
                    onFinish()
                } else {
                    waiting = false
                    error = if (JwSession.message.isNotEmpty()) JwSession.message else "自动登录失败，请手动登录"
                }
                break
            }
            delay(500)
        }
    }

    if (waiting) {
        CouiLoginWaiting(scheme = scheme, muted = scheme.onSurfaceVariant, dark = dark)
        return
    }

    var id by remember { mutableStateOf(store.user()) }
    var pwd by remember { mutableStateOf(if (store.rememberPwd() && store.pass().isNotEmpty()) store.pass() else "") }
    var remember by remember { mutableStateOf(store.rememberPwd() || store.autoLogin()) }
    var auto by remember { mutableStateOf(store.autoLogin()) }
    var pwdShown by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun submit() {
        if (busy) return
        val u = id.trim()
        val p = pwd
        if (u.isEmpty()) {
            error = "先填学号"
            return
        }
        if (p.isEmpty()) {
            error = "先填密码"
            return
        }
        error = ""
        busy = true
        scope.launch {
            val sameAccount = store.user().isNotEmpty() && store.user() == u
            val o = withContext(Dispatchers.IO) {
                try {
                    Auth.loginAndMaybeSync(u, p, store, true, sameAccount)
                } catch (e: Exception) {
                    null
                }
            }
            busy = false
            if (o == null || !o.ok) {
                error = o?.message?.ifEmpty { null } ?: "登录失败，请再试一次"
                return@launch
            }
            // 成功：按勾选落盘
            val keepPwd = remember || auto
            store.setRememberPwd(keepPwd)
            store.setAutoLogin(auto)
            if (keepPwd) store.saveLogin(u, p) else store.saveUser(u)
            JwSession.markManualLogin()
            TodayWidget.refreshAll(ctx)
            onGoMain()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
        // ── 品牌区：左校徽 + 右「掌上唐师」书法（拼接成一张图，颜色统一） ──
        Image(
            painter = painterResource(if (dark) R.drawable.login_brand_dark else R.drawable.login_brand),
            contentDescription = "掌上唐师",
            modifier = Modifier.width(236.dp).aspectRatio(401f / 132f),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "唐山师范学院 · 教务数据随身看",
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        // ── 表单卡片 ──
        Group {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                UnderlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = id,
                    onValueChange = { id = it.filter { ch -> ch.isDigit() }.take(20) },
                    dark = dark,
                    title = "学号",
                    placeholder = "10-12 位学号",
                    clearable = false,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(6.dp))
                UnderlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = pwd,
                    onValueChange = { pwd = it },
                    dark = dark,
                    title = "密码",
                    placeholder = "教务系统密码",
                    clearable = false,
                    visualTransformation = if (pwdShown) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailing = {
                        PasswordVisibilityButton(
                            visible = pwdShown,
                            dark = dark,
                            tint = scheme.onSurfaceVariant,
                            onToggle = { pwdShown = !pwdShown },
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))

                // 记住密码 / 自动登录：COUI 复选框
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CheckRow(
                        checked = remember,
                        label = "记住密码",
                        onToggle = {
                            remember = !remember
                            if (!remember) auto = false
                        },
                    )
                    Spacer(Modifier.width(18.dp))
                    CheckRow(
                        checked = auto,
                        label = "自动登录",
                        onToggle = {
                            auto = !auto
                            if (auto) remember = true
                        },
                    )
                }

                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        kind = CouiTextKind.GroupFooter,
                        color = Color(0xFFE0533F),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))

                // ── 登录按钮：放在卡片内，与「先不登录」等宽 ──
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    style = CouiButtonStyle.Primary,
                    onClick = { submit() },
                    enabled = !busy,
                ) {
                    Text(
                        text = if (busy) "登录中…" else "登 录",
                        kind = CouiTextKind.Button,
                        color = scheme.onAccent,
                    )
                }
                Spacer(Modifier.height(10.dp))

                // ── 不登录直接进入：App 中大部分功能不依赖教务会话 ──
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    style = CouiButtonStyle.Secondary,
                    onClick = onGoMain,
                ) {
                    Text(
                        text = "先不登录，使用其他功能",
                        kind = CouiTextKind.Button,
                        color = scheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "RSA 加密传输，仅本机保存",
            kind = CouiTextKind.GroupFooter,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
        }
        // ── 页脚：校园建筑线稿（透明底 + 主题品牌色染色，深浅色共用一张图） ──
        CampusSkyline(
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
/** 等待后台自动登录：校徽 + 校名 + 标语 + 三颗呼吸圆点 + 「自动登录中」。 */
@Composable
private fun CouiLoginWaiting(scheme: com.itos.coui.theme.CouiColorScheme, muted: Color, dark: Boolean) {
    val transition = rememberInfiniteTransition()
    Box(
        modifier = Modifier.fillMaxSize().background(scheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(if (dark) R.drawable.login_brand_dark else R.drawable.login_brand),
                contentDescription = "掌上唐师",
                modifier = Modifier.width(236.dp).aspectRatio(401f / 132f),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "唐山师范学院 · 教务数据随身看",
                kind = CouiTextKind.ItemSummary,
                color = muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { i ->
                    val alpha by transition.animateFloat(
                        initialValue = 0.25f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(700, easing = LinearEasing, delayMillis = i * 180),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    )
                    Box(
                        Modifier
                            .size(8.dp)
                            .alpha(alpha)
                            .clip(CircleShape)
                            .background(scheme.accent),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "自动登录中",
                kind = CouiTextKind.ItemSummary,
                color = muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 登录页的勾选行：COUI Checkbox + 文字，整行可点。 */
@Composable
private fun CheckRow(checked: Boolean, label: String, onToggle: () -> Unit) {
    val scheme = CouiTheme.colorScheme
    val dark = CouiTheme.isDark
    Row(
        modifier = Modifier.clickable(
            remember { MutableInteractionSource() },
            indication = null,
            onClick = onToggle,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            enabled = true,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurface,
        )
    }
}

/** 参考项目 DemoTextField.PasswordVisibilityButton：24×44dp 命中区 + 24dp 圆形按压反馈，眼睛图标切换显隐。 */
@Composable
private fun PasswordVisibilityButton(
    visible: Boolean,
    dark: Boolean,
    tint: Color,
    onToggle: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 44.dp)
            .clickable(source, indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .couiButtonFeedback(dark, source),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye),
                contentDescription = if (visible) "隐藏密码" else "显示密码",
                tint = tint,
            )
        }
    }
}
