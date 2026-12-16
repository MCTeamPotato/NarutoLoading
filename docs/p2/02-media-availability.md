# P2.2 媒体可用性：指纹、缺失提示、缩略图与可选分发

> 目标：玩家看到一面墙时，能知道“它为什么没有画面”，而不是只看到空白；服务器仍然默认不传输视频文件。
>
> 当前落地（2026-12-16）：`MediaFingerprint`/后台 SHA-256 缓存、`Wall` 的 `mediaSha256/mediaSize`、协议 `6`、`MediaStatus` 与缺失/不匹配/解码失败占位纹理、WallsPage 与墙编辑器状态、本地缩略图。服务端视频分发、跨玩家缩略图同步和导入/导出仍为后续切片。

## 1. 现状审阅

- `wall/Wall.java` 只保存 `media` 名字（空字符串表示跟随媒体库当前选择）。
- `network/message/WallUpdateMessage.java` 只发送 `corners/media/volume/light`；`WallPutMessage` 发送完整墙 tag；`WallSyncMessage` 发送墙列表。
- `wall/client/WallTV.java` 的 `newVideoArgs()` 用 `media.current()` 或 `media.find(wall.media)`；找不到时返回 `null`。
- `wall/client/render/WallBufferRenderer.java` 在 `setup(width,height,...)` 时才创建 `YuvTextures`/`DynamicTexture`；没有视频时不会进入正常渲染路径。
- `media/MediaRepository.java` 的 `Media` 记录只有 `name/video/audio`，`probe` 缓存基于 `mtime + size`；没有内容哈希，也没有给 UI 的“缺失/不匹配”状态。
- `client/ui/WallsPage.java` 的媒体下拉只列本地媒体库条目；玩家无法从 UI 看出服务器上的墙引用了哪个文件、自己缺的是哪一个。

结果：缺文件时墙可能是空白/只有声音，或者反复进入 setup 路径；不同玩家看到的状态不一致，也没有解释。

## 2. 目标与非目标

**目标**

- 墙能携带一个轻量媒体标识（内容指纹），客户端据此判断本地文件是否匹配。
- 缺失、探测中、哈希不匹配、解码失败都有明确状态和占位图。
- 缩略图随墙同步，用于墙编辑器/列表，让玩家在进入世界前就能看到“这面墙应该长什么样”。
- 服务器视频分发作为可选功能，默认关闭，必须有大小/格式/授权提示。

**非目标**

- 不在 P2.2 做视频转码、切片、DRM 或 CDN。
- 不把完整视频塞进 NBT 或墙同步包。
- 不保证所有客户端都能播放任意编码；仍然依赖本机 FFmpeg。

## 3. 媒体标识设计

### 3.1 MediaFingerprint

新增 `media/MediaFingerprint.java`：

```java
public record MediaFingerprint(@NotNull String sha256, long size, @NotNull String mediaName) {}
```

- `sha256`：对视频文件内容做 SHA-256；音频文件可选地单独记录，但墙匹配以视频为主。
- `size`：字节数，用于快速预筛选，避免对每个文件先算哈希。
- 计算在 `Workers.probe` 或新的 `Workers.fingerprint` 线程执行，不阻塞渲染线程。
- 缓存键：`path + mtime + size`；与 `MediaRepository.videoCache` 类似，文件变化后失效。
- 大文件策略：先算 `size + 首尾 1 MB + duration` 的快速键；完整 SHA-256 在后台继续算，算完再更新墙元数据。UI 显示“校验中”，不阻塞播放。

### 3.2 Wall 扩展

在 `Wall` 增加可选字段：

```java
public @Nullable String mediaSha256;
public long mediaSize;
```

NBT 键：`MediaSha256`（string）、`MediaSize`（long）。旧墙缺省为空/0，表示“未校验”，不视为错误。

`WallUpdateMessage` 增加这两个字段；`WallPutMessage` / `WallSyncChunkMessage` 使用完整 tag，自动带上。协议版本提升。

### 3.3 客户端状态

新增 `wall/client/MediaStatus.java`：

```java
public enum MediaStatus { OK, MISSING, MISMATCH, PROBING, UNPLAYABLE }
```

`WallTV` 在 `newVideoArgs()` 时计算状态：

- 本地找不到 `wall.media`：`MISSING`。
- 找到但 `mediaSha256` 非空且本地指纹不同：`MISMATCH`。
- 指纹还没算完：`PROBING`，先允许播放（乐观）。
- 找到但 FFmpeg 探测失败：`UNPLAYABLE`。

`WallStatusRegistry`（按 `Wall`/media 缓存）供 UI 和渲染器读取，避免每帧重复计算。

## 4. 占位与提示

### 4.1 世界内占位

扩展 `WallBufferRenderer`，在 `setup` 前根据 `MediaStatus` 选择一张生成的占位纹理：

- `MISSING`：深色底 + 文件名 + “缺少文件”图标/文字。
- `MISMATCH`：深色底 + “文件版本不一致”。
- `UNPLAYABLE`：深色底 + “无法解码，检查 FFmpeg”。
- `PROBING`：沿用现有 `Loading` 动画。

占位纹理由现有 `Loading` 生成器扩展，避免引入额外图片资源；文字用 Minecraft 字体渲染到 `DynamicTexture`，尺寸随墙分辨率。

### 4.2 UI 提示

- `WallsPage` 在墙详情/媒体下拉旁显示状态徽标：绿色“可用”、黄色“校验中”、红色“缺失/不匹配/无法解码”。
- 墙编辑器显示服务器端媒体名与本地匹配结果；允许玩家“选择本地同名文件”修正。
- 缺文件时提供“打开媒体文件夹”按钮，路径沿用 `MediaPage` 的文件夹逻辑。
- 服务器端只同步名字/哈希，不告诉客户端服务器上的绝对路径。

