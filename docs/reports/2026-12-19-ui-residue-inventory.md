# Compose 参数复查表

2026-12-19 · `codex/sleepdown-stability` · `be4e7530` 加审计时已有的本地修改。对应[UI 细节、业务耦合与退役代码排查](2026-12-19-ui-residue-audit.md)。表内 R 编号与[退场与耦合清单](2026-12-19-ui-residue-audit.md#residue)一致。

## 范围与读法

- 用 Kotlin 2.4.0 的 PSI 解析 `app`、`agent-runtime`、`schedule-domain` 生产源集中路径含 `xiaomanjun` 的 906 个 Kotlin 文件，排除 test、androidTest、testFixtures。统计有函数体、显式使用 `@Composable` 的具名函数，共 837 个、4,980 个参数。
- 逐函数收集函数体及嵌套表达式的 `KtNameReferenceExpression` 名称，排除参数名出现在其他参数默认表达式中的情况。初筛 49 个函数、82 个参数。[HomeMaterialControls](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/HomeMaterialControls.kt#L24) 的 4 个接口方法按约定默认返回 `false`，把布局和输入留给调用方，单独剔除其 30 个参数。
- 余下 **45 个函数，52 个参数**。命中表示在该实现中没有读到参数名。局部同名可造成漏报，默认值按文本排除也可能漏报。未做符号解析、编译后消除检查或运行时覆盖率统计。空项表示尚无单独的用户可见故障证据。
- 接口重写、公共签名、兼容入口和弹层材质迁移都可能保留这些形参。即使某个参数未读，也不能据此认定调用方的计算、整个函数或所在文件可以删除。

## 首页装配及底层视效

6 个函数，6 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [AppTopBar L76](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L76) | `AppTopBar` | `onHomeModeChange` | R2 |
| [ScheduleAppUi L207](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L207) | `CourseScheduleAppUi` | `prepareWelcomeReveal` | R7 |
| [Performance L356](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/Performance.kt#L356) | `TopBarEntranceContainer` | `phase` | R7 |
| [Performance L365](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/Performance.kt#L365) | `ContentEntranceContainer` | `phase` | R7 |
| [Performance L374](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/Performance.kt#L374) | `DockEntranceContainer` | `phase` | R7 |
| [GlowAccents L40](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/material/GlowAccents.kt#L40) | `rememberWallpaperThemeAccent` | `dark` |  |

## 助手、会话及备份

4 个函数，4 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [DayAgentCard L103](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentCard.kt#L103) | `TodayAgentCard` | `textColor` |  |
| [TodayAgentHost L25](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/TodayAgentHost.kt#L25) | `TodayAgentHost` | `showEnablePrompt` | R7 |
| [WebDavRestorePrompt L13](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/webdav/WebDavRestorePrompt.kt#L13) | `WebDavRestorePrompt` | `backdrop` |  |
| [DayAgentComposer L80](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/conversation/DayAgentComposer.kt#L80) | `AgentOperationLiquidButton` | `config` |  |

## 课程卡片与编辑

6 个函数，7 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [AdjustedCourseActions L49](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/card/AdjustedCourseActions.kt#L49) | `CourseAdjustmentBadge` | `backdrop` |  |
| [WeekCourseCardText L165](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/card/WeekCourseCardText.kt#L165) | `WeekCardTextBody` | `centerReserve` |  |
| [CourseColorPicker L47](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseColorPicker.kt#L47) | `CourseColorPicker` | `renderInRootScaffold` |  |
| [CourseEditorForm L60](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorForm.kt#L60) | `CourseEditorFormPage` | `timetableCatalog` |  |
| [CourseEditorPickers L325](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorPickers.kt#L325) | `CourseEditorPickerValue` | `backdrop`、`config` |  |
| [CourseLessonClockPicker L45](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseLessonClockPicker.kt#L45) | `CourseLessonClockPicker` | `renderInRootScaffold` |  |

## 日周视图及首页弹层

9 个函数，11 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [CourseEditConfirmationDialogs L50](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/CourseEditConfirmationDialogs.kt#L50) | `CourseConflictRetentionDialog` | `backdrop` | R12 |
| [CourseEditConfirmationDialogs L75](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/CourseEditConfirmationDialogs.kt#L75) | `ApplyCourseDeleteDialog` | `backdrop` |  |
| [HomeWallpaper L52](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/HomeWallpaper.kt#L52) | `HomeWallpaper` | `phase` |  |
| [HomeJumpWeekDialog L31](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeJumpWeekDialog.kt#L31) | `HomeJumpWeekDialog` | `backdrop` |  |
| [HomeNavigationControls L174](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeNavigationControls.kt#L174) | `DockBackdropContinuityPatch` | `config` |  |
| [CourseBoundsSource L13](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/CourseBoundsSource.kt#L13) | `CourseBoundsSource` | `courseId`、`sharedScope`、`shape` | R1 |
| [HomeAnchoredMorphOverlay L94](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L94) | `HomeAnchoredMorphOverlayHost` | `onSourceFollowThrough` | R3 |
| [ScheduleOverlapCards L60](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapCards.kt#L60) | `CourseOverlapBadge` | `backdrop` |  |
| [WeekCourseBlock L124](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt#L124) | `WeekCourseBlock` | `cardColor` |  |

## 导入与多课表

11 个函数，13 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [AiImportBackgroundPermissionHelper L121](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportBackgroundPermissionHelper.kt#L121) | `AiImportBackgroundPermissionTip` | `backdrop` |  |
| [EduBridgeInteractionDialog L86](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBridgeInteractionDialog.kt#L86) | `EduBridgeInteractionDialog` | `backdrop` |  |
| [AiEduImportProgressUi L975](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L975) | `AiEduLiquidPanel` | `accent` |  |
| [ScheduleCardPreview L81](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L81) | `ScheduleCarouselCard` | `profile`、`onDeleteReveal` | 长按另走 onLongPress |
| [ScheduleCardPreview L521](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L521) | `SnapshotCourseBlock` | `cardColor` |  |
| [ScheduleManagerScreen L199](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerScreen.kt#L199) | `ScheduleNameDialog` | `backdrop` | 列表页仍可由 AI 打开 |
| [ScheduleManagerUi L577](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L577) | `ScheduleRenameDialog` | `backdrop` | 独立 Activity 的旧轮播 |
| [QuickScheduleSettings L489](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L489) | `QuickScheduleSettingsGroup` | `backdrop` |  |
| [SchedulePickerOverlay L846](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L846) | `PickerHeaderButton` | `config` |  |
| [SchedulePickerOverlay L880](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L880) | `PickerIconLiquidButton` | `config`、`sheen` | R5 |
| [SchedulePickerOverlay L920](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L920) | `PickerTextButton` | `config` |  |

## 设置、更新、组件与公共控件

9 个函数，11 个参数。

| 定义 | 函数 | 未在函数体中读到的参数 | 关联发现或说明 |
| --- | --- | --- | --- |
| [AutoRefreshAvatarCropDialog L36](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AutoRefreshAvatarCropDialog.kt#L36) | `AutoRefreshAvatarCropDialog` | `backdrop` |  |
| [ExperimentalNotificationUiBridge L134](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/experimental/ExperimentalNotificationUiBridge.kt#L134) | `ExperimentalNotificationPreview` | `dialogBackdrop` |  |
| [ScheduleAdjustmentDialogs L47](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleAdjustmentDialogs.kt#L47) | `HolidayYearDialog` | `backdrop` |  |
| [ScheduleConfigScreenUi L291](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleConfigScreenUi.kt#L291) | `NewTermDateDialog` | `backdrop` |  |
| [AppUpdateDialog L23](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/update/AppUpdateDialog.kt#L23) | `AppUpdateDialogHost` | `backdrop` |  |
| [WidgetWallpaperEditor L79](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetWallpaperEditor.kt#L79) | `WidgetWallpaperEditor` | `config` |  |
| [GlowRenderers L18](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/GlowRenderers.kt#L18) | `IconButton` | `toolbarNavigation` | 凝光接口实现 |
| [DetailScaffold L69](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/scaffold/DetailScaffold.kt#L69) | `DetailActivityScaffold` | `compactTopBar`、`centerCompactTitle`、`compactTitleMatchesSettings` | R14 |
| [GlassMiuixPopup L479](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/GlassMiuixPopup.kt#L479) | `SleepDownLiquidCascadingPopup` | `anchorBounds` | R15 |
