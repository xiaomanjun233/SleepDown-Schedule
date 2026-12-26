# 凝光与 COUI-Kit 接入

凝光视效位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/glow/`，底层以 Gradle 源码子模块 `:sleepdown-coui`（`third_party/coui-kit/`，MPL-2.0，参考 `ItosEO/COUI-Kit`）直接参与主工程编译。模块级详细扩展见 [third_party/coui-kit/SLEEPDOWN_INTEGRATION.md](../../third_party/coui-kit/SLEEPDOWN_INTEGRATION.md)。

## 1. 模块边界与材质开关

- **应用内单一真源**：凝光模糊与流光轮廓由应用内开关（`LocalCouiMaterialEnabled`、`LocalCouiContourGlowEnabled`）控制，不随系统省电模式或厂商全局开关静默关闭。
- **双视效零耦合**：`glow/` 与 `glass/` 严格平级、互不引用；液态玻璃模式下关闭 COUI 课程卡/主表面材质采样，但公共设计系统排版、色板与原生 COUI-Kit 渐进模糊可按需复用。
- **设备普适性**：凝光视效面向所有 Android 14+ 兼容设备开放（不限制设备品牌）；Android 8–13 自动平滑降级至纯色/渐变或液态玻璃路线。

## 2. 统一渐进模糊管线（`CouiGradientBlur`）

- 全应用顶/底渐进模糊（含凝光与液态玻璃双模式的 `ProgressiveBlur.kt`）在 **API 33+** 非简化性能档位下统一使用 COUI-Kit 原生 `drawCouiGradientBackdrop`（支持 `CouiGradientDirection`、`fullBlurFraction`、`isolateOutput` 与 `updateEffects` 早退），不再包含任何第三方 AGPL 派生着色器实现。
- 低性能简化档位走轻量高斯模糊 + 遮罩路径；API 26–32 回退至纯 Compose 线性/径向渐变画刷。

## 3. 核心宿主扩展与采样约束

- **按需录制与可见裁剪**：支持 `recordWhenIdle = false`、`isolateContent = false` 与长列表 128px 对齐的 `limitToVisibleHeight()` 采样裁剪，避免静态帧重复分配整屏纹理。
- **共享程序池**：`CouiFloatingSurfaces`、`CouiCausticPrograms`、`CouiContourPrograms` 按主体数量共享着色程序，Mesh 阴影不支持时自动进程级安全降级（`CouiShadowRenderer.createOrNull`）。
- **校园生活首页预烘焙**：凝光模式下校园生活控制中心首页通过独立未变形快照预烘焙 1/3 分辨率卡片材质并复用真实 `CouiContour` 光效；二级内页显式关闭实时采样以维持滚动帧率。
