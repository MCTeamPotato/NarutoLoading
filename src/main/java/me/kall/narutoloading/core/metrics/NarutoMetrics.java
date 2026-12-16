package me.kall.narutoloading.core.metrics;

import me.kall.narutoloading.playback.produce.DecoderBudget;
import me.kall.narutoloading.playback.produce.VideoDecode;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;

/**
 * Session counters for diagnosing "wall is black / stuttering" reports. Everything is additive and
 * lock-free; nothing here formats strings unless a command asks for it.
 */
public final class NarutoMetrics {
    public static final LongAdder FRAMES_DECODED = new LongAdder();
    public static final LongAdder FRAMES_STARVED = new LongAdder();
    public static final LongAdder WALL_REJECTS = new LongAdder();
    public static final LongAdder WALL_SYNC_WALLS = new LongAdder();
    public static final LongAdder FRAME_UPLOADS = new LongAdder();
    public static final LongAdder FRAME_UPLOAD_NANOS = new LongAdder();

    private NarutoMetrics() {}

    public static void frameUploaded(long nanos) {
        FRAME_UPLOADS.increment();
        FRAME_UPLOAD_NANOS.add(nanos);
    }

    public static void reset() {
        FRAMES_DECODED.reset();
        FRAMES_STARVED.reset();
        WALL_REJECTS.reset();
        WALL_SYNC_WALLS.reset();
        FRAME_UPLOADS.reset();
        FRAME_UPLOAD_NANOS.reset();
    }

    public static @NotNull String clientSummary() {
        List<WallTV<?>> walls = WallManager.list();

        int active = 0;
        for (WallTV<?> tv : walls) if (tv.isActive()) active++;

        long uploads = FRAME_UPLOADS.sum();
        double uploadAvgMs = uploads == 0L ? 0D : FRAME_UPLOAD_NANOS.sum() / (double) uploads / 1_000_000D;
        int minecraftFps = net.minecraft.client.Minecraft.getInstance().getFps();

        return "walls: " + walls.size() + " total, " + active + " active, " + (walls.size() - active) + " dormant\n"
                + "decoders: " + DecoderBudget.describe() + "\n"
                + "video: " + minecraftFps + " fps, " + FRAMES_DECODED.sum() + " frames decoded, " + FRAMES_STARVED.sum() + " starved, upload avg "
                + String.format(Locale.ROOT, "%.2f", uploadAvgMs) + " ms\n"
                + "network: wall sync " + WALL_SYNC_WALLS.sum() + " wall(s), rejected " + WALL_REJECTS.sum() + "\n"
                + "decode mode: " + (VideoDecode.softwareOnly() ? "software (fallback)" : VideoDecode.mode());
    }
}
