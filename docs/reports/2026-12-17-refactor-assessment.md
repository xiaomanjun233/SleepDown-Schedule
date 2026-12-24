# SleepDown 重构盘点与下一轮建议

2026-12-17 · 本地 `codex/sleepdown-stability` · `5b3d6f95`。对照正式版 `v2.0.5.2` 和上轮起点 `103280d3`。只做静态统计。各项明细及代码位置见[91 个文件复查表](2026-12-17-refactor-inventory.md)。

**建议下一轮先处理 5 条调用链中的 10 个函数。** 正式版以来，千行文件从 25 个降到 2 个，最长函数从 4,008 行降到 843 行。不过，至少 500 行的外层函数仍有 18 个，全部带有 `@Composable`。只看千行文件会漏掉助手、教务浏览器、周课卡和 AI 导入等高频改动位置。

## 同口径对照

| 指标 | 正式版 `78438e5d` | 12 月 15 日 `958e1d94` | 上轮前 `103280d3` | 当前 `5b3d6f95` |
| --- | ---: | ---: | ---: | ---: |
| app 主包文件 | 696 | 752 | 865 | 875 |
| app 主包物理行 | 156,705 | 157,361 | 159,096 | 161,288 |
| ≥500 行文件 | 83 | 81 | 70 | 71 |
| ≥800 行文件 | 34 | 30 | 16 | 16 |
| ≥1,000 行文件 | 25 | 20 | 3 | 2 |
| ≥1,500 行文件 | 6 | 4 | 0 | 0 |
| 最长外层函数行数 | 4,008 | 3,345 | 1,120 | 843 |
| ≥300 行外层函数 | 45 | 44 | 43 | 43 |
| 其中 ≥500 行 | 19 | 19 | 18 | 18 |
| ≥300 行外层函数覆盖行数 | 26,427 | 25,310 | 21,533 | 21,130 |
| ≥20 参数具名函数 | 18 | 18 | 17 | 18 |
| 其中 ≥30 参数 | 5 | 5 | 5 | 5 |

