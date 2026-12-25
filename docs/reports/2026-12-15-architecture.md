# SleepDown 架构整理与验收 · 2026-12-15

本地分支 `codex/sleepdown-stability` 从正式标签 `v2.0.5.2`（`78438e5d`）派生。[数据修复与清理](2026-12-15-stability.md)截至 `2a4e1e6e`。本阶段集中整理架构，沿用已引入的 Room 51。未引入后续 main、旧评审分支或上游 Kit 改动。按用户要求暂缓性能工作。

## 依赖检查结果

生产代码按层和一级功能包建图，原 39 条循环边全部解除，删除历史豁免表。进一步检查根包时发现，功能代码通过具体 Application 取得服务，Room 又从桌面组件功能包引用实体与 DAO。两处已拆开。当前检查覆盖 736 个 Kotlin/Java 生产文件，禁止依赖和循环边均为 0。

```text
应用装配 app
  ├─ 业务功能 feature/* ─┬─ 持久化 data ── 规则 domain ── 模型 model
  │                    └─ 公共组件 ui ── 玻璃 glass ── 基础能力 core
  ├─ 厂商适配 platform/coloros
  └─ 跨窗口转场 transition
```

图中列出主要方向。单向功能依赖仍然存在，例如助理使用导入工作区，导入通过应用提供的修订接口调用助理。规则见[代码组织](../architecture/CODE_ORGANIZATION.md)，具体入口见[项目结构](../architecture/PROJECT_STRUCTURE.md)。源码检查不覆盖反射、所有未限定名称、包内类循环或外部模块。另在 GitHub Debug 的应用类 JAR 中抽查编译后的包引用，保留旧组件包名的反馈与特殊课程 Activity 按 `app/entrypoints` 的装配职责归类。

## 后续修改入口

| 需求 | 修改入口与职责 |
| --- | --- |
| 改课程合并、刷新时保留时间 | `domain/course/CourseFragmentMerge.kt` 规划合并，`domain/schedule/AutoRefreshTiming.kt` 决定保留的时间。读取、校验和写入仍由 `ScheduleRepository` 控制事务。单周编辑移除独立的预删除分支，避免误删来源色板、待核对原因或原始时间数据不同的同位置课程。完整匹配时保留原有记录 ID |
| 改首页启动提示 | `app/ui/HomeLaunchPrompts.kt` 管理协议、权限、节假日、免费提示和公告。助理和节假日共用调休结果回调 |
| 改导入或助理 | 公共执行能力在 `core/ai`，对话呈现在 `feature/conversation`。导入只依赖 `AiDraftReviser`。删除已无调用的 PATCH_SCHEDULE 提示词、解析、请求与重复提供方代码，保留真实工作区协议 |
| 改助理发送与撤回 | `DayAgentService` 编排请求，天气、传输、用量与消息存储各有入口。首问、追加输入和最终答复由 `AgentDao.completeTurn` 核对输入并在同一事务提交状态与答复。撤回与提交共用锁。取消时收尾，旧消息清理跳过在途请求 |
| 改小组件 | 外观实体和默认值归 `model/widget`，读写归 `data/local` 和 `data/repository`，选项与 RemoteViews 仍归 `feature/widget`。备份使用共享模型。未修改组件键、表、默认参数或系统入口 |
| 接入 Android 生命周期 | 原先 27 个功能文件对 `CourseScheduleApp` 的具体依赖改为按需取得数据、作用域、组件外观或草稿修订接口。进程级实例由应用装配 |

## 双外观

- 动作、文案、可用性和状态归功能层，跨页控件与页面壳归 `ui`。例如底栏共用 `HomeDockTab`，首页与课程模块共用 `feature/course/card`。公共参数入口见[设计系统](../architecture/SLEEPDOWN_DESIGN_SYSTEM.md)。
- 凝光沿用上游公开 API。既有功能仍会直接使用 Kit 的图标、主题和部分专属控件，升级时需检查这些调用。厂商适配归 `platform/coloros`。液态玻璃采样与绘制归 `glass`，页面可传递已有采样层。PR 检查拦截绕过玻璃入口的常见构造和绘制调用。
- 对照正式标签，Android 主资源、Manifest、COUI-Kit、Kyant Backdrop、应用内 `com/kyant` 和 `glass` 目录均无差异。对 28 个整文件迁移的公共组件、4 个对话文件和 2 个卡片文件，排除包声明、导入、空行和包限定名迁移后，正文一致。另核对拆出的顶栏材质参数、日视图卡片和前景色函数。该检查无法证明设备逐像素一致。

## 验证

- `:app:compileGithubReleaseKotlin` 成功，保留 Compose 等依赖的弃用警告。相对稳定性阶段的 Room 51 导出文件没有差异。
- 结构阶段跑过 99 个 GitHub Debug 定向测试类，754 项全部通过，无错误或跳过。覆盖双外观、课程编辑、时间、数据库迁移、备份恢复、导入、助理、提醒和桌面组件。
- 完成单周编辑修复后，复跑课程合并、写入、时间对齐、自动刷新核对和共享作息共 5 类 77 项，全部通过，含 2 项新增的实际 Room 写入测试。Release 编译任务再次通过。这批复测与前批有重叠。
- 扩大测试时确认两条旧用例把标准文档当成旧格式。按[时间模型](../architecture/COURSE_TIME_MODEL.md)区分两种语义。旧格式重复铃声按节次归一，标准文档明确指定的自定义时刻需通过预览与阶段恢复原样保留。缺少终点节次的普通课程仍须拒绝。未为通过测试修改生产解析器。
- 规则检查可运行 `python scripts/check_architecture.py` 和 `python -m unittest discover -s scripts/tests -p 'test_architecture.py'`。20 项脚本测试通过。新增 PR 用例覆盖课程合并、助理追加输入和撤回、组件外观及两种时间格式。

## 仍需留意

首页根节点仍有 4,255 行，负责导航、切表、编辑和多种动画交接。`ScheduleRepository` 仍有 1,626 行，集中持有数据库事务。应按独立会话和可单测规则继续维护，避免将同一动画的状态、时序和退出回调分散到多个对象。依赖扫描结果不代表已逐行审完所有逻辑。

本阶段未运行设备端测试、安装、推送、发布或测量冷缓存。引导预热保持现状。对照设备需覆盖两种外观的明暗主题、日周切换、弹窗与键盘、课程编辑返回、课表切换、桌面组件和底栏融球中间帧。
