# 当前工作交接

## 2026-12-24 阶段 0 UI 优化收口与基线分离（切出 `codex/campus-life`）

- 接续 `codex/sleepdown-stability`：收口上一轮 UI 优化遗留问题后做本地基线 commit，再派生 `codex/campus-life` 开发校园生活（`campus-packs` v2 在线按需抓取底层 + ColorOS 17 控制中心风格下拉入口）。
- **本轮收口修改**：
  - `glass/ui/ProgressiveBlur.kt`：`couiProgressiveBackdropBlur` 入口补 `!materialPolicy.solidSurfacesOnly` 防御门控（`LocalCouiMaterialEnabled` 默认 `API >= 31`）；核对 `CouiGradientBlur.kt` `reverse` 语义后确认 `LeftToRight`/`RightToLeft`/`RailThreeWay` 方向映射与 mask 一致，未误翻。
  - `ui/settings/GlassMiuixPopup.kt`：将 `cornerRadius` 传入 `miuixCascadingPopupSurface`，`sleepDownGlassSurface` 改用 `RoundedRectangle(cornerRadius)` 替代 `0.dp` 直角，避免 Backdrop 透镜按直角产生内缘折射接缝。
  - `core/ui/controls/LiquidInputSurface.kt`、`feature/conversation/DayAgentComposer.kt`：按用户确认移除液态玻璃与 fallback 聚焦时的 `1.35dp` 紫色实线描边，与凝光输入框对齐。
  - `app/src/test/.../feature/settings/SettingsHomeVisualTest.kt`：过期断言 `"SleepDown Schedule"` 更新为 `"SleepDown课程表"`。
- **验证**：`check_architecture.py`（914 文件，0 禁止依赖，0 循环边）与 `check_localization.py`（2496 条资源）通过；`:app:compileGithubReleaseKotlin` 与 `SettingsHomeVisualTest`、`ConversationComposerTest`、`CourseTextContrastTest`、`GlowSystemMenusTest` 全部通过（`BUILD SUCCESSFUL in 6m 59s`）；已目检 `tmp/stage0-verify/composer-LiquidGlass.png`（紫框已消除）与 `settings-home-native.png`。

## 2026-12-24 采样层级、Popup 材质与二级展开、AI 输入与无壁纸卡片对齐

- 在 `codex/sleepdown-stability` 现有未提交工作树续改，保留其他改动，未暂存、提交、推送、打包或安装。
- **Popup 采样层级**：`GlassMiuixPopup.kt` 的普通下拉、设置下拉与级联 Popup 按 `LocalSettingsPopupBackdrop ?: LocalCenteredDialogSceneBackdrop ?: backdrop` 选源，个性化面板与首页 Popup 采样包含面板的完整 underlay。`AiEduImportProgressUi.kt` 为 AI 导入会话建立独立 `conversationPopupScene`，把 Scaffold 与输入框放进同一个 producer，`MiuixPopupHost()` 移到 producer 之后作为同级消费者，模型选单不再只采样正文消息层。
- **Popup 材质与二级展开参考 COUI Kit**：`GlassMiuixPopup.kt` 默认及二级圆角改为 28dp；凝光材质的明暗 tint 参考 COUI 菜单 `#EEEEEE` 75% / `#262626` 60%，12dp blur + vibrancy、不加 lens；液态玻璃保留 6dp blur 与 12dp/24dp lens；`HomeChromeTokens.kt` 增加 `popupLensAmount = 24.dp`。本地 `miuix-local/.../CascadingListPopupLayout.kt` 二级展开弹簧改为阻尼 1、刚度 322.2728，主面板缩到 90%、内容淡到 30%，二级与主面板同宽同起点；`CascadingMorphContent.kt` 同步实现主列表内容淡化。
- **AI 输入框**：`CouiMessageInput.kt` 使用 `CouiShape(24dp, CouiCornerWeight)` 连续曲率圆角并同步内容裁剪；浅色附加白色遮罩从 0x59 降到 0x1F，保留凝光原生材质采样。`ConversationComposer` 新增 `trailingTools` 槽，AI 导入与今日助手的模型选单移到输入框底部右侧、发送按钮之前。
- **顶栏渐变模糊**：`glass/ui/ProgressiveBlur.kt` 去掉按 `usesCouiControls` 分支，Android 14+ 两种模式统一走 COUI `drawCouiGradientBackdrop`；`CouiSettingsScaffold.kt` 的凝光顶栏启用 `useCouiBlur = true`。未新增 glow/glass 相互引用。
- **无壁纸课程卡片**：`glass/ui/CourseGlassCard.kt` 的液态玻璃无壁纸课程卡复用 `nativeCourseCardTintSpec`、`CouiControlMaterialShader` 平底、`bottomLitGlassTintBrush` 渐染和 `CouiContour` 描边，与凝光原生 flat 路径对齐；不导入 `glow/`。Robolectric 预览 `tmp/round2c/nowallpaper-Glow.png` 与 `nowallpaper-LiquidGlass.png` 哈希一致。
- **彩色字可读性**：`core/ui/text/CourseTextContrast.kt` 参照 Nexio 最新版玻璃彩色字方向：深色前景降低饱和度并提亮，浅色前景提高明度并降低饱和度，再分别对深色 `#121212` / 白色表面补足 4.5:1 对比度；保留现有软阴影与无壁纸 flatInk 路线。
- **验证**：`:app:compileGithubReleaseKotlin` 通过；`ConversationComposerTest`、`CourseTextContrastTest`、`CourseGlassTintTest`、`AiRuntimePickerAnimationTest`、`AiRuntimePickerStateTest`、`CouiMigrationUiTest`、`ScheduleDetailPageUiTest`、`HomeTextContrastTest`、`HomeWallpaperTextAreasTest`、`ArchitectureReviewRegressionTest`、`GlowSystemMenusTest`、`CoursePickerLayoutTest`、`CourseArrangementLayoutTest`、`DayCourseGroupingTest` 通过；`check_architecture.py`（914 文件，0 禁止依赖，0 循环边）与 `check_localization.py` 通过。`SettingsHomeVisualTest` 两项因查找 `SleepDown Schedule` 节点失败（与本次无关的既有测试基线问题）；`CourseCardHandoffTest` 两项像素失败为上一轮已记录问题。预览：`tmp/round2/composer-{Glow,LiquidGlass}.png`、`tmp/round2c/popup-{Glow,LiquidGlass}.png`、`tmp/round2c/nowallpaper-*.png`，临时预览测试已删除。

## 2026-12-24 单节课编辑弹窗视觉、标准输入弹窗与日视图重叠课程

- 在 `codex/sleepdown-stability` 现有未提交工作树续改，保留其他改动，未暂存、提交、推送、打包或安装。`CourseEditorCard.kt` 将分区卡明暗底色透明度由 0.34/0.46 降到 0.22/0.30，凝光原生材质着色系数由 0.65 降到 0.40。编辑页通过 `LocalCourseEditorAccent` 向弹窗内全部字段卡提供当前课程颜色（含草稿配色），图标按课程色相提高饱和度并按明暗保证对比度；未提供课程色的其他使用处仍沿用主题色。
- `ControlDialogs.kt` 新增 `ControlInputDialog`，基于 COUI Kit 标准单行 `InputDialog`，提供确定禁用、计数/错误反馈和清空说明。`CourseEditorPickers.kt` 的文本输入请求改走该弹窗，标题、占位、名称/学分校验与取消/确认语义保留；确认按钮文案沿用标准「完成/取消」。多行备注随之改为标准单行输入。
- 日视图移除每张课程卡时间胶囊后的「同时 N 门」后缀与统计，重叠课程仍按各自开始时间和名称排列，各自显示自己的时间与内容。
- 验证通过 `:app:compileGithubReleaseKotlin`、`CoursePickerLayoutTest`、`CourseArrangementLayoutTest`、`DayCourseGroupingTest` 及 `CoursePickerLayoutTest` 重新生成并人工查看的预览图 `tmp/flexible-input/revised/`（凝光/玻璃编辑页与标准输入弹窗）。同批运行的 `CourseCardHandoffTest` 两项像素对比失败（`Editor owns the unmoved source`），未涉及本轮修改文件，需要单独排查。

## 2026-12-24 GitHub Release 打包

- 用户要求“打个包”，保留 `codex/sleepdown-stability` 现有未提交工作树，完成 `:app:assembleGithubRelease`（资源压缩、R8、打包与签名）。Gradle 记录 `BUILD SUCCESSFUL in 4m 18s`；版本 `2.0.5.2`（versionCode 43），产出 `app/build/outputs/apk/github/release/app-github-release.apk`，9,943,480 字节，生成时间 2026-12-24 01:52:49 +08:00。
- `apksigner verify --verbose` 退出码 0，v2 签名通过；APK SHA-256：`aa9694ad8f0643ed11b89f109643d2d52a8c2799fa3e8f6554b088866c6996a8`。仅本地打包，未安装、上传、提交、推送或发布。

## 2026-12-24 课程管理的上课安排

- 在 `codex/sleepdown-stability` 续改课程管理详情。按用户要求，`CourseManagementDetailPage.kt` 中每条上课安排保留一个编号和一张卡片，内部无小标题。三行依次为星期与节次、周次与地点、教师与备注。沿用设置页底色和整卡左滑删除，顶部课程名和配色仍为全课共用。
- 复用 `CourseEditorCard.kt` 的双列、图标和整格点击，地点、教师、备注通过共享的 `CourseTextCard` 和 `CourseEditorPickerOverlay` 编辑，确认后按安排的本地键更新草稿，退出时统一保存。每条安排只有一个星期，`CourseEditorPickers.kt` 的网格增加可选单选模式，避免改到较晚日期后仍取原来较小的星期。单节课编辑和周次等原有多选不变。
- `:app:compileGithubReleaseKotlin`、6 个测试类共 22 项、架构与本地化检查、相关文件 `git diff --check` 通过。新增 `CourseArrangementLayoutTest` 用两条示例安排验证排版、独立修改、取消、改星期、单周预设与保存。Robolectric API 35 预览在 `tmp/flexible-input/arrangements/arrangements-{Glow,LiquidGlass}.png`。本轮未打包、安装、实机验证或提交。

## 2026-12-24 单节课编辑器分区与弹窗高度

- 在 `codex/sleepdown-stability` 接续下方输入框与课程编辑改动。按用户追加意见，`CourseEditorForm.kt` 和 `CourseEditorCard.kt` 将独立小卡合并为两张双列分区卡。课程信息含名称、教师、地点、学分、备注和可选配色。上课时间含星期、节次、周次和单双周。每区共用一层 8dp 模糊和独立底色，整格点击，分区标题带无障碍标题语义。输入弹窗、选择器和保存逻辑沿用前一轮。
- `CourseEditorHostSession.kt` 与 `CourseEditorContainerOverlay.kt` 在转场前按有无删除操作确定外壳高度上限，新增和复制为 540dp，编辑保留手机 600dp、大屏 640dp 的上限与现有窗口约束。宽度不变。`CourseEditorMotion.kt` 以分区为单位安排入场。
- 通过 `:app:compileGithubReleaseKotlin`、课程编辑、草稿与转场几何相关 5 个测试类 46 项、架构与本地化检查、相关文件 `git diff --check`。最新 Robolectric API 35 合成数据预览在 `tmp/flexible-input/sections/`，覆盖凝光、液态玻璃与无配色入口的新增页。未打包、安装、实机验收或提交。

## 2026-12-24 AI 柔性输入框与单节课编辑器

- 接续 `codex/sleepdown-stability`（`be4e7530`）。已核对上一轮签名 APK 的 SHA-256 与交接记录一致，保留原工作树和其他待办。本轮未暂存、提交、推送、打包或安装。现有 APK 不含本轮改动。
- 今日助手、首页助手和 AI 导入共用 `ConversationComposer`，正文随内容增高，最多显示四行，工具和发送动作单独排布。首页保留紧凑布局，展开时复用输入节点。玻璃模式参考 MeowDesign 的聚焦、按压和拖动反馈。凝光在仓库内 COUI Kit 的 `MessageInputBar.kt` 抽出共享的 `MessageInputBarCapsule`，由 `CouiMessageInput` 处理形变和追光，宿主继续负责键盘避让。
- 单节课编辑、新增和复制共用 `CourseEditorFormPage` 的双列图文卡片。课程名、教师、地点、学分和备注通过现有 Picker 弹窗确认后写回当前页草稿。星期、节次、周次、单双周和配色沿用原有选择器，保存仍走原有分页流程。无单独配色入口时备注占整行。
- `CourseEditorCard.kt` 的内卡只采样编辑器外壳，使用独立的明暗底色和 8dp 模糊。凝光展开外壳仍为 22dp，玻璃外壳沿用 20–30dp 和质量系数。玻璃 `SimpleBlur` 显式关闭高光时跳过原本会画白线的 `Highlight.Plain`。保持滚动内容与固定标题的采样方向。
- 验证通过 `:app:compileGithubReleaseKotlin`、`:app:testGithubDebugUnitTest` 定向 10 个测试类共 51 项、架构和本地化检查、相关文件 `git diff --check`。Robolectric API 35 预览使用合成背景和示例数据，保存在已忽略的 `tmp/flexible-input/after/`。合并构建使用默认 2 GiB 与两个 worker 时因 Kotlin 并行编译耗尽堆内存，本次命令临时使用 `--max-workers=1` 与 `-Dorg.gradle.jvmargs=-Xmx3584m -Dfile.encoding=UTF-8`，未改项目默认配置。未进行实机 GPU 材质、触感和键盘联调。

## 2026-12-23 9 个开放 Issue 修复、液态玻璃个性化取色与多源天气

- 接续 `codex/sleepdown-stability`（保留全部既有未提交改动，未暂存、提交、推送、开 PR 或发布 Release）。
- **9 个 GitHub 开放 Issue 修复**（`xiaomanjun233/SleepDown-Schedule`）：
  - `#121` 期末补课查询：`ScheduleCalendar.kt`（`projectedCoursesForDate`、`scheduleDayNavigationRange`）、`HomeDayTimeline.kt`、`DayAgentFacts.kt` 改为先通过 `teachingDateForSchedule` 解析显式调休补课日期，并用 `sourceDate` 校验教学周（保留目标日期作息表），并更新 `ScheduleAdjustmentsTest` 中的旧断言。
  - `#122` 桌面周课表小组件 13 节及以后：`WeekScheduleWidgetRenderer.kt` 取消 Android 12+ 滚动列表的 `.take(12)` 限制，超过 12 节时适度下调 `renderScale`（`1.1f..1.6f`）；Android 8–11 静态 XML 12 格布局保持原样。
  - `#123` 多页课程编辑保存：`CourseEditorSession.kt` 新增 `CourseEditorPageSync`，`CourseEditorScreen.kt` 改为按 `representative?.id` 维护草稿与基线并通过 `mergeCourseEditorDrafts` 在 Room 刷新后保留未保存页草稿；`CourseEditorLayers.kt`、`CourseEditorContainerOverlay.kt`、`ScheduleOverlapController.kt`、`ScheduleOverlapPreview.kt`、`HomeCourseEditors.kt`、`HomeCourseEditing.kt`、`HomeModalOrchestrator.kt`、`ScheduleAppUi.kt` 及 `values/course.xml`、`values-en/course.xml` 联动：仍有其他未保存页时仅保存当前页、弹出提示并保持编辑页打开，退出确认列出其余未保存时间段。
  - `#124` 自动刷新缩短学期提示：`AutoRefreshReviewUi.kt` 在 `LazyListScope` 外预计算 `hiddenTermSummary`，复用 `weeksLabel(weeks)` 展示受影响的周次与课程安排数量；新增中英文 `auto_refresh_shorten_warning`。
  - `#125` 手动核对与时间基线：`ScheduleRefreshReview.kt` 扩展 `refreshTimingKey` 覆盖 `weekStartsOnSunday`、方案/组合课表/按日期规则与 `alias`；`AutoRefreshReviewStore.kt` 增加 `manuallyOpened`（默认 `false` 兼容旧 JSON）并保护同 `remoteKey` 的手动核对不被后台清除；`AutoRefreshScheduleWorker.kt`、`ScheduleImportTransactions.kt` 同步接入并强制读取 `timetableCatalog`。
  - `#126` 免费 AI 导课规则自动共享披露：`AiImportConfirmation.kt` 新增 `showScriptHint` 并在 `AiEduImportProgressUi.kt` 传入未上传状态，`ConfirmScheduleUi.kt` 支持 `willAutoUploadScript` 提示；更新 `values/importing.xml`、`values-en/importing.xml`、`values/legal.xml`、`values-en/legal.xml` 明确接收方、仅含解析规则、用途、后台时机与替代入口。**待确认**：未自动提升 `privacy_meta` 版本（2.0，避免触发全量重同意），亦未同步 `origin/main` 上的 `sleepdown-site/`。
  - `#127` 覆盖导入预览目标绑定：`ConfirmScheduleUi.kt` 新增 `ImportOverwriteTarget` 与 `ImportOverwriteSummary`（显示目标课表名、现有/导入课程与节次对比、替换组合课表/日期规则提示，目标切换时报错并禁用覆盖）；`ImportPreviewPage.kt`、`HomeDialog.kt`、`HomeImportSubmission.kt`、`HomeModalOrchestrator.kt`、`EduImportActivityHost.kt`、`EduSchoolSelectActivityHost.kt` 在预览打开时快照 `expectedScheduleId` 并沿用至提交校验。
  - `#128` 检查更新取消与后台下载隔离：`AppUpdateSession.kt` 增加 `checkJob`/`checkToken`/`downloadJob`/`downloadToken`/`downloadInBackground`，取消检查中止协程并丢弃迟到结果，关闭下载弹窗仅切后台不拉起安装器或报错，自动检查保护 `token == checkToken && dialog == null`。
  - `#132` 连堂零课间下课时间：`LiveUpdatePayload.kt` 新增 `mergedTimeline()` 合并相邻/重叠时段，统一用于 `refreshBoundaries()` 与 `statusAt()`；同步更新 `LiveUpdatePayloadTest.kt` 中缝进度断言（`0 → 45`）。注：未查看 `#132` 附件截图。
