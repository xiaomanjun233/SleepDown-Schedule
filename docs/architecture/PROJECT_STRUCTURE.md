# SleepDown 项目结构

本文档定义 Android 主工程的目录边界与渐进式重构规则。结构调整不得改变业务行为、持久化协议、视觉参数、动画时序或 Android 组件语义。

职责划分、拆分条件和验收步骤统一遵循 [代码组织约定](CODE_ORGANIZATION.md)。可选材质通过公共控件协议注入，详见 [凝光与公共材质](GLOW_FRAMEWORK.md)。

## 仓库区域

- `app/`：Android 应用主模块。
- [sleepdown-backdrop/](../../sleepdown-backdrop/) 为 SleepDown 背景采样与液态玻璃渲染引擎模块（`:sleepdown-backdrop`，包名 `com.sleepdown.backdrop`，基于 `Kyant0/AndroidLiquidGlass` 演进而来并保留 Apache-2.0 许可声明）。
- [agent-runtime/](../../agent-runtime/) 是独立 JVM 模块，负责 AI 模型回合、工具回执和输入队列；执行 `:agent-runtime:test` 可单独检查。
- `schedule-domain/`：纯 JVM 课表日期、周次与时间规则模块；执行 `:schedule-domain:test` 可单独检查。
- `benchmark/`：Macrobenchmark 与 Baseline Profile，不承载业务实现。
- `coloros-wakeup-proxy/`：厂商课程读取兼容组件，独立包名和版本。
- `third_party/coui-kit/` 为内置 COUI-Kit 源码（`:sleepdown-coui`），凝光适配在 `glow/`，弹窗与选择器直接复用 Kit 公开组件。
- `third_party/notices/`：第三方许可文本。
- `app/src/main/icon-artwork/` 保存图标原稿。`scripts/crop_launcher_icons.py` 裁切四款固定明暗图标，打包直接使用 `res/` 中已有的资源。
- `sleepdown-site/`：独立静态官网，不参与 Android Gradle 构建。
- `docs/`：标准架构、设计系统、性能基线、发布模型与交接记录。
- `patches/`：上游差异记录与历史补丁档案（已无外部 Miuix 源码补丁依赖）。
- `release-notes/`：面向用户的版本说明。
- `SleepDown-Server/`：本地私有后端，始终保持 Git 忽略，不属于公开 Android 工程。

## Android 包边界

`com.xiaomanjun.sleepdownschedule` 根包保留稳定 Android 入口、Application、Room 数据库类和必要兼容门面。实现按以下方向组织：

```text
app ──装配──> feature ──> domain/model
 │               ├────> data ──> domain/model
 │               └────> ui（公共组件）──> core/ui（基础控件与材质协议）
 ├──视效──> glow（凝光）─────────┬──> backdrop（共享采样）
 ├──视效──> glass（液态玻璃）─────┘
 ├──系统──> platform/coloros（状态栏点击回顶）
 └────────> transition（跨 Activity 转场）
```

- `app/`：应用装配、导航与顶层状态协调。
- `model/`：跨功能共享的当前业务/持久化模型；重构阶段不额外复制一套 domain model。
- `data/`：Room、数据库修复、迁移和 Repository。
- `domain/`：无 Android UI 副作用的课表规则与计算。
- `core/` 提供基础 UI、材质协议、应用作用域接口、AI 通用能力、壁纸等基础设施。
- `ui/` 管理应用公共控件、弹层与页面壳，依赖基础 UI 和材质入口，不持有业务数据。
- `platform/coloros/` 负责 ColorOS 状态栏点击回顶。厂商课表读取走 `feature/coloros/`，与视效选择无关。
- `feature/`：按用户功能纵向组织的页面、状态和工作流。
- `feature/experimental/` 提供厂商实验能力和稳定 Android 入口，相关设置界面归 `feature/settings/experimental/`。专属 Shizuku/root 桥接分别在 `app/src/github/` 和 `app/src/store/`。
- `glow/` 和 `glass/` 分别实现凝光和液态玻璃（含 `glass/components/` 下的液态基础控件）。两者不相互引用，也不依赖厂商功能。
- `backdrop/` 管理两者共用的背景源、课程卡片纹理和采样生命周期，不引用具体视效包；底层渲染原语由 `:sleepdown-backdrop`（`com.sleepdown.backdrop`）提供。
- `transition/`：跨 Activity 转场统一框架，金标 SharedViewKit 按能力与路线启用。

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

