# 旧版归档（v2 及更早）

这里是 4.0.0 纯原生 Kotlin 重写之前的 **WebView 套壳 + H5 前端**版本，仅作历史留存与查阅。
不再随现行版本维护、构建或发布，也不保证其依赖的教务 / 公交接口仍然可用。

| 路径 | 内容 |
| --- | --- |
| `web/` | 旧版 H5 前端（零构建、原生 ES Modules） |
| `android/` | 旧版 Android WebView 壳（Java + Gradle，v1.x / v2.x） |
| `v5-legacy-ui/` | v5 COUI 重写前的 View 页面（MainActivity / FeatureActivity / pages/ 等，v5.0.0 起移出主源码） |
| `tools/` | 旧版单测与规则守卫（`check-rules.mjs`、`test-*.mjs`、`jwxt-proxy.mjs`） |
| `docs/` | 旧版 PRD、架构设计、验收标准、无障碍核对单与教务抓取样本 |
| `reference/` | 小爱课程表学校适配脚本（设计参考，不参与构建） |
| `server.js` / `package.json` | 旧版本地静态预览服务与测试脚本入口 |
| `源码修改指南.txt` | v1.2.0 时代的源码包说明 |

## 现行版本在哪

- 标准版（普通 Android）：[`../android/`](../android/)
- 鸿蒙专版：[`../harmony-android/`](../harmony-android/)
- 项目总览与下载：[`../README.md`](../README.md)

## 旧版还能跑吗

可以本地预览旧 H5 页面（需 Node.js ≥ 18）：

```bash
cd old
node server.js       # http://127.0.0.1:5173
npm run verify       # 旧版单测 + 规则守卫
```

旧 APK 与旧发布说明不在本目录，见各版本 Release 与 [`../docs/release-notes/`](../docs/release-notes/)。
