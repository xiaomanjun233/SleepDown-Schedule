<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/icon-dark.png" />
  <source media="(prefers-color-scheme: light)" srcset="docs/images/readme/icon-light.png" />
  <img src="docs/images/readme/icon-light.png" width="108" height="108" alt="SleepDown 课程表" />
</picture>

# SleepDown 课程表

**基于 Jetpack Compose 构建的双视效（凝光 × 液态玻璃）与 AI 智能 Android 课程表**

<p>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/releases">
    <img src="https://img.shields.io/github/v/release/xiaomanjun233/SleepDown-Schedule?include_prereleases&style=flat-square&logo=github&label=Release&color=007AFF" alt="GitHub Release" />
  </a>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/stargazers">
    <img src="https://img.shields.io/github/stars/xiaomanjun233/SleepDown-Schedule?style=flat-square&logo=github&label=Stars&color=F59E0B" alt="GitHub Stars" />
  </a>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/network/members">
    <img src="https://img.shields.io/github/forks/xiaomanjun233/SleepDown-Schedule?style=flat-square&logo=github&label=Forks&color=10B981" alt="GitHub Forks" />
  </a>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/releases">
    <img src="https://img.shields.io/github/downloads/xiaomanjun233/SleepDown-Schedule/total?style=flat-square&logo=github&label=Downloads&color=6366F1" alt="GitHub Downloads" />
  </a>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/commits/main">
    <img src="https://img.shields.io/github/last-commit/xiaomanjun233/SleepDown-Schedule?style=flat-square&logo=git&label=Updated&color=0EA5E9" alt="Last Commit" />
  </a>
  <a href="https://github.com/xiaomanjun233/SleepDown-Schedule/issues">
    <img src="https://img.shields.io/github/issues/xiaomanjun233/SleepDown-Schedule?style=flat-square&logo=github&label=Issues" alt="GitHub Issues" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  <a href="LICENSE.md">
    <img src="https://img.shields.io/badge/License-Source--Available%201.1-EA580C?style=flat-square" alt="License" />
  </a>
  <a href="https://sleepdownschedule.cn">
    <img src="https://img.shields.io/badge/Website-sleepdownschedule.cn-007AFF?style=flat-square&logo=googlechrome&logoColor=white" alt="Official Website" />
  </a>
  <a href="https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases">
    <img src="https://img.shields.io/badge/Gitee-%E5%8F%91%E8%A1%8C%E7%89%88-C71D23?style=flat-square&logo=gitee&logoColor=white" alt="Gitee Releases" />
  </a>
  <img src="https://img.shields.io/badge/QQ%E4%BA%A4%E6%B5%81%E7%BE%A4-1108032519-12B7F5?style=flat-square&logo=tencentqq&logoColor=white" alt="QQ 交流群 1108032519" />
</p>

<p>
  <a href="#界面预览">界面预览</a> ·
  <a href="#核心特性">核心特性</a> ·
  <a href="#版本与下载">版本与下载</a> ·
  <a href="#获取与构建">获取与构建</a> ·
  <a href="#按功能找代码">按功能找代码</a> ·
  <a href="#star-history">Star History</a> ·
  <a href="#许可证">许可证</a>
</p>

</div>

---

> [!IMPORTANT]
> 本仓库是**源码可见项目，并非 OSI 定义的开源项目**。允许个人、非商业地克隆、编译和修改；对外提供任何修改版项目、源码、APK/AAB、应用或服务时，必须至少同步公开可查看/下载的对应源代码，并在发布页面和 App 内显著注明原作者 `xiaomanjun233`、原项目链接及“非官方修改版”，不得冒充原创或官方版本。仅发布二进制、反编译代码、私有/付费/受邀源码或不完整补丁均不符合要求。完整条款见 [SleepDown 署名非商业、源码可见许可 1.1](LICENSE.md)。

**SleepDown 课程表** 是一款面向日常学习的原生 Android 课程表应用。从导入整学期课程、管理多套作息与调休、查看日/周视图，到接收课前提醒、桌面组件与 AI 今日助理，均在同一个应用中完成。无需注册账号，课表、设置、壁纸与助理记忆默认保存在设备本地。