- **液态玻璃个性化取色与文案/布局修复**：
  - `MainActivity.kt` 放开 `MaterialTheme` `primary`/容器色凝光门控；`GlowAccents.kt`（公开 `DefaultThemeAccent`）与 `ControlAccent.kt`（新增 `personalizedAccentColorOrNull()`）让液态玻璃在开启开关且提取到非默认壁纸色时共享 Monet/HCT 取色与对比度适配，关闭开关或无壁纸时保持原液态玻璃默认配色；`HomeDockTabs.kt` / `LiquidBottomTabs.kt` 补齐 `darkAccentColor`；`LiquidSlider.kt`、`LiquidControlSlider.kt`、`LiquidControlToggle.kt`、`WidgetCustomizationUi.kt`、`SleepDownDialog.kt`、`SleepDownQuickSheet.kt` 全部接入。
  - `values/settings.xml`、`values-en/settings.xml`：`settings_accent_hint` 改为「从壁纸提取控件颜色，关闭后使用默认配色」/ `"Use colors from your wallpaper. Turn off to use default colors."`。
  - `PersonalizePanel.kt` / `CourseColorPicker.kt`：用 `rememberTextMeasurer()` 统一测量 `Solid` / `Gradient` / `Colorful` 最大宽度（`64.dp..112.dp`）并加 `TextOverflow.Ellipsis`，修复英文 `Colorful` / `Gradient` 被 `64.dp` 截断。
  - 用户另提及“液态玻璃个性化菜单下面的滑条会互相回撤”，随后要求先切天气源；**该滑条问题尚未在模拟器实测复现与修复**，留待后续复核。
- **多源天气升级（参考 NexioSchedule 公共 API 组合，零 AGPL 代码拷贝）**：
  - 核实 `HaoZai000/NexioSchedule` 为 `AGPL-3.0`（2026-12-22 提交），仅参考其采用的免密钥公共 REST API（小米天气 + Open-Meteo），并在 `DayAgentWeatherRepository.kt` 以本项目 Kotlin 独立重写：并发请求小米 `weatherapi.market.xiaomi.com/wtr-v3/`（`location/city/geo` + `weather/all` 含 `isGlobal=false`，`km/h → m/s`）与 Open-Meteo `api.open-meteo.com/v1/forecast`（全球兜底），`8s` 超时，保留 `CLEAR_NIGHT` 夜间判断、显式 `0` 值不被覆盖及 `parseApiZeroWeatherPayload` 兼容，修正错误文案为“天气请求失败”。已在 `ApiZeroWeatherParserTest.kt` 补小米、Open-Meteo 与融合用例。
- **实际验证**：
  - `py -3 -B scripts/check_localization.py`：通过（`2496 string resources have English values`）。
  - `py -3 -B scripts/check_architecture.py`：通过（`912 production Kotlin/Java files, 0 forbidden dependencies, 0 cycle edges`）。
  - `compileGithubReleaseKotlin` + 定向单元测试（共 95 条，0 失败 / 0 错误 / 0 跳过）：`ScheduleAdjustmentsTest` (22/22)、`ScheduleRefreshReviewTest` (11/11)、`CourseEditorSessionsTest` (10/10)、`AutoRefreshReviewUiTest` (7/7)、`AutoRefreshWorkResultTest` (4/4)、`GiteeAppUpdaterTest` (12/12)、`WidgetRegressionTest` (11/11)、`LiveUpdatePayloadTest` (12/12)、`ApiZeroWeatherParserTest` (4/4)、`DayAgentWeatherCacheTest` (2/2)。
  - 最终正式签名打包 `assembleGithubRelease --console=plain --no-parallel --max-workers=1 --no-daemon`（含 R8、资源压缩、`lintVitalGithubRelease`、签名）通过（`13m 9s`）；APK `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `9,944,004` 字节，时间戳 `2026-12-23 21:19:01`，SHA-256 `80E599755D3444045B6B6F7B56EAB6EBCD10DAE1D3CA0E7BE6158468EDE789B5`。本轮未要求安装，未覆盖安装到 `emulator-5580` 或真机（模拟器仍为上轮 Glow Dock 跟手光包）。

## 2026-12-23 凝光浅色加号的跟手光

- 对照 `E:\COUI\COUI-Kit` 的 FAB 白色光源、`NavigationBar` 层序及 `CouiFloatingSurfaces` 的 `patch.prefix` 绘制坐标系。首页加号在浅色模式继续使用 `Color.White`，保留用户调过的 `1.2f`、`OpaqueSmall1` 的混合方式和半径，以及深色、材质、弹簧参数。
- 定位到根因：`CouiDockBar` 中菜单胶囊（elevation 24dp）后绘制于加号（8dp），菜单的 `materialLayers[0]`（`BlendMode.Src`，向右延伸 `4dp + 51px`）在 3× 密度下静止即覆盖加号左侧约 `27px`，拖拽左移时覆盖更多；`causticLayers[0]` 也会在菜单右/下移时重叠加号。此前 `CouiFloatingSurfaces.kt` 在 `translate(-patch.bounds.left, -patch.bounds.top)` 内又调用了 `drawCommand(it, patch.bounds.topLeft)`，把加号跟手光二次平移了 `-patch.bounds.topLeft`（菜单材质 patch 处为右移 `63px`、下移 `11px`），导致加号左侧跟手光被一条竖直硬边截断。已移除 `drawCommand` 的重复 `coordinateOffset` 平移，使 `beforeContentWithSurface` / `beforeContent` 与 `drawLayer` 共享同一目标坐标（与 `E:\COUI\COUI-Kit` 的 `patch.prefix` 坐标系一致）。
- 此前将日常绘制沿加号静止矩形拆给 Compose 和原生 View 的接缝已在上轮收口（原生 View 仅在 SharedViewKit 准备好源画面时接手矩形内绘制，上轮 `LiveDockImportSourceViewTest` 已通过；本轮未重复运行该用例）。
- 已新增并运行 `CouiFloatingSpotlightDrawTest`（2 项通过：覆盖菜单材质 patch 负偏移重叠区与菜单焦散 patch 正偏移缩放对齐），`compileGithubReleaseKotlin` 通过，`git diff --check` 无格式错误。
- 已执行正式 `assembleGithubRelease --console=plain --no-parallel --max-workers=1 --no-daemon`（含 R8、资源压缩、`lintVitalGithubRelease` 与签名）通过（4m 17s）；APK `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `9,920,820` 字节，时间戳 `2026-12-23 19:39:30`，SHA-256 `AA27BFEFB9E7DD530A5496EC598580D1E63C2A80A60EB6B220D01CE534B4D393`。
- 已通过 SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，服务端端口 `5037`，`5038` 与 `5539` 无在线设备）覆盖安装到运行中的模拟器 `emulator-5580`（`Pixel_10_Pro`，`sdk_gphone64_x86_64`，Android 16 / API 36，`1280×2856`，`480 dpi` / 3×，浅色模式），`install -r` 返回 `Success`。同场景对比：修复前按住加号左侧 `(950, 2676)` 时在 `x = 948 → 949`（即 `menu.right + 4dp + 51px`）出现竖直硬边截断，`x = 929..948` 白色跟手光缺失（`dR` 从 `+114` 骤降至 `+1`）；修复后按住左侧、居中、向左拖拽（`1006 → 925`、`1006 → 840`）以及 `Settings → Schedule` 切回后再次按住左侧，`x = 948 → 949` 均完全连续（`dR = +115 → +114`，无跳变），无 `crash` / `SleepDownCOUI:W` / `AndroidRuntime:E`。尚未在真机上复核。保留当前分支既有改动，未暂存、提交或推送。

## 2026-12-23 Dock 回弹几何与多课表预加载

- 保留当前分支 codex/sleepdown-stability 的既有未提交改动，没有暂存、提交、推送或开 PR。对照 E:\COUI\COUI-Kit 后修复 CouiShadowRenderer 的回弹缓存，投影 mesh 和 capsule clip 现在按每帧真实 scale、位置单条缓存，不再用量化比例或旧位置复用。实机相同浅色 Dock 手势三次对照，右侧亮边相对齿轮主体的误差变化从约 14px 降到约 3px，跳变从 16–19px 降到 5–7px。深色参数、浅色采样亮度、光强和弹簧参数均保留。
- SchedulePickerOverlay 只让当前选中或当前中心的未缓存卡片显示加载指示器，避免 Pager 落位时邻卡转圈闪现。加载环保持原 24dp、2dp 描边、2dp 圆点和 800ms 周期，使用平台 AnimatedVectorDrawable 让动画脱离 Compose 重组。
- ScheduleSnapshotStore 增加按渲染外观的内存 LRU，并兼容主页只有活动课表的 AppState。HomeSchedulePicker 在主页稳定约 700ms 后预热当前课表，优先读取签名匹配的磁盘图，缺失时只截取一次并异步写入。进入多课表页直接复用预热图，课表、日期、日周模式、窗口、字体、系统明暗和凝光外观变化会使签名失效。重复进入的实机文件时间和大小保持不变，未再显示转圈。
- 验证通过：compileGithubReleaseKotlin、assembleGithubRelease、:app:testGithubDebugUnitTest --tests '*ScheduleActionsTest' --tests '*SchedulePicker*'。定向测试构建最终报告 BUILD SUCCESSFUL。最终 APK app/build/outputs/apk/github/release/app-github-release.apk，大小 9,904,436 字节，SHA-256 1882C4D9F1718AECA3DA83EB2B78AD3D6EF19E20095E922D4C04D3400D55C6A1。
- 已通过 D:\Android studio\AndroidSDK\platform-tools\adb.exe 37.0.1、5038 USB 在 Redmi K30 Pro 1a167c1e（Android 17 / API 37）覆盖安装并启动。复测时未见本应用崩溃。测试结束已恢复 stay_on_while_plugged_in=0 和系统夜间模式 yes，熄屏超时保持原值。当前工作树仍有用户和历史未提交改动，不能用 reset 或 checkout 清理。

## 2026-12-22 多课表预览复用与入场返回修复

- 接续 `codex/sleepdown-stability`（`be4e7530` 和既有未提交工作树），未暂存、提交、推送。保留课表数据、应用和快速设置保存语义、材质参数和动画时间。没有改动 Dock。
- `ScheduleSnapshotStore.kt` 继续使用 v4 文件名和校验输入，每张课表只保留当前有效的日、周预览，删除课表时两份均清理。`ScheduleAppUi.kt` 与 `HomeSchedulePicker.kt` 让三点菜单直接进入，首张预览在原有 120ms 等待期间准备，长按入口复用已有截图任务。仅在主线程访问 Compose 图层与布局，把硬件位图转软件、裁剪和缩放移到后台。只有尚未发布的原图和临时副本会主动回收，预览由界面和异步写盘各自持有至使用结束。
- `SchedulePickerOverlay.kt`、`SchedulePickerState.kt` 和 `ScheduleCardPreview.kt` 在截图期预载邻页，入场时再布局翻页卡片，实时截图限当前及左右相邻页，屏幕外不播放加载指示器。截图期可以直接取消，入场期从当前进度收回，提交、创建、删除和退出仍锁定。卡片与叠色共用原 34dp 轮廓。
- 正式 `assembleGithubRelease` 含 R8、lintVital、签名通过。定向测试 `SchedulePickerBackAndRenameTest` 5 项和 `ScheduleActionsTest` 8 项全部通过。架构检查 912 个生产文件，无禁止依赖或循环。SDK ADB 37.0.1 客户端和服务端（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，5038 USB）在 Redmi K30 Pro（`1a167c1e`，Android 17 / API 37）覆盖安装成功，已验证手机与 `app/build/outputs/apk/github/release/app-github-release.apk` 的 SHA-256 均为 `CC8EE839003C3C8B6C15EE2D87BE3813C161E6D8CE3EB3B4FE407FFA0CEE763C`。
- 最终包在两种视图均已缓存时，3 张课表保留 6 张预览。沿用下条的切换视图后打开场景，日、周各只更新当前 1 张，首个采样帧后 850ms 以后的峰值分别为 48.6ms、39.6ms。另按原流程三点菜单、长按各 3 轮，入场采样超过 100ms 的帧共由 13 降至 5，仍集中在三点菜单。菜单收起和首次布局仍有重叠，四次日周对照中全程峰值最高 228.2ms。以上缓存命中结果不代表首次生成预览的成本。
- 实机通过冷启动后进入、三张卡横滑和边界回弹、快速设置到详细设置逐级返回、菜单入口约 400ms 及长按入口约 320ms 和 40ms 时按一次返回。未见本应用崩溃或 ANR。没有切换生效课表、提交设置或增删课表。设备回到原周视图，USB 常亮恢复 0，熄屏超时保持原值。

## 2026-12-22 Redmi K30 Pro 多课表管理实机复测

- 接续 `codex/sleepdown-stability`（`be4e7530` 和已有未提交改动）。本阶段按用户要求先测现装包，未再改应用源码或覆盖安装。SDK ADB 客户端、服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe` 37.0.1，5038 USB，Redmi K30 Pro（`1a167c1e`，Android 17 / API 37）。现装 2.0.5.2 (43) 与本地 GitHub Release 的 SHA-256 一致，为 `1E4E2246D869AB99C3002656FB4AFD47EF4A0C50ECBE8BDAA639D8585C32D25B`，与下条早期包不同。测试时临时开启 USB 常亮，结束后已核实恢复为 0，原熄屏超时未改。
- 2 次冷启动成功。周视图三点菜单和长按空白入口交替 6 轮，均确认进入、滑动后通过取消或系统返回回到首页，期间进程不变。另测 3 张卡片双向滑动、首尾回弹、快速设置进入详细设置再逐级返回、日视图和周视图切换后重开。未复现闪退或 ANR。系统退出记录中最近一次应用崩溃在 19:57，早于 20:08 安装。没有应用其他课表、改设置内容、新建或删除课表。
- **仍有慢帧**。同进程、同一三点菜单入口，切换首页视图后首次打开再原样重进，采集主窗口 `gfxinfo framestats`，按 `FrameCompleted - IntendedVsync` 计算。日视图从 9 帧超过 100ms 降到 2 帧，周视图从 10 帧降到 4 帧。以首个采样帧为起点，850ms 后的峰值分别从 237.4ms 降到 42.1ms、294ms 降到 37.8ms。首次更新 3 张预览，重进只更新 1 张。早段仍有慢帧，峰值不能等同于整页耗时。
- `ScheduleSnapshotStore.file` 按模式区分签名，但 `save` 成功后 `removeSnapshots` 会删去同一课表另一模式的预览。切换后 `HomeSchedulePicker.preparePreviews` 需要重新渲染邻页。实机跟踪可见首页重新录制及主线程硬件位图回读。三点菜单在 `ScheduleAppUi` 启动预热后马上调用 `enterCustomizePage` 取消它。后续可分别验证保留日、周两份有效缓存和调整预热时机的效果。
- **返回事件会丢失**。点三点菜单里的多课表管理后约 400ms 或点长按入口后约 320ms 按系统返回，动画结束仍留在管理页，再按一次可退出。`SchedulePickerOverlay.handleSchedulePickerDismiss` 在 `interactionsLocked` 时直接返回。手机已回到原周视图。

## 2026-12-22 凝光 Dock 同帧光效与多课表页面稳定性重写

- 接续 `codex/sleepdown-stability` 的本地未提交工作树，保留其他既有改动，未暂存、提交、推送或开 PR。按用户要求保留现有颜色、尺寸、材质、弹簧和业务参数，只重写光效状态传递与多课表页面的缓存/生命周期行为，并参照 `E:\COUI\COUI-Kit` 的浮动表面绘制路线。
- **凝光浅色 Dock**：`third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt`、`CouiShadowRenderer.kt`、`navigation/CouiDockBar.kt`、`navigation/CouiDockCapsule.kt`、`floatingtoolbar/FloatingToolbar.kt`、`floatingactionbutton/Fab.kt`、`topappbar/TopAppBarButton.kt`。每个浮动主体使用独立材质与焦散 `RuntimeShader`，投影缓存使用独立 capsule clip shader；新增 `beforeContentWithSurface`，跟手光在同一绘制批次直接读取已确定的 `CouiFloatingSurface` 快照、bounds、scale 和 clip，避免回弹时辅助层读取下一帧状态而滞留或轻微脱离主体。保留项目原有视觉参数与调用兼容性。
- **多课表页面**：`feature/schedule/ScheduleSnapshotStore.kt`、`app/ui/home/schedule/HomeSchedulePicker.kt`、`feature/schedule/picker/SchedulePickerState.kt`、`feature/schedule/picker/SchedulePickerOverlay.kt`、`app/ui/home/schedule/HomeScheduleOverlays.kt`、`app/ui/ScheduleAppUi.kt`。预览统一压缩为最长边约 960px 的 `RGB_565`，磁盘读取使用 `inSampleSize`，内存快照动态限制为最多 6 张；当前页及邻近卡片才做实时离屏截图，截图和磁盘预载分别串行化，取消重复预载链路；退出、取消和淘汰时主动回收 `Bitmap`，异步 JPEG 写入使用独立副本，避免回收竞态和 native heap 峰值导致页面卡顿或闪退。`AppState.forSchedule()` 改为只返回真实存在的课表状态，避免多课表页装载不存在的默认状态。
- **验证**：`compileGithubReleaseKotlin` 通过；定向 `:app:testGithubDebugUnitTest --tests '*SchedulePicker*' --tests '*GlowDockCompositionTest' --console=plain --no-parallel --max-workers=2 --no-daemon` 通过；`assembleGithubRelease --console=plain --no-parallel --max-workers=2 --no-daemon` 通过；`git diff --check` 无补丁格式错误。APK 为 `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `9,902,844` 字节，SHA-256 `FC01BBDA60CB82D2AAAA1E897D63EBCE3569D018E418D624A30B344AB81E8315`。当前没有可用 ADB 设备，本轮未做真机安装、录屏或 GPU 像素级验收。

