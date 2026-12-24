# SleepDown 开发文档

第一次参与开发请从[项目介绍](../README.md)和[贡献指南](../CONTRIBUTING.md)开始。接续任务先读[协作约定](../AGENTS.md)和[当前交接](AI_HANDOFF.md)，再核对工作树、分支和实际代码。

## 按任务查找

| 要做什么 | 从哪里开始 |
| --- | --- |
| 找页面、功能和代码入口 | [功能地图](FEATURE_MAP.md) · [项目结构与职责](architecture/PROJECT_STRUCTURE.md) |
| 调整包依赖或拆分实现 | [代码组织与架构检查](architecture/CODE_ORGANIZATION.md) |
| 修改课表、课程时间和日期作息 | [节次与作息方案](PERIOD_SCHEMES_GUIDE.md) · [课程时间与 Room 迁移](architecture/COURSE_TIME_MODEL.md) |
| 调整课程勿扰 | [课程勿扰](COURSE_QUIET_HOURS.md) |
| 维护两套外观 | [设计系统](architecture/SLEEPDOWN_DESIGN_SYSTEM.md) · [凝光与 COUI-Kit](architecture/GLOW_FRAMEWORK.md) · [液态玻璃](performance/LIQUID_GLASS_FRAMEWORK.md) |
| 修改动画或分析掉帧 | [动效维护](architecture/MOTION_MAINTENANCE.md) · [跨页转场](TRANSITION_FRAMEWORK.md) · [视觉基线](PERFORMANCE_VISUAL_BASELINE.md) · [基准测试源码](../benchmark/src/main/java/com/xiaomanjun/sleepdownschedule/benchmark/) |
| 调整助手、工具循环和工作记录 | [运行框架](ai/AGENT_HARNESS.md) · [今日助手](architecture/DAY_AGENT_RUNTIME.md) · [ChatGPT 登录](ai/CHATGPT_SIGN_IN.md) |
| 维护 AI 导入与教务脚本 | [文件导入与预览确认](ai/AI_FILE_IMPORT.md) · [脚本冒烟测试](ai/AI_SCRIPT_SMOKE_TEST.md) |
| 迁移数据或核对兼容性 | [备份格式](migration/BACKUP_FORMAT_V1.md) · [旧包迁移](migration/1_2_0_PACKAGE_MIGRATION.md) · [迁移验证](migration/MIGRATION_TEST_PLAN.md) |
| 提交、发布和交接 | [开发工作流](DEVELOPMENT_WORKFLOW.md) · [版本与渠道](RELEASE_MODEL.md) · [发布说明](../release-notes/) · [第三方声明](../THIRD_PARTY_NOTICES.md) |

## 排查记录

- [UI 细节与退役实现清理结果](reports/2026-12-19-ui-residue-repair.md)说明多课表入口收敛、任务归属与备份修复、图标替换和验证结果。
- [UI 细节、业务耦合与退役代码排查](reports/2026-12-19-ui-residue-audit.md)逐项核对 Gemini 反馈，记录 9 组离线实验发现、三套多课表入口、退役实现和[Compose 参数复查表](reports/2026-12-19-ui-residue-inventory.md)。
- [UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md)列出当前实施顺序、各批验收场景和暂缓处理的底层风险。
- [Neon 重构后复核与下一步](reports/2026-12-18-post-neon-review.md)对照五条链路的实际变化，附 AI 导入确认串用的复现用例、快速设置保存风险和分批验收计划。
- [重构评估与建议](reports/2026-12-17-refactor-assessment.md)对照正式版和上轮架构调整前后的文件、函数与依赖，附[91 个文件复查表](reports/2026-12-17-refactor-inventory.md)及重复片段位置。
- [课表核对、Dock 和应用架构回归](reports/2026-12-17-review-flow.md)记录分周差异合并、默认全选、底栏阴影和独立 AI 模块的验证结果。
- [AI 对话进度和教务导入重构](reports/2026-12-16-conversation.md)记录实际工具回合、进度展示、重复计算和页面切换保护。
- [引导、导入和课表界面重构](reports/2026-12-16-ui-perf.md)记录动画重组、周组件冲突分组、截图对照及本地恢复点。
- [课表与 AI 导入重构](reports/2026-12-16-refactor.md)记录日周课表的共用规则、导入历史回归、测试范围与本地回退方法。
- [首页视觉拆分记录](reports/2026-12-15-home-visuals.md)列出首页的八个拆分阶段、恢复引用、回退验证及双外观验收路径。
- [正式基线审计](reports/2026-12-14-sleepdown-audit.md)和[架构、COUI 渲染调查](reports/2026-12-14-architecture-and-coui-rendering.md)记录了原始问题，修复进度以[交接页](AI_HANDOFF.md)为准。
- [稳定性与清理](reports/2026-12-15-stability.md)、[分层与双外观](reports/2026-12-15-architecture.md)、[助理与导入回合](reports/2026-12-15-agent-loop.md)分别记录对应阶段的实现和验收范围。
- [可维护性复查](reports/2026-12-15-maintainability.md)对照正式版和本轮前后代码，记录教务核对写入修复、目录归并、测试覆盖与下一轮优先级。

长期约定写入对应指南。交接页只更新当前状态，专项报告保留可复用的证据。需要查找已清理的历史记录时，可用 `git log -- docs/文件名` 定位旧版本。
