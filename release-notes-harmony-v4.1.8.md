## 掌上唐师 · 鸿蒙专版 v4.1.8-harmony · 同步标准版 4.1.1

> versionCode **73** · 2026-12-18 · 适用于 **鸿蒙 / HarmonyOS 设备**（含实况窗能力）
> 文件：`zstangshi-harmony-4.1.8.apk` · 1,834,327 字节（约 1.75 MiB）
> SHA-256：`0d0fa2883af1e3bd62f42db8bc1f73675bde7bb4f42415c66b5d59e40d7447c7`
> 与标准版同包名、不同签名，**从标准版切换需先卸载**；鸿蒙旧版可覆盖安装（若签名一致）

本版把标准版 4.1.0 之后的改动全部同步到鸿蒙专版，保留实况窗与兼容层加固。

---

### 同步内容

- **成绩页统一**：首页宫格「成绩」走底栏切换，只保留下栏成绩页（学期筛选 / 下拉刷新 / 顶栏刷新）；快照未变不重建，启动预热创建，点「成绩」不卡。
- **后台自动登录修复**：启动不误弹登录页；后台登录期间静默等待，登录完成自动读取；失败留在成绩页点「重新读取」再进登录页。
- **液态玻璃底栏水滴**：图标文字随透镜一起折射与色散、去掉底栏内容模糊层、加大向内弯折色散范围、按压/切换时底栏元素放大 1.2 倍、修复悬停两键之间底栏左右抖动。
- **文案精简**：精简各板块冗余小字，保留「百度唐山师范学院贴吧吧务组」「正方教务系统 · 教务处校历」等全称；移除「我的」同步课表下方小字，说明保留在弹窗；成绩/绩点时间加「 · 下拉刷新」；「今天没课」提示恢复原文。
- **界面延续**：顶部渐变毛玻璃覆盖所有长页面，底栏液态玻璃；多课表管理与滚轮课表设置、时间指针；课程实况窗（鸿蒙专版）保持可用。

---

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 4.1.8-harmony（versionCode 73） |
| 文件 | `zstangshi-harmony-4.1.8.apk`，1,834,327 字节（约 1.75 MiB） |
| 系统 | Android 8.0（API 26）及以上 / HarmonyOS 兼容层 |
| 包名 | `com.tstc.zstangshi`（桌面名「掌上唐师·鸿蒙版」） |
| SHA-256 | `0d0fa2883af1e3bd62f42db8bc1f73675bde7bb4f42415c66b5d59e40d7447c7` |

```bash
certutil -hashfile zstangshi-harmony-4.1.8.apk SHA256   # Windows
sha256sum zstangshi-harmony-4.1.8.apk                   # macOS / Linux
```

逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)，
鸿蒙专版说明见 [harmony-android/README.md](https://github.com/Chanmingfei/zstangshi/blob/main/harmony-android/README.md)。
