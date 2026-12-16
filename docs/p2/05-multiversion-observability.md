# P2.5 双版本维护与运行时可观测性

> 目标：让 1.20.1 / 1.21.1 的差异可管理，让“墙卡/黑屏/掉帧”能在游戏内定位到具体环节。

## 1. 当前双版本状态

- 分支：`new-1.20.1`（Forge 1.20.1，Java 17）与 `new-1.21.1`（NeoForge 1.21.1，Java 21），手工合并。
- `build.gradle` 已有 `versions` 映射：
  - `1.20.1` → Forge `47.4.28`、Parchment `2023.09.03`、Java 17、ModernUI `1.20.1-3.12.0.1`。
  - `1.21.1` → NeoForge `21.1.259`、Parchment `2024.11.17`、Java 21、ModernUI `1.21.1-3.13.0.1`。
- `.github/workflows/publish.yml` 在 release 时按分支矩阵构建并发布；`.github/workflows/build.yml` 在 push/PR 时根据 `minecraft_version` 选择 JDK。
- 差异点主要集中在：网络注册/消息 API、`ResourceLocation` 构造、`SavedData`/注册表访问、事件总线、Mixin 目标类。

## 2. 维护策略

### 2.1 短期：分支 + 兼容层（推荐）

- 保持两个分支，但把版本差异收敛到 `src/main/java/.../compat/`：
  - `NetworkCompat`：1.20.1 的 `SimpleChannel` 与 1.21 的 payload/handler 注册。
  - `ResourceCompat`：`ResourceLocation` 构造/解析差异。
  - `DataCompat`：`SavedData`、注册表访问、组件/NBT 差异。
  - `EventCompat`：事件类型/总线差异。
- 业务代码只依赖 compat 接口；Mixin 仍按分支单独维护，但目标方法/注入点写进文档。
- 合并顺序固定：先合并 `new-1.20.1` → `new-1.21.1`，每次合并后两个分支都跑 `gradlew build`；发布前两边都跑一次客户端冒烟（用户手动）。
- 新增/修改 NBT 字段、网络包、配置键时，必须在两边同时记录，避免“只在一个分支能读”的隐性不兼容。

### 2.2 中期：评估 Stonecutter

Stonecutter 可以用单分支 + 预处理注释维护多版本，减少手工合并。但它会改变：

- Gradle 配置、源码目录、IDE 索引、CI 矩阵；
- 预处理注释对现有代码的侵入；
- Loom/Forge/NeoForge 的映射与依赖解析。

建议在 P2.1/P2.2 稳定后再做一次 PoC，只迁移一个简单模块（如 `ServerConfig`/`MediaNaming`），验证：

1. 两版本都能编译、运行；
2. IDE 跳转/补全可用；
3. CI 构建产物与现有一致；
4. 回滚成本可接受。

PoC 不通过就继续分支 + compat，不为了“先进”强行迁移。

### 2.3 版本矩阵文档

新增 `docs/MULTIVERSION.md`（或在本文维护）：

- 每个分支的 Minecraft/Forge/NeoForge/Java/ModernUI/NarutoUI 版本；
- 已知 API 差异和对应 compat 类；
- 合并 checklist：
  - [ ] `gradle.properties` 的 `minecraft_version`/`mod_version` 同步；
  - [ ] `mods.toml`/`neoforge.mods.toml` 依赖范围同步；
  - [ ] NBT/网络协议版本提升；
  - [ ] 两个分支 `gradlew build`；
  - [ ] 手动启动冒烟（用户执行，不跑 `runClient`）。

## 3. 当前可观测性

- `wall/client/WallDebugCommand.java`：`/narutoloading wall debug` 列出墙数、激活数、距离、位置、缓冲帧数。
- `playback/produce/util/TimeCosts.java`：记录 `onBuilt`/`frameLoop` 的 avg/p50/p95/max，`debugTimeCosts` 开关控制输出。
- `playback/produce/ErrorLog.java`：把 FFmpeg stderr 写到 `logs/narutoloading-error.log`，启动时压缩轮转。
- `NarutoLog`：已支持 premain 安全日志，但仍有约 54 处 `System.err` 分散在 agent/playback/wall/UI。
- 缺口：没有全局计数（活跃解码进程、原生内存、丢帧、纹理上传耗时、网络包大小、拒绝次数），也没有 HUD/统计命令。

## 4. 指标设计

新增 `core/metrics/NarutoMetrics.java`：

