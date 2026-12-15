# 当前工作交接

更新于 2026-12-15。接手先读[协作约定](../AGENTS.md)，核对 `git status -sb`、`git log -5 --oneline` 和 `git worktree list`。指南按[文档索引](README.md)查找。

## 目标和范围

- 本地分支 `codex/sleepdown-stability` 从用户指定的正式标签 `v2.0.5.2`（`78438e5d`）派生。当前工作为拆分实现、清理仓库、整理文档和交接。
- 按本会话要求保持 COUI 与液态玻璃的既有外观，尽量跟随上游。AI 工作过程展示按用户追加要求调整。着色器冷缓存、融球和预热优化暂缓，原引导预热保留。
- 本分支的实现只在本地提交，未推送、开 PR、合并、安装或发布。此前的分支清理授权不延伸到其他远端操作。

## 已完成

| 范围 | 代码与验收入口 |
| --- | --- |
| 恢复与教务提交、课程编辑、备份和组件 | [稳定性记录](reports/2026-12-15-stability.md)。本分支 Room 50 → 51 只增加本地提交凭据，备份格式仍为 V1。 |
| 包边界与两套外观 | [架构记录](reports/2026-12-15-architecture.md)。应用组件在 `ui`，基础协议在 `core/ui`，材质走 `platform/coloros` 和 `glass`。历史循环依赖豁免已移除。 |
| 课程、首页导入、助理和 AI 导入 | `b207606c`、`76cf5bac`、`ac2baabf`。助理共用 `AgentDecisionLoop`，导入使用 `AiImportLoop`，对话工作记录归 `feature/conversation`。见[回合与验收](reports/2026-12-15-agent-loop.md)。 |
| 课表管理与作息 | `04d0b82f` 拆出查询、配置映射与作息事务。`ee0311b4` 分离首页切表、预览和快速设置，统一短口令、JSON 和 ICS 分享，移除课表名调试日志。`595e6a74` 校准设置与补课测试。见[项目结构](architecture/PROJECT_STRUCTURE.md)。 |

## 本轮验收与待办

- 架构检查覆盖 758 个生产文件，违规依赖、循环边均为 0。检查器自测 20 项通过。`:app:compileGithubReleaseKotlin` 通过。已清理本轮 6 个生成目录、3 份日志与 2 张测试截图，文件合计 301,532,231 字节。
- 首次定向测试发现旧设置文案、COUI 能力开关和补课投影断言未对齐。修正后两类 23 项通过。最终 `:app:testGithubDebugUnitTest` 定向 37 类 394 项全通过，0 跳过，覆盖 Room 读写、切表、作息、备份、导入、补课及 Robolectric 设置页。
- 与正式标签比较，主资源、Manifest、COUI-Kit、Kyant Backdrop 和应用玻璃目录无差异。本轮未改 Room schema。对照 `f8063995`，静态周预览与快速设置的组件正文一致，首页切换的动画时长和缓动曲线一致。尚未逐帧对比真机双外观、验证真机升级或连接真实 AI 服务、教务与网盘。
- 实机优先核对多课表快速切换、取消与应用、新建、删除、快速设置返回及三种分享，再看双外观的明暗主题、壁纸、旋转与动画中断。首页根节点仍集中导航与叠层协调，后续按独立会话拆分，保留动画与退出交接的完整性。

## 本机恢复信息

- 当前工作树和相邻 `CourseSchedule-shortcode-pr`（`3478522e`，稀疏检出）仍登记。此前自动审批拒绝移动相邻私有配置、移除其登记、清理旧空目录和两份旧 Python 缓存。保留原文件和已有 stash，不触碰私有后端。
- 清理前的 26 个本地分支见 `refs/sleepdown-recovery/local/<原名>`。远端引用备份见 `refs/sleepdown-recovery/{origin,gitee}/<原名>`。旧引导页未提交内容见 `refs/sleepdown-recovery/first-launch-uncommitted`（`0256e53c`）。此前 GitHub 清理了 `codex/coui-settings-migration`、`codex/morph-render-budget-design`，Gitee 清理了后者。保留发布标签、开放 PR 与归档分支。
- 本轮移除 184 份过时记录，保留 41 份独立发布说明。旧交接和已删报告可用 `git show f8063995:docs/AI_HANDOFF.md` 或相应路径查阅。旧记录仅供追溯，接续时直接更新本页当前状态。