## 2026-12-22 凝光浅色 Dock 回弹光效按 COUI 原库隔离 shader 状态

- 接续 `codex/sleepdown-stability` 的本地未提交工作树，保留其他既有改动，未暂存、提交、推送或开 PR。对照 `E:\COUI\COUI-Kit` 原库后确认，之前的项目实现把多个 Dock 主体共用一个可变 `RuntimeShader`，材质或焦散的后一次 uniform 写入会覆盖前一主体在回弹帧中的几何状态，形成停在旧位置的白色胶囊/光效残影。
- `third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt`：恢复 COUI 的按主体 shader 资源模型。`CouiFloatingRenderer` 现在为每个材质主体和每个焦散主体各持有独立 `FloatingShaderProgram`，RenderEffect 创建前完整写入当前主体 uniform。预热流程保留独立兼容入口，不再与运行中的 Dock 共用 shader。颜色、材质混合、焦散参数、尺寸和弹簧参数均未调整。
- `third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShadowRenderer.kt`：缓存中的每个投影网格独立创建 capsule clip shader，避免回弹过程中后续缓存条目改写旧条目的裁剪矩形。
- 验证：`compileGithubReleaseKotlin` 通过；`testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.glow.GlowDockCompositionTest --console=plain --no-parallel --max-workers=2 --no-daemon` 通过，5 个用例全部通过；`assembleGithubRelease --console=plain --no-parallel --max-workers=2 --no-daemon` 通过。APK 为 `app/build/outputs/apk/github/release/app-github-release.apk`，大小 `9,902,844` 字节，SHA-256 `B0960B7B31F96CF569103727ED1C12A66B91E1483540BF88C1564F691234A339`。`git diff --check` 无补丁格式错误。当前没有可用 ADB 设备，未做真机 GPU 像素级录屏验收，未安装 APK。

## 2026-12-21 Dock 回弹光效同帧几何修复与中文名称恢复

- 接续当前 `codex/sleepdown-stability` 本地未提交工作树，保留其他既有改动，未暂存、提交、推送或开 PR。根据手机相册最新录屏与日志继续定位，确认浅色壁纸下的白色胶囊残影来自 Dock 的 spotlight 回调在绘制时重新读取弹簧状态，和材质/内容层使用了不同帧的 bounds、scale 与裁剪。
- `third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt` 新增同绘制批次的 `beforeContentWithSurface` 回调，将框架已经确定的 `CouiFloatingSurface` 快照传给光效。`CouiDockBar.kt` 改用该快照绘制菜单与加号跟手光，避免回弹期间辅助层脱离主体。未增加第二层光效，继续复用 COUI-Kit 的 `beforeContent` 路线。
- 凝光 Dock 的跟手光继续使用 `selectedColor` 主题色。`app/src/main/res/values/strings.xml` 的中文产品名已恢复为 **SleepDown课程表**，英文资源仍为 SleepDown Schedule。
- 验证：`:app:compileGithubReleaseKotlin` 与 `:app:assembleGithubRelease` 均通过。正式 APK 已覆盖安装到 OPPO `PLJ110`（`3B15AE023YL00000`），使用 SDK ADB 端口 `5539`，`install -r` 返回 `Success`。启动后进程正常，`logcat -b crash` 无新崩溃记录。未使用脚本模拟拖拽，待用户自行录屏后再按相册复核视觉结果。

## 2026-12-21 Dock 光效层重复绘制修正

- 接续当前本地未提交工作树，未暂存、提交、推送或开 PR。已查看手机最新录屏，确认抽风来自 Dock 内容节点和融合表面各绘制一份 spotlight，页面切换及回弹时两份裁切/变换不同步。
- 对照 COUI-Kit 的 `Fab`、`TopAppBarButton` 和 `FloatingToolbar` 路线，将 `CouiDockBar` 与 `CouiDockCapsule` 的跟手光统一移到 `couiFloatingPair` / `couiFloatingSurface` 的 `beforeContent`。菜单与 FAB 只保留输入和内容记录，光效与 `CouiFloatingSurface` 共用同一 bounds、scale、shape clip，去掉重复的内容层光效。
- `CouiHomeDockChrome` 的凝光 Dock 菜单和加号跟手光都使用 `selectedColor` 主题色，恢复上一轮被改白的附件光效。保留附件表面锚点回调和现有转场交接。
- 验证：`:app:compileGithubReleaseKotlin`、`:app:testGithubDebugUnitTest --tests com.xiaomanjun.sleepdownschedule.glow.GlowDockCompositionTest` 和 `assembleGithubRelease` 通过。Release APK SHA-256 为 `A9891C7B421B234955CABA1C69381AC9E14303F1B46D9CF1CB560FF42406788C`，包版本 `2.0.5.2 (43)`。
- 已通过 SDK ADB 端口 `5539` 覆盖安装到 OPPO `PLJ110`（`3B15AE023YL00000`，Android 17 / API 37），`install -r` 返回 `Success`，未自动启动。真机录屏由用户自行复测。

