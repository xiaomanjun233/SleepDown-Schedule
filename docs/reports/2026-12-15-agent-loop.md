# AI 回合、对话展示与课程事务整理

对照提交为 `a4063dd7`，发布基线为 `v2.0.5.2`。分支为本地 `codex/sleepdown-stability`。

## 维护入口

| 变更 | 代码入口 | 需要保留的行为 |
| --- | --- | --- |
| 调整请求步数、取消、工具重放 | `core/ai/AgentHarness`、`AgentMailbox` | 已结算写入不重试，接收失败不丢失排队输入 |
| 调整工具选择、收尾与计划校验 | `feature/agent/AgentDecisionLoop`、`AgentTurnToolSession` | 两种协议共用规则，接受新的引导后重新判断授权，用户确认前不执行预览 |
| 对接服务商 | `DayAgentService`、`AgentOpenAiResponses`、`DayAgentChatTransport` | 保持调用与结果配对，保留协议所需的不透明项目 |
| 调整材料读取、候选课表和追问 | `feature/importing/AiImportLoop`、`AiImportMaterialTools` | 原始材料留在工作区，候选结果经本地校验后交给预览 |
| 调整助理对话、导入工作记录 | `feature/conversation/AgentRunTrace`、`ConversationScroll` | 运行状态与最终答复分离。展开查看单步状态，向上翻阅不抢滚动位置 |
| 调整后台任务和记录 | `DayAgentRunCoordinator`、`AgentTraceStorage`、`DayAgentRepository` | 停止后不接受迟到回调。成功记录跟随答复保存，失败与停止保留在当前会话界面 |
| 调整首页保存和交接 | `app/ui/HomeImportSubmission`、`HomeCourseEditConfirmation` | 保留目标课表检查、失败重试、脚本确认和原转场交接 |
| 调整课程编辑与删除 | `data/repository/CourseTransactions` | 单条和批量共用单周写入路径。读取旧值、冲突检测、写入和片段合并在事务中完成 |

运行契约见 [AI 任务执行架构](../ai/AGENT_HARNESS.md) 与 [助手运行规范](../architecture/DAY_AGENT_RUNTIME.md)。

## 代码与外观核对

| 原入口文件 | 本轮开始时行数 | 整理后行数 |
| --- | ---: | ---: |
| ScheduleAppUi | 4,255 | 4,155 |
| ScheduleRepository | 1,626 | 1,413 |
| AiEduImportProgressUi | 1,701 | 975 |
| AgentTools | 735 | 314 |
| DayAgentBackground | 462 | 191 |
| DayAgentService | 650 | 535 |
| AgentOpenAiResponses | 624 | 520 |

表中只统计原入口文件。拆出的实现仍在各自模块中。首页仍负责跨叠层转场，仓库仍持有作息方案和多课表配置事务。这些部分依旧较大。

附件预览、确认区与输入栏拆分后，去除导入、可见性和空白差异后组件正文一致。14 个助理查询与格式化函数逐个比较一致。主资源、Manifest、COUI-Kit、Kyant Backdrop、应用玻璃目录与发布标签一致。本轮未增加 Room 迁移。未改动预热或首帧策略。

## 验证

- `scripts/check_architecture.py` 扫描 750 个生产文件，违规依赖和循环边均为 0。架构检查器的 20 项测试通过。
- `:app:testGithubDebugUnitTest` 定向运行 61 个测试类，512 项通过，0 失败、0 跳过。包含本地模拟接口、回执冲突、补充要求、流式输出、Robolectric 对话展开和滚动、课程事务与导入回归。
- 首轮发现的两处测试失败已处理。导入测试按新标题验证实际展开和收起。查询次数测试限定到课程表读取，另核对目标课的剩余周次和 99 门无关课程。
- `:app:compileGithubReleaseKotlin` 通过。未做真实账号联网、实机双外观截图对照、安装或发布。未验证首次着色器编译性能。
- 已清理本轮 6 个生成目录与 3 份验证日志，文件合计 309,727,170 字节。保留共享缓存、其他任务文件和相邻工作树。
