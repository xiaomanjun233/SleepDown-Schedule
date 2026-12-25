# 版本基线与发布关系

## 正式发布基线

| 对象 | 版本与身份 | 核对入口 |
| --- | --- | --- |
| 正式版 | `v2.1.1`，源码 `de28f5cd` | [更新日志](../release-notes/v2.1.1.md) · [GitHub Release](https://github.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.1.1) · [Gitee 发行版](https://gitee.com/xiaomanjun233/SleepDown-Schedule/releases/tag/v2.1.1) |
| Android 应用 | `com.xiaomanjun.sleepdownschedule`，`2.1.1` / `45` | [应用配置](../app/build.gradle.kts) |
| 独立课程组件 | `com.suda.yzune.wakeupschedule`，`6.0.19` / `259` | [组件配置](../coloros-wakeup-proxy/build.gradle.kts) |

持续开发以 `main` 为准。工作分支可能沿用正式版的版本号，判断是否已经发布要核对标签指向的提交和实际附件。分支进度见[当前交接](AI_HANDOFF.md)。

## 渠道与升级

- `github` 启用厂商实验功能，`store` 通过 `SLEEPDOWN_EXPERIMENTAL_FEATURES` 关闭相关入口。流体云、YOYO 建议和小米超级岛还受设备、系统、权限和组件状态限制。厂商实验功能跟随应用版本交付。
- 正式版标签采用 `v主.次.补丁`，修订可用第四段数字，例如 `v2.0.5.2`。旧客户端会把 `1.2.7-r1` 和 `1.2.7` 解析成同一版本，因此后续修订使用可比较的数字段。见[旧客户端兼容记录](reports/2026-10-20-update-revision-compatibility.md)。
- 普通 Beta 按下一正式版本编号，例如 `v1.2.8_beta2`，发布为预发布。核对正式版能从本轮 Beta 升级，检查包名、签名、渠道和 `versionCode`。旧身份 `com.example.courseschedule` 通过导出、恢复 `.sleepdown` [迁移](migration/1_2_0_PACKAGE_MIGRATION.md)。

## 发布核对

1. 按[协作约定](../AGENTS.md)和[开发工作流](DEVELOPMENT_WORKFLOW.md)核实授权、目标提交、相关 PR、检查结果和发布源码与 `main` 的关系。默认从已合入的验证提交发布。
2. 每个 Beta 同步更新应用内日志和独立发布说明。正式版只归并仍有效的变化，删去重复及撤回内容，保留各 Beta 的历史说明和附件。
3. 核对标签、版本名和版本代码，分别检查主应用与课程组件的渠道、包名、签名和产物。按发布目标回读 GitHub、Gitee 公开页面及附件，核对预发布标记、字节数和 SHA-256。
4. 检查发布提交可从 `main` 到达，保留发布祖先关系。确有例外时记录源码、差异与回流安排。修订使用新标签，保留旧标签的历史指向。

## 历史版本

- `v2.0.5` 因浅色弹出菜单出现双层框而撤回，标签保留，修复见 [2.0.5.1](../release-notes/v2.0.5.1.md)。
- [1.2.8 Beta1](../release-notes/v1.2.8_beta1.md) 和 [Beta2](../release-notes/v1.2.8_beta2.md) 属于 1.x 系列。更早的版本见[最初十个 Beta](EARLY_BETA_HISTORY.md)与[历代更新日志](../release-notes/)。
- `develop`、`exp` 与 `-expN` 已退出日常开发和发布流程，详见[实验线历史](EXP_BRANCH_AND_RELEASES.md)。
