# SleepDown 可维护性复查 · 2026-12-15

评估对象是本地 `codex/sleepdown-stability`。第一阶段从 `f483e492` 接续，代码验证点为 `958e1d94`。参照正式标签 `v2.0.5.2` 观察累计变化。当前分支与 `origin/main` 已分叉，下文不代表线上版本。第二阶段从 `84163b49` 继续处理[首页退出与返回](#首页退出与返回)。

## 结论

**可以沿现有分层继续开发，首页和导入仍需要重点评审。** 分层检查已消除历史循环豁免，读写入口有明确分工。主要风险集中在一次修改可能同时影响多少流程，以及错误数据能否通过最后一次写入检查。此次确实复现了一处教务核对边界问题，也发现之前只跑单元测试遗漏了设备测试的编译失败。

| 观察项 | 正式标签 | 本次开始 | 本次完成 |
| --- | ---: | ---: | ---: |
| Android 主包 Kotlin / Java 文件 | 696 | 747 | 752 |
| 至少 1,000 行的文件 | 25 | 21 | 20 |
| 至少 1,500 行的文件 | 6 | 4 | 4 |
| `ScheduleAppUi.kt` 行数 | 4,443 | 3,743 | 3,743 |
| `ScheduleRepository.kt` 行数 | 1,681 | 612 | 506 |
| 这个文件直接包含的 `database.withTransaction` 调用 | 50 | 19 | 16 |
| `AiHttp.kt` 行数 | 1,100 | 1,100 | 449 |

行数按 Git 文件内容的 `splitlines()` 统计，限 [main 主包](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/)。仓库类仅统计自身，移动到专职类的事务仍然执行。主包本次从 157,273 行变为 157,361 行。判断收益要看数据校验、职责和测试，不能从文件缩短推断运行更快。

## 这轮处理了什么

| 优先级 | 证据及影响 | 处理结果 |
| --- | --- | --- |
| 高 · 教务刷新写入 | [原验证用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/AutoRefreshReviewRepositoryTest.kt) 构造引用不存在节次的待核对课程。原逻辑调用投影函数后丢弃了结果，Room 会接受这条无可用铃声的记录。复现范围是仓库写入入口，未观察到真实学校返回此数据。 | [导入事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleImportTransactions.kt) 在任何删改前调用[时间校验](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleRefreshReview.kt)。只校验新课和变化的课程，按有效周核对日期作息。拒绝重复指定同一已有行。失败后原课、学期与提交凭据保持不变，可更正后重试。 |
| 高 · 刷新职责 | 已通查调用点。旧的 `importDraftForSchedule` 可按绑定 ID 整表替换，当前后台和浏览器流程都先暂存差异，旧方法没有调用方。 | 移除旧写入入口。明确确认的手动导入仍能新建或覆盖课表。自动刷新经 `applyReviewedRefresh` 写入，保留事务内的旧稿检查和防重复提交。 |
| 中 · 测试有效性 | 旧设备测试仍从 `feature.agent` 引用四个已经迁移的类型。普通 Debug 单元测试不会编译此源码集。 | 修正指向 `domain.agent` 和 `model.agent` 的导入。[PR 工作流](../../.github/workflows/pr-checks.yml) 增加设备测试编译、网址策略和课表刷新定向测试。 |
| 中 · 协议与目录 | HTTP 请求、两套流式协议、最终正文解析原在同一文件。教务网址规则分别放在资源拦截、登录历史和本地适配代码中。 | 两种流式协议各有独立组装器，共用 `AiProviderResponse`，移除无调用的旧请求函数。[教务浏览器包](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/web/) 集中管理网址、WebView、资源与网络记录。严格来源匹配和浏览器来源判断仍保留各自语义。 |

仓库受版本管理的顶层条目从 31 减至 25。第三方模块及许可归到 `third_party/`，Gradle 工程名、上游代码和许可正文不变。四张原稿归入已有的 `app/src/main/icon-artwork/`。旧 `make_icons.py` 使用固定机器路径并生成不再使用的 PNG，已退役。当前裁切工具在临时目录生成的 20 张 WebP 与现有资源逐字节一致。

## 第一阶段结束时的优先级

1. **先看首页退出与返回。** 在 `f483e492` 对 `app/src/main/java` 最近 200 个非合并提交按路径计数，[首页根文件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt) 被改动 44 次，仍有 34 处 `LaunchedEffect`。先记录设置页拦截返回、跳过保存、确认保存和取消的状态转移。涉及叠层和动画交接的拆分应配合两种外观的设备对照。
2. **按使用者分离导入依赖。** [架构检查器](../../scripts/check_architecture.py) 记录了 37 对单向功能依赖，5 个其他功能的 31 个文件引用 `feature.importing`，其中助理占 13 个。导入根包从 80 个文件降到 73 个。下一步优先核对助理实际依赖的协议和工作区接口，避免引入导入与助理的双向依赖。
3. **按风险决定是否拆分。** [首次引导](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingPages.kt) 有 2,510 行，同一窗口内只改过 2 次。[迁移账本](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/AppDatabaseMigrations.kt) 有 1,361 行，需要保留版本连续性。两者优先级均低于首页和导入。

## 第一阶段验证范围

- 架构脚本覆盖含渠道在内的 763 个生产文件，禁止依赖和循环边均为 0，检查器 20 项自测通过。统计以目录和一级功能包为节点。包内循环、反射和字符串模板中的引用仍需审查。
- Debug 定向测试 46 类 474 项通过，0 失败、0 错误、0 跳过。包括 Room、作息、教务核对、WebView、ICS、AI 协议、助理工具、玻璃、凝光与首页几何。设备测试源码编译通过。
- `:app:assembleGithubRelease` 完成 Kotlin 编译、R8、资源压缩、lintVital 和打包。`apksigner verify` 验证通过，包名 `com.xiaomanjun.sleepdownschedule`，版本 `2.0.5.2`（43）。这是本地构建，未发布。
- 对照 `f483e492`，资源、Manifest、Room schema、首页、两套材质和跨页转场无变化。Kyant 和许可目录迁移前后的 Git 树标识一致。教务页面、后台调用方与工作区等 7 个文件去掉导入后正文一致。拆分前后 33 个现用 HTTP 与响应声明的主体一致。
- 本轮没有安装或连接真机，没有运行真实学校登录和在线模型请求。未做逐帧对照、耗时或内存测量。

## 首页退出与返回

**风险评估**　首页的主要问题是多个入口同时决定能否离开编辑器。首页和设置各保存一份待执行操作，第二次请求可能覆盖第一次的目的地。页面为了转场而保留在组合中时，隐藏的编辑器也可能继续响应系统返回。此次把退出决策和页面装配分开，保留根页面的动画和叠层绘制顺序。

| 场景 | 处理与证据 |
| --- | --- |
| 大屏设置退出 | [TabletSettingsExitState](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/TabletSettingsExitState.kt) 对同一次退出只保留首个去向。取消、校验或保存失败均不跳转。页内返回和退出整个设置分别判断父级草稿，调休保存中和作息编辑弹层仍会阻止离开。过期回调不能完成同页的新请求。 |
| 横屏课程管理 | 在修改前的 Compose 测试中，课程名“数学”改为“草稿”后点“不保存”，退出再进入时找不到原课程名。原有编辑器随首页保留，仍持有上一次的修改。现在等根页面退场完毕再释放编辑器，保留列表位置，按仍存在的课程 ID 找回分组。重复请求不能替换确认中的去向。 |
| 外部分享日历 | 原先在以 URI 为键的 `LaunchedEffect` 内先清空 URI 再读文件，重组可能取消读取。现在先经过当前页的退出判断，获准后单独读取。继续编辑时不会打开导入，离开首页或收到新的分享时旧读取不会迟到弹窗。保留 ICS 解析、文件导入和确认后写入流程。 |
| 首页入口 | [HomePaneNavigation](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/HomePaneNavigation.kt) 分发导航和系统返回，[HomeSecondaryPane](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/HomeSecondaryPane.kt) 装配三个次级页面。设置详情和内嵌导入历史仅在前台处理返回。更新弹窗的“备用下载”沿用软件更新页的发布列表地址，修正原先误入侧栏页面的问题。 |

首页根文件从 3,743 行变为 3,653 行，设置入口从 507 行变为 435 行。主包新增 3 个职责独立的文件，共 755 个，净增 95 行。仍有 20 个文件超过千行。首页仍有 33 处 `LaunchedEffect`，主要待审查区域是叠层互斥、截图和过渡帧交接。保留现有绘制时序，等待用户实机对照后再评估下一步。

### 本地验证

- `35f9b090` 的架构检查覆盖 766 个生产文件，违规依赖和循环边均为 0，检查器 20 项自测通过。Debug 定向测试 21 类 174 项通过，0 失败、0 错误、0 跳过。其中 5 个新增类共 17 项，已列入 PR 工作流。未运行远端 CI。
- `:app:assembleGithubRelease` 完成 Kotlin 编译、R8、资源压缩、lintVital 和打包。签名验证通过，已按 R8 映射在最终 DEX 中核对首页导航和设置退出类。包名 `com.xiaomanjun.sleepdownschedule`，版本 2.0.5.2（43），本次 APK 的 SHA-256 为 `986956f44602dbea6737a1dd0380d0e3d165185fbf05b272f3976bd895baae9b`。未安装或发布。
- [设置界面测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/settings/TabletSettingsNavigationTest.kt) 用内存 Room 数据库检查继续编辑、不保存、保存并退出和连续请求。[课程管理测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/course/management/RetainedCoursePaneTest.kt) 使用实际保留页面和模拟的保存回调，覆盖放弃和改名两种重进路径。[日历交接测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/app/ui/SharedCalendarEffectTest.kt) 通过可控的协程挂起模拟慢读取，另跑了 ICS 编解码用例。未连接真实文件提供方，未实际访问备用下载地址。
- 对照 `84163b49`，资源、Manifest、Room schema、公共 UI、首页动效、凝光、玻璃和跨 Activity 转场实现没有差异。核对了大屏分栏和详情页壳、课程管理绘制、导入页内容、跳周、切换课表及导入完成动画。设置首页两种外观的像素和几何断言通过，尚未测量真机帧耗时。

### 用户实机验收重点

1. 分别使用凝光和液态玻璃，在首页与设置之间往返，观察侧栏、背景、玻璃采样、转场边缘和返回中断。
2. 大屏修改当前课表设置后点周视图，再按返回。分别选择继续编辑、不保存和保存并退出，核对目的地和草稿。缩短学期时再取消二次确认。
3. 横屏课程管理改名，分别放弃和保存，切回首页再进入。检查退场最后一帧、重进首帧、课程选择、列表位置和名称，留意重建时的卡顿。
4. 导入历史打开后切回首页，检查返回是否误退隐藏的历史详情。从文件管理器分享 ICS，确认取消退出时保留设置草稿，允许退出后打开日历预览。
