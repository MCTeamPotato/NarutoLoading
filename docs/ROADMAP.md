# NarutoLoading 演进路线

> 配套阅读：[DESIGN-REVIEW.md](DESIGN-REVIEW.md)（现状、问题编号 R1–R15）。
> 本文是设计稿，不是已实现功能的说明；每个阶段完成后再回写状态。

## 0. 为什么要小步走

仓库历史里曾有一版把"治理 + 分页 + 管理员界面 + 媒体指纹 + 指标 + 解码预算"一次性做完的改动，合入后整体 revert（`de9a6b2`）。那次尝试的方向并不差，问题在于：

- 数据模型、协议、UI、播放器同时变化，任何一处回归都难以判断来自哪一层；
- 无法只发布"治理"而不带"指纹"，线上验证粒度太粗；
- 回滚只能整包回滚，期间积累的其它修复一起丢失。

因此本路线把工作拆成**可独立发布、可独立回滚**的阶段。每个阶段的默认前提是：旧存档能读、旧客户端行为不变、premain 路径不受影响。

## 1. 设计原则

1. **行为兼容优先。** 新字段一律有默认值；旧 NBT、旧配置、旧墙不迁移也能跑。
2. **协议先加字段，再考虑 bump。** 墙的同步数据是 NBT，可增量加字段；只有无法降级的变化才提升 `NarutoNetwork.PROTOCOL_VERSION`（当前为 `"1"`），并且必须准备旧客户端路径，否则升级即断连。
3. **服务端权威。** 客户端的禁用/只读只是体验优化，任何写操作最终由服务端校验。
4. **premain 安全。** `agent`/`early` 路径不得引入游戏类或硬依赖 Log4j/SLF4J；日志与进程管理必须能在极早阶段降级运行。
5. **失败可见。** 解码失败、媒体缺失、预算不足、权限拒绝都要有玩家可读状态，不能黑屏或静默跳过。
6. **先骨架后功能。** 日志、进程守卫、配置校验、协议能力协商先落地，后续阶段复用，避免每个功能各写一套。
7. **共享解码，不共享 GL 资源。** 多墙可以共享同一部片的解码结果，但每面墙的纹理/framebuffer 独立，渲染路径不回退到"直接在 world pass 画自定义 shader"。
8. **不投机测试。** 不为覆盖率补测试；只给纯逻辑与新行为补必要验证（几何、命名、配置往返、包编解码）。

## 2. 阶段总览

| 阶段 | 主题 | 解决 | 规模 | 依赖 |
| --- | --- | --- | --- | --- |
| P0 | 工程底座 | R6/R7/R8/R13/R14/R15 | S–M | 无 |
| P1 | 墙治理 | R1 | M | P0 的配置/日志 |
| P2 | 同步可扩展 | R2 | M | P1 的 WallSettings 字段 |
| P3 | 媒体一致性 | R3 | M | P1/P2 的同步骨架 |
| P4 | 播放成本 | R4/R5/R10 | L | P0 的进程守卫 |
| P5 | 媒体库与创作 | R9/R11 | L | P3 的指纹/缩略图 |
| P6 | 可观测与版本 | R7/R8/R12 | M | P0/P4 |
| P7 | 管理与社区 | 体验闭环 | M | P1/P6 |

```
P0 → P1 → P2 → P3.1 → P4 → P5
                └─→ P3.2 ─┘
P0 ─────────────→ P6 → P7
```

推荐发布顺序：**P0 → P1 → P2 → P3 第一步 → P4 → P3 指纹 → P5 → P6 → P7**。

理由：P3 第一步（客户端上报"我有哪些媒体名"）成本很低，可以紧跟 P1/P2 先解决"空白墙无解释"；P4 是线上稳定性问题，必须早于媒体库的花哨功能；P6 的指标在 P4 之后才有东西可测。

---

## P0 工程底座

