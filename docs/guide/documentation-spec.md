# 文档维护规范

本规范参考 `ItosEO/COUI-Kit` 的文档体系标准制定，用于保持仓库文档长期简洁、准确且易于检索。

## 1. 目录与命名规则

| 目录 | 职责 | 命名规则 |
| :--- | :--- | :--- |
| `docs/guide/` | 开发入门、环境兼容、CI 与发布规范、文档规范 | 全小写 `kebab-case.md` |
| `docs/architecture/` | 模块划分、时间模型、数据持久化与安全合规边界 | 全小写 `kebab-case.md` + `README.md` |
| `docs/visual/` | 设计系统、凝光/COUI-Kit、液态玻璃与动效转场 | 全小写 `kebab-case.md` + `README.md` |
| `docs/features/` | 校园生活、教务导入、AI 助理、提醒与厂商联动 | 全小写 `kebab-case.md` + `README.md` |
| `docs/AI_HANDOFF.md` | 当前活跃分支、最新基线与进行中待办（活页） | 固定文件名 |
| `docs/images/readme/` | 根目录 `README.md` 实际引用的截图与图标 | 仅保留在用素材 |

## 2. 核心原则

1. **只记录现行架构与契约**：正文以现在时态描述“当前代码如何工作、边界是什么、为什么这样设计”，不在正文里追加带日期的更新流水账。
2. **禁止在 `docs/` 堆积单次调查报告**：临时诊断、重构清单、性能压测流水与验收草稿留在 PR 描述、Commit 信息或本地临时目录，**不得**提交为 `docs/reports/YYYY-MM-DD-*.md` 或 `docs/performance/YYYY-MM-DD-*.md`。
3. **单点真源，避免过期数字**：版本号、Room 版本、依赖版本与组件清单以 `build.gradle.kts`、`AndroidManifest.xml` 与 `app/schemas/` 为准；文档只在必要处引用，避免跨多处重复手抄导致失步。
4. **`AI_HANDOFF.md` 活页上限**：`docs/AI_HANDOFF.md` 始终控制在 **120 行以内**。新交付完成后覆盖旧的已完成记录，仅保留最近一次发布基线与当前未结束任务（历史记录通过 `git log` 追溯）。
5. **本地链接**　移动或删除资料后，在仓库根目录运行 `python3 scripts/check_repository.py`。检查范围包括 Markdown 常用相对文件链接、README 图片、交接行数和官网静态资源。脚本区分路径大小写，不请求外部站点。
6. **图文配套精简**：删除或替换截图时同步清理旧图片，不留零引用大文件。
