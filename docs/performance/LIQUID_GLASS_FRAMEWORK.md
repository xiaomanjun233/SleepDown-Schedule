# 液态玻璃渲染框架与同 Activity 转场架构

本文描述 SleepDown 当前液态玻璃（Liquid Glass）渲染体系、背景采样域、课程卡渲染管线与同 Activity Morph 的现行架构与维护边界。凝光体系见 [凝光框架](../architecture/GLOW_FRAMEWORK.md)，底层引擎见 [sleepdown-backdrop/README.md](../../sleepdown-backdrop/README.md)。

## 1. 分层与职责

| 模块 / 目录 | 职责 | 边界约束 |
| --- | --- | --- |
| `:sleepdown-backdrop`（`com.sleepdown.backdrop`） | 底层 Backdrop 录制、共享过滤节点（`MaterialBackdrop`）、视口裁剪（`BackdropViewport`）、AGSL 折射/模糊着色器与轮廓缓存 | 独立 Android 库模块，不引用业务代码；外部形状库依赖 `io.github.kyant0:shapes:1.2.0` |
| `app/.../backdrop/` | 凝光与液态共用的背景源封装、窗口源适配、顶栏/底栏合成（`HomeToolbarBackdrop`）、课程静态纹理渲染（`CourseTextureRenderer`）与按需录制调度（`BackdropDemand`） | 不反向依赖 `glass/` 或 `glow/` |
| `app/.../glass/` | 液态玻璃统一表面入口（`sleepDownGlassSurface` / `sleepDownPlainGlassSurface`）、采样域拓扑检查（`GlassSceneTopology`）、材质契约（`GlassContracts`）、渐进模糊与逐帧诊断 | 与 `glow/` 平级，零互引；不直接读取厂商品牌 |
| `app/.../glass/components/` | 接入统一入口的液态基础控件（`LiquidPanel`、`LiquidButton`、`LiquidSlider`、`LiquidToggle`、`LiquidBottomTabs`、`DampedDragAnimation`、`InteractiveHighlight`） | 保留 Apache-2.0 上游起源标注与局部交互光学 |
| `app/.../app/ui/ProvideVisualEffects.kt` | 根据用户偏好与设备能力选择有效视效模式，向公共控件注入凝光或液态渲染器 | 唯一视效分发装配点 |

架构边界脚本（`scripts/check_architecture.py`）禁止业务功能层与 `ui/` 直接调用 `LayerBackdrop`、`rememberLayerBackdrop` 或 `drawBackdrop`，统一经由 `glass/` 或 `backdrop/` 消费已有背景源。

## 2. 采样域与场景拓扑

每个真实采样源实例在生命周期内仅维护一个稳定 Provider，消费者按域复用，禁止自采样、循环引用与跨域错配：

| 采样域 (`GlassBackdropDomain`) | 所有权范围 | 典型消费者 |
| --- | --- | --- |
| `Background` | 首页壁纸与底层背景 | 课程卡预模糊纹理、今日助手底层 |
| `Content` | 首页课表主体内容层 | 课程卡浮层、校园生活卡片底层 |
| `PickerScene` | 多课表切换与预览场景 | 宽屏侧栏（切换态）、课表快速设置 |
| `ChromeCombined` | `Background` + `Content` 组合源 | 顶栏、底栏、首页菜单、个性化面板、编辑器 |
| `DialogBridge` | 经屏幕坐标补偿（`ScaledBackdrop`）桥接至独立 Android Dialog 窗口的源 | 居中弹窗、独立 Dialog 内的悬浮控件 |
| `ActivityBackground` | 独立二级 Activity 页面正文源 | 独立页面顶栏与浮动操作栏 |

`GlassSceneTopology` 在 Debug / Benchmark 构建下自动校验重复节点、自采样、域错配与环路，触发时立即 fail-fast。独立 Popup 统一寄宿于同 Activity 根层（`AppOverlayHost` / `SleepDownPopupHost`），避免跨窗口采样漂移。

## 3. 材质契约与性能档位

### 核心抽象

- **`GlassMaterialSpec` / `GlassMaterialRole`**：不可变材质 Token（覆盖 `Pill`、`Dialog`、`CourseCard`、`Popup`、`Editor`、`MorphShell`、`Control`、`Lens`、`SimpleBlur`），统一控制模糊、折射、色彩层阶（`GlassMaterialTier`）与定向轮廓（`GlassRimSpec`）。
- **`GlassEffectFrame`**：逐帧动态效果参数（通过 `rememberUpdatedState` 传递给既有 Modifier Node，避免无关重组重建整条效果链）。
- **`GlassSceneState`**：管理 `Preparing → Moving → Live → Closing → Released` 阶段、缓存代次与临时资源生命周期；`Live` / `Released` 阶段不允许残留临时转场 Clip、RenderEffect 或 Offscreen 缓冲。
- **`GlassRendererKind`**：支持 `Standard`（通用逐节点渲染）、`StableEnvelopeExperimental`（固定包络动态 Rect 后端）与 `GroupedExperimental`（多卡空间合批），单个场景不满足几何或拓扑约束时自动回退 `Standard`。

