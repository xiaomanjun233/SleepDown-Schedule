# 课程时间模型与 Room 迁移

## 1. 课程时间与作息模型

- **代码入口**　`:schedule-domain` 提供日期、周次和节次规则。应用的 `model/ScheduleModels.kt` 定义课程与配置，`domain/schedule/CourseTimeResolver.kt` 按日期、组合规则和独立作息解析上课时间。
- **调休与日期**　`ScheduleCalendar.kt` 的 `occurrenceDate` 分别解析教学日期与日历日期。课程按来源教学周和星期补课，停课时只保留界面占位。考试与独立待办按实际日期匹配，在停课和补课日照常显示与提醒。单周课程只能覆盖对应的常规课程。学期结束后仍可按明确的周次查看考试与待办，教学总周数保持不变。
- **共享作息方案库（v45+）**：`period_schemes` 与 `period_scheme_times` 作为跨课表可复用的通用作息库；各课表通过 `schedule_config.activePeriodSchemeId` 绑定当前生效方案。
- **节次分段规则**：按上午 / 中午 / 下午 / 晚上四段维护节数与起始时间；调整分段边界不隐式篡改已有课程编号、总节数或用户自定义时刻。
- **v50 归一化时间与多条目类型（v52–v53）**：
  - `courses` 记录计时方式与独立作息等元数据，`course_sections`、`course_weeks` 和 `course_clock_segments` 分别保存节次、周次与精确时段。`periods` 视图保留旧读取入口。
  - `itemType`（课程 / 考试 / 待办）与 `externalKey` 统一承载校园生活考试同步与独立待办；
  - `reminderEnabled` 与 `reminderLeadMinutes` 支持按条目设置提醒。提醒计划比较时包含逐节自定义时间，避免今天时刻相同、将来切换作息时遗漏重排。
- 编辑器按学分、独立作息和原始时间等字段分组。「应用全部」只在用户明确修改时刻时跨周统一时刻差异，仍保留不同学分、不同作息绑定的记录。

## 2. Room 连续迁移规范

- 数据库版本以 `APP_DATABASE_VERSION` 为准。历史结构位于 [app/schemas](../../app/schemas/)，包括旧包名下的导出记录。
- Room 依据 `APP_DATABASE_MIGRATIONS` 选择升级路径。历史版本允许跨级迁移，例如 32 → 34。
  - 保留原 `user_version` 与 Room 身份信息，不提前写入后续版本新增的列。
  - 预检查对 v28～49 的异常作息表只补缺失的 `noonStartTime`，保留既有作息标识、来源、四段节数和关联。28 → 29 对自动周次且仍为 `MANUAL` 的记录回填学期状态。
- **升级前快照备份（`DatabaseUpgradeBackup.kt`）**：
  - v1～49 升级前用 `ATTACH DATABASE` 在同一事务复制已提交的数据，包括 WAL 中的记录，保存至 `noBackupFilesDir/database-upgrades/`。
  - 复用同版本副本前和发布新副本前均以只读方式检查版本、表名集合和 `quick_check`。同库保留本次确认的副本及另一份最近快照。这些检查不能证明各行内容完全相同。

## 3. 迁移自动化验证

Android CI 在 JVM 上使用 Robolectric 原生 SQLite 执行迁移。设备测试 `AppDatabaseMigrationTest` 另行在设备或模拟器运行。

- `DatabaseMigrationCoverageTest` 校验各历史版本是否有通向当前版本的迁移路径，并要求版本递增。
- `DatabaseMigrationExecutionTest` 用早期数据库、导出结构以及缺失午间列的 v28、v44、v45、v49 样本验证升级。断言覆盖学期状态、作息字段、关联时刻、副本复用与保留数量。
- `CourseTimingMigrationTest` 检查 v49 → v50 的课程时刻归一化、历史时间对齐与 WAL 备份。
