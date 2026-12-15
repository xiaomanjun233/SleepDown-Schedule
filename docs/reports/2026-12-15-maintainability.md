# SleepDown 可维护性复查 · 2026-12-15

评估对象是本地 `codex/sleepdown-stability`。本次从 `f483e492` 接续，代码验证点为 `958e1d94`。参照正式标签 `v2.0.5.2` 观察累计变化。当前分支与 `origin/main` 已分叉，下文不代表线上版本。

## 结论

**可以沿现有分层继续开发，首页和导入仍需要重点评审。** 分层检查已消除历史循环豁免，读写入口有明确分工。主要风险集中在一次修改可能同时影响多少流程，以及错误数据能否通过最后一次写入检查。此次确实复现了一处教务核对边界问题，也发现之前只跑单元测试遗漏了设备测试的编译失败。

| 观察项 | 正式标签 | 本次开始 | 本次完成 |
| --- | ---: | ---: | ---: |
| Android 主包 Kotlin / Java 文件 | 696 | 747 | 752 |
| 至少 1,000 行的文件 | 25 | 21 | 20 |
| 至少 1,500 行的文件 | 6 | 4 | 4 |
| `ScheduleAppUi.kt` 行数 | 4,443 | 3,743 | 3,743 |
| `ScheduleRepository.kt` 行数 | 1,681 | 612 | 506 |
| 这个文件直接包含的 `database.withTransaction` 调用 | 50 | 19 | 16 |
| `AiHttp.kt` 行数 | 1,100 | 1,100 | 449 |

行数按 Git 文件内容的 `splitlines()` 统计，限 [main 主包](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/)。仓库类仅统计自身，移动到专职类的事务仍然执行。主包本次从 157,273 行变为 157,361 行。判断收益要看数据校验、职责和测试，不能从文件缩短推断运行更快。

## 这轮处理了什么

| 优先级 | 证据及影响 | 处理结果 |
| --- | --- | --- |
| 高 · 教务刷新写入 | [原验证用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/AutoRefreshReviewRepositoryTest.kt) 构造引用不存在节次的待核对课程。原逻辑调用投影函数后丢弃了结果，Room 会接受这条无可用铃声的记录。复现范围是仓库写入入口，未观察到真实学校返回此数据。 | [导入事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/ScheduleImportTransactions.kt) 在任何删改前调用[时间校验](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleRefreshReview.kt)。只校验新课和变化的课程，按有效周核对日期作息。拒绝重复指定同一已有行。失败后原课、学期与提交凭据保持不变，可更正后重试。 |
| 高 · 刷新职责 | 已通查调用点。旧的 `importDraftForSchedule` 可按绑定 ID 整表替换，当前后台和浏览器流程都先暂存差异，旧方法没有调用方。 | 移除旧写入入口。明确确认的手动导入仍能新建或覆盖课表。自动刷新经 `applyReviewedRefresh` 写入，保留事务内的旧稿检查和防重复提交。 |
| 中 · 测试有效性 | 旧设备测试仍从 `feature.agent` 引用四个已经迁移的类型。普通 Debug 单元测试不会编译此源码集。 | 修正指向 `domain.agent` 和 `model.agent` 的导入。[PR 工作流](../../.github/workflows/pr-checks.yml) 增加设备测试编译、网址策略和课表刷新定向测试。 |
| 中 · 协议与目录 | HTTP 请求、两套流式协议、最终正文解析原在同一文件。教务网址规则分别放在资源拦截、登录历史和本地适配代码中。 | 两种流式协议各有独立组装器，共用 `AiProviderResponse`，移除无调用的旧请求函数。[教务浏览器包](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/web/) 集中管理网址、WebView、资源与网络记录。严格来源匹配和浏览器来源判断仍保留各自语义。 |

仓库受版本管理的顶层条目从 31 减至 25。第三方模块及许可归到 `third_party/`，Gradle 工程名、上游代码和许可正文不变。四张原稿归入已有的 `app/src/main/icon-artwork/`。旧 `make_icons.py` 使用固定机器路径并生成不再使用的 PNG，已退役。当前裁切工具在临时目录生成的 20 张 WebP 与现有资源逐字节一致。

## 下一轮优先级

1. **先看首页退出与返回。** 在 `f483e492` 对 `app/src/main/java` 最近 200 个非合并提交按路径计数，[首页根文件](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt) 被改动 44 次，仍有 34 处 `LaunchedEffect`。先记录设置页拦截返回、跳过保存、确认保存和取消的状态转移。涉及叠层和动画交接的拆分应配合两种外观的设备对照。
2. **按使用者分离导入依赖。** [架构检查器](../../scripts/check_architecture.py) 记录了 37 对单向功能依赖，5 个其他功能的 31 个文件引用 `feature.importing`，其中助理占 13 个。导入根包从 80 个文件降到 73 个。下一步优先核对助理实际依赖的协议和工作区接口，避免引入导入与助理的双向依赖。
3. **按风险决定是否拆分。** [首次引导](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingPages.kt) 有 2,510 行，同一窗口内只改过 2 次。[迁移账本](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/AppDatabaseMigrations.kt) 有 1,361 行，需要保留版本连续性。两者优先级均低于首页和导入。

## 验证范围

- 架构脚本覆盖含渠道在内的 763 个生产文件，禁止依赖和循环边均为 0，检查器 20 项自测通过。统计以目录和一级功能包为节点。包内循环、反射和字符串模板中的引用仍需审查。
- Debug 定向测试 46 类 474 项通过，0 失败、0 错误、0 跳过。包括 Room、作息、教务核对、WebView、ICS、AI 协议、助理工具、玻璃、凝光与首页几何。设备测试源码编译通过。
- `:app:assembleGithubRelease` 完成 Kotlin 编译、R8、资源压缩、lintVital 和打包。`apksigner verify` 验证通过，包名 `com.xiaomanjun.sleepdownschedule`，版本 `2.0.5.2`（43）。这是本地构建，未发布。
- 对照 `f483e492`，资源、Manifest、Room schema、首页、两套材质和跨页转场无变化。Kyant 和许可目录迁移前后的 Git 树标识一致。教务页面、后台调用方与工作区等 7 个文件去掉导入后正文一致。拆分前后 33 个现用 HTTP 与响应声明的主体一致。
- 本轮没有安装或连接真机，没有运行真实学校登录和在线模型请求。未做逐帧对照、耗时或内存测量。
