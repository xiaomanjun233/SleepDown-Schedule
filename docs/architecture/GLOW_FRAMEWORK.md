# SleepDown 凝光与公共材质

[凝光](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/)和[液态玻璃](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/)是两种平级的应用外观。凝光使用 COUI-Kit 和公开 Android API。Android 14 及以上设备均可选择，系统品牌不参与判断。旧系统临时显示液态玻璃，保留已选模式。

## 按职责找代码

| 要改的内容 | 入口 |
| --- | --- |
| 选择和切换视效 | [ProvideVisualEffects.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt) 读取偏好并计算有效模式，`ProvideVisualMaterials` 装配控件材质。 |
| 凝光的控件、课程表面和投光 | [GlowRenderers.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/GlowRenderers.kt) 提供渲染实现，公共控件协议在 `core/ui/designsystem`。 |
| 课程卡片的模糊和折射 | [HomeCourseSampling.kt](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/appearance/HomeCourseSampling.kt) 选择过滤参数，[backdrop](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/backdrop/) 负责共享纹理与采样。 |
| 状态栏点击回顶 | [platform/coloros](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/) 处理厂商系统交互。课程读取和厂商实验功能由各自的功能包维护。 |

## 布局与材质

| 组件 | 布局、输入与状态 | 材质 |
| --- | --- | --- |
| 普通胶囊按钮 | `CapsuleButtonLayout`：尺寸、内容、点击及禁用语义 | `LocalButtonMaterial` 提供装饰；液态保留按压伸缩和高光 |
| Alert / Picker / 输入弹窗 | `ControlDialogs` → Kit Dialog：位置、安全区、IME、退场完成 | 两种模式统一凝光材质，已删除液态皮肤分支 |
| 分段标签 | `ControlSegments`：共用标签布局与选择会话 | 凝光或液态的容器、指示器；API 26–33 使用可用的普通标签输入 |
| 课程卡片 | 业务布局与明确的 `CourseMaterialSampling` 句柄 | 凝光 / 液态共享预模糊纹理及坐标；局部轮廓、折射、焦散保留 |
| 滑条、开关 | 按用户要求，各自保留现行实现 | 保留各自现有反馈与提交/取消语义 |

普通弹窗统一沿用凝光原有底部布局。切换材质不会替换窗口、重建正文草稿或触发确认。
无背景源时仍显示相同布局，使用普通底色。表单校验和保存由业务决定，
窗口只通知请求关闭和实际退出完成，不能用固定延时提前销毁正文。

`LiquidButton`、`LiquidAlertDialog` 是现有业务入口名称，不代表另外一套液态布局。
按钮材质请求没有点击回调或内容槽；材质不能再接管整套按钮。
`RefractionShape` 保留宿主的实际裁剪轮廓，并给液态折射提供明确圆角参数。

真实锚点的课程编辑、菜单 Morph、Dock 融合及现行 Popup 仍保留各自交互路线。

手机凝光 Dock 的加号和回到今天／本周按钮通过 `CouiFloatingShadow.fadeInColor` 逐帧改变投影颜色的透明度，保持投影图层不透明。回到日期按钮从融球到静止沿用同一对表面，分开后由 Dock 自己绘制加号。按钮稳定后开放点击，触摸、按压和聚光由 `CouiFabContent` 与独立 FAB 共用。同步上游时保留这两处本地适配。帧时间场景见 `HomePopupAndPageTransitionBenchmark.revealDockAttachmentFromSettings`，阴影连续性还需在设备上逐帧核对。
它们不是普通 Dialog 的回退路径。改造时先保留已发布的动作提交、返回和层级语义，
不能因为都使用玻璃就强行替换为同一种窗口动画。

## 采样和生命周期

`backdrop/BackdropDemand.kt` 跟踪采样需求。背景源按实际场景划分。

- 静态课程卡共用壁纸预模糊纹理。编辑中的浮动副本采样实际下层场景。
  `CourseMaterialPreferences` 保留原凝光着色、模糊偏好键。
- 凝光底栏采样可见壁纸和正文，固定顶栏有独立采样源。工具栏和页内按钮按实际下层内容选择源，整页转场仍记录全部可见内容。
  `rememberCouiGlassBackdrop` 是已有源的适配，不额外截屏。
- 独立弹窗使用父窗口完整源，`rememberGlassWindowBackdrop` 让液态使用同一个源。
  当前窗口另供下一层弹窗采样，不能反过来采样自己。
- 完整窗口源没有消费者时直接绘制。retain/release 贯穿弹窗退出动画，
  关闭完成后释放需求；同窗口 Scaffold 复用现有源。
- 多个消费者共用原始背景不等于全部共用一个模糊结果。只有同源、同配方且有复用价值时
  才共享过滤结果；少量、小面积、不同配方的动态控件保留局部处理。

`CouiMaterialSurface` 保留凝光课程轮廓和静态壁纸焦散；静态壁纸路径不提前创建实时背景适配。
`CouiCardProjection` 和 `CardLightGeometry` 保留实际使用的投光与几何。
`LauncherPagerIndicatorHost` 保留公开 View 的圆点、连续拖动、取消恢复和 RTL。

## 业务与兼容

视效切换不进入数据库事务。`VisualEffectMode.Glow` 沿用存储值 `coloros_glow`，课程材质沿用 `coloros_course_material`。这些键用于兼容已保存的选择。液态玻璃的性能档和凝光独立。切换到凝光时，液态玻璃的超级性能档不会关闭凝光材质。课程、备份、导入、通知协议与签名不因材质重构改变。

操作按 `LiquidAlertActionStyle` 表达 Primary / Secondary / Destructive / Cancel，
不按文案推断。主操作使用主题色，破坏性操作保留红色语义，取消在原取消位置。
动作回调在所属窗口/业务既定边界执行一次；重新打开或中途反向不能提交旧会话。
