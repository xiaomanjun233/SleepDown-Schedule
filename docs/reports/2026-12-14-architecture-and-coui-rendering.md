# SleepDown 架构与 COUI 首次渲染排查 · 2026-12-14

> 调查时的代码基线与实施分支不同。后续按正式标签 `v2.0.5.2` 重新核对和修改，见[实施记录](2026-12-15-stability.md)。下文行号和实验数字仅对应调查当时。

**建议把首个试点定在手机 Dock。** 先在现有实现上分别测页面切换和融球。视觉整理另行推进，让两种外观共用同一份导航、按钮语义和转场锚点约定。优化目标是首次真实操作也能按时出帧，引导页可以独立完成。现阶段不建议扩充预热清单或重写整个渲染器。

本轮是设计评审，基线为本地 `codex/review-schedule-updates@03949f34`。复查了源码、编译 SDK 公开接口和既有 Perfetto 文件。下文的设备数据均来自历史包，未构建当前包、改动渲染逻辑或清理设备缓存。数据正确性问题与工程全景见[同日工程排查](2026-12-14-sleepdown-audit.md)。

## 双外观维护决策

**建议一套业务状态与组件语义，两套外观实现。** SleepDown 负责产品规则、场景采样、合成方式和转场交接。COUI-Kit 尽量跟随上游稳定版本。第一轮性能实验固定本地 Kit 的全部文件，只改变应用侧代码。第 4 节的距离场化简、投影算法和新渲染器均降为后备研究项，暂不纳入改造计划。

### 先把三种选择分开

