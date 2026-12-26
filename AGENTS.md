# SleepDown Schedule 开发指南

本文件供人和各类 AI 编程助手共同使用，保留长期有效的协作原则、数据边界和交付方式。开始任务时完整阅读本文件，接续工作再读 [当前交接](docs/AI_HANDOFF.md) 并核对实际 Git 状态；其余文档按任务查阅，入口见 [docs/README.md](docs/README.md)。兼容与渠道关系见 [兼容要求](docs/guide/compatibility.md)，分支、CI 门禁、PR 与发布步骤统一见 [开发规范](docs/guide/development-workflow.md)，文档编写遵循 [文档维护规范](docs/guide/documentation-spec.md)，外部贡献见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 判断与执行

优先级：用户数据正确 → 功能稳定 → 性能与真实体验 → 代码美观。

- 先看工作树状态、相关代码和已有实现，再定位根因。修改范围由证据和用户目标决定；跨文件修复是正常选择，无需为日常实现反复请示。
- 用户当前明确要求可以调整已有功能、视觉参数和文档基线。“保持现有行为”约束的是任务外改动与纯结构重构，不能阻止本次要修的问题。
- 会话中已有的授权持续有效。“开 PR”包含为该 PR 提交、推送及后续更新；“打包安装”包含构建和覆盖安装。不要重复询问已经明确的事项。
- 只有缺少必要信息、超出授权、可能丢失用户数据或实质改变目标时才请求决定。一般实现风险说明后继续处理。
- 选择足以解决根因的简单方案。避免无关重构、机械拆文件、猜测性 fallback、无界重试和无决策价值的测试；确有必要的错误处理、抽象和验证由实际场景决定。
- 调试使用真实堆栈、状态、输入输出摘要与设备证据。实验尽量一次改变一个核心变量，错误在合适边界暴露，不以默认值掩盖失败。
- 复用已确认的结论，使用 `rg` / `rg --files` 定位，避免重复读取大文件。只有用户或更高层指令允许时才使用协作 Agent，并分配独立文件与清晰边界。

## 文档与事实来源

- 代码、构建配置、Manifest、数据库迁移和实际设备行为是当前实现的事实来源。文档中的历史版本、数量、路径和实验参数需要对照代码。
- 专项文档直接描述当前架构、模块边界与维护约定，遵循 [文档维护规范](docs/guide/documentation-spec.md)，禁止在 `docs/` 中堆叠带日期的单次排查报告或流水账；`docs/AI_HANDOFF.md` 保持 ≤120 行活页。
- 文档冲突先检查适用范围和证据，在授权范围内更新过时说明。不要为满足旧清单扩大本次修改。
- 长期规则只在所属规范中维护，其他入口引用它；当前分支、未完成事项和已获授权写入 `docs/AI_HANDOFF.md`（覆盖旧已完成记录）。交接中的授权是历史摘要，接手者须能追溯到用户指令，不能把文档本身当作新增授权。
- 目录与依赖：[project-structure.md](docs/architecture/project-structure.md)。`app` 负责装配，`feature` 负责功能，`domain/model` 负责规则与模型，`data` 负责持久化，`core` 负责通用能力；`core/data/domain` 不依赖具体功能页面。
- `glow/`（COUI-Kit 凝光）与 `glass/`（液态玻璃）平级，共用 `backdrop/` 的背景采样与 `:sleepdown-backdrop` 底层渲染模块。`platform/coloros/` 维护厂商系统交互，`transition/` 维护跨 Activity 转场。独立官网 `sleepdown-site/` 不参与 Android 构建；项目已移除 Miuix 依赖，无需任何外部补丁目录即可直接构建。

## 数据、隐私与兼容性

