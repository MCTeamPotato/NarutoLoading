package me.kall.narutoloading.playback.produce.video;

import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

public final class BufferFrameProducer extends AbstractFrameProducer<ByteBuffer> {
    private final Queue<ByteBuffer> free = new ConcurrentLinkedQueue<>();
    private final Set<ByteBuffer> all = ConcurrentHashMap.newKeySet();

    private static final int GRID = 16;

    private final AtomicReference<FrameColorGrid> frameColor = new AtomicReference<>(FrameColorGrid.NEUTRAL);

    public BufferFrameProducer(String ffmpeg, VideoArgs videoArgs, boolean gpuAccel) {
        this(ffmpeg, videoArgs, gpuAccel, NarutoConfig.limitWidth(), NarutoConfig.limitHeight(), DEFAULT_MAX_BUFFER_BYTES);
    }

    public BufferFrameProducer(String ffmpeg, VideoArgs videoArgs, boolean gpuAccel, int maxWidth, int maxHeight, long maxBufferBytes) {
        super(ffmpeg, videoArgs, gpuAccel, frameSize(videoArgs, maxWidth, maxHeight), maxWidth, maxHeight, maxBufferBytes);
    }

    private static int frameSize(@NotNull VideoArgs args, int maxWidth, int maxHeight) {
        int width = args.scaledWidth(maxWidth, maxHeight);
        int height = args.scaledHeight(maxWidth, maxHeight);
        return width * height + 2 * ((width / 2) * (height / 2));
    }

    @Override
    protected void onSetup(double seekTo) {
        super.onSetup(seekTo);

        int preallocate = Math.min(this.bufferCapacity, this.warmFrames);

        for (int index = 0; index < preallocate; index++) {
            ByteBuffer buffer = MemoryUtil.memAlloc(this.frameSize);
            this.all.add(buffer);
            this.free.offer(buffer);
        }
    }

    @Override
    public void shutdown() {
        super.shutdown();

        for (ByteBuffer buffer : this.all) MemoryUtil.memFree(buffer);

        this.all.clear();
        this.free.clear();
    }

    @Override
    protected @NotNull String frameType() {
        return "yuv420p";
    }

    @Override
    protected @NotNull ByteBuffer next() {
        ByteBuffer buffer = this.free.poll();

        if (buffer == null) {
            buffer = MemoryUtil.memAlloc(this.frameSize);
            this.all.add(buffer);
        }

        return buffer;
    }

    private static final boolean DEBUG_RED_FILL = false;

    @Override
    protected void onBuilt(ByteBuffer frame, long frameIndex) throws InterruptedException {
        if (DEBUG_RED_FILL) fillRed(frame, this.scaledWidth(), this.scaledHeight());
        this.frames.put(new Frame<>(frame, frameIndex));
    }

    /**
     * Samples the frame that is about to be shown, not the last one that left the decoder: the
     * producer keeps up to a second of frames ready in advance, and the lighting has to follow
     * what is on screen.
     *
     * @param positionSec playback position in seconds
     * @return the fetched frame, or null when there is none yet
     */
    @Override
    public @Nullable Frame<ByteBuffer> fetch(double positionSec) {
        Frame<ByteBuffer> frame = super.fetch(positionSec);
        if (frame != null) this.frameColor.set(sample(frame.data(), this.scaledWidth(), this.scaledHeight()));
        return frame;
    }

    private static void fillRed(ByteBuffer frame, int width, int height) {
        int ySize = width * height;
        int uvWidth = Math.max(1, width / 2);
        int uvHeight = Math.max(1, height / 2);
        int uvSize = uvWidth * uvHeight;

        for (int index = 0; index < ySize; index++) frame.put(index, (byte) 80);
        for (int index = 0; index < uvSize; index++) frame.put(ySize + index, (byte) 84);
        for (int index = 0; index < uvSize; index++) frame.put(ySize + uvSize + index, (byte) 245);
    }

    @Override
    protected void onDead(ByteBuffer frame) {
        this.free.offer(frame);
    }

