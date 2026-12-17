# 世界视频墙性能模型重构设计

> 状态：设计草案（2026-12-17），基于 `87dd877` 之后的 `Wall` 拆分版本。
> 关联：[DESIGN-REVIEW.md](DESIGN-REVIEW.md)、[ROADMAP.md](ROADMAP.md) 的 P4。
> 范围：仅客户端的世界墙调度、渲染与音频生命周期；不改墙存档、网络协议和服务端配置。

## 1. 问题

### 1.1 现在的实际行为

三个"性能"选项背后是同一套粗粒度逻辑：一面墙要么整体激活，要么整体休眠。

- **休眠距离**（`worldActiveDistance`，默认 48 格）在 `WallManager.evaluate` 里当硬过滤：距离超过 `48 × 1.25` 的墙直接不进入 `TARGET`（`wall/client/WallManager.java`）。
- 不在 `TARGET` 的墙会在 `process()` 里被 `deactivate`，而 `deactivate` 调用 `WallTV.shutdown(true)` → `AbstractTV.stop()`：**视频生产者、音频生产者、时间轴、渲染器的纹理和 framebuffer 一起释放**（`playback/AbstractTV.java`）。
- **视野外的墙暂停解码**（`worldCullInvisible`）用 `lastVisibleNanos` 做 4 秒可见性记忆；超过 4 秒没被 frustum 看到，同样走 `deactivate`，于是**音频和视频一起被掐断**。
- **同时解码的墙数**（`worldMaxActive`，默认 4）只按距离排序截断，不看屏幕占比、朝向，也不区分"正在看"和"刚好在附近"。
- 音频选择只在**已激活**的墙里做（`processAudio` 只遍历 active；`WallTV.newAudioArgs` 又依赖 `audioSelected`），并且选择保持窗口只有 1 秒。音频距离（默认 32）和视频距离（默认 48）是两套互不相干的硬边界，但音频却寄生在视频的激活状态上。

### 1.2 体验后果

- 走到边界时画面直接消失，哪怕墙还在正前方；回头再看要重新 seek、重新缓冲，出现黑屏或占位图。
- 转头、遮挡、或墙短暂离开 frustum，声音会突然消失，完全违背"按距离衰减"的直觉。
- 在墙多的场景里，**离得近但背对/侧面的墙**会挤掉**正对着的墙**；玩家看到的是"该动的墙不动，旁边看不见的墙在后台解码"。
- 选项文案与行为不符："暂停解码"实际是"关掉整面墙"。
- 出问题时无法解释：是距离、槽位、可见性还是解码失败？没有任何状态可看。

### 1.3 根本原因

`WallTV` / `AbstractTV` 把**解码、呈现、音频**三条生命周期绑成了一个 `running` 布尔值；`WallManager` 只有一个 `ACTIVE / DORMANT` 状态。只要其中一条通道需要省资源，另外两条就被连带关闭。

## 2. 设计目标

1. **感知连续**：音频不因转头、遮挡、视频暂停而瞬断；画面不因调度在视野内瞬间消失。
2. **关注点分离**：视频解码、画面呈现、音频播放各自有独立生命周期。
3. **资源预算**：按解码槽位与保留资源上限管理，不再用"墙数 + 硬距离"近似。
4. **可见性优先**：正在看的墙优先占用解码资源；看不见的墙让位。
5. **语义可信**：设置名称、描述与实际行为一致；状态可观测。
6. **兼容与渐进**：只改客户端行为与配置；墙存档/协议不变；旧配置可迁移；可分阶段合并与回滚。

**非目标（本设计不做）**：

- 同片多墙共享解码、全局原生内存预算、硬件解码回退（属于 [ROADMAP.md](ROADMAP.md) P4 的另一半，可在此设计之后接续）。
- 服务器端解码预算或服务端策略。
- 媒体文件传输。
- OpenAL 3D 空间音频（本设计只做平滑增益与淡出，3D 作为后续可选项）。
- 重写 Modern UI/NarutoUI 的设置框架。

## 3. 核心模型

### 3.1 三条独立通道

| 通道 | 资源 | 生命周期 | 谁决定 |
| --- | --- | --- | --- |
| 视频解码 | FFmpeg 进程、原生帧队列、时间轴 | OFF → WARMING → LIVE ⇄ PAUSED → OFF | 可见性 + 解码槽位 + 距离优先级 |
| 画面呈现 | YUV 纹理、RGBA 动态纹理、framebuffer、最后一帧 | HIDDEN / FADING_IN / SHOWN / FADING_OUT / RELEASED | 渲染可见性 + 保留策略 |
| 音频播放 | OpenAL source、增益、播放位置 | OFF / FADING_IN / PLAYING / FADING_OUT | 音频距离 + 发声上限，**与可见性无关** |

