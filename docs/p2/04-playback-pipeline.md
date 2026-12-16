# P2.4 播放管线：解码预算、共享会话、音频设备与硬件解码

> 目标：多墙同片时不重复解码、不重复上传纹理、不重复打开音频设备；内存有硬预算，解码失败可回退、可观测。

## 1. 现状审阅

### 1.1 播放器结构

- `playback/AbstractTV.java`：加载屏和视频墙共用；持有 `video`/`audio`、`TimeLine`、`nextVideoTask`/`nextAudioTask` 预热任务、`videoDelayed`、卡顿同步逻辑。
- `playback/ClientUiTV.java`：加载屏实现，`createVideo` 返回 `NarutoProducers.buildBuffer(...)`。
- `wall/client/WallTV.java`：每面墙实现，`createVideo` 返回 `NarutoProducers.buildWorldBuffer(...)`。
- `playback/early/EarlySessionHandoff.java` + `agent`：premain 早期会话；P2.4 不能改变它的生命周期语义。

### 1.2 每面墙的成本

- `playback/produce/NarutoProducers.java`：
  - 加载屏 `buildBuffer` 使用 `BufferFrameProducer(..., LevelStatus.notFound(), limitWidth, limitHeight, DEFAULT_MAX_BUFFER_BYTES)`。
  - 世界墙 `buildWorldBuffer` 使用 `WORLD_MAX_BUFFER_BYTES = 256 MB`，且 `gpuAccel = false`。
- `playback/produce/video/AbstractFrameProducer.java`：`bufferCapacity = min(fps × 1s, maxBufferBytes / frameSize)`；原生缓冲通过 `MemoryUtil.memAlloc` 分配；`shutdown` 释放。
- `playback/produce/video/BufferFrameProducer.java`：每个生产者有自己的 free/all 队列，帧大小按缩放后的 YUV420 计算。
- `playback/produce/audio/AudioProducer.java`：每个音频生产者 `alcOpenDevice` + `alcCreateContext` + `alGenSources`，只支持 mono/stereo。
- `playback/produce/ProcessRunner.java`：每次播放启动一个 FFmpeg 进程；没有“无输出超时”看门狗，只有 `stop()` 强制销毁。

### 1.3 墙上层

- `wall/client/WallManager.java`：每 5 tick 评估，48 格内最多 4 面同时激活，每 tick 最多启动 1 面；`seekFor` 用全局时钟 `clockSeconds() % duration` 给新墙对齐。
- `wall/client/render/WallBufferRenderer.java`：每面墙各自持有 `YuvTextures`、`DynamicTexture`、framebuffer；`convert()` 使用自己的 framebuffer 做 YUV→RGBA；`WallLights.sample` 从 Y 平面取亮度。
- `wall/client/WallManager.deactivate` → `WallTV.shutdown` → `AbstractTV.stop` → `renderer.shutdown` + producer.shutdown。

结论：当前实现正确但成本线性；P2.4 要在不改变墙几何/发光/着色器兼容性的前提下，把“解码、帧内存、纹理、音频设备”从每墙一份收敛为可共享的资源。

## 2. 目标与非目标

**目标**

- 同媒体、同分辨率、同播放位置的多面墙共享一次 FFmpeg 解码。
- 原生内存有全局预算；预算不足时墙保持休眠并显示原因，而不是 OOM。
- 同帧的 YUV 上传/转换只做一次，多墙复用纹理。
- 音频设备/上下文收敛为一个；多墙只增加 OpenAL source。
- 硬件解码可配置、可回退；失败不导致墙永久黑屏。

**非目标**

- 不在 P2.4 做视频转码、HLS/DASH 切片、GPU 端 YUV 转换重写。
- 不改变“墙是实体渲染层 + entityTranslucent”的着色器兼容策略。
- 不重写 premain 会话；早期播放仍然独立。

## 3. 第一阶段：预算与看门狗（P2.4.1）

### 3.1 配置

新增客户端配置：

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `worldBufferMb` | `64` | 单面墙原生缓冲上限 |
| `globalDecodeBufferMb` | `384` | 所有墙 + 加载屏的原生缓冲总预算 |
| `maxConcurrentDecoders` | `8` | 同时存在的 FFmpeg 解码进程上限 |
| `decoderIdleTimeoutSec` | `10` | 无消费者后保留共享会话的时间 |
| `decoderStallTimeoutSec` | `15` | FFmpeg 多久没有输出视为卡死 |
| `videoDecodeMode` | `AUTO` | `AUTO` / `CPU` / `GPU` |

`NarutoProducers` 不再使用硬编码 `WORLD_MAX_BUFFER_BYTES`；`AbstractFrameProducer` 的 `DEFAULT_MAX_BUFFER_BYTES` 保留为加载屏默认，但由配置覆盖。

### 3.2 DecoderBudget

新增 `playback/produce/DecoderBudget.java`：

