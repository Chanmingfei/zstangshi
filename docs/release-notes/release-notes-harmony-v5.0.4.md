## 掌上唐师 · 鸿蒙专版 v5.0.4-harmony · 升级到 v5 COUI 界面

> versionCode **78** · 2027-01-01 · 适用于 **鸿蒙 / HarmonyOS 设备**
> 文件：`zstangshi-harmony-5.0.4.apk` · 34,889,797 字节（约 33.3 MiB）
> SHA-256：`a3a0105cccf1815d10c1979a5c59dd0f6435e19aafaa75f3d210236651a6dda8`
> 与标准版同包名、**不同签名**，从标准版切换需先卸载；已装鸿蒙专版 v4（`harmony-v4.1.16`）可直接覆盖安装（同一鸿蒙签名）

鸿蒙专版正式升级到 v5：与标准版共用同一份 COUI / Compose 源码，通过 `harmony` 渠道打包，功能、界面、主题配色与标准版 v5.0.4 完全一致，并保留鸿蒙专属适配。

---

### 本版内容

- **同步 v5.0.4 全部更新**：COUI（Compose）界面（首页 / 课表 / 成绩 / 学分绩点 / 校历 / 校园卡 / 实时公交 / 我的 / 自主选课 / 班级课表 / 课表管理 / 上课时间）、7 套主题配色与深浅色跟随系统、平板宽屏左侧竖排胶囊导航、二级页统一铺满、下拉刷新同步、自动登录内嵌刷新、实时公交进页流畅优化、教务登录与取数提速、全量代码审查加固（详见标准版 v5.0.4 发布说明）。
- **鸿蒙专属适配**：
  - **课程实况窗**：`HarmonyLive` 按系统能力双档降级 —— API 36+ 的鸿蒙兼容层走「实况窗协议直连」；没有实况协议的鸿蒙 4.x / 3.x 走「常驻通知 + 系统计时器」等效实况窗（通知不可划掉、倒计时实时走秒、锁屏可见 `VISIBILITY_PUBLIC`、`setLocalOnly(true)` 不跨设备同步）。「我的 → 课程实况窗」会直接写出当前「显示形态」与说明，只有协议可用时才显示「实况窗权限」行。
  - **全局崩溃兜底**：`ZstsApp` 安装 `CrashGuard`，兼容层缺失的 API 抛 `Error` 时不再弹出「应用已停止」，崩溃日志写到 `Android/data/com.tstc.zstangshi/files/crash/harmony-*.log`。
  - **兼容层保护**：窗口 / 系统栏 / insets / 小组件 / 通知 / 下载 / 网络检测全部改为捕获 `Throwable` 并退回旧接口；教务表单编码改用 `URLEncoder.encode(String, "UTF-8")`，避免鸿蒙 core-oj 缺 Java 10 重载导致登录报错。
- **双版本隔离**：
  - 桌面名 **掌上唐师·鸿蒙版**，「我的 → 关于」显示「版本类型：鸿蒙专版 · HarmonyOS 适配」；
  - 独立签名（`keystore/harmony.keystore`，与鸿蒙专版 v4 同源）、独立版本号（`harmony-version.properties`）；
  - **自动更新独立通道**：鸿蒙版只发现 `harmony-vX.Y.Z` 的 Release，且附件必须带 `harmony`；标准版只发现 `vX.Y.Z`，两版互不串包。

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 5.0.4-harmony（versionCode 78） |
| 文件 | `zstangshi-harmony-5.0.4.apk` |
| 大小 | 34,889,797 字节（约 33.3 MiB） |
| SHA-256 | `a3a0105cccf1815d10c1979a5c59dd0f6435e19aafaa75f3d210236651a6dda8` |
| 包名 | `com.tstc.zstangshi`（桌面名「掌上唐师·鸿蒙版」） |
| 最低系统 | Android 12（API 31）/ HarmonyOS 兼容层 |

```bash
certutil -hashfile zstangshi-harmony-5.0.4.apk SHA256   # Windows
sha256sum zstangshi-harmony-5.0.4.apk                   # macOS / Linux
```

- 已装 `harmony-v4.1.16` 可直接覆盖，登录状态、课表、收藏、主题设置保留（升级后首次启动为 v5 新界面）。
- 从标准版（`zstangshi-v5.0.4.apk`）切换：两版包名相同、签名不同，需先卸载标准版再装鸿蒙版，**卸载会清掉本地课表与登录态**。
- 逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)。
