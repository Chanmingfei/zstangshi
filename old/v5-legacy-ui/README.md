# v5 旧版页面归档（COUI 重写前的 View 页面）

这里是 **5.0.0 COUI 全面重写**之后，从 `android/` 主源码里移出的旧版 View（XML / 原生控件）页面代码，仅作历史留存与查阅。

## 背景

v5 把主界面、课表、成绩、学分绩点、选课、班级课表、实时公交、校园卡、校历、课表管理 / 上课时间等页面逐一重写为 **COUI（Compose）** 实现，
并通过 `MainActivity` → `CouiMainActivity` 的替换把旧版入口全部切走。旧版页面在 5.0.0 起不再有入口、不再维护、不再构建。

## 归档内容

| 文件 | 原路径 | 说明 |
| --- | --- | --- |
| `MainActivity.kt` | `android/app/src/main/java/com/tstc/zstangshi/MainActivity.kt` | 旧版主界面（PageDeck + 底部 tab），5.0.0 起由 `coui.CouiMainActivity` 取代 |
| `SplashActivity.kt` | 同上目录 | 旧版加载 / 首次启动页 |
| `CalendarActivity.kt` | 同上目录 | 旧版校历页，由 `coui.CouiCalendarActivity` 取代 |
| `TimetableSettingsActivity.kt` | 同上目录 | 旧版课表管理 / 上课时间页，由 `coui.CouiTimetableSettingsActivity` 取代 |
| `FeatureActivity.kt` | 同上目录 | 旧版教务功能页（成绩 / 学分绩点 / 自主选课 / 推荐课表），由 `coui.CouiGrades*`、`CouiSelection*`、`CouiRecommend*` 取代 |
| `pages/HomePage.kt` | `.../pages/` | 旧版首页 |
| `pages/MinePage.kt` | `.../pages/` | 旧版「我的」 |
| `pages/TimetablePage.kt` | `.../pages/` | 旧版课表页 |
| `pages/GradesPage.kt` | `.../pages/` | 旧版成绩页 |
| `pages/CalendarPage.kt` | `.../pages/` | 旧版校历页 |
| `pages/CourseEditor.kt` | `.../pages/` | 旧版课程编辑弹层 |

> 这些文件依赖的若干常量（`T_GRADES / T_GPA / T_SELECTION / T_RECOMMEND`、课表设置的 `REQ`、校园卡脏标记）
> 已抽到 `android/app/src/main/java/com/tstc/zstangshi/coui/LegacyKeys.kt`，继续被 COUI 页面使用。

## 仍未归档的文件（5.0.0 起仍在用，只是文件名沿用旧版）

| 文件 | 说明 |
| --- | --- |
| `BusActivity.kt` | 实时公交：Activity 负责取数 / 定位 / 轮询，界面全部是 COUI（`CouiBusScreen`） |
| `CampusCardActivity.kt` | 校园卡：内部已是 COUI Compose 页面 |
| `LoginActivity.kt` | 登录页（仍是 View 实现，COUI「我的」页调用） |
| `WebViewActivity.kt` | WebView 容器（教务 / 学工原站点、取件码等），没有 Plan 重写 |
| `LegalActivity.kt` | 用户协议 / 隐私政策原生文本页 |
| `BaseActivity.kt` | 上面几个 Activity 的基类 |

## 现行版本在哪

- 标准版（普通 Android）：[`../../android/`](../../android/)
- 鸿蒙专版：[`../../harmony-android/`](../../harmony-android/)
- 项目总览与下载：[`../../README.md`](../../README.md)
