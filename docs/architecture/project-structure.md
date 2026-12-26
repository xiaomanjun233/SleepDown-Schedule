# 项目结构与模块边界

## Gradle 模块划分

| 模块 | 路径 | 职责 |
| :--- | :--- | :--- |
| `:app` | `app/` | Android 主应用装配、Compose UI、Room 持久化与全部业务特性 |
| `:schedule-domain` | `schedule-domain/` | 纯 JVM 课程、周次、作息、调休与时间解析领域模型与规则（零 Android 依赖） |
| `:agent-runtime` | `agent-runtime/` | 纯 JVM AI 回合编排、工具状态机与消息队列运行时（零 Android 依赖） |
| `:sleepdown-coui` | `third_party/coui-kit/` | 内建 COUI-Kit（MPL-2.0）凝光组件、渐变模糊、菜单与弹窗底座 |
| `:sleepdown-backdrop` | `sleepdown-backdrop/` | 基于 Apache-2.0 演化的共享背景采样与渲染引擎（凝光与液态玻璃共用） |
| `:coloros-wakeup-proxy` | `coloros-wakeup-proxy/` | 可选 ColorOS 流体云/小布课程卡片独立兼容组件 |
| `:benchmark` | `benchmark/` | Macrobenchmark 与 Baseline Profile 生成工程 |

独立官网源码位于 `sleepdown-site/`，不参与 Android Gradle 构建。

## `:app` 包分层与依赖方向

主包根路径为 `com.xiaomanjun.sleepdownschedule`：

~~~text
app/            -> 装配入口（Application / MainActivity / 首页宿主编排）
feature/        -> 独立业务功能模块（home / course / importing / campus / ai / agent / settings / backup / widget / reminder ...）
ui/             -> 公共设计系统与跨特性复用控件（Dialog / Popup / Settings Scaffold）
glow/  glass/   -> 两大视觉效果平级实现（严禁互引，均消费 backdrop/ 与 core/）
backdrop/       -> 宿主背景采样适配层（封装 :sleepdown-backdrop 与 :sleepdown-coui 采样桥接）
transition/     -> 跨 Activity 转场与金标 SharedViewKit 门控
platform/       -> 厂商系统交互（小米超级岛 / ColorOS 桥接等，严禁反向被 core/visual 依赖）
data/           -> Room 数据库、偏好存储、备份与仓库实现
domain/ model/  -> 规则计算与数据模型（不依赖 data/ 与任何 UI 页面）
core/           -> 通用基础设施（隐私同意、远程配置、通知调度、性能策略、网络与工具）
~~~

### 自动化边界校验

仓库通过 `scripts/check_architecture.py` 在本地与 CI 强制执行以下不变量：

- `core` / `data` / `domain` / `model` 不得依赖任何 `feature.*`、`ui`、`glow`、`glass` 或 `app`；
- `glow`（凝光）与 `glass`（液态玻璃）严格平级、零互引，均不得依赖 `ui` / `feature` / `platform`；
- 业务与控件层不得直接创建 `LayerBackdrop` 或直接调用底层 `drawBackdrop`，必须通过 `backdrop/`、`glow/`、`glass/` 或 `ui/` 公共入口使用材质；
- `feature.agent` 与 `feature.importing` 通过 `feature.draftrevision` 与共享 `feature.ai` 解耦，禁止循环依赖；
- 全仓禁止任何层间或同级兄弟包循环依赖。

## 稳定外部契约（变更须评估兼容）

- **Android 组件 FQCN**：`MainActivity`、Launcher Activity Alias（`AppIconManager`）、桌面 Widget Provider、`CourseAlarmReceiver`、`CourseBootReceiver`、`ChatGptLoginService`、`AiImportForegroundService`、`AutomaticZenRule` 配置入口。
- **数据与协议标识**：包名 `com.xiaomanjun.sleepdownschedule`、Intent Action/Extra wire id、`BackupFormatV1` JSON Schema、Room 连续迁移链、`.ics` 与口令导入格式。