1. **用户选了什么。** [GeneralSettingsScreen.kt L135](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GeneralSettingsScreen.kt#L135) 使用 `selectedMode` 显示选中项，使用实际生效的模式显示摘要、液态档位或凝光开关。切换不应覆盖另一套外观的独立配置。
2. **哪些外观能力能用。** 让 [ProvideVisualEffects.kt L27](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt#L27) 统一推导当前可用模式。沿用 [VisualEffectsState.kt L11](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/VisualEffectsState.kt#L11) 和已有渲染器注入。让进程级使用者也读同一套推导规则，避免偏好监听和 UI 反复同步两种含义。保留 API 26–33 的主外观回退，分别处理无采样源、系统省电、关闭模糊与局部渲染器创建失败。
3. **这个组件需要哪种呈现。** [build.gradle.kts L74](../../app/build.gradle.kts#L74) 的设置布局开关固定为真。[CouiSettingsComponents.kt L60](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/CouiSettingsComponents.kt#L60) 的设置主题也启用统一排版，并在 L105–106 单独分发液态材质。`LocalCouiSettingsEnabled` 不能用来判断“用户选了凝光”。共用 Kit 布局的地方，液态模式仍然可能依赖 Kit。

| 场景 | 两套外观共用 | 有意保留的差别 |
| --- | --- | --- |
| 设置、Alert、Picker、命名 | 设置行结构、弹窗窗口、正文、草稿、确认与退场回调 | 各作用域的材质来源和低版本能力。无需恢复第二套弹窗 |
| 普通按钮、分段控件 | 尺寸、标签、点击、选中及提交规则 | 液态的折射、指示器与凝光的材质反馈。[LiquidButton.kt L288](../../app/src/main/java/com/kyant/backdrop/catalog/components/LiquidButton.kt#L288) 已调用 Kit 内本地新增的公共胶囊布局，升级必须验液态 |
| 滑条、开关 | [LiquidControlSlider.kt L111](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/controls/LiquidControlSlider.kt#L111) 的预览、松手提交和 [LiquidControlToggle.kt L26](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/controls/LiquidControlToggle.kt#L26) 的值与事件 | 两套手势反馈、滑块与按压效果独立保留。切换中不得重复提交 |
| 课程卡 | [CourseMaterialSampling.kt L103](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/CourseMaterialSampling.kt#L103) 提供壁纸与坐标，统一课程内容和可读性 | [CourseGlassCard.kt L359](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt#L359) 允许凝光失败时用原色平面呈现，液态按其专属档位处理，不互相改写偏好 |
| 手机 Dock | 页签定义、选中状态、加号业务条件、IME 补偿、导入和返回锚点契约 | 凝光主胶囊默认 232 dp、加号 56 dp，液态上限 210 dp、加号 54 dp。间隙均为 12 dp。保留两套尺寸、弹簧与点击放行时机，见 [CouiDockBar.kt L75](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockBar.kt#L75) 和 [ParallelHomeDock.kt L110](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/ParallelHomeDock.kt#L110) |
| 回到今天或本周 | 可见条件、目标日期、点击语义、来源位置 | [HomeReturnDateButton.kt L92](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeReturnDateButton.kt#L92) 只给凝光手机 Dock 启用竖向融合，但 L281 在 Android 14+ 也可为液态使用独立 Kit FAB。升级时两边都要验 |

**维护方式。** 在 `feature/home` 用一个页签定义表达“今日、课程表、设置”和业务可用性。沿用 [ScheduleAppUi.kt L2202](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L2202) 的导航守卫和来源释放逻辑。将稳定标识转换成索引留在控件边界。公共组件传递角色和状态，再由 `core/ui` 的现有协议调用 `platform/coloros` 或 `glass`。仅跨风格复用或有产品定制时才建立封装，图标、排版和已经稳定的 Kit 控件可以直接使用。先不增加 Gradle 模块。

### 第一轮只改 SleepDown 时，最值得测的四件事

| 应用侧证据 | 建议实验 | 不能丢失的行为 |
| --- | --- | --- |
| [CouiHomeDockChrome.kt L175](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L175) 组合阶段读取宽度，L199–200 在尺寸改变时写回。L193、207、223 分别在 View 更新、尺寸回调和绘制时提交裁剪位置 | 保留第一次布局前的估算。实测宽度只交给一个按当前布局与绘制更新的来源控制器，避免每个弹簧宽度又回到外层组合。比较局部组合次数、View 失效次数与帧时间 | [LiveTransitionSourceView.kt L145](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/LiveTransitionSourceView.kt#L145) 已过滤相同值，三处调用不代表三次重绘。验证初次进入、横竖屏、RTL、快速反向、加号按下及共享转场返回 |
| 两套 Dock 都上报加号边界。[ScheduleAppUi.kt L2338](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L2338) 传入延迟读取函数，但 [HomeReturnDateButton.kt L118](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeReturnDateButton.kt#L118) 在判断完全隐藏前就读取坐标 | 完全隐藏且退出结束时不订阅位置。首次出现时读取最新实测值。分别计数隐藏和可见期间的布局与重组 | 不停掉来源位置上报，不提前卸载退场动画，保留隐藏期间移动后重新出现时的正确锚点 |
| 首页给 Dock 的采样亮度在浅色壁纸下从 `0.94` 切到设置页的 `1`。加号的来源裁剪也随页签目标改变 | 分开测固定亮度、仅变亮度、仅改变来源裁剪。若峰值仅在切换滤镜组合时出现，再评估把现有曝光处理固定在单独的 Dock 采样入口，并且只作用于原来需要压暗的主胶囊 | 不改页面可见亮度，不把加号、文字或图标一起压暗。没有等价的公开入口就停止该候选，保留原配方 |
| [FirstLaunchPreparation.kt L274](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L274) 在 API 34+ 走预演切页，L407 局部固定为凝光。生产 Dock 另有 [ScheduleAppUi.kt L2787](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L2787) 的小屏和实际模式条件 | 先核对当前窗口是否真有手机 Dock，再把布局准备与整页预演拆开度量。切换到另一套外观后也需独立测首次操作。逐步把完整交互旅程移入 benchmark | 不按模式总开关全关 Kit，液态仍使用公共组件。不要取消同意流程、动画交接或引入新的定时等待 |

旧真机轨迹中，点选后 850 ms 内有 79 次 `Recomposer:recompose`，合计 45.87 ms，同一窗口中 `postAndWait` 合计 234.27 ms。前者是整个应用进程的区间统计，未提供能定位到上述两个组件的切片。前两项依据 [Compose 分阶段读取机制](https://developer.android.com/develop/ui/compose/phases) 提出，需要实测，不应拿来解释已经确认的 165.89 ms 管线编译。

原有 [Dock 组合测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/platform/coloros/ColorOsDockCompositionTest.kt#L79) 统计外层宿主提交，不能直接判断内部 `BoxWithConstraints` 是否重组。建议沿用[来源 View 测试](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/home/LiveDockImportSourceViewTest.kt#L41)和[切换风格保留命名草稿的用例](../../app/src/test/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/CouiMigrationUiTest.kt#L469)，给内部容器单独计数。先测默认、浅色壁纸、关模糊、液态回切和旧系统回退。冷态渲染仍按第 6 节独立验收。

### COUI-Kit 如何跟随上游

以 [本地接入说明](../../third_party/coui-kit/SLEEPDOWN_INTEGRATION.md#L3) 的 [alpha25 · 4080363](https://github.com/ItosEO/COUI-Kit/tree/4080363a28f50f7c1bedec18ff05bf5922bc777a) 为共同基线。2026-12-14 只读核对时，[最新正式版 17.0.1](https://github.com/ItosEO/COUI-Kit/releases/tag/v17.0.1) 和当时的 main 指向 `1b5b6d8a`。下表按 Git 相对路径和 blob 哈希比对 `coui/src/main/java/com/itos/coui/**/*.kt` 与本地对应目录，含图标门面，不含独立的上游图标模块、资源、测试及构建文件。

| 相对 alpha25 的 150 个 Kotlin 文件 | 总计 | 同路径同内容 | 同路径有变化 | 新路径 | 缺失的旧路径 |
| --- | ---: | ---: | ---: | ---: | ---: |
| SleepDown 本地 | 160 | 79 | 67 | 14 | 4 |
| 上游 17.0.1 | 159 | 110 | 39 | 10 | 1 |

本地缺少的是四个 `navigation3` 文件。上游改过的 39 个文件中，17 个本地与共同基线一致，22 个双方都改过。另有一个本地改过而上游删除的 `dialog/CouiDialogButton.kt`。**22 是需要三方核对的交集，不是合并冲突数。** 同样，14 个本地新增路径不等于 14 套原创实现。另要检查跨文件改名、同名声明与调用方。

**建议继续按稳定标签同步源码。** [上游最低 API 31](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/build.gradle.kts#L20) 高于[应用最低 API 26](../../app/build.gradle.kts#L73)。保留现有源码集成、来源与许可，暂不整体切换发布版二进制，不抬高用户系统要求。每次更新先核对以下四类差异。

| 类别 | 实例与取舍 |
| --- | --- |
| 可直接跟踪上游的候选 | [17.0.1 的高刷弹簧与浮动表面修正](https://github.com/ItosEO/COUI-Kit/releases/tag/v17.0.1) 值得先测。`CouiSpring.kt` 在本地与 alpha25 相同。它影响按压与跟手，[CouiDockBar.kt L171](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockBar.kt#L171) 的附件收放则使用 Compose 动画。不能由高刷修复推断首次编译已解决 |
| 需要三方对照的渲染差异 | [上游采样相交过滤](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L304) 和[滤镜复用](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L525) 可减少重复工作。[CouiFloatingSurfaces.kt L437](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L437) 目前保留前序图层，L555 已共享背景录制。另有双主体程序特化和竖向附件。先测上游实现与原实现的视觉及首帧差异，避免把两套优化直接叠加 |
| 尽量归应用维护的产品定制 | 14 个新增路径中，`CouiShaderWarmup.kt` 有 1,410 行，`CouiDockBar.kt` 和 `CouiDockCapsule.kt` 共 733 行。优先把场景选择、颜色、文案、导航、等待和试验策略留在应用侧。[CouiDockCapsule.kt L279](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockCapsule.kt#L279) 依赖模块内部触摸与松手判定，预热还依赖内部几何、材质和着色器。不能直接移动文件或复制私有实现。仅在有公开等价入口时退役对应扩展 |
| 现阶段必须单列验证的兼容差异 | 低 API 类加载、开关模糊后的纯色材质、Mesh 失败、弹窗及 Sheet 完成回调、共享转场来源和手势取消。上游公开能力覆盖后按场景收缩，保留已有低版本行为。升级记录逐项写明涉及文件、使用方、上游缺口、验证点和退役条件 |

**升级前有三处具体阻碍。**

- 本地 [CouiButton.kt L56](../../third_party/coui-kit/src/main/java/com/itos/coui/button/CouiButton.kt#L56) 和 [17.0.1 新按钮定义](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/button/CouiButtonDefaults.kt#L26) 在同一包内定义了 `CouiButtonStyle`、`CouiButtonColors`、`CouiButtonDefaults`。上游 [Dialog](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/dialog/Dialog.kt#L37) 已改用按钮类型。要把按钮与弹窗作为一个迁移单元。保留液态共用的布局和点击语义，不能仅把新增文件覆盖进来。
- [上游 NavigationBar](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/navigation/NavigationBar.kt#L195) 支持左右附件，走三个主体的入口。SleepDown 的加号还要提供实际 View、动画完成回调和返回锚点。上游 [couiFloatingPair](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L205) 也缺少本地 [CouiFloatingSurfaces.kt L305](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L305) 的 `verticalFusion`、`firstSurfaceDrawnByHost` 等参数。保留现行双主体，等公开接口能完整表达这些行为再替换。
- 上游 [SegmentedControl](https://github.com/ItosEO/COUI-Kit/blob/1b5b6d8a527b56f1f3928f7c78db0d60d36622df/coui/src/main/java/com/itos/coui/segmentbutton/SegmentedControl.kt#L118) 已支持 API 31+ 无背景源的普通填色模式。本地 [SegmentedControl.kt L138](../../third_party/coui-kit/src/main/java/com/itos/coui/segmentbutton/SegmentedControl.kt#L138) 还负责外部表面、液态指示器和按压比例。升级时先对照这些插槽，继续保障 26–30 和两套外观的提交、取消行为。

**推荐交付边界。** 平时的产品界面与性能改动让 `third_party/coui-kit` 保持零差异。上游同步独立成批，记录共同基线和目标 SHA，先核对未分叉文件，再处理同名声明、删除项和双改文件，最后补必要兼容。同步批次先解决 CI 的 `third_party/` 路径遗漏，之后每次都跑两套外观的同一组场景。遇到只能在 Kit 内解决的问题，先整理成与 SleepDown 无关的最小复现，优先跟进上游修正。本次未同步源码、提交外部反馈或执行升级测试。

## 1. 首次切页究竟卡在哪里

### 真机上有可量化的编译阻塞

重新解析 12 月 4 日留存的 `perfetto-metaball-first-20261204.pftrace`，设备 SoC 为 MT6993。以应用进程的 `SleepDown Dock.select` 为零点，按同一 RenderThread、起止时间完全包含在 `DrawFrames` 内统计 `CreateGraphicsPipeline-CompileAfterCacheMiss`。耗时是线程切片的墙钟时间，含可能的调度等待。只加总互不嵌套的编译段，避免重复累计外层 `makePipeline`、`flush` 或主线程等待。

| 相对点选时间 | 帧号 | RenderThread | 该帧编译段，毫秒 | 编译合计 | 占该帧 | 同帧应用 FrameTimeline |
| ---: | ---: | ---: | --- | ---: | ---: | ---: |
| +136.52 ms | 974344355 | 94.24 ms | 15.25 + 14.10 + 51.73 | 81.08 ms | 86.0% | 100.74 ms |
| +240.76 ms | 974344385 | 96.81 ms | 16.71 + 68.10 | 84.81 ms | 87.6% | 110.63 ms |

- 五次缓存未命中后的编译合计 **165.89 ms**。第一帧横跨 `flush layers` 和 `flush commands`，第二帧两次均在 `flush layers`。相邻 UI 帧的 `postAndWait` 为 86.75 和 90.98 ms，与之重叠。单看主线程会把等待误判成业务计算。全段 `COUI floating.materialEffect` 的 CPU 记录单次最长 0.31 ms，和实际执行 GPU 管线的成本须分开看。
- 慢帧落在交互中段。现有切片能证明这次切页有严重的 Vulkan 管线编译阻塞，无法把这五次逐个映射到某个 AGSL 函数。Dock、页面裁剪、设置页控件和背景采样同时变化。部分厂商事件解析不完整，且此次采集早于后续预热更新。
- 对照 `perfetto-onboarding-continue-20261204.pftrace`，第一次“继续”的 974281032 帧主线程 43.69 ms，其中 `Recomposer:recompose` 35.37 ms，同帧 RenderThread 3.11 ms。这里应查首次挂载与重组。
- [11 月的另一轮历史对照](2026-11-09-couikit-cold-animation.md#首次巨卡与连续点击对照)在 OpenGL 模拟器上也观察到重复操作后链接减少，保留缓存重启后再次链接。它和真机 Vulkan 的数字不能合并计算。

### 引导页在等什么

| 路径 | 实际行为 | 影响 |
| --- | --- | --- |
| [CourseScheduleApp.kt L70](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseScheduleApp.kt#L70) → [CouiShaderWarmup.kt L155](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L155) | 独立线程准备字体、程序对象、Mesh 等 | 可以减少对象首次构造开销 |
| [VersionWelcomeScreen.kt L589](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt#L589) → [CouiShaderWarmup.kt L482](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L482) | 有条件地先做开场效果，再在不透明内容后按窗口逐帧提交最多 21 组效果。覆盖阶段上限 6 秒 | 仍使用真实窗口和 RenderThread |
| [FirstLaunchPreparation.kt L132](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L132)、[FirstLaunchPreparation.kt L290](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L290) | 预演引导内容、教务搜索、切页、设置搜索和首页揭幕。单独预算 22 秒 | 其中含完整 UI 的布局、动画、等待与提交 |
| [VersionWelcomeScreen.kt L673](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt#L673) → [OnboardingOpeningStage.kt L336](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingOpeningStage.kt#L336) | `preparationPending` 会禁止继续操作 | 预演时间直接影响首次可交互时间 |
| [ScheduleAppUi.kt L2057](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L2057) | 非内联引导、凝光、空闲且没有多种活动动效或弹层时补做未完成的组 | 首页根节点需要知道引擎何时可以工作 |

以上路径有条件。首次资格见 [VersionWelcomeEntry.kt L22](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeEntry.kt#L22)，减少动态效果、系统版本及已有标记见 [VersionWelcomeScreen.kt L191](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt#L191)。两个超时预算不能直接当成用户实际等待时间。

复查既有 Pixel 10 Pro 模拟器、宿主 GPU 的 5 份 `home-entry-v*/preparation.perfetto-trace`。每行是独立历史迭代，工作负载有差别。组跨度从第一组开始到最后一组结束，完整页面预演取 `SleepDown Onboarding.firstLaunchPreparation`。最后两列只统计应用内时间完全落在对应区间的 `shader_compile` 切片，未叠加子级驱动链接。

| 轨迹 | 21 组跨度 | 完整页面预演 | 预演内编译次数 / 耗时 | 第 5 次切页计数后至预演结束，跨度 / 编译耗时 |
| --- | ---: | ---: | ---: | ---: |
| v7 | 1.89 s | 19.97 s | 115 / 1.80 s | 8.97 s / 369 ms |
| v8 | 1.43 s | 15.79 s | 125 / 2.10 s | 5.80 s / 27 ms |
| v11 | 1.72 s | 17.67 s | 120 / 1.31 s | 6.97 s / 124 ms |
| v12 | 1.45 s | 15.33 s | 124 / 1.66 s | 5.72 s / 84 ms |
| v13 | 1.52 s | 18.01 s | 113 / 2.05 s | 7.78 s / 43 ms |

v13 从开场预热开始到页面预演结束约 **19.85 秒**。计数器记录 10 次首页切换、7 次 Dock 附件切换、6 次揭幕采样。第 5 次切页以后还有 4 次可见编译，合计 43.22 ms。这个区间还包括编译之外的工作，不能直接认定可省 7.78 秒。配套 `home-reveal` 轨迹的 534.21 ms 内，应用窗口的 33 帧均按时完成，证明该次揭幕顺畅，不能推断第一次手动切页也顺畅。**建议实验时首先把整段页面预演和 21 组预热分开开关。**

## 2. 为什么再加缓存也难保证首次流畅

[Android 的 AGSL 说明](https://developer.android.com/develop/ui/views/graphics/agsl)指出，着色代码会与绘制形状、裁剪、取色、混合等共同构成最后的 GPU 程序。这里至少有三层需要分开观察。

1. 应用可以复用 `RuntimeShader`、Mesh 规格、滤镜描述与计算结果。Kit 已在 [CouiFloatingSurfaces.kt L91](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L91) 选择并共享程序，写入参数后创建独立的效果快照。重新创建 `RenderEffect` 不等于每帧都重新编译驱动程序。
2. HWUI / Skia 按实际绘制组合构造并执行图形管线。相同 AGSL 在不同输入滤镜、裁剪和合成路径下可能对应不同管线。改变 uniform、位置或大小本身也不能证明生成了新管线。
3. 最终缓存由图形栈及驱动管理。[CouiShaderWarmup.kt L135](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L135) 用版本和系统指纹生成 `codeCacheDir` 标记，命中即把全部组视作已完成。[CouiShaderWarmup.kt L274](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L274) 等待的是[窗口帧提交回调](https://developer.android.com/reference/android/view/ViewTreeObserver#registerFrameCommitCallback(java.lang.Runnable))。它能证明帧已提交，不能证明某条管线已写盘或下次命中。另有独立的 [FirstLaunchPreparation.kt L106](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L106) 页面预演标记。

对照[当前 compileSdk 37.2](../../app/build.gradle.kts#L38)，用 `javap -public` 查了本机 36、36.1、37.0、37.2 的 [RuntimeShader](https://developer.android.com/reference/android/graphics/RuntimeShader)、[RenderEffect](https://developer.android.com/reference/android/graphics/RenderEffect)、[HardwareRenderer](https://developer.android.com/reference/android/graphics/HardwareRenderer) 和 [RenderNode](https://developer.android.com/reference/android/graphics/RenderNode)。在这条普通 Compose/HWUI 路径上，没找到应用可指定、打包、导入或逐条确认最终管线缓存的公开入口。37.2 新增的 [setBackdropRenderEffect](https://developer.android.com/reference/android/graphics/RenderNode#setBackdropRenderEffect(android.graphics.RenderEffect)) 可以作为新系统的局部背景采样实验，不能解决旧系统覆盖、采样域隔离或预编译问题。

[Baseline Profile](https://developer.android.com/topic/performance/baselineprofiles/overview) 继续用于 ART 代码启动和首次执行。[Vulkan 的 VkPipelineCache](https://docs.vulkan.org/samples/latest/samples/performance/pipeline_cache/README.html) 适合应用自己创建的管线。为 Dock 自建 Vulkan 渲染器还需要把 Compose 背景与输出纹理同步、处理色彩、窗口层级和设备兼容，且首装仍需创建管线。现有证据不足以支持这笔投入。

## 3. 把“融球”定位到具体绘制路径

| 入口 | 实际走法 | 复现操作 |
| --- | --- | --- |
| 手机 Dock | [NativeHomeDockChrome.kt L42](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/NativeHomeDockChrome.kt#L42) → [CouiHomeDockChrome.kt L91](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L91) → [CouiDockBar.kt L250](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockBar.kt#L250)。Android 14+ 凝光双主体，默认完整背景回填 | 今日或课程表 ↔ 设置，加号收回、弹出和中途反向 |
| 回到今天或本周 | [HomeReturnDateButton.kt L217](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeReturnDateButton.kt#L217) 使用竖向双主体，宿主已绘首个主体，只合成前景 | 跨日、跨周再返回 |
| 设置等搜索 | [SearchBar.kt L217](../../third_party/coui-kit/src/main/java/com/itos/coui/search/SearchBar.kt#L217)、[TopAppBarSearchPair.kt L108](../../third_party/coui-kit/src/main/java/com/itos/coui/topappbar/TopAppBarSearchPair.kt#L108) 也使用双主体 | 搜索展开、取消，单独区分输入法 |
| 侧滑删除 | [SwipeDeleteRow.kt L236](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SwipeDeleteRow.kt#L236) → [CouiMetaballRenderer.kt L33](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiMetaballRenderer.kt#L33)。Android 13+ 同色 CONIC 距离场与遮罩 | 列表首次侧滑、撤回、删除 |

Kit 的第 3、4 组对应 Dock 融合及胶囊，第 15 组对应独立融球，第 16 组有竖向场景，见 [CouiShaderWarmup.kt L97](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L97)。针对第 15 组优化不能证明 Dock 得到改善。

### Dock 已做的工作和还会发生的变化

- 底栏从一开始就绑定 `pair()`。[CouiFloatingShader.kt L7](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingShader.kt#L7) 已去掉双主体不需要的第三球距离计算，并用 `MATERIAL_INDEX` 选择两种材质。附件不可见时仍走双主体程序，不能把卡顿解释成“从单球换成双球源码”。
- [CouiFloatingSurfaces.kt L392](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L392) 已复用相同输入，[CouiFloatingSurfaces.kt L555](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L555) 在多块采样时已录制一次联合背景。各块随后仍按顺序重放需要的前序图层。相同模糊半径并不保证背景相同。[CouiDockCapsule.kt L137](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockCapsule.kt#L137) 的主胶囊与 [CouiFabDefaults.kt L29](../../third_party/coui-kit/src/main/java/com/itos/coui/floatingactionbutton/CouiFabDefaults.kt#L29) 的加号具有不同混色、描边和阴影。全部合成一块纯色会失去原有效果。
- 附件的位移、透明度和缩放独立变化。[CouiDockBar.kt L241](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockBar.kt#L241) 以透明度阈值决定是否参与绘制。[CouiFloatingSurfaces.kt L516](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt#L516) 按可见主体组装阴影、焦散、材质及内容。外面还有 [CouiHomeDockChrome.kt L210](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L210) 的共享转场来源与差集裁剪，以及 [HomeSwitchMotion.kt L197](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSwitchMotion.kt#L197) 的页面运动裁剪。需要分离验证这些开关。
- **发现一处可以直接做对照的差异。** [FirstLaunchPreparation.kt L403](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L403) 给预演局部指定凝光，L452 的 Dock 亮度为 `1f`。[ScheduleAppUi.kt L2795](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L2795) 中浅色壁纸首页为 `0.94f`，进入设置回到 `1f`。[CouiControlMaterial.kt L38](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiControlMaterial.kt#L38) 在亮度 ≤ 0.999 时才插入曝光矩阵。两种场景的滤镜结构确实不同，尚未证明它触发了那五次未命中。
- **另一个可验证的差异**是 [CouiShaderWarmup.kt L954](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt#L954) 的加号固定等比缩放，真实 [CouiTouchMotion.kt L114](../../third_party/coui-kit/src/main/java/com/itos/coui/motion/CouiTouchMotion.kt#L114) 可分别改变两个轴。[CouiShadowGeometry.kt L144](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShadowGeometry.kt#L144) 会按是否等比等条件选择路径，[CouiShadowRenderer.kt L115](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShadowRenderer.kt#L115) 据此选择 Mesh 规格及裁剪。应区分直接点按与带横向位移的按压。现有证据不支持认定每次弹簧都跨过该分支。

## 4. 建议的渲染改造与判断标准

### 先定位，再选择代价最小的实现

第一轮只做诊断构建，所有对照均保留相同输入、节奏、布局和窗口大小。先在无预演条件下做以下四格，背景固定为同一组测试数据。每组都用独立的冷环境，避免上一组替下一组建立缓存。

|  | Dock 静止 | Dock 执行同一段收放 |
| --- | --- | --- |
| 页面静止 | 静态基线 | 隔离附件、双主体材质及投影 |
| 页面切换 | 保留相同页面和运动，只锁定 Dock 呈现 | 生产完整路径 |

若页面单独就出现同样长的编译，先查首次绘制的设置页、顶栏和页面剪裁。若仅完整组合复现，先查采样源、前序图层及窗口合成。若单独收放可复现，按下表做单变量消融。诊断时临时简化某个环节只用于定位，不能作为正式视觉方案。

| 实验 | 单独改变什么 | 命中后再做什么 |
| --- | --- | --- |
| 输入滤镜 | 相同壁纸与几何，比较真实亮度切换与固定亮度。再单独测明暗配方切换 | 在保证混色顺序的前提下把曝光并入已有采样步骤，用同一套参数表达亮度。矩阵挪过模糊或混色前必须核对像素。单位矩阵可能被优化掉，要看实际编译记录 |
| 投影与焦散 | 分两次实验，分别固定投影绘制、固定焦散贡献。对比点按与按压拖动 | 只优化命中的那一路。若投影规格变化昂贵，测试同一局部投影几何和图层变换，核对非等比缩放、光源、接触阴影与反向回弹 |
| 转场来源 | 在诊断环境只改变加号像素是否由共享转场来源裁出，保持相同可见画面 | 若有差异，统一收放期的录制和裁剪路径，保留来源 View、点按区域及真实锚点 |
| 融合距离场 | 保持模糊、材质及合成顺序，单独替换双体距离和覆盖率计算 | 确认编译峰值跟着该步骤下降，再进入下方几何方案 |

**首选方案是把冷、热两种状态做成同一套可见绘制。** 在同一主题、能力与采样域内，尽量固定参与动画的材质步骤，只改变几何参数、混色权重和透明度。允许不可见的主体停画。避免为“稳定”常驻全尺寸离屏层或绘制不可见图层。若只是把首次编译移到了首页第一帧，仍算方案失败。

### 仅供上游讨论的后备研究方向

仅当不改 Kit 的四格实验能重复定位到融合计算，且上游现有实现仍超出预算，才考虑以下方向。以下方案不进入 SleepDown 第一轮优化，也不建议在应用内另写一份 COUI 渲染器。

1. **先做等价化简。** [CouiDockBar.kt L223](../../third_party/coui-kit/src/main/java/com/itos/coui/navigation/CouiDockBar.kt#L223) 给主胶囊默认权重 1、圆形附件权重 2。[CouiFloatingShader.kt L200](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingShader.kt#L200) 目前还要处理任意圆角和权重。测试将这两个固定角色的距离计算化简，复用 [CouiFloatingGeometry.kt L104](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingGeometry.kt#L104) 的轴向变换、接近范围和预计算参数。始终用同一个程序覆盖分离、相接和重叠。不能在接触瞬间才启用昂贵的程序。额外专用程序也可能增加全局变体，需连同搜索和返回按钮一起算总成本。
2. **若仍超预算，分开计算轮廓与材质。** 根据现有 `blendPair` 的有效区间，仅在两个主体相接的局部求等距边界。可对原距离函数做有限、自适应采样，生成连续路径，外侧复用胶囊和圆形轮廓。每帧按当前位置、缩放和间距重算连接部分，避免 CPU 逐像素光栅整张底栏。先验证断开、刚接触、深度重叠与中途反向时的几何连续性。
3. **轮廓之外仍要保留两种材质。** [CouiFloatingShader.kt L504](../../third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingShader.kt#L504) 还会给边缘、内光及两主体混色提供距离和覆盖率。单条路径无法表达这三项。必要时保留短小且固定的边缘着色程序，分别提供两个主体的覆盖权重。只有来源、前序图层、采样坐标、模糊和边界处理都相同，才能共用一次滤波结果。前景文字和图标最后按原有层级呈现。
4. **单色侧滑可独立试验。** [SwipeDeleteRow.kt L391](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SwipeDeleteRow.kt#L391) 的单色绘制和内容遮罩更适合复用同一个几何轮廓。要保留不对称圆角、跟随、删除淡出、RTL 和 `DstIn`。低版本现成的两个圆角矩形没有连接形变，不能直接用于替代。

这些是待测方案。Path 裁剪、内置模糊和混合本身仍可能触发 HWUI 编译。路径细分也可能增加 CPU 或抗锯齿成本。若必须逐像素一致，先保留原有着色路径，用上面的逐项实验找出高成本组合。无法承诺所有 GPU 在冷缓存下零编译。

### 何时可以退掉引导页预演

- 分别比较现状、仅关整页预演、仅关 21 组、二者都关。开场关键效果和 CPU 对象预建先保持不变，最后再分别验证。用同一诊断包切换，记录实际执行过的阶段，避免标记文件使某个实验悄悄跳过。
- 让“继续”只依赖当前页真正需要的准备。完整切页、搜索和揭幕旅程更适合放进性能测试。若个别轻量准备仍有实测收益，留在组件生命周期内，可中止，不应成为放行条件。按场景逐步撤掉冗余步骤和对应标记，预演移除与渲染算法分别回退。
- 不需预先建立缓存也能通过首次操作验收，才算摆脱预热依赖。若只有打开预热才达标，则仍属缓解措施。

## 5. 工程架构怎么收，视觉怎么统一

### 现状定位

[项目分层](../architecture/PROJECT_STRUCTURE.md#android-包边界)已经区分应用装配、业务功能、规则、持久化和渲染。主要问题是同一个决定有多个地方可以做，维护时很难判断改哪里才有效。

- [上轮依赖图](2026-12-14-sleepdown-audit.md#架构门禁允许存量循环)有 39 条存量循环边，涉及 128 个源文件。11 个功能包相互连通，另有 `core ↔ glass`。[ScheduleAppUi.kt L436](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L436) 共 4,443 行，最近 200 次应用非合并提交中有 37 次触及。优先按状态和副作用的归属分离。
- 本轮单看 `app/src/main/java` 下主包的 696 个 Kotlin 文件，用现有检查器去掉注释和字符串，按限定名扫描导入和正文。92 个文件引用 Kit，功能层 381 个文件里有 46 个。其中 12 个只涉及主题、图标、文字、形状或布局，8 个触及 `effect / backdrop / navigation`。直接使用官方图标、滚动和成熟组件可以保留，优先检查组装渲染效果、选择后端和管理采样生命周期的地方。
- 功能层 19 个文件出现视效模式或分发标识，9 个文件直接使用 `SleepDownDesignTokens`。按 `Color / ComposeColor` 构造语法，默认蓝 `0xFF0A84FF` 在 12 个文件出现 29 次，红色 `0xFFFF453A` 在 5 个文件出现 8 次。数量只用于找入口。设置图标、课程数据色和危险操作可能恰好同色，不能全局替换。
- [VisualEffectsPreferences.kt L12](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/preferences/VisualEffectsPreferences.kt#L12) 向进程偏好同步所选模式，[ProvideVisualEffects.kt L35](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt#L35) 又同步当前生效模式，[AppMaterialPreferences.kt L45](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/AppMaterialPreferences.kt#L45) 自身也判断能力。当前已有版本保护，未证明低版本显示错误。建议将“用户选择、实际生效、组件可用能力”作为一次推导的三个结果，设置写入只保留用户选择。
- [设计系统现状段落](../architecture/SLEEPDOWN_DESIGN_SYSTEM.md#当前迁移状态)和[凝光框架](../architecture/SLEEPDOWN_COLOROS_FRAMEWORK.md#布局与材质)对弹窗分发描述有出入。核实 [SleepDownDialog.kt L552](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownDialog.kt#L552) 和 [SleepDownQuickSheet.kt L160](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownQuickSheet.kt#L160) 都直接委托 `ControlDialogs`，[ControlDialogs.kt L31](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlDialogs.kt#L31) 再判断采样、版本和性能策略。维护这两条入口时应改共有实现。兼容名称中保留 `Liquid` 不代表还有独立液态弹窗。

### 建议的依赖关系

以下是职责边界，沿用现有包即可。箭头表示源码依赖，渲染实现由应用根注入。

```text
app ── 装配窗口、导航和跨功能交接 ──→ feature
 │                                    ├─→ domain / model
 │                                    ├─→ data ──→ domain / model
 │                                    └─→ 公共控件 ──→ 视觉角色、材质请求和采样协议
 ├─→ platform/coloros ──→ COUI-Kit 和上述协议
 ├─→ glass ──→ 采样实现、液态材质和上述协议
 └─→ transition ──→ 系统共享转场能力和来源生命周期
```

| 边界 | 现有切入点 | 建议保留的责任与验证 |
| --- | --- | --- |
| 应用根 → 导入会话 | [ScheduleAppUi.kt L988](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L988)、[ScheduleAppUi.kt L4276](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L4276) | 一份导入会话持有草稿、目标、新建或覆盖、提交状态和失败重试。根节点消费一次结果并导航。切课表后不能重定向写入，失败保留原预览 |
| 应用根 → 首页宿主 | [ScheduleAppUi.kt L1619](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L1619) | 首页宿主持有采样、图层、预览课表与录制代次。业务只请求展示指定课表并接收成功、取消或失败。旧录制不能交给新会话 |
| 首页 ↔ 课程编辑 | [ScheduleAppUi.kt L4285](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L4285) | 编辑会话收集原稿、适用范围和选择，纯规则计算范围，仓库事务校验目标和版本并提交。单次修改与应用全部继续区分，周视图拖放、快速设置保持各自保存时机 |
| 助理 ↔ 导入 | [AgentTaskInput.kt L3](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentTaskInput.kt#L3)、[AiImportInteraction.kt L15](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportInteraction.kt#L15) | 将确实共用的附件引用、输入和取消契约放在已有共享层。发起方持有任务，解析器返回草稿，预览确认后才写入。两端不互相依赖页面或服务的内部状态 |
| 公共控件 ↔ 玻璃 | [HomeChromeButtons.kt L43](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/chrome/HomeChromeButtons.kt#L43)、[CourseMaterialSampling.kt L38](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/CourseMaterialSampling.kt#L38) | 将公共请求和必要的采样接口放到不引用具体实现的包。实现依赖协议，控件通过注入取得实现。`glass` 对底层壁纸工具的依赖可以保留。按子包验证方向，避免单纯改名消除统计上的循环 |

结构迁移和已复现的数据修复分开交付。前者用现状回归保护，后者用失败用例验证修复。先把一个流程做成单向依赖，等边界稳定后再决定是否值得拆 Gradle 模块。

### 让改一次视觉就能覆盖同类界面

1. **角色和状态。** 扩展 [SleepDownDesignTokens.kt L17](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownDesignTokens.kt#L17) 与现有 [ControlAccent.kt L8](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/ControlAccent.kt#L8)。区分主操作、次操作、危险操作、分组图标、课程数据色。再给出默认、按下、禁用、选中等状态。在同一个角色下按明暗、壁纸可读性、用户强调色和模式解析颜色、字阶、间距、圆角与动效。保留用户自定义课程色和明确的场景例外。
2. **组件入口。** 普通页面只传文案、角色、状态、内容槽和事件。保留现有 Alert、Picker、QuickSheet、Popup、设置行与胶囊按钮。公共组件持有布局、无障碍、点击、焦点和关闭完成时机。允许两种模式保留不同动效和材质。沿用 [ButtonMaterial.kt L13](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ButtonMaterial.kt#L13) 的装饰请求方式，把明确不同的交互继续留在各自控件里。
3. **材质实现。** [ControlMaterialProvider.kt L11](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlMaterialProvider.kt#L11) 和 [CouiMaterialProvider.kt L71](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialProvider.kt#L71) 已经能注入渲染能力。扩展现有接口，按圆角表面、按钮、双主体等能力分组。普通页面不传十几个滤镜参数。只有适配层把角色解析为具体曝光、模糊、染色、描边、焦散和投影顺序。共享控件可直接委托 Kit 的成熟组件，避免每个图标再包一层。
4. **采样与资源。** 窗口持有采样源、坐标、图层和释放时机。课程卡片读壁纸，Dock 读完整页面，顶栏有独立范围，弹窗读父窗口。弹层和背景为同级，不能采样自己。程序和不可变配方可复用，像素和图层按窗口隔离。颜色变化不重置输入，动画进度不写入全局主题，结束后释放临时离屏与裁剪资源。

**Dock 具体可以先改哪里。** [HomeDockTabs.kt L35](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeDockTabs.kt#L35) 和 [CouiHomeDockChrome.kt L150](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L150) 各自列出今日、课程表、设置。[ParallelHomeDock.kt L80](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/ParallelHomeDock.kt#L80) 和 [CouiHomeDockChrome.kt L155](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt#L155) 又各自判断 `selectedIndex < 2`。先提取同一份条目、稳定标识、选中项、加号可见与可用条件、点击和转场来源约定。两端仍各自决定图标变体、材质和运动。以后新增页签只改一份导航定义，改融球只看 Kit，调主色只看角色解析。

**第二个试点可用“完成”和“删除”。** [WallpaperEditorOverlay.kt L236](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/WallpaperEditorOverlay.kt#L236)、[WidgetCustomizationUi.kt L1113](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L1113) 和 [DayAgentComposer.kt L99](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentComposer.kt#L99) 可以按角色核对。先把现有差异呈现在同一个组件样例页，标明哪些透明度是背景需要、哪些只是历史差异。统一主操作默认色时，危险操作、分组图标和课程颜色应保持原样。

## 6. 落地顺序与验收

| 批次 | 范围 | 验收重点 |
| --- | --- | --- |
| 1. 补足检查与基线 | [PR 路径判断](../../.github/scripts/pr_scope.py#L9) 当前只识别 `third-party/`，实际模块为 [third_party/coui-kit](../../settings.gradle.kts#L87)。先使仅改 Kit 的提交也跑 Android 检查。补 Dock 与引导性能旅程 | 用真实 Kit 路径验证工作流会进入 Android 任务，保留冷、热各自的原始基线 |
| 2. 验证首卡归属 | 上述四格实验与预演开关，按结果选择一项消融 | 能指出哪种操作、哪个绘制阶段和哪个变化引发峰值。无法复现就保留现状继续采证 |
| 3. 实施最小的应用侧改造 | 固定 Kit 和布局、手势、锚点、页面内容，先改经证实的宿主开销。另批撤销可省的预演。上游同步单独验证 | 不靠整页预演的首次切换达标，首屏和稳定帧无回退。若还依赖个别预热，明确记录剩余成本 |
| 4. 统一视觉入口 | 独立整理 Dock 导航定义、主操作与危险操作、组件样例，校订两份文档 | 一处更改影响预期角色，双模式的无障碍、主题、转场和输入均无回退。结构调整与视觉调参分开 |
| 5. 逐条消除双向依赖 | 按导入会话、编辑提交、首页录制、助理输入的边界推进。数据正确性修复仍优先 | [架构检查](../../scripts/check_architecture.py) 限制新增反向引用。建议同时检查每条存量循环边上是否新增源文件，以防旧依赖继续扩大 |

### 性能实验约定

- 现有 [HomePopupAndPageTransitionBenchmark](../../benchmark/src/main/java/com/xiaomanjun/sleepdownschedule/benchmark/HomePopupAndPageTransitionBenchmark.kt#L19) 测的是打开添加课程目标。[VersionWelcomeEntry.kt L24](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeEntry.kt#L24) 对 `.benchmark` 跳过常规首启。需要两个独立旅程，分别覆盖真实首次安装到“继续”和真正首次手动切页。回放引导也跳过首次准备，不可直接代用。
- 在隔离测试设备或可还原的模拟器上比较同设备、同包、同 ART 状态、同刷新率、同壁纸与同温度条件。区分全新安装、保留磁盘缓存重启进程、同进程反复操作。冷安装也要实际核对未命中记录。建议各组合先取 5 轮独立冷样本、每轮至少 10 次连续交互，保留每轮最差帧和离群值。样本不足不推断全设备分位数。
- 记录首屏、首次可点“继续”、点按至首次呈现、完整过渡超时帧数与最大超时、RenderThread 最长帧、同帧编译次数和耗时、UI 重组及等待。热态另看 P95、离屏范围与峰值内存。按设备 FrameTimeline 截止时间判定，分别看 60 Hz 和高刷的预算。可在测试构建记录匿名的场景、可见主体数、曝光开关、阴影规格、裁剪和前序图层数。它们是应用状态，不能作为驱动真实管线 ID。
- 建议首轮目标为诊断设备无整页预演时，首次切换不再出现编译导致的连续漏帧、没有 50 ms 以上的应用长帧，首次可交互时间缩短，其余帧也按各自截止时间检查。50 ms 只是拦截明显停顿的下限，不能代替流畅度判据。通过后再扩到至少两种真机 GPU。
- 视觉回归按明暗、有无壁纸、凝光与液态、模糊和轮廓开关、旧系统回退、大字体、横屏和 RTL 抽代表组合。对分离、初接、最大重叠、回弹和中途反向做同进度截图，重点看连接颈、光边、颜色分界、阴影、取样错位和加号来源裁切。另验点击、快速切换、输入法、返回和转场锚点。
- 样例页与静态检查分工。静态检查优先限制普通业务页新增底层着色器、采样实现和预热调度，允许现有专用渲染入口。样例页查视觉与行为，不按所有十六进制颜色、所有 Kit 引用或文件行数一刀切。

本轮仅做以上测量、源码核查和方案设计。未实际执行消融、替换着色器或测得新方案增益。原始轨迹和设备内容均留在本地，报告只保留与结论有关的统计。