## 2026-12-21 着色器按需预编译重构、凝光 `beforeContent` 光效归位、首页多课表反色修复、玻璃三挡对齐 MeowDesign 等 9 项修改

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地 9 项修改**：
  1. **Dock 聚光灯统一纯白光**（`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`、`feature/home/CouiHomeDockChrome.kt`、`glow/CouiMaterialSurface.kt`）：玻璃 Dock、凝光 Dock 与导航表面统一使用 `Color.White` 跟手光。
  2. **液态玻璃周视图 AI 助手采样下层**（`core/ui/designsystem/ControlMaterialProvider.kt`）：`ProvideGlowControlMaterialsIfAvailable` 显式提供 `LocalCouiMaterialEnabled`（API 31+、非性能模式且凝光模式或玻璃模式启用模糊时为 `true`），修复此前被外层 `CouiSettingsTheme` 覆写为 `false` 导致玻璃模式下周视图助手退回不透明 `#262628` 的问题。
  3. **AI 导入材料卡片跟随深色模式**（`feature/importing/progress/AiEduImportProgressUi.kt`、`feature/importing/ConfirmScheduleUi.kt`、`feature/importing/progress/AiImportComposer.kt`）：`AiEduLiquidPanel` 与 `AiImportComposer` 改按 `appUsesDarkTheme(config)` 判定深浅主题（不再误读首页壁纸亮度 `glassUsesLightStyle(config)`），修复深色模式浅壁纸下附件卡片呈灰白底的问题。
  4. **玻璃模式右上角三点菜单展开后长按拖拽保留形变、松手才触发**（`feature/home/overlay/HomeAnchoredMorphOverlay.kt`、`feature/home/overlay/HomeAddMenuPanel.kt`）：稳定 `menuInteraction` 避免 `Opening → Open` 切节点，`outsideToMenuGesture` 与菜单手势层统一消费 `down`/`change` 防止长按穿透到底层首页，手势修饰移到外层并按内边距修正命中坐标，仅在 `UP` 时触发点击。
  5. **总周数选择改为弹窗滚轮选择器**（`ui/settings/SettingsTimePickers.kt`、`feature/settings/ScheduleSettingsContentUi.kt`、`feature/schedule/picker/QuickScheduleSettings.kt`、`res/values/schedule_settings.xml`、`res/values-en/schedule_settings.xml`）：新增 `SettingsWeekCountPickerRow`（复用公共 `SleepDownPickerDialog` + `SettingsNumberPicker` 1–60 周），替换课表设置与快速设置页的总周数输入框。
  6. **液态玻璃渲染三挡按 MeowDesign 对齐**（`core/performance/AppMaterialPreferences.kt`、`glass/SleepDownGlassSurface.kt`、`glass/GlassDropletSurface.kt`、`glass/ui/GlassSurfaces.kt`、`glass/ui/ProgressiveBlur.kt`、`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`、`feature/home/HomeSidebarTabs.kt`、`res/values/settings.xml`、`res/values-en/settings.xml`、`app/src/test/java/com/xiaomanjun/sleepdownschedule/glass/MaterialPolicyTest.kt`）：三挡重命名并校准为「液态玻璃（折射 + 模糊 + 光感描边）」「清透磨砂（去透镜折射、最低 10dp 模糊 + 保留 AGSL 混色与光感描边）」「性能模式（纯不透明平底、去采样与描边）」。
  7. **首次引导「正在优化应用」与融球/进首页着色器按需预编译重构**（`third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiShaderWarmup.kt`、`glass/GlassShaderWarmup.kt`、`feature/onboarding/FirstLaunchPreparation.kt`、`feature/onboarding/VersionWelcomeScreen.kt`、`feature/onboarding/OnboardingImportContentPage.kt`、`feature/onboarding/OnboardingReadyStage.kt`、`app/ui/InlineVersionWelcome.kt`、`app/ui/ScheduleAppUi.kt`）：
     - 移除 `FirstLaunchPreparation.kt` 604 行整页假 UI 排演（及其 22 秒阻塞与 `FirstLaunchGuideRehearsal` 残留），重构为资源驱动的按需 GPU 着色器预编译协调器（约 190 行）：在 1:1 原生像素、不透明分块遮挡后按当前视觉模式（凝光 vs 液态玻璃）仅编译实际用到的 AGSL/Skia 管线，再预热非金标 `drawInlineHomeRevealCard` 的 3 条绘制分支（面纱+圆角裁切、中段形变、1:1 交接）并落盘 `code_cache/` 指纹戳。
     - `CouiShaderWarmup` 升至 `v7`，把全部融球桶（`BUCKET_DOCK_FUSION`、`BUCKET_DOCK_CAPSULE`、`BUCKET_TWOBALL_VERTICAL_FUSION`、`BUCKET_METABALL`）提至最高优先级 0，补全「回今天」竖向融球 `materialIndex = 1`（`CouiFabDefaults.translucentMaterial`）与反色主题 Dock 双球 `materialIndex = 2`，`CouiCoveredWindowShaderWarmup` 超时由 6s 放宽至 10s。
     - 新增 `glass/GlassShaderWarmup.kt`（零跨层依赖，3 个轻量 1:1 桶覆盖 `SleepDownGlassOptics`、Kyant `Lens`/`HighlightStyle`/`insetRoundedRectLens`、`nexioProgressiveBlur`/渐进模糊与课程纹理透镜）；引导中途切换样式时在遮挡层后按需触发对应模式预编译；`ScheduleAppUi` 移除 `CouiIdleWindowShaderWarmup` 的 `!inlineWelcomeUsed` 限制并并列挂载 `GlassIdleShaderWarmup`。
  8. **首页长按空白处多课表管理按钮反色跟随整页**（`feature/home/HomeNavigationControls.kt`）：`ScheduleManagerEntryPill` 改读 `LocalHomeMaterialStyle` 与 `LocalAdaptiveGlass`，同时传入 `nativeDarkOverride = dark`、`darkOverride = dark`、`nativePrimaryColor = Color.Unspecified`、`surfaceColor = LiquidChrome.fill(lightGlass)` 与 `contentColor`，修复凝光模式下 `LiquidButton` 漏传 `nativeDarkOverride` 导致底色跟随系统主题而文字跟随壁纸的反色错配。
  9. **凝光模式按钮与 Dock 跟手光效按 COUI-Kit `beforeContent` 规范重构**（`third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiFloatingSurfaces.kt`、`topappbar/TopAppBarButton.kt`、`floatingactionbutton/Fab.kt`、`navigation/CouiDockBar.kt`、`navigation/CouiDockCapsule.kt`、`floatingtoolbar/FloatingToolbar.kt`、`feature/home/HomeReturnDateButton.kt`）：
     - 在 `CouiFloatingSurfaces.kt` 新增公共 `drawCouiFloatingSpotlight(surface, clip, drawLight)`，在 `beforeContent` 阶段使用与材质层、内容层完全一致的 `CouiFloatingSurface` 边界/缩放与缓存裁剪路径，直接混合到已绘制的磨砂表面像素并位于图标文字之下（对齐 `SearchBar` / `TopAppBarSearchPair` / `SegmentedControl` / `ChipTab`）。
     - 彻底移除 `TopAppBarButton`、`Fab` 外层 `.drawWithCache` 补丁及 `HomeReturnDateButton` 外挂同级 `Box` 补丁；将 `CouiDockBar`（胶囊与 `+` 按钮）、`CouiDockCapsule` 与 `FloatingToolbar` 的跟手光从透明 `contentLayer` 内移至 `couiFloatingPair` / `couiFloatingSurface` 的 `beforeContent`，彻底消除光效层与按钮本体脱节及透明 FBO `Overlay` 混色异常。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py` 通过（912 个生产文件，0 禁止依赖，0 循环边）。
  - 单元测试：`:app:testGithubDebugUnitTest` 定向运行 `MaterialPolicyTest`（含新增 `meowDesignThreeTierPolicyRulesHold`）与 `LowAndroidCompatibilityTest`，全部通过（3m 53s）。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=2 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（6m 49s）；APK `9,902,820` 字节，时间戳 `2026-12-21 17:24:17`，SHA-256 `F47815E42CAAEAE643A907A7831D8C3BD22F137D43E0A835166DB200C227E006`。
  - 模拟器实测：`emulator-5580`（SDK ADB 端口 `5539`，Android 16 / API 36）`install -r` 返回 `Success`，拉起主页面运行正常，无 `AndroidRuntime:E` / `SleepDownCOUI:W` 报错。
  - 真机安装：未执行（打包后核查 `5038`、`5539`、`5037` 与 mDNS 均未检测到 `OPPO PLJ110` / `3B15AE023YL00000`），待手机重新连接后覆盖安装验证。

## 2026-12-21 多课表防 OOM/闪退、液态玻璃全控件统一凝光 `rememberCouiSpotlight`、右上角拖拽防误触、非金标卡片底伸防拉伸胶囊与周视图 AI 助手双模式一致

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地 5 项修改**：
  1. **多课表页加载失败与内存闪退修复**（`feature/schedule/ScheduleSnapshotStore.kt`、`app/ui/home/schedule/HomeSchedulePicker.kt`、`feature/schedule/picker/SchedulePickerOverlay.kt`）：
     - 根因：此前 `pickerPreviewBitmap` 与 `ScheduleSnapshotStore.load` 保留全屏 `ARGB_8888` 位图（2K 屏单张 ~14 MB），`maxRetainedSnapshots()` 强制下限 6 张且 `preparePreviews` 一次性连续离屏抓取最多 12 张课表、同时 `enterCustomizePage` 与 `SchedulePickerOverlay` 并发重复执行 `preloadDiskSnapshots`，高分屏多课表下极易触发内存峰值/OOM 闪退。
     - 修复：预览图统一按长边 `960px` 缩放并转为 `RGB_565`（单张降至 ~1.5–2 MB，内存降幅 6–8×），且在裁剪/缩放/压缩前统一将 `GraphicsLayer.toImageBitmap()` 返回的 `HARDWARE` 位图安全拷贝为软件位图（并即时回收临时拷贝）；磁盘加载同步使用 `inSampleSize` + `RGB_565` 并加 `OutOfMemoryError` 保护；用 `diskLoadMutex` 串行化磁盘预载并移除 `enterCustomizePage` 中重复的异步预载调用；将「内存保留上限（最多 12 张轻量预览）」与「隐藏首页实时离屏抓取窗口（仅限当前页及左右相邻最多 3 张）」解耦，既保留已访问非居中快照不转圈，又避免打开即连环重建首页；退出/取消时始终在 `finally` 安全清理 `previewScheduleId`，`runPickerOperation` / `readFrame` 补齐日志与 OOM 兜底。
  2. **液态玻璃模式全控件跟手光效统一为凝光同款 `rememberCouiSpotlight`（同视觉同实现、零跨层耦合）**（`com/kyant/backdrop/catalog/utils/InteractiveHighlight.kt`、`com/kyant/backdrop/catalog/components/LiquidButton.kt`、`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`、`core/ui/controls/LiquidInputSurface.kt`、`core/ui/controls/LiquidSearchBar.kt`、`core/ui/designsystem/SleepDownFloatingAddButton.kt`、`feature/home/ParallelHomeDock.kt`、`feature/home/HomeReturnDateButton.kt`、`feature/home/overlay/HomeAnchoredMorphOverlay.kt`、`feature/home/overlay/CourseCopyOverlay.kt`、`feature/home/week/WeekEditOverlayHost.kt`、`feature/conversation/DayAgentComposer.kt`、`feature/agent/DayAgentConversationDialog.kt`、`feature/importing/EduBrowserDock.kt`、`glass/ui/CourseGlassCard.kt`、`glass/ui/TopAssistantSurface.kt`、`third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiSpotlight.kt`）：
     - 移除 `InteractiveHighlight` 中旧的 Kyant 弹簧/半径/单层 `CouiSpotlightBrush` 近似绘制与 `:sleepdown-coui` 中已无调用的 `CouiSpotlightBrush`，保留 `InteractiveHighlight` 仅做按压/拖拽形变追踪；玻璃模式全控件直接调用共享下层 `:sleepdown-coui` 的 `rememberCouiSpotlight(...)`，按控件角色严格对齐凝光 `SpotlightPreset`（圆钮 `OpaqueSmall2`/强调 `OpaqueSmall1`、普通胶囊 `OpaqueMedium2`/强调 `OpaqueMedium1`、Dock `OpaqueSmall2` 配亮色 `2f`/暗色 `0.3f` 纯白光 `Color.White`、三点菜单 `TranslucentLarge1` 配暗色 `0.22f Plus`/亮色 `0.85f Overlay`、课程卡片 `OpaqueMedium2` 配 `scaleRadiusToBounds` 与 `cancelOnConsumedMove`、周编辑光晕 `OpaqueMedium2` `1.2f`），统一在 `drawContent()` 之后按控件轮廓裁剪绘制，`glass/` 与 `glow/` 零互相引用。
  3. **玻璃模式右上角按钮长按拖拽不直接打开**（`com/kyant/backdrop/catalog/utils/InteractiveHighlight.kt`、`com/kyant/backdrop/catalog/components/LiquidButton.kt`）：
     - `InteractiveHighlight` 在按压期间记录是否拖拽超过 `touchSlop`（`wasDraggedBeyondSlop`），`LiquidButton`（覆盖 `HomeIconButton`、`TopGlassIconButton`、`SleepDownFloatingAddButton`、`HomeReturnDateButton` 等）与 `liquidButtonInteraction` 在拖拽超过阈值后松手时抑制 `onClick`，普通轻点与无障碍点击不受影响，也不拦截父容器滚动。
  4. **双模式非金标无缝动画卡片底部拉伸不再误拉伸上方胶囊**（`transition/legacy/SeamlessSourcePixels.kt`、`app/src/test/java/com/xiaomanjun/sleepdownschedule/transition/SeamlessSourcePixelsTest.kt`）：
     - 根因：卡片圆角带 `[cut..row]` 覆盖了课程管理卡片 / 特殊时段课程卡片底部内嵌胶囊（距底 12–16dp，而 `cut` 位于距底 `radius + 2dp = 22dp`），原逻辑把 `sampleLeft`/`sampleRight` 处的胶囊像素水平涂抹到左右圆角翼。
     - 修复：先用干净底边内行 `interiorRow` 铺满下半扩展与圆角翼区域，再将真实卡片主体 `[0..bitmapWidth, cut..row]` 严格裁剪在源卡片底角内缩 `2dp` 的圆角矩形内叠绘，保证内部胶囊完整清晰不被拉伸、圆角外部像素不泄漏；新增 `cardBottomExtensionNeverStretchesInteriorCapsuleIntoCornerWingsOrTail` 单测覆盖。
  5. **周视图 AI 助手双模式外观一致**（`core/ui/designsystem/ControlMaterialProvider.kt`、`app/ui/ProvideVisualEffects.kt`、`feature/agent/HomeAssistantHost.kt`、`feature/agent/DayAgentConversationDialog.kt`、`ui/settings/GlassMiuixPopup.kt`）：
     - 在 `ProvideVisualMaterials` 中额外暴露 `LocalGlowControlMaterialRenderers`，通过 `ProvideGlowControlMaterialsIfAvailable` 为周视图 AI 提醒浮层与对话弹窗（`homePresentation = true`）在玻璃模式下同样提供整套凝光控件材质（输入框、窗口按钮、发送/操作/回底按钮及 `GlassMiuixPopup` 附件/模型菜单），并对 `TopAssistantSurface` 的 `interactiveHighlight` 对齐双模式行为。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）；`CouiSpotlightBrush` 残留清零。
  - 单元测试：`:app:testGithubDebugUnitTest` 定向运行 `SeamlessSourcePixelsTest`（含新增底胶囊回归用例）与 `ControlButtonTest`，全部通过（4m 49s）。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=2 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（6m 17s）；APK `9,919,216` 字节，时间戳 `2026-12-21 13:52:03`，SHA-256 `86396BA6A8F2B44030361B0B51C62ECE885776D8E9F098679401C7F70D2693BD`。
  - 模拟器实测：`emulator-5580`（`-P 5038`，Android 16 / API 36，`900×2000`，`480 dpi`）覆盖安装 `Success`；验证液态玻璃右上角「更多」长按拖拽不再误打开菜单（`Menu opened after drag: False`）、轻点正常打开（`True`）、多课表页正常进入并左右滑切 3 张课表无报错无闪退（`My schedules opened: True`，`Native Heap` 由 48.8 MB 降至 25.6 MB、`TOTAL PSS` 由 97.4 MB 降至 64.5 MB）。
  - 真机安装：经 SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，端口 `5539`，USB，keystore `C:\Users\23085\.android\adbkey`；`5038` 仅见 `emulator-5580`）覆盖安装至 `OPPO PLJ110`（序列号 `3B15AE023YL00000`，Android 17 / API 37），`install -r` 返回 `Success`（未自动启动）。

## 2026-12-21 液态玻璃 Dock 选中透镜对齐 MeowDesign、多课表非居中快照缓存与英文小组件标题修复

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地 3 项修复**：
  1. **液态玻璃 Dock 选中透镜修复并对齐 MeowDesign**（`third_party/kyant-backdrop/src/commonMain/kotlin/com/kyant/backdrop/DrawBackdropModifier.kt`、`glass/GlassContracts.kt`、`glass/GlassOptics.kt`、`glass/SleepDownGlassSurface.kt`、`com/kyant/backdrop/catalog/utils/DampedDragAnimation.kt`、`com/kyant/backdrop/catalog/components/LiquidBottomTab.kt`、`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`、`feature/home/HomeDockTabs.kt`）：
     - `DrawBackdropModifier.kt`：`exportedBackdrop` 录制时同步复用已裁剪的 `outline` 与当帧已录制的 `sampledLayer`，消除导出胶囊漏直角与单帧二次录制。
     - `GlassContracts.kt`、`GlassOptics.kt`、`SleepDownGlassSurface.kt`：新增通用 `GlassOpticsModulation(lensScale, zoomX, zoomY)` 与 `rememberGlassTransformBackdrop`，在 `SleepDownGlassOptics` 单次 AGSL 着色器中支持 MeowDesign `u_pill_zoom`（`1 - 0.088p` / `1 - 0.111p`）与动态安全采样边距，无 Dock 特例耦合。
     - `DampedDragAnimation.kt`、`LiquidBottomTab.kt`、`LiquidBottomTabs.kt`、`HomeDockTabs.kt`：严格按 MeowDesign 层序重组为 `[Dock 玻璃底栏 (Layer 1) → 选中透镜/静止胶囊 (Layer 2) → 未选中图标文字镂空层 (Layer 3) → 选中亮蓝图标文字层 (Layer 4) → 透明拖拽命中层 (Layer 5)]`；透镜改为采样 `(页面 + Dock 玻璃底栏)` 复合背景，固定布局尺寸配合 `graphicsLayer` 非等比弹簧缩放（`66/56`、`71/55`）与边界橡皮筋回弹（`0.11 / 0.20`），修复此前透镜遮盖图标文字、仅采裸页面、按压不越出 56dp 栏边、切口/叠层不同步、`innerGlow` 被弱化 14 倍及拖拽松手二次 `press()` 等问题；`LiquidBottomTab` 非交互高亮副本不再在缩放前按 48dp 裁剪。
  2. **多课表页非居中卡片快照缓存与预载**（`app/ui/home/schedule/HomeSchedulePicker.kt`、`app/ui/home/schedule/HomeScheduleOverlays.kt`、`feature/schedule/picker/SchedulePickerOverlay.kt`）：
     - 移除 `preparePreviews` 每次滑动即清空 `[center±1, activeId]` 以外全部内存快照的破坏性驱逐，改为按内存预算（6–12 张）仅淘汰距当前页最远的卡片，保留已访问的非居中快照。
     - 新增纯磁盘只读 `preloadDiskSnapshots`（不改动隐藏首页 `previewScheduleId`），在 `EnteringPicker` 入场动画期间与滑动中 `currentPage` 变化时立即命中磁盘缓存；静止时按距当前页由近及远（`center ± 1, ± 2, ...`）依次预热未缓存卡片，并在用户中途开始滑动时仍保留已完成渲染的离屏位图，消除频繁转圈。
  3. **英文版自定义小组件标题与按钮过长修复**（`app/src/main/res/values-en/widget.xml`、`feature/widget/WidgetWallpaperEditor.kt`、`feature/home/WallpaperEditorOverlay.kt`）：
     - `widget_editor_title` 精简为 `Background`（原 `Adjust widget background` 换行并把 `Done` 挤出屏幕），`widget_add_to_home` 精简为 `Add widget`（原 `Add to Home screen` 截断），`widget_custom_background` 精简为 `Background`（原 `Custom background` 截断）。
     - `WidgetWallpaperEditor` 与 `WallpaperEditorOverlay` 顶栏标题改为 `Modifier.weight(1f)` + 居中单行省略，替代两侧 `Spacer(weight(1f))`，防止任何语种/大字号下挤出右侧 `Done` 按钮。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`py -3 -B scripts/check_localization.py`（2,487 项英文键对齐）、改动文件 `git diff --check` 均通过。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（8m 20s）；APK `9,919,216` 字节，时间戳 `2026-12-21 12:56:13`，SHA-256 `B1196E6E0424F5B15F9565616BEF51B51BB4D0BDED327BD0788BE278B41046A4`。
  - 模拟器实测：`emulator-5580`（`-P 5038`，Android 16 / API 36，`900×2000`，`480 dpi`）覆盖安装 `Success`，截图确认浅色液态玻璃模式下 Dock 静止胶囊与拖动中抬升透镜（越出 56dp 底栏边缘、折射底栏边缘、亮蓝放大图标文字位于透镜之上且切口严格对齐）。
  - 真机安装：经 SDK ADB `37.0.1`（`D:\Android studio\AndroidSDK\platform-tools\adb.exe`，端口 `5038`，keystore `C:\Users\23085\.android\adbkey`）覆盖安装至 `OPPO PLJ110`（序列号 `3B15AE023YL00000`，Android 17 / API 37），`install -r` 返回 `Success`（未自动启动）；待用户实机验收 Dock 透镜、多课表滑动缓存及英文小组件页面。

## 2026-12-21 凝光模式「今」按钮聚光灯改为直接混合到合成表面（对齐 `TopAppBarButton`）

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地修改**：
  - `third_party/coui-kit/src/main/java/com/itos/coui/floatingactionbutton/Fab.kt`：在 `Fab(...)` 中将 `rememberCouiSpotlight` 提到外层，通过 `drawWithCache` + `withTransform` + `clipPath(lightClip)` 在 `.couiFloatingSurface(...)` 外直接混合聚光灯（对齐 `TopAppBarButton.kt:116-129`，避免 `BlendMode.Plus` 先录进透明内容层再 `SrcOver`）；`CouiFabContent(...)` 新增可选 `externalLightInput: Modifier? = null`，传入时不再在 `contentLayer.record { ... }` 内绘制 `drawLight`，未传入时保持原行为兼容。
  - `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeReturnDateButton.kt`：`ReturnDateFusion(...)` 将 `rememberCouiSpotlight` 提到外层并向 `CouiFabContent` 传 `externalLightInput = lightInput`；将 `drawLight` 移至外层 `Box(envelope).clipBehindDockPlus { plusSurface(localSource) }` 内、紧跟 `couiFloatingPair` 之后的同级 `Box(Modifier.size(buttonSize).drawWithCache { ... })`（确保 `DrawScope.size` 等于 `buttonSize × buttonSize` 以对齐 `SpotlightShader` 的 `resolution` 与 `position * size`），并按 `localTarget.topLeft + offset() + motion` 及 `reveal * (motion.scale + press.scale - 1f)` 变换裁剪（`p > 0f` 时绘制）。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、两文件 `git diff --check` 通过。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（8m 20s）；APK `9,919,276` 字节，时间戳 `2026-12-21 12:21:21`，SHA-256 `5781E2E4C6FC9390174DE403C7914DDC2CD9046B254E8834FF98B209AF34D123`。
  - 模拟器实测：`emulator-5580`（`-P 5038`，Android 16 / API 36，`900×2000`，`480 dpi`）覆盖安装 `Success` 后，在凝光模式 `Week 2 (12/28–1/3)` 按住 `Now` 并拖动至右下/左上/右上及松手 0.5s 后截图，`4×` 差分图确认聚光灯与纹理完整贴合按钮壳体和文字随形变移动，无静止残影圆环。
  - 真机状态：已通过 SDK ADB 端口 `5539`（`5038` 与 `5037` 未见真机）覆盖安装至 `OPPO PLJ110`（`3B15AE023YL00000`，Android 17 / API 37），`install -r` 返回 `Success`（未自动启动）。待用户实机在凝光模式 + 浅色壁纸下复测「今」按钮按住拖动时后方白圆是否彻底消失。

## 2026-12-21 液态玻璃三点菜单回退、多课表按钮根因修复与 Dock 彻底对齐 MeowDesign（附凝光「今」截图核查）

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地 3 项干净修复（替代上一条中的临时方案）**：
  1. **右上角三点菜单移除长按拖开**（`ui/chrome/HomeChromeButtons.kt`、`app/ui/AppTopBar.kt`）：移除 `onPressDragOpen` 与对应 `pointerInput` 块，恢复点击打开菜单。
  2. **多课表管理按钮恢复默认参数并根因修复过亮描边**（`com/kyant/backdrop/catalog/components/LiquidButton.kt`、`feature/schedule/picker/SchedulePickerOverlay.kt`）：完全移除 `rimAlphaScale` 参数与调用处 `0.42f` 覆盖。根因是同时传 `tint` 与 `surfaceColor` 时 `material.tint` 被置为 `Color.Unspecified`，导致 `SleepDownGlassSurface.kt:335` 判定 `liveOptics = false`，退回 `glassDirectionalRim` 的纯白硬描边（`Color.White@0.62`）；改为 `tint = if (tint.isSpecified) Color.Transparent else surfaceColor`，保留真实 `SleepDownGlassOptics` AGSL 亮度调制描边。
  3. **Dock 选中框与透镜彻底对齐 MeowDesign 并消除双层混合**（`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`）：删除隐藏的 `movingAccentRow`（`.alpha(0f)` + 重复 `sleepDownGlassSurface(tier = Dock)`）、`tabsBackdrop` 与 `rememberGlassCombinedBackdrop`（消除双重 `cmBlendDock` 与三重 `SleepDownGlassOptics`）；清理无用 `alpha` import；有 overflow 参数时 `pressedScale = 1f`（消除双重纵向缩放）；`restColor` 恢复 `cm_liquid_nav.frag:48` 精确公式 `Color.Black.copy(alpha = restAlpha * (1f - progress))`；选中透镜 `indicator` 直接采样 `backdrop`，对齐 `cm_liquid_nav.frag:50`（`0.03f * progress` 按压微压暗）。
- **凝光模式「今」按钮截图核查（未改代码）**：拉取 `OPPO PLJ110` 最新截图 `Screenshot_2026-12-21-01-39-14-40`（当时手机运行 `01:06` 包）。像素拟合显示深色「今」按钮本体（中心 `(241.0, 213.5)`、`rx=90.0 / ry=86.5`，对比 `+` 按钮中心 `(238.0, 481.0)` / `r=98.0`）**后方**叠着一个锐利圆环（中心 `(233.39, 188.75)`、`r=81.27 px`，拟合平均误差 `0.24 px` / 最大 `0.83 px`，呈 `+29 → +24` RGB 径向提亮且背景未模糊）。静态核查 `HomeReturnDateButton.kt`、`Fab.kt`、`CouiFloatingSurfaces.kt`、`CouiShadowRenderer.kt` 与 `CouiBackdropAdapter.kt` 中 `ReturnDateFusion` 固定按 `[黑色 shadow, 暗色 material, 含聚光灯的 glyph]` 绘制，暂未找到能让亮圆跑到暗色壳体后方的直接路径，未盲改代码，待用户确认触发动作（按住拖动/刚松手/从 `+` 分裂/静止）。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check` 通过；全仓库 `rimAlphaScale` 残留清零。
  - 正式构建：首次后台构建因服务重启在 `minifyGithubReleaseWithR8` 中断（此前已完成 Kotlin/Java 编译）；重跑 `assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（5m 12s）；APK `9,902,892` 字节，时间戳 `2026-12-21 02:06:08`，SHA-256 `D1D401CBED51C90FA36EA7E709A3AEECCFCA19C7B6A7FF9FD497598CB34A220A`。
  - 真机安装：未执行（打包完成后检查 `5038`、`5539`、`5037` 与 mDNS 均未发现 `OPPO PLJ110` / `3B15AE023YL00000`，`5038`/`5539` 仅在线 `emulator-5580`），待手机重新连接后覆盖安装。

## 2026-12-21 日视图日期响应、多课表描边、共享跟手光、Dock 闪烁、快速设置采样/圆角与三点菜单长按滑动

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **已落地 7 项修复**：
  1. **日视图切换日期延迟**（`feature/home/day/DayScheduleScreen.kt`）：新增 `LaunchedEffect(pagerState.currentPage)` 在滑动过半即提交 `gestureCommittedDate` 与 `onSwipeDay`，顶栏日期即时更新；越界回弹与助理卡片就绪仍绑定 `settledPage`。
  2. **多课表管理页面光感描边过亮**（`com/kyant/backdrop/catalog/components/LiquidButton.kt`、`feature/schedule/picker/SchedulePickerOverlay.kt`）：`LiquidButton` 增加可选 `rimAlphaScale: Float = 1f`，多课表管理黑底 3 类暗色按钮（`PickerHeaderButton`、`PickerIconLiquidButton`、`PickerTextButton`）设为 `0.42f`。
  3. **玻璃模式跟手光复用凝光同款着色器**（`third_party/coui-kit/src/main/java/com/itos/coui/effect/CouiSpotlight.kt`、`com/kyant/backdrop/catalog/utils/InteractiveHighlight.kt`）：在共享下层 `:sleepdown-coui` 暴露 `CouiSpotlightBrush` 复用原厂 `SpotlightShader` 与 `SpotlightDrawing`，`InteractiveHighlight` 直接调用该类，`glass/` 与 `glow/` 零互相引用、零着色器复制。
  4. **Dock 透镜点击过渡灰/黑闪烁**（`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`）：保持选中蓝字叠层 `alpha = 1f`（对齐 MeowDesign `cm_liquid_glass_nav_surface.dart:418-425`），`cutoutModifier` 与叠层一致；静止胶囊在拖动/点击期改为平滑衰减（`1f - progress * 0.65f`），移除透镜内二次 `0.03f` 黑层。
  5. **课表快速设置弹窗采样**（`app/ui/home/schedule/HomeScheduleOverlays.kt`）：从首页打开时也将 sibling `chromeBackdrop` 传给 `managerScene`（不再 `.takeIf { pickerState.overlayVisible }` 回退到无采样的窗口 backdrop）。
  6. **右上角三点菜单长按/下滑打开与滑选**（`ui/chrome/HomeChromeButtons.kt`、`app/ui/AppTopBar.kt`）：为三点按钮接线 `onPressDragOpen`，按住超过 `longPressTimeoutMillis` 或向下滑超过 `touchSlop` 时立即震动并打开菜单（抑制松手后的 `onClick` 回切关闭），后续滑动高亮/松手触发由既有 `outsideToMenuGesture` 承接。
  7. **课表设置弹窗及单选弹窗选中框圆角裁剪**（`feature/schedule/picker/QuickScheduleSettings.kt`、`ui/settings/CouiSettingsComponents.kt`、`third_party/coui-kit/src/main/java/com/itos/coui/dialog/SingleChoiceDialog.kt`）：双模式统一提供 `LocalCouiSettingsRowShape`（凝光 `CouiCapsuleShape`、液态玻璃 `Capsule()`）；在 `LegacyBasicComponent`、`ArrowPreference` 及单选行上补齐 `.clip(...)`。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check` 通过。
  - 正式构建：首次编译捕获 `HomeChromeButtons.kt` 缺失 `awaitEachGesture`/`awaitFirstDown`/`PointerEventPass` import 并修复；随后 `assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（8m 25s）；APK `9,902,892` 字节，时间戳 `2026-12-21 01:06:56`，SHA-256 `42E94E8DC36CEA690C991FAF1844CE9111D2550395E72CEF4136104EEC83F59`。
  - 真机安装：经 SDK ADB `37.0.1` 端口 `5539`（USB，`5038` 仅见模拟器 `emulator-5580`）覆盖安装至 `OPPO PLJ110`（`3B15AE023YL00000`，API 37），`install -r` 返回 `Success`（未自动启动）。未执行真机 `gfxinfo` 与视觉复测。

## 2026-12-21 液态玻璃编辑器链路对齐凝光、Dock 高度/AGSL 采样对齐 MeowDesign 与个性化弹窗模糊

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR；未修改 `E:/cm-meowdesign-dev/platform/meowdesign`。
- **真机 `gfxinfo` 根因**：上一版覆盖安装后 `OPPO PLJ110`（端口 `5539`，PID `20251`）显示 GPU 总显存冲到 `541.65 MB`（超出上限 `499.18 MB`）：79 个非可回收 `SurfaceDrawContext_ConvolveGaussian` 占 `265 MB`（含 `36 × 1536×3072`、`22 × 1536×2048`）及 `96` 个 `SW Path Mask`（`MakeDeferredMaskTextureView`，尺寸 `203:469 → 213:483`）。
- **已落地 4 项修改**：
  1. **液态玻璃课程编辑器开合链路对齐凝光**：
     - `feature/course/editor/CourseEditorLayers.kt`：`CourseEditorFormLayer` 改为与凝光一致的 `renderEffect = null` + `CompositingStrategy.ModulateAlpha`，移除整屏 `Offscreen` `RenderEffect` 模糊层与 `destinationBlurEffects`。
     - `feature/course/editor/CourseEditorHeader.kt`、`CourseEditorLayers.kt`：新增包内 `LocalCourseEditorHeaderBlurEnabled`，开合动画期跳过顶栏 32-tap `nexioProgressiveBlur`（与凝光避免动画期重型 shader 一致），`Open` 后立即恢复。
     - `glass/ui/CourseGlassCard.kt`、`feature/course/editor/CourseEditorContainerOverlay.kt`：液态玻璃分支同样尊重 `nativeEdgeEffects`（`drawCourseShadows`、`presetHighlight`、`VerticalGlassAccentOverlay`），并给 `showSourceCover` 传入 `nativeEdgeEffects = false`（对齐凝光 `CourseEditorLayers.kt:422`），消除飞行期 `Outline.Generic` 阴影与裁剪遮罩。
  2. **Dock 栏高度对齐 MeowDesign**（`CmLiquidGlassDefaults.dockHeight = 56.0`、`_cmNavPanelInset = 4.0`）：
     - `core/ui/chrome/HomeChromeTokens.kt`：`LiquidHomeDockHeight` `54.dp` → `56.dp`。
     - `feature/home/HomeDockTabs.kt`：`containerHeight = 56.dp`、`indicatorHeight = 48.dp`（无 backdrop 回退同步 `56.dp`）。
     - `feature/home/ParallelHomeDock.kt`：配对 `+` 按钮与宽度计算由 `54.dp` 改为 `LiquidHomeDockHeight`（`56.dp`）。
  3. **Dock 选中框与壁纸 AGSL 采样对齐 MeowDesign**（`cm_liquid_backdrop.frag` / `cm_liquid_glass_nav_effects.dart:474`）：
     - `core/ui/chrome/HomeChromeTokens.kt`：`dockIndicatorTintAlpha(light)` `0.075f` → `0.06f`（暗色保持 `0.36f`）。
     - `glass/GlassOptics.kt`：对 `Dock` 档（`tier > 2.5f`）直接内置 `saturation = 1.5f`（在 `cmBlendDock` 前）与直边胶囊纵向弧面法线修正（`0.28 * longitudinal * (1 - abs(outward.x))`）。
     - `com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`：容器在 `liveDockShader && !chromaticAberrationEnabled` 下走融合单次 `SleepDownGlassOptics`（不再用 `effectsOverride` 绕过其透镜）；`movingAccentRow` 在 `liveDockShader` 下跳过重复 `vibrancy()` 避免双重增饱和。
  4. **个性化弹窗模糊度对齐凝光**：
     - `feature/home/overlay/HomePersonalizationOverlay.kt`：液态玻璃 `MorphDialogSurface` 传入 `blurRadius = 22.dp`（与上方凝光分支一致，原默认 `12.dp`）。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check` 通过。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（8m 24s）；APK `9,919,276` 字节，时间戳 `2026-12-21 00:44:53`，SHA-256 `75184F95B75C562DA7CD57110E3080C13C20531F7CFB99A308B0B717D15D1C0A`。
  - 真机安装：经 SDK ADB `37.0.1` 端口 `5539`（USB）覆盖安装至 `OPPO PLJ110`（`3B15AE023YL00000`，API 37），`install -r` 返回 `Success`（未自动启动）。未执行真机 `gfxinfo` 与视觉复测。

