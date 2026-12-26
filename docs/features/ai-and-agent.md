# AI 助理与多模态导入

核心运行循环位于纯 JVM 模块 `:agent-runtime`，业务装配与多模态导入位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/` 与 `feature/ai/`。

## 1. 架构分层与统一管线

- **`:agent-runtime`**：纯 JVM 回合编排器（`AgentHarness`、工具回执、输入队列、思考/步骤流式事件），不依赖 Android SDK，可独立单测。
- **AI 课表导入链路**：严格遵循 `AI 识别 → ImportDraft → 本地 Schema/时间校验 → Preview 预览 → 用户确认 → Room 写入`；后台 transport / 前台服务（`AiImportForegroundService`）与解析规则分层，通知权限提醒不得阻断用户开始导入。
- **AI 助理入口**：全应用统一为「AI 助理」，覆盖日视图 `DayAgentCard` 与校园生活内嵌助理页（支持查询课表、作息、调休、天气及本地校园缓存；修改课表或设置前先生成确认计划）。

## 2. 多模态文件处理与格式修复

- 支持同批多图、表格与多页 PDF；PDF **优先在本地提取纯文字**，仅在无可选文字且当前模型支持识图时才按设置渲染为图片发送。
- **格式修复（Repair）**：复用当前 `provider` / `endpoint`，仅修复 JSON 格式与 Schema 偏差，**不重传原始文件、不重新 OCR**，最多重试 **3 次**并逐次本地校验。

## 3. 模型服务商、ChatGPT OAuth 与免费 AI

- **多服务商与 BYOK**：支持 OpenAI 兼容、DeepSeek、Kimi、通义千问、智谱、百度千帆、火山方舟、硅基流动、MiniMax、小米 MiMo 与自定义接口；自有 API Key 经 `AndroidKeyStore` 加密存储在本地并排除出系统云备份。
- **ChatGPT 账号登录**：仅在授权阶段开启临时本地回环（`127.0.0.1`）接收 `auth.openai.com` OAuth 回调，凭据加密保存在 `noBackupFilesDir`；请求强制校验官方推理端点且禁止跨源重定向。
- **每日免费 AI（客户端直连模式）**：通过 `SleepDownRemoteConfig` 获取远程配置，在本地计算 `ANDROID_ID` 单向 SHA-256 额度标识完成每日配额校验后直连上游接口；使用免费 AI 导课且开启自动共享时，保存课表后后台仅提交不含个人数据的页面解析规则（可随时在 AI 设置关闭并切换自有 API）。
