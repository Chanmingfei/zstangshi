<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="../docs/assets/school-logo-dark.png" />
  <img src="../docs/assets/school-logo.png" width="104" alt="唐山师范学院校徽" />
</picture>

# 掌上唐师 · v5 源码（标准版 + 鸿蒙专版）

**v5 起基于 COUI-Kit（Jetpack Compose）组件与动效方案 · Gradle 9 构建链 · 同一源码分 standard / harmony 两个渠道 · 非商业学习项目**

<p>
  <a href="version.properties">
    <img src="https://img.shields.io/badge/Version-5.0.5-006874?style=flat" alt="Version" />
  </a>
  <a href="version.properties">
    <img src="https://img.shields.io/badge/versionCode-134-006874?style=flat" alt="versionCode" />
  </a>
  <a href="harmony-version.properties">
    <img src="https://img.shields.io/badge/HarmonyOS-5.0.5--harmony%20%C2%B7%2079-CF0A2C?style=flat" alt="HarmonyOS" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Android-12%2B%20%C2%B7%20target%2037-3DDC84?style=flat&logo=android&logoColor=white" alt="Android" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin" />
  </a>
  <a href="build.sh">
    <img src="https://img.shields.io/badge/UI-COUI--Kit-0080FF?style=flat" alt="UI" />
  </a>
  <a href="../LICENSE">
    <img src="https://img.shields.io/badge/License-GPL%203.0-E91E63?style=flat" alt="License" />
  </a>
</p>

<p>
  <a href="../README.md">项目主页</a> · <a href="../README.en.md">English</a> · <a href="../harmony-android/">鸿蒙专版</a>
</p>

</div>

---

> 这里是**标准版（普通安卓）**的完整源码 —— 也是仓库的主线。
> **v5.0.0-alpha27 起框架切换中**：界面、动效与组件改用 [COUI-Kit](../android/coui)（Jetpack Compose）方案，
> 构建链改为 Gradle 9.6.0 + AGP 9.4.1 + Kotlin 2.4.20 + Compose 1.13，minSdk 31 / targetSdk 37。
> 旧版 v4（纯 framework 手写 View，零第三方依赖）业务层代码仍保留在 `app/src/main/java` 中，逐页迁移。
>
> 鸿蒙机型请走 [`../harmony-android/`](../harmony-android/)（仍为 v4 纯 framework 版本，代码已分叉）。

---

## 🧩 v5 COUI 架构（5.0.0 已全面切换）

