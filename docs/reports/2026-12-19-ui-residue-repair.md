# UI 细节与退役实现清理结果

2026-12-19 · `codex/sleepdown-stability` · 本地工作树，基于 `be4e7530` 及此前未提交的修改。对应[修复前排查](2026-12-19-ui-residue-audit.md)和[参数清单](2026-12-19-ui-residue-inventory.md)。旧报告中的源码位置描述当时的复现条件，被删除的文件请查历史版本。

## 课表只有一个管理入口实现

[首页选择器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/picker/SchedulePickerOverlay.kt)负责选择、改名、新建、删除、应用、分享和打开快速设置。首页菜单、侧栏、长按入口和[助手打开页面](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/navigation/HomeAgentActions.kt)复用它。设置列表不增加入口。删除独立旧轮播、设置列表版、Manifest 注册、内部转场和回调。旧设置请求里的 `ScheduleManager` 字符串回到当前课表设置。助手的多课表读写、确认和撤销仍经业务层执行。

| 排查项 | 已改动的行为 |
| --- | --- |
| U1、U2 | 拖动和侧卡点击以最终停稳页为准，滚动时禁用操作。分享面板固定目标。长标题省略并给操作按钮留宽，卡片声明点击和长按用途。 |
| S1 | 课表配置或节次缺失时不合成默认课表。选择器展示未就绪状态，分享也检查实际数据。 |
| S2、S3 | [预览缓存](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/schedule/ScheduleSnapshotStore.kt)区分课表数据、日期与窗口，磁盘写入和删除串行。只预取相邻卡片，重置时释放引用。切换时立即清掉不属于目标的旧图，缺图使用对应课表内容绘制。删除从业务层统一清图。 |
| S4、S5 | [选择器协调器](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/app/ui/home/schedule/HomeSchedulePicker.kt)给数据加载、目标绘制和激活检查设置等待上限，激活检查读取实际生效的课表。数据库删除成功后移卡，目标不存在和最后一张表由事务拒绝。失败时恢复交互并报告。 |
| A4 | [快速设置](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/model/QuickScheduleDraft.kt)携带编辑基线，在事务内读最新配置，只合并改过的项。不会写回旧节次或复制作息方案。保留关闭时保存的语义，原“取消”改为“返回”，保存失败时可以重试。 |
| A5 | [助手设置事务](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/data/repository/AgentPlanTransactions.kt)同步全局变更，撤销也同步。删除活动课表先在同一事务中通过正常激活逻辑选定接替者。 |

## 导入、备份与小组件

- A1 由[导入会话](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/feature/importing/AiImportSessionMachine.kt)分配确认 ID，确认和取消核对所属任务并一次性消费回调。手动文件、批量文件、文本和进度页传递同一个 ID。读取失败在本页显示，取消或过期回调不改动下一任务。
- A2 预览挂载不写历史。最终提交携带来源进度，修订只接收本页发起的任务。历史按任务或检查点来源匹配，内容相同的独立任务分别保留。保留旧记录读取和指定历史 ID 的修改。
- A3 移除助手对已停用采样倍数的读写，模糊倍数使用现行范围。备份导出保留合法历史采样值，越界值仅在导出时写为 1。Room、备份格式及已有数据库内容保持原样。
- U4 小组件开关和桌面显示都读同类型默认配置。恢复默认清除该类型旧实例记录，重新协调时不再复制默认图。单纯关闭背景仍可找回原图，其他类型不受影响。

## 界面和清理边界

- Gemini 1、4、8 与 U3。对话关闭后按主窗口的 Android 版本策略恢复系统栏。液态菜单使用内容区坐标，日周模式和动作行保留选中、禁用和点击语义。课程管理、自动更新核对页改为静态排版，移除无限滚动。
- Gemini 2、3、7 与 R1–R7。删除旧轮播、旧顶栏滑块和胶囊、无消费者的共享转场环境、未接入的材质接口、跟随动画、不可达的按钮高光和空飞入容器。保留当前课程编辑飞行动画、卡片投光、引导预备和真正使用的转场。凝光菜单仍在点选时提交，注释与调用顺序一致。
- Gemini 5、6。采用 Gemini 的日视图、多课表、AI 导入、教务导入、设置里的 AI 助理与当前课表、引导导入、反馈筛选、学分、助手概览共 10 项图标。日视图有线框和实心两态，共 11 个矢量资源。Dock 和侧栏通过[图标映射](../../app/src/main/java/com/xiaomanjun/sleepdownschedule/core/ui/chrome/HomeActionIcons.kt)选择，保留周视图及设置齿轮的现有规则。
- R8–R15。个性化按钮和滑杆采用可朗读名称，基准选择器同步更新。删除旧关于页、独立取色页、横屏表单层、冲突跳空位逻辑、闲置权限入口、无效标题策略和未使用的弹层锚点测量。保留关于链接、壁纸取色、方向判断、当前冲突处理和权限提示。
- R16–R20。删除旧历史选择通道、无调用的 AI 教务路由及页面深度压缩脚本。保留当前教务适配器、DOM 工具、截图、历史详情及回放。助手页面的说明、校验与确认共用页面清单。删除两份共 35,804 行的旧包名生成配置，保留现包手写性能配置。
- 参数复查使用 Kotlin PSI。初查的 45 个函数中 52 个未读形参已随实现移除或从声明和调用端删除。复查还沿调用链清除了上游失去用途的形参。保留 `HomeMaterialControls` 四个有实际覆写的默认接口方法。

## 验证

- `py -3 -B scripts/check_architecture.py` 检查 902 个生产文件，禁止依赖与循环边均为 0。`git diff --check` 通过。
- `assembleGithubRelease` 成功。以 Android SDK 的 `apksigner verify --verbose` 验证签名，再用 `aapt2 dump` 检查打包后的清单与资源。版本仍为 2.0.5.2（43），旧多课表 Activity 已移除，11 个新图标均在 APK 中。
- `testGithubDebugUnitTest` 定向执行 61 个测试类共 462 项，0 失败、0 错误、0 跳过。离线测试使用内存 Room、合成课表、状态机和 Robolectric。覆盖过期确认与取消、同内容的独立任务、旧采样值导出、快速设置与作息交错、批量设置和撤销、删除活动课表、切页中操作、长标题与长按、菜单边界、旧实例恢复默认及缓存失效。三项 Dock 重组测试起初因观测日志被移除而失败，恢复该观测点后原断言通过。
- 资源预览基于矢量路径渲染。未安装到设备，未调用真实 AI 服务。系统栏、跨窗口转场、厂商材质与桌面宿主表现仍需实机验收。未测量帧率、内存收益或启动性能。
