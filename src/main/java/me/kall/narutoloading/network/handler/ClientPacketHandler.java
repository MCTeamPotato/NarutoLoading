package me.kall.narutoloading.network.handler;

import me.kall.narutoloading.client.ui.NarutoScreen;
import me.kall.narutoloading.client.ui.admin.NarutoAdminScreen;
import me.kall.narutoloading.media.MediaInfoCache;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.WallManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ClientPacketHandler {
    private static final Map<Integer, SyncAccumulator> SYNCS = new HashMap<>();

    private ClientPacketHandler() {}

    public static void sync(int syncId, int page, int pages, @NotNull ListTag tags) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || pages > 4096 || page < 0 || page >= pages) return;

        if (page == 0) SYNCS.clear();
        SyncAccumulator accumulator = SYNCS.computeIfAbsent(syncId, key -> new SyncAccumulator(pages));
        if (accumulator.pages != pages || accumulator.received[page]) return;

        accumulator.walls[page] = tags;
        accumulator.received[page] = true;
        accumulator.count++;

        if (accumulator.count < pages) return;
        SYNCS.remove(syncId);

        ListTag merged = new ListTag();
        for (ListTag part : accumulator.walls) {
            for (int index = 0; index < part.size(); index++) merged.add(part.getCompound(index));
        }

        ResourceLocation dimension = level.dimension().location();
        List<Wall> walls = new ArrayList<>(merged.size());

        for (int index = 0; index < merged.size(); index++) {
            Wall wall = Wall.fromTag(merged.getCompound(index), dimension);
            if (wall != null) walls.add(wall);
        }

        WallManager.applyRemote(walls);
        NarutoScreen.remoteChanged();
        NarutoAdminScreen.remoteChanged();
    }

    public static void resetSyncs() {
        SYNCS.clear();
        MediaInfoCache.clearRequests();
    }

    public static void put(@Nullable CompoundTag tag) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || tag == null) return;

        Wall wall = Wall.fromTag(tag, level.dimension().location());
        if (wall == null) return;

        WallManager.putRemote(wall);
        NarutoScreen.remoteChanged();
        NarutoAdminScreen.remoteChanged();
    }

    public static void remove(long @NotNull [] corners) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        Wall wall = Wall.fromCorners(corners, level.dimension().location());
        if (wall == null) return;

        WallManager.remove(wall);
        NarutoScreen.remoteChanged();
        NarutoAdminScreen.remoteChanged();
    }

    public static void openAdmin(boolean writeAllowed) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(NarutoAdminScreen.create(minecraft.screen, writeAllowed));
    }

    public static void adminConfig(@NotNull CompoundTag tag) {
        NarutoAdminScreen.config(tag);
    }

    public static void adminAudit(@NotNull ListTag tags) {
        NarutoAdminScreen.audit(tags);
    }

    public static void adminConfigResult(boolean success, @NotNull String message) {
        NarutoAdminScreen.configResult(success, message);
    }

    public static void adminWalls(int page, int size, int total, @NotNull String query, @NotNull String dimension, @NotNull ListTag tags) {
        NarutoAdminScreen.adminWalls(page, size, total, query, dimension, tags);
    }

    public static void adminActionResult(boolean success, @NotNull String message) {
        NarutoAdminScreen.actionResult(success, message);
    }

    private static final class SyncAccumulator {
        private final int pages;
        private final ListTag[] walls;
        private final boolean[] received;
        private int count;

        private SyncAccumulator(int pages) {
            this.pages = pages;
            this.walls = new ListTag[pages];
            this.received = new boolean[pages];
        }
    }

    public static void mediaInfo(@NotNull String sha256, @NotNull String name, int width, int height, byte @NotNull [] png) {
        MediaInfoCache.accept(sha256, name, width, height, png);
        NarutoScreen.remoteChanged();
        NarutoAdminScreen.remoteChanged();
    }

    public static void openConfig(@Nullable CompoundTag tag) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || tag == null) return;

        Wall wall = Wall.fromTag(tag, level.dimension().location());
        minecraft.setScreen(NarutoScreen.createForWall(minecraft.screen, wall));
    }
}
