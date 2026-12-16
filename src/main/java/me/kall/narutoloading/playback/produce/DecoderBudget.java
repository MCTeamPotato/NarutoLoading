package me.kall.narutoloading.playback.produce;

import me.kall.narutoloading.config.NarutoConfig;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Global accounting of native decoding memory and FFmpeg processes. Producers reserve before they
 * start and release exactly once on shutdown; a denied reservation means the wall stays dormant
 * instead of risking an OOM.
 */
public final class DecoderBudget {
    private static final AtomicLong USED_BYTES = new AtomicLong();
    private static final AtomicInteger DECODERS = new AtomicInteger();

    private DecoderBudget() {}

    public static int activeDecoders() {
        return DECODERS.get();
    }

    public static int limitDecoders() {
        return Math.max(1, NarutoConfig.maxConcurrentDecoders());
    }

    public static long usedBytes() {
        return USED_BYTES.get();
    }

    public static long limitBytes() {
        return Math.max(1L, NarutoConfig.globalDecodeBufferMb()) * 1024L * 1024L;
    }

    public static boolean tryReserve(int bytes) {
        if (DECODERS.incrementAndGet() > limitDecoders()) {
            DECODERS.decrementAndGet();
            return false;
        }

        long requested = Math.max(0L, bytes);
        if (requested == 0L) return true;

        long limit = limitBytes();

        while (true) {
            long used = USED_BYTES.get();
            if (used + requested > limit) {
                DECODERS.decrementAndGet();
                return false;
            }

            if (USED_BYTES.compareAndSet(used, used + requested)) return true;
        }
    }

    public static void release(int bytes) {
        if (bytes > 0) USED_BYTES.updateAndGet(used -> Math.max(0L, used - bytes));
        DECODERS.updateAndGet(count -> Math.max(0, count - 1));
    }

    public static @NotNull String describe() {
        return DECODERS.get() + "/" + limitDecoders() + " decoders, "
                + Math.round(USED_BYTES.get() / (1024D * 1024D)) + "/" + Math.round(limitBytes() / (1024D * 1024D)) + " MB";
    }
}
