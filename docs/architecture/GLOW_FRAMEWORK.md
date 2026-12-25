# SleepDown 凝光（Glow）与公共材质规范

> 状态：现行规范 · 所属模块：`glow/`、`core/ui/designsystem/`、`:sleepdown-coui`

[凝光](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/) 与 [液态玻璃](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/) 是两套平级的应用外观。凝光基于内置 `:sleepdown-coui`（源自 COUI-Kit）与公开 Android API 实现，面向所有品牌的 Android 14+ 设备开放；旧系统临时运行液态玻璃并保留用户已选模式。

## 材质开关策略

- **应用内开关唯一控制**：凝光模式的视觉模糊与流光轮廓严格受应用内「设置 → 凝光视效」开关（`GlowMaterialPreferences.visualBlurEnabled` / `contourGlowEnabled`、`LocalCouiMaterialEnabled` / `LocalCouiContourGlowEnabled`）控制。
- **不随系统省电模式自动关闭**：`:sleepdown-coui` 与业务层均不监听系统 `low_power` / 省电模式或厂商私有材质开关来强行关闭凝光材质。
- **独立于液态性能档**：切换到凝光模式时，液态玻璃的超级性能档不会关闭凝光材质；只有显式关闭应用内视觉模糊或硬件低于 API 31 时才切换为纯色降级表面。

## 按职责找代码

| 职责 | 入口 |
| --- | --- |
| 选择与切换有效视效 | [ProvideVisualEffects.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt) 读取偏好并计算有效模式，`ProvideVisualMaterials` 装配控件材质 |
| 凝光控件、课程表面与投光 | [GlowRenderers.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/GlowRenderers.kt) 提供渲染实现，公共控件协议位于 `core/ui/designsystem/` |
| 全局 Popup 与 COUI 菜单 | `ui/settings/SleepDownPopups.kt`、`ui/settings/CouiMorphPopup.kt` 与 `:sleepdown-coui` 的 `CouiMorphMenu.kt` |
| 校园生活凝光材质 | `feature/campus/ui/CampusCardMaterial.kt`（含预模糊卡片与底部氛围光） |
| 课程卡片模糊与共享采样 | `app/ui/home/appearance/HomeCourseSampling.kt` 与 `backdrop/` 共享纹理与采样生命周期 |
| ColorOS 系统交互 | `platform/coloros/` 仅处理状态栏点击回顶；厂商实验功能与课表读取分别归 `feature/experimental/` 与 `feature/coloros/` |

## 布局与材质分工

| 组件 | 布局、输入与状态 | 材质实现 |
| --- | --- | --- |
| 普通胶囊按钮 | `CapsuleButtonLayout`：尺寸、内容、点击及禁用语义 | `LocalButtonMaterial` 注入装饰；液态保留按压伸缩与高光 |
| Alert / Picker / 输入弹窗 | `ControlDialogs` → COUI `ContentDialog` / `InputDialog`：位置、安全区、IME、退出完成回调 | 两种模式统一凝光窗口与材质 |
| 数字与日期滚轮 | `SettingsNumberPicker` / `SettingsTimePickers` → COUI `WheelPicker` / `CalendarPicker` | 统一使用 `:sleepdown-coui` 滚轮与日历，无 Miuix 依赖 |
| 下拉与级联 Popup | `CouiMorphDropdownPopup` / `CouiCascadingMenuPopup` 承载锚点展开、级联弹簧、滑选与选中态 | `CouiMenuPanelBox`（`CouiShape(28dp, 2.5f)`、Kawase 160、`CouiEdge`、窗口坐标 `CouiMenuShadow`、单层 `Offscreen` 跟手光） |
| 分段标签 | `ControlSegments`：共用标签布局与选择会话 | 凝光或液态容器/指示器；API 26–33 降级为常规标签输入 |
| 课程卡片 | 业务布局与 `CourseMaterialSampling` 句柄 | 凝光 / 液态共享预模糊纹理及坐标；保留局部轮廓、折射与焦散 |
| 越界回弹 | `HapticOverscroll.kt` → `rememberCouiOverscrollFactory` | 统一使用 `:sleepdown-coui` `CouiOverscrollEffect` 与边界触觉反馈 |
| 滑条、开关 | 保持两套模式各自现行控件实现 | 保留各自反馈与提交/取消语义 |

普通弹窗无背景源时保留同一布局并使用普通不透明底色；窗口只通知请求关闭与实际退出完成回调，不用固定延时提前销毁正文。

手机凝光 Dock 的加号与「回到今天/本周」按钮通过 `CouiFloatingShadow.fadeInColor` 逐帧改变投影颜色透明度以保持投影图层不透明。回到日期按钮从融球到静止沿用同一对表面，分离后由 Dock 绘制加号，稳定后开放点击。

## 采样与生命周期

`backdrop/BackdropDemand.kt` 跟踪采样需求，背景源按实际场景隔离：

- 静态课程卡共用壁纸预模糊纹理；编辑中浮动副本采样真实下层场景。`CourseMaterialPreferences` 保留原凝光着色与模糊偏好键。
- 凝光底栏采样可见壁纸与正文，固定顶栏有独立采样源；工具栏和页内按钮按实际下层内容选源。`rememberCouiGlassBackdrop` 适配已有源，不额外截屏。
- 独立弹窗消费父窗口完整源；当前窗口另供下一层嵌套弹窗采样，绝不反向采样自身。
- 完整窗口源在无消费者时直接绘制；retain/release 贯穿弹窗退出动画，退场完成后释放采样需求。
- 校园生活二级页长列表卡片使用可见高度条带裁剪与硬件 `Modifier.clip(shape)`，关闭多余全屏 `isolateContent` 离屏缓冲，在视觉零变化前提下大幅降低每帧渲染带宽。

## 业务与持久化兼容

视效切换不进入数据库事务。`VisualEffectMode.Glow` 沿用持久化键值 `coloros_glow`，课程材质沿用 `coloros_course_material` 以保证旧版本无缝升级。操作按 `LiquidAlertActionStyle`（`Primary` / `Secondary` / `Destructive` / `Cancel`）声明语义，不在业务或材质层靠文案推断。