## 2026-12-21 液态玻璃课程编辑器开合掉帧定位与首批修复

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR。
- **问题证据**：`OPPO PLJ110`（端口 `5539`，PID `18934`，API 37，Skia Vulkan）`dumpsys gfxinfo` 显示 2799 帧中 janky 195（6.97%，50th `14ms` / 90th `24ms` / 95th `32ms` / 99th `48ms`），瓶颈在 CPU / 绘制录制而非纯 GPU（`Slow UI thread: 159`、`Slow issue draw commands: 193`、`GPU 50th: 6ms / 90th: 9ms`）。
- **已落地修复（保留 MeowDesign 默认档与凝光配色，未改 `E:/cm-meowdesign-dev/platform/meowdesign`）**：
  - `feature/course/editor/CourseEditorLayers.kt`：
    - `CourseEditorMorphCornerShape.createOutline` 增加单槽缓存（按 `size` / `topStart` / 有效 `taper` / `layoutDirection` 命中）并复用 `scratchMatrix`，把单帧 9+ 次重复 `Path`/`Matrix`/`Outline.Generic` 分配降到 1 次；`abs(taper) < 0.001f` 时直接返回 `Outline.Rounded`。
    - `CourseEditorFormLayer` 的液态玻璃 `destinationBlurPx` 改为 5 档缓存 `RenderEffect`（与 `sourceBlurEffects` 对齐），并在 `destinationContentAlpha <= 0.001f` 或第 0 档时关闭 `CompositingStrategy.Offscreen`，避免每帧新建 `RenderEffect` 和重建全屏模糊核。
  - `glass/ui/CourseGlassCard.kt` & `feature/course/editor/CourseEditorContainerOverlay.kt`：
    - `CourseGlassCard` 在 `morphAllocation == null` 时始终透传 `editorSampleScale`（普通卡片默认仍为 `1f`）；`showSourceCover` 传入 `editorSampleScale = 0.5f`，与 `MorphDialogSurface`（`0.5f`）对齐，将飞行过渡期 `blur` + `SleepDownGlassOptics` 像素着色降为 1/4。
    - `CourseGlassCard` 的 `bottomLitGlassTintBrush` 高度按整像素量化，减少 `tintHeightPx` 亚像素变化导致的 `Brush` 重建。
- **验证**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check` 通过。
  - 定向单测：`testGithubDebugUnitTest` 通过（`CourseEditorFlightGeometryTest` 13/13、`GlassFrameworkTest` 21/21；注：`glass.ui.CourseGlassTintTest` 包名未命中未执行）。
  - 编译：`compileGithubReleaseKotlin`（`--no-parallel --max-workers=1 --no-daemon`）通过。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过（4m 36s）；APK `9,902,892` 字节，时间戳 `2026-12-21 00:28:22`，SHA-256 `ABCD553D939576873BDF374253F839A9A096A967EF9BB9E92F3480BC4E5E0EF6`。
  - 真机安装：经 SDK ADB `37.0.1` 端口 `5539`（USB，`5038` 仅见模拟器 `emulator-5580`，keystore `C:\Users\23085\.android\adbkey`）覆盖安装至 `OPPO PLJ110`（序列号 `3B15AE023YL00000`，API 37），`install -r` 返回 `Success`（未自动启动）。未执行真机 `gfxinfo` 复测。
- **后续若真机仍掉帧的候选点**：`CourseEditorFixedHeader` 的 `nexioProgressiveBlur`（32-tap 径向模糊 + 去噪 shader）在开合非交互期随 `editorFormBackdrop` 尺寸每帧失效重绘；`showSourceCover` 的 `courseGlassOuterShadow` / `courseGlassInnerShadow` 在 `Outline.Generic` 形变期逐帧重算阴影遮罩；`CrossfadeBackdrop` 在日视图/新建卡片交接期使用无界 `saveLayerAlpha(null, ...)`。

## 2026-12-20 液态玻璃对齐 MeowDesign 默认档/凝光配色与 Dock 选中框层级修复

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送或开 PR。
- **玻璃配色与默认档对齐**：
  - `core/ui/chrome/HomeChromeTokens.kt`：`dockIndicatorTintAlpha` 浅色改为 `0.075f`（暗色 `0.36f`）；`popupTint`/`overlayTint`/`sheetTint` 中性色与透明权重对齐凝光 `CouiMaterialSurface`/`CouiDialogDefaults`（弹窗暗 `0xFF292929@0.70` / 亮 `0xFFF7F7F9@0.72`；菜单暗 `0xFF262628@0.56` / 亮 `0xFFF5F5F7@0.62`；表单/面板 `0xFF262628` / `0xFFF5F5F7@0.74`）。
  - `glass/ui/MorphDialogSurface.kt`、`com/kyant/backdrop/catalog/components/LiquidPanel.kt`：统一改用 `GlassMaterialTier.Control` 与 `GlassRimSpec.control`（MeowDesign 默认档）。
  - `glass/ui/CourseGlassCard.kt`：`LiquidCourseCardSurfaceDimAlpha` 设为 `0f`（去除旧 `0xFF626A6D` 灰蒙压暗），补齐 `GlassMaterialTier.Control`、`tint = Color.Transparent`、`darkOverride = !lightGlass`，并在有课程时复用 `bottomLitGlassTintBrush`（`topTintFloor = 0.20f`）。
  - `glass/ui/GlassSurfaces.kt`：胶囊/通用 `GlassSurface` 默认底色对齐凝光中性色（`0xFFF5F5F7` / `0xFF262628`），未显式指定时使用 `homeChromeGlassSurfaceAlpha`、`GlassMaterialTier.Control` 和 `GlassRimSpec.control`，并在 `liveOptics` 路径直接将 `tint` 交给 shader 而不再叠加二次 `drawRect`。
  - `feature/agent/DayAgentCard.kt`：今日助手卡切到 MeowDesign 默认档参数（`LiquidChrome.blur`/`lensHeight`/`lensAmount`、`GlassMaterialTier.Control`、`GlassRimSpec.control`、`0xFF1F1F21@0.45` / `0xFFF5F5F7@0.54`），`fluidCloudTop` 遮罩和底色仅在 `nativeMaterial` 分支绘制，避免液态玻璃路径双重压暗。
- **底部 Dock 选中框层级修复**（`com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt`）：
  - 静止落地期将选中胶囊绘制在基础 `Row` 的 `drawBehind`（图标/文字**下方**），基础未选中行通过 `ClipOp.Difference` 镂空胶囊区域，上方新增裁剪到同一胶囊的 `accentColor` 前景层（不叠加黑色遮罩），选中图标/文字保持清晰亮蓝不被压灰；仅在按压/拖动期间（`pressProgress > 0.001f`）启用折射透镜 `indicator` 且仅叠加 `0.03f` 按压微压暗。
  - 修复过程中模拟器实机截图捕获静止期 `accentColor` 图标缺失并立即补齐，两个独立 `Path` 避免裁剪路径别名复用。
- **验证与安装**：
  - 静态校验：`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check` 通过。
  - 定向单测：`testGithubDebugUnitTest` 5 类 34 项全部通过（`CourseGlassTintTest` 6/6、`DayAgentCardHandoffTest` 1/1、`GlassFrameworkTest` 21/21、`MaterialPolicyTest` 3/3、`MaterialRenderingTest` 3/3）。
  - 正式构建：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过，APK `9,902,892` 字节，SHA-256 `62F5B0309A584CB03DF7A6748FF151EED695C0A08119FD102028968470FC3023`。
  - 模拟器与真机安装：
    - `emulator-5580`（Android 16 / API 36，900×2000，ADB 5038）覆盖安装签名 Release 后目测确认暗色模式 + Liquid Glass（Quality）下的周视图 Dock、日视图（`Period 6` 胶囊与助手卡）、设置页顶部与滚动状态；选中蓝图标清晰不被压灰。
    - 按用户要求覆盖安装签名 Release 至真机 `OPPO PLJ110`（序列号 `3B15AE023YL00000`，Android 17 / API 37）：`5038` 与 `5037` 无真机，经枚举本机 `adb.exe` 进程定位到端口 `5539`（客户端与服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe` 37.0.1，keystore `C:\Users\23085\.android\adbkey`），`install -r` 返回 `Success`（未自动启动）。未在真机走查界面。

## 2026-12-20 液态玻璃对齐 MeowDesign、引导首屏胶囊恢复与英文选项精简

- 接续 `codex/sleepdown-stability`（`be4e7530` + 已有本地未提交改动），未暂存、提交、推送、开 PR 或安装。只读参考本机 `E:/cm-meowdesign-dev/platform/meowdesign`（`e8f17f4`），未修改该库。
- **液态玻璃参数与外观对齐 MeowDesign**：
  - `core/ui/chrome/HomeChromeTokens.kt`：在 `LiquidChrome` 集中补充 `overlay`/`sheet`/`frosted` 光学参数、底栏指示器透镜（`12.dp/17.dp`）及默认暗亮 tint alpha、菜单投影 `menuShadow`。
  - `glass/GlassOptics.kt`：新增 `1.2 / 255.0` 屏幕空间 dithering（消除 8-bit 色带），放宽圆形检测容差并在默认描边宽度下启用 `circle = true`。
  - `glass/SleepDownGlassSurface.kt` 及消费者（`GlassDropletSurface`、`LiquidPanel`、`LiquidButton`、`LiquidBottomTabs`、`LiquidSlider`、`LiquidToggle`、`GlassSurfaces`、`MorphDialogSurface`、`SleepDownDialog`、`HomeDockTabs`、`HomeSidebarTabs`、`HomeNavigationControls`、`HomeAddMenuPanel`、`PersonalizePanel`、`SettingsGroups`、`HomeChromeButtons`、`ToolbarButtons`、`HomeReturnDateButton`、`LiquidInputSurface`、`GlassMiuixPopup`、`ConfirmScheduleUi`、`AiEduImportProgressUi`）：新增并透传 `darkOverride` 让壁纸自适应表面按实际底色亮度选明暗着色器；修复 `LiquidBottomTabs` 双层 wash 与指示器双重光学混合（live dock shader 下跳过额外 `chromeFill`，指示器改 `GlassMaterialTier.None`、关色散、中性黑 resting tint）；对齐 `LiquidSegmentMaterial`、`LiquidSlider`/`LiquidToggle` 默认主题判定与 `LiquidPanel`/`MorphDialogSurface`/`SleepDownDialog` 容器光学参数；保留 54dp 底栏、40dp 搜索栏、42dp 工具按钮、Miuix 级联弹窗轮廓/触摸、`CourseGlassCard` 自定义与 `GlassMaterialSpec` 工厂兼容。
