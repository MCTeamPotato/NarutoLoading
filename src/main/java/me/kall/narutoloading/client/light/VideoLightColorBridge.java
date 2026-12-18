package me.kall.narutoloading.client.light;

import me.kall.lighto.api.LightoApi;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

/**
 * Loaded only after {@link VideoLightSupport} confirmed that Lighto is present.
 */
final class VideoLightColorBridge {
    private VideoLightColorBridge() {}

    static void apply(@NotNull Level level, long @NotNull [] positions, int @NotNull [] rgbs, int @NotNull [] emissions) {
        LightoApi.replaceVirtualEmitters(level, positions, rgbs, emissions);
    }

    static void clear(@NotNull Level level) {
        LightoApi.clearVirtualEmitters(level);
    }
}
