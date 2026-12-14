# SleepDown 工程排查 · 2026-12-14

> 调查时的代码基线与实施分支不同。后续按正式标签 `v2.0.5.2` 重新核对和修改，见[实施记录](2026-12-15-stability.md)。下文行号和实验数字仅对应调查当时。

本轮只做排查。最先值得处理的是三个写入场景，分别是恢复中断后再次替换全库、覆盖导入时目标漂移、旧编辑稿覆盖新修改。它们都能在事务成功的情况下写出用户没预期的结果。其次是助理使用的上课时间、撤销范围和备份往返一致性。首页与仓库文件很长，但优先拆文件解决不了这些问题。

## 范围与证据

- 基线为本地 `codex/review-schedule-updates@03949f34`，与本地 `main@52854b35` 比较为领先 10 个提交。应用源码最后变更在 `b12f7228`。配置为 GitHub 版 2.0.5.2（43），minSdk 26，Room 50。未刷新远端或改动 PR。
- 主包生产代码共 707 个 Kotlin/Java 文件，157,494 行，含主包各生产 source set、注释和空行。统计不含测试、`com.kyant` 的 12 个应用内文件、第三方库、适配仓库和独立工程。全量统计结合重点调用链抽查，不代表逐行审完所有文件。
- 重点核对 Room、编辑和导入、备份恢复、AI 助理、日期作息、通知、Widget、更新、首页和 PR 工作流。官网仅核对静态资源与链接，组件代理和 benchmark 仅抽查入口。未访问私有后端、真实用户数据、设备或远端网盘。
- **复现**表示在当前 GitHub Debug 的类上用合成数据实际观察到。**静态**表示代码路径和触发条件成立，设备上的表现仍需确认。P1 建议优先于下一轮功能开发，P2 适合按业务链路修正，P3 可随相关维护完成。分级考虑后果和触发条件，不代表线上发生频率。
- 比对 `main..HEAD` 的 12 个生产源文件及具体差异。下列十项复现涉及的根因代码均已存在于本地 main。没有在 main 另建环境复跑，也没有把它们归因给本轮评审的贡献者。

## 一、用合成数据复现的十项问题

| 顺序 | 影响 | 观察结果 |
| --- | --- | --- |
| 01 · P1 | 中断恢复可能覆盖后续写入 | 模拟数据库已提交、文件标记未更新，再写入一条课程，恢复重放后该课程消失 |
| 02 · P1 | 覆盖导入可能写错课表 | A 的草稿确认与实际写入之间切到 B，B 原有课程被替换 |
| 03 · P1 | 旧稿改备注可把新教室改回去 | 单条更新、整组替换均接受旧数据，同一份旧稿走单周组编辑会被拒绝 |
| 04 · P1 | 助理撤销会撤掉无关改名 | 修改通知后手动改课表名，再撤销通知设置，课表名也恢复为旧值 |
| 05 · P1 | 助理可能报错明日上课时间 | 同一课在日期查询中为 10:00，助理的明日数据为 08:00 |
| 06 · P1 | 自己写出的备份可能读不回 | 高重复文本可通过编码，解码时被压缩比检查拒绝。WebDAV 上传缺少本地导出已有的回读步骤 |
| 07 · P2 | 默认助理开关在恢复后改变 | 未写过开关键时，运行时为开，备份为关，应用备份偏好后为关 |
| 08 · P2 | 纯自定义时间课程挡住了无关设置 | 有一门无节次但有明确时间的课，助理仅关闭通知也被判为节次或周次越界 |
| 09 · P2 | 删除课表后作息仍无法删除 | 已无使用该基准的课表，库内仍有一个组合和一条规则阻止删除 |
| 10 · P2 | 加一门课会重复读取整张课表 | 最终 100 条课程时，单次 `addCourses` 观测到 615 次 SELECT 回调 |

### 01 · 恢复重放缺少数据库内的提交凭据

