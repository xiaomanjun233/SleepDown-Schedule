# 首页视觉架构拆分与验收

2026-12-15，分支 `codex/sleepdown-stability`。拆分前为 `7d061bb0`，应用代码截止 `2269e02b`，签名包记录的提交为 `9dad73a4`。本轮只在本地完成。目录和绘制关系见[项目结构](../architecture/PROJECT_STRUCTURE.md#首页的绘制与采样边界)。

## 评估

首页最大的风险是采样来源、录制时机和退出控制相互影响。壁纸的显示亮度、课程玻璃的输入、整页模糊和另一个窗口的截图需要各自的坐标与绘制阶段。把弹层放进它自己的来源会引发递归采样，把画面提前冻结会让预览或编辑停在上一帧。

| 检查项 | 本轮结果 | 剩余风险 |
| --- | --- | --- |
| 责任边界 | 根入口从 3,653 行到 1,927 行。新增 `app/ui/home/` 下 21 个文件，最大 216 行。玻璃实现、功能页面与系统转场后端原位保留。 | 根入口仍有助理动作、导航、导入、对话框和跨功能回调。 |
| 数据一致性 | 课表预览、管理页和快速设置沿用原有持久化流程。重叠课程与完整编辑器共用保存、删除范围的确认入口。 | 快速切换、跨周复制及切表时的异步回调仍需实机复验。 |
| 视觉边界 | 集中声明采样来源和帧有效性，区分实时绘制、记录新帧、首次冻结、复用冻结帧。 | 参数较多，尤其是包含 18 个输入的 `rememberHomeFrameKey`。新增影响页面像素的状态时要同步检查帧键和重录时机。 |
| 维护成本 | 涉及 24 个生产源码路径，净增 641 行，包含独立文件的导入、接口和类型声明。 | 拆分增加了调用边界。仍需关注重组、首帧延迟、原生控件复用和 GPU 采样成本，未做性能收益判断。 |

## 本地恢复点

引用前缀为 `refs/sleepdown-recovery/architecture/`。各阶段是连续提交，表中每一行表示该阶段完成后的状态。

| 引用后缀 | 提交 | 改动与首查位置 |
| --- | --- | --- |
| `00-start` | `7d061bb0` | 本轮开始前的工作树基线。 |
| `01-detail-motion` | `f4325bf7` | 移除无非空请求来源的页内详情覆盖层。保留 `DetailMotion.kt` 中复用的缓动、时长和模糊曲线，以及实际的跨 Activity 路线。 |
| `02-detail-capture` | `3d40442b` | 分离窗口几何、快速设置、管理页与详情捕获。保留输入法收起、保存、截取两个同级图层和回退流程。 |
| `03-glass-sources` | `675bf0d0` | 分离玻璃来源、屏幕坐标采样、叠层缩放模糊和阶段诊断。 |
| `04-scene-recording` | `021589f1` | 分离帧键、录制、回放、坐标冻结及管理页层级。 |
| `05-wallpaper-chrome` | `a830322a` | 分离壁纸、文字对比、课程配色、渐变、星期行和 Dock。 |
| `06-menu-handoff` | `6d40d4d4` | 分离按钮锚点、菜单显隐、回弹与目标窗口接管。 |
| `07-course-layers` | `c8d311d5` | 区分弹出菜单与编辑器会话，共用保存与删除确认入口。 |
| `08-page-scaffold` | `2269e02b` | 明确顶栏、壁纸、正文、次级页、导入浮层与 Dock 采样顺序。 |
| `09-pr-checks` | `9dad73a4` | 将本轮新增的三个测试类加入既有 PR 检查。 |
| `10-handoff` | 文档提交 | 本页、架构入口和交接。 |

### 如何回退

已用临时 Git 索引从最后的应用代码开始逐条反向应用补丁，逐步比对上一提交的完整 Git 树，八步均一致，最终恢复到 `7d061bb0`。验证时没有切换实际工作树。早期阶段被后续阶段引用时，按从新到旧的顺序退回到所需状态，避免在新版入口直接删除其依赖。

以下 PowerShell 示例适用于工作树干净、HEAD 仍为本轮交接提交时。示例在新分支撤回第 6 阶段及其后所有提交，保留至第 5 阶段。将目标改为 `00-start` 可完整撤回本轮。已有后续开发时，应先核对后续差异，避免一并撤销。

```powershell
$target = 'refs/sleepdown-recovery/architecture/05-wallpaper-chrome'
$tip = 'refs/sleepdown-recovery/architecture/10-handoff'
if (git status --porcelain) { throw '先保留当前未提交的改动' }
if ((git rev-parse HEAD) -ne (git rev-parse $tip)) { throw '当前 HEAD 已变化，先核对后续提交' }
git switch -c codex/home-visual-rollback
if ($LASTEXITCODE) { throw '未创建回退分支' }
git revert --no-commit "$target..$tip"
if ($LASTEXITCODE) { throw '检查冲突，或用 git revert --abort 中止' }
git diff --cached --exit-code $target --
if ($LASTEXITCODE) { throw '暂存内容与目标不一致' }
git commit -m 'revert: return home visuals to the verified checkpoint'
```

## 本地验证

- 每个应用代码阶段均通过 `:app:compileGithubReleaseKotlin`。最终架构检查覆盖 787 个生产文件，违规依赖和循环边均为 0。对照 `7d061bb0`，未改资源、Manifest、Room、数据协议、功能包、玻璃库、凝光平台和转场路由。
- 以移除不可达覆盖层后的 `f4325bf7` 为有效路径基线，核对 116 个数值或动画表达式的内容与出现次数、29 个入口的调用次数、8 组关键绘制或交接顺序及 8 个缩放采样源。旧路径移除了 `zIndex(259f)` 和 `zIndex(260f)`。这些是源码对照，无法证明实际像素一致。
- `:app:testGithubDebugUnitTest` 定向运行 50 类 334 项，失败、错误、跳过均为 0。新增 `HomeSceneRecorderTest`、`HomeMenuStateTest`、`HomeAppearanceTest` 共 8 项。覆盖缓存过期、移动期间禁录、冻结回放、菜单反向打开、按钮返回和状态栏亮度阈值。原有 `CoursePickerLayoutTest` 的 5 项 Compose 布局检查也已通过。
- `:app:assembleGithubRelease` 完成 R8、资源处理、lintVital 及签名。两版均为 `com.xiaomanjun.sleepdownschedule`，版本 2.0.5.2（43），签名证书一致。对比两包各 684 个解压条目，仅 `classes.dex`、两份 dexopt 配置和版本记录有变化。Manifest、资源表、190 个 `res/` 条目与 4 个原生库完全一致。
- 本地前后包路径与校验值见下表。对照包取自上一次构建，`35f9b090` 到 `7d061bb0` 的应用源码一致。文件位于构建输出及临时目录，不随 Git 保存。

| 用途 | 路径 | SHA-256 |
| --- | --- | --- |
| 拆分前 | `tmp/sleepdown-visual-before-7d061bb0.apk` | `986956f44602dbea6737a1dd0380d0e3d165185fbf05b272f3976bd895baae9b` |
| 拆分后 | `app/build/outputs/apk/github/release/app-github-release.apk` | `459ec40f9d9f666288b6dc2c518e514f90305d7d69229480105de880cf8e391c` |

## 视觉验收

本轮未安装、未在真机逐帧比对，未推送或发布。建议用同一设备、课表、字体和壁纸，在凝光与液态玻璃下分别观察。

1. 从日视图切到周视图、无界周视图和设置，再快速返回。看顶栏渐变、日期行、玻璃背景与 Dock 有无跳位或闪动。
2. 连续拖动壁纸亮度、模糊和课程卡片参数。看文字与状态栏图标是否稳定，松手时有无闪回旧壁纸。
3. 打开更多菜单后立即收回并反向打开。进入课程管理或教务导入再返回，看三点按钮是否重复、消失或错位。
4. 从重叠课程、快捷菜单和周视图空白处进入编辑，取消、跨周复制或选择保存范围，再打断退出。看卡片落点与表单保留。
5. 预览其他课表、取消、应用、新建，打开快速设置并在键盘展开时进入详细设置。看是否露出错误的背景、重复弹层或旧配置。
6. 下拉助理，切换横屏和大屏侧栏，核对背景缩放、裁切、手势与返回。留意中断动画后的第一帧。
