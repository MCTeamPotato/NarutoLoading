package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.WallSyncMessage;
import me.kall.narutoloading.core.metrics.NarutoMetrics;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class WallSync {
    private static final AtomicInteger IDS = new AtomicInteger();

    private WallSync() {}

    public static void syncPlayer(@NotNull ServerPlayer player) {
        List<ListTag> pages = pages(WallStorage.get(player.serverLevel()).all());
        send(IDS.incrementAndGet(), pages, message -> NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message));
    }

    public static void syncDimension(@NotNull ServerLevel level, @NotNull List<Wall> walls) {
        List<ListTag> pages = pages(walls);
        send(IDS.incrementAndGet(), pages, message -> NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), message));
    }

    private static @NotNull List<ListTag> pages(@NotNull List<Wall> walls) {
        int pageSize = ServerConfig.syncWallsPerPage();
        List<ListTag> pages = new ArrayList<>();
        ListTag page = new ListTag();

        for (Wall wall : walls) {
            page.add(wall.toTag());
            if (page.size() >= pageSize) {
                pages.add(page);
                page = new ListTag();
            }
        }

        if (!page.isEmpty() || pages.isEmpty()) pages.add(page);
        return pages;
    }

    private static void send(int syncId, @NotNull List<ListTag> pages, @NotNull Consumer<WallSyncMessage> sender) {
        int wallCount = 0;
        for (ListTag page : pages) wallCount += page.size();
        NarutoMetrics.WALL_SYNC_WALLS.add(wallCount);

        for (int index = 0; index < pages.size(); index++) {
            sender.accept(new WallSyncMessage(syncId, index, pages.size(), pages.get(index)));
        }
    }
}