## 当前目录结构

```text
com/xiaomanjun/sleepdownschedule/
├── *.kt                              # 稳定 Android 入口、Application 与兼容门面
├── app/                              # 应用装配
│   ├── entrypoints/                  # 保留系统登记包名的组件入口
│   ├── state/                        # 顶层业务状态
│   └── ui/                          # 导航、Activity Host、材质 provider 装配
│       ├── ProvideVisualEffects.kt  # 选取有效模式并装配公共控件材质
│       └── home/                    # 首页装配
│           ├── page/                # 页面、日期、启动提示和返回
│           ├── navigation/          # 分栏导航和外部导入
│           ├── appearance/          # 壁纸、配色、顶栏、底栏和个性化
│           ├── menu/                # 菜单动作与退出交接
│           ├── course/              # 课程点击、编辑和弹窗
│           ├── schedule/            # 多课表预览、切换和快速设置
│           └── scene/               # 绘制缓存、场景采样和窗口坐标
├── model/                            # 跨功能模型与持久化字段
│   ├── VisualEffectMode.kt          # 保存的视效选项与有效模式规则
│   ├── AppIconPreferencesSnapshot.kt
│   ├── {CourseArrangement,ScheduleAdjustment}.kt # 时间与调休共享值，规则留在 domain
│   ├── backup/                      # Agent/AI 备份快照与稳定 ID，保留 V1 序列化名称
│   ├── widget/                     # 组件外观实体、枚举和默认值
│   ├── navigation/                 # 共享设置页标识
│   └── agent/AgentActions.kt        # 助手操作模型
├── data/                             # 数据入口
│   ├── ai/                          # 免费 AI 配额读写与校验
│   ├── campus/                      # 校园生活本地凭据与成绩/考试/学分缓存
│   ├── local/                       # Room、DAO、连续迁移
│   ├── repository/                  # 事务与统一读写
│   └── preferences/                 # 视效和助理偏好
├── domain/                           # 业务规则
│   ├── agent/                       # 计划预览、验证、课程片段
│   ├── campus/                      # 校园功能包解析、表达式引擎、加密与记录归组
│   ├── course/                      # 课程、冲突计算与片段合并计划
│   ├── reminder/                    # 实时提醒载荷
│   └── schedule/                    # 学期、周次、节次、时间规则
│       ├── ScheduleDisplayCourses.kt # 日周视图与周组件的课程选择和作息投影
│       └── CourseLessonPlan.kt      # 逐节时长、课间与开始时间覆盖的校验和生成
├── core/
│   ├── {ai,analytics,identity,legal,lifecycle,performance,remoteconfig,wallpaper,web}/
│   └── ui/                         # 基础交互、布局、AppOverlayHost 浮层宿主、主题与材质协议
├── ui/
│   ├── designsystem/                # Dialog、Picker、QuickSheet、浮动按钮与设计参数
│   ├── {chrome,controls}/           # 顶栏、液态/凝光值控件与搜索栏
│   └── {scaffold,settings}/         # 页面壳、设置表单与 COUI 锚点 Popup 引擎
├── platform/coloros/                 # ColorOS 系统交互
│   └── ColorOsStatusBarScrollToTop.kt # 状态栏点击回顶
├── feature/
│   ├── campus/                      # 校园生活（控制中心、Pack 运行时、成绩/学分/考试、账号与自动刷新）
│   │   ├── pack/                    # 校园功能包索引与缓存仓库
│   │   ├── runtime/                 # HTTP/会话、考试同步、WorkManager 课表自动刷新
│   │   └── ui/                      # 下拉状态机、控制中心、二级页与卡片材质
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
│   │   │   ├── CourseLessonClockPicker.kt   # 按课时的输入界面
│   │   │   ├── CourseEditorMotionState.kt   # 编辑器的进入、打断、退出状态
│   │   │   └── CourseEditorLayers.kt        # 编辑器绘制层和材质
│   │   └── management/              # 课程列表、分组及详情编辑
│   ├── schedule/
│   │   ├── ScheduleSharing.kt       # 首页和管理页共用的分享入口
│   │   ├── autorefresh/             # 教务刷新与差异核对
│   │   ├── manager/                 # 管理页面与静态周预览
│   │   └── picker/                  # 选择器状态、覆盖层和快速设置
│   ├── ai/                          # 导入与今日助手共享的 AI 能力
│   │   ├── {model,provider,ui}/    # 模型、配置、密钥和选择器
│   │   └── {files,transport,chatgpt}/ # 文件、传输、账号授权与会话
│   ├── draftrevision/               # 在用户确认前修改导入草稿
│   ├── importing/                   # 导入、预览、校验和 AI 任务
│   │   ├── web/                    # 教务 WebView、网址策略、网络记录与兼容处理
│   │   ├── shiguang/               # 拾光仓库、脚本执行与桥接
│   │   ├── chatgpt/                # 保留已注册的 Android 登录服务入口
│   │   └── {history,progress}/     # 历史记录与进度页面
│   ├── conversation/                # 助理与 AI 导入共用的对话呈现
│   ├── agent/                       # 助手呈现、卡片、对话、输入、消息
│   │   └── background/              # 后台任务生命周期
│   ├── experimental/ 与 coloros/
│   ├── backup/
│   ├── feedback/                    # 意见反馈
│   ├── onboarding/                  # 首次引导与版本欢迎页
│   ├── reminder/
│   ├── settings/                    # 通用、视效、AI 导入、助手等设置页面
│   │   └── experimental/            # 厂商实验设置界面
│   ├── update/
│   └── widget/                      # 外观设置、RemoteViews 预览和壁纸编辑
│       └── providers/               # Provider 入口、尺寸计算与 RemoteViews 渲染
├── backdrop/                         # 两种视效共用的背景源和纹理
│   ├── BackdropDemand.kt            # 记录背景源之间的依赖和使用计数
│   ├── CourseMaterialSampling.kt    # 壁纸像素、裁切和预过滤结果
│   └── CourseTextureRenderer.kt     # 课程卡片的纹理采样
├── glow/                             # 凝光
│   ├── GlowRenderers.kt             # 装配 COUI-Kit 材质
│   ├── CouiMaterialSurface.kt       # 课程、面板的凝光外观
│   └── CourseMaterialPreferences.kt # 兼容既有材质偏好
├── glass/                            # 液态玻璃、折射、渐进模糊与液态基础控件
│   ├── components/                  # LiquidButton、LiquidPanel、LiquidSlider、LiquidToggle、LiquidBottomTabs 及交互助手
│   └── ui/                          # 配色算法、表面、光照、课程卡片
└── transition/                       # 跨 Activity 转场
    └── legacy/                      # 当前成熟转场路线
```

