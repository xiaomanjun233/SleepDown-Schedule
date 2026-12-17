# 当前工作交接

更新于 2026-12-18。接手先读[协作约定](../AGENTS.md)，核对 `git status -sb`、`git log -5 --oneline` 和 `git worktree list`。指南按[文档索引](README.md)查找。

## 目标和范围

- 本地分支 `codex/sleepdown-stability` 从用户指定的正式标签 `v2.0.5.2`（`78438e5d`）派生。当前工作为拆分实现、清理仓库、整理文档和交接。
- 按本会话要求保持 COUI 与液态玻璃的既有外观，尽量跟随上游。AI 工作过程展示按用户追加要求调整。着色器冷缓存、融球和预热优化暂缓，原引导预热保留。
- 本分支的实现只在本地提交，未推送、开 PR、合并、安装或发布。此前的分支清理授权不延伸到其他远端操作。
- 本轮用户要求复查并继续梳理代码，可按需要整理目录，明确要求保持视觉效果。沿同一未合并分支从 `f483e492` 续做。已 fetch 核对 `origin/main` 为 `52854b35`，没有并入其三个独有提交。
- 后续用户同意继续修复，尽量保留视觉效果，由用户做最终视觉验收。从 `84163b49` 续做首页退出、返回和横屏编辑交接。未要求安装或发布。
- 上轮要求优先大幅拆分视觉代码，每个阶段可回滚，尽量保持现有画面。沿当前分支从 `7d061bb0` 继续，用户保留最终视觉验收。本轮未授权推送、安装或发布。
- 用户反馈上轮重构后未发现视觉变化，要求继续拆分，并把目录整理到按功能容易查找。本轮从 `a91c2647` 继续，保留 Android 固定目录、组件身份与数据库结构。各阶段可按顺序回退，最终视觉验收仍由用户进行。

- 从 `3b367ac0` 继续。用户指定 COUI-Kit 凝光与液态玻璃平级，要求测完清掉临时产物。保留各阶段 Git 恢复点，视觉由用户最终验收。

## 2026-12-18 UI 过度耦合治理与底层问题调查（本轮完成）

