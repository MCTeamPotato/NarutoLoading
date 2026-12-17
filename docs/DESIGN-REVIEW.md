# NarutoLoading 现状设计审阅

> 审阅基线：`87dd877`（2026-12-17）。版本 1.0.1，Forge 1.20.1，Java 17。
> 下文路径省略公共前缀 `src/main/java/me/kall/narutoloading/`；资源路径从仓库根开始。

## 1. 审阅范围与方法

- 通读主源码全部 138 个 Java 文件、`narutoloading.mixins.json`、两个 YUV shader、`build.gradle` / `gradle.properties`、CurseForge 文案与 CHANGELOG。
- 关注五个维度：模块边界、生命周期与线程、性能成本模型、网络与存档兼容、可维护性。
- 结论只描述"现在是什么"，改进建议统一放在 [ROADMAP.md](ROADMAP.md)，避免审阅文档变成愿望清单。

## 2. 定位与两条硬约束

一句话：**加载屏/主菜单/加载遮罩的视频化 + 世界内方块框视频墙，共享一套媒体库与 FFmpeg 管线。**

从代码看，有两条设计决定贯穿全局，它们解释了绝大多数实现细节：

1. **视频一律由外部 FFmpeg 解码**，通过 `rawvideo` 管道输出固定尺寸的原始帧；mod 内不做解复用和解码。
2. **画面一律先变成 YUV 三平面纹理，再用专用 shader 呈现**。加载屏直接画 `yuv` shader；墙壁额外经 framebuffer 转成 RGBA 动态纹理，再以 `entityTranslucent` 绘制，以便光影包把墙当作普通半透明方块合成（`wall/client/render/WallBufferRenderer.java` 的类注释写明了原因）。

这两条约束决定了性能模型（CPU 解码 + GPU 上传）、兼容策略（OpenGL 固定管线 + 原版 RenderType）和启动早期方案（agent 必须能在没有游戏类的情况下自行起 FFmpeg）。

## 3. 模块地图

| 包 | 职责 | 代表类 |
| --- | --- | --- |
| `agent` / `agent.bootstrap` | premain 早期视频：把两个引导类塞进 bootstrap classpath，用独立 classloader 加载实现，渲染在游戏窗口出现之前 | `NarutoLoadingAgent`、`EarlyBridge`、`EarlyResolver`、`EarlyVideoImpl` |
| `playback` | 通用播放器：生产者、时钟、预热、卡顿重同步；加载屏与墙共用 | `AbstractTV`、`ClientUiTV`、`playback.produce.*`、`playback.render.*` |
| `wall` | 墙的数据模型、服务端权威存储、网络指令、客户端调度与渲染 | `Wall`（+ `WallShape`/`WallIdentity`/`WallSettings`/`WallCodec`）、`WallManager`、`WallTV`、`wall.data.WallStorage`、`wall.server.*` |
| `media` | 媒体扫描、ffprobe 缓存、选择策略、导入与 yt-dlp 下载 | `MediaRepository`、`MediaScanner`、`MediaSelector`、`media.download.*` |
| `config` | 客户端/服务端配置、`Setting<T>` 编解码快照（支持 Undo） | `NarutoConfig`、`NarutoSettings`、`wall.server.ServerConfig` |
| `client.ui` | Modern UI/NarutoUI 设置屏：媒体、加载屏、墙、通用 | `NarutoScreen`、`MediaPage`、`WallsPage`、`WallEditorPage` |
| `mixin` | 替换加载屏与主菜单背景、淡出、墙发光、墙面剔除、帧率解锁 | `MixinLoadingOverlay`、`MixinTitleScreen`、`MixinBlockLightEngine`、`unlock.*` |
| `network` | 墙同步/更新/删除/清空/打开配置 | `NarutoNetwork`、`network.message.*` |
| `core` | 单例上下文、线程池、工具定位、游戏路径、进程执行 | `NarutoContext`、`Workers`、`ToolRegistry`、`Executable` |

依赖方向基本单向：`client.ui → core/media/playback/wall`，`wall → playback/media`，`playback → media`，`agent → media/config/core`；没有明显的环形依赖。`core.NarutoContext` 是手工装配的服务定位器。

## 4. 五条关键运行路径

### 4.1 premain：游戏窗口之前的视频