    /**
     * @return brightness-weighted average color of the current frame on a grid, for per-cell video lighting sampling
     */
    public @NotNull FrameColorGrid frameColor() {
        return this.frameColor.get();
    }

    /**
     * Samples YUV420p frames on a grid inside the decode thread; each grid cell computes its own average color.
     * Luma weighting lets bright pixels dominate the hue while pure black pixels are excluded, so each cell's color and brightness follow the picture content.
     */
    @SuppressWarnings("UnnecessaryLocalVariable")
    private static @NotNull FrameColorGrid sample(@NotNull ByteBuffer frame, int width, int height) {
        int ySize = width * height;
        int uvWidth = Math.max(1, width / 2);
        int uvHeight = Math.max(1, height / 2);
        int uOffset = ySize;
        int vOffset = ySize + uvWidth * uvHeight;
        int limit = frame.limit();

        if (uOffset + uvWidth * uvHeight * 2 > limit) return FrameColorGrid.NEUTRAL;

        int cols = Math.max(1, Math.min(GRID, width));
        int rows = Math.max(1, Math.min(GRID, height));
        int stride = Math.max(1, Math.min(width, height) / (GRID * 4));

        FrameColor[] cells = new FrameColor[cols * rows];

        for (int row = 0; row < rows; row++) {
            int y0 = row * height / rows;
            int y1 = Math.max(y0 + 1, (row + 1) * height / rows);

            for (int col = 0; col < cols; col++) {
                int x0 = col * width / cols;
                int x1 = Math.max(x0 + 1, (col + 1) * width / cols);

                long red = 0L;
                long green = 0L;
                long blue = 0L;
                long weightSum = 0L;
                long lumaSum = 0L;

                for (int y = y0; y < y1; y += stride) {
                    int rowOffset = y * width;
                    int uvRow = (y / 2) * uvWidth;

                    for (int x = x0; x < x1; x += stride) {
                        int luma = frame.get(rowOffset + x) & 0xFF;
                        if (luma < 8) continue;

                        int uvIndex = uvRow + x / 2;
                        int u = (frame.get(uOffset + uvIndex) & 0xFF) - 128;
                        int v = (frame.get(vOffset + uvIndex) & 0xFF) - 128;

                        long weight = (long) luma * luma;
                        red += clamp(luma + 1.402F * v) * weight;
                        green += clamp(luma - 0.344136F * u - 0.714136F * v) * weight;
                        blue += clamp(luma + 1.772F * u) * weight;
                        weightSum += weight;
                        lumaSum += weight * luma;
                    }
                }

                if (weightSum == 0L) {
                    cells[row * cols + col] = FrameColor.NEUTRAL;
                    continue;
                }

                int rgb = clamp(red / weightSum) << 16 | clamp(green / weightSum) << 8 | clamp(blue / weightSum);
                cells[row * cols + col] = new FrameColor(rgb, clamp(lumaSum / weightSum));
            }
        }

        return new FrameColorGrid(cols, rows, cells);
    }

    private static int clamp(long value) {
        return (int) Math.max(0L, Math.min(255L, value));
    }

    private static int clamp(float value) {
        return (int) Math.max(0.0F, Math.min(255.0F, value));
    }

    /**
     * @param rgb       average color
     * @param luminance brightness-weighted average luminance, 0..255
     */
    public record FrameColor(int rgb, int luminance) {
        public static final FrameColor NEUTRAL = new FrameColor(0xFFFFFF, 0);
    }

    /**
     * @param cols  number of grid columns
     * @param rows  number of grid rows
     * @param cells grid cell colors in row-major order
     */
    public record FrameColorGrid(int cols, int rows, FrameColor[] cells) {
        public static final FrameColorGrid NEUTRAL = new FrameColorGrid(0, 0, new FrameColor[0]);

        public @NotNull FrameColor cell(int col, int row) {
            if (this.cols <= 0 || this.rows <= 0 || this.cells.length == 0) return FrameColor.NEUTRAL;

            int x = Math.max(0, Math.min(this.cols - 1, col));
            int y = Math.max(0, Math.min(this.rows - 1, row));
            return this.cells[y * this.cols + x];
        }
    }
}
