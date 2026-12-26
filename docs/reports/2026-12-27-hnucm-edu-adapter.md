# 湖南中医药大学教务课表导入适配（HNUCM_01）

- 日期：2026-12-27
- 分支：`codex/hnucm-import`（基于上游 `main` `84e216b0`）
- 入口：<https://jwxt.hnucm.edu.cn/hnzyydx/#/login>（移动教务）
- 范围：登录后读取当前学期全部周次、校区作息、实际课程钟点与第一周日期，交给 SleepDown 既有导入预览/确认流程；不直接写入数据库。

## 交付内容

1. **独立的内置补充适配器资产**：`app/src/main/assets/edu_builtin_adapters/` 保存 `HNUCM` 的单校索引、适配器元数据与脚本。适配器 ID 为 `HNUCM_01`，名称为“湖南中医药大学移动教务”，类别为本科/专科，登录页为上面的移动教务入口。
2. **不会被远端目录刷新覆盖的加载层**：`ShiguangWarehouse.loadAdapters()` 总会读取随包补充索引，并与官方远端缓存/内嵌目录合并；生成标记为 `builtin-adapters-v1`。同一 `school.id + adapterId` 已出现在官方目录时官方项优先，避免未来上游合并后重复或使用旧脚本。`resolveScript()` 对补充适配器直接读取随包 asset，不访问远端脚本地址。上游 `shiguang_warehouse-main` 快照未改动。
3. **适配脚本**：`resources/HNUCM/hnucm_01.js` 读取当前登录页的 `sessionStorage.Token`，用 `token` 请求头与同源 POST（参数置 query string）调用移动教务接口；从 `serverconfig.json` 的 `ApiUrl` 解析 API 根。依赖同源登录态，不保存账号、密码或 token。
4. **测试与文档**：`scripts/tests/hnucm-adapter.cjs` 为纯合成回归测试；`BuiltinEduAdaptersTest.kt` 为内置加载覆盖层与官方优先规则的 Robolectric 测试；本报告记录真实接口验证范围与未执行项。

## 接口与解析结论（来自用户授权的已登录页面）

| 接口（POST） | 真实用法 |
| --- | --- |
| `GET serverconfig.json` | 同源相对入口；`ApiUrl` 为 `https://jwxt.hnucm.edu.cn/hnzyydxhd/`，适配器不硬编码该主机路径作为唯一来源。 |
| `/currentTerm` | 返回当前学期 `2026-2027-1`；仅作为确认摘要信息，不做多学期切换。 |
| `/Get_sjkbms` | 返回东塘、湘阴、含浦三个校区作息；`mrms=1` 的是含浦并作为默认选项，其他校区由用户确认选择。 |
| `/teachingWeek` | 返回 `1..20` 周，总周数同时参考课程最大周次。 |
| `/student/curriculum?week=all&kbjcmsid=…` | 当前学期一次返回完整排课（当次为 49 条原始记录），避免逐周 20 次请求。 |
| `/student/curriculum?week=1&kbjcmsid=…` | `week=all` 不返回有效 `mxrq`，用第一周响应计算第一周周一；当次为 `2026-08-31`。 |

解析要点：

- `data[0].item` 是 `[7 天][可变分组][课程对象]` 嵌套数组，不是固定节次槽，脚本递归扁平化。
- 周次优先用 `classWeekDetails`（逐周展开），缺失时回退 `classWeek`，支持区间、逗号分隔和单双周。输出为具体正整数数组，宿主无需再解析。
- 节次优先用逗号分隔的 `weekNoteDetail`（每节编码“星期 + 两位节次”，如 `103,104,105`），缺失或异常时回退 `classTime`（星期 + 连续两位节次，如 `1030405`）。连续节次合并为起止节，当前样本覆盖 1–12 节并支持到 30 节。
- 每门课使用接口给出的 `startTime` 与 `endTIme`（同时兼容 `endTime`）提交 `isCustomTime: true`、`customStartTime`、`customEndTime`，不依赖统一硬编码钟点。仅当含浦校区某门课缺明确钟点时，按已核实的 40 分钟/节、课间 10 分钟写入 12 节回退作息。
- 课程配置：`semesterStartDate` 取第一周周一，`semesterTotalWeeks` 取教学周与课程最大周次的较大值，`defaultClassDuration=40`、`defaultBreakDuration=10`、`firstDayOfWeek=1`。
- 保存顺序为：可选 `savePresetTimeSlots` → `saveCourseConfig` → `saveImportedCourses` → `showToast` → `notifyTaskCompletion`；所有保存必须返回 `true`。用户取消选择/确认使用“用户取消了导入”结束任务；过期登录、网络/格式错误与保存失败统一显示“导入失败”，不误报完成。
- 相同课程名、教师、地点、星期、节次与钟点的记录合并周次并集；同名但教师/地点不同的教学班不会仅按课程名合并。

## 验证记录

### 1. 已执行的合成回归（Node，无网络）

命令：`node scripts/tests/hnucm-adapter.cjs`（在 `SleepDown-Schedule` 根目录）。结果：通过。覆盖：

