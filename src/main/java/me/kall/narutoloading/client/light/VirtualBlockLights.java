package me.kall.narutoloading.client.light;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.NotNull;

/**
 * Block light levels supplied by the video walls to the vanilla {@code BlockLightEngine}.
 *
 * <p>The engine asks for the emission of a cell while it propagates; the mixin returns the higher
 * of the real block emission and this map. The engine then does the propagation, the occlusion and
 * the section invalidation, so glass and non-emissive blocks are lit like any other light source.
 *
 * <p>Only touched on the client thread: the map is replaced from the tick hook and read from the
 * engine's own update loop.
 */
public final class VirtualBlockLights {
    private static final Long2ByteOpenHashMap LEVELS = new Long2ByteOpenHashMap();

    private VirtualBlockLights() {}

    /**
     * @return the virtual emission at a packed block position, 0 when there is none
     */
    public static int emission(long position) {
        return LEVELS.get(position);
    }

    /**
     * Replaces the whole map and collects the positions whose level changed.
     */
    static void replace(@NotNull Long2ByteMap next, @NotNull LongSet changed) {
        for (long position : LEVELS.keySet()) {
            byte previous = LEVELS.get(position);
            byte updated = next.get(position);

            if (updated == 0 ? previous != 0 : updated != previous) changed.add(position);
        }

        for (long position : next.keySet()) {
            if (!LEVELS.containsKey(position)) changed.add(position);
        }

        LEVELS.clear();
        LEVELS.putAll(next);
    }

    static void clear() {
        LEVELS.clear();
    }

    public static @NotNull LongSet positions() {
        return new LongOpenHashSet(LEVELS.keySet());
    }
}