- **引导首屏按钮恢复胶囊**：`feature/onboarding/OnboardingOpeningStage.kt` 的 `WelcomeNextArrowButton` 恢复为 `CouiButtonDefaults.shape`、`156×74dp`、`28.dp` 箭头及胶囊阴影，保留 `R.string.onboarding_start` 本地化语义。
- **英文选项精简与缩写**：更新 `app/src/main/res/values-en/` 下 9 个文件（`options.xml`、`settings.xml`、`personalize.xml`、`home.xml`、`importing.xml`、`schedule_settings.xml`、`settings_detail.xml`、`onboarding.xml`、`experimental.xml`），缩短分段标签、下拉选项、开关标题与按钮中的过长英文文案（如 `Fluid Cloud + Live updates` → `Cloud + Live`、`Paste code`/`Import ICS`/`Upload file` → `Code`/`ICS`/`File`、`Do not disturb` → `DND`、`Standard notification` → `Standard`、`Show classes from other weeks` → `Other-week classes`、`Start week on Sunday` → `Week starts Sun`、`Terms and privacy` → `Terms & privacy` 等），并同步 `VersionWelcomeUiTest.kt:411` 的 `"Terms & privacy"` 断言。
- **验证**：
  - 静态校验：`py -3 -B scripts/check_localization.py`（2,487 项键名与占位符对齐）、`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`git diff --check`（退出码 0，仅 LF/CRLF 提示）。
  - 编译与单测：`:app:compileGithubReleaseKotlin` 通过；8 个定向测试类共 53 项全部通过（`GlassFrameworkTest` 21/21、`LiquidSliderInteractionTest` 8/8、`MaterialPolicyTest` 3/3、`MaterialRenderingTest` 3/3、`HomeMenuStateTest` 3/3、`LiquidSearchBarTest` 2/2、`LiquidToggleInteractionTest` 1/1；`VersionWelcomeUiTest` 首次 11/12，修复 `"Terms & privacy"` 断言后该用例重跑通过）。
  - 正式打包：`assembleGithubRelease`（`--no-parallel --max-workers=1 --no-daemon`，含完整 R8、资源压缩、`lintVitalGithubRelease`、默认金标 SharedViewKit 与签名）通过，APK 大小 `9,902,892` 字节，SHA-256 为 `2F24C7D55C698876196B05604A662A64C1186DEC2A53F63F5CBFA63C76EB7286`。
  - 未执行项：未安装至设备，未进行实机/模拟器交互视觉走查。

## 2026-12-20 页面多语言收尾与重构清理

- 接续 `codex/sleepdown-stability`（`be4e7530` + 本地未提交工作树）完成剩余页面多语言适配、重构遗留清理与正式包安装。未暂存、提交、推送、开 PR 或合并。
- **修复既有编译与格式问题**：补齐 `core/locale/CalendarLabels.kt` 的 `weekdayFullName`、`periodsLabel`、`parityLabel`、`termStatusLabel`、`termStatusDescription`；修复 `CourseManagementUi.kt`、`LandscapeCourseManagementPane.kt` 在非 Composable Lambda 中调用 `stringResource` 以及 `TodayAssistantWidgetRenderer.kt` 缺失 `context` 的编译错误；修复 `TodayCoursesWidgetRenderer.kt` / `TodayTomorrowWidgetRenderer.kt` 的 `"周周一"` 双重前缀、`AutoRefreshReviewUi.kt` 的 `%2$d` 格式转换异常及 `CourseManagementUi.kt` 英文芯片泄漏中文的问题，并移除废弃键（`auto_refresh_weekday`、`course_management_weekday_chip`、`widget_weekday`）。
- **页面多语言补齐**：新增并完善 `values/` 与 `values-en/` 下的 `personalize.xml`、`update.xml`、`experimental.xml`、`widget.xml`、`importing.xml`、`assistant.xml`、`home.xml`、`notifications.xml`、`ui_common.xml`、`settings_detail.xml`、`schedule_settings.xml`、`course_management.xml` 等资源（共 2,487 项字符串资源、2 项复数资源完全对齐，格式占位符 0 失配）。覆盖首页及共享弹层/控件、设置/关于/更新/反馈/WebDAV、小组件及其 XML 布局、通知/实时活动/自动勿扰/超级岛/课程组件安装器、导入/分享/自动刷新、以及 AI 助理/对话确认预览与前台服务通知。为 `ColorOsAboutSettingsScreen` 绑定 `R.string.app_product_name`，为 `LiquidSearchBar` 补齐搜索框 `contentDescription` 语义，并恢复 `applyCustomProviderNamePreview` 的本地化与单测默认兜底兼容。历史更新日志正文（`ChangelogSettingsScreen.kt`）保持原归档内容，仅本地化 UI 控件；兼容测试契约的纯函数保留可选 `Resources? = null` 中文兜底。
- **清理遗留**：删除未调用的旧组件绘制死代码（`drawTodayTomorrow`、`shortChineseWeekday`），清理仓库根目录的临时扫描脚本与输出文件（`.codex-cn-scan.txt`、`.codex-locale-check.py`、`.codex-settings-cn.txt`）。
- **测试更新**：同步依赖中文文案断言的 15 个 Robolectric UI 测试的 `zh-rCN` qualifier，并按既有 14:38 `app_product_name`（`SleepDown Schedule`）与引导圆按钮语义（`R.string.onboarding_start`）更新对应测试断言。
- **验证与安装**：
  - 静态检查：`py scripts/check_localization.py`（2,487 项匹配）、自定义 XML 占位符/引用审计（0 错误）、`py -3 -B scripts/check_architecture.py`（911 个生产文件，0 禁止依赖，0 循环边）、`py -3 -B -m unittest discover -s scripts/tests`（27/27 通过）、`git diff --check`（退出码 0）。
  - 模块与编译：`:app:compileGithubReleaseKotlin`、`:agent-runtime:test`、`:schedule-domain:test`、`:app:compileGithubDebugUnitTestKotlin`、`:app:compileGithubDebugAndroidTestKotlin` 均通过。
  - 应用单元测试（`:app:testGithubDebugUnitTest` 分批执行）：覆盖 `core.locale`、`FreeAiQuotaTest`、`widget`、`reminder`、`experimental`、`importing`、`schedule`、`agent`、`conversation`、`home`、`course`、`settings`、`feedback`、`backup`、`update`、`onboarding`、`app.*`、`core.ui`、`ui`、`glass`、`glow`、`HomeInteractionRegressionTest`、`ArchitectureReviewRegressionTest`，修正上述测试后全部通过。
  - 正式构建与安装：`assembleGithubRelease`（完整 R8、资源压缩、`lintVitalGithubRelease`、默认启用金标 SharedViewKit 与 Release 签名）通过，APK 大小 9,904,320 字节，SHA-256 为 `12F226B632227E2DAA8EA3BF148A4879DD04D77E95E8F446F387E28F81CCD9C1`。经用户确认后通过 SDK ADB（客户端与服务端均为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe` 37.0.1，端口 `5038`，USB 通道）覆盖安装至 `OPPO PLJ110`（序列号 `3B15AE023YL00000`，Android 17 / API 37），`install -r` 返回 `Success`（未自动启动）。本轮未在真机上执行交互式界面走查。

## 2026-12-20 液态玻璃控件和三点菜单

- 沿用 `codex/sleepdown-stability` 与已有未提交改动。用户要求以本机 MeowDesign 工作树为准，保留当前应用布局与凝光交互，同步高光、材质、搜索框等控件及玻璃模式下首页三点菜单的动画。参考 `E:/cm-meowdesign-dev/platform/meowdesign`（`e8f17f4`），未修改该库。
- `GlassOptics.kt` 在现有 Kyant RenderEffect 里处理折射、按亮度和周长计算的边缘光、内辉光和三档调色。复用本地 Kyant 的圆角读取，未加第二套采样框架。无实时着色器、低性能和贴图路径保留各自降级。设置级联弹窗保留 Miuix 的轮廓和触摸行为。
- `LiquidSearchBar` 统一设置、反馈、选校的玻璃搜索栏。保留宿主原占位和各自搜索状态，表面高 40dp。选校的动作随键盘升降，收起时保留筛选。输入框、教务地址和会话输入共用 `LiquidInputSurface`。搜索投影采用 Kyant 单层主阴影，未额外叠加 Flutter 的第二层光晕。
- `HomeMenuMotion.Liquid` 移植 MenuMorph 的关键帧和分段三次插值。使用开场有效运动的 650ms 与收回的 360ms，保留宿主 30dp 圆角和菜单位置，打开后继续使用同一玻璃表面。凝光沿用原轨迹。已清除无生产调用的旧三点贝塞尔、旧回弹、适配函数和旧水滴拼接着色器，对应测试替换为当前轨迹、文字交接和连续反向检查。
- 用户要求把模拟器调到前台。原模拟器以 `-no-window` 启动，借助 winget 校验的便携 scrcpy 在 `SleepDown-Android16` 窗口交互预览。SDK ADB 5038、`emulator-5580`、Android 16、user 10，仅覆盖 Debug。录屏检查周视图三点展开与收回，慢放后系统时长倍率已还原。最终着色器另用 Android HardwareRenderer 对明暗两套各四种材质做离屏绘制检查。未在手机上验证。
- 九组 72 项定向测试全部通过，含三点菜单命中、反向连续性、设置搜索清空后焦点与选校筛选保留。随后在模拟器上发现搜索栏投影被顶栏的背景模糊节点裁切，`SettingsGradientTopBar` 改为同级背景和内容。`assembleGithubDebug` 后在同一台模拟器上重新检查英语设置搜索、键盘、输入 `week`、清空、取消和三点菜单反复开合。截图中搜索框和列表位置未变，原阴影截断处连续渐隐，进程保持。已恢复周视图三点菜单展开预览。最终 `compileGithubReleaseKotlin`、`git diff --check` 和架构检查通过，911 个生产文件无禁止依赖和循环。未暂存、提交、推送或安装 Release。

## 2026-12-20 助手绘制循环、凝光残影与液态玻璃

- 在 `codex/sleepdown-stability`（`be4e7530`）原工作树上继续。用户要求参考本地 MeowDesign 的液态玻璃外观和交互，保留主布局，凝光加号拖动时整颗按钮应跟手。
- 模拟器的旧 Release 包 `com.xiaomanjun.sleepdownschedule` 与本地 Debug 包 `com.xiaomanjun.sleepdownschedule.debug` 共存。旧包进入非本周，按住加号上拉，可在蓝色按钮内看到固定弧线。回看 `877ae247` 后保留的融合层，“今”的投影仍在避让旧的静态圆形。`CouiDockBar` 通过 `HomeDockPlusAnchor` 提供实时表面，`HomeReturnDateButton` 只在绘制时读位移、缩放并按 `transformedBounds` 裁剪。分裂和合拢期间保留连接，停稳后不再生成连接桥，源按钮一直由原宿主绘制。没有透明假锚点。
- 只读对照 `E:/cm-meowdesign-dev/platform/meowdesign`（`e8f17f4` 及本机工作树）。`LiquidChrome` 统一光学参数（模糊 2.2、透镜 10/40、亮暗基色与工具栏投影），仍应用用户模糊倍率。该阶段保留 54dp 底栏与 44dp 搜索框（后续玻璃搜索表面见上节），调整选中项按压、滑块、开关、“今”按钮和菜单起始材质。`LiquidButton` 的玻璃、独立前景、普通交互复用同一个按压和拖动变换。没有新增渲染框架或 Flutter 依赖。补齐这些入口及助手部分英文和可访问性文案，未改用户配置与聊天数据。
- Android 16 模拟器，液态玻璃，日视图，ChatGPT 账号预设和本地测试历史，键盘弹出后展开工具记录。旧 Debug 连续两次出现原生崩溃。两次均有 `RenderThread` 的 SIGSEGV，512 帧重复 `RenderNode::prepareTreeImpl` 与 `SkiaDisplayList::prepareListAndChildren`。列表变成可下滚时，“回到最新”按钮读取的组合背景包含它自己。`DayAgentConversationDialog` 现在只录制卡片和对话，按钮与录制层同级，日视图和顶部助手共用。AI 导入页原本就将该按钮放在录制层外。未登录真实 ChatGPT 账号，未发起在线请求。
- `DayAgentHostWindowEffect` 在失焦退到后台时收起键盘并清除焦点，回前台重新应用窗口输入策略，离开会话后在恢复 decor fitting 后还原原始 `softInputMode`。这是独立的 IME 错位问题。
- 多课表底栏原来用两个固定偏移，紧凑组合总宽 312dp。在 300dp 窗口复现左右各裁掉 6dp。现在用居中 Row 约束三个按钮，先收间隔，空间再不足才由中间按钮收宽。按公式检查 220–1100dp，336dp 及以上保留原中心位置和间隔。缩短英文菜单和日卡提示，避免文字超出原有位置。
- 仅在模拟器上覆盖安装 Debug，SDK 的 `D:\Android studio\AndroidSDK\platform-tools\adb.exe` 客户端与服务端使用 5038，目标 `emulator-5580`、user 10，900×2000、480dpi。凝光加号两种幅度拖拽持帧与回弹均无原位弧线，液态玻璃的“Now”可以回到本周。助手原复现步骤通过，液态下追加 5 轮工具记录展开、滚动、回到最新，进程未变。退到后台再进入，草稿保留，重新唤起键盘后顶部位置稳定。凝光也已检查展开记录和回到最新。模拟器已恢复液态玻璃。未在手机安装或验证。

- 最终 Debug 在同一 300dp 窗口确认多课表底栏三个按钮完整显示，左右留白各 12dp。重新检查键盘打开、展开工具记录、回到最新和退出，系统没有新增崩溃。调试包使用本地测试会话，不代表已验证真实账号的在线链路。
- 单 worker 串行完成 `assembleGithubDebug`、20 类 120 项定向 `testGithubDebugUnitTest`（无失败或跳过）和 `assembleGithubRelease`。R8、lintVital、APK 签名验证、架构检查（908 文件）及 `git diff --check` 通过。设置截图使用中文环境，转场测试按原始曲线核对个性化路线的对称中点。先前全量测试因 Robolectric API 32 资源加载内存不足中断，本轮没有全量通过结论。最终 Release SHA-256 为 `A6CB49AB2CF6E0643319F7B3BD3818D599DADD842C9704C66259F4798B9A2D07`。未安装 Release，未暂存、提交或推送。

更新于 2026-12-20。接手先读[协作约定](../AGENTS.md)，核对 `git status -sb`、`git log -5 --oneline` 和 `git worktree list`。指南按[文档索引](README.md)查找。

## 目标和范围

- 本地分支 `codex/sleepdown-stability` 从用户指定的正式标签 `v2.0.5.2`（`78438e5d`）派生。当前工作为拆分实现、清理仓库、整理文档和交接。
- 按本会话要求保持 COUI 与液态玻璃的既有外观，尽量跟随上游。AI 工作过程展示按用户追加要求调整。着色器冷缓存、融球和预热优化暂缓，原引导预热保留。
- 本分支的实现只在本地提交，未推送、开 PR、合并、安装或发布。此前的分支清理授权不延伸到其他远端操作。
- 本轮用户要求复查并继续梳理代码，可按需要整理目录，明确要求保持视觉效果。沿同一未合并分支从 `f483e492` 续做。已 fetch 核对 `origin/main` 为 `52854b35`，没有并入其三个独有提交。
- 后续用户同意继续修复，尽量保留视觉效果，由用户做最终视觉验收。从 `84163b49` 续做首页退出、返回和横屏编辑交接。未要求安装或发布。
- 上轮要求优先大幅拆分视觉代码，每个阶段可回滚，尽量保持现有画面。沿当前分支从 `7d061bb0` 继续，用户保留最终视觉验收。本轮未授权推送、安装或发布。
- 用户反馈上轮重构后未发现视觉变化，要求继续拆分，并把目录整理到按功能容易查找。本轮从 `a91c2647` 继续，保留 Android 固定目录、组件身份与数据库结构。各阶段可按顺序回退，最终视觉验收仍由用户进行。

- 从 `3b367ac0` 继续。用户指定 COUI-Kit 凝光与液态玻璃平级，要求测完清掉临时产物。保留各阶段 Git 恢复点，视觉由用户最终验收。

## 2026-12-19 UI 细节与退役实现修复

