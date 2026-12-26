# 隐私合规与安全边界

## 1. 隐私同意门控（`OnboardingConsentStore`）

应用内 `res/values*/legal.xml` 与[官网隐私说明](../../sleepdown-site/privacy.html)应同步反映实际发送的字段和触发条件。

- 首次使用和政策版本变化时需要明确同意。已完成旧版引导的设备只复核政策，原有课表和偏好保持不变。外部 ICS 和备份文件通过主入口检查同意，内部设置页面不向其他应用导出。
- 安装和日活统计独立选择，默认关闭。引导协议页和关于页共用同一偏好。关闭统计不影响配置刷新、共享脚本和免费 AI 额度校验，后两项按各自用途使用标识。注册与日活发送之间会再次确认统计授权。
- 后台天气、在线装扮、自动备份、更新检查和课表刷新在各自入口检查同意。天气启用且获得大致位置授权后，向小米天气和 Open-Meteo 同时请求，结果复用 30 分钟。
- 在线装扮在切换镜像、跟进签名链接、下载主题和素材时复核授权与开关。后台课表刷新在等锁后、请求学校数据前复核发起时的授权。WebDAV 自动任务在查询及上传前核对原授权、连接和对应开关，切换连接后丢弃旧任务的返回结果。
- 撤回同意会使本次授权失效，取消启动协程，尝试断开在途配置与统计请求。注册返回后再次检查，旧结果不会触发日活请求。已发出的请求不能追回。课表和设置保留。
- 共享教务脚本前复查同意状态，免费 AI 自动共享还会复查用户开关。共享请求包括学校、去掉查询参数与片段的页面地址、适配说明与编号、脚本、课程数量、安装编号、版本和平台。
- `FileProvider` 仅映射 `cacheDir` 下的 `shared_schedules/`、`updates/` 和 `webdav/`。系统备份与应用内导出分开管理，见[数据持久化与备份](data-and-backup.md)。

## 2. 教务 WebView 安全与国内高校兼容边界

- **文件域关闭**：`EduWebSecurity.configureEduImportSecurity()` 显式关闭 `allowFileAccess`、`allowContentAccess` 及 API < 33 的 `allowFileAccessFromFileURLs` / `allowUniversalAccessFromFileURLs`（全仓无任何 `file://` 页面加载）。
- 前台教务浏览器保留 HTTP、混合加载与第三方 Cookie，以支持旧教务站点和跨域登录。只有 WebView 支持多 Profile 且调用方指定独立 Profile 时才隔离会话。`EduSslErrorCoordinator` 会询问是否继续访问有证书错误的主机，允许记录限当前浏览器会话。
- **密码安全边界**：教务登录通过系统 `AutofillManager` 承载自动填充，桥接层不拦截、不持久化用户输入密码，不向 SleepDown 服务端上传教务账号凭据。

## 3. 构建供应链与远程脚本校验

- 应用内更新仅接受 HTTPS，禁止降级跳转。单页发行列表限制为 8 MiB，APK 限制为 256 MiB。主应用在下载成功通知前核对包名和当前签名集合，独立组件在设置页另行检查包名、元数据、签名及版本，完成通知只返回应用。
- **Gradle 构件校验**：
  - `gradle/wrapper/gradle-wrapper.properties` 锁定官方 `distributionSha256Sum`；
  - `settings.gradle.kts` 只允许从金标联盟 HTTP 仓库取得 `gsai.sdk:sharedview-kit:1.0.0.4`。
  - `gradle/verification-metadata.xml` 为该版本的 AAR 和 POM 固定 SHA-256，其他依赖组按当前信任规则放行。更新厂商依赖时应独立核对摘要。
- **远程教务脚本防污染**：
  - `ShiguangWarehouseUpdater` 与 `AiDockWarehouseUpdater` 校验脚本相对路径防穿越，并在写入缓存与执行前拦截 Gitee 防盗链页面及 HTML 错误页；
  - AI 仓库兼容旧索引缺少摘要的条目。非空摘要格式错误或别名字段冲突时跳过该条目。有效摘要同时用于下载和缓存内容校验。拾光仓库的索引摘要用于识别缓存版本。

## 4. 免费 AI 配置与 ColorOS 代理组件边界

- **免费 AI（既定架构取舍）**：因独立开发者后端不承担大规模多模态流式公网转发成本，每日免费 AI 保持“远程加密下发共享配置 + 客户端直连上游 + 服务端额度计数”模式；隐私政策如实说明现状，不作超出技术事实的防刷宣传。
- **ColorOS 独立课程组件（`:coloros-wakeup-proxy`）**：
  - 因 ColorOS 系统课程卡片仅识别固定白名单包名 `com.suda.yzune.wakeupschedule`，组件保留该兼容身份作为可选实验模块，安装前向用户明确提示与正版 WakeUp 互斥；
  - `WakeUpProxyProvider.query()` 仅放行系统调用方（`uid < FIRST_APPLICATION_UID` 或 `FLAG_SYSTEM` / `FLAG_UPDATED_SYSTEM_APP`）、组件自身及同签名 SleepDown 主应用，拒绝普通第三方应用读取课表；
  - `call("refresh")` 仅允许同签名 SleepDown 主应用，`call("expire")` 仅允许组件自身或同签名 SleepDown 主应用。