`app/ui/ProvideVisualEffects.kt` 读取偏好，按系统版本计算当前可用的模式。`ProvideVisualMaterials` 将对应实现注入公共控件。凝光支持所有品牌的 Android 14 及以上设备。较旧系统临时使用液态玻璃，保留用户原选择。切换视效不进入数据库事务，页面的保存和取消流程由原功能维护。

## 课表的读写与展示

| 场景 | 负责的入口 | 需要保持的约束 |
| --- | --- | --- |
| 读取课表 | `ScheduleRepository` 委托 `ScheduleQueries` | 首页订阅当前课表，多课表页按需订阅全部课表。通知和组件使用事务快照，指定 ID 的读取不能回退到其他课表。 |
| 日周课表与周组件 | [ScheduleDisplayCourses](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleDisplayCourses.kt)、[DayScheduleList](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleList.kt) | 补课从原教学周取课，按显示日期的作息计算。停课在首页保留灰色卡片，周组件过滤停课。单日和双日共用列表，按实际显示日期判断下课。 |
| 课表设置与助手写入 | `ScheduleProfileTransactions`、`ScheduleSettingsTransactions`、`AgentPlanTransactions` | 档案、设置与助手操作分别持有事务。依赖当前课表的写入在同一事务内核对目标，单独指定课表的保存仍使用明确的 ID。 |
| 编辑课程与作息 | `CourseTransactions`、`PeriodSchemeTransactions`、`ScheduleConfigMapping` | 课程及节次映射随作息变更在事务内完成。配置映射与数据库操作分离，显示用的时间投影不能直接覆盖原始课程。 |
| 导入和教务刷新 | `ScheduleImportTransactions`、`domain/schedule/ScheduleRefreshReview.kt` | 手动覆盖在事务内核对目标。教务刷新只应用已核对的差异，写入前按现有作息校验新课和变更课程。保留原记录的课程不重新写入，提交凭据随课表一起保存。 |
| 核对课表更新 | `ScheduleRefreshReview`、`AutoRefreshReviewUi` | 对同一门课先消费完全相同的项，再对齐完整、不重叠的分周记录。能唯一定位的例外周单独显示。初次打开默认选中课程与学期差异，确认时只提交仍勾选的项。 |
| 保存后刷新 | `CourseScheduleApp.scheduleRefresh` | 首页、课表管理等独立页面与全局设置共用一个进程级刷新队列。自动刷新核对的保存回执仍分别报告通知与组件更新结果。 |
| 切换课表 | `app/ui/home/schedule/HomeSchedulePicker`、`feature/schedule/picker/SchedulePickerState` | 首页记录预览帧，选择器维护当前会话，翻页只改变预览。应用时才切换实际课表，取消时回到已应用课表。 |
| 预览和快速编辑 | `ScheduleCardPreview`、`SchedulePickerOverlay`、`QuickScheduleSettings` | 管理页绘制静态周视图。首页切换使用快照，快速设置只编辑本次草稿。 |
| 分享 | `feature/schedule/ScheduleSharing.kt` | 首页和管理页先确定课表、课程、节次及作息目录，再由 `ScheduleShareSource` 生成短口令、JSON 或 ICS。 |

