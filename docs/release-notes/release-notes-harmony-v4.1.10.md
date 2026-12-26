## 掌上唐师 · 鸿蒙专版 v4.1.10-harmony · 同步标准版 4.1.3（取件码双入口 + 兔喜取件码 + GPA）

> versionCode **75** · 2026-12-18 · 适用于 **鸿蒙 / HarmonyOS 设备**（含实况窗能力）
> 文件：`zstangshi-harmony-4.1.10.apk` · 1,859,253 字节（约 1.77 MiB）
> SHA-256：`d62ce7952435c7d64f5da4c8a8a64d821cea2ed8525f0fc0b356cb1eba96ca03`
> 与标准版同包名、不同签名，**从标准版切换需先卸载**；鸿蒙旧版可覆盖安装（若签名一致）

本版把标准版 4.1.3 的取件码双入口与 GPA 文案同步到鸿蒙专版，同时包含原 4.1.9-harmony（同步标准版 4.1.2）的全部内容，保留实况窗与兼容层加固。原 4.1.9-harmony 的 Release 已撤下，内容并入本说明。

---

### 同步内容（标准版 4.1.3）

- **首页入口整理**：第一排为「兔喜取件码 / 拼多多取件码」两张等宽卡（副标题分别「兔喜超市驿站」「菜鸟驿站」）；第二排恢复通栏的「学工系统」长条（副标题「请假·问卷填写」，右侧带 ›）。
- **新增「兔喜取件码」**：拉起支付宝「兔喜生活+」小程序并直达「我的签收码」页（`alipays://platformapi/startapp?appId=2021002175698278&page=.../picker-code...`）；先限定支付宝包名，失败去包名重试，未安装提示；清单 `<queries>` 补上 `alipays` scheme。
- **兔喜图标重绘**：以实机截图为准重绘为纯主题蓝 `#0062CC` / 透明底单色图标（左侧光滑圆弧、微笑镂空、下方两个圆点），xxhdpi / xxxhdpi 两档。
- **学分绩点文案**：「平均学分绩点」补上英文缩写 —— **平均学分绩点（GPA）**。

### 已并入本版的内容（标准版 4.1.2 / 鸿蒙 4.1.9-harmony）

- **新增「拼多多取件码」**：参考 gcp-schedule 的快捷方式预设，用私有 scheme `pinduoduo://com.xunmeng.pinduoduo/mdkd/package` 直达取件页；失败去包名兜底，未安装提示；清单 `<queries>` 声明拼多多包与 scheme。
- **拼多多图标改色**：官方图标白色部分 → 主题蓝 `#0062CC`，红色部分 → 透明，放在浅蓝圆角底上不突兀。

### 上一个版本 v4.1.8-harmony 简要亮点（同步标准版 4.1.1）

- **成绩页统一**：走底栏切换，快照未变不重建、启动预热；**后台自动登录修复**，启动不再误弹登录页；**液态玻璃底栏水滴**去模糊、加大弯折色散、恢复按压 / 切换缩放、修复悬停抖动；**文案精简**并保留「百度唐山师范学院贴吧吧务组」「正方教务系统 · 教务处校历」等全称。
- **界面延续**：顶部渐变毛玻璃覆盖全部长页面、底栏液态玻璃、多课表管理与滚轮课表设置、课程实况窗保持可用。

---

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 4.1.10-harmony（versionCode 75） |
| 文件 | `zstangshi-harmony-4.1.10.apk`，1,859,253 字节（约 1.77 MiB） |
| 系统 | Android 8.0（API 26）及以上 / HarmonyOS 兼容层 |
| 包名 | `com.tstc.zstangshi`（桌面名「掌上唐师·鸿蒙版」） |
| SHA-256 | `d62ce7952435c7d64f5da4c8a8a64d821cea2ed8525f0fc0b356cb1eba96ca03` |

```bash
certutil -hashfile zstangshi-harmony-4.1.10.apk SHA256   # Windows
sha256sum zstangshi-harmony-4.1.10.apk                   # macOS / Linux
```

逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)，
鸿蒙专版说明见 [harmony-android/README.md](https://github.com/Chanmingfei/zstangshi/blob/main/harmony-android/README.md)。
