# 校园生活（Campus Life）

实现位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/campus/` 与 `data/campus/`。

## 1. 控制中心与大屏适配

- **下拉交互**：首页任意位置下拉进入全屏「校园生活」控制中心（与周视图垂直滚动手势互斥，首次提供轻柔下拉引导）；底部居中展示最近同步时间戳。
- **大屏（HD）布局**：大屏展开时，控制中心模糊/压暗层通过独立未变形快照完整覆盖首页、展开侧栏与折叠顶栏（展开期禁用侧栏导航）；所有非设置嵌入的二级内页（成绩、考试、学分、学校账号、选校目录、AI 助理）采用左右各留 1/4、居中约 50% 排版（保底 `360dp`）。
- **材质分层**：凝光模式下仅首页卡片使用 1/3 分辨率预烘焙背景 + 真 `CouiContour` 轮廓光；进入二级页后关闭背景采样，确保长列表滚动流畅。

## 2. 学校功能包与本地安全存储

- **支持能力**：统一学校账号登录、考试安排（自动同步缓存考试至课表、日期列 + 倒计时徽标、按学期归类）、成绩查询（平均分/GPA/排序）、学分统计、课表更新与内嵌 AI 助理（可读取本地校园缓存回答考试、成绩与学分问题）。
- **凭据隔离**：学校账号密码由 `CampusCredentialStore` 经 `AndroidKeyStore` AES-256-GCM 加密保存在本地，已通过系统备份规则排除出 Android 云备份，且绝不写入 `.sleepdown` 备份或上传至 SleepDown 服务器。
- **课表自动刷新**：`CampusTimetableRefreshWorker` 与 `AutoRefreshScheduleWorker` 均受隐私同意门控保护；检测到课表差异后通过核对页由用户勾选确认再写入主库。

## 3. 功能包更新与协议验证

`CampusPackRepository` 从 GitHub 或 Gitee 按需读取 [edu-ai-dock 校园功能包](https://github.com/HaoZai000/edu-ai-dock/tree/main/campus-packs)的 `index.json` 和 `packs/<id>.json`。索引与单包分别限制为 1 MiB。下载时核对协议、路径、包标识、三段版本号、分类和已声明的能力摘要。旧镜像不会降级已安装的包。APK 不内置学校包。

`CampusPackRuntime` 按包、版本和配置复用会话。切换教务地址需重新输入凭据。HTTP 跳转只发送目标来源及路径匹配的 Cookie，跨来源不转发原请求头和正文，拒绝 HTTPS 降级。学期回退只在主请求校验成功且课程列表确实为空时发生，每个候选独立执行预请求。按周平铺兼容整周返回 JSON `null`，其他缺失列表按错误处理。成绩和考试分页遇到重复、缺页或达到上限仍未取齐时终止本次查询。

带 `captcha_models` 的功能包在登录步骤执行 `captcha(image, '模型名')`（仅声明一个模型时可省略模型名）时，由 `CampusCaptchaEngine` 在本机完成 `linear_char` / `cnn_char` 推理。测试登录、手动同步和后台课表刷新都走同一条默认识别路径，不需要用户填写验证码。

单课起止时间成对写入核对草稿，相同节次的不同时间分别保留。学分要求无法对应到成绩分类时，使用教务返回的已修学分 `done`。

离线验收时，先在上游 `campus-packs` 目录执行 `python pack.py check --all` 和 `python validate_pack.py`。将 `CAMPUS_PACK_FIXTURES` 设为该目录的绝对路径，在本项目执行 `:app:testDebugUnitTest --tests '*Campus*'`。`CampusPackParserTest` 核对完整索引与包文件，`CampusPackCasesTest` 用 Kotlin 表达式引擎回放上游合成响应，`CampusPackProtocolTest` 与 `CampusPackRuntimeTest` 用本地模拟服务核对请求流程。真实登录和教务数据需另行验收。