2.0 系列引入全新的 **凝光 × 液态玻璃双视效体系**，重构全部设置页与核心交互，支持跨品牌 Android 14+ 凝光材质、莫奈（Monet）HCT 壁纸个性化取色、重叠课程自由排课与堆叠展开、双仓库教务适配及多模态 AI 课表导入，并针对手机、平板与横屏大屏做了独立自适应布局。

## 界面预览

> 以下截图均来自 **SleepDown 2.0.5.1**（Pixel 10 Pro，默认凝光视效、无第三方壁纸）：

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/readme/v2-week-light.jpg" alt="周视图（浅色凝光）" /><br /><sub>周视图 · 浅色凝光与重叠角标</sub></td>
    <td align="center" width="33%"><img src="docs/images/readme/v2-day-light.jpg" alt="日视图（浅色凝光）" /><br /><sub>日视图 · 实时课态与今日助理</sub></td>
    <td align="center" width="33%"><img src="docs/images/readme/v2-week-dark.jpg" alt="周视图（深色凝光）" /><br /><sub>周视图 · 深色凝光材质</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/images/readme/v2-personalize.jpg" alt="首页个性化设置" /><br /><sub>首页个性化面板</sub></td>
    <td align="center" width="33%"><img src="docs/images/readme/v2-edu-import.jpg" alt="教务系统导入" /><br /><sub>教务导入 · 拾光与 AI 脚本库</sub></td>
    <td align="center" width="33%"><img src="docs/images/readme/v2-settings.jpg" alt="COUI 重构设置页" /><br /><sub>COUI 设置页与悬浮搜索</sub></td>
  </tr>
</table>

## 核心特性

### 凝光 × 液态玻璃双视效与动效

* **双视效引擎**支持基于 COUI-Kit 的**凝光**和**液态玻璃**。Android 14 及以上设备可跨品牌切换，两种外观覆盖悬浮 Dock、按钮、开关、滑条、分段控件和课程卡片。旧系统使用液态玻璃，保留已选偏好。
* **莫奈个性化取色**：基于 Google Monet HCT + Score 算法从壁纸提取深浅统一、克制鲜亮的控件强调色；无壁纸时保持纯净系统蓝，可在「通用设置」一键开关。
* **流畅连续动效**：支持首页甩尾切页、渐变模糊顶栏、软件圆角展开入场、轻量化离线预热以及兼容设备上的金标联盟 `SharedViewKit` 无缝转场。
* **手机与大屏自适应**：平板与横屏模式采用可收展侧栏、顶部标签与双栏设置/导入布局，而非简单拉伸手机界面；应用图标支持浅色、深色或跟随系统切换。

### 多课表、多作息与自由排课

* **完整课表模型**：支持多课表、日视图与周视图、一键回今天/回本周、自定义每周起始日（周一/周日）、单双周、自定义上课时刻、教师、地点与备注，并支持「开启新学期」复用原课表作息。
* **多套日期作息与特殊课程**：单张课表可配置常规作息及多套按日期生效的作息方案，支持午休等特殊课程、节假日与调休导入预览；周视图在临时课时自动切换实际时间并高亮当前节次。
* **重叠课程自由排课（2.0.4+）**：取消课程时间冲突硬拦截，周视图编辑状态下支持直接拖动/拉伸叠放；同一时段多门课程自动叠堆并显示「N门」角标，点击可平滑展开时间轴卡片页横向翻阅与编辑。
* **便签式课程管理**：直观展示每门课的教师、地点与多段安排，支持长按多选删除与单条安排侧滑删除。

### 全渠道导入与双教务适配仓库