- 从 `serverconfig.json` 解析 API 根、同源 POST、query 参数与 `token` 请求头、默认选择第 3 项含浦校区；一次 `week=all` 请求；
- 两节/三节/晚间/周末节次、优先 `weekNoteDetail` 与回退 `classTime`、`classWeekDetails` 与 `classWeek` 单双周、`mxrq` 推算周一；
- 自定义首尾钟点、重复课程周次并集、同名不同教师/地点保留为两条；
- 缺钟点时先写 12 节回退作息；取消校区选择/确认不保存不完成；登录失效（HTTP 500 + `code=401`）不保存不完成；课程保存失败提示可能部分更新。

### 2. 已执行的登录态真实页面验证

在用户已手动登录的独立 Edge 教务页面中，通过 CDP 注入仅保存在内存的 `shiguangBridgePromise` / `shiguangBridge` 替身，运行实际 asset 中的 `hnucm_01.js`，并拦截保存调用检查结果；测试后清除了注入的临时状态。结果：

- 真实选择了含浦校区作息，学期摘要为 `2026-2027-1`，教学周总数 20，第一周周一 `2026-08-31`；
- 49 条原始排课全部被解析；按原始 `classWeekDetails` 计算共 182 次“课程-周”出现，适配器输出的所有课程周次展开后同样为 182 次，未丢失教学周；
- 49 条中有 7 组记录仅 `jx0408id`、`classWeek`、`classWeekDetails` 不同（同一课程、教师、地点、星期、节次与钟点，周次互补），合并为 42 条输出；按天/节次/周次核对无无效值；
- 42 条输出全部带真实 `isCustomTime` 首尾钟点（08:00–09:30、09:40–12:00、14:00–16:20、19:00–21:20 等 9 种组合），覆盖周一至周日、1–12 节、第 3–20 周；
- 保存调用顺序为 `saveCourseConfig`、`saveImportedCourses`，随后 `notifyTaskCompletion` 恰好一次；确认弹窗包含学期、校区、42 条排课、20 个教学周和开学日期。

该验证覆盖真实网络接口、真实响应结构和实际适配脚本，但 Bridge 为页面内替身，不等同于 Android WebView + 原生 Bridge + Room 落库的整机验收。

### 3. 本机 Android 构建、测试与安装包（2026-12-27 补充）

- 构建环境：便携 Temurin JDK 21.0.13.1+2、Gradle 9.6.1、Android SDK（platforms 36 / 37.0 / 37.2，build-tools 36.0.0 / 37.0.0，platform-tools 37.0.3），工具链位于 `_build_env/`，启动脚本为 `_build_env/build.ps1`。Android SDK 许可证已接受；Robolectric 的 `user.home` 已重定向到可写目录。
- 定向测试：`:app:testGithubDebugUnitTest` 运行 `BuiltinEduAdaptersTest`（3/3）、`DualEduRepoAndScriptUploadTest`（9/9）、`LocalEduAdapterStoreTest`（4/4），共 16 项全部通过；验证远端缓存存在时 HNUCM 仍可见、脚本从随包资产直读、官方同 ID 优先，以及既有双仓库与本地适配器行为未回归。
- 打包：`:app:assembleGithubDebug` 成功，产物 41,819,109 字节，SHA-256 `5F578695F8A6BADF2561008D2E82997BED89BC9D02EFB2D5FD4F460902211CE4`。`apksigner` 验证 APK Signature Scheme v2（Android Debug 证书）通过；`aapt2` 核对包名 `com.xiaomanjun.sleepdownschedule.debug`、versionName `2.1.1`、versionCode `45`、minSdk `26`、targetSdk `36`、应用名“SleepDown 测试版”；APK 内 `edu_builtin_adapters` 的 5 个资产与源码 SHA-256 全部一致。
- 安装包交付：`_deliverables/2026-12-27-hnucm-android-build/SleepDown-v2.1.1-HNUCM-debug.apk`。这是调试签名包，可与正式版并存、应用数据独立；未做正式 Release 签名/R8 打包，也未连接真机或模拟器执行安装与完整原生导入落库验证。

## 已知边界

- 只适配移动教务当前学期；`week=all` 已在本学期真实接口验证，若学校后端日后变动需回归。
- 三个校区作息都可选择并传对应 `kbjcmsid`；当前账号只在含浦校区有排课，东塘/湘阴的课程数据与钟点未验证，缺钟点回退作息仅对含浦启用。
- 未修改拾光上游仓库；本实现是 SleepDown 的随包补充层。若上游以后正式收录 HNUCM，官方同 ID 项会自动接管。
- 真实测试数据、账号 token 与原始响应均未写入仓库；仓库内 fixture 全为合成数据。

## 文件索引

- `app/src/main/assets/edu_builtin_adapters/school_index.pb`
- `app/src/main/assets/edu_builtin_adapters/index/root_index.yaml`
- `app/src/main/assets/edu_builtin_adapters/resources/HNUCM/adapters.yaml`
- `app/src/main/assets/edu_builtin_adapters/resources/HNUCM/hnucm_01.js`
- `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/EduImport.kt`
- `app/src/test/java/com/xiaomanjun/sleepdownschedule/feature/importing/BuiltinEduAdaptersTest.kt`
- `scripts/tests/hnucm-adapter.cjs`