关键不变量：

- **音频不依赖视频**：视频暂停、释放、不可见，都不应停止音频；只有超出音频距离、被更多重要墙挤出、墙被删除、离开维度或静音时才停止，并且停止前先淡出。
- **呈现不依赖解码**：解码暂停后保留最后一帧继续画，直到保留超时或被显式释放；重新可见时先显示旧帧，新帧就绪后无缝替换。
- **解码只看优先级**：可见且重要的墙优先；不可见或超出优先距离的墙让出槽位。

### 3.2 状态机

```
视频：
  OFF ──start──> WARMING ──首帧就绪──> LIVE
   ▲               │                   │
   │               └──超时/失败──> OFF  ├──不可见/让位──> PAUSED（停进程，保留时间轴位置）
   └───────────────release──────────────┘                   │
                                                            └──重新可见──> WARMING

呈现：
  RELEASED ──分配纹理──> HIDDEN ──进入视野──> FADING_IN ──> SHOWN
      ▲                    ▲                                  │
      │                    └──── 淡出结束 / 保留超时 ─────────┘
      └──────────────────── 显式释放 / 墙删除 ──────────────────┘

音频：
  OFF ──进入可听集合──> FADING_IN ──> PLAYING ──离开可听集合──> FADING_OUT ──> OFF
```

实现上不需要三个独立类，只需要把 `WallTV` 的 `setup/shutdown` 拆成语义化的操作：`startVideo(seek)`、`pauseVideo()`、`resumeVideo(seek)`、`releaseVideo()`、`setAudioTarget(gain)`、`stopAudioAfterFade()`。`AbstractTV` 现有的秒级时钟、预热、卡顿重同步仍然复用。

### 3.3 重要性排序

不再按"距离"一个维度排序。候选墙按以下顺序比较：

1. **是否在视野内**：frustum 可见 + 墙面朝向相机（法线与视线方向夹角 < 90°）。
2. **屏幕占比**：`angularArea ≈ (faceWidth × faceHeight) / distance²`，越大越重要。
3. **距离**：同屏占比时更近优先。
4. **稳定性加成**：已经在解码的墙获得一个小额加成，避免边界来回切换。

具体公式可以简化为：

```
score = visible
      ? coverage * (0.5 + 0.5 * facing) + 0.05 * nearBonus
      : coverage * 0.05 * nearBonus
```

其中 `facing = clamp(dot(wallNormal, normalize(cameraPos - wallCenter)) / length, 0, 1)`，`nearBonus = 1 / (1 + distance / 16)`。不引入遮挡检测；frustum + 朝向足够解决"背对墙挤掉正对墙"的问题。

### 3.4 解码槽位与距离

- `decoderSlots`（默认 4）：同时存在的 FFmpeg 解码器上限，取代"同时解码的墙数"的模糊语义。
- `decodeRange`（默认 48）：**保证解码距离**，不是硬切断距离。
  - 距离 ≤ `decodeRange` 且可见：一定参与槽位竞争。
  - 距离 > `decodeRange` 但**仍然可见**且槽位有富余：继续解码，不让玩家看到"远处的大墙突然冻结"。
  - 距离 > `decodeRange × 1.25` 或不可见超过 `pauseDelay` 且槽位紧张：暂停解码。
- `pauseDelay`（默认 2 秒）：墙离开视野后先保留解码一小段时间，避免快速转头导致反复启停。
- `releaseDelay`（默认 10 秒）：暂停解码后保留最后一帧的时长；超时且仍不可见才释放纹理/FBO。
- 解码器启动仍然保持"每 tick 最多启动 1 个"的节流（`AbstractTV.prewarm` 异步准备），但切换由淡入淡出掩饰，不再直接黑屏。

**当可见墙数量超过槽位时**：按重要性取前 `decoderSlots` 面；其余可见墙进入 `PAUSED`，继续显示最后一帧（首次出现则显示占位图），并在调试状态里标记 `budget`。这是有意的取舍：不为了"所有墙都动"而让客户端整体卡死；同时保证被牺牲的是屏幕占比最小的墙。

### 3.5 音频