> 状态：**已完成**（2026-12-17）：`NarutoLog`/`ILogger` 双层日志、`ProcessGuard`、配置 clamp 与 `/narutoloading reload`、能力上报、JUnit 测试骨架、UTF-8 编译。`MixinMinecraft` 与 `MixinWindow` 两处帧率注入经确认同时保留（有意的双路径覆盖，非重复代码，详见下文"卫生"）。

**目标**：不改玩家可见行为，把后续阶段要复用的基础设施补齐。

**设计要点**

- 日志双层：`ILogger` 接口以 `default` 方法直接走 `System.out/err`（带 `[LEVEL] [NarutoLoading]` 前缀、异常带堆栈），premain/极早阶段无依赖可用；`NarutoLogger implements ILogger` 全部覆写为 `LogManager.getLogger("NarutoLoading")`，游戏内走 Log4j；`NarutoLog` 持有 `volatile ILogger` 并统一委托，`NarutoLoading` 构造时切到 `NarutoLogger`。不做运行时反射探测。
- `ProcessGuard`：统一登记所有外部进程（ffmpeg、ffprobe、yt-dlp），提供超时、取消、退出码回传、关闭时兜底 kill；`Executable` 与 `ProcessRunner` 改为走它。
- 配置校验：`Setting<T>` 读取时 clamp，写入时拒绝越界；`ServerConfig` 支持 `/narutoloading reload` 重新解析（客户端配置仍以文件为准）。
- 协议常量集中：`PROTOCOL_VERSION`、包 id、能力位集中到一处；登录时交换能力（是否装有 mod、是否支持分页、是否支持媒体可用性上报），为 P2/P3 留接口。
- 测试骨架：新增 `src/test` 与 JUnit 5；先覆盖纯函数：`Wall` 角点归一化/轴判定/面排序、`MediaNaming` 分组与覆盖判断、`Setting` 编解码往返、消息 encode/decode 往返。
- 卫生：修正 `WallInteractions` 乱码注释、编译统一 UTF-8、`Executable` 不再 `printStackTrace`。帧率解锁保持 `MixinMinecraft` + `MixinWindow` 双注入：原版 `Minecraft#getFramerateLimit` 委托给 `Window`，但第三方 mod 可能直调任一方，两处都挂覆盖两条路径；`Math.max` 幂等，重复提升上限不产生副作用。**此项为已决结论，后续重构不得当作冗余删除。**

**改动面**：`core/util`、`core/tool`、`config`、`network/NarutoNetwork`、零散日志调用点。

**兼容与回滚**：行为不变；`ProcessGuard` 可通过配置退回旧路径（超时=0 表示不限制）。可整阶段 revert。

**验收**

- 日志格式统一，premain 阶段也能看到早期视频的失败原因；
- 关闭游戏/切换世界后没有残留 ffmpeg/yt-dlp 进程；
- `./gradlew test` 可运行且覆盖上述纯逻辑；
- 游戏内与 premain 两种环境都能正常启动视频。

---

## P1 墙治理

> 状态：**已落地**（2026-12-17）。`WallSettings` 增加 `owner`/`createdAt`/`updatedBy`，新增 `WallPolicy`（`open|owner|permission` + 配额 + 创建冷却）、`WallAudit`（`[AUDIT]` 日志）、`/narutoloading wall claim`；服务端写路径全部接入策略校验并给玩家可读提示；客户端通过 `WallPolicyMessage` 同步策略并在墙页显示所有者、置灰越权控件。因新增了策略同步包，`PROTOCOL_VERSION` 从 `2` 升到 `3`（原计划"不 bump"仅适用于纯 NBT 增量）。

**目标**：让公开服可以放心开墙。这是当前最大的安全缺口。

**设计要点**

