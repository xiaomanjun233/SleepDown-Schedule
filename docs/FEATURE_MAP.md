# 功能地图与设计入口

> 状态：现行索引 · 想直接按目录浏览请见 [README 按功能找代码](../README.md#按功能找代码)

本页列出各用户功能的实现入口与对应规范文档，具体行为以当前分支代码和设备验收为准。主线与发布关系见 [版本基线](RELEASE_MODEL.md)。

| 用户任务 | 当前能力 | 主要实现与深入文档 |
| --- | --- | --- |
| 看课表 | 日、周视图；教学周按开学日期推算，无日期时保留原周并提示补充；课程真实时间匹配作息时显示节次，有偏移时保留完整时间；无界周视图、重叠课程叠堆展开、天气、桌面与平板双栏布局 | `feature/home/day/`、`feature/home/week/`、`domain/schedule/`、[节次方案](PERIOD_SCHEMES_GUIDE.md) |
| 校园生活 | 首页下拉校园控制中心、磁贴无缝展开、成绩查询、学分进度、考试安排（含往期分学期归组与同步入课表）、学校账号与嵌入式 AI 助手 | `feature/campus/`、`data/campus/`、`domain/campus/`、[校园生活架构](architecture/CAMPUS_LIFE.md) |
| 教务自动刷新 | 校园包学校与普通适配学校共用：绑定目标课表、设置自动刷新频率（从不/每天/每 7 天）、WorkManager 后台巡检、手动核对与差异勾选确认 | `feature/campus/runtime/CampusTimetableRefreshWorker.kt`、`feature/schedule/autorefresh/`、`feature/importing/web/`、`feature/importing/shiguang/` |
| 切换与分享课表 | 首页多课表预览与持久化磁盘快照、切换、快速设置和课表管理，分享短口令、JSON 或 ICS | `app/ui/home/schedule/HomeSchedulePicker.kt`、`feature/schedule/picker/`、`feature/schedule/ScheduleSharing.kt` |
| 维护作息 | 公共作息库、独立作息、日期绑定和课程节次直接时间线编辑 | `data/repository/PeriodSchemeTransactions.kt`、[节次指南](PERIOD_SCHEMES_GUIDE.md)、[课程时间模型](architecture/COURSE_TIME_MODEL.md) |
| 管课程与调休 | 新建、编辑、复制课程（含待办/考试语义）；逐周与批量调整；调休、停课、补课预览及确认 | `feature/course/`、`feature/schedule/`、`feature/settings/ScheduleAdjustments*` |
| 导入课表 | 手动、教务双仓库（拾光 + AI 脚本库）、WakeUp/星链口令、ICS、文件与 AI 多模态导入；本地预览后确认写入 | `feature/importing/`、[AI 文件导入](ai/AI_FILE_IMPORT.md) |
| 今日助手 | 利用课表与时间上下文回答和规划；修改前展示计划并确认；日视图、首页与校园控制中心共用对话与文件导入入口 | `feature/agent/`、`feature/conversation/`、`agent-runtime/`、[运行框架](ai/AGENT_HARNESS.md)、[今日助手规范](architecture/DAY_AGENT_RUNTIME.md) |
| 提醒、勿扰与厂商能力 | 普通通知、课程实时活动、自动课程勿扰及按设备出现的流体云、YOYO 建议、小米超级岛实验能力 | `feature/reminder/`、`feature/experimental/`、`feature/coloros/`、[课程勿扰](COURSE_QUIET_HOURS.md)、[版本与渠道](RELEASE_MODEL.md) |
| 桌面组件 | 今日课程、今日明日、周课表与今日助手组件；背景、取景、缩放、模糊和亮度可调 | `feature/widget/`、`feature/widget/providers/` |
| 外观、弹层与转场 | 壁纸取景、莫奈取色、凝光与液态玻璃、自研 `AppOverlayHost`、COUI-Kit Popup/级联菜单、Dialog/Picker/QuickSheet 与跨 Activity 转场 | `ui/designsystem/`、`ui/settings/`、`core/ui/`、`glow/`、`glass/`、`backdrop/`、`sleepdown-backdrop/`、`transition/`、[设计系统](architecture/SLEEPDOWN_DESIGN_SYSTEM.md) |
| 数据与升级 | `.sleepdown` 备份恢复、WebDAV 同步、旧包身份迁移、应用内更新 | `feature/backup/`、`feature/update/`、[备份格式](migration/BACKUP_FORMAT_V1.md) |

## 设计系统如何落到功能里

页面先按任务选择设置型、内容型或沉浸型布局，再复用公共 Dialog、Alert、Picker、QuickSheet 与 COUI-Kit Popup。材质层必须明确所采样的 Backdrop 域，浮层宿主必须与页面 underlay 保持兄弟层隔离；卡片颜色与文字需在实际壁纸与明暗主题下维持可读对比度。锚定展开页面沿用成熟 Morph 路线，稳定终态释放运动期裁剪、RenderEffect 与离屏资源。具体尺寸与组件契约见 [设计系统](architecture/SLEEPDOWN_DESIGN_SYSTEM.md)、[凝光规范](architecture/GLOW_FRAMEWORK.md) 与 [液态玻璃框架](performance/LIQUID_GLASS_FRAMEWORK.md)。
