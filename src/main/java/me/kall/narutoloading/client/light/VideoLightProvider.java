package me.kall.narutoloading.client.light;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.playback.produce.video.BufferFrameProducer;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the playing walls into real light: brightness goes into the vanilla block light engine as
 * virtual emitters, color goes into Lighto as virtual color emitters at the same cells.
 *
 * <p>Both are refreshed at {@code videoLightWorldHz}. The vanilla engine propagates the levels, so
 * glass, dark rooms, entities, particles and shader lightmaps all react like they would to a torch.
 */
public final class VideoLightProvider {
    private static final int CHECKS_PER_TICK = 64;

    private static final Map<Wall, State> STATES = new HashMap<>();
    private static final LongArrayFIFOQueue CHECKS = new LongArrayFIFOQueue();

    private static int tickCounter;
    private static @Nullable ResourceLocation lastDimension;
    private static boolean installed;

    private VideoLightProvider() {}

    public static void install() {
        installed = true;
    }

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null) {
            dropQuietly();
            return;
        }

        ResourceLocation dimension = level.dimension().location();
        if (lastDimension != null && !lastDimension.equals(dimension)) dropQuietly();
        lastDimension = dimension;

        if (!NarutoConfig.videoLightEnabled()) {
            clearLight(level);
            pumpChecks(level);
            return;
        }

        int hz = Mth.clamp(NarutoConfig.videoLightWorldHz(), NarutoSettings.VIDEO_LIGHT_WORLD_HZ.minInt(), NarutoSettings.VIDEO_LIGHT_WORLD_HZ.maxInt());
        int interval = Math.max(1, Math.round((float) NarutoSettings.TICKS_PER_SECOND / hz));
        if (tickCounter++ % interval != 0) {
            pumpChecks(level);
            return;
        }

        publish(level);
        pumpChecks(level);
    }

    public static void shutdown() {
        dropQuietly();
        lastDimension = null;
    }

    private static void publish(@NotNull ClientLevel level) {
        List<WallTV<?>> candidates = new ArrayList<>();
        for (WallTV<?> tv : WallManager.getIn(level.dimension().location())) {
            if (tv.isActive()) candidates.add(tv);
        }

        Long2ByteOpenHashMap levels = new Long2ByteOpenHashMap();
        Long2IntOpenHashMap colors = new Long2IntOpenHashMap();
        Set<Wall> seen = new HashSet<>();

        for (WallTV<?> tv : candidates) {
            seen.add(tv.wall);

            State state = state(tv);
            if (state == null) continue;

            emitCells(level, tv.wall, state, levels, colors);
        }

        STATES.keySet().retainAll(seen);

        LongOpenHashSet changed = new LongOpenHashSet();
        VirtualBlockLights.replace(levels, changed);
        for (long position : changed) CHECKS.enqueue(position);

        if (VideoLightSupport.colorAvailable()) publishColor(level, levels, colors);
    }

    private static @Nullable State state(@NotNull WallTV<?> tv) {
        BufferFrameProducer.FrameColorGrid grid = tv.frameColor();
        if (grid.cols() <= 0 || grid.rows() <= 0) return null;

        Wall wall = tv.wall;
        int cols = Math.max(1, wall.shape().faceWidth());
        int rows = Math.max(1, wall.shape().faceHeight());

        State state = STATES.computeIfAbsent(wall, ignored -> new State());
        state.resize(cols, rows);

        float smoothing = (float) NarutoConfig.videoLightSmoothing();
        int gridCols = grid.cols();
        int gridRows = grid.rows();
        boolean any = false;

        for (int row = 0; row < rows; row++) {
            int gridRow = (row * 2 + 1) * gridRows / (rows * 2);

            for (int col = 0; col < cols; col++) {
                int gridCol = (col * 2 + 1) * gridCols / (cols * 2);
                BufferFrameProducer.FrameColor color = grid.cell(gridCol, gridRow);
                int index = row * cols + col;

                float luminance = color.luminance() / 255.0F;

                if (state.initialized) {
                    state.rgb[index] = blend(state.rgb[index], color.rgb(), smoothing);
                    state.luminance[index] = Mth.lerp(smoothing, state.luminance[index], luminance);
                } else {
                    state.rgb[index] = color.rgb();
                    state.luminance[index] = luminance;
                }

                if (emission(state, index) >= 1) any = true;
            }
        }

        state.initialized = true;
        return any ? state : null;
    }

    private static int emission(@NotNull State state, int index) {
        float level = Mth.clamp(state.luminance[index] * (float) NarutoConfig.videoLightIntensity(), 0.0F, 1.0F);
        float shaped = (float) Math.pow(level, 0.7F);
        return Math.round(shaped * 15.0F);
    }

    private static void emitCells(@NotNull ClientLevel level, @NotNull Wall wall, @NotNull State state, @NotNull Long2ByteOpenHashMap levels, @NotNull Long2IntOpenHashMap colors) {
        Direction.Axis axis = wall.shape().axisThickness();
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 player = minecraft.player == null ? null : minecraft.player.position();

        double centerX = wall.shape().centerX();
        double centerY = wall.shape().centerY();
        double centerZ = wall.shape().centerZ();

        int sign = switch (axis) {
            case X -> player != null && player.x < centerX ? -1 : 1;
            case Y -> player != null && player.y < centerY ? -1 : 1;
            case Z -> player != null && player.z < centerZ ? -1 : 1;
        };

        double half = switch (axis) {
            case X -> Math.max(0.0D, (wall.shape().widthX() - 1) / 2.0D) + 0.75D;
            case Y -> Math.max(0.0D, (wall.shape().widthY() - 1) / 2.0D) + 0.75D;
            case Z -> Math.max(0.0D, (wall.shape().widthZ() - 1) / 2.0D) + 0.75D;
        };

        int plane = switch (axis) {
            case X -> Mth.floor(centerX + sign * half);
            case Y -> Mth.floor(centerY + sign * half);
            case Z -> Mth.floor(centerZ + sign * half);
        };

        int step = Math.max(1, NarutoConfig.videoLightEmitterStep());
        int cols = state.cols;
        int rows = state.rows;

        switch (axis) {
            case X -> {
                for (int row = 0; row < rows; row += step) {
                    int y = wall.shape().minY() + row;

                    for (int col = 0; col < cols; col += step) {
                        int strength = emission(state, row * cols + col);
                        if (strength < 1) continue;
                        put(level, plane, y, wall.shape().minZ() + col, strength, state.rgb[row * cols + col], levels, colors);
                    }
                }
            }
            case Y -> {
                for (int row = 0; row < rows; row += step) {
                    int z = wall.shape().minZ() + row;

                    for (int col = 0; col < cols; col += step) {
                        int strength = emission(state, row * cols + col);
                        if (strength < 1) continue;
                        put(level, wall.shape().minX() + col, plane, z, strength, state.rgb[row * cols + col], levels, colors);
                    }
                }
            }
            case Z -> {
                for (int row = 0; row < rows; row += step) {
                    int y = wall.shape().minY() + row;

                    for (int col = 0; col < cols; col += step) {
                        int strength = emission(state, row * cols + col);
                        if (strength < 1) continue;
                        put(level, wall.shape().minX() + col, y, plane, strength, state.rgb[row * cols + col], levels, colors);
                    }
                }
            }
        }
    }

    private static void put(@NotNull ClientLevel level, int x, int y, int z, int emission, int rgb, @NotNull Long2ByteOpenHashMap levels, @NotNull Long2IntOpenHashMap colors) {
        if (!level.isLoaded(new BlockPos(x, y, z))) return;

        long position = BlockPos.asLong(x, y, z);
        int previous = levels.get(position);
        if (previous >= emission) return;

        levels.put(position, (byte) emission);
        colors.put(position, rgb);
    }

    private static void publishColor(@NotNull ClientLevel level, @NotNull Long2ByteOpenHashMap levels, @NotNull Long2IntOpenHashMap colors) {
        int count = levels.size();
        if (count == 0) {
            VideoLightSupport.clearColor(level);
            return;
        }

        long[] positions = new long[count];
        int[] rgbs = new int[count];
        int[] emissions = new int[count];

        int index = 0;
        for (long position : levels.keySet()) {
            positions[index] = position;
            rgbs[index] = colors.get(position);
            emissions[index] = levels.get(position);
            index++;
        }

        VideoLightSupport.applyColor(level, positions, rgbs, emissions);
    }

    private static void pumpChecks(@NotNull ClientLevel level) {
        if (CHECKS.isEmpty()) return;

        LevelLightEngine engine = level.getChunkSource().getLightEngine();
        int budget = CHECKS_PER_TICK;

        while (budget-- > 0 && !CHECKS.isEmpty()) {
            engine.checkBlock(BlockPos.of(CHECKS.dequeueLong()));
        }
    }

    private static void clearLight(@NotNull ClientLevel level) {
        LongOpenHashSet positions = new LongOpenHashSet(VirtualBlockLights.positions());
        if (positions.isEmpty()) return;

        VirtualBlockLights.clear();
        for (long position : positions) CHECKS.enqueue(position);

        STATES.clear();
        if (VideoLightSupport.colorAvailable()) VideoLightSupport.clearColor(level);
    }

    /**
     * Drops everything without queueing light checks; used when the level itself is gone.
     */
    private static void dropQuietly() {
        VirtualBlockLights.clear();
        CHECKS.clear();
        STATES.clear();
    }

    private static int blend(int from, int to, float alpha) {
        float inverse = 1.0F - alpha;

        int red = Math.round((from >> 16 & 0xFF) * inverse + (to >> 16 & 0xFF) * alpha);
        int green = Math.round((from >> 8 & 0xFF) * inverse + (to >> 8 & 0xFF) * alpha);
        int blue = Math.round((from & 0xFF) * inverse + (to & 0xFF) * alpha);

        return red << 16 | green << 8 | blue;
    }

    private static final class State {
        private int cols;
        private int rows;
        private float[] luminance = new float[0];
        private int[] rgb = new int[0];
        private boolean initialized;

        private void resize(int cols, int rows) {
            if (this.cols == cols && this.rows == rows) return;

            this.cols = cols;
            this.rows = rows;
            this.luminance = new float[cols * rows];
            this.rgb = new int[cols * rows];
            java.util.Arrays.fill(this.rgb, 0xFFFFFF);
            this.initialized = false;
        }
    }
}
