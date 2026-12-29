# 动效与跨页转场

## 1. 同 Activity 动效与 Morph 规范

- **锚点 Morph 优先**：具有真实界面锚点的展开（如首页课程卡详情、校园生活控制中心卡片展开二级页、锚点 Popup / 级联二级菜单）复用既有 Morph 控制器；无锚点场景使用公共中心入退场动画。
- **退场保留**：退出内容必须完整保留至关闭动画结束（依赖 `onDismissFinished`），避免提前卸载导致闪烁或瞬移。
- **零逐帧重排**：弹层、级联二级菜单与卡片 Morph 的缩放、位移与动态超椭圆裁剪统一在 `graphicsLayer` / 绘制期驱动，禁止每帧触发布局重测量或材质重建。
- **拖拽动效**由 `LauncherDragMotion` 统一提供提起、落位和动态模糊曲线。手势直接决定网格目标，绘制位置每帧向指针追赶一次，松手时从最后的绘制位置开始落位。缩放在格点附近增加阻力，保持半格判定和最小尺寸。周视图调整节次时保持顶边不动，拉伸只模糊正在操作的卡片内容，角标、材质和阴影独立绘制。稳定后移除模糊，低版本和超级性能模式跳过模糊。
- **校园生活背景**按材质分别指定整页模糊半径。液态玻璃降低整页模糊，卡片采样、滚动顶栏的渐变模糊和添加面板的中性材质分别控制。底部提示跟随最后一行卡片入场和回弹。校园卡片与空教室选择页共用 `CampusPageMorph`，从实际点击的卡片或悬浮查询按钮展开，按原路径返回。
- **周视图手势互斥**：周视图课程拖拽移动与缩放互斥，冲突退回、跨周移动与保存交接严格遵循状态机顺序，不丢用户编辑结果。

## 2. 跨 Activity 共享转场（`transition/`）

跨 Activity 转场位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/`，已全面退役早期 Oplus 私有动画后端，统一采用**金标联盟 `SharedViewKit`**（`gsai.sdk:sharedview-kit:1.0.0.4`）与标准 Legacy 回退：

- **默认启用与双层门控**：应用默认打入 `SharedViewKit`（通过 `gradle/verification-metadata.xml` SHA-256 锁定构件完整性），并在运行时执行双层门控：
  1. 设备能力查询（仅支持的系统/设备启用，其余设备无感回退）；
  2. 远程配置开关与逐路线白名单（`RemoteTransitionConfig.sharedViewKitEnabled` / `sharedViewKitRouteAllowlist`）——配置缺失或过期时默认安全关闭并回退至标准系统转场。
- **兼容契约**：`TransitionRoute` 标识符与 Intent 参数变更须兼顾已发布路线和回退路径。
