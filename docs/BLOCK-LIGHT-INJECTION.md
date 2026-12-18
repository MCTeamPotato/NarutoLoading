# 客户端方块光照引擎注入 · 评估

> 状态：**方案 A + B 已实现**（2026-12-17）。虚拟亮度（抬 lightmap）已回退，现在走真实方块光照引擎 + Lighto 颜色传播。
> 相关：[VIDEO-CHROMATIC-LIGHTING.md](VIDEO-CHROMATIC-LIGHTING.md)、Lighto 1.2.0。

---

## 0. 为什么回退虚拟亮度

虚拟亮度只是在采样/建模时把 lightmap 的方块光通道抬到某个值：

- 不进原版光照数据，没有传播、没有遮挡，明暗过渡只由距离插值决定；
- 光影包、雾、实体光照、粒子仍然读原版 lightmap，感受上"只有地面亮了一点"；
- 亮度和颜色是两套独立逻辑，边缘容易显得平、脏。

要"沉浸"，需要**真实光照值**：让原版光照引擎认为墙前方有一片发光区域，后续的传播、明暗、实体光照、光影都自然成立。

---

## 1. 目标

- 视频墙前方的方块（含玻璃、非发光方块、暗房间）获得真实的方块光等级。
- 光等级随视频亮度变化，按低频（建议 4 Hz）更新。
- 颜色仍由 Lighto 负责（位置色度 + 权重），亮度来自原版引擎。
- 不改服务端、存档、协议。

---

## 2. 方案 A：只注入亮度（推荐先做）

### 2.1 原理

在客户端 `BlockLightEngine` 的"发射值"查询处叠加一层**虚拟发射体**：

```
真实方块发射值  ----\
                     > max -> 原版光照引擎传播
虚拟发射体发射值 --/
```

- 虚拟发射体 = 墙上每隔 N 格取一个格子（面片），等级 = 视频亮度 × 强度，0–15。
- 发射体只放在**墙面一格厚**的位置，让原版引擎自己向外传播，得到真实的距离衰减与遮挡（光不会穿实心方块）。
- 颜色不在引擎里：Lighto 继续按位置混色，只是现在 lightmap 不再为 0，颜色能显现。

### 2.2 需要的接入点（1.20.1）

| 点 | 做法 |
| --- | --- |
| `net.minecraft.world.level.lighting.BlockLightEngine` | Mixin `getEmission(long)`（或 `getLightValue`，以实际映射为准），返回 `max(vanilla, virtual(pos))` |
| 虚拟发射体存储 | 新类 `DynamicBlockLightStorage`：`Long2ByteMap` 保存 `pos -> level`，按 dimension 隔离，客户端线程写 |
| 触发更新 | 变更时调用 `ClientLevel#getChunkSource().getLightEngine().checkBlock(pos)`；删除时先移除再 `checkBlock` |
| 清理 | 世界加载/卸载、维度切换、组件关闭时清空并 `checkBlock` 旧位置 |
| 重载兼容 | 若检测到替换光照引擎的 mod（Starlight/Phosphor 类），禁用本功能并提示 |

### 2.3 更新流程

1. 每 `videoLightWorldHz`（默认 4）在客户端 tick 计算每面墙的发射格集合：
   - 沿墙面按 `faceWidth/faceHeight` 取格，步长可配（默认 4 格）；
   - 等级 = `round(luminance × intensity × 15)`，为 0 时视为移除；
   - 只取墙的**正面**（按法线方向），避免墙后也亮。
2. 与上一帧集合做差：新增/提高 → `checkBlock`；删除/降低 → 先更新 map 再 `checkBlock`。
3. 引擎传播产生的 section 变更由原版 `LightEventListener` 自动触发重建；Lighto 的 `MeshRebuilder` 不需要再被 provider 手动标脏（否则双重排队）。
4. 颜色：`VideoLightProvider` 继续发布位置色度，但**不再需要脏区上报**；地形颜色由原版光照变化顺带重建。

### 2.4 成本

- 每次更新：O(发射格数) 次 `checkBlock`，每次传播范围受光等级限制（等级 L 最多 L 格）；4Hz × 8 面墙规模可控。
- 区块重建：由真实光照变化触发，通常比"整个半径球"小（只到等级覆盖范围），但比虚拟方案更频繁；需要实测。
- 线程：全部在客户端线程，`checkBlock` 不能跨线程。

### 2.5 风险

- **Mixin 冲突**：光照引擎是热门注入点；与 Starlight/Phosphor 类替换引擎不兼容，检测后降级。
- **重建尖峰**：场景切换时整面墙等级跳变，可能一次更新很多格子；需要按 tick 分批（例如每 tick 最多 N 个格子）。
- **光穿玻璃**：原版玻璃对光不阻挡，符合预期；实体方块墙会挡住，反而更真实。
- **颜色不传播**：亮度会绕过墙角，但颜色是按位置算的，墙角颜色会硬切；可接受，后续再考虑 A2。

### 2.6 工作量

- 引擎 mixin + 存储 + 更新器：约 300–400 行，含生命周期与降级。
- Lighto 侧几乎不改，只把 `VideoLightProvider.drainDirty` 变为可选（不再手动标脏）。
- 验证重点：原版光照、Embeddium、光影包、Starlight、暗房间/玻璃。

---

## 3. 方案 B：亮度 + 颜色都进引擎（更沉浸，成本高）

在 A 的基础上，把颜色也注入 Lighto 的 `ColorLightEngine`：

- 新增 Lighto API：`ColorLightEngine.addVirtualEmitter(x,y,z,rgb,level)`（或 `LightoApi.addVirtualColor(pos, rgb, level)`）；
- 每次亮度更新时，同时给发射格写 5bit 颜色，让颜色跟着原版传播路径走；
- 好处：颜色有真实距离衰减、墙角过渡自然，接近"彩色光照"；
- 代价：`ColorLightEngine` 需要为每个虚拟发射体做 3D 颜色传播，4Hz × 多墙 × 半径，CPU 成本远高于 A；还会和静态色场争重建预算。

建议：**先做 A**，用真实亮度 + 位置颜色观察沉浸感是否足够；不够再做 B。

---

## 4. 与 CheapLighting / 现有动态光的关系

- CheapLighting 也是"抬 lightmap"，不注入引擎；如果玩家同时装了它，A 的真实光照与它的动态亮度会叠加，需要上限（取最大值，不做相加）。
- Lighto 的 `DynamicChroma`/`DynamicLightField` 继续负责颜色；A 只管亮度。
- 回退策略：配置 `videoLightEngine=false` 时完全回到当前（仅颜色）行为。

---

## 5. 验证清单

- 暗房间 + 玻璃：玻璃可见被照亮，墙面颜色随视频变化；
- 实心方块背后：不应被照亮（验证传播/遮挡是否生效）；
- 光影包（Oculus/Iris）：光等级进入光影，颜色是否被保留；
- 性能：4 面墙、4Hz、稳定画面下的 section 重建/帧耗时；
- 兼容：Starlight/Phosphor 检测后自动禁用并提示；
- 退出世界/切维度：无残留虚拟发射体、光照恢复原状。

---

## 6. 结论

- 虚拟亮度已证明"亮但不像光"。要沉浸，必须走真实光照值。
- 方案 A 改动集中在客户端光照引擎，Lighto 基本不动，是性价比最高的下一步。
- 方案 B 只有在 A 的观感仍不够时再评估。
