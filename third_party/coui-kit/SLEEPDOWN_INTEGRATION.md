# SleepDown COUI-Kit 源码接入架构

本模块位于 `third_party/coui-kit/`，以 Gradle 子模块 `:sleepdown-coui`（包名 `com.itos.coui`）直接参与主工程编译。

## 上游基线与许可

- **上游仓库**：[ItosEO/COUI-Kit](https://github.com/ItosEO/COUI-Kit)（`v0.0.1-alpha25`，commit [`4080363`](https://github.com/ItosEO/COUI-Kit/commit/4080363a28f50f7c1bedec18ff05bf5922bc777a)）
- **开源许可**：MPL-2.0（同目录保留 `LICENSE` 及第三方许可声明）
- **构建边界**：仅接入核心 UI 与材质源码，跳过上游 `navigation3/`、发布脚本及 Demo 工程。上游 Compose BOM 与 `DynamicAnimation` 版本约束原样保留，不使用 `force`/`exclude`/`overrideLibrary` 强行覆盖。

## 平台兼容与 `minSdk 26` 门控

宿主应用保持 `minSdk = 26`，`compileSdk = 37`（`minorApiLevel = 2`）：

- **API 34+**：启用完整 RuntimeShader（`CouiEdge`、Kawase 模糊、锥光进度条、顶/底渐进模糊、跟手光效 `rememberCouiSpotlight`）。
- **API 31–33**：支持基础 RenderEffect 模糊与窗口清晰度控制，不触发 API 34+ 专属着色器路径。
- **API 26–30**：不录制或采样材质背景，页面壳、分组卡片、字体与交互控件继续保留 COUI 几何、字号与触控反馈；Android 8 字体权重通过平台既有 `Typeface` 接口降级，Android 9+ 保留精确字重。

## 材质开关与主题边界

- **应用内单一真源**：凝光视觉模糊与流光轮廓完全由应用内设置开关（`LocalCouiMaterialEnabled` / `LocalCouiContourGlowEnabled`）控制，不监听系统省电模式（`low_power` / `super_powersave_mode_state`）或厂商全局材质开关自动关闭。
- **双视效互不耦合**：设置页与公共页面壳共用 COUI 排版与色板；液态玻璃模式下关闭 COUI 材质采样，由 `glass/` 独立提供背景采样材质，两套视效实现包（`glow/` 与 `glass/`）保持零互引。
- **中性表面染色隔离**：独立全屏面板、设置卡片和 Sheet 顶栏显式传入 `themeTint = Color.Transparent` 或设置页专用底色（夜间 `#1AFFFFFF` 叠黑），不把通用 `Dark.container` 误作设置底色。

## 宿主扩展一览

校园生活的单行卡片使用 `CouiCapsuleShape`。宿主允许 `CouiEdge` 接受权重 1，选择着色器已有的 `sdCapsule` 分支。普通 `CouiShape` 的权重仍需大于或等于 2。

| 组件区域 | 关键文件 | 架构职责与宿主扩展 |
| --- | --- | --- |
| **背景采样与轮廓** | `backdrop/DrawCouiBackdrop.kt`、`effect/CouiEdge.kt`、`effect/CouiGradientBlur.kt` | 支持按需录制（`recordWhenIdle = false`）、非隔离源（`isolateContent = false`）避免重复分配整屏纹理；为长列表滚动卡片提供 128px 对齐的 `limitToVisibleHeight()` 采样裁剪与 `uSampleTop` 着色偏移；`CouiGradientBlur` 支持 `CouiGradientDirection`、`fullBlurFraction`、`isolateOutput` 与 `updateEffects` 早退。 |
| **浮动材质与投影** | `effect/CouiFloatingSurfaces.kt`、`effect/CouiShadowRenderer.kt`、`effect/CouiMaterialSettings.kt` | 浮动材质按单/双/三主体共享着色程序，支持 `sampleBrightness`、`RetainWhileComposed`、`verticalFusion`、`firstSurfaceDrawnByHost`、`shadowAlpha` 与 Mesh 阴影不支持时的进程级降级保护（`CouiShadowRenderer.createOrNull`）。 |
| **系统菜单与锚点 Popup** | `menu/Menu.kt`、`menu/CouiMorphMenu.kt`、`menu/CouiMenuShadow.kt`、`menu/CouiMenuItemMask.kt` | 首页动作菜单与课程快捷菜单直接使用原生 `Menu`（`196dp`、`CouiMenuPlacement`、`pressMaskOnForeground`、真实 `onDismissFinished`）。全局下拉与级联 Popup 复用 `CouiMorphMenu.kt` 暴露的 `CouiMenuPanelBox`、`CouiMenuSelectionRow`、`CouiMenuSelectionIndicator`、`CouiMenuSpotlightBridge`、`CouiMenuMaterialSource` 与 `rememberCouiMenuShadow`，与原生菜单共享 `CouiShape(28dp, 2.5f)`、Kawase 160 模糊、轮廓与投影，同时保留应用内的选中态与锚点/级联动画。 |
| **弹窗与底部面板** | `dialog/Dialog.kt`、`bottomsheet/BottomSheet.kt` | `ContentDialog` 统一承接普通 Dialog、Picker 与输入弹窗（含宽屏 `≥840×480dp` 居中、IME 避让与精确 `onDismissFinished`）；`BottomSheet` 支持大屏六列居中（最宽 `540dp`、最高 `800dp`）、`isolateContent`、`contentDrawsBehindNavigationBar`、`panelWidth` 及入退场完成回调。 |
| **按钮、分段与越界回弹** | `button/CouiButton.kt`、`segmentbutton/SegmentedControl.kt`、`scroll/CouiOverscrollEffect.kt` | `CapsuleButtonLayout` 统一普通胶囊测量与语义；`SegmentedControl` 支持完整外壳 / 仅指示器双模式及整排起滑提交（供 HD TabBar 与导入页复用）；`rememberCouiOverscrollFactory` 提供全应用统一的阻尼越界回弹与轻触反馈。 |
| **课程卡着色程序** | `effect/CouiCausticPrograms.kt`、`effect/CouiContourPrograms.kt` | 仅维护焦散与轮廓着色公式，静态壁纸纹理采样由宿主 `backdrop/CourseTextureRenderer.kt` 提供，不在 Kit 内耦合课表位图坐标逻辑。 |

## 架构约束

- **采样坐标系**：同一 Window 内复用 `ProvideCouiMenuBackdrop` 的完整窗口源，独立 Dialog 窗口建立带 `parent` 的子源；坐标变更以实际尺寸与屏幕仿射矩阵为准，不把位置未变的 `onGloballyPositioned` 当作材质重建信号。
- **开合动画零重组**：Dialog、BottomSheet 与锚点 Popup 的展开进度在 `graphicsLayer` / `draw` 阶段读取，避免每帧触发窗口属性重写或整树重组。
- **验证入口**：涉及 Kit 或宿主材质集成改动时，同步验证 `glow/` 相关单测、`PopupUnderlayTest`、`CouiSettingsCompatibilityTest` 及 `:app:assembleRelease`。
