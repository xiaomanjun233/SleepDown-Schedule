# SleepDown 重构复查表

2026-12-17 · `5b3d6f95` · [评估结论、顺序及统计口径](2026-12-17-refactor-assessment.md)

本表用三个条件找出值得阅读的位置。文件至少 500 行的有 71 个，含至少 300 行外层函数的有 43 个，含至少 20 个显式值参数函数的有 18 个。去重后共 **91 个文件**。每个文件在以下四组中只出现一次。重复片段另计。链接定位到当前快照的具体声明。

## 第一批 10 个入口

按调用链排列。触及提交按正式标签后本分支 127 个涉及 app 主源码的非合并提交计算。历史函数按名称和实现职责对照，移动过的声明也纳入长度比较。

| 文件与定位 | 文件行 | 外层函数 | 正式版 → 当前行数 | 参数 | 触及提交 | 建议复查点 |
| --- | ---: | --- | ---: | ---: | ---: | --- |
| [ScheduleAppUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt#L211) | 1029 | `CourseScheduleAppUi` | 4008 → 819 | 11 | 37 | 删除预览与回退、导入返回和外部请求归属 |
| [AiEduImportProgressUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/progress/AiEduImportProgressUi.kt#L217) | 992 | `AiEduImportConversationPane` | 714 → 710 | 11 | 10 | 补充、排队、撤回和重启的决定 |
| [AiManualImportUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportUi.kt#L108) | 790 | `NormalizedAiManualImportScreen` | 793 → 683 | 17 | 8 | 文件准备、解析分流与确认请求 |
| [EduImportBrowserUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L189) | 973 | `EduImportBrowserScreen` | 969 → 772 | 15 | 9 | WebView 客户端回调与窗口有效性 |
| [DayAgentConversationDialog](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentConversationDialog.kt#L122) | 964 | `DayAgentConversationDialog` | 1550 → 843 | 23 | 10 | 紧凑态几何、退出与前后台事件 |
| [WeekScheduleScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleScreen.kt#L90) | 758 | `SinglePillWeekScheduleScreen` | 700 → 669 | 25 | 5 | 翻页、编辑滚动与落地交接 |
| [WeekCourseLayout](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseLayout.kt#L106) | 536 | `WeekCourseColumnsLayer` | 517 → 420 | 38 | 5 | 列布局和每列的编辑输入 |
| [WeekCourseBlock](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekCourseBlock.kt#L172) | 852 | `WeekCourseBlock` | 680 → 681 | 43 | 3 | 长按、移动、缩放与纯卡片内容 |
| [SettingsDetailActivityHost](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/SettingsDetailActivityHost.kt#L121) | 591 | `onCreate` | 424 → 454 | 1 | 4 | 页面分发和宿主退出差异 |
| [AiImportSettingsScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AiImportSettingsScreen.kt#L90) | 810 | `AiImportSettingsSection` | 826 → 721 | 4 | 4 | 服务商草稿切换、保存与异步结果 |

## 其他 33 个长函数

按当前行数降序。部分是绘制或字段映射，建议保留的理由写在末列。两个未另计的超长局部函数为 [PanelContent，610 行](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt#L227) 和 [configureEduWebView，325 行](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportBrowserUi.kt#L393)。

| 文件与定位 | 文件行 | 外层函数 | 正式版 → 当前行数 | 参数 | 触及提交 | 建议复查点 |
| --- | ---: | --- | ---: | ---: | ---: | --- |
| [PersonalizePanel](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/PersonalizePanel.kt#L100) | 889 | `PersonalizePanel` | 785 → 785 | 16 | 2 | 按设置组提取内容，共用一个预览会话 |
| [ScheduleOverlapPreview](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/ScheduleOverlapPreview.kt#L129) | 869 | `CourseOverlapOverlay` | 730 → 730 | 11 | 4 | 分离卡组展示与编辑器交接，保持同一动效时钟 |
| [CourseEditorContainerOverlay](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorContainerOverlay.kt#L93) | 810 | `CourseEditorContainerOverlayHost` | 708 → 708 | 19 | 3 | 提取保存和删除决定，保留源卡到编辑器的交接 |
| [OnboardingStylePhonePreview](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingStylePhonePreview.kt#L30) | 642 | `SchematicVisualModePhonePreview` | 610 → 613 | 4 | 3 | 静态示意绘制，优先保留，按独立图层复用 |
| [SchedulePickerOverlay](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L105) | 824 | `SchedulePickerOverlay` | 608 → 608 | 17 | 2 | 重命名、删除、分享和选中预览分开 |
| [HomeAnchoredMorphOverlay](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAnchoredMorphOverlay.kt#L94) | 688 | `HomeAnchoredMorphOverlayHost` | 595 → 595 | 19 | 1 | 几何可独立验证时再拆，保留锚点与退出时序 |
| [VersionWelcomeScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeScreen.kt#L115) | 704 | `VersionWelcomeScreen` | 590 → 590 | 17 | 2 | 分离步骤推进和准备条件，保留预热策略 |
| [OnboardingImportContentPage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingImportContentPage.kt#L78) | 676 | `OnboardingImportContentPage` | 575 → 575 | 12 | 1 | 分离选校与导入提交，复用已有导入入口 |
| [CourseGlassCard](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/CourseGlassCard.kt#L184) | 737 | `CourseGlassCard` | 554 → 554 | 23 | 1 | 提取纯材质参数，保留采样坐标及绘制顺序 |
| [EduBrowserDock](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduBrowserDock.kt#L133) | 718 | `EduBrowserDock` | 553 → 553 | 25 | 2 | 地址输入、历史列表和菜单锚点分别管理 |
| [ScheduleManagerUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L137) | 588 | `ScheduleManagerScreen` | 496 → 438 | 8 | 5 | 列表选择、切换及删除确认 |
| [OnboardingServiceSetupPage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingServiceSetupPage.kt#L84) | 499 | `OnboardingServiceSetupPage` | 416 → 416 | 6 | 2 | 服务选择与权限结果处理 |
| [WidgetCustomizationUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetCustomizationUi.kt#L111) | 591 | `WidgetCustomizationScreen` | 438 → 416 | 3 | 8 | 预览、编辑草稿和默认外观提交 |
| [PeriodSchemeEditorUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/PeriodSchemeEditorUi.kt#L163) | 834 | `PeriodSchemeEditor` | 413 → 413 | 10 | 1 | 新增节次和退出校验沿用时间规则 |
| [CourseManagementDetailPage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/CourseManagementDetailPage.kt#L124) | 726 | `CourseManagementDetailPage` | 383 → 383 | 5 | 2 | 区分详情选择和编辑保存 |
| [FeedbackScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/feedback/FeedbackScreen.kt#L151) | 634 | `FeedbackScreen` | 379 → 379 | 3 | 2 | 筛选、分页和返回定位 |
| [BackupExport](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupExport.kt#L119) | 490 | `toArchive` | 367 → 367 | 6 | 1 | 保留导出映射，按字段组核对往返 |
| [BackupRoomRestore](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRoomRestore.kt#L33) | 440 | `map` | 367 → 367 | 4 | 2 | 保留恢复映射，核对旧格式及引用还原 |
| [QuickScheduleSettings](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/QuickScheduleSettings.kt#L138) | 518 | `QuickScheduleSettingsSheetSession` | 365 → 365 | 12 | 2 | 草稿和进入完整设置的保存交接 |
| [CourseEditorPickers](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorPickers.kt#L417) | 914 | `CourseEditorPickerOverlay` | 345 → 345 | 7 | 1 | 按选择器分开，保留弹层退出状态 |
| [ScheduleAdjustmentsUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleAdjustmentsUi.kt#L78) | 423 | `ScheduleAdjustmentsScreen` | 341 → 341 | 6 | 1 | 草稿编辑与提交前验证 |
| [HomeAddMenuPanel](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeAddMenuPanel.kt#L78) | 417 | `HomeAddMenuMorphPanel` | 340 → 340 | 21 | 1 | 分离动作项生成，保留菜单动画 |
| [CourseEditorForm](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/CourseEditorForm.kt#L60) | 388 | `CourseEditorFormPage` | 329 → 329 | 20 | 2 | 按字段组缩窄输入，草稿只保留一份 |
| [FirstLaunchPreparation](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/FirstLaunchPreparation.kt#L156) | 597 | `FirstLaunchPreparation` | 327 → 328 | 5 | 5 | 区分准备条件与界面就绪信号 |
| [EduSchoolSelectActivityHost](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/EduSchoolSelectActivityHost.kt#L177) | 542 | `UnifiedImportPage` | 326 → 327 | 8 | 4 | 分离入口路由、预览与退出 |
| [EduImportGuideMorphOverlay](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImportGuideMorphOverlay.kt#L72) | 393 | `EduImportGuideMorphOverlay` | 322 → 322 | 10 | 1 | 先保留连续动画，复核定位与释放 |
| [DayAgentService](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentService.kt#L121) | 545 | `chatOnce` | 362 → 320 | 12 | 6 | 分离上下文准备与传输选择，复用回合循环 |
| [PeriodSchemeCreationWizard](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/PeriodSchemeCreationWizard.kt#L50) | 366 | `PeriodSchemeCreationWizard` | 317 → 317 | 7 | 1 | 分离步骤校验与作息草稿 |
| [EduSchoolSearchDock](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduSchoolSearchDock.kt#L156) | 470 | `SchoolSearchField` | 315 → 315 | 8 | 2 | 分离搜索输入与候选展示 |
| [ScheduleRoutinesUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/ScheduleRoutinesUi.kt#L87) | 464 | `PeriodSchemeManagementScreen` | 312 → 312 | 5 | 2 | 作息操作与选中状态 |
| [OnboardingScheduleIllustration](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingScheduleIllustration.kt#L47) | 395 | `ScheduleStageIllustration` | 303 → 303 | 4 | 2 | 纯插画优先保留，按图层复用 |
| [AutoRefreshScheduleUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/AutoRefreshScheduleUi.kt#L201) | 511 | `AutoRefreshDashboardContent` | 303 → 303 | 9 | 2 | 状态展示和用户操作分发 |
| [SleepDownGlassSurface](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/SleepDownGlassSurface.kt#L209) | 578 | `sleepDownGlassSurface` | 301 → 301 | 30 | 1 | 复核材质参数，保留绘制生命周期 |

## 另有 9 个参数较多的入口

18 个至少有 20 个参数的函数中，前两组已列出 9 个。这里优先看调用者连续向下转发的参数。

| 文件与定位 | 文件行 | 函数 | 参数 | 触及提交 | 建议复查点 |
| --- | ---: | --- | ---: | ---: | --- |
| [WeekDayColumn](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekDayColumn.kt#L54) | 266 | `WeekDayColumn` | 46 | 3 | 收拢原样下传的编辑事件与落点 |
| [HomeScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/HomeScreen.kt#L56) | 245 | `HomeScreen` | 35 | 4 | 分开日、周页面各自用到的输入 |
| [GlassSurfaces](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/ui/GlassSurfaces.kt#L66) | 441 | `GlassSurface` | 28 | 0 | 先检查与底层材质入口的参数重叠 |
| [SettingsScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/SettingsScreen.kt#L303) | 453 | `SettingsPageContent` | 27 | 4 | 配合详情宿主统一页面内容分发 |
| [AiManualImportDialogContent](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiManualImportDialogContent.kt#L70) | 361 | `AiManualImportDialogContent` | 22 | 2 | 与手动导入一起缩小表单和文件操作接口 |
| [DayAgentComposerBar](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentComposerBar.kt#L108) | 337 | `DayAgentComposerBar` | 22 | 2 | 区分输入事件、附件、几何与动画 |
| [CouiSettingsScaffold](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/CouiSettingsScaffold.kt#L166) | 480 | `CouiSettingsPageScaffold` | 21 | 2 | 区分骨架布局、工具栏与滚动 |
| [AppTopBar](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/AppTopBar.kt#L76) | 220 | `AppTopBar` | 21 | 2 | 按使用场景收敛操作和标题配置 |
| [LegacySharedObjectGeometry](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/legacy/LegacySharedObjectGeometry.kt#L92) | 281 | `homeAnchoredMorphGeometry` | 20 | 0 | 保留几何兼容，区分源和目标坐标 |

## 仅文件长度入选的 39 个文件

这组的最长外层函数不足 300 行，单函数显式值参数均少于 20 个。默认随对应功能复查。遇到版本账本、静态配置、集中事务或共享动画时，保留同一处维护的必要上下文。

| 文件与定位 | 文件行 | 最长外层函数 | 函数行 | 最多参数 | 触及提交 |
| --- | ---: | --- | ---: | ---: | ---: |
| [AppDatabaseMigrations](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/AppDatabaseMigrations.kt#L1134) | 1361 | `repairScheduleConfigTable` | 107 | 5 | 1 |
| [OnboardingChrome](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingChrome.kt#L170) | 932 | `OnboardingStepScaffold` | 221 | 11 | 0 |
| [WeekEditOverlayController](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekEditOverlayController.kt#L517) | 852 | `beginLandingFlight` | 148 | 7 | 4 |
| [SleepDownDialog](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/SleepDownDialog.kt#L393) | 822 | `LiquidAlertContent` | 113 | 18 | 2 |
| [WeekScheduleWidgetRenderer](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/WeekScheduleWidgetRenderer.kt#L163) | 746 | `applyWeekNativeContent` | 191 | 13 | 7 |
| [SettingsRows](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/SettingsRows.kt#L88) | 741 | `SettingsNavigationRow` | 98 | 11 | 1 |
| [AppUpdate](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/update/AppUpdate.kt#L472) | 737 | `onStartCommand` | 54 | 5 | 1 |
| [OnboardingReadyStage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingReadyStage.kt#L93) | 731 | `OnboardingReadyStage` | 224 | 8 | 2 |
| [BackupRestoreSettingsUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRestoreSettingsUi.kt#L86) | 715 | `BackupRestoreSettingsScreen` | 192 | 5 | 3 |
| [DayAgentCard](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentCard.kt#L103) | 707 | `TodayAgentCard` | 246 | 13 | 3 |
| [NotificationScheduler](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/reminder/NotificationScheduler.kt#L198) | 704 | `checkImmediateLiveUpdate` | 55 | 8 | 3 |
| [AiImportSessionMachine](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt#L144) | 700 | `update` | 44 | 6 | 3 |
| [VersionWelcomeBackdrop](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/VersionWelcomeBackdrop.kt#L286) | 695 | `onboardingSharedBackdrop` | 121 | 8 | 0 |
| [PeriodSchemeTransactions](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/PeriodSchemeTransactions.kt#L102) | 694 | `saveScheduleRoutine` | 79 | 6 | 1 |
| [OnboardingOpeningStage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingOpeningStage.kt#L148) | 684 | `OnboardingOpeningStage` | 197 | 9 | 2 |
| [AiImportHistory](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportHistory.kt#L512) | 637 | `progressFromJson` | 89 | 5 | 3 |
| [HomeMorphGeometry](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/HomeMorphGeometry.kt#L209) | 615 | `homeLiquidSharedObjectTrajectoryGeometry` | 197 | 16 | 1 |
| [WeekScheduleHeaders](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/WeekScheduleHeaders.kt#L425) | 606 | `WeekdayHeaderCell` | 142 | 14 | 2 |
| [ScheduleImportCodec](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/ScheduleImportCodec.kt#L314) | 601 | `validatePayload` | 85 | 4 | 0 |
| [AiImportTaskManager](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportTaskManager.kt#L477) | 596 | `startTask` | 63 | 10 | 8 |
| [ScheduleCardPreview](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleCardPreview.kt#L80) | 576 | `ScheduleCarouselCard` | 144 | 15 | 1 |
| [GlassMiuixPopup](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/GlassMiuixPopup.kt#L479) | 571 | `SleepDownLiquidCascadingPopup` | 93 | 17 | 2 |
| [WidgetBackgroundRenderer](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/WidgetBackgroundRenderer.kt#L177) | 568 | `render` | 71 | 10 | 1 |
| [AboutSettingsScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt#L83) | 566 | `AboutSettingsScreen` | 209 | 6 | 2 |
| [TimeSlotCoursesSettingsUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/TimeSlotCoursesSettingsUi.kt#L318) | 563 | `TimeSlotCourseEditor` | 244 | 13 | 3 |
| [SettingsTimePickers](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/SettingsTimePickers.kt#L436) | 557 | `ConstrainedPeriodTimePickers` | 122 | 8 | 1 |
| [EduImport](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImport.kt#L356) | 554 | `parseProtocolV2Snapshot` | 48 | 2 | 0 |
| [HomeSidebar](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/HomeSidebar.kt#L242) | 552 | `HomeSidebar` | 204 | 12 | 1 |
| [MainActivity](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/MainActivity.kt#L83) | 549 | `onCreate` | 243 | 2 | 3 |
| [AiEduWorkspace](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiEduWorkspace.kt#L87) | 548 | `execute` | 187 | 5 | 2 |
| [HomeModalOrchestrator](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/HomeModalOrchestrator.kt#L275) | 548 | `HomeMenuAndEditorsOrchestrator` | 143 | 11 | 2 |
| [AgentOpenAiResponses](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentOpenAiResponses.kt#L79) | 545 | `chat` | 128 | 15 | 5 |
| [AiProviderPresets](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/ai/model/AiProviderPresets.kt#L321) | 527 | `modelOptions` | 64 | 2 | 2 |
| [Performance](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/performance/Performance.kt#L436) | 526 | `rememberHomeWallpaperImages` | 86 | 5 | 0 |
| [CourseManagementUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/CourseManagementUi.kt#L148) | 525 | `CourseManagementScreen` | 147 | 7 | 4 |
| [IcsSchedule](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/IcsSchedule.kt#L32) | 521 | `parse` | 157 | 6 | 0 |
| [PeriodSchemes](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/PeriodSchemes.kt#L283) | 515 | `insertPeriodIntoSchemeDraft` | 79 | 5 | 0 |
| [AnchoredDetailActivityMorph](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/legacy/AnchoredDetailActivityMorph.kt#L96) | 503 | `AnchoredDetailActivityMorph` | 169 | 19 | 0 |
| [PeriodTimelineEditing](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/PeriodTimelineEditing.kt#L258) | 501 | `resizeTimelineBlock` | 61 | 6 | 0 |

## 重复片段

仅取三模块同名包下的 main 源码。逐行去除首尾空白，略过空行及以 `package `、`import `、`//`、`/*`、`*` 开始的行。按文件对寻找至少 12 个连续相同行的最长匹配段，同一段的滑动窗口只算一次。左右行号保留原位置，长度按过滤后的行数。文本包括内嵌脚本和声明，不能从相似文本推断业务行为相同。

| 左侧位置 | 右侧位置 | 相同行 |
| --- | --- | ---: |
| [AboutSettingsScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/AboutSettingsScreen.kt#L267) 267–291 | [ColorOsAboutSettingsScreen](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/about/ColorOsAboutSettingsScreen.kt#L177) 177–201 | 25 |
| [EduLoginHistoryStore](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduLoginHistoryStore.kt#L121) 121–146 | [AutoRefreshScheduleStore](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/AutoRefreshScheduleStore.kt#L157) 157–182 | 25 |
| [DetailMorphSnapshot](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/scene/DetailMorphSnapshot.kt#L96) 96–119 | [EduPageCapture](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L326) 326–349 | 24 |
| [EduPageCapture](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L89) 89–105 | [EduSchedulePageInspection](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduSchedulePageInspection.kt#L28) 28–44 | 17 |
| [OnboardingChrome](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingChrome.kt#L429) 429–443 | [OnboardingCouiValueRow](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingCouiValueRow.kt#L32) 32–46 | 15 |
| [BackupExport](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupExport.kt#L259) 259–273 | [BackupRoomRestore](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/BackupRoomRestore.kt#L113) 113–127 | 15 |
| [CourseManagementActivity](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseManagementActivity.kt#L172) 172–187 | [CourseManagementDetailActivity](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/CourseManagementDetailActivity.kt#L99) 99–114 | 15 |
| [GlobalSettingsSaveCoordinator](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/GlobalSettingsSaveCoordinator.kt#L76) 76–91 | [PersonalizationSaveCoordinator](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/PersonalizationSaveCoordinator.kt#L51) 51–66 | 14 |
| [OnboardingAgreementPage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingAgreementPage.kt#L308) 308–321 | [ExperimentalNotificationHelpSheet](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/experimental/ExperimentalNotificationHelpSheet.kt#L109) 109–122 | 14 |
| [EduPageCapture](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduPageCapture.kt#L29) 29–42 | [EduSchedulePageInspection](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduSchedulePageInspection.kt#L15) 15–28 | 14 |
| [GlobalSettingsSaveCoordinator](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/GlobalSettingsSaveCoordinator.kt#L221) 221–234 | [PersonalizationSaveCoordinator](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/PersonalizationSaveCoordinator.kt#L165) 165–178 | 13 |
| [OnboardingAgreementPage](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/onboarding/OnboardingAgreementPage.kt#L228) 228–241 | [ExperimentalNotificationHelpSheet](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/experimental/ExperimentalNotificationHelpSheet.kt#L87) 87–100 | 13 |
| [ScheduleManagerUi](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/ScheduleManagerUi.kt#L522) 522–533 | [SchedulePickerOverlay](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt#L657) 657–668 | 12 |
| [EduSchoolSearchDock](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduSchoolSearchDock.kt#L183) 183–194 | [SettingsTextFields](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/settings/SettingsTextFields.kt#L181) 181–192 | 12 |
| [DayAgentCard](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentCard.kt#L355) 355–366 | [TodayAssistantWidgetRenderer](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/providers/TodayAssistantWidgetRenderer.kt#L227) 227–238 | 12 |
| [AgentOpenAiResponses](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentOpenAiResponses.kt#L340) 340–351 | [DayAgentChatTransport](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/DayAgentChatTransport.kt#L129) 129–140 | 12 |

有 3 对文件各命中两段。教务页面脚本、设置保存器、引导协议与实验说明的两段匹配分别属于同一对文件。复用前核对生命周期、数据格式和失败处理。
