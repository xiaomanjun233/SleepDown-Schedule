# SleepDown 公共设计系统

本规范约束全应用跨页面复用的 UI 壳、弹层与交互控件，核心实现位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/` 与 `core/ui/designsystem/`。

## 1. 公共弹层与控件入口

新增交互必须复用以下公共入口，不各自重复手写 Dialog / Popup 壳：

- **Dialog / Alert / Picker / 输入弹窗**：统一基于 COUI-Kit `ContentDialog` 封装（`ControlDialogs.kt`、`ControlNameDialog`），自动适配宽屏（`≥840×480dp`）居中、IME 避让与退场完成回调（`onDismissFinished`）。
- **QuickSheet / BottomSheet**：基于 COUI-Kit `BottomSheet`（大屏六列居中，最宽 `540dp`、最高 `800dp`），内容延展至导航栏下方并保留完整退场过渡。
- **锚点 Popup 与级联二级菜单**：统一走 `SleepDownPopups.kt` / `CouiMorphPopup.kt` 与原生 `Menu`（单级菜单自适应 `160–256dp`，含子菜单主/子面板 `196–256dp`，开合进度在 `graphicsLayer` / `draw` 阶段读取，零逐帧重组）。
- **滚轮选择器**：统一使用 `SettingsNumberPicker.kt` 与 `WheelPicker.kt`（自动按列宽缩放长文案防截断）。

## 2. 二级页壳与窗口适配

- **全窗口适配**：所有页面与弹层均须适配异形屏安全区、横竖屏分栏（平板双栏 / HD 大屏中部约 50% 居中排版）、系统字体缩放、深浅色主题与自定义壁纸，禁止编写单设备尺寸特例。
- **无障碍与可读性**：所有视觉样式变动保留文字对比度、触摸目标尺寸与完整交互可达性。
- **滚动与反馈**：列表页统一接入 `rememberCouiOverscrollFactory` 阻尼越界回弹与触感反馈；顶/底渐进模糊与悬浮搜索栏统一在 `Scaffold` 骨架层装配。

## 3. 采样分层不变量

- 页面完整 underlay 是 Backdrop producer；弹层 host（`AppOverlayHost` / `CouiPopupOverlayHost`）必须是**后绘制的同级消费者**，严禁自采样、循环采样或采样域错配。
- 业务组件禁止直接创建 `LayerBackdrop` 或直接调用 `drawBackdrop`（由 `scripts/check_architecture.py` 强制拦截），必须通过公共控件或 `glow/`、`glass/` 对应入口消费材质。
