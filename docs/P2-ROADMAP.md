# NarutoLoading P2 路线图

> 状态：方案稿，基于 2026-12 对当前代码的审阅。P2 不一次性全做，按阶段落地；每阶段先确认行为变化，再改数据结构和协议。

## 1. P2 目标

P2 不再补基础功能，而是解决四类结构性问题：

1. **服务器安全**：视频墙的建立、编辑、删除、清空目前默认对所有人开放，缺少所有权、配额、限流和审计。
2. **播放成本**：每个视频墙独立启动 FFmpeg、独立分配最多 256 MB 原生缓冲、独立打开 OpenAL 设备；多墙同片时成本线性增长。
3. **媒体一致性**：服务器只同步媒体名字，其他玩家没有同名文件时墙是空白；没有哈希、缩略图和缺失状态提示。
4. **可维护性**：双分支手工合并、日志仍散落 `System.err`、没有运行时指标，出问题只能靠用户日志猜。

P2 的收益应该体现在：公开服可以放心开墙、多墙场景不炸内存、玩家能看懂“为什么这面墙不显示”、维护者能定位卡顿来自解码/上传/网络中的哪一段。

## 2. 非目标

- 不在 P2 引入服务器端视频转码/切片服务；媒体分发只做可选的原始文件传输。
- 不重写 Modern UI/Naruto UI 的设置界面；P2 的 UI 只在现有页面上增加状态和少量控件。
- 不承诺一次支持所有 Minecraft 版本；双版本策略见 `05-multiversion-observability.md`。
- 不为了覆盖率补测试；按 `user-testing-preference`，只为新功能补必要验证。

## 3. 当前架构速览

### 3.1 播放层

- `playback/AbstractTV.java`：加载屏与视频墙共用的播放器基类，持有 `video`/`audio` 生产者、`TimeLine`、预热任务和卡顿同步逻辑。
- `playback/ClientUiTV.java`：加载屏实现；`wall/client/WallTV.java`：单面墙实现。
- `playback/produce/NarutoProducers.java`：为每次播放创建 `BufferFrameProducer`。世界墙使用 `WORLD_MAX_BUFFER_BYTES = 256 MB`，加载屏默认 `512 MB`。
- `playback/produce/video/AbstractFrameProducer.java`：启动 FFmpeg 输出 rawvideo，按 `fps × 1s` 与字节预算计算队列容量，使用 `MemoryUtil` 分配原生缓冲。
- `playback/produce/audio/AudioProducer.java`：每个音频生产者自己 `alcOpenDevice` + `alcCreateContext`，只支持单声道/双声道。
- `playback/early/EarlySessionHandoff.java` 与 `agent` 包：premain 早期会话的桥接；P2 改动不能破坏这条路径。

### 3.2 视频墙

- `wall/client/WallManager.java`：静态全局管理 `DATA`、激活目标、每 5 tick 评估、每 tick 最多启动 1 面/销毁 2 面；默认 48 格内最多 4 面同时解码。
- `wall/client/WallTV.java`：从 `Wall.media` 或当前媒体库选择视频；`WallManager.seekFor` 用全局时钟给新激活的墙对齐播放位置。
- `wall/client/render/WallBufferRenderer.java`：每面墙各自持有 `YuvTextures`、`DynamicTexture` 和 framebuffer，再通过 `entityTranslucent` 绘制；`WallLights.sample` 从 Y 平面取亮度。
- `wall/client/WallManager` 的 `deactivate` 会调用 `shutdown` 释放生产者；`BufferFrameProducer.shutdown` 负责释放原生缓冲。

### 3.3 服务器

- `wall/server/WallInteractions.java`：潜行右键空手打开任意墙的配置界面；手持 builder item 选角。
- `wall/server/WallBuilder.java`：校验边框方块、最大边长/面积；`CORNERS`、`LAST_CLICK` 是静态 Map，当前冷却 10 tick。
- `wall/server/ServerPacketHandler.java`：校验距离与媒体名长度，执行 update/remove/clean；`clean` 会真实破坏墙内方块。
- `wall/server/ServerConfig.java`：目前只有 `wallBlocks`、`builderItem`、`wallMaxSide`、`wallMaxArea`、`editDistance`。
- `wall/data/WallStorage.java`：每个维度一个 `SavedData`，内部是 `LinkedHashMap<Wall, Wall>` + 位置索引；`Wall` 没有 owner/version。
- `network/message/WallSyncMessage.java`：一次把该维度所有墙塞进一个 `ListTag` 发送；没有分页/大小预算。

### 3.4 媒体库