- `WallSettings` 增加可选字段：`owner`（UUID 字符串）、`createdAt`、`updatedBy`。`fromTag` 缺失时 `owner = null`，视为 legacy；`Wall` 与 `WallIdentity` 不变。
- 服务端策略集中在 `WallPolicy`，统一入口校验"谁可以对这面墙做什么"：
  - `wallPolicy = open | owner | permission`（默认建议 `owner`，但保留 `open` 让现有服平滑）；
  - `maxWallsPerPlayer` / `maxAreaPerPlayer` / `createCooldownSeconds`；
  - `allowPublicClean`、`allowPublicEdit`、`adminPermissionLevel`。
- 计数按"维度内 + 全局"两层，避免玩家在多个维度刷墙；创建冷却与 `WallBuilder` 现有 10 tick 点击冷却分开。
- 审计：创建、改片、删除、清空写 `NarutoLog.audit`，可选单独轮转文件；日志包含玩家、墙 id、操作、结果。
- `clean` 收紧：仅 owner 或管理员；保留面积上限；"是否掉落"可配置（默认沿用现状）。
- 客户端 UI 展示 owner 与只读状态，禁用无效控件；但服务端仍独立校验。
- 旧数据迁移策略：首次加载时若 `wallPolicy != open` 且 `owner == null`，按"无主墙仅管理员可改"处理，并在管理员命令里提供一次性认领。

**改动面**：`wall/WallSettings`、`wall/WallCodec`、`wall/data/WallStorage`、`wall/server/WallPolicy`（新）、`ServerConfig`、`ServerPacketHandler`、`WallInteractions`、`WallsPage`。

**兼容与回滚**：NBT 增量字段，旧客户端忽略；旧服务端收到新客户端请求时行为不变。协议因新增 `WallPolicyMessage` 从 `2` 升到 `3`，新旧客户端不能混连。`owner` 字段可整段忽略，回滚安全。

**验收**

- 非 owner 的编辑/删除/清空被拒，并有玩家可读提示；
- 旧存档加载后墙仍可用，管理员可认领；
- 配额与冷却生效，绕过 UI 直接发包同样被拒；
- 审计日志能还原一次完整操作链。

---

## P2 同步可扩展

**目标**：墙数量增长后，登录/换维度不被单包拖垮。

**设计要点**

- 分页同步：`SyncBegin{token, totalPages, revision}` → `SyncPage{token, index, ListTag}` → `SyncEnd{token}`。客户端聚合后一次性 `applyRemote`，避免半套墙的中间态。
- 分页按**字节预算**而不是固定条数（建议 16–32 KB/页），因为单个 Wall NBT 可能很大（四个角、媒体名、owner）。
- 增加 `revision`（`WallStorage` 每次写操作自增）：客户端已有同一 revision 时只收 `SyncNotModified`，减少重复传输。
- 增量消息带 `revision`：客户端丢弃旧 revision 的 `Put/Update/Remove`，解决乱序覆盖。`WallUpdateMessage` 目前是"角点 + 媒体名 + 音量"的字段式结构，加 revision 时保持字段式，不要改成整包 NBT，否则单条增量会变大。
- 可选的空间订阅（后续优化，不在本阶段强制）：客户端上报所在区块/关注半径，服务端只推该范围；先做分页，保证大服能连上。
- 协议能力协商：P0 的能力位决定走新分页还是旧全量包；旧客户端继续走旧路径。

**改动面**：`network/message/*`、`NarutoNetwork`、`wall/data/WallStorage`、`ClientPacketHandler`、`ServerPacketHandler`、`WallInteractions`。

**兼容与回滚**：新增消息与能力位；旧消息保留一个版本周期。回滚只需让服务端对所有人走旧路径。

**验收**

- 1000 面墙的维度登录不超包、不卡客户端 tick；
- 分页中途断开不产生"半套墙"；
- 旧客户端连新服务端仍能看到墙；
- revision 乱序时最终状态正确。

---

## P3 媒体一致性

**目标**：解决"墙在，但画面是空的"这一最常见玩家困惑，并让管理员知道谁缺片。

**分两步，第一步很轻，建议紧跟 P1/P2 发布。**

