## 掌上唐师 v4.1.9 · 桌面图标更换为新校徽

> versionCode **78** · 2026-12-19 · 适用于 **普通 Android** 设备（小米 / OPPO / vivo / 三星 / 一加 …）
> 文件：`zstangshi-v4.1.9.apk` · 4,624,048 字节（约 4.41 MiB）
> SHA-256：`8c1a54e7ed5b83e99d0849ab9e16eedaf9572f1ec4a4ae2d82d177cee8a2fd9f`
> 签名与 v4.1.8 / v4.1.3 / v4.1.2 / v4.1.1 / v4.1.0 / v3.x 一致（`CN=ZSTS`），**可直接覆盖安装**

本版只做一件事：把桌面图标换成学校新校徽。功能与 v4.1.8 完全一致，未改动任何逻辑。

---

### 图标

- 桌面图标替换为新校徽（酒红色圆角方块）。
- 已裁掉原图四周白边，圆角外侧转为透明，与既有图标风格一致；透明像素统一处理，视觉无差别。

### v4.1.8 功能回顾（本版全部保留）

- 推荐课表：学年 / 学期筛选、单个推荐课表导入我的课表（覆盖 / 合并）、班级清单一次取全并滚动续加载、系统返回逐级退回。
- 学工系统：记住密码、自动填充并登录、账号密码弹窗优化、「我的 → 学工系统设置」板块。
- 个人课表：周次快捷按钮间距优化。

---

### 安装

| 项目 | 值 |
| --- | --- |
| 版本 | 4.1.9（versionCode 78） |
| 文件 | `zstangshi-v4.1.9.apk`，4,624,048 字节（约 4.41 MiB） |
| 系统 | Android 8.0（API 26）及以上，目标 Android 14（API 34） |
| 签名 | `CN=ZSTS`，证书 SHA-256 `5999bc84cd45f1e55b6afc711cfa0c53825b1bf40fa3530606d5e990cada11de` |
| SHA-256 | `8c1a54e7ed5b83e99d0849ab9e16eedaf9572f1ec4a4ae2d82d177cee8a2fd9f` |

直接覆盖安装 v4.1.8 / v4.1.3 / v4.1.2 / v4.1.1 / v4.1.0 / v4.0.x / v3.x 即可，登录状态、课表、收藏都保留。

```bash
certutil -hashfile zstangshi-v4.1.9.apk SHA256   # Windows
sha256sum zstangshi-v4.1.9.apk                   # macOS / Linux
```

安装后打开 App，「我的 → 关于 → 检查更新」可看到当前版本 **4.1.9**。
逐条修补记录见 [CHANGELOG.md](https://github.com/Chanmingfei/zstangshi/blob/main/CHANGELOG.md)。