* **统一导入入口**：首页 `+` 号进入统一导入页，可左右切换「常规导入」与「教务系统导入」。
* **双源在线教务适配库**：在线拉取并缓存 [拾光仓库](https://github.com/ShiGuangSchedule/shiguang_warehouse) 与 [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) 共用的 **AI 教务脚本仓库**（带「AI 生成」标识，不内置上游索引包体），支持 GitHub / Gitee 仓库源快速切换与悬浮搜索。
* **教务自动刷新**：支持为指定课表绑定学校与已登录会话，手动或周期检查课表变更，通过差异确认弹窗逐项勾选应用。
* **多格式口令与文件导入**：直接解析 SleepDown 云端短口令、WakeUp / 星链口令、本地 `.ics` 与课表 JSON；其余图片、表格、PDF 材料交由 AI 识别并统一进入预览确认后再写入。

### AI 今日助理与多模态处理

* **多模态文件与连续对话**：支持在导入页和今日视图上传多张图片、表格与多页 PDF，执行中可随时补充要求或排队编辑待发消息；支持 OpenAI、DeepSeek、小米 MiMo、ChatGPT 账号及自定义兼容接口。
* **AI 教务导入**：自动读取当前教务页面与接口线索生成适配脚本，校验通过后可直接保存本地并共享复用。
* **可控的本地记忆**：今日助理可查询课表、作息、教学周、调休与天气，修改课程或设置前先给出确认计划；对话与长期记忆均存于本机，支持随时查看、编辑与关闭。

### 提醒、桌面组件与数据安全

* **智能课前提醒与勿扰**：按课程实际时刻与日期作息精准触发，支持实时活动倒计时与上课自动静音/震动（含媒体音量联动并在下课自动恢复）；支持按设备能力自动启用 OPPO/一加/realme 流体云、荣耀 YOYO 建议与小米超级岛实验入口。
* **高度可定制桌面组件**：提供多尺寸今日课程与今日助手组件，独立调节背景、取景、缩放、模糊与亮度。
* **本地优先与多方式备份**：全部核心数据保存于本地 Room 数据库；支持 `.sleepdown` 备份文件（BackupFormatV1）与 WebDAV 同步，API Key 与教务凭据不写入普通备份。

## 版本与下载

* **包名（applicationId）**：`com.xiaomanjun.sleepdownschedule`（最低支持 Android 8.0 / API 26，目标 SDK 36）
* **当前主线版本**：**`2.1.1`**（`versionCode 45`），唯一持续开发分支为 `main`
* **官方下载渠道**：[GitHub Releases](https://github.com/xiaomanjun233/SleepDown-Schedule/releases) · [Gitee 发行版](https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases) · [官方网站](https://sleepdownschedule.cn)
- **统一发行基线**：应用不再区分 `github` / `store` 渠道，所有能力（含厂商通知联动、金标 `SharedViewKit` 转场与自更新）默认全开，并在运行时按设备能力自动启用或优雅降级。详细说明见 [兼容要求](docs/guide/compatibility.md) 与 [更新记录](CHANGELOG.md)。

<details>
<summary><b>从旧包名 v1.1.5（com.example.courseschedule）迁移</b></summary>

旧包名 `com.example.courseschedule` 下的 `v1.1.5` 为历史身份最终版本，因 Android applicationId 机制无法直接覆盖安装新包：

1. 在 `v1.1.5` 中导出 `.sleepdown` 备份文件。
2. 安装新包 `com.xiaomanjun.sleepdownschedule`。
3. 在新版本「设置 → 备份与恢复」中恢复 `.sleepdown` 备份，核对课表、作息与提醒。
4. 如有需要，重新配置 AI API Key 或教务登录会话；确认无误后再卸载旧版。

</details>

## 获取与构建

```bash
# GitHub
git clone https://github.com/xiaomanjun233/SleepDown-Schedule.git

# Gitee
git clone https://gitee.com/xiaomanjun233/SleepDown-Schedule.git
```

### 开箱即用的本地构建

所有内置模块（`:sleepdown-coui`、`:sleepdown-backdrop`、`:schedule-domain`、`:agent-runtime`）均随本仓库直接提供，克隆后即可使用 Gradle Wrapper 直接构建（需要 JDK 17 与 Android SDK）：

```powershell
# Debug 打包（无需 Release 签名）
.\gradlew.bat assembleDebug --console=plain --no-parallel --max-workers=2

# 架构边界与中英文资源检查
python scripts/check_architecture.py
python scripts/check_localization.py
```

> Release 签名配置位于仓库外，不会随源码分发。详细构建步骤见 [快速开始](docs/guide/getting-started.md)，第三方模块来源与许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 项目结构

### 按功能找代码

从下面的中文链接可以直接打开对应目录。只看某个页面时先找 `feature`，要看几个页面怎么一起显示、切换或退出时再找 `app/ui`。

| 想找什么 | 从这里进入 |
| --- | --- |
| 首页、今天、本周 | [首页总入口](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ScheduleAppUi.kt) · [页面与日期](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/page/) · [日视图](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/) · [周视图](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/week/) |
| 停课、补课和每日课程 | [日周课程计算](app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/ScheduleDisplayCourses.kt) · [已结束课程与明日预告](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayCourseStatus.kt) · [单日和双日列表](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/day/DayScheduleList.kt) |
| 三点菜单、跳周、横屏分栏 | [菜单动作与返回](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/menu/) · [分栏导航](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/) · [弹层动效](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/overlay/) |
| 底栏、侧栏和日周切换 | [切换规则](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeTabNavigation.kt) · [侧栏操作](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeSidebarHost.kt) · [底栏外观](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/appearance/HomeDock.kt) |
| 从首页导入课表 | [打开导入页](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeImportRoute.kt) · [确认与重试](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeImportSubmission.kt) · [显示新课表](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/page/HomeImportReveal.kt) |
| 壁纸、配色、顶栏和底栏 | [首页外观](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/appearance/) · [个性化面板](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/home/personalization/) · [壁纸处理](app/src/main/java/com/xiaomanjun/sleepdownschedule/core/wallpaper/) |
| 凝光和液态玻璃 | [切换外观](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/ProvideVisualEffects.kt) · [凝光](app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/) · [液态玻璃](app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/) · [共享背景采样](app/src/main/java/com/xiaomanjun/sleepdownschedule/backdrop/) · [底层渲染引擎](sleepdown-backdrop/) |
| 校园生活 | [控制中心与二级页](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/campus/) · [缓存与凭据](app/src/main/java/com/xiaomanjun/sleepdownschedule/data/campus/) · [领域与解析](app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/campus/) |
| 绘制、动画和系统交互 | [首页绘制与缓存](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/scene/) · [跨页面转场](app/src/main/java/com/xiaomanjun/sleepdownschedule/transition/) · [ColorOS 状态栏回顶](app/src/main/java/com/xiaomanjun/sleepdownschedule/platform/coloros/) |
| 课程卡片、编辑和删除 | [卡片](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/card/) · [首页点击与弹窗](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/course/) · [编辑器](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/editor/) · [课程管理](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/course/management/) |
| 多课表预览、切换和管理 | [首页切换与快速设置](app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/) · [课表选择器](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/) · [管理页](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/manager/) |
| 导入、教务刷新和助手 | [导入课表](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/) · [教务刷新](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/autorefresh/) · [今日助手](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/) · [助手操作顺序](app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/agent/AgentPlanSequence.kt) |
| AI 配置、识别与补充消息 | [共用模型与传输](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/ai/) · [导入与排队修改](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportWorkflow.kt) · [修改未确认的草稿](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/draftrevision/) · [助手操作校验](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/AgentActionValidation.kt) |
| 设置、提醒和桌面组件 | [设置](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/settings/) · [提醒](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/reminder/) · [小组件](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/widget/) · [厂商实验功能](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/experimental/) |
| 公共控件和图标 | [弹窗、选择器等控件](app/src/main/java/com/xiaomanjun/sleepdownschedule/ui/designsystem/) · [应用资源](app/src/main/res/) |
| 排课规则、保存和备份 | [日期与节次](app/src/main/java/com/xiaomanjun/sleepdownschedule/domain/schedule/) · [读写课表](app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/) · [数据库与迁移](app/src/main/java/com/xiaomanjun/sleepdownschedule/data/local/) · [备份恢复](app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/backup/) |

### 怎样看文件路径

[应用源码](app/src/main/java/com/xiaomanjun/sleepdownschedule/)、[本地测试](app/src/test/java/com/xiaomanjun/sleepdownschedule/) 和 [设备测试](app/src/androidTest/java/com/xiaomanjun/sleepdownschedule/) 分别在 `app/src/main`、`app/src/test`、`app/src/androidTest` 下。路径中重复的 `java/com/xiaomanjun/sleepdownschedule` 对应应用的包名，从它后面开始看就能找到功能。例如 `feature/schedule/autorefresh` 是教务刷新，同一路径出现在 `androidTest` 中就是它的设备测试。

[数据库结构记录](app/schemas/) 中的 [53.json](app/schemas/com.xiaomanjun.sleepdownschedule.AppDatabase/53.json) 描述第 53 版数据库结构。[自动检查和构建](.github/workflows/) 由 GitHub 执行。想了解更多模块边界与文档索引，可查 [文档中心](docs/README.md) 和 [项目结构与模块边界](docs/architecture/project-structure.md)。

### 仓库目录

```text
CourseSchedule/
├── app/
│   ├── src/main/java/com/xiaomanjun/sleepdownschedule/
│   │   ├── app/                       # entrypoints 系统入口、state 顶层状态、ui 页面装配
│   │   ├── model/                     # 跨功能共享数据模型
│   │   ├── data/                      # Room、连续迁移、数据读写与偏好
│   │   ├── domain/                    # 课程、作息、排课和提醒等规则
│   │   ├── core/                      # 身份、偏好、性能、壁纸、莫奈取色与通用 UI
│   │   ├── feature/                   # 首页、校园生活、引导、导入、AI 助理、提醒、小组件与设置
│   │   │   └── experimental/          # 厂商实验能力（流体云、超级岛、YOYO）
│   │   ├── glow/                      # 凝光，基于 COUI-Kit 绘制
│   │   ├── glass/                     # 液态玻璃组件、折射和渐进模糊
│   │   ├── backdrop/                  # 两套外观共用的背景采样和课程纹理
│   │   ├── ui/                        # 公共控件、弹层、Popup 与页面壳
│   │   ├── platform/coloros/          # ColorOS 状态栏点击回顶
│   │   ├── transition/                # 统一转场、金标 SharedViewKit 与无缝动画回退
│   │   └── *.kt                       # 稳定 Android 组件入口与兼容门面
│   ├── schemas/                       # 各版本 Room 数据库结构
│   ├── src/main/assets/               # 内置更新日志，教务适配器在线获取
│   ├── src/main/baseline-prof.txt     # 应用热路径 Baseline Profile
│   └── src/test/ / src/androidTest/   # 单元测试、Room 迁移与 UI 测试
├── sleepdown-backdrop/                # SleepDown 背景采样与液态玻璃引擎（:sleepdown-backdrop）
├── schedule-domain/                   # 纯 JVM 课表时间与日期规则模块（:schedule-domain）
├── agent-runtime/                     # 纯 JVM AI 工具循环与状态机模块（:agent-runtime）
├── coloros-wakeup-proxy/              # 可选 ColorOS 独立课程组件
├── third_party/coui-kit/              # 接入的 COUI-Kit 凝光组件库（:sleepdown-coui）
├── scripts/                           # 本地构建、ADB、架构与本地化检查脚本
├── benchmark/                         # Macrobenchmark 与 Baseline Profile 采集
├── sleepdown-site/                    # 独立官方网站与隐私政策源码（不参与 Android 构建）
├── docs/                              # 按 COUI-Kit 标准组织的开发文档（guide/architecture/visual/features）
├── CHANGELOG.md                       # 主线版本更新记录
└── THIRD_PARTY_NOTICES.md             # 第三方项目与许可证声明
```

## 技术栈

| 类别 | 主要实现 |
| --- | --- |
| UI 与设计体系 | Jetpack Compose、Material 3、`COUI-Kit`（`:sleepdown-coui` 凝光体系）、自研 `AppOverlayHost` 与 COUI 锚点 Popup |
| 图形与材质 | `:sleepdown-backdrop`（背景采样与折射）、RuntimeShader 渐进模糊、莫奈 HCT 取色、金标 `SharedViewKit` |
| 数据与持久化 | Room、KSP、Kotlinx Serialization、WorkManager、OkHttp / Okio（WebDAV） |
| 课表与校园导入 | Android WebView / Custom Tabs、PDF Renderer、ICS 解析、多模型 AI 工具链、校园功能包引擎 |
| 提醒与组件 | AlarmManager、Foreground Service、AutomaticZenRule、RemoteViews |
| 性能优化 | Macrobenchmark、Baseline Profile、预烘焙模糊金字塔与首启隐藏预演 |

## 第三方项目与致谢

* [ItosEO/COUI-Kit](https://github.com/ItosEO/COUI-Kit)：凝光视效、弹出菜单与公共设置组件基础，MPL-2.0（详见 [SLEEPDOWN_INTEGRATION.md](third_party/coui-kit/SLEEPDOWN_INTEGRATION.md)）。
* [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)：`:sleepdown-backdrop` 采样引擎与液态玻璃控件的上游起源，Apache-2.0（详见 [sleepdown-backdrop/README.md](sleepdown-backdrop/README.md)）。
* [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)：原设置与交互演进参考，仓库保留 3 枚转换后的矢量图标，Apache-2.0。
* [ShiGuangSchedule/shiguang_warehouse](https://github.com/ShiGuangSchedule/shiguang_warehouse)：教务系统适配资源，MIT。
* [RikkaApps/Shizuku-API](https://github.com/RikkaApps/Shizuku-API)（MIT）与 [Square OkHttp / Okio](https://github.com/square/okhttp)（Apache-2.0）。

完整引用范围与原始许可声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 文档与开发协作

欢迎提交 Issue、文档改进与 Pull Request。参与前请阅读 [LICENSE.md](LICENSE.md) 并保留第三方来源与真实署名。

| 文档 | 说明 |
| --- | --- |
| [快速开始](docs/guide/getting-started.md) | 本地构建环境、Gradle 命令、签名与 ADB 安装 |
| [兼容要求](docs/guide/compatibility.md) | Android 版本能力门槛、设备降级机制与旧包迁移 |
| [架构目录](docs/architecture/README.md) | 模块边界、课程时间模型、Room 迁移、备份与隐私安全 |
| [视觉与动效目录](docs/visual/README.md) | 公共设计系统、凝光 / COUI-Kit、液态玻璃与跨页转场 |
| [业务专题目录](docs/features/README.md) | 校园生活、教务导入、AI 助理与提醒/小组件/厂商联动 |
| [开发、CI 与发布规范](docs/guide/development-workflow.md) | 分支策略、CI 全量门禁、合并与双平台发布核对 |
| [文档维护规范](docs/guide/documentation-spec.md) | COUI-Kit 风格文档组织、命名规则与防死链约定 |
| [外部贡献指南](CONTRIBUTING.md) | Fork、本地验证与提 PR 流程 |
| [AI 协作约定与交接](AGENTS.md) | 协作原则与 [当前交接](docs/AI_HANDOFF.md) |
| [更新记录](CHANGELOG.md) | 主线正式版本摘要与历代变更 |

## Star History

<div align="center">
  <a href="https://www.star-history.com/#xiaomanjun233/SleepDown-Schedule&Date">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=xiaomanjun233/SleepDown-Schedule&type=Date&theme=dark" />
      <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=xiaomanjun233/SleepDown-Schedule&type=Date" />
      <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=xiaomanjun233/SleepDown-Schedule&type=Date" width="100%" />
    </picture>
  </a>
</div>

## 许可证

本项目采用 [SleepDown 署名非商业、源码可见许可 1.1](LICENSE.md)，**不是 OSI 定义的开源软件**。

* **允许**：个人、非商业地查看、克隆、编译、修改，以及在满足许可条件时分发修改版。
* **源码可见**：任何对外提供的修改版项目、源码、APK/AAB、应用或服务，均须同步公开足以检查与合理重建该修改版的对应源代码（公开 GitHub、Gitee 或同等公开页面均可）。
* **修改版标注**：须在发布页与 App 内显著注明“基于 SleepDown 修改”、原作者 `xiaomanjun233`、原项目链接与主要修改内容，并明确其非官方版本。
* **禁止**：移除或弱化署名、冒充官方版本、使用易混淆的名称/包名/图标，以及未经书面授权的商业使用。

仓库中引用的第三方代码与资源继续遵循其各自原始许可证，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