- 不主动清除或覆盖用户数据。数据库变更必须属于任务范围，并具备连续迁移、备份兼容与升级验证，不用清库绕过。
- 保持 Room、BackupFormatV1、SleepDown 口令、ICS、Widget、通知、AI 历史及已发布导入/恢复格式的兼容。确需改变协议时明确迁移方案。
- v1.1.5 的旧身份 `com.example.courseschedule` 通过导出 `.sleepdown` 后在新包恢复迁移；保留该链路。当前包名、版本、渠道、签名和 Room 版本读取实际配置。
- Android 组件 FQCN、Intent wire id、TransitionRoute 和兼容门面变更必须考虑已发布客户端与系统引用。
- `SleepDown-Server/` 是本地私有后端，其源码、产物、数据库、环境与管理配置不得暂存、提交、推送或上传。
- 密钥、签名配置、服务端凭据和可恢复的用户原始数据不进入仓库、日志或报告。诊断只保留必要摘要。

## 界面与性能

- 复用 [公共设计系统](docs/visual/design-system.md) 的 Dialog、Alert、Picker、QuickSheet 和 Popup。需要新的交互时扩展已有入口，按当前需求选择布局和动效。
- 适配窗口、安全区、字体比例、明暗主题与壁纸；不写单设备尺寸特例。视觉改动保留可访问性、可读性和完整交互。
- 页面完整 underlay 是 Backdrop producer，弹层 host 是后绘制的同级消费者，避免自采样、循环与域错配。业务组件通过公共控件或对应视效入口使用材质，不直接创建 `LayerBackdrop` 或调用 `drawBackdrop`。
- 有真实锚点的成熟 Morph 复用现有路线；无锚点弹层可使用公共中心动画。退出内容保留到动画完成，运动期临时 clip、RenderEffect 和 Offscreen 资源在稳定后释放。
- 周视图移动与缩放互斥，冲突退回和保存交接保持正确；课程编辑和多课表快速设置沿用各自保存语义。用户要求调整的外观和动画在对应路线内修改。
- 性能优化先定位 CPU、GPU、重组、采样、生命周期或缓存瓶颈。以同场景证据验证收益，避免无依据叠加缓存、模糊层或删除视觉效果。
- 液态玻璃实现与性能基线见 [liquid-glass.md](docs/visual/liquid-glass.md)，凝光与渐变模糊见 [glow-and-coui.md](docs/visual/glow-and-coui.md)，当前路径以代码为准。

## 专项链路（相关任务才查阅）

- 教务导入复用拾光官方 adapter → bridge → SleepDown UI，不重复维护学校协议。保留协议未知字段兼容、上游来源与许可证；当前使用的协议与索引读取代码和上游基线。
- WakeUp、星链和 SleepDown 口令共用既有入口及预览确认流程。教务缓存按实际失效需要更新。
- AI 导入保持 AI → ImportDraft → 本地校验 → Preview → 用户确认 → 数据库。后台 transport / Service 与解析规则分层；权限提醒不能阻止用户开始导入。
- 文件处理见 [ai-and-agent.md](docs/features/ai-and-agent.md)。支持 PDF 原件的接口直接接收文件，其他视觉模型接收页面图片，不在本机提取 PDF 文字。Repair 复用 provider/endpoint，只修格式及 schema，不重传文件、不重新 OCR，最多 3 次并逐次校验。
- 后台问题区分 Android 生命周期与 OEM 冻结策略；先确认 Service、socket、UID 和网络状态再改 transport。长期任务使用符合语义的 FGS 与通知，避免假保活、无限 wakelock 和无意义轮询。
- 课程勿扰优先沿用应用自有 AutomaticZenRule，无权限时引导系统授权。Launcher 切换以 Manifest 与 `AppIconManager` 的已有 alias 映射为准，最终仅启用一个目标，图标数量不在文档写死。
- Widget 按 host 尺寸生成完整 RemoteViews，背景与文字使用同一坐标系。节次分段只调整现有边界，不隐式改变课程编号、总节数或用户时间。
- 系统共享转场统一使用金标 SharedViewKit 能力查询与逐路线门控，原 Oplus 私有动画后端已退役。官网沿用既有部署链路，收费资源需明确授权。

