# UI 细节、业务耦合与退役代码排查

后续已按追加要求完成清理，现行实现和验证结果见[修复记录](2026-12-19-ui-residue-repair.md)。下文保留修改前的证据。
2026-12-19 · `codex/sleepdown-stability` · `be4e7530` 加审计时已有的本地修改。只调查问题。以下源码链接指向这个工作树，行号随日后修改可能移动。

**最值得先看的是确认和操作指向了谁。** 导入确认、历史记录和课表翻页中，界面展示的对象与回调实际操作的对象可能不一致。另有一项已退役的玻璃参数仍可经 AI 写库，足以让整份备份无法编码。多课表则有三套界面，外观相近的两套轮播中，Gemini 指出的旧版没有查到常规启动入口。

## 结论速查

沿用[前轮复核](2026-12-18-post-neon-review.md)对导入确认的 P0 标记。P0 指用户确认可能被另一项任务消费，P1 指持久数据、备份或操作目标受到影响，P2 指局部交互、无障碍或状态显示错误。级别反映影响，触发概率未经统计。下表只列有离线实验支持的发现。后文另列静态风险、退役路径和设计约定。

| 编号 | 触发条件 | 实际观察 | 证据边界 |
| --- | --- | --- | --- |
| [P0 · A1](#a1) | 待确认任务 A 被 B 替换，旧操作迟到 | A 的提示词进入 B，B 的确认回调被执行。无参操作也能取消新任务或清空可用操作 | 真实状态机，记录回调目标 |
| [P1 · A2](#a2) | 已存在任务 B 的历史，预览挂载草稿 A，进度仍是 B | 原历史 ID 保留，课程标题变 A，任务上下文仍是 B | Compose 与历史存储 |
| [P1 · A3](#a3) | AI 将已停用的首页采样倍数设成 1.5 或 0.25 | 执行器返回已验证，随后备份编码失败 | 内存 Room 到备份编码器 |
| [P1 · A4](#a4) | 快速设置组装提交参数后，另一笔修改先写入 | 仅改周末显示也能撤销新作息和另一显示项，并生成作息副本 | 可控事务交错 |
| [P1 · A5](#a5) | AI 关闭提醒后，直接删除正在使用的课表 | 接替的课表重新启用提醒。普通切换则保持关闭 | 执行器与数据库，未发系统通知 |
| [P1 · U1](#u1) | 点击旁边课表卡片后立刻操作 | 标题仍是 A，设置、应用收到 B，分享格式选择也返回 B | 选择器回调，未发文件 |
| [P2 · U2](#u2) | 360 dp 竖屏显示 20 个汉字的课表名 | “应用”按钮的语义边界宽高都为零。卡片没有长按语义 | Compose 布局和语义树 |
| [P2 · U3](#u3) | 点击液态首页菜单某一行的顶部，或开启模式切换行 | 命中上一行或无响应。带模式行时整个面板没有可用的点击语义 | 面板点按与语义树 |
| [P2 · U4](#u4) | 小组件生成实例后在设置里恢复默认 | 默认行无图，实例行仍有图且启用，开关与桌面取数相互矛盾 | 仓库实证，设置和渲染静态追踪 |

后续可直接查阅 [Gemini 逐项核对](#gemini)、[多课表的三套入口](#routes)、[退场与耦合清单](#residue)和 [45 个函数的参数复查表](2026-12-19-ui-residue-inventory.md)。表中编号是发现组数，多个表象可能来自同一处代码。

## 数据和任务归属

<a id="a1"></a>
### A1 · 新任务能消费旧确认、取消和次操作

[前轮](2026-12-18-post-neon-review.md)已发现空 ID 的提示词确认串用。本轮对照了携带不同 ID 的入口和不带 ID 的入口。[进度对象](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduImportProgressSession.kt#L17)的 `taskId` 默认是空字符串。手动导入的[准备入口一](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L221)、[入口二](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L299)和[入口三](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportController.kt#L402)没有分配本次待确认的身份。回调在 236、318、421 行再读全局进度。

[开始确认](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L215)会替换整组回调。[带提示词的确认](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L246)检查任务 ID，其他[确认、次操作、屏幕模式及取消](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L534)直接读取当前回调。[消费操作](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L608)在没有匹配回调时也清空整组。

| 在同一状态机上按顺序执行 | 观察 |
| --- | --- |
| A、B 依次进入待确认，ID 均为空。用 A 的 ID 和提示词调用 `confirmWithPrompt` | 返回 `true`，当前提示词变 A，执行 B 的回调 |
| 把两者 ID 改成 1、2，再提交 1 | 返回 `false`，说明这一路有身份可区分时会拒绝 |
| 在后一组状态调用无参 `confirm()`，另开 C、D 后调用 `cancel()` | 分别执行 B 的确认、D 的取消。事件本身无法指明目标 |
| 仅提供主确认，再调用 `secondaryConfirm()`，之后带正确 ID 确认 | 仍显示等待确认，合法确认返回 `false`，主回调已丢失 |

生产 UI 的[按钮组](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiImportConfirmation.kt#L101)、[发送](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressActions.kt#L246)、[返回](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L189)和[取消](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L401)共用该会话。屏幕模式共用消费逻辑，未单测。实验截止于回调，没有提交附件、调用模型或写入真实课程。

<a id="a2"></a>
### A2 · 本地预览草稿和全局进度可以写进同一条历史

[AI 预览挂载](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L106)用局部 `previewDraft` 配上当下的全局 `progress.value` 写历史。[记录匹配](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportHistory.kt#L51)按进度里的任务 ID 或检查点沿袭关系查找历史，[更新逻辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportHistory.kt#L238)保留原记录 ID，替换标题、内容和上下文。[草稿选择](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportHistory.kt#L367)找不到可恢复的选中检查点时采用传入草稿。

1. 创建两份各含一门课的合成 AI 草稿 A、B。先保存 B，进度为已结束的任务 B，无检查点。
2. 将当前进度设成 B，在 Compose 挂载 `ConfirmScheduleScreen(draft = A)`，不点击提交。
3. 重新读取历史，仍只有原 ID 的一条记录。标题从“SyntheticB 等 1 门课”变成“SyntheticA 等 1 门课”，上下文仍是 B。直接调用存储层得到相同结果。负载按同一份选中草稿重建。

已复现的是**两份输入不匹配时写错历史**。[最终导入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeImportSubmission.kt#L35)在[保存失败](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeImportSubmission.kt#L57)时能回到[预览页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L490)，常规[打开历史详情](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/history/AiImportHistoryDetailUi.kt#L122)走进度页。没有在完整导航中复现 A、B 自然交错，也没有观察到正式课表被覆盖。另有[进度和草稿分别订阅](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L203)、[过程展示](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L273)、[追问基准](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L332)混用当前会话的静态风险。修订回调有任务 ID 检查，不能把所有路径等同处理。

<a id="a3"></a>
### A3 · 兼容字段仍可通过 AI 写入，导致整份备份被拒绝

[模型注释](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/model/ScheduleModels.kt#L31)说明首页采样固定全质量，`homeChromeSamplingScale` 是 schema 35 兼容字段。当前未查到渲染消费。[AI 可配置项](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L72)仍公开 `HOME_CHROME_SAMPLING_SCALE`，能[读取](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L191)、[接收 0 到 2](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L235)并[写入配置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L358)。[提交](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutor.kt#L205)后[验证](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutor.kt#L271)检查的是配置回读。[切表同步](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleConfigMapping.kt#L45)还会复制这个值。

使用同一内存库，依次执行 `AgentSettingRegistry.normalize → AgentSettingPlanExecutor.execute → BackupExportService.export → BackupCodec.encode`。

| 倍率 | AI 执行结果 | 备份 |
| --- | --- | --- |
| 1.0 初始值 | 尚未写入 | 成功 |
| 1.5 | 成功，已验证 | 失败，首页玻璃采样分辨率非法 |
| 1.0 | 成功，已验证 | 成功 |
| 0.25 | 成功，已验证 | 同一校验失败 |

[备份导出](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupExport.kt#L316)携带该字段，[编码准备](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupCodec.kt#L60)会对整份内容执行[0.5 到 1 的校验](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupContentValidation.kt#L343)。[文档导出](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupDocumentExport.kt#L10)、[自动 WebDAV](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavAutomation.kt#L150)和[手动 WebDAV](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt#L128)共享备份编码链，未向外部写入或上传。此次没有发现既有备份损坏。数据库字段、迁移和历史备份格式仍有兼容用途。

相邻的 `HOME_CHROME_BLUR_SCALE` 仍有[画面消费者](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleHeaders.kt#L600)。[模型上限 8](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/model/ScheduleModels.kt#L28)、[设置滑杆上限 4](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/VisualEffectsSettingsScreen.kt#L75)、[AI 上限 2](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L71)三者不同，属于可设置范围差异，不能用采样字段的结论推断模糊功能退役。

<a id="a4"></a>
### A4 · 快速设置会带着旧节次覆盖较新的作息

[快速设置提交](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L51)读取界面快照，组装整份配置和节次，拿不到节次还会填默认值。[异步写入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/state/ScheduleViewModel.kt#L242)把两者交给[完整配置事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/PeriodSchemeTransactions.kt#L556)。它会校验时间合法性及节次编号一致性，但同一编号的旧时间仍可写入，差异还会触发[作息副本](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/PeriodSchemeTransactions.kt#L676)。[草稿合并](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L78)覆盖不到提交参数已经组装、事务尚未执行的窗口。

用内存 Room 控制两个写入的先后。先截获真实 `saveQuickScheduleDraft` 的提交参数，只改“隐藏空周末”。让另一笔保存先完成，再把截获的参数交给同一个 `saveConfigForSchedule`。

| 观察点 | 第 1 节开始 | 显示非本周课程 | 隐藏空周末 | 当前作息 ID |
| --- | --- | --- | --- | --- |
| 组装快速设置参数时 | 08:00 | 关 | 关 | 1 |
| 另一笔保存完成后 | 08:02 | 开 | 关 | 2 |
| 快速设置落库后 | 08:00 | 关 | 开 | 3 |

最后一步作息总数从 2 变成 3。这里复现了[前轮记录](2026-12-18-post-neon-review.md)担心的旧值回写，不要求首次打开面板就已过时。没有测定真机交错概率。

**同一面板还有两个独立现象。**

- [“取消”“完成”和请求关闭](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L213)都执行 `saveAndDismiss`。实测把总周数从 20 改为 18，点击“取消”确实触发一次保存，参数是 18。此前交接保留了此保存语义，“取消”这个标签容易让人以为会放弃修改。[进入详细设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L353)也依赖保存完成回调。
- 合成一个不存在的目标 ID 999，提交函数直接返回，保存与结束回调均未触发。独立的 Compose 实验里，保存端不调用完成回调时页面停在“保存中”，关闭被禁用。数据库异常路径同样只见成功回调。没有强制制造真实设备的数据库故障。

<a id="a5"></a>
### A5 · AI 验证通过的全局提醒设置会随删除当前课表而回退

创建 A、B 两张提醒均开启的课表。对活动的 A 执行 `NOTIFICATIONS_ENABLED=false`，执行器报告成功、已验证。读数据库，A 为关，B 仍为开。在两份相同初态的内存库各走一步。

| 操作 | 当前课表 | 当前提醒配置 |
| --- | --- | --- |
| 普通切到 B | B | 关 |
| 直接删 A，自动选中 B | B | 开 |

[常规全局保存](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleSettingsTransactions.kt#L122)逐张写。[AI 计划事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/AgentPlanTransactions.kt#L30)写目标表，[提交后的全局回调](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutor.kt#L296)在[装配处](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/state/ScheduleViewModel.kt#L130)只清理被覆盖的待存字段。普通[激活](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleProfileTransactions.kt#L87)会从原表[继承提醒](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleConfigMapping.kt#L58)，[删除活动表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleProfileTransactions.kt#L104)只修改活动标记。[首页删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L212)和[助手删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentScheduleActions.kt#L104)共用[删除操作](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/ScheduleActions.kt#L60)。实证限于配置值，未验证通知实际投递。其他全局项有相同结构，未逐项实验。

## 界面和操作

<a id="u1"></a>
### U1 · 课表轮播时标题与操作指向不同课表

[动作目标](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L198)来自 `selectedScheduleId`，[标题和视觉配置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L242)跟 `currentPage`。[点击侧卡](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L530)先通知选中，再[启动 520 ms 滚动](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L736)。[投光](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L263)等待翻页稳定，应用、设置、分享的可用条件未做同等约束。

在 360 × 800 dp 的竖屏 Compose 环境，以 A、B 两张表和已展开的选择器开始。点击右侧卡片 (340, 375)，将测试时钟推进 48 ms。使用记录参数的回调，操作不关闭页面。

- 标题只有 A，选中 ID 已是 2（B）。[应用](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L430)和[课表设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L610)均回传 B。实际首页[应用入口](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L184)重新从选择器状态决定退出目标。
- 在同一动画时点打开[分享](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L600)，推进 800 ms 后点“分享 JSON 文件”，结果为 B。[弹层](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L708)只保存是否显示，提交时再取当前 ID。[组装分享内容](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L195)遇到缺项会补名称、默认配置和默认节次，课程过滤也可能为空。实测没有发送文件，未证明用户实际分享过错误课表。
- [桌面组件的选中类型](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L147)取 `settledPage`，[卡片动画](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L487)取 `currentPage`，[添加和编辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L278)按选中类型操作。这里是同类静态风险，未在组件页复现。

<a id="u2"></a>
### U2 · 合法长度的课表名可以挤掉“应用”，卡片删除缺少长按语义

同一 360 × 800 dp 竖屏，默认字号。短名 A 时“应用”节点横向范围为 256 至 342，宽 86。把名称换成“我的课程表”重复四次，共 20 个汉字，节点仍存在，边界变为 0 × 0。[标题行](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L392)让两个间隔分配剩余空间，标题自身没有限宽、单行或省略约束，后测量的[右按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L846)拿不到宽度。

20 个汉字在现有入口允许的长度内。[首页改名](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L119)允许 24 个字符，[AI 改名](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingRegistry.kt#L223)允许 30 个字符，[列表页对话框](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerScreen.kt#L199)向[公共名称输入框](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/ControlDialogs.kt#L258)传入空长度限制。另有[卡片手势](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L129)通过长按显示[删除入口](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L176)，双卡场景 Compose 语义树查到的 `OnLongClick` 数量为 0。触摸能长按，使用辅助操作无法依赖这一手势语义。

<a id="u3"></a>
### U3 · 液态菜单行顶部点到上一项，带模式切换时普通操作也失去点击语义

**触摸坐标。** [指针输入挂在内边距之后](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L254)，普通菜单的[命中判断](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L127)和[抬手逻辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L179)又减一次[顶部 6 dp](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeMorphGeometry.kt#L69)。[行索引](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeMorphGeometry.kt#L123)按 40 dp 分段。真实面板 194 × 176 dp，无模式行，四项，测试点横向固定在 95。下表的纵坐标已扣除面板外侧 6 dp。

| 内容区纵坐标 | 视觉位置 | 命中回调 |
| --- | --- | --- |
| 2 | 第一行内 2 dp | 无 |
| 7 | 第一行内 7 dp | 第一项 |
| 41、43 | 第二行内 1、3 dp | 第一项 |
| 46 | 第二行内 6 dp | 第二项 |

[从外部锚点拖入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L380)用整框坐标。紧凑快捷操作又有单独分支，不能将这组偏移套到所有菜单。

**无障碍。** [日周按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L204)清空语义，同时只有原生列表激活才启用自身点击。[普通操作行](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L313)仅在没有模式行时附加语义，[行内容](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/HomeMenuItem.kt#L37)本身没有点击动作。

| 面板状态 | 语义树观察 |
| --- | --- |
| 四项，无模式切换 | 4 个可用点击 |
| 五项，有模式切换 | “日视图”文本节点为 0，仅有 2 个禁用点击，可用点击为 0。“课程管理”有文字但无操作 |

生产条件见[导航选择](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L402)、[模式开关](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuLayers.kt#L71)、[菜单入口](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L168)和[大屏阈值](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/layout/HomeAdaptiveMetrics.kt#L279)。带模式行的问题主要影响宽度至少 600 dp、非横屏的液态菜单。[凝光菜单](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/GlowMenus.kt#L63)另走一条路径。本次测了语义树，未运行真机 TalkBack。

<a id="u4"></a>
### U4 · 组件恢复默认后，旧实例仍会让背景开关显示为开启

在内存库给大型课程组件默认行设置启用和合成图片 URI，对实例 73 执行 `reconcile`，再重置默认行。结果共 2 行，默认行无图，实例仍持有 URI 且启用。按设置页条件求值，`anyImage`、`anyEnabled` 都为真。没有读取真实图片。

- [读取缺失实例](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/WidgetAppearanceRepository.kt#L51)会复制默认配置。[同步桌面 ID](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/WidgetAppearanceRepository.kt#L100)会走复制逻辑，[恢复](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/WidgetAppearanceRepository.kt#L80)只重置指定行。
- [设置页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L217)的背景开关查询该类型所有行，[滑杆](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L345)与[恢复默认](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L380)只认默认行。[开关文案](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L329)还承诺保留各自图片和取景。
- [生成桌面内容](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/WidgetUpdates.kt#L139)虽然遍历每个 ID，却每次读默认行。[文件清理](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/WidgetAppearanceRepository.kt#L131)和[备份收集](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupExportService.kt#L51)仍检查实例行，旧背景可继续被引用。没有做 Launcher 目视验证，也没有实际导出图片。

<a id="routes"></a>
## 多课表的三套入口

搜 `ScheduleManagerScreen` 时会碰到两个同名重载。首页使用的选择器又是另一套。按参数、启动方和消费方拆开后，范围如下。

| 路径 | 当前可达性 | 关键差异 |
| --- | --- | --- |
| 首页 → [首页宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeScheduleOverlays.kt#L176) → [选择器轮播](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L198) | 现役 | 预览、应用、重命名、分享、快速设置、删除都在首页上下文完成。U1、U2 在这里复现 |
| AI 打开 `SCHEDULE_MANAGER` → [允许的页面](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingValidation.kt#L35) → [打开设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeAgentActions.kt#L37) → [映射](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppNavigation.kt#L38) → [设置分发](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsPageDispatcher.kt#L202) → [列表页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerScreen.kt#L49) | 有生产入口 | 有新建、切换、改名和删除操作，名称输入限制和首页不同。单看首页引用会漏掉这条路径 |
| [Manifest](../../app/src/main/AndroidManifest.xml#L237) → [独立 Activity](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ScheduleManagerActivity.kt#L5) → [宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L92) → [旧轮播](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L137) | 已注册且不导出，未找到生产代码主动启动方 | Gemini 的浅色按钮及 108 dp 下边距在此。唯一[调用](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L105)没有传可选的 `activeSnapshot`。仍带独立转场和进入详情的快照协议 |

旧轮播还写入[入口快照标记](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L114)，选择[独立转场](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/TransitionRoute.kt#L25)。详情页依然[解析标记](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L170)，在[组合期间同步解码文件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L268)，再[显示并淡出](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L432)。未找到其他写入方。登记过的 Activity、路由 ID、Intent 字段和旧任务恢复有兼容性含义，不能仅凭调用数推断可直接移除。

### 选择器的缓存、等待和失败处理

| 编号 | 证据 | 问题与边界 |
| --- | --- | --- |
| S1 | 状态实验 + 源码 | 有课表 B 的名称但移除它的配置与节次，[forSchedule](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerState.kt#L86) 仍返回 `loaded=true` 和 12 节默认时间。[快速设置初值](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L280)和分享也会补默认数据。[首页预览](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L251)会直接消费这份状态。已证实未就绪和真实默认配置难以区分，未证实默认数据已写入用户库 |
| S2 | 状态实验 + 源码 | 放入合成位图后[reset](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerState.kt#L68)，`snapshots` 仍持有它。[缓存加载](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L135)优先相邻卡，再遍历其他未缓存课表。[磁盘键](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/ScheduleSnapshotStore.kt#L22)按目录版本和课表 ID 组织，没有内容版本。[首页删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L416)单独清图，[通用删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/ScheduleActions.kt#L60)只清无引用壁纸。[应用清理](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseScheduleApp.kt#L229)和[恢复清理](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreService.kt#L398)另有兜底。存在延迟释放和过期预览窗口，未做内存泄漏测量 |
| S3 | 静态 | 从有图 A 切到无图 B，[切换逻辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L254)未立即清掉 A。[平时绘制](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L507)检查 ID，竖屏缺图时[只画壁纸或底色](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L143)。[退出](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L318)缺少当前卡片缓存时保留旧图，[退出绘制](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L642)放宽 ID 检查。可能在过渡时看到别表的图，未录制实机帧 |
| S4 | 静态 | [等待目标渲染](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L86)先无超时等待预览 ID，后面对壁纸及录帧有限时。[退出调用](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L333)忽略录帧失败结果，激活后检查的仍是预览阶段就能切换的视觉 ID。[创建](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L376)等待课表、配置、节次三者同时到齐，无独立失败终态 |
| S5 | 静态 | [删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt#L405)先移卡、移位图、发起删文件，再异步调用数据库并立即恢复交互。[创建、激活、删除](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/ScheduleActions.kt#L21)只暴露成功完成或无结果，[目标不存在](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleProfileTransactions.kt#L89)和[最后一张表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleProfileTransactions.kt#L107)均可能抛错。未观察真实异常或数据丢失 |

<a id="gemini"></a>
## Gemini 逐项核对

| 原编号 | 判定 | 证据和适用场景 |
| --- | --- | --- |
| 1 · 关闭 AI 对话影响系统栏 | 策略冲突成立，像素变化待实机 | [主窗口](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/MainActivity.kt#L110)在 API 35 及以上设置 `false`，[对话副作用](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentDialogHost.kt#L26)仅保存输入法模式，释放时将适配系统窗口设成 `true`。[日视图卡片](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentCard.kt#L319)和[首页助手](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/HomeAssistantHost.kt#L327)都经[对话页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L375)及[生命周期桥接](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentDialogPresentationState.kt#L403)执行。是否出现跳动、遮挡及其设备范围未测 |
| 2 · 多课表浅色白字 | 旧轮播风险，不能确认三按钮都低对比 | [旧按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L421)前景是白色，[原生材质判断](../../app/src/main/java/com/kyant/backdrop/catalog/components/LiquidButton.kt#L121)还取决于强调色、底色和主题。[首页图标按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L901)及[文字按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L941)明确指定深色。未做对比度测量 |
| 3 · 顶栏日周图标及 34 dp 热区 | 退役实现残留 | [1.2.0 说明](../../release-notes/1.2.0.md#L13)已移除切换滑块。[HomeModeSwitch](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/HomeDateHeader.kt#L166)未找到生产调用，[HomeModePill](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/HomeDateHeader.kt#L236)仅被前者使用。[现役顶栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L136)显示日期，调用方见[首页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L867) |
| 4 · 菜单语义 | 已复现，影响范围更大 | 见 [U3](#u3)。带日周切换时普通操作行也缺可用点击，另有触摸命中偏移 |
| 5 · Dock、侧栏双态不一致 | 符合当前约定 | [设计系统](../../docs/architecture/SLEEPDOWN_DESIGN_SYSTEM.md#L95)明确日视图固定证书，周视图双态，手机设置双态，侧栏设置实心。[统一映射](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/chrome/HomeActionIcons.kt#L23)、[底栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L150)和[侧栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSidebar.kt#L410)与此相符 |
| 6 · 资源直连 | 直连存在，原对照入口有误 | [教务引导](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportGuideMorphOverlay.kt#L276)及[另一处](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportGuideMorphOverlay.kt#L319)、[浏览器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBrowserDock.kt#L582)、[选择器分享](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L910)确有直接加载。[首页菜单](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuActions.kt#L66)和[侧栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSidebar.kt#L435)实际使用 `ic_ai_import` 对应 Import。[映射表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/chrome/HomeActionIcons.kt#L33)有 Community 和 Share 不能证明首页同一动作已经使用它们 |
| 7 · 两套布局各自调参 | 分叉成立，旧入口影响有限 | [旧轮播](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L384)留 108 dp，[首页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L590)用 38 dp 高度和 7 dp 偏移。两者不共用底部布局，未测跨页视觉偏差 |
| 8 · 无限跑马灯 | 有溢出动画，性能影响未量化 | [课程管理](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/CourseManagementUi.kt#L479)及[自动更新核对](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/AutoRefreshReviewUi.kt#L349)均有无限迭代的跑马灯。内容溢出才会滚动，未测同时滚动的数量、耗电或掉帧 |
| 补充 · 设置图标 | 风格差异与规范分列 | [设置分类](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsRootScreen.kt#L181)中 AI 耳麦符合设计约定。“当前课表设置”的线性风格以及[助手过程](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/conversation/AgentRunTrace.kt#L222)、[备份页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreSettingsUi.kt#L173)、[引导页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingImportSetupPage.kt#L111)的资源使用可做视觉比对，本轮没有认定为功能错误 |
| 补充 · 360 dp 断点 | 有窄窗风险，另有 U2 实证 | [首页断点](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L594)比较的是扣除左右各 24 dp 后的可用宽度。紧凑排布中，两侧按钮中心距中线 80 + 52 dp，半径 24 dp，合计占宽 312 dp。若宿主可用总宽小于 312 dp，最外缘可能越界。未实测大字体下底部文案换行 |

<a id="residue"></a>
## 退场与耦合清单

这里的“未找到调用”限定在本次检索的生产源码内。测试、注释、文档、生成的性能配置、组件注册和协议兼容分别判断。未做整包运行时覆盖率分析。以下为静态证据，除前文复现项外，不据此推断线上故障。

### 首页动效和材质

| 编号 | 发现 | 证据和仍有效的边界 |
| --- | --- | --- |
| R1 | 首页仍搭建共享转场环境，日周卡片的末端只处理显隐 | [SharedTransitionLayout](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L590) 经[局部环境](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L741)到[日卡](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayCourseCard.kt#L137)、[周卡](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt#L369)。[CourseBoundsSource](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/CourseBoundsSource.kt#L13) 忽略课程 ID、作用域和形状，只根据 `visible` 调透明度。跨 Activity 的 SharedViewKit 和实际编辑飞行动画另有实现 |
| R2 | 已撤下的顶栏入口还牵着参数和分支 | 除 Gemini 第 3 项，[唯一调用](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L867)固定传 `Screen.Home`。[AppTopBar](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L76) 不读 `onHomeModeChange`，[后面的非首页分支](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L184)没有当前入口。[旧组合胶囊](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/chrome/HomeChromeButtons.kt#L61)及[其绘制函数](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/chrome/HomeChromeButtons.kt#L101)仅剩内部互引，[HomeIconButton](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/chrome/HomeChromeButtons.kt#L185) 仍在使用 |
| R3 | 首页锚点菜单的 Dock 变体和按钮跟随动画没有触发源 | [fromDock](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeOverlayState.kt#L35) 默认为假，[唯一构造处](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuState.kt#L65)未传值，[行高](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L241)、[方向](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L263)、[颜色](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L490)及[模糊](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L553)仍分支。[传入的跟随回调](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuLayers.kt#L82)在[宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L108)中没有调用，[状态写入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuState.kt#L82)、[动画](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuLayers.kt#L49)和[隐藏条件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L347)仍保留 |
| R4 | 多个原生渲染接口无现行提供者 | [能力对象](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlMaterialProvider.kt#L15)与[装配](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlMaterialProvider.kt#L45)预留列表、行、描边、渐进模糊。[两种外观](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt#L71)和[凝光实现](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/GlowRenderers.kt#L51)中未找到相应非空注入，菜单只提供表面。[菜单](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L290)和[侧栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSidebar.kt#L526)还在为缺席的行或列表准备请求。U3 的普通行由 Compose 处理 |
| R5 | 多课表按钮高光的条件和消费端不一致 | [条件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L275)要求支持卡片投光且不使用 COUI 按钮。[投光能力](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardGlow.kt#L14)来自凝光，[两个开关](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/VisualEffectsState.kt#L19)在当前装配同值。即便单独注入能力，[图标按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L880)也没读 `sheen`，[文字按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L942)才读。正常卡片投光另有消费者 |
| R6 | 凝光菜单收起和打开下页的时序说法相反 | [课程管理入口注释](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuActions.kt#L87)假设窗口已收回。[菜单点击](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/GlowMenus.kt#L93)先改展开标志，紧接着执行动作，完成回调只收尾。[其他待执行动作](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/HomeMenuRequests.kt#L52)等的是锚点菜单的状态。静态可见两套时序，没有实测闪烁或重复打开 |
| R7 | 首次飞入已撤下，空容器和参数仍保留 | [版本记录](../../release-notes/v1.2.6_beta3.md#L9)已移除首次飞入。[顶栏、内容、Dock 容器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/Performance.kt#L356)只包 Box，均不读阶段参数。[prepareWelcomeReveal](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L215) 未读，但[引导页预备与离屏交接](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/MainActivity.kt#L192)仍用自身状态。[日页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleScreen.kt#L248)也传了[宿主未读的启用提示条件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/TodayAgentHost.kt#L36) |
| R8 | 基准测试依赖面向辅助功能的说明文字 | [个性化按钮](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L161)、[滑杆语义](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizationSliders.kt#L89)和[具体值](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizationSliders.kt#L125)将 `benchmark_personalize_button`、`benchmark_personalization_blur_slider` 放入内容描述。[入口基准](../../benchmark/src/main/java/com/xiaomanjun/sleepdownschedule/benchmark/PersonalizationBenchmark.kt#L72)与[滑杆基准](../../benchmark/src/main/java/com/xiaomanjun/sleepdownschedule/benchmark/PersonalizationSliderBenchmark.kt#L29)用 `By.desc` 查找。辅助技术可能获得内部测试标识，未实听朗读 |

### 旧页面与现役能力混在同一文件

| 编号 | 旧实现 | 仍在使用或可能被误判的部分 |
| --- | --- | --- |
| R9 | [旧关于页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt#L83)和[旧面板、标题、功能卡等](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt#L306)未找到现行调用 | [设置分发](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsPageDispatcher.kt#L232)走 `ColorOsAboutSettingsScreen`，原文件的[多项 URL 常量](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt#L293)仍被引用 |
| R10 | [独立取色页](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/WallpaperColorSamplerScreen.kt#L59)未找到生产调用 | 同文件[裁剪后取色函数](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/WallpaperColorSamplerScreen.kt#L157)由[现役取色器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/WallpaperPaletteSampler.kt#L117)调用 |
| R11 | [横屏表单浮层](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/LandscapeMenu.kt#L82)未找到接入方，[动效维护表](../../docs/architecture/MOTION_MAINTENANCE.md#L26)仍称由表单接入 | 同文件[窗口方向判断](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/LandscapeMenu.kt#L75)仍有用途。不能据此断言横屏编辑入口消失 |
| R12 | [暂时保留冲突并跳最近空位的对话框](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/CourseEditConfirmationDialogs.kt#L50)未找到生产调用。[最近空位算法](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/course/CourseConflictResolution.kt#L229)可见[测试调用](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/domain/course/CourseConflictResolutionTest.kt#L116) | 实际编辑确认、删除、冲突分组和周视图冲突退回是独立逻辑。旧提示不能用作现行交互说明 |
| R13 | [厂商自启动跳转](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleConfigScreenUi.kt#L364)及[电池优化请求](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleConfigScreenUi.kt#L380)未找到调用 | [AI 后台权限提示](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportBackgroundPermissionHelper.kt#L121)另有入口。仅凭旧函数不能认定当前应用向系统请求了这些权限 |
| R14 | [12 个页面的居中标题规则](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsNavigationState.kt#L40)经[宿主](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L321)传入 3 个紧凑标题参数，[脚手架](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/scaffold/DetailScaffold.kt#L69)均未读取。[旧标题栏](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/scaffold/DetailScaffold.kt#L102)未找到调用 | [单测](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/ScheduleConfigChangeMergeTest.kt#L84)检查规则函数的真假，无法证明这些参数改变了布局。其他标题参数另有用途 |
| R15 | [级联弹层](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/GlassMiuixPopup.kt#L479)显式忽略 `anchorBounds`，上游仍测量和传递矩形 | 见[助手附件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentAttachmentPopup.kt#L51)、[浏览器更多](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBrowserDock.kt#L602)和[运行时选择器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/ai/ui/AiRuntimePicker.kt#L294)。只确认这份矩形没有被使用，弹层自身的定位和展开仍有效 |

### 导入、助手路由和生成文件

| 编号 | 发现 | 证据和影响范围 |
| --- | --- | --- |
| R16 | 旧历史选择通道有订阅者，未找到生产写入者 | [选择状态](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L553)、[门面](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduImportProgressSession.kt#L382)仍在，[测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachineTest.kt#L146)可写。[首页订阅](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeExternalEffects.kt#L49)是 `returnToImport = true` 的唯一构造点，[返回逻辑](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L501)还保留。实际[历史详情](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/history/AiImportHistoryDetailUi.kt#L145)传历史进度、草稿和 ID，[最终提交](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressActions.kt#L310)走请求或指定回调。历史功能本身仍在使用 |
| R17 | 旧 AI 教务路由链内部完整，未找到启动方 | [startEduRouting](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportTaskManager.kt#L277)、[executeAiEduAdapter](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduPageRouting.kt#L29) 没有外部生产调用，[候选工具和解析](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduRouting.kt#L6)、[模型请求](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduRoutingService.kt#L20)、[解析测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduRoutingTest.kt#L7)仍在。当前教务浏览器[执行适配器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L294)的入口见[原始导入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L613)和[选择适配器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L671) |
| R18 | 深度提取脚本、旧页面快照压缩和解码缺少生产调用链 | [旧脚本](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L61)、[压缩](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L195)、[执行和解码](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L224)、[相关测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCompactionTest.kt#L12)。同文件的[DOM 工具](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L29)仍供[现役检查脚本](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduSchedulePageInspection.kt#L16)复用，[视口像素捕获](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L271)也在使用 |
| R19 | 助手能映射的设置页多于验证允许的页面 | [GLOW_MATERIALS](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppNavigation.kt#L31) 和[AUTO_REFRESH_SCHEDULE](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppNavigation.kt#L36) 有映射，[验证白名单](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingValidation.kt#L35)不接受。只能说明经这条 AI 操作路径不可达，两个功能本身有其他入口 |
| R20 | 生成的性能配置仍指向旧包名与旧滑块 | 已跟踪的[baseline-prof](../../app/src/release/generated/baselineProfiles/baseline-prof.txt#L13627) 和[startup-prof](../../app/src/release/generated/baselineProfiles/startup-prof.txt#L13627) 各 17,902 行，各含旧包路径 1,682 行、当前包路径 0 行。[手写配置](../../app/src/main/baseline-prof.txt#L1)有 28 条现包规则，所查本地合并产物含旧包 0 行、现包 28 行。旧文件会干扰引用检索，未证明安装性能退化 |

## 验证范围

- 生产源码按 `app`、`agent-runtime`、`schedule-domain` 检查。查阅 Manifest、设计约定、历史发布说明、相关测试、性能配置及已有调查。`py -3 -B scripts/check_architecture.py` 检查 908 个自研 Kotlin/Java 文件，禁止依赖 0 项，循环 0 项。包依赖通过不能排除组件内部的空回调、不可达分支或时序错误。
- Kotlin PSI 扫描 906 个自研 Kotlin 文件，显式标注且有函数体的 Compose 函数 837 个，共 4,980 个参数。详见[筛选方法和逐函数清单](2026-12-19-ui-residue-inventory.md)。没有把全部命中计作缺陷。
- 复用本机已有的 `githubDebug` 编译产物和依赖，在临时目录编译独立探针，JUnitCore 与 Robolectric SDK 35 离线执行 **10 个实验**。数据实验涵盖确认、历史、备份、提醒、快速设置与组件。UI 实验用原生图形模式覆盖历史预览、菜单、取消及轮播。实验用合成数据、内存 Room 和记录参数的回调，结果按上表记录。执行完成只说明成功观察到对应行为。
- 本轮未改业务代码、资源、数据库结构或正式测试，未重新运行 Gradle 构建、全套回归、打包安装、真机验收、联网 AI 调用或实际分享。没有对系统栏表现、色彩对比、读屏实听、掉帧和内存增长下实机结论。
