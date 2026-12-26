# 数据持久化与备份

## 1. 本地存储边界

SleepDown 遵循本地优先（Local-First）原则，不同敏感级别的数据分层存储：

| 数据类别 | 存储位置 | 加密与备份隔离 |
| :--- | :--- | :--- |
| 课表、课程、作息方案、提醒、AI 对话 | Room 主库 `course_schedule.db` | 本地私有目录；通过系统备份规则排除出 Android 云备份，由 `.sleepdown` / WebDAV 显式备份 |
| 校园生活账号凭据与本地缓存 | `SharedPreferences("campus_pack_credentials")`、`filesDir/campus/` | 凭据经 `AndroidKeyStore` AES-256-GCM 加密；凭据与成绩/考试本地缓存均排除出系统云备份，凭据不进 `.sleepdown` |
| 自有 AI API Key、历史与附件 | `SharedPreferences("ai_import_settings" / "ai_import_history")`、`filesDir/ai_import_history/`、`filesDir/agent_attachments/` | API Key 经 `AndroidKeyStore` AES-256-GCM 加密（`AiApiKeyCipher`）；均排除出系统云备份，密钥不进 `.sleepdown` |
| 教务自动刷新绑定与登录历史 | `SharedPreferences("auto_refresh_schedule" / "edu_login_history")` | `AndroidKeyStore` AES-256-GCM 加密；排除出系统云备份，不进 `.sleepdown` |
| WebDAV 凭据与 ChatGPT OAuth 令牌 | `noBackupFilesDir` | 硬件/应用私有加密存储，天然不参与系统云备份，不进 `.sleepdown` |
| 反馈身份令牌与随机安装编号 | `SharedPreferences("feedback_identity" / "sleepdown_installation_analytics")` | 排除出系统云备份，避免跨机克隆身份令牌或同一 `installationId` |
| 可重拉取的在线缓存与升级前快照 | `filesDir/{shiguang_warehouse,aidock_warehouse,festive}/`、`noBackupFilesDir/database-upgrades/` | 在线仓库与装扮缓存排除出系统云备份；升级快照采用[校验、去重与保留策略](course-time-model.md) |

若本机仍有加密数据但读取失败，校园账号页会提示重新登录，AI 设置页会提示重新填写密钥。退出设置时保留不可读的旧密文，主动清除或重新填写仍走原入口。系统备份未带回凭据时，需要在新设备上重新配置。

## 2. Android 系统云备份排除规则

`AndroidManifest.xml` 显式声明：

- Android 12+：`android:dataExtractionRules="@xml/data_extraction_rules"`
- Android 8–11：`android:fullBackupContent="@xml/backup_rules"`

两份规则均排除全部 `AndroidKeyStore` 加密偏好（`campus_pack_credentials.xml`、`ai_import_settings.xml`、`auto_refresh_schedule.xml`、`edu_login_history.xml`）、反馈令牌与安装编号（`feedback_identity.xml`、`sleepdown_installation_analytics.xml`）、AI 导入记录与附件（`ai_import_history.xml`、`filesDir/ai_import_history/`、`filesDir/agent_attachments/`）、校园生活本地缓存（`filesDir/campus/`）、本地主库（`course_schedule.db*`）及可在线重拉取缓存（`filesDir/{shiguang_warehouse,aidock_warehouse,festive}/`）。

当本机密钥失效导致历史非空密文无法解密时，`CampusCredentialStore` 与 `AiApiKeyCipher` 会记录明确告警并提供不可读检测状态，`AutoRefreshScheduleStore` 与 `EduLoginHistoryStore` 也会输出告警日志，不再无声吞错。

## 3. `.sleepdown` 备份格式（`BackupFormatV1`）

- 编码与恢复入口位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/data/backup/` 与 `feature/backup/`。
- 涵盖全部多课表、课程（含自定义时刻、提醒、类型与待确认时间源）、共享作息库、调休规则、个性化与 AI 非敏感偏好。
- **严禁写入**任何自有 API Key、WebDAV 密码、ChatGPT OAuth 令牌与校园账号密码。
- 同时承载旧包名 `v1.1.5`（`com.example.courseschedule`）向现役包名迁移的完整恢复链路，任何字段变更必须保持向前/向后兼容。

## 4. WebDAV 自动同步

- 由 `feature/backup/webdav/WebDavAutomation.kt` 与 `WebDavBackupWorker` 驱动，直接与用户配置的 WebDAV 站点通信（不经 SleepDown 服务端）。
- 全部前台自动检查与后台 Worker 同步均受 `OnboardingConsentStore.hasPrivacyConsent` 门控：未同意隐私政策或撤回同意后不发起自动同步。
