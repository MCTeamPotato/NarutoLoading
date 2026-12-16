package me.kall.narutoloading.playback.produce;

import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.core.util.NarutoLog;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Hardware-decoding policy. {@code AUTO} asks FFmpeg for hardware acceleration and permanently
 * falls back to software the first time a decode produces no frames at all, so one bad driver does
 * not leave every wall black.
 */
public final class VideoDecode {
    private static final AtomicBoolean SOFTWARE_ONLY = new AtomicBoolean();

    private VideoDecode() {}

    public static @NotNull String mode() {
        return NarutoConfig.videoDecodeMode().trim().toUpperCase(java.util.Locale.ROOT);
    }

    public static boolean useHardware() {
        if (SOFTWARE_ONLY.get()) return false;
        return !"CPU".equals(mode());
    }

    public static boolean gpuSelected() {
        return "GPU".equals(mode());
    }

    public static void fallBackToSoftware() {
        if (SOFTWARE_ONLY.compareAndSet(false, true)) NarutoLog.error("Hardware video decoding produced no frames; falling back to software decoding for the rest of this session.");
    }

    public static boolean softwareOnly() {
        return SOFTWARE_ONLY.get();
    }

    public static void reset() {
        SOFTWARE_ONLY.set(false);
    }
}