```
JVM -javaagent
  └─ NarutoLoadingAgent.premain
       ├─ 运行时把 EarlyBridge / EarlyVideo 打包成临时 jar，append 到 bootstrap classpath
       ├─ 注册 DisplayWindowTransformer（改窗口/显示相关）
       └─ EarlyBridge.install(factory)
            └─ 游戏早期渲染线程调用 EarlyBridge.render(loader)
                 ├─ EarlyResolver.create → EarlyMedia.resolve（定位 ffmpeg/ffprobe、选片、探查）
                 ├─ 新 EarlyClassLoader 加载 EarlyVideoImpl
                 └─ 自行起 FFmpeg + OpenAL，按窗口时钟 present
```

- 隔离手段是必要的：premain 阶段不能触碰 Minecraft/Forge 类，于是引导类只保留 `EarlyVideo` 接口和 `EarlyBridge` 静态桥，实现在独立 classloader 里（`agent/NarutoLoadingAgent.java:20`、`agent/EarlyInstaller.java:14`）。
- 会话交接靠系统属性：`EarlyBridge.detach()` 把当前会话放进 `narutoloading.early.session`，游戏内 `EarlySessionHandoff.adopt()` 把它包装成 `PlaybackSession` 继续 present，直到自然结束（`agent/bootstrap/EarlyBridge.java:46`、`playback/early/EarlySessionHandoff.java:31`）。
- 风险点：`EarlyMedia.resolve()` 会同步执行 ffprobe（`agent/EarlyMedia.java:31`），这一步发生在最早的可视窗口阶段，属于"首帧延迟"敏感区；而动辄几百毫秒的探测目前没有超时与取消。

### 4.2 加载屏/主菜单播放

```
ClientUiControl.render()
  ├─ 若存在早期会话：present 早期视频，临近结束则 prewarm 下一段
  └─ 否则 ClientUiTV.tick()
       ├─ 未运行 → setup(0)
       │    ├─ 取出 prewarm 的 nextVideo/nextAudio，或新建
       │    ├─ 建 TimeLine（视频按时长/fps，音频按时长）
       │    ├─ 渲染器 setup 尺寸与占位图
       │    └─ 取首帧 update
       ├─ 时钟启动后按 due() 取帧 → renderer.update → renderer.render
       └─ 卡顿/超时 → synchronize(seek)
```

- 加载屏的启动条件是 `prerequisite()`：没有早期会话、有媒体、ffmpeg 可用，并且处于 `WinScreen`/`GenericDirtMessageScreen`，或尚未进入世界（`LevelStatus.notFound()`）且游戏在运行（`playback/ClientUiTV.java:35`）。
- 主菜单背景替换不是"盖一层"：`TitleScreen` 在 `Substitution.checkAndRun()` 为真时跳过全景图的 blit（`mixin/substitution/MixinTitleScreen.java:14`），`LoadingOverlay` 则整段取消原版渲染并保留进度条逻辑（`mixin/substitution/MixinLoadingOverlay.java:35`），画面由播放器绘制。
- 淡出由 `FadeCenter` 根据鼠标静止 tick 数调 alpha，并通过字体/图形 mixin 修饰颜色（`client/fade/FadeCenter.java:86`）。

### 4.3 媒体库

```
MediaRepository.refresh()
  └─ MediaScanner.scan(dir)
       ├─ 按扩展名分组，基础名即媒体名；同名音视频配对
       └─ 每个文件 probe（mtime + size 命中缓存则跳过）
            └─ MediaSelector.pick(candidates, RANDOM|SEQUENTIAL|FIXED)
```

- 单目录、无递归；扫描按 3 秒节流，强制刷新（导入/下载/换目录）才重扫（`media/MediaRepository.java:32`、`:242`）。
- ffprobe 结果按 `路径 → (mtime,size,args)` 缓存，文件变动才重探（`:348`）。
- 媒体身份就是名称（大小写不敏感），音频约定为 `<name>.audio.<ext>`（`media/MediaNaming.java`）。这是一个很轻的身份方案：重命名/移动文件等于换片，墙会跟着"换片"。

### 4.4 世界墙：数据链路

```
服务端
  WallBuilder.select（潜行 + builder item 点两个底角）
    └─ WallBuilder.build → WallStorage.add → 广播 WallPutMessage(整个 Wall NBT)
  玩家进服 / 换维度
    └─ WallInteractions.sync → 一次性 WallSyncMessage(该维度全部墙)
  客户端编辑
    └─ WallUpdateMessage / WallRemoveRequestMessage / WallCleanRequestMessage
         └─ ServerPacketHandler 校验距离/媒体名 → 写存储 → 广播
```

