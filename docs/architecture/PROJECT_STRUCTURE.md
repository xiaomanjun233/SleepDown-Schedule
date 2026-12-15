# SleepDown 项目结构

本文档定义 Android 主工程的目录边界与渐进式重构规则。结构调整不得改变业务行为、持久化协议、视觉参数、动画时序或 Android 组件语义。

职责划分、拆分条件和验收步骤统一遵循 [代码组织约定](CODE_ORGANIZATION.md)。可选材质通过公共控件协议注入，详见 [ColorOS 材质适配](SLEEPDOWN_COLOROS_FRAMEWORK.md)。

## 仓库区域

- `app/`：Android 应用主模块。
- `benchmark/`：Macrobenchmark 与 Baseline Profile，不承载业务实现。
- `coloros-wakeup-proxy/`：厂商课程读取兼容组件，独立包名和版本。
- `third_party/coui-kit/` 为 COUI-Kit 源码，应用侧适配放在 `platform/coloros` 和公共组件中。
- `third-party/kyant-backdrop/`：本地 Backdrop 源码模块。
- `sleepdown-site/`：独立静态官网，不参与 Android Gradle 构建。
- `docs/`：架构、迁移、性能与交接记录。
- `patches/`：第三方依赖补丁。
- `release-notes/`：面向用户的版本说明。
- `SleepDown-Server/`：本地私有后端，始终保持 Git 忽略，不属于公开 Android 工程。

## Android 包边界

`com.xiaomanjun.sleepdownschedule` 根包保留稳定 Android 入口、Application、Room 数据库类和必要兼容门面。实现按以下方向组织：

```text
app ──装配──> feature ──> domain/model
 │               ├────> data ──> domain/model
 │               ├────> ui（公共组件）──> glass ──> core/ui
 │               └────> glass（液态玻璃）
 ├──注入──> platform/coloros ──> core/ui（实现协议）
 └────────> transition（跨 Activity 转场）
```

- `app/`：应用装配、导航与顶层状态协调。
- `model/`：跨功能共享的当前业务/持久化模型；重构阶段不额外复制一套 domain model。
- `data/`：Room、数据库修复、迁移和 Repository。
- `domain/`：无 Android UI 副作用的课表规则与计算。
- `core/` 提供基础 UI、材质协议、应用作用域接口、AI 通用能力、壁纸等基础设施。
- `ui/` 管理应用公共控件、弹层与页面壳，依赖基础 UI 和材质入口，不持有业务数据。
- `platform/coloros/`：可选凝光材质的系统能力探测、COUI 适配与资源释放；不依赖 `app` 或 `feature`。页面通过 `core/ui` 的材质协议调用，由 `app` 装配。
- `feature/`：按用户功能纵向组织的页面、状态和工作流。
- `feature/experimental/` 提供厂商实验能力和稳定 Android 入口，相关设置界面归 `feature/settings/experimental/`。专属 Shizuku/root 桥接分别在 `app/src/github/` 和 `app/src/store/`。
- `glass/`：液态玻璃统一框架，保持既有采样域和材质边界。
- `transition/`：跨 Activity 转场统一框架，金标 SharedViewKit 按能力与路线启用。
- `com.kyant.backdrop.catalog/`：SleepDown 修改过的第三方组件，保持原包名和许可说明。

## 文件规则

1. 新增的 Manifest Activity、Service、Receiver 或 Widget Provider 独占一个文件。`app/entrypoints` 的历史薄入口保留系统登记的包名，只负责接入对应宿主。
2. 文件名对应主要声明；不再新增 `Data.kt`、`Logic.kt`、`Ui.kt` 这类跨职责聚合文件。
3. 页面根 Composable、可复用组件、状态持有者和纯计算分别存放。
4. 大文件按职责与当前修改需要评估拆分，不按固定行数机械切割，也不为局部修复强制拆分稳定文件。
5. `core`、`data` 和 `domain` 不依赖具体 `feature` 页面。
6. 功能之间通过共享模型、接口或 `app` 层协调，不直接读取另一功能的私有 UI 状态。
7. 测试包镜像生产包；迁移文件移动时同步移动对应测试。
8. Android 资源继续遵循系统资源目录，新增资源使用功能前缀，既有资源不做无意义批量重命名。

## 安全迁移规则

