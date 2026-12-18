# 视频沉浸式彩色光照 · 方案设计

> 状态：**Phase A + B（含 C 的地形低频更新）已实现**（2026-12-17），Phase D 未实现。
> Phase A 落地：`LightoApi.registerDynamicLights`、`DynamicLightProvider` / `DynamicLightFrame`（位置、0–1 强度、RGB、半径、可选法线）、`render/DynamicLightField` 多 provider 采样、独立低优先级重建队列（`rebuildsPerTick/4`）、原版地形路径也接入动态采样。
> Phase B 落地：`VideoLightProvider`（帧色提取、逐墙 EMA 平滑、5bit 量化、脏 section 上报）、`BufferFrameProducer` 输出亮度加权平均色、6 项客户端配置与墙页“彩色光照”卡片、无 Lighto 时整卡置灰。地形按 `videoLightWorldHz`（默认 4Hz）刷新，实体/粒子跟随同一快照。**当前不做距离/墙数裁剪**：当前维度内所有正在播放的墙都会发光；性能问题留待后续评估。
> 虚拟亮度（§3.5）实测效果一般，**已回退**；真实光照已按 [BLOCK-LIGHT-INJECTION.md](BLOCK-LIGHT-INJECTION.md) 的方案 A + B 落地：亮度写入 `BlockLightEngine`，颜色写入 Lighto 的虚拟彩色发射体。
> 涉及仓库：NarutoLoading（客户端渲染/播放）、Lighto（彩色光照引擎，本地 `D:\ModDev\Lighto`，版本 1.1.3）。
> 相关文档：[ADMIN-WALLS-SCREEN.md](ADMIN-WALLS-SCREEN.md)、[ROADMAP.md](ROADMAP.md)（P4/P7 之外的体验项）。

---

## 1. 目标与非目标

**目标**：视频墙播放时，让墙面朝外的一侧把当前画面的主色投射到附近的方块、实体与粒子上，形成"视频在照亮房间"的沉浸感；画面换色时环境光跟随变化，但不需要每帧重建区块网格。

**非目标**：

- 不做真实的光线追踪/阴影；不做逐像素可见性判断（与 Lighto 现有动态光一样按距离衰减）。
- 不改变服务端协议、存档或墙数据；纯客户端效果。
- 不重做已被删除的"墙体发光"（那是一次性常量色块），这里是持续变化的色彩光。
- 不依赖光影包（Iris/Oculus 下允许降级）。

**核心约束**：Lighto 的颜色是**烘焙进顶点色**的（`ChromaVertexConsumer`、`EmbeddiumChromaSampler.fill` 都在网格构建时采样），所以"每帧改颜色"若直接走现有路径会引发区块重建风暴。方案必须把"每帧可见的变化"和"低频烘焙的变化"拆开。

---

## 2. Lighto 现状分析（为什么 `LightoApi` 不够）

| 能力 | 位置 | 结论 |
| --- | --- | --- |
| `putEmitter(Block, rgb)` / `putFilter` | `api/LightoApi` | **方块表级**，注册的是"这个方块发什么色"，没有位置、没有强度、没有运行时更新 |
| 静态色场 | `light/ColorLightEngine`、`ColorStorage` | 由方块光源播种并传播，改动会重建 section |
| 动态光桥 | `render/DynamicChroma` + `compat/cheaplighting/DynamicLights` | 已有"位置 + 亮度 + 颜色"的快照机制，但**只服务于 CheapLighting**，且采样只发生在网格构建时 |
| 采样点 | `render/ChromaSampler`、`compat/embeddium/EmbeddiumChromaSampler` | 地形在建模时烘焙；实体在 `EntityRenderDispatcherMixin` 里**每帧**乘顶点色 |
| 重建调度 | `client/MeshRebuilder` | 已有限速队列（`rebuildsPerTick`，默认 32），由 `DynamicLights.drainDirty` 驱动 |

