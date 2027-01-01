## 掌上唐师 v5.0.4 · 全量代码审查加固 + 鸿蒙专版并入 v5（推荐更新）

> **稳定性版本，建议所有 v5.0.3 用户更新。**

> versionCode **133** · 2027-01-01 · 适用于 **普通 Android** 设备（小米 / OPPO / vivo / 三星 / 一加 …）
> 文件：`zstangshi-v5.0.4.apk` · 34,889,757 字节（约 33.3 MiB）
> SHA-256：`b6618514ce4ecd7ee5421029bbef498eaced900280ac8c82ba96da7afea0728f`
> 签名与 v5.0.3 / v5.0.2 / v5.0.1 / v5.0.0 / v4.x 一致，**可直接覆盖安装**

本版为 v5 全量代码审查后的稳定性更新，同时把鸿蒙专版并入 v5 同一份源码（`harmony` 渠道，见 `harmony-v5.0.4`）；标准版行为与 v5.0.3 一致，仅做健壮性加固。

---

### 全面代码审查与健壮性加固

- **系统栏 / 窗口接口兜底**：11 个 Activity 的 `enableEdgeToEdge()` 统一走 `safeEnableEdgeToEdge()`；`BaseActivity` 窗口配色与系统栏图标、`BusActivity` insets、`CouiApp` 系统栏控制器、`CouiMainActivity` / `WebViewActivity` 的 `WindowInsets.Type` 取 insets、`PageSlide` 全屏窗口标志全部改为 `try/catch(Throwable)`，在精简 ROM / 兼容层缺接口时退回旧接口或系统默认布局，不影响正常设备。
- **通知可靠性**：`FocusController` 的 `activeNotifications` 查询、通知开关 / 渠道查询分别兜底，单条通知异常不再阻断整轮发布；`FocusNotification` 保持原有 Android 16 实况通知视觉与行为不变。
- **桌面小组件**：`TodayWidget.refreshAll` 内部整体兜底（`AppWidgetManager` 缺失时静默跳过），`CouiMine.pinWidget` 改为捕获 `Throwable`，不再因小组件子系统异常影响登录 / 同步 / 保存课表。
- **自动更新**：`Updater` 中 `DownloadManager` 的入队 / 查询 / 取消 / 取安装包全部改为捕获 `Throwable`；`AutoCheck` 网络检测同样兜底。更新通道逻辑不变（标准版只发现 `vX.Y.Z`，鸿蒙版只发现 `harmony-vX.Y.Z`）。
- **教务表单编码**：`JwClient.encodeForm` 改用 `URLEncoder.encode(String, "UTF-8")`（Java 1.4 重载），替代 Java 10 才有的 `Charset` 重载，兼容旧运行时。
- **其他**：`JwClient` / `Updater` 等小处冗余清理，无行为变更。

### 双版本构建（standard / harmony）

- `android/app/build.gradle.kts` 新增 `edition` 维度：`standard`（本包，5.0.4 / 133）与 `harmony`（鸿蒙专版，5.0.4-harmony / 78）。
- 两个渠道共用 v5 COUI 源码；鸿蒙渠道额外包含 `HarmonyLive` 实况窗适配、`ZstsApp` + `CrashGuard` 全局崩溃兜底与兼容层保护，桌面名「掌上唐师·鸿蒙版」，独立签名 `keystore/harmony.keystore`。
- `android/build.sh` / `typecheck.sh` 支持 `standard | harmony | all`，可分别出包。

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 5.0.4（versionCode 133） |
| 文件 | `zstangshi-v5.0.4.apk` |
| 大小 | 34,889,757 字节（约 33.3 MiB） |
| SHA-256 | `b6618514ce4ecd7ee5421029bbef498eaced900280ac8c82ba96da7afea0728f` |
| 最低系统 | Android 12（API 31） |

```bash
certutil -hashfile zstangshi-v5.0.4.apk SHA256   # Windows
sha256sum zstangshi-v5.0.4.apk                   # macOS / Linux
```

- 已安装 v5.0.3 / v5.0.2 / v5.0.1 / v5.0.0 / v4.x 可直接覆盖，登录状态、课表、收藏、主题设置保留。
- **鸿蒙设备**请下载鸿蒙专版 [`harmony-v5.0.4`](https://github.com/Chanmingfei/zstangshi/releases/tag/harmony-v5.0.4)（`zstangshi-harmony-5.0.4.apk`，桌面名「掌上唐师·鸿蒙版」）；两版包名相同、签名不同，不能互相覆盖。
- 逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)。
