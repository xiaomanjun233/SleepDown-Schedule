# 首页状态与目录整理

2026-12-15，分支 `codex/sleepdown-stability`。用户反馈[上轮拆分](2026-12-15-home-visuals.md)后未发现视觉变化。本轮从 `a91c2647` 继续，保持现有画面和操作路径，最终视觉验收仍由用户进行。按功能定位源码见[中文速查表](../../README.md#按功能找代码)。

## 结构评估

- 首页入口 `ScheduleAppUi.kt` 从 1,927 行减到 1,508 行。本轮生产 Kotlin 源码合计净增 128 行，主要用于明确状态归属和跨包接口。课程点击、停补课编辑定位、删除范围、菜单请求、日期选择和行高预览均有明确入口。
- 原先首页装配代码分散在 `app/ui` 和 `app/ui/home` 两层。现在 36 个文件按[七类职责](../architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)归组。公用预览帧由绘制层发布，课表选择器只消费。原有功能页面、Android 组件、数据库结构和外部协议未迁移。
- 主入口仍负责侧栏与日周切换、助理动作、导入和跨功能回调。后续优先核对这些流程中的异步回调与导航状态。页面绘制顺序、可见条件和采样源需要一起审查，单看文件长度无法判断画面或性能是否改善。

## 本地恢复点

引用前缀为 `refs/sleepdown-recovery/home-state/`，下表按提交先后排列。上轮的 `refs/sleepdown-recovery/architecture/` 保持原样。

| 后缀 | 提交 | 主要改动 |
| --- | --- | --- |
| `00-start` | `a91c2647` | 本轮开始前的版本。 |
| `01-retired-paths` | `4ca1c5ab` | 清理没有创建入口的旧编辑弹窗、空的日视图副作用和已退役的课表返回状态。 |
| `02-course-editing` | `b270b005` | 统一课程点击与停补课目标解析，删除确认保留本次选择，弹窗关闭时保留内容到退场结束。 |
| `03-calendar-preview` | `4c892799` | 分离日期、周数、预览和返回动画请求。行高预览与提交共用计算入口。 |
| `04-folders` | `d39ebc92` | 归组 33 个生产文件和 8 个测试文件，单独移出预览帧状态，PR 按首页测试包匹配。 |
| `05-menu-actions` | `7770023c` | 分离菜单动作和收起后的跳周、快速设置、多课表管理请求，保留两套外观的菜单组合与原有顺序。 |
| `06-home-cycles` | `cdd7bd88` | 扩展架构检查，发现首页子目录之间的循环引用。 |
| `07-baseline-profile` | `6c056ce2` | 手写 Baseline Profile 扩展到 `app/ui/home/**`，覆盖从首页入口移出的实现。 |
| `08-handoff` | 文档提交 | 中文速查表、架构入口、回退和验收记录。 |

## 本地验证

- 五个 Kotlin 阶段各自通过 `:app:compileGithubReleaseKotlin`。架构检查覆盖 794 个生产文件，违规依赖和循环边均为 0。检查器自测 21 项通过。
- 单独核对目录提交 `d39ebc92`。忽略包名、导入和换行差异，将单独移出的 `HomePickerFrames` 放回原位置后，41 个迁移文件和首页总入口的代码主体与上一步一致。
- 对照 `a91c2647`，在应用界面装配和两个改动的功能文件中，31 处延时和动画调用的首参数、35 处 dp 或 sp 字面量、44 处帧等待、14 处图标引用、22 处转场路由的内容与计数相同。这是源码抽查，无法证明每一帧的显示结果。
- `:app:testGithubDebugUnitTest` 定向运行 54 类 361 项，失败、错误、跳过均为 0。首次运行下载 Android 15 测试依赖停滞，终止该测试进程后核对本地同版依赖的 SHA-512，通过临时 Gradle 初始化脚本将测试 JVM 的 `maven.repo.local` 指向 `D:/gradle-home/robolectric-m2` 重跑。未改全局配置。使用 PR 的 `com.xiaomanjun.sleepdownschedule.app.ui.home.*Test` 选中全部 9 个首页测试类。新增的 8 项覆盖停补课定位、删除选择、周数与日期边界、菜单收起和跳周退场。
- `:app:assembleGithubRelease` 通过 R8、资源处理、lintVital、打包与签名。R8 展开预编译规则后七个目录都存在对应项。GitHub 渠道版本仍为 2.0.5.2（43），`apksigner` 验证通过，两版签名证书一致。
- 两包各 684 个解压条目。Manifest、资源表、全部 190 个 `res/` 条目和 4 个原生库一致。差异在 `classes.dex`、两份 dexopt 配置、版本记录和两项 `META-INF/services` 注册的混淆名称。核对两版 DEX，注册目标和实现类均存在，类型关系相符。新包映射对应协程异常处理与 Android 调度器。
- 旧包对应 `9dad73a4`，到 `a91c2647` 只有文档变化。下列文件只保存在本机，构建输出会被下一次打包替换。

| 用途 | 本机路径 | SHA-256 |
| --- | --- | --- |
| 整理前 | `tmp/sleepdown-visual-before-a91c2647.apk` | `459ec40f9d9f666288b6dc2c518e514f90305d7d69229480105de880cf8e391c` |
| 整理后 | `app/build/outputs/apk/github/release/app-github-release.apk` | `ae3767092ece86fa7a685c0b385351e33494e36bf0daf2bb2b31220365510bfa` |

## 如何退回

各阶段按顺序累积。已在临时 Git 索引中从最新恢复点逐步反向应用每个提交的补丁，并逐次核对完整 Git 树。实际工作树未参与回退。查看恢复点可运行 `git for-each-ref --format="%(refname:short) %(objectname:short)" refs/sleepdown-recovery/home-state`。

以下 PowerShell 示例只适用于当前交接版本和干净的工作树。在新分支按从新到旧的顺序撤回，保留目录整理阶段。改用 `00-start` 可退回本轮开始时的版本。后续已有新提交时应先核对依赖。

```powershell
$target = 'refs/sleepdown-recovery/home-state/04-folders'
$tip = 'refs/sleepdown-recovery/home-state/08-handoff'
if (git status --porcelain) { throw '先保留当前未提交改动' }
if ((git rev-parse HEAD) -ne (git rev-parse $tip)) { throw '先核对后续提交' }
git switch -c codex/home-state-rollback
if ($LASTEXITCODE) { throw '未创建回退分支' }
git revert --no-commit "$target..$tip"
if ($LASTEXITCODE) { throw '检查冲突，或用 git revert --abort 中止' }
git diff --cached --exit-code $target --
if ($LASTEXITCODE) { throw '回退结果与目标树不同' }
git commit -m 'revert: return home state to the selected checkpoint'
```

## 真机复验重点

在相同课表、壁纸和字体设置下分别观察凝光与液态玻璃。

1. 日视图打开三点菜单并跳周，确认菜单收起后才出现弹窗，退场后进入选中的周。再试取消、快速设置、多课表管理和横屏侧栏。
2. 连续滑动日期和周数，拖动行高滑杆，返回今天或本周。留意表头、课程卡片、壁纸与玻璃有无闪动或错位。
3. 从普通卡片和重叠课程进入停补课编辑，核对原课程和周次。取消删除后换一门课再次打开，确认选中范围正确。

本轮未安装、未逐帧比对真机画面、未测量启动速度，未推送或发布。