- 按[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md)在本地 `codex/sleepdown-stability` 分支基于 `c271f183` 完成三批共 8 个独立可回滚提交（`af115dce` → `e8db20ce`），仅本地提交，未推送、开 PR、合并、打包安装或发布。
- **第一批（首页弹层、宿主与编辑会话）**（`af115dce`、`07695f66`）：`HomePopupScope`（32 → 24 字段）、`HomeMenuEditorsScope`（36 → 25 字段）和 `HomeModalScope` 改为 `@Stable data class`；彻底清除 `HomePopupScope`、`HomeMenuEditorsScope`、`HomeQuickSettingsHost`、`HomeScheduleManager`、`HomeCourseEditors`、`HomeSidebarHost` 对 `ScheduleViewModel`（及间接持有它的 `HomeSchedulePicker`）的依赖；新增 `CourseEditorHostSession.kt` 统一 `courseEditorDialogRect`、`rememberCourseEditorFormData` 与 `CourseEditorHostSession`（新建/复制保存锁、退出确认桥接与跨会话旧回调隔离），并从 `CourseOverlapOverlay` 抽离 `OverlapHostedCourseEditor`（730 → 578 行）。
- **第二批（日周视图、多课表与个性化）**（`9cf2d65d`、`155a5bda`、`bb4e2fc7`）：将 `HomeScreen.kt` 与 `HomeHeaderWeather.kt` 上移至 `feature/home`，`feature.home.day` ↔ `feature.home.week` 双向跨包导入清零；清理 `WeekGridEditActions` / `WeekScheduleEditCallbacks` / `HomeScreen` 中无下游读取的 `onUpdateSingleWeekCourse`、`onResolveCourseConflict` 及 `WeekCourseLayout` 只写 `draggingCourseId`；`SchedulePickerOverlay` 分离 `SchedulePickerRenameSession`、`SchedulePickerPagingSession`、`SchedulePickerPagerSync`、`SchedulePickerActionDialogs`（608 → 514 行），`SchedulePickerState` 统一 `startDeleteReveal`/`clearDeleteReveal`；`QuickScheduleSettings` 两套外观共用同一 `openDetailedSettings` 决定；`PersonalizePanel` 从 `AppState` 收窄为 `ScheduleConfigEntity`，拆出 `PersonalizeColorEditorState`、`PersonalizeSliderTouchOwner` 与 5 个设置分组（785 → 126 行）。
- **第三批（今日助手、导入面板、AI 设置及其他页面）**（`b5f8dc80`、`0867b6f6`、`e8db20ce`）：`DayAgentConversationDialog` 从 `AppState` 收窄为 `ScheduleConfigEntity`，参数 23 → 18，独立 `DayAgentDialogComposerBoundsState` 与 `DayAgentDialogMotionAndFocusEffects`；`AiEduImportConversationPane` 拆出 `AiEduImportMessageList`（复用同一 `conversationContentBackdrop` producer）、`AiEduImportComposerDock`、`AiEduImportHostOverlays`（568 → 349 行）；`AiImportSettingsScreen` / `AiImportSettingsController` 分离已存服务商列表读取与自定义名称内存预览（输入名称 0 次 Store 读取），并为 `testConnection` 增加 `connectionTestToken` + `AiConnectionTestFingerprint` 防旧结果覆盖；`WidgetCustomizationUi` 去重 `latestAppearance` 与默认外观本地更新并抽离 `WidgetPreviewCarousel`；`OnboardingImportContentPage` 修正 `CancellationException` 传播并拆分输入/预览段（575 → 391 行）；`PeriodSchemeEditorUi` 核对确认全部 4 个退出入口均已统一走 `requestExit()`，保持不变。
- **底层问题调查**：已完成 4 项暂存底层问题的调用路径、根因与建议整理并更新至[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md#底层问题阶段性调查本阶段不改底层保留风险等级)。下一步建议按风险顺序优先修复 P0（AI 导入待确认身份）、P1（快速设置失败恢复与字段级保存）及 `ConfirmScheduleUi` 双流聚合订阅。
- **验证**：`py -3 scripts/check_architecture.py --self-test`（27 项）与架构检查（908 个生产文件，0 违规，0 循环边）通过；7 个生产提交均独立通过 `:app:compileGithubReleaseKotlin`；分 3 批执行 25 个定向单元测试套件（含新增的 `CourseEditorHostSession` 与自定义服务商预览测试）全部通过。未构建/安装 Release APK，未做真机实测与截图对照。

## 2026-12-18 当前优先级调整

- 用户要求先记录问题并准备简短提示词，下一阶段优先清理 UI 过度耦合。按[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md)推进，先首页弹层和课程编辑，再日周视图、多课表与个性化，最后核对其他页面。此顺序取代下方复核时的实施建议。
- 复杂底层问题先了解调用路径、证据和验证办法。AI 确认串用已复现，快速设置保存风险仍需验证，均未修复。当前仍在 `c271f183`，本次只整理文档与交接，未改应用代码。

## 2026-12-18 Neon 重构后复核与计划

- 用户要求评估现状与下一步。仍在本地 `codex/sleepdown-stability` 的 `c271f183`。详见[重构复核、复现用例与实施顺序](reports/2026-12-18-post-neon-review.md)。本次只更新文档，未开始实施或进行远端操作。
- 以 Git 快照和 Kotlin PSI 复算，10 个入口 6,772 → 4,177 行，≥500 行外层函数 18 → 13。下方历史记录的首页根函数起点有误，同口径为 819 → 817 行。三组弹层各有 32、36、21 个字段，前两组仍持有 `ScheduleViewModel`。最后一次编译修复跨五条链路，未逐个验证中间提交的独立回退。
- 建议先修 AI 导入的待确认请求身份。新旧状态机均复现默认空 ID 下 A 的迟到确认触发 B 回调，未发送真实文件。随后验证快速设置保存失败、目标失效和并发改动作息，再收窄首页编辑与弹层依赖。后续修复仍待用户安排。
- 架构检查 907 个生产文件、27 项检查器自测通过。Release Kotlin 和两个 JVM 测试任务离线核对成功（`UP-TO-DATE`）。重新运行应用定向测试 14 类 97 项全过，独立复现实验另计。未打包安装或实机测试。

## 2026-12-17 五条热点链路二次拆解与耦合治理（按评估报告落地）

- 基于 `5b3d6f95` 与 [重构评估与建议](reports/2026-12-17-refactor-assessment.md)，在本地 `codex/sleepdown-stability` 分支完成 7 个独立可回滚提交（`0a91d211` → `c271f183`），未推送、开 PR、合并、打包安装或发布。
- **链路 1（首页根与弹层边界）**（`0a91d211`）：将 `HomeReadability.kt`、`HomeTextContrast.kt`、`WeekCourseBell.kt` → `HomeDayTimeline.kt` 上移至 `feature.home`，消除 `feature/home/week` → `feature/home/day` 跨包引用（降至 0）；从 `CourseScheduleAppUi` 拆出 `HomeCourseDeletion.kt` 与 `HomeExternalEffects.kt`（1,025 → 817 行）；`HomeModalOrchestrator.kt` 改用按需窄 Scope（`HomePopupScope`、`HomeMenuEditorsScope`、`HomeModalScope`），`HomeCourseEditConfirmation` 改接提交回调。
- **链路 2（AI 导入状态机、手动导入与教务浏览器）**（`46aeb561`、`34c3fcfa`）：`AiImportSessionMachine` 的 24 处手工 `syncAggregateStateLocked()` 收拢为单一 `withLockedState` `try/finally`；抽离 `core/ui/interaction/WindowPixelCopy.kt` 与 `EduPageDomHelpersJs` 消除两处整段重复；拆出 `AiEduImportProgressActions.kt`（710 → 568 行）、`AiManualImportController.kt`（683 → 329 行）与 `EduBrowserWebViewSetup.kt`（764 → 485 行，移除 325 行内联 `configureEduWebView`）。
- **链路 3（今日助手弹层）**（`1ddae065`）：抽离 `DayAgentDialogPresentationState.kt`（几何形态、下拉展开手势、开关 Morph、`DayAgentDialogLifecycleBridge`、`DayAgentTopChromeOverlay`），`DayAgentConversationDialog` 从 843 行降至 609 行。
- **链路 4（周视图透传收敛与手势/渲染分层）**（`01a53b5b`）：新增 `WeekGridInteractionContracts.kt`、`WeekCourseBlockGestures.kt`、`WeekCourseBlockVisuals.kt`、`WeekScheduleChromeAndEffects.kt`；`SinglePillWeekScheduleScreen`（669 行 / 26 参 → 375 行 / 11 参）、`WeekCourseColumnsLayer`（38 参 → 15 参）、`WeekDayColumn`（46 参 → 9 参）、`WeekCourseBlock`（681 行 / 43 参 → 388 行 / 14 参）。
- **链路 5（设置双宿主分发统一与 AI 设置控制器）**（`8af2c2c0`、`c271f183`）：新增 `SettingsPageDispatcher.kt` 统一 `SettingsDetailActivityHost`（`onCreate` 454 → 28 行）与 `SettingsScreen`（删除 27 参重复 `SettingsPageContent`）的 24 页分发，保留 4 个切片页按需订阅及调休/反馈/特殊课/课表编辑宿主差异；新增 `AiImportSettingsController.kt` 承接全部存储与带草稿身份保护的异步请求，`AiImportSettingsSection` 从 721 行 / 20 处直接 Store 调用降至 189 行 / 0 处。
- **验证**：`scripts/check_architecture.py` 通过（907 个生产文件，0 违规依赖，0 循环边），27 项检查器自测通过；`:agent-runtime:test`、`:schedule-domain:test`、`:app:compileGithubReleaseKotlin` 通过；`:app:testGithubDebugUnitTest` 分 4 批运行全部 23 个指定测试套件（Home 6 套件、AI/教务 4 套件、今日助手/周视图 6 套件、设置/性能 7 套件）全部通过。未构建/安装 Release APK，未做真机实测与真实教务登录验证。

## 2026-12-17 重构盘点（仅统计）

- 用户要求先评估和统计。以本地 `codex/sleepdown-stability` 的 `5b3d6f95` 为快照，见[重构评估与建议](reports/2026-12-17-refactor-assessment.md)和[91 个文件复查表](reports/2026-12-17-refactor-inventory.md)。相对正式版，千行文件从 25 个降至 2 个，至少 500 行的外层函数从 19 个降至 18 个。首批建议按首页、AI 导入与教务、今日助手、周视图、设置处理 10 个入口。
- 架构检查覆盖 894 个生产文件，违规依赖及循环边均为 0，检查器 27 项自测通过。本轮只更新统计与交接文档，未开始拆分、构建、安装或推送。后续建议不代表新增实施授权。

## 2026-12-17 架构重构（状态可靠性、AI 导入状态机、切片接入与 `:schedule-domain` 拆分）

- 从 `103280d3` 续做，在本地 `codex/sleepdown-stability` 分支完成首轮重构（`6800af62` → `6efa1b72`）、审查修复收口（`ac1b1ca5` → `e7e82e46`）与后续四阶段落地（`20c0ac3f` → `32060d68`），未推送、开 PR、打包安装或发布。
- **P0 设置保存可靠性与并发冲突**（`6800af62`、`ac1b1ca5`、`20c0ac3f`）：新增字段级 `model/GlobalSettingsPatch.kt` 与 `ScheduleSettingsTransactions.saveGlobalSettingsPatch`，`GlobalSettingsSaveCoordinator` 改为 `EnumMap` 逐字段代际追踪与基线差异合并，解决失败重试覆盖同行新改（含今日助手提交）以及 `saveGlobalSettingsAndFlush` 并发通知重放旧外观补丁两项问题；`AgentSettingPlanExecutor` 提交与撤销均调用 `clearOverriddenFields`；`PersonalizationSaveCoordinator` 提升至 `CourseScheduleApp` 进程级（`PersonalizationSaveOwner`）并接入前后台 `flushPending()`；清理全部无调用的旧包装入口（`CourseScheduleApp.enqueue*`、`ScheduleViewModel.themeConfig` / `saveGlobalSettingsAndFinish`、`ScheduleRepository`/`ScheduleSettingsTransactions.saveGlobalSettingsPatches`）；修复 `SettingsSaveCoordinatorsTest` 竞态断言。
- **P0 AI 导入统一状态机与异常隔离**（`8761f6d4`、`24e7d500`、`96952039`）：新增可独立实例化的 `AiImportSessionMachine` 与聚合 `AiImportSessionState`，`AiEduImportProgressUi` 直接订阅 `sessionState` 与原子 `confirmWithPrompt`；新增 `beginConfirmation` 与 `applyRecall`；`update()` 在活跃任务期拦截 `awaitingConfirmation || taskId.isBlank()` 快照以防重放劫持，同时保留具名任务切换；`pauseTask` / `requestClarification` / `failTask` / `failCompletedHistorySave` 先提交状态再执行外部回调，`AiImportWorkflow` 隔离通知服务异常；纳入永久回归测试 `ArchitectureReviewRegressionTest` 并接入 `.github/workflows/pr-checks.yml`。
- **P1 ViewModel、课表生命周期与设置切片接入**（`48c13693`、`e9057024`、`8b45520a`、`20c0ac3f`、`4059afc4`）：从 `ScheduleViewModel` 拆出 `CourseMutationActions`、`AgentScheduleActions`、`ScheduleImportActions`、`LiveUpdatePreviewActions`，通过 `AgentScheduleProfileOps` 让普通课表与 AI 课表复用同一份创建/切换/删除、壁纸清理与刷新链路；`MainActivity` 订阅 `AppThemeSlice`、`ScheduleAppUi` 通过 `homeNeedsAllSchedulesSubscription` 按需订阅 `allSchedulesState`；`GeneralSettingsScreen`、`VisualEffectsSettingsScreen`、`GlowMaterialsSettingsScreen`、`AutoUpdateSettingsScreen` 及 `SettingsDetailActivityHost` / `SettingsScreen` 接入 `GeneralSettingsSlice`、`VisualEffectsSettingsSlice`、`AutoUpdateSettingsSlice` 与 `AppThemeSlice`（独立详情宿主在该 4 页不再订阅完整 `viewModel.state`）；移除全部 7 处 `CourseScheduleApp` 具体类强转。
- **P2 编排参数收拢、运行时回归与纯 JVM `:schedule-domain` 拆分**（`fd951ee7`、`8b45520a`、`5863d014`、`32060d68`）：抽离首页与今日助手编排器并以参数对象收拢签名（44/37/21 → 11/8/5）；新增 `RuntimeOverheadRegressionTest` 验证 4 类配置切片在无关状态变更下 **0 重组**、首页常规浏览时 `allSchedulesState` **0 上游订阅**、以及 50 轮设置保存器并发重试零竞态；新建纯 Kotlin JVM 模块 `:schedule-domain`（含 `WeekParity`、`ScheduleTermState`、`CoursePeriodTime`、`ScheduleTimeFormat`、`ScheduleLabels`、`CourseLessonPlan`、`CourseClockRules`、`ScheduleDateRules` 及纯 JVM 单测 `ScheduleDomainRulesTest`），已接入 `settings.gradle.kts`、`app/build.gradle.kts`、`scripts/check_architecture.py`、`.github/scripts/pr_scope.py` 与 `.github/workflows/pr-checks.yml`。
- **验证**：`scripts/check_architecture.py` 通过（894 个生产 Kotlin/Java 文件，覆盖 `:app`、`:agent-runtime`、`:schedule-domain`，0 违规依赖，0 循环边），检查器 27 项自测通过；`:schedule-domain:test`（4/4）与 `:agent-runtime:test`（10/10）通过；`:app:compileGithubReleaseKotlin` 通过；`:app:testGithubDebugUnitTest` 分两批运行共 78 类 543 项（Batch A：25 类 233 项含 `RuntimeOverheadRegressionTest`、`ArchitectureReviewRegressionTest`、`model.*`、`domain.schedule.*`；Batch B：53 类 310 项含 `feature.schedule.*`、`feature.settings.*`、`feature.agent.*`、`AiImportSessionMachineTest`）全部通过，0 失败 0 跳过。未构建/安装 Release APK，未做真机帧率/耗时对照。

## 2026-12-17 课表核对、Dock 和应用架构

- 从 `beb7b5c3` 续做。用户要求一起梳理架构，核对页只修合并、保留时间滚动，并将课程和学期差异默认全选。追加修复加号和“今天”融球结束时的阴影闪动。结果见[回归报告](reports/2026-12-17-review-flow.md)。
- 独立 `:agent-runtime` 负责回合与消息队列。应用层复用流式解码，导入进度和历史兼容旧格式。课表刷新队列归应用，首页编辑联动、周视图交接、服务商草稿与教务窗口各自管理状态。凝光加号和回到日期共用投影淡入处理，日期按钮稳定时保留同一绘制层。
- 最终应用 1,307 项和 JVM 10 项测试通过，9 张同名截图与起点一致。设备测试和基准源码编译通过，架构检查、26 项检查器自测、两组拾光脚本及签名 Release 构建通过。APK 记录 `c93303c3`，版本 2.0.5.2（43），依赖已对齐原协程版本。恢复点在 `refs/sleepdown-recovery/review-flow/` 下。
- 之前的视觉版本已由用户验收。本轮 Dock 尾帧和真机性能尚未实测，需在凝光手机底栏观察设置返回课表、偏离今天／本周后按钮出现与反向收合。未安装、启动、推送、开 PR 或发布。

## 2026-12-16 AI 会话与教务导入

- 用户已验收上一轮视觉。接续 `6c810278`，本轮追加要求让 AI 显示思考、工具调用、中途报告和生成结果。实现与验收见[AI 对话进度和教务导入重构](reports/2026-12-16-conversation.md)。仅本地工作，未推送、开 PR、安装或发布。
- 应用实现至 `141a87a9`。今日助手和导入以实际事件更新，保留已执行的工具和公开说明。普通短答不补造过程。调整 AI 设置模型选择，延迟组装流式预览。教务适配在 IO 线程匹配，回到当前窗口后复核页面。今日助手分离布局、键盘、材质和图片选择。
- Robolectric 设置页预热后切换无关的加载标记 20 次，模型列表计算从 60 次降至 0 次。最终定向回归 125 类、733 项全部通过，6 张同场景截图与起点一致。已编译设备测试源码，两组拾光脚本、架构检查及检查器 25 项自测通过。
- 签名 GitHub Release `2.0.5.2`（43）构建通过，包内记录 `69d3e24e`。证书、资源与原生库对照一致。用户本轮未授权覆盖安装或启动手机应用，未实测真机帧时间、真实模型或学校登录。实际模型可能不提供公开报告。
- 本轮恢复点位于 `refs/sleepdown-recovery/conversation/`，从 `15-handoff` 到 `00-start` 用临时索引逐阶段反向核对。保留签名 APK 和恢复点，清理本轮对照与测试临时产物。

## 2026-12-16 引导、导入与课表性能复核

- 接续 `5e82607d`。用户同意推进下一轮界面重构，并希望了解性能变化。本轮按原有本地范围工作，保留其他任务记录与前轮恢复点，未推送、开 PR、安装或发布。验收入口见[引导、导入和课表界面重构](reports/2026-12-16-ui-perf.md)。
- 应用实现至 `b9bf6166`。引导按页面和插画分开，教务窗口按实例释放，手动口令读取索引和脚本移到 IO 线程。今日助手分开消息与操作执行。课程详情、周视图和周组件减少重复分组，移除恒空附加行与无调用的整图渲染器。
- Robolectric 同场景下，风格预览两个选项预热后 60 帧内的外层重组从 120 次降至 0 次，七天十二节滚动组件的冲突分组从 84 次降至 7 次。临时计数代码已移除。37 张截图与起点逐张一致。未测真机帧时间和耗电，真实学校登录、厂商桌面和手势由用户最终验收。
- 设备测试源码编译通过，定向回归 177 类 1,247 项全部通过。两组拾光脚本、架构边界和检查器 25 项自测通过。签名 GitHub Release `2.0.5.2`（43）构建通过，与起点的证书、Manifest、资源表、资源文件和原生库一致。
- 本轮阶段在 `refs/sleepdown-recovery/ui-perf/`，从 `22-handoff` 到 `00-start` 用临时索引逐步反向验证。保留签名 APK 与 Git 恢复点，清理本轮测试和对照临时产物。

## 2026-12-16 本地重构

- 用户要求继续完成各阶段，重要步骤可回滚，视觉观感尽量不变，明确忽略线上其他人的 PR。沿当前分支从 `3bac747d` 继续，未并入他人改动。保留上面的其他活动任务，不推送或安装。
- 本轮恢复点在 `refs/sleepdown-recovery/refactor/`。`00-start` 仅记录本轮起点，`01-docs` 收录上次遗留的导航说明。后续按 `git for-each-ref --format='%(refname:short) %(objectname:short)' refs/sleepdown-recovery/refactor` 核对阶段顺序。
- 提醒和桌面组件已经分别统一计划与渲染入口。数据写入按事务所有者拆分，备份分离 ZIP 和内容校验。已用内存库复现并保护错表设置合并、助手提交及撤销，保留明确指定课表的保存入口。提醒与组件相关 157 项、仓库及备份相关 273 项通过，批次独立统计。
- AI 模型、文件、传输、账号、配置和选择器放在 `feature/ai`。助手和导入通过 `feature/draftrevision` 连接，Android 登录服务保留原组件名。共享层迁移后 Release 编译、设备测试源码编译及 104 类 642 项定向测试通过。架构脚本新增双向边界与包内循环检查。
- 接续到应用提交 `569af500`，检查配置提交 `b0244978`。日周课表和周组件共用课程投影，拖动与缩放使用相同的预览和保存计算。修复跨周合并丢失源周、ColorOS 分段 ID 与漏计、AI 补充输入重复处理、历史回读和其他会话被重写的问题。详见[本轮记录](reports/2026-12-16-refactor.md)。
- 最终定向回归 185 类 1,348 项通过，无跳过。设备测试源码编译通过。834 个生产文件通过架构检查，检查器 25 项自测通过。26 张自动化截图与本轮基线完全一致。未连接真实 AI 服务和厂商接口，用户保留真机视觉与手势验收。
- 签名 GitHub Release 构建通过，保留标准输出 APK，版本仍为 `2.0.5.2`（43）。与起点包的签名证书、Manifest、资源表、资源文件及原生库一致。已核对 `28-handoff` 至 `00-start` 的逐阶段逆序回退，清理本轮临时测试产物，未安装、推送或发布。

## 已完成

| 范围 | 代码与验收入口 |
| --- | --- |
| 恢复与教务提交、课程编辑、备份和组件 | [稳定性记录](reports/2026-12-15-stability.md)。本分支 Room 50 → 51 只增加本地提交凭据，备份格式仍为 V1。 |
| 包边界与两套外观 | [架构记录](reports/2026-12-15-architecture.md)。应用组件在 `ui`，基础协议在 `core/ui`，凝光和液态玻璃分别在 `glow` 和 `glass`，共用 `backdrop`。历史循环依赖豁免已移除。 |
| 课程、首页导入、助理和 AI 导入 | `b207606c`、`76cf5bac`、`ac2baabf`。助理共用 `AgentDecisionLoop`，导入使用 `AiImportLoop`，对话工作记录归 `feature/conversation`。见[回合与验收](reports/2026-12-15-agent-loop.md)。 |
| 课表管理与作息 | `04d0b82f` 拆出查询、配置映射与作息事务。`ee0311b4` 分离首页切表、预览和快速设置，统一短口令、JSON 和 ICS 分享，移除课表名调试日志。`595e6a74` 校准设置与补课测试。见[项目结构](architecture/PROJECT_STRUCTURE.md)。 |
| 导入与目录复查 | `ed489bcd` 统一第三方目录、归档图标原稿。`bf96d9b6` 分离导入事务，移除无人调用的旧覆盖入口。`211f57be` 整理教务 WebView，`40b28ede` 分离两种流式协议和结果解析。`218e5a0b` 修复核对写入，`958e1d94` 修复设备测试编译并补 CI。详见[可维护性复查](reports/2026-12-15-maintainability.md)。 |
| 首页退出与返回 | `a701b161` 统一设置退出决定，`00627b86` 修正更新备用下载入口，`7eb1f891` 分离导航与次级页面装配，`d2e39a1b` 隔离外部日历读取与请求清理，`35f9b090` 修复横屏课程草稿残留和隐藏导入历史拦截返回。见[复现与验收](reports/2026-12-15-maintainability.md#首页退出与返回)。 |

## 凝光与液态玻璃

- [按功能找代码](../README.md#按功能找代码)和[凝光与公共材质](architecture/GLOW_FRAMEWORK.md)说明新目录。`app/ui/ProvideVisualEffects.kt` 负责模式选择和装配，`platform/coloros` 只留点击状态栏回顶。凝光支持 Android 14 及以上设备，不限品牌，沿用 `coloros_glow` 和 `coloros_course_material`。旧系统临时显示液态玻璃。界面原有文案和系统组件名称保留。
- 本地恢复引用前缀为 `refs/sleepdown-recovery/parallel-effects/`。起点 `00-start`（`3b367ac0`），后续依次是共享采样 `0c1ea76e`、平级视效 `b6e580a7`、旧实现清理 `f597e0a5`、胶囊 Baseline Profile `6e9a49b4`、按需导出截图 `1c40da3b`、测试隔离与引导页验证 `54b8b4ac` 和文档 `07-handoff`。回退时从最新阶段逐个逆序撤销到目标，在独立分支核对目标树，保留之后的用户改动。
- 三个生产代码阶段通过 Release Kotlin 编译。架构检查覆盖 794 个生产文件，违规依赖和循环引用均为 0。检查器自测 23 项通过。首次定向测试有 6 项失败，经核对引导页按钮语义、单次揭示、手动时钟和液态档位的独立前置条件，仅修正测试。重跑 `:app:testGithubDebugUnitTest` 38 类 153 项全过，零跳过。
- 设置首页两种模式、通用外观、课程表单、星期选择、调色盘和壁纸取色共 7 张 Robolectric 截图与上轮逐字节相同。`:app:assembleGithubRelease` 与签名校验通过。标准输出为 2.0.5.2（43），证书、Manifest、资源表、190 个 `res/` 和 4 个 `lib/` 条目与对照包一致。未安装、未实机逐帧比对、未推送或发布。用户可重点复验壁纸下课卡、顶栏与 Dock、菜单和弹窗开合，以及切换视效时的页面状态。
- 测试截图默认只在内存处理。已清理本轮临时产物和此前的对照包。本轮补下的 Robolectric API 31 和 32 依赖也已清理，下次运行对应测试时可能需要重新下载。

## 首页状态与目录整理

- [按功能找代码](../README.md#按功能找代码)提供首页、功能、数据和测试的中文链接。[七类首页目录](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)同步测试包和 PR 选择器，架构检查开始覆盖首页子目录间的循环引用。首页入口从 1,927 行减到 1,508 行。
- 应用源码截止 `6c056ce2`。五阶段 Kotlin 编译通过，架构检查 794 个文件，违规依赖和循环边均为 0。检查器自测 21 项、定向测试 54 类 361 项通过。Robolectric 依赖下载停滞后，使用已核验的本机 Maven 缓存重跑成功。签名 Release 构建通过，标准输出 APK 的证书、Manifest、资源表和全部 `res/` 条目与上轮一致。
- 临时对照包已清理。本地恢复引用为 `refs/sleepdown-recovery/home-state/`。各阶段、逆序回退方法和真机复验要点见[首页状态与目录整理](reports/2026-12-15-home-state.md)。本轮未安装、推送或发布。

## 上轮首页视觉拆分与验收

- 应用代码分八个阶段提交至 `2269e02b`，`9dad73a4` 将三个新增测试类纳入 PR 检查。首页根入口从 3,653 行减至 1,927 行。图层和窗口交接装配归 `app/ui/home/`，见[项目结构](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)。
- 每阶段 Release Kotlin 编译通过。最终架构检查 787 个生产文件，违规依赖和循环边均为 0。定向测试 50 类 334 项通过，无跳过。签名包与旧包的证书、Manifest、资源表和全部 `res/` 条目一致。尚未实机逐帧对比两套外观。
- 本地恢复引用为 `refs/sleepdown-recovery/architecture/`。已在临时索引逆序核对每个应用代码阶段的完整树。各提交、回退办法、对照 APK、校验值和重点验收场景见[首页视觉拆分记录](reports/2026-12-15-home-visuals.md)。当时的标准输出 APK 对应 `9dad73a4`，临时对照包已清理。

## 上轮验收与待办

- `35f9b090` 架构检查覆盖 766 个生产文件，违规依赖、循环边均为 0，检查器自测 20 项通过。定向 `:app:testGithubDebugUnitTest` 共 21 类 174 项通过，无跳过。含 5 个新增测试类，已加到 PR 检查。此前 `958e1d94` 的 46 类 474 项定向测试、设备测试源码编译和签名 Release 均通过。两批有重叠。
- `35f9b090` 的 `:app:assembleGithubRelease` 成功，标准输出 `app/build/outputs/apk/github/release/app-github-release.apk` 已通过签名验证。版本 2.0.5.2（43），未安装、未发布。文件校验值见[可维护性复查](reports/2026-12-15-maintainability.md#本地验证)。
- 对照 `84163b49`，资源、Manifest、Room schema、凝光、玻璃和转场实现未改。保留原有首页次级页面转场、跳周、课表选择和导入揭示时序。横屏课程管理退场后释放编辑器，重进时重建。用户实机优先核对两套外观的设置保存与取消、课程管理重进、导入历史返回和外部日历分享，留意转场中断、闪动和重进首帧。
- 此前待实机核对的多课表快速切换、取消与应用、新建、删除、快速设置返回及三种分享仍保留。尚未逐帧对比真机双外观、验证真机升级或连接真实 AI 服务、教务与网盘。

## 本机恢复信息

- 当前工作树和相邻 `CourseSchedule-shortcode-pr`（`3478522e`，稀疏检出）仍登记。相邻私有配置、旧 Python 缓存和已有 stash 均保留。此次仅清理本工作树下经核对为空的 `null/` 和 `PowerShell 7.6.10/` 两棵 JADX 目录，未动本地 Miuix 仓库、私有后端与任务外素材。
- 清理前的 26 个本地分支见 `refs/sleepdown-recovery/local/<原名>`。远端引用备份见 `refs/sleepdown-recovery/{origin,gitee}/<原名>`。旧引导页未提交内容见 `refs/sleepdown-recovery/first-launch-uncommitted`（`0256e53c`）。此前 GitHub 清理了 `codex/coui-settings-migration`、`codex/morph-render-budget-design`，Gitee 清理了后者。保留发布标签、开放 PR 与归档分支。
- 本轮移除 184 份过时记录，保留 41 份独立发布说明。旧交接和已删报告可用 `git show f8063995:docs/AI_HANDOFF.md` 或相应路径查阅。旧记录仅供追溯，接续时直接更新本页当前状态。