- **可听集合**独立计算，条件是：墙有音轨、`worldAudioEnabled`、距离 ≤ `audioMaxDistance`（默认 32，带 15% 迟滞）、且数量不超过 `maxAudibleWalls`（默认 2）。
- 选择顺序：距离优先，其次屏幕占比；正在发声的墙有 1 秒保持窗口（沿用现有 `AUDIO_HOLD_NANOS`），避免频繁切换。
- **进入**：source 启动，增益从 0 渐变到目标值（默认 250 ms）。
- **离开**：增益渐变到 0（默认 250 ms）后再 `shutdown`，避免爆音/截断。
- **增益目标**：`master × wallVolume × distanceFalloff`，每 tick 平滑逼近，不要直接阶跃；距离衰减函数沿用现有 `falloff()`（`max × 0.15` 内满音量，之后二次衰减）。
- 视频暂停解码、墙不可见、离开槽位都**不影响**音频；只有墙删除、维度切换、断开连接、关闭音频开关才停止。
- 暂停菜单：时间轴暂停，音频淡出到 0 并保留 source；恢复时从暂停位置继续。单机暂停不应重建解码器。

### 3.6 画面淡入淡出与最后一帧

- `WallBufferRenderer` 增加 `alpha` 状态，顶点颜色从固定 `(255,255,255,255)` 改为 `(255,255,255,alpha)`；沿用 `entityTranslucent`，光影包仍按半透明方块处理。
- 解码从 `WARMING` 到首帧时，alpha 从 0 渐到 1（默认 200 ms）；开始让位/暂停时淡出，但**只有真正要释放纹理或墙离开视野时才淡出到 0**。
- 暂停解码后保留最后一帧；重新可见时继续显示旧帧，直到解码器预热出新帧再直接替换（不做"黑场再淡入"，避免闪烁）。
- 首次出现或纹理已释放时，使用现有 `Loading` 占位图 + 淡入。

### 3.7 资源预算

- **解码槽位**：默认 4，可配 1–16。
- **原生内存**：每个 720p60 生产者约 83 MB 缓冲、1080p60 约 187 MB；先用槽位间接约束，后续 P4 再引入全局预算与共享解码。
- **GPU 保留**：最多保留 `decoderSlots + 4` 面墙的最后一帧纹理，按最近可见时间 LRU 淘汰；不可见且超时的墙优先释放。
- **状态展示**：调试命令输出 `decoders=3/4, buffered=210MB, audible=2, retained=5`，便于定位"为什么不动/没声音"。

## 4. 配置与界面重设计

### 4.1 配置项迁移

| 旧键（`narutoloading.properties`） | 新键 | 默认值 | 语义 |
| --- | --- | --- | --- |
| `worldActiveDistance` | `worldDecodeRange` | 48 | 保证解码距离；可见墙可超出继续解码 |
| `worldMaxActive` | `worldDecoderSlots` | 4 | 同时运行的解码器数量 |
| `worldCullInvisible` | `worldPauseOffscreen` | true | 视野外暂停解码，**保留最后一帧与音频** |
| — | `worldPauseDelaySeconds` | 2 | 不可见多久后暂停解码 |
| — | `worldReleaseDelaySeconds` | 10 | 暂停后保留最后一帧多久 |
| — | `worldVideoFadeMs` | 200 | 画面淡入淡出 |
| `worldAudioMaxDistance` | 同名 | 32 | 音频可听距离（保留） |
| `worldMaxAudio` | 同名 | 2 | 同时发声上限（保留） |
| — | `worldAudioFadeMs` | 250 | 音频淡入淡出 |
| — | `worldVisualPreset` | `balanced` | UI 预设：saver / balanced / quality |
| `worldMaxWidth` / `worldMaxHeight` | 同名 | 1280×720 | 单墙解码分辨率（保留） |

迁移规则：加载时若新键不存在而旧键存在，用旧值初始化新键；旧键保留一个版本周期，发布说明里标注弃用。新键优先。

### 4.2 界面

"性能"卡片从三个孤立控件改为"预设 + 明确开关 + 高级项"：

```
性能
  预设           [省电] [均衡] [画质优先]
  解码槽位        4        （同时运行的 FFmpeg 解码器数量）
  解码优先距离     48 格    （范围内保证解码；正对着的远处墙也会继续解码）
  视野外暂停解码   [开]     （只暂停解码，保留最后一帧和声音）
  保留最后一帧     10 秒    （高级，展开后显示）
  画面淡入淡出     200 ms   （高级）
  当前状态        解码 3/4 · 保留 5 · 发声 2
```

