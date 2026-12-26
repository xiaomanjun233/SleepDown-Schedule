# 液态玻璃与 Backdrop 框架

液态玻璃视效位于 `app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/`，与凝光平级，共用 `backdrop/` 适配层与内建渲染引擎 `:sleepdown-backdrop`（`sleepdown-backdrop/`，基于 `Kyant0/AndroidLiquidGlass` 2.0.0 Apache-2.0 演化）。

## 1. 采样域与架构约束

- **统一背景源（`MaterialBackdrop`）**：首页壁纸、课程网格与弹层 underlay 通过结构化采样域（`GlassBackdropDomain`）按需共享光栅结果，支持视口裁剪、变换补偿与壁纸明暗自适应。
- **零自采样原则**：任何液态玻璃表面只能消费其下方已录制完成的同级或父级 `Backdrop`，不得将自身所在节点包入所消费的 `LayerBackdrop` 内。
- **底栏与大玻璃策略**：
  - 首页底部导航栏采用透镜叠层结构（`LiquidBottomTabs` / `ParallelHomeDock`），支持按压/拖拽形变并与在线节日装扮覆层同帧同步变换；
  - 液态玻璃支持壁纸个性化取色（提取壁纸主色作控件与底栏色板）与去色带优化。

## 2. 渲染档位与性能基线

应用内置三档液态玻璃渲染质量策略（`core/performance/`）：

| 档位 | 行为特征 |
| :--- | :--- |
| **液态玻璃（完整）** | 完整折射、高斯模糊、高光描边、内阴影与 COUI-Kit 渐进模糊 |
| **清透磨砂** | 精简折射与次级光效，保留柔和磨砂透光与可读性 |
| **性能模式** | 启用简化模糊或纯色半透明表面，优先保障低端/旧设备流畅度 |

### 不可破坏的性能与视觉不变量

1. **静止零空转**：首页、校园生活、设置页及弹出菜单展开后静置状态下，不得存在每帧触发重组或无效 `invalidate` 的空转渲染（静止 1–3 秒 `gfxinfo` 帧增量应为 `0`）。
2. **临时资源及时释放**：运动期的临时 `clip`、`RenderEffect` 与离屏 `CompositingStrategy.Offscreen` 须在动画稳定后释放。
3. **优化必须有实测依据**：定位 CPU / GPU / 重组 / 采样 / 生命周期瓶颈后再定向改动，不盲目叠加缓存层或砍掉核心材质效果。
