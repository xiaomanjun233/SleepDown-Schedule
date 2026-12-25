# 上游差异与历史补丁档案

本目录仅保留历史溯源补丁档案，当前 Android 构建完全直接使用仓库内源码模块，无需外部补丁脚本或旁路源码目录。

- `kyant-backdrop-2.0.0-sleepdown.patch`：历史差异档案，记录 `:sleepdown-backdrop` 收束至 `com.sleepdown.backdrop` 之前相对于上游 `Kyant0/AndroidLiquidGlass@bebb11a` 的增量，仅供追溯，**不要**应用到当前 `sleepdown-backdrop/` 目录。模块现行说明见 [sleepdown-backdrop/README.md](../sleepdown-backdrop/README.md) 与 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)。
- Miuix 依赖与原 `miuix-0.9.3-sleepdown.patch` 已随 COUI-Kit 与内部浮层宿主迁移完成而移除。

> 维护提示：unified diff 中的空白上下文行属于格式要求；源码与文档使用 `git diff --check`，补丁档案本身除外。
