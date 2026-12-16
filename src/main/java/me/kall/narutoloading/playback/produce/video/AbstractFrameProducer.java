package me.kall.narutoloading.playback.produce.video;

import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.core.metrics.NarutoMetrics;
import me.kall.narutoloading.playback.produce.AbstractProducer;
import me.kall.narutoloading.playback.produce.DecoderBudget;
import me.kall.narutoloading.playback.produce.VideoDecode;
import me.kall.narutoloading.playback.produce.util.TimeCosts;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public abstract class AbstractFrameProducer<T> extends AbstractProducer {
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    protected static final long DEFAULT_MAX_BUFFER_BYTES = 512L * 1024L * 1024L;
    private static final int WARM_FRAMES = 8;

    private static final double TARGET_BUFFER_SECONDS = 1D;

    private static final int READ_BUFFER_BYTES = 256 * 1024;

    private final String ffmpeg;

    public final VideoArgs args;

    private final boolean gpuAccel;

    private final int maxWidth, maxHeight;

    private final TimeCosts onBuiltCosts;
    private final TimeCosts loopCosts;

    private long nextReportNanos;

    protected final int frameSize, bufferCapacity;
    protected final int warmFrames;
    protected final LinkedBlockingQueue<Frame<T>> frames;

    private final AtomicReference<T> lastFetched = new AtomicReference<>();

    private final AtomicLong frameIndex = new AtomicLong();

    private final AtomicBoolean waiting = new AtomicBoolean();
    private final AtomicReference<ExecutorService> waitExecutor = new AtomicReference<>();

    private final AtomicBoolean starved = new AtomicBoolean();

    private int reservedBytes;
    private volatile boolean budgetDenied;

    private final AtomicBoolean softwareRetry = new AtomicBoolean();

    public AbstractFrameProducer(String ffmpeg, VideoArgs args, boolean gpuAccel, int frameSize, int maxWidth, int maxHeight, long maxBufferBytes) {
        this.ffmpeg = ffmpeg;

        this.args = args;
        this.gpuAccel = gpuAccel && VideoDecode.useHardware();

        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;

        this.frameSize = frameSize;
        this.bufferCapacity = bufferCapacity(this.args.fps(), frameSize, maxBufferBytes);
        this.warmFrames = Math.min(this.bufferCapacity, WARM_FRAMES);
        this.frames = new LinkedBlockingQueue<>(this.bufferCapacity);
        this.nextReportNanos = System.nanoTime() + reportIntervalNanos();

        this.onBuiltCosts = new TimeCosts("onBuilt", this.bufferCapacity / 2);
        this.loopCosts = new TimeCosts("frameLoop", this.bufferCapacity / 2);
    }

    public int scaledWidth() {
        return this.args.scaledWidth(this.maxWidth, this.maxHeight);
    }

    public int scaledHeight() {
        return this.args.scaledHeight(this.maxWidth, this.maxHeight);
    }

    public int bufferedFrames() {
        return this.frames.size();
    }

    public boolean budgetDenied() {
        return this.budgetDenied;
    }

    public boolean consumeSoftwareRetry() {
        return this.softwareRetry.getAndSet(false);
    }

    @Override
    public AbstractFrameProducer<T> withWarmListener(Runnable warmListener) {
        super.withWarmListener(warmListener);
        return this;
    }

    public @Nullable Frame<T> fetch(double positionSec) {
        if (!this.ready.get()) return null;

        this.removeLast();

        long expected = (long) (positionSec * this.args.fps());

        Frame<T> frame = this.frames.poll();

        while (frame != null && frame.index < expected) {
            this.onDead(frame.data);
            frame = this.frames.poll();
        }

        if (frame == null) {
            this.starved.set(true);
        } else {
            this.lastFetched.set(frame.data);
        }

        return frame;
    }

    public boolean consumeStarvation() {
        if (!this.starved.getAndSet(false)) return false;

        NarutoMetrics.FRAMES_STARVED.increment();
        this.reportTimeCosts("starved");

        return true;
    }

    private void removeLast() {
        T lastFetched = this.lastFetched.getAndSet(null);
        if (lastFetched != null) this.onDead(lastFetched);
    }

    @Override
    protected @Nullable String[] setCommand(double seekTo) {
        if (this.ffmpeg == null) return null;

        List<String> command = new ArrayList<>();

        command.add(this.ffmpeg);
        command.add("-nostdin");

        if (this.gpuAccel) {
            command.add("-hwaccel");
            command.add("auto");
        }

        command.add("-threads");
        command.add("0");

        command.add("-ss");
        command.add(String.valueOf(seekTo + this.args.startSec()));

        command.add("-i");
        command.add(this.args.absPath());

        command.add("-map");
        command.add("0:v:0");

        command.add("-an");
        command.add("-sn"); command.add("-dn");

        command.add("-vf");
        command.add("scale=" + this.scaledWidth() + ":" + this.scaledHeight() + ":flags=fast_bilinear,format=" + this.frameType());

        command.add("-f");
        command.add("rawvideo");

        command.add("-vcodec");
        command.add("rawvideo");

        command.add("-loglevel");
        command.add("error");

        command.add("pipe:1");

        return command.toArray(String[]::new);
    }

    protected abstract String frameType();

    @Override
    protected void forInput(InputStream input) throws IOException, InterruptedException {
        byte[] bufferArray = new byte[Math.min(this.frameSize, READ_BUFFER_BYTES)];

        long firstFrameIndex = this.frameIndex.get();

        while (!this.off.get()) {
            long loopStart = System.nanoTime();

            ByteBuffer frame = this.next();
            frame.clear();

            while (frame.hasRemaining()) {
                int read = input.read(bufferArray, 0, Math.min(bufferArray.length, frame.remaining()));
                if (read == -1) {
                    if (this.gpuAccel && this.frameIndex.get() == firstFrameIndex) this.softwareRetry.set(true);
                    return;
                }
                frame.put(bufferArray, 0, read);
            }

            long builtStart = System.nanoTime();
            this.onBuilt(frame.flip(), this.frameIndex.incrementAndGet());
            this.onBuiltCosts.record(System.nanoTime() - builtStart);
            NarutoMetrics.FRAMES_DECODED.increment();
            this.touch();

            this.warm();

            this.loopCosts.record(System.nanoTime() - loopStart);

            this.reportIfDue();
        }
    }

    private void reportIfDue() {
        if (!NarutoConfig.debugTimeCosts()) return;

        long now = System.nanoTime();
        if (now - this.nextReportNanos < 0L) return;

        this.nextReportNanos = now + reportIntervalNanos();
        this.reportTimeCosts("periodic");
    }

    private void reportTimeCosts(String reason) {
        System.err.println("[NarutoLoading] Time costs (" + reason + "): " + this.onBuiltCosts.describe() + " | " + this.loopCosts.describe());
        this.onBuiltCosts.reset();
        this.loopCosts.reset();
    }

    private static long reportIntervalNanos() {
        return Math.max(1, NarutoConfig.debugTimeCostsInterval()) * NANOS_PER_SECOND;
    }

    /**
     * Bounds the queue by the target duration and by a native-memory budget. A 4K RGBA frame
     * is about 25MB, so a two-second buffer would otherwise mean 3GB of live buffers per producer.
     *
     * @param fps            video frame rate
     * @param frameSize      bytes per frame
     * @param maxBufferBytes native-memory budget for this producer
     * @return the number of frames to keep
     */
    private static int bufferCapacity(double fps, int frameSize, long maxBufferBytes) {
        int bySeconds = Math.max(1, (int) (fps * TARGET_BUFFER_SECONDS));
        int byBytes = Math.max(1, (int) (maxBufferBytes / Math.max(1, frameSize)));
        return Math.min(bySeconds, byBytes);
    }

    private void warm() {
        ExecutorService waitExecutor = this.waitExecutor.get();
        if (this.frames.size() >= this.warmFrames && !this.ready.get() && !this.waiting.get() && waitExecutor != null) {
            this.waiting.set(true);
            CompletableFuture.runAsync(() -> {
                if (this.awaitEager()) {
                    this.notifyWarmListener();

                    this.ready.set(true);
                }
            }, waitExecutor).whenComplete((unused, throwable) -> {
                if (throwable != null) System.err.println("[NarutoLoading] Video warmup task failed: " + throwable.getMessage());
                waitExecutor.shutdown();
                this.waitExecutor.set(null);
            });
        }
    }

    protected abstract ByteBuffer next();

    protected abstract void onBuilt(ByteBuffer frame, long frameIndex) throws InterruptedException;
    protected abstract void onDead(T frame);

    @Override
    protected void onSetup(double seekTo) {
        int bytes = (int) Math.min(Integer.MAX_VALUE, (long) this.frameSize * this.bufferCapacity);

        if (!DecoderBudget.tryReserve(bytes)) {
            this.budgetDenied = true;
            this.off.set(true);
            return;
        }

        this.budgetDenied = false;
        this.reservedBytes = bytes;
        this.frameIndex.set((long)(seekTo * this.args.fps()));

        ExecutorService waitExecutor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "NarutoWaiter_" + System.nanoTime());
            thread.setDaemon(true);
            return thread;
        });

        this.waitExecutor.set(waitExecutor);
        this.waiting.set(false);
    }

    @Override
    public void shutdown() {
        super.shutdown();

        int reserved = this.reservedBytes;
        if (reserved > 0) {
            this.reservedBytes = 0;
            DecoderBudget.release(reserved);
        }

        ExecutorService waitExecutor = this.waitExecutor.getAndSet(null);
        if (waitExecutor != null) waitExecutor.shutdown();

        for (Frame<T> frame : this.frames) {
            this.onDead(frame.data);
        }

        this.frames.clear();

        this.removeLast();
    }

    public record Frame<T>(T data, long index) {}
}
