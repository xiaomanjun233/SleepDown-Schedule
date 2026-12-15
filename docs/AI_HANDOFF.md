# 当前工作交接

更新于 2026-12-15。接手先读[协作约定](../AGENTS.md)，核对 `git status -sb`、`git log -5 --oneline` 和 `git worktree list`。指南按[文档索引](README.md)查找。

## 目标和范围

- 本地分支 `codex/sleepdown-stability` 从用户指定的正式标签 `v2.0.5.2`（`78438e5d`）派生。当前工作为拆分实现、清理仓库、整理文档和交接。
- 按本会话要求保持 COUI 与液态玻璃的既有外观，尽量跟随上游。AI 工作过程展示按用户追加要求调整。着色器冷缓存、融球和预热优化暂缓，原引导预热保留。
- 本分支的实现只在本地提交，未推送、开 PR、合并、安装或发布。此前的分支清理授权不延伸到其他远端操作。
- 本轮用户要求复查并继续梳理代码，可按需要整理目录，明确要求保持视觉效果。沿同一未合并分支从 `f483e492` 续做。已 fetch 核对 `origin/main` 为 `52854b35`，没有并入其三个独有提交。
- 后续用户同意继续修复，尽量保留视觉效果，由用户做最终视觉验收。从 `84163b49` 续做首页退出、返回和横屏编辑交接。未要求安装或发布。
- 上轮要求优先大幅拆分视觉代码，每个阶段可回滚，尽量保持现有画面。沿当前分支从 `7d061bb0` 继续，用户保留最终视觉验收。本轮未授权推送、安装或发布。

- 用户反馈上轮重构后未发现视觉变化，要求继续拆分，并把目录整理到按功能容易查找。本轮从 `a91c2647` 继续，保留 Android 固定目录、组件身份与数据库结构。各阶段可按顺序回退，最终视觉验收仍由用户进行。

## 已完成