```java
public final class NarutoMetrics {
    public static final Counter WALLS_ACTIVE = ...
    public static final Counter DECODERS_ACTIVE = ...
    public static final Gauge DECODE_BUFFER_BYTES = ...
    public static final Counter FRAMES_DECODED = ...
    public static final Counter FRAMES_STARVED = ...
    public static final Timer FRAME_UPLOAD = ...
    public static final Counter WALL_UPDATE_REJECTED = ...
    public static final Counter SYNC_BYTES = ...
}
```

要求：

- 无锁/低开销：`LongAdder`、`AtomicInteger`、环形窗口（`TimeCosts` 可复用）。
- 关闭时不分配/不统计；默认只保留最近 5 分钟窗口。
- 指标只在客户端运行时采集；服务端只统计墙数量/拒绝/同步字节。
- 不记录玩家隐私内容（媒体绝对路径、IP）。

### 4.1 统计命令

`/narutoloading stats`（客户端，权限 0）：

```text
walls: 12 total, 4 active, 2 dormant, 6 other dimension
decoders: 3/8, buffer 210/384 MB
video: 59.8 fps, dropped 2, starved 1, upload avg 1.8ms p95 3.2ms
audio: 2 sources, device ok
network: wall sync 12.4 KB, last reject 0
```

OP/服务器版本可加 `/narutoloading stats server`，显示维度墙数、配额使用、拒绝计数、审计最近记录数。

### 4.2 调试 HUD

可选开关（默认关闭）：

- 左上角小面板：FPS、活跃墙、解码进程、原生内存、丢帧/饥饿、上传耗时。
- 使用现有 `RenderLevelStageEvent`/`RenderGuiEvent` 绘制，不引入新依赖。
- HUD 只在开启 `debugOverlay` 时显示；不进入正式录制/截图默认画面。

## 5. 日志与进程健壮性

1. **迁移日志**：把剩余 `System.err` 逐步换成 `NarutoLog`；`agent` 包保留 premain 安全的调用方式（`NarutoLog` 已做反射回退）。
2. **审计日志**：P2.1 的 `WallAudit` 使用 `NarutoLog.info`，字段固定，便于 grep。
3. **FFmpeg 看门狗**：`ProcessRunner` 增加无输出超时（P2.4），错误日志限速/轮转；避免一个卡死进程拖住整个墙。
4. **拒绝反馈**：`ServerPacketHandler.reject` 从 debug 日志升级为“日志 + 玩家提示”，按玩家节流。
5. **JFR/Spark 文档**：在 `docs/admin/profiling.md` 给出采集步骤：
   - JFR：`-XX:StartFlightRecording=...`，关注 `jdk.ExecutionSample`、`jdk.NativeMethodSample`。
   - Spark：`/spark profiler start --timeout 60`，看 decode/upload 线程。
   - 说明如何只报告“墙卡”而不上传完整日志/媒体。

## 6. 落地步骤

1. **指标骨架**：`NarutoMetrics` + `TimeCosts` 复用 + 关键路径埋点（`WallManager`、`AbstractTV`、`WallBufferRenderer`、`AudioProducer`、网络发送）。
2. **统计命令**：先客户端 `/narutoloading stats`，再服务端视图。
3. **调试 HUD**：可选开关，默认关闭；避免影响正常渲染。
4. **日志迁移**：按文件批次替换 `System.err`，每批构建 + 客户端冒烟。
5. **进程健壮性**：`ProcessRunner` 超时/输出上限；与 P2.4 预算一起验证。
6. **多版本**：补 `MULTIVERSION.md`、合并 checklist、CI 双分支构建；Stonecutter PoC 另开分支。

## 7. 验收

- `/narutoloading stats` 能在 1 秒内给出墙/解码/内存/丢帧/网络数据。
- 调试 HUD 开关生效且默认关闭；关闭后无额外渲染开销。
- 一个 FFmpeg 卡死会在 `decoderStallTimeoutSec` 内被结束，墙显示错误状态。
- 服务器拒绝操作既有日志又有玩家提示，且不会刷屏。
- 两个版本分支都能构建；合并 checklist 被实际执行。

## 8. 风险

- **指标开销**：高频计时可能影响帧率；只在关键路径采样，避免每帧格式化字符串。
- **HUD 兼容**：Modern UI/其他 HUD 模组可能冲突；默认关闭，提供位置/缩放配置。
- **日志过多**：迁移时不要把所有 debug 改成 info；保持级别语义。
- **Stonecutter 迁移**：会打乱现有分支/CI；先 PoC，失败就回退，不在 P2 主线强推。