- 拆文件与改逻辑分批进行；机械移动批次不顺手重写实现。
- Manifest 组件 FQCN、`TransitionRouteCatalog` 和 Intent wire id 必须保持一致，或由稳定根包门面兼容。
- Room schema version、表名、字段、迁移顺序和 SQL 在结构批次中不得改变。
- `BackupFormatV1`、SleepDown 口令、ICS、Widget、通知和 AI 历史兼容格式不得改变。
- Home、周视图、Morph 与玻璃代码拆分时保持函数体、Modifier 顺序、几何和时间参数不变。
- 每批变更使用独立回退点，并执行与风险相称的最小充分验证。

## 当前落地结构（2026-12-15 核对）

```text
com/xiaomanjun/sleepdownschedule/
├── *.kt                              # 稳定 Android 入口、Application 与兼容门面
├── app/                              # 应用装配
│   ├── {config,startup,state}/       # 应用配置、启动、顶层业务状态
│   └── ui/                          # 导航、Activity Host、材质 provider 装配
├── model/                            # 跨功能模型与持久化字段
│   ├── VisualEffectMode.kt          # 保存的视效选项与有效模式规则
│   ├── AppIconPreferencesSnapshot.kt
│   ├── {CourseArrangement,ScheduleAdjustment}.kt # 时间与调休共享值，规则留在 domain
│   ├── backup/                      # Agent/AI 备份快照与稳定 ID，保留 V1 序列化名称
│   ├── widget/                     # 组件外观实体、枚举和默认值
│   ├── navigation/                 # 共享设置页标识
│   └── agent/AgentActions.kt        # 助手操作模型
├── data/                             # 数据入口
│   ├── local/                       # Room、DAO、连续迁移
│   ├── repository/                  # 事务与统一读写
│   └── preferences/                 # 视效和助理偏好
├── domain/                           # 业务规则
│   ├── agent/                       # 计划预览、验证、课程片段
│   ├── course/                      # 课程、冲突计算与片段合并计划
│   ├── reminder/                    # 实时提醒载荷
│   └── schedule/                    # 学期、周次、节次、时间规则
│       └── CourseLessonPlan.kt      # 逐节时长、课间与开始时间覆盖的校验和生成
├── core/
│   ├── {ai,analytics,identity,lifecycle,performance,remoteconfig,wallpaper,web}/
│   └── ui/                         # 基础交互、布局、主题、材质协议和基础控件
├── ui/
│   ├── designsystem/                # Dialog、Picker、QuickSheet 和设计参数
│   ├── {chrome,controls}/           # 顶栏、按钮与值控件
│   └── {scaffold,settings}/         # 页面壳和设置表单
├── platform/coloros/                 # 凝光的厂商适配
│   ├── CouiMaterialProvider.kt       # 装配公开 Kit 材质
│   ├── CouiMaterialSurface.kt        # 课程、面板的凝光外观
│   ├── CourseMaterialPreferences.kt # 兼容既有材质偏好
│   └── Coui*.kt                     # 光效、Dock、值控件等现行适配
├── feature/
│   ├── home/
│   │   ├── day/                     # 日视图、壁纸、可读性、课程卡片
│   │   ├── week/                    # 周视图、课程布局、编辑手势会话
│   │   ├── overlay/                 # 叠层宿主、状态、几何、菜单、个性化动画
│   │   └── personalization/         # 个性化编辑状态、滑条、颜色与取色
│   ├── course/
│   │   ├── card/                    # 首页与课程功能共用的卡片
│   │   ├── editor/                  # 草稿规则、页面、表单、选择器、标题
│   │   │   ├── CourseEditorDraft.kt         # 编辑草稿到课程记录，保留完整时间
│   │   │   ├── CourseEditorPickers.kt       # 公共 Picker 路由与三种时间模式
│   │   │   ├── CourseLessonClockDraft.kt    # 按课时的输入状态、初始化与转换
│   │   │   └── CourseLessonClockPicker.kt   # 按课时的输入界面
│   │   └── management/              # 课程管理
│   ├── schedule/{manager,picker}/
│   ├── importing/{history,progress}/
│   ├── conversation/                # 助理与 AI 导入共用的对话呈现
│   ├── agent/                       # 助手呈现、卡片、对话、输入、消息
│   │   └── background/              # 后台任务生命周期
│   ├── experimental/ 与 coloros/
│   ├── backup/
│   ├── reminder/
│   ├── settings/                    # 通用、视效、AI 导入、助手等设置页面
│   │   └── experimental/            # 厂商实验设置界面
│   ├── update/
│   └── widget/providers/            # Provider 入口与各类 RemoteViews renderer
├── glass/                            # 液态玻璃采样与绘制
│   └── ui/                          # 配色算法、表面、光照、课程卡片
└── transition/                       # 跨 Activity 转场
    └── legacy/                      # 当前成熟转场路线
```