```java
public boolean reserve(int bytes)
public void release(int bytes)
public int activeDecoders()
public int usedBytes()
```

- `WallManager.activate` 前检查预算；不足则不激活，`WallTV` 保持 DORMANT，状态写 `BUDGET`。
- `WallBufferRenderer` 创建纹理前也检查预算（纹理显存另算，但可保守合并）。
- 预算释放必须幂等：`BufferFrameProducer.shutdown`、`AbstractTV.stop`、`WallManager.remove` 都可能触发。
- 默认值先保守，避免现有 4 墙配置直接 OOM；在设置页暴露“墙缓冲预算”。

### 3.3 ProcessRunner 看门狗

- `ProcessRunner` 增加“最后输出时间”记录；超过 `decoderStallTimeoutSec` 没有帧数据则 `destroyForcibly` 并回调失败。
- 关闭时先 `destroy()`，等待 500 ms，再 `destroyForcibly()`；Windows 上连带销毁 descendants。
- 错误输出仍然写 `narutoloading-error.log`，但要限速/限大小（复用 `ErrorLog` 轮转）。
- 失败后 `WallTV` 显示 `UNPLAYABLE` 状态，而不是每 tick 重试；重试由用户“重启墙”触发。

## 4. 第二阶段：共享解码会话（P2.4.2）

### 4.1 关键概念

```java
public record DecodeKey(@NotNull String mediaKey, int width, int height, double fps) {}

public interface FrameConsumer {
    void onFrame(@NotNull SharedFrame frame, long frameIndex);
    void onEnd();
    void onFailure(@NotNull Throwable throwable);
}
```

- `DecodeSession`：一个 FFmpeg 进程 + 一个 YUV 环形缓冲 + 一组消费者。
- `SharedFrame`：引用计数的原生缓冲；每个消费者 `retain/release`，最后一个释放时归还 free 队列。
- `DecodeRegistry`：`Map<DecodeKey, List<DecodeSession>>`；按播放位置分组，超出容差则新建会话。

### 4.2 订阅规则

1. 墙激活时计算目标位置（沿用 `WallManager.seekFor`）。
2. 查找同 `DecodeKey` 且目标位置差 ≤ `max(1 frame, 100 ms)` 的会话；找到则订阅。
3. 找不到则创建新会话，从目标位置 `-ss` 启动；会话持有自己的 `startPosition`。
4. 消费者位置漂移超过容差（例如暂停后恢复、用户手动重启）时，退订并从更合适的会话重新订阅；没有合适会话则新建。
5. 最后一个消费者离开后，会话进入 `IDLE`，`decoderIdleTimeoutSec` 后销毁；期间新订阅可直接复用。

### 4.3 与 AbstractTV 的衔接

- `AbstractTV` 的 `video` 字段从“拥有生产者”改为“持有 `VideoSource`”：
  - `DedicatedVideoSource`：现有 `BufferFrameProducer`，用于不共享的加载屏/premain。
  - `SharedVideoSource`：订阅 `DecodeSession`，`fetch(position)` 从共享环形缓冲取帧。
- `TimeLine` 仍由每个 TV 自己维护；共享会话只负责“解出连续帧”，不负责每个消费者的暂停/seek 语义。
- `prewarm`/`nextVideoTask` 对共享会话不适用；`DecodeRegistry` 自身做预热（会话启动后先填满 warmFrames）。
- 初期只共享 **视频墙**；加载屏和早期会话保持独立，降低风险。

### 4.4 风险

- **时间对齐**：共享会话是顺序解码；消费者必须接受“同一帧序列”。漂移超过容差时退化为独立会话，不要强行对齐。
- **引用计数**：任何消费者提前释放帧都可能让另一个消费者读到已复用缓冲；必须用 `SharedFrame` 引用计数，禁止裸 `ByteBuffer` 跨消费者传递。
- **暂停语义**：一个消费者暂停不应暂停共享会话；它只是不取新帧。会话在所有消费者都不活跃时才进入 IDLE。
- **FFmpeg seek**：新会话从 `-ss` 启动，首帧时间戳可能与目标位置有偏差；沿用现有 `startSec` 处理，必要时丢弃首帧。

## 5. 第三阶段：共享纹理（P2.4.3）

`WallBufferRenderer` 目前每面墙各自 `YuvTextures` + `DynamicTexture` + framebuffer。共享会话后，同一帧的 YUV 数据相同，可以：

- 新增 `SharedVideoTexture`，按 `DecodeKey` + frameIndex 缓存转换后的 RGBA 纹理；引用计数由订阅者持有。
- 每面墙只保留自己的几何/UV、发光强度和声音；渲染时绑定共享纹理。
- `WallLights.sample` 从共享 Y 平面读取，但每面墙的采样网格仍按自己的 `faceWidth/faceHeight`。
- 纹理尺寸变化（设置分辨率改变）时，旧共享纹理延迟释放，避免正在渲染的帧被删除。
- 第一版可以只共享 `DynamicTexture`/framebuffer，不共享 YUV 上传；验证收益后再共享上传。注意 framebuffer 的 GL 状态恢复必须用 try/finally，避免 1.0.1 那类状态泄漏。

