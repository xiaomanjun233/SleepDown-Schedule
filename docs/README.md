# SleepDown-Schedule 开发文档

本目录维护 SleepDown 课程表的**现行技术规范与模块文档**（参考 COUI-Kit 文档组织标准）。所有文档均以当前仓库代码、构建配置、Manifest 与自动化检查为事实来源，不堆叠带日期的单次排查报告。

- 首次参与开发请先阅读 [项目介绍](../README.md) 与 [快速开始](guide/getting-started.md)。
- 参与代码贡献与 AI 协作请先阅读 [协作约定](../AGENTS.md)、[贡献指南](../CONTRIBUTING.md) 与 [当前交接](AI_HANDOFF.md)。

## 文档总览

### 入门与规范（`docs/guide/`）

| 文档 | 说明 |
| :--- | :--- |
| [快速开始](guide/getting-started.md) | 本地构建环境、JDK / Gradle 配置、Debug 与 Release 打包及静态校验 |
| [兼容要求](guide/compatibility.md) | Android 版本与视觉能力门槛、运行期降级机制及旧包迁移 |
| [开发、CI 与发布规范](guide/development-workflow.md) | `main` 主线策略、CI 绿灯门禁、PR 合并、版本号与双平台发布核对 |
| [文档维护规范](guide/documentation-spec.md) | 目录分类、命名约定、现行事实原则与死链校验规则 |

### 专题目录

| 入口 | 常见问题 |
| --- | --- |
| [架构、数据与安全](architecture/README.md) | 模块依赖、课程时间、Room 升级、备份、隐私与网络边界 |
| [视觉与动效](visual/README.md) | 公共控件、凝光、液态玻璃、背景采样与转场 |
| [业务功能](features/README.md) | 校园生活、教务导入、AI、提醒、小组件与厂商联动 |

### 其他常用入口

- [当前工作交接](AI_HANDOFF.md) — 活跃分支、最新基线与进行中待办（活页维护）
- [更新记录](../CHANGELOG.md) — 主线正式版本摘要（完整发版说明见 GitHub / Gitee Releases）
- [第三方开源许可与声明](../THIRD_PARTY_NOTICES.md) — 内建模块与外部依赖许可归属