- 用户在上一阶段排查后要求一次修复，确认无现行用途的重复实现直接删除，设置里不新增多课表入口。本轮同时采用了 Gemini 重绘的 10 项图标。分支仍为 `codex/sleepdown-stability`，基于 `be4e7530` 和工作树已有改动，未暂存、提交、推送或安装。
- [修复记录](reports/2026-12-19-ui-residue-repair.md)对应 A1–A5、U1–U4、S1–S5、R1–R20 和 Gemini 反馈。首页选择器统一承担多课表管理，助手导航打开同一选择器。旧 Activity、独立轮播和设置列表已删除。保留课表业务操作、确认与撤销、现役教务适配器、当前课程编辑转场、历史记录和备份兼容。
- 继续验收时优先看 Android 15 及以上关闭 AI 助理后的系统栏、快速连续翻卡和横屏小窗口、凝光与液态的图标切换、桌面小组件恢复默认。本轮未使用用户数据、真实 AI 服务或设备。
- `assembleGithubRelease` 成功，已核对签名、包内 Manifest 和新图标。最终的 `testGithubDebugUnitTest` 定向运行 61 个类共 462 项全部通过，架构检查覆盖 902 个生产文件，`git diff --check` 通过。已移除本轮临时扫描器和临时图。
- 用户反馈多课表管理底部按钮挤在一起。已将 `SchedulePickerOverlay` 的分享、课表设置和新建按钮恢复为清理前的布局，与 `v2.0.5.2` 的位置参数一致。保留翻页保护、分享目标和图标改动。462 项测试记录属于本次间距调整之前。
- 用户继续指出今日助手日视图卡片 Morph 的中间形态会在最后一帧闪烁，补充确认文字也必须一致。日卡现在在打开前录制一次前景层，弹层复用这份文字、倒计时逐字排版和进度条，仅按动画重绘玻璃外壳与同源圆角描边。收起前刷新倒计时，保证退场最后一帧和恢复后的日卡一致，并在移交前等待有限的一帧录制准备。DayAgentCountdownNumber 保留原卡字重、等宽数字和动画开关。
- 本轮最终串行执行 clean assembleGithubRelease 成功，Release Kotlin、R8、资源压缩、lintVital、签名和 APK 打包均通过。相关既有回归类 7 个共 31 项通过，失败、错误和跳过均为 0。未安装、未做实机逐帧验收，未提交或推送。

## 2026-12-19 UI 细节与退役业务排查（仅调查）

- 用户要求接续当前清理分支，只找问题。检查 `codex/sleepdown-stability` 的 `be4e7530` 加已有本地修改。[排查报告](reports/2026-12-19-ui-residue-audit.md)核对 Gemini 反馈，区分现役入口、未接入的旧实现和兼容边界，另附[未读取参数复查表](reports/2026-12-19-ui-residue-inventory.md)。
- 离线复现待确认串用、错配草稿覆盖历史、退役玻璃采样设置令备份编码失败、快速设置回写旧作息、删除活动课表后提醒恢复，以及选择器、菜单和组件背景问题。此处记录修复前状态。调查时首页轮播和助手可开的列表仍在使用，独立旧轮播有 Manifest 注册，未查到生产启动方。处理结果见上方修复交接。
- 架构检查覆盖 908 个文件，未报禁止依赖或循环。复用已有 githubDebug 产物运行 10 个临时实验，未重新构建、安装、访问真实 AI 服务或进行实机验收。只更新调查文档和交接，保留原工作树，未提交或推送。

## 2026-12-18 UI 收尾复核（`be4e7530` 后的本地工作树）

