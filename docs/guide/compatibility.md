# 兼容要求与运行期降级

## 工具链与 SDK 基线

| 模块 | `minSdk` | `targetSdk` | `compileSdk` | 说明 |
| :--- | :---: | :---: | :---: | :--- |
| `:app`（主应用） | `26`（Android 8.0） | `36` | `37.2` | 统一发行版本 `com.xiaomanjun.sleepdownschedule` |
| `:sleepdown-coui` | `26` | — | `37.2` | 兼容低版本降级渲染，完整光效按 API 门控 |
| `:benchmark` | `28` | `36` | `37.2` | 性能基准与启动配置 |
| `:sleepdown-backdrop` | `26` | — | `37` | 跨视效共享背景采样引擎 |
| `:coloros-wakeup-proxy` | `33`（Android 13） | `36` | `36` | 可选 ColorOS 独立课程组件 |
| `:schedule-domain` / `:agent-runtime` | Pure JVM（Java 17） | — | — | 无 Android SDK 依赖，可独立单测 |

## 统一功能启用与降级策略

项目不再区分 `github` 与 `store` 构建渠道，**所有核心与增强能力默认开启**，由各自运行时的系统版本与设备能力检测平滑启用或降级：

| 能力 | 运行期启用条件 | 不支持设备行为 |
| :--- | :--- | :--- |
| **凝光（COUI-Kit）** | Android 14+（API 34+）启用完整光效，API 33+ 启用渐进模糊 | 自动降级至液态玻璃或纯色/渐变渲染，保留 COUI 几何与交互 |
| **液态玻璃（Liquid Glass）** | Android 13+（API 33+）完整 AGSL 折射与 COUI-Kit 渐进模糊 | API 26–32 自动平滑回退至纯色/渐变表面 |
| **实时更新通知胶囊** | Android 16+（API 36+）且已授权 `POST_PROMOTED_NOTIFICATIONS` | 回退至标准/增强课程通知 |
| **厂商实验通知联动**（ColorOS 流体云 / 荣耀 YOYO / 小米超级岛） | 运行期识别对应厂商系统环境后显示入口，由用户按需开启 | 其他品牌设备自动隐藏，不产生额外后台开销 |
| **金标 `SharedViewKit` 跨页转场** | 设备能力查询通过 + 远程配置与路线白名单放行 | 自动回退至标准系统/Legacy 转场（诊断对比可传 `-Psleepdown.sharedViewKitTest=false`） |

## 从旧包名 `v1.1.5` 迁移

`v1.1.5` 及更早版本使用历史包名 `com.example.courseschedule`，无法直接覆盖安装到当前包名 `com.xiaomanjun.sleepdownschedule`：

1. 在旧版 `v1.1.5` 中导出 `.sleepdown` 本地备份（`BackupFormatV1`）。
2. 安装新版 `com.xiaomanjun.sleepdownschedule`。
3. 在新版「设置 → 备份与恢复」中导入该 `.sleepdown` 文件，核对课表、作息与提醒无误后再卸载旧版。
4. API Key、WebDAV 密码与教务会话不包含在 `.sleepdown` 中，需在新版重新配置。
