# 校园生活（Campus Life）架构规范

> 状态：现行规范 · 所属模块：`feature/campus`、`domain/campus`、`data/campus`

校园生活将学校账号登录、校园控制中心、成绩查询、学分进度、考试安排与课表自动刷新收拢为统一的纵向功能域，同时保持对普通教务适配器学校（非校园包学校）的完整兼容。

## 架构分层与依赖

```text
app/ui/ScheduleAppUi (下拉手势 + HomeSceneLayers 浮层挂载)
 └── feature/campus/ui/         # 控制中心、卡片展开 Morph、成绩/学分/考试/账号/课表更新页
      ├── feature/campus/runtime/ # HTTP 会话、Pack 运行时、考试同步、WorkManager 自动刷新
      ├── feature/campus/pack/    # 校园包索引、本地缓存与仓库装配
      ├── feature/schedule/autorefresh/ # 单向复用差异模型、审核弹窗与普通学校刷新配置
      ├── data/campus/            # 凭据存储与成绩/考试/学分快照缓存
      └── domain/campus/          # 表达式引擎、加密、Pack 解析、记录与学期归组规则
```

依赖约束（由 `scripts/check_architecture.py` 强制验证）：

- `feature.campus -> feature.schedule` 严格单向，禁止 `feature.schedule -> feature.campus` 回环。
- `data/campus` 与 `domain/campus` 不依赖任何 Compose UI 或 `feature/` 代码；`feature/agent` 仅可只读消费 `data/campus`（`CampusCacheStore`）与 `domain/campus` 计算模型提供 `GET_CAMPUS_EXAMS` / `GET_CAMPUS_GRADES` / `GET_CAMPUS_CREDITS`，禁止反向依赖 `feature/campus` 或读取 `CampusCredentialStore`。
- 校园凭据与缓存仅存设备本地，不写入普通 `.sleepdown` 备份。

## 目录与入口

| 层次 | 主要文件 | 职责 |
| --- | --- | --- |
| 下拉状态机与首次引导 | `feature/campus/ui/CampusPullState.kt`、`CampusPullHint.kt` | 管理 `Hidden → Pulling → Expanding → Expanded → Collapsing → Detail` 阶段、跟手进度与回弹；首页首次进入时在周次居中下方展示呼吸胶囊条与「下拉进入校园生活」提示，触发后持久化隐藏 |
| 控制中心与卡片 Morph | `feature/campus/ui/CampusControlCenterOverlay.kt` | 首页下拉全屏控制中心、服务磁贴网格、磁贴到二级页无缝展开/收回、缓存考试自动同步课表、预烘焙卡片背板与按需背景模糊 |
| 二级页面壳与材质 | `feature/campus/ui/CampusSecondaryShell.kt`、`CampusCardMaterial.kt`、`CampusUiWidgets.kt` | COUI 凝光/液态玻璃双模式表面、全分辨率渐进顶底模糊、同级实时 `bodyCouiBackdrop` 悬浮胶囊（避免嵌套重算顶栏渐进模糊）、预烘焙 1/3 分辨率卡片背板与场景共享真 `CouiContourPrograms` |
| 成绩 / 学分 / 考试 | `CampusGradesPage.kt`、`CampusCreditsPage.kt`、`CampusExamsPage.kt`、`CampusFastScroller.kt` | `LazyColumn` 惰性列表与 `CampusRowGroupPosition` 单行切圆角、按学期归组、紧凑学分行排版、日历列 + 往期分学期考试排版（考试自动入课表，不提供手动同步按钮） |
| 学校账号与课表自动刷新 | `CampusSchoolAccountPage.kt`、`CampusTimetableUpdatePage.kt`、`CampusTimetableRefreshWorker.kt` | `CampusSchoolAccountPage` 专注学校选择、账号登录与外观资料；`CampusTimetableUpdatePage` 承接目标课表选择、自动刷新频率（从不/每天/每 7 天）、最近同步摘要、登录连接与校园网络，设置嵌入态提供单一入口跳转 |
| 运行时与包仓库 | `CampusPackRuntime.kt`、`CampusHttpClient.kt`、`CampusSessionCache.kt`、`CampusPackRepository.kt`、`CampusExamSync.kt` | 登录态管理、Pack 请求编排、考试写入课表提醒同步 |
| 领域与存储 | `domain/campus/CampusRecordsDomain.kt`、`CampusExprEngine.kt`、`data/campus/CampusCacheStore.kt`、`CampusCredentialStore.kt` | 成绩/学分/考试模型（含学期字段与日期兜底归组）、安全凭据与快照缓存 |