| 模块 | 说明 |
| --- | --- |
| `app/` | 应用模块：界面在 `java/com/tstc/zstangshi/coui/`（Compose + COUI）；旧版 View 页面已归档到 `../old/v5-legacy-ui/` |
| `coui/` | COUI-Kit 核心库源码模块（MPL-2.0，见 `../third_party/coui/`），提供组件、材质、动效与背景采样 |
| `coui-icons/` | COUI-Kit 图标模块（ColorOS 风格图标）；缺省场景使用 [Lucide](https://lucide.dev) 图标补齐 |
| `third_party/coui/` | COUI-Kit 原始 LICENSE / NOTICE / TRADEMARKS，供合规查阅 |

- **主题桥接**：保留原有 7 套主题配色 key（晴空蓝 / 唐师红 / 暮山紫 / 樱花粉 / 落日橙 / 森野绿 / 苹果风）与浅色 / 深色 / 跟随系统，
  在 `coui/CouiPalettes.kt` 映射为 `CouiColorScheme`，偏好仍存于 `Store` 并与 `ThemeRuntime` 共享，切换即时生效。
- **底栏**：直接复用 v4 原版 `ui/CapsuleDock.kt`（View）——在 `CouiMainActivity` 里把原版胶囊底栏叠加在 `ComposeView` 之上，`setBackdropSource(composeView)` 采样页面内容，选中水滴、跟手拖动、鼓起与透镜折射与旧版完全一致；两者共用同一份 tab 状态，滚动时通过 `refreshBackdrop()` 刷新玻璃快照（滚动 / 下拉 / 切页 / 返回手势逐帧重采，实时跟手）。
- **迁移状态（5.0.0 正式版）**：新入口 `CouiMainActivity`（桌面图标）——首页「常用功能」为 4×2 宫格大卡片（我的课表 / 成绩 / 学分绩点 / 校历 / 选课 / 班级课表 / 实时公交 / 更多功能）+ 校园服务（校园卡 / 学工系统 / 兔喜取件码 / 拼多多取件码）、我的（完整页：账号卡登录 / 同步 / 自动登录、课表设置（开学日期月历弹窗 / 教学周数滚轮弹窗）、课表备份、学工系统、校园卡、外观（深浅模式 + 主题配色普通菜单（项前带主题色点））、桌面小组件、课程焦点通知、关于（带图标链接））、成绩页与学分绩点页已完成（见下）；页面带切页复用旧版 PageDeck 动画，长页面滚动采用 COUI 越界回弹；
  首页与课表页**不设顶栏**（原先的「掌上唐师」「课表」标题删除，内容直接从状态栏下方开始）；成绩、我的、校历页使用 COUI 折叠大标题（`Scaffold` + `LargeTopAppBar` + `exitUntilCollapsedScrollBehavior`，下滑时标题缩小移到左上角、跟手折叠）；「回到本周 / 今天」圆形 FAB 置于 Scaffold `floatingActionButton` 槽位；
  课表页 `CouiTimetablePage`（`coui/CouiTimetable.kt`）：学期短名 + 周次切换（左右切换 / 底部 `BottomSheet` 周次格 / 左右滑动翻周）+ 课表网格（自绘，保留旧版布局、课程色块、当日时间指针）+ 课程详情底部弹层（可跳编辑）+「回到本周」悬浮按钮（非本周时显示，文案「本」）；**新增 / 编辑课程已改为 COUI 全屏 `BottomSheet` 面板**（`coui/CouiCourseEditor.kt`：取消 / 标题 / 保存工具栏、课程名/教师/教室/校区输入、星期与节次 `WheelPicker`、周次 Chip + 周次格、颜色点、删除确认 COUI `Dialog`），旧版 `CourseEditor` 不再从课表页调用；「课表管理 / 上课时间」已由 `CouiTimetableSettingsActivity`（`coui/CouiTimetableSettings.kt`，旧 `TimetableSettingsActivity` 仅留给旧 View 入口过渡）接管：
  课表管理（按学年分组的课表列表，`Group(title)` + `Item` 行 + 当前胶囊标记；顶栏「管理 / 取消」进入多选删除，底部主按钮「＋ 新建课表 / 移除所选」；行点击开 `BottomSheet`：设为当前课表 / 开学日期 `CalendarPicker` 弹窗 / 教学周数滚轮弹窗 / 删除确认；新建课表 `BottomSheet` 内双列 `WheelPicker` 选学年学期、`couiPickerSelectionLines` 选中线）与上课时间（每节课时长 / 课间时长滚轮弹窗；上午 / 下午 / 晚上节数分组标题行 −/＋ 调节，`addSection` / `removeSection` 自动顺延后续节次并提示上下限；每节起止时间 4 列 `WheelPicker` 面板联动夹紧开始 / 结束；右上角「保存」落盘、页底「恢复学校默认作息」）；
  校历已迁移为 COUI 页面 `CouiCalendarActivity`（COUI `CalendarPicker` 月历 + 年月滚轮 + 学期周次信息 + 折叠大标题）；
  **二级页面与预测性返回**：校历页恢复「圆角卡片进场 + 跟手返回」——`ui/PageSlide.kt` 圆角卡片（透明度透明主题 `AppTheme.SlidePage`、`overrideActivityTransition(0,0)`）+ `ui/BackGestures.kt` 预测性返回（API 33+ 跟手平移/圆角/阴影，松手回弹或退出）；主界面 tab 级返回同样跟手：非首页 tab 垫底渲染首页，当前页随返回手势平移并长出圆角与阴影，取消时 200ms 回弹，提交切回首页（首页交回系统退出动画；API 31/32 回退 `OnBackPressedCallback`）；
  **首页今日课程与顶部信息**：恢复原版首页顶部——问候语（早上好 / 中午好 / 下午好 / 晚上好 / 夜深了）+ 「今天周X · M 月 D 日 · 第 N 周」+ 今日课程卡（正在上 / 下一节含倒计时、今天没课、还没有课表、今日课程列表带色条与已上完/进行中状态，数据走 `DayPlan` 含调停课）与页脚校园建筑线稿 `home_campus.png`（透明底白线，按主题品牌色 `scheme.accent` 染色）；
  **v5.0.0-alpha31 / alpha32 已整体回退**：按用户要求，手机与源码一并回退到 **v5.0.0-alpha30**（versionCode 128）：撤销 alpha31 的公交折叠顶栏与 `RenderNode` 采样、半屏时刻表弹窗，以及 alpha32 的校园卡 View 版回退；`CampusCardActivity` 恢复 alpha28 起的 COUI 版。

  **v5.0.0-alpha30 实时公交细节修复与弹窗材质补齐**：顶栏数据源菜单按钮与刷新按钮之间加 8dp 间距；数据源按钮文字改为按当前 source 状态渲染（切换后立即变为「掌上公交 / 车来了」）；站点详情页顶栏改用紧凑小标题 `TopAppBar`（站名直接小字显示在左上角，不再大标题折叠）；切换城市改为带搜索框的 COUI 底部面板（`UnderlinedTextField` 实时筛选，默认只显示当前城市与提示，不再一次列出全部城市）；公交首页 / 线路详情的旧 View 页面底色改为与 COUI 页面同源的 `couiSchemeFor(...).background`，根容器改 `FrameLayout`、顶栏 / 搜索框 / 正文 / 滚动 / PageSlide 全部统一同一底色；弹窗宿主（`coui/CouiBus.kt` 的 `CouiBusBackdropAndOverlay`）通过挂在窗口左上角的全屏不可见背景源节点 + `PixelCopy` 页面快照接入 `ProvideCouiMenuBackdrop`，让 COUI 弹窗 / 单选弹窗 / `BottomSheet` 全部启用参考项目的模糊玻璃材质（有质感、有透明效果的中性黑白弹窗）；修复打开发车时刻表面板闪退（`CouiTimetableBody` 去掉与 `BottomSheet` 内置滚动嵌套的 `verticalScroll`，避免无限高度约束崩溃）；数据源切换后重新从 `BusClient.source()` 同步按钮状态。

  **v5.0.0-alpha29 实时公交局部 COUI 替换与站点详情重写**：首页 / 线路详情保留旧 View 正文，局部替换为 COUI —— 顶栏换实色 COUI 顶栏（返回 + 「车来了 / 掌上公交」数据源菜单按钮，点一下在原地弹出 COUI 菜单并带选中勾 + 首页刷新 / 线路详情收藏，胶囊按钮同 WebView 顶栏）；搜索框换 COUI `SearchBar` 常驻胶囊（保留同一个 Compose 组合，搜索出结果不重弹键盘，清空 / 取消退回首页）；下拉刷新换 COUI 圆环 + 文案指示器（`CouiBusRefreshLayout`，0.5 阻尼 / 56dp 触发 / 100dp 封顶）；所有弹窗改 COUI 标准弹窗 / 单选弹窗 / `BottomSheet`（附带小站提示、跳转站点确认、城市单选、首站时刻表面板、乘车码渠道面板）；公交 Icon 全部换 Lucide `bus`（附近站点、搜索站点、在途车辆列表、单车跟随行程流车辆位置、站线行驶车辆）。新增 COUI 站点详情页 `CouiBusStopActivity`（`coui/CouiBusStop.kt`：折叠大标题顶栏 + 返回 / 刷新 + `CouiPullRefreshBox` 下拉刷新 + 站台切换 `ChipTabRow`（API 34+，低版本同风格胶囊行）+ Group/Item 线路到站列表 + 20 秒自动刷新，站点图标用 Lucide `bus`）；`BusActivity` 改为 `LifecycleOwner + SavedStateRegistryOwner` 供内嵌 ComposeView 使用。

  **v5.0.0-alpha28 校园卡页 COUI 重写**：旧 View 版 `CampusCardActivity` 整体替换为 COUI 页面（`coui/CouiCampusCard.kt` 的 `CouiCampusCardController` + `CouiCampusCardScreen`，`CampusCardActivity` 仅保留 PageSlide 宿主壳）；大标题折叠顶栏 + 返回 / 刷新按钮 + `CouiPullRefreshBox` 下拉刷新；未绑定为分组内 `UnderlinedTextField` 手机号 / 验证码 + 胶囊按钮登录；已绑定为一卡通卡面（圆角裁剪 + 余额叠层）、元信息、校园码 / 一卡通充值双按钮、解绑入口；约澡并入分组：洗浴限时限额 `BottomSheet` 面板、当前预约验证码行与取消预约、浴室列表（性别标签 / 空闲进度条 / 营业时间 / 预约按钮）；交易明细按月份切换走 COUI 单选弹窗、流水走分组行；解绑 / 充值引导 / 预约确认 / 取消预约 / 登录过期均改用 COUI 标准弹窗；业务逻辑与旧版一致（短信登录、余额流水、约澡、通知同步）。

  **v5.0.0-alpha27 成绩页搜索、学期倒序与下拉刷新**：新增 `coui/CouiPullRefresh.kt`（`CouiPullRefreshBox` + 指示器，与首页同一套下拉手感：0.5 阻尼、56dp 触发、圆环 + 文案，折叠顶栏未展开时先让顶栏展开）；成绩页与学分绩点页支持下拉刷新（`CouiJwFeatureController.pulling/pullRefresh`，刷新结束自动回弹）；成绩页学期筛选改为倒序（最新学期在最上面）；成绩页新增参考项目 `SearchBar` 常驻搜索胶囊（胶囊展开 → 输入 → 取消，独立纯底色 backdrop、透明主题染色），按课程名在所有学期的本地成绩数据中筛选，搜索时隐藏概览 / 学期筛选并显示「搜索结果 · N 门」，无结果给空态提示。

  **v5.0.0-alpha26 COUI 成绩页与学分绩点页**：新增 `coui/CouiGrades.kt`——`CouiJwFeatureController` 统一成绩 / 绩点的本地快照、按需拉取、会话门禁与后台登录轮询；底栏「成绩」页替换占位为 COUI 大标题折叠长页面（成绩概览、多学期筛选走 COUI 单选弹窗、课程成绩卡片列表、顶栏刷新按钮，沿用 `coui/CouiApp.kt` 公共折叠页壳新增 actions 槽）；首页「学分绩点」由旧 `FeatureActivity` 切到新的 COUI 二级页 `CouiGpaActivity`（PageSlide 圆角进出场、大号 GPA 卡片、教务口径说明、返回 + 刷新顶栏按钮）。


  **v5.0.0-alpha25 WebView 顶栏按钮对齐参考项目**：返回 / 刷新按钮由自绘胶囊改为直接使用 COUI `TopAppBarButton`（参考项目同款胶囊材质、按压缩放、悬浮高光、文字按钮 60×40dp）；顶栏垫一层只画页面底色的 `CouiBackdrop` 供按钮采样，不引入模糊，其它保持不变。


  **v5.0.0-alpha24 WebView 回归旧版 View 结构与顶栏修正**：`WebViewActivity` 恢复重写前的 View 布局（`LinearLayout`：顶栏 + 细进度条 + `layout_weight=1` 的 WebView），避免 Compose 测量 / 图层把学工 SPA 登录后主页压成一条缝；只把原 `HeaderBar` 换成 `ComposeView` 承载的 COUI 实色顶栏（页面底色、无模糊、胶囊返回 / 刷新按钮），并调整修饰符顺序为先吃状态栏安全区再设 52dp 高度（此前顺序写反导致顶栏被状态栏挤扁）；学工账号密码弹窗仍用 COUI 弹窗。


  **v5.0.0-alpha23 WebView 顶栏去模糊与学工页加载修复**：WebView / 协议页不再使用 COUI `Scaffold`（正文是带裁剪的离屏 `couiBackdrop` GraphicsLayer，AndroidView 真实子 View 在离屏层里绘制不完整，学工 SPA 只显示顶部横幅、下方空白）与 `TopAppBar` 渐进模糊；改为页面底色平铺的实色顶栏 + COUI 胶囊返回 / 刷新按钮（保留按压反馈与胶囊外观）、顶部细进度条，WebView 放进普通容器并去掉透明背景，返回手势跟手位移改用 `offset` 而非 `graphicsLayer`。


  **v5.0.0-alpha22 检查更新弹窗与 WebView 页面 COUI 化**：新增 `coui/CouiUpdate.kt`——`CouiUpdateController` + `CouiUpdateLayers`，检查更新面板与「发现新版本」提醒改为 COUI `BottomSheet`（中性黑白底 + 模糊玻璃材质 + 拖拽手柄 + 居中标题；检查中 / 已是最新 / 可更新（版本号、日期体积、更新说明）/ 选线路 / 下载进度条 / 错误重试 / 安装权限引导全部复用 `Updater` 与 `zsts_update` 记录），`AutoCheck.maybeCheck` 增加回调重载接入 COUI 主界面，「我的 → 检查更新」走同一控制器；`WebViewActivity` 重写为 `CouiZstsTheme + CouiHost + Scaffold + TopAppBar`（COUI 渐进模糊顶栏、胶囊返回 / 刷新按钮、顶部细进度条、学工账号密码弹窗用 COUI 标准弹窗 + 下划线输入框 + 眼睛显隐、`PageSlide` 圆角卡片进出场与预测性返回跟手右移）；`LegalActivity` 同步改为 COUI 顶栏页面。

  **v5.0.0-alpha21 底栏非首页透明玻璃效果修复**：`CapsuleDock` 取页面快照由「把采样源重绘到软件 Canvas 的 Bitmap」改为「用硬件 `RecordingCanvas` 把采样源录进 `RenderNode`，玻璃层 / 水滴透镜层直接 `drawRenderNode`」。原因：旧版采样源是 View 树（PageDeck），软件重绘完整；新版采样源是 `ComposeView`，课表 / 成绩 / 我的页面里含有 `graphicsLayer`、`couiBackdrop`、`Scaffold` 等 Compose 图层，软件画布上不会绘制这些嵌套图层，快照只剩页面底色，导致只有首页出现透明 + 水滴透镜效果。饱和度 1.5 滤镜改为 `RenderEffect.createColorFilterEffect` 挂在源节点上；API 31 以下仍退回实色胶囊。

  **v5.0.0-alpha20 弹窗 / 面板中性黑白底与课表面板细节修正**：弹窗、面板、菜单不再跟随主题强调色——`CouiZstsTheme` 去掉 `materialTint = scheme.accent`（与参考 demo 默认透明染色一致，模糊只压暗 + 模糊宿主窗口，无主题色叠染）；`CouiZstsDialog` 与「我的」3 个 `SingleChoiceDialog` 改用 `CouiDialogDefaults.colors(dark)`（浅色白 / 深色 #1E1E1E），6 处 `BottomSheet` 改用 `CouiSheetDefaults.colors(dark)`（浅色白 / 深色 #383838），配色 `Menu` 容器改为中性黑白，均显式 `themeTint = Color.Transparent`，保留模糊玻璃材质与质感；上课时间页分组标题行 −/＋ 节数步进器去掉多余的 16dp 尾距，右缘与卡片内容对齐；课表管理「课表设置」面板把「当前」胶囊标记从子标题行移到标题行课表名称之后（标题 `weight(1f, fill = false)` 省略保护），左侧关闭按钮改为图标以留出标题宽度。
  **v5.0.0-alpha19 弹窗 / 面板模糊材质恢复与顶栏渐进模糊宿主装配**：新增 `coui/CouiHost.kt`——与参考项目 `DemoHostActivity` 根装配逐项一致（`ProvideCouiTopAppBarBlur(useComposeBlur = true)` + `ProvideCouiMenuBackdrop(isolateContent = false)` 整窗采样源 + 内容根 `Modifier.couiBackdrop`），`CouiMainActivity`、`CouiCalendarActivity`、`CouiTimetableSettingsActivity` 三处入口统一包一层 `CouiHost`：API 33+ 且宿主提供窗口背景源时，`CouiZstsDialog` 恢复 `CouiDialogDefaults.material(dark)` 模糊玻璃材质（mix + blend 叠色）并传入窗口 `backdrop`，`BottomSheet`（课程编辑 / 课表周次 / 课表详情 / 新建课表 / 节次起止时间）与 `SingleChoiceDialog`、配色 `Menu` 由库默认自动启用 `CouiSheetDefaults.material(dark)`，同时回归主题 surface 配色；修复 alpha18 误删窗口采样源导致弹窗 / 面板失去背景模糊与质感的问题；顶栏渐进模糊与参考页面一致走 Compose 后端作用域。
  **v5.0.0-alpha18 课表管理与上课时间 COUI 重写**：新增 `coui/CouiTimetableSettings.kt`（`CouiTimetableSettingsActivity`，`AndroidManifest` 已注册，`@style/AppTheme.SlidePage` + `PageSlide` 圆角卡片进出场 + 预测性返回），「我的 → 课表设置 → 课表管理 / 上课时间」与课表页右上角入口全部切到新页面（`MODE_MANAGER` / `MODE_SCHEDULE`）；课表管理列表改 `Scaffold` + `LargeTopAppBar`（折叠大标题 + 右上角文字按钮「管理 / 取消」）+ 底部胶囊主按钮 + `couiVerticalScroll` 越界回弹，列表按学年 `Group` 分组、行用 `Item`（当前课表带主题色胶囊标记），详情 `BottomSheet` 内可「设为当前课表」/ 改开学日期（`CalendarPicker` 弹窗，`normalizeToMonday`）/ 改教学周数（滚轮弹窗）；多选删除带二次确认弹窗；新建课表 `BottomSheet` 双列 `WheelPicker` 选学年 / 学期，按 `AcademicCalendar.termById` 取开学日期（缺省 09-01 / 03-01，归一化到周一）自动设为当前并防重名；上课时间页每节时长 / 课间时长用滚轮弹窗，上午 / 下午 / 晚上节数在分组标题行 −/＋ 调节（8~16 节，插入自动顺延、超范围给出提示），每节起止时间在 `BottomSheet` 内 4 列 `WheelPicker` 联动（开始 / 结束互相夹紧，至少相隔一节课时长），右上角「保存」写入 `ScheduleSettings`，页底「恢复学校默认作息」；同时各弹窗 / 面板曾短暂改为主题 surface 普通背景（该改动已在 alpha19 撤回，恢复参考项目的模糊玻璃材质）。
  **v5.0.0-alpha17 密码显隐 / 班级课表 / 冷启动切页预热 / 滚轮选区**：学工系统密码框改用参考项目 `PasswordVisibilityButton`（下划线输入框尾部 24×44dp 眼睛按钮切换 `PasswordVisualTransformation`，输入法为密码键盘、完成后收起）；首页「班级课表」更名「班级课表」（`FeatureActivity.T_RECOMMEND` 功能不变），图标换为 Lucide `folder-plus-corner`；冷启动后 4 个 tab 页面在首帧显示后逐帧预组合（`CouiRoot` 的 `LaunchedEffect(Unit)` 预热循环），页面带常驻后第一次切底栏不再于动画途中临时组合课表页；教学周数滚轮的触摸区放大至弹窗整宽（`Modifier.fillMaxWidth()` + `visualWidth = 120.dp`，数字仍在 120dp 视觉列内），不再只有手指压在文字上才能滑动。
  **v5.0.0-alpha16 弹窗 / 菜单材质与开关拖动**：`CouiMainActivity` 根部接入参考项目 `ProvideCouiMenuBackdrop(isolateContent = false)`，整窗提供窗口背景源，弹窗、单选弹窗、BottomSheet 与弹出菜单启用参考项目 `CouiDialogDefaults.material(dark)` 模糊玻璃材质；新增 `coui/CouiDialogs.kt` 统一「标准弹窗」`CouiZstsDialog`（照 `DemoPickerDialog`：默认圆角 / 标题 / 按钮 / 按钮材质 + 模糊背景，不再自造卡片和额外内边距），开学日期月历、教学周数滚轮、学工账号密码（改 COUI `UnderlinedTextField` 下划线输入框）、解绑确认、焦点通知引导与课程编辑删除确认全部改走该规范；主题配色改回普通 `Menu`（不限高不滚动），每个选项前加该主题本色圆点（`PaletteDotIcon` + `CouiMenuItem.iconTint`）；新增 `MineSwitchRow`（照 `DemoSwitchPreference`：整行 `toggleable(Role.Switch)` 可点，开关本体 `onDragCheckedChange` 可拖动，共享 `interactionSource` 与 Switch 触感），自动登录 / 记住密码 / 课程焦点通知三个开关均支持点击与拖动。
  **v5.0.0-alpha15 滚动 / 我的页 / 切页动画**：首页、我的、成绩、校历统一改用参考项目长页面方案（`Column + couiVerticalScroll + rememberCouiOverscrollEffect`，COUI 越界阻尼 + 回弹替代系统拉伸，首页顶部下拉刷新仍走 nestedScroll 接管）；「我的」页全套参考样式——开学日期改用月历 `CalendarPicker` 弹窗，教学周数（单列滚轮）与学工账号密码统一为 COUI `Dialog` 格式（去掉 BottomSheet 弹层），外观与主题配色合并为同一板块并删除外观说明文字，主题配色改为参考项目「可滚动长菜单」（锚定弹出 `Menu` + 限高 240dp + 选中勾），开发者 / 项目地址链接恢复 GitHub / Gitee 图标；切页与返回手势复用旧版 PageDeck 页面带动画（所有页面按槽位横向排开，整条带按 `DecelerateInterpolator(1.1f)` 平移，跨格切页时中间页依次掠过屏幕，返回手势 `backFromX * (1 - progress)` 跟手、取消 200ms 滑回、提交按剩余距离继续滑回首页）；  **v5.0.0-alpha14 修复与「我的」页**：校园服务行高改以校园卡（标题 + 余额两行）的真实测量高度为准，学工系统与两个取件码行对齐到该高度，不再压缩校园卡；课程编辑节次滚轮上限跟随「上课时间」设置的每日节数（默认 12 节，不再写死 16 节，已有课程用到更大节次时 `ensureCovers` 自动覆盖）；底栏玻璃恢复实时——列表逐帧滚动、下拉刷新跟手、切页与返回手势每一帧都重采快照（撤销 alpha12/13 停顿后采样防抖）；「我的」页完成 COUI 化（`coui/CouiMine.kt`）：账号卡（头像 / 姓名 / 打码学号 / 状态标签 / 本地课表与上次同步、重新登录 / 同步课表按钮、自动登录开关）、课表设置（课表管理 / 开学日期三列滚轮 / 教学周数滚轮 / 上课时间）、课表备份（导出 JSON / 导入）、学工系统设置（记住密码 / 账号密码 BottomSheet 输入）、校园卡（余额与消费记录 / 支付宝校园码 / 解绑确认 Dialog）、外观（深浅模式 SegmentedControl）与主题配色、桌面小组件（添加 / 刷新）、课程焦点通知（启用开关、通知权限与焦点通知权限引导、精确提醒、提前提醒 / 预览效果单选弹窗、恢复已划掉的提醒）、关于（版本 / 检查更新 / 数据来源 / 开发者与项目链接 / 协议）；
  **v5.0.0-alpha13 细节修复**：校园服务四行（校园卡 / 学工系统 / 两个取件码）统一成校园卡（标题 + 余额小字）的行高；首页 LazyColumn 关闭 Compose 默认拉伸过度滚动（`overscrollEffect = null`），底栏玻璃快照改为列表完全停稳 160ms 后采样一次（该防抖已在 alpha14 撤销，恢复逐帧实时刷新），下拉刷新跟手进度不再触发整页重组，缓解滑到顶 / 底卡顿；课表页上一周 / 下一周统一为 Lucide `chevron-left` / `chevron-right`；底栏切页改为旧版 PageDeck 同节奏的横向平移（不套二级页圆角卡片 / 阴影），预测性返回同套平移（首页从左侧滑入、当前页跟手右移），仅二级页面（校历）保留圆角卡片进场；点击课表空格新增课程默认星期取点击列、开始节次取点击格、结束节次取下一节（修正此前默认星期被 `Session.dayOfWeek` 默认值 1 覆盖的问题）；
  **首页细节与刷新（alpha12）**：校园服务图标去掉圆角矩形底块改为纯着色图标（苹果风彩色 / 其余主题色）；两个取件码去掉中间竖线，图标与文案左缘和上方列表行对齐（16dp 内边距 + 24dp 图标 + 16dp 间距）；修复首页滚动到顶 / 底卡顿——底栏玻璃快照改为列表滚动停顿 80ms 后才重采样（原先逐帧对整棵 Compose 树软件重绘）；恢复首页下拉刷新（下拉阻尼跟手、圆环进度 + 下拉刷新 / 松手刷新 / 正在刷新… 文案，松手后本地立即重算，并向教务静默核对一次登录态，保底转 2 秒）；
  **首页精简与主题配色（alpha11）**：校园服务卡片内学工 / 两个取件码去掉第二行解释小字（校园卡仍显示余额），兔喜与拼多多取件码改为并排两列选项；首页「常用功能」宫格与校园服务图标按旧版色位着色——苹果风取 iOS 彩色且圆角底取同色低透明，其余主题跟随当前主题色；课程编辑面板教室提示语改为「如：文8阶梯」；
  **课表页顶栏消失根因修复**：`TimetableCanvas` 用 `nativeCanvas.drawColor(底色)` 铺底但 DrawScope 默认不裁剪，底色溢出画布盖住上方页头（只在翻周动画带图层被裁住时才露出页头）；已加 `clipToBounds()`；
  **课程编辑面板**：全选 / 单周 / 双周芯片命中时高亮、再点一次反选清空；星期与节次滚轮下方实时预览上下课时间（如 `08:00 - 09:35`）；
  **课表周次选择**改为 COUI 半屏面板（`showDragHandle`、高度 = 屏高 1/2、「关闭」+ 居中标题工具栏、`Group` 卡片内 5 列周次格；宽屏 ≥600dp 居中显示）；
  选课、学分绩点、班级课表、实时公交、校园卡、学工、旧版界面仍跳旧 Activity 过渡；其余页面在后续 alpha 逐页迁移。
- **图标补齐**：COUI 图标库缺少的图标用 [Lucide](https://lucide.dev)（ISC）矢量补齐，位于 `app/src/main/res/drawable/ic_lucide_*.xml`：
  `folder-plus-corner`（班级课表）、`bus-front`（实时公交）、`calendar-days`（校历）、`graduation-cap`（学分绩点）、`clipboard-list`（选课）、`layout-grid`（更多功能）、`table-2`（我的课表）、`chart-column`（成绩）；兔喜 / 拼多多沿用原版图标（`ic_quick_tuxi` / `ic_quick_pickup`），校历 / 取件码 / 底栏等沿用原版资源。
- **使用声明**：本项目为**非商业性学习项目**，COUI-Kit 组件/动效方案与其中 ColorOS 风格图标仅作学习与个人使用；
  图标权利归原权利人所有，与 OPPO / ColorOS 无隶属、授权或背书关系。完整说明见 `../docs/legal/用户协议.md` 第 5.4 条。

### v5 构建

```bash
bash android/typecheck.sh          # 只做类型检查（两个渠道；也可传 standard / harmony）
bash android/build.sh              # 两个包都出（也可传 standard / harmony 只出其一）
# 标准版 → android/app/build/outputs/apk/standard/debug/app-standard-debug.apk
# 鸿蒙版 → android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk
bash android/build.sh all --release   # 发布包（R8 压缩 + 资源收缩，约 5.9 MiB）→ apk/standard/release/app-standard-release.apk 等
bash android/build.sh all --check     # 只编译 Kotlin 快速查错（约 5~8 秒）
bash android/build.sh all --online    # 需要拉新依赖时联网（默认离线，避开失效代理）
```

- 依赖 **JDK 25**（Gradle 9 / AGP 9 基线）、Android SDK Platform **37.2**、Build-Tools 36+；Gradle 由 wrapper 自动下载（已指向腾讯云镜像，可用 `GRADLE_USER_HOME` 自定义缓存目录）。
- 标准版签名沿用原 `CN=ZSTS` 密钥（`android/keystore/debug.keystore`，口令 `android`），可直接覆盖安装标准版旧版。
- 鸿蒙版用独立签名 `android/keystore/harmony.keystore`（与鸿蒙专版 v4 同源，可直接覆盖 `harmony-v4.1.16`；与标准版包名相同但签名不同，不能互相覆盖）。
- 渠道差异只由 `app/src/harmony/` 与 `BuildConfig.HARMONY` 控制：应用名「掌上唐师·鸿蒙版」、`ZstsApp`（全局崩溃兜底 `CrashGuard`）、焦点通知按 `HarmonyLive` 走实况窗 / 常驻倒计时双档。
- 首次构建需要联网拉取 Gradle 与 Maven 依赖（google / mavenCentral），构建脚本会自动把 `HTTPS_PROXY` 透传给 Gradle。

---

## 📸 界面预览

| 首页 | 课表 | 成绩 | 我的 |
| :---: | :---: | :---: | :---: |
| <img src="../docs/shots/01-home.png" width="200" alt="首页" /> | <img src="../docs/shots/02-timetable.png" width="200" alt="课表" /> | <img src="../docs/shots/03-grades.png" width="200" alt="成绩" /> | <img src="../docs/shots/04-mine.png" width="200" alt="我的" /> |
| <img src="../docs/shots/10-recommend-filter.png" width="200" alt="班级课表筛选" /> | <img src="../docs/shots/12-recommend-list.png" width="200" alt="班级课表班级" /> | <img src="../docs/shots/13-recommend-kb.png" width="200" alt="导入班级课表" /> | <img src="../docs/shots/09-xuegong-settings.png" width="200" alt="学工设置" /> |

> 第一行取自演示账号（姓名、学号、成绩为示例数据）；第二行班级课表 / 学工设置取自真实界面，仅展示功能。

---

## ⚡ 快速开始

需要 **JDK 25** + **Android SDK**（`platforms;android-37.2`、`build-tools;37.0.0`）。

```bash
bash android/typecheck.sh    # 只做类型检查（默认两个渠道；:app:compileStandardDebugKotlin / :app:compileHarmonyDebugKotlin）
bash android/build.sh        # 一条命令出两个包（:app:assembleStandardDebug / :app:assembleHarmonyDebug）
bash android/build.sh standard   # 只出标准版
bash android/build.sh harmony    # 只出鸿蒙版
```

产物路径：

- 标准版：`android/app/build/outputs/apk/standard/debug/app-standard-debug.apk`
- 鸿蒙版：`android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk`

安装：

```bash
adb install -r android/app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb install -r android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk   # 仅鸿蒙设备；与标准版签名冲突，二选一
# 或把 APK 拷到手机，允许「未知来源」后点开
```

### 环境变量

脚本里的路径都有默认值：

| 变量 | 默认 | 用途 |
| --- | --- | --- |
| `ANDROID_SDK_ROOT` | `C:/Android/sdk` | SDK 根目录 |
| `JDK` / `JAVA_HOME` | `C:/Program Files/Zulu/zulu-25` | 构建所用 JDK 25 |
| `HTTPS_PROXY` | 无 | 有代理时透传给 Gradle（`http://127.0.0.1:端口`） |

> Gradle wrapper 发行包已指向腾讯云镜像；首次构建需联网拉取 AGP / Kotlin / Compose 依赖。

### 版本号

分渠道维护两处：

```properties
# android/version.properties（标准版）
versionCode=134
versionName=5.0.5

# android/harmony-version.properties（鸿蒙版）
versionCode=79
versionName=5.0.5-harmony
```

Gradle 构建时会把对应渠道的两个值写进 manifest 与包信息；`versionName` 含 `-harmony` 也是自动更新分通道的依据。

### 出包后自检

```bash
BT=C:/Android/sdk/build-tools/37.0.0
"$BT/apksigner.bat" verify --print-certs android/app/build/outputs/apk/standard/debug/app-standard-debug.apk
"$BT/aapt2.exe" dump badging android/app/build/outputs/apk/standard/debug/app-standard-debug.apk | head -2
"$BT/apksigner.bat" verify --print-certs android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk
"$BT/aapt2.exe" dump badging android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk | head -2
```

---

## 📦 版本与包信息

| 项 | 标准版 | 鸿蒙版 |
| --- | --- | --- |
| 版本 | **5.0.5**（versionCode 134） | **5.0.5-harmony**（versionCode 79） |
| 包名 | `com.tstc.zstangshi` | `com.tstc.zstangshi`（相同） |
| 桌面名 | 掌上唐师 | 掌上唐师·鸿蒙版 |
| 签名证书 SHA-256 | `5999bc84…cada11de` | `7845b946…f885b90`（与 v4 鸿蒙同源） |
| 自动更新通道 | `vX.Y.Z` | `harmony-vX.Y.Z` |
| minSdk | 31（Android 12） | 同左 |
| targetSdk | 37（compileSdk 37.2） | 同左 |
| 界面栈 | Jetpack Compose 1.13 + COUI-Kit（`coui/`、`coui-icons/`）+ 旧 v4 View 页面过渡 | 同左 |
| 构建链 | Gradle 9.6.0 / AGP 9.4.1 / Kotlin 2.4.20 / JDK 25 | 同左 |
| 签名文件 | `android/keystore/debug.keystore`（CN=ZSTS） | `android/keystore/harmony.keystore`（CN=ZSTS） |
| 权限 | `INTERNET`、`ACCESS_NETWORK_STATE`、一对定位权限、`REQUEST_INSTALL_PACKAGES` —— 定位只用于实时公交取一次附近站点（拒绝也能手动搜线路）；安装包权限只用于装更新 | 同左 |

---

## 🏗️ 目录

```text
android/
├── build.sh                     一条命令出 APK（Gradle 包装，支持 standard / harmony / all）
├── typecheck.sh                 只做类型检查（Gradle 包装，支持 standard / harmony / all）
├── version.properties           标准版版本号真源
├── harmony-version.properties   鸿蒙版版本号真源
├── settings.gradle.kts / build.gradle.kts
├── coui/                        COUI-Kit 核心模块源码（MPL-2.0）
├── coui-icons/                  COUI-Kit 图标模块
├── third_party/coui/            COUI-Kit LICENSE / NOTICE / TRADEMARKS
├── keystore/debug.keystore      标准版签名密钥（CN=ZSTS）
├── keystore/harmony.keystore    鸿蒙版签名密钥（与鸿蒙专版 v4 同源）
└── app/src/
    ├── harmony/                 鸿蒙渠道覆盖层（AndroidManifest 挂 ZstsApp；strings 改桌面名）
    └── main/
    ├── AndroidManifest.xml
    ├── java/com/tstc/zstangshi/
    │   ├── coui/                v5 Compose 入口：CouiMainActivity / CouiApp / CouiCalendar / 主题桥接
    │   ├── ui/                  CapsuleDock（原版胶囊底栏）· 主题调色板 / 运行时 / 原地换肤
    │   ├── pages/               旧 v4 主页面（过渡保留）
    │   ├── jw/  bus/  data/  notif/  wanxiao/  widget/  update/   业务层（v4 原样沿用）
    │   ├── MainActivity         旧四页容器（过渡入口，可从「我的 → 关于」进入）
    │   ├── FeatureActivity      二级功能页（成绩 / 绩点 / 班级课表 / 选课…）
    │   ├── BusActivity / CampusCardActivity / CalendarActivity ...
    │   └── BaseActivity         主题原地套用 + 状态栏 / 导航栏同步
    └── res/                     主题调色板（14 套）、颜色、图标、协议文档 raw、校园插画
```
