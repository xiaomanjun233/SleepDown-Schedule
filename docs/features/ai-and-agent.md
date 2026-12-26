# AI 助理与多模态导入

核心运行循环位于纯 JVM 模块 `:agent-runtime`，业务装配与多模态导入位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/agent/` 与 `feature/ai/`。

## 1. 架构分层与统一管线

- **`:agent-runtime`**：纯 JVM 回合编排器（`AgentHarness`、工具回执、输入队列、思考/步骤流式事件），不依赖 Android SDK，可独立单测。
- **AI 课表导入链路**：严格遵循 `AI 识别 → ImportDraft → 本地 Schema/时间校验 → Preview 预览 → 用户确认 → Room 写入`；后台 transport / 前台服务（`AiImportForegroundService`）与解析规则分层，通知权限提醒不得阻断用户开始导入。
- **AI 助理入口**：全应用统一为「AI 助理」，覆盖日视图 `DayAgentCard` 与校园生活内嵌助理页（支持查询课表、作息、调休、天气及本地校园缓存；修改课表或设置前先生成确认计划）。

## 2. 多模态文件处理与格式修复

- 「ICS 本地导入」只在设备上解析，失败时显示原因。通用文件入口单选 SleepDown 日历、标准课表 JSON 或未配置 AI 时的外部日历也先在本机解析。
- 本机和 AI 导入共用 ICS 折行还原逻辑，跳过日历提醒和附件。使用 AI 处理外部 ICS 时，按事件 UID 和原时刻排除调课、停课覆盖的原课次，再生成时段与时长统计。无法展开的特殊事件仅提供摘要，无有效内容或累计展开超过 2 万课次时提示错误。用户确认后才交由 AI 推算单节作息与课间。
- `AiMaterialPlanner` 处理文档结构和内嵌图片。XLSX 和 ODS 跳过已识别的隐藏内容，保留合并跨度。XLSX 依工作簿关系定位工作表，按原行列号保存可见单元格。通过 `READ_IMPORT_MATERIAL` 搜索时可定位到预览之外的单元格，区域读取单次最多 60 行、26 列。DOCX 和 HTML 保留表格跨行跨列信息。普通文本和文档的首轮正文每份最多保留 6 万字符。
- 图片按方向校正并转为白底 JPEG，压缩目标约 1.5 MB。局部放大按预览方向定位，反算到原图坐标后再解码。长宽比超过 2.2 且长边至少 2200 像素时，在首轮可容纳至少 3 张图的情况下，发送总览与 2–4 张重叠分块。解码失败不发送原始字节。
- 每次最多 20 份，每份不超过 20 MiB，合计不超过 40 MiB。首轮图片、PDF 页面图和文档内嵌图合计最多 6 张，其余图像可按原文件编号和页码查看。多文件首轮正文按每份平分 4.8 万字符，另附目录和读取提示。仅文本模式下，补充材料和后续工具同样禁用图片输入。
- PDF 在单文件、多文件和教务补充材料中均不提取文字。支持原件的接口用 Responses 的 `input_file` 或 Chat Completions 的 `file` 内联发送文件名与完整内容。其他视觉模型通过 `PdfRenderer` 接收最多 100 页的 PDF 页面图片。首轮名额充足时，1–3 页逐页高清发送，长文档发送首页和带页码的缩略图总览。其余页面可通过 `VIEW_IMPORT_DETAIL` 按原页码和 0–1000 坐标读取。纯文字模式提示切换模型。
- **格式修复（Repair）**：复用当前 `provider` / `endpoint`，仅修复 JSON 格式与 Schema 偏差，**不重传原始文件、不重新 OCR**，最多重试 **3 次**并逐次本地校验。

## 3. 模型服务商、ChatGPT OAuth 与免费 AI

- **多服务商与 BYOK**：支持 OpenAI 兼容、DeepSeek、Kimi、通义千问、智谱、百度千帆、火山方舟、硅基流动、MiniMax、小米 MiMo 与自定义接口；自有 API Key 经 `AndroidKeyStore` 加密存储在本地并排除出系统云备份。
- **ChatGPT 账号登录**：仅在授权阶段开启临时本地回环（`127.0.0.1`）接收 `auth.openai.com` OAuth 回调，凭据加密保存在 `noBackupFilesDir`；请求强制校验官方推理端点且禁止跨源重定向。
- **每日免费 AI（客户端直连模式）**：通过 `SleepDownRemoteConfig` 获取远程配置，在本地计算 `ANDROID_ID` 摘要用于配额校验，不可用时使用随机安装编号。免费 AI 教务导课保存后会自动提交脚本、安装编号及适配信息，详见[隐私与安全边界](../architecture/privacy-and-security.md)。关闭自动共享会同时停用免费 AI。