### P3.1 媒体名可用性（低成本）

- 客户端在登录/进入世界后上报"本机可播放的媒体名集合"（只发名字，分批、有上限；或先发数量+摘要，服务端按需请求）。
- 服务端在内存中维护 `player → media names`；不落盘，退出即清。
- 墙编辑器/列表显示"本机缺少此片"；管理员命令可查某面墙有哪些在线玩家能播放。
- 不改变任何播放逻辑，缺片时仍按现有占位逻辑处理，只是多了提示。

### P3.2 指纹与缩略图

- `MediaFingerprint`：文件大小 + 采样哈希（首/中/尾各 64 KB，或全文件 xxhash 可选）+ 时长 + 分辨率。墙 NBT 可选存 `fingerprint`；旧墙没有则跳过校验。
- 客户端匹配到同名但指纹不同时提示"文件版本不一致"，并允许"仍要播放"。
- 缩略图在客户端本地生成（ffmpeg `-ss` 取一帧），缓存为 PNG；用于墙编辑器和缺失占位，**不通过服务器传输**。
- 媒体分发保持非目标。若未来要做，必须单独立项并满足：管理员显式开启、局域网/HTTP 可选、只传原始文件、玩家明确同意、带宽/磁盘配额。

**改动面**：`media/MediaFingerprints`（新）、`media/MediaThumbnails`（新）、`network`（能力上报与查询）、`WallsPage`、`Wall` NBT。

**兼容与回滚**：指纹可缺省；不上报的客户端只是看不到"缺失"提示；回滚后墙照常播放。

**验收**

- 缺片时玩家能看到明确提示与占位图，而不是黑屏；
- 指纹不一致有提示，且不强制阻止播放；
- 不产生任何自动的媒体网络传输；
- 旧存档、旧客户端行为不变。

---

## P4 播放成本

**目标**：把"每墙一套全栈"改成"共享解码 + 受控资源"，这是多墙场景的稳定性基础。

> 状态：暂缓（2026-12-17）。当前已移除世界墙的距离/并发/可见性/发声数量限制，先不做性能妥协；共享解码与全局预算等稳定性问题后续再评估。

**设计要点**

1. **DecodeSession（共享解码）**
   - 键：`(媒体绝对路径, 缩放宽高, fps, startSec)`；值为单个 FFmpeg 进程 + 帧环。
   - 当前 `fetch()` 会 `poll` 掉旧帧（破坏性），共享需要改成**环形缓冲 + 每消费者游标 + 帧引用计数**：只有所有游标都越过且容量不足时才回收。
   - 墙按自己的 `TimeLine` 位置取最近帧；时间轴位置相同（默认按全局时钟对齐）时天然共享同一帧。
   - 引用计数归零后延迟关闭（例如 5 秒），避免玩家频繁转身导致反复启停 FFmpeg。
2. **全局原生内存预算**
   - 用 `NativeBudget` 取代 `NarutoProducers.WORLD_MAX_BUFFER_BYTES` 的"每生产者 256 MB"语义：全局上限（如 512 MB）内按墙的距离/可见性分配；不足时最远的墙进入"预算暂停"状态并显示原因。
   - 保留"时长 × 字节"双约束，但以全局预算为准。
3. **共享解码、独立纹理**
   - 解码帧共享，`YuvTextures`/`DynamicTexture`/framebuffer 仍每墙一份：不同墙的朝向、UV、光照、面剔除不同，复用 GL 资源会引入同步与状态污染。
   - 同片同分辨率时可以减少 CPU 上传：先在共享纹理上做 YUV→RGBA，再 `glBlitFramebuffer`/纹理拷贝到各墙 FBO（可选优化，先不做）。
4. **AudioEngine（单一音频设备）**
   - 进程内一个 `ALCdevice`/`ALCcontext`，每面墙一个或一组 `AL source`；统一设置听者位置/朝向与 master gain。
   - 距离衰减、最近 N 面选择从 `WallManager` 迁移为"请求 source 音量"，保持现有配置语义。
   - 设备打开失败只报告一次并全局静音，不再每个生产者各报一次。