## 其他跨功能流程

- `HomeCourseContext` 管理切表、切周和编辑弹层之间的联动。周课表移动、缩放和退回各自持有一次 `WeekEditHandoff`。当目标课程可用、落地动画完成且真实课程卡已测量，当前会话才能完成一次交接。
- `AiProviderDraft` 保存单次选择的服务商表单和请求状态。切换服务商时先按原规则保存草稿，再生成新表单。`EduBrowserWindows` 管理教务主窗口、弹窗、文档版本和渲染进程恢复。

- `feature/agent` 和 `feature/importing` 都可以使用 `feature/ai`，两者不能相互引用。应用层装配 `AiDraftReviser`，通过 `feature/draftrevision` 修改尚未确认的草稿。配置由 `AiProfilePreferences` 读写，备份映射与本机密钥加密分别归 `AiProviderBackup` 和 `AiApiKeyCipher`。
- [AiImportTaskManager](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportTaskManager.kt) 负责发起、暂停、恢复和撤回。`AiImportRuns` 管理待启动任务、运行协程和消息队列。`AiImportWorkflow` 负责识别、有限修复和逐轮修改。`AiImportProgressReporter` 负责进度回调和通知。工作区的阶段选择与任务归属由 `AiEduImportProgressSession` 校验。
- 今日助手的 `AgentActionParser` 读取操作草稿，`AgentActionValidation` 按课程和设置规则校验。向用户报告错误时使用原始操作序号。
- `HomeImportHandoffState` 持有导入交接数据。首页负责关闭入口与揭示动画。课表管理、调休及教务登录的 Activity 通过 `ScheduleScreenViewModel` 与首页复用 `ScheduleActions`，保留各自的生命周期。
- `feature/importing/web/EduWebUrls.kt` 管理教务网址规范化、来源匹配和登录地址判断。登录历史仍由 `EduLoginHistoryStore` 存储。后台抓取、待核对内容与确认流程归 `feature/schedule/autorefresh`。
- `domain/agent/AgentPlanPreparation` 准备修改片段，Repository 在事务内校验和写入。`AgentSettingPlanExecutor` 处理确认后的偏好、回读和撤销。详见[助理运行链路](DAY_AGENT_RUNTIME.md)。
- `LiveUpdatePayloadCodec` 统一通知 Intent 和服务恢复数据，`LiveUpdateNotificationRenderer` 负责呈现。系统调度与 Service 生命周期分开管理。
- `PersonalizationSession` 持有个性化草稿和提交状态。材质协议、壁纸、可读性分别归 `core/ui/material`、`core/wallpaper`、`core/ui/text`。共享转场几何归 `transition/legacy`。