- 墙的身份（四角坐标 + 维度 + id/hash）在 `wall/WallIdentity.java`；几何量（包围盒、轴、面宽高、占用位置）在 `wall/WallShape.java`；可变播放参数（media/volume/light）在 `wall/WallSettings.java`；NBT 编解码在 `wall/WallCodec.java`。`Wall` 只持有这三件并转发访问。没有 owner、revision、创建时间。
- 每维度一个 `SavedData`，同时维护 `areaInvolved` 位置索引（`wall/data/WallStorage.java:19`、`:41`）。
- 结构方块通过 `WallTemplates` 把墙一起存进结构并随放置重建（`wall/server/WallTemplates.java`）。
- 当前同步是**单包全量**：`WallInteractions.sync` 把一个 `ListTag` 一次发完，没有分页、字节预算或快照版本（`wall/server/WallInteractions.java:45`）。协议版本固定为 `"1"`，且没有随功能变化升级的机制（`network/NarutoNetwork.java:15`）。

### 4.5 世界墙：播放与渲染

```
WallTV.setup（激活时）
  ├─ 选片：wall.media 为空则跟随媒体库当前项，否则按名字查找
  ├─ 每个 WallTV 自己创建一个 BufferFrameProducer → 一个 FFmpeg 进程
  └─ WallBufferRenderer：YuvTextures + DynamicTexture + 自有 framebuffer

WallManager（客户端 tick）
  ├─ 每 5 tick evaluate：当前维度的所有墙进入 TARGET
  ├─ 每 tick 最多激活 1 面、停用 2 面（防抖与摊平开销）
  ├─ 音频按距离和最近 N 面选择，带 1 秒保持窗口
  └─ 新激活墙按全局时钟取模对齐播放位置（同一部片在不同墙上大致同步）

WallRenderer（AFTER_ENTITIES）
  └─ 每面激活墙：tv.tick() → 取帧/上传/绘制
```

- 当前维度的所有墙都会激活；只有"每 tick 最多启动 1 面、停用 2 面"的内部配额用于摊平解码器启动开销。距离、并发墙数、可见性暂停与发声数量限制已于 2026-12-17 移除。
- 播放节奏在渲染阶段驱动：`WallRenderer.render` 里逐墙调用 `tv.tick()`（`wall/client/render/WallRenderer.java:30`）。墙的调度与音频在客户端 tick 驱动。这是刻意的分工，但意味着"模拟"跨了两个阶段。
- 发光是从帧的 Y 平面采样亮度，写进 `WallLights` 的快照，再通过 `BlockLightEngine#getEmission` 的 `ModifyReturnValue` 注入（`mixin/light/MixinBlockLightEngine.java:19`），不覆盖 `BlockState#getLightEmission`，所以能与改光照的模组共存。
- 面剔除由 `SurfaceTracker` 记录"当前视角下墙面实际占据的平面"，再让 `Block#shouldRenderFace` 跳过与该平面重合的方块面，减少遮挡与 z-fighting（`wall/client/cull/SurfaceTracker.java:24`、`mixin/cull/MixinBlock.java:18`）。

## 5. 设计强项

