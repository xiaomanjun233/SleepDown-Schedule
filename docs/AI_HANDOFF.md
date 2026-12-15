# 当前工作交接

## 2026-12-15 AI 运行与对话拆分

- 继续在 `v2.0.5.2` 派生的 `codex/sleepdown-stability` 工作。按用户追加要求调整 AI 工作过程展示，暂缓着色器和预热。拆分课程事务、首页提交以及 AI 工具和导入组件。两类助理接口共用 `AgentDecisionLoop`，导入保留独立的完成条件，工作记录与对话滚动归 `feature/conversation`。
- 本阶段提交为 `b207606c`、`76cf5bac`、`ac2baabf`。750 个生产文件通过依赖检查，架构脚本 20 项通过。61 类 512 项定向测试通过，Release Kotlin 编译通过。已清理本轮生成目录和日志。未接真实服务、安装、实机视觉验收、推送或发布。详见[实施和验收记录](reports/2026-12-15-agent-loop.md)。

## 2026-12-15 架构与数据边界整理

- 用户要求先整理架构并保持已有双外观，暂缓首次渲染性能工作。继续使用正式标签 `v2.0.5.2` 派生的本地独立分支 `codex/sleepdown-stability`，未推送实现、开 PR、安装或发布。详见[架构整理与验收](reports/2026-12-15-architecture.md)。
- 移除上一阶段 39 条存量循环边和豁免表。补查根包具体 Application、Room 与组件数据依赖。736 个生产文件通过扫描，20 项检查器测试通过。应用组件归 `ui`，基础能力归 `core/ui`，沿用 `glass`、厂商适配和上游 Kit。
- 已分离首页启动提示、共享对话、导入修订接口、助理会话持久化、课程合并与自动刷新规则。助理在途消息清理与撤回处理已修正。Room 仍为 51。GitHub Release Kotlin 编译通过。99 类 754 项定向测试通过后，进一步移除了单周编辑的重复删除分支，复跑 5 类 77 项通过。清理了这轮 6 个构建与缓存目录、6 份测试日志。自动审批拒绝删除早于本轮的两份 Python 缓存，保留原文件。
- 仍未做设备双外观逐帧对照、GPU 冷缓存或真机升级测试。原有引导预热与相邻工作树处理结论保持不变。

## 2026-12-15 正式基线稳定性修复、双外观维护与仓库清理

- 用户指定从 `v2.0.5.2`（`78438e5d`）单独开分支，保留两套外观，尽量在应用侧优化并清理本地及云端冗余项。当前为本地 `codex/sleepdown-stability`，未推送实现、开 PR、安装或发布。详见[实施记录](reports/2026-12-15-stability.md)。
- Room 50 → 51 仅新增本地事务凭据表。导入、编辑、恢复、教务核对、助理、文件处理与组件已调整。COUI-Kit 与玻璃实现保持正式版。GitHub Release Kotlin 编译成功，30 组 313 项定向测试和 15 项架构脚本测试通过。本阶段记录的 39 条存量循环边已在后续架构整理中消除。双外观逐帧对比、GPU 冷缓存和真实设备升级尚未验收，保留引导预热。
- 本地保留 main 和当前分支。26 个原分支可从 `refs/sleepdown-recovery/local/<原名>` 找回，远端清理前的相关引用保存在 `refs/sleepdown-recovery/{origin,gitee}/<原名>`。GitHub 已删除 `codex/coui-settings-migration` 和 `codex/morph-render-budget-design`，Gitee 已删除后者。保留两端的 main、develop 和三个 archive 分支，保留发布标签及开放 PR。
- 工作树登记从 7 减到 2。旧引导页未提交的 20 个文件已校验保存在 `refs/sleepdown-recovery/first-launch-uncommitted`（`0256e53c`）。旧引导页目录仅剩空目录。相邻 shortcode 工作树为稀疏检出，停在 `3478522e`，保留私有配置及登记。自动审批拒绝了涉及配置移动、移除该工作树指针和批量删除空目录的操作。未改动其他仓库的工作树。

## 2026-12-07 v2.0.5.2 低版本 Android 兼容修复与双平台正式发布

- **用户已授权动作**：确认发布修复版本（`2.0.5.2` / `versionCode 43`，正式版 `prerelease = false`），授权完成新分支提交、PR 审查与合入 `main`、构建签名 Release APK 及 GitHub / Gitee 双平台发布 `v2.0.5.2`。
- **根因与修复**：
  - [ScheduleCalendar.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleCalendar.kt)：`effectiveCurrentWeek` 原调用 `Math.floorDiv(days, 7)` 编译为 `java/lang/Math.floorDiv(JI)J`（仅 API 31+），导致 API 26–30 开启自动计算当前周次时启动/刷新直接触发 `NoSuchMethodError`；改为 `Math.floorDiv(days, 7L)`。
  - [VersionWelcomeBackdrop.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeBackdrop.kt)、[VersionWelcomeScreen.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt)、[CouiShaderWarmup.kt](file:///d:/Android%20studio/CourseSchedule/third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt)、[SearchBar.kt](file:///d:/Android%20studio/CourseSchedule/third_party/coui-kit/src/main/java/com/itos/coui/search/SearchBar.kt)、[RenderEffectCompat.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/RenderEffectCompat.kt)、[ProgressiveBlur.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/ProgressiveBlur.kt)、[AppUpdate.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/update/AppUpdate.kt)、[LiveUpdateNotificationRenderer.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/reminder/LiveUpdateNotificationRenderer.kt) 等：将 API 29/31/33/34/36 平台类与方法调用隔离至对应 `@RequiresApi` 边界并修复 `coui-kit` 全部 19 处 `NewApi` Lint 错误。
- **验证与状态**：纯代码、Lint 与 Robolectric（API 26/30）校验已完成；真机/模拟器实机回归待在低版本设备确认，无关 PR `#113` 保持原样未纳入本版。

## 2026-12-06 v2.0.5 撤包、浅色弹窗双层框修复与 v2.0.5.1 双平台正式补发

- **撤包记录**：`v2.0.5` 发布后真机发现浅色模式下拉菜单（如「AI 设置 → 思考强度」）外圈多出一层大白框，已立即撤回双平台 `v2.0.5`（GitHub 删除附件并转草稿，Gitee 删除 Release，`latest` 立即回退 `v2.0.4`，保留原标签）。
- **根因与修复**（[GlassMiuixPopup.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt)）：原 `lightSoftShadow` 挂在 `interactionModifier` 上，落到 Miuix `PopupMorphLayout` 外层留白容器（比 `panel()` 四边各多 `PopupMorphShadowPadding`），与内层面板叠出双层框。已移除外层阴影，改回由 Miuix 自身的 `PopupPanelOutline(panel())` 渲染浅色 `24.dp` 冷中性软阴影与 `1.dp` 细描边，并在 Pixel 10 Pro 模拟器实拍「思考强度」与「服务商」浅色弹窗核验通过。
- **v2.0.5.1 补发**：用户确认以 `2.0.5.1`（`versionCode 42`）在 GitHub 与 Gitee 双平台正式补发（确保短时间内安装过旧 `2.0.5` 的客户端也能自动收到更新）。

## 2026-12-06 v2.0.5 双平台发布收口（切页甩尾原曲线修复、无壁纸凝光课卡快路径、设置文案润色与 README 焕新）

- **用户已授权动作**：预览并确认 `v2.0.5` 更新日志后，明确要求「先打包给我看看」验证无误后「发布双平台吧」（覆盖 GitHub 与 Gitee 同步发布 `v2.0.5`、`README.md` 更新及 `main` 同步）。
- **本轮新增修复与优化**：
  - **切页甩尾原曲线与回弹完整恢复**（[HomeSwitchMotion.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSwitchMotion.kt)、[ScheduleAppUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[WeekScheduleScreen.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleScreen.kt)）：不改 `HomeMotionSpec` 原始弹簧曲线；同壁纸切页（日/周视图，`HomeSwitchClip.None`）由容器追踪弹簧外包络、组偏移相减还原，切入切走均 100% 保留原曲线与回弹且 `HorizontalPager` 不裁切；异底色切页（主页/设置，`HomeSwitchClip.Page/TopBar`）切入页 100% 保留原甩尾与回弹，切走页保持 `0f` 随自身壁纸和顶栏整页退场，避免裁断或越界盖住相邻页顶栏。
  - **无壁纸凝光密集课卡快路径**（[CourseGlassCard.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt)、[CouiMaterialSurface.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialSurface.kt)）：新增 `flatCourseFastPath`，跳过无壁纸课卡对纯色底背景的逐卡实时 `25px` 高斯模糊 FBO，改用单次 `CouiControlMaterialShader` 纯色绘制并共享 `contourPrograms` 与单层密集绘制路径。
  - **设置与弹窗文案通俗化**（[AiImportSettingsScreen.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt)、[ConfirmScheduleUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt)、[GlowMaterialsSettingsScreen.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GlowMaterialsSettingsScreen.kt)、[WebDavSettingsUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt)、[CourseQuietSettingsUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/CourseQuietSettingsUi.kt)、[ScheduleSettingsContentUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleSettingsContentUi.kt)）。
  - **README 焕新与 2.0.5 版本升号**：重写 [README.md](file:///d:/Android%20studio/CourseSchedule/README.md) 并补充 `docs/images/readme/` 官方 2.0 看板娘图标与实机/模拟器 3×2 截图及 Star History 统计；升至 `2.0.5` / `41`，补齐 [v2.0.5.md](file:///d:/Android%20studio/CourseSchedule/release-notes/v2.0.5.md) 与应用内 `assets/release-notes/v2.0.5.md`。
- **遗留事项**：`CouiControlMaterialRenderEffectTest > versionWelcomeActionButtonRendersPastRevealWithoutCrashing` 与既有 `VersionWelcomeUiTest > inlineNoticeWaitsForUninterruptedHomeIdleAndResetsForTheNextNotice` 属于旧测试断言待后续单独清理；无关远端 PR `#113` 保持原样未动。

## 2026-12-06 无壁纸默认蓝修复、浅色弹窗软阴影、底部拉伸/甩尾裁切、日视图无壁纸顶栏模糊与首启揭幕预演

- **个性化取色无壁纸默认蓝修复**（[GlowAccents.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/GlowAccents.kt)）：
  - `contrastingAccent` 对 `DefaultThemeAccent`（`0xFF007AFF`）保留纯净系统蓝预设（浅底 `#006FD6`/`#0066CC`、深底 `#1A8CFF`/`#3399FF`，均满足 WCAG ≥ 4.5:1），不再被 CAM16 色度截断压暗发灰；普通壁纸色度上界微调至 `48..68`。
- **浅色模式 Popup 舒适软阴影与轮廓分离**（[GlassMiuixPopup.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt)、[CouiMenuShadow.kt](file:///d:/Android%20studio/CourseSchedule/third_party/coui-kit/src/main/java/com/itos/coui/menu/CouiMenuShadow.kt)）：
  - Miuix 下拉/级联弹窗在浅色模式下改用双层外部软阴影（`ShadowContext().createDropShadowPainter` + `ClipOp.Difference` 裁切在圆角外，环境层 `28dp @ 0.15, offsetY=8dp` + 接触层 `8dp @ 0.08, offsetY=2dp`，色相 `#0E1726`，跟随 `expanded` 平滑显隐），取消浅色下易令玻璃内部发灰的 HWUI `shadowElevation`，并补一层冷中性描边与微调浅色磨砂底透明（`0.36f`）；COUI `Menu` 浅色阴影同步升级为双层响应式外部软阴影。
- **首启预热纳入首页揭幕并拆分退出接管帧**（[OnboardingHomeRevealRenderer.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingHomeRevealRenderer.kt)、[FirstLaunchPreparation.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt)、[InlineVersionWelcome.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/InlineVersionWelcome.kt)、[MainActivity.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/MainActivity.kt)、[baseline-prof.txt](file:///d:/Android%20studio/CourseSchedule/app/src/main/baseline-prof.txt)）：
  - 抽取共用 `drawInlineHomeRevealCard`，在 `FirstLaunchPreparation` 末尾新增 6 帧 `HomeReveal` 真实硬件圆角预演（`SleepDown.Onboarding.PreviewHomeReveal = 6`，标记升级为 `first-launch-ui-v8-*.stamp`，预算 22s）。
  - 揭幕到达 `1f` 后多提交 2 帧静态满屏帧并将绘制交回底层冻结层，再拆帧卸载 `InlineVersionWelcome`、释放冻结层并延后 `160ms` 放行 `CourseScheduleAppUi` 的 `versionWelcomeVisible` 副作用重组；`baseline-prof.txt` 增补 `GapComposer`、`Recomposer`、`CouiDialogButtonKt`。
- **底部拉伸圆角撕裂修复**（[SeamlessSourcePixels.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/legacy/SeamlessSourcePixels.kt)）：
  - 放宽大圆角/胶囊 `side`（≤ `0.45 * W`）与 `cut`（避开 ≤ `0.50 * H` 圆角弧段），防止圆角外透明/边框像素被拉入底部；`[cut..row]` 过渡带左右翼改为延展相邻内部纵列，消除与底行 `row` 的阶跃接缝。
- **切页甩尾动画被切走页面边界裁切修复**（[HomeSwitchMotion.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSwitchMotion.kt)）：
  - 新增 `paneProgress(secondary)`，竖屏切页时内容 `HomeSwitchPane` 锚定到跟随组尾缘且不裁剪（背景 `homeSwitchLayer` 仍保持 `HomeSwitchClip.Page` 圆角切分），使 `HorizontalPager` / `LazyColumn` 内滞后的甩尾卡片不再在屏幕中段被容器边界裁断，总位移与弹簧回弹手感完全不变。
- **日视图无壁纸顶栏渐变模糊修复**（[HomeTopGradient.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeTopGradient.kt)、[DayScheduleScreen.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleScreen.kt)、[ScheduleAppUi.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）：
  - 拆分日视图内容相交阈值（`dayHomeTopBarOverlapHeight`）与实际模糊高度（`dayHomeTopGradientHeight = maxOf(safeTop + 66.dp + 24.dp, dayContentTopPadding + 16.dp)`，`fullBlurHeight = safeTop + 56.dp`）；无壁纸时按 `homeFlatBackgroundColor(dark)` 叠加柔和渐进着色（`blurRadius = 11.dp`、`tintIntensity = 0.86f/0.90f`）并在日视图无壁纸态常驻就绪，静止无色差、滚入首像素即自然柔化。
- **验证与实测（SDK ADB 5038/5037/mDNS 无在线真机；隔离 `Pixel_10_Pro`、宿主 GPU、`-wipe-data` 清数据冷装，轨迹与截图见 `tmp/home-entry-v13/`）**：
  - 架构检查 `py -3 scripts/check_architecture.py` 通过（707 文件）；`git diff --check` 无空白异常；16 项定向单测全部通过（`GlowAccentsTest` 7/7、`SeamlessSourcePixelsTest` 3/3、`HomeSwitchMotionTest` 4/4、`HomeTopBarScrollStateTest` 2/2）。
  - 完整 `assembleGithubRelease` 与 APK v2 验签通过：签名包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,732,459 字节，SHA-256 `DB532BB7F91D40C8C08DB46891DC25E9D024DF6C52810874ABF05E08B02F05E2`）。
  - 清数据 `Pixel_10_Pro` 实测：`firstLaunchPreparation = 18.0s` 完整跑完并记录 `PreviewHomeReveal = 6`、`PreviewSettingsSearch = 1`；首次 `HomeReveal`（`534.21ms`）**33/33 帧全部 `on_time=1`**（0 掉帧、0 `shader_compile`、0 `flush layers`）；`home.png` 核验无壁纸默认蓝与 Dock 观感正常。真机实测与浅色弹窗/日视图无壁纸滚动主观观感待确认。

## 2026-12-06 非金标 520ms 硬件圆角卡片展开重构与统一折中莫奈取色

- **非金标入场动画重构（解决“画面撕裂、卡顿、动画太快”）**：
  - 原先 `380ms` + `CubicBezierEasing(0.18f, 0.72f, 0.12f, 1f)` 在前 `100ms` 就冲到 `80.2%`，视觉上过快，且纯色 `#F5F7FA` 挖洞遮罩在浅色 `#F2F2F7` 课表上快速上划易产生横向切边撕裂感。另通过清数据对比实测排除了两项性能陷阱：`clipPath(Path)` 会触发每帧全屏 Stencil 模板缓冲与 20.7ms `shader_compile`（帧时飙到 17ms）；第二张离屏 `readyRevealLayer` 保留 `OnboardingReadyStage` 会触发每帧 14–34ms `flush layers`。
  - 最终方案（[InlineVersionWelcome.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/InlineVersionWelcome.kt)、[MainActivity.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/MainActivity.kt)、[OnboardingReadyStage.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingReadyStage.kt)）：
    - `MainActivity` 将已冻结的 `homeRevealLayer` 直接交给 `InlineVersionWelcome`，揭幕期间底层不再重复 blit。
    - `InlineVersionWelcome` 底层用零离屏开销的同色柔光渐变画布 + 柔和压暗蒙层，上层对 `homeRevealLayer` 直接使用硬件 `GraphicsLayer.setRoundRectOutline` 裁切（零模板缓冲、零 `drawDoubleRoundRect`、零 `flush layers`），配合前段 26% 白色胶囊融化、柔边阴影与 1dp 高光描边，从胶囊圆角平滑展开至 `deviceScreenCornerRadiusPx()`；时长延长至 **520ms**，曲线调整为更舒缓的 `CubicBezierEasing(0.24f, 0.48f, 0.20f, 1f)`；Ready 页在 `readyPageVisible && homeReady` 时于 split-rect 背景后预热 `drawCardMorph` 管线，点击时 `reveal.snapTo(0.001f)` 且 `OnboardingReadyStage` 即时早退。
  - `app/src/main/baseline-prof.txt` 增补 `com/kyant/backdrop/**` 规则。
- **个性化取色改为深浅色统一折中的谷歌莫奈（Monet）HCT + Score 算法**：
  - [GlowAccents.kt](file:///d:/Android%20studio/CourseSchedule/app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/GlowAccents.kt) 采用 5-bit RGB 量化 → `ColorUtils.colorToM3HCT` → 莫奈 ±15° 色相直方图活跃占比与高色度加权打分；去掉深浅色分叉逻辑，深浅模式共用同一折中主色，将 CAM16 色度收敛至 **`48..64`**（浅色卡片不过饱和，深色背景仍鲜亮通透），`contrastingAccent` 同步以 HCT 色调检索收敛至 `48..66` 色度并维持 WCAG ≥ 4.5:1。
- **验证与实测（隔离 Pixel 10 Pro、宿主 GPU、`-wipe-data` 清数据冷装，轨迹与展开中段截图在 `tmp/home-entry-v12/`；SDK ADB 5038/mDNS 无在线真机）**：
  - 非金标 520ms 硬件圆角卡片展开全程（`SleepDown.Onboarding.HomeReveal`，共 33 帧 `14.43ms..553.47ms`）：
    - **33/33 帧全部 `on_time=1`、`Early Present`**，**0 帧 `App Deadline Missed` / `Buffer Stuffing` / `Late Present` / 掉帧**。
    - 每帧耗时 **2.90–7.64ms**（**均值 4.36ms**，全部低于 120Hz 的 8.33ms 预算），点击首帧 **4.85ms**，`flush commands` 仅 **0.50–1.99ms**，`flush layers` **0 次**，`shader_compile` **0 次**。
    - 展开中段截图 `tmp/home-entry-v12/mid-reveal.png` 核验：柔和渐变底 + 阴影高光圆角卡片 + Dock 裁切整齐无撕裂无灰边。
  - 单元测试：`GlowAccentsTest` 6/6 通过；`py -3 scripts/check_architecture.py` 通过（706 文件）；完整 `assembleGithubRelease`（6 分 55 秒）与 APK v2 验签通过。签名包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,732,459 字节，SHA-256 `228667AAA025A92B192B1FFFADC4040B4B961B71A2540C3187493A15FA972F1A`）。真机清数据实测及多壁纸取色观感待确认。

## 2026-12-06 冷数据非金标展开首帧根治与莫奈 HCT 个性化取色升级

- **根治冷数据“刚进去瞬间”展开卡顿**（解释为何有缓存撤回重播不卡，清数据首启开场会卡）：
  - 原 `v7` 清数据 Perfetto 轨迹显示，点击「进入课表」后的前 3 帧存在 3 处叠加卡顿：① Frame 0 仍 `progress == 0f` 重绘了完整 `OnboardingReadyStage` + 共享玻璃背景（`flush layers` 4.65ms + `DrawFrames` 18.51ms → 25.74ms `App Deadline Missed` 并把后续 2 帧顶成 `Buffer Stuffing`）；② 展开期间 `OnboardingReadyStage` 仍留在树中，其胶囊按钮抬手回弹（`rememberCouiCapsuleMaterial` → `DrawBackdropNode` / `CouiCaustic`）及 4.4s 烟花时钟继续每帧触发 `AndroidOwner:draw`（5.51ms）并在第 2 帧触发 `DrawBackdropNode` 13.68ms JIT 编译导致直接掉帧（37.4ms 间隔）；③ `InlineVersionWelcome` 预热仅在 `64×64` 小矩形上画胶囊且未等待 `homeReady`，未命中真实全屏展开管线。
  - 修复：`InlineVersionWelcome` 在 `HomeReveal` 启动瞬间先 `reveal.snapTo(0.001f)` 直接跳过首帧 `OnboardingReadyStage` 重绘，改为 2-op（`TextureOp` + `FillRRectOp`）揭幕绘制；并将预热改为在 `readyPageVisible && homeReady` 后（位于冻结首页层之上、split-rect 不透明 Ready 背景之下）调用同一套 `drawRevealCurtain` 绘制 3 组真实全屏姿态（起点胶囊 `0.04`、中段非胶囊圆角 `0.48`、末段贴边半透明 `0.96`），同时预热 Vulkan 管线与 ART JIT。
  - `OnboardingReadyStage` 在非金标内联点击触发 `onReveal` 时立即早退（`revealTriggered = true`），彻底切断展开期间的烟花动画、按钮回弹与 `DrawBackdropNode` / `CouiCaustic` 渲染节点失效（金标 `VersionWelcomeActivity` 路径不受影响）。
  - `app/src/main/baseline-prof.txt` 增补 `com/kyant/backdrop/**` 规则，安装期直接 AOT 编译 `DrawBackdropNode`。
- **个性化取色升级为谷歌莫奈（Monet）HCT + Score 算法**：
  - `GlowAccents.kt` 重写 `wallpaperThemeAccent`：对采样壁纸做 5-bit RGB 量化并转换至 `ColorUtils.colorToM3HCT`（CAM16 + CIE L*），使用莫奈 ±15° 色相直方图活跃占比与高色度加权打分（让鲜艳前景主体胜过更大面积的灰暗背景，同时保留极暗有色壁纸的真实色相与纯灰壁纸回退默认蓝），再在各色相的 sRGB 峰值色度区间做 Vibrant HCT 映射。
  - `rememberWallpaperThemeAccent` 正式启用 `dark` 参数：通过 `monetControlAccent` 在深色模式下基于 HCT 提亮明度并保持高色度，浅色模式下保留饱满鲜亮主色；`contrastingAccent` 改用 HCT 色调二分检索（锁定高色度与稳定 CAM16 色相），替代原先易发灰发暗的 HSL 截断，仍严格满足 WCAG ≥ 4.5:1 对比度。
- **验证与实测（隔离 Pixel 10 Pro、宿主 GPU、`-wipe-data` 清数据冷装，轨迹在 `tmp/home-entry-v8/`，且特意在 Ready 进场仅 1.2s 烟花未播完时点击“进入课表”；SDK ADB 5038/5037/5539 与 mDNS 无在线真机）**：
  - 首启预演 `SleepDown Onboarding.firstLaunchPreparation`：**15,788.51ms**。
  - 非金标 380ms 展开全程（`SleepDown.Onboarding.HomeReveal`，共 24 帧 `8.19ms..391.55ms`）：
    - **24/24 帧全部 `on_time=1`（0 帧 `App Deadline Missed`、0 帧 `Buffer Stuffing`、0 帧 `Late Present`、0 掉帧）**。
    - 点击首帧由 `25.74ms` 降至 **`6.12ms`**（RenderThread `DrawFrames` 由 `18.51ms` 降至 **`1.78ms`**，`flush layers` **0 次**）。
    - 展开全程 `JIT compiling` **0 次**、`shader_compile` **0 次**、`AndroidOwner:draw` 峰值由 `5.51ms` 降至 **`0.61ms`**，每帧总耗时稳定在 **4.47–9.53ms**。
  - 单元测试：`GlowAccentsTest` 6/6 全部通过；`py -3 scripts/check_architecture.py` 通过（706 文件）；完整 `assembleGithubRelease`（7 分 01 秒）与 APK v2 验签通过。签名包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,732,459 字节，SHA-256 `213A185A0424F694CAC2271B7A7BD2A5454B5F3FB2B0E29B2FBF99189F9B9EB1`）。真机清数据实测及多壁纸取色观感待确认。

## 2026-12-06 首启预演瘦身、Baseline Profile 补齐与非金标揭幕 GPU 离屏冻结

- **补齐安装期 AOT Baseline Profile**：原 `app/src/release/generated/baselineProfiles/baseline-prof.txt` 停留在 2026-07-30（含 `0` 条 COUI / 引导 / Dock / HomeSwitch 规则），`third_party/coui-kit/src/main/baseline-prof.txt` 仅 3 条，导致冷装首启依赖多轮点击触发 ART JIT。现新增 `app/src/main/baseline-prof.txt` 并扩充 `third_party/coui-kit/src/main/baseline-prof.txt`，覆盖 `MainActivity`、`InlineVersionWelcome`、`ScheduleAppUi`、引导、首页（Dock/Switch/日周视图）、玻璃、COUI 设置及 COUIKit 核心热路径。Release 合并展开后共 60,485 条规则（COUI 5,570、引导 1,412、首页 4,609），编入 `assets/dexopt/baseline.prof`（17,623 字节）。
- **缩短首启隐藏预演时间并确保落盘**：`FirstLaunchPreparation` 升级为 `first-launch-ui-v7-*.stamp`。隐藏预演中对引导步骤与 4 张功能插画使用无动效直切（`scrollToPage` + `stepReducedMotion`），`OnboardingReadyStage` 增加 `rehearsalPreview` 单帧峰值预演去掉 4.4 秒烟花空等；引导步骤收敛为 3 个代表页（`Features` / `StyleSetup` / `ImportContent`），高校搜索与设置搜索各跑 1 轮（共用 `CouiSearchBar` 合计 2 轮），底栏保留 10 次切页与 7 次融球（每组首轮落稳 + 次轮 65ms 运动中采样，兼顾直装首启 JIT 与 GPU 管线）及 1 次翻周，看门狗收敛为 20 秒。进入协议页后延迟 2 帧再挂载首页，避免与开场切页尾帧竞争。
- **根治非金标入场揭幕卡顿、补齐屏幕圆角并调慢尾段节奏**：
  - `MainActivity` 在内联引导到达 `Ready` 且首页就绪后，将底层 `CourseScheduleAppUi` 一次性录制到 GPU 驻留的 `GraphicsLayer`（`CompositingStrategy.Offscreen`，零 CPU 读回），在 Ready 页及揭幕全程只做 1 次纹理 blit（`homeRevealActive` 改用 `AtomicBoolean` 避免点击首帧重组），揭幕完成后直接切回实时绘制；API 35+ 的状态栏恢复推迟到揭幕完成并卸载引导 140ms 后执行，既不与揭幕竞争 `insets_animation`，也不与退场首帧撞车。
  - `InlineVersionWelcome` 隔离 `exitState` 与 `BackHandler` 叶子节点，点击首帧零整树重组；揭幕扩展圆角从胶囊半高平滑插值到 `deviceScreenCornerRadiusPx()`（真实屏幕物理圆角）并在末段 8% 平滑淡出遮罩，曲线调整为 `380ms` + `CubicBezierEasing(0.18f, 0.72f, 0.12f, 1f)`（起步利落、尾段舒缓减速）；在 Ready 页不透明背景后预先绘制不透明与半透明两种 `drawDoubleRoundRect`，消除揭幕首帧与末段 `DRRectOp` 着色器缓存未命中。
  - `ScheduleAppUi` 将 `shouldRecordStableDetailFrame` 与 `screenGraphicsLayer` 录制门控到 `launchPromptsReady`，避免揭幕结束首帧叠加整屏二次录制。
- **隔离 Pixel 10 Pro（宿主 GPU、`-wipe-data` 全新应用数据冷装）Perfetto 前后实测**（轨迹在 `tmp/home-entry-v7/`，对照 `tmp/home-entry-fix/`，采集后已关闭模拟器；SDK ADB 5038/5037/5539 与 mDNS 均无在线真机）：
  - 首启预演 `SleepDown Onboarding.firstLaunchPreparation`：**35,037.64ms（触发 35s 超时，未跑到设置搜索且未写 `.stamp`） → 16,963.56ms（完整跑通 4 张插画、高校搜索、10 次首页切页、7 次融球及 `PreviewSettingsSearch = 1`，正常落盘 v7 `.stamp`）**；加上前置 21 个 COUI 桶（1.91s）总计 18.87s。
  - 非金标 380ms 圆角入场揭幕（`SleepDown.Onboarding.HomeReveal`，0–400ms 全程 23 帧）：
    - `shader_compile` 缓存未命中 **0 次**，`MeshOp` **0 次**，`insets_animation` **0 次**。
    - 主线程 `Recomposer:recompose` 均值 **0.63ms**（峰值 **3.18ms**，原点击首帧 15.10ms）；`Choreographer#doFrame` 均值 **6.48ms**（峰值 **14.33ms**）；`postAndWait` 均值 **2.81ms**（峰值 **9.97ms**，原 44.24ms）。
    - RenderThread `flush commands` 均值 **0.83ms/帧**（峰值 **7.46ms**，原 15–27.5ms/帧）；`DrawFrames` 均值 **9.34ms/帧**。
    - FrameTimeline：点击首帧 25.74ms 后，整个展开过程全部 24 帧（23ms–429ms）稳定在 **4.33–16.27ms**，末段卸载与状态栏恢复完全错开。
- **验证与产物**：
  - `py -3 scripts/check_architecture.py` 通过（706 个生产文件）。
  - `VersionWelcomeUiTest` 8/9 通过（仅既有未提交改动中的 `inlineNoticeWaitsForUninterruptedHomeIdleAndResetsForTheNextNotice` 因 `runOnIdle` 在测试内推进协程时钟而失败，未改动该用例）。
  - 完整 `assembleGithubRelease` 通过（7 分 23 秒，含 R8、资源压缩、`lintVital`、`compileGithubReleaseArtProfile` 与签名），APK v2 验签通过。签名包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,732,459 字节，SHA-256 `A8C5279647DDF0C2AA0AC4BA3D29FA849AD81CBB33007C21350C43F2222C4CBD`）。真机清数据实测手感待复测。

## 2026-12-06 首登公告延后与非金标揭幕渲染

- 「欢迎加入交流群」等非金标内联首登公告等首页处于前台、可交互且连续空闲 1.5 秒后再展示。切页、进入导入或其它覆盖层、失去窗口焦点会中断等待。公告已显示后由现有确认和关闭流程接管。强制协议仍按原启动流程处理。
- 非金标完成页保留入场光晕及粒子。共享背景到达完成页后停止持续呼吸，粒子随入场时钟停稳，避免等用户点击时积压全屏帧。API 29 起用 HWUI 的双圆角矩形绘制同一胶囊揭幕，API 26–28 保留 Path 绘制。

## 2026-12-06 首登公告与剩余入场慢帧的关系

- 用户反馈手机使用 `78A4C995…` 仍卡，要求核对首登公告。同一签名包在已确认显示公告的首次入场和公告已读后的重播，应用最长帧分别为 60.56 与 62.17 ms。按手指抬起重新对齐，前 350 ms 的揭幕阶段分别为 59.33 与 62.17 ms。公告显示的一轮在约 717 ms 有一次 14.41 ms 的测量布局，其中正文测量 3.49 ms。
- 另用独立 Android 16 Pixel 10 Pro 数据镜像复跑同一 APK 的首次入场和四次同进程重播。第一次的最长帧是抬指后 10.10 ms 进入的 96.13 ms 帧，早于公告显示资格，FrameTimeline 标为 App Deadline Missed 与 Buffer Stuffing。揭幕区间主线程最长 RenderThread 同步等待 44.24 ms。复跑中公告发放和原定已读分组未充分验证，不能将其作为公告净增耗时的对照。轨迹在 `tmp/home-entry-notice-ab/`，确认有公告的原始对照在 `tmp/home-entry-fix/`。
- 旧版公告建窗的长帧已有确证。当前同窗口公告仍有布局和动画开销，揭幕在公告出现前即可产生明显慢帧。SDK ADB 5038、5037、5539 和 mDNS 未发现在线真机，隔离模拟器已关闭。

## 2026-12-06 非金标引导交接减少渲染竞争

- 非金标首次引导在开场动画与关键着色器准备之后、正常引导操作之前，使用原窗口依次提交 COUI 预热桶。隐藏阶段去掉空闲帧间隔，最多运行 6 秒。保持原引导页、搜索和日周设置切页预演。走过内联引导的 Activity 后续不再启动同一批空闲预热。
- 该 Activity 的首登公告用首页根布局中的实底 COUI Alert。沿用原按钮、文案、可滚动正文和已读标记，在退场结束后确认。强制协议和金标所用的原生弹窗入口沿用现有行为。
- 使用同一 Android 16 Pixel 10 Pro 模拟器配置、独立的新数据镜像及宿主 GPU 比较新旧签名包。新版引导前 21 个 COUI 桶在 1.65 秒内完成提交。真实末页点击后 4 秒内首次应用最长帧 98.23 → 60.56 ms，主线程最长帧 96.01 → 40.22 ms。公告正常显示，确认后重播不重复出现，重播的应用最长帧 205.42 → 62.17 ms。修复版两段入场轨迹均无 COUI 补预热及 MainActivity 新建公告窗口。
- 新版模拟器的既有全流程预演仍触及 35 秒看门狗，记录到全部四张插画、五轮引导搜索、21 次首页切换及 11 次融球。首次点「继续」仍有长帧，应用最长帧 547.88 → 309.16 ms。原始对照见 `tmp/home-entry-frame-check/` 和 `tmp/home-entry-fix/`。SDK ADB 5038、5037、5539 和 mDNS 未找到在线真机。
- 新版进首页后首次由课表切到设置，实测 RenderThread 仍有一次 127.17 ms 的着色器 cache miss，应用最长帧 381.68 ms。本轮没有采集该场景的同机旧包对照。隔离模拟器已关闭。
- 20 项定向测试、架构检查、差异检查、完整 `assembleGithubRelease` 和 APK v2 验签通过。签名试用包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,716,075 字节，SHA-256 `78A4C9957B0B9B148C960CAF8F657E0CF249F68C166B5723986182105CFBA858`）。

## 2026-12-06 当前签名包引导入场卡顿定位

- 用 Android 16 Pixel 10 Pro 隔离模拟器，宿主 GPU 渲染，安装已交付的签名包 `F2462909…`，从全新应用数据冷启动。原始 Perfetto 记录在 `tmp/home-entry-frame-check/`，覆盖首次点继续、末页入场、首次揭幕进课表、公告阅读后重播及普通冷进程启动。采集后已关闭隔离模拟器。SDK ADB 5038、5037、5539 与 mDNS 未发现在线真机。
- 首次按「进入课表」后，实际揭幕区间的 18 个应用帧均晚呈，应用 FrameTimeline 均值 17.46 ms、最长 23.80 ms。在此区间采到的应用主线程帧远短于揭幕结束后的尖峰。
- 同次首次入场在揭幕后运行 `COUI.Warmup.Bucket.3` 和 `Bucket.4`。点击后约 0.65 s「欢迎加入交流群」新建独立窗口，与 `Bucket.4` 时段重合。该帧主线程 96.01 ms，其中重组 22.83 ms、窗口遍历 72.68 ms，FrameTimeline 上公告首次呈现为 98.23 ms。轨迹含 `wm.addWindow`、首次 relayout 与缓冲分配。
- 公告已读后的重播没有新建公告窗口。首页重新获得焦点后启动剩余 COUI 预热，从 `Bucket.7` 起，`Bucket.18` 内实测 RenderThread 着色器 cache miss 186.70 ms，其中驱动链接 177.77 ms。预热与公告建窗是各自可出现的负载。普通启动也有首帧开销，当前路径由系统启动画面及首页就绪门控制首绘。
- 本轮定位使用同一 APK。最新版真机各阶段耗时仍待测，应用源码及交付 APK 未更新。

## 2026-12-06 非金标引导揭幕、日视图顶栏与个性化取色

- 内联引导用已经挂载和提交过帧的实时首页。进入课表时只画一块浅色遮罩，孔洞从实际胶囊布局的位置展开到全屏，时长 280ms。应用不再为这段入场录制图层、读回位图、预演四帧或做跨界面内容混合。
- 内联 Ready 按钮直接传 Compose 的窗口坐标，减少动态效果时直接进入。SharedViewKit 引导仍使用原来的原生按钮入口。首页准备、继续导入标记及原有启动提示协调仍由各自宿主处理。
- 日视图顶栏渐变只由实际内容相交触发。使用可见列表项的偏移、高度与顶部内边距计算是否进入渐变区，回到无相交的位置后淡出。按原有日周滚动状态路由同步到顶栏。
- 通用设置的「个性化取色」默认开启，随设备视觉偏好持久化，通过主题即时应用到已有的壁纸控件色链路。壁纸控件色的 HSV 明度小幅上调，Dock 继续按自身材质计算选中项对比度。关闭后跳过壁纸主题取色，控件使用默认蓝色。
- ADB 5038、5037、5539 和 mDNS 未找到设备，非金标冷场景的实际帧时待测。
- 22 项定向测试、架构检查、差异检查与完整 `assembleGithubRelease` 通过。APK v2 签名已验，DEX 包含个性化取色设置，与旧引导揭示预演关联的追踪标记已移除。试用包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,716,075 字节，SHA-256 `F24629099B33A605BE264528C2EA13FDF946312222672A5DD24E8C3D4CDD0161`）。

## 2026-12-05 非金标揭示预演、导课加号与无课胶囊

- Ready 页提早启动最终入场准备。首次实际揭示前，用生产首页、Ready 位图和同一个圆角裁切绘制函数，在相同窗口隐藏预演四个关键进度。逐帧等待提交，通过 `SleepDown.Onboarding.PreviewHomeReveal` 计数。按进程复用 GPU 预演结果，已准备过的后续重播直接进入。快速点击给演练有限等待时间。
- 导课加号从实时底窗接管后只铺实际的圆角壳体。目的页面等内容开始淡入才参与绘制，背景随着深度渐进交给按窗口坐标对齐的快照。加强 360px 背景副本的模糊并提前混入，保留一次预滤波路径。
- 导课加号开合共用同一套内容交接。纯色壳在展开进度 0.16 前保留原加号，0.16 至 0.42 和导课页互相淡入。返回时页面先交还到扩大的圆角加号按钮，收圆前再接上原按钮的光效快照。
- 日视图今天、其他日期和第二天预览的空态都使用较小的标签胶囊。凝光复用周视图特殊课程带的原生材质与模糊强度，液态玻璃使用现有玻璃胶囊。
- 本轮检查 SDK ADB 5038、5037、5539 及 mDNS 均未找到设备。首启帧时、加号白框及材质效果待实机验证。
- 26 项定向测试、架构检查、差异检查和完整 `assembleGithubRelease` 通过。APK v2 签名已验，DEX 含揭示预演与无课胶囊标记，Release 编译产物含加号开合交接函数。试用包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,716,075 字节，SHA-256 `6CC9409E44D72F2EBDE185F90E8B5DB926BC27461D9BD19AE984ABEE0704543D`）。

## 2026-12-05 首登公告、日视图与非金标节奏

- 非金标引导在 Ready 页预录首页和 Ready 位图，点击后直接使用已就绪图像，离场不再等待位图读回。首页已冻结为位图时，用一次圆角裁切覆盖 Ready 背景。页面恢复实时绘制后再移除过渡层。
- 首登公告使用单个 COUI 实底窗口，取消对首页整窗的实时采样。首页接管后留出窗口稳定时间再放行公告，公告显示期间暂停通知授权、更新、备份恢复等启动提示。
- 日视图的「今天没有课程」用居中的中性材质胶囊呈现。顶栏渐变按安全区和日视图内容起点收窄，隐藏预演复用同一范围。
- 非金标无缝回弹移除，打开 400ms、返回 333ms，保留原有打开与返回缓动及上下入口位移。首启帧时、公告视觉与日视图仍等真机复测，ADB 5038、5037、5539 和 mDNS 均未找到设备。
- 27 项定向测试通过，覆盖引导、弹窗生命周期、日视图空态相关逻辑与无回弹转场。架构检查、差异检查和 `assembleGithubRelease` 通过。已核验 APK v2 签名，试用包 `app/build/outputs/apk/github/release/app-github-release.apk`（2.0.4 / 40，8,716,075 字节，SHA-256 `945EB76CC8320E455853921DC791DE33C2A84FDB32C71B1069C0A152E4ED5FE5`）。

## 2026-12-05 首次入场、加号壁纸衔接与课程表单材质

- 非金标引导在 Ready 页面稳定后预录真实首页和首页自用的后景，转场时用扁平的 Ready 与首页位图绘制原有胶囊裁切揭示。揭示完成后恢复实时首页并等帧提交。位图准备有时限，异常时回到原绘制路径。
- 导课加号开始动画前让目标窗口接管原按钮。底层 View 隐藏并提交窗口帧后再采集实际壁纸与 Dock，不再在按钮周围用插值补图。清晰时用实际窗口尺寸，背景模糊仍复用 360px 副本；采集超时使用实时底窗。
- 应用内非金标无缝转场保留 360ms 打开与 300ms 返回，末段在原中心轻微越过终点并收稳。引导入场和单节课编辑器有各自原有曲线。
- 新增单节课展开时从原空课格的中性材质自然过渡到编辑既有课程所用的表单材质。保存、取消及课程草稿语义沿用原流程。
- 本轮 SDK ADB 的 5038、5037、5539 和 mDNS 均未发现设备。首次开场帧时、壁纸纹理及实机回弹仍待验证。
- 54 项定向测试、架构检查、差异检查与完整 `assembleGithubRelease` 通过。成品 `app/build/outputs/apk/github/release/app-github-release.apk`，版本 `2.0.4` / `40`，大小 `8,716,075` 字节，SHA-256 `3D55152BC4206CEC00AB19213B443186C860F3EFEC2784BB7381D3E77E1C2229`。已核验 APK v2 签名及 DEX 中的新引导位图路径。

## 2026-12-05 非金标无缝转场与首页单节课编辑器

- 首次渲染准备改为 `first-launch-ui-v6-*.stamp`。按日↔设置、日↔周、周↔设置三组各跑 5 轮，三组各自先完整落稳再连续提交运动帧。组内共 30 次切页、20 次融球开合，保留搜索预演和翻周。35 秒看门狗不记未完成的缓存。
- 非金标引导进首页保留原胶囊按钮与裁切揭示。在位于引导下方的真实首页就绪后分别录制 Ready 和首页图层，提交帧后才进入转场。硬件帧未确认时退回原实时绘制。
- 应用内非金标无缝打开 360ms、返回 300ms，沿用原缓动。顶部或底部入口的中心随展开分别向下或向上移动，尺寸与最终位置仍按原时序完成。圆按钮从圆内下缘取色，只把纯色扩展到转场壳体；加号、光效等源画面以原始尺寸跟随中心淡出。普通源卡片从下缘取色并延展内部像素。原界面后景在转场前生成最长边 360px 的低成本模糊副本，运动中按缩放量和清晰底图混合；金标可用时走系统链路。
- 首页单节课编辑器沿用原时序、轨迹和缓动。日周卡片用实际源材质和文字规格接管，周卡片使用未裁切几何和实际可见范围。表单完成布局后同步切换原卡片与接管层。正文按比例放大，壳体继续延展底色与轮廓，编辑器表面跟随原有显隐进度接入。
- 重新枚举本机 SDK 的 5038、5037、5539 和 mDNS，均未找到设备。真机上的冷启动帧时与动画衔接仍需复测。
- 57 项定向测试通过，覆盖上下入口位移、圆形按钮纯色延展与图标尺寸、卡片底部像素、课程编辑器几何、引导预演和金标规则。完整 `assembleGithubRelease`、架构检查和差异检查通过。试用包为 `app/build/outputs/apk/github/release/app-github-release.apk`（`2.0.4` / `40`，`8,716,075` 字节，SHA-256 `21ACAFC7DB1E208E92C1136298B20DC184B27ECF0EB30E0161C3ABF8DCB4FFDE`）。已验 APK v2 签名和 DEX 中的 v6 及预热计数标记。

## 2026-12-05 缩短首次预热并统一非金标无缝转场

- 日视图顶栏常驻渐变模糊，覆盖状态栏和标题后向下过渡。预热的示例日视图也录制同类渐变。继续按钮用 300ms 从灰色过渡到 COUI 亮态，点击仍由准备完成状态控制。
- 预热改用与正式首页相同的非隔离 Dock 背景采样。三页首轮等完整甩尾与融球落稳，后四轮在动画中间提交帧并重定向。两处搜索先完成一次开合，余下轮次以同样方式重复，退出时等待收稳。采用 `first-launch-ui-v5-*.stamp`，预演协程设 35 秒上限，超时开放继续且不记已完成。
- 只读参考本机 CampusMeow Flutter 客户端 `55bf1320` 首页的 `OpenContainer.seamless`，公共动画包来自已提交的 `674248b3`。非金标跨 Activity 和课表详情 Morph 使用 450ms 开场、378ms 回程的同参数曲线。底部延展以圆角内侧像素行补齐，保留中间页脚。引导最后的内联开场等首页提交一帧后开始，复用 Ready 的硬件图层，避免每帧重画欢迎材质和粒子。
- 本轮 ADB 的 5038、5037、5539 及 mDNS 均未找到设备。冷启动耗时、融球首个交互及非金标内联绘制帧时待真机复测。
- 42 项定向测试通过，覆盖引导、日周切页、非金标曲线、底部独立像素行、金标后端。架构、差异检查和完整 `assembleGithubRelease` 通过。试用包为 `app/build/outputs/apk/github/release/app-github-release.apk`（`2.0.4` / `40`，8,699,691 字节，SHA-256 `807F1DDE1F30F89E23A2D25EDA5FCC58BC3AFF1DEA363708B606C765036528F9`）。已验 APK v2 签名与 DEX 内的 v5 缓存、按钮亮起和正式 Dock 背景采样标记。

## 2026-12-05 首次预热均衡覆盖日视图、周视图和设置

- 首次预热的底栏顺序为「设置 → 日 → 周 → 日 → 设置 → 周 → 设置」，连跑 5 轮。六个有向切换各执行 5 次，共 30 次切页，其中 20 次融球收回或展开。每次等待正式页面甩尾、融球弹簧和窗口帧提交，走完后在设置页继续搜索预演。第一次进入周视图时预演往返翻周。预热标记更新为 `first-launch-ui-v4-*.stamp`。
- 从实际源码序列核对六个方向的次数，通过架构检查。Perfetto 的 `SleepDown.Onboarding.PreviewHomeSwitch` 和 `SleepDown.Onboarding.PreviewDockSwitch` 可分别核对两组次数。
- 4 项 `HomeSwitch` 定向测试和完整 `assembleGithubRelease` 通过。已核验 APK v2 签名和 DEX 中的 v4 标记及两个计数。试用包为 `app/build/outputs/apk/github/release/app-github-release.apk`（`2.0.4` / `40`，8,699,691 字节，SHA-256 `55599F2898A9F42902A54072A4561DF7111A2C66D68A610958924766CECA4F8C`）。真机预演计数与帧时待测。

## 2026-12-05 欢迎预热时序、课表甩尾与金标回程

- 欢迎入场和波纹完整结束后才启动 COUI 着色器准备与隐藏预演。开场显示「你好」，预热期间显示「正在优化应用」和 COUI 加载环。引导预演完成后用切周标题现有的 `HomeHeaderText` 改为「还需要一点点时间」，继续按钮在整个准备期间置灰。
- 沿用完整引导、12 次融球与两处各 5 轮搜索。融球预演与真实 `HomeSwitchPane` 的首页/设置切换同时执行，等待页面及内容甩尾和融球弹簧落稳再计数。使用临时示例课表走生产日周视图和周 Pager，再执行正反翻周及日周切换。准备完成标记更新为 `first-launch-ui-v3-*.stamp`，页面切换计数为 `SleepDown.Onboarding.PreviewHomeSwitch`。
- 金标回程在设备声明支持默认类型时，退出前向 SDK 显式提交默认返回配置。已挂载且仍呈现的实时按钮即使被系统暂时设为 `INVISIBLE`，也继续作为原返回目标。真实目标缺失仍走设备能力声明的安全回退。新增日志记录返回类型。PLJ110 未在线，5038、5037、5539 与 mDNS 都为空，设备上的返回效果待复测。
- 欢迎引导、首页切换、周甩尾、SharedViewKit 共 51 项定向测试通过。架构检查、差异检查与完整 `assembleGithubRelease` 通过。签名包为 `app/build/outputs/apk/github/release/app-github-release.apk`（`2.0.4` / `40`，8,699,691 字节，SHA-256 `A303BD671501E4854A3348FB71C089A5362ADC85C94A0A963277E16F39566DF3`），已核验 APK v2 签名、GitHub 金标开关和包内预演及回程标记。

## 2026-12-05 完整首次引导预演

- 首次缺少本轮渲染准备标记时，欢迎页持续显示「正在优化应用」和 COUI 加载环，继续按钮在准备期间置灰。正常「你好」在准备结束后显示。继续沿用首次 Launcher 进入的门控和减少动态效果设置，重播引导与经典版本欢迎页跳过预演。
- `FirstLaunchPreparation` 用临时状态绘制协议、四张功能插画、视觉风格、外观视图、通知、AI、权限、导入选择、两种导入内容和准备就绪页。使用生产切页动效，覆盖层挡住预演画面，协议同意、偏好保存、键盘、权限申请和导入动作仍由正式引导处理。
- Android 14+ 预演真实 COUI Dock 在周视图与设置之间切换 12 次。引导内高校搜索与设置搜索分别运行 5 轮完整展开及收起。每段等待动画落稳和窗口帧提交，Perfetto 关注 `SleepDown.Onboarding.PreviewIllustration`、`PreviewDockSwitch`、`PreviewEduSearch` 和 `PreviewSettingsSearch`。成功后写入 `first-launch-ui-v2-*.stamp`。单场景看门狗为 15 秒，健康场景按实际绘制完成继续。
- 四张功能插画将连续动画值推迟到图层或绘制阶段读取。AI 插画通过一次显隐阈值启动浮层入场，避免主插画的动画值逐帧重启子动画。
- `VersionWelcomeUiTest` 7 项通过，覆盖预热状态的固定文字和按钮门控以及正式引导流程。架构检查、差异检查与 `assembleGithubRelease` 通过。已核对新包的预演标记和 APK v2 签名，版本为 `2.0.4` / `40`，路径 `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `8,699,691` 字节，SHA-256 `503F7202D04E9675B8A8466E2D09D840C455D034458E96FE6024002164A1B7D7`。PLJ110 的实际预演次数和冷缓存帧时仍待复测。

## 2026-12-05 首次引导等待文字轮换

- 按用户澄清，在欢迎页同一位置轮流显示「你好」和「正在优化应用」加 COUI 加载环，每 1.6 秒切换。复用 COUI 加载弹窗的原生加载环，正文不带标点。准备结束时回到「你好」，继续按钮恢复可用。
- 7 项引导测试通过，包括同一时刻仅显示一组内容、加载环跟随优化文字和继续按钮的启用时机。签名 `assembleGithubRelease` 通过，核对 APK 内的文案与 COUI 加载环、版本 `2.0.4` / `40`、APK v2 签名。产物为 `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `8,683,307` 字节，SHA-256 `83C5272C5998C6D581F9A1537629D1DAE288C8043C40725E1741D19B28D05087`。

## 2026-12-05 首次引导的隐藏渲染准备

- 用户在上一轮签名包上反馈首点「继续」和首次融球仍卡。本轮只对从 Launcher 自动首次进入完整引导、设备支持且缺少本轮准备标记的场景置灰继续按钮并显示准备状态，具体文案和轮换方式见上节。设置重播、经典版本欢迎、已完成引导后撤回协议再进入，以及使用减少动态效果的用户跳过该阶段。
- `FirstLaunchPreparation` 把真实协议页和真实 `CouiHomeDock` 放在不透明欢迎背景后，等待协议页入场和底栏两轮关闭/展开的实际动画完成及窗口提交。底栏演练只改局部选中状态。协议页实景准备后复用进正式引导，旧的引导空闲近似预热移除。欢迎背景在准备期间使用分块的不透明填充，避免全屏清屏优化丢弃之前的绘制。
- 完成标记存 `codeCacheDir`，以设备系统构建指纹和预演版本命名。缺少硬件渲染或 10 秒内无法确认完成时仍开放继续，成功提交后才记录。支持 COUI 融球的 API 34+ 设备就绪后也同步标记旧的两个底栏空闲分片，避免重复预热。
- `VersionWelcomeUiTest` 共 7 项通过，覆盖首次 Launcher 门控、手动重播与撤回协议时绕过、等待文案和继续按钮从禁用到启用，以及既有引导流程。架构检查与差异检查通过。
- `assembleGithubRelease` 通过，试用包在 `app/build/outputs/apk/github/release/app-github-release.apk`。核对版本 `2.0.4` / `40`、APK v2 签名及 `SleepDown Onboarding.firstLaunchPreparation` 追踪标记。大小 `8,683,307` 字节，SHA-256 `723054B74E0D859FE2E8CB0C02E3873FC0CFF4B985BCEC39178D0B90E7584D04`。真机首次交互的帧时对照待补。

## 2026-12-05 后台教务脚本清理与新品复核

- 经本机阿里云 CLI（`ecs RunCommand`，实例 `i-bp14b4f1gyj5b6x6oe60`，`cn-hangzhou`）只读查询生产 `edu_scripts`：清理前 43 条。按 `HaoZai000/edu-ai-dock` 当前 `index/school_index.json`（106 所学校）逐条核对学校与入口，删除已合入的 28 条（id `1`–`26`、`29`、`30`），剩余 15 条（id `27`、`28`、`31`–`43`）。
- 删除在单个事务内执行，并为每条写入 `audit_logs`（`admin_id=1`、`action='delete_edu_script'`、`result='success'`，共 28 行），删除后回读总数 15。`.sleepdown-secrets/production-credentials.txt` 中的账号在生产库已不存在（现仅所有者「小漫君」），因此未走管理 API；该文件需后续更新，否则管理台与 `Deploy-Production.ps1` 的登录类操作不可用。
- `id 7`、`10` 的学校名写作「新疆应用职业技术大学」，但入口 `yzfw.xjavtu.edu.cn` 页面标题为「新疆农业职业技术大学」，与已合入的 `XJAVTU` 同校，按重复上传删除。`id 26`（成都理工）、`29`/`30`（新疆农业，`yzfw` 老正方入口）与 `id 7`/`10` 在删除前已下载到 `tmp/edu-uploads/`，如需比对旧入口可回看。
- 剩余 15 条复核（当时未合并；后续已按用户授权规范化入库）：
  - **可直接规范化入库**：`35` 广西轻工技师学院（YN 智慧校园，Angular 注入、取消中断、课程→配置→作息→notify 顺序与 `semesterStartDate`/`semesterTotalWeeks` 均正确）；`41` 东莞职业技术学院（强智 `jsxsd`，学期下拉、取消、`semesterTotalWeeks`、保存顺序正确）。
  - **需小修**：`32` 运城职业技术大学（校区作息与自定义时间处理最完整，但把作息写在课程之前，且入口是内网 `192.168.220.206`）；`34` 四川财经职业学院（顺序正确，残留 `console.log`、失败路径也调用 `notifyTaskCompletion`、只取首个校区）；`28` 中国地质大学（武汉）（学期下拉与单双周解析可用，但取消不中止、无作息保存、数据接口 `schedule/student-schedule.jsp` 未实测）；`31` 河南农业大学（金智，GBK 解码与学期列表可用，但作息为写死 8 节、保存顺序颠倒、取消回退默认学期）；`27` 重庆工程职业技术大学（`cqpue.edu.cn`，页面下拉可用，但入口是学校首页、`/jwglxt` 同源路径未验证，学期缺失时按当前日期猜测）。
  - **问题较多**：`39`/`38`「长春理工大学」实际是 **长春电子科技学院**（`changdian2001.com`），且 `saveCourseConfig` 使用 `{startDate,totalWeeks}` 错字段、把两节大节时间复制给每个小节；`33` 东北农业大学（入口为 webvpn，脚本按根路径请求 `/student/courseSelect/...`，跨 webvpn 前缀大概率失效；作息先于课程保存）；`36`/`37` 广东碧桂园职业学院（学期与 15 周写死，选择框不参与请求，取到作息却不保存）；`40`/`41` 同为东莞职院，`40` 为 `41` 的早期版本；`42`/`43` 常州工学院两份完全一致（`xqh_id=3` 校区写死、未处理单双周、保存结果不校验）。`40` 入口 `home.dgpt.edu.cn` 与 `jw.dgpt.edu.cn` 从外网返回 502，`33` 入口为统一认证，需校园网或 VPN 复核。
- **规范化并入库**：11 所学校 15 条上传合并为 11 个适配，提交 `7e2e9fe` 已推送 `HaoZai000/edu-ai-dock` `main`（作者 `xiaomanjun233`，维护者「SleepDown课程表AI」，`adapter_id` 复用各上传备注中的 `SLEEPDOWN_AI_<uuid>`）：
  - `CQPUE` 重庆工程职业技术大学、`CUG` 中国地质大学（武汉）、`HENAU` 河南农业大学、`YCVT` 运城职业技术大学、`NEAU` 东北农业大学、`SCPCFE` 四川财经职业学院、`GXQGJX` 广西轻工技师学院、`BGYPT` 广东碧桂园职业学院、`CCDZ` 长春电子科技学院、`DGPT` 东莞职业技术学院、`CZIT` 常州工学院。
  - 统一修正：桥对象与保存结果校验、取消中止并提示、保存顺序改为课程 → 配置 → 作息 → notify、`saveCourseConfig` 改用 `semesterStartDate` / `semesterTotalWeeks`；删除 `console.log`、失败后误调 `notifyTaskCompletion` 与未使用变量。
  - 写死项处理：`BGYPT` 学年学期与周数改读页面/校历；`CZIT` 校区改读页面隐藏域或课表记录（原写死 `xqh_id=3`）；`CQPUE`/`CUG` 移除按当前日期猜测学期；`YCVT` 入口改用学校公布的校外地址 `http://60.222.227.197/jwglxt/`（原为内网 `192.168.220.206`）；`NEAU` 按页面路径识别 WebVPN 前缀。按要求保留 `HENAU` 写死的 8 节作息与 `CCDZ` 接口推导的作息。
  - 验证：11 份 JS `node --check` 通过；`scripts/build_index.py` 本地构建 117 所学校 / 118 个适配通过；GitHub Actions `build-index` 已重建索引（`version_id` `2026-12-04T18:23:02Z`，117 所 / 118 个），回读新条目字段正确；Gitee 镜像 `com_haooz_account/edu-ai-dock` 已同步同一版本且包含 `CQPUE`。未做各校真实账号登录实测。
  - 后台剩余 15 条上传记录尚未删除，可继续回查原始上传；未改动 Android 代码。

## 2026-12-05 COUI 冷缓存与首次融球 Perfetto 接续

- 在 `codex/coui-kit-alpha21-upgrade` 现有工作树接续 Gemini 留下的 v5 预热实现。三份原始轨迹都在 `tmp/`，采集时间早于 v5 文件的最后改动。保留既有未提交改动。
- 用本地 Perfetto Trace Processor 按真实应用 PID `14729` 和窗口核对帧。 `perfetto-onboarding-cold-20261204.pftrace` 覆盖 Launcher 启动和设置详情，应用 FrameTimeline 最长 242.54 ms，RenderThread 单帧最长 474.04 ms，单次 Vulkan 管线编译最长 134.64 ms。 `perfetto-onboarding-continue-20261204.pftrace` 的第一次点击对应主线程 43.69 ms，其中 Compose 重组 35.37 ms，同帧 RenderThread 3.11 ms。 `perfetto-metaball-first-20261204.pftrace` 的首次切换有 94.24 / 96.81 ms 的 RenderThread 帧，内含 51.73 / 68.10 ms 的 Vulkan 管线编译，应用 FrameTimeline 最长 110.63 ms。三份文件均有部分厂商 systrace 条目解析失败，以上取自可解析的应用线程和 FrameTimeline。
- `CouiShaderWarmup` v6 优先用生产 `couiFloatingPair` 渲染附球融合和仅主胶囊的两种状态，再执行设置页模糊预热。首页预热改为不透明页面后方的同窗口原始像素绘制，使用宿主深浅主题，页面切换和覆盖层活跃时暂停。预热按窗口帧提交回调计入完成，开场和空闲预热分别保存缓存标记，保留 `COUI.Warmup.*` 轨迹切片。
- 引导开场动画收束后，在不布局且不暴露给无障碍的容器内预组合协议内容，点击继续后移入原转场。快速点击仍直接进入协议页。内联引导等外层转场结束后再准备首页，避免首次点击同时挂载整个课表。
- `compileGithubReleaseKotlin`、`VersionWelcomeUiTest`（6 项通过）、`assembleGithubDebug`、架构检查与 `git diff --check` 通过。Debug APK 在 `app/build/outputs/apk/github/debug/app-github-debug.apk`，SHA-256 `A8151CDBEC0DDBBE3F0D059D76AE6CFE5FFD64DEF8690407C2F4D03604C5FFB6`。
- 实机复测仍待进行。SDK ADB `5038`、OPPO Connect `5037`、`5539` 和 mDNS 均未发现在线手机。隔离 Pixel 10 Pro 模拟器的 Android 16 软件渲染实例完成 Debug 安装并报告 `LaunchState: COLD`，在点击前退出。宿主 GPU 实例重连后仍处于 ADB 离线状态，已关闭该测试实例。本轮未取到有效的新 Perfetto 轨迹。下一次在 PLJ110 对照首点继续、首次及后续融球切换的 `COUI.Warmup.*`、RenderThread 管线 cache miss 与 FrameTimeline。
- 用户随后要求打 Release 试用。 `assembleGithubRelease` 通过（4 分 17 秒，含 R8、资源压缩、`lintVital` 与打包），产出签名 APK `app/build/outputs/apk/github/release/app-github-release.apk`。已核对包名 `com.xiaomanjun.sleepdownschedule`、版本 `2.0.4` / `40`、APK v2 签名和本轮 COUI 预热及协议页 Trace 标记。文件大小 `8,666,923` 字节，SHA-256 `A4479B0FF86D88D81BF23179BFCABE499065442B806B550FF95D732EC7572E00`。交付本地试用包。

## 2026-12-04 恢复原生 Splash Screen、按 Nexio 做法迁移双风格 Adaptive Icon 与回退光粒子烟花

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成以下改动、产出签名正式包并完成真机覆盖安装（未改动性能/预热代码；未提交、未推送）：
  - **恢复原生系统 Splash Screen**（`MainActivity.kt`、`VersionWelcomeActivity.kt`、`values/styles.xml`；删除 `values-v31/`、`values-night-v31/`、`ic_splash_logo_light.xml`、`ic_splash_logo_dark.xml`）：
    - 移除自定义 `windowSplashScreen*` 与 `setOnExitAnimationListener` 接管逻辑，回到系统原生 120Hz `StartingWindow` 启动过渡（仅保留一次性的旧 `sleepdown_splash_theme` 运行时覆盖清理，确保覆盖安装旧测试包后立即恢复清单默认主题）。
  - **参照 Nexio 采用标准 `mipmap-anydpi-v26` `<adaptive-icon>` 并区分简约版与看板娘**（`AndroidManifest.xml`、`mipmap-anydpi-v26/ic_launcher_adaptive_*.xml`、`mipmap-night-anydpi-v26/ic_launcher_adaptive_*.xml`、`mipmap-xxxhdpi/ic_launcher_{minimal,kanban}_{light,dark}_{background,foreground}.webp`）：
    - 从仓库根目录四张 `1254×1254` 原图（`简约_浅色.png`、`简约_深色.png`、`浅色模式_看板娘.png`、`深色模式_看板娘.png`）生成 `432×432`（`108dp × 108dp`）全出血无透明角背景层 + 居中对齐 `72dp` 安全区前景层（简约版去除原图外圈细描边并衔接平滑双线性渐变背景，看板娘扩展四周柔和出血）。
    - 为全部 6 个桌面别名（`LauncherFollow/Light/Dark` 与 `LauncherKanbanFollow/Light/Dark`）及 `<application>` 接入独立 `<adaptive-icon>`，跟随模式在 `mipmap-anydpi-v26` 与 `mipmap-night-anydpi-v26` 分别声明以保留动态资源 ID；系统 Splash Screen 自动跟随当前启用的简约版或看板娘图标且深色模式无白边。
    - 保留原有 `ic_launcher_*` 栅格资源不变，确保 Compose `painterResource`、桌面小组件、实时活动和通知小图标零回归。
  - **准备就绪页烟花回退为上一版多层景深光粒子绽放**（`OnboardingReadyStage.kt`）：
    - 撤销长条 `drawLine` 烟花，恢复为 5 组光粒子绽放（`BokehOrb`、`LuminousBead` 双尾影、`StarGlint`）+ 26 枚缓漂流光微粒。
- 已执行验证：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=1`：通过（`BUILD SUCCESSFUL in 10m 21s`，含 Kotlin 编译、Manifest 与自适应图标打包、R8、Compose mapping、`lintVitalGithubRelease`、资源优化与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,666,923` 字节，SHA-256 `14B01D9579639FCE4AE244AAE7F87B9561BF77DA388DAC6B0E86AB920622F813`）。
  - 实机覆盖安装：经 Android SDK ADB `37.0.1`（客户端与服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:21`）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`，Android 17 / API 37）执行 `install -r` 返回 `Success`；设备 `base.apk` SHA-256 核验一致（`14b01d9579639fce4ae244aae7f87b9561bf77da388dac6b0e86ab920622f813`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-04 真实长条烟花重构与 Google 规范 Android 12+ Splash Screen 图标

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成以下改动、产出最新签名正式包并完成真机覆盖安装（未改动任何性能/预热代码，待用户抓取 Perfetto 轨迹后再定位；未提交、未推送）：
  - **准备就绪页烟花重构为真实高空长条菊花/垂柳烟花**（`OnboardingReadyStage.kt`）：
    - 彻底移除球形虚化圆斑与四角星，改用 3D Fibonacci 球面排布（外冠 `52..70` 条长光丝 + 内芯花蕊 `16..22` 条，按深度 Z 排序）与真实弹道阻力 + 重力垂坠曲线（`drag = 1.92..2.12`，`gravity = 104..136dp`）。
    - 每发烟花先由下方划出弯曲上升尾迹并闪现起爆光斑，随后绽放 `0.34..0.54s` 跨度的真实长条弯曲光丝（沿抛物轨迹 6 段渐变采样、外层柔光带 + 内层高亮渐细丝 + 白热发光头 + 垂坠尾段细微闪烁星火粒子），复用 `FloatArray` 采样缓冲实现零每帧分配；开场 6 发错落齐放后若停留该页则每 `2.6s` 在高空轻柔补放一发。
  - **保留 Splash Screen 并按 Google Android 12+ 规范制作日/夜矢量启动图标**（`ic_splash_logo_light.xml`、`ic_splash_logo_dark.xml`、`values-v31/styles.xml`、`values-night-v31/styles.xml`、`MainActivity.kt`；删除 `splash_transparent_icon.xml`）：
    - 根因：原传统 `<bitmap>` 桌面图标自带预切透明圆角，系统 Splash Screen 在深色模式下套用圆形/自适应底托时会露出白色边缘。
    - 改为标准 `288dp × 288dp` 透明画布矢量图标，主体日历与星月徽标精准居中于 Google 规范 `160dp` 安全圆内（距 `192dp` 圆形蒙版留足余量），浅色版（`#FFEDEEF3` 挖空边）与深色版（纯黑 `#FF000000` 挖空边、零白边/白晕）一一对应 `AppTheme` / `AppTheme.SplashLight` / `AppTheme.SplashDark`；`MainActivity` 正常冷启动退出同步柔和淡出 `splashView`（`230ms`）与 `iconView`（`170ms` 微缩淡出），首次引导与转场仍立即移除不拖延。
- 已执行验证：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=1`：通过（`BUILD SUCCESSFUL in 9m 43s`，含 Kotlin 编译、矢量资源打包、R8、Compose mapping、`lintVitalGithubRelease`、资源优化与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,501,976` 字节，SHA-256 `6E7C745F345C70BEE5E0785FA857B6ADC0BCFDE69FF631E3DF2FAB31983A080B`）。
  - 实机覆盖安装：经 Android SDK ADB `37.0.1`（客户端与服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:21`）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`，Android 17 / API 37）执行 `install -r` 返回 `Success`；设备 `base.apk` SHA-256 核验一致（`6e7c745f345c70bee5e0785fa857b6adc0bcfde69ff631e3df2fab31983a080b`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-04 引导开场纯黑起波、光粒子准备就绪页与正常启动平滑过渡

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成以下视觉改动、产出最新签名正式包并完成真机覆盖安装（未改动任何性能/预热代码，待用户抓取 Perfetto 轨迹后再定位；未提交、未推送）：
  - **引导开场纯黑起波、后段减速与增强水波扭曲**（`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeScreen.kt`）：
    - `OnboardingBloomBase` 改为纯黑 `Color.Black`，`t = 0ms` 时光晕、核心光球、背景揭示圆和图标全部为 `0`（完全黑屏）；`~27..102ms` 点亮中心珍珠柔光，随后于 `110ms` 从 `radius = 0` 破波展开。
    - `OnboardingBloomMillis = 1360ms`、`OnboardingRippleStartMillis = 110ms`、`OnboardingRippleEndMillis = 2120ms`，曲线调为 `CubicBezierEasing(0.16f, 0.62f, 0.16f, 1f)`（前段利落、后段舒缓减速，点击涟漪 `1420ms`）；`OnboardingBloomWarpShaderSource` 增强折射位移（`0.058 -> 0.088`）、展宽波长（`0.036..0.064`）、延后尾段衰减（`0.76..1.0`）并加强棱镜色散（`1.24 / 0.76`）；元素进场微调为图标 `110..520ms`、`欢迎使用` `200..620ms`、`SleepDown课程表` `260..720ms`、`你好` `540..1040ms`、`→` 胶囊 `800..1340ms`。
  - **准备就绪页烟花重构为多层景深光粒子绽放**（`OnboardingReadyStage.kt`）：
    - 移除原火箭线条拖尾与实心圆点，重构为 5 组错落盛开的光学光粒子束 + 26 枚持续漂浮的景深流光微粒，含三层粒子形态（背景虚化光斑 `BokehOrb`、带双尾影的径向晶透光珠 `LuminousBead`、四芒星芒 `StarGlint`）与起爆柔光环；所有径向 `Brush` 与单位星芒 `Path` 一次预建复用，`readyClock.value` 迁出组合体移入绘制/图层域与 `visibleChars` 派生状态。
  - **优化跳过 Splash Screen 后正常冷启动“从黑屏闪现”**（`MainActivity.kt`、`values/styles.xml`、`values-v31/styles.xml`）：
    - 区分首次引导/转场与正常进首页路径：进入引导（`enteringWelcome` / `inlineWelcomeVisible`）或从引导转场进首页（`welcomeSession != null`）仍立即 `splashView.remove()`，保持引导纯黑起波与 SharedViewKit 转场不受影响；正常冷启动进首页改为 `dismissNormalSplashSmoothly`——先通过 `contentRoot.postOnAnimation` 确保 Compose 首帧（含课表与壁纸）真正提交后再以硬件图层将 `SplashScreenView` 平滑淡出（`240ms`、`PathInterpolator(0.2f, 0f, 0f, 1f)`，不拦截触摸，并在 `onStop`/`onDestroy` 兜底清理），消除 0ms 硬切带来的黑屏闪现感。
    - 新增 `AppTheme.SplashLight` / `AppTheme.SplashDark`（均保留透明占位图标），并在 API 31+ `MainActivity` 载入配置后通过 `splashScreen.setSplashScreenTheme(...)` 同步应用内强制浅色/深色/跟随系统偏好（配合 SharedPreferences 去重），避免系统深色 + 应用浅色时冷启先闪纯黑启动底色。
- 已执行验证：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=1`：通过（6 项全部通过，0 失败，0 跳过；在 `OnboardingReadyStage` 改动后验证）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=1`：通过（`BUILD SUCCESSFUL in 6m 33s`，含 Kotlin 编译、R8、Compose mapping、`lintVitalGithubRelease`、资源压缩优化与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,494,559` 字节，SHA-256 `FBF9965887A98DCAA36E9348A8D3F278DD6FA68C0099A20190296E55265FED65`）。
  - 实机覆盖安装：经 Android SDK ADB `37.0.1`（客户端与服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:21`）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`，Android 17 / API 37）执行 `install -r` 返回 `Success`；设备 `base.apk` SHA-256 核验一致（`fbf9965887a98dcaa36e9348a8d3f278dd6fa68c0099a20190296e55265fed65`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-04 COUIKit 冷缓存分片预热二轮强化、精简水波纹、一键跳过引导与 Splash Screen 透明直进

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成以下改动并产出最新签名正式包（未提交、未推送、未安装）：
  - **根治清缓存后 COUIKit 首点「继续」与进 App 前几次融球卡顿**（`CouiShaderWarmup.kt`、`CouiGradientBlur.kt`、`CouiShadowRenderer.kt`、`CouiHomeDockChrome.kt`、`CourseScheduleApp.kt`、`VersionWelcomeScreen.kt`、`ScheduleAppUi.kt`、`VersionWelcomeBackdrop.kt`）：
    - `CouiShaderWarmup` 升级至 schema `v4` 与 11 个分片：在 `context.codeCacheDir` 以含 `Build.FINGERPRINT` 的哨兵文件精准检测冷/热缓存；`CouiCriticalShaderWarmup` 在冷缓存开场前即一并预编译开场水波 + 首点「继续」所需管线（`OnboardingBloomWarp`、`CouiContour` Button/MaterialCapsule、`Blur(30f, MIRROR)`、`Spotlight` Overlay/Plus/SrcOver、`Kawase` + `CouiMaterial`、`TopAppBarButton` light `foregroundComposition=true` + `CouiCaustic` + `Oval` 阴影）；`VersionWelcomeScreen` 在步骤切换后 `460ms` 内暂停空闲预热，避免与 `Opening -> GuidedSteps` 转场冲突。
    - 全部离屏 `RenderEffect` 预热分片改为在真实渐变纹理 `backdropLayer` 上录制 `192×96` / `128×64` 完整离屏层并等比缩放绘制入视口，确保 100% 像素进入 GPU 编译；新增第 10 分片 `WarmGradientBlurBucket` 预热设置页/首页顶栏的 `CouiGradientBlur` 循环卷积着色器（`30f/speed=3`、`7.dp/speed=3`、`10.8.dp/null` 含 `tint = false/true`），并补齐 `TopAppBarButton` 浅色前景模式与 `20f` 模糊。
    - `CouiShadowRenderer.ProjectionSlot` LRU 容量由 `6` 扩至 `32` 并对非快路径缩放采用 `25f` 量化步长，覆盖完整融球弹簧周期不反复淘汰重建网格；`CouiHomeDockChrome` 保持 `AndroidView(plusView)` 常驻挂载仅切换 `render`，消除切 tab 融球时的 View 拆装重排。
  - **水波纹提速减圈数与元素进场同步**（`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeScreen.kt`）：
    - `OnboardingBloomMillis = 1180ms`、`OnboardingRippleStartMillis = 110ms`、`OnboardingRippleEndMillis = 1780ms`、`RippleTravelEasing = CubicBezierEasing(0.20f, 0.48f, 0.28f, 1f)`、点击交互涟漪 `1180ms`；`OnboardingBloomWarpShaderSource` 移除第三道余波，收敛为 1 道宽润主水波 + 1 道轻尾波（`sigma 0.032..0.056`，`wakeGap = 2.95σ`），Canvas 描边环缩减为两道极轻高光（`0.14 / 0.06`）；各元素进场窗口重锁为图标 `80..480ms`、`欢迎使用` `190..600ms`、`SleepDown课程表` `250..700ms`、`你好` `540..980ms`、`→` 胶囊 `780..1260ms`。
  - **引导「跳过」改回一键跳过全部剩余设置 & 隐藏系统 Splash Screen 图标与退场停留**（`VersionWelcomeScreen.kt`、`VersionWelcomeUiTest.kt`、`splash_transparent_icon.xml`、`values-v31/styles.xml`、`values-night-v31/styles.xml`、`MainActivity.kt`、`VersionWelcomeActivity.kt`）：
    - 同意协议后任意步骤点击底部左侧「跳过」改为持久化默认 AI 配置并直接进入 `OnboardingStep.Ready`；`VersionWelcomeUiTest` 同步更新断言。
    - 新增 `1dp×1dp` 透明矢量占位 `splash_transparent_icon.xml` 与 API 31+ 日/夜主题 `windowSplashScreenAnimatedIcon` / `windowSplashScreenAnimationDuration=0`，并在 `MainActivity` 与 `VersionWelcomeActivity` 注册 `splashScreen.setOnExitAnimationListener { it.remove() }`，保留桌面图标缩放动画和 SharedViewKit 的同时消除系统启动图标闪屏与退场渐变。
- 已执行验证：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=1`：通过（`tests="6" skipped="0" failures="0" errors="0"`）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=1`：通过（`BUILD SUCCESSFUL in 8m 24s`，含 R8、Compose mapping、`lintVitalGithubRelease`、资源优化与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,494,179` 字节，SHA-256 `8C3FBD80F6531338616FD98B3F6F8594CAD2E4CDDCF4DB24D5A129E3A9E19FDA`）；未执行实机安装。

## 2026-12-04 实机七轮优化：引导/融球首开零掉帧预热、图标引出背景水波、底栏弹窗同款模糊与合规隐私政策 v2.0

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成全部改动、测试、签名打包与真机覆盖安装（尚未提交/推送）：
  - **根治冷启进引导与首次融球卡顿**（`CouiShaderWarmup.kt`、`CouiShadowRenderer.kt`、`CouiFloatingSurfaces.kt`、`CourseScheduleApp.kt`、`VersionWelcomeActivity.kt`、`VersionWelcomeScreen.kt`、`OnboardingOpeningStage.kt`、`ScheduleAppUi.kt`、`VersionWelcomeBackdrop.kt`、`ConicProgressLight.kt`）：
    - 真机 `dumpsys gfxinfo` 实测 `Context 2`（后台第二个 `HardwareRenderer`）与主窗口 RenderThread 在 Vulkan 着色器编译锁上竞争导致 `issue draw commands` 出现 `950ms` 长帧（GPU 绘制仅 `<= 11ms`）。已将 `CouiShaderWarmup.warmAsync()` 改为纯 CPU 预热（字体族、SkSL、Shadow LUT / `MeshSpecification`），新增 `CouiIdleWindowShaderWarmup(ready)` 在主窗口（`Context 1`）首屏/首页空闲 VSync 一次性预绘制全套 COUI 管线（`CouiContour`、`Spotlight`、`CouiMetaball`、`CouiShadowRenderer` `Oval`+`SmoothCapsule`、`CouiFloatingRenderer` 单球/双球/三球 + 材质模糊、Kawase 模糊）。
    - 移除 `VersionWelcomeScreen` 与 `OnboardingOpeningStage` 组合体内的 120Hz `elapsedMillis()`/`openingClock` 读取（全部迁入 `graphicsLayer` 与 `Canvas` 绘制域并缓存极光径向渐变），移除引导 Activity 闲置的壁纸位图解码。
    - `CouiFloatingSurfaces` 胶囊淡入淡出改调 `shadowLayer.alpha`（避免 `transparent = true` 触发全量 `ShadowTessellator` 网格重划分），`CouiShadowRenderer.ShadowKey` 对非本地 `windowX`/`windowY` 与缩放做量化并配合 6 槽位 LRU 缓存。
  - **由图标引出背景的同步水波纹、底部栏弹窗同款模糊与合规版隐私政策 v2.0**（`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`CouiMaterial.kt`、`CouiDialogWindow.kt`、`OnboardingChrome.kt`、`OnboardingPages.kt`、`SleepDownPrivacyPolicy.kt`、`VersionWelcomeUiTest.kt`）：
    - `OnboardingOpeningStage` 图标领跑、`OnboardingRippleStartMillis = 80f..1440f` 从图标测量中心发出三道晶透波前直接揭示彩雾背景并带动「欢迎使用 / 标题 / 你好」同步展开（`VersionWelcomeUiTest` 同步将起波核心像素校验范围调整至 `height/5..height*3/5`）。
    - 新增 `Modifier.couiDialogMaterialBackground(...)`，`OnboardingStepScaffold` 通过层级叠加 `bottomBarBackdrop` 使引导页底部操作栏呈弹窗同款 Fast-Kawase 模糊且保持内容穿底与键盘净高扣减。
    - 参照合规版结构并严格核对本应用清单与实际接口重写 `SleepDownPrivacyPolicy`（v2.0 · 2026 年 12 月 4 日，11 章含必需/可选权限清单、真实第三方服务清单、随机 `installationId`/Free AI 单向摘要、明确无商业广告/统计/崩溃 SDK 声明与撤回同意途径）。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：在完成 `OnboardingOpeningStage.kt` 与 `CouiShaderWarmup.kt` 之前阶段改动时通过，最终仅增补 `CouiIdleWindowShaderWarmup` 的同方向引用与单测断言。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（`TEST-*.xml` 记录 `tests="6" skipped="0" failures="0" errors="0"`）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 8m 52s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`。
  - 经 Android SDK ADB `37.0.1`（`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:20`）向在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`）执行 `install -r` 返回 `Success` 并核对 `base.apk` SHA-256（未自动启动）。

## 2026-12-03 实机六轮收尾：COUI 后台离屏 GPU 管线预热、全屏水波纹带字展开、单步跳过、老用户强制首开引导与隐私政策标准 Sheet

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成全部修改与签名正式包构建（保留工作树既有未提交变更，尚未提交/推送；等待手机重新连线后覆盖安装）：
  - **排查并解决冷启/清缓存后引导与融球卡顿**（`CouiShaderWarmup.kt`、`CouiTextMetrics.kt`、`CouiShadowRenderer.kt`、`CouiFloatingSurfaces.kt`、`CouiSpotlight.kt`、`CouiMenuBlur.kt`、`CouiMetaballRenderer.kt`、`CourseScheduleApp.kt`、`VersionWelcomeBackdrop.kt`、`ConicProgressLight.kt`）：
    - 根因：`RuntimeShader(source)` 仅在 CPU 解析 SkSL，Android Skia/Vulkan 驱动要到首次硬件绘制时才在 RenderThread 编译 SPIR-V/GPU 管线并写入 `code_cache/`；清缓存或首次安装后触发引导（`CouiButton`、`TopAppBarButton`、`SearchBar`、`BottomSheet`、`OnboardingBloomWarp`）和融球（`CouiFloatingRenderer` 2/3 球体、`CouiShadowRenderer` 4 路网格与裁剪着色器、`CouiSpotlight` 首次按下等）会阻塞渲染线程编译数十份着色器。同时 `CouiTextMetrics.couiWeightedTypeface` 每次未命中都会重建 `Typeface`/`FontFamily`，`CouiShadowRenderer.ProjectionSlot` 单格缓存在弹簧往返时反复重划分网格。
    - 修复：在 `third_party/coui-kit` 新增 `CouiShaderWarmup.warmAsync`，由 `CourseScheduleApp.onCreate` 在后台守护线程通过 16×16 离屏 `ImageReader` + `HardwareRenderer` 一次性实际绘制 COUI 全套着色器/RenderEffect/Mesh（含融球 1/2/3 球、`CouiShadowRenderer`、`CouiContour`、`CouiEdge`、`CouiSpotlight`、`CouiMenuBlur` Kawase、`CouiMetaballRenderer`、极光水波与圆锥光效）提前落盘 `code_cache/`；同步缓存 `CouiTextMetrics` 字体族并将 `CouiShadowRenderer.ProjectionSlot` 升级为 6 槽位 LRU 缓存。
  - **水波纹涟漪覆盖文字与图标同步展开**（`VersionWelcomeScreen.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeBackdrop.kt`）：
    - 将 `onboardingBloomWarp` 提升至首屏最外层共享容器（仅 `OnboardingShell.Opening` 阶段生效，结束后自动清零 `renderEffect = null`），并使水波纹窗口（`440ms..1680ms`）与文字/图标浮现窗口（`480ms..1240ms`）重叠，让水波纹带动「欢迎使用」、应用图标、标题与「你好」协同折射展开。
  - **按单步跳过与老用户升级首开强制引导**（`VersionWelcomeScreen.kt`、`OnboardingConsentStore.kt`、`VersionWelcomeUiTest.kt`）：
    - `VersionWelcomeScreen` 将底部左侧「跳过」从整段跳到 `Ready` 改为按步骤逐一推进（`skipCurrentStep`）。
    - `OnboardingConsentStore` 将已阅键切换为 `"version_2_0_4_onboarding_seen"`，让已安装旧版 `2.0.x` 的老用户在首次打开本版本时也执行一次引导并尊重已有课程跳过导入页，完成后恢复正常进首页。
  - **隐私政策 Sheet 对齐通知详情页标准写法**（`OnboardingPages.kt`、`SettingsEditorSheetToolbar.kt`）：
    - 扩展 `SettingsEditorSheetToolbar` 支持仅左侧关闭胶囊（`actionLabel: String? = null`）；`PrivacyPolicyCouiSheet` 改用与 `ExperimentalNotificationHelpSheet` 一致的 `BottomSheet(scrollableContent = false, contentDrawsBehindNavigationBar = true)` + 启用 `LocalCouiSettingsEnabled` 的 `SleepDownSecondaryPageList`（原生 `rememberCouiOverscrollEffect()` 弹簧回弹与标准边距）+ `ProgressiveBackdropBlur` + `SettingsEditorSheetToolbar`。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（6 tests, 0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 7m 46s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,476,703` 字节，SHA-256 `66E831B32E342E9EEF4F04CF76361F87DD708119D23D18C59DCAC9A6E62BEBBA`）。
  - 已检查 `5038`（SDK `adb.exe` PID `576`）、`5037`（OPPO Connect PID `21812`）与 mDNS 服务，当前均无在线设备，最终包等待用户连线后覆盖安装。

## 2026-12-03 实机五轮增强：首次打开 AGSL 水波纹涟漪背景折射与交错入场

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树新增首次打开水波纹涟漪背景折射特效并完成签名正式包覆盖安装（保留工作树既有未提交变更，尚未提交/推送）：
  - **AGSL 双环同心水波纹与交互轻触涟漪**（`VersionWelcomeBackdrop.kt`、`VersionWelcomeScreen.kt`、`OnboardingOpeningStage.kt`）：
    - 升级 `OnboardingBloomWarpShaderSource`（API 33+ `RuntimeShader` + `RenderEffect`），在 `220ms..1680ms` 开场绽放后段与图标呈现阶段同步发出主/次双道同心高斯波包（`rippleContribution`），按径向正弦斜率对背景像素做位移折射、波形斜坡轻微 RGB 色散与波峰珠光高光，波纹收束后自动清零 `renderEffect = null` 不留离屏纹理。
    - 在 `onboardingSharedBackdrop` 中加入仅于入场水波期出现的柔彩中景极光雾 `drawOpeningAuroraMist` 与同步扩散的珠光波前光环 `drawWaterRippleRings`，让水波纹路过屏幕中段与上下彩雾时都能折射出明显波动。
    - `OnboardingOpeningStage` 为「欢迎使用」、应用图标（叠加入场柔光光环）、主标题、`你好` 与胶囊按钮加入柔和错峰浮现节奏，并支持轻触背景任意位置（`PointerEventPass.Final` 不拦截「继续」按钮）按触点坐标实时扩散交互水波纹。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（6 tests, 0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 6m 56s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,476,703` 字节，SHA-256 `E1E8642002A88D1201272D8815334AFEF94AFF8D70AA2884A0ED780C6387BAE9`）。
  - 经 Android SDK ADB（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:19`）向在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`）执行 `install -r` 覆盖安装返回 `Success`；设备 `base.apk` SHA-256 核验一致（`e1e8642002a88d1201272d8815334afef94aff8d70aa2884a0ed780c6387bae9`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-03 实机四轮修复：引导页键盘避让、教务 COUI 搜索框、常规导入文件图标与原版多适配器弹窗

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成四项收尾修复并完成签名正式打包（保留工作树既有未提交变更，尚未提交/推送；等待手机重新连线后安装）：
  - **修复引导页键盘弹出顶出虚空白条**（`OnboardingChrome.kt`）：
    - 在 `OnboardingStepScaffold` 内为宿主窗口临时设置 `SOFT_INPUT_ADJUST_NOTHING`（退出时还原），测量底部进度条与双按钮导航栏总高度 `bottomBarHeightPx` 并通过 `LocalOnboardingBottomBarHeightPx` 向下共享。
    - 移除 `OnboardingScrollableStepPage` 中直接加在滚动容器上的 `.imePadding()`，改为精确扣减底栏高度后的净键盘遮挡高度 `(WindowInsets.ime.getBottom(density) - bottomBarHeightPx).coerceAtLeast(0).toDp()` 作为底部内边距，消除底部栏被顶起或上方留出空白条的问题。
  - **教务系统搜索框与多选弹窗统一改回原版组件**（`OnboardingImportContentPage.kt`、`VersionWelcomeScreen.kt`、`EduSchoolSelectionUi.kt`）：
    - 「教务系统」页签改用 COUI-Kit 原厂 `SearchBar`（`rememberCouiSearchBarState`，复用 `VersionWelcomeScreen` 提供的 `sharedCouiBackdrop`，支持 `搜索学校或教务工具…`、右侧动态「取消/搜索」胶囊、清空按钮与 `BackHandler` 收起）。
    - 从 `EduSchoolSelectionUi.kt` 抽出 `EduAdapterSelectionDialog` 与 `defaultEduAdapterBadge` 供引导页与原版教务选择页共用，替换引导内的 `CouiSingleChoiceDialog`（强制 `followSystemDarkMode = false, darkMode = false` 以贴合浅色引导样式）。
  - **「口令与文件」本地文件行改用常规导入图标**（`OnboardingImportContentPage.kt`）：
    - 将「选择本地课表文件」行左侧图标由 `R.drawable.ic_ai_import` 替换为与 `UnifiedImportUi` 一致的 `Icons.Rounded.AttachFile`。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（6 tests, 0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 9m 3s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,460,319` 字节，SHA-256 `B1A5A258C5B7618C5C6F8DA6687BE6DC51D90B5275AC806F10DD8EC0C79AE0A5`）。
  - 已检查 `5038`（SDK `adb.exe` `37.0.1`）、`5037`（OPPO Connect）与 mDNS 服务，当前均无在线设备，新包待用户连接手机后覆盖安装。

## 2026-12-03 实机三轮精修：首屏呼吸柔光与静置按钮、COUI 隐私 Sheet 原厂回弹、重设计导入引导页与导课后回归完成庆祝页

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成三轮实机精修并重新打包覆盖安装（保留工作树既有未提交变更，尚未提交/推送）：
  - **首屏欢迎页与呼吸背景柔光**（`OnboardingOpeningStage.kt`、`VersionWelcomeBackdrop.kt`）：
    - 在图标正上方新增 `"欢迎使用"`，取消底部胶囊 `→` 按钮弹起/变形动画，改为 `WelcomeNextArrowButton` 静置胶囊随主视觉柔和淡入（`156×74dp`）。
    - 将 `VersionWelcomeBackdrop.kt` 的 `WelcomeLightBreathMillis` 调至 `4_200f`，重构 `drawSharedHalos` 让顶部七彩柔雾与底部虹彩光晕同步呈现呼吸感（透明度、光晕扩展、柔雾对位律动与微漂移），并在 `bloom` 展开中后段提前透出（`0.38f..1f`）。
  - **隐私政策 Sheet 切回 COUI-Kit 原厂回弹**（`OnboardingPages.kt`）：
    - 将 `PrivacyPolicyCouiSheet` 从 `SleepDownSecondaryPageList`（引导页中因 `LocalCouiSettingsEnabled=false` 退回平台默认拉伸）改为 `BottomSheet(scrollableContent = true, fullPageOverscroll = true, leadingButton = CouiSheetButton(...), titleContent = ...)`，直接使用 COUI-Kit 标准 `CouiOverscrollEffect` RK4 全页弹簧回弹。
  - **首次导课流程与重设计导入引导页**（`OnboardingChrome.kt`、`OnboardingBasicSetupPages.kt`、`OnboardingImportContentPage.kt`、`AiManualImportUi.kt`、`VersionWelcomeScreen.kt`、`InlineVersionWelcome.kt`、`MainActivity.kt`、`VersionWelcomeActivity.kt`、`ActivityTransitions.kt`）：
    - 「导入你的第一张课表」（`ImportSetup`）的「支持多种导入方式」卡片改为纯介绍展示（移除箭头与点击）；删除用户文案中的实现术语，选中「立即导入第一张课表」后直接推进到新增的引导页 `OnboardingStep.ImportContent`（`OnboardingImportContentPage`）。
    - 基于 `OnboardingStepScaffold` + COUI 分段切换（`CouiFormTabs`）重设计导入页：「口令与文件」通过 `NormalizedAiManualImportScreen` 的 `inlineFormOverride` 复用全部本地口令/文件/AI 解析逻辑，并用纯 COUI `Group` 卡呈现口令输入、剪贴板粘贴、文件选择与课程识别预览；「教务系统」提供可搜索的 COUI 高校列表与 `CouiSingleChoiceDialog` 多适配器选择，同时在 `OnboardingScrollableStepPage` 增加 `.imePadding()`。
    - 修复 `Activity.returnToScheduleHome()`：当 `!OnboardingConsentStore.hasSeen(this)` 时直接 `finish()` 退回引导页而非 `CLEAR_TOP` 跳去首页；无论引导内确认、AI 文件页还是教务系统登录页完成导课，均回到 `OnboardingStep.Ready` 并完整播放烟花庆祝与 `→` 入场转场特效。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`703 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（6 tests, 0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 6m 57s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,460,319` 字节，SHA-256 `363981b3dfa05b85ce61f46f631ad735f2301d41e9c7a364b9c96386761ac8b0`）。
  - 经 Android SDK ADB（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:17`）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`）执行 `install -r` 覆盖安装返回 `Success`；设备 `base.apk` SHA-256 核验一致（`363981b3dfa05b85ce61f46f631ad735f2301d41e9c7a364b9c96386761ac8b0`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-03 实机二轮打磨：开场对齐Ready风格、COUI 权限/AI 图标、清除每日摘要死代码、引导内挂载导入页与关于页单行底栏

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成二轮实机打磨并重新打包覆盖安装（保留工作树既有未提交变更，尚未提交/推送）：
  - **开场欢迎页去除线条动画，直接与准备就绪页对称布局**（`OnboardingOpeningStage.kt`、`VersionWelcomeBackdrop.kt`、`VersionWelcomeScreen.kt`）：
    - 删除 `ColorOsKineticArt` 与 `kineticPhase` 帧循环，`OnboardingOpeningStage` 改为与 `OnboardingReadyStage` 一致的「`68.dp` 看板娘应用图标 + `SleepDown课程表` + `"你好"` + `MorphNextArrowButton`（`156×74dp`）」垂直对称排版；保留 `onboardingBloomWarp` 展开光效并延迟至离开开场后才预热首页，消除开场主线程卡顿。
  - **清除「每日课程摘要」死代码与引导内天气开关**（`DayAgentPreferences.kt`、`DayAgentSettingsScreen.kt`、`AgentSettingRegistry.kt`、`AgentSettingPlanExecutor.kt`、`BackupAiPreferences.kt`、`OnboardingBasicSetupPages.kt`）：
    - 移除运行时 `isDailyAiEnabled` / `daily_ai_enabled` 分支与 `OnboardingAiSetupPage` 中的「每日课程摘要」和「今日卡片显示天气」开关，精简为 `setWeatherEnabled`；`BackupDayAgentPreferences.dailyAiEnabled` 保留默认值 `true` 以保持 `.sleepdown` 备份格式兼容。
  - **AI / 权限引导改用 COUI 原生填充图标，修复口令/ICS 图标显隐并改为引导内挂载导入页**（`OnboardingChrome.kt`、`OnboardingBasicSetupPages.kt`、`VersionWelcomeScreen.kt`、`InlineVersionWelcome.kt`、`MainActivity.kt`、`VersionWelcomeActivity.kt`）：
    - `OnboardingStepHeroIcon` 为 `AiSetup`、`PermissionSetup`、`ServiceSetup` 分别采用 `CouiIcons.Filled.AI`、`CouiIcons.Filled.Lock`、`CouiIcons.Filled.Bell`；修复 `ImportCapabilityInfoRow` 中白色填充矢量 `ic_share_schedule` 不可见的问题（统一着色 `OnboardingTokens.AccentBlue`）。
    - `OnboardingImportSetupPage` 恢复「立即导入第一张课表 / 暂不导入，先进入课表」单选；选择立即导入并在点击底部主按钮后，通过 `VersionWelcomeScreen` 的 `importPageContent` 槽位（由 `InlineVersionWelcome` 与 `VersionWelcomeActivity` 共用 `OnboardingMountedImportPage`）直接将 `UnifiedImportPage` 挂载于引导页内，完成后自动推进到 `Ready`（返回则退回导入选择）。
  - **关于页底栏「把课程，安排得刚刚好 · 撤回同意隐私政策」并紧贴卡片**（`ColorOsAboutSettingsScreen.kt`、`AboutSettingsScreen.kt`）：
    - 在致谢卡片内底部紧贴放置单行脚注 `Row`，使用 `CouiTextKind.GroupFooter` 标准样式将 Slogan 与可点击的「撤回同意隐私政策」排成一行。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`702 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --tests com.xiaomanjun.sleepdownschedule.feature.settings.AboutSettingsUiTest --console=plain --no-parallel --max-workers=2`：通过（`VersionWelcomeUiTest` 6 项、`AboutSettingsUiTest` 2 项，0 failures, 0 errors, 0 skipped；同期之前一轮改动后已验证通过 `BackupCodecTest` 30 项、`BackupExportImportPlanTest` 6 项）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 6m 48s`，含 R8、Compose mapping、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,443,935` 字节，SHA-256 `c7a7257639d74097a77936db65349074156b19c1851b7964750819cc7adf517e`）。
  - 经 Android SDK ADB（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`，Android `17` / API `37`）执行 `install -r` 覆盖安装返回 `Success`；设备 `base.apk` SHA-256 核验一致（`c7a7257639d74097a77936db65349074156b19c1851b7964750819cc7adf517e`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-03 实机反馈修复：看板娘默认图标锁定、绽放扭曲展开与平滑丝带、功能图比例、AI/通知/权限引导拆分、直连导课、撤回同意与首页风预览重绘

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树完成全部真机反馈修复（保留工作树既有未提交变更，尚未提交/推送）：
  - **锁定默认看板娘图标，消除首次安装切图标闪烁/闪退**（`AndroidManifest.xml`、`AppIconMode.kt`）：
    - 将 `AndroidManifest.xml` 中 `.LauncherFollow` 设为 `android:enabled="false"`、`.LauncherKanbanFollow` 设为 `android:enabled="true"`；并在 `AppIconManager.setAliasEnabled` 中将首次冷启未显式配置时的 `COMPONENT_ENABLED_STATE_DEFAULT` 视为与默认看板娘别名匹配（不重复调用 `setComponentEnabledSetting` 杀进程重启）。
  - **放慢首次进场绽放光效并叠加背景波前扭曲展开与平滑丝带**（`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeScreen.kt`）：
    - 将 `OnboardingBloomMillis` 调至 `1120ms`（呼吸周期 `6400ms`），API 33+ 新增瞬态 AGSL `RuntimeShader` `onboardingBloomWarp`（随绽放进度产生径向透镜波前扭曲与轻缩放展开，并在 `bloom >= 1f` 归零后释放 `renderEffect = null`）及炫彩波前光环；`OnboardingOpeningStage` 延长展开与形态入场节奏（`OnboardingEntranceStartMillis = 680f`、`OnboardingMorphStartMillis = 760f`、`OnboardingMorphDurationMillis = 840f`），`ColorOsKineticArt` 改用 Catmull-Rom 三次样条 `buildSmoothCubicPath` 与多层柔光消除折线毛刺。
  - **隐去协议与演示中的「拾光」名称，重排 AI 助理功能图比例并重绘日/周与液态玻璃/凝光首页风预览**（`SleepDownPrivacyPolicy.kt`、`OnboardingPages.kt`、`theme_preview_day_light.xml`、`theme_preview_day_dark.xml`、`theme_preview_week_light.xml`、`theme_preview_week_dark.xml`）：
    - 将协议与引导演示中的「拾光教务」/「拾光适配器」统一改为「教务导入」；重新按真机比例排版 `AiAssistantStageIllustration` 中的 `TodayAgentCard`；重绘日/周视图预览图及 `SchematicVisualModePhonePreview`，突出液态玻璃悬浮折射透镜 Dock 与 COUI 凝光实心填色胶囊选中态的差异。
  - **拆分通知/AI/权限引导、日视图默认开启 AI、引导内直达导入页**（`OnboardingChrome.kt`、`OnboardingBasicSetupPages.kt`、`VersionWelcomeScreen.kt`、`VersionWelcomeActivity.kt`、`InlineVersionWelcome.kt`、`MainActivity.kt`、`DayAgentPreferences.kt`、`TodayAgentHost.kt`、`HomeAssistantHost.kt`）：
    - `ServiceSetup` 专注通知与实时活动（顶标改用 `CouiIcons.Filled.Bell`）；新增 `AiSetup`（AI 使用习惯与每日免费 AI，绑定 `AiImportSettingsStore` 与 `DayAgentPreferences`）及 `PermissionSetup`（通知、天气粗略位置 `ACCESS_COARSE_LOCATION`、精确闹钟与自动勿扰权限）；`DayAgentPreferences.isEnabled` 默认 `true` 并移除切日视图时重复弹出「启用 AI 助理？」询问；`ImportSetup` 改为引导页内直接拉起 `UnifiedImportPage`（依赖 `allSchedulesState` 实时刷新状态），并将首页提示文案更正为「右下角「+」按钮」。
  - **关于页底部「撤回同意隐私政策」、保留数据重播引导与删去「查看亮点功能」**（`OnboardingConsentStore.kt`、`VersionWelcomeEntry.kt`、`ColorOsAboutSettingsScreen.kt`、`AboutSettingsScreen.kt`、`SoftwareUpdateSettingsScreen.kt`、`strings.xml`、`SettingsDetailActivityHost.kt`、`SettingsScreen.kt`、`ScheduleAppUi.kt`）：
    - 在关于页底部增加「撤回同意隐私政策」入口，弹窗确认后保留全部用户课表与设置数据，经 `core.legal.OnboardingConsentStore.withdrawConsentAndRestartOnboarding` 同步清理同意标记并重启至引导协议页（`VersionWelcomeScreen` 在 `Welcome` 页支持系统返回走 `onDecline()` 直接退出）；从软件更新菜单移除「查看亮点功能」。将 `OnboardingConsentStore` 抽至 `core.legal` 以避免 `feature.settings -> feature.onboarding` 产生模块环依赖。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`702 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）。
  - `git diff --check`：通过（无尾随空格或冲突标记）。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --tests com.xiaomanjun.sleepdownschedule.feature.settings.AboutSettingsUiTest --tests com.xiaomanjun.sleepdownschedule.feature.settings.GlowMaterialsSettingsTest --tests com.xiaomanjun.sleepdownschedule.core.identity.AppIconModeTest --console=plain --no-parallel --max-workers=2`：通过（`VersionWelcomeUiTest` 6 项、`AboutSettingsUiTest` 2 项、`GlowMaterialsSettingsTest` 4 项、`AppIconModeTest` 4 项，共 16 项，0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（`BUILD SUCCESSFUL in 8m 24s`，含 Kotlin 编译、R8、Compose mapping、资源优化、`lintVitalGithubRelease` 与签名），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,443,935` 字节，SHA-256 `b1ae6890c6ea0145e7a5c79563ed639dfabb2900eda688a22bf59d6f8a5e5759`）。
  - 经 Android SDK ADB 客户端与服务端 `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`scripts/Invoke-Adb.ps1` `-P 5038` USB 通道 `transport_id:15`）向唯一在线设备 `3B15AE023YL00000`（`PLJ110` / `OP5E17L1`，Android `17` / API `37`）执行 `install -r` 覆盖安装返回 `Success`；设备 `base.apk` SHA-256 核验一致（`b1ae6890c6ea0145e7a5c79563ed639dfabb2900eda688a22bf59d6f8a5e5759`），`versionName=2.0.4` / `versionCode=40`，按规范未自动启动。

## 2026-12-03 引导协议/跳过交互、动画稳态、真机级预览、看板娘亮白图标与液态玻璃看板娘壁纸

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树继续完成本轮全部代码与美术资源更新（未提交、未推送、尚未完成最后打包与单测重跑）：
  - **液态玻璃预览换为白月（看板娘）定制壁纸**（`VisualEffectsSettingsScreen.kt`、`app/src/main/res/drawable-nodpi/liquid_glass_preview_{light,dark}.webp`）：
    - 调用本地 `codex.exe`（`gpt-6-luna`）以白月人设图与 `浅色模式_看板娘.png` 为参考生成 `1024×1024` 浅色窗景/彩虹折射与深色星空弯月/极光折射预览图，压缩为 `960×960` WebP（浅色 `147,814B`、深色 `189,826B`）置于 `drawable-nodpi`，并在 `LiquidGlassDockPreview` 中按深浅主题实时加载。
  - **浅色看板娘图标提亮与背景趋白**（`浅色模式_看板娘.png`、`scripts/crop_launcher_icons.py`、`mipmap-*/ic_launcher_kanban_light.webp`）：
    - 使用 `codex.exe`（`gpt-6-luna`）将 `浅色模式_看板娘.png` 背景调浅至近白冰雾渐变并整体提亮后重跑 `scripts/crop_launcher_icons.py` 刷新全套 5 密度 `.webp`（`mdpi`–`xxxhdpi`）。
  - **开场与引导跳过流、按钮动效与继续按钮天蓝色调浅**（`OnboardingOpeningStage.kt`、`OnboardingReadyStage.kt`、`OnboardingChrome.kt`、`VersionWelcomeScreen.kt`、`VersionWelcomeActivity.kt`、`InlineVersionWelcome.kt`）：
    - 删除开场首屏右上角 `"跳过引导"` 与 `ColorOsKineticArt` 第 2 阶段八瓣花朵动画，丝带与极光波段自然衔接；去除开场/完成页胶囊按钮矢量的周期性抽搐偏移，并移除引导步底栏 `AnimatedVisibility` 显隐引起的宽度/内边距跳变（统一固定 `16.dp` 边距 + 双 `weight(1f)` 按钮）。
    - 移除所有引导步骤右上角 `"跳过"`；`Agreement`（协议与声明）左侧次按钮改为 `"不同意"`（调用 `onDecline -> finishAffinity()` 直接退出），同意协议后进入的所有后续步骤均固定在左侧次按钮位置提供 `"跳过"`。
    - `OnboardingTokens.AccentBlue` 调为更柔和明亮的浅天蓝 `Color(0xFF3399FF)`。
  - **消除点选水波纹与「查看详情」、补全隐私政策、防止首页重复弹出 AI 询问**（`OnboardingBasicSetupPages.kt`、`OnboardingPages.kt`、`SettingsThemeModeUi.kt`、`SleepDownPrivacyPolicy.kt`、`VersionWelcomeEntry.kt`、`ScheduleAppUi.kt`）：
    - 为 `IconStyleChoiceOption`、`HomeViewChoiceOption`、`VisualModePhoneChoice`、`SettingsThemeModeOptions` 的 `.selectable(...)` 统一传入 `MutableInteractionSource` + `indication = null`，去除安卓水波纹；去除协议页「SleepDown 隐私政策」行右侧 `"查看详情"` 文案仅保留 `>` 箭头。
    - 更新 `SleepDownPrivacyPolicy.kt`（版本 `1.2`）补全多课表、教务自动刷新与适配器共享上传、ChatGPT OAuth 临时前台服务、系统 `AutomaticZenRule` 自动勿扰、厂商流体云/YOYO/超级岛与可选 Shizuku/Root、最近任务隐藏、桌面小组件与启动器图标切换、`.sleepdown`/WebDAV 备份恢复及更新反馈捐赠说明。
    - `VersionWelcomeEntry` 新增 `hasSeen(context)`；`ScheduleAppUi.kt` 在 `!VersionWelcomeEntry.hasSeen(context)` 时才触发首页「每日免费 AI」弹窗。
  - **凝光真机风深浅拼接预览与真实 UI 功能图重绘**（`OnboardingPages.kt`）：
    - `SchematicVisualModePhonePreview`（凝光视效）改为基于真实浅/深色今日视图斜向双拼画风（`第8节` 天蓝胶囊、带红辉倒计时卡与 `点击卡片与 AI 助理对话`、紫调课卡、`3+1` 底部 Dock 与浅天蓝 `+` 按钮及柔和白/浅蓝边缘流光），去掉原高饱和荧光轮廓线。
    - 重绘 `OnboardingFeaturesPage` 4 张功能图贴合真机视觉（`第14周 · 12月3日 周四`、圆角双按钮、`#B9D5FF` 星期胶囊、蓝 `8` 节次标与纵向渐变课块、真实 `TodayAgentCard` 红光进度条、紫调课程卡与 `#6BB2FA` `+` Dock）。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（`701 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked`）。
  - `git diff --check`：通过（无尾随空格/冲突标记）。
  - `scripts/crop_launcher_icons.py`：执行通过并更新 `mipmap-*/ic_launcher_kanban_light.webp`。
  - 授权关闭本机模拟器 `qemu-system-x86_64` 释放虚拟提交内存后，执行 `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --tests com.xiaomanjun.sleepdownschedule.feature.settings.GlowMaterialsSettingsTest --console=plain --no-parallel --max-workers=2`：通过（`VersionWelcomeUiTest` 6 tests、`GlowMaterialsSettingsTest` 4 tests，0 failures, 0 errors, 0 skipped）。
  - 执行 `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2`：通过（含 R8、资源压缩优化、`lintVitalGithubRelease` 与签名，耗时 `6m 53s`），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,436,201` 字节，SHA-256 `B1E5F7A4939F686A7C3B1AA54C2EAD59E54F0979FCBF9F1B3CC9314169F59AD8`）。
  - 经 Android SDK ADB 客户端与服务端 `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`-P 5038` 通道）向唯一已连接 USB 真机 `3B15AE023YL00000`（`PLJ110`，Android `17` / API `37`）执行 `install -r` 覆盖安装返回 `Success`；设备 `base.apk` SHA-256 核验一致（`b1e5f7a4939f686a7c3b1aa54c2ead59e54f0979fcbf9f1b3cc9314169f59ad8`），版本 `2.0.4` / `40`，未自动启动；未提交、未推送。

## 2026-12-03 引导精细化（通知/实时活动/简洁 AI/首次导课）与彻底移除预设默认壁纸

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树继续迭代（保留工作树既有未提交变更，未提交推送、未打包安装）：
  - **彻底删除预设默认壁纸**（`default_wallpaper_light.webp`、`default_wallpaper_dark.webp`、`WallpaperImageStore.kt`、`WallpaperReadability.kt`、`GlowAccents.kt`、`Performance.kt`、`ScheduleAppUi.kt`、`HomeWallpaper.kt`、`ScheduleSnapshotStore.kt`、`ScheduleManagerUi.kt`、`WidgetCourseColors.kt`、`GlassSurfaces.kt`、`ScheduleConverters.kt`、`GeneralSettingsScreen.kt`、`SettingsOptions.kt`、`VisualEffectsSettingsScreen.kt`、`AgentSettingRegistry.kt`、`BenchmarkWallpaperReceiver.kt`、`GlowMaterialsSettingsTest.kt`）：
    - 删除 `app/src/main/res/drawable-nodpi/default_wallpaper_light.webp` 与 `default_wallpaper_dark.webp`，移除设置页「默认壁纸」选项、引导页「使用默认壁纸」开关、`AgentSettingRegistry` 中 `DEFAULT_WALLPAPER_STYLE` 配置项及全部默认壁纸解码/取色/占位兜底；`VisualEffectsSettingsScreen.kt` 的 `LiquidGlassDockPreview` 改为纯 Canvas 渐变背景。
    - 为保持现有 Room 迁移与 `BackupFormatV1`（`.sleepdown` 备份）兼容，保留 `ScheduleConfigEntity.defaultWallpaperStyle` 字段与 `DefaultWallpaperStyle` 枚举，`hasAnyWallpaper()` 收敛为仅判断 `!wallpaperUri.isNullOrBlank()`，`ScheduleConverters` 未知值回退 `NONE`。
  - **引导页 AI 简为开关、细化通知与实时活动、新增首次导课询问**（`OnboardingBasicSetupPages.kt`、`OnboardingChrome.kt`、`VersionWelcomeScreen.kt`、`InlineVersionWelcome.kt`、`VersionWelcomeActivity.kt`、`MainActivity.kt`、`ScheduleAppUi.kt`、`AiImportSettingsStore.kt`、`NotificationScheduler.kt`）：
    - **AI 助手**：移除引导内的服务商选择与 API Key 输入，精简为单个 COUI「开启 AI 助手」开关（默认启用每日免费 AI，关闭则写入 `declined` 并切为 `none`，保留已有自有 Key 不被覆盖）。
    - **通知与实时活动详情**：在「课程提醒」分组增加「提前提醒时间」（COUI `WheelPicker` 弹窗）与「通知样式」（COUI `SingleChoiceDialog`，支持 `普通通知` / `实时活动` 及设备支持的厂商样式）；新增「实时活动 / 课程超级岛」分组（「实时活动按钮 / 提醒按钮」、「上课中实时活动 / 上课中超级岛」、「课间提醒」、「胶囊显示内容」）与「明日课程」分组（「明日课程睡前提醒」开关 + COUI 双列 `WheelPicker`「睡前提醒时间」）。
    - **最后一步「导入你的第一张课表」**：新增 `OnboardingStep.ImportSetup` 及扁平顶标与 COUI 单选分组（「立即导入第一张课表」推荐 / 「暂不导入，先进入课表」及支持导入渠道说明）。经 `MainActivity` (`allSchedulesState.allCourses.isNotEmpty()`) 与 `VersionWelcomeActivity` 传入 `hasExistingCourses`，若数据库已有课程则自动跳过该步；新用户选择立即导入后，在点击完成页 `→` 进入首页并就绪时自动拉起 `openUnifiedImportPage()`。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（701 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --tests com.xiaomanjun.sleepdownschedule.feature.settings.GlowMaterialsSettingsTest compileGithubReleaseKotlin --console=plain --no-parallel --max-workers=2`：通过（`VersionWelcomeUiTest` 5 tests, 0 failures, 0 errors, 0 skipped；`GlowMaterialsSettingsTest` 4 tests, 0 failures, 0 errors, 0 skipped；`compileGithubReleaseKotlin` 通过）。未运行全量 `assembleGithubRelease` 打包与实机安装。

## 2026-12-03 引导补充基础设置、COUI Sheet 隐私政策、标准 COUI 排版与头部随屏滚动

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树继续迭代首次引导（保留工作树既有未提交变更，未提交推送）：
  - **新增基础设置步骤与标准 COUI 排版规范**（`OnboardingBasicSetupPages.kt`、`OnboardingChrome.kt`、`OnboardingPages.kt`、`VersionWelcomeScreen.kt`、`InlineVersionWelcome.kt`、`MainActivity.kt`、`VersionWelcomeActivity.kt`）：
    - 在视觉风格与完成页之间新增 **外观与视图**（`PreferencesSetup`：图标风格 `看板娘 / 简约` 实时持久化 `AppIconManager.setStyle`、默认视图 `日视图 / 周视图` 复用 `theme_preview_day_light` / `theme_preview_week_light` 与 `使用默认壁纸` 开关切换 `DefaultWallpaperStyle.KANBAN / NONE`）与 **通知与 AI 助手**（`ServiceSetup`：`开启上课提醒通知` 开关 + Android 13+ `POST_NOTIFICATIONS` 动态权限申请与授权引导行；AI 设置支持 `启用每日免费 AI`、`配置自有 API 接口` 含预设服务商芯片与密钥直填、或 `暂不开启 AI`）。
    - 协议与声明、视觉风格、外观与视图、通知与 AI 助手全部对齐标准 COUI 排版规范：使用 `com.itos.coui.layout.Group`（外部 `GroupTitle` / `GroupFooter` + `CouiShape(24.dp, 2.5f)` 卡片）、`Divider`（`0.33.dp` 细线）、`Item`（`CouiTextKind.ItemTitle / ItemSummary / ItemValue` + `couiButtonFeedback`）；图标/视图/视效二选一取消内嵌灰框，直接对齐 `SettingsThemeModeUi.kt` 在白卡上呈现；全部开关行抽为 `OnboardingCouiSwitchItem`，采用与 `SettingsToggleRow` 一致的整行 `toggleable(Role.Switch)` + `CouiHapticFeedback.Switch` + `Switch(onCheckedChange = null, onDragCheckedChange = ...)`。
    - 完成页 `OnboardingReadyStage` 同步展示用户刚选定的应用图标（`AppIconManager.currentIconResId`），保持单行 `"SleepDown课程表"` 与物理弹道烟花。
  - **顶部步骤图标与大标题随滚动自然运动**（`OnboardingChrome.kt`、`OnboardingPages.kt`、`OnboardingBasicSetupPages.kt`）：
    - 将 `62.dp` 扁平步骤图标与 `24.sp` 大标题移入 `OnboardingScrollableStepPage`（基于 `couiVerticalScroll`，短页与长页均具备 COUI 弹性回弹），滚动时图标与标题随手势自然上移缩放淡出，并在滑入顶栏后渐显居中紧凑 COUI `TopBar` 标题与顶部柔雾渐隐；内容视口补充 `clipToBounds()` 避免越界回弹穿透底栏。
  - **隐私政策详情改为全高 COUI Sheet 并精简文案与标题栏**（`SleepDownPrivacyPolicy.kt`、`LegalAndDonationUi.kt`、`OnboardingPages.kt`、`VersionWelcomeScreen.kt`）：
    - 移除「一句话看懂」摘要（`QuickSummary`），设置页与引导 Sheet 均仅保留政策标题、版本更新日期与 10 项正文条款；Sheet 标题栏统一为四字 `"隐私政策"`，参照 `ExperimentalNotificationHelpSheet.kt` 使用 `ProvideCouiMenuBackdrop` + `BottomSheet`、`SleepDownSecondaryPageList`、`ProgressiveBackdropBlur` 与悬浮 `SheetToolbar` + `TopAppBarButton("关闭")`，正文改用标准 COUI `Group` + `Item`。
  - **视觉风格预览手机比例与画风对齐深色模式切换**（`OnboardingPages.kt`）：
    - 重写 `VisualModePhoneChoice` 与 `SchematicVisualModePhonePreview`，采用与 `SettingsThemeModeUi.kt` / `theme_preview_day_light.xml` 一致的修长 `180:392` 比例、无重阴影 `#707B8B` 扁平外框与矢量线框课表布局；左侧**凝光视效**保持 `#F0F2F6` 扁平浅底与柔和卡片并随下方 `流光轮廓` 开关实时点亮游走轮廓边，右侧**液态玻璃**在扁平几何彩波壁纸上呈现半透明折射卡片/3+1 底栏、镜面扫光与青粉微色散高光边。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（701 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked）；`git diff --check` 通过。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（4 tests, 0 failures, 0 errors, 0 skipped，覆盖完整引导、四字「隐私政策」Sheet 且无「一句话看懂」、触摸滚动及基础设置项开关持久化与完成页）。
  - 完整签名 `assembleGithubRelease --no-parallel --max-workers=1` 通过（含 R8、资源压缩、`lintVitalGithubRelease` 与签名，耗时 `8m21s`），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,745,885` 字节，SHA-256 `23e14cf0399a7a77388ccac2bb61a757a9bf468f4380571841140f8a5e21081d`）。经 Android SDK ADB 客户端（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，服务端为本机既有 `5037` 端口 `D:\Oppo Connect\daemon\bin\adb.exe`）以 `-P 5037 -s emulator-5554 install -r` 覆盖安装至模拟器 `emulator-5554`（`sdk_gphone64_x86_64`，Android `16` / API `36`）返回 `Success`，设备 `base.apk` SHA-256 核验一致，版本 `2.0.4` / `40`，未主动启动。

## 2026-12-03 引导动画全面打磨：快速进场、无缝转场、COUI 顶栏返回键、图标与真实 UI/视效对比重绘

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树继续完成以下改动（保留工作树既有未提交变更，未打包安装、未提交推送）：
  - **去除旧版「焕然一新」开场幕布，极速进入引导**（`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeScreen.kt`）：
    - 移除默认引导流程中耗时的 Phase 0A 幕布下拉 + `"SleepDown课程表 / 欢迎使用"` 打字机 + 幕布上掀等待，改为 `480ms` 柔光珍珠绽放（`onboardingSharedBackdrop` + `FastBloomEasing`）直入彩虹柔雾画布、`ColorOsKineticArt`、`"你好 / 欢迎使用 SleepDown 课程表"` 与胶囊变形 `→` 按钮（总进入时长由约 `5.4s` 缩至约 `1.1s`）；保留 `ClassicUpdateWelcome` 独立模式不变。
  - **引导动画效果与无缝转场重构**（`VersionWelcomeScreen.kt`、`OnboardingOpeningStage.kt`、`OnboardingReadyStage.kt`）：
    - 升级 `ColorOsKineticArt` 为 9.6s 无缝循环（带柔光晕底的 6 环手写丝带 + 贝塞尔 8 瓣流光花朵与光珠 + 5 股极光波浪无缝回卷）；`MorphNextArrowButton` 修正裁切并增加就绪微动；完成页 `OnboardingReadyStage` 接入新版简约应用图标 `ic_launcher_minimal_light_vector`、升级流光彩带/带重力衰减的烟花瓣与持续呼吸星芒，移除旧看板娘底部留白。
    - 全流程共享单一底层画布（`onboardingSharedBackdrop` 同级挂载 `couiBackdrop` 与 `glassBackdropProducer`），点击 `→` 箭头进入引导或进入完成页时改为共享画布上的景深浮升 + 晕光平滑插值过渡，消除整屏缩放横滑缝隙。
  - **顶栏控件与引导图标优化**（`OnboardingChrome.kt`、`OnboardingPages.kt`）：
    - 引导过程顶栏仅返回键使用正确接入的 COUI-Kit 浮层按钮（API 34+ 调用 `TopAppBarButton` + `CouiTopAppBarButtonDefaults.style/systemMaterial/shadow` + 共享 `CouiBackdrop`，低版本回退 `CouiCapsuleButton`），全流程套入 `CouiTheme(darkTheme = false)`；`跳过` / `跳过引导` 改为无边框轻量纯文字操作。
    - 重绘 `62dp` 顶部步骤图标（隐私协议改为立体渐变盾牌 + 玻璃高光与圆润对勾；特性页改为玻璃方圆底座 + 彩虹四角星芒；视觉风格页改为双层彩底 + 磨砂流光卡）；修正隐私协议卡行内图标（替换原 `CouiIcons.Info` 手机轮廓为 `ic_material_verified_user` 蓝盾徽章 + `CouiIcons.Next` 箭头，并配齐锁与网络图标徽章）。
  - **4 张特性插画结合真实 UI/控件 + 凝光/液态玻璃高区分度预览**（`OnboardingPages.kt`）：
    - 特性卡 1～4 分别贴合真实 `WeekSchedule`（`HomeDateTitle` + 节次轨 + `WeekCourseBlock` + `补` 标）与 `DayTimelineCourse`（悬浮时间胶囊 + 重叠 `CourseCard`）、`TodayAgentCard` + 对话气泡 + 真实导入渠道图标（`ic_school_import` / `ic_ai_import` / `ic_share_schedule`）、流体云胶囊 + 桌面今日小组件色条行 + 自动勿扰芯片、壁纸流光卡 + 真实 3+1 `ParallelHomeDock`（`今日/课程表/设置` + 蓝色圆形 `+`）与调色板/模糊度滑条；HorizontalPager 增加滑动缩放景深。
    - 视觉风格页升级双 `114×204dp` 手机微缩真机预览：左侧**凝光视效**呈现柔雾浅色壁纸 + 高可读磨砂卡片与 3+1 底栏，边缘流光轮廓随下方 `流光轮廓` 开关实时开关联动；右侧**液态玻璃**采用高对比多彩波浪壁纸透出超清晶莹折射卡、镜面弧形高光、青粉微色散边与液滴滑块底栏，并附副标题说明。
- 已执行验证（最终改动后）：
  - 二次视觉打磨同步纳入：去除步骤图标与隐私协议/特性页图标外框并恢复扁平风格（`OnboardingChrome.kt`、`OnboardingPages.kt`）；开场页仅保留「你好」（`OnboardingOpeningStage.kt`）；隐私政策详情改为 COUI 标准 `Dialog` 弹窗（`OnboardingPages.kt`）；完成页「SleepDown课程表」单行呈现，并重构基于抛物线升空 + 空气阻力衰减 + 重力下坠 + 弯曲尾迹与余烬微闪的物理烟花（`OnboardingReadyStage.kt`）。
  - `py -3 scripts/check_architecture.py`：通过（700 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked）。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（4 tests, 0 failures, 0 errors, 0 skipped）。
  - 完整签名 `assembleGithubRelease` 通过（含 R8、资源压缩、`lintVitalGithubRelease` 与签名，耗时 `7m20s`），产出 `app/build/outputs/apk/github/release/app-github-release.apk`（`8,735,497` 字节，SHA-256 `B3D2BABAA7BE532EAC64ECA7F37B05B8F7727529AA2E9D14D655D3E93E53C83E`）。经 Android SDK ADB 客户端 `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，服务端为本机既有 `5037` 端口 `D:\Oppo Connect\daemon\bin\adb.exe` `36.0.1`）以 `-P 5037 -s emulator-5554 install -r` 覆盖安装至模拟器 `emulator-5554`（`sdk_gphone64_x86_64`，Android `16` / API `36`）返回 `Success`，设备 `base.apk` SHA-256 核验一致，版本 `2.0.4` / `40`，未主动启动。

## 2026-12-03 移除 2.0 看板娘动画并定稿白月（看板娘）/ 简约矢量四套应用图标

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树继续完成以下改动（保留工作树既有未提交变更，未提交或推送）：
  - **移除 2.0 看板娘引导动画与素材**：
    - 删除 `app/src/main/res/drawable-nodpi/version_welcome_mascot.webp` 与 `app/src/main/res/raw/version_welcome_mascot_motion.webp`。
    - 清理 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingOpeningStage.kt`（移除 `WelcomeMascot`、`decodeMascotMotion`、`MascotEndMillis` 及无用导入）与 `OnboardingReadyStage.kt`（移除底部探头 `R.drawable.version_welcome_mascot` 及 `mascotRise`）。
  - **重绘并定稿 4 套新图标（简约矢量浅/深色 + 白月看板娘浅/深色）**：
    - **看板娘图标**：先经 `codex` CLI 生成严格正面人设锚点 `shiratsuki_front_sheet.png`，再结合 `image-generator` 干净平涂赛璐璐样图锁定纯净大色块画风（去除 GPT 细碎纹路与悬浮道具），由独立会话抽出透明底人物卡 `cardB_hug_board_wave.png`（左手手指自然托住扁平彩色周课表卡片、右手颊侧比 V，按 `target_h = 1540, offset_y = -132` 二游加大近景比例下移居中），浅/深两版完全复用同一透明人物层，仅更换自绘 SVG 晨光天蓝紫渐变光束与夜空靛紫金弯月星芒背景，输出 `浅色模式_看板娘.png`、`深色模式_看板娘.png`（`1254×1254`）。
    - **简约版图标**：参照 iOS 连续曲率超椭圆（`n=4.5`）风格绘制分层矢量 SVG，主体放大至宽 `708px`（占比约 `69%`）、顶部双吊环向中心收拢（`x = 374 / 650`）、消除顶栏外框阶梯缝、角标月牙星芒双圆几何居中，并仅在中心日历卡片、双吊环、高亮课程格与月牙角标周围添加高斯柔光（外框保持单描边），在矢量工具链（`svgo` + `svg2vectordrawable` + `@resvg/resvg-js`）中生成 `简约_浅色.png`、`简约_深色.png` 及 `app/src/main/res/drawable/ic_launcher_minimal_light_vector.xml`、`app/src/main/res/drawable/ic_launcher_minimal_dark_vector.xml`。
    - 同步更新 `scripts/crop_launcher_icons.py`（按 `n=4.5` 超椭圆裁切并原子写入 `.webp`，避免 Windows 句柄占用报错），重新生成 `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_{light,dark,kanban_light,kanban_dark}.webp`（共 20 张）；预览拼图留于 gitignore/未跟踪的 `tmp/icon-crop-review.png`。既有 `AndroidManifest.xml` 6 个入口别名与 `res/values/app_icon_aliases.xml` 保持不变。
    - 额外导出的 SVG 原稿、透明抠图、`shiratsuki_front_sheet.png` 与 iOS `1024×1024` `.png` 保留在会话 scratch 目录供后续取用（未入库）。
- 已执行验证（最终改动后）：
  - `py -3 scripts/check_architecture.py`：通过（700 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked）。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（4 tests, 0 skipped, 0 failures, 0 errors）。
  - `.\scripts\Invoke-AndroidBuild.ps1 assembleGithubRelease --console=plain --no-parallel --max-workers=2` 与 `git diff --check`：通过，生成 `app/build/outputs/apk/github/release/app-github-release.apk`（8,709,581 字节，SHA-256 `148FE76E4B7149C6E8AD0BF79F2F17115C609C08CE298BE5153F10D68883C04F`）。未执行真机安装、未上传、未提交推送。

## 2026-12-02 同步 COUI-Kit v0.0.1-alpha25

- 在 `codex/coui-kit-alpha21-upgrade` 当前工作树将 `:sleepdown-coui` 从 alpha21 三方同步至上游 [`4080363`](https://github.com/ItosEO/COUI-Kit/commit/4080363a28f50f7c1bedec18ff05bf5922bc777a)，与 `main` 和 `v0.0.1-alpha25` 标签一致。回读核对 24 个上游模块文件。新增长截图回弹修正、锥光进度条和菜单行尾勾选模式，接入面板退场输入释放、搜索退场和着色器复用。保留模糊关闭时的纯色表面、融合几何、Mesh 回退、菜单与面板回调和低版本系统栏门控。
- `assembleGithubRelease` 通过。2.0.4 / 40 APK 于 19:55 生成（10,032,847 字节，SHA-256 `6B4AC82127D69142A2F98BD0EE44E17DDBEC47DFAFB9D9F668EBC6E79645EA80`），V2 签名通过。未安装、上传或推送。
- `:sleepdown-coui:testDebugUnitTest` 14 项、应用定向测试 25 项全部通过，覆盖设置搜索、旧系统兼容、菜单、底栏、自动刷新面板与首次引导。`git diff --check` 通过。

## 2026-12-02 ColorOS 17 引导动画细节打磨：功能作画准确度、COUI 按钮、元素比例与原欢迎动画区分

- 续自同日初版提交前工作树（分支 `codex/coui-kit-alpha21-upgrade`，保留既有未提交改动）：
  - **与原“版本欢迎动画”清晰区分并核对 ColorOS 17 衔接**（`VersionWelcomeEntry.kt`、`VersionWelcomeBackdrop.kt`、`OnboardingOpeningStage.kt`、`VersionWelcomeScreen.kt`、`MainActivity.kt`、`InlineVersionWelcome.kt`、`VersionWelcomeActivity.kt`）：
    - 新增 `VersionWelcomeMode`（`ColorOsOnboarding` 与 `ClassicUpdateWelcome`），保留独立单页“SleepDown课程表 / 已焕然一新 -> 继续”更新欢迎流；首次引导 Stage 0A 改用新增词条 `onboarding_welcome_headline`（`"欢迎使用"`）。
    - 核对 ColorOS 17 `guide_page_first_startup.mp4`、`GuidePageAnimConstants.java` 与视频 `BV1QwsM6gE61`：补齐黑底“单白点 → 双白点合拢 → 爆白铺屏”；将 `WelcomeMascot` 置于面板之后，面板 `600ms` 回升自然遮蔽顶栏的同时在 `400ms` 内淡出标题；严格遵守 `WELCOME_MORPH_PARALLEL_WITH_SLIDE_UP = false`（+`48ms` 延迟）再淡入 `ColorOsKineticArt`、`你好` 与底部 `255dp -> 200×95dp -> 160×80dp` 胶囊变形 `→` 按钮。
  - **线条动效节奏优化与比例对齐**（`OnboardingOpeningStage.kt`、`OnboardingChrome.kt`、`OnboardingReadyStage.kt`）：
    - `ColorOsKineticArt` 改以偏心同心圆开篇并配合非线性 `KineticCurveEasing` 节奏（快展、舒缓赏鉴 6 环彩虹波、星图点线、8 瓣星芒、彩虹弧束回落），循环时长 `10.4s`。
    - 顶栏返回键改用 `40.dp` 圆形 `CouiCapsuleButton` + `CouiIcons.Back`；移除特性第 1 页重复右上角“跳过”；`MorphNextArrowButton` 与完成页 `进入课表` 按钮均接入 `rememberCouiCapsuleMaterial` 并规范为 `160.dp × 80.dp`，完成页按钮抬高 `96.dp` 避让底部探头吉祥物；`StyleSetup` 采用 `94.dp × 192.dp` 双手机缩略图配原生 COUI `RadioButton` 与内嵌 `Switch`。
  - **4 张功能作画贴合 SleepDown 真实体验**（`OnboardingPages.kt`）：
    - 重绘“日周视图，一屏掌控”（斜置周视图网格+调休标签 + 日视图倒计时与 `2 节重叠` 折叠卡）、“今日 AI 与多渠道导入”（`CouiIcons.Filled.AI` 中心球与 4 条错峰气泡：今日查课 / 拾光教务 / PDF·截图·口令 / AI 调课）、“课前实况，抬眼即见”（深色流体云胶囊 + 桌面今日小组件 + `上课勿扰已就绪`）、“凝光质感，自由定制”（壁纸卡片流光轮廓 + 4 键微缩 Dock + 取色圆点），去除硬边界内框，融于白卡径向彩晕。
- 最新验证结果：
  - `py -3 scripts/check_architecture.py`：通过（700 production Kotlin/Java files; 0 legacy file dependencies, 39 legacy cycle edges tracked）。
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2`：通过（4 tests, 0 failures, 0 errors, 0 skipped，含 `classicUpdateWelcomeModeStaysSeparatedWithOriginalCopy` 与 `welcomePlaysColorOs17FlowThroughCompletion`）。
  - `.\scripts\Invoke-AndroidBuild.ps1 compileGithubReleaseKotlin --console=plain --no-parallel --max-workers=2` 与 `git diff --check`：通过。
  - 本轮二次打磨后尚未重新运行 `assembleGithubRelease` 全量打包与真机安装（此前 17:18 初版打包记录保留于下方旧节）。

## 2026-12-02 ColorOS 17 引导动画全流程复刻与隐私协议润色

- 分支：`codex/coui-kit-alpha21-upgrade`（基于当前工作树续作，保留既有未提交改动）。
- 主要修改：
  - 新增 `app/src/main/java/com/xiaomanjun/sleepdownschedule/core/legal/SleepDownPrivacyPolicy.kt`，将隐私政策收口到 `core.legal` 共享，并以更自然易读的中文结构重构摘要与 10 项条款，同时保留全部既定事实披露；同步更新 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/LegalAndDonationUi.kt` 复用该对象。
  - 重构 `feature/onboarding/` 为 ColorOS 17 风格的 5 阶段引导流程（参考 B 站 `BV1QwsM6gE61` 视频与 `E:\COUI` 反编译基线）：
    - `OnboardingChrome.kt`：公共 `OnboardingStepScaffold`、`60.dp` 顶部动画图标、标题/内容错峰转场（`PathInterpolator(0.3f, 0f, 0.1f, 1f)` 曲线）、`2.dp` 底部进度条与 COUI 单/双胶囊按钮及 `ColorOsPagerIndicator`。
    - `VersionWelcomeBackdrop.kt` & `OnboardingOpeningStage.kt`：Stage 0A 黑球绽白落幕与吉祥物欢迎 -> Stage 0B 幕布上掀、ColorOS 17 螺旋环形线稿动效（`ColorOsKineticArt`）、`你好` 打字机与形态渐变“继续”胶囊按钮。
    - `OnboardingPages.kt`：Stage 1 协议确认与 COUI `BottomSheet` 完整隐私协议弹窗；Stage 2 4 页特性轮播卡（课表视图 / AI 智能助手含错峰悬浮气泡 / 上课提醒 / 凝光质感）；Stage 3 双手机预览样式选择（凝光视效 / 液态玻璃）与轮廓高光开关。
    - `OnboardingReadyStage.kt` & `VersionWelcomeScreen.kt`：Stage 4 品牌字标揭示、底部探头吉祥物、彩带与烟花粒子、`一切准备就绪` 及 `进入课表`（保持 `WelcomeToHome` morph 入口签名不变）。
  - 更新 `app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeUiTest.kt` 覆盖完整 5 阶段引导流程。
- 已执行验证：
  - `.\scripts\Invoke-AndroidBuild.ps1 :app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeUiTest --console=plain --no-parallel --max-workers=2` 通过（3 tests, 0 failures, 0 errors, 0 skipped）。
  - `.\scripts\Invoke-AndroidBuild.ps1 compileGithubReleaseKotlin --console=plain --no-parallel --max-workers=2` 通过。
  - 按用户要求从该工作树运行 `assembleGithubRelease`，R8、资源压缩、lintVital 与打包通过。17:18 生成 2.0.4 / 40 的 Release APK（10,032,347 字节，SHA-256 `B78F5C0AEBD3383ECD09146702979EDFBEF9CB4AFA24630E4176EF13AD71010D`），已单独核验包名、版本和 V2 签名。
  - [云盘 APK](https://drive.google.com/file/d/1CDy-mAaNR37b5YQcWmIIWLdH7GtLyh5R/view?usp=drivesdk) 已上传用户现有「SleepDown 测试包」目录，并回读核对文件名、字节数和父目录。文件保持私有。本地副本 `tmp/review-apks/SleepDown-2.0.4-onboarding-20261202-b78f5c0a.apk`。真机安装和实机走查未执行，源码未提交或推送。

## 2026-11-30 凝光视效「质感视效」独立设置、视效档位隔离与设置副标题润色

- **隔离液态玻璃「视效档位」与 ColorOS 凝光视效**：
  - [AppMaterialPreferences.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/AppMaterialPreferences.kt) 新增 `activeVisualEffectMode` 与 `glowModeActive`、`effectivePerformance`、`effectiveSuperPerformance`、`effectivePolicy`（并由 [VisualEffectsPreferences.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/data/preferences/VisualEffectsPreferences.kt) 与 [ProvideVisualEffects.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt) 同步）；在 `ColorOsGlow`（Android 14+）生效期间不再读取液态玻璃的 `QUALITY / PERFORMANCE / SUPER_PERFORMANCE` 降级策略。
  - 已消除 [CouiMaterialProvider.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialProvider.kt)、[CouiMaterialSurface.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialSurface.kt)、[CouiHomeMenuSurface.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiHomeMenuSurface.kt)、[CouiCapsuleButtonRenderer.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiCapsuleButtonRenderer.kt)、[ControlDialogs.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlDialogs.kt)、[SleepDownDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownDialog.kt)、[GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt)、[CouiFormTabs.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/controls/CouiFormTabs.kt)、[ControlSegments.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/ControlSegments.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[PersonalizePanel.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt)、[CourseMaterialSampling.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/CourseMaterialSampling.kt) 及相关玻璃/弹窗组件的跨模式串扰。
- **复刻 ColorOS「质感视效」页面并接入 COUI 控件链路**：
  - 新增 [GlowMaterialPreferences.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/GlowMaterialPreferences.kt)（在 [CourseScheduleApp.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseScheduleApp.kt) 启动加载），独立控制 **视觉模糊**（驱动 `LocalCouiMaterialEnabled`；开启时呈现实时模糊，关闭后在 [CouiMaterialSurface.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialSurface.kt)、[CouiFloatingSurfaces.kt](third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt)、[CouiMenuMaterial.kt](third_party/coui-kit/src/main/java/com/itos/coui/menu/CouiMenuMaterial.kt)、[CouiCapsuleButtonRenderer.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiCapsuleButtonRenderer.kt)、[GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt)、[SleepDownDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownDialog.kt)、[GlassSurfaces.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/GlassSurfaces.kt)、[CouiSettingsComponents.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/CouiSettingsComponents.kt) 等链路均直接显示为不透明实体）与 **流光轮廓**（驱动 `LocalCouiContourGlowEnabled` 与 `CouiMaterialSurface` 轮廓 shader）；按用户要求移除「动画模糊」开关。
  - 新增 [GlowMaterialsSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GlowMaterialsSettingsScreen.kt)，并在 [GeneralSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GeneralSettingsScreen.kt)、[SettingsNavigationState.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsNavigationState.kt)、[SettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsScreen.kt)、[SettingsDetailActivityHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt)、[AppNavigation.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppNavigation.kt) 与 [SettingsSearch.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsSearch.kt) 注册路由；按用户最终确认恢复使用从 E 盘 `E:\COUI\work\_sext_bp\app\UXDesign\UXDesign.apk` 反编译提取的 ColorOS 官方预览素材（[glow_material_stroke_on_light.webp](app/src/main/res/drawable-nodpi/glow_material_stroke_on_light.webp)、[glow_material_stroke_off_light.webp](app/src/main/res/drawable-nodpi/glow_material_stroke_off_light.webp)、[glow_material_stroke_on_dark.webp](app/src/main/res/drawable-nodpi/glow_material_stroke_on_dark.webp)、[glow_material_stroke_off_dark.webp](app/src/main/res/drawable-nodpi/glow_material_stroke_off_dark.webp)），按原生 `item_blurred_texture.xml`（`174.dp` + `ContentScale.Crop` + `Crossfade`）随浅深主题与「流光轮廓」开关切换。
  - **修复关闭「视觉模糊」底栏黑框与课程卡片发黑**：[CouiFloatingSurfaces.kt](third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt) 修复 `!materialSettings.blur` 时 `patch.layer` 绘制 `Color.Black` 且仍对 `destinationEffect` 执行 `SRC_OVER` 导致整块未裁剪矩形出现黑框的问题，改为直接写入 `opaqueFloatingColor(material)` 并通过 `opaqueFloatingMaterial(material)` / `ComposeBlendMode.SrcOver` / `floatingMaterialEffect(..., opaqueFill = true)` 仅在胶囊轮廓内绘制不透明实体底色；同步修复 [CourseGlassCard.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt) 与 [CouiMaterialSurface.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialSurface.kt) 在关闭「视觉模糊」后仍沿用 `#1F1F21` 黑底＋上淡下浓透明渐变导致课程卡上半部分发黑的问题，改为依据浅色壁纸/系统主题选取实体底色、均一填充课程色并匹配 `rememberCourseTextBackground` 文本对比度；[CouiMenuMaterial.kt](third_party/coui-kit/src/main/java/com/itos/coui/menu/CouiMenuMaterial.kt)、[CouiCapsuleButtonRenderer.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiCapsuleButtonRenderer.kt)、[GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt)、[SleepDownDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/SleepDownDialog.kt) 与 [GlassSurfaces.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/GlassSurfaces.kt) 保持不透明实体表现。
- **润色设置页副标题与解释文案**（保留设置项命名、「适配器」、「取消」、「设为」）：
  - 优化 [GeneralSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GeneralSettingsScreen.kt)、[AiImportSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt)、[AutoUpdateSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AutoUpdateSettingsScreen.kt)、[AutoRefreshScheduleUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AutoRefreshScheduleUi.kt)、[ChatGptSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ChatGptSettingsUi.kt)、[CourseQuietSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/CourseQuietSettingsUi.kt)、[DayAgentSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/DayAgentSettingsScreen.kt)、[ColorOSCourseSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ColorOSCourseSettingsUi.kt)、[ExperimentalNotificationSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/experimental/ExperimentalNotificationSettingsUi.kt)、[ScheduleSettingsContentUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleSettingsContentUi.kt)、[BackupRestoreSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreSettingsUi.kt)、[WebDavSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt) 与 [WidgetCustomizationUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt) 中的长句与生硬表达。
- **验证与安装**：
  - `py -3 scripts/check_architecture.py`（695 个生产文件，0 违规）、`git diff --check`、以及 `:app:testGithubDebugUnitTest`（最新改动后 `GlowMaterialsSettingsTest` 4/4 全过，此前 `platform.coloros.*` 11 类共 40 项已过）通过。
  - 最新完整签名 `assembleGithubRelease` 通过（含 R8、`lintVitalGithubRelease`、资源压缩与签名，耗时 `9m36s`），产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,983,163` 字节，SHA-256 `63ed44517f7d638e58205144e583c9c7ad2627b68b0994108843c875e9acc73b`）。22:09 经 Android SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`5038` USB 通道）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android `17` / API `37`）返回 `Success`，设备 `base.apk` 哈希一致，版本 `2.0.4` / `40`，`firstInstallTime` 保留，未主动启动；待真机验收官方预览图与关闭模糊后的周视图课程卡实体配色。当前分支 `codex/coui-kit-alpha21-upgrade`，未推送远端。

## 2026-11-30 非 3+1 底栏死代码清理、全局文案优化与模拟器安装

- **清理非 3+1 底栏死代码**：移除 [HomeDockTabs.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeDockTabs.kt) 中废弃的 `parallel: Boolean` 分支及双页签模式（`"课程"` / `"设置"`），[ParallelHomeDock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/ParallelHomeDock.kt) 直接调用固定三页签版本；将 [ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L790) 中 `parallelPhoneNavigation` 统一为 `!homeAdaptiveMetrics.isLargeScreen`。
- **术语统一与 P0 错位修复**（按用户口径保留 `"适配器"`、`"取消"` 与 `"设为"`）：
  - 统一使用 **`AI 助理`**（[FeedbackEditor.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackEditor.kt)、[TodayAgentHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/TodayAgentHost.kt)、[HomeAssistantHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/HomeAssistantHost.kt)、[strings.xml](app/src/main/res/values/strings.xml)）、**`API Key`**（[DayAgentCard.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentCard.kt)、[DayAgentPresentation.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentPresentation.kt)、[DayAgentConversationDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt)、[AiEduImportProgressUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt)）、**`深色模式` / `浅色模式`**（[SettingsThemeModeUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsThemeModeUi.kt)、[AboutSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt)）及 `"课间休息"` / `"上课中"` / `"今日已结课"`。
  - 重命名设置项与档位：[GeneralSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/GeneralSettingsScreen.kt) 将 `"视效模式"` 改为 `"视觉风格"`、`"材质分级"`（`"质感 / 性能 / 超级性能"`）改为 `"视效档位"`（`"质感优先 / 均衡 / 流畅优先"`）、`"视效设置"` 改为 `"液态玻璃调节"`，并同步 [SettingsNavigationState.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsNavigationState.kt)、[SettingsSearch.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsSearch.kt)、[VisualEffectsSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/VisualEffectsSettingsScreen.kt)、[PersonalizePanel.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt) 与 [WebDavSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavSettingsUi.kt)。
  - 修复错位与命名冲突：`SettingsPage.ScheduleManager` 标题改为 `"多课表管理"`；`VisualEffectsSettingsScreen` 滑块说明移除 iOS「清透/着色」直译；[ExperimentalNotificationSettingsUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/experimental/ExperimentalNotificationSettingsUi.kt#L104) `restoring` 状态改为 `"正在恢复授权状态…"`；[WidgetCustomizationUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L149) 移除小米弹窗中无关的 ColorOS 组件提示；[ColorOsAboutSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/ColorOsAboutSettingsScreen.kt#L115) 改为 `"使用许可"`；[FeedbackScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackScreen.kt#L121-L122) 筛选标签与状态统一为 `"已发布"` / `"暂不采纳"`；三点菜单无障碍标签（[AppTopBar.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt)、[HomeChromeButtons.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/chrome/HomeChromeButtons.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）改为 `"更多菜单"`；修正 `"上划"` 错别字与恢复提示多余空格。
- **精简大段说明文案**：收敛通用设置、课程提醒、自动勿扰、当前课表、作息、自动刷新、AI 设置、ChatGPT、AI 助理设置、导入与高清识屏、课程管理与编辑、备份/WebDAV、软件更新弹窗及首页每日免费 AI / 协议 / 调休弹窗的长句说明，并同步更新 [FreeAiQuotaTest.kt](app/src/test/java/com/xiaomanjun/sleepdownschedule/data/ai/FreeAiQuotaTest.kt) 与 [SettingsHomeVisualTest.kt](app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsHomeVisualTest.kt)。
- **验证与安装**：
  - `py -3 scripts/check_architecture.py`（693 个生产文件，0 违规）、`git diff --check`、`compileGithubReleaseKotlin` 与 `:app:testGithubDebugUnitTest`（11 个测试类共 74 项：0 失败、0 错误、0 跳过）全部通过。
  - 完整签名 `assembleGithubRelease` 通过（`4m54s`），产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,078,779` 字节，SHA-256 `eaae186c649708ee75a50b89d58e7338bd80107ba4552ce01d2d5922587e6f8d`）；经 Android SDK ADB `37.0.1`（`5037` 端口）覆盖安装至模拟器 `emulator-5554`（`sdk_gphone64_x86_64`，Android `16` / API `36`）返回 `Success`，设备 `base.apk` 哈希一致，版本 `2.0.4` / `40`，未主动启动。当前分支 `codex/coui-kit-alpha21-upgrade`，未推送远端。

## 2026-11-29 AI 教务适配器自动上传开关与自有接口保存询问弹窗

- 在 AI 设置（[AiImportSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt)、[AiImportSettingsStore.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSettingsStore.kt)、[BackupAiPreferences.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/model/backup/BackupAiPreferences.kt)）新增「教务适配共享 → 在 AI 导入课表后自动上传适配器」开关（默认开启，并兼容 `BackupFormatV1`）：
  - 关闭时弹出提示说明免费额度成本由开发者承担、依托共享适配脚本维持，关闭后不能使用每日免费 AI 额度，并自动将当前 `dailyFree` 重置为 `none`；同时在 [ManagedAiRemoteConfig.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ManagedAiRemoteConfig.kt)、[ManagedAiFailover.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ManagedAiFailover.kt)、[AiRuntimePicker.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiRuntimePicker.kt) 与服务商切换入口阻断 `dailyFree`；弹窗内确认「开启并启用免费 AI」会立即持久化 `dailyFree` 与开启状态。
- 区分免费额度与用户自有接口的教务脚本处理（[AiEduScriptSaving.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduScriptSaving.kt)、[AiEduWorkspace.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduWorkspace.kt)、[AiEduScriptUploader.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduScriptUploader.kt)、[ConfirmScheduleUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ConfirmScheduleUi.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[AiEduImportProgressUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt)）：
  - 使用「每日免费 AI」导入并保存课表后，沿用自动保存至本地并后台上传；
  - 使用自有 API / ChatGPT 导入并保存课表后，不再后台静默上传，而是在导入过渡与新课表快速设置完成后弹出独立弹窗 `OwnApiEduScriptSaveDialog`，提供「保存本地」「保存并上传」「不保存」三个选项。
- 最终修改后已通过 `py -3 scripts/check_architecture.py`（693 个生产文件，0 违规）、`git diff --check`、`compileGithubReleaseKotlin`（`BUILD SUCCESSFUL`），以及 `:app:testGithubDebugUnitTest` 共 5 类 41 项定向测试（`DualEduRepoAndScriptUploadTest` 9 项、`AiAutoUploadSettingUiTest` 2 项、`CouiMigrationUiTest`、`AiImportConversationPreviewUiTest`、`ChatGptSettingsStoreTest` 全部通过）。
- 完整签名正式构建 `assembleGithubRelease` 通过（含 R8、资源压缩、`lintVitalGithubRelease` 与签名，耗时 `4m39s`），产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,078,743` 字节，SHA-256 `72f4cbccf8e89b35c58d36aefc505c98ebeecf3827042ca22e4675caf2ab7be2`）。23:25 经 Android SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`5037` 端口，客户端与服务端一致）覆盖安装至模拟器 `emulator-5554`（`sdk_gphone64_x86_64`，Android `16` / API `36`）返回 `Success`，设备 `base.apk` 哈希与本地一致，版本 `2.0.4` / `40`，未主动启动。当前分支 `codex/coui-kit-alpha21-upgrade`，未推送远端。

## 2026-11-29 后台教务脚本审核入库与 Issue #112 回应

- 通过阿里云只读查询线上 `edu_scripts` 表全部 25 条记录（未读取或输出 `device_id`），完成拾光规范审查：确认无硬编码个人学号、密码、Cookie 或个人课表数据；排除已收录的西南大学（`SWU`）、河南牧业经济学院（`HNMY`）及同校重复上传（`xjavtu.edu.cn` 5 条合并取最优、韩山师范学院 2 条取 `#18`、浙江经济职业技术学院 2 条取 `#5`）。
- 保留各校已验证的解析逻辑与作息时间表，按拾光规范与 `edu-ai-dock` 规则修复桥调用、取消中断（`null`/`-1`）、`saveCourseConfig` 协议字段名（`semesterStartDate` / `semesterTotalWeeks`）、`HH:mm` 零填充、保存顺序（课程 → 配置 → 作息 → `notifyTaskCompletion`）、入口 URL（如新疆农业职业技术大学改用 `https://jxgl.xjavtu.edu.cn/jw-base/`）及单双周解析，新增 17 所学校（`AHCME`、`CDUT`、`CQJY`、`CQUPT`、`CSUFT`、`FOSU`、`GXLVTC`、`HSTC`、`HSXY`、`IMTCME`、`JHUN`、`JIT`、`SUES`、`WFU`、`WUHUES`、`XJAVTU`、`ZJTIE`），沿用原 `SLEEPDOWN_AI_<uuid>` 作为 `adapter_id`、维护者「SleepDown课程表AI」。
- 17 份 JS 均通过 `node --check`，83 所学校索引与 YAML/脚本引用校验通过；推送 `HaoZai000/edu-ai-dock` `main` 提交 [908da63](https://github.com/HaoZai000/edu-ai-dock/commit/908da6398fc2a1238bada44968a4209dde7e2c90)，GitHub Actions `build-index`（run `46240487378`）成功，GitHub 与 Gitee 镜像的 `index/school_index.json` 均已回读到 `2026-11-29T07:59:53Z` 版本（共 83 所学校，17 所新校全部收录）。未重新运行各校登录实测。
- 在 GitHub Issue [#112](https://github.com/xiaomanjun233/SleepDown-Schedule/issues/112#issuecomment-7251672399) 回复说明自动上传适配脚本的初衷、客户端/服务端实际字段与裁剪脱敏边界，并回应提供「仅保存本地课表、跳过上传」可选项与补充隐私政策说明的建议。当前 Android 主仓未修改代码，未打包安装。

## 2026-11-27 课程确认文案与星期修改范围

- 首页删除课程弹窗改为简短的课程名和本次日期，删除整门课程时保留明确的全部排课提示。应用修改弹窗显示课程名和选中的星期，删除逐周日期明细。
- 首页课程编辑可在多选星期后选择「仅本周」或「应用全部」。仅本周在同一数据库事务内替换源周的课程，写入所选星期，保留其他周次和不同课程的重叠。选择单一不同目标周时沿用原有的单次移动语义。
- Release Kotlin 编译及课程编辑、单次移动与 Room 回归共 27 项通过。当前修改未重新打包安装。

## 2026-11-27 18:07 签名包覆盖安装

- 用户要求打包安装。当前工作树的 `assembleGithubRelease` 通过（4m48s），含 R8、`lintVital`、资源压缩及签名。签名 APK 为 `app/build/outputs/apk/github/release/app-github-release.apk`，版本 2.0.4 / 40，9,078,743 字节，SHA-256 `62ADA334318505F40BA4A1B2E5E93149A2038AE5534B1DCCF0FDE86323396A0C`，V2 签名核验通过。
- 18:07:15 经 Android SDK ADB 37.0.1 客户端及服务端、5038 USB 通道覆盖安装到 `PLJ110`（`3B15AE023YL00000`，OPPO / Android 17 / API 37，用户 0），返回 `Success`。设备 `base.apk` 哈希与本地一致，首次安装时间保留。未主动启动；小米超级岛的系统渲染待小米设备验收。

## 2026-11-27 公开处理反馈与小米超级岛睡前提醒修复

- 用户授权公开并处理本轮 10 条待处理反馈及回复。已按审核结论公开前 9 条并回读匿名接口：现有液态玻璃、已有作息编辑和 DeepSeek 余额不足 3 条按完成归档（后台显示「已发布」），自定义字体、课前提醒延迟、切周掉帧、弹页卡顿、下拉助手闪退、小组件切主题过亮 6 条设为「暂不采纳」。后台通过既有云运维通道按记录及编辑版本校验后事务写入，已有系统审计记录；回复写入提交者详情。学校导入反馈原已公开且仍在评估中。
- 小米超级岛睡前提醒将第一门课的名称和实际教室分别写入提醒数据。超级岛正文显示第一门课和开始时间，地点栏只显示教室，无教室时隐藏。旧闹钟仍可显示原摘要，排程签名更新会重新生成已有提醒。
- 用户最终指定睡前提醒的文字胶囊右侧显示第一节课的开始时间，例如「08:00开始」。胶囊复用提醒中按作息计算的时间，展开卡显示第一节课的名称和地点。该修改通过 Release Kotlin 编译及 11 项定向测试。
- Release Kotlin 编译及提醒、负载兼容、小米超级岛共 5 类 40 项定向测试通过，0 失败或跳过。超级岛反馈已公开、回复并标为「待发布」。未安装、发布应用或部署后端。

## 2026-11-27 后台待处理反馈核查

- 逐条核对 10 条待处理反馈与 1 条评估中反馈。已复现小米超级岛睡前提醒的发送数据问题：第一门课的摘要被重复放进「地点」栏，包含课名。2.0.4 的相关排程与超级岛源码与本轮验证版本一致。
- 课前通知默认提前 10 分钟，定向测试验证普通通知与实时活动均按实际作息排定课前触发。精确闹钟权限缺失时会回退到非精确调度，反馈设备的权限、提醒模式及实际送达时间未取得。DeepSeek 返回的 402 是余额不足。
- 2.0.4 保留液态玻璃视效切换、作息管理和节次编辑，个性化支持课程卡片字号，未提供应用内字体选择。新疆农业职业技术大学反馈中的公开页面返回 HTTP 200，拾光和 AI 教务线上索引的 GitHub、Gitee 两份均无该校专用适配；登录后的导入未复验。
- 两条 ADB 通道及 mDNS 均无设备。历史采样有切周长帧，本轮未取得 2.0.3 与 2.0.4 的同机对照。页面弹出卡顿、下拉助手闪退、小组件切主题时偶发过亮仍待对应设备或日志。小组件跟随系统主题的定向测试通过。
- GitHub Debug 共运行 12 类 56 项定向测试，0 失败、错误、跳过。其中 1 项为临时复现，从实际睡前闹钟读取负载并验证超级岛的错误字段，验证后移除。此次只调查，未修改功能或后台反馈状态。

## 2026-11-27 重叠课程展开与后台反馈盘点

- 在 `codex/coui-kit-alpha21-upgrade` 上修复周视图重叠预览。预览沿同一天内相交的时段收集整组课程，首尾相接的课程仍分开。周视图拖入动效继续按落点的直接交叠关系判断。
- 展开两至三门时按可用宽度排下整组课程，窄卡缩减内边距。更多课程可横向滚动，右侧滚动边界延伸到窗口边缘，末尾仍留出安全间距。
- 只读核对线上反馈，有 10 条待处理、1 条评估中。已向用户汇报，等用户决定是否处理其他反馈。
- `compileGithubReleaseKotlin` 与 GitHub Debug 的 `ScheduleOverlapMotionTest`（8 项）、`WeekEditMotionTest`（16 项）通过，0 失败或跳过。待实机验收右侧滚动边界和窄屏排版。

## 2026-11-26 续：反馈无限滚动与公开回复、今日助手传图卡死修复、Agent 统一选择复制与撤回重发

- 当前分支 `codex/coui-kit-alpha21-upgrade`（基于 `3ca17a2b`，未推送远端；Android 主仓改动手头未单独提交，可随本轮验收后提交）：
  - **问题反馈无限下滑、进度优先排序与公开开发者回复**：
    - 客户端 [FeedbackScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackScreen.kt)、[FeedbackDetailScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackDetailScreen.kt)、[FeedbackClient.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackClient.kt)：移除「上一页 / 刷新 / 下一页」分页按钮，改为列表近底部自动追加加载的无限下滑，并按 `id` 去重与安全终止；列表与详情对所有用户展示开发者回复（`note`），`contact` 与删除仍仅提交者可见；列表卡新增两行开发者回复预览；客户端同步按状态进度（`待发布 → 开发中 → 已排期 → 评估中 → 已收到 → 已发布 → 暂不采纳 → 重复反馈`）及 `createdAt` 倒序兜底排序。
    - 私有后端本地同步修改（**未纳入主仓 Git**）：更新 `SleepDown-Server/internal/repository/feedback.go`（`feedbackRoadmapColumns` 公开 `note` 并保留 `contact` 为空、`FeedbackItems` 与 `mine` 统一按进度 rank + `created_at DESC, id DESC` 排序）、`SleepDown-Server/web/admin/src/FeedbackWorkspace.vue` 与 `SleepDown-Server/internal/api/feedback_test.go`。注：当前 Windows 宿主机未安装 `go` 工具链，服务端测试尚未在本机执行，且线上生效需在构建并部署 `SleepDown-Server` 后生效。
  - **今日助手发图卡住修复（小米 MiMo 等第三方视觉模型）**：
    - 图片预处理：[AiFilePreprocessing.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiFilePreprocessing.kt) 新增 `encodeAgentImageAttachment` 并升级 `compressAiImportImage`（读取 EXIF 方向、透明图垫白底、长边限制 `1800px`、超 `1.5 MB` 渐进降质输出标准 `image/jpeg`），[DayAgentConversationDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt) 选图时在 IO 线程压缩并支持纯图片直接发送。
    - 传输与多模态协议：[AiTransport.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiTransport.kt)（SSE 禁用 gzip 避免网关缓冲）、[AiHttp.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiHttp.kt)（`setFixedLengthStreamingMode`、`aiRequestEndpointStyle` 优先按路径识别与 `ensureStreamEnabled` 前缀快路避免大图请求体重复 JSON 序列化、`ChatCompletionSseAccumulator` 使用 `agentTextFromJson`）、[DayAgentChatTransport.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentChatTransport.kt)、[AgentOpenAiResponses.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentOpenAiResponses.kt)（仅官方 OpenAI/ChatGPT 发送 `"detail": "high"`，MiMo 补充 `max_completion_tokens` / `max_output_tokens`，仅当存在可读文本时才暴露 `READ_IMPORT_MATERIAL`，取消非 strict Chat 工具上的 `"strict": false`）、[AiTaskWorkspace.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiTaskWorkspace.kt)、[AiMaterialWorkspace.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiMaterialWorkspace.kt)、[DayAgentService.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentService.kt)（规范化 MiMo/DeepSeek 配置、`appendAgentSystemInstruction` 保证所有 `system` 消息位于对话前缀、折叠多模态图注避免连续 `user` 消息）与 [DayAgentBackground.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/background/DayAgentBackground.kt)（实时报告上传图片/等待/接收状态）。
  - **今日助手与 AI 导入统一「选择复制」与「撤回重发」**：
    - 新增公共组件 [AgentMessageActions.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentMessageActions.kt)（气泡下方精致的复制＋撤回重发图标栏），[AgentMarkdown.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentMarkdown.kt) 非流式正文启用 `SelectionContainer` 自由划选。
    - 今日助手／首页下拉助手：[ScheduleDaos.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/ScheduleDaos.kt) 新增会话查询与按 ID 批量删除，[DayAgentService.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentService.kt) 新增 `DayAgentRepository.recallMessage`（先将本地图片附件读回内存再删库并清理孤立文件），[DayAgentConversationDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt) 支持选中复制、单点复制与撤回至输入框编辑重发。
    - AI 导入／AI 教务导入／导入历史：[AiEduImportProgressSession.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduImportProgressSession.kt) 新增 `rollbackAiImportToTurn`，[AiImportTaskManager.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportTaskManager.kt) 新增 `recallToTurn` / `restartInitialImport` 并在完成首轮后保留可重发初始请求信息，[AiEduImportProgressUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt) 与 [AiImportTranscript.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiImportTranscript.kt) 统一接入 `SelectionContainer` 与操作栏。
  - **本轮验证与安装**：
    - Android 定向单元与 UI 测试全部通过：`FeedbackUiTest`、`AgentTaskLoopTest`、`AgentMultipleAttachmentsTest`、`AgentImportSourceImagesTest`、`DayAgentImageAndRecallTest`、`AiManagedProtocolRegressionTest`、`AiProviderRequestNormalizationTest`、`AiImportConversationPreviewUiTest`、`AiImportRecallActionTest`。
    - 完整签名正式构建 `assembleGithubRelease` 通过（含 R8、资源压缩、`lintVitalGithubRelease` 与签名），产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,062,359` 字节，SHA-256 `6E37A61BBE94FC91624B8D2B6C558EE62DEC0C8B294D89198779ECA5A32FBA99`）。
    - 23:31 经 Android SDK ADB（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`5038` USB 通道）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android `17` / API `37`）返回 `Success`，设备 `base.apk` 哈希回读一致（`6e37a61b…`），版本 `2.0.4` / `40`，`firstInstallTime` 保留，未主动启动；待实机验收交互细节。

## 2026-11-26 COUI-Kit v0.0.1-alpha21 升级、Miuix Popup 跟手光与 ShapeProvider 修复

- 21:56 真机复测跟进修复（提交待记 / 本分支 `codex/coui-kit-alpha21-upgrade`）：
  - **首页底栏首帧右下角「+」错乱**（对照 `PLJ110` 截图 `Screenshot_2026-11-26-21-16-29-83…jpg`）：`CouiHomeDockChrome.kt` 中 `AndroidView(plusView)` 先于 `CouiDockBar` 绘制，首帧 `LiveTransitionSourceView.cropLeft` 为 `0f`，且从 `drawWithContent` 调用 `View.invalidate()` 在首帧被吞掉，导致右下角槽位短暂绘入底栏最左端 `[今日]` 像素。现于 [LiveTransitionSourceView.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/LiveTransitionSourceView.kt) 增加 `initialCropLeft` 并在 `updateCrop` 补充 `postInvalidateOnAnimation()`，同时在 [CouiHomeDockChrome.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/CouiHomeDockChrome.kt) 的 `AndroidView.update` 与 `CouiDockBar.onSizeChanged` 布局阶段提前同步 `expectedCropLeft`。
  - **教务页搜索框丢采样**：`alpha21` 从 [SearchBar.kt](third_party/coui-kit/src/main/java/com/itos/coui/search/SearchBar.kt) 移除 `blurRadius = 20f`，导致教务选校页底部独立使用（`LocalCouiToolbarBackdrop.current == null`）的搜索框落入 `blurRadius = 0f`；在 [CouiSearchBarDefaults.kt](third_party/coui-kit/src/main/java/com/itos/coui/search/CouiSearchBarDefaults.kt) 新增 `standaloneBlurRadius = 20f`，无顶栏背景源时恢复 `20f` 模糊半径（设置顶栏内保持 `0f`）。
  - **软件更新页右上角菜单丢采样**：[GlowMenus.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/GlowMenus.kt) 此前将 `ProvideCouiMenuBackdrop(isolateContent = false, enabled = false)` 误改为 `ProvideCouiMenuBackdrop(null)`，清空了 `SoftwareUpdateMenu` 的窗口采样源；现移除该清空包装，保留 `containerColor` 作为无采样源时的纯色兜底。
  - **Miuix Popup 跟手形变与展开提示图标统一**：在 [GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt) 为 `rememberMiuixListPopupStyle` 接入 `rememberCouiTouchMotion` / `graphicsLayer` / `Modifier.couiTouchMotion`（非超级性能模式启用，冻结态保留回弹层，并在玻璃采样节点订阅形变状态与 `withTransformCompensation()`）；将 [CouiSettingsPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/CouiSettingsPopup.kt) 的 `CouiIcons.Popup` 以及 `miuix-local`（[ListPopup.kt](miuix-local/miuix-ui/src/commonMain/kotlin/top/yukonga/miuix/kmp/basic/ListPopup.kt)、[Dropdown.kt](miuix-local/miuix-ui/src/commonMain/kotlin/top/yukonga/miuix/kmp/basic/Dropdown.kt)、[MorphHeaderRow.kt](miuix-local/miuix-ui/src/commonMain/kotlin/top/yukonga/miuix/kmp/layout/MorphHeaderRow.kt)、[OverlayDropdownPreference.kt](miuix-local/miuix-preference/src/commonMain/kotlin/top/yukonga/miuix/kmp/preference/OverlayDropdownPreference.kt)）的 Popup 展开指示统一替换为 COUI 细线 `CouiIcons.Popup`（`14x24.dp`）及淡色 tint（深色 `0x4DFFFFFF` / 浅色 `0x42000000`）。
  - **跟进验证与安装**：`:sleepdown-coui:lint`、`CouiMigrationUiTest`（16/16）、`AboutSettingsUiTest`（2/2）、`GlowSystemMenusTest`（6/6）与完整 `assembleGithubRelease` 均通过，产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,045,975` 字节，SHA-256 `5C7C69FDB3F5935AEBA2EB0A77D1F775D8B531D6B50BA273EC4BC7801414D47A`）；21:56 经 Android SDK ADB `37.0.1`（`5038` USB 通道）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android `17` / API `37`）返回 `Success`，设备 `base.apk` 哈希回读一致（`5c7c69fd…`），版本 `2.0.4` / `40`，`firstInstallTime` 保留，未主动启动；未推送远端。

- 在独立分支 `codex/coui-kit-alpha21-upgrade`（基于 `720bbda3`）完成 `third_party/coui-kit`（`:sleepdown-coui`）从上游 `34638009` + 本地 `codex/modal-bottom-sheet` 升级至 `ItosEO/COUI-Kit v0.0.1-alpha21`（`2afd97d41538c8a9ae52af52a4d73df19c154927`），提交 `5de8ad56`，并更新 `third_party/coui-kit/SLEEPDOWN_INTEGRATION.md`。
- 工具链与 SDK（仅安装在 D 盘 `D:\Android studio\AndroidSDK`，C 盘零写入）：安装 `platforms;android-37.2`；[gradle.properties](gradle.properties) 设置 `android.suppressUnsupportedCompileSdk=37,37.2`，[app/build.gradle.kts](app/build.gradle.kts)、[benchmark/build.gradle.kts](benchmark/build.gradle.kts) 与 [third_party/coui-kit/build.gradle.kts](third_party/coui-kit/build.gradle.kts) 升级 `compileSdk` 至 `37.2`、Compose `1.13.0`、Material3 `1.5.0`、`core-ktx 1.19.1`、`lifecycle 2.10.0`。
- BottomSheet 与破坏性 API 迁移：删除 `ModalBottomSheet.kt`，将 `PeriodSchemeEditorUi.kt`、`ScheduleRoutinesUi.kt`、`FeedbackScreen.kt`、`AutoRefreshReviewUi.kt` 全部迁至 `BottomSheet`；同步完成 `CouiTextKind`、`ChipTabRow`、`TopAppBar`、`CouiScaleVisibility` 与 `CouiBackdrop.setIsolateWhenIdle` / `minSdk = 26` API 守卫适配。
- Miuix Popup 跟手光切换与深色弱化：[GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt) 的 `rememberMiuixListPopupStyle` 将 Kyant `InteractiveHighlight` 替换为 COUI `rememberCouiSpotlight(SpotlightPreset.TranslucentLarge1, ...)`；深色菜单跟手光强度下调至 [GlowMenus.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/designsystem/GlowMenus.kt) & [GlassMiuixPopup.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/GlassMiuixPopup.kt) `0.22f`、[CouiMaterialSurface.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/CouiMaterialSurface.kt) `0.35f`。
- 根因修复 `PeriodSchemeEditorLiquidGlassUiTest`（SDK 35）`performScrollTo()` 死循环与 `CouiMigrationUiTest`：`ShapeProvider.kt` 原在 `DrawBackdropNode.layoutLayerBlock` 内使用 `derivedStateOf`，Compose `1.13.0` 首次求值会触发 `Snapshot.notifyObjectsInitialized()` 冲刷待定 `SnapshotStateObserver` 回调并重入 `BottomSheet` 的 `NodeCoordinator.updateLayerParameters()`，污染静态单例 `graphicsLayerScope` 并将首个 `LiquidButton` 平移 `471px`。[ShapeProvider.kt](third-party/kyant-backdrop/src/commonMain/kotlin/com/kyant/backdrop/internal/ShapeProvider.kt) 已改用 `Snapshot.observe` 显式追踪 `State<*>` 依赖，[DynamicOutlineCacheTest.kt](third-party/kyant-backdrop/src/commonTest/kotlin/com/kyant/backdrop/internal/DynamicOutlineCacheTest.kt) 新增无全局快照冲刷与缓存外层观察回归；[CouiMigrationUiTest.kt](app/src/test/java/com/xiaomanjun/sleepdownschedule/core/ui/settings/CouiMigrationUiTest.kt) 适配 `SettingsTimePickers` 简体中文 `LocalResources` 环境。
- 验证与构建结果：
  - 最后一次源码修改（`ShapeProvider.kt`）之后通过：`:kyant-backdrop:testAndroidHostTest`（`DynamicOutlineCacheTest` 3/3）、`GlassShapeInvalidationTest`（1/1）、`PeriodSchemeEditorLiquidGlassUiTest`（3/3：SDK 26 LiquidGlass、SDK 35 LiquidGlass、SDK 35 ColorOsGlow，无挂起），以及完整 `assembleGithubRelease`（含 R8、资源压缩、`lintVitalGithubRelease` 与签名），产出 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（`9,045,975` 字节，SHA-256 `3FA6BEAAF2582F3781E9D0B733450C04215B86CE31A55A4D87CF8C6392EA0E19`）。
  - 本轮此前（`ShapeProvider.kt` 修改前）已通过：`:sleepdown-coui:lint`、`:sleepdown-coui:testDebugUnitTest`、`CouiMigrationUiTest`（16/16）、`CouiSettingsCompatibilityTest`、`CouiSpotlightCompatibilityTest`、`GlowSystemMenusTest`、`AutoRefreshReviewUiTest`、`CouiControlMaterialRenderEffectTest`、`CouiValueControlsRouteTest`、`ColorOsDockCompositionTest`、`ControlDialogLifecycleTest`、`QuickScheduleSheetLifecycleTest`、`MaterialSourceTest`、`SettingsHomeVisualTest`。
- ADB 安装状态：21:13 经 Android SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，`5038` USB 通道，服务端同为 SDK `37.0.1`；`mDNS` 与 `5037` OPPO Connect `36.0.1` 均无设备）覆盖安装 [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk) 至 `PLJ110`（`3B15AE023YL00000`，Android `17` / API `37`）并返回 `Success`；设备 `base.apk` SHA-256（`3fa6beaa…`）与本地包一致，版本 `2.0.4` / `40`，`lastUpdateTime=2026-11-26 21:13:28`，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动；未推送远端。

## 2026-11-26 中山火炬职业技术学院教务适配

- 按 `shiguang-edu-adapter` 实现新版正方教务适配 `ZSTP_01`。独立拾光工作目录 `tmp/shiguang-zstp-20261126`，以官方 `pending` 的 `cea486b` 为基线，本地分支 `codex/zstp-edu-adapter` 提交 `aba360e`，仅更新根索引并新增 `resources/ZSTP/adapters.yaml` 和 `zstp.js`。登录入口与[学院官网师生服务](https://www.zstp.edu.cn/ssfw.htm)一致。
- 已登录验证学期选项、整学期 JSON、所选学期校历和校区作息接口。2026–2027 学年第 1 学期返回 26 条固定节次记录，按 `jcs` 取实际节次并去重后为 24 条。以课程、星期、周次与每节分解核对 280 项，缺少与多出均为 0。校历为 2026-08-31 起共 20 周，作息 10 节。另有 14 条仅标注周次的集中实践，脚本提示数量，不生成具体节次。
- 真实会话下模拟 v2 Bridge 验证完整提交顺序，以及取消学期、空学期、作息保存被拒。无会话时提示重新登录，未提交课程。JavaScript 语法、官方 YAML Schema 和完整 v2 索引构建及回读通过。未执行 Android 预览或保存。
- 用户要求「上传到我们的ai仓」后，已将同一脚本发布到共用 AI 教务仓库 `HaoZai000/edu-ai-dock` 的 `main`（[abf9302](https://github.com/HaoZai000/edu-ai-dock/commit/abf93029eb63ad609ae3654ba7a5e297b6ba6278)），登记为 `ZSTP_AI_01`，维护者为「SleepDown课程表AI」。本地按 AI 仓构建脚本验证 64 所学校索引。GitHub 与 Gitee 镜像均回读到 `2026-11-26T04:15:09Z` 版本及新条目，两端脚本 SHA-256 均与真实会话验证版一致。拾光上游仍是本地候选。
- 用户反馈普通导入后，周视图左栏显示内置 12 节默认作息，卡片仍显示正确的校方时间。公开搜索未找到与当前学期匹配的校方作息表，已核对真实教务 `xskbcx_cxRjc` 返回的 10 节，第一节 08:30–09:15、第二节 09:20–10:05。复用脱敏数据在 `:app:testGithubDebugUnitTest` 验证 Bridge 到 Room 的新建、覆盖和首页监听，三项定向测试全部通过。刷新旧课表可复现左栏与卡片采用不同作息，但用户明确使用普通导入，手机预览节次数暂不可查，两条 ADB 通道均无设备，尚未定位该次普通导入异常。保留教务动态作息及现有发布版。
- 按用户要求重新登录同一教务账号，使用 AI 仓线上同一 Git blob 的脚本在真实会话试跑。脚本提交的 10 节基准时段与独立读取的校区作息逐项一致。第 13 周（11 月 23–29 日）截图的 11 条固定节次与教务和脚本逐项吻合，无缺漏或多排。该周另有 7 条只注明周次的集中实践。截图差异限于客户端左侧时间轴，待核实真机实际启用的作息和周视图读到的状态。
- 用户随后明确要求固定作息。适配器现直接提交核实过的 10 节作息，并继续按所选学期读取课程和校历。真实账号复测范围覆盖 24 条学期课程、第 13 周的全部 11 条固定节次及 10 节起止时间，确认适配脚本不请求作息接口。共用 AI 仓发布提交 [7635aa1](https://github.com/HaoZai000/edu-ai-dock/commit/7635aa127d1023046d086601a2aafb799e9a546f)，GitHub 与 Gitee 已回读同一脚本（SHA-256 `869a8822…`）。拾光本地候选同步至 `7cf2301`。固定版通过网页 Bridge 试跑，手机端周视图未复验。

## 2026-11-24 后端反馈处理、短口令日期兼容与外部 PR 审阅

- 按用户指定将未处理列表第 1、2、3、5、6、10 条公开并标记为“暂不采纳”，填写对应回复；教务适配建议使用 AI 导入，无法进入教务页时提示部分学校可能要求内网，vivo 原子岛说明上架、厂商合作及无通用适配接口的限制。其余反馈状态未改。
- 当前分支 `codex/feedback-ui-fixes` 基于最新 `origin/main`。短口令失败根因是已有课表可保存 `2026.08.30`，而分享自检经过的拾光配置校验只接受 ISO 日期；`ShiguangImportSession` 现复用 `parseScheduleDate` 并规范化存储，`CloudShortCodeTest` 新增该反馈的生成及再导入回归。6 项短口令测试与 `compileGithubReleaseKotlin` 均通过；对应反馈仍保持处理中。
- 已审阅外部贡献者 PR [#113](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/113)（自定义上课时间不再被原始节次快照遮住）。独立工作树实际运行 `AutoRefreshReviewUiTest` 7 项全部通过，无失败或跳过；已对 head `e1eb0f796469048615ad83cf45edf29fe8e7c370` 提交 APPROVED 审阅，未合并。临时审阅工作树已清理。
- 继续核查 2×2 小组件尺寸和部分壁纸偏暗反馈。2×2 只代表桌面网格，实际比例由 Launcher 决定；用户确认这不是缺陷，不再调整预览或组件实现，已在反馈中说明原因并标记“暂不采纳”。
- 亮壁纸下的彩色课程字不再固定压到 `0.38` 明度，改为保持色相并取白底达到 4.5:1 的最亮同色；浅色无壁纸恢复凝光课程卡材质，原有黑白文字反色不变。相关 `CourseTextContrastTest` 4 项、`CourseGlassTintTest` 5 项全部通过，`compileGithubReleaseKotlin` 通过。
- 本轮源码提交为 `d4c4f2fb`、`d658f191`、`4163340c`；小组件预览实验已由 `8bf46c41` 完整回退，均未推送。`assembleGithubRelease` 通过，生成 2.0.3 / 39 签名 APK `app/build/outputs/apk/github/release/app-github-release.apk`（10,039,206 字节，SHA-256 `4648f927…`，V2 签名）。13:22:51 经 SDK ADB 37.0.1 / 5038 覆盖安装到 PLJ110（Android 17 / API 37，`3B15AE023YL00000`），设备 `base.apk` 哈希一致且首次安装时间保留；未主动启动。壁纸观感与无壁纸凝光仍待实机界面验收。
- 浅色无壁纸的凝光卡片原先只绘制平面课程色，现改用与有壁纸凝光相同的顶部轻、底部课程色增强竖向渐染；`CourseGlassTintTest` 6 项通过，提交 `1442d4ce`。随后 `assembleGithubRelease` 通过，新 APK 为 10,022,822 字节、SHA-256 `cd8d0956…`。构建期间 PLJ110 于 13:31 断开 USB/ADB，5038、5037、USB 与 mDNS 均无可用设备，新包尚未安装。
- 包体审计确认 `classes.dex` 5.10 MB、`res` 3.52 MB、assets 0.95 MB，native 仅 36 KB。首轮把 25 张二维码／启动图标／小组件预览 PNG 转无损 WebP，并将 86 帧欢迎动画同尺寸重编码为质量 80；`assembleGithubRelease` 通过，APK 降至 9,476,247 字节（-546,575，5.5%），SHA-256 `dda0ea41…`，提交 `0852f778`。设备仍未重新连接，未安装。
- Nexio 用户包 `4,008,377` 字节是普通 arm64-only Release APK（V2 签名，非 App Bundle）：R8、资源压缩与 `useLegacyPackaging` 均已启用；其 DEX 压缩后 3.32 MB、资源仅 0.14 MB、assets 0.31 MB。SleepDown 与它的主要差距是更多功能和更大图片资产，而不是打包器或 ABI 拆分：ABI 过滤最多节省约 26 KB，不能解释约 6 MB 的差。
- 欢迎动画显示高度上限约 80dp，已从 320×267 降到 256×214，仍保留 86 帧和同一时长，文件由 1,607,110 降至 1,093,342 字节；提交 `88849fc4`。最终 `assembleGithubRelease` 通过，APK 为 8,962,479 字节（8.55 MiB），较本轮起点 10,022,822 字节减少 1,060,343 字节（10.6%），最新重打 SHA-256 `6b166c23…`。22:21 经 5038 对 PLJ110 执行覆盖安装并返回 Success；设备在安装后立即断开，未能回读设备 APK 哈希或版本，动画清晰度仍待实机验收。
- 排查浅色无壁纸课程卡材质异常：此前 `d658f191` 与 `1442d4ce` 误将液态玻璃分支（`courseLiquidGlassEnabled`、`courseGlassTintUsesGradient`、`ScheduleAppUi` 的 `courseMaterialsEnabled` 旁路）当作凝光卡片修改，导致凝光分支（`CouiCourseCard`）仍维持 `blurRadiusScale = 0f`、不透明 `tintOnBacking` 与近乎平铺的 `topTintFloor = 0.72f`，且液态玻璃无壁纸场景与 `PersonalizePanel` 锁定及 `MaterialPolicy` 冲突。同时修复 `CourseMaterialSampling.hasStaticBitmap` 在 `pixels.value == null` 时误判为 `true`、`CourseGlassCard` 在无壁纸时仍向下传递未过滤 `preparedWallpaper` 的问题。现已回退液态玻璃分支误改（保留 `CourseTextContrast` 亮壁纸字色改进），在 `CourseGlassCard` 原生凝光路径恢复 `blurRadiusScale = 1f`、半透明叠加渐变（`topTintFloor = 0.20f`、`alpha = 0.20 + 0.30 * strength`）与 `CouiMaterialSurface` 背景采样，并保留既有 7:1 彩色文字与深色页面文字反色规则。`CourseGlassTintTest` 6 项、`CourseTextContrastTest` 4 项、`MaterialPolicyTest` 3 项及单 worker `compileGithubReleaseKotlin` 均通过；随后 `assembleGithubRelease` 通过，生成 2.0.3 / 39 签名 APK `app/build/outputs/apk/github/release/app-github-release.apk`（8,978,863 字节，SHA-256 `D2E5DD66…`）。23:34:47 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 Success；设备 `base.apk` SHA-256 回读一致，`firstInstallTime` 保留，未主动启动，真机浅色无壁纸凝光与渐变视觉待实机验收；尚未提交 Git。
- 引入 CampusMeow（`D:\CampusMeow-Dev\CampusMeow`）周课表重叠课程堆叠展示与动画展开预览，并取消原有冲突课程提示系统、允许拖拽直接重叠，同时修复 AI 快捷轮盘（`AiRuntimePicker`）自添加模型切换问题：
  - 重叠堆叠与预览动画：新增 [ScheduleOverlapMotion.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapMotion.kt) 与 [ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)，在 [WeekCourseLayout.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt)、[WeekCourseBlock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt) 与 [ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt) 中按直交重叠完整堆叠卡片、顶缘未遮挡卡显示右上角 `N门` 角标，点击触发首页 1.08× 景深缩放模糊并按错峰 + 2D 抛物线弧线 + 紧凑/展开双内容渐入飞出到带节次时间轴与引导线的可横向滚动卡片台，支持中途打断折返及点击展开卡跳入课程编辑。
  - 取消冲突课程系统并放开拖拽重叠：移除 [WeekCourseBlock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt) 底部「冲突」快捷移位胶囊与 [ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[CourseManagementUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/CourseManagementUi.kt) 中的 `CourseConflictRetentionDialog` / `ConfirmCourseConflicts` 弹窗拦截与冲突聚焦跳转；更新 [WeekEditOverlayController.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt)（`canCommitWeekCourseEditMove` / `canCommitWeekCourseEditResize`）与 [WeekEditOverlayHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayHost.kt)，周视图编辑态移动与拉长缩展均可直接落入已有课程所在节次形成重叠。
  - 修复 AI 快捷轮盘切换自添加模型：修复 [AiProviderModelCatalog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiProviderModelCatalog.kt)（`withModelCatalog`）、[AiProviderPresets.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiProviderPresets.kt)（`modelOptions`）与 [AiImportSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt) 在存在官方模型目录时丢弃用户自添加模型的问题；补全 [AiImportSettingsStore.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSettingsStore.kt) 中 `saveProvider` 变更通知与 `defaultModel` 去空格；在 [AiRuntimePicker.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiRuntimePicker.kt) 中订阅 `settingsChanges` 并保存保留全部已配模型；并在 [CascadingListPopupLayout.kt](miuix-local/miuix-ui/src/commonMain/kotlin/top/yukonga/miuix/kmp/layout/CascadingListPopupLayout.kt) 中同步实时次级菜单项并隔离测量探针语义。
  - 本轮 `ScheduleOverlapMotionTest`（5 项）、`WeekEditMotionTest`（14 项）、`AiProviderModelCatalogTest`（7 项）、`AiProviderPresetsTest`（11 项）、`AiRuntimePickerStateTest`（4 项）、`AiRuntimePickerAnimationTest`（2 项）全部通过，`compileGithubReleaseKotlin`（单 worker）与 `git diff --check` 通过。随后 `assembleGithubRelease` 通过，生成 2.0.3 / 39 签名 APK `app/build/outputs/apk/github/release/app-github-release.apk`（8,978,863 字节，SHA-256 `0850BEA1…`）。19:12 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 `Success`；设备 `base.apk` SHA-256 回读一致，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动，尚未提交 Git，真机交互视觉待实机验收。
- **2026-11-25 续：重叠课程居中排版、SleepDown 材质同步、拖拽收入回弹动效与原地无缝进编辑器**：
  - 居中与 SleepDown 材质适配（[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[WeekCourseBlock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt)）：时间轴＋卡片台＋标题栏居中排布且展开卡正文居中；卡片圆角改用 `adaptiveWeekCardCornerRadius(..., cornerProgress)` 响应直角设置，`CourseGlassCard` 接入 `backgroundBackdrop` 真实采样与 `expandedOutlineLight` 轮廓光；右上角 `N门` 角标（`CourseOverlapBadge`）及关闭按钮（`OverlapCloseButton`）接入 `LocalNativeMaterialSurfaceRenderer` / `LiquidButton` / `GlassPill` 与景深缩放后的 `courseOverlapBackdrop`。
  - 拖拽重叠收入动效（[WeekEditOverlayController.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt)、[WeekEditOverlayHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayHost.kt)、[WeekCourseBlock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt)、[WeekCourseLayout.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt)）：移动/调整落点与现有课程重叠时，拖入卡下移（`dipOffsetY`）并缩入前景课程后方（`scale` 下探至 `0.78`、`zIndex` 后置），前景课程同步执行吸气放大—压缩—回弹反馈（`weekEditFrontAbsorbTransform`），并在写入持久化交接期保持前景课程置顶。
  - 原地无缝打开课程编辑器（[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）：展开重叠预览点击卡片时通过 `CourseEditorSourceHandoff` 原地冻结当前卡片并淡出其余卡片与头部，同时保持 1.08× 景深直接无缝 morph 到 `CourseEditorContainerOverlay`。
  - 验证：`ScheduleOverlapMotionTest`（5 项全部通过）、`WeekEditMotionTest`（含新增 `tuckUnderLandingDipsDownwardShrinksBehindFrontCardAndTriggersInhaleRecoil` 共 15 项全部通过）、`compileGithubReleaseKotlin`（`--no-parallel --max-workers=1`）与 `git diff --check` 全部通过；随后 `assembleGithubRelease` 通过，生成 2.0.3 / 39 签名 APK [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（8,978,863 字节，SHA-256 `359F3748…`）。19:41 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 `Success`；设备 `base.apk` SHA-256 回读一致，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动，尚未提交 Git；用户授权后续只要设备在线即执行覆盖安装，真机交互视觉待实机验收。
- **2026-11-25 再续：重叠动效时序、碎边消除、排布重构与重做无缝进/退编辑器**：
  - 最终叠放判定与先覆后收动效（[WeekEditOverlayController.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt)、[WeekEditOverlayHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayHost.kt)、[WeekCourseBlock.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt)、[WeekCourseLayout.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt)）：拖动移动与缩展结束时通过 `predictWeekEditOverlapOutcome` 按落点后的最终堆叠关系决定是否触发收入动效；触发时分两阶段播放——先在顶层（`zIndex = 3f`）对准落到前景卡上方，随后下移缩入前景卡后方（`zIndex = 1f`、`behindFront`），前景卡同步执行吸气吞入—压缩—回弹动效；跨编辑态持续上报卡片边界并在 `tuckUnderActive` 交接期保持原子切换，避免前景卡或角标闪烁。
  - 去重 `N门` 角标（[ScheduleOverlapMotion.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapMotion.kt)）：将 `showOverlapBadge` 改为仅每个直交重叠组最顶层卡（`directGroup.lastOrNull()?.id == slot.id`）显示一次。
  - 消除展开卡碎边与视觉排版调整（[CourseGlassCard.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt)、[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)）：为 `CourseGlassCard` 增加 `nativeCaustic` 开关并在重叠展开/飞行卡片禁用外扩 `CouiCaustic`（保留 `CouiContour` 轮廓光与渐变），新增可响应圆角设置的 `overlapExpandedCardCornerRadius`（基准 `22.dp`、`6..30.dp` 范围），放大左侧 `52.dp` 时间轴与居中的节次数字/起止时间，顶部星期标题与副标题改为沿时间轴＋卡片台左缘左对齐并放大至 `28.sp` / `15.sp`。
  - 重做重叠页 ↔ 课程编辑器专属无缝转场（[CourseEditorMotion.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorMotion.kt)、[CourseEditorContainerOverlay.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorContainerOverlay.kt)、[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）：新增直线无抛物线渐变 `overlapCourseEditorMorphSpec` 与等比例居中表单缩放；`ScheduleOverlapController` 在进入编辑器期间保持 `session` 存活，兄弟卡片由实时 `editorProgressReader` 驱动推开/淡出，背景锁定 `1.08×` 景深（`courseOverlapCardBackdrop`）并通过 `resolveLiveOverlapEntriesForDay` / `syncWithLiveEntries` 同步编辑或删除后的课程，关闭编辑器时先无缝回到重叠页再决定是否退出景深。
  - 验证：`ScheduleOverlapMotionTest`（7 项全部通过，含 `twoStaggeredCoursesShowOverlapBadgeOnlyOnceOnTopCard` 与 `overlapCourseEditorMorphSpecMovesInStraightLineAndCrossfadesCleanly`）、`WeekEditMotionTest`（16 项全部通过，含 `predictWeekEditOverlapOutcomeUsesFinalStackOrderToDecideTuckAnimation`）、`assembleGithubRelease`（单 worker、无跳过压缩/混淆）与 `git diff --check` 全部通过；签名 APK [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（8,995,247 字节，SHA-256 `700944C3…`）已生成。21:34 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 `Success`；设备 `base.apk` SHA-256（`700944C3…`）回读一致，版本 `2.0.3` / `39`，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动，尚未提交 Git，真机交互视觉待实机验收。
- **2026-11-25 终续：收紧重叠圆角、修复全屏模糊卡死、接入 Compose 共享元素进出编辑器与四拍收入回弹**：
  - 收缩展开卡圆角（[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)）：将 `overlapExpandedCardCornerRadius` 从 `6/22/30.dp`（0.28× 上限）下调至 `4/14/18.dp`（0.18× 上限），更契合 SleepDown 周课表卡片。
  - 修复退出重叠页卡住全屏模糊（[CourseEditorContainerOverlay.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorContainerOverlay.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)、[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)）：根因是此前 `CourseEditorContainerOverlayHost` 在保留景深时取消 `bgJob`，导致永久存活的空闲 `CourseEditorSession.motionState.backgroundZoom` 停在 `1.08f`；现关闭完成及空闲态强制归位 `1f`，且 `ScheduleAppUi` 仅统计 `visible` 会话，同时 `ScheduleOverlapController.dismiss` 忽略重复关闭请求、`syncWithLiveEntries` 在数量降至 1 时改为平滑 `dismiss()`。
  - 官方 Compose 共享元素展开编辑器（[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）：移除旧双宿主 `overlapCourseEditorMorphSpec` / `sourceOverlapAppearance`，在 `CourseOverlapOverlay` 内部改用 Compose `SharedTransitionLayout` + `AnimatedContent` + `Modifier.sharedBounds`（`RemeasureToBounds` + `OverlayClip(RoundedRectangle(sharedCornerRadius))` + `skipToLookaheadSize()`），共享 `Coui` / 玻璃背景壳体直接形变并平滑回到重叠页，且移除外层 `.zIndex(8f)` 确保位于 `MiuixPopupHost()` 之下；修复 `ScheduleAppUi` 监听真实 `state.courses/periods/config`（而非冻结的 `visualState`）同步编辑与删除。
  - 四拍拖动重叠收入动效（[WeekEditOverlayController.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt)、[WeekEditOverlayHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayHost.kt)）：阶段 1 先对齐落至前景卡上方，阶段 2 前半（`<= 0.42f`）保持在顶层往下运动同时缩小至 `0.80` 并渐隐至 `0.36`，到达底部极限后切换 `behindFront` 飞入下层归位，卡片就位后（`0.74f..1.0f`）再触发前景卡挤压与回弹。
  - 验证：`ScheduleOverlapMotionTest`（7 项全部通过，含新增 `overlapExpandedCardCornerRadiusStaysCompactAndRespectsCornerSetting`）、`WeekEditMotionTest`（16 项全部通过，含更新后四拍验证的 `tuckUnderLandingDipsDownwardShrinksBehindFrontCardAndTriggersInhaleRecoil`）、`assembleGithubRelease`（单 worker、无跳过）与 `git diff --check` 全部通过；签名 APK [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（9,011,631 字节，SHA-256 `0FB23DCE…`）已生成。22:03 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 `Success`；设备 `base.apk` SHA-256（`0FB23DCE…`）回读一致，版本 `2.0.3` / `39`，`lastUpdateTime=2026-11-25 22:03:47`，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动，尚未提交 Git，真机交互视觉待实机验收。
- **2026-11-25 补续：移除重叠页共享元素动画、改为居中缩放淡入淡出，并放大拖动重叠下移幅度和回弹**：
  - 移除重叠页全部共享元素动画（[ScheduleOverlapPreview.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt)、[ScheduleAppUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt)）：删除 `CourseOverlapOverlay` 中的 `SharedTransitionLayout`、`AnimatedContent`、`sharedBounds`、`OverlayClip`、`skipToLookaheadSize` 及 `ExpandedOverlapCard` 的 `sharedScope`，将 `openSharedEditor` / `closeSharedEditor` 更名为 `openEditor` / `closeEditor`；在 `CourseOverlapOverlay` 内部使用 `Animatable(0f)`（`editorReveal`）+ `retainedEditorEntry` 驱动居中缩放淡入/淡出（打开 `scale 0.90 -> 1.0`、退回 `200ms` 退出内容保持挂载，背景卡台平滑缩退 `1.0 -> 0.94` 并保持横滚位置），点击、保存、删除及返回键均直接平滑退回重叠页。
  - 放大拖动重叠下移收入动画（[WeekEditOverlayHost.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayHost.kt)、[WeekEditOverlayController.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt)）：`dipMaxPx` 从 `0.38 × heightPx`（`42..76.dp`）放大至 `0.78 × heightPx`（`80..148.dp`），`tuckTransform` 启用期间统一使用 `TransformOrigin.Center` 防止抓顶边缘缩放抵消下移；阶段 1 `130ms` 平落上方，阶段 2 延时至 `600ms`——前段（`<= 0.45f`）在顶层下移至底部极限并缩至 `0.78`、渐隐至 `0.30`，随后切换 `behindFront` 飞入下层归位（`0.45f..0.78f`），就位后（`0.74f..1.0f`）前景上方卡压缩（`0.95`）并弹性回弹（`1.06 -> 1.0`）。
  - 验证：`ScheduleOverlapMotionTest`（7 项全部通过）、`WeekEditMotionTest`（16 项全部通过，含更新后四拍断言的 `tuckUnderLandingDipsDownwardShrinksBehindFrontCardAndTriggersInhaleRecoil`）、`assembleGithubRelease`（单 worker、无跳过）与 `git diff --check` 全部通过；签名 APK [app-github-release.apk](app/build/outputs/apk/github/release/app-github-release.apk)（8,995,247 字节，SHA-256 `190C1868…`）已生成。23:36 经 Android SDK ADB 37.0.1（`5038` USB 通道，服务端 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37）并返回 `Success`；设备 `base.apk` SHA-256（`190C1868…`）回读一致，版本 `2.0.3` / `39`，`lastUpdateTime=2026-11-25 23:36:14`，`firstInstallTime`（`2026-08-16 01:20:27`）保留，未主动启动，尚未提交 Git，真机交互视觉待实机验收。

## 2026-11-23：以 2.0.3 为基线的工作目录瘦身

- 用户明确后续从当前 2.0.3 继续开发，授权删除不再需要的内容，包括废弃截图、日志和视频；保留展示开发历程的素材。当前主工作树 HEAD 为发布提交 `83823fd025200e2b8753fd1c7738d79e5f7dc2d9`，`main` 已包含该提交。
- 删除父目录两份失效旧 Git 对象库、APatch 旧实验、ColorOS 逆向样本、宣传视频及关联旧安装包、旧 Gradle 缓存、可重建构建产物、模拟器快照与临时缓存、旧诊断材料和零散调试截图／日志。共删除 45 个目录和 27 个零散文件，无失败项；D 盘可用空间由 21.55 GiB 增至 39.24 GiB，编译复验后为 39.13 GiB。
- 完整保留 `D:\个人资料\图片\SleepDown开发历程`（321 个文件，324.6 MiB）及其原始截图来源。主仓库历史、14 个 stash、6 个 worktree、ColorOS/Miuix 未提交源码、签名与私有后端配置、Go 工具链、Android 8 测试 AVD、SDK 系统镜像和 Pixel 10 Pro 用户数据均未删除。
- 清理后 `compileGithubReleaseKotlin` 从全新构建产物状态执行通过，50 个任务成功，耗时 5 分 19 秒。仅保留本次重新生成的当前构建产物；未重新打包或安装。

## 2026-11-21 续：签名口令告警排查

- 用户要求查看手机上的 GitGuardian「密钥库密码」邮件截图。GitHub 仓库的常规密钥告警和单独的密码告警均返回零条。邮件截图未显示 GitGuardian 匹配的提交或文件行。
- 对照 `v2.0.2`、`v2.0.3` 和公开 refs 的签名相关历史。主包及组件均通过本地 Gradle 属性或环境变量读取正式签名口令。本轮的签名配置没有写入口令，公开历史中的字面命中为早期 Android 调试密钥库默认值，未找到签名密钥库文件。GitGuardian 的具体匹配项待原始 GitHub 来源链接确认。

## 2026-11-21 续：2.0.3 GitHub 与 Gitee 正式发布

- 用户确认发布刚验收的 2.0.3。发布 PR [#111](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/111) 的 72 个变更文件与本地一致，架构、Release Kotlin 编译、Android 定向回归及无签名 Debug 打包全部通过。发布构建提交为 `83823fd025200e2b8753fd1c7738d79e5f7dc2d9`，已通过合并提交 `348ddbf382e35f4986cefef87fe86b3acefbd0ba` 纳入 main，源码树相同。GitHub 和 Gitee 的 main 及 `v2.0.3` 标签回读一致。
- 从发布提交重新签名构建，APK 内的源码记录更新为该构建提交。除源码记录外，每个 ZIP 条目的 SHA-256 与 PLJ110 实机验收包一致。主包为 2.0.3 / 39，10,039,206 字节，SHA-256 `b4f1289bef6ba9e8f2b254e72235f884196dfdacb49a77c997e2e9f501edb4eb`。课程组件沿用 6.0.19 / 259，3,577,334 字节，SHA-256 `5f5b4c4716c2218ce5277fe336b221cd6f85b85d04dc8ee9f72ecbb8d78ac593`。
- [GitHub 正式版](https://github.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.0.3)（453550635）与 [Gitee 正式版](https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.0.3)（1342444）均已公开。两端主包与课程组件的公开下载回读通过。GitHub latest 和应用实际使用的 Gitee 发布列表均已收录 2.0.3。前一版西建大 #109 已关闭，两端应用仓库没有待处理的相关开放 PR。

## 2026-11-21 续：核对卡片字段对齐

- 课表更新核对卡片的两列字段从各自左边缘开始排，图标在同列对齐。超出列宽的文字在本行自动滚动，图标固定在原位。
- 字段行距增至 8dp，卡片间距增至 10dp，卡片圆角增至 20dp，并增加内边距。标题仍按实际行数撑开。
- 核对页对齐的 6 项定向测试通过。调整间距和圆角后，`compileGithubReleaseKotlin` 通过。
- 最新核对卡片版通过 `assembleGithubRelease`。签名 APK 仍为 2.0.3 / 39，10,039,206 字节，SHA-256 为 `c33b485353fd4cb7d27ab5b5272ff3aacf516178ca8f463b998e938e2bcbe1f5`。16:02 通过 Android SDK ADB 37.0.1 的 5038 服务和无线 TLS 通道覆盖安装至 PLJ110（Android 17 / API 37，`3B15AE023YL00000`）。设备 APK 哈希一致，首次安装时间保留。

## 2026-11-21 续：2.0.3 日志与本机安装

- 按用户定稿收录「课表自动刷新」和「兼容性与教务体验」两条说明。仓库与应用内的 2.0.3 日志逐字节一致，历史仍收录 2.0.2、2.0.1 和 2.0。
- 主应用升级为 2.0.3 / 39。`assembleGithubRelease` 通过，完成 R8、资源压缩、lintVital 与签名校验。APK 为 10,039,206 字节，SHA-256 为 `6a409027712ebd1c882bc11cf470b61f1f49b1226d3f67eb0a268dfcb0e45a9e`。安装前校验 APK 内四版日志与仓库文件一致。
- 00:12 通过 Android SDK ADB 37.0.1 的 5038 服务和无线 TLS 通道覆盖安装 PLJ110（Android 17 / API 37，`3B15AE023YL00000`）。手机回读版本 2.0.3 / 39，APK 哈希一致，首次安装时间保留。
- 历史日志的定向界面测试通过，新版日志可见，旧版日志仍可逐项展开。

## 2026-11-20 续：课表更新核对卡片

- 缩小卡片间距和卡内纵向留白。原信息与更新后的信息各自使用等宽的两列，字段和图标在各列居中。长字段在列内横向滑动，整张 Sheet 可纵向滚动。原信息仍位于更新后的信息上方，两段以细线分开。
- 移除标题行的最低高度，标题区随标题实际行数增高，单行标题下方紧接课程信息。
- 有钟点信息时节次在时间字段集中显示，安排字段只显示星期。部分节次缺少钟点时，保留节次编号与已有钟点的对应关系。
- 「课表更新」的刷新结果说明移到主按钮下方。选校页的本机适配移除三点管理入口，点击条目直接打开教务页面，同 ID 的 AI 仓库版本发布后接管条目。
- `compileGithubReleaseKotlin` 通过。核对页与双仓库接管共 13 项定向测试通过，覆盖标题间距、两列对齐、横向滑动、节次去重和同 ID 接管。

## 2026-11-20 续：Android Studio 目录清理与核对批量选择

- 递归盘点 `D:\Android studio`，清理已验证重复的工具解包目录和安装包、旧 Gradle 生成缓存、IDE 日志、临时构建与验收产物。注销两个干净的旧动效工作树并保留其分支。共清出 4.64 GiB，目录由 48.01 GiB 降至 43.37 GiB。核对清理前后的现有签名 APK 哈希一致。
- 父目录的两份旧 Git 对象库含现用仓库没有的对象，保留至确认历史可恢复。模拟器快照、源码改动、原始材料和构建工具链均保留。空 JVM 临时目录 `tmp/hsperfdata_23085` 因 Windows 权限保留。
- 核对课表更新时，连续节次合并显示首节开始至末节结束，断开的节次单独显示。新增、移除、变更标记使用课程标题旁的胶囊。勾选后复用课表管理的底部 COUI 悬浮操作栏，唯一操作在「全选」和「全不选」间切换。选择范围包含学期变更，清空后操作栏退出。
- `compileGithubReleaseKotlin` 通过。自动刷新核对和 AI 助理计划共 24 项定向测试通过，其中核对页覆盖连续与断开的节次、全选和全不选，以及取消和确认。
- 核对批量选择版通过 `assembleGithubRelease`，包括 R8、资源压缩、lintVital 与签名校验。APK 为 2.0.2 / 38，10,038,758 字节，SHA-256 `2324a21a1b927c45d96503dc043b5127bdd27e9a78c15b50e6514625c675bf25`。23:11 通过 Android SDK ADB 37.0.1 的 5038 服务和无线 TLS 通道覆盖安装 PLJ110（Android 17 / API 37，`3B15AE023YL00000`）。设备 APK 哈希与本机包一致，首次安装时间保留。

## 2026-11-20 续：自动刷新差异核对 Sheet

- 根据 PLJ110 截图，旧选择弹窗在存在四项差异时挤掉了完整差异区。最终按用户指定，替换为流体云「教程与诊断」同款的全高 COUI Sheet。面板延伸至手势导航条背后，滚动列表末尾消费一次底部安全区。顶部为「取消」和「确认」。自动刷新入口已有差异时显示「刷新课表」。
- 首行采用 COUI 设置组的信息排版。变更卡片沿用 AI 助理的表面与课程管理字段图标。原信息在上，更新后的信息在下，以一条细线、字色和字重区分；同组的图标与内容自然换行。移除仅标记并显示原信息。复选框靠右对齐卡片顶部，确认后采用选中的变更，取消保留待核对记录。
- 后台检查有待核对的变更时，在可操作的首页自动打开同一张 Sheet。首页与刷新页共享取消状态，同一条待核对记录可从「刷新课表」主动重开。
- 后续清理移除了 8 个旧 Git 工作树与 5 个可重建克隆，以及重复 Go 环境、依赖缓存、脱离旧测试包的 mapping、临时浏览器配置和解包／逐帧产物。旧分支 refs 保留，发现的独有交接草稿、局部补丁与用户提供的 Nexio 对照包集中于 `tmp/retained-local-changes`。保留有未提交修改的 ColorOS 工作树、带本地独有提交的适配仓、Android 8 AVD 和唯一可用的 Go 1.27.3 工具链。
- 全高版首个签名候选已通过 `assembleGithubRelease`，17:47 通过 Android SDK ADB 37.0.1 的 5038 USB 通道覆盖安装 PLJ110（Android 17 / API 37）。设备 APK SHA-256 `27b996596fe1b58aae846c26ecbc008d3e474b3277bebeb8d95f70d967045814` 回读一致，保留首次安装时间。随后按反馈继续精简卡片。
- 精简卡片版于 18:04 通过 `assembleGithubRelease`（含 R8、资源压缩、lintVital 和正式签名），APK 为 2.0.2 / 38，10,038,758 字节，SHA-256 `386274c3b1219db98f803b5c45ebbb29d7c1ca92b437b2068e4ea5bd9203c554`。清理前后项目约 9.53 → 4.2 GiB，`tmp` 由 6.23 → 1.22 GiB。
- 精简卡片版的自动刷新 Sheet 与 AI 助理计划共 23 项定向测试通过，覆盖原安排在上、更新在下、移除标记、取消保留待核对记录和按勾选确认。
- 用户要求改用无线调试。22:06 通过 Android SDK ADB 37.0.1 的 5038 服务与无线 TLS 通道覆盖安装同一台 PLJ110（Android 17 / API 37）。设备 SHA-256 与精简卡片签名包一致，原首次安装时间保留。未主动打开应用。
- 补充清理 896 个本地验收截图、录屏副本、日志、界面转储及性能测试生成文件，共 125,876,531 字节，移除 18 个空目录。保留原始录屏、参考素材和已有源码改动。工作树状态和签名 APK 哈希经删除前后对照一致。清理后项目约 4.12 GiB，`tmp` 约 1.11 GiB。

## 2026-11-20 续：自动刷新目标课表与本机清理

- 修复自动刷新页将首页精简状态中省略的课表列表误判为课表删除的问题。「课表更新」新增「将自动刷新应用于」Popup，直接观察数据库的课表列表。原 ID 确实找不到时提示重新选择，确定目标后沿用同一 WebView Profile、教务选项和刷新频率。若连接本身需要登录或验证，继续显示对应处理入口。
- 目标变更和刷新、核对共用同一把锁。切换后清除原目标的待核对记录和最近检查结果，旧浏览窗口的结果会被拒绝。新目标仍沿用先核对后保存的流程。
- 删除专用 Android 9 AVD 及其 API 28 镜像，清理已核对的 32 份历史 APK 和重复测试包，同时清理过期生成文件。保留 Android 8 和 Pixel AVD、当前公开主包和组件包、单独记录的首页性能基线与验收素材。旧系统兼容候选已通过 SDK ADB 37.0.1 的 5038 USB 通道覆盖安装至 PLJ110（Android 17 / API 37，`3B15AE023YL00000`），设备 APK 与兼容修复候选的 SHA-256 一致。
- 最终目标选单版通过 `assembleGithubRelease`（含 R8、资源压缩和 lintVital）。签名 APK 为 2.0.2 / 38，10,022,374 字节，SHA-256 为 `c3b339fc0d40d42420b0b71f5309b17f045713c362339331e7e84aeec26ae1a2`。17:06 通过同一 SDK ADB 5038 USB 通道二次覆盖安装，设备 APK 哈希一致，首次安装时间保留。按默认安装流程未主动启动应用。
- 9 组 34 项定向测试通过，覆盖首页精简状态与真实课表列表的区别、改绑后的会话保留与待验证状态、课表差异核对。实机仅核验安装，未使用学校账号重新取课。

## 2026-11-19 续：2.0 系列旧系统启动闪退

- 任务范围为 2.0 系列的旧 Android 兼容性。在专用 Android 9 模拟器 `SleepDown_Android9_Test`（API 28，`emulator-5560`，SDK ADB 5037）复现官方 2.0 和 2.0.2 启动闪退。两版均在主线程加载凝光跟手光预设时抛出 `NoClassDefFoundError: android.graphics.BlendMode`。2.0 DEX 的枚举常量和字段指向 `SpotlightPreset`，根因是预设初始化早于绘制端的系统版本检查。
- 首个签名修复候选越过预设初始化后，在启动绘制时触发第二条 `NoClassDefFoundError: android.graphics.RuntimeShader`。按候选的精确 R8 mapping 定位到 `InteractiveHighlight.drawHighlightLayer`。原代码在判断系统版本前读取了带平台类型转换的惰性属性。现在旧版径向高光走基础绘制，着色器对象只在 API 33 及以上的绘制分支创建和访问。
- 跟手光预设及菜单样式改用 Compose 混合模式，只有启用平台绘制时才设置原生 Paint。旧系统进入受支持的基础控件路径。修复周课表时间轴的 `Duration.toSeconds()` 和多课表入口的 `View.transformMatrixToGlobal()` 版本依赖，补齐材质及通知 API 入口的版本边界。
- 兼容扫描后为 Android 8.x 补齐凝光顶栏、滚轮和弹层字体回退，并补齐 API 29/31/33/34 的材质入口约束。最终应用模块 `NewApi/InlinedApi` 扫描无问题。凝光模块仍将 `CouiFloatingMaterial` 受 API 29 约束的同一个默认混合模式报告两次。Android 8.0 镜像已安装，测试模拟器因数据盘空间不足未能启动。
- 常规签名 `assembleGithubRelease` 与 23 项定向测试通过，含 Android 9 跟手光预设加载、坐标换算、时间轴及凝光材质。签名候选 SHA-256 为 `a4347d8a0f7ae3adfe6b4a5e0b5e5b289bbea8d6cb10a67513a172e61eee4d78`。Android 9 模拟器从已发布 2.0.2 覆盖后通过冷启动、首页切周、多课表管理和课表详细设置，最终包复测未新增应用崩溃。构建包含上一轮未发布的自动刷新改动，未覆盖安装物理手机或发布。

## 2026-11-19 续：重构课表自动刷新

- 开发分支 `codex/edu-auto-refresh-redesign` 从 `origin/main` 的 `a28ff559` 派生。普通教务导入继续走原有预览入口。自动刷新选定现有课表后，为该绑定创建独立 WebView Profile，在可见页登录，再用同一 Profile 的新 WebView 验证取课。
- 绑定记录保存课表 ID、教务入口、脚本指纹和用户选定的教务选项。升级后旧绑定保留学校、课表、头像和刷新偏好，需要重新连接一次。WebView 缺少多 Profile 支持或脚本需要可见页时，可手动取课核对。
- 手动和定时检查共用差异核对。定时检查可继续检查更新的教务数据，用户确认前课程和学期信息不会写入 Room。登录过期、教务选项变化、脚本更新或目标课表删除时，界面显示恢复入口。网络错误仅做有限重试。
- 最终 GitHub Release Kotlin 编译和 31 项定向测试通过，拾光脚本运行及 POST 桥回归通过。Android 16 模拟器 `emulator-5554` 通过 SDK ADB 的 5037 服务执行带合成教务页面的测试。已验证前台关闭后后台能凭同一 Profile 内带路径限制的 HttpOnly Cookie 取回课程，另一条绑定返回需要登录。设备测试用临时 Gradle 脚本跳过已有 `ScheduleRepositoryDataBoundaryTest.kt` 的过时助理引用。真实学校账号与跨天调度待验证，当前没有发布或覆盖安装用户手机。

## 2026-11-19 续：西建大适配审查与 AI 仓发布

- 核对 SleepDown PR #109 的 head `b83a57b` 和作者 `pu-007`。拾光 `pending` 已有 `XAUAT_01`（原维护者 `Alph4rc`），脚本基线与该 PR 所修的原实现一致。用户确认转交后已创建 [拾光 PR #938](https://github.com/ShiGuangSchedule/shiguang_warehouse/pull/938)，目标 `pending`，head `976c865`，仅改 `resources/XAUAT/xauat.js`，等待上游审查。
- 两份候选保留 #109 的周次、周日首日、学校作息及跨周教室教师修复，补齐节次连续和 60 周上限校验，并按实际开课时间排序。原 PR 的脱敏课表回归和新增边界用例通过，拾光 Schema 与两个仓库的索引构建通过。本轮未另行登录学校实测。
- 共用 AI 仓库 `HaoZai000/edu-ai-dock` 已发布 `2fe4f4a`，本科适配 ID 为 `XAUAT_AI_01`，维护者 `pu-007`，源码带原适配署名和 MIT 许可。GitHub 主仓与 Gitee 镜像的公开索引均已收录，GitHub 脚本 SHA 与本地校验版一致。SleepDown PR #109 仍开放。

## 2026-11-19 续：2.0.2 正式发布与旧版免费 AI 停用

- 用户确认按最后修改的 `release-notes/v2.0.2.md` 打包、正式发布到 GitHub 和 Gitee，并在新版可升级后停用旧版每日免费 AI。日志已同步到 APK 资源，按字节比对一致。主包 `com.xiaomanjun.sleepdownschedule` 为 `2.0.2` / `38`，历史日志继续保留 2.0.1。
- `assembleGithubRelease` 和 `AboutSettingsUiTest` 两项均通过，[PR #110](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/110) 的完整 GitHub 检查通过。构建提交 `a044c055` 与合并提交 `a28ff559` 的源码树相同，两端 `main` 与 `v2.0.2` 已同步。西建大 #109 仍有独立适配差异，且和退役热修文件有冲突，保留开放。
- 两端正式版和 App 使用的更新列表已回读。主 APK 的公开下载件均为 10,022,374 字节，SHA-256 `96e7b7b6e430222e0931f3703e46294491589683f04f1036a74efe8ae1cabb47`，APK v2 签名证书与上一版一致。课程组件沿用 `6.0.19` / `259`，Gitee 下载件和 GitHub 公共附件元数据均与原版 SHA-256 一致，GitHub 组件下载回读遇到连接超时。本轮未安装。
- 主 APK 双平台公开回读验证通过后，生产免费 AI 最低版本由 30 调为 38，配置修订由 261 增至 262。线上验证版本代码 30、36、37 不再收到可用配置，2.0.1 的免费对话与导入扣次均返回 `403 AI_VERSION_BLOCKED`，版本代码 38、39 仍收到可用配置，2.0.2 的两类额度可读。

## 2026-11-19 续：2.0.2 致谢与更新日志送审

- 两套关于页将 COUI 库的致谢标题统一为「凝光视效」，保留 COUI-Kit、作者、许可和项目链接，新增与 Nexio 课程表共用的 AI 教务适配仓库入口。
- 已准备 `release-notes/v2.0.2.md` 和内容一致的应用内资源，待用户审阅。`compileGithubReleaseKotlin` 与 `git diff --check` 通过。现有构建版本和当前日志入口仍为 2.0.1，本轮未打包或发布。

## 2026-11-19 续：本地适配直接进入与西南大学微查

- 本地自用适配点击整行直接进入教务浏览器。行尾「更多」继续提供编辑和删除。GitHub Release Kotlin 编译通过，本轮未覆盖安装。
- 从线上后端只读核对刚上传的西南大学脚本。记录编号 1，入口为新版办事大厅，上传时识别 18 门课，记录的 `adapter_id` 为空。校外请求办事大厅公开入口得到 HTTPS 302，未复跑登录后的真实课表。
- 以该上传脚本为基线，限制微查逐周请求并发，校验学期、周次、开课日期和作息，登录失效或数据不一致时停止导入。用户要求移除兼容路径后，拾光保留 `SWU_01`，脚本与共用 AI 仓库版本一致，只通过新版办事大厅微查取数。两份脚本的语法与模拟回归通过，拾光索引重新构建通过。
- 对照拾光仓库 Bridge 声明，两份脚本增加节次从 1 连续编号和时间段不重叠的校验。拾光适配说明明确新版办事大厅、微查课表和无需校园网或 VPN。元数据 Schema、索引构建和新增模拟场景均通过，尚未在拾光客户端用真实账号复验。
- 用户要求用 Codex 内置浏览器确认办事大厅首页登录后能否直接取课。验证停在西南大学 OAuth 授权页白屏，重试后仍未回到已登录首页，未能完成对照，适配说明仍引导打开微查课表。
- 用户最后明确只发布到共用 AI 教务仓库。`HaoZai000/edu-ai-dock` 的 `main` 已收到 `2ccad80`，GitHub Actions 已生成含 SWU 的线上索引，回读的脚本与本地验证版一致。维护者为「SleepDown课程表AI」，旧上传缺少标识，因此为 AI 仓库登记了固定的新 ID，未做旧本地记录的同 ID 迁移。
- Edge 已通过现有会话打开融合门户，用户随后停止浏览器验证，未确认首页是否能直取。拾光的 PR 文案和补丁保存在 `tmp/swu-microcheck-20261119/`，没有提交上游。

## 2026-11-19 续：额度圆环锥光贴合圆弧

- 回读 PLJ110 最新 AI 设置截图，余额 3 次的黄环右下方出现三角形外溢。曾将横向 COUI `ConicLightShader` 的矩形绘制区切向旋转后贴在圆环端部，光沿直线展开，矩形裁剪边可见。
- 核对 COUI 原横向渲染器后，圆环改为按像素到进度头的角距及径向距离采样同一个锥光着色器，再软衰减。进度头的内侧亮边收窄，保留 COUI 的透明白渐变及圆头。横向绘制继续走既有坐标和混合方式。
- `ConicGlowProgressRingTest` 在 Android 35 的原生图形回归中通过，验证 60% 圆环弧侧有光、缺口侧与外圈测试点无额外溢光。`compileGithubReleaseKotlin` 和 `git diff --check` 通过。
- 用户要求安装后，完整 `assembleGithubRelease` 通过（3m34s），APK v2 签名通过。通过 SDK ADB 37.0.1 客户端连接现有 OPPO Connect ADB 服务（5037 USB），覆盖安装到 PLJ110（`3B15AE023YL00000`，Android 17 / API 37），返回 Success。设备 APK 哈希与本机 `281D57DA3D8C25F6544C95462C1BB2C77DA0292FEFBB54364281BA6FD03656B6` 一致，确认版本 2.0.1 / 37。保留应用数据，未主动启动，真机视觉待复验。

## 2026-11-19 续：教务脚本保存与仓库接管、额度圆环

- 用户要求手动「保存并上传」使用 COUI Kit 单输入弹窗，预填 AI 核实的学校全称，只展示名称及提交说明。用户随后明确在创建或覆盖课表成功后自动保存并上传相应的已验证脚本，缺少可靠校名时自动使用教务域名。
- 本机适配维护者为「SleepDown课程表AI」。上传沿用现网脚本接口，审核备注携带维护者及稳定的 `SLEEPDOWN_AI_<uuid>`。发布到共用 `edu-ai-dock` 时复用该值作为 `adapter_id`。同步到唯一同 ID 条目后使用仓库版，已有自动刷新入口可按原绑定解析；本机副本供仓库脚本获取失败时回退。已验证的同轮脚本共用提交状态，避免手动和自动路径并发重复上传。
- 回读了 PLJ110 的 AI 设置截图。剩余 3 次的导入额度圆环高光集中于弧端，调整为更宽、更亮的渐变尾迹，并加强 COUI 光效。满额圆环仍为纯色。
- 用户要求导入流式更新在底部跟随。列表到达底部后跟随内容增长，手动向历史内容滚动会暂停，回到实际底部后恢复。
- 6 组共 33 项 Android 回归全部通过，覆盖 COUI 名称输入、单独保存上传、上传失败重试、同 ID 仓库接管及底部跟随。完整 `assembleGithubRelease` 通过，已验 v2 签名，APK SHA-256 `12E5B4F4BC384F139CC53F3653990CA55710501F98AAF777C78AA72FB84FD265`。本次验证使用隔离测试数据。
- 用户要求安装后，使用 Android SDK ADB 37.0.1 客户端通过现有 OPPO Connect 服务（5037 USB）覆盖安装至 PLJ110（`3B15AE023YL00000`，Android 17 / API 37）。安装返回 Success，设备 `base.apk` 哈希一致，核对版本 2.0.1 / 37。应用数据保留，未主动启动，圆环显示与正式上传待实机验收。

## 2026-11-19 续：重构 AI 教务导入主流程

- 用户要求按 Nexio 重构导入主流程，保留共享 Harness、缓存命中和 compact。仍基于本地 `codex/free-ai-nexio-2.0.1`，参考 Nexio `24632cb8`。查看了 PLJ110 最新截图，记录显示模型在完整脚本与最小 Bridge 探测之间反复执行。
- 网页分析使用独立提示词和单一 `RUN_SCRIPT`。用已登录文档内的试跑 Bridge 收集数据，保留拾光本地校验、原始作息和组合作息；读取页面合并为一次 WebView 取数，试跑最多四个版本。原适配流程保留原生交互，桥接口在 WebView 首次加载前注册，实际执行才安装 JS 门面并使用执行令牌。
- 创建或覆盖课表成功后，首页对与预览绑定的生成脚本发出确认。用户确认后由客户端后台上传，并显示接收结果。移除本机 AI 脚本记录页，保留已有本机记录和自用适配，给共用仓库的适配加「AI 生成」标记，保留仓库源 Popup。导入流式更新不再主动滚动列表。
- 后端 Go 定向集成测试通过，覆盖上传写入、编号回执、管理端读取和合法转义体积。通过阿里云只读核对确认生产存在脚本表，查询时为 0 条，线上上传入口对无效请求返回 HTTP 400。生产未做有效载荷写入测试，未部署后端。
- Android 11 组定向测试共 73 项全部通过。合成本机 HTTP 夹具验证同一脚本经正式适配和 AI 试跑均读到 2 门课、4 节作息和 18 周。拾光执行及 DevTools 的 6 项 Node 检查通过。完整 `assembleGithubRelease` 通过，APK 版本 2.0.1 / 37，大小 10,037,890 字节，SHA-256 `BC9153688856841A1317EA401126CCC97806177FE90EBEB66FC5CB6180AD99E3`，已验证 v2 签名。
- 用户要求安装后，项目 SDK 的 5038 通道没有设备或 mDNS 端点。使用 SDK ADB 37.0.1 客户端通过现有 OPPO Connect ADB 服务（5037 USB）覆盖安装至 PLJ110（`3B15AE023YL00000`，Android 17 / API 37），安装返回 Success，设备 `base.apk` 哈希与本机一致，版本 2.0.1 / 37。保留应用数据，未主动启动。真实学校导入及成功上传待实机验收。

## 2026-11-19 续：教务 AI 主流程、上传确认与今日助理上下文

- 延续 `codex/free-ai-nexio-2.0.1` 的本地未提交改动。Nexio 对照基线为 `24632cb825e24e0ac47bfda80a8f4bb175342dd4`，主工具和分析终止条件按该版本对照。
- 教务分析与今日助理共用 `AgentHarness` 的执行、取消和工具结算，并共用 `AgentContextPolicy`。今日助理加载当前课表和当天所有已完成问答，保留文字原文长度。教务改用五个直接工具，首屏请求按 WebView 隔离并只提供当前同源记录。受控刷新允许重新绑定同一文档。验证脚本成功后将已校验草稿直接送入预览，跳过额外模型回合。保留服务端用量统计、缓存命中与工具记录压缩。
- 导入验证脚本对应的课表时，可查看源码并选择「上传并导入」或「仅导入」。选校页仓库源改为 Popup，脚本记录使用独立二级页。导入对话手动滚动后停止跟随。额度环从首次消耗开始使用收敛的 COUI 追光。
- 私有后端上传及后台回读集成测试通过，额外覆盖 JSON 转义体积超过旧请求上限但解码后合法的脚本。真实线上 POST 收到无效 JSON 后返回 `400 INVALID_REQUEST`，没有写入测试记录。后端本地调整尚未部署。
- Android 九组定向单测共 78 项全部通过，`compileGithubReleaseKotlin` 通过，单 worker 同轮构建 5m08s。`git diff --check` 通过。独立脚本记录器夹具验证首屏记录、同源过滤、认证请求跳过和脱敏。
- 用户随后要求安装。完整签名 `assembleGithubRelease` 通过（单 worker，2m34s，含 R8、资源压缩和 lintVital）。`app/build/outputs/apk/github/release/app-github-release.apk` 为 10,037,890 字节，SHA-256 `D00A06408D6C58715324C5D4F80EF7E51C33D956E8D83F4AEF1EDD12A749E005`。使用 Android SDK 的 ADB 5038 USB 通道覆盖安装至 PLJ110（Android 17），安装后 APK 哈希一致，版本 2.0.1 / 37，应用数据保留。未主动启动，界面和真实教务流程待验收。

## 2026-11-18 续：手动教务导入与自动刷新隔离 WebView 会话

- 当前分支 `codex/free-ai-nexio-2.0.1`，基于 `77782ad9`，沿用已有未提交改动。本次用户要求通用认证修复，并授权在 PLJ110 上并排安装验证包、覆盖安装正式签名修复包。
- PLJ110（Android 17，Google WebView 157.0.8103.38）实测：SleepDown 手机版和电脑版从官网进入同一办事大厅，均停在 CAS 的 OAuth 回调。日志显示跳转与登录 POST 由 WebView 原生完成，未走兼容转发，失败会话中出现同名 Cookie。用户在同机 Nexio 和 Edge 走同一大厅入口正常；独立包名的空白 WebView 也经相同回调返回大厅。证据把问题收窄到 SleepDown 已有浏览会话，无法追溯首次污染来自历史网址恢复还是自动刷新之前的会话写入。未观察到复现期间自动刷新 Worker 正在执行的日志。
- 普通教务导入和 AI 教务导入启用独立持久 WebView profile（提供方支持 `MULTI_PROFILE` 时），弹窗、资源兼容转发、拾光请求和下载沿用当前 WebView 的 CookieManager。自动刷新绑定与恢复仍走原 profile。网址历史继续读取已有记录，仅保存网址并由 WebView 管理登录态，不再回填缺少 Domain/Path 等属性的旧 Cookie。升级后首次手动导入需重新登录。旧提供方沿用默认 profile。
- 临时包 `com.xiaomanjun.sleepdownschedule.educheck` 的验证文件在忽略目录 `tmp/edu-session-probe/`。已更新 WebView 容器避让系统栏，并由用户确认验证包登入大厅。既有授权只涉及本次手机验收，未授权发布。
- 正式签名修复包 `assembleGithubRelease` 通过（单 worker，6m43s，含 R8、资源压缩及 lintVital），产物 `app/build/outputs/apk/github/release/app-github-release.apk`，10,037,890 字节，SHA-256 `32771A67A0CAEDF9440610B083DA37846503A26832337D8037E477930CBEA77E`。SDK ADB 5038 USB 通道覆盖安装到 PLJ110 成功，设备端 APK 哈希一致，仍为 2.0.1 / 37。
- 修复版在同机同入口复测通过。原先成对出现的 CAS、身份认证会话 Cookie 在新会话中各只有一份，CAS 回调后进入办事大厅主页，用户确认“修好了”。实机核对覆盖 AI 教务导入的登录到大厅，未运行自动刷新任务或保存课程。
- `testGithubDebugUnitTest` 单 worker 通过（3m54s）。拦截器、资源策略、WebView 设置、URL、自动刷新入口和下载合计 31 项，0 失败、0 跳过。`git diff --check` 通过。

## 2026-11-18 早期调查：教务“未认证授权的服务”

设备日志与页面显示错误发生在统一认证的 `callbackAuthorize`。早期根据票据中的 service 推测新版大厅 OAuth 配置有误。上方空白 WebView 的同路径成功对照推翻了该判断。HTTP 412 只对应受浏览器原生处理的站点挑战。

Nexio 的西南大学**适配器**入口来自拾光仓库，`import_url = https://i.swu.edu.cn/`（旧办事大厅），脚本引导进入 `jw.swu.edu.cn` 教务系统；其 AI 导入还会预填上次 URL 并在打开前匹配本地适配器，因此实际进入的地址可能不是 `swu.edu.cn` 首页。本轮 SleepDown 是从 `swu.edu.cn` 首页点击了新的 `ywtb` 办事大厅，走的是另一条未注册的 OAuth 链路。若 Nexio 的 AI 导入确实从同一 `ywtb` 入口进入仍正常，需要对比两边实际 URL、Cookie 与请求头后再下结论。直接访问 `https://jw.swu.edu.cn/sso/zllogin` 时 CAS service 为 `https://jw.swu.edu.cn/sso/zllogin`，登录页正常（curl 已验证 302 与登录页）。

进一步核对 SleepDown 日志：`cas/login?[service,originalRequestUrl]` 到 `callbackAuthorize?[ticket]` 仅约 88 ms，期间没有任何登录输入，说明走的是已有 `CASTGC` 的静默 SSO；Nexio/Edge 若为交互式登录，门户可能下发不同的 service。优先验证在 SleepDown 打开 `https://uaaap.swu.edu.cn/cas/logout` 清除 CAS 会话后重新登录 `ywtb`，再比较 `callbackAuthorize` ticket 尾段 service。

用户实测退出 CAS 后重新登录仍报错，静默 SSO/旧会话假设已排除。下一个可验证差异是 UA/视口：Nexio 的 `WebViewScreen` 在 `screenWidthDp >= 600`（横屏、平板、分屏、折叠屏）会默认 `isDesktopMode=true`，而 SleepDown 本次日志明确 `desktop=false`、`uaWv=true`。需要在 SleepDown 先切“电脑版”再重走 `swu.edu.cn -> 办事大厅`；若仍失败，再对比两边的 UA、`X-Requested-With`、`Sec-CH-UA` 与 `ywtb` Cookie。

按用户要求未加入任何按学校写死的回退补丁；仅保留通用诊断日志（主框架 UA/Referer/Sec-Fetch、子资源 XRW、412 响应头、`REQUESTED_WITH_HEADER_ALLOW_LIST` 能力检测）。`assembleGithubRelease` 通过；设备构建期间断开，安装未执行。

## 2026-11-18 教务导入 / AI 教务导入全链路对照 Nexio 排查与通用认证修复

按用户要求对照 Nexio（`tmp/nexio-ref`）逐层排查教务导入与 AI 教务导入全链路，修复进入部分教务系统时出现的“未经授权的服务 / 未经授权的访问”及 AI 导入首屏抓包/SPA 入口遗漏，并彻底移除导入链路中的单校特化逻辑（含 SWU 相关注释/用例与 `ShiguangScriptHotfixes` 单校脚本覆写）。

- **全链路与 Nexio 对照结论及根因**：
  1. **OkHttp / `redirectStub` 误接管主框架导航与协议判定过窄**：当设备 WebView 已通过 `REQUESTED_WITH_HEADER_ALLOW_LIST` 原生剥离 `X-Requested-With` 时，`WebCompatDelegate.onHttpError`/`onConsoleMessage` 仍因静态资源 4xx/5xx 或缺脚本报错触发 `recoverResources()` -> `webView.reload()` 并启用 `EduWebResourcePolicy`，将主框架 GET 与跳转交给默认证书信任、无 `onReceivedSslError` 放行的 `OkHttpClient` 和 `200` JS 跳转桩页；且旧 `eduWebIsTransientAuthUrl` 仅覆盖少数路径，遗漏 `/lyuapServer/`、`/cas/?service=`、`/tpass/`、`/esc-sso/`、`/ucas-sso/`、`/passport/.../auth`、WebVPN/aTrust 登录路径、`/#/authserver/login` 等 hash 路由及 `service=`/`redirect_uri=`/OAuth `/callback?code=`，导致认证页被重载或 302 桩页替换后丢失 Referer/异步 Cookie 时序，引起 CAS/IDS 报“未经授权的服务 / 未经授权的访问”。
  2. **登录历史保存与 Cookie 覆盖**：`EduLoginHistoryStore` 原先将部分未识别的 SSO 页与 HTTP 200 报错页（如 CAS“未经授权的服务”）写入历史；点选历史时 `restoreCookies` 不分青红皂白以异步 `setCookie(..., Path=/; Secure)` 覆盖并把父域名 Cookie 降级为 host-only，破坏活跃会话。
  3. **地址规范化误杀 `host:port` 与本地保存丢失 SPA `#/` 路由**：[EduWebSecurity.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduWebSecurity.kt) `ExplicitUriScheme` 允许 `.`，把无协议头的 `host:port`（如 `jw.example.edu:8080/jsxsd`）误判为自定义 scheme 返回空串；[AiEduScriptSaving.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduScriptSaving.kt) `cleanLocalEduLoginUrl` 会丢弃 `#/...` SPA 路由。
  4. **AI 教务导入未在 `document-start` 注册网络记录器**：[EduImportBrowserUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt) 声明了 `netRecorderHandlers` 却未调用 `WebViewCompat.addDocumentStartJavaScript`，导致 AI 教务导入首屏 `fetch`/`XHR`/表单请求捕获为空，与 `EduImportEvidence` 提示不符且容易迫使模型调用 `RELOAD_PAGE` 破坏认证状态。
  5. **单校特化清理**：移除教务导入中的单校脚本热修复机制（[ShiguangScriptHotfixes.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/shiguang/ShiguangScriptHotfixes.kt)、`shiguang_script_hotfixes.json`、`ShiguangScriptHotfixesTest.kt` 及 [EduImport.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImport.kt) 调用）以及拦截器/兼容代理/单测中的单校域名示例，全部规则保持纯协议级通用。
- **核心修改**：
  - [EduWebSecurity.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduWebSecurity.kt)：`normalizeEduUrl` 区分合法 `host:port`（含域名/IPv4/`localhost`/方括号 IPv6）与非 HTTP(S) 协议头（仍拦截 `javascript:`/`file:`/`tel:`/`intent:` 等）；`configureEduImportSecurity()` 返回是否已成功启用原生 `REQUESTED_WITH_HEADER_ALLOW_LIST` 剥离。
  - [WebCompatDelegate.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/WebCompatDelegate.kt)：接收 `nativeRequestedWithStripped`，当 Chromium 已原生剥离 `X-Requested-With` 时跳过 `recoverResources()`，由 Chromium 原生处理重定向、证书容错与 Cookie；并阻止 `shouldReloadEntryOnDesktopToggle` 回退至自身携带一次性凭据的入口。
  - [EduWebResourceInterceptor.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduWebResourceInterceptor.kt)：拆分协议通用的 `eduWebHasOneTimeToken` 与 `eduWebIsTransientAuthUrl`（涵盖 CAS/IDS/OAuth2/OIDC/SAML/IAM/WebVPN/aTrust 常见路径、授权域名及 SPA hash 路由）；后备拦截路径补充 `Set-Cookie` 异步落盘等待（非主线程 `CountDownLatch`）、空 `User-Agent` 保护及 `JSONObject.quote` 转义 `redirectStub`。
  - [EduLoginHistoryStore.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduLoginHistoryStore.kt)：新增 `shouldRememberPage` 拦截未授权/HTTP 错误标题页；`restoreCookies` 仅在目标地址与站点根路径均无活跃 Cookie 时才兜底回填，避免覆盖或降级现存会话 Cookie。
  - [EduImportBrowserUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt)、[AiEduScriptSaving.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduScriptSaving.kt)、[EduImport.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImport.kt)：AI 教务导入模式对齐 Nexio 于 `document-start` 注册 `EduNetRecorderJs` 与 `_sleepdownNetBridge`（普通适配在转入 AI 导入时再按需注册，保留认证期纯净环境）；渲染器异常恢复避开一次性回调 URL；`cleanLocalEduLoginUrl` 保留 `#/...` SPA 路由。
- **验证与状态**：
  - 本地未提交、未推送（未做校园网真机账号实登复验）。`testGithubDebugUnitTest` 13 组教务与 AI 导入定向单测（57 项）全部通过（0 失败 / 0 跳过）；`compileGithubReleaseKotlin` 与完整签名 `assembleGithubRelease`（含资源压缩、R8、lintVital；`app/build/outputs/apk/github/release/app-github-release.apk`，`10,037,890` 字节，SHA-256 `5A6A8097A208A3231FB727EEDA3BE9443C8C0B7F11691B6996EDCA4671066EB7`）均通过，并经 Android SDK ADB `37.0.1`（`5038` USB 通道，服务端路径 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`）覆盖安装至 `PLJ110`（`3B15AE023YL00000`，Android 17／API 37），设备 `base.apk` SHA-256 回读一致，`versionCode=37`／`2.0.1`，保留应用数据，未主动启动。`feature/schedule/autorefresh/` 为既有后台自动刷新模块（含 Manifest 声明的 `SwuUnifiedAuthActivity`），属教务导入范围之外的已发布组件，本轮保持未动。

## 2026-11-17 当前：2.0.1 免费 AI 额度限制与 Nexio 教务导入链路对齐

以昨晚发布的 `2.0.1 (37)`（`origin/main` `77782ad9`）为基线派生分支 `codex/free-ai-nexio-2.0.1`（原 `codex/couikit-dialog` 未提交工作树已备份至 git stash `wip: codex/couikit-dialog pre-2.0.1-port`），保留 `2.0.1` 已有长链路教务导入压缩、COUI 教务字母快滚及发光进度条实现。当前改动均在本地工作树，未自动提交、推送、打包安装或发布；`SleepDown-Server/` 与 `tmp/` 保持未暂存、未跟踪。

- **后端每日免费 AI 额度与极简公网流量**（`SleepDown-Server/`，不进 Git）：
  - 新增迁移 `011_ai_quota.sql` 与 `012_edu_scripts.sql`，基于 `installationId` 与 `Asia/Shanghai` 自然日分别限制每日每用户免费 AI 助手对话次数（默认 20）与 AI 导入可用次数（默认 5），支持 `-1` 不限次、`0` 暂停。
  - `GET /api/v1/bootstrap` 顺带下发 `aiQuota` 策略与当日余额（沿用 `ETag` / `304`）；客户端发起免费 AI 请求前调用 `POST /api/v1/ai/quota/consume`（携带 `actionId` 幂等去重，单轮对话多步工具调用或单次导入含最多 3 次 Repair 与线路 failover 只计 1 次；超额直接返回 `429 AI_QUOTA_EXCEEDED` 与 `X-SleepDown-Quota-*` 轻量头，阻断上游 LLM 请求），`GET /api/v1/ai/quota` 仅在设置页按需刷新。
  - 支持环境变量（`SLEEPDOWN_AI_CHAT_DAILY_LIMIT` / `SLEEPDOWN_AI_IMPORT_DAILY_LIMIT`）与管理后台「模型与 API Key → 每日额度」（`GET|PUT /admin/api/ai-quota`）实时零重启调整；新增 `POST /api/v1/edu-scripts` 与管理台查看/删除接口。
- **客户端免费 AI 额度与圆形流光环**：
  - 新增 `data/ai/FreeAiQuotaModels.kt`、`FreeAiQuotaStore.kt`、`FreeAiQuotaClient.kt`、`FreeAiQuotaGate.kt`，并在 `AiImportTaskManager.kt` 全链路（文件、多文件、文本、抓取页、修订及暂停恢复）透传 `quotaActionId`。`FreeAiQuotaClient` 额外通过应用签名作用域 `Settings.Secure.ANDROID_ID` 的单向 SHA-256 推导固定 UUID 作为每日免费 AI 额度标识（仅当系统返回值无效时回退 `installationId`），防止清除数据或卸载重装绕过每日额度，并同步更新 [LegalAndDonationUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/LegalAndDonationUi.kt) 隐私说明；`InstallationAnalytics` 仍保留随机安装标识。用户自备 Key 与 ChatGPT OAuth 零调用。
  - AI 导入扣次逻辑：发起前由 `FreeAiQuotaGate.ensureAvailableIfManagedFree` 做只读预检（0 余量拦截但不扣次）；AI 教务导入仅在 `AiEduWorkspace` 完成一次脚本生成并通过本地校验（`RUN_SCRIPT` 成功）或 `AiImportTaskManager.runTask` 生成并校验通过完整课表后按 `quotaActionId` 幂等扣 1 次（失败、取消或追问不扣）。
  - 在 `ConicGlowProgressBar.kt` 新增 `ConicGlowProgressRing`（`42.dp` 直径、`4.dp` 描边，满额纯绿无缝圆环不发拖尾光，消耗后自 12 点顺时针退让露出底层轨道、保留圆角端头与绿→黄→红颜色过渡，消耗后在退让端头显示较短窄 `8°..24°` × `0.5×` 描边拖尾光，并放大居中余量数字至 `15.sp`/`12.sp`）及重构 `SettingsConicQuotaRow`（左侧两行标题/摘要 + 右侧居中数字圆环）；[AiImportSettingsScreen.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt) 保留完整额度显示与刷新，移除 [DayAgentConversationDialog.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt)、[AiEduImportProgressUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt) 与首页卡片常驻余量展示（仅在耗尽或暂停时引导配置 Key）。
- **Nexio AI 教务导入对齐、双仓库源与脚本上传**：
  - 引入 `EduNetRecorderJS`（`document-start` Hook `fetch` / `XHR` / `submit` 并脱敏）与环形缓冲 `EduNetLogStore`；`AiEduWorkspace` 对齐 `NET_LOG`、`RELOAD_PAGE`、增强 `READ_PAGE`、`REQUEST`、`RUN_SCRIPT`（作息门禁、最多 6 次、沙箱 `shiguangBridge` 校验、纯文本提问兜底），保留 `AI -> ImportDraft -> 本地校验 -> Preview -> 用户确认 -> 数据库` 与 `2.0.1` 长链路压缩。
  - 新增 `AiDockWarehouseUpdater` 并扩展 `ShiguangWarehouseUpdater`、`EduImport`、`LocalEduAdapters` 与 `EduSchoolSelectionUi`，接入「拾光仓库 + `edu-ai-dock` AI 脚本库」双仓库源、Gitee/GitHub 切换及 `AiEduScriptStore` 脚本记录；确认导入且存在本轮验证通过的 AI 教务脚本时，弹出 COUI 学校名称确认框并后台静默上传至 `POST /api/v1/edu-scripts`。
- **WebView 兼容修复**：[ShiguangWebRuntime.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/shiguang/ShiguangWebRuntime.kt) 对齐 Nexio 默认关闭 `ShiguangPostInterceptScript`（`postForwardEnabled = false`），避免桌面模式下捕获阶段 `submit` 监听和 `X-WebView-Post-Id` 请求头干扰通用站点/WAF/SSO 表单加密与原生 POST 重定向；[EduWebResourceInterceptor.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduWebResourceInterceptor.kt) 在 `300..399` 跳转返回前先同步 `Set-Cookie` 并 `flush()`；[EduWebSecurity.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduWebSecurity.kt) 放开与 Nexio 一致的 `allowFileAccess`/`allowContentAccess` 并在支持 `REQUESTED_WITH_HEADER_ALLOW_LIST` 时原生剥离 `X-Requested-With`；[ShiguangPostTransport.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/shiguang/ShiguangPostTransport.kt) 转发开启时保留合法的 `X-Requested-With: XMLHttpRequest`；[WebCompatDelegate.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/WebCompatDelegate.kt) 跳过 `404` 静态资源，并通过 `shouldReloadEntryOnDesktopToggle` 仅在处于瞬时认证或移动端域名时切换电脑版退回原入口域（保留已登录教学页导航）；[EduImportBrowserUi.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt) 允许 `about`/`javascript`/`data`/`blob` 内部协议原生加载、地址栏输入/历史条目同步更新 `WebCompatDelegate` 入口、`onPageStarted` 实时刷新地址栏、过滤 HTTP 4xx/5xx 与失败页写入登录历史、单窗口承接跳转、静默瑞数 `412` 首跳并对齐 `onReceivedSslError`；[EduLoginHistoryStore.kt](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduLoginHistoryStore.kt) 在 `load()` 与 `remember()` 双端过滤 CAS/OAuth 瞬时认证 URL 并保留 Cookie 原路径作用域。
- **验证**：`SleepDown-Server` `go vet ./...` 与 `go test ./...`（Go 1.27.3，6 个测试包全通过）、`web/admin` `npm run typecheck` 通过；已通过阿里云 CLI 部署至生产（`sleepdown-platform-20261117-162621-024a98`，二进制 SHA-256 `629bbe0c831ce77119ea65dac76bea9074a1f81ed6c9ed0964994c94ab1bc326`，数据库 schema 升级至 `12`，公网 `readyz`、`bootstrap.aiQuota`、`GET /api/v1/ai/quota` 回读通过）。Android 9 组定向单测（含新增 `WebCompatDelegateTest.desktopToggleOnlyReturnsToEntryFromTransientAuthOrMobileHosts`）共 52 项全部通过（0 失败 / 0 跳过）；最新 `assembleGithubRelease`（含 R8、资源压缩、lintVital、V2 签名，10,038,160 字节，SHA-256 `01ED84DE48059C349FAA7567778FC5210C6DE809A44D8AAC67FB9D088D080AF9`）已通过 `Invoke-Adb.ps1`（`5038`，SDK ADB `37.0.1`）覆盖安装至后台 `Pixel_10_Pro` 模拟器（`emulator-5554`，复检 AI 设置圆形额度环与 `AI教务导入` 链路）及物理真机 `PLJ110`（`3B15AE023YL00000`，Android 17／API 37，设备 `base.apk` SHA-256 回读一致，`versionCode=37`／`2.0.1`，保留应用数据，未主动启动；未提交或推送 Git 远端）。

## 2026-11-14 2.0 正式发布

用户确认以 `codex/v2-onboarding-2.0` 当前成果正式发布 `v2.0`，开启 GitHub 包的 SharedViewKit 金标门控，并在发版时同步 `main`、处理上下游相关 PR。合入前 `origin/main` 为 `3792fdba`。应用版本 2.0／36，课程组件沿用 6.0.19／259。

将 1.2.7 至 2.0 仍生效的变化归并到应用内及仓库各一份 `v2.0.md`，保留用户删改与历史 Beta 独立说明。最终签名构建的 head 是 `8e5dae5d`，通过 [#105](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/105) 合入 `main` 的 `dbdfa578`，源码树与构建一致。两边 `v2.0` 标签均指向这一合并提交。本轮修订使用 `assembleGithubRelease` 开启金标构建，共 6m44s；61 项本地定向回归与发布 PR 的完整 Actions 均通过。

`caf348c8` 补齐非金标返回动画的曲线采样验证。最终修订将备份页下方换为小组件页同款分页控件。AI 教务导入允许中途补充文件，移除固定调查步数，压缩较早工具记录并保留用户要求和材料索引。README 保留既有内容，双平台仓库简介写明凝光视效。此前真机安装的是金标关闭的验收包，最终发布包已核对签名与构建门控，尚未重新在真机运行。

[GitHub 2.0](https://github.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.0)（`445310910`）和 [Gitee 2.0](https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.0)（`1309089`）为正式版。两边公开附件下载回读通过。主 APK 为 9,972,096 字节、SHA-256 `1b6a67cd442cbe79bbb16e7d3015c303b232c6f243f5b189c21c64028f55ee03`，课程组件为 3,577,334 字节、SHA-256 `5f5b4c4716c2218ce5277fe336b221cd6f85b85d04dc8ee9f72ecbb8d78ac593`。

发布 PR 已包含 #98 和 #102 的提交。#100 的短口令实现和测试已纳入发布；#101 的投光及分页交互与 #97 的壁纸底栏效果由当前 COUI 实现接替。#97 的独有 Beta2 Gitee 发布记录见[历史发布记录](2026-10-31-beta2-1.2.8-release.md)，继续保留。

## 2026-11-14 加号返回与两处旧箭头

`b2b51306` 从 `19fc63d5` 的父提交逐行恢复历史更新日志和课程管理列表卡片所用的细箭头矢量。日志沿用展开折叠的旋转，课程卡仍指向详情，独立引用 `ic_chevron_left`。

`0383df93` 将非金标加号收回接到「导入历史」圆形按钮实际使用的 285 ms 尺寸与纵向曲线。打开沿用个性化的曲线。中途按返回，从当下可见的外壳、圆角与内容交接开始缩回，以当下源按钮为终点。回归分别比较完整开合、中途返回和源图标终态。

`assembleGithubRelease` 通过（6m30s），含 R8、资源压缩和发布 lint。2.0／36 验收包关闭金标，V2 正式签名。归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-7472EAC4.apk`，SHA-256 `7472EAC457A99A210923301B25A29829558115121270EB388F98B628B45B4480`。19:53:15 经 Android SDK ADB 37.0.1、USB 5539 覆盖安装至 OPPO PLJ110（Android 17／API 37）；设备包版本及 SHA-256 回读一致。安装保留原数据，未主动打开应用。

## 2026-11-14 AI 设置标准控件与个性化同款转场

`a3b4a3ad` 修复 AI 设置首次绘制闪退。旧包的真机堆栈为“顶栏按钮需要显式 backdrop 或顶栏效果作用域”。刷新、连接测试、清除和删除改为课程同步及备份页共用的 `SettingsActionRow`。账号切换、用量用标准箭头行，登录和取消复用设置主按钮，退出复用自动刷新页的底部危险操作样式，保留原退出回调。服务商、模型和思考强度沿用二级偏好选择器，分隔线和行内距用标准设置参数。

`35601296` 让首页导入、特殊课程和反馈的非金标加号与个性化共用 `AnchoredPanelMotion`。打开 380 ms，位置用 Compose `CubicBezierEasing(0.18, 0.72, 0.18, 1)`，尺寸用 `FastOutSlowInEasing`。位置先行限制在按钮尺度内，预排版内容按展开量叠化。收回沿与个性化相同的 260 ms 节奏落回锚点。金标验收门控沿用构建参数 `-Psleepdown.disableSharedViewKit=true`。

`92b2ef55` 将普通欢迎页放进主页窗口，提前准备课表和壁纸，点「继续」由按钮圆角遮罩揭开已经排好的课表。旧包由系统记录到一次「继续」后新建主页 Activity 的首帧耗时 238 ms。

最终 `assembleGithubRelease` 通过（6m40s），APK 为 2.0／36，V2 正式签名，构建时关闭金标。归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-684055F0.apk`，SHA-256 `684055F04D7CD29588A91E586F30B6A690B5E71686404F38C021C1C294ED8E62`。19:40:01 经 Android SDK ADB 37.0.1 客户端和服务端、USB 5539 覆盖安装至 OPPO PLJ110（Android 17／API 37），设备包版本及 SHA-256 回读一致。安装保留原数据，未主动打开应用。

定向回归 52 项通过，包含标准二级页打开 AI 设置、凝光正文按钮和禁用态、欢迎标题与预准备、个性化几何与加号开场。已查看浅色 AI 设置整页和操作组的 Compose 测试截图。

## 2026-11-14 反馈系统转场、欢迎页与设置细节

用户明确要求反馈普通二级页使用系统默认效果。`59676b7b` 将设置进反馈列表及列表进反馈详情都接到普通 Activity 转场。详情沿用标准二级页，返回保留列表位置、分类和搜索。详情的删除使用特殊课程同款 COUI 图标，列表长按本人反馈进入公共多选，支持勾选、全选当前页及确认删除。

`e77d4242` 微调欢迎页两行文字的渐清和间隔，在播放欢迎动画时提前准备主页壁纸，由全尺寸页面上的移动遮罩完成「继续」展开。非金标的首页导入、特殊课程和反馈加号都先按原大小上移，再展开，收回沿同一条路径回到按钮。构建沿用关闭金标的验收参数。

`007d2674` 按当天黄标上显示的实际作息计算对应课程卡的上下边缘，绘制、空位命中和相邻占位共用卡片边界。`a62f1e46` 统一 AI 设置组内分隔和操作按钮、缩小 ChatGPT 模型刷新按钮、为备份与恢复加入 COUI 页签、移除捐赠领奖台下第一条线，并加宽浅色下拉和动作菜单的软阴影。

`assembleGithubRelease` 单独执行通过（7m29s），包含 R8、资源压缩、发布 lint 和 V2 签名。归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-6D19BC79.apk`，2.0／36，SHA-256 `6D19BC7939180DD8CDCE8ECC54058A267B433807ECF86C27796ABCACE3613B77`。18:25:45 由 SDK ADB 37.0.1 客户端及服务端经 USB 5038 覆盖安装至 OPPO PLJ110（Android 17／API 37），设备包版本和 SHA-256 回读一致。未主动启动应用，动画与外观留待真机验收。

8 组共 47 项定向回归通过，覆盖反馈系统入口和多选删除、欢迎两行字、加号先位移再展开与显隐交接、周视图实际作息以及动作菜单。架构检查通过。Gradle 单次运行调试和签名两套 Kotlin 编译时触及 2 GiB 堆上限，拆分后用临时 4 GiB 参数通过。

## 2026-11-14 2.0 反馈详情、普通加号转场及后端上线

继续在 `tmp/v2-onboarding-2.0` 的 `codex/v2-onboarding-2.0` 工作树开发，保留 2.0 基线。问题反馈整条（含进度条）可按，进入标准二级详情看完整正文。自己的反馈在列表长按或点详情顶栏都可确认删除；服务器按设备反馈凭据校验所有权，公开过的条目也会撤下。新增反馈保留原表单样式，同步说明原文经审核后可能公开。

反馈后端与管理台已部署。用户确认新反馈提交后先保持私有，管理员发布时默认带入原始标题和正文，可以先编辑；联系方式和私下回复属于私有字段。隔离生产库副本验证了迁移后历史记录、权限、分类、发布和本人删除。管理台构建、Go 测试和公网健康、分类查询、鉴权及管理台资源回读均通过。具体记录在私有后端文档，源代码、数据库和配置不进 Git。

首页导入、反馈、特殊课程三个跨页加号共用普通展开和收回路线，动画期间由移动的裁切层接管源按钮，原 View 保留几何只是暂时不画。仅抓取按钮像素，目的页从一开始就按全屏尺寸排版，转场用同一条曲线驱动轮廓和位置。欢迎页调整为两行依次入场，每行的逐字模糊渐清稍慢。验收构建按用户要求关闭金标，只用真机。

第一次真机安装后，用户指出普通二级页滑入缺失。设置到反馈列表沿用已有 Activity 滑入与回退资源；列表到详情复用设置二级页横向进退曲线，回到列表保留分类、搜索及滚动位置。此前 21 项定向回归已通过：反馈点击与删除、加号显隐、欢迎页节奏和窄屏大字号、壁纸主色调、提醒作息、2×2／4×2 小组件。

`assembleGithubRelease` 通过（7m07s，含 R8、资源压缩、发布 lint 和 V2 签名）。归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-2F7E5B37.apk`，版本 2.0／36，SHA-256 `2F7E5B373BDDAC738AF65FEC14ADB31299965AC86B9F7F143C7372D32FAB1DC0`。16:38:35 通过 SDK ADB 客户端及 OPPO 互联 ADB 36.0.1 服务端，经 USB 5037 覆盖安装至 OPPO PLJ110（`3B15AE023YL00000`，Android 17／API 37），设备 `base.apk` 回读一致。保留应用数据，未主动启动应用。

补回滑入后的签名构建通过（6m45s），归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-F9B7911B.apk`，版本 2.0／36，SHA-256 `F9B7911BDED774524B751751B2FC0C612182B3B8035704A1B0ADA901FB6A94FA`。17:10:21 通过 Android SDK ADB 37.0.1 客户端及服务端，经 USB 5038 覆盖安装至同一台 OPPO，回读一致。系统窗口、过渡和 Animator 倍率均为 1.0，未修改设备设置。用户可从「设置 → 问题反馈」验收滑入；未主动打开应用。

最终 `FeedbackUiTest` 与 `TransitionRouteCatalogTest` 共 11 项通过，包含点进度条进入公开反馈、返回列表、删除本人反馈和二级页转场路线；真机动画观感待用户验收。普通加号修复单独保存在 `ad51c441`。

## 2026-11-13 2.0 关闭金标的真机验收包

用户要求本次能直接看到普通无缝动画。按 `-Psleepdown.disableSharedViewKit=true` 构建，构建产物的金标关闭字段为 true。欢迎页恢复底部淡紫、暖杏、浅蓝氛围光，停留时约 5.6 秒缓慢呼吸一轮。「继续」用半透明 COUI Button 对下面的真实彩光采样。两行标题分别整行入场，字形约 260ms 内错开从模糊变清楚。按实际字宽和系统字号选一个能同时容纳两行的字号。

首页主色调依旧由无框文字的可见面积加权。新壁纸、保存的裁剪、亮度或模糊变化后，在首页稳定时计算并记住结果。回到今天、切周及列表滚动沿用已保存的深浅色，局部阴影继续跟随文字背景。相关提交为 `388ffd94`、`5e78f253`、`f0be4354`。

`assembleGithubRelease` 在 6m54s 完成，含 R8、资源压缩、发布 lint 和 V2 签名。19:54:29 经 Android SDK ADB 客户端及 OPPO 互联 ADB 36.0.1 服务端，通过 USB 5037 覆盖安装至 OPPO PLJ110（`3B15AE023YL00000`，Android 17／API 37，用户 0）。归档 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-550F9D58.apk`，版本 2.0／36，9,957,660 字节，SHA-256 `550F9D58B9CA269DF176DE5DABEB74F3B3FF8431AD3A8E3A24A385528889BFD9`，设备回读一致。通过「软件更新 → 查看亮点功能」进入真机验收。

## 2026-11-13 2.0 真机验收轮

继续在 `codex/v2-onboarding-2.0` 的 `tmp/v2-onboarding-2.0` 工作树完成。用户本轮起直接装真机验收，停止使用 Android 模拟器。欢迎页白球两圈带缩放呼吸，暖冷光随球移动，约 1.82 秒铺白，再接原有黑幕和看板娘。「继续」用 COUI Kit 按钮，从真实 View 启动主 Activity，金标开场完成即结束欢迎页。普通路线按 Nexio 的缩放、纵向位移和内容交接节奏调整。课表中的课程卡取消单独飞入。更新菜单首项「查看亮点功能」继续用于重播。

问题反馈列表沿标准二级页工具栏，搜索与分类下方保留渐隐。分类图标使用 COUI ChipTabButton，菜单与软件更新共享 GlowOverflowMenuButton，多选实时更新并在设备上记忆，隐藏当前分类回到「全部」。新增反馈沿用居中标题、两侧胶囊和滑动分段，标题、描述、选填联系方式各是直接摆放的单层输入框。

`bb29e772` 修复课前提醒、实时活动及课程勿扰调度丢失作息目录。使用同一份完整课表快照解析每天的实际铃声，重排签名包含当前组合、日期规则和引用节次。回归场景覆盖 08:00 基准、09:00 日期方案及 11:00 独立作息。`1b44e739` 按 2×2 宿主高度和 Android 字体实际行高决定课程数，使用连堂课和第二门不同课程验证 150／153／154dp 的排布。反馈原始报告见 [#99](https://github.com/xiaomanjun233/SleepDown-Schedule/issues/99)。

## 2026-11-13 2.0 欢迎页、反馈与跨页面降级

用户指定参考原版 ColorOS 17。欢迎页按 E 盘 UpgradeGuide 的 60fps 启动素材及 `ColorOtaGuideFragment` 时序实现，单个白球发光铺满画面，黑幕用 540／180／180 ms 下落回弹，看板娘随后出场。「继续」用原按钮 900 ms 的时长与展开曲线作为遮罩，露出已排版的首页，已有课程卡依次落位。软件更新的「查看亮点功能」继续可重播。个性化的面板内容以固定的圆角外框裁切，超出外框的滚动部分不会绘制出来。

已从 ColorOS 17 的 `oplus-framework.jar` 追到 `ViewAnimationManager → OplusViewSeamlessRemoteManager → ViewSeamlessRemoteTransition → ViewSeamlessSpringImpl`，确认几何弹簧默认启用。Legacy 主弹簧按卡片／圆形和窗口尺寸选取，背景与无锚点返回用对应独立弹簧；系统金标仍通过公开 SharedViewKit 接入。用户要求这几次签名包在构建时关闭金标，使用 `-Psleepdown.disableSharedViewKit=true`。

反馈移到设置一级页最后一张卡。顶栏背景覆盖搜索、横向 ChipTab 与下方渐隐区；分类使用当前强调色。新增反馈用真实加号 View 进入独立 Activity，采用公共跨页路线，标题、描述、选填联系方式独立布局。私有后端增加分类与状态查询和迁移 010，联系方式仅本人及管理员接口返回；本地 API、repository 和管理端构建通过。Linux amd64 候选位于私有后端 `build/sleepdown-feedback-filters-2.0-linux-amd64`，SHA-256 `5BB3D73926A72DCFC03EDB34E5FC6D37A3055E7491173EE039B2F82CBF37E8B7`，待线上部署。

用户要求先安装，稍后再继续。17:11:27 经 SDK ADB 37.0.1、5038 USB 覆盖安装本轮先行签名包到 OPPO PLJ110（Android 17／API 37，`3B15AE023YL00000`，用户 0）。归档为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-gold-off-E80320FD.apk`，2.0／36，9,957,500 字节，V2 签名一致，实机 `base.apk` 回读 SHA-256 `E80320FD0C5FDB7024C968C2DA56EA8993C43E9B6924CA96FE96042491F46F3D`。该包包含欢迎页、个性化裁切、反馈界面及跨 Activity 弹簧，构建时已关闭金标；正式包安装后未自动启动。后续源码微调、补跑定向测试和线上反馈仍待续做，先行 APK 已单独保全。

## 2026-11-13 2.0 反馈列表与新增反馈

「问题反馈」首页使用 COUI Kit 的搜索栏与 ChipTab 切换「开发进度」「我的反馈」。反馈行箭头旁显示状态胶囊，下方的六段锥光进度跟随后台状态。右下角沿特殊课程入口的材质和位置放置加号，从按钮轮廓展开到居中标题的反馈表单。表单复用导入课表的滑动分段控件，可填写标题、描述和可选功能分类。分类随反馈原文进入现有控制台，提交后返回「我的反馈」。日志本轮未接入。

私有后端增加 `q` 搜索参数，沿用反馈迁移 009、分页和管理员处理入口。公开结果只匹配公开标题、公开说明和版本，私有搜索继续按提交者凭据过滤。API 与 repository 全量测试通过，本地 Linux amd64 候选为 `SleepDown-Server/build/sleepdown-feedback-search-2.0-linux-amd64`，SHA-256 `195AA3D1BCBDCCE51D349058E45B0D7F6AB709248F07C96BF5354EFA3F96DA1D`。线上反馈接口仍为 HTTP 404，候选待部署。

Android 18 项定向测试通过，包含 COUI 反馈界面的搜索、展开与收回、提交和我的反馈导航，以及 HTTP 查询编码、反馈凭据复用和壁纸配色回归。与上一提交比较，架构检查没有新增违规，2.0 欢迎入口已有的循环依赖记录待另行处理。

完整 `assembleGithubRelease` 通过，APK 为 SleepDown课程表 2.0／36，9,975,620 字节，V2 证书与上一包一致，SHA-256 `B64123A3E58209963AE1F80B10483CFA2D956543B087D1E6820F7E252F57E637`。归档路径为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-feedback-B64123A3.apk`，对应源码 `58c9f713`。

2026-11-13 15:15:39 经 Android SDK ADB 37.0.1 客户端与本机 5038 服务端的 USB 通道，覆盖安装到 OPPO PLJ110（`3B15AE023YL00000`，Android 17／API 37，用户 0）。设备回读为 2.0／36，`base.apk` 的 SHA-256 与归档一致。沿用原应用数据，未主动启动应用，界面留给用户验收。

## 2026-11-13 2.0 壁纸配色取样

按用户确定的规则，以实际可见的无框文字面积为权重，从已裁剪并应用亮度的壁纸上采样。亮区占多数时，首页统一使用浅色材质与深色字，反之亦然。日期、普通星期及节次时间参与；有胶囊背景的星期和课程卡片不参与。课程卡文字继续跟随整页深浅，沿用局部阴影。页面运动期间保持当前配色，停稳后更新。无取样时使用既有配置。

壁纸、首页文字和课程卡对比度共 16 项定向用例通过，完整签名 GitHub Release 构建通过。APK 回读为 SleepDown课程表 2.0／36，V2 证书与上一包一致。已检查 SDK 5038、OPPO 互联 5037、USB 与 mDNS，当时均无目标设备。

## 2026-11-13 2.0 欢迎动画与反馈接入

用户指出最初动画包取了旧工作树。已核对最新安装记录和 APK，真实基线为 `codex/home-render-architecture` 的 `a4ab0528`，最近一次手机包源码 `c44afa11`，版本 `2.0`／36。新独立分支 `codex/v2-onboarding-2.0` 从 `a4ab0528` 派生，工作树在主仓库 `tmp/v2-onboarding-2.0`。旧 `codex/v2-onboarding` 的 `1.2.8_beta2` 包停止作为验收和安装候选。构建采用基线安装包同一 `miuix-local` 源码。

`6023afa6` 保留「SleepDown课程表／已焕然一新」，黑底开场改绘日历图形，白色轮廓流到下方收成「继续」。欢迎层覆盖已经排版的首页，从实际按钮矩形向全屏扩大圆角裁切，日／周视图里的真实课程卡错峰落位。重播在最新软件更新的「更多选项」菜单首项，沿用原更新状态、日志、下载与安装界面。用户关闭动画时直接进入课表，通知等既有提示在过渡之后显示。

`1a50b093` 将 Android「问题反馈」接到 2.0 关于页和设置搜索，复用已实现的公开开发进度、我的反馈及提交接口。控制台和 SQLite 迁移位于主工作区私有 `SleepDown-Server/`，线上部署待办。

`b99f2462` 将欢迎页首行绑定到正式产品名称「SleepDown课程表」。此前 Debug 截图取到了该渠道的桌面名称。最终 `assembleGithubRelease`、APK 版本 2.0／36、正式名称资源和 V2 签名均核对通过。归档为 `tmp/review-apks/SleepDown-2.0-GitHub-b99f2462.apk`，9,926,468 字节，SHA-256 `161FC87451C68AF6FE08096BC4032A7048CA8B9F5BAA461CE7083A966CBE6618`。

4 项定向 Robolectric 用例通过，核对 Debug 首屏正式名称、遮罩中间帧与落位、首开标记和更新菜单顺序。Android 16 Pixel 10 Pro 只读模拟器经 SDK 5038 覆盖安装，验证空课表首开／复开和最终包「查看亮点功能」重播；最终包截图为主工作区 `tmp/v2-onboarding-tour/SleepDown-2.0-welcome-b99f2462.png`。单节示例课程已在模拟器保存，带课程重播中模拟器宿主退出，实际课程卡飞入仍待实机验收。SDK 5038、OPPO 互联 5037 与 mDNS 未发现目标手机，真机覆盖安装待连接。

## 每轮实机安装

2026-11-12 用户要求「现在开始每轮测完都装到实机」。后续每轮应用验证完成后，
将同一签名包覆盖安装到用户当前指定的已授权设备，并核对安装结果。HD 这轮改为
先装小米平板，由用户直接实机验收。

## 2026-11-13 COUI 图标替换与手机安装

用户选择[图标清单](reports/2026-11-13-coui-icon-audit.md)官网表的第 1、2、4–15 项。
`19fc63d5` 接入对应的 COUI 矢量，日视图使用 `Filled.Certificate`，周视图使用
`Calendar`。两种材质的手机底栏按选中状态切换实心和线框齿轮，其他设置入口用实心。
现有动作 ID 通过 drawable 别名继续使用，AI 设置保留原渐变。原始资源 Git blob 见
[图标来源](../third_party/coui-kit/ICON_SOURCES.md)。

Release 构建通过（6m23s，含发布 lint、R8、资源压缩与 V2 签名）。
归档 `tmp/material-device-qa/coui-icon-rollout.apk`，SHA-256
`5D4BA3E6AC8E428215029D5A19F689840F5AEF8B35F7E1CF67E4C4FB5B61BFF5`。
用户本轮指定只安装手机。00:44:34 经 SDK ADB 37.0.1、5038 的 USB 通道
覆盖安装到 OPPO PLJ110（3B15AE023YL00000、Android 17 / API 37、用户 0），
回读一致。APK 内已核对日视图、周视图与两种齿轮资源。手机界面留给用户验收。

用户补充后，`32013731` 将多课表管理换为 `Filled.MultiPhone`，设置里的
AI 助理换为 `Filled.Headset`，日视图助手展开后标题旁使用彩色 `Filled.AI`。
编辑弹窗选择行复用 COUI 列表右箭头。`3934f794` 恢复手机周视图课程卡的
8dp 默认圆角和原滑条映射。`c44afa11` 接入实机 ColorOS 日历 17.6.30 底栏的
24dp 矢量，未选中用线框，选中用实心。来源、原始资源哈希和对照图位置见
[图标清单](reports/2026-11-13-coui-icon-audit.md)。

最终 Release 构建通过（6m01s，含发布 lint、R8、资源压缩与 V2 签名）。
归档 `tmp/material-device-qa/coui-calendar-states.apk`，SHA-256
`31B5252F223D4D0DE96D0538FAE45E7237935198E81FB76BF16551933F9686B5`。
01:10:37 经 SDK ADB 5038 USB 覆盖安装到 OPPO PLJ110（3B15AE023YL00000、
Android 17 / API 37、用户 0）。回读哈希一致，已核对 APK 内两枚日历矢量的路径和透明度。
按用户本轮要求留给手机界面验收。

## 2026-11-13 平板通用设置与 COUI 图标选型

`b01475ec` 修复平板左栏从其他设置分类点回「通用设置」无效。旧回调捕获首次组合的
页面枚举，后续点击被当成重复选择。左栏选择、离页保存判断和子页返回改为读取当前
分栏导航状态，课表草稿提交沿原入口。Release 构建通过（5m18s，发布 lint、R8、
资源压缩和 V2 签名通过）。归档 `tmp/material-device-qa/hd-settings-reopen.apk`，
SHA-256 `EC71A2C4AD0312C2633E86D618E2749E10013B3EBD91A762DB8BDCEB2F63F7A3`。
00:11:31 经 SDK ADB 37.0.1、5038 的已配对无线通道覆盖安装到小米平板 7S Pro 12.5
（25053RP5CC、0A84E43049A40540、Android 17 / API 37、用户 0），回读一致。
设置切换留给用户操作验收。

按用户给出的 COUI Kit 官网图标图库，对照工程内置版本和实际页面调用，形成
[功能图标替换清单](reports/2026-11-13-coui-icon-audit.md)。清单标注官网样式名、
工程内可用的图标与各处图标含义。此项交付为选型，图标迁移留待后续实施。

## 2026-11-12 导航收展、更新页和周视图课程卡片

在 `codex/home-render-architecture` 接续。大屏导航参考用户提供的 Nexio APK
`com.haooz.chedule` 1.7.0-1103 / 170 中的 `TabletNavMorphMotion`：横纵两组弹簧、
收展方向切换阻尼和节奏，条目依次跟随。SleepDown 保留现有导航目的地与固定内容测量，
使用一个材质表面贯穿侧栏与顶部标签栏，凝光描边读取同一圆角；顶部胶囊保留弹性按压。

软件更新页发现新版本后展开该版本的发布说明，同一会话内返回状态页不会重复弹开。
下载与进度共用 COUI 悬浮胶囊，保留原下载、安装授权和重试路径。浅色宽屏的说明卡片
带轮廓，历史列表居中，更新页工具栏按钮加强软阴影。

用户补充快速编辑要提前相邻课程的涟漪起振时间。现由浮层第一次压缩触发，
原传播范围和动画时长保留。手机周视图的默认课程圆角与新增单节课框共用 13dp，
文字边距内收 1dp，现有滑条百分比按新范围映射。宽窗口沿用原圆角映射。

最终源码 `81dbc5fc`，`assembleGithubRelease` 通过（6m33s，含发布 lint、
R8、资源压缩与 V2 签名）。归档 `tmp/material-device-qa/hd-update-navigation-final.apk`，
SHA-256 `13126BDDCE0AA7D21A106A63CCD95E70479BEA664886333BE594EBDDAFA78CA8`。
23:31:24 经 SDK ADB 37.0.1、5038 的 USB 通道覆盖安装到小米平板 7S Pro 12.5
（25053RP5CC、0A84E43049A40540、Android 17 / API 37、用户 0），回读一致。
按用户要求留给实机操作验收，未启动应用或使用模拟器。

## 2026-11-12 宽屏导入历史、导航材质和 Sheet

`codex/home-render-architecture` 的运行时基线为 `782472a5`。宽屏导入右栏加 16dp 两侧留白，
导入页、历史列表和记录详情共用淡入淡出，新的导入请求回到表单。侧栏和顶部导航复用手机
底栏的凝光及液态材质参数。多课表管理与小组件的下投光从卡片下沿取色，浅色 COUI 和 Miuix
Popup 加强外侧软阴影。

ColorOS 17 Settings APK 的 `design_bottom_sheet_dialog.xml` 指定六列和内容高度，
`COUIPanelPercentFrameLayout` 先走窗口网格，再以 540dp 封顶。`sw600dp` 资源高度
上限 800dp。12 列横屏网格的边距为 40dp、列距为 12dp。小米平板横屏全宽约
1280dp，六列计算约 594dp，默认上限下得到 540dp。尺寸依据 APK 的 HD 分支，
实际设备为小米平板。调休预览与灵动岛教程在大屏按内容测高，作息编辑使用可用高度。

`assembleGithubRelease` 通过（7m14s），APK v2 签名验证通过。归档
`tmp/material-device-qa/hd-pane-polish-final.apk`，SHA-256
`F6D4D8FECF7D24966CD8A0FE2F4201B01ADBB3FC536EEF220A2C87A2DAB62D8F`。
22:43:42 经 SDK ADB 37.0.1、5038 的序列号通道覆盖安装至小米平板 7S Pro 12.5
（25053RP5CC，0A84E43049A40540，Android 17 / API 37，用户 0），回读哈希一致。
页面与材质效果等待用户实机验收。

## 2026-11-12 HD 右栏、课程编辑和课表回弹

`codex/home-render-architecture` 的运行时基线为 `6570e8f1`。右栏共用口令／文件与教务的
切换式导入页，预览确认留在同页。主设置里的调休课表和特殊课程列表沿右栏的子页转场打开，
调休事务独立提交，保留父页草稿。课程管理与设置共用底色。侧栏选中项沿用侧栏圆角，
TabBar 的两种材质共用外框和弹性按压。

平板日志中的 `QuickSheetToSettingsDetail` 在横屏同步入口抛出
`IllegalArgumentException`，`1986bbbe` 移除该分支，复用保存后异步打开的路线。
`04077646` 让日／周课表在零滚动范围也接收纵向回弹，课程拉伸继续独占纵向手势。
`0a51dc9c` 让横屏编辑器从课程卡片展开，在扣除侧栏和安全区后居中。周视图新增卡片
使用单节课几何，取消后接回原位，三秒后缩小淡出。按本地 ColorOS 17 Settings
反编译资源，COUI 大屏 Dialog 采用 840×480dp 窗口门槛，底部 Sheet 居中、
最大宽度 540dp，大屏高度上限 800dp。

`assembleGithubRelease` 通过（5m11s），APK v2 签名验证通过。归档
`tmp/material-device-qa/hd-unified-pane.apk`，SHA-256
`05732CE700F30108D045C476683A134DEF08B58E13D0EDF6363D14BC7E4DACCA`。
21:59:38 经 SDK ADB 37.0.1、5038 的已配对无线端点覆盖安装到小米平板 7S Pro 12.5
（25053RP5CC，序列号 0A84E43049A40540，Android 17 / API 37，用户 0），
回读哈希一致。回弹、转场和布局等待用户实机操作验收。

## 2026-11-12 HD 设置、导航、Dialog 与导入

`codex/home-render-architecture` 中，设置分类在右栏内复用原缩放、淡入淡出与模糊；
分类内的子页才横滑进入及返回，绘制裁切在右栏。浅色设置全窗口共用 COUI 底色，
主侧栏使用白色表面。移除了只输出同色的「关于」渐变链路。版本首卡标题和版本号
按栏内实际宽度换行及测高。参照本地 ColorOS 17 Settings 的 Activity Embedding
分栏和 OTA `version_layout.xml` 的内容测量；Dialog 采用同资源的大屏居中 470dp
高度上限，并同时受当前安全区与 IME 约束。

首页壁纸上的 HD 侧栏与顶部胶囊加深模糊并增大圆角。「口令/文件导入」及助手、
外部文件的旧弹窗入口改为统一导入页，清理了旧导入 overlay 及专用几何测试，
导入预览确认后写入的语义保留。手机和平板的公共列表与特殊课程网格共用稳定
滚动入口；顶栏不再与刚铺满的列表同时起回弹。

`assembleGithubRelease` 通过（5m16s），APK v2 验证通过。签名归档
`tmp/material-device-qa/hd-settings-adaptive-final.apk`，SHA-256
`0DCCC6D7F03D2D31E5BC8CDFECDA16534222B1C3901045664E9476FDC7CCBAED`。
21:03:08 经 SDK ADB 37.0.1、5038、USB 覆盖安装到小米平板 7S Pro 12.5
（25053RP5CC，Android 17 / API 37，用户 0），回读哈希一致。用户要求直接在平板
验收，最终包未运行模拟器验收；未主动启动平板应用。

## 2026-11-12 日视图「今」、表头和个性化动效

`dc1e2fec` 让日视图翻到其他日期时显示同一枚「今」。按钮文字使用当前强调色，
点击回到今天。左上角、普通周视图日期范围和两种周视图表头共用 420 ms 曲线。
星期名保留各列的绘制节点，日期交叉淡入淡出并使用瞬态模糊，今日标记单独过渡。
`a9fb7321` 去掉个性化面板从课程卡片借来的拉伸形变，材质以普通圆角绘制，表单等比缩放。

签名归档 `tmp/material-device-qa/home-date-header-motion.apk`，SHA-256
`85436A5A0E58F9734B37696128A2C64CDA4CA976B14DEAAAE2FD5C2C7D9417A0`。
API 36 模拟器用户 10 通过两种材质的前后翻日、回今天、个性化开合和普通、无界周视图切换。
19:26:46 经 SDK ADB 37.0.1、5038 覆盖到 USB OPPO PLJ110，Android 17 / API 37、
用户 0，回读 APK 哈希与模拟器一致。见[验收记录](reports/2026-11-11-home-render-architecture.md)。

## 2026-11-12 顶栏、今字按钮与助手排版复修

`codex/home-render-architecture` 中，`2bfe8f11` 改为原位缩放淡入淡出，并在跨到另一周时开始
播放「今」的融球展开。按钮接上 ColorOS 日历深浅两套材质参数和完整触摸反馈。
`7a86a08d` 复用底栏的展开时钟和两种材质路径。凝光共用底栏弹簧与双轮廓混合，
液态沿用 460 ms 曲线和加号轮廓裁切。`b3b60b4e` 让分离后跳过已由底栏绘制的加号材质。
`89c2b106` 让添加小卡在关闭及超时时缩小淡出。`8a411d84` 固定今日助手与周视图助手的文字
排版宽度，在正文不可见时切换小窗和全屏布局。
`a281f4a7` 和 `fca33967` 让周视图助手按关闭瞬间的几何收回。先用 320 ms 抵达开孔
中心，开孔左右各留 4dp，再用 190 ms 沿水平方向收窄。提交 1 像素末帧后卸载。
提醒与对话共用该路径。

最终签名 `assembleGithubRelease` 通过（6m54s），APK v2 签名验证通过。
归档 `tmp/material-device-qa/home-motion-camera-fold.apk`，
SHA-256 `1A1F4512DB5C080D5919E2944B042475196C284E6DA78F5736EF36AF802EEB06`。
API 36 模拟器用户 10 已覆盖并核对哈希。两种材质的常速录屏均确认外壳抵达开孔后横向收窄，
凝光同机两次换周 P95 为 157.45 ms 和 113.94 ms，仍有长帧。
18:34:22 经 SDK ADB 37.0.1 的 5038 通道覆盖安装至 USB OPPO PLJ110，Android 17 / API 37、
用户 0。真机回读 APK 哈希与模拟器验收包一致。
系统材质参数见[验收记录](reports/2026-11-11-home-render-architecture.md)。

## 2026-11-12 空白格添加、顶栏和回到本周

`codex/home-render-architecture` 的 `29ee929d` 将单课新增移到周视图空白格：点按出现凝光
小卡，三秒超时，再点用已有转场打开预填表单；旧三点菜单入口和专用路由已删除。
`1def0481` 将周数收在左上角，标题共享移动、缩放、淡入淡出及运动模糊。普通手机上
「今」从底栏加号融出，按加号实测圆面等大、水平居中，停在其正上方 20dp，点击回到本周。
参考来自本地 ColorOS 日历 17.3.70 的普通竖屏手势导航布局，推导见[验收记录](reports/2026-11-11-home-render-architecture.md)。

## 2026-11-12 快速编辑与快捷菜单转场

运行时提交为 `139cb3d4`，分支 `codex/home-render-architecture`，工作树
`tmp/home-render-architecture`。拉伸把手的输入节点留在网格中，浮动卡接管绘制期间
手势仍由原触点驱动，直到松手或取消。拉伸中暂停纵向滚动，保存后恢复。
长按后直接移动会进入快编，静止长按仍打开快捷菜单。落位完成后，附近课程沿用原来的
900 ms 扩散曲线；波纹期间暂停为浮动卡录制网格。

「编辑单节课」在菜单退场时预备表单，保留源卡和背景景深，表单完成布局后接手展开。
两种材质的录屏均未出现先闪回清晰课表再展开。凝光的同机 Perfetto 单次对照仍有长帧，
且准备阶段包含等待原生菜单退出的时间，不能标记为流畅。详见[验收记录](reports/2026-11-11-home-render-architecture.md)。

完整签名 `assembleGithubRelease` 通过（5m46s），归档 `tmp/material-device-qa/quick-edit-handoff.apk`，
SHA-256 `D882FA6D8C8B915BCBC301EE77498821F6FCE6A361BC2708ED019193CAEDAAEC`。
经 SDK ADB 37.0.1、5038 → `127.0.0.1:5557` 覆盖安装并回读，目标为
`sdk_gphone64_x86_64`、API 36、隔离用户 10。凝光与液态均验证直接进快编、拉长、
缩短、持久化节次、落位涟漪、空白区滚动和单节编辑转场。合成课表已还原。本轮未安装真机。

## 2026-11-12 今日助手与个性化开合

当前运行时提交为 `aa068cb4`，分支 `codex/home-render-architecture`，工作树
`tmp/home-render-architecture`。今日助手同步交接原卡与对话外壳，原卡浅色装饰随外壳移动。
对话从原卡模糊量起步，展开后到 24dp，外层课表的景深模糊为 12dp。

个性化面板的位置沿用上半区课卡展开的贝塞尔曲线和下移弧线，尺寸采用 Material 标准曲线。
展开 380 ms，收起 260 ms。外壳在运动中复用课卡的拉伸轮廓，模糊按屏幕坐标采样，
前景表单等比缩放。每次展开使用本次表单放置完成的信号开始动画。

签名 `assembleGithubRelease` 通过（6m48s），归档 `tmp/material-device-qa/animation-taper.apk`，
SHA-256 `8A7B8456C52325D452642CB0289831A1D143727ABBB403CA1D86F01EF39ED1CD`。
经 SDK ADB 5038 → `127.0.0.1:5557` 覆盖安装并回读，设备为 Pixel_10_Pro、API 36.1、隔离用户 10。
凝光和液态均录制了个性化展开、收起和复位。今日助手在包含相同助手代码的 `animation-polish.apk`
上完成两种材质的开合与录屏检查。详见[验收记录](reports/2026-11-11-home-render-architecture.md)。

## 2026-11-12 周视图助手统一凝光背景

运行时提交 `cdba8816` 位于 `codex/home-render-architecture`。周视图下拉助手的小窗、全屏和提醒
共用凝光背景渲染器，背景从小窗展开到全屏稳定再收起沿用这套材质。前景控件跟随所选模式。
教务悬浮窗通过同一组件按当前模式选材质。

完整 `assembleGithubRelease` 通过（4m50s），签名包为 `tmp/material-device-qa/unified-agent.apk`，
SHA-256 `E29D993F1D9C69910E7881F1A85B5B5B5CF1E2D845B50B55E61CFFCEAC756424`。
已在 Pixel_10_Pro（API 36.1、隔离用户 10）经 SDK ADB 5038 → `127.0.0.1:5557` 覆盖安装并核对哈希。
两种模式均点验展开、退出全屏和全屏四角覆盖。各录制三次展开与收起，应用帧 P95 液态
174.79 → 56.18 ms，凝光 78.72 → 56.87 ms。对照取自同台模拟器上一签名包，见[验收报告](reports/2026-11-11-home-render-architecture.md)。
本轮安装及帧验证均在模拟器执行。

## 2026-11-12 周视图交互与助手全屏

本阶段实现位于 `codex/home-render-architecture` 的 `b608b7b5`，工作树
`tmp/home-render-architecture`。长按静止可在松手前打开快捷菜单，移动时接管为单卡拖动，
浮动卡恢复落位压缩与回弹。无首行特殊课程时，第一节普通课的删除浮标留在网格内。
多课表设置采样预模糊的多课表背景。周视图助手展开时复用已录制首页，
转场结束切为铺满窗口的材质，天气位于课程数同一行的右侧。

最新签名候选为 `tmp/material-device-qa/interaction-weather.apk`，完整 `assembleGithubRelease`
通过（6m16s），已在 SDK ADB 5038 → `127.0.0.1:5557`、Pixel_10_Pro / API 36.1、
隔离用户 10 上覆盖安装，回读 SHA-256
`E77ADDD2BB520C50D01EF68C7F4A1D42F83C04C89A997037783DF362C0372398`。
最新包的两种材质均验证天气位置和全屏边缘，定位授权点验选择不允许。
凝光复测多课表设置进出及调课移动后恢复原位。实测助手全屏及收起的 P95
凝光 126.24 → 78.72 ms、液态 228.72 → 174.79 ms。液态模拟器仍有长帧。
拖动和多课表设置的成组数据及比较条件见[验收报告](reports/2026-11-11-home-render-architecture.md)。
用户要求安装到真机后，11 月 12 日 11:33:25 将同一签名包覆盖安装到 OPPO PLJ110
（Android 17 / API 37，USB `3B15AE023YL00000`，用户 0）。客户端和 5038 服务均为
`D:/Android studio/AndroidSDK/platform-tools/adb.exe` 37.0.1。安装返回 Success，系统报告
2.0 / 36，设备回读 SHA-256 与上文一致。此次验证为安装回读，未启动应用。

## 2026-11-12 首页材质与调课拖动的模拟器验收及真机安装

用户先要求“先修性能”，随后以同一模拟器 Nexio 真实拖动调课的 P95 为对照。
两种材质都有发黑反馈。灰阶壁纸下凝光新旧包暗部读数基本一致，本轮未复现整卡异常黑，
按用户要求暂缓调色。这里的有限对照不能标记黑卡已解决。

运行时修订保存为 `d48eeb47`，分支 `codex/home-render-architecture`，工作树
`tmp/home-render-architecture`。原开发工作树及 `codex/perf-baseline-20261111`
仍为 `b779dd55`。未推送。
验收在后台 Pixel_10_Pro（API 36.1、隔离用户 10、SDK ADB 5038 → `127.0.0.1:5557`）
使用 25 门合成课程完成。本轮只做签名 Release 构建和实际界面验证。

Nexio 对照是用户提供的 `D:/QQ/2308530675/FileRecv/Nexio课程表.apk (5).1`，
`com.haooz.chedule` / `1.7.0-1103` / 170，SHA-256
`3ECB25D93644A4DE152462868134DFEC436118CA8570A82729B9A9CA88C17FCD`。
源码机制参考 Nexio `d6744fbb` 和 SoftGlass `a4a06b1`，APK 未证明对应精确提交。

签名包 `tmp/material-device-qa/aligned-drag.apk` 完整 Release 构建通过（5m47s），
模拟器安装后回读 SHA-256
`D22EBE7A032D7B3A306446D46CBBF183EAFC5AB895B49E5A270C1019511EEFFE`。
用户随后要求安装，11 月 12 日 09:53:08 使用同一个签名包覆盖 OPPO PLJ110（Android 17 /
API 37，USB `3B15AE023YL00000`，用户 0）。客户端与 5038 服务均为
`D:/Android studio/AndroidSDK/platform-tools/adb.exe` 37.0.1。安装返回 Success，
真机回读 SHA-256 与归档一致，系统版本为 2.0 / 36。覆盖安装保留应用数据，尚未做真机界面复测。
最终同批三次拖动的 P95 为普通入口凝光 40.38、液态 46.89、Nexio 46.25 ms，
快速编辑凝光 35.08、液态 37.72 ms。Nexio 跨轮 P95 在 26.27–46.25 ms，
以相邻实测为对照。采集条件、阶段结果和撤回实验见[本轮报告](reports/2026-11-11-home-render-architecture.md)。

静止网格独立复用，快速编辑提示收成一次入场弹簧。浮动卡接管后独立移动和回弹。
原拖动邻卡波纹引发 900 ms 网格反复重绘，已从拖动路线移除。普通长按松手打开快捷菜单，
拖开直接移动，浮动卡采样实际下层。凝光底栏采样可见壁纸和正文，Sheet 两侧按钮采样滚动正文。
实际检查了调课保存和回退、缩短及恢复节次、切页甩尾及标签跟随、课程展开背景模糊和快速返回。
液态模式的删除确认使用凝光弹窗，验收操作选择取消。

系统设置清缓存至 0 byte 后直接返回，进程仍存活，课表壁纸和切周正常。
保留/清缓存的热返回加两次切周 P95 为 65.87/58.22 ms。强制冷启动仍存在长帧，
保留/清缓存的同场景 P95 为 132.96/137.80 ms。现有对照未发现清缓存额外拖慢凝光，
冷启动和真机长帧仍需单独定位。

## 2026-11-12 候选回归、真机恢复与模拟器续作

`db84b625` 的共享纹理／动效和 `2421bc49` 的 Sheet／弹窗修正虽然通过 35 项定向测试，
签名 Release 也通过，但 00:15 安装后出现严重实机回归：普通课程卡整片不可见，
点击空白仍可展开对应课程；部分仍可见表面外观不对，编辑仍卡。
用户明确指出不能用单测代替真实界面验收，要求停止追加无意义单测，后台模拟器自测。
用户观察：背景卡片消失时，课程展开动画很流畅，支持继续调查背景持续绘制开销。
这版绝不能当作交付完成。失败 APK 已保存在 `tmp/material-device-qa/regression-2421bc49.apk`，
SHA-256 `DA90BC78E530961B090A41493C9CEBCFC5828C8AFF50DB7CC0F144436C486A98`。

按用户要求已用现有归档 `SleepDown-2.0-GitHub-6bcbc93e.apk` 覆盖恢复 USB OPPO 真机，
安装 Success，实机回读 SHA-256 `CEFAA2786ABFED93F8F11457DC213E14B919117C8A6BBCA650764E358B16B240` 一致。
这是重构前归档包，非 `24c887b2`；后者没有独立归档。临时重建已中止，已返回
`codex/home-render-architecture` 的 `2421bc49` 并恢复全部文档改动。手机保留恢复包，
后续候选先在模拟器完成完整显示、视觉、拖动／拉伸／打断及 Sheet 采样验收。
本轮没有清手机缓存、数据或修改课程内容。

已隐藏启动现有 `Pixel_10_Pro` AVD（Android 16），无清库，`-no-window -no-snapshot -memory 2048 -cores 2 -gpu host`。
它自动注册在 OPPO 的 5037；已用 SDK 5038 连到已知本机端点 `127.0.0.1:5557`，
后续明确使用 `-P 5038 -s 127.0.0.1:5557`。须核对现有隔离用户 10 后继续。
真机当前不再出现在 ADB 列表中。文档曾用本任务 stash 暂存并已 apply，尚保留备份 stash；不要误删其他 stash。

实机缺卡截图与 UI XML 在 `tmp/material-device-qa/regression-*`。XML 中有课程文本和有效坐标，
截图不可见，说明应检查绘制／裁剪／材质装配，不能清库或改数据绕过。
用户操作的旧版编辑 trace 为 `edit-before.perfetto-trace`：64 MB 环形缓冲保留 11.753 秒，
354 帧、258 帧 app deadline missed，P95 78.82 ms；RenderThread Running 10.35 秒，
同步平均 15.24 ms、绘制平均 15.31 ms。后补 `edit-before-full` 是空闲段，无可用帧，不能当对照。
此前下节的“正在验证／尚未安装”是更早阶段记录，以本节为准。

## 2026-11-12 首页材质、甩尾与 Sheet 采样续作

用户要求保留最新开发修改后重写两种材质的公共采样与首页动效，尽量保持视觉。
最新要求：普通弹窗连材质一起统一为凝光；课程卡参考 Nexio 当前的共享纹理机制，
保留凝光轮廓／焦散、液态折射／按压；其他小组件、滑条和开关保持原路径。
Sheet 顶栏按钮必须保留正文模糊采样。用户已要求“安装查看”，并授权卡顿时抓 Perfetto。
“清除缓存”指系统设置里的应用缓存；本轮没有清除设备缓存或数据。

实际最新开发基线为 `tmp/nav3-baseline-37212b91` 的 `b779dd55`；
保留分支 `codex/perf-baseline-20261111` 指向该提交。
当前为 `codex/home-render-architecture`，工作树 `tmp/home-render-architecture`。
原开发分支及主工作区的未提交修改未动，没有推送或 PR。

首轮 `24c887b2` 已通过签名 Release 和 76 项定向测试，11 月 11 日 22:56
覆盖安装 USB OPPO PLJ110。用户实际指出甩尾丢失、背景模糊不对、凝光动画打断、
两种材质拖动卡顿及 Sheet 按钮采样缺失；首轮测试不能作为这些问题已解决的证据。
旧包 SHA-256 为 `AD439C9BD3D5CF86E776346D8F98936B937EEB59AB04DE8634083EBE6463959E`。

当前修正：页面拥有预模糊纹理、采样与光学程序；普通课程卡直接绘制，
焦散与主体共用坐标。编辑浮动副本仍消费实际下层，静止课表在编辑期离屏复用。
拖动连续值移至布局／绘制阶段。单时钟恢复六组错峰弹簧及反向速度接续；
整页模糊恢复真实半径变化，凝光冻结场景共用离屏结果。
普通弹窗删除液态皮肤分支。Sheet 左右按钮消费独立正文源与透明模糊配方，
调休预览正文和顶栏改为同级节点。极致性能模式沿用原无正文采样策略。

新代码的定向验证和签名打包进行中，尚未覆盖安装修正版。
12 张共享纹理在平移、旋转、缩放下的硬件截图对齐测试已通过；
追加不依赖外部逐帧刷新及两种折射 shader 的验证正在跑。
架构检查通过：663 个生产文件，0 项违规，既有 41 条循环边未放宽。
Kyant 完整差异通过独立应用和 44 个运行时文件比较。

设备证据在本工作树 `tmp/material-device-qa/`，不得提交。
SDK ADB 37.0.1 的 5038 服务连接 OPPO PLJ110（Android 17 / API 37，
USB `3B15AE023YL00000`，用户 0）；5037 是 OPPO Connect 服务，未停止。
先前模拟器 `emulator-5556` 当前已离线。用户已解锁真机允许验证。
旧包 12 秒 Perfetto 为 `before.perfetto-trace`；同场景四次周滑动和三组设置／课表切换，
353 帧，gfxinfo deadline miss 42 帧（11.90%），P95 31 ms。
trace 最长主线程帧 88.8 ms，测量／布局 55.91 ms；尚未形成新版同场景对照，
不能据此宣称已经解决或量化收益。

完整架构与分轮验证见[本轮报告](reports/2026-11-11-home-render-architecture.md)。

## 2026-11-11 通知教程 Sheet 顶栏渐变模糊

OPPO 19:44 的截图确认 `f99b7dea` 的诊断列表已延伸到小白条下。教程 Sheet 的滚动列表复用作息编辑的渐变模糊做法，顶栏独立绘制，列表按实测顶栏高度留出初始间距。渐变只覆盖顶栏，末项继续按实际手势区高度加 16dp 留白。

签名包源码为 `6bcbc93e`。GitHub 2.0、版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 10 分 16 秒。归档包 `tmp/review-apks/SleepDown-2.0-GitHub-6bcbc93e.apk` 为 8,074,898 字节，SHA-256 为 `CEFAA2786ABFED93F8F11457DC213E14B919117C8A6BBCA650764E358B16B240`。

20:21 通过 SDK ADB 37.0.1 的 5038 服务覆盖 USB OPPO PLJ110（Android 17 / API 37，`3B15AE023YL00000`，用户 0）和后台 Pixel 10 Pro AVD（Android 16，`emulator-5556`，用户 10），两处 APK 回读一致。修正后的厂商 Sheet 滚动效果待 OPPO 复看。构建日志为 `tmp/sleepdown-notification-sheet-blur-6bcbc93e-build.log`，安装日志为 `tmp/nav3-qa/sleepdown-6bcbc93e-install.log`。

## 2026-11-11 通知教程 Sheet 的手势区适配

通过 SDK ADB 37.0.1 的 5038 服务读取 USB OPPO PLJ110 19:25 的最新截图。`1b385aae` 的流体云「教程与诊断」列表在 1256×2760 图像的 y=2563 处截断，距离屏幕底部 197px。共用教程 Sheet 采用 COUI 边到边正文布局，滚动末尾留出导航栏实际高度和 16dp 间距。

签名包源码为 `f99b7dea`。GitHub 2.0、版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 10 分 42 秒。归档包 `tmp/review-apks/SleepDown-2.0-GitHub-f99b7dea.apk` 为 8,074,898 字节，SHA-256 为 `9DDAC698516AA923CDDD4F0B3476C0E157C9B1B56AF3932A126F347E10D14E3A`。19:41 经同来源 ADB 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读一致。Pixel 仅提供普通通知与实时活动入口，修复后的厂商 Sheet 待 OPPO 复看。构建日志和安装日志分别为 `tmp/sleepdown-notification-sheet-edge-f99b7dea-build.log` 与 `tmp/nav3-qa/sleepdown-f99b7dea-avd-install.log`。

19:43 按用户要求覆盖同一 `f99b7dea` 签名包到 USB OPPO PLJ110（Android 17 / API 37，`3B15AE023YL00000`，用户 0）。客户端与 5038 服务均为 `D:/Android studio/AndroidSDK/platform-tools/adb.exe` 37.0.1。实机回读 GitHub 2.0、版本代码 36，APK 哈希与归档一致。日志为 `tmp/nav3-qa/sleepdown-f99b7dea-phone-install.log`。

## 2026-11-11 厂商通知教程 Sheet 与滑删拉伸

课程安排整卡滑动接回公共删除按钮的拉伸。按钮露出后，继续拖动会增加宽度，图标跟随按钮居中。流体云、YOYO 建议与超级岛复用「教程与诊断」COUI Sheet，分为使用教程和当前诊断，顶栏支持关闭、刷新。流体云页保留组件和重新同步，超级岛页通过一行选择 Shizuku 或 root，并提供焦点通知与显示设置。超级岛的教程说明即时发送预览，流体云的教程说明临时课程和观察时间。

签名包源码为 `1b385aae`。GitHub 2.0、版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 9 分 24 秒。归档包 `tmp/review-apks/SleepDown-2.0-GitHub-1b385aae.apk` 为 8,074,898 字节，SHA-256 为 `DB921DF631A0FC8262A7FD3081F24F0790C5A5DB64665B8385FD95E594E51A3D`。构建日志为 `tmp/sleepdown-notification-sheet-1b385aae-build.log`。

19:20 经 SDK ADB 37.0.1 的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读一致。点验整卡滑动、深拖后取消回位及通知设置入口。删除按钮高 72.5dp，截图中的底色宽度随拖动从 116px 增至 191px。Pixel 使用普通通知设置，厂商 Sheet 和系统授权流程待对应机型点验。日志及截图在主工作区 `tmp/nav3-qa/sleepdown-1b385aae-avd-*`。

18:57 先按用户要求将 `38f56444` 整卡滑动包覆盖到 USB OPPO PLJ110。19:22 同一手机覆盖 `1b385aae`，Android 17 / API 37，`3B15AE023YL00000`，用户 0。客户端和 5038 服务均来自 `D:/Android studio/AndroidSDK/platform-tools/adb.exe`，版本 37.0.1。两次回读的版本均为 GitHub 2.0、版本代码 36，base APK 哈希分别与对应归档一致。日志在主工作区 `tmp/nav3-qa/sleepdown-38f56444-phone-install.log` 和 `tmp/nav3-qa/sleepdown-1b385aae-phone-install.log`。

## 2026-11-11 课程安排整卡滑删与厂商通知设置梳理

课程安排的底色轮廓、分割线和表单一起横移。删除按钮随手势露出，高度为安排卡片的四分之一。共享滑删组件按入口选择卡片运动。用户确认采用当前效果。

签名包源码为 `38f56444`。GitHub 2.0、版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 7 分 17 秒。归档包为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-38f56444.apk`，SHA-256 为 `429327CB9D0F76C3BFA0852D1FB125EB95AB2D656A9E6F0F76E76CC14D77BAEB`。18:47 经 SDK ADB 37.0.1 的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读一致。

在合成课表的高等数学详情点验浅滑、删除确认和取消回位。删除按钮实测 60 × 72.5dp。对比截图，卡片右侧轮廓左移 141～142px，星期和地点文字左移 140px。截图、安装及点验日志在主工作区 `tmp/nav3-qa/sleepdown-38f56444-avd-*`，构建日志为 `tmp/sleepdown-course-slide-38f56444-build.log`。

通知设置梳理聚焦流体云和超级岛。建议由通知样式下的状态入口打开厂商配置页，首卡显示当前状态和下一步。流体云按组件、系统设置、同步与测试组织，超级岛按授权方式、焦点通知权限、显示内容与测试组织。源码核对发现超级岛测试会直接请求发送预览，现有配置说明沿用了流体云创建临时课程的等待时间。

## 2026-11-11 课程管理卡片与安排编辑

在独立工作树 `codex/restore-activity-navigation` 从 `6455e510` 续作。课程管理卡片在地点旁显示教师图标和姓名，宽度不足时换行。详情移除「原始安排」说明行，原始节次仍参与作息换算。课程颜色和周次由普通设置行打开调色板及周次弹窗，全部、单周和双周在周次网格上方独立排列。

上课安排复用融合滑删，按钮宽 60dp，高度为安排卡片的四分之一，最小点击高度 48dp。删除确认后移出草稿，单独删除时返回直接提交。另有编辑时可单独放弃其他修改，已确认的删除仍会提交。仅删除的写入在事务内校验原课程组并保留其余安排原记录。

签名包源码为 `be1d23e4`。GitHub 2.0、版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 11 分 37 秒。归档包为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-be1d23e4.apk`，8,074,898 字节，SHA-256 为 `BFDDEEC9FF7BDCD74C9EFF3321ED174A5CE7285A5E0E44CD2078F618BF2C0894`。构建日志为 `tmp/sleepdown-course-detail-be1d23e4-build.log`。

18:19 经 SDK ADB 37.0.1 同来源的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读 APK 哈希一致。最终包用完整合成课表核对教师和地点同排、无「原始安排」行，582px 安排卡片的删除按钮高 145px，点击取消保留安排。`5427edf7` 验证周次快捷项位于网格上方，确定更新草稿，放弃后保留原周次。`f1c8ef9b` 的合成课表验证滑删取消、一次确认后手势返回、放弃周次修改仍提交删除，以及删除最后一条安排只移除对应课程。截图及日志在主工作区 `tmp/nav3-qa/sleepdown-be1d23e4-avd-*`、`tmp/nav3-qa/sleepdown-5427edf7-avd-*` 和 `tmp/nav3-qa/sleepdown-f1c8ef9b-avd-*`。本轮以模拟器流程验证为主。

18:33 按用户要求将同一 `be1d23e4` 签名包覆盖到 USB OPPO PLJ110（Android 17 / API 37，`3B15AE023YL00000`，用户 0）。客户端和 5038 服务均来自 `D:/Android studio/AndroidSDK/platform-tools/adb.exe`，版本 37.0.1。实机回读 GitHub 2.0、版本代码 36，base APK 的 SHA-256 与归档包一致。日志在主工作区 `tmp/nav3-qa/sleepdown-be1d23e4-phone-install.log`。

## 2026-11-11 调休即时保存与课程管理详情

在独立工作树 `codex/restore-activity-navigation` 从 `1c84678a` 续作。调休新增、编辑和确认删除直接提交当前课表的调休字段，预览 Sheet 点「采用」成功后自动关闭。首页顶栏保留返回与标题，取消 Sheet 或删除确认时保留原安排。写入由 Activity ViewModel 持有，并沿用原事务的并发检查。保存失败时保留对应编辑或预览，删除行回拢。课表设置中作息副标题为「编辑课表作息和上课时间」。

获取调休使用 COUI 标准弹窗副标题及按钮槽。调休表单与日历切换时，正文留白计入同一尺寸插值，外部窗口保持固定底边。Pixel 10 Pro AVD 两段 432×928 录屏各操作两次展开和收起。旧版上沿采样一度越出稳定端点，新版 46 个可读采样均在 404–555px 的稳定范围内，录像和采样记录在主工作区 `tmp/nav3-qa/`。

课程管理内页采用 COUI 标准顶栏、分组、字段及周次选择反馈。用完整合成课表点验课程名称和颜色显示、星期及节次选择器、周次展开、新增安排和「删除安排」弹窗取消。删除操作纳入课程编辑的既有提交路径。截图为 `tmp/nav3-qa/sleepdown-8c6a88dd-avd-course-*.png`。

签名包源码为 `8c6a88dd`。GitHub 2.0，版本代码 36，`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 9 分 55 秒。主工作区归档包 `tmp/review-apks/SleepDown-2.0-GitHub-8c6a88dd.apk` 为 8,074,898 字节，SHA-256 为 `00C040571F90FF62049638032AE442D3A4E3F904DC6BCBAF92ED2BDE519E689C`。日志为 `tmp/sleepdown-instant-adjustments-course-detail-build.log`。

15:23 通过 SDK ADB 37.0.1 的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读 SHA-256 一致。调休新增和编辑后关闭重进仍可见，取消删除保留原条目，确认删除后重新进入已移除。实际获取 2026 年中秋、国庆，预览取消保留原 12 天，采用后直接退出重进可见 13 天。日志和截图在 `tmp/nav3-qa/sleepdown-8c6a88dd-avd-*`，本轮以设备流程验证为主。

按用户要求将 AVD 保持为全面屏手势。模拟器系统服务恢复后回到隔离用户 10，重新确认手势覆盖启用。此用户的系统初始化标记原为 0，导致系统强制显示返回键并拒绝边缘手势。补齐初始化标记后，调休页从左侧滑动可以返回课表设置，系统记录手势获准。桌面和应用底部均只显示手势条。[Android 手势设置实现](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/com/android/internal/policy/GestureNavigationSettingsObserver.java)

## 2026-11-11 调休表单、预览和侧滑删除

在独立工作树 `codex/restore-activity-navigation` 从 `8fc2db8d` 续作，签名包源码为 `379b9ecb`。新增和编辑调休沿用 COUI 弹窗、停课／补课分段和中文日期选择器。调休日期与原课程日期同组排列，补课与对应的原课程日期之间去掉分割线。获取节假日后以节日分组预览，可勾选停课、补课并修改原课程日期，摘要显示选中及覆盖的天数。预览和作息编辑复用同一 COUI Sheet 顶栏，左侧「取消」、居中标题、右侧「采用」。采用先写入草稿，主页面顶栏「保存」应用到当前课表。

调休列表和导入历史共用 COUI 融合滑删。拖动行脱离分组时，上下各让开 7dp，三段按手势过渡到完整圆角。日期留在原来的左边距，行内容裁在卡片内，删除区居中显示垃圾桶。浅滑闭盖，越过删除阈值先请求触觉反馈再开盖，取消后回拢。调休删除仍需确认及保存。

GitHub 2.0，版本代码 36。`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 9 分 20 秒。主工作区归档包 `tmp/review-apks/SleepDown-2.0-GitHub-379b9ecb.apk` 为 8,074,898 字节，SHA-256 为 `C92B8CC8302C6965C3C89D0D406A7670AD29BE8FEE4AD71AEA885B6DC379A0D4`，构建日志在 `tmp/sleepdown-adjustments-final-build.log`。14:40 通过 SDK ADB 37.0.1 同来源的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读 SHA-256 一致。OPPO 真机保持上一轮安装的 `68b3d148`。

模拟器通过实际 2026 节假日请求获取中秋、国庆。`ac044e40` 跑过预览取消、修改补课对应日期、采用和保存，以及确认滑删后保存并重开。`b9d99fb3` 核对预览与作息编辑两个顶栏的三个元素中心均为 `(92,152)`、`(432,152)`、`(772,152)`，点验勾选更新天数、采用更新草稿及取消保留原 12 天。`379b9ecb` 回测日期分组、预览取消、浅滑闭盖、越过阈值只发一次触觉请求且开盖，两个状态的删除区均无箭头。导入历史的露出、收回和打开原记录通过。模拟器记录了触觉请求，实际震感待真机点验。本轮以设备流程验证为主。日志及截图在主工作区 `tmp/nav3-qa/sleepdown-379b9ecb-avd-*` 和 `tmp/nav3-qa/sleepdown-b9d99fb3-avd-*`。

## 2026-11-11 课表作息、开启新学期和中文日期

在独立工作树的 `codex/restore-activity-navigation` 从 `b15c945b` 续作，签名包源码为 `68b3d148`。特殊课程、调休课表和作息合为课表设置的一组。作息按课表管理，保留常规作息和日期作息。新建与跨表复制都通过三步向导进入现有时间轴 Sheet，最终点完成才保存。跨表复制包括节次分段、常规作息和所有日期作息，使用目标课表的独立副本。

向导步骤居中，节数轮盘复用 COUI 分隔线，设置项使用 Kit 标准分组和整行按压反馈。时段起点使用独立的标准底部选择器窗口。复制来源说明走标准 COUI 弹窗。多选删除共用的顶栏标题居中。课表设置恢复「周日作为周首日」，并按用户原句显示非本周课程的说明。

「开启新学期」在学期开始日期下方。确认日期后，在同一事务内创建并激活「原课表名 · 新学期」。新表复制作息、调休和外观等课表设置，日期作息和调休保留原来的绝对日期。新表从空的普通课程与特殊课程开始，原表保留两类课程及原有作息。返回沿用首页的周视图切换路径，避免设置页在侧栏转场中重复挂载。课表共用日期选择器用简体中文配置和资源显示月份、星期和无障碍标签。

`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名，耗时 8 分 53 秒。GitHub 2.0，版本代码 36。签名包为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-68b3d148.apk`，8,074,898 字节，SHA-256 为 `C623D08C70CB5A6BBF23D504BABC674931E0637DB157A6C71CF115E8AAF42250`。构建日志在 `tmp/sleepdown-new-term-68b3d148-build.log`。

12:19 使用 SDK ADB 37.0.1 客户端及同来源的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读 APK SHA-256 一致。此前用户要求同步的 `187f2c4a` 已覆盖同一 AVD 和 USB OPPO PLJ110（Android 17，`3B15AE023YL00000`，用户 0）。最新包的后续点验使用模拟器。安装日志分别在主工作区 `tmp/nav3-qa/sleepdown-68b3d148-avd-install.log` 与 `tmp/nav3-qa/sleepdown-187f2c4a-install.log`。

12:31 按用户要求将同一 `68b3d148` 签名包覆盖到 USB OPPO PLJ110（Android 17 / API 37，`3B15AE023YL00000`，用户 0）。SDK ADB 37.0.1 客户端与服务端均来自 `D:/Android studio/AndroidSDK/platform-tools/adb.exe`，使用 5038。实机回读为 2.0、版本代码 36，base APK SHA-256 与签名包一致。安装日志在主工作区 `tmp/nav3-qa/sleepdown-68b3d148-phone-install.log`，实机界面留给用户试用。

签名包实测英文系统环境下月份、七个星期标题、月份切换按钮和日期读屏文本均为中文。取消后再次选择 2026-11-18 并确认，自动回到「凝光阅读验收 · 新学期」的第一周。新表保留 4 套作息和壁纸，课程管理显示空态，特殊课程为零。切回原表仍可见高等数学、3 条特殊课程和原开学日期 2026-11-09。

同包点验第三步三个设置行及其选择器。列表按压覆盖整行且放开后恢复。864×1856 截图里时段起点与复制弹窗底边同为 1737px，第三步打开子选择器前后同为 1697px。过程日志在 `tmp/nav3-qa/sleepdown-68b3d148-avd-new-term.log`，截图使用同名的 `new-term-*` 与 `placement-*` 后缀。前一份 `b42959d6` 签名包已跑过创建到时间轴保存、跨表复制、原表作息独立及周首日切换，日志在 `tmp/nav3-qa/sleepdown-b42959d6-avd-routines.log`。

`:app:testGithubDebugUnitTest` 的 3 项 Room 定向用例全部通过，覆盖新学期无效总周数不写入、空课程的新表激活、作息与调休复制、原表数据保留及已有跨表作息复制。测试日志在 `tmp/sleepdown-new-term-68b3d148-tests.log`。最终模拟器点验期间无新增应用崩溃。

## 2026-11-11 Nexio 作息编辑交互调查

用户将调查范围收口到编辑和保存的界面操作。GitHub 与 Gitee 的公开基线为 `d6744fbb`。[Nexio 作息编辑与保存交互](reports/2026-11-11-nexio-routine-edit-interaction.md) 按中文界面记录单套与多套显示、添加、弹窗确定、批量应用、保存与退出、删除和跨表复制。结论来自固定提交源码与文案核对。

## 2026-11-11 多选删除胶囊与作息归属方案

在 `codex/restore-activity-navigation` 从 `acf1046d` 续作，签名源码为 `b15c945b`。对照 ColorOS 17 便签的 `COUIBottomFloatingEditToolbar` 竖排单项宽度和图标间距。导入历史、课程管理及特殊课程共用的删除胶囊改为上方 24dp 图标、下方文字，宽度 148dp，高度跟随对应材质的 Dock。整颗胶囊保留原有点击和确认操作。

`assembleGithubRelease` 完成 R8、资源压缩、lintVital、打包和 V2 签名。GitHub 2.0 版本代码 36，主工作区归档包为 `tmp/review-apks/SleepDown-2.0-GitHub-b15c945b.apk`，8,107,666 字节，SHA-256 为 `A656AA4158C6373B0D10EB2A82E26B1796E75EDC53BFEC587C8072530D26A281`。构建日志在 `tmp/sleepdown-vertical-delete-build.log`。

02:59 经 SDK ADB 37.0.1 的 5038 服务覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，隔离用户 10），回读 SHA-256 一致。导入历史入场结束后长按多选两条合成记录，点击确认并取消，验证可点击区域 148 × 56dp、两条仍选中、退出多选后记录仍在。截图和日志在主工作区 `tmp/nav3-qa/sleepdown-b15c945b-avd-*`。

用户明确认可现有单套作息时间轴，要求整改多作息和跨表复用。以 Nexio 两个公开仓库一致的 `d6744fbb` 核对了节次归属、生效选择和整套复制行为。[多作息与跨课表复用整改方案](reports/2026-11-11-period-settings-simplification.md) 记录常规与当前生效的区分、复制单套和整套的边界、旧共享与备份兼容。本轮作息部分交付方案。

## 2026-11-11 2.0 课程多选与系统页面细节

接续独立工作树的 `codex/restore-activity-navigation`，从 `92b7b5ac` 到签名包源码 `b27dcd6b`。GitHub 版 2.0、版本代码 36。

特殊课程对照 ColorOS 17 便签的 `grid_item_note`、`main_activity_2` 和 `menu_edit_mode`。恢复双列瀑布流及时间、星期、位置胶囊，右下角按钮 56dp，距边和底部安全区 16dp。特殊课程和课程管理共用 20dp 卡片形状。两处长按进入同一多选界面，取消和全选使用 COUI 顶栏文字胶囊，删除操作高度和当前材质的 Dock 对齐。普通课程确认后在同一事务内删除选中课程的所有安排。特殊课程按稳定 ID 和原记录校验后在同一事务内更新。

用户手机相册里的日历「新建」截图与本机 `CreateEventOrTaskActivity` 的居中标题布局一致。新增特殊课程标题居中，两颗 60×40dp 胶囊距左右各 16dp。左侧取消，右侧完成，缺少名称或有效位置时禁用。已有课程编辑的右上角是删除图标，底部保存键在键盘之下，表单独立避让键盘。

设置首页状态栏回顶时，从列表实际位置同步展开大标题。取消搜索后，页面进度回到 5% 即恢复列表拖动，搜索胶囊的宽度和取消按钮仍可完成各自的动效。系统状态栏触发走受保护的 ColorOS 事件。金标的原 View 从按压前的画面开始形变，局部控件仍有跟手反馈。源 View 继续在原位置挂载，供开合复用。

作息 Sheet 去掉底部模糊。软件更新状态页在内容放得下时保持静止，日志仍可滚动。捐赠图与前卡间距 16dp，按主题选择赞赏码，浅色图使用用户从微信保存的 PNG 原件。导入页浅色轨道取 SecurityPermission 的 `color_segment_button_background`（`#E2E3E4`），以现有材质着色。

导入历史沿用 COUI-Kit 融合滑删，删除区宽度随手势扩展，图标与触区同步居中。对照 ColorOS 17 SystemUI `NotificationMenuRowItemLottieView` 的进度处理和原厂垃圾桶动画，使用应用图标的上下两个区域，桶盖绕右侧铰点开合 18°。长按历史卡片进入同一多选界面。多选时关闭滑删区，确认后一次提交历史索引并清理所选会话关联资源。单条滑删遇到写入失败会恢复卡片。

`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 与 V2 签名。按用户要求以设备点验为主，跳过单测。主工作区的签名包为 `tmp/review-apks/SleepDown-2.0-GitHub-b27dcd6b.apk`，8,107,666 字节，SHA-256 为 `EF6D0BC8328ED5E88A44536BD973E4B40D5634EEF273F991678C8084826A4ADD`。构建日志在 `tmp/sleepdown-history-selection-build.log`。

02:04 通过 SDK ADB 37.0.1 和同来源的 5038 服务，先将 `68f06da2` 通过 USB 覆盖到 OPPO PLJ110（`3B15AE023YL00000`，ColorOS 17 / Android 17，用户 0），APK 回读 SHA-256 为 `289EFE72FCDE291722065E709789E0E72A1650011F8A636D8C69B5CAAD618CDD`，与归档相同。随后手机断开，复查 5038、5037、USB 和 mDNS 均没有可用手机通道。ColorOS 金标开合及系统状态栏回顶待真机复测。

02:18 最新 `b27dcd6b` 覆盖后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10），回读 APK SHA-256 与归档相同。实测搜索展开后以 120ms 间隔输入可以收到文字，取消后立即拖动时搜索框位置误差不超过 4px，间隔 350ms 后的拖动会折叠顶栏。导入历史用隔离测试记录验证滑动融合和图标居中、长按多选、取消和确认批删、进程重启后仍保留删除结果、单条滑删，以及其余记录详情与 AI 输入框可用。日志和截图在主工作区 `tmp/nav3-qa/sleepdown-b27dcd6b-avd-*`。

同一 AVD 的先装包点验了完整合成课表上的课程多选、特殊课程新增和批删、编辑键盘盖住保存键、明暗赞赏码、导入滑块浅灰底和快甩切换。关键截图在主工作区 `tmp/nav3-qa/sleepdown-68f06da2-avd-*`，AVD 当前是独立测试课表配置。

## 2026-11-11 2.0 金标形变、导入边缘与作息卡片

在独立工作树的 `codex/restore-activity-navigation` 从 `df9461dc` 续作，签名包源码为 `a5b63a7f`。保留 GitHub 版 2.0 与版本代码 36。

实机确认早期 `b454fac0` 的加号、导入历史已进入原生宿主，关闭时却把被遮住的源窗口判为找不到按钮，显式选了系统横滑。修正后用持续附着的按钮 View 返回，稳定位置沿用原生注册，尺寸一致的位置变动才刷新 bounds。原生打开只取按钮区域，整页兼容转场截图延后到需要时准备。

复查 E 盘 ColorOS 17 日历与通讯录。日历 `MainCalendarFragment.n5` 传被点击 View、半宽圆角与实际底色。通讯录 `COUIFloatingButtonSeamlessImpl.setSeamlessBundle` 同样用原 View 和圆角，另有系统专用的弹簧参数。框架对 `viewWithAlpha` 源交叉淡化页面和按钮蒙层。SleepDown 的按钮像素已与底层合成，改为以实测按钮色走实色形变，由 SDK 从同一个 View 绘制。公开 SharedViewKit 路线继续使用设备的弹簧参数。现有按钮样式和兼容转场保留。

常规导入的分段保留跟手拖动、松手提交，快速滑动按 Kit 速度和减速距离预测落点。核对 COUI-Kit 已同步的 PR #21 与随后上游提交，未发现后续分段实现需要回接。口令预览延伸到手势栏底部，底部渐变模糊采样滚动内容。ColorOS 状态栏实际点击事件接到前台 Compose 纵向滚动列表。公共短页增加 Kit 的零滚动范围回弹。

更新说明一张卡随日志整体滚到顶栏下，展开高度随完整内容，滚动时渐变保护顶栏文字。作息 Sheet 的卡片采用蓝紫实色，时长文字按明暗调对比度，保留彩色时间条。最后一节和添加按钮按实际手势栏高度留白。通用设置恢复主题预览与「跟随系统」之间原有分割线。

`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 与 V2 签名。Windows 锁住原 Kit 中间产物，构建用临时 init script 指向同工作树的独立输出目录。构建日志在主工作区 `tmp/sleepdown-gold-solid-timeline-build.log`。本轮按用户要求以设备点验为主。APK 为 `tmp/review-apks/SleepDown-2.0-GitHub-a5b63a7f.apk`，7,921,518 字节，SHA-256 为 `C062F952FF7930FAEA5BF217686ADF06AF8748910607DD78C7C25406BF97F541`。

2026-11-11 00:08 经 SDK ADB 37.0.1 客户端及同来源 5038 服务，覆盖安装至 USB 连接的 OPPO PLJ110（`3B15AE023YL00000`，ColorOS 17 / Android 17，用户 0）与后台 Pixel 10 Pro Android 16 AVD（`emulator-5556`，用户 10）。两端回读 APK SHA-256 一致。安装日志在主工作区 `tmp/nav3-qa/sleepdown-a5b63a7f-install.log`。

后台模拟器以签名包点验主题分割线、蓝紫实色作息卡片、彩色时间条、Sheet 下拉保持打开、最后一节与添加按钮、节次及日期选择器。更新说明整卡滚过顶栏，展开、收起、再展开通过，短卡下拉有位移并回到原位。导入在分段交界线前快甩双向切换，慢拖保持当前分段。18 门合成课程预览滚动到手势栏下方，截图确认渐变。日志及截图位于主工作区 `tmp/nav3-qa/sleepdown-a5b63a7f-avd-*`。

OPPO 上已覆盖安装最终包。手机当时在使用其他应用，最终实色金标开合、快速设置及特殊课程原生路径、系统状态栏回顶留待真机点验。下一次可复用主工作区 `tmp/nav3-qa/Trace-PhoneNativeHandoff.ps1 -Source a5b63a7f`，同时记录真机开关中间帧与 SharedViewKit 日志。

## 2026-11-10 2.0 导入与课表设置精修

在 `codex/restore-activity-navigation` 的 `98514df7` 上续作，签名源码为 `d7bbc50d`。常规导入生成预览后，输入区与分段滑块作为列表头随课程一起滚动。短表单和历史空态、短列表使用 Kit 的零滚动范围回弹。分段拖动过程中持续跟手，松手后提交落点。历史卡片等宽，两侧边缘与右侧进入箭头分别对齐，高度由内容决定。日期、时间、来源分别使用课程管理的胶囊几何，长来源自动换行。详情仍用原对话。

AI 导入只在输入框上沿上升后覆盖内容时调整对话。长对话在中段以原阅读位置为锚点，短对话保留多余空白。Pixel 10 Pro 的 20 门课合成预览里，三处课程标题和输入提示均上移 568px。单门课历史详情的输入提示上移 568px，课程标题位移为 0。

通用设置移除明暗预览与跟随系统之间的线。小组件移除两颗操作按钮的照射阴影与两个滑块间的线。课表设置仅下移作息组标题 8dp，编辑按钮位置一致，节次列表保留时段和特殊课间标签。节次编辑接入 E 盘 COUI-Kit `8e64196c` 的 Sheet，关闭下拖和外部点按退出，移除原按钮飞入与页面缩沉。系统返回、取消及完成仍走作息草稿确认，退场完成后交接草稿。日期作息使用公共 COUI 分组、选择器与固定操作区。详细页标题为「课表设置」，设置首页入口为「当前课表设置」。快速设置弹窗统一上下内容留白。课程快捷弹层关闭提升卡片的轮廓光和跟手高光。

进入关于页主动检查版本，确认已是最新后更新卡内文案。整个版本卡能进入软件更新页，按住时沿用 Kit 弹簧的轻微缩放。模拟器已实际取得「已是最新版本」，点卡片空白处能进入更新页。

加号、统一导入和 AI 的历史按钮、快速设置详细按钮及特殊课程入口，使用已挂载的 View 向 SharedViewKit 注册。Compose 内容沿用原材质坐标，View 绘制实际控件图层，溢出的光影仍用同一层在原位置绘制。后台 AOSP 模拟器覆盖兼容路线，金标系统开合待支持设备验收。

`assembleGithubRelease` 完成 Kotlin、R8、资源压缩、lintVital 和 V2 签名。按用户要求本轮以模拟器实测为准，跳过单测。GitHub 2.0 版本代码 36，包为主工作区 `tmp/review-apks/SleepDown-2.0-GitHub-d7bbc50d.apk`，7,937,902 字节，SHA-256 为 `3DD0B3A59064E3291B8B6C733BEA2B65D459DE7E25A44482A2C8AAA5C44244B4`。构建日志 `tmp/sleepdown-history-aligned-2.0-build.log`。

SDK ADB 37.0.1 使用 5038，在 Pixel 10 Pro Android 16 AVD（`emulator-5556`，同机本地端点 `127.0.0.1:5557`）测试用户 10 覆盖安装，回读 SHA 一致。`d7bbc50d` 点验历史外壳和箭头对齐、胶囊换行、滑删露出与反向收回、打开详情，截图位于主工作区 `tmp/nav3-qa/sleepdown-20-d7bbc50d-history-*.png`。本轮还点验了 18 门课预览整页滚动、短页拖动回弹、导入按钮阴影、作息 Sheet 下拉保持打开和系统返回、节次时长与日期作息选择器、快速设置弹窗留白和详细设置入口、特殊课程入口、首页课程长按菜单。其余截图位于 `tmp/nav3-qa/sleepdown-20-import-settings-*` 和 `tmp/nav3-qa/sleepdown-20-bd78145c-*`。

2026-11-10 22:40 按用户要求将同一 `d7bbc50d` 签名包覆盖安装到 OPPO PLJ110（Android 17、API 37、ColorOS V17.0.0、用户 0）。使用 `D:/Android studio/AndroidSDK/platform-tools/adb.exe` 37.0.1 客户端及同来源的 5038 服务，经 USB 定向到 `3B15AE023YL00000`。安装返回 Success，手机回读版本 2.0、版本代码 36，base APK SHA-256 与归档包一致。实机操作留给用户试用。

## 2026-11-10 2.0 教务列表与二级页细节

在 `codex/restore-activity-navigation` 的 `ec4c6749` 上续作，签名包源码为 `86f3a6fd`。GitHub 渠道版本 2.0、版本代码 36。教务列表复用公共设置分组、行距和分隔线。对照 E 盘 ColorOS 17 Settings 的 `COUIAppListFastScroller`，采用 26 × 38dp 浮动滑柄，按住时放大并显示分组字母，停滚 2 秒后淡出。导入滑块到常规输入区为 16dp，教务悬浮搜索在安全区内下移 6dp。关于首图到 GitHub 分组及下个分组均为 16dp。

软件更新在同一张壁纸上用静态模糊渐变，模糊从底卡后方向上衰减。更新说明卡去掉内框。历史日志按版本独立布局，每行标题处理点击，展开状态按版本保存。模拟器重复展开和收起 1.2.7.1、1.2.7-r1，补测从列表顶端拖动右侧滑柄至 K–M 段，按住时截到 F 分组提示。

凝光和液态玻璃的首页 Dock 把已显示的原加号 View 交给 `home_dock_to_import`，软件 Canvas 取样用该 View 当前画面。单测验证了点击前已挂载的 View 与交接对象是同一实例。模拟器走 Legacy，ColorOS 真机金标效果待验收。通知预览等二级页悬浮按钮在跟手变形期间刷新材质取样，按变形后的坐标补偿底层位置。模拟器点验使用凝光，并截取通知按钮实际拉伸画面。

`assembleGithubRelease` 完成 R8、资源压缩、lintVital 和 V2 签名。原加号 View、SharedViewKit 后端和关于更新页合计 27 项定向测试通过。归档包 `tmp/review-apks/SleepDown-2.0-GitHub-86f3a6fd.apk` 为 7,921,518 字节，SHA-256 为 `81228141428FECECEAA93F6C2965F88A95477B71B421ACCC6D97C86280D8CDA5`。构建和测试日志位于主工作区 `tmp/sleepdown-2.0-coui-detail-polish-build.log` 与 `tmp/sleepdown-2.0-coui-detail-polish-tests.log`。

后台 Pixel 10 Pro AVD 使用 Android 16、SDK ADB 5038、`emulator-5556` 的隔离用户 10。签名包覆盖安装后回读 SHA 一致。截图和点验日志位于主工作区 `tmp/nav3-qa/sleepdown-20-polish-86f3a6fd-*`。

## 2026-11-10 2.0 版本候选与界面细节

在 `codex/restore-activity-navigation` 的 `584b284e` 上续作，源码候选为 `3dccfe22`。GitHub 渠道应用版本名改为 2.0，版本代码为 36。有效的 1.2.8 Beta 内容和后续改动归并到 [2.0 更新日志](../release-notes/v2.0.md)，与包内资源逐字节一致。仓库中的旧 Beta 说明保留。

关于首卡复用软件更新的蓝紫壁纸，按 ColorOS 17 Settings 的 `RoundRectDrawable` 使用 34dp 平滑圆角。开发者和仓库改为列表，GitHub 图标跟随副标题。致谢采用设置首页的前置图标列表。软件更新在同一壁纸上衔接状态卡和当前版说明卡，说明卡内可展开与折叠。两种卡共用 Kit 默认高光描边，操作按钮使用 Kit 触摸反馈。右上角菜单以原 196dp 扣去前置 20dp 图标和 12dp 间距，保留尾部留白及位置，点选即切页。

导入滑块按 ColorOS 17「隐私与安全」核查。Settings 入口通过 `oplus.intent.action.permission.PRIVACY_SETTINGS` 到 SecurityPermission 的 `PrivacySecuritySettingsDashboardActivity`。对应布局使用铺满宽度的 `COUISegmentButtonLayout`，`SegmentButton` 样式是 40dp 高、4dp 内边距，布局上下各留 6dp。导入页采用同一尺寸的材质分段条，两边与输入区和教务列表对齐。教务分段条随列表滚动，搜索维持悬浮。

导入历史滑删沿用 Kit Demo 的融合渲染与跟手位移。对照本地 ColorOS 17 SystemUI 17.99.02 的 `NotificationMenuRowItemViewParam`，删除操作按标准通知按钮的 60 × 68dp 和 24dp 静态图标实现。短滑露出，反向滑动收回，长滑在松手时提交，取消手势恢复原位。

17 项定向测试通过。签名构建在客户端断开后复用已完成的 Kotlin 产物，完整完成 GitHub Release、R8、资源压缩与 lintVital。V2 签名证书与上一版一致。归档包 `tmp/review-apks/SleepDown-2.0-GitHub-3dccfe22.apk` 为 7,921,518 字节，SHA-256 为 `D468AF606225B506FFD726386681DDDB83F492FAE3E47DCB2B77D26DF8EF4702`。构建日志为主工作区的 `tmp/sleepdown-2.0-privacy-swipe-resumed-build.log`。

后台 Pixel 10 Pro AVD 使用 Android 16、SDK ADB 37.0.1 的 5038 通道及隔离用户 10。通过本机 AVD 端点 `127.0.0.1:5557` 覆盖安装并回读相同 SHA，随后用 `emulator-5556` 点验。首次启动出现一次 MainActivity 焦点事件超时，重启应用后通过导入滑选、教务竖滚、历史短滑露出及收回、关于与致谢、当前说明展开与收起、菜单进入历史日志。864 × 1856、密度 320 的截图确认菜单从 x=440–832 收到 x=504–832，右缘一致。最终截图和实测日志位于主工作区 `tmp/nav3-qa/sleepdown-20-3dccfe22-*`。ColorOS 真机材质和系统动画待验收。

## 2026-11-10 COUI-Kit、统一导入与软件更新

在 `codex/restore-activity-navigation` 的 `0387d8f9` 上续作，候选源码为 `584b284e`。用 GitHub 插件核对 ItosEO/COUI-Kit 的 `main`，同步到 [`3463800`](https://github.com/ItosEO/COUI-Kit/commit/3463800923d62f5b8c3156f0ad96265a24170aa1)，包含分段控件 PR #21。合并实际 Kit 模块差异，保留宿主的融合采样优化、HD 指示器模式、整排起滑与松手提交。提交 `058f4f02`。

ColorOS framework 的 SharedViewKit View 重载要求 Activity Context。注册期间会用 `View.draw(Canvas(bitmap))` 取样。旧加号投影只有 Compose 硬件绘制指令，软件取样无法得到完整帧。凝光沿用已有加号 PixelCopy，将剪圆后的同一帧交给软件画布和 Legacy，保留硬件画布的实时 View。液态玻璃从原加号图层准备软件帧。源仍从 View 重载提交，返回读取该 View 的窗口坐标。增加路线的拒绝原因日志和软件 Canvas 回归。提交 `302a8f12`。

统一导入使用 Kit 的 32dp 紧凑样式，越过分段即切换，教务侧滑块作为列表头随内容滚动。普通和教务在列表顶部的起始位置一致，学校索引计入列表头。更新页共用首页凝光三点菜单的 196dp 宽度、轮廓、文字、跟手光及退场行为，保留「自动更新设置」「历史日志」两项，待退场完成后切页。提交 `666361dd`、`ca7582cf`、`584b284e`。

软件更新壁纸以 ColorOS OTA 17 的 `kv_bg_17` 为参考，通过内置 imagegen 改色。编码后的应用资源为 `app/src/main/res/drawable-nodpi/software_update_wallpaper.webp`，841×1870、24,646 字节。最终提示词如下。

```text
Use case: style-transfer. Recolor the supplied full-bleed portrait ColorOS wallpaper for the SleepDown software update screen. Preserve the original extremely tall portrait framing, the single translucent orb clipped by the right edge, its scale and exact position in the lower half, the smooth low wave, the dark diagonal band and all their silhouettes and negative space. Preserve the nearly black midnight navy upper 38 percent and dark navy at the bottom for legible white UI. Replace the saturated orange and yellow of the luminous ribbon and orb with luminous icy cornflower blue and a pale periwinkle edge, with lavender transitions. Keep subtle blue-purple gradients and an elegant moderately saturated blue glow. Preserve contrast and the velvety soft edges of the original, with a restrained dark cool SleepDown palette. Full bleed, no UI, text, typography, logos, extra shapes, ornaments, grain or borders.
```

最终候选的 48 项定向测试通过，其中应用 34 项、Kit 14 项。GitHub Release、R8、资源压缩、lintVital 和 V2 签名核对通过。包为 `tmp/review-apks/SleepDown-1.2.8-beta2-COUI-Import-OTA-584b284e.apk`，7,910,601 字节，SHA-256 为 `0AACD7292CA2F594C591FA6D42A2A5083D89A89694DECE52A48FA5673E597AB9`。构建日志在主工作区 `tmp/coui-3463800-import-ota-final-build.log`。

后台 Pixel 10 Pro AVD 使用 Android 16、SDK ADB 5037、`emulator-5556` 的隔离用户 10。最终包覆盖安装并回读相同 SHA。确认凝光下两个入口的滑块起始位置一致，滑选和竖滚可用，滑块滚出后悬浮搜索仍在。两个更新菜单项及返回通过。此前同 Kit 版本在宽屏通过整排起滑、反滑、竖拖和点击，在液态玻璃通过加号、切换教务和返回。设备恢复 864×1856 与凝光。截图与点验日志在主工作区 `tmp/nav3-qa/compact-*` 及 `tmp/nav3-qa/coui-3463800-hd-smoke.log`。模拟器记录 `supportedProtocol=0` 后走 Legacy，ColorOS 真机的金标开合待验收。

## 2026-11-10 软件更新底卡和关于页细节

以 `2de39897` 为基线。用户的 ColorOS 实机图显示手机软件更新使用全屏背景、居中品牌和底部状态卡。重新反编译本地保留的真机 OTA 17.0.3 APK，`FragmentBusy` 的 WebView 接收版本状态及两项操作，包内原生 `logo_area` 和 `version_layout` 属于其他布局分支。底卡以用户实机图测量，左右边距 16dp、内边距 24dp、底部安全区外留 20dp、按钮 44dp 高且相隔 8dp。宽屏保留独立头卡。手机品牌区把短版本号缩为 22sp，底卡保留完整版本。主操作是重新检查，查看更新说明打开安装版本对应的发布页。

按钮使用 COUI-Kit 胶囊、描边和跟手光。透明按钮按原版 `TYPE_CONTENT_TRANSPARENT_BUTTON` 的 25px 采样、叠加与明度混合实现。状态卡沿用 APK 内 `MaterialLoadingView` 的 20px 两层混色，在同一张应用头图上采样。壁纸、底卡与按钮分层绘制。左侧 GitHub 卡片改为「关于开发者」。

头图通过内置 imagegen 调整原图的银蓝和蓝紫。工作区资源为 `app/src/main/res/drawable-nodpi/about_sleepdown_hero.webp`，1280×640、23,676 字节。最终提示词如下。

```text
Use case: style-transfer. Edit the supplied original SleepDown card background with a restrained color grade only. Preserve its exact wide 2:1 framing, ribbon shapes and positions, soft gradients, highlights, fine detail and overall lightness. Keep the original calm silver-blue and muted periwinkle-lavender palette. Increase saturation very slightly in the existing blue and lavender midtones, roughly ten percent, and shift the deepest blue areas gently toward periwinkle. Keep whites and the pale center almost identical for interface readability. No added shapes, new lights, warm accents, bright purple, text, logo, or border. The result should be recognizably the same image at a glance, just a little more colorful within the existing cool palette.
```

最终 GitHub Debug 定向测试 4 项通过，覆盖底卡 44dp 高按钮、8dp 间距、当前版本说明回调、菜单与搜索。在本地渲染图确认底卡暗底和两颗按钮同帧显示。GitHub Release 完整构建、R8、lintVital 和 V2 签名核对通过，签名证书与前版一致。归档 `tmp/review-apks/SleepDown-1.2.8-beta2-OtaStatusCard-df6ba53e.apk`，SHA-256 为 `DF6BA53E3305610666E13E6B302D83B48912D3C111D1927693AF49E889526141`。预览与日志位于主工作区 `tmp/c17-about-device-20261110/`，最终设备材质观感待 ColorOS 真机验收。

## 2026-11-10 关于应用与软件更新

在 `codex/restore-activity-navigation` 的 `f23bba81` 上续做。对照 E 盘 PMX110 ColorOS 17.0.0.115 的 Settings（SHA-256 前缀 `D97DF8A92275`）及 OTA 17.0.3（`02D0A839B457`）。关于首卡以 `AboutDeviceOtaUpdatePreference` 的运行时布局为准，手机高 328dp、28dp 圆角，宽屏高 240dp、24dp 圆角。两侧各 16dp。40dp 胶囊随文字宽度，左右各 16dp，版本号和按钮文字分别为 16dp 与 14dp。头图和应用名使用 SleepDown 原素材与排版文本。

关于页并列个人 GitHub 与仓库入口，项目致谢行带 GitHub 图标。原独立更新日志行及重复源代码行取消。软件更新按 OTA `FragmentIdle`、`FragmentBusy` 与下载按钮的运行时设置对照，窄窗口为沉浸背景，宽窗口为 240dp 头卡。更新说明滚动，44dp 下载胶囊固定在底部，宽度按窗口为 296dp 或 280dp。下载进度读取当前发布版本的既有下载状态。

软件更新右上角的两项进入「自动更新设置」和「更新日志」。通用设置移出的自动检查与 Beta 渠道沿用原配置保存与偏好存储。手机从设置页返回时按实际 Beta 偏好变更重新检查，宽屏进入新详情时沿用对应详情栈。

GitHub Release 的 `compileGithubReleaseKotlin` 通过。GitHub Debug 的 AboutSettingsUiTest 与 SettingsSearchTest 共 4 项通过，覆盖两张卡的并排布局、40dp 检查按钮、菜单两条路线、搜索定位、296×44dp 下载按钮及单次下载回调。360dp 的本地渲染测得首卡 328dp 高、两侧 16dp。截图和构建日志在主工作区 `tmp/c17-about-device-20261110/`。ColorOS 真机视觉及真实下载待验收。

## 2026-11-10 助理卡轻模糊与巡检跟进

核对 E 盘流体云的 `CardBackgroundView` 和 `BackgroundUtils`。轻效果由 `livealert_effect_light.enable` 选中，原厂在系统窗口模糊中使用 100 档，再叠渐变蒙版，旧档为 540。两个系统档位和应用的局部 Backdrop 半径使用不同的渲染链路。按轻档思路调低今日助理卡的采样半径，凝光收起态 14 → 9 dp，展开态 18 → 12 dp。液态玻璃深浅卡片分别为 8 → 5 dp 和 10 → 6 dp。提交 `bd82530e`。

巡检以当前分支为准。手动浏览器和后台刷新均调用 `AutoRefreshWebSession.restore`，HTTPS 的缺失 Cookie 等待带 `Secure` 的写入结果再加载页面，恢复使用 `Path=/` 和仅当前域名的 Cookie。此路径已包含在 `dc252420`。教务胶囊的纯黑条件为 `geometryProgress < 0.04f`，修正已包含在 `3cb7285f`。学校真实首请求及 [#104 黑白屏](https://github.com/xiaomanjun233/SleepDown-Schedule/issues/104) 仍待带设备和日志复现。

[#103](https://github.com/xiaomanjun233/SleepDown-Schedule/issues/103) 由 `45609f7e` 修复。在同一条通知更新内刷新 smallIcon、超级岛深浅色的四个图片键及更新序号。使用原通知 ID 和 tag，保留课程、计时和其它图片元数据。刷新与课程通知发布共用锁，发布前也会核对当前图标，避免较早构造的通知在切换后覆盖新图。启动、离开应用、备份恢复和主题变化均使用相同入口。

`45609f7e` 的 GitHub Release 和 12 项图标定向测试通过。测试包括小图标已更新时修复四张旧图、深浅色、序号以及普通通知扩展字段。V2 签名包为 `tmp/review-apks/SleepDown-1.2.8-beta2-FluidCloud-45609f7e.apk`，7,853,520 字节，SHA-256 `1E37B3598400566B09428DA026C081A9A24E23ABBA4FEDA257293270BC233544`。构建日志 `tmp/assistant-surface-inspection-build.log`。小米系统上的超级岛显示待真机验收。

后台 Pixel 10 Pro 的 SDK ADB 5037、隔离用户 10 已覆盖安装并回读相同 SHA。使用完整的凝光阅读验收课表和同一张壁纸复核凝光与液态玻璃，测试后切回凝光。同壁纸下凝光卡片的背景差异较轻。截图在 `tmp/nav3-qa/assistant-blur-before.png`、`assistant-blur-after.png` 和 `assistant-blur-alternate.png`，日志为 `tmp/nav3-qa/assistant-blur-smoke.log`。

在同一后台模拟器从统一导入页进入 AI 教务浏览器，地址框取得焦点并接收了完整的测试地址。此用例停在输入阶段，日志为 `tmp/nav3-qa/edu-inspection-smoke.log`。

## 2026-11-10 统一导入与今日助理进度条

在 `codex/restore-activity-navigation` 的 `4003db61` 上完成。右下角加号打开统一导入页，左上返回、右上导入历史。「常规导入」和「教务系统导入」采用可点击或滑选的分段控件。教务沿用学校列表和悬浮搜索。添加单节课在首页「更多」菜单。

`home_dock_to_import` 的 SharedViewKit 注册使用窗口中已挂载的加号 View。原生 Dock 直接传按钮，Compose Dock 重放加号的现有绘制指令，返回时读取实际位置。缺少可用 View 或设备能力时走 Legacy。两种后端使用同一导入页及现有教务组件。

可在本地识别的口令粘贴后直接预览。通过文件选择器选择规范 JSON 或可本地读取的 ICS 会自动进入解析页并显示已校验结果。需交给 AI 的资料在解析页内确认后发送。写入课表沿用新建或覆盖的确认入口。普通导入成功后和 AI 导入共用历史，详情可用 AI 继续修改。历史最多保留十条，过期按已有设置。普通导入从此版开始记录。

进度条按用户指定的流体云播放器核对 E 盘 PMX110 `17.0.0.115` 的 `SystemUIPlugin.apk`（插件 `17.000.002`，SHA-256 前缀 `43FC34F7D4AA`）。解码 `res/OG.xml` 并追踪 `MediaPlayerSection`、`DirectionAwareSeekBar`、`Sc` 和 `C0361m7`。XML 写入 6dp 背景和 4dp 进度，构造函数统一使用默认 4dp。填充裁剪在轨道内，白色渐变最多覆盖轨道五分之一，圆头比锥光中心向前延伸 2dp。锥光在进度绘制后用 SCREEN 合成，低进度时收窄。插件的锥光 shader 与项目逐项核对，项目保留分母下限以处理透明像素。

深底按插件的滤色绘制锥光和 15% 白色底轨。浅底采用系统对应的 8% 黑色轨道，轨道内同样滤色，轨道外对同形尾光增加低透明度反差，以便在接近白色时也可见。低版本的径向近似收在光头后方。诊断使用的反编译输出放在工作区 `tmp/nav3-qa/coloros-progress-reference`。

导入提交 `3bff3630`、`7f44022a`、`d711d81e`，进度条提交 `a3b44b54`、`e390f7fb`、`f9b55a97`。导入链路的会话、历史与预览 36 项定向测试通过，实际 View 的 SDK 入参与回退由 SharedViewKit 后端测试覆盖。后台 Pixel 10 Pro AVD 使用 Android 16、SDK ADB 5037、`emulator-5556` 的隔离用户 10。已点验加号、滑选、悬浮搜索、口令自动预览和保存、普通历史的 AI 输入框、本地 JSON 预览与保存、历史重开，以及非标准 JSON 到达发送确认页。日志在工作区 `tmp/unified-import-verified-build.log` 与 `tmp/nav3-qa/unified-import-verified-smoke.log`。

`f9b55a97` 的 `assembleGithubRelease`、R8、资源压缩、lintVital 和 V2 签名通过。签名包为 `tmp/review-apks/SleepDown-1.2.8-beta2-UnifiedImport-f9b55a97.apk`，7,853,520 字节，SHA-256 `D850D1D9D39BD646C01D8FC15294067B601F77DF9F7C8BF8EBFD8943B846A20B`。后台模拟器覆盖安装后回读相同 SHA。核对普通历史已无空对话气泡，约 18% 的浅底进度可见圆头和轨外尾光。恢复完整课表后看到普通课、冲突课和特殊课程。构建和点验日志在 `tmp/unified-import-fluid-cloud-build.log` 与 `tmp/nav3-qa/unified-import-fluid-cloud-smoke.log`。ColorOS 实机的金标开合和进度条观感待验收。

## 2026-11-10 凝光设置顶栏性能

在 `codex/restore-activity-navigation` 以 `77ef05ee` 签名包对照。设置页大标题展开、未滚动时，渐变不透明度为零，旧包仍提交全分辨率横纵模糊。在两段各 1.25 秒的采样窗口中，课表进设置和设置回课表分别有 134、94 次 966×570 模糊图层绘制，最长渲染同步等待分别为 96.9、54.9 ms。

设置顶栏在背景透明时跳过整组绘制，并保持搜索胶囊从同一个父级采样。把折叠偏移、标题透明度和搜索进度读取移到测量、放置和图层阶段。渐变可见时仍按原半径、曲线和像素尺寸绘制，沿用现有标题、搜索弹簧和输入流程。

在同一次 Android 16 Pixel 10 Pro 模拟器启动中，使用 SDK ADB 5037、`emulator-5556`、隔离用户 10、864×1856、密度 320、有壁纸的凝光模式。沿用完整课表夹具，含 25 门普通课、3 项特殊课程及重叠课。按 `53bb2c6d → 77ef05ee → 53bb2c6d` 轮换同签名包，每包每个方向测四次。以下为 `gfxinfo framestats` 的 P95 毫秒数。

| 场景 | 原包 | 首个优化包两轮 |
| --- | ---: | ---: |
| 课表 → 设置 | 101.4 | 51.0／50.7 |
| 设置 → 课表 | 167.2 | 51.5／50.5 |
| 设置实际滚动并折叠顶栏，单轮 | 51.5 | 33.7 |
| 清应用着色器缓存后首次 Dock 切页，单轮 | 163.6 | 81.2 |

设置往返的 966×570 图层绘制均为零，最长同步等待分别为 21.7、24.3 ms。两包在未滚动顶栏状态的界面主体截图逐像素一致。高视口内的列表未实际滚动，相关日志行不计入滚动对照。将隔离模拟器视口临时缩至 864×1320 后，确认搜索胶囊中心由 y388 移至 y156，两包折叠态截图逐像素一致。搜索键盘、输入「AI」、结果和逐次返回通过，复测后恢复正常视口。

Dock 首开的 FrameTimeline 帧耗时 P95 为 115.2 → 56.5 ms，同轮触摸到首次呈现为 58.0 → 96.8 ms。两项指标分别记录。

在 864×1856 下，清应用着色器缓存再启动后，设置搜索首开 P95 原包为 61.2／58.9／50.3 ms，`53bb2c6d` 为 80.7／109.1／65.1／87.6 ms。慢帧出现在渐变首次提交，最慢样本有 64.9 ms 的 RenderThread 图层提交、100.5 ms 的主线程渲染同步等待及后续的驱动链接。恢复渐变输出的独立 Offscreen 图层对照包为 86.8／64.5 ms，与同次模拟器启动中的 `53bb2c6d` 65.1／87.6 ms 交叉，未稳定改善首开，因此保留 `53bb2c6d`。对照脚本首轮的额外切页回合未逐次验证实际页面，相关数字不计入对照。

同一个 `53bb2c6d` 包在 864×1320 下补测预先滚动显示渐变并恢复到顶，搜索首开 P95 为 179.0／56.2 ms，对照组为 70.9／76.5 ms。两次预先显示均在搜索点击前实际提交了渐变图层，点击后 350 ms 内的驱动链接降到 8／10 次，未显示渐变的一轮有效对照为 14 次。驱动工作提前仍未稳定降低搜索帧耗时。首开搜索留作独立待查项。

原始记录在工作区 `tmp/nav3-qa/glow-next-same-boot.log`、`glow-next-validated-scroll.log`、`glow-next-cold-repeat.log`、`glow-isolated-cold-rest.log`、`glow-gradient-exposure.log` 与同名前缀的 Perfetto 文件。

`53bb2c6d` 的 `assembleGithubRelease`、R8、资源压缩、lintVital 和 V2 签名通过。签名包 `tmp/review-apks/SleepDown-1.2.8-beta2-GlowToolbar-53bb2c6d.apk`，SHA-256 `1A77577667D9BBA40426FC95F7D2D4421D8590D36D4AA62E9B3B2C41E47BC999`，构建日志 `tmp/glow-next-53bb2c6d-build.log`。

后台模拟器覆盖安装后回读相同 SHA，液态玻璃的设置搜索、输入、结果和返回也已点验，完成后恢复凝光与完整课表。

2026-11-10 10:56 按用户要求，通过 Android SDK ADB 37.0.1 的 5038 USB 通道将 `53bb2c6d` 覆盖安装到 PLJ110（Android 17、API 37、ColorOS V17.0.0、用户 0）。安装返回成功，实机回读 APK 的 SHA-256 与签名候选一致。实机体验由用户试用。

## 2026-11-10 恢复 Activity 导航与凝光性能

用户已取消 Navigation 3 迁移并要求删除迁移分支。实施在 `tmp/nav3-baseline-37212b91` 的 `codex/restore-activity-navigation`，从 `37212b91` 恢复多 Activity。已带回教务列表逐校独立行、浮动搜索和底部渐变、HD 标签栏滑选及软阴影、右栏顶栏避让与渐变延伸。已删除 `codex/single-activity-nav3` 本地分支和工作树，GitHub 精确分支搜索为空。原 `codex/couikit-dialog` 的未提交修改保留。

浅色无壁纸在两种视效里使用更鲜亮的浅色底和单独计算的高对比度文字，特殊课程保持中性色并加软外阴影。凝光有壁纸课程卡恢复旧版下沿渐变，底端使用原滑杆强度，顶部为底端的 20%。对照用户提供的多课表截图仅检查课程卡样式。

液态和凝光在首页共用一个壁纸生产者及预滤采样器，采样键只包含实际位图、裁剪、壁纸模糊及亮度。液态继续绘制折射，凝光单独绘制原混色与泛光。凝光的稳定壁纸泛光用共享位图的仿射坐标直接采样，过渡和自定义实时源走原录制路径，浅色无壁纸泛光直接读底色。参考 Nexio 公开开发头 `master@8b767ed4` 的静态壁纸及实时浮层分流。COUI-Kit 公共 `main` 核对为已接入的 `261658dc`，PLJ110 上实装的 Demo 是 `0.0.1-alpha7`。参考 [Nexio 采样链路](https://github.com/HaoZai000/NexioSchedule/blob/8b767ed474c89be15edf9e0c14625971ed3e47c1/ui-shared/src/commonMain/kotlin/com/haooz/chedule/ui/components/SoftGlassSurface.kt#L146-L193) 和 [COUI-Kit 上游](https://github.com/ItosEO/COUI-Kit/commit/261658dc200c143c5ea883591662479344d25ba1)。

首页和 Dock 读取同一目的地。旧课表切页追踪的 Dock 选择回调不足 0.02 ms，RenderThread 图层提交及同步等待为主要开销。搜索和 Dock 改用双主体采样区并集，保留融球关系、混色、前景和投影，移除同步离屏预绘读回。中间包 `46bddc5f` 清应用 shader 缓存后 A/B 中，设置搜索跳过预绘的首开 P95 为 156.4→79.4 ms，RenderThread 驱动链接均小于 8 ms。

### 验证

使用 Android 16 的后台 Pixel 10 Pro AVD，SDK ADB 5037、`emulator-5556`、隔离用户 10、864×1856 与密度 320。经正常备份预览和恢复载入 18 周、12 节次、25 门普通课和 3 项特殊课程，包含重叠课与独立早读、午休及智能晚自习。课程、地点、教师和晚自习完整时段均已点验。

下表是同场景每条路线两轮 `gfxinfo framestats` 的 P95 毫秒数。凝光原包为 `bab944cb`，共享采样包为 `9dd12fad`。液态浅色特殊课程在 `77ef05ee` 单独复测。

| 模式与背景 | 课表 → 设置 | 设置 → 课表 | 课表 → 今日 | 今日 → 课表 |
| --- | ---: | ---: | ---: | ---: |
| 凝光，无壁纸 | 368.5 → 51.6 | 561.6 → 34.7 | 351.9 → 34.5 | 452.6 → 51.2 |
| 凝光，有壁纸 | 419.9 → 118.4 | 450.9 → 151.7 | 367.8 → 35.4 | 584.0 → 48.4 |
| 液态，无壁纸，特殊课程调整 | 85.4 → 69.1 | 123.4 → 85.6 | 67.6 → 67.8 | 104.0 → 85.2 |
| 液态，有壁纸，共享采样包 | 166.5 | 204.3 | 124.3 | 222.9 |

冷路径在测试用户内清应用 shader 缓存后启动。旧 `46bddc5f` 预绘开启与新 `9dd12fad` 的 `gfxinfo` 首开 P95，搜索 156.4 → 95.7 ms，Dock 126.0 → 113.2 ms。新包复开 43.3／96.2 ms，追踪中的预绘读回由每路 4 次降为 0。单轮触摸到首呈现未显示稳定提速。有壁纸设置往返的后续追踪仍有最长 97.4 ms 渲染同步等待。上述数字为模拟器结果，ColorOS 手感与帧指标待实机复测。

液态默认浅色无壁纸的特殊课程改成中性白至浅灰渐变、淡边光和软外阴影，纯色背景直接绘制，无需逐条模糊和折射。最终包复核早读、午休和晚自习，后者的时段在滚动后完整显示于 Dock 上方。关于 → 更新日志验证为独立 Activity，连续返回到关于、设置。HD 已验证从未选标签开始滑选、反向滑选和点击，右栏标题在折叠标签栏下方，展开侧栏后恢复普通顶端位置。教务列表向下滚到湖南师范大学可打开教务 Activity，浮动搜索随键盘抬升并接收输入，返回先收键盘。

原始记录位于 `tmp/nav3-qa/activity-final-glow-switches.log`、`activity-final-liquid-switches.log`、`activity-polished-liquid-light.log`、`activity-final-cold-9dd12fad.log` 与同目录 Perfetto 文件。

### 交付

`77ef05ee` 的 GitHub Release 构建、R8、资源压缩、lintVital 与 V2 签名通过。APK 为 `tmp/review-apks/SleepDown-1.2.8-beta2-Activity-GitHub-77ef05ee.apk`，7,837,136 字节，SHA-256 `30A62E9828E59F5516E608F933BF8EB33A95AF9ACD6A775518B38971F5288D53`。已在后台模拟器覆盖安装并回读相同 SHA，完成后切回凝光。

PLJ110 早先经 SDK ADB 5038 的 USB 通道覆盖安装了 `7e02ed33`。最终包签名后核对现有 5038、5037 的 USB、无线设备和 mDNS，只有后台模拟器在线，最终包尚未覆盖到 PLJ110。

## 2026-11-09 当前：凝光首开与融球拆解

在 `codex/couikit-dialog` 接续现有未提交迁移。按用户要求直接核查 E 盘 PMX110 完整包。设置与 Launcher 组件、Framework 和 `libhwui.so` 的反编译表明融球经 RenderNode 写入主体关系和材质，参数变化后再更新，原生材质滤镜按节点复用。应用内 Kit 分开记录融球材质、焦散、投影和采样，复用静态材质配置与 Mesh 规格。Dock 跳过隐藏附件预绘，保留可见主体预绘。首页背景共用一份场景记录，弹窗复用相同 Kawase 配方，窗口语义保持独立。

签名候选 `tmp/review-apks/SleepDown-1.2.8-beta2-COUIKit-cold-20261109-e1a9b810.apk`。完整 GitHub Release、V2 签名、Kit 13 项和应用 37 项回归均通过。Android 16 的 Pixel 10 Pro AVD 在 SDK ADB `5037 / emulator-5556` 上复测。Dock 同包连续点击 P95 从首开 258.6 ms 降到后五次 31.6–65.6 ms，后 3 次无驱动链接。搜索保留缓存重启 65.6 ms，清应用 shader 缓存后重启 121.6 ms。同机换包样本中搜索与 Dock 首开改善，Dock 复开和编辑器首开仍有慢帧。ColorOS 真机的 50 ms 指标待验收。见[报告](reports/2026-11-09-couikit-cold-animation.md)。

## 2026-11-09 当前：同步 Kit 上游并补齐编辑器页点和课程染色

用户反馈上一包卡顿仍未缓解，追加编辑器切页圆点、凝光课程卡渐变和助理收起态降低模糊，并要求先同步上游。GitHub 插件核对 `ItosEO/COUI-Kit` 的 `main` 到 `261658dc200c143c5ea883591662479344d25ba1`，较旧基线 22 个提交。临时克隆位于 `tmp/coui-upstream-261658dc`，核心 Kotlin 三方合并保留现有宿主差异。已接入 DynamicAnimation 1.1.0、滑条松手恢复、搜索主题染色和独立图标、色板及大标题／FAB／底栏 API。宿主仍使用旧图标兼容入口，可选图标模块及上游网站／Demo 未引入。详见[接入说明](../third_party/coui-kit/SLEEPDOWN_INTEGRATION.md)。

编辑器直绘和独立入口为公共页点传入表单下层 Backdrop。凝光课程卡复用现有底部染色渐变，课程色与峰值透明度仍受原滑杆控制。日视图助理收起态凝光 18→14 dp，展开为 18 dp。凝光编辑器的首页冻结层试验以指令回放代替整屏 Offscreen，设置搜索将 IME 避让限制在结果视口。同步后 Release Kotlin 已通过，正在执行签名包与同机对照。保留旧私有源码、用户改动及 `output/`。

## 2026-11-09 当前：融球整窗绘制、编辑器背景和 ART 冷路径

继续优化设置搜索、Dock 首次融球和首页打开／打断动效。内置 Kit 允许不透明根正文和 Dock 的完整背景重放录制指令，移除这两条路线的整窗离屏绘制。首页冻结清晰与模糊背景共用一次录制，模糊每轴三分之一采样且保留 22 dp 半径。融球预绘按窗口和材质配方复用。周数弹窗同窗试验中，窗口缓冲分配消失，但中位帧耗时上升，已撤回该试验。保留旧私有源码供比对、原工作树和 `output/`。

硬件加速 Pixel 10 Pro AVD 追踪确认搜索和 Dock 首次整窗离屏绘制 42／57 次降至 0。搜索捕获一次 195.1 ms 的 Kit `SearchBar` 即时编译，Kit 加入三条针对已测方法的基线规则。最终包强制处理包内配置前后，搜索首开 P95 94.7→54.8 ms，复开仍有慢帧。Dock 首开／复开 P95 43.8／20.6 ms，编辑器打断后重开最长 RenderThread 同步等待 19.3 ms。编辑器与周数弹窗首开 P95 仍为 132.6／129.7 ms，真机性能和观感待验收。

Kit 13 项、应用 32 项定向测试、商店 Release Kotlin 和 GitHub 完整签名 Release 均通过。APK `tmp/review-apks/SleepDown-1.2.8-beta2-COUIKit-perfprofile-20261109-45d09ec3.apk` 的 SHA-256 为 `45D09EC35D4A0F373ACD549D520986AE5F55AC3A5167F6B206573F313A54E280`，7,820,604 字节，V2 证书与上一包一致。R8 保留三条热路径规则，ProfileInstaller 和系统 `speed-profile` 对照通过。已上传 APK 并回读名称、MIME 与大小。[签名 APK](https://drive.google.com/file/d/1G5WvI1eH-B9lr5YeAB-_hqbY8Ti0fVus/view?usp=drivesdk) · [追踪记录](reports/2026-11-08-coui-glow-visual-followup.md)

## 2026-11-09 当前：凝光直绘、实景预绘和助理样式

用户指出凝光打断慢于液态、融球仍卡，追加日视图助理展开材质、锥光进度条还原和课程卡泛光横宽纵窄。编辑器在两种模式共用直接绘制和点击路由，个性化与编辑器共用原液态的内容交接比例。内置 Kit 精简双球 shader，并在空闲期用实际采样尺寸、下层场景和焦散预绘。助理展开使用收起态的 18 dp，锥光补齐原厂三条弹簧和低进度调制，课程卡泛光两侧各外扩 2 dp、底部外延收至 7.5 dp。

最新签名包 `tmp/review-apks/SleepDown-1.2.8-beta2-COUIKit-livewarm-20261109-f0cde239.apk`，SHA-256 `F0CDE239FA84AF9A611570E0645ABB06FB73986B2D09ADCD66EBB760D21A8547`，7,820,604 字节。GitHub Release、商店 Release Kotlin、Kit 13 项测试、V2 签名与 DEX 标记核对通过。已上传 Drive 并回读，仅上传 APK。硬件加速 AVD 上，两种模式均可打断重开，凝光编辑器最长等待 108.1→27.0 ms，搜索／Dock 首次 P95 为 95.9／67.7 ms。日视图已点验课时进度条和助理展开，返回先收键盘再回到卡片。搜索仍有个别慢帧，ColorOS 真机性能与视觉待复核。[签名 APK](https://drive.google.com/file/d/1hVHmQ9R7BicoxojkrDzLaD92N9EBKT3q/view?usp=drivesdk) · [追踪记录](reports/2026-11-08-coui-glow-visual-followup.md)

## 2026-11-09 当前：教务底部触摸与首页弹窗动效

用户澄清首页掉帧指打开弹窗和打断动画，融球入口为搜索与 Dock。列表视口退出浮动搜索框的触摸区域，模拟器点验最后一行打开教务浏览器及双适配入口。融球空闲期分两帧预绘真实材质，Dock 的动画值在布局与绘制时读取；Kit Dialog 反向从当前帧继续，编辑器用四档过渡模糊。Android 16 硬件加速 AVD 验证打开和打断重开，搜索与 Dock 首次 P95 从 456.2／395.5 ms 降至 122.4／58.5 ms，编辑器打断重开最长 RenderThread 等待从 90.5 ms 降至 41.9 ms。节次弹窗首次仍受缓冲分配和全屏图层提交影响。真机的 GPU 效果和性能待验收。详见[续修与追踪](reports/2026-11-08-coui-glow-visual-followup.md)。

签名候选 `tmp/review-apks/SleepDown-1.2.8-beta2-COUIKit-motion-20261109-c5d3312b.apk`，SHA-256 `C5D3312B51D98DBD8FB293B0A740305240553ED12187980971DEBAC0A4E1219B`，7,820,604 字节。GitHub Release V2 签名、APK 版本和私有材质标记扫描通过。融球、Dock 和共用窗口改动在项目内置 Kit，E 盘参考工作区仅核对。保留原私有实现供核对及未提交工作树，按用户要求仅上传 APK。[签名 APK](https://drive.google.com/file/d/1RzPzMi0MLLqpk-DUDj8SO0Qn0yiEew-q/view?usp=drivesdk)

## 2026-11-09 当前：文件夹材质、三处取色和融球冷路径

用户要求课程卡的模糊与描边参照桌面文件夹、底部泛光参照 Dock 加号，同时复查课程与个性化的两个调色盘及「从壁纸取色」，并追搜索框和 Dock 首次融球。源码已接入 Launcher 小文件夹混色和描边、加号泛光、共用色板与固定的壁纸取色动作区。Kit 双材料槽共用 shader 源码。硬件加速 AVD 的旧包搜索追踪记录到 RenderThread 的驱动链接尖峰，Dock 切页追踪主要是图层提交及部分即时编译。详见[续修与追踪](reports/2026-11-08-coui-glow-visual-followup.md)。

本轮 Kotlin、GitHub 签名 Release、商店 Kotlin 与 56 项定向测试通过。材质候选 `238dfae1` 已上传 Google Drive 并回读核对 7,820,604 字节，仅上传 APK。硬件加速 AVD 上，搜索和 Dock 首次驱动链接分别约 322 与 289 ms，再次约 20 与 6 ms。共享 shader 后冷路径仍可复现。个性化彩色调色盘及真实壁纸取色已覆盖点验。

## 2026-11-08 当前：凝光实装细节复查

用户追查描边与底部泛光、三处模糊、公共与菜单跟手光、编辑器／内层弹窗／首次融球掉帧、色板与分享排版、教务 WebView 顶栏与灵动岛，追加小组件设置页的分页点。保持 `codex/couikit-dialog` 原未提交改动与 `output/`。核对 E 盘系统描边类型和参数，修复透明轮廓输出、焦散合成、场景模糊和手势接线。课程编辑器恢复降采样，Dialog 保持开场采样网格；融合材质把屏幕光照计算移出绘制缓存回调。详见[视觉和交互复查](reports/2026-11-08-coui-glow-visual-followup.md)。

## 2026-11-08 当前：凝光运行路线迁移与审查

接续 `e2f1fe57` 与原有未提交适配。用户要求全版本退出凝光私有系统调用，并明确允许保留旧实现源码供核对。Android 14+ 改由 Kit 和公开 API 装配，API 26–33 用已有 Compose 路线，原偏好保留。E 盘已恢复并用于核对完整系统包与本地 Kit。用户授权将校验通过的本轮签名 APK 上传 Google Drive，本机只保留同次构建的 mapping 一份。详见[凝光迁移审查](reports/2026-11-08-coui-glow-migration-review.md)。

- 定向回归 Kit 13 项、应用 37 项均通过。GitHub 完整签名 Release 和商店 Kotlin 编译均通过。交付 `tmp/review-apks/SleepDown-1.2.8-beta2-COUIKit-20261108-54f6fbac.apk`，已从 Drive 回读核对文件名和 7820604 字节。构建日志为 `tmp/coui-migration-final-verification.log`。ADB 两服务无设备，实机光效和帧耗时仍待验收。

## 2026-11-08 当前：按钮渐变与菜单跟手光核查

接续 `95ab3c00`。用户提供多课表管理截图，追问按钮深色渐变及课程卡片迁移状态，追加菜单应有跟手光。保留 `output/`、版本与本地交付边界，不安装／推送／发布，不使用协作Agent。

- 普通主按钮恢复 Kit 默认填色；兼容请求显式 `translucentAccent` 才为有色浮动按钮采样，管理页分享／新建和 Dock 加号保留半透明模糊。管理页课表设置在 Kit 路线不再带旧纵向白色洗光／绕回旧原生按钮；黑底与投光纳入同一 underlay，预览和按钮留在源外。TextureView 投光是否进入真实硬件采样仍待设备确认。
- shortcut／三点菜单已有 Kit `TranslucentLarge1` 跟手光，没有证据支持调大强度或另加弹出闪光。本轮使用 Menu 现有诊断验证两主题按下、绘制请求、滑移后 CANCEL 和 UP；Robolectric不能验证真实GPU亮度，也未证明长按原触点跨Popup交接。课程卡片及通用材质仍未整体迁移Kit，不能声称替换完成。
- `1baf103f`：Release Kotlin 编译和 `GlowSystemMenusTest` 6项通过（5m33s，0失败／错误／跳过），日志 `tmp/coui-button-spotlight-tests-20261108.log`。完整签名Release通过（3m15s，R8／资源压缩／lintVital／V2签名），日志 `tmp/coui-button-spotlight-release-20261108.log`。详见[本轮报告](reports/2026-11-08-coui-button-material-spotlight-audit.md)。未再次同步上游，固定基线仍为 `520478b9`。
- 最新本地包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-button-material-20261108-96dd64b3.apk`，7,891,084字节、SHA-256 `96DD64B3E256D89D2AA6E852D63251903110E5C745D0D39AC45EC094B59DF98B`；同名mapping 163,127,483字节、SHA-256 `B6326AA4790921CD054FFE739FDBA0712BAF5660A09A9D3E453C3ACF2888977B`。原输出／副本一致，证书／版本／SDK已核对，源码 `1baf103f`。按授权删除上一份 `e4428ad8` 归档mapping，只保留本包对应mapping；旧APK及 `output/` 保留。未安装／启动／推送／发布。

## 2026-11-08 当前：右侧shortcut、菜单立即响应、共用卡顿调查

接续 `8d77ee47`。用户要求右侧课程shortcut右对齐、菜单点击不等待收回；追加无界首页顶栏模糊覆盖过大，并要求分别梳理AI输入／发送、教务搜索／底栏／灵动岛、周视图全屏AI及表头材质。随后明确掉帧与视效模式无关，要求检查此前是否归因错误。用户“继续”授权继续当前工作，未新增安装／发布／协作Agent授权。

- `0b5fffc4`：传递原 `request.pivotX`，Kit Menu新增AnchorEnd以保留课程左／中／右锚点和RTL；两个动作菜单立即提交一次，课程Controller为凝光动作跳过业务等待并在关闭时让出输入，但保留退出清理与取消语义。`f118f77a`：无界渐变正文尾部36→12dp，强模糊不再越过表头底部。
- 静态引用与diff检查通过，定向30项通过（Kit13＋应用17，4m25s，0失败／错误／跳过），日志 `tmp/coui-shortcut-immediate-tests-20261108.log`。包括右列锚点传递、立即执行且仅一次、取消和源卡材质恢复。完整签名Release通过（6m12s，R8／资源压缩／lintVital／V2签名），日志 `tmp/coui-shortcut-immediate-release-20261108.log`；保留 `output/`。
- 材质盘点见[本轮调查](reports/2026-11-08-glow-material-entry-audit.md)：通用NativeSurface仍只有旧ColorOS实现，非ColorOS凝光下不少表面会回退液态；设置骨架也由两种模式共用。不能把切换模式等同于切换全部渲染路径。已记录AI／教务／表头的材质、源、触控owner与分批接入顺序，尚未整体迁移这些入口。
- 共用性能线索包括Kyant生产源重复遍历、未冻结坐标回调使采样重录、32点渐进模糊后备链、整页快照／共享Morph。它们是源码调查结果，尚无本轮CPU／GPU耗时证据，不得声称主因或掉帧已修复；上一轮Kit测试不能代替共用路径验证。
- 本轮ADB首次提权枚举因自动审批额度用尽被拦截；上海时间08:31核对时间后重新审核成功，定向测试已启动。随后重新核对5037／5038均为SDK37.0.1服务，无USB或无线mDNS设备、未发现其他ADB服务。用户明确回复“暂时无法连接，先交付修正和材质梳理”；按此继续本地验证交付，本轮不再追问设备，不安装。未来设备可用时再比较同APK两种模式的FrameTimeline。
- 最新包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-shortcut-audit-20261108-e4428ad8.apk`，7,891,084字节、SHA-256 `E4428AD8B0399874F3E67846225F3B002D964F1B452E92368DE9D73F4AF70879`；同名 `-mapping.txt` 163,103,386字节、SHA-256 `C3A29CC8D0C29CECC2A05FE40B099BD0A139B074DEF94D3F0F73D54231EFFC51`。原输出／副本哈希及V2签名一致，内嵌源码 `a6163bc8`。已按授权删除上一份 `d5cf727f` 归档mapping，仅保留本包一份；旧APK保留。未安装／启动／推送／发布。

## 2026-11-08 当前续修：菜单字体／锚点与动画采样开销

用户继续反馈字体、外观、弹出锚点均不对，Dialog和动画严重卡顿。接续 `ac81aed0`，保留分支、版本、原尺寸、无分割线及仅本地签名APK／精确mapping边界。没有新增上游同步，GitHub固定基线仍为 `520478b9`；本轮直接核对本机上游装配和目标系统APK调用／资源。

- `350f6715`：两个入口继续用Kit Menu，通过样式恢复原生白光轮廓；普通字体实际为 `DefaultAdapter → couiTextBodyL` 的15sp regular。旧报告16sp对应固定字体分支，不能继续当普通默认。工具栏居中避让、课程逻辑起始边、上下8dp间隔，结合可见窗口／RTL／IME及长菜单滚动。
- `a8642f23`：完整窗口显式不隔离时，消费期间也使用Auto指令源，去除开窗额外整屏纹理；源／浮动材质／Dialog采样锚点只在实际几何改变时失效。Window属性实际变化才合并写入，背景Drawable随窗口建立；去除Menu重复离屏层。原模糊、混色、融球、阴影与运动算法不删改。
- 最终定向29项通过（Kit12＋应用17，4m20s），日志 `tmp/coui-menu-geometry-final-tests-20261108.log`；首次仅新增诊断断言误用了Compose策略字符串，已更正后通过。完整签名Release通过（5m50s，R8／资源压缩／lintVital／V2签名），日志 `tmp/coui-menu-geometry-release-20261108.log`。
- 最新本地包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-menu-geometry-20261108-d5cf727f.apk`，7,891,084字节、SHA-256 `D5CF727F636FF2212639B65BA190DB2765E70D7B922D5A7F53E59AE08345AC44`；同名 `-mapping.txt` 163,103,350字节、SHA-256 `65000215C70C719B46E51B820D4E3A7E538238F1F8909914DBCE810E873DAE87`。内嵌源码 `b9a34058`，原输出／副本哈希及签名核对一致。已按授权删除上一份 `b0c89f55` 归档mapping，当前归档仅保留本包的一份；旧APK保留。
- 5037／5038均核对为SDK37.0.1服务，无USB设备、无线设备或mDNS端点；无法测量本轮真机帧耗时，未安装／启动／推送／发布。不得把测试或Robolectric排版图当流畅度、GPU模糊或1:1视觉验收。详见[续修报告](reports/2026-11-08-coui-menu-geometry-render-cost.md)。保留未跟踪 `output/`。

## 2026-11-08 当前：恢复Kit菜单、原生遮罩与弹窗进入开销

接续 `c9108a33`，分支不变。用户明确纠正：使用COUIKit菜单，只改原版选中／遮罩行为，课程shortcut与右上角菜单没有分割线；追加课表设置顶栏太大、弹窗进入掉帧、“继续”以及“把多余的mapping删掉”。版本、minSdk和仅本地签名产物边界不变，不自动安装、推送或发布。

- 已删除自造 `SystemPopupMenu` 和旧定位测试，两个入口直接使用Kit `Menu`，保留196dp宽度和Kit外壳／材质。普通动作不设置divider或持久selected；沿用原图标和危险颜色，真实退场后再交接。
- 原生共享遮罩不是前轮8dp圆角近似：TouchRecyclerView在子项之后绘制；普通单行项整行高、水平8dp内缩、weight1。使用Kit胶囊Shape与共享进度，增加显式前景遮罩样式，仅用于这两个入口；抬手重新核对命中，移出／CANCEL不提交。
- 课表设置恢复84×38dp顶部按钮，凝光顶部留白12dp、标题18sp／下间距8dp；左取消／右完成及现有保存回调保持。Dialog动画值改为图层／绘制阶段读取，避免每帧重组窗口并写Window策略；模糊后端和时序不删减。
- 回退提交：`46e999aa`菜单／遮罩，`404bb5c2`紧凑顶栏，`e9c6410b`Dialog动画；19项功能回归通过，新增窗口动画诊断单独1项通过（1m40s）。前次诊断时序断言已修正为区分一次策略交接与每帧写入。截图已查看无分割线／前景遮罩和紧凑顶栏；完整签名Release通过（5m55s，R8／资源压缩／lintVital／V2签名），详见[本轮报告](reports/2026-11-08-coui-action-menu-dialog-correction.md)。设备GPU和帧耗时尚未验收。
- 最新包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-menu-mask-dialog-20261108-b0c89f55.apk`，7,891,084字节、SHA-256 `B0C89F55B79AAE499597C849F0D53603B35341146E0A926DBFB685FC0E32C9E1`；同名 `-mapping.txt` 163,130,863字节、SHA-256 `0CAC40D82680D308D26DCF391529134E4489B43121DD992615DD98F1A73F69CA`。内嵌源码 `e5c96943`，副本与原输出一致，身份／签名不变，未安装或发布。
- 用户明确授权删除多余mapping：先删除 `tmp/review-apks` 内10份旧mapping，新包成功校验后再删除上一份 `cb6af347` mapping，累计11份、约1.62GiB。归档目录仅保留本次新包对应一份精确mapping；旧APK保留，其他目录与桌面未清理。下方历史“mapping全部保留”记录已被该新指令取代。

## 2026-11-07 当前续修：顶栏材质、两个系统菜单与本地 Kit 分段

接续 `8821f771`，仍在 `codex/couikit-dialog`。用户明确“弹出菜单就是shortcut和右上角那个”，随后要求尺寸保留本应用原值，其他按系统调整，并指出本地Kit已新增滑块（本会话已明确指胶囊分段选择器）。本轮仅本地修改、提交和签名APK／精确mapping，不自动安装、推送或发布；版本 `1.2.8_beta2 / 36` 不变。保留 `output/`、其他工作树与stash。

- 修正下节首次接入方案：首页42dp／20dp图标保留，普通填色胶囊改为 Kit `TopAppBarButton`，使用系统20px模糊、混色、轮廓和工具栏反馈。新增局部背景条采样，包含页面前缀与原渐进模糊，文字／按钮在后绘制同级节点；不读取含自身的Dock整页源。
- 直接核对相册／天气实际 `RoundFrameLayout` 后纠正下节12dp结论：运行时覆盖XML，凝光最终28dp／2.5。系统菜单独立装配原白光描边与明暗线宽／透明度，196dp宽和原行尺寸、退出交接保持。
- 按用户指定补入本地 Kit 新增 `SegmentedControl` 三文件与依赖的弹簧边界API。来源HEAD `f8423c3`，组件当时未提交；来源哈希见接入说明。不是再次同步远端main，GitHub固定基线仍为 `520478b9`。旧组件缩为兼容门面，保留原宽高、仅指示器与抬手提交，不维护第二套输入和运动。E盘工作区只读。
- 回退提交：`a1c4614f` 顶栏／菜单，`09f0004b` 本地Kit分段；中间 Release Kotlin 编译通过（3m19s），最终21项定向回归全部通过（2m35s，0失败／错误／跳过）。顶栏诊断确认源录制、保留和采样；Robolectric未呈现浮动GPU表面，不能当作视觉验收。独立完整签名Release通过（6m56s，R8／资源压缩／lintVital／V2签名）。详见[修正报告](reports/2026-11-07-coui-toolbar-popup-correction.md)。
- 最新本地包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-toolbar-segment-20261107-cb6af347.apk`，7,857,748字节、SHA-256 `CB6AF34700A07364D9075730D442CBED28EBE49B66589AB6B17B5BCDFAB31F57`；同名 `-mapping.txt` 162,570,398字节、SHA-256 `143B931E7BCAAF67F6A13C84AC8CD147AA81551469D2F211386E98A9C7E323F0`。副本与同次原输出一致，内嵌源码 `888d5baf`，版本不变、V2证书 `0f2b50df…`；未安装、推送或发布。
- 本轮可见原用户指令只明确本地APK／精确mapping；下节桌面交付偏好未从工具回读的原消息中检索到，因此本轮先交付仓库忽略目录内产物，不自动删除或覆盖外部桌面文件。

## 2026-11-07 续：首页顶栏 COUI 图标按钮、系统菜单与桌面交付

接续 `d80a210e`，仍在 `codex/couikit-dialog`。用户要求继续收首页/课表顶栏图标按钮，并明确从本轮开始只把签名 APK 放桌面、mapping 留仓库；桌面只保留最新一个包，打下一个包后删除上一个（构建失败时保留旧包）。随后要求检查顶栏按钮采样源，并按相册/天气右上角菜单修复两个弹出菜单。版本、minSdk、签名和授权边界不变；未安装、推送、PR 或发布。

- `5a505ec8`：首页 `AppTopBar` 内独立图标按钮改走 `CouiHomeIconButton`，复用 `CouiCapsuleButton` 的 42dp 圆形表面、轮廓、按压、跟手光和禁用材质；浅色表面 `0x99F5F5F5`，深色 `0xCC262626`，选中态使用宿主主色图标。
- `LocalCouiHomeTopBarActive` 只在 `AppTopBar` 外层提供，添加/个性化复合胶囊、页面源卡和其他图标按钮保持原路线；液态/旧系统仍回退原生或液态。
- 顶栏采样源复核：`CouiCapsuleButton` 不接收 `CouiBackdrop`，只绘制自身 surface/contour/spotlight；顶栏按钮没有采样源，也不读取 Dock 整页源或形成自采样。顶栏背景仍由 `HomeTopGradientBlur` 消费 `chromeBackdrop`；未引入 `TopAppBarButton` 的额外整页源。
- `e43ab2ee`：按 `OppoGallery2`／`OppoWeather2` 的 `COUIPopupListWindow` 复核两个菜单。面板圆角由 28dp 改为 12dp（API35 系统布局为 9dp 半径变体），条目遮罩 8dp，顶部屏障 12dp；菜单宽 196dp／最大 256dp、条目 40dp、上下 8dp、左右 20dp、图标 20dp+12dp、正文 16sp regular、0.5dp 分隔线保持。课程 shortcut 改为菜单实际退出后再执行动作；溢出菜单取消选中触觉。详细证据见[系统菜单报告](reports/2026-11-07-system-popup-menu.md)。
- 验证：`GlowSystemMenusTest` 4 项通过（含顶栏按钮、shortcut 退出交接、overflow 退出提交）；正式 `assembleGithubRelease` 通过（8m31s，R8、资源压缩、lintVital、V2 签名）。APK `E5D9E435F2B2972298A150106679F173E4E6F95F814A47E511DE16542382C330`，7,841,364 字节；mapping `0134D29343C63AC6EEC0F238A707E747B24838B6BFAD556E7389C9BE6AB6CC8F`，162,254,434 字节；内嵌源码 `e43ab2ee`。
- 桌面（只保留 APK）：`D:\个人资料\桌面\SleepDown-1.2.8-beta2-couikit-menu-topbar-20261107-e5d9e435.apk`。上一套 `e60f0bee` APK 已删除；桌面没有 mapping。mapping 仅保留在 `tmp/review-apks`。下一轮构建成功并校验后删除桌面上的上一个 `SleepDown*.apk`。
- 详细记录见[首页顶栏报告](reports/2026-11-07-coui-home-top-bar.md)、[系统菜单报告](reports/2026-11-07-system-popup-menu.md)与[适配进度盘点](reports/2026-11-07-coui-adaptation-audit.md)。

## 2026-11-07 当前：凝光系统菜单、特殊选择器与详细设置布局

接续 `4e7a30c5`，仍在 `codex/couikit-dialog`。用户要求课程长按shortcut和右上角三点菜单接凝光系统原样式，明确不采用COUIKit Demo菜单外观与液态行为；追加详细设置按钮错位、胶囊分段系统对齐、课程编辑器/星期/调色板间距修复，以及月历不要标题。保持 `1.2.8_beta2 / 36`、minSdk26；继续仅本地提交和签名APK／精确mapping交付，不自动安装、推送、PR或发布。保留原有 `output/`、其他工作树与stash。

- 菜单用本地 `SystemPopupMenu`，独立装配系统196dp面板、28dp轮廓、16sp regular条目和锚点避让，只共享Kit基础材质／投影／弹簧，不依赖Demo样式默认值。三点菜单冻结本次动作列表，实际退出后提交，后台停止清理待执行动作；大屏保留完整动作集与真实矩形交接。课程shortcut继续原controller的源卡恢复／退出屏障。液态保留原菜单与Morph路线。
- 详细设置按钮已经实际复现并修复：16dp操作区留白、固定在正文滚动区之外；顶部取消／完成保持位置，真实按钮继续作为详细设置转场锚点。上轮隐藏按钮的测试已改为包含真实按钮。
- 公共Picker新增 `couiContentPadding`，自定义正文共用 `CouiPickerFormPadding`（24/12/16dp），清除旧微边距重复；星期默认一行七项，大字体按宽度换行，课程调色板自动按钮44dp。完整月历只保留自身年月导航，共享日期、课表开始日期和调休日期页均去掉外层标题。
- 胶囊分段普通表单用系统regular40dp，复合导航保留显式尺寸。补齐运动中指示器起拖命中、非拖动态标签缩放释放及已选无障碍点击；位置/宽高/橡皮筋弹簧和提交／取消语义保留。
- 回退提交：`58e7b911` 详细设置／课表月历；`ee16de53` 系统菜单；`f2a13030` 特殊选择器留白／其他月历；`82015f8e` 分段与迁移回归；`cd25da11` 菜单外观独立于Demo默认值；`5d7f7235` 主编辑器布局与星期交接核对。完整证据见[本轮报告](reports/2026-11-07-system-popup-menu.md)。
- 中间26项定向回归全部通过（4m24s），主编辑器／星期／调色板3项补充通过（1m40s），相关新布局图均已查看。最终源码 `5d7f7235` 的菜单／编辑器6项再次通过（1m34s），完整签名Release通过（5m52s），保留R8、资源压缩、lintVital与V2签名。构建/状态测试不能替代系统动态像素、模糊、触觉与真机性能验收；本轮未安装。
- 最新本地包：`tmp/review-apks/SleepDown-1.2.8-beta2-glow-popup-pickers-20261107-031cf109.apk`，7,857,748字节，SHA-256 `031CF109840BBC8319D44F598FFC93CAE4D3EAEDF75630BEF804219F1C09D08C`；同目录 `SleepDown-1.2.8-beta2-glow-popup-pickers-20261107-031cf109-mapping.txt`，162,147,478字节，SHA-256 `0CA22E87BD10EDFA98624CF231615765025E4F8F451015D4752E2C286CB8C9BC`。副本与原输出一致，内嵌源码 `5d7f7235`，版本 `1.2.8_beta2 / 36`，V2证书 `0f2b50df…`。前轮 `dad316ce`、`2a481549` 均为旧包，保留但不再作为当前交付。
- 适配进度已按实际代码盘点：公共控件与设置体系基本收口；剩余可见缺口集中在首页/课表顶栏图标按钮、学校搜索框、首页添加菜单/侧栏，QuickSheet 和卡片/页面指示器属于外壳或材质层，需先确认是否要求统一。完整矩阵和建议顺序见[适配进度盘点](reports/2026-11-07-coui-adaptation-audit.md)。

## 2026-11-07 前轮续作：以 COUI Demo 统一弹窗与采样开销

接续 `977e82f2`，仍在 `codex/couikit-dialog`。本地源码提交为 `a881c2fb`（分段回弹与逐帧开销）、`3287ea8b`（Demo 弹窗／选择器、按需采样与按钮材质）。用户要求 Dialog 尺寸、模糊、行为、普通选择器均以 Demo 为基准，修复导入按钮采样、导航区遮挡、分段还原度与 Dock／搜索／Switch 形变卡顿，并将强调按钮改为半透明模糊。最新明确例外是“课表设置弹窗可以保留原来的取消、完成按钮位置”：已保留顶部左取消／右完成及其既有保存语义。授权边界与版本不变：仅本地提交及签名 APK／精确 mapping，不自动安装、推送、PR 或发布。

- 以固定上游 `520478b9` 的 Demo 装配核对。普通 Picker 直接走 `Dialog`，特殊表单复用 Kit 标题和固定操作区；数字轮120dp居中，时分两列各62dp、高135dp、上下12dp，完整日期用 CalendarPicker。课表设置正文单独滚动、行反馈裁剪为胶囊。
- 撤销首轮 Dialog 纯表面源和内部按钮二次模糊，恢复上游 DialogButton；内部普通按钮／分段不再读取旧页面 Backdrop，完整窗口源仅供下一层弹窗。整窗源无消费者时直接绘制，凝光设置页移除多余 Kyant 正文录制；保留 SDF 融合、跟手光等视觉能力。输入表单独立处理 IME 与导航区交集，下层设置页失焦时不跟随键盘重排。
- 分段弹簧读取移至布局／绘制，补回高度回弹、边缘／中间项橡皮筋及触点标签反馈。Dock 加号与独立强调按钮用可选半透明材质，标准 Dialog 主操作保持 Demo 默认。
- 中间 Release Kotlin 编译通过；23项定向测试通过，0失败／错误／跳过（`tmp/coui-demo-alignment-tests-20261107.log`）。恢复顶部操作、行内距与诊断关闭后，13项迁移UI／保存交接回归通过（4m07s）；根据新布局图补齐顶部留白后，最终源码 `3287ea8b` 的4项嵌套日期／课表设置回归再次通过（3m03s），新图已查看。完整签名Release构建通过（5m55s），R8、资源压缩、lintVital及V2签名齐全；各命令与日志见[续作报告](reports/2026-11-07-couikit-demo-alignment.md)。
- 最新交付：`tmp/review-apks/SleepDown-1.2.8-beta2-couikit-demo-20261107-dad316ce.apk`，7,824,980字节，SHA-256 `DAD316CE5FDC7F0247D5F5611E9D38EE236425A6DF5C0DBD6C5EA1B732A2CD2A`；同目录 `SleepDown-1.2.8-beta2-couikit-demo-20261107-dad316ce-mapping.txt`，161,026,929字节，SHA-256 `BF4D87956C536AAD8C90EAA2E02F86590D54A8AD776E3384C9565CC83D823A5C`。两份副本与同次Release原输出一致，内嵌源码 `3287ea8b`，版本 `1.2.8_beta2 / 36`，V2证书 `0f2b50df…`。下面首轮的 `2a481549` 包为旧产物。
- 本轮 SDK ADB 5038／5037 均无设备、mDNS无端点；没有安装或真机帧耗时验收，Robolectric 图仅用于检查布局与状态。保留 `output/`、所有其他工作树与 stash。

## 2026-11-07 首轮：COUI 上游同步、Dialog／Picker 与颜色修复

本轮用户明确要求实现 Dialog 迁移计划，并追加采样层级审查、通知悬浮按钮布局、按钮主题色、首页长按管理按钮模糊、课程管理／导入历史深色卡片修复。基线 `61246c07`，当前分支 `codex/couikit-dialog`；版本保持 `1.2.8_beta2` / 36、minSdk 26。授权仅本地实现、提交及签名 APK／精确 mapping 交付，不自动安装、推送、PR 或发布。保留原有未跟踪 `output/`、其他工作树与 stash。

- 上游实际从 GitHub `ItosEO/COUI-Kit main` 获取并固定 `520478b9305780b078bed1096ce68f727c594f14`，以 `af952eb6` 三方同步运行源码、资源与许可证，保留宿主兼容及 Dock/Button 扩展，没有用 E 盘开发工作区代替上游。
- 本地回退提交：`a815ad9b` 上游同步；`5a43a77a` 胶囊分段组件；`f730e802` 按钮采样、布局、主题色与深色卡片；`3013f7b1` Dialog／Picker、命名草稿及宿主接入；`c6e62a5c` 首页和课表强调按钮显式主色角色；`e240e16d` 分段纵向手势取消。没有远端写入。
- 公共 Dialog 按所选模式分发：凝光 Android 14+ 跨品牌使用 Kit；液态保留原外壳和选择器。移除设置作用域强制 COUI 分支，标准 Alert、Input 和自定义内容均委托 Kit 窗口；操作区固定、实际退出完成交接，命名草稿由业务入口持有。凝光滚轮／完整日期使用 WheelPicker／CalendarPicker，保留原范围和保存语义。
- 采样审查：Dock 仍使用完整页面源和后绘制同级消费者，保留已验收参数；Switch／Slider 不增加页面采样。普通按钮使用调用方背景；Dialog 消费下层完整窗口，内部按钮／分段只消费纯表面 sibling 源，完整 Dialog 窗口源供下一层弹窗。同窗口源去重，空闲 Auto，Kit retain 管理实际消费。
- 已修复通知带徽标按钮异常撑高、按钮主色透明度及灰色主题角色、长按首页管理按钮漏采样。设置的透明 container 先合成到页面底色，再作为不透明 M3 卡片角色传出；导入历史去掉错误的二次透明度。课程管理与导入历史深色底色均走公共修复。
- 上游同步及中间接入 Release Kotlin 编译通过；19 项定向回归通过，命名草稿补充后 7 项迁移 UI 回归通过。最终 `e240e16d` 的首次串行验证在应用测试前因 Gradle daemon JVM 内存抖动中止，不是代码失败；随后以 `--no-daemon --max-workers=1` 完成正式构建（5m52s）。APK `tmp/review-apks/SleepDown-1.2.8-beta2-couikut-dialog-20261107-2a481549.apk`，7,808,596 字节，SHA-256 `2A48154923EDADA0E1BEE72BDE13AB577200D48875B397E96F601CB2ABD49C8D`，V2 证书 `0f2b50df…`；精确 mapping 同目录 `-mapping.txt`，160,979,778 字节，SHA-256 `1865F2C845510C1C83E07F34625BDD71800006356A32B4C62D67E3357C779302`。构建内嵌 revision `e240e16d`。最终 `CouiMigrationUiTest` 7 项通过（含纵向手势交接用例），0 失败／错误／跳过。细节与实际命令／日志见[本轮报告](reports/2026-11-07-couikit-dialog-migration.md)。
- 尚需真机验收本轮 Dialog／Picker、嵌套采样、按钮模糊、深浅卡片、分段动态效果，以及大字体／横屏／IME。Robolectric 图已核对通知按钮位置和高度，不能代替 GPU 像素、OEM 振动或性能验收。未安装或连接设备验收。
- 用户“继续”后已核对现有最终包，APK／精确 mapping 与 Release 原输出哈希一致，内嵌源码为 `e240e16d`，V2 签名及版本身份正确；完整定向集合 20 项再次通过（应用 17 + Kit 3，59s，`tmp/coui-dialog-final-tests-20261107.log`）。源码未变化，不重复构建。mapping 实际文件名为 `SleepDown-1.2.8-beta2-couikut-dialog-20261107-2a481549.apk-mapping.txt`。

## 2026-11-06 当前：COUI 组合底栏、Button 与深色跟手光

用户要求在 COUI Dock 迁移基础上，把底栏 FAB 加号键也换到 COUI-Kit，并降低深色模式跟手光浓度；随后要求按 Demo 写法把胶囊与 FAB 合成一个组合控件、接入 button 型控件，并把默认 Dock 略缩短。已从 `5ad124a9` 建立 `codex/couikit-dock-fab`；只做本地构建，不自动安装、推送、PR 或发布；未改课程数据或数据库。

- 新增 `third_party/coui-kit/.../navigation/CouiDockBar.kt`：胶囊 + FAB 双主体，`CouiFloatingRenderer.pair()`、`CouiFabDefaults`、`couiFloatingPair`；FAB 槽位 68dp→0、淡出、点击 bounds 和菜单返回由宿主管理。菜单内容抽取为 `CouiDockMenuContent`，独立胶囊与融合底栏共用。
- `CouiHomeDockChrome` 的加号不再创建原生 `NativeFab` 或 Compose 加号，改用 `CouiDockBar` 的 COUI FAB；点击仍用 PixelCopy 生成圆形返回层，菜单锚点/隐藏/返回交接保持。
- 融合：FAB 随 slot 左移进入胶囊，pair shader 在重叠时融合；本步恢复双主体融合，不改变既有菜单 host。
- 跟手光拆为浅/深：菜单 2.0/0.3，FAB 1.2/0.5（COUI 预设 `OpaqueSmall2` 1.0/0.15，`OpaqueSmall1` 0.6/0.5）。修正旧实现 `intensity=2f` 同时覆盖深色导致菜单深色为 2.0 的问题。
- 微调：FAB 采样模糊与胶囊一致（25px）；`CouiDockBar` 改为 Demo 式组合控件，宿主只传可见/启用/宽度和回调，槽位、淡出、0.5 隐藏缩放和 0.55s/0.65 弹簧都在组件内部；默认三项菜单 232dp。
- 新增 COUI Button：`button/CouiButton.kt` 提供文本 `CouiButton` 和内容槽 `CouiCapsuleButton`；`CouiTextKind.Button` 补齐；`CouiCapsuleButtonRenderer` 在凝光 + Android 14+ 接现有胶囊按钮，先 COUI、再原生、再液态；保留原生投光请求。
- 新增 `CouiValueSlider` / `CouiValueSwitch`：滑条保留 preview/commit/cancel、1.5% snap 吸附、14dp 轨道 marker 和垂直滚动让位；开关使用 Kit 44×24、宿主强调色和 compact 0.8 缩放。分发为 COUI → ColorOS → 液态。
- 参数和来源记录在 [本轮报告](reports/2026-11-06-couikut-dock-fab.md)；开关/滑条记录在 [Switch/Slider 报告](reports/2026-11-06-couikut-switch-slider.md)；Kit 哈希和接入说明在 `third_party/coui-kit/SLEEPDOWN_INTEGRATION.md`。
- 验证：`compileGithubReleaseKotlin` 通过；`:sleepdown-coui:testDebugUnitTest` 通过；定向 `ColorOsDockCompositionTest`、`VisualEffectsCapabilityTest`、`CouiValueControlsRouteTest` 通过。最终 `assembleGithubRelease` 通过（5m37s，R8、资源压缩、lintVital、打包与签名）。APK `tmp/review-apks/SleepDown-1.2.8-beta2-couikut-switch-slider-20261106-cb0b1670.apk`，7,692,584 字节，SHA-256 `CB0B16705491FE33C668B6BC163773B0BE07A19D0A322E170E8BC14E948EF7C5`，V2 证书 `0f2b50df…`；精确 mapping 同目录 `-mapping.txt`，156,296,338 字节，SHA-256 `5EC5CB90FD49054361D8BC2D04E0FD978F4A50098AE79C7D902CE34192AD688E`。构建内嵌 revision 为 `652ac337`（Switch/Slider 代码提交），其后的交接/报告文档提交不改变 APK。
- 尚未完成：真机核对双主体融合、0.5 缩放与 0.55s 弹簧、FAB 阴影、菜单返回位置、设置页收放、深色跟手光、232dp 菜单宽度、COUI Button 内容槽/轮廓/禁用态，以及开关/滑条的拖动、fling、snap、垂直滚动让位和 compact。没有安装、推送、PR、标签或发布。

## 2026-11-06 此前：COUI Dock 迁移与默认凝光

用户要求从 `d5176dc5` 建立独立分支 `codex/couikit-dock`，保留当前交接修改和本地素材；把反射加载的系统 `COUIBottomFloatingNavigationBar` 迁到 `third_party/coui-kit` 的独立导航胶囊，Android 14+ 使用新 Dock，加号保留现有实现、菜单和位置联动，本轮不绘制融合连接；同时开放跨品牌凝光模式、未保存偏好默认凝光、已保存选择保持不变，并交付本地构建产物。只做本地构建，不自动安装、推送或发布；未修改课程数据或数据库。

- 已从 `d5176dc5` 建立 `codex/couikit-dock`，包含 `Dock 迁移` 与 `默认模式调整` 两个提交；工作树仅余未跟踪 `output/`，不提交它。
- 新增 `third_party/coui-kit/.../navigation/CouiDockCapsule.kt`，来源为 E 盘 `CouiBottomBar.kt` 中间菜单主体，使用 `CouiFloatingRenderer.standalone()`、`CouiBackdrop`、`CouiFloatingSurfaces`、`CouiTouchMotion`/`CouiPressMotion` 和跟手光；不含附件、融合或安全区。文件哈希与来源见 `third_party/coui-kit/SLEEPDOWN_INTEGRATION.md`。
- `CouiFloatingMaterial` 增加 `sampleBrightness`，只压暗采样输入，颜色层保持；浅色壁纸 0.94，深色 1。`couiNavigationReleaseTarget` 修正为系统 CANCEL 不提交，拖回当前项不重复提交。
- 新增 `glass/HomeDockBackdrop.kt`：完整页面作为单一 COUI 采样源，Dock 是同级后绘制消费者；源位于既有 `screenGraphicsLayer` 录制范围，因此继续进入整页快照和转场。
- 新增 `feature/home/CouiHomeDockChrome.kt`：独立 Dock 宿主；加号优先使用现有 ColorOS 原生 FAB，否则使用现有 Compose 加号；设置页收起槽位、菜单打开时淡出并保留锚点。`NativeHomeDockChrome` 的路由为 COUI Dock → 既有原生 → 既有液态。
- 视效状态拆为凝光启用、COUI 可用（Android 14+）、私有 ColorOS 控件可用；模式选择不再依赖品牌、ColorOS 版本或实验渠道。默认凝光，已保存 `liquid_glass` / `coloros_glow` 原值保留。设置说明改为“凝光材质与触摸反馈”。
- 参数对照、系统/应用覆盖来源、Kit 映射和验证记录在 [本轮报告](reports/2026-11-06-couikut-dock-migration.md)。
- 验证：`compileGithubReleaseKotlin` 通过；`:sleepdown-coui:testDebugUnitTest` 通过；定向 `VisualEffectsPreferencesTest`、`VisualEffectsCapabilityTest`、`VisualEffectModeTest`、`ColorOsDockCompositionTest`、`SettingsHomeVisualTest`、`AboutSettingsUiTest`、`ScheduleDetailPageUiTest` 通过。最终 `assembleGithubRelease` 通过（1m57s，R8、资源压缩、lintVital、打包与签名）。APK `tmp/review-apks/SleepDown-1.2.8-beta2-couikut-dock-20261106-dbcd182c.apk`，7,676,200 字节，SHA-256 `DBCD182C9432E29B93E59F4F5580EAC0425F7CE3BDF8712BD8D3EF4B4903C7C6`，V2 证书 `0f2b50df…`；精确 mapping 同目录 `-mapping.txt`，SHA-256 `3119CF778BF941AE4F3C61DD15F062C055DC7567D1D6BFAEE88F5E01393378CA`。构建基于 `codex/couikit-dock` 两个提交，最终代码树与 APK 一致。
- 尚未完成：真机 GPU/阴影/跟手光验收；加号与胶囊的融合连接留待下一步；非 ColorOS 设备未迁移控件仍走液态材质。没有安装、推送、PR、标签或发布。

## 2026-11-06 此前：用户取消统一渲染迁移，回退并清理

用户明确要求“回到`d5176dc5`”，保留该提交已有的二级界面；随后要求撤回内容全部删除，并清理无用文件、中间包和日志。统一渲染、着色器及本轮COUI迁移任务已取消，不沿下方历史计划续做。当前分支仍为`codex/unified-coui-rendering`，HEAD为`d5176dc5c63133050905d17317f98b8c26751e4a`；除本交接记录外，受版本管理的源码和暂存区与该提交一致，没有提交或远端写入。

按用户“先装回去基线最后一个包”的要求，已重新覆盖安装`326fde9c`，即`tmp/review-apks/SleepDown-1.2.8-beta2-c17-about-widget-20261106-326fde9c.apk`。SHA-256为`326fde9cc64de04b41ed6a49f3a1a21304a39c663cdcf19f79cd5e98af5e1fa6`，V2签名通过，`1.2.8_beta2 / versionCode36`。SDK37.0.1客户端及SDK来源5038服务，USB目标`3B15AE023YL00000 / PLJ110 / Android17 / API37`，覆盖安装Success，手机实际APK哈希一致，更新时间2026-11-06 17:51:44（上海时间），保留应用数据、未启动。当前设备通道须下次重新发现，不能沿历史5037硬编码。基线APK、精确mapping和本地交付元数据保留。

用户明确不要恢复副本：本轮stash `27a2433894e209084587023404e554574968bdc6`、其独有的450个松散对象、两份回滚补丁目录、实验脚本、探测输入和失败包均已删除，不再有这轮恢复快照。第一阶段清理106个中间APK、463份日志、对应旧mapping、构建输出和旧缓存，文件总量约16.8GiB。其他stash、现用依赖、私有后端、签名/配置、用户素材以及基线包与正式包保留；未清空整个tmp，未改现用依赖源码。一次批量清理因自动审批担心rendering仍为源码模块而被拦截，核对当前settings已无该模块、目录只剩build后，采用仅删除构建产物的较窄方案完成。没有重新构建或运行测试。

用户追加清理确认废弃的旧分支、文件夹并检查C盘。第二阶段删除40个本地分支：39个提交均已进入d5176dc5，贡献流程分支的5个补丁均有等价实现；删除13个无独有修改的旧工作树（其中4个在C盘）和9个孤立名称目录。main、当前分支、rescue-import-materials和chrome-wallpaper-dark保留；未改远端分支。仍有独有提交的工作树保留，C盘coui-settings-min26的2项修改、native-card-light的1项修改核对仍在。另清理C盘29个构建/缓存目录、41345个文件和4998个旧空临时目录，3个占用中的临时项跳过。C盘可用从约5.14GiB升至7.24GiB。

用户曾要求把Codex图片、聊天及缓存迁往D盘，随后明确“先不迁移”。仅做过只读目录/进程与官方文档检查，没有创建D盘迁移目录、目录联接、后台迁移脚本或改变CODEX_HOME。保持暂停，不自行续迁。之后用户明确“图片可以直接删”：已删除`C:/Users/23085/.codex/generated_images`的1324个文件，约1.767GiB，C盘可用约9.02GiB；聊天数据库、sessions/archived_sessions、插件、现用运行时，以及项目`output/imagegen/sleepdown-about-hero-c17.png`和应用资源保留。截图存储页“其他”包含这些独立本地文件，不能把它整体认作可删缓存；本机大项还包括约3.4GiB的thread_history_1.sqlite。

全库Git校验曾发现历史提交56f7dde8的交接文档对象6320afc4a760bf1641327bf4c5afd54840061a25缺失。已用`git fetch --no-tags --no-write-fetch-head origin <精确对象哈希>`从现有远端取回原对象，不写分支或猜测文档内容；随后`git fsck --connectivity-only --no-dangling`通过。当前d5176dc5源码比对通过，唯一受版本管理的差异是本交接记录。

## 2026-11-06 此前计划（已取消）：保存 PR 基线并迁移统一渲染框架

用户在本轮明确要求：安装完成后保留现有更改并上传 PR，再以该基线建立可回滚的独立分支；统一 Kyant 液态玻璃与最新 COUI-Kit 的采样渲染链路，保留现有玻璃观感，布局共用、材质和触摸反馈区分；逐项核对凝光现有系统类，按 COUI 最新指南移植并推广到其他机型，缺失组件参考 E 盘 ColorOS 完整反编译包。用户最后明确覆盖了即时删除要求：原实现保留，等其明早核验后才逐步删除无用旧代码；已借用 Miuix 按实际用途保留。没有合并或发布授权，没有协作 Agent 授权。

当前已完成安装（见下节），正在将此前所有现有源码、测试和相关记录保存为 `codex/rescue-import-materials` 的 Draft PR，目标 main。原图 output、tmp、APK/mapping、设备截图、缓存、私有后端与凭据留本地。当前会话无 GitHub 插件工具，因此已向用户说明能力缺口，使用 Git credential helper 已有凭据和 GitHub 官方 API 处理 PR，不使用 gh，凭据只在内存。已 fetch origin/main，现有 HEAD `3cb7285f` 比 main 多一笔首页修复，作为当前基线保留。

后续分支计划 `codex/unified-coui-rendering`，必须从已保存 PR head 派生，先阅读 E 盘最新 COUI 文档/源码、当前 glass 与原生 ColorOS 调用。保留可回滚旧实现和切换能力；完成后交付新包与真实验证，不用纯本地渲染结果冒充跨机型 GPU 验收。

## 2026-11-06 续作：全称、GitHub 与全屏更新内页（已安装）

用户追加截图要求：关于头图写全称，下方不再使用应用名称/开发者双列，直接放个人 GitHub，正常纵向排版；查看日志与新版本使用全屏内页。现头图为“SleepDown课程表”，下方普通 COUI 行显示 `github.com/xiaomanjun233` 并打开个人主页；保留项目源码等其他入口。检查更新进入新增 `SettingsPage.SoftwareUpdate`，历史日志由 `SettingsPage.Changelog` 单独全屏呈现。已同时接入手机 SettingsDetailActivityHost 和宽窗口 SettingsScreen，保留原转场/返回栈；代理协议 ABOUT/CHANGELOG/DOWNLOAD 分别指向对应页面。

新版本页使用纯底、可滚动版本说明和固定在底部安全区上方的 220×44dp 主题色按钮，复用原 AppUpdateSession 与底部安装权限窗口。最终定向 About/Home 5 项通过，已查看真实 Native Graphics 栅格，日志 `tmp/c17-about-fullscreen-tests-20261106.log`。没有重跑无关套件。下方 21 项是这次全屏追加前的验证。

本轮重新枚举设备：SDK 37 客户端；5038 为 SDK 服务但无设备；5037 为 `D:\Oppo Connect\daemon\bin\adb.exe` 36.0.1 服务，USB 连接同一台 `3B15AE023YL00000 / PLJ110 / Android 17 / SDK 37`。两通道 mDNS 均无端点。未停止互联服务；隔离 ART 和覆盖安装均显式使用 SDK 客户端 `-P 5037 -s 3B15AE023YL00000`。新 Release `326fde9c` 已通过 ART（nd4，43 方法），覆盖安装返回 Success，设备 base APK 哈希核对一致，未启动应用。完整元数据 `tmp/c17-about-widget-delivery-20261106.json`。

本轮报告：[C17 关于、更新与投光修订](reports/2026-11-06-c17-about-widget-refinement.md)。18 项生产文件与资源构建前后哈希一致。完整 assembleGithubRelease 6 分 49 秒通过，APK 与精确 mapping 已保存于 `tmp/review-apks/SleepDown-1.2.8-beta2-c17-about-widget-20261106-326fde9c*`。新视觉与小组件投光尚待用户实机验收，未发布。

## 2026-11-06 C17 关于/软件更新、深色预览与组件光效（当前轮，验证中）

上一轮 `beb9347f` 已按用户“安装”要求，在 11 月 5 日 22:50 经 SDK 5038 / USB 覆盖安装到 PLJ110（Android 17 / SDK 37），Success 后读取已安装 APK SHA256 与交付包一致，未自动启动。元数据 `tmp/settings-art-crash-delivery-20261105.json` 已标记 installed=true。下方交付前“未安装”是历史状态。

用户新要求：读取相册截图对齐深色排版；视效说明用普通副标题样式；分隔线恢复系统原色；检查更新与关于页合并，参考 ColorOS 17 关于本机与软件更新页及按钮；生成头图；组件光效仍有问题并给出新截图。已读取手机最近相关截图与 E 盘 Settings 17 资源，另外只读拉取当前 com.oplus.ota APK 到 tmp 并解码资源。没有把截图、系统 APK 或反编译源码加入应用资源。

已完成源码（尚未通过本轮最终构建）：预览按原始 210×425px / xxhdpi 的 70×141.67dp 比例缩小并恢复选中强调色；Dropdown 说明显式使用 PreferenceSummary + onSurfaceVariant；分隔线恢复 outlineVariant（浅 #1F000000、深 #33FFFFFF）；首页关于行进入统一 About，移除单独检查更新行，搜索改“搜索设置项”及统一结果组/路径说明。原 About/Changelog 路由兼容保留，所有历史日志提取保留；新关于页为版本头图、40dp 检查入口、应用信息、日志、项目/隐私/许可/致谢。检查结果和版本说明在本页呈现，原下载/安装会话复用，下载按钮按 OTA 原始 220×44dp、14sp 和胶囊组织，安装权限仍走底部窗口。

用户已明确允许 API/CLI 并指定当前 custom 的 gpt-image-2.5-sunburst。已通过本机配置的服务确认模型并使用 imagegen 官方 CLI 生成成功（45s）；凭据仅在进程内存使用，没有输出。生成原图 `output/imagegen/sleepdown-about-hero-c17.png`（1774×887），项目资源 `app/src/main/res/drawable-nodpi/about_sleepdown_hero.webp`（1280×640，24,984 字节）；提示词 `tmp/imagegen-about-hero-prompt.txt`，日志 `tmp/imagegen-sunburst-about-20261105.log`。

组件截图显示圆角外露光与屏幕右缘硬切。原代码 cornerRadius 没有用于投光输入，AndroidView 软件截图又不包含 Compose 外层 squircle；渐隐矩形还延伸到屏幕外。现仅给投光输入加与预览相同的 squircle 掩码，并按实际窗口约束渐隐范围；显式固定横向变换中心。不修改原 RemoteViews、用户壁纸、预览保存或课程快照流，COE 本体与原版动效继续复用。增加对应像素/边界回归。

当前运行 `testGithubDebugUnitTest`，筛选 SettingsHomeVisualTest / AboutSettingsUiTest / ColorOsCardLightTest / ScheduleDetailPageUiTest / SettingsSearchTest，日志 `tmp/c17-settings-and-widget-ui-tests-20261106.log`。需要检查输出 `tmp/coui-visual-review-20261106/` 的真实栅格，通过后再 assembleGithubRelease、保存 APK+mapping 并复核 ART；本轮还没有新交付包。保留此前 PeriodSchemeEditor 的定向 R8 保护。当前仍是 codex/rescue-import-materials 大量未提交工作树，未暂存或推送。

## 2026-11-05 详细设置真实 VerifyError 与通知单行开关（当前轮）

用户要求先读取真实崩溃栈再修详细设置闪退，并按原版调整通知设置单行开关。已通过 SDK ADB 5038 / USB 连接 PLJ110（Android 17 / SDK 37），服务端来源和当前用户密钥核对通过。手机安装的仍是 `c9705f18`，读取的 21:31、22:06、22:09 三次崩溃均为 `VerifyError`：作息编辑器 `PeriodSchemeEditor` 的顶部间距加法将 Modifier 引用当作 Float，非此前本地测试的 Mesh 异常。

用同一手机上的隔离 DEX 验证器强制初始化作息编辑器类，旧包 `c9705f18`（bg4）与上一轮交付 `d83a1b0c`（jd4）分别稳定复现 `0xC5F/v0` 与 `0xC5B/v2` 类型错误。通过准确 APK、方法参数和 Compose 源标记定位；未用新 mapping 还原旧包。只在 `/data/local/tmp` 验证，没有安装、启动主应用或读取课程数据库。修复在 app/proguard-rules.pro 中仅禁止 `PeriodSchemeEditor-*` 方法优化，允许混淆和裁剪，未全局关闭 R8。后续 APK 须连同精确 mapping 本地保存，并通过同一手机的强制初始化校验后交付。

通知开关此前子 Switch 自带最小 48dp 点击区，再加父行 20dp 内距，单行被撑到 68dp。已按 E 盘实际 Demo 和 Settings 17 反编译改为整行唯一点击/无障碍 owner，共享反馈源，子开关只测量 24dp 轨道并保留拖动；目标普通单行 48dp，多行说明自适应，液态路径及绿色不变。

固定源码后，4 项 ScheduleDetailPageUiTest（包含真实通知页渲染、48dp 行高和标题/右侧点击各提交一次）与完整签名 Release 顺序通过（7m40s，244 项中 22 执行），日志 `tmp/settings-art-crash-and-notification-package-20261105.log`。已打开查看 `tmp/coui-visual-review-20261105/notification-settings-native.png`。最终 APK 在同一 PLJ110 的隔离 ART 强制初始化通过：`VERIFIED class=kd4 methods=43`，`tmp/settings-art-active-verify-fixed-20261105.txt`；不是只凭 Robolectric 或构建结果宣称修复。

新包 `tmp/review-apks/SleepDown-1.2.8-beta2-settings-crash-notification-20261105-beb9347f.apk`，8,180,451 字节，SHA256 `beb9347faff27011f5acf34ac796eabf6d86cba5d01ea5aab66c5a7315c35f43`，`com.xiaomanjun.sleepdownschedule / 1.2.8_beta2 / 36`、minSdk 26。复制后哈希一致，V2 证书仍为 `0f2b50df…`，保留 R8、资源压缩、lintVital。精确 mapping 与 APK 同目录同名 `-mapping.txt`，map id `7f43fffc…`，摘要 `tmp/settings-art-crash-delivery-20261105.json`。已清理手机本轮五个 /data/local/tmp 测试文件；没有覆盖安装、启动主应用、访问课程数据、上传、暂存或推送。原始诊断、APK 单类反编译和验证器均在忽略的 tmp 中。详见 [本轮报告](reports/2026-11-05-settings-art-verify-crash-and-switch-height.md)。`d83a1b0c` 已确认仍存在同一 VerifyError，不能再作为闪退修复包；本轮通过的是设备字节码校验，尚未覆盖安装后点击整条路线验收。

## 2026-11-05 首页分类与 Popup 细节续修（当前轮）

用户在 `c9705f18` 包后要求：关于应用入口下方线右移、分隔线更淡；Popup 恢复原改版 Miuix；液态开关保留原绿色；深色模式参考系统设置；设置弹窗不居中；首页不写分类名。已按这些要求完成源码：保留 COUI 页面和 Item，下拉面板恢复 `miuix-local` 原 Morph / 玻璃 / 滑选并补齐透明本地 host；首页去掉三个分类标题保留分组，头部线 88dp、其他图标行线 56dp、全部设置线 12% 前景；液态开关恢复默认绿色；预览按系统节奏和可用列宽排布、改 COUI Radio；ContentDialog / Alert 改 Bottom，关闭交接等 250ms 系统倍率动画。未改其他活动功能、数据或 E 盘资料，也未继续猜调 Widget 光区。

9 项定向回归已通过（2m25s，0 失败/错误/跳过），包括 SDK 26/35 详情、作息下拉、日期底部 Window gravity、Popup 重开/点击空白关闭/再选择，以及首页颜色/轮廓/行高/分类消失/首条线新缩进与淡色、预览手动选择保存。已实际打开原生/液态首页、通用设置预览及原 Miuix Popup 的 Compose Native Graphics 栅格，仍不作为手机 ROM 字体和硬件材质验收。图在 `tmp/coui-visual-review-20261105/`，验证日志 `tmp/settings-refinements-verification-final-20261105.log`。详见 [本轮报告](reports/2026-11-05-settings-popup-and-home-refinements.md)。

最后核查将首页“检查更新”弹窗 host 移入设置内容作用域，独立首页也读取该页主题和 Backdrop；中间 Release 已停止，补齐后固定源码顺序重跑上述 9 项回归和完整签名 `assembleGithubRelease`，全部通过（11m12s，244 项中 27 执行），日志 `tmp/settings-refinements-final-package-20261105.log`。构建前后 10 个设置源码哈希一致，保留 R8、资源压缩、lintVital、GitHub 金标与既有 V2 签名。

新交付 `tmp/review-apks/SleepDown-1.2.8-beta2-settings-refinements-20261105-d83a1b0c.apk`，8,164,067 字节，SHA256 `d83a1b0cc96d67de63d452a853286674741bb1fecdf9bc5ff826e8e2910c9b5f`，`com.xiaomanjun.sleepdownschedule / 1.2.8_beta2 / 36`、minSdk 26。复制后哈希一致，V2 校验通过，证书仍为 `0f2b50df…`；摘要 `tmp/settings-refinements-delivery-20261105.json`。`c9705f18` 为本轮修改前的历史包，不应作为本轮交付。包来自完整工作树，当前仍是 `codex/rescue-import-materials` 大量未提交改动，未安装、启动、上传、暂存、提交或推送。手机实际字体、玻璃效果及旧闪退同源结论仍未实机确认。

## 2026-11-05 用户截图纠正（当前轮）

用户已否定 `51121cf6` 包并给出三张截图，明确指出圆角、布局仍不对，要求按各页面用途分析，必要时反编译 ColorOS。此前仅通用容器与测试结果不足以证明视觉正确。已读取 E 盘实际 Demo 的 Settings 专用装配和现有 Settings 17 完整反编译资源/Java；没有修改 E 盘或上传系统源码、用户截图。

本轮纠正：设置卡片从通用 #333 容器改为 #1AFFFFFF 叠黑；卡片原生/液态共用普通 COUI 24dp/2.5 轮廓，库 Group 只增加 Shape 参数，默认 Demo 的权重 3 不变；首页行 52dp、二级普通行 48dp，首页分隔线起点 56dp；头部图标槽恢复 56dp、版本在标题下方；数字字段收为 64dp，液态搜索补回真实 16dp 边距，首组间距 12dp。原业务功能图标、保存、导航和主题强调色保留。

已输出并实际查看 Compose 首页（原生/液态）及二级页栅格；渲染结果揭示了搜索边距和数字字段挤压，已继续修复。固定最终源码后，5 项页面/栅格回归及完整签名 `assembleGithubRelease` 顺序执行通过（8m58s，244 项中 35 执行）。验证涵盖卡片 RGB、普通轮廓内外采样点、首页 52dp、图标/版本排版、数字标题单行、详细设置滚动和作息/日期提交。图在 `tmp/coui-visual-review-20261105/`，对照明确标注非实机；ROM 字体/硬件材质及手机整体视觉尚未验收。新报告见 [截图纠正](reports/2026-11-05-settings-screenshot-correction.md)。

新交付 `tmp/review-apks/SleepDown-1.2.8-beta2-settings-visual-20261105-c9705f18.apk`，8,230,175 字节，SHA256 `c9705f182de18d878bcc911e24975b4e6ed442a2be2ad7d97a5a18eec52f7385`，`com.xiaomanjun.sleepdownschedule / 1.2.8_beta2 / 36`、minSdk 26。保留 R8、资源压缩、lintVital 与既有 V2 证书 `0f2b50df…`，新旧 APK 和 classes.dex 哈希均已区分，复制后校验一致。构建日志 `tmp/coui-screenshot-final-package-20261105.log`，摘要 `tmp/coui-settings-visual-delivery-20261105.json`。包来自完整工作树；未安装、启动、上传、暂存或推送。`51121cf6` 不再作为当前交付或验收结果。

## 2026-11-05 全面 COUI 设置替换与详情崩溃排查（优先于下方旧记录）

用户否定下方 `be9e2fa2` 包，明确“直接移除原来的 miuix 二级页，全面换用 coui”，并报告当前课表详细设置闪退，要求先看代码。后续要求：液态设置搜索使用教务样式但位置不变，COUI 控件跟随应用主题色；保留业务功能、保存语义、首页悬浮搜索和 Rounded 功能图标。

本轮已删除旧设置首页/平板详情/Activity 详情的 Miuix 页面实现及嵌套 Scaffold，直接使用 COUI Scaffold、Item、Menu、Dialog、WheelPicker。设置搜索与教务共用 `LiquidSearchStyle`；强调色接入宿主主题。小组件已修正“传入 receiverBounds 却仍按卡片 1.2 倍裁切”的实际边界缺口，继续使用系统 COE 光效。保留设置以外功能的 Miuix 依赖及兼容主题，不修改用户数据。仍在 `codex/rescue-import-materials` 大量未提交工作树中续作，没有暂存、推送或修改 E 盘源码。

扩展详情测试后复现 COUI Mesh 阴影创建异常。Robolectric 4.16.1 缺少 MeshSpecification 原生 shadow，因此不能认定与手机闪退同源；内部组件入口已定向保护初始化的 IllegalArgumentException，记录诊断并保留按钮/菜单交互，支持 Mesh 的设备继续原 renderer。14 项定向回归及 Release Kotlin 编译通过（8m10s），日志 `tmp/coui-shadow-guard-verification-20261105.log`。此前 USB/5038/5037/mDNS 均无目标，用户明确要求先看代码，本轮未继续等待设备、安装或启动。详情见 [本轮报告](reports/2026-11-05-coui-full-settings-replacement.md)。

最终完整 `assembleGithubRelease` 已通过（8m04s，195 项中 34 执行），保留 R8、资源压缩、lintVital、GitHub 金标与既有 V2 签名。交付 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-full-20261105-51121cf6.apk`，8,230,175 字节，SHA256 `51121cf6be116aef0c544fdb6a67cc5bae63d6de0ed213e1caabb78650faffde`，`com.xiaomanjun.sleepdownschedule / 1.2.8_beta2 / 36`、minSdk 26，证书仍为 `0f2b50df…`。复制后哈希一致，构建日志 `tmp/coui-full-release-package-20261105.log`、摘要 `tmp/coui-full-release-delivery-20261105.json`。该包来自完整工作树，包含此前活动功能；未安装、上传或发布，手机闪退与视觉尚待实机确认。不要再将下方 `be9e2fa2` 旧包作为当前交付或验收结果。

## 2026-11-05 COUI 设置签名 Release 已打包交付

用户在本地修复交付后追问“包呢”，已基于当前完整工作树完成 `assembleGithubRelease`，包含本轮设置 / Popup / 小组件投光修复以及此前已有活动功能，不是独立 PR 验证包。没有新增安装、发布或上传指令。

首轮 4GB 堆构建在 R8 阶段发生 JVM native malloc 内存不足，未生成新包；原 12:57 APK 已保全为 `tmp/review-apks/SleepDown-before-coui-audit-20261105-125721-d531348b.apk`，不得当作本轮结果。诊断确认只有一个 2GB Gradle 守护进程处于 IDLE，已正常停止以释放内存。重试使用单 worker、`android.r8.maxWorkers=1`、3GB 堆、`ActiveProcessorCount=2` 和一次性进程，保留 R8、资源压缩、lintVital、GitHub 金标与既有正式签名；没有修改持久构建配置。完整构建 3m51s 成功，日志 `tmp/coui-settings-release-package-retry-20261105.log`。

交付包 `tmp/review-apks/SleepDown-1.2.8-beta2-coui-settings-20261105-be9e2fa2.apk`，8,110,423 字节，`1.2.8_beta2 / 36`、`com.xiaomanjun.sleepdownschedule`，SHA-256 `be9e2fa20ca590f5aa29dc36505efa0f4edf0c2f66a0970974f79997c187c675`。apksigner 已确认 V2 签名有效，新旧包证书 SHA-256 均为 `0f2b50dfb7e10c6f5981ab966f1f4ebd76af81a7ad9ba31663284eaa88c0181a`；复制后的完整文件哈希一致。摘要 `tmp/coui-settings-release-delivery-20261105.json`。未安装、启动、上传或发布。

## 2026-11-05 COUI 设置布局 / Popup / 小组件投光本地修复完成

用户本轮连续要求：仔细阅读 E 盘最新 COUI 文档与 Demo，首页和二级页的布局、表面颜色、字体与返回图标全部按 COUI 规范统一，保留原有功能、分组与保存语义，首页保留悬浮搜索；同时报告 Popup 消失、小组件光效位置或照射范围不对。没有新增发布或安装指令。

已核对实际源码：主工作树已存在 COUI 兼容接入，并非下节记录的“尚未迁移”。上游 main 为 c35a652；实际固定的最新 Demo 分支为 af952eb，与接入副本一致，E 盘源码及本地开发改动未覆盖。当前继续在 `codex/rescue-import-materials` 未提交工作树内修复公共设置入口与相关页面，保留所有其他活动任务。

已修正混用主题的颜色 / 字体角色、组间距和内边距、返回与右向矢量、普通二级页安全区；补回独立 Miuix Popup/Dialog 宿主，并接入首页折叠悬浮搜索。小组件改为分类型读取未裁剪预览边界，投光终点随实际按钮行计算。用户随后明确“选项行大小图标先用原来的”，已恢复原行测量及 Rounded 功能图标，保留 COUI 页面 / 分组 / 配色 / 字体和此前明确的 COUI 返回图标。

首轮 Release Kotlin 编译通过（3m12s），随后 Release 编译和 8 项定向回归通过（7m05s）。保留原行尺寸与图标后，Release 编译和 8 项回归再次通过（6m45s，0 失败 / 0 跳过，`tmp/coui-settings-final-verification-20261105.log`）；最后的 Insets 与玻璃 Shape 兼容收口后，最终 Release Kotlin 编译通过（2m19s，`tmp/coui-settings-final-compile-20261105.log`）。审批额度曾短暂阻断末轮验证，用户要求继续后已恢复并完成，没有遗留审批阻塞。

液态路径不能直接把 COUI Generic Shape 交给 Lens，分组使用支持 Lens 的玻璃形状及对应半径，搜索保留玻璃 Capsule；原生路径仍使用 COUI Shape。实机视觉尚未验收。详情见 [本轮核查](reports/2026-11-05-coui-settings-layout-popup-audit.md)，后续打包结果见上节。未安装、暂存、提交或推送，保留已有其他活动任务改动。

## 2026-11-05 光效独立分支已推送，COUI-Kit 设置迁移待两项选择

用户追加：分页条同步桌面的震动反馈；组件光区从偏短状态折中；完成光效 PR 后，在可回滚的独立分支/PR 将设置首页和二级页迁往 COUI-Kit。用户已确认“耳机页”为“二级设置页”，并要求先同步 E 盘克隆上游，使用库现有完整接入方法，液态玻璃保留材质。开光效 PR 已授权提交/推送/维护，不含合并或 Release；设置迁移另用分支或 PR，不能混入光效 PR。

已在托管工作树 `C:/Users/23085/.codex/worktrees/native-card-light/CourseSchedule` 创建 `codex/native-card-light-pages`，基于最新 `origin/main`（原救援分支额外的扁黑色岛提交也未夹带）。通过逐文件/逐 hunk 抽取，仅含原生投光、按钮受光、有限分页条、组件投光及其测试/专项报告共 22 文件；AI 导入、分享协议、助手外描边和首页材质等原工作树改动保留原处。不要将原救援工作树全部提交。

真实 Launcher 17.3.11 的 PageIndicatorTouchHelper → VibrationUtils 已核实：只跨页触发，线性马达 WaveformEffect type 0，普通马达 65ms，遵循系统触感开关。原生调用失败与桌面一样在边界捕获。组件深度改为高度×0.65、上限112dp，宽度贴合/渐隐保留。课表仍为原 v4/原实时截图及保存流程，软件转换仅在 COE 上传入口。

独立工作树 7 项光效与 4 项分页/震动去重用例通过，完整签名 Release 8m26s 成功，日志 `tmp/native-light-pr-isolated-20261105.log`。补齐震动异常边界后，最终完整签名 Release 4m06s 成功，日志 `tmp/native-light-pr-final-20261105.log`，构建 session 已结束。功能提交 `6b480f9865162600fa40aab87c8510d749f8880a`，随后交接提交 `01c77e12eb9f629ffb101ba3fc7d97a66f7a2407`，两者已推送 origin/codex/native-card-light-pages，远端首轮功能 SHA 已回读一致，工作树干净。**PR 尚未创建**，官方 API 问题仍待用户回复。正文 `tmp/native-light-pr-body-20261105.md` 已更新实际通过结果；公开报告 `docs/reports/2026-11-05-native-card-light-and-launcher-indicator.md` 随功能提交。

独立 PR 验证包保全 `tmp/review-apks/SleepDown-1.2.8-beta2-native-light-pr-validation-20261105-54581da0.apk`，7,774,615字节，SHA256 `54581da0732ca040329cae62840532a90d1997f3fd7f436e4405ebf2c2fda769`，既有V2证书。汇总 `tmp/native-light-pr-delivery-20261105.json`。该包基于 main+本PR，不含主工作树其他未提交活动功能，**仅用于独立 PR 验证，不自动覆盖现有完整工作树安装包**。旧恢复快照流程的4m57s完整构建也通过，日志 `tmp/native-light-original-snapshots-20261105.log`，不是新增震动的验收结果。

E:/COUI/COUI-Kit 有大量本地未提交开发改动，未触碰。干净 E:/COUI/COUI-Kit-upstream 已 fetch 上游 main，建立 codex/sleepdown-settings-integration-20261105 并检出 c35a652。已读取最新 getting-started / appearance / secondary-pages / compatibility / settings / collapsing-app-bar / top-app-bar / icons 接入说明及 Demo 入口；迁移预检见 [COUI-Kit 设置迁移准备](reports/2026-11-05-coui-kit-settings-migration-preflight.md)。尚未开始迁移源码。

两条异步问题尚未收到回复，不能将时间经过视为许可：① 最新 COUI-Kit minSdk31，宿主26，是否允许独立迁移分支提高到 Android12（未改 minSdk，不使用 overrideLibrary）；② 会话没有任何可调用的 GitHub 插件工具，是否允许仅为已授权光效 PR 复用本机 Git 凭据、通过官方 API 创建（不使用 gh、凭据仅在内存）。用户目前只回复了“二级设置页”澄清，没有回复这两项。Git 提交/推送已由开 PR 授权，可在验证和 diff 审查后完成；API 建 PR 及最低系统变更须等相应答复。创建 PR 后必须 attach_artifact；没有合并/Release/COUI-Kit 上游投稿授权。

最新 ADB SDK5038/OPPO5037 USB、设备表、mDNS 均为空，无其他 ADB 监听端口，尚未安装新增震动版本。云盘权限阻断没有解除证据，本轮未重复触发扩展/原生应用授权。

## 2026-11-05 恢复原快照流程，仅保留光效范围微调（修订包构建中）

用户纠正：“我上次关于快照的提示词似乎让你误入歧途，请先回复原来的那个快照流，只微调光效范围”。按“恢复原来的快照流”执行，已撤回上节 9d49be96 中未证实根因的快照改造：`ScheduleSnapshotStore.kt` 恢复到 Git 基线内容（v4 目录、原 decodeFile/JPEG 临时文件保存），两处截图去掉 freeze，竖屏恢复 `snapshotFallbackOnly = !landscape`，删除只验证已撤回 v5/freeze 行为的新增测试。实时截图、内存复用、磁盘持久化和缺图表现回到原路线；不删除任何设备缓存或课程数据。

只在光效入口保留软件纹理转换与 Surface 首帧门控以防原生闪退；不改变作为卡片/持久缓存使用的原始快照。光区仍保留上轮按组件宽度收束、有限深度、圆角覆盖及角度/横向范围调整，没有追加快照生命周期、方向判断或缓存协议。上一轮已完成的按钮颜色、按钮投影和分页条未改。

沿用未提交工作树和既有打包/安装授权，修订完整签名 Release 构建中，日志 `tmp/native-light-original-snapshots-20261105.log`。最新查验 SDK 5038 与 OPPO Connect 5037 的 USB/设备/mDNS 均为空，两 adb 进程只分别监听 5038、5037。云盘上传的扩展本地文件权限/原生应用授权阻断尚无解除证据，本轮不重复触发授权。下节 9d49be96 只作历史产物，**不可继续当作用户当前要求的交付包**。完成后补记构建及修订 APK；未提交、推送或发布。

## 2026-11-05 桌面分页条、按钮投影与持久快照（历史包；快照改造已按上节撤回）

用户在 355e 闪退修复版后追加：恢复两个圆形按钮颜色；“项目里所有的带表示滑动进度的页签栏”改为可交互 ColorOS 原生组件；组件设置页也加光效、删除操作提示行；动画速率对齐系统，渐进照亮并覆盖圆角、照亮按钮。后续指定桌面 APK 的分页条完整材质/交互、按钮下原版投影、组件光宽更贴合且下沿缩短、更大投射角，并报告久未打开的持久快照颠倒。用户明确“这次做完放云盘”；此前“做完安装到adb”授权持续有效。继续保留 `codex/rescue-import-materials` 未提交工作树；未提交/推送/发布。

第一版 `a32975f3…`（7,909,657 字节、1.2.8_beta2 / 36）已通过完整签名构建和 8 项回归，2026-11-05 00:57:57 由 SDK 5038 USB 向 PLJ110 / Android 17 / SDK 37 覆盖安装 Success，设备 APK 哈希一致；保全 `tmp/review-apks/SleepDown-1.2.8-beta2-native-light-pages-20261105-a32975f3.apk`。包含恢复圆按钮颜色、组件投光/删除提示、650ms 原生展开和独立 1000ms alpha、圆角覆盖和按钮受光映射。

第二版新增 Wallpapers 原资源按钮投影、uAngleX=99、组件按宽度映射/有限深度与左右渐隐。分页条已从 COUIPageIndicator 改为桌面 OplusPageIndicator 绘制边界 + Launcher 原生 TouchAnimatorHelper + COUI 模糊/描边/跟手光；整类依赖 Launcher ActivityContext，未直接实例化，不能对用户声称直接加载整类。支持连续拖动选页、抬手吸附、取消恢复、RTL、禁用取消原生按压。

快照捕获先冻结为不可变软件 ARGB_8888，显示与 JPEG 使用同组像素，AtomicFile 串行写；缓存 v5，旧 v4 保留但不读，无缓存用课程数据预览。不碰课程/Room/备份；尚未在手机重现“久未打开颠倒”，不盲目旋转旧图。实机 native 已证实 JNI malloc/memcpy，不可再断言光效会修改源 Bitmap。

第二版 14 项定向回归通过（光效7、分页4、快照3），完整签名 Release 8m10s 成功；补齐缓存文件打开失败的日志/返回后，快照3项复测及最终完整 Release 6m36s 成功（R8、资源压缩、lintVital、GitHub 金标、既有 V2 签名），最终日志 `tmp/native-light-launcher-snapshot-final-20261105.log`，单 worker/临时 4GB 堆。

最终 APK `tmp/review-apks/SleepDown-1.2.8-beta2-launcher-light-snapshot-20261105-9d49be96.apk`，1.2.8_beta2 / 36，7,909,685 字节，SHA-256 `9d49be96f1aea1c35c809a79e0ebc2a4198cba7ae3d0e9387809918590d656c0`，证书 SHA-256 `0f2b50df…`。汇总 `tmp/native-light-launcher-snapshot-delivery-20261105.json`。最终重查 SDK 37.0.1 的 5038 与 OPPO Connect 36.0.1 的 5037：USB/设备表/mDNS 均为空，两 adb 进程只分别监听 5038、5037；**本包未安装、未启动，实机输出与长期冷缓存颠倒仍待验证**。手机最后确认安装的是 a32975f3，不能混淆。

**云盘未上传成功**。已登录 Edge 打开原 Drive 目录 `1NyxeLWGlDNmHmh2aqTgs4hwkB6O_Hnb4`（当前用户所有、未改私有权限）。浏览器文件选择器 `setFiles` 明确要求 Edge ChatGPT 扩展启用 Allow access to file URLs；随后依 computer-use 技能尝试原生文件选择器，`get_window_state` 返回 `Computer Use app approval timed out`，未操作或改变扩展/系统安全权限。回读云盘无 9d49be96 文件或上传完成状态，页签已标记 handoff。待用户完成必要工具/扩展授权后，只上传上述最终 APK；不要报告已上云。用户上传及安装授权持续有效，无需再问业务授权。详见[本轮报告](reports/2026-11-05-native-page-indicators-and-card-light.md)。全仓架构检查既存 DayAgentProgressBar 的 feature→platform 未改。

## 2026-11-04 多课表管理页原厂卡片投光接手（355e 闪退修复已安装，后续见上节）

用户本轮原话：“帮我接手，让多课表管理页正确调用这个光效”，随后“做完安装到adb”，安装后反馈“这个光效打开闪退，看看日志”。安装及必要的修复更新已获授权。当前仍在 `codex/rescue-import-materials`，保留已有未提交工作树；未提交、推送、开 PR 或发布。

已将上一轮 Compose 压缩/模糊/扇形光带替换为真实系统调用：新增 `platform/coloros/ColorOsCardLight.kt`，从已安装且经系统标志校验的 `com.oplus.wallpapers` 加载 `com.oplus.wallpapers.personal.views.WallpaperShadowView`，使用原厂 COE、native 库和 `shadow_card.coz`。View 与 applicationContext 的 assets/resources/classLoader 成对指向系统 APK，保留宿主身份；高度读 `wallpaper_shadow_height`（原厂 136dp）、宽度由原生 View 测量。无系统组件时记录诊断并省略附加光效，不打包系统二进制，也不再用切片模拟。注意临时反编译 Java 顶部的包名被改写过，实际类名以原始 dex descriptor 核实。

公共 `NativeCardLightRequest` / `ControlMaterialRenderers.cardLight` 只由凝光 provider 提供。`ScheduleCardGlow` 改为转发，不再直接读偏好或引用 platform。接入仍只在首页实际打开的 `SchedulePickerOverlay`，不是遗留 `ScheduleManagerActivity`；native host 覆盖整个浮层并位于卡片/按钮之前，按真实卡片底边定位，避免 pager 裁掉光带。切页停稳且选中目标匹配后渐亮，拖动/编辑/删除/退出淡出；图片仅来源改变时上传，生命周期及显隐调用原厂 `d()/e()`。detach 后释放且不复用已销毁的 COE，不回收课表快照。

底部三按钮新增显式 `nativeLightBackdrop` 请求，调用 `OplusViewBackgroundRenderEffect.setBackgroundRenderEffect(createBlurEffect(30f,30f,MIRROR), view)`，清掉会挡光的普通 COUI 模糊/颜色层，再保留原有描边、跟手光、触摸和内容。白色 `#4DFFFFFF → #1AFFFFFF` 着色在投光淡出时仍保留，保证滑动时按钮可见。普通胶囊不进入此分支。Manifest 增加壁纸包可见性查询。详情及历史实现见[报告](reports/2026-11-04-schedule-manager-card-glow.md)。

首包 4 项定向测试、完整签名 Release 均通过（10m10s，单 worker/临时 4GB 堆，无构建配置改动），`1.2.8_beta2 / 36`、7,893,273 字节、SHA-256 `7bab36cc1458863bd3395764a736d5b0da6f1704608b2d1229f98e94e0e277c5`，既有 V2 签名。按新指令通过 SDK 客户端/同来源 5038 USB 服务（37.0.1 / 15733141）向 PLJ110 / Android 17 / SDK 37 / `3B15AE023YL00000` `install -r` 返回 Success；未清数据、未由助手启动应用。已同时核查 OPPO Connect 5037（36.0.1），无设备；两通道 mDNS 均无端点。首包保全 `tmp/review-apks/SleepDown-1.2.8-beta2-native-picker-light-20261104-7bab36cc.apk`，**该包打开光效会崩溃，不可作为验收包**。

用户打开后真实堆栈：23:23 多次 `COE_Render` / SIGSEGV / `Material::setTexture` / 空地址 0x54，落在系统 Wallpapers APK 的 `libnaiveEngine.so`。该原生崩溃不受 Java try/catch 保护。手机壁纸组件为 `17.04.0034 / 17040034`，本机原调查样本为 `17.04.0037_sp3`；已只读拉取手机系统 APK 到忽略目录，原始 dex 核对类、构造器、六个入口均匹配，`shadow_card.coz` SHA-256 两者相同（`22fe9bca…`）。实机 `.so` 只导入 `AndroidBitmap_getInfo/lockPixels/unlockPixels`，不支持 HardwareBuffer。课表快照源为 Compose `GraphicsLayer.toImageBitmap()`，直接传入 HARDWARE Bitmap 不符合这版纹理入口。

软件 `ARGB_8888` 转换和 Surface 首帧门控已修复本次原生闪退：6 项定向测试通过，完整签名 Release 8m21s 成功，日志 `tmp/schedule-picker-native-light-crash-fix-20261104.log`。`355e15d7bfa2f0ac5c1d301d91b50355b0f24dba68f3907d4bea4ff104d9f969` / 7,893,273 字节 / `1.2.8_beta2 / 36`，既有 V2 证书；已通过同一 SDK 5038 USB 向 PLJ110 覆盖安装 Success，设备 APK 哈希一致，lastUpdateTime=2026-11-04 23:55:10。为复测已启动原 App，实机原浮层能正常显示真实光带，用户反馈“可以不赖”。APK 保全 `tmp/review-apks/SleepDown-1.2.8-beta2-native-light-crash-fix-20261104-355e15d7.apk`，用户询问包位置时已提供链接。上节追加项尚未包含在该包中。未清数据、未提交/推送/发布；其他任务记录保留。

## 2026-11-04 周视图顶栏切周动效与助手卡片伸缩（已打包，未安装）

用户要求周视图滑动切周时，顶栏变化内容使用轻微缩放、叠化、动态模糊淡入淡出；今日助手卡片切换高度时无缝伸缩。随后多轮纠正：左上角“第 X 周”后面的矩形黑框要去掉；缩放只作用于变化的文字，不能缩放整个表头；5 天↔7 天要带模糊平移；叠化+模糊会闪烁、黑框在动画途中仍会闪；顶栏所有文字都要当共享元素——字一样但位置不同做非线性平移，字不一样做叠化，两者同时发生就一边平移一边叠化。

最新实现：`WeekHeaderCrossfade` 保留第一版观感（280ms 立方缓动、alpha 叠化、文字 2% 缩放），旧内容改为组合期同步取（`remember(target)` 读上一次已提交的 target，进度随 target 重新置 0，`SideEffect` 提交），消除“新字先满透明度闪一帧”；两层副本统一 `LocalHomeTextShadowScale = 0.5`，避免阴影翻倍在左上角压出半透明暗矩形；单条小文字不再挂 `RenderEffect`。星期列改为 `WeekdayStrip`／`WeekdayStripTransition` 共享元素：一次变化由 from/to 两个 strip 和 0..1 进度描述，进度只在布局/绘制 lambda 读取；自定义 `Layout` 用累计取整给出目标槽位，列在绘制期按自身宽度算位移，两态都有的列平移、列内文字叠化，只在新态的列从最近顶栏边缘滑入淡入（5→7 时周六、周日从右侧进入），只在旧态的列反向滑出；整行在第一版位置再挂一层 `4dp × (1 - |2f - 1|)` 动态模糊，端点 0。`WeekPagerHeaderLabels` 按 `pagePosition - basePage` 跟手插值，不再叠两整行或整行 20dp 平移。`HomeDateHeader` 的日期大标题也走同一叠化。（上一版的方向性拖影 `990d69e4` 观感不可用，已删除。）

`DayAgentCard.kt` 当前内容的高度动画从 320ms tween 改为 `spring(dampingRatio = 0.9f, stiffness = 380f)`；旧内容的 1.25s 爆发副本从 `fillMaxWidth` 改为 `matchParentSize`，只作为淡出/模糊覆盖层，不再把旧高度保留 1.25s 后突然掉高。卡片外壳、`dayAgentCardSurface`、原生/液态玻璃和文字裁切继续随内容尺寸伸缩。

`compileGithubReleaseKotlin` 通过；最终完整签名 `assembleGithubRelease` 通过（4m23s，R8、资源压缩、lintVital、GitHub 金标），`1.2.8_beta2 / 36`，7,893,241 字节，SHA-256 `4d1fad21b817cb50d6bb634c388526a1ccee3498759e02f1d175b858c7e16ba1`，签名证书沿用既有 `0f2b50df…`；保全 `tmp/review-apks/SleepDown-1.2.8-beta2-week-header-move-20261104-4d1fad21.apk`（与下方锥光外描边／扩散修正同包）。当前 5038、5037 与 mDNS 均无设备，未安装；闪烁、左上角黑框、列平移手感、整行模糊强度和卡片伸缩均待真机确认。未提交、推送或发布，保留现有未提交工作树。详见[本轮报告](reports/2026-11-04-week-header-motion-and-agent-card-resize.md)。

## 2026-11-04 液态玻璃锥光进度条（已打包，未安装）

用户先澄清昨晚接入的是 `COUIIntentSeekBar` 的锥光（conic light）效果，不是普通 `COUISeekBar` 的 Glitter 拖动闪光，并明确可复用 `E:/COUI` 的反编译框架。本轮读取 `E:/COUI/work/src7/sources/com/coui/appcompat/seekbar/` 的 `COUIIntentSeekBar`、`IntentConicProgressRenderer`、`ConicLightEffectRenderer`、`ConicLightShaderParams`、`ConicLightPaintHostDrawer` 与 `plugin-resources.txt`，原厂调用点为 `setUseMaterialEffect(1)` + `setConicLightEnabled(true)` + `setConicLightColor(accent)` + `setPlaybackState(PLAYING)` + `setShowThumb(false)` + `setProgress`。

新增 `feature/agent/AgentConicLight.kt`：逐 token 搬运原厂 AGSL（2767 个非空白字符核对一致），使用 `RuntimeShader` + `SCREEN`，复刻 450px 高、300px 水平留白、500px 光斑、height 0.6 / falloff 0.6 / coneK 0.2 / w0 0.008 / alpha1 1.0 / alpha2 0.6，以及形状 900ms、透明度 300ms 的入场；API < 33 或 shader 构造失败使用紧凑径向光。修改 `feature/agent/DayAgentProgressBar.kt`：凝光模式继续用原生 `COUIIntentSeekBar`；液态玻璃模式用 Compose 复刻 4dp 轨道、2dp 圆角、15% 前景轨道色、强调色实心进度、整条轨道 1/5 宽的透明→白亮边（进度 >20% 才出现）；无进度仍回到 1dp 分割线；RTL 镜像；不改卡片布局高度。液态模式的锥光与亮边采用与凝光原生相同的数值，按用户要求统一。

用户随后澄清“光感描边”指今日助手**外卡片**，不是进度条头部亮边；并反馈复刻进度条的光尾被布局裁切。已新增 `NativeStrokeOverlayRequest`／`LocalNativeStrokeOverlayRenderer`，在液态模式仍只提供 `strokeOverlay`：`ColorOsCardOuterStroke` 复用 `NativeMaterialSurface` 的 Dock 样式，只开 `TYPE_FRAMEWORK_CIRCLE_2` 原生外描边，关闭模糊、着色和跟手光；`rememberColorOsStrokeContext` 不依赖凝光模式。`DayAgentCard` 在液态 + ColorOS 可用时绘制该原生描边并关闭 Kyant 高光，保留共享 `verticalGlassAccent`；非 ColorOS 继续用 Kyant。进度条删除轨道中心上下 12dp 的显式 `clipRect`，并把卡片 `expandVertically`/`shrinkVertically` 改为 `clip = false`，锥光只受卡片圆角约束，可向轨道上下弥散。

`compileGithubReleaseKotlin` 通过；最终完整签名 `assembleGithubRelease` 通过（4m15s，R8、资源压缩、lintVital、GitHub 金标），`1.2.8_beta2 / 36`，7,893,241 字节，SHA-256 `f35047aaf51048f76b095fad8ce58a1d1dfd9f7a6a579714def976038369c2b5`；保全 `tmp/review-apks/SleepDown-1.2.8-beta2-week-header-card-motion-20261104-f35047aa.apk`（与上方周视图／卡片伸缩同包）。当前 SDK 5038、默认 5037 与 mDNS 均无设备，未安装、未做真机截图对比；液态模式外描边、锥光扩散与凝光一致性待实机验收。未提交、推送或发布，保留现有未提交工作树。详见[本轮报告](reports/2026-11-04-liquid-glass-conic-progress.md)。

## 2026-11-03 云端短口令、JSON 分享与后端更新（后端已部署，APK 未安装）

用户要求保留现有工作树，先调查短口令，随后改为“去掉第二个口令，唯一云端解密短口令”，并明确“后端利用本机阿里云cli更新”。已移除分享面板的“课表口令”，只保留云端短口令、JSON、ICS 三项：短口令为十位 Crockford Base32（展示 `SD-XXXXX-XXXXX`），上传紧凑 canonical JSON 到 `POST /api/v1/short-codes`，服务端主密钥加密落盘、15 分钟后删除，接收端 `POST /api/v1/short-codes/resolve`（口令在 JSON body，避免代理日志记录） 由云端解密后本地预览，不调用 AI。旧 `SDCT1`/canonical/ICS 导入兼容保留；上一版本地 `ShortScheduleCode` 已删除。

私有后端新增 `internal/shortcode/` 文件存储（默认数据库目录 `short-codes`，0700，AES-256-GCM 主密钥，创建/读取按 IP 限流，无数据库迁移），已用本机阿里云 CLI 部署候选 `0b8730b2…`，标签 `sleepdown-platform-20261103-195130-44fb29`，备份 `/var/backups/sleepdown-server/sleepdown-platform-20261103-195130-44fb29`；远程校验候选哈希、schema 8、真实库副本未变化，服务 active；生产接口创建/读取/404 与 `/healthz` 实测通过。客户端 `compileGithubReleaseKotlin` 通过，`CloudShortCodeTest` 5 项通过；`go vet`/`go test ./...` 通过。口令部分已按开发流程提交 PR [#100](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/100)（head `3478522e`，PR checks 全部 success）；PR 只含短口令，JSON 文件分享仍留在当前未提交工作树，待后续独立 PR。

已从当前未提交工作树执行完整签名 `assembleGithubRelease`（3m45s），包 `1.2.8_beta2 / 36`，7,876,857 字节，SHA-256 `0d78955519a7863d8a4da060d8f2ce280efe18ab032ed3d788a824fb9a01f9af`；经 SDK 5038 / 唯一设备 PLJ110（Android 17 / SDK 37 / `3B15AE023YL00000`）`install -r` 返回 Success。设备 `base.apk` SHA-256 与本地一致，`lastUpdateTime=2026-11-03 22:28:57`，未清数据、未启动应用。该安装包包含短口令与 JSON 分享，不能用 PR #100 的 head 直接对应；PR 仍只含口令部分。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-cloud-short-code-20261103-0d789555.apk`。未提交其他工作树改动、未推送/发布，真机分享面板验收待用户操作。详见[报告](reports/2026-11-03-short-passcode-and-json-share.md)。

随后将分享弹窗改为四项等间距（`SleepDownPickerDialog`：分享短口令 / 分享 JSON 文件 / 分享 ICS 文件 / 取消，50dp 等高、10dp 等距、无长说明），`compileGithubReleaseKotlin` 通过；按用户要求本轮**未打包、未安装**，手机仍是上述 `0d789555` 旧包，改动留在未提交工作树。

## 2026-11-03 当前脚本保存与小窗惯性（已打包上传，待手机重连安装）

870dd666 包已按下节安装上传后，用户要求查看最新截图。已仅拉取 13:04:19、13:04:26、13:05:06 三张同 App 已保存截图：能看到真实“编辑本次任务脚本”工具行与最终 2 门课／4 节作息／18 周预览，运行码 BFCCE0、时间和周次与本机样本一致；没有脚本源码或完整运行工具结果，尚不能逐行认定脚本正确。前台为 Launcher，未启动应用、未展开其他 UI 或操作保存课程。截图只在忽略的 tmp 下。

最新要求：预览下增加“保存当前脚本”入口，并严格按拾光仓库格式保存；小窗在顶栏／输入区间内拖动有轻微滞后，松手惯性滑行、碰边衰减回弹。关于推理显示，用户最终澄清为“国内模型与现在 GPT 展示对齐”，摘要保留，取消旧独立走字框；不要误作删除全部思考摘要或改 transport。当前导入已统一用普通进度文本，不应重引入特殊框。

本轮重新完整读取 shiguang-edu-adapter skill／仓库契约，通过 GitHub plugin 回读 pending README（78bcc8b6691d23bc9eeb2a42a2c2e6b8a7b14f2c）、adapters schema（54ce1ee80dc6e92008765608f989e835c2a6d480）、root schema（281e316942114ac51f91854d11caa28090e8bc3b）和官方 proto（99c8da34f6e220ae0171e1e0622313c36b7ac6b1）。root 四字段／initial 单大写字母、adapter 七字段、v2 proto 字段／枚举已核实；不提交学校或推送仓库。

已完成预览下显式保存／查看源码、确认名称与登录入口、实际 RUN_SCRIPT 成功后的任务／路径／哈希候选保留、编辑失效与旧任务隔离。保存独立于课程写库，成功后禁用重复操作；候选仅当前进程保留，旧历史未记录的源码需重新执行。新增 LocalEduAdapterPackage，原子写单校仓库 ZIP（index/root_index.yaml、resources/LOCAL_…/adapters.yaml、原样 adapter.js、school_index.pb），复用 v2 parser，旧 JSON 适配兼容读取。D 盘忽略目录内的 Python 验证环境已安装；真实 Kotlin 测试生成包通过官方 YAML schemas，并用官方 build_data.py／生成 proto 验证索引字节完全一致。小窗已接入有界弹簧跟随、惯性／碰边衰减回弹与键盘／窗口改变时停止旧运动。摘要共用当前 GPT 对话组件，保留 transport 和历史，没有删除思考摘要。

最终 10 类 40 项回归全部通过，0 失败／错误／跳过，完整签名 assembleGithubRelease 同次 7m32s 成功，日志 tmp/ai-script-save-window-motion-final-20261103.log。首轮 39/40 的真实问题为公共玻璃确认按钮未暴露禁用语义，已给 LiquidAlertActionButton 传递 enabled；未弱化测试。架构 631 文件／0 违规依赖，diff 通过。新包 1.2.8_beta2 / 36，7,876,857 字节，SHA-256 ad5da225aaa33250d63e497c6b83b1703c10fa8ee5d3f445c7a11057ef99711f，既有 V2 证书；保全 tmp/review-apks/SleepDown-1.2.8-beta2-script-save-motion-20261103-ad5da225.apk 与同名 JSON，汇总 tmp/ai-script-save-motion-delivery.json。[本轮新包](https://drive.google.com/file/d/1Z-RA0sKNarXoQqujQewrV-xpI0eLufMS/view?usp=drivesdk) 已上传并回读名称／大小／父目录；首次自动审核要求核对目录归属，随后通过 me-in-owners 搜索确认原目录为当前用户私有且 shared=false，再原工具上传成功，未改共享权限。详见[本轮报告](reports/2026-11-03-ai-script-save-window-motion.md)。

本轮尚未安装：14:20 左右重查 SDK 5038 与 OPPO Connect 5037、全部现有 adb 监听、USB 和两端 mDNS，均无设备；已异步请用户接回原 PLJ110。安装授权来自此前“打包装 adb”，重连无需再问授权，需重新核对实际服务端和目标，覆盖安装后比对设备 APK 哈希，不启动或清数据。当前手机仍是下节 870dd666 包，不能写成 ad5da225 已装。测试服务此前 PID76024／BFCCE0 为用户保留，接续核对实际进程及重建 reverse；手机断连后不要沿用旧连接结论。未提交、推送或公开发布，未以真实学校／付费模型端到端验收新改动，也未实机评估新惯性手感。

## 2026-11-03 AI 教务轻量 DevTools（已安装与上传）

用户要求看最新报错截图，后续明确增加可拖动／收起的网页小窗、胶囊退出占位平移、已适配学校直接导入，以及去掉网页预抓长图和截图／文本选择，交给模型按需浏览；要求保持轻量，无整套 harness／CLI。已从真实后台入口复现并修复 READ_PAGE 构造读取器时在后台访问 WebView.url：现在 UI 绑定、后台调用、Main 执行，保留原文档与任务约束。

同一个已登录 WebView 可借入当前会话小窗，收起仍保留非零视口，退出归还，源释放撤销，旧宿主和旧源不能影响新任务。统计／附件／候选退出收缩实际占位，候选按稳定 id 做删除／平移。网页点击直接启动调查，删除材料选择和自动批量截图；已适配学校直接执行原适配，AI 入口放更多操作且继续优先本机适配。EDU_WORKSPACE 新增 PROBE_SCRIPT（最新文件哈希、异步函数体、20s、受限结果／日志）、SCROLL（可选区域）和仅视觉模型的 VIEW_PAGE（单视口／裁切）。复用现有循环与 Bridge，无新框架／CLI／依赖；不是被动保存所有请求正文的完整 DevTools。预览与用户确认写库、文件图片导入兼容保留。

最终 6 类 26 项 Android 回归全部通过，0 失败／错误／跳过，完整签名 Release 同次 7m05s 成功，日志 tmp/ai-edu-devtools-final-20261103.log。Robolectric WebView 的测量／隐藏 setFrame 委托在测试 shadow 中补齐，保留真实非零视口、拖动、归还及撤销断言；未修改生产渲染来绕过测试。5 项新 JS 检查和既有 Bridge／loopback 合成教务检查通过；架构 628 文件／0 违规，diff 通过。未执行真实模型／学校端到端，详细过程见[报告](reports/2026-11-03-ai-edu-webview-thread.md)。

1.2.8_beta2 / 36，7,844,089 字节，SHA-256 870dd666bd87bb1cfb0f498c5caedcccf609178b13114b4171613a560f82bd5f，既有 V2 证书。2026-11-03 13:00:12 经 SDK 37.0.1 客户端与同来源 5038 USB 服务向原 PLJ110／Android 17／SDK 37／3B15AE023YL00000 覆盖安装 Success，手机 APK 哈希一致，未清数据或启动应用。此前无设备时已查 5037／5038／mDNS；用户随后重连，实时发现设备在 SDK 5038，未沿用旧 OPPO 5037 通道。保全 tmp/review-apks/SleepDown-1.2.8-beta2-edu-devtools-20261103-870dd666.apk 与同名 JSON，汇总 tmp/ai-edu-devtools-delivery.json。[新包](https://drive.google.com/file/d/1B3vtldC8n-x_jQ2NTrlM1Hm3fPEXpDZR/view?usp=drivesdk) 已上传原 Drive 测试目录并回读名称／大小／父目录，未改共享权限。未提交、推送或公开发布。

本机测试服务 PID 76024 与命令行已复核，运行码 BFCCE0；恢复当前手机 USB reverse 后实际回读 HTTP 200、2 门课／4 节作息／18 周。App 地址栏使用完整 http://127.0.0.1:18765/，点击 AI 导入直接开始；不再有开始检查／截图文本选择。服务为用户复测保留，结束时按[验证说明](ai/AI_SCRIPT_SMOKE_TEST.md)核对精确进程并移除本端口转发；接续必须重查 PID、服务端来源与设备通道。下方 9b6e849b 为旧包，不能混作本次结果。

## 2026-11-03 胶囊入场与临时脚本验证（已安装、测试服务就绪）

用户要求底部胶囊／按钮轻微放大、动态模糊入场，并需要临时写脚本的验证方法；随后指定平板统计胶囊也移到输入框上方，两端统一。已新增 `softBlurEnter`（260ms、94%→100%、6dp→0 模糊／渐显，稳定后移除 layer 与 effect），接入统计／附件／候选／输入胶囊及“回到最新”按钮，内容刷新不重入场。已移除统计位置的宽窗口分支，并调整既有平板断言。

新增仅供本地的 `scripts/ai-edu-smoke-server.py`、参考脚本与 Node 真实 loopback／生产 Bridge JS 检查，以及[验证说明](ai/AI_SCRIPT_SMOKE_TEST.md)。页面不显示课程和随机运行码，模型必须查询实际接口、写／读／编辑文件再运行标准拾光脚本；合成数据不代表真实学校通过。两组 Node 检查通过；3 类 11 项 Android 定向检查及完整签名 Release 同次 8m50s 通过，0 失败／错误／跳过，日志 `tmp/ai-capsule-enter-and-script-smoke-20261103.log`。架构 625 文件、0 违规依赖，diff 检查通过。

版本 `1.2.8_beta2 / 36`，7,844,089 字节，SHA-256 `9b6e849b8d9aed551e5664eaff42e3941678d3bc623a864f74ff443b32dafdaa`，既有 V2 证书。已按此前授权经 SDK → OPPO Connect 5037 USB → 原 PLJ110／Android 17／SDK 37／`3B15AE023YL00000` 覆盖安装 Success，手机 APK 哈希一致，未清数据或主动启动应用；5038、5037 与 mDNS 均已检查。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-capsule-enter-20261103-9b6e849b.apk` 及同名 JSON；[新包](https://drive.google.com/file/d/1NrZV9lxcQyNyygxTtiA3O1B5_O0ywPzR/view?usp=drivesdk) 已上传原 Drive 测试目录并回读名称、大小、父目录，未改共享权限。未提交、推送或公开发布，未调用真实模型或学校作端到端验收。完整记录见[报告](reports/2026-11-03-ai-capsule-enter-and-script-smoke.md)。

测试服务特意保留供用户验证：后台 Python PID `76024`（接续须核实），本机 `http://127.0.0.1:18765/`，运行码 `BFCCE0`，`tmp/ai-edu-smoke-server.pid` 与对应 out/err 日志；通过上述 PLJ110 的 USB reverse 转发，已从手机实际读取 HTTP 200、2 门课／4 节作息／18 周。结束时只停止核对过命令行的本仓库测试进程并移除此端口转发，步骤见验证说明。用户反馈在 App 教务地址栏打不开，诊断读取到当前实际地址为 `https://127.0.0.1:18765/`；服务和转发正常，已告知改为完整 `http://127.0.0.1:18765/`。没有为测试服务改动 App 全局默认 HTTPS 行为。诊断 UI 树只在设备临时文件和进程内处理，已删除，未保存用户页面原始数据。

## 2026-11-02 手机统计胶囊位置更正（已安装）

用户纠正：手机统计胶囊应在输入框上方，平板继续在下方。`AiImportAdaptivePage` 将已有宽窗口判断传给会话组件，同一统计胶囊按布局放在 composer 前／后；高度继续计入滚动避让与键盘占位。此次只改位置，不追加机械测试；完整签名 `assembleGithubRelease` 5m27s 通过，日志 `tmp/ai-mobile-capsule-position-release-20261102.log`，架构与 diff 检查通过。

沿用本聊天打包／ADB 安装授权，已经 SDK 客户端 → 原 OPPO Connect 5037 USB 服务 → PLJ110／Android 17／SDK 37／`3B15AE023YL00000` 覆盖安装，返回 Success，手机 APK 哈希一致；5038 与两条 mDNS 也已重查，无其他设备，未清数据或启动应用。版本仍 `1.2.8_beta2 / 36`，7,844,089 字节，SHA-256 `77a5cc454265a05a1329fe4bc7396c55ae62ef866de4ac452a4dcb6a3b057774`，签名证书与前批一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-mobile-capsule-20261102-77a5cc45.apk` 与同名 JSON；[位置修正版 APK](https://drive.google.com/file/d/1ncToPdnezscnEmEkoVovKY-RVBzuqoqA/view?usp=drivesdk) 已上传原 Drive 测试目录并回读名称、大小与父目录，未改共享权限。下方 `229798ca` 为更正前已安装包，60 项测试为此前整合验证，本次未重复运行。未提交、推送或公开发布。

## 2026-11-02 胶囊、多选、平板布局与教务入口修正（已打包安装）

用户最新明确：信息合为一条图标胶囊并启用柔性反馈；发送中的补充直接进入候选胶囊，内含编辑／删除／引导三个图标，去掉发送前两个模式选项；附件居中并启用柔性反馈。又反馈教务入口直接发文本，无法试接口。以上已接线：教务入口只发送脱敏地址／标题，点击“开始检查教务”后由模型主动调查；`EduImportEvidence` 阻止未调查直接交课表，可由模型说明 PAGE_FALLBACK 依据。详情见[本轮记录](reports/2026-11-02-ai-capsules-and-edu-entry.md)。

用户继续追加的多图、多文件与平板布局均已接线：`AiImportBatch`／多文件材料目录与 file 参数，多图候选与完整 marker 历史、备份的全附件数组；宽窗口左侧常驻历史，右侧正文与输入居中，选中后才读取该历史完整图片；统计胶囊移到输入框下方。停止后候选编辑和容量边界也已修正，连续追加图片不能绕过 20 张／40 MiB 上限。详情及实现边界见[本轮记录](reports/2026-11-02-ai-capsules-and-edu-entry.md)。

最终 13 类 60 项定向测试通过，0 失败／错误／跳过，3m36s；含平板实际切换历史再回当前运行任务与统计位置验证。完整签名 `assembleGithubRelease` 5m30s 通过，保留 R8／资源压缩／lintVital／金标 true；日志分别为 `tmp/ai-multi-adaptive-tests-complete-20261102.log`、`tmp/ai-multi-adaptive-release-final-20261102.log`。长期 JVM 曾原生内存不足，后改用 2560m／4 核／单 worker 的独立进程；没有进行清库或设备清理。所有构建已结束，架构 624 文件、0 违规依赖，diff 检查通过。

用户明确“打包装 adb”后，已通过 SDK 客户端 → OPPO Connect 5037 USB 服务 → 原 OPPO PLJ110／Android 17／SDK 37／`3B15AE023YL00000` 覆盖安装，ADB 返回 Success，手机 base.apk SHA-256 与本地候选一致。此前已检查 SDK 5038 与两条服务 mDNS，无其他可用设备；未抢占其他服务、清数据或主动启动应用。版本 `1.2.8_beta2 / 36`，7,844,089 字节，SHA-256 `229798ca58614a057c0db830f85bdcc3018afdc7539e0b8a905b19d93ef857bd`，V2 证书与前批一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-multi-tablet-20261102-229798ca.apk` 及同名 JSON。[本轮 APK](https://drive.google.com/file/d/1Te_S8YHPt6WHvMq3PdoEwtwkVdZ7K06N/view?usp=drivesdk) 已用 Drive 插件上传原测试目录，回读确认名称、大小和父目录，未改共享权限。尚未真实学校／付费模型／ChatGPT 账号端到端或手机视觉／触觉验收，未提交、推送或公开发布。下方 d4f95ae2 为上轮产物。

## 2026-11-02 AI 工作区整合（最新进度，覆盖下方阶段待办）

当前仍为 `codex/rescue-import-materials` 未提交救援树，保留其他所有既有改动。已实际接线统一循环、插嘴／队列／编辑撤回及停止恢复、默认 256k 上下文、材料分页／原图裁切、任务文件编辑与隔离 JS、当前教务页面／同源接口／标准拾光脚本工作区、本地自用适配保存管理、AI 入口本机适配优先，以及特殊课程局部补丁。下方“尚未实现”的文字为本轮前期状态，不能据此重做。当前实现与边界见 [整合报告](reports/2026-11-02-ai-harness-workspaces.md) 和 [架构](ai/AGENT_HARNESS.md)。

新增 `AiTaskWorkspace`／`AiEduWorkspace`：普通数据 JS 与当前 WebView 的标准拾光脚本分开；只有用户确认材料且开放 DOM 的教务任务具有网页工具，只发截图不开放。生成脚本的 Bridge 输出先返回模型复核，最终仍需预览确认；成功且源码哈希不变才可建议保存自用适配。保存由用户点击，学校页单列本地来源、可编辑／测试／删除。已有官方／自用适配匹配在模型请求之前，按确切 origin，多个候选本机选择；重新加载目录以涵盖刚更新和刚保存的适配。

最终验证：21 类 142 项回归通过（3m02s，0 失败／错误／跳过）。随后为本地适配补了 AtomicFile 中断恢复，并追加脚本到 Native 的 executionToken，阻止停止后的旧异步脚本污染新任务；标准 Bridge 协议不变。三组 Node 检查（含 HNSF 学年校验、新旧异步标识、POST 桥接、自动刷新会话脚本）通过。最终 Bridge 8 项／存储 2 项及完整签名 `assembleGithubRelease` 同次通过（6m54s，192 个任务），保留 R8、资源压缩、lintVital 和默认金标 true，日志 `tmp/ai-harness-final-package-20261102.log`。架构 621 文件、0 违规依赖，diff 检查通过。所有构建均已结束。

已交付：`1.2.8_beta2 / 36`，7,825,484 字节，SHA-256 `d4f95ae211c37bdd7995f24194bd1963d355b4ac96e67cd93c66c34f825dd183`，V2 证书与前批一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-harness-20261102-d4f95ae2.apk`；[下载最新 APK](https://drive.google.com/file/d/15gaclGmROhdN2NSD_5ITCSowzanKb0JQ/view?usp=drivesdk)。Drive 插件上传后已回读名称、大小和原父目录；未改共享权限。未调用真实学校／付费模型／当前 ChatGPT 账号做端到端验证，未实机验收、安装、提交、推送或公开发布。此前打包／上传授权已完成，保留源码供继续验收。

## 2026-11-02 全 App AI harness 与材料工具（进行中）

最新追加与执行边界：用户接受“参考成熟框架设计后 Kotlin 重写”，不要求移入 Codex／DSH 的所有功能；同时明确希望多借鉴插嘴、排队／覆盖、上下文管理，并指定默认 256k。`AgentMailbox.kt`、`AgentContextPolicy.kt` 已新增，当前收件箱尚未接入所有执行与 UI。上下文已接入 Chat／Responses 投影、恢复被压缩只读结果的工具可见性；默认容量已加到兼容配置。新增 `AgentTaskFiles.kt`（任务相对路径、版本哈希、精确编辑）和 `AgentJavaScript.kt`（AndroidX JavaScriptEngine 隔离进程），`app` 新依赖 `androidx.javascriptengine:javascriptengine:1.1.1`，依赖解析成功；文件／JS 工具目前尚未向模型开放。不要将这些骨架误写成已完成工作流。

新增完整待办：
- AI 导入与今日助手都支持插嘴／排队、编辑覆盖与撤回，消息／附件／操作用输入框外独立材质胶囊。核心 mailbox 需要实际接线与测试，保留历史中用户追加内容；失败／停止不得丢弃待处理消息。
- 核对 ChatGPT 账号 OAuth、模型能力、原生工具、上下文与文件流程，避免假定账号支持 Files 上传。增加 `ChatGptLocalToolsTest` 等针对性验证。
- 工具覆盖现有新功能，已确认“特殊课程”实际为 `domain/schedule/TimeSlotCourses.kt` 的 `TimeSlotCourse`，保存于 `ScheduleConfigEntity.timeSlotCoursesJson`，不是仅普通课程的自定义时间；当前 AgentSettingRegistry 没有它。可沿 SET_SETTING 的读取／规范化／预览／确认写入链路扩展并保留未改项，需核对最新编辑器字段。
- 教务流程让模型自主选择识别类型、复用官方拾光适配器、调用真实接口、现场写／编辑 JS、执行并结合 DOM/结果复核；现有“本机 DOM＋截图工具”尚不等于完整教务脚本工作流。请求不猜接口，不执行远端内联脚本，不泄露 Cookie。计划使用独立 JS 环境处理任务材料，接口由 App 当前登录态代理；最终脚本必须符合拾光 Bridge 协议，不能另造不兼容的 main(input) 适配格式。当前 AgentJavaScript 仍只是通用纯转换 runner，尚待适配这一点。
- 模型试运行脚本成功、结果经本地校验后，可以建议用户保存为本地自用适配器，由用户确认后落盘；适配列表单列“我的适配”，标明本地来源，并支持编辑／再试／删除。尚未实现存储／UI。
- 点击 AI 教务导入，先用本机更新后的仓库索引与自用适配明确匹配，提示后直接运行本机适配以省额度；多个候选先选，不明确或明确失败后才用 AI，不让同一教务反复付费解析。尚未实现新增匹配策略。

已实现追加：导入预览节次已复用连续区间合并（`compactPeriodsLabel`），只影响该预览；新增了周次／节次测试。

技能：本轮已读 PDF 两份技能参考其本地提取／渲染／分页思路。用户最新明确调用 `C:/Users/23085/.codex/skills/shiguang-edu-adapter/SKILL.md`，已完整读及 `references/warehouse-contract.md`，并已告知用户使用。已用 GitHub 插件核对官方仓库最新 README、Schema `scripts/schemas/adapters.schema.json`、`proto/school_index.proto` 及官方 Tester 的 `CourseImporterTestTool/shiguang-bridge.d.ts`。最新 Bridge 为 `window.shiguangBridgePromise`（异步 showAlert/showPrompt/showSingleSelection/saveCourseConfig/savePresetTimeSlots/saveImportedCourses/saveComboSchedule）和同步 `window.shiguangBridge.notifyTaskCompletion()`；旧 AndroidBridge 别名兼容。saveComboSchedule 需先成功保存基础作息；失败／取消不能宣称成功。元数据按官方字段，默认维护者“小漫君”，保留来源和 MIT 声明。本轮没有 GitHub 提交／PR／发布授权。

验证状态更新：首轮 Release Kotlin + Debug 109 项测试跑完，3 失败：AgentTaskLoopTest 的有界修复、AiInteractiveImportTest 的不可变请求历史和 Responses 摘要消息表示。已经按根因修正：请求 `JsonArray(history.toList())` 冻结、普通摘要续接维持 tool_choice 策略、保留原生消息并修正测试的多模态取文、格式自修复仍最多六次。随后当前会话 `78677` 正执行第二轮 Release Kotlin + 17 类定向测试，日志 `tmp/ai-harness-regression2-20261102.log`，包括新 mailbox/context/files/usage 与 ChatGPT、节次测试，尚未读到最终结果。此期间不要修改生产文件造成编译快照混杂。之前段落的 43706 会话已完成并失败，不再运行。架构扫描最近为 611 生产文件、0 违规依赖；新增文件后需重扫。

用户已授权尝试替换整个 App 的 AI 执行循环，参考 Codex／DSH 开源设计，并要求临时克隆仓库且不要放 C 盘。已浅克隆到本项目 `tmp/upstream-codex`（`3026a8e54e0f48c4d8074cd700f35b0697abc329`）和 `tmp/upstream-dsh`（`ce7073d51254c26cd63b22a60835b8f948deb447`），只检出循环／工具／会话及文档。未安装 Node/Rust 运行环境，也未提交外部源码。

当前未提交代码新增 `core/ai/AgentHarness.kt`、`AiUsage.kt`、`AgentProtocolHistory.kt`，已接入今日助手 Chat／Responses 与初次导入循环，统一步数／取消、同 call ID 重放和参数冲突处理。新增 `AiMaterialWorkspace`，提供 `READ_IMPORT_MATERIAL`（分段／PDF 分页文字）和 `VIEW_IMPORT_DETAIL`（原页 0–1000 坐标裁切）；初次导入及今日助手／导入修订都可使用材料工具。原始图片保留像素，预览单独压缩；PDF 在 Android 35+ 使用系统文本解码及区域渲染，旧系统保留既有文字提取与视觉路线。教务网页用固定本地 DOM 读取器按需取内容并核对文档版本，不开放模型 JS、Cookie 或任意网页请求。用户明确文件读取不写白名单、无需依赖上传，支持格式除图片均参考 PDF skill 在本地处理，必要时可评估手机终端；当前能力已用 Android 本地工具实现，尚未使用手机终端。原生文件发送仅为显式 `RESPONSES_FILE` 且配置能力支持的可选路线，移除原 NativeResponsesDocumentExtensions 名单；`AUTO` 优先本地。

同轮 UI：已将导入总读秒／识别提示接成输入框上方的独立材质胶囊，约每十秒在状态与可用 token／平均吞吐／上下文用量／缓存统计间轮换，容器伸缩、文字模糊淡入叠化；只展示接口实际统计，未提供容量不编造上下文上限。历史按钮增加显式明暗及前景取色、主题变化重录快照。以上实现尚在验证；首编译仅缺 `json.put` 导入已修正。当前 Gradle 会话 `43706` 正执行 Release Kotlin + 十二类定向 Debug 回归，日志 `tmp/ai-harness-regression-20261102.log`，尚无最终结果。

新增待做：①导入预览节次也合并连续区间；②整个 App AI 增加插嘴／消息排队，排队可查看撤回，附件和插嘴／队列操作做输入框外独立悬浮胶囊，不挤输入区域；③对照最新领域模型／编辑器补齐工具能力，重点特殊课程的读取、定位、修改和预览，不丢字段。这些追加请求尚未实现，不能在交付中写为完成。仍需定向测试、文档基线更新、正式打包／上传（此前“做完打包／网盘”授权持续）；未安装、推送或公开发布。以下链接均是本轮 harness 改造之前的已交付包。

## 2026-11-02 AI 导入步骤统一与预览精简

用户追加工具展开图标像字符、按压未裁胶囊、删除“课表选项”、连续周次合并，以及统一各类步骤显示。已实现矢量展开／工具标记和胶囊裁剪、结构化消息的就地分组与相邻重复去除、旧摘要／步骤仅补缺失渠道、底部仅展示未收录公开片段。预览移除阶段与 JSON 选单，继续对话使用最新可见结果；旧轮快照导入和历史格式保留。周次显示抽到领域层并复用编辑器既有连续区间规则，不改课程数据。六类 42 项回归通过（5m12s，0 失败／错误／跳过），完整签名 `assembleGithubRelease` 通过（5m23s，R8、资源压缩、lintVital 与金标 true），架构 605 文件、0 违规依赖，diff 检查通过。详见[步骤规则记录](reports/2026-11-02-ai-import-step-rules.md)，日志 `tmp/ai-import-step-rules-{regression,package}-20261102.log`。

新包 `1.2.8_beta2 / 36`，7,759,239 字节，SHA-256 `da209591eb6d9713a4331d2b16022c651fd653f974c1a74dcf65706135e8a136`，V2 证书与前批一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-step-rules-20261102-da209591.apk`；[下载最新 APK](https://drive.google.com/file/d/1TlkdhOSA1Zu_l8tYzMX-lQD-3SW-aVnR/view?usp=drivesdk)，已回读名称、大小与父目录，未改共享权限。上传前两次连接失败、浏览器备用通道也超时，最终第三次 Drive 插件上传成功。未安装、推送或公开发布，手机尚未验收。以下为前批产物。

交付期间用户进一步询问复用 DSH／Codex agent loop／harness、Codex 是否开源可复制。已用 GitHub 插件核对官方源码和许可：Codex Apache 2.0，DSH MIT／开发预览；对照现有循环，建议优先引入统一回合／工具事件、调用账本、取消／失败恢复和日志派生上下文，保留课表工具及本地校验。本轮为只读可行性评估，尚未执行 harness 替换，当前 APK 不含此改造。细节与来源见[初步评估](reports/2026-11-02-agent-harness-assessment.md)。

## 2026-11-02 AI 导入状态与中间消息

用户继续反馈状态的 Markdown 星号外露、中间信息不留在下方、字号层级与工具缩进不清、等待读秒应改为本次导入总用时。已修正实时 Markdown（包括流式未闭合加粗），补齐普通助手正文与公开原生摘要的完整段落记录、Chat／Responses 完成回放去重及分段边界。状态 13sp、工具 12sp 等宽、正文 16sp，预览元数据仍为 14sp；状态和执行文字统一 24dp 标记列。执行事件就地分组，最新运行组默认展开，完成默认折叠。单调任务总计时不随 token、工具或回调重绑重置；旧历史不显示伪实时计时。最终七类 77 项回归通过（2m56s，0 失败／错误／跳过），完整签名 `assembleGithubRelease` 3m54s 通过，保留 R8、资源压缩、lintVital 和金标 true；架构 606 文件、0 违规依赖，diff 检查通过。日志分别为 `tmp/ai-import-status-regression-20261102.log`、`tmp/ai-import-status-package-20261102.log`，详情见[状态与对话记录](reports/2026-11-02-ai-import-status-timeline.md)。

最新包 `1.2.8_beta2 / 36`，7,774,531 字节，SHA-256 `8eaf3cb8c44981268dd257f81a5fd5ef600d9cc2d455422eb44277aebd2d2500`，V2 证书与前批一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-status-timeline-20261102-8eaf3cb8.apk`；沿用此前做完打包／网盘交付要求，已上传既有目录：[下载最新 APK](https://drive.google.com/file/d/140CBY-xzvKL_JadJ7NCRyZvCBXMuyRKp/view?usp=drivesdk)，回读名称、大小和父目录，未改共享权限。包含本轮及前批救援／历史图片修改。源码保持 `codex/rescue-import-materials` 未提交工作树，没有安装、推送或公开发布；手机尚未验收。

## 2026-11-01 AI 教务导入连续对话与预览

最新交付：用户要求精简信息、恢复蓝色气泡、取消阶段卡片，每轮对话附原图，并明确历史也保留／重发图片，“做完打包”；随后追加输入框柔性反馈、日视图今日助手关闭末尾闪烁，最后要求“继续”。已完成，完整 `assembleGithubRelease` 与十类 63 项回归同轮通过（5m24s，0 失败／错误／跳过），保留 R8、资源压缩、lintVital 和金标 true。历史图片独立私有保存并接通 V1 资产备份恢复，详情与通知恢复按需加载；旧预览选择不移动后续结果，技术记录默认折叠。输入框复用公共弹性控件，隐藏源卡同时关闭其原生材质，待弹层完整退出再交还，并统一末帧圆角。架构 606 文件、0 违规依赖，diff 检查通过。详情及测试命令见[本轮记录](reports/2026-11-01-ai-import-history-and-feedback.md)，日志 `tmp/ai-import-history-feedback-delivery.log`。

新包 `1.2.8_beta2 / 36`，7,774,531 字节，SHA-256 `af9592df816d4320d05d8ff7d59ffd0b9b4f6b6451903f2d3d276ce2e3199246`，V2 证书与此前候选一致。保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-history-feedback-20261101-af9592df.apk`；已上传既有测试包目录：[下载最新 APK](https://drive.google.com/file/d/1HYEvlCoA0lt7_74EMB8SW0tHRxd3np9q/view?usp=drivesdk)，回读名称、大小及父目录，未改共享权限。包含本轮全部修改与早前救援；未做手机 ROM 视觉验收，旧历史已经丢弃的图片无法补回。沿用 `codex/rescue-import-materials` 未提交工作树，无安装／推送／公开发布操作。

前批交付：用户明确要求“打包上传”。完整签名 `assembleGithubRelease` 2m23s 通过，保留 R8、资源压缩、lintVital 与金标 true；`1.2.8_beta2 / 36`，7,758,147 字节，SHA-256 `3bec5084c56d854513bb61a191a422cd67c02fc3f72a497e652e069c62f844e6`，V2 证书与此前候选一致。APK 保全于 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-typography-picker-20261101-3bec5084.apk`，上传既有“SleepDown 测试包”目录：[前批 APK](https://drive.google.com/file/d/1WVVoSEdGqC-2FSgCeMmK4KG-4aXMdpB6/view?usp=drivesdk)。已回读文件名、大小、父目录，未改共享权限。包含下述字体层级、模型选单位置/动画、居中圆形箭头、预览所属轮次及全部前批救援修复；没有安装、推送或公开发布。

当前追加：用户要求按 Codex 梳理本页字体层级，并确认模型 Popup 问题为“弹出位置或缩放方向不对”。已新增局部 `AiImportTypography`：系统字体 16sp 正文、14sp 中间进度、13sp 等宽执行/JSON、12sp 状态/脚注，16/18sp 半粗体标题；明暗主/次/弱灰色统一且校验对比度。模型选单修复提前隐藏/归还触发胶囊、选择后源文字变宽及完整关闭后重开复用旧测量坐标；中途反向打开保留弹簧会话。最终 Release Kotlin 与 4 类 8 项回归同轮通过（4m49s，0 失败/错误/跳过），含真实 Miuix Popup 底部向上、顶部移位后向下展开、退出保持源状态、Activity 暂停释放，以及既有对话/键盘用例。架构 605 文件、0 违规依赖，diff 检查通过。详情见[文字与选单记录](reports/2026-11-01-ai-import-typography-and-picker.md)。已包含本段最新云盘交付，尚未做手机视觉验收。

上一批源码：用户要求“回到最新”使用居中圆形向下箭头，并让下一句话接在所属轮次的导入预览下方。已将按钮改为输入框上方居中的 44dp 圆形，仅显示向下箭头并保留无障碍名称；每个不可变课表快照固定在首次产生它的轮次后，继承的相同结果不在新消息末尾重复追加，阶段选择/JSON 入口跟随最近预览。新回复独立显示，后续新课表追加为新的预览，旧预览导入仍使用其对应快照。Release Kotlin 和 5 类 38 项定向回归同轮通过（5m37s），含真实页面跨轮次/历史恢复/旧快照导入及圆形箭头点击；架构 604 文件、0 违规依赖。现已包含本段最新云盘交付，下方旧 `06b416e1` 不包含圆形按钮与预览位置修改。

前批交付：用户再次明确“内容要被输入框顶起，是的话就打包放云盘”。已确认行为为到底时内容随输入框实际占位上移，完成完整签名 `assembleGithubRelease`（2m20s，R8、资源压缩、lintVital、金标 true），并上传既有“SleepDown 测试包”目录。包为 `1.2.8_beta2 / 36`，7,758,147 字节，SHA-256 `06b416e18d2944569a634a5cdba867befc6ec30e5fe9c99dd0b7a7550bc48257`，V2 证书与既有 Release 一致。本地保全 `tmp/review-apks/SleepDown-1.2.8-beta2-ai-dialog-shortcut-20261101-06b416e1.apk`；[前批网盘 APK](https://drive.google.com/file/d/1hLSe4pKGkM6v0rPSGGKVWEZViVqj9RnC/view?usp=drivesdk)，已回读文件名、字节数及父目录，未更改共享权限。包含当次打包前的连续对话、浅色预览、键盘与 shortcut 修复及前批救援，不包含后续圆形箭头与预览位置修改。没有安装或公开发布。

后续用户追加“已到底时点输入框内容应顶起”和“凝光长按 shortcut 闪烁”。已将列表 viewport 边界、composer 实际底部 padding 纳入贴底跟随；原先上滑查看旧消息仍保持位置。shortcut 源卡隐藏时同时关闭原生材质可见性，关闭菜单后恢复原节点；浮层 host 提前测量，避免打开时等待首次定位的一帧空档。新增键盘回归在修复前明确失败，修复后 Release Kotlin 与 4 类 16 项回归同轮通过（4m54s），涵盖逐步键盘避让/窗口缩小、阅读位置保持、真实源卡及 overlay 的材质交接、连续开关和既有退出屏障/拖动。厂商 renderer 用测试替身，尚未做实际 ROM 视觉验收。详情并入下方界面记录，前批 69 项验证记录保留。

用户追加要求教务 AI 导入界面更接近 Codex，持续显示中间对话，并改善浅色模式预览彩字。沿用 `codex/rescue-import-materials`，没有覆盖此前救援改动。公开模型进度与执行消息按顺序进入 LazyColumn，每轮保留至多 128 条，跨轮次和历史恢复一起保留；旧 JSON 缺少新增字段可正常读取，仍沿用最近 8 轮与 2 MiB 上下文边界。当前状态可换行，停止水平追字；上滑查看旧消息后不再被流式更新或任务完成强制拉到底部，并提供“回到最新”。预览独立使用稳定主题底色、可读的课程色标题与面板正文色，文字对比度至少 4.5:1，不改首页课程卡片。

Release Kotlin 与 7 类 69 项定向测试同轮通过（2m42s），0 失败/错误/跳过；架构 604 文件、0 违规依赖，diff 检查通过。详见[界面优化记录](reports/2026-11-01-ai-import-conversation-ui.md)。代码尚未提交、推送或实机验收，最新打包上传见本段首条；下方旧 Drive 链接是此前救援包。其他活动任务记录保留。

## 2026-11-01 教务、凝光与自动刷新救援

本轮用户要求修复教务灵动岛黑色收拢/渐变展开及返回键层级、特殊课程与校区作息表头、教务底栏凝光、首页白色与默认菜单参数、拖动光效闪烁和震动；补充四川机电读取登录态提示“没有正在执行的拾光任务”，并要求检索 GitHub 自动刷新案例、验证差异弹窗与逐项覆盖。工作位于主目录新分支 `codex/rescue-import-materials`，基于原干净 HEAD `3cb7285f`，保留原有提交和其他工作树。

上述实现已本地修改；四川机电根因是普通 IIFE 启动异步流程但不返回 Promise，被包装器提前结束任务。旧包装器对新增回归明确失败，修复后的生产包装器通过本机四川机电三组模拟响应。统一 Cookie 恢复并保留较新凭证，后台按实际结果成功/失败/有界退避重试。差异核对模拟覆盖自动提醒、默认保留、全选后逐项取消，以及 Room 中只应用选中新增/删除、保留本地修改和防止旧快照覆盖。

最终同一轮 Release 编译与 15 类 96 项定向回归全部通过（4m48s，0 失败/错误/跳过），包含 2 项真实 Compose 弹窗操作和 6 项内存 Room 核对落库。Node 执行包装器/会话脚本、四川机电生产包装器三组模拟响应、603 文件架构扫描通过。此前混合变体构建的 2GB 堆不足已取消，最终使用单 worker 和 3GB 堆串行验证。详见[救援记录](reports/2026-11-01-import-material-rescue.md)。

用户随后明确要求“打个包放谷歌网盘”。完整签名 `assembleGithubRelease` 3m02s 通过，保留 R8、资源压缩、lintVital 与默认金标 true。包为 `1.2.8_beta2 / 36`、7,758,147 字节，SHA-256 `a109dc95ad599c7e5390f39f4ecfef7063c11de131e1dfdd56c2498941275751`，V2 证书与既有 Release 一致。本地保全 `tmp/review-apks/SleepDown-1.2.8-beta2-rescue-20261101-a109dc95.apk`，已上传既有“SleepDown 测试包”文件夹并回读文件名、大小与父目录：[网盘 APK](https://drive.google.com/file/d/1QxIgbixBC1iSXJ3RD3j3UD3l41jLfjjt/view?usp=drivesdk)。未更改共享权限。

代码和记录目前未提交、未推送；本轮没有新增 PR、公开发布或安装授权。已检查 5038、5037、5039 的 USB/无线设备和 mDNS 均为空，没有实机视觉或真实账号验收。原有活动任务记录保留。

## 2026-10-29 返回尾段衔接纠正

用户明确纠正“不是一直垫按钮，等返回动画快结束再垫”。本批替代此前 `bada208c` 的全程预铺：返回请求只准备圆角像素；系统在 BACK 尾段将已隐藏的源 View alpha 从 0 恢复时才挂载落点图，再沿用真实业务源恢复帧的 pre-draw 交接。仅处理 BACK 已开始的当前会话，忽略迟到 OPEN 恢复；无 alpha 信号的设备在结束回调交接，不猜固定时长。Release Kotlin 及四类 30 项原生图形/会话回归通过（5m52s），包含返回前段无垫图、尾段才出现、迟到 OPEN、无恢复信号与销毁释放。实际 ROM 观感尚未验证；#88 同轮修复 HD、节次上限与显示调用链，联合包由其报告维护。尚未发布或合并 #88/#89。

## 2026-10-29 返回末帧续修

用户明确反馈金标最后一帧衔接源闪烁，并要求提前出现。`bada208c` 在返回请求成功时预铺圆角落点图，完成回调恢复业务源后，在下一动画帧 pre-draw 移除；不再等 BACK 结束才创建衔接图。Release Kotlin 与原生图形/会话回归 29 项通过（1m12s），源销毁、取消和超时清理保留。时间/日期表头、列表按压胶囊、居中标签和特殊课程 Popup 在 #88 处理；本轮联合构建与实际安装记录以 #88 报告为准，未发布或合并。
## 2026-10-30 导入课程的校区自发作息改为按课时

用户要求把“某门课所在楼宇作息与课表不同”的上游数据映射为按课时课程，并复用 #88 已实现的当天表头替换与黄色节次标，不新增第二套作息、不写入作息库。PR #91（Draft，base #88 `codex/week-time-display`，head `codex/imported-course-bells`）只改导入侧：`ShiguangImportSession` 把只给整体起止的课程转成 `customPeriodTimes`，仅首尾边界取上游值、中间节次沿用目标作息，切分不成时回退整体区间；同时修正 `isCustomTime` 课程被清空节次的既有问题，并让 `day=0`、`number=0` 作息与超出学期的 `weeks` 不再中止整次导入（分别转待安排课程、不进网格、扩展总周数并提示）。表头替换与黄标仍由 `weekDayTimeline` 负责，本次未改显示层。

验证：`compileGithubReleaseKotlin` 通过；新增 `ShiguangImportSessionBellSyncTest`（6）与 `CampusBellFixtureTest`（1），既有 `ShiguangImportSessionCustomTimeTest`（4）、`WeekCourseBellTest`（9）通过。联合基线（#88 + #89）完整签名打包 6m58s 通过，1.2.8_beta1 / 36，APK 7,758,151 字节，经 5038 USB 覆盖安装到原 OPPO PLJ110 返回 Success；验收用 `tmp/验收-校区作息.json` 已推送至设备 Download。尚未合并或发布；表头黄标与卡片位置的实机观感待用户确认。

最新联合候选 `b5ef16f4` 已完整签名打包成功（5m57s），含时间/HD `2eb22f1e` 与金标 `56f7dde8`，1.2.8_beta1 / 36、金标开启；保全 APK `tmp/review-apks/SleepDown-1.2.8-beta1-hd-b5ef16f4-30b65f4f.apk`（主仓库相对路径），SHA-256 `30b65f4fc711ceb0b4832d412156afa00c72e19dca66199d3bdbb95ef853a7b2`。此前安装时离线，用户随后再次要求“安装”，已于 2026-10-29 17:07:01（Asia/Shanghai）经 SDK 37.0.1 客户端与同来源 5038 USB 服务覆盖安装到原 OPPO PLJ110（Android 17 / SDK 37），返回 Success，手机 base.apk SHA-256 与本包完全一致。5037/5039 和全部无线 mDNS 同时检查，无其他设备；保留数据，未主动启动，无需重新构建。源码保持时间 PR 分支；详细签名、通道及实际安装结果见[联合交付](reports/2026-10-28-time-gold-review-install.md)。实际界面与 ROM 观感待确认。

## 2026-10-29 HD、显示调用及手动时间边界

用户要求核对数据结构实际调用的显示方式，并明确停止设备采集，先修源码。#88 本批修复普通日期的课程投影只落在调休分支的问题，日视图复用完整日期周桶；当天/下周实际卡片时钟一致。手动新建/修改的普通自定义课程不能早于作息原点，用户明确教务导入和已有课程保留真实时间，名称/地点等非时间编辑不受影响，特殊课程独立时间不受限；临时补卡片高度方案已撤回。节数上限为当前作息从起始节次起实际剩余数量，选项压暗为胶囊；黄标数字白字，特殊课程三条信息胶囊，文字滚动无额外矩形侧裁切。

HD 移除表头重复侧栏留白及整个设置 Pane 的 56dp 下移，按 Tabbar 实际范围与详情标题/返回控件局部避让；侧栏内容固定测量，帧读数隔离到表面，HD 运动复用既有玻璃采样，停稳恢复，模糊用有界效果池。最终 Release Kotlin 与九类 62 项回归通过（7m14s），此前 bridge/Room/导出 53 项通过仅为兼容证据；架构 602 文件/0 违规。显示分支与验证见[本轮报告](reports/2026-10-29-hd-and-display-routing.md)。设备原旋转 0 已恢复，不继续采集性能。

#89 已推送 `56f7dde8`，返回只准备像素，BACK 源 View 尾段恢复 alpha 才垫图，避免全程垫第二个按钮；无恢复信号降为结束交接。30 项回归及 Release Kotlin 通过，ROM 观感待验收。本轮沿用已授权的联合打包安装，结果记入联合交付报告，不能把此前 cb02b47d 视为新修复已安装；仍未公开发布或合并这两个 PR。

## 2026-10-29 当天表头与界面续修

用户先看 JSON，随后明确开始修改；纠正时间不标红，只在异常上课时段把数字标由蓝改黄；创建安排的列表每一行按压背景要胶囊，特殊课程显示方式用 Popup。#88 `1e2125f9` 移除多余时间方式/说明，修正标签真实居中、逐行胶囊和 Popup；`32d1fa0d` 实现当天实际时钟表头及数字标策略，次日/其他周恢复，日视图复用，不写回数据或增加轴行。Release Kotlin 与 33 项定向回归通过（5m10s）。详见[本轮续修报告](reports/2026-10-29-date-rail-and-popup.md)。

#89 `bada208c` / 文档 head `f36b9c15` 已预铺返回圆角落点图，再按源恢复帧交接，29 项原生图形/会话回归通过（1m12s）。沿用打包安装授权准备联合候选；本轮检查全部 ADB 进程仅监听 5038/5037，两条通道 USB 与 mDNS 均无设备，已提示连接原 OPPO PLJ110。后续构建/安装结果记入联合交付报告，不能把此前 `b29fa88d` 的安装算作这次新包已安装。

联合候选 `cb02b47d` 已完整签名构建成功（4m58s），1.2.8_beta1 / 36、金标开启；APK `83777845…cf40e6` 保全于 `tmp/review-apks/SleepDown-1.2.8-beta1-daily-rail-cb02b47d-83777845.apk`。构建时设备离线；用户随后明确要求“安装”，已于 2026-10-29 10:41:30 经 SDK 37.0.1 客户端及同来源 5038 USB 服务向原 OPPO PLJ110（Android 17 / SDK 37）覆盖安装，Success，手机 APK SHA-256 与新包完全一致。5037 与两条通道 mDNS 同时查过，无其他设备；保留数据、未主动启动，无需重复构建。时间树保持原 PR 分支；完整签名、来源及实际安装结果见[联合交付记录](reports/2026-10-28-time-gold-review-install.md)。实际界面和 ROM 观感待用户确认。

## 2026-10-29 用户反馈修复

#88 继续于 `codex/week-time-display`：教务返回键安全区 `27a62492`；特殊课程 Miuix 字体、既有周次范围选择器、文字自动滚动，日期作息分组及胶囊选中态 `591fde68`；单课仅跟随当前课表或自定义时间、导入与旧编辑引用转实际时钟 `3bb3bf2d`。日期作息说明按用户要求改为“在不同时间应用不同的作息”。最终 Release Kotlin 和 57 项定向回归通过（4m30s），架构检查通过。旧引用保持兼容读取，编辑保存时转换，不静默批量改写用户数据库。详见[本轮反馈报告](reports/2026-10-29-time-ui-feedback.md)。

#89 后续 `e51ff0df` 显式传圆角 px，并使提交给系统的位图角像素本身透明；27 项原生图形与会话回归通过（1m32s），已推送 `d6f8c33b`。两项继续独立 PR；沿用用户打包安装授权，本地联合候选及安装结果继续记录在联合安装报告。未新增公开 Release 或合并这两个 PR。

本轮联合候选 `c5dfb5ef` 已完整签名打包成功（4m52s），1.2.8_beta1 / 36、金标开启；APK `b29fa88d…fa13b2` 已于 2026-10-29 01:26:36 经 SDK 客户端 → OPPO Connect 5037 服务 → 原 PLJ110 USB 覆盖安装，Success，手机 APK 哈希一致。首选 5038 与两条通道 mDNS 均查过，无其他目标；未停止 OPPO 服务、未清数据或自动启动。安装后恢复时间 PR 分支，联合分支及 APK 保留；详见[联合安装记录](reports/2026-10-28-time-gold-review-install.md)。视觉待用户确认。

## 2026-10-28 Beta1 已收束，后续两项独立修复

用户在本轮明确要求“以 1.2.8 beta1 为最新基线收束，整理、合并或关闭远端、本地 PR，获得干净工作区”，并要求建立时间显示和金标动画两个 PR；随后强调认定某个 Release 后“必须完成审查和合并，不要堆在上面”。该长期约束已写入 AGENTS.md，不能解释成仅有可选合并授权。

main 源码基线现为 `e72643f2`，包含 `v1.2.8_beta1` / `498d39cc` 的全部祖先。#79、#86、#87 已合并，#81 内容已被完整包含后关闭，过时的 develop 流程 #80 关闭。首轮完整 CI 的 12 项失败已逐项处理，真实稀疏节点导入回归已修复；五类 69 项定向回归与最终完整 CI #68 成功。版本保持 1.2.8_beta1 / 36，没有改标签、发布新包或新增安装。详细结果及九份新增具名 stash 的保全规则见[收束记录](reports/2026-10-28-beta1-consolidation.md)。以下历史段落中的 #86/#87 未合并及授权边界，只记录当时状态。

- [时间显示 PR #88](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/88)：`tmp/week-time-display` / `codex/week-time-display`。保留单一时间轴、起止时间贴卡片上下沿、当天日期作息替换；特殊课程独立/占位/整周智能模式、地点、备注及起止周；日期选择改二级胶囊弹窗并去掉上移/移除。Release Kotlin 与四类 39 项回归、架构检查通过，保持 Draft 等待设备观感。详见该分支 `docs/reports/2026-10-28-week-time-display.md`。
- [金标源 View PR #89](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/89)：`tmp/gold-source-corners` / `codex/gold-source-corners`。`e4f337ef` 将既有局部像素投影为完整、已 attach 的单一源 View，提供 Outline 和圆角软件采样，返回桥接同样裁切；保留会话释放及降级。GitHub/商店 Release Kotlin 与三类 26 项回归、架构检查通过，保持 Draft 等待 ROM 圆角、裁切和返回实机确认。详见该分支 `docs/reports/2026-10-28-gold-source-corners.md`。

本轮只授权并完成旧发布 PR 的收束；两个新增修复 PR 尚未发布或合并。后续继续对应分支，不在旧动画树重做。源码工作树通过提交或具名 stash 收口，原分支、旧 stash 和忽略素材保持可恢复，禁止把私有后端或原始用户数据作为清理对象。

金标 PR #89 的后续圆角反馈已在 `e51ff0df` 修正：View Bundle 显式传 px 半径，并将提交给系统的源/返回位图本身裁成透明圆角；Release Kotlin 和原生图形/会话回归共 27 项通过。保留原图、资源释放与降级。时间和界面反馈继续在 #88 处理，联合包与实际安装记录以其报告为准；未公开发布或合并这两个新 PR。
用户随后要求“打包安装”，已将 #88/#89 在本地集成至 `codex/beta1-review-install-20261028` / `140d9a34`，完整签名 GitHub Release 6m13s 通过、金标开启；APK `bd6211eb…a4d020` 已于 21:50 经 SDK 5038 USB 覆盖安装到原 OPPO PLJ110（Android 17 / SDK 37），返回 Success，手机 APK 哈希一致，未主动启动。用户确认 USB 就绪前已枚举 5038/5037 和无线 mDNS；未动 OPPO Connect 服务。两个 PR 继续独立、尚未合并或公开发布，视觉待验收；时间树已恢复原 PR 分支。候选、完整哈希、实际通道及保全 APK 见[联合安装记录](reports/2026-10-28-time-gold-review-install.md)。

## 历史：2026-10-27 课程时间模型重构已提交

**1.2.8 Beta1 已发布：** 用户确认日志、指定金标文案并授权“改完就可以发布了”。源码及双平台标签均为 `498d39cc`，主应用 `1.2.8_beta1` / 36；完整签名 Release 6m12s、18 条日志逐字比对、架构与包身份核验通过。GitHub Release `425042198` / Gitee `1245016` 均为预发布，四份公开附件摘要匹配，GitHub latest 仍为 1.2.7.1，Gitee 实际更新列表已含 Beta1。新主包 `f1eb232c…0f2429d`，组件沿用 6.0.19 / 259。详见[发布记录](2026-10-27-beta1-1.2.8-release.md)。用户明确本地 GitHub 凭据、不要浏览器已写入两处 AGENTS；发布使用本地 credential helper 和既有官方 API。没有合并 #86/#87，main 尚未包含发布源码；未新增 Beta1 安装或实机验收。

用户后续要求以后打包默认启用金标动画、按节次选中态为胶囊，以及详细设置重排。GitHub 渠道默认金标已开启（保留显式 false 对照），商店渠道关闭，提交 `b2c17770`；“学期与显示 → 特殊课程 → 调休 → 本课表作息（含选择、日期规则、节次编辑）→ 作息管理”的界面调整及滚轮胶囊在 `0aeedd59`。Release Kotlin 编译（2m51s）、两渠道生成配置核对及正式 Release（2m43s，R8/资源压缩/lintVital/V2 签名）通过。新 APK 位于本树 `app/build/outputs/apk/github/release/app-github-release.apk`，SHA-256 `13284189a6d91e129aaf3dd691d173fbd4f348718094777d4c80f25d2e4fb84d`，7,725,403 字节，1.2.7.1 / 35。用户确认单课弹窗只是新增行影响视觉重心，无需改变尺寸。安装目标仍为 OPPO PLJ110，用户表示稍后重连，新金标包尚未覆盖安装；另一台无线 25053RP5CC 不属于本次安装目标，未安装。

用户后续要求安装并修改 AGENTS.md。已通过现有 5037 USB 通道向 OPPO PLJ110（Android 17 / SDK 37）执行覆盖安装，返回 Success，手机 base.apk SHA-256 与本轮 `b20668c9…7db8de5` 一致；未主动启动。两处 AGENTS.md 均明确同时检查 USB、无线、现有 ADB 进程和监听端口，首选 5038 无设备时继续查询可用服务；不抢占 USB、不重启 OPPO 服务。此前“未安装”属于提交时状态，后续安装事实以本段和报告为准；真实导入、迁移和界面尚未手动实机验收。

现状已由 [#86](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/86) 保全，head `a13199bb`。本聊天用户确认方案并要求执行，随后要求一并解决 [Issue #85](https://github.com/xiaomanjun233/SleepDown-Schedule/issues/85)。实现已提交 [PR #87](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/87)，目标 main，依赖 #86；核心代码 `8296564d`、Issue #85 独立提交 `95340850`。工作树为 `tmp/course-time-model-room50` / `codex/course-time-model-room50`。39 类 296 项回归、正式 Release（9m44s）、V2 签名、架构及脚本检查通过，详细模型、APK 摘要与验证见[本轮报告](reports/2026-10-26-course-time-model-refactor.md)和[课程时间模型](architecture/COURSE_TIME_MODEL.md)。保持 Draft 等待真实教务/WakeUp 网络和真机视觉验收，未合并或发布；其他活动任务记录保留。授权包含本任务提交、推送、PR 及用户后来明确要求的打包安装，不包含合并或发布。

更新：2026-10-24，Asia/Shanghai。此页保存首页凝光修复任务的当前交接，保留依赖的架构任务历史；不代表主目录或其他 worktree 的任务已结束。接手前完整阅读 [AGENTS.md](../AGENTS.md)，再核对实际 Git、PR、用户新指令与本页是否一致。流程和交接字段见 [DEVELOPMENT_WORKFLOW.md](DEVELOPMENT_WORKFLOW.md)。

给下一位助手的简短入口：

> 先读 AGENTS.md 和 docs/AI_HANDOFF.md，核对当前分支、工作树及 PR 状态，接着完成未完事项。沿用可核实的用户授权和已有成果，按本次变化选择验证；遇到差异先查事实并更新交接。

## 本次首页凝光修复

**2026-10-26 金标返回与卡片底色已交付：** 用户确认按钮闪在“返回落回按钮时”，课程管理误取内部胶囊颜色。以上包 `7c052ae8…` 为基线，118 生产文件起始核对一致；四个生产文件修改：实际卡片底色与原生锚点共用函数、明暗衬底合成和最新返回颜色；原两帧桥接改为来源下一次 pre-draw 撤除，防止半透明按钮叠亮，并保留分离/后台无绘制的有界清理；不立即 recycle 仍可能被 RenderNode 引用的桥接像素。最终 3 类 28 项及完整金标签名 Release 7m21s 通过；120 源码摘要和实际包签名/门控/原曲线/新桥接反汇编核对通过。新包主目录 `tmp/review-apks/SleepDown-gold-return-fill-20261026.apk`（`488fb102…`，7,675,359 字节，`1.2.7.1` / 35）已传原私有 Drive 并双回读，准确链接见共享交付清单，历史 14 项保留。详见[本轮记录](reports/2026-10-26-gold-return-and-card-fill.md)。D 盘缓存，不安装/提交/推送/发布；未动后端，手机返回闪烁与实际底色待验收。

**2026-10-25 表面采样、设置同步与浮动顶栏交付：** 以上包 `988fe440…` 接续；液态课程以中性灰轻提亮、编辑头部采样完整外壳+字段、渐变 shader 坐标/颜色修正、编辑与口令表单局部高斯增强；二级页按钮独立浮动并保留标题留位/隐藏触摸语义。同日时间分行、单条超长自动滚动；金标移动表面色独立于页面底色，返回末帧用真实源控件短桥接；快速设置按已保存基线逐字段重基，保留未保存编辑；周数 Medium/轨道对齐、全卡片六组甩尾、设置页预热、凝光隐藏材质分级。最终 6 类 65 项与完整金标签名 Release 同次 8m29s 通过；118 源码哈希和实际包签名/门控/原曲线/路线/高斯标记核对通过。新包主目录 `tmp/review-apks/SleepDown-ui-surface-sync-20261025.apk`（`7c052ae8…`，7,675,359 字节，`1.2.7.1` / 35）已传原私有 Drive 并双回读确认，链接见主目录交付清单，历史 13 项完整保留。详见[本轮报告](reports/2026-10-25-surface-sync-and-floating-toolbar.md)。用户明确更新现有线上后台，私有后端已复核部署并通过数据库副本/健康/资产哈希/鉴权检查；详情只在忽略的后端目录。构建期间主目录被其他工作切至 `main` / `9b6acbb2`，本动画树仍为 `f0d0f8ba`，没有混用。D 盘缓存；未做 Android 安装、提交、推送或发布，手机材质/触摸/FPS 待验收。

**2026-10-25 液态高斯、双列特殊课程与凝光打开交接交付：** 接续上包 `b42cae6e…`，液态课程编辑/个性化/添加/口令/公共表单与 Picker、QuickSheet 恢复半分辨率局部纯高斯，保留透明课程/面板色与默认描边，不启用 lens/vibrancy/depth；外壳导出不含表单，来源仍单向。液态课程卡片原绘制压暗从 8% 调到 12%，文字估算同步。课程管理按同日合并单行胶囊、星期一次、超长时间横滑，图标居中。用户追加要求已纳入：特殊课程列表用课程管理式双列 Miuix 卡片分行展示信息，编辑页保存/删除复用通知设置按钮并放普通滚动内容中，公共按钮新增默认 enabled；真实卡片金标与非金标滑入保留。凝光课程/个性化打开侧与液态统一按展开量 24%～62% 交接，初始和打断重播路线均接入；凝光关闭交接与所有几何/时长保留。最终 3 类 42 项（含原关闭帧与新策略连续打断）和完整金标签名 Release 7m10s 通过；112 源码哈希、实际包签名/门控/高斯标记/旧返回路径核对通过。新包主目录 `tmp/review-apks/SleepDown-dialog-gaussian-day-chips-20261025.apk`（`988fe440…`，7,675,359 字节，`1.2.7.1` / 35）已传原私有 Drive 并回读确认，链接见主目录交付清单。详见[本轮报告](reports/2026-10-25-dialog-gaussian-and-day-chips.md)。未改数据库/备份/时间规则，D 盘缓存不变；未安装、提交、推送或发布，实机视觉/触摸/FPS 待验收。此前两轮中间构建未上传，以下均为旧交付历史。

**2026-10-25 课程管理与玻璃可读性交付：** 在 `af04869b…` 基线上优化特殊课程独立编辑页：基本信息/显示方式分组，全宽保存按钮与确认图标，删除独立红色操作并保留确认。通过 GitHub plugin 核对 Nexio 最新 `21919ead`，课程管理列表按用户要求省略教师、汇总地点并加图标，安排采用最多四个轻染色图标胶囊与剩余数量提示，手机/横屏共用；详情字段保留。特殊课程占位 blur 2.25→10dp，原生模糊比例 1.4；液态课程材质绘制回调轻压 8% 亮度，文字对比度估算同步，无新增采样/离屏层，不影响凝光和简单高斯。仅五个生产文件变动，未改数据/时间/状态机。完整金标签名 Release 5m21s、112 源码哈希和实际包门控/签名/原路线核验通过；视觉调整未重跑旧测试。新包主目录 `tmp/review-apks/SleepDown-course-management-readability-20261025.apk`（`b42cae6e…`，7,675,359 字节，`1.2.7.1` / 35）已传原私有 Drive 并回读确认，准确链接见主目录交付清单。详见[本轮报告](reports/2026-10-25-course-management-and-glass-readability.md)。D 盘缓存继续使用，未安装、提交、推送或发布，实机视觉/触摸/FPS 待验收。以下保留上轮记录。

**2026-10-25 特殊课程金标与甩尾交付：** 在上一候选 `194cd402…` 基线上新增 `special_course_to_editor`，点击现有/添加特殊课程卡片先进入独立编辑 Activity；金标走真实卡片锚点，非金标普通滑入，沿用三种时间方式与保存/脏稿确认。只截一次源卡片，删除时撤销返回目标，首帧交接最多 6 个并清理；周视图特殊课程行接入现有周切换和首页切换甩尾，计入既有性能策略。9 类 67 项和完整金标签名 Release 7m31s 通过；110 生产文件哈希、正式签名及实际 APK 的门控/宿主/滑入资源/甩尾标记核验通过。新包主目录 `tmp/review-apks/SleepDown-special-course-gold-tail-20261025.apk`（`af04869b…`，7,658,975 字节，`1.2.7.1` / 35）已传原私有 Drive 目录并回读确认，链接见主目录交付清单。详见[本轮报告](reports/2026-10-25-special-course-gold-and-tail.md)。数据库/时间规则未变，缓存和临时文件仍在 D；未安装、提交、推送或发布，手机视觉/触摸/FPS 待验收。以下原文保留历史含义。

**2026-10-25 特殊课程与快速设置交付：** 用户要求撤掉诡异展开表单和独立新增按钮，改为标准 Miuix 卡片、二级管理页内添加／编辑／删除；追加要求时间限制显示位置，并完整复用普通课程“按节次／自定义时间／按课时”。已完成，选项限定所在间隙或覆盖区间整体前后边界；可选 JSON 字段保存模式，按节次随作息、其他模式保留自定义钟点，旧数据兼容。落库事务保留其他时段／设置并拒绝陈旧编辑，旧节次可重新选择。快速设置的液态玻璃组内增加留白，当前周状态放右侧，三个开关移除解释。仍使用本树，保留首页材质和动画基线。5 类 73 项通过，最终完整金标签名 Release 5m58s 通过；104 源码哈希、正式签名与实际 APK 内容核验通过。新包主目录 `tmp/review-apks/SleepDown-special-course-settings-quick-sheet-gold-20261025.apk`（`194cd402…`，7,657,023 字节，`1.2.7.1` / 35）已作为新文件上传原本人私有 Drive 目录，回读确认大小／归属／私有／可下载，准确链接见最新交付清单。详见[本轮报告](reports/2026-10-25-special-course-settings-and-quick-sheet.md)。缓存及临时目录继续在 D；未安装、提交、推送或发布，手机 UI／触摸／FPS 待验收。以下旧轮记录保留。

**2026-10-24 最终综合交付（覆盖下方“正在构建/尚未上传”的过程状态）：** 用户要求特殊课程参考 Nexio、修正错误基线，并明确不要弹窗。已在本动画工作树保留金标/连续打断/实时模糊/周日规则，完成特殊时段共享行轴、连续星期占位材质、左侧时间与设置内展开编辑；复制、移动/缩放、返回同步实际行列，两种旧 48 结构兼容升 49。最终 10 类 113 项及完整金标签名 Release 同次 7m21s 通过；99 生产文件哈希、正式 v2 签名和实际 APK 门控/新功能核验通过。主目录 `tmp/review-apks/SleepDown-special-slots-live-blur-gold-20261024.apk`（`d8c1a765…`，7,640,639 字节，`1.2.7.1` / 35）已上传原本人私有 Drive 目录，并回读确认归属、大小、私有与可下载；准确链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。详见[集成报告](reports/2026-10-24-special-course-placeholder-integration.md)。缓存/临时目录仍使用 D；未安装、提交、推送或发布，手机 UI/FPS 待验收。以下原文保留为历史过程。

2026-10-24 特殊课程续作：用户确认“大肥鱼”的问题是 UI 与错误代码基线，要求参考 Nexio，最后明确不要弹窗、只留玻璃/凝光占位胶囊。已把主目录该功能移到本动画工作树，改为独立共享行轴、连续星期共用占位材质、左侧时间栏；详细设置内展开编辑，不增加特殊课程弹窗。复制、返回锚点、移动/缩放同步新轴，周日起始按实际列序落点。两边旧候选都用了 48 但列不同，现升 49 兼容任一结构并保留数据。初次数据集成 5 类 66 项通过；澄清 UI 后重做，当前正跑最终 10 类回归及完整金标 Release，日志主目录 `tmp/verify-time-slots-placeholder-gold-final-20261024.log`，尚未上传新包。旧 `f3f7b681…` 实时模糊/周日候选已通过 133 项和完整 Release，但被本轮集成替代，未上传。详情见[特殊课程集成](reports/2026-10-24-special-course-placeholder-integration.md)。保留只传私有 Drive、不安装、不提交/推送的授权；真机 UI/FPS 待验收。下段为本轮前期过程记录。

2026-10-24 当前续修：用户要求液态不再用截图假卡片，改低成本实时模糊；详细设置接金标，快速设置合并当前周/状态并加周首日。已确认周日开关同时影响排列与教学周边界。完成代码接入及 Room 47→48 默认关闭迁移、备份和 ICS 兼容，正用 D 盘缓存运行定向回归和完整金标 Release。用户要求缓存迁出系统盘，约 6.6 GB 依赖已复制到主目录 `tmp/build-cache/gradle`，新构建入口同步设置 TEMP/TMP 到 D，用户级 GRADLE_USER_HOME 也已设置；旧 C 盘缓存仍有其他 Gradle 进程在用，未删除/停止。新包尚未生成或上传，不能用旧包代替。详情见[本轮报告](reports/2026-10-24-live-blur-quick-settings-sunday.md)。继续沿用只传包、私有 Drive 目录授权，无安装、提交、推送授权。

2026-10-24 原曲线重播与并行输入候选已交付：用户拒绝 `b9d60070…`，明确从打断位置直接重播原退出曲线、不要分段；双指均不打开，首卡普通开合期间拒绝其他站位，主动打断后才允许另一卡独立并行。本轮已按此重做三条路线，并修复液态并行无截图源层只有文字的问题：补课程染色/公共描边，液态实时绘制自己的外壳，复用已有模糊；彩字改为亮背景白色软阴影、暗背景黑色，保留采样冻结。10 类 113 项回归和完整金标签名 Release 同次 7m17s 通过；68 文件哈希、签名、实际门控和原曲线重播调用均核对。新包主目录 `tmp/review-apks/SleepDown-authored-exit-input-gold-20261024.apk`（`5786df7b…`，`1.2.7.1` / 35）已上传原本人私有 Drive 目录，metadata 与目录均回读确认大小、归属、私有和可下载；准确链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。报告位于动画工作树 `docs/reports/2026-10-24-authored-exit-input-and-liquid-parallel.md`。额外材质像素测试受 Robolectric 截图/软件 RuntimeShader 限制无法执行，已删除该额外测试且未削减高光；手机材质、观感及帧率待验收。没有安装、提交、推送或发布。下段均为旧候选历史，不代表用户认可。

2026-10-24 最新实际速度弧线候选已交付：用户拒绝 `798ccdb2…` 的中断观感并要求先搜索。已查 Android 官方/源码、Apple WWDC 及 SVG 规范，撤掉卡片 raw 制动与归旧轨残差，中断时以当前可见帧和像素/秒速度重建独立二次 Bezier；正常完整开合、原站位与独立会话保留。8 类 106 项回归和完整金标签名 Release 同次 6m58s 通过，66 个生产文件哈希、正式签名、实际门控与新 Flight 均核对。新包主目录 `tmp/review-apks/SleepDown-world-velocity-arc-gold-20261024.apk`（`b9d60070…`，`1.2.7.1` / 35）已作为新文件上传原本人私有 Drive 目录，metadata 和目录回读确认大小、归属、私有与可下载，准确链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。详情见[调研与修复](reports/2026-10-24-world-velocity-retarget-research.md)。没有安装、提交、推送或发布；手机新观感/帧率待复验，旧候选不是用户验收通过。

2026-10-24 关闭曲线续修已传包：用户确认上包打开正确，明确保留原关闭曲线、仅在打断节点续接原回程。本轮恢复课程、个性化和加号菜单独立关闭几何，每会话衔接当前帧/切线，打断返回局部制动后接回原时钟速率；打开曲线与背景续接不改。8 类 103 项回归与完整金标签名 Release 同次 6m51s 通过，66 个生产文件哈希、正式签名、实际 APK 金标路径和新残差实现已核对。新包主目录 `tmp/review-apks/SleepDown-original-return-curve-gold-20261024.apk`（`798ccdb2…`，`1.2.7.1` / 35）已上传原本人私有 Drive 文件夹，metadata 和目录回读确认私有、字节数及可下载；准确链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。详见[关闭曲线续接报告](reports/2026-10-24-original-return-curve-continuation.md)。没有安装、提交、推送或发布，手机关闭观感/帧率仍待复验。以下为上次候选与过程记录。

2026-10-24 最新候选已交付：正常动画速率、固定原站位重开、系统动画倍率及收尾帧复用均已进入主目录 `tmp/review-apks/SleepDown-morph-rate-anchor-20261024.apk`（SHA-256 `ee638f74…`，`1.2.7.1` / 35）。最终 4 类 42 项回归与完整金标签名 Release 同次调用 6m45s 通过，63 个生产文件哈希、实际 APK 门控和正式签名核对通过；已作为新文件上传原本人私有 Drive 目录并回读确认，准确链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。用户要求的原站位是在卡片尚未归位时仍可点击，已通过连续点空站位 8 次、内容只挂载一次的 Compose 触摸验证；手机视觉速率/帧率仍待验收。详见[本轮报告](reports/2026-10-24-morph-rate-and-original-anchor.md)。没有安装、提交、推送或发布；下段构建中为此前过程记录。

2026-10-24 速率与原站位续修：用户反馈上包速率混乱，并明确单卡连续打断须在关闭途中点击固定原站位重开。本轮恢复课程 380/440ms、个性化 340/220ms、一级菜单 260/300ms 及背景原曲线，仅中断时作保留速度、边界内制动和有限时长续接；修复防重复判断吞掉关闭同卡，并补固定原站位热区与优先路由。4 类 40 项定向回归通过（含连续点空站位 8 次、只挂一份内容），完整金标 Release 构建中。当前详见[本轮报告](reports/2026-10-24-morph-rate-and-original-anchor.md)；原只传包授权持续，不安装、不提交或推送，手机视觉与帧率未验收。以下是旧候选与本轮过程记录。

2026-10-23 最新交付完成：下段连续打断候选 `eaaf6f19…` 已作为新文件上传原本人私有 Drive 测试包目录，metadata 与目录列表均已回读确认名称、7,624,231 字节、归属、未分享与可下载。准确链接已更新到主目录 `tmp/review-apks/remote-delivery-20261023.json`。7 类 63 项回归与完整金标 Release 均通过，未安装或实机验收；后续“待回读”是本次交付过程记录，现已完成。

2026-10-23 连续打断续修：用户确认旧锚点已经对齐，随后反馈另一助手候选的液态课程管理返回右上角按钮消失、课程内容交接、个性化内容形变和顶栏渐变模糊，并明确区分“跳过”与“保留速度的打断”、同卡快速反向与多卡连续输入，要求兼顾性能。本轮新增按卡片独立会话、保留速度的可重定向弹簧、运动期上滑/真实课程点击路由及退出 GPU 录制层；修复按钮返回真实录制、个性化显式放置层缩放，液态交接按展开量 24%～62%，顶栏 82dp/22dp 只采样滚动表单。7 类 63 项定向回归、完整金标 Release（5m04s）、正式 v2 签名、实际 APK 门控与 63 个生产文件哈希均通过。主目录候选 `tmp/review-apks/SleepDown-interruptible-home-gold-20261023.apk`，SHA-256 `eaaf6f19…`，`1.2.7.1` / 35；云端交付待回读。具体状态见[本轮记录](reports/2026-10-23-interruptible-home-flights.md)。没有手机视觉/帧率验收，不安装、不提交或推送，按既有授权只传包。以下是此前候选历史。

2026-10-23 21:23 动画续调：个性化内容层改用课程卡片的交接方式（目标尺寸 + TopStart 原点非等比拉伸 + 预载叠化），液态叠化窗口 18%～50% → 12%～44%（开合共用，反向连续）；同卡片连续打断已接：`openCourseEditor` 在 Closing/Disposing 允许同课程并复用上次源快照，宿主识别恢复后跳过 Preparing/snap，从当前进度等比缩时回到 Open。反向途中点另一张卡仍被忽略；并行动画（关闭 A 同时打开 B）未实现，需在「双会话」与「快照幽灵」之间选型，详见[本轮报告](reports/2026-10-23-personalize-handoff-and-interrupt.md)。编译 41s、完整金标 Release 6m23s 通过，候选 `tmp/review-apks/SleepDown-personalize-handoff-gold-20261023.apk`，SHA-256 `159dc80b…`，`1.2.7.1` / 35。无实机验证。

2026-10-23 20:54 用户要求回撤上一轮四项改动，已按文件级还原：移除 `TransitionPayload.restoreSourceOnClose` 与宿主的提前释放分支、两条导入历史路线的标记；液态预载叠化回到 18%～50%；`CourseEditorFixedHeader` 回到 104dp / 12dp / 0.64 / 0.5 并移除 `gradientBackdrop`；个性化内容回到居中缩放。相关设计文档与专项报告一并撤回，源码状态与 20:14 候选一致，当前可用包仍是 `tmp/review-apks/SleepDown-import-history-return-gold-20261023.apk`（SHA-256 `31fb5228…`）。回撤未触碰上一轮的按钮录制层改动，也没有安装或提交。

2026-10-23 20:14 返回表面续修：用户指出返回“导入历史”时落点的红色按钮是空白，要求按右下角加号的方式处理。根因是 `ManualImportToHistory` 的锚点位图从 `detailScreenGraphicsLayer` 按按钮窗口坐标裁切，而手动导入表单挂在 `HomeMenuDestinationOverlay`，不在该录制层内，裁到的是壁纸衬底。现为表单底部 `DialogLiquidButton` 增加独立 `GraphicsLayer`，空闲时按请求录制真实按钮，开场与返回都用这张表面；页面快照只留作背景 underlay 与兜底。编译 4m07s、完整 `assembleGithubRelease "-Psleepdown.sharedViewKitTest=true"` 6m06s 通过，候选主目录 `tmp/review-apks/SleepDown-import-history-return-gold-20261023.apk`，SHA-256 `31fb5228…`，`1.2.7.1` / 35，正式签名与两个开关已核对。没有设备安装或返回视觉验证；历史条目仍走页面裁切，未改。详见[本轮报告](reports/2026-10-23-import-history-return-surface.md)。

2026-10-23 19:30 接手续作：用户确认此前“锚点外观不匹配”已解决，并要求继续按文档接入金标无缝动画。按[接入调查](reports/2026-10-21-sharedviewkit-integration-audit.md)顺序补上 P2 的“首页菜单 → 课程管理”：新增 `NativeCourseManagementActivity`（继承原页面，仅作不透明宿主）、Manifest 用 `AppTheme.NativeDetail` 声明，并把 `home_to_course_management` 加入 Kit 候选。开场源仍为整张菜单快照、返回锚点仍为真实加号/Dock 按钮，Legacy 几何与时长未改；门控、商店排除与横屏/平板 Legacy 路径不变。定向 3 类 24 项回归通过，完整 `assembleGithubRelease "-Psleepdown.sharedViewKitTest=true"` 7m59s 成功，候选主目录 `tmp/review-apks/SleepDown-home-course-management-gold-20261023.apk`，SHA-256 `33343e2e…`，`1.2.7.1` / 35，正式签名与打包 Manifest/DEX 已核对。用户同时要求定期回报进度并在打包后交付产物，本轮按当前对话交付，未使用 IM/邮件通道。没有安装、推送、PR 或发布；真机开合仍未验收。详见[本轮报告](reports/2026-10-23-home-course-management-gold-route.md)。

2026-10-23 18:28 续修已传包：用户确认上包的液态叠化偏晚、ChatGPT 仍提示未使用工具（选中 6 Luna），并追加锚点仍不匹配。液态课程编辑/个性化叠化提前至原始进度 18%～50%；ChatGPT 改用官方支持的 developer additional_tools 输入，并修复 SSE 完成对象覆盖掉已完成工具事件的问题。金标返回漏传真实位图已补：设备声明支持时传 sharedView.bitmap，应用内返回复用原 FAB 快照层，保留完整位图生命周期。两批 10 类 128 项回归与完整金标 Release（4m35s）通过；新包主目录 `tmp/review-apks/SleepDown-early-handoff-chatgpt-gold-return-20261023.apk`，SHA-256 `7a35136e…`，版本仍 `1.2.7.1` / 35，正式签名、实际 APK 金标门控/返回位图代码与 52 文件哈希核对通过。已作为新文件上传原私有 Drive 目录并回读确认，链接见主目录 `tmp/review-apks/remote-delivery-20261023.json`。没有真实账号或本候选设备验证；待用户确认锚点是否也有位置/大小偏差，当前已确定并修正的是位图漏接与副本外观。没有提交、推送或发布。详见[本次续修报告](reports/2026-10-23-early-handoff-chatgpt-and-gold-return.md)。下面均为旧候选历史，不代表真实账号或锚点已经验收。

2026-10-23 17:52 最新截图续修已交付：统一凝光首页表单的原生模糊与透明染色、控件反色、真实 FAB 返回快照、凝光课程材质归属、液态课程源快照动态模糊叠化、104dp 无提亮顶栏渐变与 Kyant 默认描边。用户确认 ChatGPT“回复无法读取，没出现工具执行记录”；明确课表请求现在首轮先走只读工具，保留 SIWC 必需的 namespace，结果往返与有界重试经过脚本验证。6 类 55 项定向回归及最终完整金标 Release（4m58s）通过；新候选为主目录 `tmp/review-apks/SleepDown-visual-feedback-gold-20261023.apk`，SHA-256 `13221a0b…`，版本 `1.2.7.1` / 35，正式签名、生成开关与实际 APK 门控均已核对，46 个生产文件哈希无漂移。已作为新文件上传私有“SleepDown 测试包”并回读验证，实际链接留在主目录 `tmp/review-apks/remote-delivery-20261023.json`。只传包授权持续有效，不再等待 ADB；真实账号和手机视觉/性能仍待用户安装复验。源码均未提交，未推送或发布；详见[本次续修报告](reports/2026-10-23-visual-feedback-and-chatgpt-tools.md)。以下为此前候选与安装的历史记录。

2026-10-23 最新交付方式：用户明确改为只传 APK，并批准上传到已连接 Google Drive，要求在本人账号建专用传包目录。已创建私有“SleepDown 测试包”，最新金标透明候选 `f671eb08…` 已上传并移入；云端大小、目录归属、未分享状态与可下载标记均已回读确认。实际文件夹及文件 ID / 链接保存在主目录忽略文件 `tmp/review-apks/remote-delivery-20261023.json`，后续传包复用该目录。此轮不再等待 USB 连接；手机下载安装尚未验证，下面“尚未安装”指没有设备安装证据。

2026-10-23 安装后最新修订：用户指出上一包没有金标、液态材质应保留颜色和透明度，并反馈凝光口令外观变化。已确认上一命令漏传 `-Psleepdown.sharedViewKitTest=true`；重新构建时显式启用。液态弹窗现在只绘制原染色和高光描边，透明透出已有全屏模糊，自身不采样下层；凝光口令已恢复原材质分支。最终完整 Release 4m14s 成功，候选为主目录 `tmp/review-apks/SleepDown-import-dialog-fixes-gold-transparent-20261023.apk`，SHA-256 `f671eb08…`，版本仍 `1.2.7.1` / 35；签名及实际 APK DEX 的本地金标门控已验证，旧 `1d492c15…` 不再用于验收。准备安装时手机已断开，5037/5038、mDNS 和其他 ADB 服务均无目标；已向用户索取恢复连接或当前无线端点，新包尚未安装。下一步复查设备后覆盖安装，保留数据；不要重建不带上述参数的普通包。源码、验证与连接边界见[本轮报告](reports/2026-10-23-import-dialog-and-course-fixes.md)。未提交、推送或发布，以下旧安装记录保留历史含义。

2026-10-23 用户追加本轮导入、液态弹窗、刷新保护、ChatGPT 工具、issue #82 与节次保存问题。继续在本工作树 `codex/sharedviewkit-ai-history` / `f0d0f8ba` 上修复，开始时已有教务金标和导航等未提交改动，均保留；没有回退到主目录旧代码。9 类 75 项定向回归与最终完整签名 Release 通过，最终 APK 在主目录 `tmp/review-apks/SleepDown-import-dialog-fixes-20261023.apk`，SHA-256 `1d492c15…`，`1.2.7.1` / 35；最后的网页刷新绑定保护已核对进入 Release。用户随后要求“安装看看”，已于 12:43:55 经 SDK 客户端和现有 5037 OPPO USB 服务覆盖安装到 PLJ110（Android 17），设备 APK 哈希匹配，未清数据或主动启动。5038 无设备、两通道 mDNS 均无端点，没有终止第三方服务。实现、通道来源与最终验证见[本轮报告](reports/2026-10-23-import-dialog-and-course-fixes.md)。本轮全部修改仍在本地未提交，未暂存用户其他改动，未推送、开 PR、合并或发布；尚未实机视觉和真实账号验收，以下活动任务与历史记录保留。

2026-10-22 本会话用户明确要求上线后端、按文档继续无缝动画并打包安装。后端已在主目录的私有部署流程上线，备份与细节仅留在私有目录。本工作树接续 `501cb1a8`，新增第四条手动导入→历史 Kit 候选及实时按钮返回锚点，并把主目录模型策略适配到本分支的 `ManagedAiRemoteConfig` 架构。完整签名 Release 与七类 41 项测试成功（8m59s，0 失败/错误/跳过）。新包 `tmp/review-apks/SleepDown-sharedviewkit-policy-20261022.apk` 已于 20:16:07 通过 SDK 客户端、现有 5037 USB 服务覆盖安装到 PLJ110（Android 17），设备 APK 哈希一致，未清数据或主动启动。用户明确允许本次 5037，随后要求 AGENTS.md 自动寻找所有可用通道，两处指南已同步。源码与验证见[本批集成记录](reports/2026-10-22-manual-history-and-managed-policy.md)。未合并、推送、发布或完成实机视觉验收；以下既有任务记录保留。

2026-10-22 新增独立任务收尾：用户要求接续另一助手的 AI 历史 SharedViewKit 扩展。实际工作树为 `tmp/sharedviewkit-ai-history`，分支 `codex/sharedviewkit-ai-history`，基线 `5b62be48`。三条候选路线、软件快照、页面底色、实时返回锚点和重复导航保护已完成；完整签名 Release 与 4 类 26 项定向回归通过。APK 在主目录 `tmp/review-apks/SleepDown-sharedviewkit-ai-history-20261022.apk`，版本仍为 `1.2.7.1` / 35，本地候选启用金标试点，尚未实机验收。没有安装、推送、合并或发布。详见[独立收尾记录](reports/2026-10-22-sharedviewkit-ai-history-handoff.md)。以下原有凝光任务记录保留。

2026-10-22 用户纠正：卡片的光应保留，只修复布局裁切黑边，表单在动画中途叠化。`94b552d2` 恢复卡片/移动副本的焦散，`2a470290` 修正资源作用域，`2a52e402` 将裁切放在完整外扩容器上；去掉普通暗色投影，大编辑器继续不带课程焦散。`acbeb9d1` 保留预载，在原始时钟 35%～70% 互补叠化两类表单，参数集中在既有 `glass/LiquidMorph.kt`，路径和总时长未改。最终源码 `2a52e402` 完整签名 Release 与 4 类 80 项定向回归成功（8m42s，0 失败/错误/跳过），567 文件架构扫描/14 项检查器回归/文档链接及 diff 检查通过。新包 `tmp/review-apks/SleepDown-course-glow-crossfade-2a52e402-20261022.apk`，SHA-256 `55b00126418162d49159938cb8b72b1f99a09fffd67243f00c3051efd0529715`；版本仍为 `1.2.7.1` / 35，v2 签名及证书匹配通过。金标未生效确认为课程管理→详情，但用户随后明确“手机不在，先不修这里”；本轮不再动金标，也没有设备安装或视觉验收。旧安装包不是本次候选，不把之前安装或构建当作本轮实机证据。详见[本轮记录](reports/2026-10-22-course-glow-and-midway-content.md)。

最新续修：用户在已安装包上反馈编辑展开亮框、拖动全屏闪光、滚动底部黑边，并要求凝光表单在动画中直接显示，同时核对金标未激活。`94307b41` 删除课程外部焦散/elevation、恢复裁切并限制独立 halo；`e9bec46c` 将凝光课程编辑/个性化改为 Preparing 完整布局、随 Morph 显示并保留至关闭完成，材质能力判断集中在既有公共 provider；`732c656f` 允许显式本地金标属性进入签名 Release，普通构建仍默认关闭，仅课程管理→详情为候选。首轮 102 项回归通过；最终源码 `732c656f` 完整签名 Release 构建及预载/课程数据/拖动状态 27 项回归成功（9m54s，0 失败/错误/跳过，两轮含重复项）。用户重新连接手机后，经项目默认 5038 通道在 PLJ110（Android 17）覆盖安装成功，系统更新时间 18:13:44，未清数据或自动启动。本轮包为 `tmp/review-apks/SleepDown-native-preload-pilot-732c656f-20261021.apk`，SHA-256 `125790245e56371e3a571f464741e449bffdc25931f06ae4b8caf4f155eb775c`；版本仍为 `1.2.7.1` / 35，签名核验通过。不要把旧 `ef98129a` APK 当作本轮产物。实际闪烁/黑边、预载流畅度及 ROM 金标接管仍待场景验收，不能以安装或开关替代。详见[后续反馈与验证](reports/2026-10-21-native-morph-live-content-feedback.md)。不合并或发布。

独立工作树 `tmp/home-accent-icon-study/`，分支 `codex/home-material-corrections`，基于 #79 的 `bfb5eecd`。用户要求修复首页凝光主题色偶发变白，以及让课程卡片复用 Dock 的晶莹光效；后续明确取消自绘图标，样稿已撤出，现有图标保留。实现、验证边界与依赖 PR 顺序见[本次记录](reports/2026-10-21-coloros-home-material-fixes.md)。用户随后明确要求“打包安装”，并要求“换个通道”，授权本次覆盖安装及 5037 通道例外；没有合并、版本变更或发布授权。

本批 `25a839aa` 为主题色修复，`5805745b` 为课程光效，可单独回退；关联 [PR 检索](https://github.com/xiaomanjun233/SleepDown-Schedule/pulls?q=is%3Apr+head%3Acodex%2Fhome-material-corrections)。最终代码 `compileGithubReleaseKotlin` 及 Dock 取色/Compose 边界/圆角三类 12 项回归成功（5m11s），0 失败/错误/跳过；567 文件依赖检查与 14 项检查器回归通过，无新增豁免。尚未实机验收主题色、外轮廓焦散阴影和系统效果开关。

2026-10-21 已从 [#81](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/81) 的 `ef98129a` 完整构建签名 Release（4m28s，含 R8/资源压缩/lintVital），版本仍为 `1.2.7.1` / 35，签名与正式版一致。经用户明确要求换通道后，使用 SDK 客户端和已核对的 5037 OPPO USB 服务端在 PLJ110（Android 17）执行 `install -r`，返回 Success；系统更新时间为 17:22:58。没有清数据或自动启动。5038 已先核对/重启但无法发现手机；本次例外没有修改项目默认 ADB 脚本或终止 5037 服务。本机 APK 副本 `tmp/review-apks/SleepDown-architecture-home-material-ef98129a-20261021.apk`，SHA-256 `15e42509b7ed9180eb5ee932d99bb80ac81d5d1bc0b6a0dd7f6e7d3084ae2b79`。设备视觉仍待用户验收，安装成功不替代视觉/性能验收。

#79 最新运行时代码 `bfb5eecd` 的[完整 CI](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39567706241)已成功；#80 最终 `1c6a2c5e` 的[完整 CI](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39557219802)已成功。两项 PR 均保持开放，没有实际同步/合并 main 或 develop。

## 依赖的架构任务与历史基线

| 对象 | 核对结果 |
| --- | --- |
| 主工作目录 | 主目录正在进行独立学校适配任务，并有未提交交接，保持不动；本任务使用独立工作树 `tmp/architecture-refactor/`，分支 `codex/architecture-boundaries` |
| 关联 PR | [#78](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/78) 已合并；本轮重构 [#79](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/79)，目标 main，不自动合并 |
| 最新正式版 | `v1.2.7.1`，源码 `bdc380ee6796de6c633fe2688120a77c9fe8356f`，应用 `1.2.7.1` / 35，双平台正式发布、GitHub latest 已确认。r1 已按用户要求撤下，双平台旧标签与源码 `fa93ae65` 保留 |
| main | `9b6acbb23512e48d0af24afec0813ecadf27573e`，实际 `1.2.7.1` / 35，已包含发布提交 `bdc380ee` 的完整祖先关系 |
| 首批重构代码锚点 | `027427aa` 提取 AI 设置执行与只读提示状态；`bd6ddb32` 恢复周视图助理偏好；`5c848e35` 拒绝覆盖后续偏好变更的旧撤销；`4bc78a43` 清理无用引用并增加架构检查 |
| 续作代码锚点 | `b45607ab` 首页导入交接状态；`98589c4a` 自动静音媒体音量与恢复；`a2eb95f4` 连续自定义课时显示及整列时间避让；`d6779eeb` 通知 payload 与 Service 恢复编解码；`3302c9d2` 恢复音量回读及部分失败所有权 |
| 2026-10-20 收口代码锚点 | `30b6d3c0` 共享值；`dacd6459` 个性化会话；`6290d180` Agent 纯计划准备；`6de4e216` 公共配置；`3f13196e` 教务生命周期；`823826d4` 通知呈现；`a004edb6` ChatGPT 工具与图片；`cb29c47f` 官方模型列表与选择；`1f1b2630` 材质和转场边界；`bc6b0e38` 共享备份快照 |
| 2026-10-21 续作代码锚点 | `636d07fc` 功能内课表状态与共享命令；`fbb8a6e3` 根包别名检查；`d0b3598f` 共享转场几何与窗口规则；`69c99b07` 动效规格、帧计算与播放职责（最新运行时） |
| 已发布的运行时代码锚点 | 最新发布运行时修复 `5d123ac4`（修订号比较），发布提交 `bdc380ee`；此前界面运行时锚点 `c3bb034c`。`844ba11d` 统一时间呈现，`e52d9918` 保留隐藏节次摘要，`1b111ad8` 统一附件/预览文字，`e7312a99` 修正 Dock 间距与触觉，`90a0fb3e` / `c3bb034c` 修正快速设置布局；`47b37ae7` 包含 Popup 锚点、日视图上传及课程外观修订 |
| 当前目标 | #79 继续根节点、循环依赖与金标试点批次，保留曲线/时长/视觉。最新审查和剩余复杂区域见[根节点续作](reports/2026-10-21-root-and-workflow-followup.md)，金标/Oplus 清理见[首批实现](reports/2026-10-21-sharedviewkit-pilot.md)。流程变更另在 #80，不自动合并、不改版本、不发布 |

本会话用户在架构重构请求后明确要求“先合并”，已通过 GitHub plugin 用 merge commit 合并 #78，并 fetch 核对发布源码可从 main 到达。此前 main 落后 1.2.7.1 的回流欠账已经收口；不要再从已合并的 `codex/nexio-glass-parity` 开发新功能。本次独立分支已快进到合并后的 main，再开始首批改动。

合并前 #78 的 Release Kotlin 编译通过，但 623 项云端回归中有 3 项作息测试失败。`d9b6f3a6` 修正夹具并增加旧记录只规范化一次的回归；本地受影响 27 项、与 CI 相同的完整 624 项通过，0 失败/错误/跳过。新云端 [39360361325](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39360361325) 已全部通过，包含 Release 编译、回归与 Debug 打包。没有改动保护规则。

本轮授权来自用户“SleepDown Schedule 全项目架构重构”的完整请求：允许必要实现、独立提交、推送和开 PR；补充“先合并”仅用于 #78。本次新重构 PR 没有合并或 Release 授权。旧发布授权记录保留为历史，不扩展到本次任务。

随后用户明确要求“继续完成重构工作”，并补充自定义课时时间显示与自动静音两项修复，确认“铃声、通知和媒体都静音，下课恢复”。本轮沿用开放的 #79，追加独立提交，不扩展为合并或发布授权。

随后用户要求“一口气全改完吧”，追加 ChatGPT 账号无法调用应用工具/读取数据/上传图片、MiMo 与 DeepSeek 获取官方最新模型、自定义模型勾选错误。用户确认工具问题“没有报错，模型说无法调用工具”。这些需求沿用 #79 的提交和推送授权；没有可用设备或凭据证据完成真实账号/实机验收，未获安装、合并或发布授权。

2026-10-21 用户再次要求“继续重构”，沿用 #79 的实现、提交和推送授权。开始时已核对该 PR 开放、head `d2aeddd7` 与本地一致，main 未变，没有评审线程。主目录的学校适配分支及其未提交交接不属于本轮，不切换、不提交或覆盖。

## 已完成与关键结论

- 续批将纯色板/ARGB 编解码/Oklab 色差归 model、通用主题归 core、玻璃诊断归 glass，57 个调用文件只迁移 import/FQN，原计算与参数保留。core→glass 文件 16→11；性能/壁纸两区域不再反向依赖且有检查器严格规则。Release Kotlin 编译和 10 类 60 项回归通过（6m02s），566 文件/0 违规/41 声明循环、14 项检查器回归通过。报告见[根节点与边界续作](reports/2026-10-21-root-and-workflow-followup.md)。
- 当前可复用的云端证据：#79 `79279664` [39557393396](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39557393396) 成功；#80 最终 `1c6a2c5e` [39557219802](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39557219802) 成功。本批基础边界在 79279664 后，不能用旧 head 代替新 head。merge-tree 仅预演确认将来集成有交接页与版本基线两份文档冲突；#80 合并后保留新流程及本任务/历史记录再解决，未实际合并。
- 用户追加的首页凝光主题色与课程光效已由本独立工作树承接，见本页开头及专项报告；用户随后取消 SVG 图标方案，现有图标保留。#79 的架构提交与本次视觉改动保持分开。

- 根节点的更新 UI 状态/安装授权收口到 `feature/update/AppUpdateSession`，首页与设置页各持有自己的 Composition 会话、复用原后台下载；原弹窗内容对照一致。`HomeResumeEffect` 订阅/释放独立并使用当前回调，保留首次启动语义和原 picker generation。根节点 4493→4406、设置根页 330→266；没有调样式/参数。移除失效 settings 引用后基线 44→41，0 新增豁免。Release Kotlin 编译和实际 4 类 28 项回归通过（4m32s），检查器 13 项通过；签名 APK 仍仅对应前批 `143eddb3`，未安装或实机验收。
- 新流程的 [#80](https://github.com/xiaomanjun233/SleepDown-Schedule/pull/80) 已开放，目标 develop；实现 `a5df31a3` 的完整云端 CI [39555564064](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39555564064) 成功。两分支远端仍未同步，不把 PR 候选当作合并完成。#79 的 base 保持 main，待 #80 合并后再处理；本轮没有合并授权。

- 2026-10-21 在调查后，用户明确要求继续架构整理、逐步接入金标并删除旧 Oplus 动画/死代码。本批接入标准 Kit 的单路线试点，删除旧后端/探针/测试；只保留四个已发布 Activity 名称的 Manifest alias，不保留旧动画。112 项回归、完整签名 Release 打包、store Kotlin 编译与无 SDK 运行依赖检查通过，细节见[首批实现](reports/2026-10-21-sharedviewkit-pilot.md)。默认关闭，未实机验收、安装、发布；专有 SDK 分发资格未确认。
- 用户随后明确要求 main 稳定、develop 日常集成，覆盖此前 main-only 规则。已核对 develop `848ac5a4` 完全包含于 main `9b6acbb2`，落后 610、独有 0；另建 `codex/develop-workflow` 与独立工作树准备同步/流程 PR。main/develop 未直接更新，#79 暂保留 main；同步合并后再调整目标并重查 diff/CI。此任务不包含合并授权，保护细则因集成权限 403 无法读取。学校适配主工作树未动。

- 2026-10-21 用户提供金标联盟 SharedViewDemo，要求“先调查我们哪些动画可以接入、如何接入”。本轮仅调查，不是恢复原 Oplus 实验或替换全部 Compose 动效的授权。已核对官方示例 `4ed95e70`、Maven 最新 `1.0.0.4` 与 AAR 一致，优先候选为课程管理卡片→详情，其次 AI 历史→详情；通过既有 transition 后端接入，需处理坐标声明、动态返回锚点、源交接、宿主窗口与 R8。SDK POM 明确专有许可/授权伙伴，不等同于 Demo MIT。详见[接入调查](reports/2026-10-21-sharedviewkit-integration-audit.md)。该报告及本条仅在本地，未提交/推送；运行时代码与 PR head 保持 `bc69a3ef`，没有改依赖、启用实验、构建或安装。

- 2026-10-21 用户追加“一口气改完”并要求梳理动效，随后澄清“不是调整，就是看看怎么让改动效的时候更好维护”。沿用 #79 的实现、提交及推送授权；不调视觉参数。`69c99b07` 将通用横屏切页归 core，设置导航动效与状态分离，课程编辑参数/纯帧计算归功能内 `CourseEditorMotion.kt`，保留原播放与资源释放；首页深度改为显式接收编辑器缩放。具体计算和参数对照一致，Release 编译及 8 类 120 项回归通过（4m31s）；13 项检查器回归、563 文件的架构扫描和文档链接检查通过。维护入口及验证见[报告](reports/2026-10-21-motion-maintainability.md)。最终 CI 以 PR head 为准，不沿用 `80e1c370` 的通过结果。

- 2026-10-21：`636d07fc` 将课表管理、调休及登录页状态归入功能内 Activity ViewModel，与首页共用命令与刷新；Release 编译及 7 类 92 项通过。`fbb8a6e3` 增加根包 typealias/别名链和通配使用的检查，13 项检查器回归通过。`d0b3598f` 将共享 Legacy 轨迹归入转场层，首页专属材质适配留在 home，窗口弧高使用公共尺寸规则；Release 编译及 12 类 131 项通过，31 项迁移和 45 项保留声明已对照计算内容不变。生产扫描 561 文件、0 项违规文件依赖、44 条既有声明循环边。本轮最新运行时为 `d0b3598f`，完整 CI 证据见[本轮报告](reports/2026-10-21-schedule-state-and-transition-boundaries.md)和 #79，不把上一轮的通过结果代替本轮。没有实机验收或安装。
- 本轮已完成个性化会话、共享值、Repository 纯计划准备、公共配置与托管 AI 分层、教务 bridge 释放、通知 renderer、共享材质上下文、转场内容槽及备份快照边界。架构检查 557 个生产文件、9 项检查器回归通过，违规文件依赖 51→5、声明循环边 110→65，没有增加豁免。ChatGPT 图片能力保留未知状态，工具请求明确实际可用函数，首次无调用的能力拒绝纠正一次；官方模型按账户 API 刷新并缓存，自定义勾选按实际模型 ID。五批 Release 编译及对应 188/72/121/110/129 项定向回归均通过，批次有重叠，不相加当作独立总数。最终运行时 `bc6b0e38`；完整云端 CI 必须按 #79 最终 head 核对，最新结果记录在 PR。详见[收口报告](reports/2026-10-20-architecture-completion-and-ai-fixes.md)。没有设备或凭据实测，不宣称真实模型拒绝、OEM 音量或视觉验收已通过。
- 续作已将首页导入交接收进 Composition 所有的状态对象，并统一通知 Intent/Service 恢复编解码。连续的自定义课时合并显示，提醒仍保留逐课时时间；整列时间标注按实际字体测量避让。自动声音现在同时静音媒体并保存/恢复原音量，保留可检测的课中手动调整，授权返回后重新调度。联合验证 `d6779eeb` 的 Release Kotlin 编译及 16 类 140 项回归通过（5m16s）；随后 `3302c9d2` 保护静默拒绝恢复和部分调音失败的所有权，两项新回归修复前失败，修复后 Release 编译及相关 3 类 37 项通过（5m07s）。均为 0 失败/错误/跳过。其余运行时代码未再修改。9 项检查器回归通过，扫描 546 个生产文件，44 项既有文件依赖/109 条循环边未扩大。当前 5038 无连接设备，没有安装或实机验收。详见[续作报告](reports/2026-10-20-architecture-followup-and-course-fixes.md)；最终完整云端 CI 按 #79 head 核对。
- 本轮架构审查与首批重构已完成，详见[报告](reports/2026-10-20-architecture-review.md)。ViewModel 从 888 行变为 479 行，完整 AI 设置执行仍由原作用域管理；修复周视图助理偏好回滚/撤销遗漏，并在数据库撤销前拒绝已过期的助理偏好快照。Release Kotlin 编译及相关 5 类 87 项测试通过，0 失败/错误/跳过；9 项检查器回归通过，扫描 544 个生产 Kotlin/Java 文件。声明违规依赖 51→44、循环边 110→109，剩余债务保留清单。没有实机 UI/性能/OEM 验收，没有安装或发布。#79 的完整云端检查按最终 head 执行，结果见 PR Checks，不用 #78 或早期 head 的结果代替。
- 本轮更新识别：`1.2.7` 与 r1 已发布客户端忽略修订后缀，已以旧版能识别的 `1.2.7.1` 正式补发。当前代码按数字版本、发布阶段、阶段序号、修订号排序；12 项定向测试及原版比较器 8 项兼容场景通过。额外对真实 Gitee 更新列表运行原版选择函数，两种 Beta 设置都选中 `1.2.7.1`，旧版满足更新条件，新版不会重复提示。四份公开 APK 回读一致；r1 已撤下，源码标签保留。
- 课程玻璃改为共享全分辨率壁纸前缀与逐卡 Lens，处理课程详情展开时 producer 自订阅造成的持续更新；保留必要的共享 Offscreen 栅格边界。用户反馈左右切周已有明显改善，未作 FPS 测量。
- 横屏凝光顶部胶囊保留原生 Segment。其内部 TextView 会消费触控，容器 OnTouchListener 不能观察完整序列；现用透明 FrameLayout 的 `dispatchTouchEvent` 观察 DOWN 和分发后的 UP/CANCEL，抬手再导航。已审计本地 HD 侧栏组件职责，不能拿侧栏或双栏控件直接替代顶部胶囊。
- 本轮继续保留 Segment 实例与弹簧，设置/课表明暗变化采用原地 refresh。导航锁由宿主控制，避免 `setEnabled(false)` 触发原生取消动画；刷新后重申无外框协议。
- 侧栏/底栏切换按钮拆出独立点击区域；个性化收紧标题间距，一级与二级标题按用户要求同为 titleMedium，以字重区分。
- 已关闭发布内容覆盖的旧草稿 #57、#61、#65，保留分支和历史。草稿 CI 跳过规则已在 #78 实际验证，等待可评审时运行完整 CI。
- 恢复 `AgentImportWorkspace.kt` 的原有 7 行作息校验，修复连续失败的那项云端测试。规则、模板和文档入口本轮已统一，Miuix 构建说明改为唯一完整补丁。
- AI 加号改用模型选单同款 Popup Morph；导入保留旧视觉到弹窗卸载后再展示新课表。新导入使用彩色模式，着色 50%、模糊 35%、折射 50%，其他参数对齐已有标记点。
- 自动教学周始终开启，详细/快速设置和 AI 的手动切换入口已移除。旧字段继续兼容，缺少开学日期时保留原周并提示补充；新建、配置保存、启动和备份恢复均接 Repository 规范化。
- 教务搜索框采用 ModulateAlpha 保持原生模糊采样，底部渐变同步入场，避免逐帧重复设置原生功能按钮文字。
- 附件 Popup 使用真实按钮中心返回并左边缘对齐，系统图片/文件选择器等退出完成后再打开。日视图助理接入现有文件确认、提取、校验和预览链路。无壁纸可使用单色/渐变，周视图已结束课程保留原色，个性化去掉冗余分类标题。
- 所有来源的真实课程时钟按当前作息精确匹配：完整对应时显示节次，偏移与部分覆盖保留真实时间；旧导入无需重导或改库。编辑器未改时间的确认保留源时钟和编号，周视图完整时间按实际列宽排版。
- 附件展开菜单使用面板主题前景，预览卡片使用公共课程文字。液态 Dock 加号与导航间距对齐原生 12dp 并恢复点击轻触反馈；快速设置统一行边距、短数值宽度及状态/日期说明布局，顶栏标题适配剩余宽度并保持单行。

## 验证与产物：按代码锚点区分

| 对象 | 实际证据与边界 |
| --- | --- |
| `1.2.7.1` 正式发布包 | 完整 `assembleGithubRelease` 通过，3m58s，159 项中 32 执行、127 复用，R8、资源压缩、lintVital 和正式 v2 签名齐全。身份为 `1.2.7.1` / 35，证书 SHA-256 `0f2b50df…`。12 项定向测试、原版比较器 8 场景及真实 Gitee 列表选择验证通过。双平台正式发布、公开附件回读通过；未安装。副本 `tmp/review-apks/SleepDown-1.2.7.1-20261020.apk`，7,591,259 字节，SHA-256 `3c920a97b319567bd367a482ccd493f55d59aa8c3dfe54b5dcd49c153b83fc8f` |
| 上一轮界面代码包 | `c3bb034c` 完整 `assembleGithubRelease` 通过，3m30s，159 个任务中 21 个执行、138 个复用；保留 R8、资源压缩、lintVital 和正式 v2 签名，包含对应轮次的界面修订 |
| `1.2.7-r1` 发布包 | `fa93ae65` 的完整 `assembleGithubRelease` 通过，4m24s，159 个任务中 21 个执行、138 个复用；R8、资源压缩、lintVital 与正式 v2 签名齐全，证书 SHA-256 `0f2b50df…`。Manifest 为 `1.2.7-r1` / 35。GitHub 与 Gitee 四份公开 APK 已流式回读，大小与 SHA-256 与本地一致；发布说明三处逐字节一致。详见[发布记录](2026-10-19-stable-1.2.7-r1-release.md) |
| 本轮时间校验 | `e52d9918` 的 `CoursePeriodAlignmentTest` 19 项通过，0 失败/错误/跳过；含编译 2m50s，覆盖无原始快照的旧导入、多作息并存、连堂与写回保留；未跑完整套件 |
| AI 暂存校验 | 恢复后仅运行 `AgentImportWorkspaceTest.overlappingAndGappedPeriodsAreRejectedBeforePublishingAStage`，1 项通过、0 失败；含编译 6m02s，没有重跑 623 项套件 |
| 草稿 CI | [run 39191153304](https://github.com/xiaomanjun233/SleepDown-Schedule/actions/runs/39191153304)，提交 `856d9b91`，三个 job 均 skipped；只证明草稿门控生效，不表示完整 CI 通过 |
| 上轮日期/默认值 | 对应 `0f019f1d`：现有 `ScheduleTermBoundaryTest` 8 项与 `ImportedCourseCardDefaultsTest` 1 项通过，共 9 项；含编译 3m37s，未跑完整套件；本轮导航样式修订未重跑这些测试 |
| 安装与实机 | 2026-10-19 23:04:03 经项目 ADB 5038 通道覆盖安装最终包到 USB 设备 PLJ110（Android 17），返回 Success，系统核对为 `1.2.7` / 35；保留数据、未自动启动。界面效果待用户验收，见[本轮报告](reports/2026-10-19-standard-clock-ui-feedback.md) |

最新包本机副本为上表的 `SleepDown-1.2.7.1-20261020.apk`，已随双平台 Release 发布。旧 r1 副本 `tmp/review-apks/SleepDown-1.2.7-r1-20261019.apk`（`a9bc1b4b…`）保留，对应发布已撤下。此前 `standard-clock-ui`（`0152a70d…`）、`popup-day-file-cards`（`0cac9908…`）、`navigation-full-capsule`（`41f6768d…`）、`navigation-import-defaults`（`501c3455…`）及 `COUI-gesture-dispatch` 副本也均为旧包。临时产物不入库，其他机器可能没有文件；需要新包时重新构建，不把旧包改名充当新构建。

## 下一步

1. 等待用户对 `1.2.7.1`（继承 r1 全部修复）的实机验收与反馈：旧课表时间/节次、窄列完整时间、附件菜单与日视图上传、无壁纸配色、液态加号间距/振动及快速设置标题/行排版。对应测试与 Release 构建已通过；没有自动 UI 或性能验收，不据构建或发布成功替代真实效果判断。
2. 本次更新送达修复和双平台补发已完成，无待发布候选。自动检查沿用每日一次规则；用户可在设置中手动检查 `1.2.7.1`。如反馈仍无法发现更新，再依据实际请求、渠道与设备证据定位，不重复修改已验证的版本排序。
3. 如需继续修复，围绕真实场景定位后追加独立提交，按风险构建；不要重复已排除的容器触控监听方案，也不要上传系统反编译源码。
4. #78 已完成可评审、回归修正、merge commit 与 main 回流核验。当前架构任务的实现与后续顺序见审查报告；新 PR 按自身 head 核对构建和 CI，不能用 #78 的通过结果代替。
5. 此前列出的五项反向依赖已在 2026-10-21 继续处理；具体提交、验证与剩余 44 条声明循环见[本轮报告](reports/2026-10-21-schedule-state-and-transition-boundaries.md)。后续围绕 Agent/导入事实交接、设置/课表保存装配及 core/glass 的实际职责处理，不机械拆分大文件。真实账号工具/图片、官方账户模型发现与实机自动静音/视觉仍待场景验收；本次没有安装、合并或发布授权。

## 用户要求与授权来源摘要

来源是本任务会话的用户指令；下列内容方便检索原消息，不替代原始授权：

- “先整理一下混乱的工作目录……和最新 release 对应上，然后执行该任务”：对应正式版基线与渲染任务。
- “不需要进行奇奇怪怪的测试……打包 release……自己测试”及后续“先交付 APK”：保持最小充分验证，先交付 APK；用户随后明确要求“安装”，已覆盖安装本轮最新包，未自动启动。
- 后续横屏滑选、侧栏按钮触控和标题调整：继续同一修复任务，当前仍待实机反馈。
- “帮我整理一下仓库的情况 github 一直给我发 pr run”：对应已完成的旧 PR 关闭、CI 与失败项修复。
- 本轮“整理……他人贡献……创建 PR 和提交合并规范……切换其他 AI……接手”：统一协作文档与交接。没有获得实际合并 #78、发布、改写标签或删除其他工作树的新增授权。
- 最新“继续改……横屏凝光 tabbar……AI 加号……口令导入……自动计算当前周……新导入彩色模式……教务搜索框闪烁”：继续六项体验修订，按既有交付要求打包供用户测试。
- 随后“安装”已于 13:08 完成；“查看手机最新截图……柔性反馈和发光被限定在内框”及“而且亮度太亮”：读取用户指定的最新截图，继续修正导航绘制与光效，沿用签名 Release 打包安装交付。
- 最新“继续修改……加号 popup 收回错位……左边缘对齐……无壁纸单色……分类大标题……周视图今天上过的课不用变灰”；补充明确要求“日视图助理也支持上传文件”。继续同一 PR 和既有签名 Release 安装交付，不把上传入口误解为另造解析链路。
- 后续截图反馈时间截断、GDCP 多校区作息，并明确“不要只适配这一个学校……按这类情况标准化处理”“升级之后原来的导入好的也要一起更新显示方式”；同时要求上传 Popup 文字反色、导入预览文字、液态加号与 Dock 间距/点击振动及快速设置文字对齐/换行修复。只更新呈现，保留原始课程时间与用户数据。
- 最新“以当前代码状态 不要改 versioncode 将版本名字改为 1.2.7-r1 并按项目规范书写更新日志 然后重新打包 上传 github/gitee 双平台 release”：完成 `1.2.7-r1` 修复版构建与双平台正式发布。明确约束是 `versionCode` 不改（保持 35），并明确该版属正式 release 而非 pre-release；发布对象为本轮代码状态，未合并 `main`。
- 2026-10-20 本会话用户要求“昨晚发布了1.2.7-r1 但是1.2.7收不到此项更新 你帮解决一下”，选择 `1.2.7.1` 并要求“你把r1的发布给下了吧”。随后明确回复“允许，使用现有脚本连接撤下 r1”及“允许，使用现有脚本双平台补发 1.2.7.1”，授权本次 GitHub 插件能力缺口的例外、任务提交推送、新标签与双平台正式补发。两项均已完成，源码标签保留；不包含合并 main 或其他发布授权。

原会话无法访问时，先完成可逆的核对与本地工作；需要新的远端写入、合并或发布时确认可追溯授权，不能把本页视为一份无限授权。

## 必须保留的本地内容

- stash 按名称 `workspace-before-nexio-glass-2026-10-18` 定位，其中 AI 作息校验已单独恢复并提交，其他内容与原 stash 保留；不要整份 pop 或 drop。另有 `backup: untracked app sources before home menu morph`，未处理。
- 最初未跟踪素材保存在本机忽略目录 `tmp/workspace-preserved-20261018/`；不是可随意删除的构建垃圾。
- `git worktree list` 中还有其他任务，包括教务适配与历史性能/转场工作。本页不表示这些工作树干净、停用或可以删除。
- 本轮文档整理期间出现未跟踪的 `app/src/main/assets/shiguang_warehouse-main/scripts/__pycache__/school_index_pb2.cpython-312.pyc`，属于生成缓存，未纳入文档提交，也未清理其他进程产生的文件。后续以 `git status` 核对，不应据此宣称源码有待提交修改。
- 私有后端、签名与用户数据不进入交接附件、仓库或日志。机器专用的 JDK/ADB/构建参数见 `AGENTS.md`，新环境需核对实际路径。

## 按需阅读的证据

- [正式版基线整理](reports/2026-10-18-workspace-release-baseline.md)
- [首轮玻璃渲染](reports/2026-10-18-nexio-glass-parity.md)与[展开/材质反馈](reports/2026-10-18-glass-feedback-followup.md)
- [横屏输入首轮](reports/2026-10-19-landscape-tab-input.md)与[HD 组件及最终分发诊断](reports/2026-10-19-coui-hd-dispatch-audit.md)：前者是当时尝试，后者修正根因
- [PR、Actions 与 main 回流盘点](reports/2026-10-19-repository-pr-actions-cleanup.md)
- [最新导航、Popup、导入与默认值修订](reports/2026-10-19-navigation-import-feedback.md)
- [横屏凝光整条胶囊反馈与亮度修订](reports/2026-10-19-navigation-shell-feedback.md)
- [助理 Popup、日视图文件上传与课程外观修订](reports/2026-10-19-popup-day-file-card-feedback.md)
- [通用多作息显示与界面反馈](reports/2026-10-19-standard-clock-ui-feedback.md)

## 2026-10-31 1.2.8 Beta2

已发布 `v1.2.8_beta2`（预发布，源码 `8e43ac36`）。#88 #89 #91 #92 #93 #94 #95 #96 已全部合入 `main`，无遗留 PR。附件 `SleepDown-Schedule_v1.2.8_beta2.apk`（7741763 / `06fe29d0…`）与 `SleepDown-ColorOS-Course-Component.apk`（3577334 / `5f5b4c47…`）经公开地址回读一致；组件未重建。后续待办：Gitee 同步 Release；凝光底栏材质仅保留“默认材质 + 浅色色层 0.9”，其余首页控件参数已按用户要求回退。