## 工作树与 Git

- 默认 PowerShell，源码修改使用 `apply_patch`。只暂存本次文件，保留用户改动和任务外素材；不使用 `git reset --hard` 或 `git checkout --` 丢弃工作树。
- 代码在独立分支完成，默认 `codex/` 前缀。围绕用户目标组织 PR；同轮追加的问题保留可独立回退的提交边界，避免混入无关整理。
- `main` 是唯一持续开发基线；新普通功能从当前 `main` 派生短期分支，PR 目标为 `main`。历史 `develop`、`exp` 和 `-expN` 不再作为开发或发布入口，保留可追溯历史。项目采用统一单一发行版本，不再区分 `github` / `store` 渠道，全部功能默认启用并由各自设备能力检查与降级机制门控。分支收尾、CI 门禁、版本和发布规则见 [开发规范](docs/guide/development-workflow.md) 及 [兼容要求](docs/guide/compatibility.md)。
- **CI 绿灯底线**：PR 或 `main` 分支的 `PR checks`（含架构检查、本地化检查与全量 JVM 单测/SQLite 迁移测试）未通过前，禁止合并入 `main` 或发布正式版。
- 使用 Codex 时，GitHub 元数据操作使用自带 GitHub plugin，不使用 GitHub CLI；其他助手使用其环境可用且已获授权的 GitHub 集成或界面，如实说明能力缺口。Git 本身用于本地版本管理与已授权的 fetch/push。远端推送、PR、标签、发布和部署须在用户授权范围内；PR 授权不包含合并或 Release，不因更换助手重复索取已有授权。
- 用户已明确发布渠道偏好：GitHub 插件没有 Release 写入、二进制上传等所需能力时，直接使用本地 Git credential helper 中已有的 GitHub 凭据及既有发布脚本/官方 API，不使用浏览器登录或上传，不使用 GitHub CLI，也不重复询问是否允许复用本地凭据。Gitee 沿用本机已有凭据与发布链路。凭据只在内存中使用，不打印、不写入仓库、日志或交接；每次远端操作仍限于用户已授权的任务。
- 用户明确认定发布某个版本的 Release，即要求并授权完成对应 PR 的审查与合并，将确认的发布源码同步为最新 `main`，并清理上下游相关 PR。先核对实际发布源码、PR head、完整 diff 与检查结果，处理真实失败并保留发布提交祖先关系。已纳入或已被替代的 PR 记录依据后关闭，仍有独有改动的 PR 按新 `main` 核对剩余差异。若有实际阻塞，明确记录未完成项。
- 每次 Beta 发布同步更新应用内日志与发布页，保留本轮各 Beta 的独立日志；正式版发布时再归并本轮 Beta 内容，去重并移除已撤回的改动。日志使用产品语言，用户指定的文案优先。
- 不提交 `.gradle-user-home/`、`tmp/`、`sleepdown-promo/`、`ui.xml`、设备截图和临时验收图，除非用户明确指定。
- 删除或移动前确认精确目标；破坏性操作必须有授权，不删除任务外文件。

## 验证与安装

根据修改风险执行最小充分验证，不为局部改动无意义地重复全套任务：

- 默认按下表完成编译或打包；只有数据、时间规则、解析、状态机等存在实际回归风险时才运行相关测试。样式、文案和可逆的局部交互调整不追加机械测试，也不顺带运行无关套件。
- 删除已退役实现时清理对应旧测试；仍保护当前数据兼容或业务规则的测试应保留。过时测试引用不能成为每次开发反复扩大验证范围的理由。

| 修改类型 | 验证入口 |
| --- | --- |
| Kotlin / Compose | `compileReleaseKotlin` |
| 资源、Manifest、依赖、打包或用户要求安装 | `assembleRelease`（包含 Kotlin 编译） |
| 时间规则、解析、迁移、状态机 | 对应定向测试或真实场景验证 |
| 纯文档 | 检查内容与 diff，无需构建 |