1. **抽象落在正确的位置。** `AbstractTV` 把选片、预热、时钟、音频启停、卡顿重同步、接下一段抽成一套；`ClientUiTV` 与 `WallTV` 各自只回答"从哪取片、画到哪"（`playback/AbstractTV.java:81`、`:140`、`:197`）。
2. **预热与无缝接片。** 临近结尾时并行建下一段的生产者与时间轴，切换时不需要重新等缓冲；早期会话也靠"提前 prewarm"从 splash 平滑过渡到主菜单（`playback/ClientUiControl.java:30`）。
3. **缓冲策略是显式的双约束。** 队列容量取 `fps × 1s` 与 `字节预算 / 单帧大小` 的较小值，避免"只按秒数算导致 4K 爆内存"（`playback/produce/video/AbstractFrameProducer.java:235`）。
4. **卡顿有恢复路径，而不是越拖越远。** 取帧饥饿会触发 `detectLagSpike`，确认卡顿后按当前位置重新 `synchronize`，音频也随之重启（`playback/AbstractTV.java:220`）。
5. **墙的启停按 tick 摊平。** 评估周期与激活/停用配额避免一次性拉起多个 FFmpeg；当前不再按距离、可见性或数量限制哪些墙播放（`wall/client/WallManager.java`）。
6. **服务端权威 + 存档集成。** 墙数据在服务端 `SavedData`，结构块能带走墙，客户端只做展示与请求；编辑请求有距离与媒体名校验（`network/handler/ServerPacketHandler.java:26`）。
7. **媒体探测缓存的失效条件正确。** `mtime + size` 同时变化才重探，既避免每次扫描都跑 ffprobe，也能感知替换文件（`media/MediaRepository.java:348`）。
8. **兼容性靠"旁路注入"而不是"抢所有权"。** 发光注入 `BlockLightEngine`、帧率上限取 `max(原值, 视频 fps)`、暂停时只修饰 alpha，这些都降低了与其它模组的冲突面（`mixin/light/MixinBlockLightEngine.java:19`、`mixin/unlock/MixinMinecraft.java:15`）。
9. **早期路径有意识隔离。** 引导类不引用游戏类，实现类经独立 classloader 加载；交接使用系统属性而不是静态引用，避免类加载器泄漏（`agent/NarutoLoadingAgent.java:20`、`playback/early/EarlySessionHandoff.java:31`）。

## 6. 结构性风险与限制

> "建议阶段"对应 [ROADMAP.md](ROADMAP.md) 的 P0–P7。证据列只给定位，不重复代码。

| 编号 | 问题 | 证据 | 影响 | 建议阶段 |
| --- | --- | --- | --- | --- |
| R1 | **墙没有所有权与配额**：任意玩家在编辑距离内都能改片、改音量、删除、清空（清空会真实破坏方块并掉落） | `wall/WallSettings.java` 只有 media/volume/light，没有 owner；`ServerPacketHandler.java:26`、`:77`；`wall/server/WallRules.java:16` | 公开服可被恶意或误操作破坏；无审计与追责 | P1 |
| R2 | **同步是单包全量**，无分页/字节预算/版本号 | `wall/server/WallInteractions.java:42`；`network/message/WallSyncMessage.java` | 墙多时可能超过网络包上限或造成登录卡顿；协议版本从未 bump | P2 |
| R3 | **媒体只有名字，没有可用性协商** | `wall/WallSettings.java` 的 `media` 字段；`network/message/WallSyncMessage.java` | 缺文件的玩家看到空白或占位，且没有"为什么"；管理员不知道谁缺片 | P3 |
| R4 | **每面墙独立 FFmpeg、独立原生帧队列、独立纹理/framebuffer** | `playback/produce/NarutoProducers.java:17`；`wall/client/WallTV.java:74`；`WallBufferRenderer` 每墙 `YuvTextures` + `DynamicTexture` + FBO；帧格式是 `yuv420p`（`playback/produce/video/BufferFrameProducer.java:56`） | 同片多墙重复解码；内存随墙数线性增长。720p 单帧约 1.4 MB，60 fps 一秒缓冲约 83 MB；1080p60 约 187 MB/墙。**并发上限已移除，成本不再被封顶** | P4（暂缓） |
| R5 | **每个音频生产者自己打开 OpenAL 设备与上下文**，且没有 3D 声源/听者更新 | `playback/produce/audio/AudioProducer.java:73`、`:80` | 多墙时设备/上下文重复创建，开销与失败面变大；声音只有距离音量，没有方向 | P4 |
| R6 | **外部进程没有超时、取消与统一登记** | `core/util/Executable.java:16`；`playback/produce/ProcessRunner.java:16` | ffmpeg 卡死、yt-dlp 挂起或探测无输出时会一直占用线程/进程；退出码只在日志里 | P0 |
| R7 | **日志与指标不足**：33 个文件共 75 处 `System.err`，只有 2 个类用 Log4j | 全仓库检索 `System.err` / `LogManager`；`wall/server/WallTemplates.java`、`ServerPacketHandler` 用了 Logger | 线上问题只能靠用户贴日志；无法回答"卡在解码还是上传" | P0/P6 |
| R8 | **大量静态全局状态**：`WallManager.DATA`、`FadeCenter`、`Graphics`、`Substitution`、`EarlyBridge` | `wall/client/WallManager.java:31`；`client/context/Graphics.java` | 世界切换、断线重连、屏幕重入的边界靠手工清理；难以单测 | P0/P6 |
| R9 | **渲染路径固定**：每墙一个 framebuffer + 动态纹理，只支持拉伸填满，没有 fit/裁切/字幕/多音轨 | `wall/client/render/WallBufferRenderer.java:64`；`Wall` 只描述矩形 | 宽高比不匹配就变形；创作能力受限 | P5 |
| R10 | **播放节奏耦合渲染阶段**：`WallRenderer` 内逐墙 `tv.tick()` | `wall/client/render/WallRenderer.java:30` | 墙的取帧/上传频率受世界渲染阶段影响；与客户端 tick 的调度分成两套时间源 | P4（共享时钟时一并处理） |
| R11 | **墙身份绑定方块坐标与轴对齐矩形**：厚度必须恰好 1，移动/重建即失配 | `wall/WallShape.java`（`testAxis`）；`wall/WallIdentity.java`（id 由四角哈希） | 改框、平移、复制粘贴容易丢墙；不支持斜面/非矩形 | P5（先不动主键，另做迁移工具） |
| R12 | **构建脚本声称双版本，源码是单版本**：`versions` 含 1.21.1/NeoForge，但 31 个文件 `import net.minecraftforge.*`，0 个 `net.neoforged.*`；1.21 的 NeoForge 网络 API 也已不同；早期视频还依赖 Forge earlydisplay 的 `DisplayWindow.paintFramebuffer` | `build.gradle:42`；`gradle.properties:16`；`agent/DisplayWindowPatcher.java:38` | 发布/文档与实际能力不一致；误以为可直接出 1.21 包 | P6 |
| R13 | **配置无热更、服务端配置只解析一次** | `config/NarutoConfig.java:46`；`wall/server/ServerConfig.java:24` | 改服务器策略要重启；管理员无法在游戏内调整 | P0/P1 |
| R14 | **零自动化测试**；几何/命名/协议这类纯逻辑也没有回归保护 | 无 `src/test`；`Wall.sortedCorners`、`MediaNaming`、包编解码 | 改动几何/身份/协议只能靠手测 | P0 |
| R15 | **少量卫生问题**：`WallInteractions` 的中文注释是乱码；`MixinMinecraft` 与 `MixinWindow` 重复注入帧率上限；`Executable` 用 `printStackTrace` | `wall/server/WallInteractions.java:19`；`mixin/unlock/MixinMinecraft.java:15`；`mixin/unlock/MixinWindow.java:14` | 可读性与日志噪音；重复注入在版本差异下可能只生效其一 | P0 |

