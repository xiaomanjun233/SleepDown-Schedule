# SleepDown 在 Neon 重构后的风险与下一步

2026-12-18 · 本地 `codex/sleepdown-stability` · `5b3d6f95` → `c271f183`，共 7 个提交。沿用[上次盘点](2026-12-17-refactor-assessment.md)和[复查表](2026-12-17-refactor-inventory.md)的口径。

**当前先处理 UI 过度耦合，复杂底层问题先记录和了解。** 实施顺序见[UI 解耦清单与底层问题记录](2026-12-18-ui-decoupling.md)。本报告保留风险评级和复现方法。

这轮最有价值的工作是两种设置宿主可以共用一份页面分发，周课卡手势有了明确入口，导入状态机也只剩一个聚合发布点。最费力的维护工作仍集中在跨页面交接。一次确认对应哪份材料、保存失败后谁恢复交互、动画结束前谁持有草稿，仍需要横跨多个文件才能判断。

## 两条待跟进的用户数据路径

### P0　旧确认能触发新材料的发送回调，状态机层已复现

[单文件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L221)、[多文件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L299)和[口令修复](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L402)都使用 [`taskId` 的默认空字符串](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduImportProgressSession.kt#L17)。[`beginConfirmation`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L215) 会替换旧回调。[`confirmWithPrompt`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L246) 只核对是否等待确认以及任务 ID 是否相等。正式运行任务的 [UUID 在确认后才创建](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportTaskManager.kt#L493)。

用两个不同标题 A、B 依次进入待确认态，先提交 A 保存下来的旧事件，随后正常确认 B。各回调只记录命中次数。单独编译 `5b3d6f95` 的状态机并复用当前依赖，再对 `c271f183` 的 Debug 和 Release 类运行相同实验。三者结果一致。

| 输入 | A 的迟到确认 | 此时 B 的提示词与回调 | 随后正常确认 B |
| --- | --- | --- | --- |
| 两次均沿用默认空 ID | 接受 | 提示词改为 A 的内容，B 回调执行一次 | 拒绝，回调已被消耗 |
| 显式分配不同 ID | 拒绝 | 提示词不变，回调未执行 | 接受，B 回调执行一次 |

这是本轮之前就存在的缺陷。实验没有发起网络请求或写入课表，也未在真机上测出触发频率。[现有用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/ArchitectureReviewRegressionTest.kt#L140)保护了任务启动后重放和同一次确认双击，缺少两次待确认互相替换的情况。

可直接加入 `ArchitectureReviewRegressionTest` 的最小回归用例。下列断言描述修复目标，当前版本会在第一条 `assertFalse` 失败。

```kotlin
@Test
fun replacedConfirmationCannotConsumeNewMaterials() {
    val machine = AiImportSessionMachine()
    val calls = mutableListOf<String>()
    fun prepare(title: String): AiEduImportProgress {
        machine.beginConfirmation(
            AiEduImportProgress(attachmentTitle = title),
            onConfirm = { calls.add(title) }
        )
        return requireNotNull(machine.state.value.progress)
    }
    val a = prepare("A")
    val b = prepare("B")
    assertFalse(machine.confirmWithPrompt(a.taskId, "A-prompt"))
    assertEquals(b, machine.state.value.progress)
    assertTrue(calls.isEmpty())
    assertTrue(machine.confirmWithPrompt(b.taskId, "B-prompt"))
    assertEquals(listOf("B"), calls)
}
```

**修复范围**　让每次待确认拥有可区分的身份，优先在状态机入口统一生成。若采用独立的确认编号，同步调整上面的事件参数。[发送按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressActions.kt#L246)、[返回和取消](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L401)都应核对归属。三个回调使用本次已确认的输入快照，避免锁外重新读取全局 `progress.value`。确认被拒绝时保留用户输入。注意[当前进度页按任务 ID 过滤](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L243)，正常确认后要交接给实际执行的 UUID，不能把页面永远绑定到准备阶段。保留导入历史、预览核对、最终写库的既有流程。

### P1　快速设置只有成功回调，缺少失败恢复路径

[快速设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L213)先设 `saving = true`，期间按钮和关闭手势不可用。[首页宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L96)找不到目标配置会直接返回，不调用完成回调。[ViewModel](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/state/ScheduleViewModel.kt#L242)也只在写入成功后通知页面。[事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/PeriodSchemeTransactions.kt#L556)会校验节次结构并同步作息。快速设置只改学期或显示选项，却需要由 UI 一并提交节次，缺失时还会构造默认节次。

这是静态确认的控制流缺口。尚未复现真实设备卡住或作息被覆盖。建议分两步验证与修复。

1. 让保存明确返回成功、目标失效或失败。失败时解除 `saving` 和 `detailLaunching`，保留草稿并允许重试或退出。仅成功后打开详情。覆盖目标被删除、写入异常、重复点击和详情返回，沿用当前“取消”“完成”和手势关闭的保存语义。
2. 用内存库模拟打开面板后另一处修改作息或调休，再保存面板。将快速设置限制在本面板负责的字段，事务中按目标课表读取最新值。验证作息时间、其他课表和并行更新不被旧快照改写。保留完整作息编辑入口的原校验。

## 规模与耦合的实际变化

| 同一统计口径 | 正式版 `78438e5d` | Neon 前 `5b3d6f95` | Neon 后 `c271f183` |
| --- | ---: | ---: | ---: |
| app 主包文件 / 物理行 | 696 / 156,705 | 875 / 161,288 | 888 / 162,855 |
| ≥500 / ≥800 / ≥1,000 行文件 | 83 / 34 / 25 | 71 / 16 / 2 | 70 / 12 / 2 |
| 最长外层函数 | 4,008 | 843 | 817 |
| ≥300 / ≥500 行外层函数 | 45 / 19 | 43 / 18 | 42 / 13 |
| ≥300 行函数覆盖行数及占比 | 26,427 / 16.9% | 21,130 / 13.1% | 18,636 / 11.4% |
| ≥20 / ≥30 个显式参数的具名函数 | 18 / 5 | 18 / 5 | 13 / 2 |
| 三项筛选去重后的待复查文件 | 95 | 91 | 91 |

本轮改了 44 个生产文件、5 个测试文件。10 个目标入口合计 **6,772 → 4,177 行，下降 38.3%**。同期主包净增 1,567 行，≥300 行函数覆盖范围缩小 11.8%。复查表数量不变的原因是 `WeekDayColumn`、`SettingsScreen` 退出，`DayAgentDialogPresentationState`、`EduBrowserWebViewSetup` 进入。前者文件刚好 500 行，后者包含从局部函数提到文件顶层的 318 行 `configureEduWebView`。

三模块及渠道合计 907 个生产文件、164,088 行。架构检查的违规依赖和循环边均为 0。按顶层功能去重仍有 44 条跨功能有向关系，引用方从 131 个文件增至 137 个。按更细的完整包名看，同层或同一功能内部相互具名导入的包对从 22 降至 21。相同文本片段由 16 段、13 对文件降至 13 段、11 对文件。代码边界和重复项均有改善，不能据此推断帧率或内存变化。

## 五条链路逐项复核

| 链路 | 已经解决 | 剩余问题与判断 |
| --- | --- | --- |
| 首页 | 删除预览和外部请求分别独立，根函数直接的 `LaunchedEffect` 从 12 处降至 2 处。模态确认通过回调提交。周包对日包的具名导入降为 0。 | [首页根函数](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L205) **819 → 817**，整文件 1,029 → 1,021。附件的 1,025 行起点与这两种口径均不符。正式版后涉及 app 主源码的 134 次非合并提交中，该路径出现 38 次。[日包的 HomeScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/HomeScreen.kt#L48)仍装配周页，日期栏仍引用周天气。 |
| AI 导入与教务 | 聚合状态同步 24 处归为 1 处，手动导入 683 → 329，进度面板 710 → 568，浏览器 772 → 485。窗口截图和 DOM 辅助脚本已复用。 | [状态机](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L36)仍维护聚合流和 5 条可写分项流。[预览页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L203)分别订阅进度和草稿，下一步按同一快照判定归属。只读单项的订阅可保留。[WebView 宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBrowserWebViewSetup.kt#L42)有 22 个构造字段，先验窗口替换与释放。 |
| 今日助手 | [对话框](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L122) 843 → 609，手势、几何、进退场和前后台交接有独立实现。 | 入口仍有 23 个参数，同时控制键盘、消息、材质和滚动。[展示状态](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentDialogPresentationState.kt#L278)负责关闭后执行动作。先验发送中收起、切日期和后台返回，避免再拆同一组动画。 |
| 周视图 | 周页 669 → 375 行，列布局 420 → 389，课卡 681 → 388。列、单日列、课卡显式参数分别由 38 / 46 / 43 减到 15 / 9 / 14。手势和绘制已分开。 | [网格动作](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekGridInteractionContracts.kt#L48)中的 `onUpdateSingleWeekCourse`、`onResolveCourseConflict` 被构造后无下游读取。真正提交在[移动与缩放收尾](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleScreen.kt#L386)。清理透传时保留实际回调与冲突退回。 |
| 设置 | [共用分发](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsPageDispatcher.kt#L101)覆盖 24 个枚举分支，两宿主保留调休、反馈和特殊课差异。AI 设置入口 721 → 189，直接 Store 调用清零。 | `onCreate` 454 → 28，但 [`SettingsDetailHostContent`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L198)还承担 252 行装配。自定义名称成为[列表缓存键](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L93)，每次变更都会重新[读取服务商列表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsController.kt#L70)。建议将已存列表与名称预览分开，并测量读取次数。 |

### 首页下一步可以具体删掉哪些依赖

[三组弹层参数](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L94)分别有 32、36、21 个构造字段，前两组有 24 个同名字段，仍持有整个 `ScheduleViewModel`。上次盘点中前两组实际使用的字段数已是 32、36。此次明确了每组能访问的字段，但这两组实际要协调的内容仍然一样多。[根函数第 653–747 行](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L653)用于组装三组参数。

- `HomePopupScope` 经 `HomeQuickSettingsHost` 读取当前课表和保存指定课表。完成快速设置修复后，改传目标数据和保存操作。
- `HomeMenuEditorsScope` 用于保存个性化，并将 ViewModel 传给[课程编辑器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/course/HomeCourseEditors.kt#L76)做新增、复制。改为按操作传回调，保留课表 ID、原编辑会话和失败处理。
- 渲染顺序继续由根层负责。动手前后记录同一场景的弹层重组和两种材质截图。三组参数目前是每次执行时新建的普通类，是否产生额外重组需要实测。

## 复核时的风险排序（当前实施顺序见页首）

每批保留可编译、可单独验证的提交。前两批各自独立处理，后续按改动频率和验证结果推进。

| 顺序 | 工作范围 | 验收条件 |
| --- | --- | --- |
| 1 · P0 | 导入确认身份、取消、锁外回调快照 | A→B、旧事件、重复点击、取消重开和正常跳转都覆盖。旧操作不触发新材料回调，正确确认恰好触发一次。 |
| 2 · P1 | 快速设置失败恢复，再验证字段级写入 | 目标已删除或保存失败后可操作、可重试，失败不跳详情。内存库验证其他课表、节次时间和并行修改保持正确。 |
| 3 · P1 | 首页弹层、课程编辑与重叠预览 | 前两组弹层不再直接依赖 ViewModel。沿用[编辑器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorContainerOverlay.kt#L281)和[重叠预览](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt#L455)各自的动画和返回路径。新增、复制、编辑、删除失败及切表均只更新所属会话。 |
| 4 · P2 | 清掉周视图无消费者的动作，收紧设置页异步结果与读取范围 | 通过跨周拖动、缩放互斥、冲突退回和保存交接。编辑同一服务商的地址、模型或密钥后，旧连接测试结果不得被误认为新配置的结果。 |
| 5 · 按需求 | 个性化、课表选择、作息编辑、引导和 Widget | [个性化面板](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt#L227)内的 610 行 `PanelContent` 可按设置组拆，滑杆手势归属保持不变。课表选择器先分开重命名与删除会话。其余随功能迭代处理。 |

**建议暂缓**　仅为缩短文件拆分 1,361 行 Room 迁移、重写备份映射、继续切分两个 JVM 模块、改动凝光或玻璃的采样与 Morph 时序。剩余 13 个 ≥500 行外层函数均为 Compose 代码，其中引导插图、课程玻璃材质与锚点动画需要结合实际变更成本判断。

## 剩余 13 个长函数怎么处理

下表列出全部 ≥500 行的外层函数。快速设置会话只有 365 行，却比表内多数函数更值得优先处理，因为它直接影响写入及失败恢复。

| 处理时机 | 入口与行数 | 拆分边界 |
| --- | --- | --- |
| 首页编辑链路 | `CourseScheduleAppUi` 817、`CourseOverlapOverlay` 730、`CourseEditorContainerOverlayHost` 708 | 分离保存决定和会话结束条件，保留共享背景录制、动画和源卡片交接。 |
| 消息与导入 | `DayAgentConversationDialog` 609、`AiEduImportConversationPane` 568、[`EduBrowserDock`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBrowserDock.kt#L133) 553 | 先明确确认、撤回、切换任务和窗口关闭的归属，再根据问题拆输入栏与工具区。 |
| 设置面板迭代 | `PersonalizePanel` 785、[`SchedulePickerOverlay`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L105) 608 | 复用已有会话状态，把编辑操作从布局中提取出来。 |
| 引导与更新迭代 | [`SchematicVisualModePhonePreview`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingStylePhonePreview.kt#L30) 613、[`VersionWelcomeScreen`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt#L115) 590、[`OnboardingImportContentPage`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingImportContentPage.kt#L78) 575 | 优先检查重复导入请求与返回行为，静态插图按实际修改需求整理。 |
| 有视觉或性能证据时 | [`HomeAnchoredMorphOverlayHost`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L94) 595、[`CourseGlassCard`](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt#L184) 554 | 对照同场景的采样、帧时间和双外观截图，再决定是否改动。 |

## 证据与限制

- 本次重新读取三个 Git 快照，以 Kotlin 2.3.10 PSI 从 `fun` 至声明末行计数，外层函数排除嵌套具名函数，参数只计显式值参数。主包路径为 `app/src/main/java/com/xiaomanjun/sleepdownschedule/`。复查文件取文件 ≥500 行、外层函数 ≥300 行或任一具名函数 ≥20 参数的并集。重复片段按[原规则](2026-12-17-refactor-inventory.md#重复片段)重算。行数用于定位，不能量化故障概率。
- 架构边界检查及 27 项检查器自测通过。离线 Gradle 核对 `:app:compileGithubReleaseKotlin`、`:agent-runtime:test`、`:schedule-domain:test` 成功，三个任务均为 `UP-TO-DATE`。`:app:testGithubDebugUnitTest` 重新执行 14 类 97 项，失败、错误、跳过均为 0。上文独立复现实验另计。
- 本次定向测试覆盖 `ArchitectureReviewRegressionTest`、`AiImportSessionMachineTest`、`AiImportCheckpointTest`、`AiEduWorkspaceThreadTest`、`QuickScheduleDraftTest`、`QuickScheduleSheetLifecycleTest`、`TabletSettingsExitStateTest`、`HomeCourseEditingTest`、`CourseEditorDataSafetyTest`、`CourseEditorSessionsTest`、`ScheduleOverlapMotionTest`、`WeekDragPagingTest`、`WeekEditCompositionTest` 和 `WeekEditHandoffTest`。
- Neon 的 5 个测试文件变更为导入或调用适配，未新增测试用例。最后的 `c271f183` 跨 15 个文件补齐编译和测试引用。现有 7 个提交可以追溯，未验证逐个独立回退后的构建。后续同批修完编译、测试引用再提交。
- 本次仅评估并更新文档。未改生产或测试源码，未做全量应用回归、真机视觉与性能对照、真实教务登录、真实 AI 调用、打包安装或远端操作。
