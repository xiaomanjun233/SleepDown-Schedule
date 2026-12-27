# 更新记录（Changelog）

本文件记录 SleepDown 课程表主线正式版本的要点变更。完整历史发布说明与下载产物见 [GitHub Releases](https://github.com/xiaomanjun233/SleepDown-Schedule/releases) 与 [Gitee 发行版](https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases)；应用内「更新日志」页的数据源位于 `app/src/main/assets/release-notes/`。

## 2.1.3（versionCode 47 · 2026-12-27）

- 校园功能包登录与同步本机自动识别图形验证码，统一图片解码格式提升稳定性。
- 更新学校账号页及异常提示文案，移除过时的「暂未启用本地推理」警告。

## 2.1.2（versionCode 46 · 2026-12-27）

- 修复了一些问题

## 2.1.1（versionCode 45 · 2026-12-25）

- 修复大屏（HD）设备上校园生活控制中心模糊层覆盖范围与二级内页居中排版。
- 修复弹出菜单与级联二级菜单宽度自适应问题，对齐最新 COUI-Kit 标准尺寸。

## 2.1.0（versionCode 44 · 2026-12-25）

- 新增首页下拉「校园生活（Beta）」控制中心，整合学校账号、考试安排、成绩查询、学分统计、课表更新与 AI 助理。
- 新增轻量化在线「节日装扮」（用户同意后联网启用，覆盖十大传统与公历节日）。
- 支持简体中文 / English / 跟随系统语言；新增考试提醒与待办独立提醒（Room v53）。
- 凝光效果全面开放至 Android 14+ 兼容设备；液态玻璃支持壁纸个性化取色与新透镜底栏。
- 全面移除 Miuix 依赖，底层统一收束为 `:sleepdown-coui` 与 `:sleepdown-backdrop`。

## 2.0.5.x（versionCode 41–43）

- `2.0.5.2` / `2.0.5.1`：修复浅色弹出菜单双层框与多课表导入、自定义时间及界面细节。
- `2.0.5`：优化凝光/液态玻璃材质表现与多处交互稳定性（该标签随后由 `2.0.5.1` 替代）。

## 2.0.4（versionCode 40）

- 重叠课程自由排课，支持周视图直接叠放与时间轴卡片展开。
- 新增与 NexioSchedule 共用的 AI 教务脚本双仓库与后台自动刷新体验升级。

## 2.0.0 – 2.0.3

- 全新 2.0 架构：凝光（COUI-Kit）与液态玻璃双视效并列、便签式课程管理、多模态 AI 导入与今日 AI 助理、云端短口令分享、特殊课程与周日起始支持、WebDAV 自动化同步、问题反馈中心与 Room v50 时间模型归一化。

## 1.2.x（包名 `com.xiaomanjun.sleepdownschedule`）

- 迁移至正式包名 `com.xiaomanjun.sleepdownschedule`；引入拾光教务仓库、自动刷新、共享作息方案库、多尺寸桌面小组件、自动勿扰（`AutomaticZenRule`）与厂商实时通知联动实验组件。

## 1.1.x（历史包名 `com.example.courseschedule`）

- 早期本地课程表与作息配置版本；`1.1.5` 为旧包名最终版，通过导出 `.sleepdown`（BackupFormatV1）在新包名下无缝恢复迁移。
