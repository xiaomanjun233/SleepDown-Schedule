# 提醒、勿扰、小组件与厂商联动

## 1. 提醒与实时活动

实现位于 `core/notification/`、`domain/notification/` 与 `feature/reminder/`：

- **多类型提醒**：覆盖课前提醒、上课中状态、次日睡前预告、**考试提醒**（独立开关与考前提前时间）以及**待办提醒**（全局默认提前时间 + 单条待办独立开关与提前时间）。
- **精确时间源**：全部提醒、小组件与日历导出均以课程实际时刻（含自定义时间与调休作息）计算。
- **Android 16+ 实时更新**：支持 `POST_PROMOTED_NOTIFICATIONS` 原生系统实时活动胶囊。

## 2. 课程自动勿扰（`AutomaticZenRule`）

- 优先沿用应用自有 `AutomaticZenRule`（在 `MainActivity` 声明系统配置入口）按上下课时间自动切换勿扰模式，无授权时引导系统权限页；支持联动控制媒体音量并在下课恢复（保留课中用户手动调整值）。

## 3. 桌面小组件与在线节日装扮

- **多尺寸小组件（`feature/widget/`）**：提供今日课程、今日/明日、方形与周课表小组件，按 host 实测尺寸生成完整 `RemoteViews` 且背景与文字共用同一坐标系；支持独立壁纸取景、缩放、模糊与亮度。
- **动态应用图标（`AppIconManager`）**：以 `AndroidManifest.xml` 中已注册的 Launcher Activity Alias 映射为准，切换时保证最终仅启用一个目标并同步刷新通知与小组件图标。
- **在线节日装扮（`data/festive/`、`ui/festive/`）**：遵循双层同意门控（全局隐私政策同意 + 用户主动开启节日装扮），同意前零网络请求；支持 Gitee/GitHub 双源回退、SHA-256 校验、原子磁盘缓存与 30 天过期清理。

## 4. 厂商实验通知联动（按设备能力自动门控）

全部厂商联动能力默认内置，仅在识别到对应厂商系统环境后于设置中展示，不支持的设备自动隐藏并降级：

- **ColorOS 流体云 / 小布课程卡片（`:coloros-wakeup-proxy`）**：
  - 因 ColorOS 系统课程卡片白名单仅识别包名 `com.suda.yzune.wakeupschedule` 与对应 Provider，该可选组件沿用兼容包名打包（与正版 WakeUp 互斥，安装前明确提示用户）；
  - `WakeUpProxyProvider` 严格限制调用方：`query()` 仅放行系统应用（`uid < FIRST_APPLICATION_UID` 或 `FLAG_SYSTEM` / `FLAG_UPDATED_SYSTEM_APP`）、自身包及同签名 SleepDown；`call("refresh")` 仅放行同签名 SleepDown；`call("expire")` 仅放行自身或同签名 SleepDown。
- **小米超级岛（`platform/xiaomi/`）**：基于可选 Shizuku（MIT）授权提供焦点通知体验，无授权不影响主应用功能。
- **荣耀 YOYO 建议**：按设备能力提供对应适配入口。