结论：需要给 Lighto 增加一个**面向第三方 mod 的动态位置光源 SPI**，并区分两条消费路径：

1. **每帧路径**（实体、粒子、手持物）：直接读最新快照，零重建；
2. **烘焙路径**（地形网格）：读量化后的快照，颜色变化时才排队重建 section。

`LightoApi` 保持方块表的语义不变，新能力作为并列 API 加入。

---

## 3. 总体架构

```
视频帧 (RGBA, 已有)
   │  下采样 + 亮度加权平均 + 时间平滑
   ▼
VideoLightSampler  ──►  WallLight {pos, rgb, level, radius, normal, revision}
   │                          │
   │  每帧发布（volatile）      │  低频发布（默认 4 Hz，量化 5bit/通道）
   ▼                          ▼
Lighto DynamicLightField（新，多 provider 合成）
   ├── 每帧采样：ChromaSampler.at(entity) / 粒子 / 手持物
   └── 建模采样：vanilla ModelBlockRenderer / Embeddium pipeline
             └── 快照变化 → 老/新半径覆盖的 section → MeshRebuilder.enqueueDynamic（受预算限制）
```

### 3.1 NarutoLoading 侧：从视频帧提取色度

- 数据来源：`AbstractFrameProducer` / `WallTV` 现有的解码帧（YUV → RGBA 后已有 CPU 侧缓冲）。
- 提取：按 `16×16` 网格下采样，权重 `saturation² × luma × alpha`（与 Lighto `TextureColors` 的思路一致），得到平均 RGB 与亮度 `L`。
- 时间平滑：指数滑动平均（默认 α = 0.15）；帧间色差超过阈值（场景切换）时直接跳变，避免"慢慢染色"。
- 输出量：`rgb`（8bit/通道）、`level = L × videoLightIntensity`、`radius`、`normal`（墙的朝向）。

### 3.2 光源锚点与范围

- 锚点：墙中心沿法线向外偏移 `0.6 ~ 1.0` 格（落在墙前空气里，避免埋在方块内）。
- 半径：`clamp(0.6 × max(faceWidth, faceHeight), 4, videoLightMaxRadius)`，默认上限 12。
- 方向性（可选）：光源带 `normal`，采样点在墙背面时权重为 0，避免"墙后也亮"。
- 每面墙最多一个光源；`videoLightMaxWalls`（默认 4）限制同时生效的最近墙。

### 3.3 Lighto 侧：新增动态位置光源 SPI

建议新增（Lighto 1.2.0）：

```java
// me.kall.lighto.api
public final class LightoApi {
    // 现有 putEmitter / putFilter 不变
    public static void registerDynamicLights(@NotNull DynamicLightProvider provider);
}

public interface DynamicLightProvider {
    /** 每帧调用，返回当前光源快照；实现方必须返回不可变数组，读侧无锁。 */
    @NotNull DynamicLightFrame frame();

    /** 光源覆盖范围变化时，把需要重建的 section 交给 Lighto 的预算队列。 */
    void drainDirty(@NotNull LongConsumer sink);

    void reset();
}

public record DynamicLightFrame(
        double[] xs, double[] ys, double[] zs,
        float[] levels,        // 0..1
        int[] colors,          // 0xRRGGBB
        float[] radii,         // 每盏灯的衰减半径
        float[] normals,       // 可选：x,y,z 三连；null 表示全向
        int count) {}
```

- Lighto 内部把现有 `DynamicLights`（CheapLighting）重构为**多 provider 组合**：每个 provider 一个快照，采样时取"距离衰减后最强的一盏"，与原 `DynamicLightMath` 的合并规则一致。
- 快照互换仍是 volatile 发布，采样侧无锁。
- 脏区：由 provider 自己判断（视频灯只在颜色/位置/半径变化时标脏），Lighto 只负责把 section 送进 `MeshRebuilder`，并受 `rebuildsPerTick` 限制。

### 3.4 两条消费路径

