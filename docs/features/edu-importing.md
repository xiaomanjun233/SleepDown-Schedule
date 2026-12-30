# 教务导入与多格式解析

实现位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/`。

## 1. 双源教务适配仓库

SleepDown 不重复维护学校私有协议，而是复用上游社区适配器并经统一桥接层进入预览确认：

- **拾光官方仓库（`ShiguangWarehouseUpdater`）**：复用 `ShiGuangSchedule/shiguang_warehouse`（MIT 许可），上游教务索引与学校 JS 脚本**不进入本仓库、也不打包进 APK**，完全由客户端按 Gitee / GitHub 源在线拉取 `school_index.pb` 与对应学校脚本并写入应用私有缓存（7 天自动增量刷新，支持手动刷新与切换源）。
- **AI 教务脚本仓库（`AiDockWarehouseUpdater`）**：与 NexioSchedule 共用 `edu-ai-dock` 仓库（双源自动回退，同样纯在线拉取并缓存），并与本地用户自建脚本（`LocalEduAdapterStore`）在选校列表统一合并展示。
- **安全与防污染校验**：
  - 严格校验脚本相对路径防目录穿越与非法 scheme；
  - 写入缓存与注入执行前拦截 Gitee 防盗链跳转页及 HTML 错误页；
  - AI 仓库按条目验证可选摘要，详细规则见[校验范围](../architecture/privacy-and-security.md)。
  - 保留协议未知字段兼容与上游来源许可证声明。

## 2. 内置教务浏览器与兼容边界

- WebView 支持多 Profile 且指定了独立 Profile 时才隔离教务 Cookie 与会话。系统 `AutofillManager` 提供密码管理器填充支持。
- 关闭未使用的 `allowFileAccess` / `allowContentAccess` / `allowUniversalAccessFromFileURLs`；
- 遇到不安全或缺失中级 CA 链的 HTTPS 证书时，通过 `EduSslErrorCoordinator` 弹出安全证书风险确认弹窗，由用户决定取消访问或**仅本次会话**放行该域名（按域名合并并发子资源回调，退出浏览器即清除信任并取消未决回调）；
- 为兼容高校内网站点和跨域 CAS/SSO 登录，前台浏览器保留 HTTP、混合加载与第三方 Cookie。自动化回归使用合成页面，覆盖请求限制、日志脱敏、异步回调归属、取消和 POST 转发。

## 3. 口令与文件导入

- 支持 **SleepDown 云端短口令**（15 分钟临时中转）、**WakeUp 口令**、**星链口令**、本地 **`.ics` 日历**与规范 **课表 JSON**。
- 所有来源均统一进入 `ImportDraft → 本地校验 → Preview 预览确认 → 写入数据库` 链路，绝不绕过预览直接覆盖用户课表。

## 4. 校园功能包

校园功能包独立于教务浏览器脚本，遵循 [edu-ai-dock 协议 v2](https://github.com/HaoZai000/edu-ai-dock/blob/main/campus-packs/docs/protocol.md)。网页登录、会话隔离、[拓展服务](https://github.com/HaoZai000/edu-ai-dock/blob/main/campus-packs/docs/extensions/services.md)和离线验收见[校园生活](campus-life.md)。课表同步沿用 SleepDown 的差异预览与用户确认。
