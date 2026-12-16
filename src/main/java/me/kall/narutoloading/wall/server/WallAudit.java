package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.core.util.NarutoLog;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

public final class WallAudit {
    private static final int MAX_ENTRIES = 512;
    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();

    private WallAudit() {}

    public static void log(@NotNull WallPolicy.Action action, @Nullable ServerPlayer player, @Nullable Wall wall, boolean success, @NotNull String reason) {
        if (!ServerConfig.auditLog()) return;

        String actor = player == null ? "console" : player.getGameProfile().getName();
        String actorId = player == null ? "-" : player.getUUID().toString();
        String wallId = wall == null ? "-" : wall.identity().id();
        String dimension = wall == null ? "-" : wall.identity().dimension().toString();
        String position = wall == null ? "-" : wall.identity().leftBottom().toShortString();
        String media = wall == null ? "-" : wall.settings().media();

        Entry entry = new Entry(System.currentTimeMillis(), actor, action.name(), success, wallId, dimension, position, media, reason);

        synchronized (ENTRIES) {
            ENTRIES.addLast(entry);
            while (ENTRIES.size() > MAX_ENTRIES) ENTRIES.removeFirst();
        }

        NarutoLog.info("wall.audit action={} result={} player={} playerId={} wall={} dimension={} position={} media={} reason={}",
                action, success ? "OK" : "DENY", actor, actorId, wallId, dimension, position, media, reason);
    }

    public static @NotNull List<Entry> recent(int limit) {
        List<Entry> result = new ArrayList<>(Math.min(limit, MAX_ENTRIES));

        synchronized (ENTRIES) {
            Iterator<Entry> iterator = ENTRIES.descendingIterator();
            while (iterator.hasNext() && result.size() < limit) result.add(iterator.next());
        }

        return result;
    }

    public record Entry(long time, @NotNull String actor, @NotNull String action, boolean success, @NotNull String wallId, @NotNull String dimension, @NotNull String position, @NotNull String media, @NotNull String reason) {}
}
