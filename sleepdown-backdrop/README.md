# SleepDown Backdrop 渲染引擎 (`:sleepdown-backdrop`)

SleepDown 内部的背景采样与液态光学渲染引擎模块，包名与 Android 命名空间为 `com.sleepdown.backdrop`。

## 上游起源与许可

- **上游起源**：基于 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（tag `2.0.0`，commit `bebb11a91bd97bf1dabde479f3b332ad9898731f`）演进，模块收束为仓库一级工程 `sleepdown-backdrop/`，包名统一至 `com.sleepdown.backdrop`。
- **外部依赖**：几何连续圆角使用 Maven 依赖 `io.github.kyant0:shapes:1.2.0`（`com.kyant.shapes.*`）。
- **开源许可**：Apache-2.0；完整许可文本与上游基线记录保留在同目录 [LICENSE](LICENSE) 与 [UPSTREAM.json](UPSTREAM.json)。

## 核心组件与所有权

- **`MaterialBackdrop`**：由单一 Producer Modifier 统一持有背景源录制层与可选共享预过滤光栅层（`Offscreen` 渲染节点，非 CPU Bitmap）。提供完整非空 `recordKey` 时按像素/几何/密度键复用录制，`null` 表示实时录制；滤镜变更仅重建过滤前缀，Detach 时自动释放所有内部图层。
- **`DrawBackdropModifier` / `BackdropEffectScope`**：按需分配采样 `GraphicsLayer`——仅在存在真实 `RenderEffect` 或效果 padding 时创建，无效果时直接向裁切画布绘制；移除效果或 Detach 即释放图层资源。
- **`BackdropViewport`**：按窗口坐标（含父级缩放/平移变换）剔除完全不可见的背景采样；视口变化仅触发绘制失效，不引发 Compose 重组，卡片滑入视口时无缝恢复本地折射。
- **`RefractionShape` & `ShapeProvider`**：为圆角矩形折射 Shader 提供显式几何参数，同时保留宿主精确裁剪轮廓（含不对称圆角与动态轮廓观察缓存）。
- **`EffectShaderRegistry`**：按绘制线程共享已编译的 AGSL `RuntimeShader` 程序，各节点 `RenderEffect` 独立持有自身 uniform 快照，最后一个消费者释放后回收程序。
- **`BackdropRenderOptions`**：提供冻结/暂停、固定包络尺寸、采样缩放、装饰缓存复用与弹窗坐标补偿等可选扩展，供编辑器、弹窗与转场壳按需启用。
- **`BackdropDiagnostics`**：可选诊断回调，用于统计图层拥有权、录制次数与采样面积（供 Debug / Benchmark 采样，不替代真实 GPU 帧耗追踪）。

## 录制与状态安全边界

- 录制版本递增通过 `Snapshot.withoutReadObservation` 发布，确保 Producer 不会订阅自身的版本号变化而形成持续脏重绘。
- 普通内容 Producer 仅录制并重放同一图层，避免嵌套背景源重复遍历子树；自定义 `onDraw` 采样源保留独立可见绘制通道。

## 验证与归档

- 单元测试：运行 `:sleepdown-backdrop:testAndroidHostTest`，覆盖录制复用身份、采样几何、动态轮廓失效与效果边界。
- 历史参考：重构前的上游基线差异补丁归档于 [patches/kyant-backdrop-2.0.0-sleepdown.patch](../patches/kyant-backdrop-2.0.0-sleepdown.patch)（仅作历史溯源，切勿应用至本目录）；应用层玻璃架构详见 [LIQUID_GLASS_FRAMEWORK.md](../docs/performance/LIQUID_GLASS_FRAMEWORK.md)。
