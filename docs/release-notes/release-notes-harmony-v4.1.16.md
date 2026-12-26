## 掌上唐师 · 鸿蒙专版 v4.1.16-harmony · 桌面图标更换为新校徽

> versionCode **77** · 2026-12-19 · 适用于 **鸿蒙 / HarmonyOS 设备**（含实况窗能力）
> 文件：`zstangshi-harmony-4.1.16.apk` · 2,514,613 字节（约 2.40 MiB）
> SHA-256：`250487440b65f7a2507a3c4f923cde39e09ee8e7a5c780e3430107f003a157c9`
> 与标准版同包名、不同签名，**从标准版切换需先卸载**；鸿蒙旧版可覆盖安装（若签名一致）

本版只做一件事：把桌面图标换成学校新校徽。功能与 v4.1.15-harmony 完全一致，未改动任何逻辑。

---

### 图标

- 桌面图标替换为新校徽（酒红色圆角方块），裁掉四周白边、圆角外侧转透明，与既有图标风格一致。

### v4.1.15-harmony 功能回顾（本版全部保留）

- 推荐课表：学年 / 学期筛选、导入我的课表（覆盖 / 合并）、班级清单取全并滚动续加载、系统返回逐级退回。
- 学工系统：记住密码、自动填充并登录、账号密码弹窗优化、「我的 → 学工系统设置」板块。
- 个人课表：周次快捷按钮间距优化；保留实况窗与兼容层加固。

---

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 4.1.16-harmony（versionCode 77） |
| 文件 | `zstangshi-harmony-4.1.16.apk`，2,514,613 字节（约 2.40 MiB） |
| 系统 | Android 8.0（API 26）及以上 / HarmonyOS 兼容层 |
| 包名 | `com.tstc.zstangshi`（桌面名「掌上唐师·鸿蒙版」） |
| SHA-256 | `250487440b65f7a2507a3c4f923cde39e09ee8e7a5c780e3430107f003a157c9` |

```bash
certutil -hashfile zstangshi-harmony-4.1.16.apk SHA256   # Windows
sha256sum zstangshi-harmony-4.1.16.apk                   # macOS / Linux
```

逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)，
鸿蒙专版说明见 [harmony-android/README.md](https://github.com/Chanmingfei/zstangshi/blob/main/harmony-android/README.md)。