[恢复状态机](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreService.kt#L185)先写 `dbCommitStarted=true`，再执行 Room 替换，最后才写 `DB_COMMITTED`。[BackupRestoreService.kt L258](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreService.kt#L258) 遇到提交结果不明时重新执行替换。[替换事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRoomRestore.kt#L400)会清除当前课表、课程、助理消息和组件配置。[CourseScheduleApp.kt L134](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseScheduleApp.kt#L134) 异步启动恢复，恢复锁只协调恢复任务与相关清理，普通课程写入不经过该锁。

**如何复核**　复用 [恢复并发测试的中断模型](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreServiceConcurrencyTest.kt#L243)，在隔离数据库中模拟 Room 已提交但磁盘仍是 `STAGED + dbCommitStarted`。插入一门可辨识的新课，确认存在后调用 `resumePending()`。恢复进入 `PREFS_COMMITTED`，新课消失。普通测试 Application 缺少完整系统组件，未验证最终清理。人为构造了这个窄窗口，未测真实进程中断概率。

**验收目标**　能区分“未提交”与“已提交但未记账”。可将操作 ID 与替换结果放进同一个 Room 事务，恢复时仅补做未完成步骤，并协调恢复期间其他写入。需要单独评估迁移与旧日志兼容，保留现有防重入机制。

### 02 · 覆盖导入只记住了是否新建

[ConfirmScheduleUi.kt L155](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt#L155) 传出“覆盖当前课表”。[AiEduImportProgressSession.kt L598](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduImportProgressSession.kt#L598) 保存草稿、是否新建和脚本，[ScheduleAppUi.kt L988](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L988) 领取后异步提交。[ScheduleRepository.kt L965](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L965) 到事务执行时才取活动课表 ID，随后删除目标课表的课程。单次领取能防止重复消费，无法确认目标身份。

**如何复核**　在 A 准备草稿，切换到已有独立课程的 B，调用 `importDraft(draft, false)`。草稿配置 ID 为 1，返回 ID 为 2，B 仅剩导入课程。此处验证的是仓库允许该执行次序，未复现具体多窗口手势。外部文件的配置 ID 也不能代替用户选定的本机 ID。

**验收目标**　确认时记住本机目标，写入前在事务内核对目标及必要的版本信息。选定目标变化时停止并重新确认。新建课表保持独立语义。可参考同一文件 L654 的 `expectedScheduleId` 和 L1039 的核对写入。

### 03 · 不同编辑入口对旧数据的处理不一致

[ScheduleAppUi.kt L4285](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L4285) 分流到单周、单条和整组保存。[ScheduleRepository.kt L685](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L685) 只核对课程 ID 是否还在，整组替换只检查旧 ID 是否都存在，随后删除并重插。对照 [ScheduleRepository.kt L749](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L749) 和 [AgentPlanPreparation.kt L34](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/agent/AgentPlanPreparation.kt#L34)，它们会比较原始安排。

**如何复核**　保留原课程快照，另一路先修改地点。用原快照只改备注，分别提交 `updateCourse` 和 `replaceCourseGroup`，两者都把地点恢复成旧值。`updateCourseGroupSingleWeek` 拒绝相同的旧稿。用户能否撞到窗口取决于多个编辑或核对入口的交错。

**验收目标**　所有替换写入均核对原始安排及作用范围。发生冲突保留用户草稿。首页 L4299、L4308 当前在异步写入返回前就关闭编辑器，需一起验证失败后的体验。

### 04 · 助理设置的撤销范围超出了原操作

[AgentSettingPlanExecutor.kt L96](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutor.kt#L96) 默认把原名称作为目标名称，L289 的撤销把原名称一并传回。[ScheduleRepository.kt L903](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L903) 防止覆盖后续修改时只比较配置、节次和课程，随后 L915 写回名称。

**如何复核**　用 `commitAgentSettingPlan` 只关闭通知，另行重命名课表，再用该计划的快照调用 `restoreAgentSettingPlan`。撤销成功，新名字丢失。这里实测了数据层，未操作真实对话 UI。

**验收目标**　只恢复本次实际改动的字段，改名计划需检查提交后的名称是否仍相同。偏好、图标也要分别核对，避免一个无关设置触发全量回写。

### 05 · 同一门课的明日时间有两套计算

[ScheduleCalendar.kt L35](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleCalendar.kt#L35) 按目标日期解析作息并重新投影，提醒和日组件复用该入口。[DayAgentModels.kt L269](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentModels.kt#L269) 自行筛选周次、星期，再从同一列表取起止时间。[CoursePeriodTimes.kt L11](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/CoursePeriodTimes.kt#L11) 优先使用已有投影，而 [CoursePeriodAlignment.kt L133](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/CoursePeriodAlignment.kt#L133) 的快照按今天投影。[DayAgentService.kt L1100](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentService.kt#L1100) 事后补作息列表，没有重算明日课程。

**如何复核**　常规第一节 08:00，只有明天第一节改为 10:00。对同一份 `withEffectiveCourseArrangements()` 快照比较 `coursesForDate` 和 `buildDayAgentFacts(...).tomorrow`，分别得到 10:00 和 08:00。差异在本地生成事实时已经出现，无需调用模型。

**验收目标**　助理今日、明日、本周按各自日期使用共享查询，覆盖跨日期作息、调休、独立作息和逐节覆盖。同步核对 [DayAgentRenderState.kt L57](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentRenderState.kt#L57) 的缓存失效条件。

### 06 · 备份写入与读取的限制不对称

[BackupCodec.kt L61](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupCodec.kt#L61) 使用默认 ZIP 压缩，[BackupCodec.kt L315](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupCodec.kt#L315) 读取时拒绝压缩比超过 100 的条目。[BackupDocumentExport.kt L16](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupDocumentExport.kt#L16) 会在交给用户前回读文件，[WebDavSettingsUi.kt L124](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt#L124) 和 [WebDavAutomation.kt L157](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavAutomation.kt#L157) 直接从编码进入上传。WebDAV 临时上传及 MOVE 防止远端写到一半，无法证明内容可恢复。

**如何复核**　使用 [BackupCodecTest 的合成样本](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupCodecTest.kt#L442)，原样往返通过。仅将一条助理消息替换为 `"example text ".repeat(32000)`。一次观测中 `data.json` 从 420,092 字节压至 2,864 字节，写出成功，读取报压缩比超限。随机 ID 会使压缩体积略有变化。这是高重复边界样本，不能推算日常失败率，未实际上传或覆盖网盘文件。

**验收目标**　所有导出路径共用可回读校验，写入策略保证自身输出符合读取限制。保留读取保护；同名覆盖尤其要在上传前确认新备份可恢复。

### 07 · 助理默认值分散在运行时、备份和测试

[DayAgentPreferences.kt L28](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentPreferences.kt#L28) 缺键时读取 `true`，L51 导出同一键按 `false`，L82 恢复时显式写入。用空的测试偏好执行 `isEnabled → backupPreferences → applyBackupPreferences → isEnabled`，得到 `true → false → false`，`hasDecision` 仍为 false。已显式写入该键的用户不满足此条件。首次引导也可能提前写入该键。

`efa9c786` 修改了运行时默认值。现有 [AgentSettingPlanExecutorTest L91](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutorTest.kt#L91) 和 [L117](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentSettingPlanExecutorTest.kt#L117) 在清空偏好后仍预期撤销或回滚为关。两项失败直接证明默认值约定分歧，单凭它们不能认定数据库回滚失败。

**验收目标**　覆盖未选择、显式开、显式关三种状态，确认设置读取、备份往返和撤销一致。保留旧备份中已明确记录的选择。

### 08 · 纯自定义时间被助理设置误判

[ScheduleRepository.kt L1534](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L1534) 允许无节次且有明确时间的课程。L890 对所有助理设置要求每门课都有原始节次。[AgentPlanPreparation.kt L53](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/agent/AgentPlanPreparation.kt#L53) 也有类似假设。

**如何复核**　添加 `periods=[]`、13:15–13:55 的有效课程。直接提交仅关闭通知的设置计划，仓库抛出“新设置会使课程周次或节次越界”。此例没有跨周或改作息。

**验收目标**　按实际时间模式校验，区分既有合法记录和本次设置新引入的问题，避免为通过校验虚造节次。

### 09 · 课表删除后遗留组合引用

[ScheduleRepository.kt L1325](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L1325) 删除课表、课程和配置，没有调用 L1141 的 `retireUnusedCombo`。[TimetableModels.kt L8](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/model/TimetableModels.kt#L8) 的级联从组合到规则，删除课表不会自动移除组合。L415 的公共作息删除又检查所有组合。[BackupExport.kt L175](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupExport.kt#L175) 会把所有组合写入备份。

**如何复核**　新建 C，使用独立基准并添加一条日期规则，删除 C。基准使用者数为 0，仍留下 1 个组合和 1 条规则，删除基准得到“仍有课程或组合作息引用此作息”。覆盖导入也应核对旧组合生命周期，此次只实测了删除。

**验收目标**　仅在最后一个使用者离开后解除旧组合。共享模板、其他课表仍使用的组合和独立课程引用都应保留。

### 10 · 课程合并在循环里重读整表

[ScheduleRepository.kt L1552](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L1552) 取出全部课程后逐条调用归一化。每次归一化又在 L1526 读取该课表全部课程并建立 ID 索引，随后再读节次。[CourseDao.kt L19](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/CourseDao.kt#L19) 和 [CourseTimingStorage.kt L52](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/model/CourseTimingStorage.kt#L52) 还会加载节次、周次和时间段三类关联行。

**实验**　在 Robolectric API 35 的内存 Room 上，先插入 N−1 条名称不同的课程，清空查询记录，调用一次 `addCourses(listOf(新课), 1)`。使用 `RoomDatabase.QueryCallback` 统计以 SELECT 开头的回调，预填不计入。最后一轮观察值如下。

| 最终课程数 N | SELECT 回调合计 | 按课表查课程主表 | 按课表查节次 |
| ---: | ---: | ---: | ---: |
| 10 | 75 | 24 | 11 |
| 50 | 315 | 104 | 51 |
| 100 | 615 | 204 | 101 |

回调含 Room 内部查询，不能等同于磁盘读取次数或毫秒数。查询次数随 N 线性上升，每次又读约 N 条课程，处理的课程行数呈平方级增长。另有 L346–367 的公共作息列表逐模板扫描所有课程，L1490 导入查找相同模板也会经过它，后者仅静态核对。

**验收目标**　在同一事务内批量读取一次所需数据，以相同三档规模比较查询数、合并后的 ID、周次、学分、原始时间和独立作息。先消除重复查询，再评估真机耗时。

## 二、还需要有针对性地验证的风险

| 优先级 | 静态证据与可能的后果 | 下一步验证 |
| --- | --- | --- |
| P2 · 备份预览 | [BackupRestoreSettingsUi.kt L297](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreSettingsUi.kt#L297) 在 Compose 的 `LaunchedEffect` 里同步打开文件并解码。[BackupCodec.kt L273](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupCodec.kt#L273) 保留所有条目字节，允许总解压量 256 MiB。WebDAV 还在 [WebDavSettingsUi.kt L154](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt#L154) 先解码了一次 | 对同一大备份记录本地、网盘预览的主线程时间和峰值内存。尚无真机卡顿或 OOM 证据 |
| P2 · 教务核对 | [AutoRefreshScheduleWorker.kt L182](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/AutoRefreshScheduleWorker.kt#L182) 先提交 Room，再确认记录、写连接状态、刷新通知。[AutoRefreshReviewStore.kt L149](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/AutoRefreshReviewStore.kt#L149) 的 `commit()` 可能失败，[AutoRefreshReviewUi.kt L123](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/AutoRefreshReviewUi.kt#L123) 统一显示出错。用户难以判断课表是否已经改变 | 在每个提交后步骤注入故障，检查实际已保存的内容、提示及重试是否只补做剩余工作 |
| P2 · WebDAV 提示 | [WebDavAutomation.kt L39](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavAutomation.kt#L39) 永久排除上一次本机上传的同名文件，直到上一次上传名称改变。另一设备覆盖同名文件即使 ETag 更新，也可能不提示。[WebDavRestorePrompt.kt L17](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavRestorePrompt.kt#L17) 的“稍后”和“查看”都确认了该版本 | 两设备先后覆盖同名文件，比较 ETag、服务端修改时间及本机记录。明确“稍后”是否应再次提醒 |
| P2 · 更新安装 | [AppUpdate.kt L568](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/update/AppUpdate.kt#L568) 的完成通知直接指向下载文件。[CourseScheduleApp.kt L230](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseScheduleApp.kt#L230) 在进程冷启动清空更新目录，[AppUpdate.kt L277](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/update/AppUpdate.kt#L277) 在下一次下载前也会清空 | 真机后台下载完成后，保留通知并重启进程，再点安装。另测接着下载课程组件的情况。未确认具体系统的通知留存行为 |
| P2 · 组件刷新 | [MiuixTodayWidgetProviders.kt L557](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/MiuixTodayWidgetProviders.kt#L557) 串行刷新五类组件。L647、L1110、[TodayTomorrowWidgetRenderer.kt L76](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/TodayTomorrowWidgetRenderer.kt#L76) 和 [WeekScheduleWidgetRenderer.kt L229](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/WeekScheduleWidgetRenderer.kt#L229) 分别取快照，最后 L459 再取一次。五类均存在时路径上可达六次，没有组件也先查询再判断 | 分别放置 0、1、5 类组件，记录快照次数及刷新中切换课表的一致性。不要推断具体耗电收益 |
| P2 · PDF 文字处理 | [AiFilePreprocessing.kt L100](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiFilePreprocessing.kt#L100) 在 API 35 以下走本地解析，L337 对解压流一次性读完，L350 最后才截取字符。输入文件大小上限不能直接限制处理中占用的内存 | 用普通的大型课件测低版本峰值内存和取消响应，核对文字及图片路线。未做设备压力测试 |

## 三、哪些地方最难维护

### 首页是变更最集中的位置

按 `git log --no-merges --max-count=200 --name-only -- app/src/main/java` 统计触及该目录的最近 200 个非合并提交，按当前路径计数，不追溯改名。超过 1,000 行的主包文件有 25 个，超过 500 行的有 83 个。文件长度只用于选取调查样本。

| 文件 | 行数 | 触及提交 | 判断 |
| --- | ---: | ---: | --- |
| [ScheduleAppUi.kt L436](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L436) | 4,443 | 37 | 单个根函数跨导入交接、课表快照、导航、转场、课程提交。文件有 417 条 import、39 处 LaunchedEffect 调用 |
| [CourseManagementUi.kt L1](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/CourseManagementUi.kt#L1) | 1,228 | 17 | 课程筛选、分组和保存容易与首页分流，适合先统一旧稿冲突处理 |
| [DayAgentConversationDialog.kt L1](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L1) | 1,795 | 14 | 对话会话与界面高频改动，先明确输入、任务和结果归属 |
| [ScheduleRepository.kt L72](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L72) | 1,682 | 10 | 53 个非私有 suspend 方法、50 处事务块。优先明确业务写入前提、时钟模型及读取范围 |
| [OnboardingPages.kt L1](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingPages.kt#L1) | 2,510 | 1 | 篇幅大但近期改动少，暂缓拆分 |
| [AppDatabaseMigrations.kt L928](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/AppDatabaseMigrations.kt#L928) | 1,356 | 0 | 迁移账本应保持可追溯。可见 1 到 50 的注册路径，含 32→34 和 33→34，未做全版本升级实测 |

首页后续可以从 L988 的导入请求、L1619–1911 的切表快照、L4285 的课程提交这三个有明确输入输出的区域着手。每次只转移一段会话的所有权，保留成熟动画、锚点和保存时序。当前没有证据支持先改玻璃参数、重写动效或增加 Gradle 模块。

### 架构门禁允许存量循环

实际运行 [架构检查器](../../scripts/check_architecture.py) 通过，14 项检查器自测通过。按其声明引用规则，0 条历史文件违规、[39 条存量循环边](../../scripts/architecture_baseline.json)，涉及 128 个源文件。图中有两个强连通分量。一个由 11 个 feature 包组成，另一个为 core 和 glass。39 是边数，不是独立循环数量。通配导入按声明保守计入，运行时调用关系需要另外确认。

- `agent → importing` 有 13 个文件，反向 11 个。[AiImportInteraction.kt L4](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportInteraction.kt#L4) 引用助理输入类型，[DayAgentService.kt L1073](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentService.kt#L1073) 又依赖导入交互回调。在传递输入、进度和取消时优先明确谁拥有任务，避免为了缩短文件再引入双向回调。
- `home → course` 有 11 个文件，反向 3 个。编辑作用范围、周视图手势、删除校验各有自己的判定。L259 的[应用全部](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorDraft.kt#L259)、仓库 L1575 的单次匹配和 L1592 的片段合并用途各有区别。建议先列出各自应比较的字段，保留不同的周次和时钟语义。
- `core ↔ glass` 两个方向各 17 个文件。可以从单个公共控件的材质协议入手，避免同时迁移采样、业务和界面。
- 全部应用源码中 `importDraftForSchedule` 仅见 [ScheduleRepository.kt L1019](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleRepository.kt#L1019) 的声明。当前核对路径用 `applyReviewedRefresh`。前者仍能整表替换，后续应确认兼容用途再决定是否退役，不能据此认定后台正在静默覆盖课表。

### CI、测试与文档

1. **P1，PR 任务漏掉 COUI 模块。** [settings.gradle.kts L87](../../settings.gradle.kts#L87) 映射到 `third_party/coui-kit`，[build.gradle.kts L214](../../app/build.gradle.kts#L214) 直接依赖它。[pr_scope.py L9](../../.github/scripts/pr_scope.py#L9) 只匹配带短横线的 `third-party/`。用实际 `android_change` 函数逐个检查 COUI 模块 204 个已跟踪的 `src/main` 文件，命中 0 个，其中 Kotlin/Java 文件 160 个。只改这一模块时 [Android job](../../.github/workflows/pr-checks.yml#L34) 被跳过。
2. **P2，测试清单与改动脱节。** [PR workflow](../../.github/workflows/pr-checks.yml#L66) 的 89 个 `--tests` 模式按类名静态匹配到 305 个测试类中的 108 个，不能换算成代码覆盖率。本分支新增或修改的 7 个测试类只匹配 `NotificationSchedulingTest`。未匹配的 6 个覆盖教务核对、学期差异、WebDAV、应用全部和更新会话。反而两处默认值断言失败的 `AgentSettingPlanExecutorTest` 已在 L143 列出。工作流还只显式编译 GitHub 变体，未验证 Store 构建。
3. **P3，交接入口过长。** 检查前 `docs/AI_HANDOFF.md` 已有 2,506 行，混有历史版本、路径、验收和授权上下文。适合另轮按日期归档，保留当前任务、未结事项和报告索引。本轮只追加本次交接，未整理历史。
4. **P3，官网预览页缺图。** [preview.html L20](../../sleepdown-site/preview.html#L20) 引用的 `assets/brand/sleepdown-icon.png` 在工作树和跟踪列表中均不存在。首页与隐私页的本地静态 src/href 未发现缺失。未检查线上部署及动态请求。

## 四、验证与建议顺序

- `py -3 -B scripts/check_architecture.py` 通过。`py -3 -B -m unittest discover -s scripts/tests -p 'test_architecture.py'` 的 14 项通过。
- 通过项目脚本离线运行 `:app:testGithubDebugUnitTest`，单 worker、`--no-daemon`，定向选择下表 13 类。Gradle 任务因两处断言失败退出，合计 **149 项，147 通过，2 失败，0 跳过**。独立 JUnit 运行得到相同失败。未运行全量套件。
- 另用临时 Kotlin 探针调用 GitHub Debug 产物，含 JVM 编解码和 Robolectric API 35 的隔离测试库。6 个探针方法覆盖上面十项观察。探针断言的是异常现象能够重现，不能计入原有回归测试的通过数。没有对真实数据库、网盘或系统设置做实验。
- 本轮无业务代码变更，未执行 Release 打包、安装、真机帧耗时采集、远程 CI、真实模型或教务登录。

| 选定测试类 | 结果 |
| --- | --- |
| BackupCodecTest、BackupDocumentExportTest、BackupRestoreServiceConcurrencyTest、WebDavAutomationTest | 51 / 51 |
| AutoRefreshReviewRepositoryTest、ScheduleRefreshReviewTest、AutoRefreshReviewUiTest | 24 / 24 |
| SharedPeriodSchemeRepositoryTest、ImportAndOccurrenceRepositoryTest、CourseEditorGroupingTest | 49 / 49 |
| NotificationSchedulingTest、AppUpdateSessionTest | 15 / 15 |
| AgentSettingPlanExecutorTest | 8 / 10 |

**建议后续分批处理**　先用回归用例固定 01–04 的覆盖场景，恢复重放、覆盖导入、课程编辑、助理撤销各自保留回退边界。第二批处理 05–09 的时间与备份一致性，并校准测试和 CI 路径。第三批用同样的查询计数验证 10，再处理预览与组件的重复工作。首页和跨功能职责只随相关业务修改逐步调整。以上均未实施。
