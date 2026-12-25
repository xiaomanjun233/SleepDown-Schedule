# SleepDown 开发文档中心

> 维护原则：规范类文档（第 1–4 节）直接描述**当前架构、模块边界与设计契约**，不按日期追加流水账；阶段调查与历史验证统一留在 `docs/reports/` 归档。事实来源以当前代码、构建配置、Manifest 与实机行为为准。

首次参与开发请先阅读 [项目介绍](../README.md) 与 [贡献指南](../CONTRIBUTING.md)；接续开发请先阅读 [协作约定](../AGENTS.md) 与 [当前交接](AI_HANDOFF.md)，再核对工作树、分支与代码。

---

## 1. 架构与模块规范（Normative）

| 文档 | 覆盖范围 |
| --- | --- |
| [项目结构与模块边界](architecture/PROJECT_STRUCTURE.md) | 仓库多模块结构（`:app`、`:sleepdown-backdrop`、`:sleepdown-coui`、`:schedule-domain`、`:agent-runtime`）、包依赖方向与稳定 Android 入口 |
| [代码组织与架构检查](architecture/CODE_ORGANIZATION.md) | 职责边界、拆分规则与 `scripts/check_architecture.py` 自动化校验 |
| [功能地图与代码入口](FEATURE_MAP.md) | 按用户功能定位源码目录与专题规范 |
| [课程时间模型与 Room 迁移](architecture/COURSE_TIME_MODEL.md) | 课程原始时间、节次映射与连续数据库迁移契约 |
| [校园生活架构规范](architecture/CAMPUS_LIFE.md) | 校园控制中心下拉状态机、功能包运行时、成绩/学分/考试、课表自动刷新与渲染约束 |

## 2. 视觉、设计系统与动效（Visual & Motion）

| 文档 | 覆盖范围 |
| --- | --- |
| [SleepDown 设计系统](architecture/SLEEPDOWN_DESIGN_SYSTEM.md) | 公共 Token、二级页壳、双视效装配、`AppOverlayHost`、COUI-Kit Popup/级联菜单、Dialog/Picker/QuickSheet 与 IME 契约 |
| [凝光（Glow）与 COUI-Kit 规范](architecture/GLOW_FRAMEWORK.md) | 凝光材质装配、应用内开关控制策略（不随系统省电自动关闭）、公共控件协议与采样生命周期 |
| [COUI-Kit 源码接入架构](../third_party/coui-kit/SLEEPDOWN_INTEGRATION.md) | `:sleepdown-coui` 上游基线、本地扩展、Popup 菜单引擎与回弹工厂 |
| [液态玻璃与 Backdrop 渲染框架](performance/LIQUID_GLASS_FRAMEWORK.md) | `:sleepdown-backdrop` 与 `glass/` 采样域、大玻璃与分组策略、同 Activity Morph 控制器 |
| [动效维护入口](architecture/MOTION_MAINTENANCE.md) | 首页、校园生活、课程编辑、Popup、横屏分栏与跨 Activity 动效参数与释放时机 |
| [跨 Activity 转场框架](TRANSITION_FRAMEWORK.md) | 金标 `SharedViewKit` 能力查询、逐路线门控、渠道隔离与 Legacy 回退 |
| [性能与视觉基线](PERFORMANCE_VISUAL_BASELINE.md) | 性能优化不可破坏的视觉不变量、参考场景与性能门槛 |

## 3. 业务功能与 AI 专项（Features & AI）