材质调用关系：`app/ui/ProvideVisualEffects` 读取 `data/preferences` 和系统能力，选择有效模式，再装配公共 renderer。`feature` 通过 `ui` 公共组件、`core/ui` 基础协议和 `glass` 材质入口组合界面；凝光实现位于 `platform/coloros`。更换材质不进入数据库事务，也不改变页面保存流程。`feature/coloros` 的厂商课程读取协议与凝光材质属于不同功能，保留独立门控。

原跨职责聚合文件已完成以下实质拆分：

- `Data.kt` 拆为共享模型、Converters、DAO、Room migrations、Repository 和纯配置变换；`AppDatabase` 的稳定 FQCN 保留。
- `ScheduleLogic.kt` 拆为日历计算、导入编解码、提醒与 Android 入口组件。
- 课程管理、课表管理、首页日/周视图、Home overlay、设置通用组件、AI 历史/进度、Widget provider 和 Agent 后台服务均进入对应功能包。
- 二级页内容节奏、Dialog、Alert、Picker、输入胶囊、操作按钮和 QuickSheet 的稳定壳已收口到 `ui/designsystem/`；规范按设置型、内容型和沉浸型保留可组合差异，详见 `SLEEPDOWN_DESIGN_SYSTEM.md`。
- Day Agent 的稳定提示、工具决策和最终写入协议已分段，已读快照工具会在同一回合动态收窄；运行规则见 `DAY_AGENT_RUNTIME.md`。
- 已确认 AI 设置计划由 `feature/agent/AgentSettingPlanExecutor.kt` 负责校验、事务调用、偏好写入、回读、回滚和撤销。`app/state/ScheduleViewModel` 只装配原作用域与刷新回调，并公开只读提示状态；Repository 继续拥有数据库事务。
- Manifest 中已有 Activity、Service、Receiver 和 Widget Provider 的 FQCN 由根包薄入口保持不变；数据库、备份和 Intent 协议不需要迁移。
- 首页导入交接状态由 `feature/home/HomeImportHandoffState.kt` 持有，根 Composable 继续装配入口关闭和动画。通知 Intent/重启存储的编解码由 `feature/reminder/LiveUpdatePayloadCodec.kt` 持有，NotificationScheduler 保留兼容门面，Service 保留启动/停止与恢复状态清理。详情见[续作报告](../reports/2026-10-20-architecture-followup-and-course-fixes.md)。
- 个性化草稿/提交回读由 `feature/home/personalization/PersonalizationSession` 持有；共享预览、可读性采样和冻结上下文分别由 `core/ui/material`、`core/wallpaper`、`core/ui/text` 提供，glass 不再引用 home 功能包。详情 Morph 的设置内容由 app 装配，transition 只持有原运动和保存退出握手。
- 课表管理、调休及教务登录的 Activity 状态由 `feature/schedule/ScheduleScreenViewModel` 持有，与首页复用 `ScheduleActions`，保留各 Activity 的 ViewModelStore 和提交后刷新。共享 Legacy 几何由 `transition/legacy` 提供，首页专属 adapter 留在 home；转场不再引用首页布局。详见[2026-10-21 续作](../reports/2026-10-21-schedule-state-and-transition-boundaries.md)。
- `domain/agent/AgentPlanPreparation` 准备课程修改片段，Repository 在同一 Room 事务内读取、准备、写入和验证。`core/remoteconfig/SleepDownRemoteConfig` 负责公共 bootstrap，`feature/importing/ManagedAiRemoteConfig` 负责托管 AI；通知呈现位于 `LiveUpdateNotificationRenderer`，调度与 Service 保留原所有权。最新验证与剩余依赖见[架构收口报告](../reports/2026-10-20-architecture-completion-and-ai-fixes.md)。
- 首页自动更新与设置手动更新的页面会话由 `feature/update/AppUpdateSession` 持有，共用检查、下载与安装授权流程，后台 transport/Service 不变；`app/ui/HomeResumeEffect` 负责 observer 订阅/释放，导航和导入仍由根节点装配。
- 默认课程色板、ARGB 编解码和纯色差计算归 `model/CourseCardPalette.kt`，通用主题归 `core/ui/theme/AppTheme.kt`，玻璃诊断归 `glass/GlassPerformanceDiagnostics.kt`。`core` 不依赖 `glass`，`glass` 不反向引用 `ui`。检查器对层和一级功能包的循环依赖无豁免，详见[架构整理记录](../reports/2026-12-15-architecture.md)。