## 渲染与动画约束

1. **禁止组合期逐帧读动画进度**：磁贴网格、展开外壳与背景模糊在 `graphicsLayer` / `drawWithContent` 阶段读取 `Animatable` / 进度值，避免下拉和开合期间整棵网格逐帧重组。
2. **无缝展开几何**：二级页按最终目标尺寸测量，通过容器裁剪与位移随源磁贴顶部展开；开合期间保持源底色平滑衔接，稳定终态释放临时裁剪与离屏资源。
3. **惰性列表、预烘焙背板与共享真 COUI 轮廓 Shader**：对齐首页课程卡片的 `CourseMaterialSampling` + `CouiMaterialSurface` 方案：成绩、学分、考试与选校列表使用 `LazyColumn`；下拉控制中心与二级页卡片复用一次性预烘焙的 1/3 分辨率模糊混色背板，并在同一裁剪层内通过场景共享的真 `CouiContourPrograms(CouiContourStyle.Panel)` + `nativeCanvas.drawRect` 绘制与 `CouiEdge` 像素一致的右上/左下高光与内光晕（零每卡 `GraphicsLayer.record()` / `RenderEffect` 离屏 FBO，拆行分组按完整分组虚拟坐标连续绘制）。顶栏与底部悬浮控件直接采样同级实时 `bodyCouiBackdrop`，在保留滚过内容实时模糊折射的同时消除顶栏渐进模糊的嵌套重复执行。重计算（索引、学期归组、学分汇总）在异步或缓存快照中完成，禁止在首帧主线程同步遍历磁盘或全量排序。
4. **凝光材质开关边界**：校园生活所有凝光卡片与浮层统一遵循应用内设置开关（`LocalCouiMaterialEnabled` / `GlowMaterialPreferences`），不受系统省电模式自动关闭。
5. **嵌入设置页顶栏**：从「设置 → 校园生活 → 账号与登录」进入时，复用设置页既有顶栏返回与标题，不叠加第二条顶栏。

## 课表自动刷新契约

校园包学校与普通适配学校共用完整的课表自动刷新体验，所有自动刷新配置集中在「课表更新」页维护：

- **目标课表**：通过公共下拉菜单绑定 `将自动刷新应用于` 的具体课表 ID，切换目标后同步持久化。
- **后台巡检**：`CampusTimetableRefreshWorker` 注册唯一周期任务 `campus_pack_timetable_auto_refresh`（`Never` / `Daily` / `Weekly`），并在应用启动时通过 `ensureSchedule` 对齐调度状态。
- **审核确认**：后台发现课表差异后写入 `AutoRefreshReviewStore`，沿用统一差异核对弹窗供用户逐项勾选确认；绝不静默覆盖用户已编辑课程。
- **手动核对与重连**：支持随时手动检查课表、打开教务页面与重新验证连接，账号退出登录时同步取消后台任务并清理凭据。

## 验证清单

- 单元测试：`CampusControlCenterTest`、`CampusExprEngineTest`、`CampusExamAgendaTest`、`CampusExamSyncTest`、`AutoRefreshWorkResultTest`、`AutoRefreshReviewUiTest`。
- 架构检查：`py -3 -B scripts/check_architecture.py`（确认 `feature.campus` 无回环与越层依赖）。
- 实机 / 模拟器检查：首页下拉控制中心、磁贴无缝展开/返回、成绩/学分/考试页快速滚动帧率、设置页账号与自动刷新项显示及无重复顶栏。