## 5. 缩略图

### 5.1 生成

- 客户端在媒体探测成功后，用 FFmpeg 截取一帧：

```text
ffmpeg -ss <duration * 0.1> -i <video> -frames:v 1 -vf scale=160:-2 -y <cache>/<sha256>.png
```

- 生成放在 `Workers.probe` 或专用单线程，避免并发 FFmpeg 风暴；失败则使用占位图。
- 缓存目录：`config/narutoloading/thumbnails/<sha256>.png`；按指纹失效，不按文件名。
- 缩略图只用于 UI/墙编辑器，不参与世界渲染。

### 5.2 同步

当前切片只生成并显示本地缩略图，按本地视频指纹缓存；跨玩家缩略图同步留到后续（需要额外的按媒体去重消息和服务端缓存）。

不要把缩略图塞进每面墙的 NBT（会重复且膨胀）。后续新增按媒体去重的消息：

```text
MediaInfoSyncMessage (mediaSha256, mediaName, width, height, thumbnailPng bytes)
```

- 客户端在墙 tag 中看到未知 `mediaSha256` 时，向服务器请求/接收该媒体的缩略图。
- 服务器在世界存档旁维护 `NarutoLoadingMediaInfo` 缓存（或 SavedData），按 `mediaSha256` 存储最后上报的缩略图；这是“最后上报者提供的信息”，不是可信内容，UI 标注即可。
- 单张缩略图建议 ≤ 32 KB；超过则压缩/拒绝；协议分页或单独请求，避免和墙同步互相拖慢。
- 旧客户端忽略新消息；旧墙没有 `mediaSha256` 时不显示缩略图。

## 6. 可选服务器分发

当前切片不实现上传/下载，服务器默认不传输视频字节；本节配置与流程留到 P2.2 后续切片或 P3。

默认关闭，配置项：

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `mediaDistribution` | `false` | 是否允许通过服务器分发媒体 |
| `mediaUploadMaxBytes` | `536870912` | 单文件上限（512 MB） |
| `mediaAllowedFormats` | `mp4,mkv,webm,ogg,mp3` | 允许的扩展名 |
| `mediaUploadPermissionLevel` | `2` | 上传所需权限 |
| `mediaDownloadPermissionLevel` | `0` | 下载所需权限 |

流程：

1. `/narutoloading media upload <name>` 打开/触发客户端选择文件。
2. 客户端按块发送 `MediaUploadStart/Chunk/Complete`；每块带偏移和校验，服务端按 `sha256` 落盘到 `world/narutoloading/media/`。
3. 完成时服务端校验大小/哈希，写入媒体索引；客户端收到成功后再广播墙媒体信息。
4. 客户端缺文件且服务器有该 `mediaSha256` 时，可提示“从服务器下载”；下载到本地媒体目录，校验后加入媒体库。
5. 管理员可关闭下载或只允许 OP；文档强调带宽、版权和服务器磁盘占用。

P2.2 只做“可选原始文件分发”，不实现转码；如果服务器分发太复杂，可先只做指纹/缩略图，把上传下载放到 P3。

## 7. 墙配置导入/导出

低优先级，但和媒体标识一起设计：

- 导出：`/narutoloading wall export <pos>` 生成 JSON，包含 corners、dimension、media name、mediaSha256、volume、light、owner。
- 导入：`/narutoloading wall import <file>` 校验维度/边框/权限后创建；缺媒体时仍创建墙并标记 `MISSING`。
- 文件放在 `config/narutoloading/walls/`，便于服务器管理员备份/迁移；不包含视频文件本身。

## 8. 落地步骤

1. **指纹基础设施**：`MediaFingerprint`、缓存、后台计算；先只用于本地 UI 状态，不改协议。
2. **Wall 字段 + 协议**：NBT/`WallUpdateMessage` 增加哈希/大小；旧墙默认空；版本提升。
3. **状态与占位**：`MediaStatus`、`WallStatusRegistry`、`WallBufferRenderer` 占位纹理、`WallsPage` 徽标。
4. **缩略图**：生成/缓存/`MediaInfoSyncMessage`；UI 列表显示。
5. **可选分发**：配置、命令、分块上传下载、校验；默认关闭。
6. **导入/导出**：JSON + 命令；与 P2.1 owner 字段一起测试。

## 9. 验收

当前切片已覆盖前四条；跨玩家缩略图同步和服务器分发仍属后续。

- 同一面墙，有/没有同名文件的玩家分别看到正常画面和明确占位提示。
- 哈希不匹配时提示“文件版本不一致”，不会静默播放错误视频。
- 缩略图在墙编辑器中可见，缓存按哈希复用，不重复生成。
- 默认配置下，服务器不传输任何视频字节。
- 旧存档、旧墙、旧客户端都能降级运行；协议版本不一致时有提示。

## 10. 风险

- **哈希成本**：大文件全量 SHA-256 可能耗时；用 size/首尾块快速键 + 后台完整哈希，UI 显示校验中。
- **隐私**：哈希可能泄露“拥有某个文件”的信息；只在墙同步中传递，不公开文件路径。
- **伪造**：客户端上报的哈希/缩略图不可信；只用于 UI 提示，不能作为安全校验。
- **协议膨胀**：缩略图必须按媒体去重并限大小；否则墙多时会拖慢登录同步。
- **版权**：服务器分发默认关闭，文档明确管理员需自行确认授权。