## 稳定入口与实现映射

| 根包入口 | 实现位置 |
| --- | --- |
| `SettingsDetailActivity`、`EduSchoolSelectActivity`、`EduImportActivity` | `app.ui` 中对应 `*Host` |
| `ScheduleManagerActivity` | `feature.schedule.manager.ScheduleManagerActivityHost` |
| AI 历史、详情与进度 Activity | `feature.importing.history` / `feature.importing.progress` 中对应 `*Host` |
| 四个扩展 Widget Provider | `feature.widget.providers` 中对应 `*Host` |
| `DayAgentForegroundService` | `feature.agent.background.DayAgentForegroundServiceHost` |
| 原四个 Oplus Activity 名称 | Manifest 中未导出的 alias，保留系统恢复入口；旧类和私有动画后端已删除 |

根包中的 `ScheduleDataCompat.kt`、`ScheduleCalendarCompat.kt`、`PeriodSchemesCompat.kt` 和 `ScheduleLabelsCompat.kt` 是有意保留的源码兼容门面。它们让结构迁移保持机械、可回退，也避免一次性改写全部调用点。

## 有意保留的聚合文件

文件长度用于触发职责审查，不直接决定拆分。以下边界继续保持内聚：

| 文件组 | 保持聚合的原因 |
| --- | --- |
| `app/ui/ScheduleAppUi.kt` | 应用级 Compose 装配、首页导航及多个叠层之间的交接。启动提示和调休回调归 `HomeLaunchPrompts`。导入接收、重试与脚本提示归 `HomeImportSubmission`，课程编辑确认归 `HomeCourseEditConfirmation`。 |
| `feature/home/week/WeekEditOverlayController.kt`、`feature/home/overlay` | 一个编辑或 Morph 会话共用进入、运动、保存和退出状态，保持这些状态及私有辅助函数在一起。周视图页面、卡片文字、卡片绘制与布局计算已分开。 |
| `feature/settings`、`feature/schedule/{manager,picker}` | 页面与共享设置控件已分开；课表编辑的保存交接与弹层会话保留在功能内。 |
| `feature/importing`、`feature/agent/DayAgentConversationDialog.kt` | 对话框持有窗口、动效和导航。`feature/conversation` 共用工作记录与滚动跟随。`AgentDecisionLoop` 负责助理决策，`AiImportLoop` 负责导入候选，导入附件、确认和输入栏归 `feature/importing/progress` 下各自的组件。 |
| `feature/widget/providers/WeekScheduleWidgetRenderer.kt` | 同一 RemoteViews 输出的像素布局与位图渲染保持在一起；Provider 入口、日组件和周组件 renderer 已分开。 |
| `transition/legacy`、`transition/SharedViewKitBackend.kt` | Legacy 保留既有 renderer；标准 Kit 只处理握手、返回和会话资源，SDK 调用按渠道隔离。原 Oplus 私有转场已退役，详见[转场框架](../TRANSITION_FRAMEWORK.md)。 |
| `data/local/AppDatabaseMigrations.kt`、`data/repository/ScheduleRepository.kt` | 前者按 Room 版本形成连续迁移账本。后者保留对外入口，将普通课程写入委托给 `CourseTransactions`。AI 计划与批量导入在各自的事务中复用同一课程规范化逻辑。 |

在包依赖稳定且不存在反向引用后，再评估拆分 `:core:*` 和 `:feature:*` Gradle 模块。目录整理本身不以增加模块数量为目标。
