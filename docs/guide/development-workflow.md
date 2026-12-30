# 开发、CI 与发布规范

## 1. 分支模型

- **`main` 是唯一持续开发与发布基线**；历史 `develop`、`exp` 与 `-expN` 分支已退役。
- 所有普通功能、Bug 修复与文档重构均从当前 `main` 派生短期分支（默认 `codex/<topic>` 前缀），通过 Pull Request 合入 `main`。
- 一次改动围绕单一明确目标组织；同轮追加的不同子主题保持清晰、可独立回退的提交边界，不混入无关格式化或任务外改动。

## 2. CI 质量门禁（`.github/workflows/pr-checks.yml`）

[工作流](../../.github/workflows/pr-checks.yml) 在可评审 PR 和推送到 `main` 时运行。Draft 转为 Ready 后触发检查。[本地复现命令](getting-started.md) 与 CI 使用相同的 Gradle 入口。

| 检查 | 运行条件与通过标准 |
| --- | --- |
| `PR scope` | 检查 Git 跟踪路径与差异空白，验证架构、中英文资源、文档、官网产物、Python 工具和教务桥接脚本。使用完整 PR 差异判断 Android 范围，删除与移出模块的文件也计入。 |
| `Android compile and tests` | Android 或构建相关变更运行 [`:ciVerify`](../../build.gradle.kts)，编译 Release Kotlin 和设备测试，执行主应用、`:agent-runtime`、`:schedule-domain`、`:sleepdown-backdrop`、`:coloros-wakeup-proxy` 的全量 JVM 测试。需要打包时使用包含以上任务及 `:app:assembleDebug` 的 `:ciCheck`。失败时上传 JUnit 报告并在摘要列出失败用例名。PR 只读 Gradle 缓存。 |
| `PR checks` | 范围检查必须成功。仅明确无需 Android 的变更可跳过该任务。结果缺失、执行失败或取消均不能作为成功依据。 |

普通源码 PR 的 Android 变更全部位于上述模块的 `src/<源集>/java` 或 `src/<源集>/kotlin` 且均为 Kotlin 或 Java 源码时，省去 Debug APK 组装。资源、Manifest、依赖、第三方库、构建配置、未知 Android 输入及混合改动仍打包。触发 Android 检查的 `main` 推送、首次推送或缺少基线时均走完整打包。具体路径判定见 [pr_scope.py](../../.github/scripts/pr_scope.py)。

Android 任务先按[预取脚本](../../.github/scripts/prefetch_robolectric_sdks.py)固定的 SHA-256 校验 `~/.m2/repository` 中的 Robolectric `android-all-instrumented`。缺失或损坏时优先从 Google 的 Maven Central 镜像下载，遇到限流、网络错误或校验失败立即换源，所有源都失败后才退避，最多三轮。校验通过后再原子替换缓存。升级 Robolectric 或新增测试 SDK 时同步核对版本表和 Maven Central 发布的校验值。

Gradle 遇到失败即停止。仅当 Maven Central 下载 Gradle 依赖返回 HTTP 429，或日志出现 Robolectric `MavenArtifactFetcher` / SDK jar 下载失败时，等待 30 秒后在同一工作目录重试一次。编译、测试或依赖校验失败直接查看对应步骤的首个错误。

Gradle 成功后才汇总 JVM 用例数量，任一模块没有通过的用例、出现失败或缺少实际通过的 SQLite 迁移测试都会阻断检查。设备测试只编译，真机结果单独记录。GitHub Pages 通过独立工作流发布，[生成脚本](../../scripts/check_repository.py) 只复制公开页面和资源。

### 评审与合并

- 外部贡献从 Fork 提交，维护者使用仓库内短期分支。准备好后将 Draft 转为可评审的 PR，在描述中写明改动范围、验证依据和未验证项。评审意见和修订保留在原 PR。
- `.github/CODEOWNERS` 将外部贡献交给仓主审核。分支保护要求一次代码所有者批准，新代码使旧批准失效。当前只有仓主有写权限，仓主本人提交的 PR 沿用管理员评审豁免，不自审。合并他人贡献前，仓主须在 GitHub 提交实际评审。
- `main` 另设对管理员同样生效的规则集。所有变更经过 PR，解决评审讨论，基于最新主线通过 GitHub Actions 的 `PR checks` 才能合并。禁止强推或删除主线。基线变化时更新 PR 分支并等待新结果。
- 合并前对照最新 head、完整差异、评审记录与检查结果。发布 PR 使用合并提交保留祖先关系，核对合并后的 `main` 检查通过后再创建正式标签与发行版。

### 测试与清理

- 以仍需防止的故障判断测试价值。修复先补可复现输入，使用具体结果断言。迁移、备份、跨周保存、提醒和设备兼容用例要能说明保护的场景。
- 删除退役实现专属用例。重复场景合并前核对输入、断言和运行环境。临时样本改为可复现的合成数据，确实依赖外部样本的用例显式标为跳过。
- 失败先定位原因，不通过过滤测试类、放宽断言或忽略失败获得绿灯。仓库不收纳私人数据、构建产物和临时验收文件。

## 3. 版本号与发布基线

- 主应用的版本名与版本号统一在 `app/build.gradle.kts` 维护。应用内当前版本从 `BuildConfig.VERSION_NAME` 读取，去掉本地教务测试后缀。
- 独立课程组件由 `coloros-wakeup-proxy/build.gradle.kts` 定义版本，与主应用共享 Release 签名证书。
- **更新日志维护**：
  - 发版时补齐 `app/src/main/assets/release-notes/v<version>.md` 与根目录 `CHANGELOG.md`。在 `ChangelogSettingsScreen.kt` 中把原当前版加入历史列表，核对 `CollapsibleChangelogRow.kt` 的发布日期。测试会检查列出的版本是否重复、日志是否能读出条目，以及历史页能否切换版本。
  - Beta 期间保留本轮各 Beta 的独立日志；正式版发布时归并本轮 Beta 内容并移除已撤回改动。
- **发布验收清单**：
  1. 核对 PR 最新提交与合入后的 `main` 检查结果，确认待发布源码与已通过的提交一致且工作树干净。
  2. 本地执行完整签名 `:app:assembleRelease`（启用 R8、资源压缩与 `lintVitalRelease`），并通过 [scripts/report_apk_size.py](../../scripts/report_apk_size.py) 对照基线 [scripts/apk-size-baseline.json](../../scripts/apk-size-baseline.json) 核对 Release APK 分项体积增量（不在 Debug 包上比较体积）；
  3. 同步发布至 GitHub Releases 与 Gitee Releases，并回读核验公开下载产物的字节大小与 SHA-256；
  4. 核对版本标签、发布页与主线的对应关系，在发布 PR 记录验证结论。