- **集中程度有改善。** 主包中，至少 300 行的函数覆盖比例从 16.9% 降至 13.1%。覆盖行数净减 5,297 行，其中首页根函数减少 3,189 行，助手对话框减少 707 行。两者占净降幅的 73.6%。当前 43 个长函数中，39 个直接标注 `@Composable`，另外 4 个为设置宿主、助手请求和备份双向映射。11 个藏在不足 500 行的文件里。
- **最近一轮主要调整了状态归属和两个大入口。** 首页根函数 982 → 819 行，助手对话框 1,120 → 843 行。上轮前的 43 个长函数仍全部达到 300 行，合计减少 403 行。对照从 `fun` 所在行到末行的文本并统一换行后，其中 38 个与上轮前相同，16 个与正式版相同。个性化面板、重叠预览和作息编辑器都在后者之列。文件搬迁和被调用实现的变化不体现在这个数字里。
- **全量生产源码仍在增长。** 纳入两个 JVM 模块和各渠道后，总量从上轮前的 878 个文件、159,920 行变成 894 个文件、162,521 行，净增 2,601 行。变更包括保存协调器、导入状态机、配置切片及相关业务入口。测试源码不计入这些总数。
- **数据层已有清晰的委托边界。** [ScheduleRepository](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L35) 从 1,681 行减到 249 行，文件内 `database.withTransaction` 从 50 处减到 0 处，事务由专职实现执行。该类仍有 52 个直接声明的方法，最长 9 行。[ScheduleViewModel](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/state/ScheduleViewModel.kt#L51) 有 40 个直接声明的方法，最长 12 行。后续宜缩小各调用方看到的接口，继续拆转发函数收益有限。
- **保留已有模块。** 当前 `:app` 的主包及各渠道为 886 个文件、161,917 行，`:agent-runtime` 为 2 个文件、195 行，`:schedule-domain` 为 6 个文件、409 行。物理隔离刚开始。应用内 `domain` 和 `model` 还有 45 个文件，其中 9 个显式导入 Android 或 AndroidX。其余文件仍可能传递依赖 Room 类型或兼容门面，不能按数量直接移入 JVM 模块。

## 首批清单

10 个入口合计 **6,772 行**，占 43 个长函数覆盖行数的 32.0%。优先级根据当前职责、跨层传递、历史改动和回归风险综合判断。行数标明阅读范围，不能据此预估可删除量。

| 顺序 | 当前证据 | 建议拆分与保留边界 | 实施时的验收重点 |
| --- | --- | --- | --- |
| 1. 首页 | [首页根函数](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L211) 819 行，12 处 `LaunchedEffect`。文件在本分支 127 个触及 app 主源码的非合并提交中出现 37 次。 | 先将课程删除预览、失败回退和切表清理交给同一处管理。再把导入返回、跳周和外部请求的消费交给已有导航与导入逻辑。根层保留录制顺序、背景采样和弹层挂载。 | 快速切表、删课失败、重复返回、导入后只揭示一次。对照 `HomeCourseEditingTest`、`HomeImportRevealTest`、`RetainedHomeValueTest` 和双外观截图。 |
| 2. AI 导入与教务 | [对话面板](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L217) 710 行，直接调用 `AiImportTaskManager` 20 次。[手动导入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportUi.kt#L108) 683 行。[浏览器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L189) 772 行，内含 325 行的 `configureEduWebView`。 | 分三个可回退步骤。先集中提交、补充、撤回与重启的决策，再分离单文件／多文件准备和本地解析，最后提取 WebView 客户端与窗口回调。沿用现有任务 ID、会话状态机和窗口版本检查。 | 旧任务回调、确认仅一次、取消与重开、离线解析、弹窗释放。沿用 `AiImportSessionMachineTest`、`AiImportRecallActionTest`、`AiEduBrowserSessionTest`。真实学校登录另验。 |
| 3. 今日助手 | [对话框](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L122) 843 行，23 个参数。发送与撤回已有控制器，界面仍混合紧凑态、全屏几何、前后台、退出和滚动。 | 先把紧凑态与全屏的几何计算和手势结束条件分离，再归拢宿主生命周期与关闭交接。复用现有消息区、输入栏和控制器，保持同一份动画状态。 | 发送中收起、回前台、图片与撤回、切课表／日期、双外观键盘动画。复用 `DayAgentImageAndRecallTest`、`HomeAssistantPullTest`。 |
| 4. 周视图 | [周页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleScreen.kt#L90) 669 行，[列布局](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt#L106) 420 行，[课卡](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt#L172) 681 行。 | 先收拢编辑事件和当前落点，再分离课卡按压、移动与缩放手势的输入处理。几何参数按每列、每卡在使用处计算。保留同一编辑会话和松手交接。 | 移动与缩放互斥、跨周翻页、冲突退回、旧测量失效、保存后仅交接一次。复用 `WeekEditHandoffTest`、`WeekDragPagingTest`、`WeekEditCompositionTest`。 |
| 5. 设置 | [详情宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L121) 的 `onCreate` 454 行。[AI 设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L90) 721 行，直接调用 `AiImportSettingsStore` 20 次。 | 先共用手机与分栏的页面内容分发，保留宿主各自的转场、退出和编辑快照。再收拢服务商切换、保存旧草稿、退出提交与异步结果归属。 | 同页面两种入口保存结果一致。快速切换服务商、失败重试与放弃编辑。复用 `TabletSettingsExitStateTest`、`AiSettingsModelSelectionTest`、`RuntimeOverheadRegressionTest`。 |

## 文件变短后仍存在的耦合

1. [首页弹层](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L93)的三个参数对象分别含 14、12、23 个字段。三个入口签名已缩为 8、11、5 个参数，按函数体中 `对象.成员` 和 `对象::成员` 去重，仍分别使用 32、36、19 个字段。优先让每个弹层只接收自己使用的状态与事件，避免整份 ViewModel 和全部控制器一路下传。
2. 周视图的列布局、[单日列](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekDayColumn.kt#L54)和课卡分别接收 38、46、43 个参数。三者有 21 个同名参数，其中 19 个在[列到日](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt#L459)和[日到卡](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekDayColumn.kt#L194)连续同名原样传递。先提取编辑动作与落点，保留按天调整的可编辑性和局部几何。
3. [设置详情](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L344)与[分栏设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsScreen.kt#L341)各自分发相同的 24 个 `SettingsPage` 枚举值。部分入口合并处理或交给独立宿主。先复用相同内容，明确列出调休、反馈和特殊课程的宿主差异。当前 4 个切片页面的按需订阅应保留。
4. [AI 导入状态机](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L36)有 1 条聚合状态流和 5 条分项可写流，24 个显式同步点。最长函数 44 行。先核对并减少重复同步入口，兼容旧订阅，保障一次操作完成后的状态一致。这里没有复现状态丢失，不能据此认定存在并发故障。

## 包边界和重复片段

- `py -3 -B scripts/check_architecture.py` 对 894 个生产文件报告 0 个违规依赖、0 条循环边。检查器 27 项自测通过。现有规则按层、功能和指定子目录检查，允许同层内部分协作。
- 复用检查器的引用结果，按不同的 `feature/<功能>` 去重，有 **44 条跨功能有向关系**，涉及 131 个引用方文件。设置直接引用 12 个其他功能，多数用于汇集功能入口。下一轮先统一入口分发，再判断哪些依赖可以通过窄接口隔离。
- 补充按同层或同一功能内部的完整包名，统计双方各有显式具名 import 的包对，共 **22 对**。其中应用装配 7 对、首页 4 对、公共 UI 3 对、导入 2 对，助手、设置、组件、过渡、核心 UI、领域各 1 对。此口径忽略通配、根包门面及未限定引用，按包名合并跨模块同名包。它只提示后续拆模块需要检查的地方。例如 `domain.course` 引用的 [parityMatches](../../schedule-domain/src/main/kotlin/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleDateRules.kt#L42) 已在 JVM 模块，反向的 [conflictsWith](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/CoursePeriodAlignment.kt#L219) 位于 app 内，不能算成 Gradle 循环。
- 优先处理[日视图借用周时间轴](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleScreen.kt#L214)和[周视图借用日文字控件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseTimeLabel.kt#L39)，把两者放回首页共享位置。周课卡与复制弹层互相使用的卡片内容和坐标采集接口也应一并核对。应用宿主提供 `Screen` 等公共类型的关系可保留。
- 在主源码中匹配跨文件连续相同文本，当前有 **16 段、13 对文件**，正式版有 20 段、17 对文件。优先复核教务页面摘取脚本和两处窗口截图的取消与位图释放逻辑。设置保存策略、AI 响应协议、备份读写方向各有差异，重复行数不足以支持合并。见[重复片段位置](2026-12-17-refactor-inventory.md#重复片段)。

## 其余工作如何收尾

- **第二批按功能处理。** 优先处理课程编辑与重叠预览、课表选择与快速设置、个性化、作息编辑、引导和 Widget 设置。把退出决定、异步保存结果、选择状态与绘制分开。个性化面板中的 610 行局部 `PanelContent` 可按设置组拆，保留滑杆触摸所有权。导入页先收拢文件准备，避免同一入口同时处理 URI、任务启动、历史转场和渲染。
- **对稳定实现保留明确例外。** [Room 迁移](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/AppDatabaseMigrations.kt) 是最长文件，1,361 行，最长函数 107 行。保留版本连续性。两段 367 行的备份双向映射先核对字段往返。纯绘制、手势交接和资源生命周期只有在出现可独立验证的职责时再拆。
- **完成标准。** 逐条记录清单中的“拆分、与同链一起处理、保留及理由”。关键操作应能从一个入口追到唯一的保存或任务决定，页面不再各写一套相同分支。后续按独立职责分批回退和验收，保留组件身份、Room 和备份兼容、双外观绘制顺序。用同一组指标复查长函数、参数转发和包引用，同时验证关键场景。无需把所有行数阈值清零。

## 统计范围与限制

- 文件以 Git 对象为准。对照表沿用[既有报告](2026-12-15-maintainability.md)的 `app/src/main/java/com/xiaomanjun/sleepdownschedule/` 与 `splitlines()`，含空行、注释、导入。全量按架构脚本覆盖 `:app`、`:agent-runtime`、`:schedule-domain` 的同名包，含 github、store 和 app 内 benchmark 源集。独立 benchmark、厂商代理、其他包、第三方、网站、后端、资源及测试未计入。各渠道是源码合计，不等于单一 APK 的编译范围。
- 使用本机 Kotlin 2.3.10 编译器 PSI 解析具名函数，当前 892 个 Kotlin 文件均无语法解析错误，2 个渠道 Java 文件只计文件和行数。函数长度从 `fun` 至声明末行，含签名、空行和嵌套内容。外层函数排除被另一具名函数完整包住的声明，避免重复累计。形参按显式值参数数目，不含接收者、构造参数和隐式参数。代码段长度不能替代圈复杂度。
- 提交次数用 `git log --no-merges --format= --name-only 78438e5d..5b3d6f95 -- app/src/main/java` 按当前路径统计，不追溯更名，包含结构迁移。它表示改动频率，不表示故障率。统计未测运行耗时、内存、帧率或实际重组次数。本轮未修改实现，未运行 Android 构建、应用测试或真机验收。