5. **时钟与 A/V 同步**
   - 有音频时以音频播放位置为主时钟（`AL_SAMPLE_OFFSET` / 已播放采样数），视频按位置取帧；每 N 秒校正漂移。
   - 无音频时保留现有 `TimeLine`。
   - 暂停/恢复语义统一定义：暂停 = 停 source + 停取帧 + 保留缓冲；恢复 = 按当前位置重建或续播（二选一并写进文档）。
6. **硬件解码**
   - 暴露 `hwaccel = auto | off`；`auto` 启动失败自动回退软件解码，并记录一次可见提示。
   - 硬件解码只影响解码进程参数，不改变帧格式契约。

**改动面**：`playback/produce`（新 `DecodeSession`、`NativeBudget`）、`playback/AbstractTV`、`playback/produce/audio/AudioProducer`、`wall/client/WallManager`、`WallTV`、`NarutoProducers`、配置页。

**兼容与回滚**：对外接口（`AbstractTV` 的 setup/tick/synchronize）保持不变，内部替换生产者；提供 `sharedDecode = off` 退回"每墙一进程"的旧行为。回滚不影响存档与协议。

**验收**

- 同片 4 面墙只出现 1 个 ffmpeg 进程；
- 高分辨率多墙场景内存峰值受全局预算约束，超限有可读状态；
- 音频设备数量为 1，断 device 时整机静音但不崩；
- 长时间播放 A/V 漂移在可接受范围（例如 < 100 ms）；
- 切换维度/退出世界后无残留进程与 source。

---

## P5 媒体库与创作

**目标**：从"能播"走向"好用"。

**设计要点**

- `LibraryStore`：持久化媒体元数据（名称、时长、fps、宽高、音轨、指纹、缩略图、标签、收藏、最近播放），放在媒体目录旁或 `config/narutoloading-library.json`；以 `mtime + size + fingerprint` 判断失效。
- 多根目录 + 搜索/排序/收藏；缩略图懒生成，避免打开页面时集中跑 ffmpeg。
- 播放列表：有序列表、每墙可绑定列表、随机播放用"洗牌袋"避免连续重复；切歌沿用现有预热路径。
- 创作参数：`in/out` 裁切（`VideoArgs.startSec` 已有，补 `endSec`/循环点）、`fit = stretch | cover | contain`、镜像/旋转、音量归一化。
- 字幕：优先做外挂 SRT → GUI 叠加（不依赖 shader 编译选项）；烧录字幕作为可选。
- 墙形态：先支持"同一平面上的任意四边形"（自定义 quad + 逐顶点 UV），轴对齐矩形保留快路径；多面体/曲面另立实验分支，不进入主线。
- 墙身份：主键仍是四角+维度（避免存档迁移），新增 `revision` 与可选的"迁移工具"（框移动后按旧 id 重绑定）。

**改动面**：`media`（`LibraryStore`、`MediaThumbnails`）、`media/ffmpeg/data/VideoArgs`、`WallsPage`/`MediaPage`、`wall/geometry`、`WallBufferRenderer`。

**兼容与回滚**：新字段全部可缺省；旧墙没有播放列表/裁切时按默认行为播放；渲染快路径不变。

**验收**

- 媒体库有缩略图、搜索、收藏，打开页面不阻塞客户端线程；
- 每墙可选裁切与 fit，宽高比不再强制拉伸；
- 旧墙、旧媒体文件无需迁移即可播放。

---

## P6 可观测性与版本策略

**目标**：出问题能定位，版本声明可信。

**设计要点**

