# P2.3 媒体库：元数据、缩略图、监听、收藏与播放列表

> 目标：把“一个文件夹 + 下拉框”升级成可浏览、可维护、可扩展的本地媒体库，同时保持现有“同名视频/音频自动配对”的规则。

## 1. 现状审阅

- `media/MediaRepository.java`
  - 构造参数是 `sourcesDir/mode/fixedName/videoReader/audioReader/importExecutor`，所有选择状态集中在一个 `current` 字段。
  - `Media` 记录只有 `name/video/audio`；`video/audio` 是 `VideoArgs/AudioArgs`，包含路径、时长、分辨率等探测结果。
  - `refresh(false)` 有 3 秒节流；`rebuild()` 每次都重新 `MediaScanner.scan` 并 `probe().join()`，结果整体替换 `ready`。
  - `probe` 缓存键是 `path`，校验 `mtime + size`；文件变化会重新探测。
- `media/MediaScanner.java` 按基础名分组，视频/音频扩展名有优先级；`MediaSelector` 支持随机/顺序/固定。
- `client/ui/MediaPage.java` 只有当前条目、数量、下拉、下一个、导入、打开文件夹、文件夹路径、选择模式。
- `client/ui/DownloadCard.java` 已有导入本地文件、yt-dlp 下载、下载后刷新媒体库。

缺口：没有缩略图、搜索、收藏、标签、播放列表、最近播放、时间区间；扫描是“全量重建”，UI 打开时才看到最新状态；没有持久化元数据。

## 2. 数据模型

### 2.1 MediaEntry

新增 `media/MediaEntry.java`（或替换 `MediaRepository.Media`，保留旧访问器过渡）：

```java
public record MediaEntry(
        @NotNull String id,
        @NotNull String name,
        @NotNull Path videoPath,
        @Nullable Path audioPath,
        @NotNull VideoArgs video,
        @Nullable AudioArgs audio,
        @NotNull MediaFingerprint fingerprint,
        long size,
        double durationSec,
        int width,
        int height,
        boolean favorite,
        @NotNull List<String> tags,
        long lastPlayedAt,
        int playCount,
        @Nullable String thumbnailPath
) {}
```

- `id`：稳定标识，优先用 `mediaSha256`；哈希未完成时用 `name` 的规范化小写作为临时 id，完成后迁移。
- `name`：现有配对名（同名视频/音频），保持大小写行为不变。
- `video/audio`：继续复用 `VideoArgs/AudioArgs`，避免 UI/播放器大改。
- `favorite/tags/lastPlayedAt/playCount`：用户元数据，不来自文件扫描。

### 2.2 持久化

新增 `media/LibraryStore.java`：

- 路径：`config/narutoloading/library.json`（客户端本地，不进入世界存档）。
- 结构：

```json
{
  "version": 1,
  "entries": [
    {
      "id": "sha256...",
      "name": "naruto",
      "video": "naruto.mp4",
      "audio": "naruto.audio.m4a",
      "favorite": true,
      "tags": ["opening"],
      "lastPlayedAt": 1797390000,
      "playCount": 12
    }
  ],
  "playlists": [
    { "name": "openings", "entries": ["sha256...", "sha256..."] }
  ]
}
```

- 只存相对媒体目录的路径（避免移动游戏目录后失效）；绝对路径仅用于无法相对化的外部导入。
- 原子写入：临时文件 + `Files.move(..., ATOMIC_MOVE/REPLACE_EXISTING)`，与 `config/api/Config.save()` 的做法一致。
- 加载失败时备份为 `library.json.bad`，回退到扫描结果，不阻塞启动。

## 3. 扫描与监听

### 3.1 增量扫描

`MediaScanner` 保持纯函数；`MediaRepository` 的 `rebuild` 改为：

1. 扫描目录，得到 `Group(name, video, audio)`。
2. 用 `path + mtime + size` 查找探测缓存；未命中才调用 FFmpeg。
3. 用 `name` 合并 `LibraryStore` 的元数据（favorite/tags/lastPlayed）。
4. 生成新的不可变 `ready` 快照，发布给 UI。
5. 移除已不存在的条目；保留其元数据一段时间（例如 30 天），以便恢复。

### 3.2 文件夹监听

- 使用 `java.nio.file.WatchService` 监听媒体目录，事件去抖 500 ms，再提交到 `NarutoMedia` 单线程。
- 对不支持 `WatchService` 的路径（部分网络盘/UNC）回退到每 30 秒轮询 `mtime` 目录时间戳。
- 文件正在复制时可能探测失败；失败后延迟 2 秒重试，不永久标记为不可用。
- 监听器生命周期跟随 `MediaRepository`/`NarutoContext`；世界退出不需要停，客户端退出时关闭。

### 3.3 线程模型

- `NarutoMedia`：扫描/探测/哈希/缩略图调度，单线程或固定 2 线程。
- `Workers.download`：yt-dlp 下载，已有；不要和媒体扫描共用。
- `Workers.probe`：FFprobe；缩略图/哈希可以复用，但要限制并发 FFmpeg 数量（与 P2.4 的解码预算区分：探测进程短生命周期，但仍需上限）。
- 渲染线程只读不可变快照；不在 `MediaPage.build` 里做文件 IO。