### 三档材质策略 (`AppMaterialPreferences`)

- **质感档 / 性能档**：保留用户选择的视觉渲染路径；材质开启与关闭仅受应用内设置控制。
- **超级性能档**：通过统一策略停用密集控件的玻璃模糊、折射与动态光效，将模糊参数映射为纯色半透明填充，仅保留必要结构层次；无消费者时释放源录制图层。

## 4. 课程卡渲染与大面积玻璃优化

### 静态与动态课程卡管线

- **共享预模糊纹理**：首页根据当前外观在 `app/ui/home/appearance/HomeCourseSampling.kt` 选择课程滤镜，`backdrop/CourseTextureRenderer.kt` 持有页面级预模糊纹理供凝光与液态模式共用；冷启动阶段暂用 `MaterialBackdrop` 源级共享 GPU 过滤，无额外每卡独立高斯模糊。
- **局部折射与轮廓光**：液态课程卡在预模糊源之上按全分辨率坐标运行局部 Lens 折射与定向轮廓光（`BlendMode.Plus` 顶部衰减网格 + 底部柔和光效）；阴影使用 Compose 缓存遮罩绘制，替代双离屏 GraphicsLayer。
- **编辑浮动副本**：长按拖拽与课程编辑态副本直接消费真实下层，离开视口的普通课程卡跳过背景采样与装饰渲染，保留布局、文本与手势节点。

### 固定包络后端 (`GlassTransitionLayer`)

- 针对大屏个性化面板渐进模糊及矩形光晕通道，按完整开合轨迹预计算一次固定 `envelope` 尺寸，动画期间仅更新固定 RenderTarget 内的真实 `rect`/`radius` uniform（`insetRoundedRectLens`），避免每帧改变 GraphicsLayer 分配尺寸。
- 仅在包络覆盖完整轨迹且面积比在阈值内（主面板 ≤ `1.65x`、光晕 ≤ `1.45x`）时启用，否则自动回退 `Standard`。

### 首页大面积遮挡与冻结重放

- 首页三点菜单、个性化面板、菜单目的页和课程编辑器开合期间，冻结底层数据输入并重放已录制的 GPU 场景层；缩放与模糊在外层图层属性阶段更新，绘制回调不逐帧触发整树重组。
- 首页大面积遮挡打开前先确认静态场景层就绪，动画期间隐藏底部课程实时采样，关闭结束后按 16.67ms 节奏分批恢复课程材质并用 200ms 交叉渐变回到实时玻璃，保证文字、点击与布局零闪烁。

## 5. 同 Activity Morph 架构

`LiquidMorphController` 统一管理开合代次与 exactly-once 资源回收，覆盖 `Preparing`、`Opening`、`Open`、`Closing`、`Released`、快速反向、取消与配置重建：

- **`Movement` 资源**：运动期临时圆角 Clip、动态模糊与离屏壳，到达稳定 `Open` 后立即释放，进入 `Closing` 时按需重新登记。
- **`Session` 资源**：页面或锚点快照、焦点拦截与背景冻结句柄，在关闭完成、取消或重建时统一释放；单个清理钩子异常不阻断后续释放。
- **`LiquidMorphSpec`**：将轨迹、形状、时序、内容交接、背景景深与资源生命周期解耦，供首页三点菜单、个性化面板、课程编辑器及多课表预览复用。

## 6. 诊断指标与回归验证

Debug / Benchmark 构建在帧提交边界输出 Perfetto / JankStats 计数器（Release 构建不进入逐帧计数路径）：

- `SleepDown.Glass.ProviderRecords` / `ProviderInstances`
- `SleepDown.Glass.ConsumerDraws` / `ConsumerLayers` / `OffscreenPixels`
- `SleepDown.Glass.EffectEvaluations` / `EffectChainRebuilds` / `LayerSizeChanges`
- `SleepDown.Glass.PrewarmHits` / `StableResourceLeaks`
- `SleepDown.Backdrop.*`（底层引擎录制与缓存事件）

回归验证入口：
- 底层引擎单测：`:sleepdown-backdrop:testAndroidHostTest`
- 应用层玻璃框架单测：`GlassFrameworkTest`、`MaterialRenderingTest`、`SharedCourseMotionTest`、`LiquidSliderInteractionTest`、`HomeAnchoredMorphGeometryTest`
- 历史调研与阶段验收数据归档于 [docs/reports/](../reports/)（如 [首页渲染架构报告](../reports/2026-11-11-home-render-architecture.md) 与 [架构整理报告](../reports/2026-12-15-architecture.md)）。