- 指标：每墙 `bufferedFrames`、`droppedFrames`、`decodeMs`、`uploadMs`、`audioUnderruns`、`budgetUsed`；`/narutoloading stats`（客户端命令）输出摘要，可选 HUD。
- 错误面板：播放失败时在墙编辑器/加载屏显示原因（ffmpeg 退出码、shader 编译失败、媒体缺失），并提供"打开日志"。
- 看门狗：ffmpeg 连续 N 秒无输出 → 重启并计数；超过 M 次标记该墙为"失败"并停止重试，避免无限重启。
- 生命周期收敛：世界卸载、换维度、断线、屏幕关闭时显式停止墙/加载屏播放器，并断言无残留进程/纹理。
- 静态状态收敛（渐进）：把 `WallManager`、`FadeCenter` 等改为实例并由客户端会话持有；保留静态门面以兼容调用点。
- 版本策略二选一：
  - **(a) 收缩**：删除 `build.gradle` 中未适配的 1.21.1/NeoForge 分支，文档明确只支持 1.20.1 Forge；
  - **(b) 适配层**：新增 `platform` 包隔离 Forge/NeoForge 差异（网络 API、事件、SavedData），配 CI matrix。工作量显著，建议在确有 1.21 需求时再做。
- CI：恢复 `build.yml`（构建 + 测试）；发布仍用 `publish.yml`。

**改动面**：`core/metrics`（新）、`wall/client/*Command`、`playback/*`、`build.gradle`、`.github/workflows`。

**兼容与回滚**：指标与命令是新增；版本策略只影响构建产物，不影响存档。

**验收**

- 能通过 stats 区分"解码慢 / 上传慢 / 网络慢 / 预算不足"；
- 播放失败有 UI 原因与日志入口；
- 进程/纹理在生命周期边界无泄漏；
- 构建脚本与实际支持版本一致，CI 可复现。

---

## P7 管理与社区

**目标**：把治理与文档闭环到玩家和管理员手里。

**设计要点**

- 管理员界面：独立页面，分页墙列表、搜索、传送、删除、配额编辑、审计查看；按 P1 的协议小步增加，不重复"一次性大屏"。UI 设计见 [ADMIN-WALLS-SCREEN.md](ADMIN-WALLS-SCREEN.md)（M1 当前维度只读+处置 → M2 全维度分页 → M3 批量）。
- 文档：以本 `docs/` 为基础补管理员指南、常见问题（缺片、黑屏、卡顿、光影）；README 与 CurseForge 文案保持一致。
- i18n 流程：`en_us`/`zh_cn` 为基线，新增语言走 PR 模板与键检查脚本。
- 更新检查（可选、默认关闭）：只查版本号，不上传任何使用数据。
- 预设：低配/均衡/高画质三档，映射到分辨率、并发墙数、预算。

**改动面**：`client/ui/admin`（新）、`network`、资源语言文件、README/docs。

**兼容与回滚**：纯增量；管理员界面失败不影响核心播放。

**验收**

- 管理员能在游戏内完成"查看—定位—处置—审计"闭环；
- 新玩家按文档能独立完成 FFmpeg/yt-dlp 配置与首面墙；
- 翻译键无缺失。

---

## 架构决策记录（ADR 简表）

| 编号 | 决策 | 理由 | 影响 |
| --- | --- | --- | --- |
| ADR-1 | 媒体身份以名称为主，指纹为辅 | 现有墙、导入、下载都围绕名字；改名即换片符合直觉 | 指纹只做校验与提示，不做自动重绑定 |
| ADR-2 | 墙主键保持"四角 + 维度"，新增 owner/revision 等附属字段 | 避免存档迁移与协议破坏 | 移动框仍会失配，另做迁移工具而不是改主键 |
| ADR-3 | 协议优先 NBT/能力位增量，破坏性变更才 bump 版本 | Forge 的 `acceptMissingOr` 在版本不符时直接拒绝连接，bump 代价高 | 新功能默认对旧客户端可降级 |
| ADR-4 | 默认不传输媒体文件 | 带宽、磁盘、版权与同意成本都高 | 缺片用提示与本地导入解决；分发另立实验项 |
| ADR-5 | 共享解码，不共享 GL 纹理/FBO | 渲染朝向、UV、光照、剔除每墙不同；共享 GL 状态易污染 | P4 的共享只发生在解码层 |
| ADR-6 | 先单版本（1.20.1 Forge），确有需求再做 platform 适配 | 当前源码 0 个 NeoForge import，双版本声明不可信 | 文档与构建脚本先对齐现实 |
| ADR-7 | 阶段可独立发布与回滚 | 历史整体式 P2 被 revert 的教训 | 每阶段提供开关或旧路径 |