"声音"卡片保留现有项，并补一行说明与淡出时长（高级）：

```
声音
  启用墙音频      [开]
  总音量          1.00
  可听距离        32 格
  同时发声上限     2
  淡出时长        250 ms （高级）
```

预设只是写一组显式值，不引入隐藏逻辑；任一高级项被改动后预设切换为"自定义"。

## 5. 代码重构方案

### 5.1 职责拆分

```
wall/client/
  WallManager.java          // 只做数据、tick 循环、远端增删改、按维度查询
  WallVisibility.java       // frustum/朝向/屏幕占比（纯计算）
  WallScheduler.java        // 槽位、距离优先级、状态迁移、每 tick 预算
  WallAudioDirector.java    // 可听集合、增益平滑、淡入淡出
  WallTV.java               // 单墙的通道级操作：启停视频/保留帧/启停音频
```

`WallManager` 保留静态门面（`tick()` / `evaluate()` 的调用点不变），内部委托给新的调度器与音频导演；后续 P6 再考虑实例化。

### 5.2 `WallTV` / `AbstractTV` 的通道 API

| 操作 | 行为 |
| --- | --- |
| `startVideo(seek)` | 建生产者/时间轴，预热，首帧后 alpha 淡入 |
| `pauseVideo()` | 停生产者、释放原生缓冲，**保留时间轴位置与最后一帧** |
| `resumeVideo(seek)` | 按当前位置重建生产者；旧帧继续显示到新帧就绪 |
| `releaseVideo()` | 停生产者并释放纹理/FBO（仅在隐藏或超时后调用） |
| `setAudioTarget(gain)` | 平滑逼近目标音量；不在此处硬停 |
| `stopAudio()` | 先淡出，再释放 source（由音频导演计时） |

`AbstractTV.stop()` 不删除，只用于"真正停止/删除/离开维度"；日常调度不再调用它，而是调用通道级操作。

### 5.3 调度伪代码

```java
// 每 5 tick，或在相机移动/转向超过阈值时提前触发
evaluate():
    candidates = walls in current dimension
    for wall in candidates:
        visibility = WallVisibility.of(wall, camera, frustum)   // visible, coverage, facing
        score = visibility.score()
        inRange = distance <= decodeRangeFor(wall)
        wasLive = scheduler.isLive(wall)

    // 1. 保留已在解码且仍有价值的墙（加分 + 迟滞）
    // 2. 按 score 排序，填满 decoderSlots
    // 3. 可见墙优先；visible 且超出 decodeRange 的墙在有富余槽位时仍可进入
    // 4. 未入选的 LIVE 墙 → pauseVideo()，保留帧
    // 5. 未入选且距上次可见 > releaseDelay 的墙 → releaseVideo()
    // 6. 入选但未 LIVE 的墙 → startVideo(当前时间轴位置)，最多 1 个/tick

processAudio():
    audible = wallAudioDirector.select(walls, camera)   // 距离 + 上限 + 保持窗口
    for wall in walls:
        target = wall in audible ? gain(wall, distance) : 0
        wall.setAudioTarget(target)                    // 每 tick 平滑，不关心可见性
```

### 5.4 渲染

- `WallBufferRenderer` 增加 `alpha` 字段与 `setAlpha(float)`，`vertex()` 使用 alpha；不改变 shader 与 `entityTranslucent` 路径。
- 增加 `retainFrame()` 语义：`update()` 只在有新帧时调用；`render()` 在暂停时继续提交旧纹理。
- `release()` 与 `shutdown()` 拆开：`release()` 释放纹理/FBO，`shutdown()` 在墙删除/维度切换时调用。

### 5.5 阶段落地

**阶段 A：修正语义（最优先）**

- 音频可听集合独立于 active；`deactivate` 不再停音频。
- 视野外暂停解码只停视频生产者，保留纹理与时间轴；音频继续。
- 音频停止前淡出；暂停菜单淡出。
- 保留 `worldCullInvisible` 等旧键，行为先修正，文案后改。
- 验收：转头/遮挡不再断音；可见墙不会因"视野外"开关被掐断声音。

**阶段 B：调度与距离**

- 引入 `WallVisibility` / `WallScheduler`，按可见性 + 屏幕占比 + 槽位选择。
- `decodeRange` 改为软边界；加入 `pauseDelay` / `releaseDelay` / 迟滞。
- 画面 alpha 淡入淡出。
- 验收：边界不再瞬断；背对墙不再挤掉正对墙。