## 4. 缩略图

- 由 P2.2 的 `ThumbnailService` 生成，`MediaEntry.thumbnailPath` 指向 `config/narutoloading/thumbnails/<sha256>.png`。
- UI 用 `DynamicTexture` 懒加载：列表只加载可见项，避免一次性把几百张图上传 GPU。
- 缩略图失败时显示扩展名图标/占位色块，不阻塞条目出现。
- 媒体文件替换导致哈希变化时，旧缩略图按 LRU 清理（例如保留最近 500 张或 100 MB）。

## 5. 选择、收藏与播放列表

### 5.1 选择

`MediaSelector` 扩展输入为 `List<MediaEntry>`，模式：

- `RANDOM`：排除上一个条目（现有行为）。
- `SEQUENTIAL`：按库里排序/按播放列表顺序。
- `FIXED`：固定名，找不到回退随机（现有行为）。
- 新增 `PLAYLIST`：按选中的播放列表顺序循环；播放列表为空时回退随机。

`NarutoSettings` 增加：

- `mediaPlaylist`：当前播放列表名（空 = 全部）。
- `mediaFavoritesOnly`：只从收藏中选。
- `mediaSort`：名称/最近播放/时长。

墙仍然可以用 `wall.media` 固定某个条目；空字符串继续表示“跟随媒体库当前选择”。

### 5.2 收藏/标签

- 收藏是布尔值；标签是自由文本，UI 支持添加/移除/按标签筛选。
- 元数据变化只写 `library.json`，不触发媒体重新探测。
- 导入/下载完成后自动选中新条目（现有行为），并记录 `lastPlayedAt`。

### 5.3 播放列表

- 播放列表存储条目 id 的顺序；文件缺失时跳过并标记，不删除列表项。
- UI 支持新建/重命名/删除/拖拽排序/添加当前条目。
- 播放列表不进入墙的 NBT；墙只存媒体名/哈希，避免服务端依赖客户端播放列表。

## 6. 播放区间

可选增强：给 `MediaEntry` 或单面墙增加 `startSec/endSec`。

- 生产者命令在 `-ss` 偏移基础上增加 `-t`，`TimeLine` 的 duration 用 `end - start`。
- 墙 NBT 增加 `StartSec/EndSec`；旧墙默认 0/0（整段）。
- UI 用两个数值输入，限制 `0 <= start < end <= duration`；不引入时间轴拖拽，先做数值。
- 这个特性依赖 P2.4 的生产者重构，建议在 P2.3 只做数据模型，播放实现放到 P2.4 之后。

## 7. UI 改造

`MediaPage` 从“单个下拉 + 两个按钮”扩展为：

- 顶部：搜索框、排序、收藏筛选、播放列表选择。
- 列表/网格：缩略图、名称、时长、分辨率、收藏星标、标签；点击选中，双击播放。
- 底部：导入、下载、打开文件夹、刷新、当前条目状态。
- 详情面板：文件名/路径（只显示相对路径）、配对音频、指纹状态、最近播放、标签编辑。
- 所有耗时操作显示进度/失败提示；不阻塞 UI 线程。

`DownloadCard` 复用现有下载状态；下载完成后更新 `MediaEntry` 并选中。

## 8. 落地步骤

1. **数据模型**：`MediaEntry` + `LibraryStore` + 兼容旧 `Media` 访问器；扫描时合并元数据。
2. **增量扫描**：探测缓存复用 + 快照发布；先不做 WatchService，确保 1000 文件不卡。
3. **缩略图**：复用 P2.2 服务；UI 懒加载。
4. **收藏/标签/搜索**：先做本地元数据和筛选，不做播放列表。
5. **播放列表**：数据 + 选择模式 + UI。
6. **文件夹监听**：WatchService + 轮询兜底。
7. **播放区间**：数据模型先落地，播放实现与 P2.4 合并。

## 9. 验收

- 1000 个媒体文件的目录：首次扫描可接受，后续打开 UI 不重复全量 FFprobe。
- 新增/删除/重命名文件后，媒体库在数秒内自动反映（或轮询周期内）。
- 缩略图只加载可见项，缓存可清理。
- 收藏/标签/播放列表重启后保留。
- 旧 `library.json` 缺失或损坏时自动重建，不丢媒体文件。

## 10. 风险

- **WatchService 不可靠**：网络盘/容器文件系统可能不触发事件；保留轮询兜底。
- **探测风暴**：大量新文件同时出现时限制 FFmpeg 并发；失败重试要有上限。
- **路径迁移**：游戏目录/媒体目录改变时相对路径可能失效；加载时按 `name + size` 尝试重新绑定，失败则标记缺失。
- **UI 复杂度**：P2.3 的列表/缩略图会显著增加 Modern UI 代码；先做列表，网格和拖拽排序后置。