## 里程碑验收（汇总）

- **P0 完成**：日志/进程/配置/测试骨架就绪，行为不变。
- **P1 完成**：非 owner 无法改删清；配额与审计生效；旧存档可读。
- **P2 完成**：千墙登录不超包；分页失败无脏状态；旧客户端兼容。
- **P3 完成**：缺片/指纹不符有明确 UI；缩略图本地生成；无自动媒体传输。
- **P4 完成**：同片多墙共享解码；全局内存预算；单一音频设备；A/V 漂移受控。
- **P5 完成**：媒体库可搜索/收藏/缩略图；墙支持裁切与 fit；旧数据无需迁移。
- **P6 完成**：stats 能定位瓶颈；错误可见；无孤儿进程；版本声明可信。
- **P7 完成**：管理员闭环、文档、i18n、预设可用。

## 风险登记

| 风险 | 说明 | 缓解 |
| --- | --- | --- |
| 共享解码的帧生命周期 | 当前 `fetch()` 是破坏性的，改共享需要引用计数，容易出现"某面墙把别人的帧吃掉" | 先写几何/游标单测；用环形缓冲 + 每消费者游标；保留旧路径开关 |
| 协议兼容 | bump 版本会直接拒绝旧客户端（`acceptMissingOr` 只接受缺失或匹配） | 优先增量字段与能力位；bump 需同时提供旧路径与明确提示 |
| 光影包兼容 | 自定义 shader 在 world pass 可能被 g-buffer 忽略 | 维持 FBO→RGBA→`entityTranslucent`；任何渲染改动先在 Iris/Embeddium 下验收 |
| premain 约束 | 早期阶段没有游戏类/日志，探测可能阻塞首帧 | P0 的 `NarutoLog`/`ProcessGuard` 双环境可用；探测加超时并允许"稍后再试" |
| 版权与分发 | 视频文件是用户资产，服务器分发风险高 | ADR-4；下载仅用户主动触发；文档声明不捆绑媒体 |
| 版本适配成本 | 1.21/NeoForge 网络与数据 API 差异大 | ADR-6；先收缩声明，需求明确后再做适配层 |
| 静态状态 | 世界切换/重连的清理靠手工 | P6 渐进实例化；之前先补生命周期断言与日志 |

## 明确不做（防止范围膨胀）

- 不重写 Modern UI/NarutoUI 的设置框架；
- 不在 P4 之前做播放列表、字幕、缩略图；
- 不做服务器端转码/切片/CDN；
- 不做"自动把服务器视频同步到所有客户端"的默认行为；
- 不为尚未支持的版本写"看起来能编译"的条件分支。

## 变更记录

| 日期 | 变更 |
| --- | --- |
| 2026-12-17 | 初版：P0–P7 路线、ADR、里程碑与风险登记 |
| 2026-12-17 | P0 标记完成：日志改为 `ILogger`/`NarutoLogger` 双层；帧率双注入确认为有意保留，从待办移除 |
| 2026-12-17 | P1 落地：墙归属与 `WallPolicy`、配额/冷却、审计、`wall claim`、客户端只读 UI；协议升到 `3` |
| 2026-12-17 | P7 管理员屏幕 M1 落地：`/narutoloading admin`、搜索/排序/详情/传送/认领/改片/清空/删除；协议升到 `4` |