## 稳定入口与实现映射

| 根包入口 | 实现位置 |
| --- | --- |
| `SettingsDetailActivity`、`EduSchoolSelectActivity`、`EduImportActivity` | `app.ui` 中对应 `*Host` |
| AI 历史、详情与进度 Activity | `feature.importing.history` / `feature.importing.progress` 中对应 `*Host` |
| 四个扩展 Widget Provider | `feature.widget.providers` 中对应 `*Host` |
| `DayAgentForegroundService` | `feature.agent.background.DayAgentForegroundServiceHost` |
| 原四个 Oplus Activity 名称 | Manifest 中未导出的 alias，保留系统恢复入口；旧类和私有动画后端已删除 |

根包中的 `ScheduleDataCompat.kt`、`ScheduleCalendarCompat.kt`、`PeriodSchemesCompat.kt` 和 `ScheduleLabelsCompat.kt` 是有意保留的源码兼容门面。它们让结构迁移保持机械、可回退，也避免一次性改写全部调用点。

## 首页的绘制与采样边界

从[首页总入口](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)进入。下表对应 `app/ui/home/` 下的目录，测试按相同路径归组。日周视图和编辑器的具体界面仍在 `feature` 下，查找路径见[按功能找代码](../../README.md#按功能找代码)。

| 查找目标 | 主要入口 | 需要一起核对的关系 |
| --- | --- | --- |
| [页面与日期](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/page/) | `HomeSceneLayers`、`HomePageScaffold`、`HomeSceneFrame`、`HomeCalendar`、`HomeDialogState`、`HomeImportReveal` | 原生 Dock 随页面以全尺寸录制。日期、周数和表头预览分别保留。页面帧键由这里组织，关闭中的弹窗保留本次内容。 |
| [导航与导入](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/) | `HomeTabNavigation`、`HomeSidebarHost`、`HomePaneNavigation`、`HomeSecondaryPane`、`HomeImportRoute`、`HomeImportSubmission` | 底栏和侧栏共用日周切换规则。侧栏先取消课表预览，再由前台分栏处理退出请求。小屏打开导入 Activity，大屏复用分栏表单。 |
| [外观与个性化](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/appearance/) | `HomeAppearance`、`HomeWallpaperLayers`、`HomeCourseSampling`、`HomeCourseColors`、`HomeTopBarLayers`、`HomeDock`、`HomePersonalization` | 文字取色使用可见裁切区域。壁纸显示亮度独立于玻璃采样。无界星期行绘于渐变和顶栏之上。滑杆预览期间实时绘制页面。 |
| [菜单与跨窗口交接](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/) | `HomeMenuState`、`HomeMenuActions`、`HomeMenuRequests`、`HomeMenuLayers`、`HomeMenuDestination` | 区分菜单自身回弹与目标 Activity 接管的返回。首页锚点菜单收起后再打开跳周、课表设置和多课表管理。凝光系统菜单在点选时提交操作，收起完成后清理窗口状态。 |
| [课程弹层](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/course/) | `HomeCourseEditing`、`HomeCoursePopups`、`HomeCourseEditors`、`HomeCourseEditConfirmation` | 停补课编辑定位到原课程。`AppOverlayHost` 弹层与页面是同级节点。编辑表单在选择保存范围和退出动画期间保留。 |
| [多课表](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/) | `HomeSchedulePicker`、`HomeScheduleOverlays` | 首页与助手共用选择器。管理页与入口位于缩放层内、录制层外，入口不会出现在预览中。快速设置在事务内合并改动，保存成功后再打开详情。 |
| [绘制与缓存](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/scene/) | `HomeSceneRecorder`、`HomePickerFrames`、`HomeSceneSources`、`HomeOverlayBackdrops`、`HomeOverlayDepth`、`HomeDetailCapture` | 录制成功后才发布预览帧。区分整页、课程壁纸和标题栏下方的正文。助理、编辑器、弹窗在绘制时读取实时坐标和缩放。跨窗口坐标在捕获时读取。 |

`schedule` 读取 `scene` 提供的帧状态，`scene` 无需引用课表选择器。架构检查会检测首页子目录之间的循环引用。历史拆分与恢复点见[视觉拆分记录](../reports/2026-12-15-home-visuals.md)和[首页状态与目录整理](../reports/2026-12-15-home-state.md)。

沿用户操作查找跨目录的逻辑时，可以从这三条路径入手。

- **从导入返回首页**时，界面要等新课表就绪。外部日历由 `SharedCalendarEffect` 接收。`HomeImportRoute` 负责入口与底栏转场锚点，`HomeImportSubmission` 负责提交、重试和脚本提示。`HomeImportReveal` 等预览和菜单退出后释放旧课表，确认新课表已渲染才开始动画，结束后打开快速设置。
- **打开助手**时，周视图和提醒卡共用 [HomeAssistantState](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/HomeAssistantState.kt) 的下拉手势和触觉反馈。日视图的 [DayAssistantPager](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleScreen.kt) 在用户滑动日期时让助手等待页面停稳。
- **助手连续操作**时，[AgentPlanSequence](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/agent/AgentPlanSequence.kt) 合并相邻的课程和设置写入。切换课表、打开页面各自单独执行，前一步成功且验证通过才继续。单批保留执行器返回的撤销操作，多批合并结果时清除撤销。[HomeAgentActions](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeAgentActions.kt) 将每批操作交给对应的 ViewModel 或页面入口。

## 从页面追到实现

下表中的路径均相对于 [feature](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/)。

| 入口 | 实现位置与边界 |
| --- | --- |
| 首次引导 | `onboarding/OnboardingFeaturesPage` 组织轮播。课表、助手、提醒和凝光插画各自绘制。风格设置与预览分别在 `OnboardingStyleSetupPage` 和 `OnboardingStylePhonePreview`，其余步骤按设置内容命名。 |
| 教务选校 | `importing/EduSchoolSearch` 排序、匹配和分区。`EduSchoolSelectionUi` 从完整名单打开同校的适配器选项。`EduSchoolSearchDock` 处理搜索框和输入法。 |
| 教务网页和手动口令 | `importing/EduImportBrowserUi` 处理页面交互和导航。`EduBrowserWindows` 管理每个 WebView 的记录器、请求拦截和释放。`EduBrowserImport` 负责异步查找适配、运行脚本与启动 AI 导入，`EduAdapterChoiceDialog` 展示候选。`EduSchedulePageInspection` 负责页面提示。`ManualShareCodeImport` 管理一次口令请求，复用拾光桥和 `EduBridgeInteractionDialog`。 |
| 今日助手 | `agent/DayAgentMessages` 展示消息与确认卡片，`DayAgentProgress` 展示当前回合的操作和公开报告。`DayAgentDialogLayout` 计算弹窗位置，`DayAgentDialogHost` 管理键盘和材质，`DayAgentImageSelection` 检查整组图片的大小。`AgentConversationActions` 按课表管理执行、反馈和撤销。 |
| AI 设置 | `settings/AiImportSettingsScreen` 负责编辑和保存服务商配置。`AiProviderPreferences` 展示选项，`AiSettingsModelSelection` 统一模型列表、选中项和可用能力。 |
| 课程管理 | `course/management/ManagedCourseGroups` 定义列表与详情共用的分组和排序。`CourseManagementDetailPage` 管理详情编辑。 |
| 周课表与重叠预览 | `home/week/WeekCourseLayout` 生成按天分组与网格。`WeekCourseSegments` 计算课程片段和预览顺序，`WeekDayColumn` 放置卡片与标签。`home/overlay/ScheduleOverlapController` 保留预览会话，`ScheduleOverlapCards` 绘制卡片。 |
| 周组件 | `widget/providers/WeekWidgetLayout` 计算可见节次、滚动位置和文字尺寸。`WeekScheduleWidgetRenderer` 在一次刷新内按星期分组，滚动行复用该结果。 |

## 有意保留的聚合文件

文件长度用于触发职责审查，不直接决定拆分。以下边界继续保持内聚：

| 文件组 | 保持聚合的原因 |
| --- | --- |
| `app/ui/ScheduleAppUi.kt` | 应用级 Compose 装配、共享状态与跨功能回调。首页绘制与弹层见上表。启动提示和调休回调归 `HomeLaunchPrompts`。课程编辑确认归 `HomeCourseEditConfirmation`，课表预览与切换归 `HomeSchedulePicker`。 |
| `app/ui/home/navigation/HomePaneNavigation.kt`、`HomeSecondaryPane.kt` | 前者根据当前前台页面分发退出请求，后者在原有转场内装配课程管理、统一导入与设置。大屏设置内部和首页共用 `feature/settings/TabletSettingsExitState`，保存与放弃由对应编辑器决定。横屏课程编辑器等根页面完全隐藏后再释放，列表位置和课程选择单独保留。 |
| `feature/home/week/WeekEditOverlayController.kt`、`feature/home/overlay` | 一个编辑或 Morph 会话共用进入、运动、保存和退出状态。周视图预览和松手保存都从 [WeekEditPlacement](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditPlacement.kt) 计算目标节次、跨周落点和重叠顺序。 |
| `feature/settings`、`feature/schedule/{manager,picker}` | 页面与共享设置控件已分开；课表编辑的保存交接与弹层会话保留在功能内。 |
| `feature/importing`、`feature/agent/DayAgentConversationDialog.kt` | 对话框协调动效、导航和输入，按课表与日期保留确认时的事实快照。`feature/conversation` 共用工作记录与滚动跟随。`AgentDecisionLoop` 负责助理决策，`AiImportLoop` 负责导入候选，导入进度、附件、确认和输入栏归 `feature/importing/progress` 下各自的组件。 |
| `feature/widget/providers/WeekScheduleWidgetRenderer.kt` | 静态和滚动布局共享课表、颜色与分组。背景、行位图和 RemoteViews 的装配留在同一个渲染入口。 |
| `transition/legacy`、`transition/SharedViewKitBackend.kt` | Legacy 保留既有 renderer；标准 Kit 只处理握手、返回和会话资源，SDK 调用按渠道隔离。原 Oplus 私有转场已退役，详见[转场框架](../TRANSITION_FRAMEWORK.md)。 |
| `data/local/AppDatabaseMigrations.kt`、`data/repository/ScheduleRepository.kt` | 前者按 Room 版本形成连续迁移账本。后者保留对外入口，将读模型、课程编辑、作息与导入事务分别委托给上表的实现。AI 计划与批量导入在各自的事务中复用同一课程规范化逻辑。 |

在包依赖稳定且不存在反向引用后，再评估拆分 `:core:*` 和 `:feature:*` Gradle 模块。目录整理本身不以增加模块数量为目标。