| 范围 | 代码与验收入口 |
| --- | --- |
| 恢复与教务提交、课程编辑、备份和组件 | [稳定性记录](reports/2026-12-15-stability.md)。本分支 Room 50 → 51 只增加本地提交凭据，备份格式仍为 V1。 |
| 包边界与两套外观 | [架构记录](reports/2026-12-15-architecture.md)。应用组件在 `ui`，基础协议在 `core/ui`，材质走 `platform/coloros` 和 `glass`。历史循环依赖豁免已移除。 |
| 课程、首页导入、助理和 AI 导入 | `b207606c`、`76cf5bac`、`ac2baabf`。助理共用 `AgentDecisionLoop`，导入使用 `AiImportLoop`，对话工作记录归 `feature/conversation`。见[回合与验收](reports/2026-12-15-agent-loop.md)。 |
| 课表管理与作息 | `04d0b82f` 拆出查询、配置映射与作息事务。`ee0311b4` 分离首页切表、预览和快速设置，统一短口令、JSON 和 ICS 分享，移除课表名调试日志。`595e6a74` 校准设置与补课测试。见[项目结构](architecture/PROJECT_STRUCTURE.md)。 |
| 导入与目录复查 | `ed489bcd` 统一第三方目录、归档图标原稿。`bf96d9b6` 分离导入事务，移除无人调用的旧覆盖入口。`211f57be` 整理教务 WebView，`40b28ede` 分离两种流式协议和结果解析。`218e5a0b` 修复核对写入，`958e1d94` 修复设备测试编译并补 CI。详见[可维护性复查](reports/2026-12-15-maintainability.md)。 |
| 首页退出与返回 | `a701b161` 统一设置退出决定，`00627b86` 修正更新备用下载入口，`7eb1f891` 分离导航与次级页面装配，`d2e39a1b` 隔离外部日历读取与请求清理，`35f9b090` 修复横屏课程草稿残留和隐藏导入历史拦截返回。见[复现与验收](reports/2026-12-15-maintainability.md#首页退出与返回)。 |

## 首页状态与目录整理

- [按功能找代码](../README.md#按功能找代码)提供首页、功能、数据和测试的中文链接。[七类首页目录](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)同步测试包和 PR 选择器，架构检查开始覆盖首页子目录间的循环引用。首页入口从 1,927 行减到 1,508 行。
- 应用源码截止 `6c056ce2`。五阶段 Kotlin 编译通过，架构检查 794 个文件，违规依赖和循环边均为 0。检查器自测 21 项、定向测试 54 类 361 项通过。Robolectric 依赖下载停滞后，使用已核验的本机 Maven 缓存重跑成功。签名 Release 构建通过，标准输出 APK 的证书、Manifest、资源表和全部 `res/` 条目与上轮一致。
- 整理前的包保存在 `tmp/sleepdown-visual-before-a91c2647.apk`。本地恢复引用为 `refs/sleepdown-recovery/home-state/`。各阶段、逆序回退方法和真机复验要点见[首页状态与目录整理](reports/2026-12-15-home-state.md)。本轮未安装、推送或发布。

## 上轮首页视觉拆分与验收

- 应用代码分八个阶段提交至 `2269e02b`，`9dad73a4` 将三个新增测试类纳入 PR 检查。首页根入口从 3,653 行减至 1,927 行。图层和窗口交接装配归 `app/ui/home/`，见[项目结构](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)。
- 每阶段 Release Kotlin 编译通过。最终架构检查 787 个生产文件，违规依赖和循环边均为 0。定向测试 50 类 334 项通过，无跳过。签名包与旧包的证书、Manifest、资源表和全部 `res/` 条目一致。尚未实机逐帧对比两套外观。
- 本地恢复引用为 `refs/sleepdown-recovery/architecture/`。已在临时索引逆序核对每个应用代码阶段的完整树。各提交、回退办法、对照 APK、校验值和重点验收场景见[首页视觉拆分记录](reports/2026-12-15-home-visuals.md)。当时的标准输出 APK 对应 `9dad73a4`，此前签名包保留在本地 `tmp/sleepdown-visual-before-7d061bb0.apk`。

## 上轮验收与待办

- `35f9b090` 架构检查覆盖 766 个生产文件，违规依赖、循环边均为 0，检查器自测 20 项通过。定向 `:app:testGithubDebugUnitTest` 共 21 类 174 项通过，无跳过。含 5 个新增测试类，已加到 PR 检查。此前 `958e1d94` 的 46 类 474 项定向测试、设备测试源码编译和签名 Release 均通过。两批有重叠。
- `35f9b090` 的 `:app:assembleGithubRelease` 成功，标准输出 `app/build/outputs/apk/github/release/app-github-release.apk` 已通过签名验证。版本 2.0.5.2（43），未安装、未发布。文件校验值见[可维护性复查](reports/2026-12-15-maintainability.md#本地验证)。
- 对照 `84163b49`，资源、Manifest、Room schema、凝光、玻璃和转场实现未改。保留原有首页次级页面转场、跳周、课表选择和导入揭示时序。横屏课程管理退场后释放编辑器，重进时重建。用户实机优先核对两套外观的设置保存与取消、课程管理重进、导入历史返回和外部日历分享，留意转场中断、闪动和重进首帧。
- 此前待实机核对的多课表快速切换、取消与应用、新建、删除、快速设置返回及三种分享仍保留。尚未逐帧对比真机双外观、验证真机升级或连接真实 AI 服务、教务与网盘。

## 本机恢复信息

- 当前工作树和相邻 `CourseSchedule-shortcode-pr`（`3478522e`，稀疏检出）仍登记。相邻私有配置、旧 Python 缓存和已有 stash 均保留。此次仅清理本工作树下经核对为空的 `null/` 和 `PowerShell 7.6.10/` 两棵 JADX 目录，未动本地 Miuix 仓库、私有后端与任务外素材。
- 清理前的 26 个本地分支见 `refs/sleepdown-recovery/local/<原名>`。远端引用备份见 `refs/sleepdown-recovery/{origin,gitee}/<原名>`。旧引导页未提交内容见 `refs/sleepdown-recovery/first-launch-uncommitted`（`0256e53c`）。此前 GitHub 清理了 `codex/coui-settings-migration`、`codex/morph-render-budget-design`，Gitee 清理了后者。保留发布标签、开放 PR 与归档分支。
- 本轮移除 184 份过时记录，保留 41 份独立发布说明。旧交接和已删报告可用 `git show f8063995:docs/AI_HANDOFF.md` 或相应路径查阅。旧记录仅供追溯，接续时直接更新本页当前状态。
