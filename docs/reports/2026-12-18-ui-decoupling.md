# SleepDown UI 解耦清单与底层问题记录

2026-12-18 · `codex/sleepdown-stability` · 基线 `c271f183` → UI 与测试 `e8db20ce` → 交接 `be4e7530`

**两处时序问题已通过回归，本轮 UI 解耦可以收尾。** 下一步在真机上验收凝光与液态玻璃的实际交互。AI 导入待确认身份和快速设置保存风险仍按底层调查记录单独跟进。

## UI 收尾复核

复核对象为 `codex/sleepdown-stability` 分支 `be4e7530` 之后的本地工作树。复核时 5 个生产文件有改动，2 个新增测试文件尚未纳入 Git。下方三批拆分的统计保留原提交口径。

### 两处时序问题已修复

| 场景 | 修复前 | 本轮复测 |
| --- | --- | --- |
| 刚打开课表管理就按返回 | 预览准备阶段没有选中 ID，选择器提前返回，父页面收到返回事件。 | [选择器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L234)在判断选中 ID 前注册返回监听。凝光和液态玻璃模式下，空选择时父页面、关闭和应用回调均未触发。课表就绪后再次返回，管理页正常退出。[回归用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerBackAndRenameTest.kt#L104) |
| 修改 AI 地址后立即点测试 | 重组前点击曾用旧地址发起测试，成功提示显示在新地址下。 | [测试按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L526)改为调用[控制器的无参方法](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsController.kt#L324)，点击时读取当前配置。改地址后在同一 UI 回调中点击，以及等待重组后点击，两组模拟请求都只收到新地址，页面显示对应结果。[回归用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsControllerTest.kt#L226) |

### 本次验证

- `:app:compileGithubReleaseKotlin` 返回 `UP-TO-DATE`。重新运行 `:app:testGithubDebugUnitTest`，28 类 161 项通过，0 跳过、0 失败、0 错误。较上次增加 4 项，分别覆盖两种外观的初始化返回、修改地址后重组前与重组后点击。此前的重命名取消、删除展开、动画锁、连接测试迟到响应和再次测试也通过。
- `py -3 -B scripts/check_architecture.py` 检查 908 个生产文件，0 违规依赖、0 循环边。`py -3 -B -m unittest discover -s scripts/tests` 通过 27 项。
- 上轮 157 项原有测试通过后，另做的 7 项临时检查有 2 项失败。本轮已将这两个场景纳入常规回归。界面测试使用 Robolectric SDK 35，连接测试使用模拟响应。未打包安装、调用真实 AI 接口或做真机视觉验收。

### 下一步验收

分别在凝光和液态玻璃下核对课表管理刚打开时返回、键盘展开时取消重命名、删除和分享弹窗的返回顺序，再核对日周切换、周课卡移动与缩放、普通编辑和重叠预览的保存与退出、个性化滑杆及弹层退场。仅跟进能复现的问题，暂不扩大 UI 拆分。

## 上轮独立复核（`be4e7530`）

### UI 收尾

以下记录 `be4e7530` 的原始现象和复现条件。修复结果见[本轮复核](#ui-收尾复核)。

1. **AI 连接测试的状态与当前配置不一致，已用模拟响应复现。** 当时的控制器把“正在测试连接…”写入结果字段。测试中更改地址、模型或密钥，旧结果被拒绝，但结束时只复位 `testing`。页面因此允许重测，副标题仍是“正在测试连接…”。如果测试期间[切换 Responses API](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L440)，即使改变了[实际请求路径](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/ai/provider/AiProviderConnection.kt#L31)，旧接口的成功结果仍会显示。当时的校验只比较服务商、地址、模型和密钥。
   - 离线实验使用当时的 Debug 和 Release 的控制器及草稿类，替换存储和网络调用。自定义接口发起测试 A，挂起响应，每次只改变一个输入，再返回 A 成功。两种构建结果一致。对照组不改配置时正常显示成功，整体重载草稿时新草稿不显示旧结果。未发送真实请求。
   - 让“正在测试连接…”只在测试进行时显示，结果只属于发起请求时的有效配置。用可控的延迟响应覆盖正常成功与失败、编辑后旧结果迟到、切换接口模式、切换服务商及再次测试。当时 `AiSettingsModelSelectionTest` 的新增用例只覆盖名称预览。
2. **课表重命名时系统返回与“取消”行为不同。** 旧版的取消按钮只撤回名称编辑，首页返回处理只检查删除展开态，键盘收起后返回可能退出选择器。上轮为静态核对，本轮已验证修复。

### 上轮任务范围

连接测试和重命名返回只涉及 UI。底层调查与上轮复现代码见本地报告 `2026-12-18-post-neon-review.md`。

### 结构变化

按上轮 Kotlin 2.3.10 PSI 口径对照两个 Git 快照。只统计 app 主包，外层函数从 `fun` 到声明末行，参数只计显式值参数。

| 指标 | `c271f183` | `be4e7530` |
| --- | ---: | ---: |
| 主包 Kotlin 文件数 / 物理行数 | 888 / 162,855 | 889 / 163,499 |
| ≥300 / ≥500 行的外层函数数量 | 42 / 13 | 41 / 10 |
| ≥300 行的外层函数合计行数 | 18,636 | 17,051 |
| ≥20 参数的具名函数数量 | 13 | 13 |
| 首页根函数行数 | 817 | 833 |
| 弹层 / 菜单编辑作用域字段数 | 32 / 36 | 24 / 25 |
| 弹层 / 菜单编辑编排函数的参数数量 | 6 / 9 | 9 / 16 |

日、周包之间的直接导入已清零，编辑器复用保存锁与退出确认。部分装配移到首页，[课表管理宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L148)仍使用[持有 ViewModel 的选择器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L45)完成切换、创建和删除。[导入消息列表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L568)仍有 25 个参数。这些都是后续维护时的观察点，暂不为缩短代码再拆一轮。

真机待验收凝光和液态玻璃下的日周切换、周课卡拖动与缩放、普通编辑和重叠预览的保存与退出、课表重命名与返回、个性化滑杆与弹层退场。[首页装配处](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L641)新增对助手动画进度的读取，尚无重组或帧时间数据，不据此判断性能变化。

## 第一批　首页弹层和课程编辑（`af115dce`、`07695f66`）

- [x] **缩小弹层实际依赖。** [三个作用域](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L89)改为 `@Stable internal data class`；`HomePopupScope`（32 → 24 字段）与 `HomeMenuEditorsScope`（36 → 25 字段）彻底移除 `ScheduleViewModel` 与间接持有它的 `HomeSchedulePicker`，各自去掉部分无关字段，改传必要的状态与操作回调；`HomeMenuEditorsScope` 将 `pendingVisualState: AppState` 收窄为 `pendingPersonalizationConfig: ScheduleConfigEntity`。根层继续控制绘制与采样顺序。
- [x] **逐个去掉直接依赖。** [快速设置宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L86)抽离 `saveQuickScheduleDraft`，改接 `readSavedDraft`、`onReturnToManager`、`onSaveQuickSettings`，不再持有 `ScheduleViewModel`、`HomeSchedulePicker`、`latestAllSchedulesState`；[课表管理宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L144)重命名改接 `onRenameSchedule`，保留 `picker`；[课程编辑宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/course/HomeCourseEditors.kt#L29)改为 `onAddCourses` / `onCopyCourses`；[侧边栏宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeSidebarHost.kt#L22)改接 `onEnterScheduleManager` / `onExitScheduleManager`；个性化仅接保存回调。
- [x] **理清编辑会话。** 新增共享 [CourseEditorHostSession.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorHostSession.kt) 统一 `courseEditorDialogRect`（消除普通编辑器与重叠预览重复的弹窗几何计算）、`rememberCourseEditorFormData` 与 `CourseEditorHostSession`（统一保存中防重锁、退出确认桥接与新建/复制/编辑/删除分发）。草稿与未保存弹窗归 `NormalizedCourseEditorScreen`，会话保存锁与退出分发归 `CourseEditorHostSession`（按目标会话隔离，旧回调不污染新会话），退场保留与动画分别归 [普通编辑器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorContainerOverlay.kt#L92)（共享卡片 Morph）与 [重叠预览](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt#L130)（抽离 `OverlapHostedCourseEditor`，730 → 578 行）。补充 `CourseEditorSessionsTest.hostSessionGuardsDuplicateCreateCopyAndIsolatesStaleCallbacks` 回归测试。

## 第二批　日周视图、多课表和个性化（`9cf2d65d`、`155a5bda`、`bb4e2fc7`）

- [x] 将 [日周装配 `HomeScreen.kt`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeScreen.kt#L57) 与 [共用天气 `HomeHeaderWeather.kt`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeHeaderWeather.kt#L39) 上移至 `feature/home`，使 `feature.home.day` ↔ `feature.home.week` 双向跨包导入全部清零（0）。清理 [网格动作](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekGridInteractionContracts.kt#L48)、`WeekScheduleEditCallbacks` 与 `HomeScreen` 中无下游读取的 `onUpdateSingleWeekCourse`、`onResolveCourseConflict`，移除 `WeekCourseLayout` 只写的 `draggingCourseId` 并将 `onDragStateChanged` 收窄为 `(dayIndex: Int?) -> Unit`。完整保留移动/缩放真实提交与冲突退回路径。
- [x] [课表选择器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L177)拆出独立的 `SchedulePickerRenameSession`、`SchedulePickerPagingSession`、`SchedulePickerPagerSync` 与 `SchedulePickerActionDialogs`（608 → 514 行），在 `SchedulePickerState` 统一 `startDeleteReveal` / `clearDeleteReveal` 消除 3 处重复复位。[快速设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L353)两套外观共用同一 `openDetailedSettings` 决定（同时消除 fallback 分支中 `currentWeek` 解析不一致），保留各自 `detailButtonAnchor` 注册与保存后跳转时序。
- [x] [个性化面板](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt#L197)从 `state: AppState` 收窄为 `config: ScheduleConfigEntity`（移除未用 `rowEntranceActive`），独立 `PersonalizeColorEditorState`（颜色弹窗草稿）与 `PersonalizeSliderTouchOwner`（滑杆触摸锁滚动），将 610 行嵌套 `PanelContent` 按设置组拆为壁纸、尺寸与字体、内容、颜色、材质 5 个聚焦分组（主函数 785 → 126 行），保持预览渐隐与连续拖动时序不变。

## 第三批　其他页面按证据收尾（`b5f8dc80`、`0867b6f6`、`e8db20ce`）

- [x] [今日助手](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L153)将 `state: AppState` 收窄为 `config: ScheduleConfigEntity`，将 6 个源卡片视觉参数收拢为 `DayAgentDialogSourceAppearance`（23 → 18 参），独立 `DayAgentDialogComposerBoundsState` 与 `DayAgentDialogMotionAndFocusEffects`。[导入面板](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L217)拆出 `AiEduImportMessageList`（沿用宿主传入的 `conversationContentBackdrop` producer）、`AiEduImportComposerDock` 与 `AiEduImportHostOverlays`（主函数 568 → 349 行），保留任务、键盘、历史转场与 backdrop 拓扑不变。
- [x] [AI 设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L95)将已保存列表读取（仅随 `providerListRevision` 触发 `savedSelectablePresets()`）与名称输入预览（纯内存 `applyCustomProviderNamePreview`）分离，补充 `AiSettingsModelSelectionTest` 验证列表预览。`testConnection` 增加请求编号和配置校验，原问题已通过回归。修改地址后立即点击的回归结果见[本轮复核](#ui-收尾复核)。
- [x] [Widget 设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L173)删除重复 `latestAppearance`，合并 `saveDefault`/`previewDefault` 本地更新路径并抽离 `WidgetPreviewCarousel`。[引导导入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingImportContentPage.kt#L79)修正 `refreshWarehouse` 中 `CancellationException` 被 `runCatching` 吞掉的问题，拆分常规输入与识别预览子段（575 → 391 行）。[作息编辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/PeriodSchemeEditorUi.kt#L246)核对确认全部 4 个退出入口（`onDismissRequest`、`exitCommitRequest`、`onCancel`、`onAction`）均已汇聚于单一 `requestExit()`，无重复决定，按证据保持不变。

## 底层问题阶段性调查（本阶段不改底层，保留风险等级）

| 问题 | 调用路径与根因 | 影响与当前状态 | 下一步建议与验证 |
| --- | --- | --- | --- |
| **P0 · AI 导入确认串用** | `AiManualImportController`（单文件/多文件/口令修复）构造 `AiEduImportProgress` 沿用默认空 `taskId = ""` → `AiImportSessionMachine.beginConfirmation()` 未分配唯一确认身份且覆写 `onConfirm` → `confirmWithPrompt(expectedTaskId = "", prompt)` 命中任意新待确认态。 | A 的迟到确认会改写 B 的提示词并消费 B 的回调，随后 B 正常确认被拒。新旧状态机均已复现；本轮未改状态机。 | 在 `beginConfirmation()` 分配唯一确认号或非空暂存 ID，确认/取消/切屏均校验归属；将已确认提示词快照直接传入回调，不再锁外读 `_progress.value`，并保持向运行期 UUID 交接。回归时顺序准备 A、B，要求 A 的旧确认被拒，B 的提示词不变，正常确认 B 只命中一次。 |
| **P1 · 快速设置保存失败无恢复** | `QuickScheduleSettingsSheets` 先置 `saving = true`（详情入口另置 `detailLaunching = true`）→ `saveQuickScheduleDraft()` 在 `allConfigs`/`active.config` 缺目标时静默 `return` → `ScheduleViewModel.saveConfigForSchedule()`（L242–251）无 `try/catch`，仅在事务成功后调用 `finish?.invoke()`。 | 静态检查发现，找不到目标时页面可能持续锁定，事务异常也缺少失败处理。尚未实机复现。 | 为快速设置保存引入明确结果枚举（成功 / 目标失效 / 失败原因），捕获非取消异常后解除 `saving` 与 `detailLaunching`、保留草稿并提示重试，仅成功后关闭或跳详情。 |
| **P1 · 快速设置保存范围过宽** | `saveQuickScheduleDraft()` 从快照拼装 `periods`（缺失时构造 `defaultPeriods`）并调用 `PeriodSchemeTransactions.saveConfigForSchedule()`（L556–580），事务内全量 `upsertConfig` 并调用 `syncActiveSchemeTimes()` 且强制校验节次索引集合相等。 | 若构造保存快照后有并发写入，可能出现节次结构冲突或以旧值覆盖其他设置。尚未复现实际覆盖。 | 新增字段级事务 `saveQuickScheduleFields` 在 `withTransaction` 内读取最新 `configDao.getConfig(scheduleId)`，仅更新快速设置负责的 7 个字段，不触碰节次与 `syncActiveSchemeTimes`，用内存 Room 模拟并发作息编辑验证。 |
| **待核实 · 导入预览草稿归属** | `ConfirmScheduleUi.kt:203–224` 分别订阅 `progress` 和 `previewDraft`，成功时读取草稿并清空 `ownedRevisionTaskId`。 | 若进度先更新，可能接收旧草稿或漏掉新草稿。尚未复现实际错位。 | 先用延迟发布验证时序，再判断是否改用聚合 `sessionState` 并核对任务与检查点。 |

## 上轮验证记录

- 独立复核 `be4e7530` 时，`py -3 -B scripts/check_architecture.py` 检查 908 个生产文件，0 违规依赖、0 循环边。`py -3 -B -m unittest discover -s scripts/tests` 通过 27 项。脚本本身未解析 `--self-test`。
- `:app:compileGithubReleaseKotlin` 返回 `UP-TO-DATE`。重新运行 `:app:testGithubDebugUnitTest`，原清单去重后 23 类，另加 `HomeScheduleVisualTest`、`PeriodSchemeEditorSaveTest`、`AiImportSessionMachineTest`，共 26 类 149 项，0 跳过、0 失败、0 错误。
- 另做的两个离线实验未计入 149 项。除上方的连接测试外，`be4e7530` 的 Debug 和 Release 状态机均再次复现 AI 导入确认串用。两次待确认均为空 ID 时，A 的旧事件改写 B 的提示词并触发 B 回调，随后 B 正常确认被拒。显式使用不同 ID 时顺序正确。实验仅计回调，未发送文件或写库。

### 原实施记录

- 据原记录，7 个生产代码提交（`af115dce` → `0867b6f6`）逐阶段通过 `:app:compileGithubReleaseKotlin`。本次独立复核仅验证最终版本。
- **定向回归**：原记录分 3 批列出 25 个测试类，去重后为 23 个，均通过（Batch 1：`CourseEditorSessionsTest`、`CourseEditorDataSafetyTest`、`HomeCourseEditingTest`、`ScheduleOverlapMotionTest`、`QuickScheduleDraftTest`、`QuickScheduleSheetLifecycleTest`；Batch 2：`WeekDragPagingTest`、`WeekEditCompositionTest`、`WeekEditHandoffTest`、`PersonalizationLiveStateTest`、`HomePersonalizationGeometryTest`、`QuickScheduleDraftTest`、`QuickScheduleSheetLifecycleTest`、`HomeSwitchCompositionTest`；Batch 3 + 回归：`AiSettingsModelSelectionTest`、`AiAutoUploadSettingUiTest`、`AiImportConversationPreviewUiTest`、`AiEduWorkspaceThreadTest`、`AiEduImportProgressSessionTest`、`DayAgentImageAndRecallTest`、`DayAgentProgressTest`、`HomeAssistantPullTest`、`WidgetCustomizationLogicTest`、`ArchitectureReviewRegressionTest`、`RuntimeOverheadRegressionTest`）。
- **未执行项**：未构建或安装 Release APK，未做真机视觉逐帧对照、真实教务登录或真实 AI 接口请求，最终视觉与交互验收仍由用户执行。