- `media/MediaRepository.java`：单目录扫描，按 `mtime + size` 缓存 ffprobe 结果，默认 3 秒节流重扫；`Media` 记录只有 `name/video/audio`。
- `media/MediaScanner.java`：按基础名分组视频/音频，扩展名有优先级；`MediaSelector` 支持随机/顺序/固定。
- `client/ui/MediaPage.java`：下拉选择、导入、下载、切换文件夹；没有缩略图、搜索、标签、播放列表。

## 4. 关键风险（按优先级）

| 优先级 | 风险 | 位置 |
| --- | --- | --- |
| P2-A | 任意玩家可改/删/清空任意墙，公开服可被恶意破坏 | `WallInteractions`、`ServerPacketHandler` |
| P2-B | 每个墙一个 FFmpeg + 最多 256 MB 原生缓冲，4 面墙就可能过 GB | `NarutoProducers`、`AbstractFrameProducer` |
| P2-C | 全量墙同步是单包，墙多时会超过网络包上限或造成卡顿 | `WallSyncMessage`、`WallStorage` |
| P2-D | 只同步媒体名，缺文件时玩家看到空白，没有解释 | `Wall`、`WallTV`、`WallUpdateMessage` |
| P2-E | 每个墙独立 OpenAL 设备/上下文，音频墙多时开销大 | `AudioProducer` |
| P2-F | 双分支手工合并、日志分散、无运行时指标 | 仓库流程、日志调用点 |

## 5. 阶段划分

| 阶段 | 文档 | 主要交付 | 依赖 |
| --- | --- | --- | --- |
| P2.1 | [01-server-governance.md](p2/01-server-governance.md) + [01a-admin-screen.md](p2/01a-admin-screen.md) | 所有权、权限、配额、限流、审计、同步分页；Naruto UI 管理员面板 | 无 |
| P2.2 | [02-media-availability.md](p2/02-media-availability.md) | 媒体指纹、缺失/不匹配提示、缩略图、可选分发 | P2.1 的 Wall 扩展字段 |
| P2.3 | [03-media-library.md](p2/03-media-library.md) | 媒体元数据持久化、缩略图、文件夹监听、播放列表/收藏 | P2.2 的指纹/缩略图 |
| P2.4 | [04-playback-pipeline.md](p2/04-playback-pipeline.md) | 解码预算、共享解码会话、共享纹理、音频设备收敛、硬件解码 | P2.1 配置骨架 |
| P2.5 | [05-multiversion-observability.md](p2/05-multiversion-observability.md) | 双版本策略、运行时指标、统计命令/HUD、进程超时 | 可并行，建议 P2.1 后开始 |
| P2.6 | [06-community-docs.md](p2/06-community-docs.md) | README、管理员文档、Issue/PR 模板、翻译流程 | 可与所有阶段并行 |

建议顺序：**P2.1 → P2.2 → P2.4 → P2.3 → P2.5 → P2.6**。P2.4 提前到 P2.3 前，是因为内存/解码预算是线上稳定性问题；P2.3 的媒体库体验可以随后迭代。

## 6. 跨阶段原则

- **向后兼容**：`Wall.fromTag` 对未知字段是宽松的，新增字段必须提供默认值；旧存档、旧客户端、旧协议都要能降级运行。
- **协议版本**：任何新包或字段变化都提升 `NarutoNetwork.PROTOCOL_VERSION`；服务器与客户端版本不一致时给出明确提示，不静默丢墙。
- **服务端权威**：所有墙的写操作最终由服务端校验；客户端的 UI 禁用只是体验优化，不能作为安全边界。
- **premain 安全**：`agent`/`early` 路径不引入游戏类或 SLF4J 硬依赖；日志统一走 `NarutoLog`，premain 阶段回退 `System.err`。
- **不投机测试**：已有生产验证的代码不补“为测而测”的测试；新功能只补必要的行为验证，测试模块保持 `src/test/java/.gitkeep`。
- **失败可见**：解码失败、媒体缺失、预算不足、权限拒绝都要有玩家可读的状态，而不是黑屏或静默跳过。

## 7. 里程碑验收

- P2.1 结束：非 owner 无法编辑/删除/清空；配额和冷却生效；旧存档仍可加载；墙多时同步不会单包超限。
- P2.2 结束：缺文件/哈希不匹配有明确提示和缩略图；默认不通过服务器传视频。
- P2.3 结束：媒体库有元数据、缩略图、收藏/播放列表、文件夹变化自动刷新；UI 不在渲染线程做 FFmpeg 探测。
- P2.4 结束：同片多墙共享解码；原生内存有全局预算；音频设备数量受控；硬件解码可回退。
- P2.5 结束：`/narutoloading stats` 和可选 HUD 能定位解码/上传/网络瓶颈；播放进程有超时/取消。
- P2.6 结束：GitHub 首页、管理员文档、Issue/PR 流程、翻译流程可用。

每个阶段的详细设计、数据/协议变化、迁移和回滚见对应文档。