| 路径 | 采样时机 | 光源数据 | 成本 |
| --- | --- | --- | --- |
| 实体/粒子/手持物 | 每帧（`ChromaSampler.at(entity)` / `ParticleEngineMixin`） | 每帧快照 | O(灯数)，可忽略 |
| 地形网格 | section 重建时（vanilla 与 Embeddium 两条采样路径） | 量化后的快照 | 重建成本，受预算约束 |

要点：地形颜色**不随每帧视频变化**，而是按 `videoLightWorldHz`（默认 4 Hz）发布一次量化快照（每通道 5 bit，带滞回阈值），只有跨过阈值才标脏。这样 24–60fps 的视频不会引发 24–60 次/秒的重建。

### 3.5 亮度来源（关键补充）

只混颜色不够：Lighto 的着色权重来自原版 lightmap（`Chroma.weight`），暗房间或玻璃这类非发光方块的权重是 0，视频色根本不会出现。当前采用**虚拟亮度**：

- `DynamicLightField.brightness(x,y,z)` 返回衰减后的原版光照等级（0–15）。
- 采样前把亮度抬到 lightmap 的方块光通道：Sodium 的 `QuadLightData.lm`、原版 `ModelBlockRenderer` 的 lightmap 数组、实体/方块实体的 packed light、粒子的 `uv2`。
- 玻璃、暗处立即有光，且不触碰原版 `BlockLightEngine`、不做光照传播；代价是像 CheapLighting 一样没有遮挡/阴影。

未来若要"真实光照"（传播、影响所有 pass、光影），需要注入客户端 `BlockLightEngine`，但每次亮度变化都会触发原版光照更新和更大范围的 section 重建，需单独评估。

---

## 4. 性能与预算

- 单灯采样成本：每帧实体数 × 灯数；上限 `maxWalls(4) × entities(~200)`，可忽略。
- 地形重建：半径 12 的灯最多覆盖 `3×3×3 = 27` 个 section；4 Hz 更新 + 4 面墙理论峰值 ~432 section/s。Lighto 默认 `rebuildsPerTick=32`（640/s）可容纳，但会挤占正常光照更新。
  - 建议：视频灯使用**独立的低优先级队列**（例如每 tick 额外 4 个），并做 section 去重；
  - 颜色量化的滞回把稳定画面的重建降到接近 0；
  - 只有玩家附近的墙才进入光源集合（`distance ≤ 64`）。
- 内存：每帧快照是小数组，最多 8 盏灯，无额外纹理。

---

## 5. 兼容性

| 环境 | 行为 |
| --- | --- |
| Lighto + Embeddium | 走 `EmbeddiumChromaSampler`，地形与实体都有色度 |
| Lighto + 原版区块渲染 | 走 `ChromaSampler.at(world, x, y, z)`，需在该路径补动态采样 |
| Lighto + CheapLighting | 两个 provider 共存，取衰减后最强者 |
| 未装 Lighto | 功能自动关闭；可选降级到 §6 的屏幕空间环境色 |
| Iris/Oculus 光影 | Lighto 已有 `OculusCompat`；顶点色可能被光影忽略，做一次实测，必要时在光影开启时关闭并提示 |
| 服务端 | 不参与，无协议/存档变更 |

---

## 6. 可选降级：屏幕空间环境色（不含 Lighto）

若未安装 Lighto，仍可做很轻的"沉浸感"：在墙渲染 pass 后，用当前画面平均色对**靠近墙的屏幕区域**做一次 additive 染色/暗角（复用墙的 FBO 与现有 shader 管线），不写世界光照、不改方块。默认关闭，避免与光影冲突。此项独立于本方案主线，放在最后评估。

---

