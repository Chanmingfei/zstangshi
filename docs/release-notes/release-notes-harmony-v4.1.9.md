## 掌上唐师 · 鸿蒙专版 v4.1.9-harmony · 同步标准版 4.1.2

> versionCode **74** · 2026-12-18 · 适用于 **鸿蒙 / HarmonyOS 设备**（含实况窗能力）
> 文件：`zstangshi-harmony-4.1.9.apk` · 1,850,887 字节（约 1.77 MiB）
> SHA-256：`3876b13308e10e6665dd038f0782279a4bb934f0ca630b88e92f18bed6f61688`
> 与标准版同包名、不同签名，**从标准版切换需先卸载**；鸿蒙旧版可覆盖安装（若签名一致）

本版把标准版 4.1.2 的首页取件码入口同步到鸿蒙专版，保留实况窗与兼容层加固。

---

### 同步内容

- **首页入口改版**：学工系统卡片缩为半宽，与右侧新增的「拼多多取件码」等宽并排；学工副标题精简为「请假·问卷填写」。
- **拼多多取件码**：参考 gcp-schedule 的快捷方式预设，用私有 scheme `pinduoduo://com.xunmeng.pinduoduo/mdkd/package` 直达取件页；失败去包名兜底，未安装提示；清单 `<queries>` 声明拼多多包与 scheme。
- **主题色图标**：拼多多官方图标改色（白→主题蓝 `#0062CC`，红→透明），xxhdpi / xxxhdpi 两档，放在浅蓝圆角底上不突兀。

### 上一个版本 v4.1.8-harmony 简要亮点（刚发布的上一版）

- **同步标准版 4.1.1**：成绩页统一走底栏（快照未变不重建、启动预热）；后台自动登录修复，启动不再误弹登录页；液态玻璃底栏水滴去模糊、加大弯折色散、恢复按压缩放元素、修复悬停抖动。
- **文案精简**：各板块冗余小字精简，保留「百度唐山师范学院贴吧吧务组」「正方教务系统 · 教务处校历」等全称；成绩 / 绩点时间加「 · 下拉刷新」；「今天没课」恢复原文。
- **界面延续**：顶部渐变毛玻璃覆盖全部长页面、底栏液态玻璃、多课表管理与滚轮课表设置、课程实况窗保持可用。

---

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 4.1.9-harmony（versionCode 74） |
| 文件 | `zstangshi-harmony-4.1.9.apk`，1,850,887 字节（约 1.77 MiB） |
| 系统 | Android 8.0（API 26）及以上 / HarmonyOS 兼容层 |
| 包名 | `com.tstc.zstangshi`（桌面名「掌上唐师·鸿蒙版」） |
| SHA-256 | `3876b13308e10e6665dd038f0782279a4bb934f0ca630b88e92f18bed6f61688` |

```bash
certutil -hashfile zstangshi-harmony-4.1.9.apk SHA256   # Windows
sha256sum zstangshi-harmony-4.1.9.apk                   # macOS / Linux
```

逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)，
鸿蒙专版说明见 [harmony-android/README.md](https://github.com/Chanmingfei/zstangshi/blob/main/harmony-android/README.md)。
