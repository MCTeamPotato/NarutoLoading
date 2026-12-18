package me.kall.narutoloading.client.light;

import me.kall.narutoloading.core.util.log.NarutoLog;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.NotNull;

/**
 * Starts the video light driver and keeps the Lighto color part optional.
 *
 * <p>The brightness half needs nothing but the vanilla light engine; only the color half goes
 * through Lighto. Nothing here loads a Lighto type until {@link #setup()} has confirmed the mod
 * is present.
 */
public final class VideoLightSupport {
    private static boolean installed;
    private static boolean lighto;

    private VideoLightSupport() {}

    public static void setup() {
        if (installed) return;

        VideoLightProvider.install();
        installed = true;

        if (ModList.get().isLoaded("lighto")) {
            lighto = true;
            NarutoLog.info("[NarutoLoading] Video lighting uses Lighto for the color half.");
        } else {
            NarutoLog.info("[NarutoLoading] Lighto not found; video lighting will only change brightness.");
        }
    }

    public static boolean colorAvailable() {
        return lighto;
    }

    static void applyColor(@NotNull Level level, long @NotNull [] positions, int @NotNull [] rgbs, int @NotNull [] emissions) {
        if (!lighto) return;

        try {
            VideoLightColorBridge.apply(level, positions, rgbs, emissions);
        } catch (Throwable throwable) {
            lighto = false;
            NarutoLog.error("[NarutoLoading] Video light color injection failed: " + throwable.getMessage());
        }
    }

    static void clearColor(@NotNull Level level) {
        if (!lighto) return;

        try {
            VideoLightColorBridge.clear(level);
        } catch (Throwable ignored) {
            lighto = false;
        }
    }

    public static void tick() {
        if (installed) VideoLightProvider.tick();
    }

    public static void shutdown() {
        if (installed) VideoLightProvider.shutdown();
    }
}