默认环境及正式构建（入口使用 D 盘 Gradle 用户缓存 `D:\gradle-home`，TEMP/TMP 使用短路径 `D:/sd-tmp`）：

```powershell
$env:JAVA_HOME='D:\Android studio\JDK'
.\scripts\Invoke-AndroidBuild.ps1 assembleRelease --console=plain --no-parallel --max-workers=2
```

按机器内存减少 worker；避免同时运行多个高内存构建。开发可使用 `-Psleepdown.skipReleaseResourceShrink=true`，正式候选保留资源压缩、R8、lintVital、打包与签名。Release 签名位于仓库外。

构建默认启用金标 SharedViewKit 动画与全部能力，并在运行时按设备能力和现有路线门控自动降级。需要对照诊断时可显式传 `-Psleepdown.sharedViewKitTest=false`，普通交付不附加关闭参数。

本机 Android SDK 的 ADB 路径为 `D:\Android studio\AndroidSDK\platform-tools\adb.exe`。安装前主动寻找一切可用通道：优先项目 `5038`，同时检查现有 USB、`5037` 及其他正在运行的 ADB 服务、已配对无线调试和 mDNS 当前端点。默认 `5038` 无设备时继续查找，不因端口限制要求用户重复插线或重复授权；用户要求安装即包含使用已可用通道的授权。先核对目标型号、序列号、系统和服务端来源，多设备时确认目标，不把其他已配对设备当作待安装手机。项目命令显式指定实际 `-P <端口>` 与 `-s <设备>`，避免环境变量混用。

有线 USB 与无线调试都必须检查。`5037`、`5038` 是本机 ADB 服务端口，USB 不需要手机 IP 或无线端口；手机无线端点另行实时发现。不能把“已连接”默认理解为无线连接，也不能只查一个服务后就要求用户提供无线地址。

复用 `scripts/Invoke-Adb.ps1` 可固定 SDK 来源与 `5038` 通道；本机 PowerShell 7 / Windows PowerShell 5 的 `adb` 命令也转到该入口。入口通过 `server-status` 核对实际服务端程序和当前用户配对密钥目录；5038 被其他来源占用时，仅重启这条通道，确认 SDK 接管后才发送项目命令。只固定客户端路径或端口不能保证服务端来源正确。用户环境同时设置 `ANDROID_ADB_SERVER_PORT=5038`，供 Android Studio / DDMLib 识别同一端口；修改前已运行的程序需重启才会继承用户环境。连接结果以 `connected to` / `already connected to` 及后续设备状态为准，不能只凭原生 ADB 的退出码判断成功；该脚本将打印连接失败却返回 `0` 的情况修正为失败退出码。无线端口可能变化，优先使用已配对设备的 mDNS 服务发现当前端点，不固化旧手机端口。

查找顺序：用 `scripts/Invoke-Adb.ps1` 枚举首选 `5038` 的设备和 mDNS；无设备时，检查本机 `adb.exe` 进程及监听端口，用 SDK 客户端逐一查询现有服务的 `devices -l`、`server-status`，核对 USB 与已配对无线设备。不要为抢占 USB 停止 OPPO 互联或其他服务，不盲扫局域网或反复试历史无线端口；仅在可用通道均已检查、需要新授权/配对或目标不明确时询问用户。

用户要求安装时先枚举可用通道及设备，确认目标后使用 `adb -P <实际端口> -s <设备地址> install -r app/build/outputs/apk/release/app-release.apk` 覆盖安装签名 Release。默认不自动启动，除非用户要求。交接记录实际客户端、服务端、端口与目标，不把历史通道当作下轮的硬性要求。

只报告实际执行的验证；实机记录设备、系统、场景和结果。未执行项说明原因。完成回复简洁交代修改及原因、主要文件与影响、构建/测试和安装结果；面向用户的更新日志使用产品语言。