## 7. 配置项（NarutoLoading 客户端）

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `videoLightEnabled` | true（检测到 Lighto） | 总开关 |
| `videoLightIntensity` | 1.0 | 0–2，乘到 `level` |
| `videoLightRadiusScale` | 1.0 | 0.25–1.5，乘到半径 |
| `videoLightMaxRadius` | 12 | 4–24 |
| `videoLightWorldHz` | 4 | 1–10，地形快照频率 |
| `videoLightMaxWalls` | 4 | 1–8，最近墙数量 |
| `videoLightEntities` | true | 每帧实体/粒子染色 |
| `videoLightSmoothing` | 0.15 | 0–1，时间平滑系数 |

设置页放在“世界视频墙”卡片的“声音”之后，新增“彩色光照”折叠卡；检测不到 Lighto 时整卡置灰并提示。

---

## 8. 实施步骤

### Phase A · Lighto 1.2.0（API 与引擎）

1. 把 `DynamicChroma` 从单 source 改为多 provider 组合，保留 `DynamicChroma.register` 作为兼容入口（映射到默认 provider）。
2. 新增 `LightoApi.registerDynamicLights(DynamicLightProvider)` 与 `DynamicLightFrame`。
3. 采样路径接入：`ChromaSampler.at(entity/world)`、`EmbeddiumChromaSampler.fill`、粒子/手持物路径。
4. 独立低优先级重建队列与 section 去重。
5. 更新 Lighto CHANGELOG、版本与 `mods.toml`；构建后覆盖 NarutoLoading `libs`。

### Phase B · NarutoLoading 光源桥

1. `VideoLightProvider implements DynamicLightProvider`，全局注册一次；无 Lighto 时通过反射/软依赖跳过。
2. `VideoLightSampler`：帧色提取、平滑、量化；挂在 `WallTV` 的帧回调上。
3. 配置项、i18n、设置页卡片。
4. 先只开实体路径（Phase B 验收：实体/粒子被染色，地形不变）。

### Phase C · 地形光照

1. 低频快照发布 + 滞回量化 + 脏区上报。
2. 墙距离裁剪、`videoLightMaxWalls`、半径限制。
3. 性能验收：4 面墙、半径 12、稳定画面下重建接近 0；场景切换时峰值受预算约束。

### Phase D · 可选降级与打磨

1. 无 Lighto 的屏幕空间环境色（默认关闭）。
2. 光影包实测与降级提示。
3. 文档与 CurseForge 文案。

---

## 9. 风险与验证

| 风险 | 说明 | 缓解 |
| --- | --- | --- |
| 重建风暴 | 视频色每帧变，地形每帧标脏 | 量化为 5bit + 滞回 + 4Hz + 独立预算 |
| 光照穿墙 | 与 CheapLighting 一样不做遮挡 | 光源法线方向过滤 + 半径上限；文档说明 |
| 颜色带色阶 | 5bit/通道 | 滞回 + 亮度补偿；必要时 6bit（重建成本不变） |
| 光影包忽略顶点色 | Iris 下可能完全不显示 | 实测；不支持时关闭并提示 |
| 与 CheapLighting 叠加过亮 | 两套动态光同时作用 | 取最强者而非相加（沿用现有合并规则） |
| 多墙抢预算 | 每面墙都更新 | 只保留最近 N 面；共享去重队列 |

**验收标准**：

- 站在墙前，附近方块、实体、粒子能看到随画面变化的彩色光照；
- 稳定画面下 section 重建次数接近 0，场景切换时有可见但受控的重建峰值；
- 关闭 Lighto 或关闭开关后行为完全回到现状；
- 不影响普通墙播放、加载屏、音频与网络。

---

## 10. 被否决的方案

- **直接调 `LightoApi.putEmitter`**：方块级、全局、无法区分位置与强度，且会污染色表。
- **每帧更新静态色场**：`ColorLightEngine` 会持续传播 + 重建 section，等于每帧重建，必卡。
- **自写 deferred lighting/shader**：与光影包、Embeddium、NarutoLoading 现在的 FBO 路径冲突大，收益不稳定。
- **重新启用墙发光常量**：已被整体删除（见 `narutoloading-wall-glow-removed`），且不随时间变化。