| 文档 | 覆盖范围 |
| --- | --- |
| [节次与作息方案指南](PERIOD_SCHEMES_GUIDE.md) | 通用作息库、直接时间线编辑、分段起点与课程重映射 |
| [课程勿扰规范](COURSE_QUIET_HOURS.md) | `AutomaticZenRule` 自动勿扰、媒体音量联动与权限引导 |
| [AI 任务运行框架](ai/AGENT_HARNESS.md) | 独立 `:agent-runtime` 回合循环、工具回执与输入队列 |
| [今日助手工具与提示词规范](architecture/DAY_AGENT_RUNTIME.md) | 今日助手请求阶段、工具生命周期、自检与本地写入原语 |
| [AI 文件导入与预览确认](ai/AI_FILE_IMPORT.md) | 多模态文件解析、格式修复上限、预览与确认写入边界 |
| [AI 教务脚本冒烟测试](ai/AI_SCRIPT_SMOKE_TEST.md) | 教务适配脚本本地验证入口 |
| [ChatGPT 账号登录规范](ai/CHATGPT_SIGN_IN.md) | OAuth 授权、会话管理与 Responses 传输约定 |

## 4. 数据兼容、迁移与发布（Data & Release）

| 文档 | 覆盖范围 |
| --- | --- |
| [备份格式 V1](migration/BACKUP_FORMAT_V1.md) | `.sleepdown` 备份 Schema、版本兼容与敏感字段排除规则 |
| [1.2.0 旧包迁移指南](migration/1_2_0_PACKAGE_MIGRATION.md) | 旧身份 `com.example.courseschedule` 经 `.sleepdown` 迁移链路 |
| [迁移测试计划](migration/MIGRATION_TEST_PLAN.md) · [持久化审计](migration/PERSISTENCE_AUDIT.md) · [签名审计](migration/RELEASE_SIGNING_AUDIT.md) | Room 连续迁移验证、持久化盘点与发布签名核对 |
| [开发、提交、PR 与合并规范](DEVELOPMENT_WORKFLOW.md) | 分支策略、提交范围、CI 检查、评审合并与交接维护 |
| [版本基线与发布模型](RELEASE_MODEL.md) | `main` 主线、`github` / `store` 渠道差异、版本编号与发布核对 |
| [发布说明目录](../release-notes/) · [第三方声明](../THIRD_PARTY_NOTICES.md) · [补丁说明](../patches/README.md) | 历代用户更新日志、第三方开源许可与上游差异说明 |

---

## 5. 历史调查与阶段报告（Archive / Reports）

> 以下带日期的文档记录当时调查结论与验证证据，**不自动构成当前任务的全局约束**；长期规则统一沉淀到上方第 1–4 节的现行规范中。

- **UI、架构与渲染复盘**：[2026-12-19 清理结果](reports/2026-12-19-ui-residue-repair.md) · [2026-12-19 排查](reports/2026-12-19-ui-residue-audit.md) · [2026-12-18 UI 解耦](reports/2026-12-18-ui-decoupling.md) · [2026-12-17 重构评估](reports/2026-12-17-refactor-assessment.md) · [2026-12-15 分层与双外观](reports/2026-12-15-architecture.md) · [2026-12-14 正式基线审计](reports/2026-12-14-sleepdown-audit.md) · [2026-11-11 首页渲染架构](reports/2026-11-11-home-render-architecture.md)
- **功能与专项排查**：[2026-12-17 课表核对与 Dock](reports/2026-12-17-review-flow.md) · [2026-12-16 AI 对话重构](reports/2026-12-16-conversation.md) · [2026-12-15 助理与导入回合](reports/2026-12-15-agent-loop.md) · [2026-11-13 图标审计](reports/2026-11-13-coui-icon-audit.md) · [2026-10-21 SharedViewKit 接入](reports/2026-10-21-sharedviewkit-integration-audit.md) · [2026-10-18 玻璃对齐](reports/2026-10-18-nexio-glass-parity.md) · [2026-09-22 自动刷新](reports/2026-09-22-auto-refresh-beta9.md)
- **历史性能与横屏记录**：`docs/performance/2026-09-*.md`、`docs/2026-10-01-pad-landscape-nexio-review.md`、`docs/2026-10-02-landscape-overhaul.md`、[早期 Beta 历史](EARLY_BETA_HISTORY.md)、[历史实验分支说明](EXP_BRANCH_AND_RELEASES.md)

如需追踪已精简的历史版本，请使用 `git log -- docs/<文件名>` 查阅。