## 6. 第四阶段：音频设备与解码（P2.4.4）

### 6.1 共享设备

当前 `AudioProducer` 每个实例打开 device/context。改为：

- `AudioEngine`：单例，持有 `ALCdevice` + `ALCcontext`，在渲染/音频线程初始化。
- `AudioProducer` 只创建/管理自己的 `ALsource`，设置 gain/position（或只设置 gain，保持客户端立体声）。
- 设备打开失败只报告一次，所有墙静音但不崩溃（现有 `DEVICE_FAILURE_REPORTED` 已做类似处理）。
- 音频线程仍然是每个 producer 一个，但共享 context 需要线程绑定；可以统一到一个音频线程 + 多个 source 的调度器，作为后续优化。

### 6.2 共享音频解码

- 同 `DecodeKey` 的会话可以共享音频解码；每个墙的 `AudioProducer` 只订阅 PCM 块并维护自己的 OpenAL source。
- 音频块需要引用计数/复制策略：OpenAL buffer 是独立的，复制一份 PCM 到每个 source 更安全；如果消费墙很多，再考虑混音总线。
- 保持“最多 `worldMaxAudible` 面墙有声”的现有策略；共享解码不改变可听墙数量。

### 6.3 多声道

`FFmpeg.deriveAudio` 目前拒绝 `channels > 2`。计划：

- 允许探测 >2 声道，但在 `AudioProducer` 命令中统一 `-ac 2` 下混。
- `AudioArgs.channels` 记录“输出声道数”（2），另存源声道数用于 UI 提示。
- 5.1/7.1 文件不再被直接判为不可用；文档说明下混为立体声。

## 7. 第五阶段：硬件解码

- `videoDecodeMode = AUTO`：优先 `-hwaccel auto`，失败后自动重试 `-hwaccel none`，并记录一次警告。
- 判断失败：进程启动后 `decoderStallTimeoutSec` 内没有首帧，或退出码非 0；重试只做一次，避免死循环。
- `GPU` 模式不自动回退（用户显式选择），`CPU` 模式永不尝试。
- 硬件解码只影响解码；rawvideo 仍经 CPU 读入并上传纹理。不要宣称“GPU 解码会减少显存带宽”，除非后续做 GPU 端 YUV。
- 兼容性矩阵记录 NVIDIA/AMD/Intel 与常见 FFmpeg 构建；无硬件时回退。

## 8. 落地步骤

1. **预算与看门狗**：`DecoderBudget`、配置项、`WallManager` 预算检查、`ProcessRunner` stall 监测。
2. **共享会话（仅墙）**：`DecodeKey`/`DecodeSession`/`SharedFrame`/`DecodeRegistry`；先用一个受控场景（同一媒体、同一分辨率、同一激活批次）验证。
3. **共享纹理**：从 `DynamicTexture` 开始，逐帧引用计数；WallLights 采样共享 Y 平面。
4. **音频设备收敛**：`AudioEngine` + 每墙 source；验证暂停/恢复/音量/距离衰减。
5. **多声道与硬件解码**：`-ac 2` 下混、`videoDecodeMode` 回退。
6. **高级项**：字幕、HDR tone mapping、Iris 兼容回归；每项单独评估，不阻塞主线。

## 9. 验收

- 4 面同片墙只启动 1 个 FFmpeg 进程（或按位置分组的最小数量），`/narutoloading stats` 可见。
- 原生内存不超过 `globalDecodeBufferMb`；预算不足时墙显示 `BUDGET` 而不是崩溃。
- 同一帧只上传/转换一次；墙的几何、发光、着色器表现与现在一致。
- 音频设备只打开一次；最多可听墙数量不变；5.1 文件可下混播放。
- 硬件解码失败自动回退 CPU；FFmpeg 卡死会被 watchdog 结束并显示错误。
- premain 早期播放不受影响。

## 10. 风险

- **共享会话的语义复杂**：暂停、seek、重启、漂移、不同分辨率、不同音频选择都会破坏共享；必须允许“退回独立会话”，不要强求所有场景共享。
- **原生内存生命周期**：引用计数错误会导致 use-after-free 或泄漏；`SharedFrame` 必须集中管理，禁止跨线程裸传递。
- **GL 状态**：共享 framebuffer/纹理后，状态恢复更复杂；沿用 try/finally + 回归测试（手动）。
- **音频线程**：OpenAL context 与线程绑定；共享设备需要明确线程模型，否则会出现无声/崩溃。
- **收益不确定**：如果墙上限只有 4 面，共享收益可能不如降低默认缓冲/分辨率明显；先用预算和默认值解决稳定性，再评估共享。
