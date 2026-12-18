package me.kall.narutoloading.network.handler;

import it.unimi.dsi.fastutil.longs.LongSet;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.WallPutMessage;
import me.kall.narutoloading.network.message.WallRemoveMessage;
import me.kall.narutoloading.wall.server.ServerConfig;
import me.kall.narutoloading.wall.server.WallAudit;
import me.kall.narutoloading.wall.server.WallPolicy;
import me.kall.narutoloading.wall.server.WallRules;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import me.kall.narutoloading.core.util.log.NarutoLog;
import net.minecraft.util.Mth;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ServerPacketHandler {
    private static final Map<UUID, Integer> CAPABILITIES = new ConcurrentHashMap<>();

    private ServerPacketHandler() {}

    public static void capabilities(@Nullable ServerPlayer player, int flags) {
        if (player == null) return;

        CAPABILITIES.put(player.getUUID(), flags);
    }

    public static int capabilities(@Nullable ServerPlayer player) {
        if (player == null) return 0;

        Integer flags = CAPABILITIES.get(player.getUUID());
        return flags == null ? 0 : flags;
    }

    public static void forget(@Nullable ServerPlayer player) {
        if (player != null) CAPABILITIES.remove(player.getUUID());
    }

    public static void update(@Nullable ServerPlayer player, long @NotNull [] corners, @NotNull String media, float volume) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, "update of an unknown wall");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            deny(player, "update", wall, "narutoloading.message.wall.denied.range");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.EDIT)) {
            deny(player, "update", wall, "narutoloading.message.wall.denied");
            return;
        }

        if (WallRules.isIllegal(media)) {
            deny(player, "update", wall, "narutoloading.message.wall.denied.media");
            return;
        }

        wall.settings().media(media);
        wall.settings().volume(Mth.clamp(volume, 0.0F, 2.0F));
        wall.settings().updatedBy(player.getUUID().toString());
        storage.update(wall);

        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));
        WallAudit.record(player, "update", wall, "ok");
    }

    public static void remove(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, "removal of an unknown wall");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            deny(player, "remove", wall, "narutoloading.message.wall.denied.range");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.REMOVE)) {
            deny(player, "remove", wall, "narutoloading.message.wall.denied");
            return;
        }

        storage.remove(wall);
        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallRemoveMessage(wall.toLongArray()));
        WallAudit.record(player, "remove", wall, "ok");
    }

    public static void clean(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, "cleaning of an unknown wall");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            deny(player, "clean", wall, "narutoloading.message.wall.denied.range");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.CLEAN)) {
            deny(player, "clean", wall, "narutoloading.message.wall.denied.clean");
            return;
        }

        if (wall.shape().areaInvolved().size() > ServerConfig.wallMaxArea()) {
            deny(player, "clean", wall, "narutoloading.message.wall.denied.tooLarge");
            return;
        }

        LongSet border = wall.shape().borderInvolved();

        for (long position : wall.shape().areaInvolved()) {
            if (border.contains(position)) continue;
            level.destroyBlock(BlockPos.of(position), true, player);
        }

        WallAudit.record(player, "clean", wall, "ok");
    }

    /**
     * Permission/distance/parameter validation failed: show a readable message to the player and write an audit entry.
     * Requests for unknown walls only write a debug log to avoid log spam.
     */
    private static void deny(@NotNull ServerPlayer player, @NotNull String action, @Nullable Wall wall, @NotNull String messageKey) {
        player.displayClientMessage(Component.translatable(messageKey), true);
        WallAudit.record(player, action, wall, "denied:" + messageKey);
    }

    public static void claim(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, "claim of an unknown wall");
            return;
        }

        if (!WallPolicy.isAdmin(player)) {
            deny(player, "claim", wall, "narutoloading.message.wall.denied.admin");
            return;
        }

        String owner = wall.settings().owner();
        String uuid = player.getUUID().toString();
        if (owner != null && !owner.equals(uuid)) {
            deny(player, "claim", wall, "narutoloading.message.wall.claim.owned");
            return;
        }

        wall.settings().owner(uuid);
        if (wall.settings().createdAt() <= 0L) wall.settings().createdAt(System.currentTimeMillis());
        wall.settings().updatedBy(uuid);
        storage.update(wall);

        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));
        WallAudit.record(player, "claim", wall, "ok");
        player.displayClientMessage(Component.translatable("narutoloading.message.wall.claim.done", player.getGameProfile().getName()), false);
    }

    public static void teleport(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        Wall wall = WallStorage.get(level).get(corners);

        if (wall == null) {
            reject(player, "teleport to an unknown wall");
            return;
        }

        if (!WallPolicy.isAdmin(player)) {
            deny(player, "teleport", wall, "narutoloading.message.wall.denied.admin");
            return;
        }

        double cx = wall.shape().centerX();
        double cz = wall.shape().centerZ();
        double offset = wall.shape().axisThickness() == net.minecraft.core.Direction.Axis.Y ? 4.0D : 3.0D;

        double x = cx;
        double z = cz;
        double y;

        switch (wall.shape().axisThickness()) {
            case X -> {
                x = cx + (player.getX() >= cx ? offset : -offset);
                y = wall.shape().minY() + 1.0D;
            }
            case Z -> {
                z = cz + (player.getZ() >= cz ? offset : -offset);
                y = wall.shape().minY() + 1.0D;
            }
            default -> y = wall.shape().maxY() + offset;
        }

        player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
        WallAudit.record(player, "teleport", wall, "ok");
    }

    private static void reject(@NotNull ServerPlayer player, @NotNull String action) {
        NarutoLog.debug("Rejected wall " + action + " from " + player.getGameProfile().getName() + " at " + player.blockPosition());
    }
}