- [两处时序问题均已通过回归](reports/2026-12-18-ui-decoupling.md#两处时序问题已修复)。选择器准备预览、尚无选中 ID 时能拦截返回。修改 AI 地址后立即点击或等待重组再点击，模拟请求均使用新地址。UI 解耦的代码工作可收尾，下一步建议真机验收凝光和液态玻璃，不再扩大拆分。底层 P0 导入确认串用和 P1 快速设置保存风险仍未处理。
- 复核时 5 个生产文件改动和 2 个新增测试文件尚未提交。Release Kotlin 编译检查为 `UP-TO-DATE`，Debug 定向回归 28 类 161 项全部通过，含 4 项新增场景。架构检查 908 个文件无违规或循环，脚本自测 27 项通过。独立复核只更新报告和交接，未打包安装、实机验收或请求真实 AI 接口。

## 2026-12-18 UI 解耦复核（`be4e7530`）

- 当时的 UI 任务是[AI 连接测试和课表重命名返回](reports/2026-12-18-ui-decoupling.md#ui-收尾)。两项原始场景和后续时序问题的最新状态见上方收尾复核。
- Release Kotlin 编译检查为 `UP-TO-DATE`，Debug 定向测试 26 类 149 项、架构脚本测试 27 项均通过。独立离线实验在 Debug 和 Release 都复现了连接测试状态不一致及导入确认串用。重命名的返回差异为静态检查结果。复核仅更新文档，未改应用、打包安装、实机验收或访问真实 AI 服务。

## 2026-12-18 UI 过度耦合治理与底层问题调查（三批实施记录）

- 按[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md)在本地 `codex/sleepdown-stability` 分支基于 `c271f183` 完成三批共 8 个代码和测试提交（`af115dce` → `e8db20ce`），仅本地提交，未推送、开 PR、合并、打包安装或发布。
- **第一批（首页弹层、宿主与编辑会话）**（`af115dce`、`07695f66`）：`HomePopupScope`（32 → 24 字段）、`HomeMenuEditorsScope`（36 → 25 字段）和 `HomeModalScope` 改为 `@Stable data class`；移除 `HomePopupScope`、`HomeMenuEditorsScope`、`HomeQuickSettingsHost`、`HomeScheduleManager`、`HomeCourseEditors`、`HomeSidebarHost` 对 `ScheduleViewModel` 的直接依赖。两个作用域已移除 `HomeSchedulePicker`，`HomeScheduleManager` 仍使用该控制器；新增 `CourseEditorHostSession.kt` 统一 `courseEditorDialogRect`、`rememberCourseEditorFormData` 与 `CourseEditorHostSession`（新建/复制保存锁、退出确认桥接与跨会话旧回调隔离），并从 `CourseOverlapOverlay` 抽离 `OverlapHostedCourseEditor`（730 → 578 行）。
- **第二批（日周视图、多课表与个性化）**（`9cf2d65d`、`155a5bda`、`bb4e2fc7`）：将 `HomeScreen.kt` 与 `HomeHeaderWeather.kt` 上移至 `feature/home`，`feature.home.day` ↔ `feature.home.week` 双向跨包导入清零；清理 `WeekGridEditActions` / `WeekScheduleEditCallbacks` / `HomeScreen` 中无下游读取的 `onUpdateSingleWeekCourse`、`onResolveCourseConflict` 及 `WeekCourseLayout` 只写 `draggingCourseId`；`SchedulePickerOverlay` 分离 `SchedulePickerRenameSession`、`SchedulePickerPagingSession`、`SchedulePickerPagerSync`、`SchedulePickerActionDialogs`（608 → 514 行），`SchedulePickerState` 统一 `startDeleteReveal`/`clearDeleteReveal`；`QuickScheduleSettings` 两套外观共用同一 `openDetailedSettings` 决定；`PersonalizePanel` 从 `AppState` 收窄为 `ScheduleConfigEntity`，拆出 `PersonalizeColorEditorState`、`PersonalizeSliderTouchOwner` 与 5 个设置分组（785 → 126 行）。
- **第三批（今日助手、导入面板、AI 设置及其他页面）**（`b5f8dc80`、`0867b6f6`、`e8db20ce`）：`DayAgentConversationDialog` 从 `AppState` 收窄为 `ScheduleConfigEntity`，参数 23 → 18，独立 `DayAgentDialogComposerBoundsState` 与 `DayAgentDialogMotionAndFocusEffects`；`AiEduImportConversationPane` 拆出 `AiEduImportMessageList`（复用同一 `conversationContentBackdrop` producer）、`AiEduImportComposerDock`、`AiEduImportHostOverlays`（568 → 349 行）；`AiImportSettingsScreen` / `AiImportSettingsController` 分离已存服务商列表读取与自定义名称内存预览（输入名称 0 次 Store 读取），并为 `testConnection` 增加 `connectionTestToken` + `AiConnectionTestFingerprint` 校验，仍有遗漏，见上方复核；`WidgetCustomizationUi` 去重 `latestAppearance` 与默认外观本地更新并抽离 `WidgetPreviewCarousel`；`OnboardingImportContentPage` 修正 `CancellationException` 传播并拆分输入/预览段（575 → 391 行）；`PeriodSchemeEditorUi` 核对确认全部 4 个退出入口均已统一走 `requestExit()`，保持不变。
- **底层问题调查**：已完成 4 项暂存底层问题的调用路径、根因与建议整理并更新至[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md#底层问题阶段性调查本阶段不改底层保留风险等级)。后续进入底层阶段时，按风险顺序处理 P0（AI 导入待确认身份）、P1（快速设置失败恢复与字段级保存）及 `ConfirmScheduleUi` 双流聚合订阅。
- 原实施记录中 7 个生产提交各通过 `:app:compileGithubReleaseKotlin`，3 批定向单元测试共覆盖 23 个不同测试类。架构检查及最新独立验证见上方复核。

## 2026-12-18 当前优先级调整

- 用户要求先记录问题并准备简短提示词，下一阶段优先清理 UI 过度耦合。按[UI 解耦清单与底层问题记录](reports/2026-12-18-ui-decoupling.md)推进，先首页弹层和课程编辑，再日周视图、多课表与个性化，最后核对其他页面。此顺序取代下方复核时的实施建议。
- 复杂底层问题先了解调用路径、证据和验证办法。AI 确认串用已复现，快速设置保存风险仍需验证，均未修复。当前仍在 `c271f183`，本次只整理文档与交接，未改应用代码。

## 2026-12-18 Neon 重构后复核与计划

- 用户要求评估现状与下一步。仍在本地 `codex/sleepdown-stability` 的 `c271f183`。详见[重构复核、复现用例与实施顺序](reports/2026-12-18-post-neon-review.md)。本次只更新文档，未开始实施或进行远端操作。
- 以 Git 快照和 Kotlin PSI 复算，10 个入口 6,772 → 4,177 行，≥500 行外层函数 18 → 13。下方历史记录的首页根函数起点有误，同口径为 819 → 817 行。三组弹层各有 32、36、21 个字段，前两组仍持有 `ScheduleViewModel`。最后一次编译修复跨五条链路，未逐个验证中间提交的独立回退。
- 建议先修 AI 导入的待确认请求身份。新旧状态机均复现默认空 ID 下 A 的迟到确认触发 B 回调，未发送真实文件。随后验证快速设置保存失败、目标失效和并发改动作息，再收窄首页编辑与弹层依赖。后续修复仍待用户安排。
- 架构检查 907 个生产文件、27 项检查器自测通过。Release Kotlin 和两个 JVM 测试任务离线核对成功（`UP-TO-DATE`）。重新运行应用定向测试 14 类 97 项全过，独立复现实验另计。未打包安装或实机测试。

## 2026-12-17 五条热点链路二次拆解与耦合治理（按评估报告落地）

- 基于 `5b3d6f95` 与 [重构评估与建议](reports/2026-12-17-refactor-assessment.md)，在本地 `codex/sleepdown-stability` 分支完成 7 个独立可回滚提交（`0a91d211` → `c271f183`），未推送、开 PR、合并、打包安装或发布。
- **链路 1（首页根与弹层边界）**（`0a91d211`）：将 `HomeReadability.kt`、`HomeTextContrast.kt`、`WeekCourseBell.kt` → `HomeDayTimeline.kt` 上移至 `feature.home`，消除 `feature/home/week` → `feature/home/day` 跨包引用（降至 0）；从 `CourseScheduleAppUi` 拆出 `HomeCourseDeletion.kt` 与 `HomeExternalEffects.kt`（1,025 → 817 行）；`HomeModalOrchestrator.kt` 改用按需窄 Scope（`HomePopupScope`、`HomeMenuEditorsScope`、`HomeModalScope`），`HomeCourseEditConfirmation` 改接提交回调。
- **链路 2（AI 导入状态机、手动导入与教务浏览器）**（`46aeb561`、`34c3fcfa`）：`AiImportSessionMachine` 的 24 处手工 `syncAggregateStateLocked()` 收拢为单一 `withLockedState` `try/finally`；抽离 `core/ui/interaction/WindowPixelCopy.kt` 与 `EduPageDomHelpersJs` 消除两处整段重复；拆出 `AiEduImportProgressActions.kt`（710 → 568 行）、`AiManualImportController.kt`（683 → 329 行）与 `EduBrowserWebViewSetup.kt`（764 → 485 行，移除 325 行内联 `configureEduWebView`）。
- **链路 3（今日助手弹层）**（`1ddae065`）：抽离 `DayAgentDialogPresentationState.kt`（几何形态、下拉展开手势、开关 Morph、`DayAgentDialogLifecycleBridge`、`DayAgentTopChromeOverlay`），`DayAgentConversationDialog` 从 843 行降至 609 行。
- **链路 4（周视图透传收敛与手势/渲染分层）**（`01a53b5b`）：新增 `WeekGridInteractionContracts.kt`、`WeekCourseBlockGestures.kt`、`WeekCourseBlockVisuals.kt`、`WeekScheduleChromeAndEffects.kt`；`SinglePillWeekScheduleScreen`（669 行 / 26 参 → 375 行 / 11 参）、`WeekCourseColumnsLayer`（38 参 → 15 参）、`WeekDayColumn`（46 参 → 9 参）、`WeekCourseBlock`（681 行 / 43 参 → 388 行 / 14 参）。
- **链路 5（设置双宿主分发统一与 AI 设置控制器）**（`8af2c2c0`、`c271f183`）：新增 `SettingsPageDispatcher.kt` 统一 `SettingsDetailActivityHost`（`onCreate` 454 → 28 行）与 `SettingsScreen`（删除 27 参重复 `SettingsPageContent`）的 24 页分发，保留 4 个切片页按需订阅及调休/反馈/特殊课/课表编辑宿主差异；新增 `AiImportSettingsController.kt` 承接全部存储与带草稿身份保护的异步请求，`AiImportSettingsSection` 从 721 行 / 20 处直接 Store 调用降至 189 行 / 0 处。
- **验证**：`scripts/check_architecture.py` 通过（907 个生产文件，0 违规依赖，0 循环边），27 项检查器自测通过；`:agent-runtime:test`、`:schedule-domain:test`、`:app:compileGithubReleaseKotlin` 通过；`:app:testGithubDebugUnitTest` 分 4 批运行全部 23 个指定测试套件（Home 6 套件、AI/教务 4 套件、今日助手/周视图 6 套件、设置/性能 7 套件）全部通过。未构建/安装 Release APK，未做真机实测与真实教务登录验证。

## 2026-12-17 重构盘点（仅统计）

- 用户要求先评估和统计。以本地 `codex/sleepdown-stability` 的 `5b3d6f95` 为快照，见[重构评估与建议](reports/2026-12-17-refactor-assessment.md)和[91 个文件复查表](reports/2026-12-17-refactor-inventory.md)。相对正式版，千行文件从 25 个降至 2 个，至少 500 行的外层函数从 19 个降至 18 个。首批建议按首页、AI 导入与教务、今日助手、周视图、设置处理 10 个入口。
- 架构检查覆盖 894 个生产文件，违规依赖及循环边均为 0，检查器 27 项自测通过。本轮只更新统计与交接文档，未开始拆分、构建、安装或推送。后续建议不代表新增实施授权。

## 2026-12-17 架构重构（状态可靠性、AI 导入状态机、切片接入与 `:schedule-domain` 拆分）

- 从 `103280d3` 续做，在本地 `codex/sleepdown-stability` 分支完成首轮重构（`6800af62` → `6efa1b72`）、审查修复收口（`ac1b1ca5` → `e7e82e46`）与后续四阶段落地（`20c0ac3f` → `32060d68`），未推送、开 PR、打包安装或发布。
- **P0 设置保存可靠性与并发冲突**（`6800af62`、`ac1b1ca5`、`20c0ac3f`）：新增字段级 `model/GlobalSettingsPatch.kt` 与 `ScheduleSettingsTransactions.saveGlobalSettingsPatch`，`GlobalSettingsSaveCoordinator` 改为 `EnumMap` 逐字段代际追踪与基线差异合并，解决失败重试覆盖同行新改（含今日助手提交）以及 `saveGlobalSettingsAndFlush` 并发通知重放旧外观补丁两项问题；`AgentSettingPlanExecutor` 提交与撤销均调用 `clearOverriddenFields`；`PersonalizationSaveCoordinator` 提升至 `CourseScheduleApp` 进程级（`PersonalizationSaveOwner`）并接入前后台 `flushPending()`；清理全部无调用的旧包装入口（`CourseScheduleApp.enqueue*`、`ScheduleViewModel.themeConfig` / `saveGlobalSettingsAndFinish`、`ScheduleRepository`/`ScheduleSettingsTransactions.saveGlobalSettingsPatches`）；修复 `SettingsSaveCoordinatorsTest` 竞态断言。
- **P0 AI 导入统一状态机与异常隔离**（`8761f6d4`、`24e7d500`、`96952039`）：新增可独立实例化的 `AiImportSessionMachine` 与聚合 `AiImportSessionState`，`AiEduImportProgressUi` 直接订阅 `sessionState` 与原子 `confirmWithPrompt`；新增 `beginConfirmation` 与 `applyRecall`；`update()` 在活跃任务期拦截 `awaitingConfirmation || taskId.isBlank()` 快照以防重放劫持，同时保留具名任务切换；`pauseTask` / `requestClarification` / `failTask` / `failCompletedHistorySave` 先提交状态再执行外部回调，`AiImportWorkflow` 隔离通知服务异常；纳入永久回归测试 `ArchitectureReviewRegressionTest` 并接入 `.github/workflows/pr-checks.yml`。
- **P1 ViewModel、课表生命周期与设置切片接入**（`48c13693`、`e9057024`、`8b45520a`、`20c0ac3f`、`4059afc4`）：从 `ScheduleViewModel` 拆出 `CourseMutationActions`、`AgentScheduleActions`、`ScheduleImportActions`、`LiveUpdatePreviewActions`，通过 `AgentScheduleProfileOps` 让普通课表与 AI 课表复用同一份创建/切换/删除、壁纸清理与刷新链路；`MainActivity` 订阅 `AppThemeSlice`、`ScheduleAppUi` 通过 `homeNeedsAllSchedulesSubscription` 按需订阅 `allSchedulesState`；`GeneralSettingsScreen`、`VisualEffectsSettingsScreen`、`GlowMaterialsSettingsScreen`、`AutoUpdateSettingsScreen` 及 `SettingsDetailActivityHost` / `SettingsScreen` 接入 `GeneralSettingsSlice`、`VisualEffectsSettingsSlice`、`AutoUpdateSettingsSlice` 与 `AppThemeSlice`（独立详情宿主在该 4 页不再订阅完整 `viewModel.state`）；移除全部 7 处 `CourseScheduleApp` 具体类强转。
- **P2 编排参数收拢、运行时回归与纯 JVM `:schedule-domain` 拆分**（`fd951ee7`、`8b45520a`、`5863d014`、`32060d68`）：抽离首页与今日助手编排器并以参数对象收拢签名（44/37/21 → 11/8/5）；新增 `RuntimeOverheadRegressionTest` 验证 4 类配置切片在无关状态变更下 **0 重组**、首页常规浏览时 `allSchedulesState` **0 上游订阅**、以及 50 轮设置保存器并发重试零竞态；新建纯 Kotlin JVM 模块 `:schedule-domain`（含 `WeekParity`、`ScheduleTermState`、`CoursePeriodTime`、`ScheduleTimeFormat`、`ScheduleLabels`、`CourseLessonPlan`、`CourseClockRules`、`ScheduleDateRules` 及纯 JVM 单测 `ScheduleDomainRulesTest`），已接入 `settings.gradle.kts`、`app/build.gradle.kts`、`scripts/check_architecture.py`、`.github/scripts/pr_scope.py` 与 `.github/workflows/pr-checks.yml`。
- **验证**：`scripts/check_architecture.py` 通过（894 个生产 Kotlin/Java 文件，覆盖 `:app`、`:agent-runtime`、`:schedule-domain`，0 违规依赖，0 循环边），检查器 27 项自测通过；`:schedule-domain:test`（4/4）与 `:agent-runtime:test`（10/10）通过；`:app:compileGithubReleaseKotlin` 通过；`:app:testGithubDebugUnitTest` 分两批运行共 78 类 543 项（Batch A：25 类 233 项含 `RuntimeOverheadRegressionTest`、`ArchitectureReviewRegressionTest`、`model.*`、`domain.schedule.*`；Batch B：53 类 310 项含 `feature.schedule.*`、`feature.settings.*`、`feature.agent.*`、`AiImportSessionMachineTest`）全部通过，0 失败 0 跳过。未构建/安装 Release APK，未做真机帧率/耗时对照。

## 2026-12-17 课表核对、Dock 和应用架构

- 从 `beb7b5c3` 续做。用户要求一起梳理架构，核对页只修合并、保留时间滚动，并将课程和学期差异默认全选。追加修复加号和“今天”融球结束时的阴影闪动。结果见[回归报告](reports/2026-12-17-review-flow.md)。
- 独立 `:agent-runtime` 负责回合与消息队列。应用层复用流式解码，导入进度和历史兼容旧格式。课表刷新队列归应用，首页编辑联动、周视图交接、服务商草稿与教务窗口各自管理状态。凝光加号和回到日期共用投影淡入处理，日期按钮稳定时保留同一绘制层。
- 最终应用 1,307 项和 JVM 10 项测试通过，9 张同名截图与起点一致。设备测试和基准源码编译通过，架构检查、26 项检查器自测、两组拾光脚本及签名 Release 构建通过。APK 记录 `c93303c3`，版本 2.0.5.2（43），依赖已对齐原协程版本。恢复点在 `refs/sleepdown-recovery/review-flow/` 下。
- 之前的视觉版本已由用户验收。本轮 Dock 尾帧和真机性能尚未实测，需在凝光手机底栏观察设置返回课表、偏离今天／本周后按钮出现与反向收合。未安装、启动、推送、开 PR 或发布。

## 2026-12-16 AI 会话与教务导入

- 用户已验收上一轮视觉。接续 `6c810278`，本轮追加要求让 AI 显示思考、工具调用、中途报告和生成结果。实现与验收见[AI 对话进度和教务导入重构](reports/2026-12-16-conversation.md)。仅本地工作，未推送、开 PR、安装或发布。
- 应用实现至 `141a87a9`。今日助手和导入以实际事件更新，保留已执行的工具和公开说明。普通短答不补造过程。调整 AI 设置模型选择，延迟组装流式预览。教务适配在 IO 线程匹配，回到当前窗口后复核页面。今日助手分离布局、键盘、材质和图片选择。
- Robolectric 设置页预热后切换无关的加载标记 20 次，模型列表计算从 60 次降至 0 次。最终定向回归 125 类、733 项全部通过，6 张同场景截图与起点一致。已编译设备测试源码，两组拾光脚本、架构检查及检查器 25 项自测通过。
- 签名 GitHub Release `2.0.5.2`（43）构建通过，包内记录 `69d3e24e`。证书、资源与原生库对照一致。用户本轮未授权覆盖安装或启动手机应用，未实测真机帧时间、真实模型或学校登录。实际模型可能不提供公开报告。
- 本轮恢复点位于 `refs/sleepdown-recovery/conversation/`，从 `15-handoff` 到 `00-start` 用临时索引逐阶段反向核对。保留签名 APK 和恢复点，清理本轮对照与测试临时产物。

## 2026-12-16 引导、导入与课表性能复核

- 接续 `5e82607d`。用户同意推进下一轮界面重构，并希望了解性能变化。本轮按原有本地范围工作，保留其他任务记录与前轮恢复点，未推送、开 PR、安装或发布。验收入口见[引导、导入和课表界面重构](reports/2026-12-16-ui-perf.md)。
- 应用实现至 `b9bf6166`。引导按页面和插画分开，教务窗口按实例释放，手动口令读取索引和脚本移到 IO 线程。今日助手分开消息与操作执行。课程详情、周视图和周组件减少重复分组，移除恒空附加行与无调用的整图渲染器。
- Robolectric 同场景下，风格预览两个选项预热后 60 帧内的外层重组从 120 次降至 0 次，七天十二节滚动组件的冲突分组从 84 次降至 7 次。临时计数代码已移除。37 张截图与起点逐张一致。未测真机帧时间和耗电，真实学校登录、厂商桌面和手势由用户最终验收。
- 设备测试源码编译通过，定向回归 177 类 1,247 项全部通过。两组拾光脚本、架构边界和检查器 25 项自测通过。签名 GitHub Release `2.0.5.2`（43）构建通过，与起点的证书、Manifest、资源表、资源文件和原生库一致。
- 本轮阶段在 `refs/sleepdown-recovery/ui-perf/`，从 `22-handoff` 到 `00-start` 用临时索引逐步反向验证。保留签名 APK 与 Git 恢复点，清理本轮测试和对照临时产物。

## 2026-12-16 本地重构

- 用户要求继续完成各阶段，重要步骤可回滚，视觉观感尽量不变，明确忽略线上其他人的 PR。沿当前分支从 `3bac747d` 继续，未并入他人改动。保留上面的其他活动任务，不推送或安装。
- 本轮恢复点在 `refs/sleepdown-recovery/refactor/`。`00-start` 仅记录本轮起点，`01-docs` 收录上次遗留的导航说明。后续按 `git for-each-ref --format='%(refname:short) %(objectname:short)' refs/sleepdown-recovery/refactor` 核对阶段顺序。
- 提醒和桌面组件已经分别统一计划与渲染入口。数据写入按事务所有者拆分，备份分离 ZIP 和内容校验。已用内存库复现并保护错表设置合并、助手提交及撤销，保留明确指定课表的保存入口。提醒与组件相关 157 项、仓库及备份相关 273 项通过，批次独立统计。
- AI 模型、文件、传输、账号、配置和选择器放在 `feature/ai`。助手和导入通过 `feature/draftrevision` 连接，Android 登录服务保留原组件名。共享层迁移后 Release 编译、设备测试源码编译及 104 类 642 项定向测试通过。架构脚本新增双向边界与包内循环检查。
- 接续到应用提交 `569af500`，检查配置提交 `b0244978`。日周课表和周组件共用课程投影，拖动与缩放使用相同的预览和保存计算。修复跨周合并丢失源周、ColorOS 分段 ID 与漏计、AI 补充输入重复处理、历史回读和其他会话被重写的问题。详见[本轮记录](reports/2026-12-16-refactor.md)。
- 最终定向回归 185 类 1,348 项通过，无跳过。设备测试源码编译通过。834 个生产文件通过架构检查，检查器 25 项自测通过。26 张自动化截图与本轮基线完全一致。未连接真实 AI 服务和厂商接口，用户保留真机视觉与手势验收。
- 签名 GitHub Release 构建通过，保留标准输出 APK，版本仍为 `2.0.5.2`（43）。与起点包的签名证书、Manifest、资源表、资源文件及原生库一致。已核对 `28-handoff` 至 `00-start` 的逐阶段逆序回退，清理本轮临时测试产物，未安装、推送或发布。

## 已完成

| 范围 | 代码与验收入口 |
| --- | --- |
| 恢复与教务提交、课程编辑、备份和组件 | [稳定性记录](reports/2026-12-15-stability.md)。本分支 Room 50 → 51 只增加本地提交凭据，备份格式仍为 V1。 |
| 包边界与两套外观 | [架构记录](reports/2026-12-15-architecture.md)。应用组件在 `ui`，基础协议在 `core/ui`，凝光和液态玻璃分别在 `glow` 和 `glass`，共用 `backdrop`。历史循环依赖豁免已移除。 |
| 课程、首页导入、助理和 AI 导入 | `b207606c`、`76cf5bac`、`ac2baabf`。助理共用 `AgentDecisionLoop`，导入使用 `AiImportLoop`，对话工作记录归 `feature/conversation`。见[回合与验收](reports/2026-12-15-agent-loop.md)。 |
| 课表管理与作息 | `04d0b82f` 拆出查询、配置映射与作息事务。`ee0311b4` 分离首页切表、预览和快速设置，统一短口令、JSON 和 ICS 分享，移除课表名调试日志。`595e6a74` 校准设置与补课测试。见[项目结构](architecture/PROJECT_STRUCTURE.md)。 |
| 导入与目录复查 | `ed489bcd` 统一第三方目录、归档图标原稿。`bf96d9b6` 分离导入事务，移除无人调用的旧覆盖入口。`211f57be` 整理教务 WebView，`40b28ede` 分离两种流式协议和结果解析。`218e5a0b` 修复核对写入，`958e1d94` 修复设备测试编译并补 CI。详见[可维护性复查](reports/2026-12-15-maintainability.md)。 |
| 首页退出与返回 | `a701b161` 统一设置退出决定，`00627b86` 修正更新备用下载入口，`7eb1f891` 分离导航与次级页面装配，`d2e39a1b` 隔离外部日历读取与请求清理，`35f9b090` 修复横屏课程草稿残留和隐藏导入历史拦截返回。见[复现与验收](reports/2026-12-15-maintainability.md#首页退出与返回)。 |

## 凝光与液态玻璃

- [按功能找代码](../README.md#按功能找代码)和[凝光与公共材质](architecture/GLOW_FRAMEWORK.md)说明新目录。`app/ui/ProvideVisualEffects.kt` 负责模式选择和装配，`platform/coloros` 只留点击状态栏回顶。凝光支持 Android 14 及以上设备，不限品牌，沿用 `coloros_glow` 和 `coloros_course_material`。旧系统临时显示液态玻璃。界面原有文案和系统组件名称保留。
- 本地恢复引用前缀为 `refs/sleepdown-recovery/parallel-effects/`。起点 `00-start`（`3b367ac0`），后续依次是共享采样 `0c1ea76e`、平级视效 `b6e580a7`、旧实现清理 `f597e0a5`、胶囊 Baseline Profile `6e9a49b4`、按需导出截图 `1c40da3b`、测试隔离与引导页验证 `54b8b4ac` 和文档 `07-handoff`。回退时从最新阶段逐个逆序撤销到目标，在独立分支核对目标树，保留之后的用户改动。
- 三个生产代码阶段通过 Release Kotlin 编译。架构检查覆盖 794 个生产文件，违规依赖和循环引用均为 0。检查器自测 23 项通过。首次定向测试有 6 项失败，经核对引导页按钮语义、单次揭示、手动时钟和液态档位的独立前置条件，仅修正测试。重跑 `:app:testGithubDebugUnitTest` 38 类 153 项全过，零跳过。
- 设置首页两种模式、通用外观、课程表单、星期选择、调色盘和壁纸取色共 7 张 Robolectric 截图与上轮逐字节相同。`:app:assembleGithubRelease` 与签名校验通过。标准输出为 2.0.5.2（43），证书、Manifest、资源表、190 个 `res/` 和 4 个 `lib/` 条目与对照包一致。未安装、未实机逐帧比对、未推送或发布。用户可重点复验壁纸下课卡、顶栏与 Dock、菜单和弹窗开合，以及切换视效时的页面状态。
- 测试截图默认只在内存处理。已清理本轮临时产物和此前的对照包。本轮补下的 Robolectric API 31 和 32 依赖也已清理，下次运行对应测试时可能需要重新下载。

## 首页状态与目录整理

- [按功能找代码](../README.md#按功能找代码)提供首页、功能、数据和测试的中文链接。[七类首页目录](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)同步测试包和 PR 选择器，架构检查开始覆盖首页子目录间的循环引用。首页入口从 1,927 行减到 1,508 行。
- 应用源码截止 `6c056ce2`。五阶段 Kotlin 编译通过，架构检查 794 个文件，违规依赖和循环边均为 0。检查器自测 21 项、定向测试 54 类 361 项通过。Robolectric 依赖下载停滞后，使用已核验的本机 Maven 缓存重跑成功。签名 Release 构建通过，标准输出 APK 的证书、Manifest、资源表和全部 `res/` 条目与上轮一致。
- 临时对照包已清理。本地恢复引用为 `refs/sleepdown-recovery/home-state/`。各阶段、逆序回退方法和真机复验要点见[首页状态与目录整理](reports/2026-12-15-home-state.md)。本轮未安装、推送或发布。

## 上轮首页视觉拆分与验收

- 应用代码分八个阶段提交至 `2269e02b`，`9dad73a4` 将三个新增测试类纳入 PR 检查。首页根入口从 3,653 行减至 1,927 行。图层和窗口交接装配归 `app/ui/home/`，见[项目结构](architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)。
- 每阶段 Release Kotlin 编译通过。最终架构检查 787 个生产文件，违规依赖和循环边均为 0。定向测试 50 类 334 项通过，无跳过。签名包与旧包的证书、Manifest、资源表和全部 `res/` 条目一致。尚未实机逐帧对比两套外观。
- 本地恢复引用为 `refs/sleepdown-recovery/architecture/`。已在临时索引逆序核对每个应用代码阶段的完整树。各提交、回退办法、对照 APK、校验值和重点验收场景见[首页视觉拆分记录](reports/2026-12-15-home-visuals.md)。当时的标准输出 APK 对应 `9dad73a4`，临时对照包已清理。

## 上轮验收与待办

- `35f9b090` 架构检查覆盖 766 个生产文件，违规依赖、循环边均为 0，检查器自测 20 项通过。定向 `:app:testGithubDebugUnitTest` 共 21 类 174 项通过，无跳过。含 5 个新增测试类，已加到 PR 检查。此前 `958e1d94` 的 46 类 474 项定向测试、设备测试源码编译和签名 Release 均通过。两批有重叠。
- `35f9b090` 的 `:app:assembleGithubRelease` 成功，标准输出 `app/build/outputs/apk/github/release/app-github-release.apk` 已通过签名验证。版本 2.0.5.2（43），未安装、未发布。文件校验值见[可维护性复查](reports/2026-12-15-maintainability.md#本地验证)。
- 对照 `84163b49`，资源、Manifest、Room schema、凝光、玻璃和转场实现未改。保留原有首页次级页面转场、跳周、课表选择和导入揭示时序。横屏课程管理退场后释放编辑器，重进时重建。用户实机优先核对两套外观的设置保存与取消、课程管理重进、导入历史返回和外部日历分享，留意转场中断、闪动和重进首帧。
- 此前待实机核对的多课表快速切换、取消与应用、新建、删除、快速设置返回及三种分享仍保留。尚未逐帧对比真机双外观、验证真机升级或连接真实 AI 服务、教务与网盘。

## 本机恢复信息

- 当前工作树和相邻 `CourseSchedule-shortcode-pr`（`3478522e`，稀疏检出）仍登记。相邻私有配置、旧 Python 缓存和已有 stash 均保留。此次仅清理本工作树下经核对为空的 `null/` 和 `PowerShell 7.6.10/` 两棵 JADX 目录，未动本地 Miuix 仓库、私有后端与任务外素材。
- 清理前的 26 个本地分支见 `refs/sleepdown-recovery/local/<原名>`。远端引用备份见 `refs/sleepdown-recovery/{origin,gitee}/<原名>`。旧引导页未提交内容见 `refs/sleepdown-recovery/first-launch-uncommitted`（`0256e53c`）。此前 GitHub 清理了 `codex/coui-settings-migration`、`codex/morph-render-budget-design`，Gitee 清理了后者。保留发布标签、开放 PR 与归档分支。
- 本轮移除 184 份过时记录，保留 41 份独立发布说明。旧交接和已删报告可用 `git show f8063995:docs/AI_HANDOFF.md` 或相应路径查阅。旧记录仅供追溯，接续时直接更新本页当前状态。