**阶段 C：配置/UI 与观测**

- 新键 + 迁移；性能卡片重做预设/高级项；声音卡片补说明。
- 调试状态行；可选 `/narutoloading stats`（客户端）。
- 验收：文案与行为一致；旧配置可无感升级。

**阶段 D（可选，接 P4 主线）**

- 全局原生内存预算、共享解码会话、可选 3D 音频；不属于本次重构的前置条件。

每一阶段都保持墙存档、协议、服务端配置不变；任意阶段可单独回滚到上一版行为。

## 6. 兼容性与风险

- **存档/协议**：零变化。墙的 `media/volume/light` 仍由 `WallSettings` 承载。
- **配置**：旧键保留并迁移；新键优先；服务端配置（`narutoloading-server.properties`）不动。
- **渲染**：仍使用 `entityTranslucent`；alpha 只是顶点颜色，不新增 shader 分支；光影包兼容性不受影响。
- **出错面**：保留帧占用 GPU 显存；用 `decoderSlots + 4` 上限与 LRU 控制。若显卡内存紧张，可把 `releaseDelay` 设为 0。
- **音频线程粒度**：`AudioProducer` 每 ~100 ms 处理一次音量变化；250 ms 淡出足够平滑，但如需更细腻的淡出，可在生产者的 chunk 循环里做 20 ms 步进（后续增强，不阻塞本设计）。
- **行为变化**：可见的远处墙可能继续解码，CPU 占用比旧版略高；这是为了消除"看得见却冻结"的体验问题。槽位与预设提供回退。
- **暂停语义**：暂停菜单不再释放解码器，恢复更快；如果玩家长时间挂机，可在暂停超过 30 秒后释放（可作为高级选项，默认关闭）。

## 7. 验收清单

1. 站在墙前不动，把距离从 40 格走到 70 格：音频在 32 格附近平滑衰减到 0，视频在可见期间保持播放；回头仍能看到画面。
2. 在 32 格内转头 180°：声音不断、不爆音；视频停止解码，画面保留；转回来 < 1 秒内继续动。
3. 站在 4 面墙中间，槽位设为 2：正对的两面播放，背对的两面保留最后一帧；没有声音被硬切（可听集合独立）。
4. 在 48 格边界来回走动：不出现反复启停或画面闪烁（迟滞 + `pauseDelay` + 淡入淡出）。
5. 打开暂停菜单：音频 250 ms 淡出，视频冻结；关闭后从原位置继续，无明显卡顿。
6. 删除一面正在发声的墙：音频淡出后停止，不爆音；维度切换/断线：所有解码器与 source 释放，无孤儿进程。
7. 长时间（30 分钟）观察：ffmpeg 进程数不超过槽位；纹理/FBO 不增长；`/narutoloading stats` 的数字与真实状态一致。
8. 旧配置（只有旧键）启动：行为迁移正确，UI 显示新名称，保存后写入新键。

## 8. 决策记录

| 编号 | 决策 | 理由 |
| --- | --- | --- |
| D1 | `decodeRange` 是"保证解码距离"，不是硬切断 | 解决"看得见却被断播"的核心投诉 |
| D2 | 音频完全独立于可见性与视频状态 | 尊重距离衰减设计；避免转头断音 |
| D3 | 默认保留最后一帧 10 秒，期间不释放纹理 | 让"暂停解码"不可感知；成本可控 |
| D4 | 视频淡入淡出 200 ms、音频 250 ms | 足够掩盖调度切换，又不拖沓 |
| D5 | 预设只是显式值的快捷方式 | 避免隐藏逻辑与"看起来能调但没用"的选项 |
| D6 | 不改变墙数据/协议/渲染路径 | 降低回归面，保持光影兼容 |

## 9. 待确认

- "视野外暂停解码"是否还需要暴露为开关？本设计保留，但语义改为"只停解码"；如果希望进一步简化，可以默认常开并只留高级项。
- 槽位默认 4 是否合适？低配预设可降到 2，画质预设可到 6–8，需实机测 CPU。
- 保留帧的 GPU 成本在大型多墙场景是否可接受？需要实测 4K 墙 × 6 面的显存占用。
- 3D 音频是否进入下一阶段？当前只做增益平滑；若做，需要统一的 `AudioEngine`（见 ROADMAP P4）。