补充说明（不是缺陷，但值得知道）：

- `WallStorage` 的位置索引允许多个墙声明同一区域，`install` 只保留第一个（`wall/data/WallStorage.java:78`）。目前没有重叠墙检测，`WallBuilder` 也不检查是否与既有墙重叠。
- `MediaRepository.select()` 每次都会遍历并 `Files.isRegularFile`，墙多/文件多时是同步 I/O，发生在客户端线程。
- 暂停时 `WallManager` 暂停时间轴，但解码进程与音频的暂停语义依赖 `AbstractTV` 的 pause/resume 监听；这部分行为值得在 P4 一并定死。

## 7. 能力边界（当前明确不做的事）

- 不传输媒体文件：服务端只同步名字，不做服务器转码、切片、分发。
- 不支持字幕、多音轨选择、播放列表、缩略图、媒体搜索/标签。
- 不支持非轴对齐、非矩形、多面体屏幕；墙只有"一个方块厚度"的平面矩形。
- 不支持 HDR/色彩管理；YUV→RGB 走固定 shader。
- 不做权限体系、审计、配额、HUD/指标命令。
- 实际上只支持 Forge 1.20.1：NeoForge/1.21.1 分支未随源码适配。

## 8. 结论

代码的"骨架"是好的：抽象位置正确、启动早期与游戏内播放能交接、墙的调度考虑到了真实场景。继续长大的阻力集中在四件事，且它们互相独立，可以分批解决：

1. **治理**（R1/R2）：让公开服敢开墙；
2. **成本**（R4/R5/R10）：让多墙场景不炸内存、不重复解码、音频设备收敛；
3. **一致性**（R3）：让玩家看懂"为什么这面墙不显示"；
4. **可维护性**（R6/R7/R8/R12/R14）：让问题可定位、改动可回归、版本声明可信。

这四件事的推荐顺序与具体设计见 [ROADMAP.md](ROADMAP.md)。
