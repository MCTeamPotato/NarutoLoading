package me.kall.narutoloading.network.handler;

import it.unimi.dsi.fastutil.longs.LongSet;
import me.kall.narutoloading.core.util.NarutoLog;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.AdminAuditMessage;
import me.kall.narutoloading.network.message.AdminConfigMessage;
import me.kall.narutoloading.network.message.AdminConfigResultMessage;
import me.kall.narutoloading.network.message.WallPutMessage;
import me.kall.narutoloading.network.message.WallRemoveMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import me.kall.narutoloading.wall.server.ServerConfig;
import me.kall.narutoloading.wall.server.WallAudit;
import me.kall.narutoloading.wall.server.WallPolicy;
import me.kall.narutoloading.wall.server.WallRateLimiter;
import me.kall.narutoloading.wall.server.WallRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ServerPacketHandler {
    private ServerPacketHandler() {}

    public static void update(@Nullable ServerPlayer player, long @NotNull [] corners, @NotNull String media, float volume, boolean light) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, WallPolicy.Action.EDIT, null, "unknown");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            reject(player, WallPolicy.Action.EDIT, wall, "range");
            return;
        }

        if (!WallRateLimiter.allow(player.getUUID())) {
            reject(player, WallPolicy.Action.EDIT, wall, "rate-limit");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.EDIT)) {
            reject(player, WallPolicy.Action.EDIT, wall, "not-owner");
            return;
        }

        if (WallRules.isIllegal(media)) {
            reject(player, WallPolicy.Action.EDIT, wall, "invalid-media");
            return;
        }

        wall.settings().media(media);
        wall.settings().volume(Mth.clamp(volume, 0.0F, 2.0F));
        wall.settings().light(light);
        wall.settings().touch();

        storage.update(wall);
        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));
        WallAudit.log(WallPolicy.Action.EDIT, player, wall, true, "update");
    }

    public static void remove(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, WallPolicy.Action.REMOVE, null, "unknown");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            reject(player, WallPolicy.Action.REMOVE, wall, "range");
            return;
        }

        if (!WallRateLimiter.allow(player.getUUID())) {
            reject(player, WallPolicy.Action.REMOVE, wall, "rate-limit");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.REMOVE)) {
            reject(player, WallPolicy.Action.REMOVE, wall, "not-owner");
            return;
        }

        storage.remove(wall);
        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallRemoveMessage(wall.toLongArray()));
        WallAudit.log(WallPolicy.Action.REMOVE, player, wall, true, "remove");
    }

    public static void clean(@Nullable ServerPlayer player, long @NotNull [] corners) {
        if (player == null) return;

        ServerLevel level = player.serverLevel();
        WallStorage storage = WallStorage.get(level);
        Wall wall = storage.get(corners);

        if (wall == null) {
            reject(player, WallPolicy.Action.CLEAN, null, "unknown");
            return;
        }

        if (WallRules.tooFar(player, wall)) {
            reject(player, WallPolicy.Action.CLEAN, wall, "range");
            return;
        }

        if (!WallRateLimiter.allow(player.getUUID())) {
            reject(player, WallPolicy.Action.CLEAN, wall, "rate-limit");
            return;
        }

        if (!WallPolicy.allowed(player, wall, WallPolicy.Action.CLEAN)) {
            reject(player, WallPolicy.Action.CLEAN, wall, "not-owner");
            return;
        }

        if (wall.areaInvolved().size() > ServerConfig.wallMaxArea()) {
            reject(player, WallPolicy.Action.CLEAN, wall, "oversized");
            return;
        }

        LongSet border = wall.borderInvolved();

        for (long position : wall.areaInvolved()) {
            if (border.contains(position)) continue;
            level.destroyBlock(BlockPos.of(position), true, player);
        }

        WallAudit.log(WallPolicy.Action.CLEAN, player, wall, true, "clean");
    }

    public static void adminConfig(@Nullable ServerPlayer player) {
        if (player == null || !player.hasPermissions(ServerConfig.adminReadPermissionLevel())) return;
        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminConfigMessage(ServerConfig.toTag()));
    }

    public static void adminAudit(@Nullable ServerPlayer player) {
        if (player == null || !player.hasPermissions(ServerConfig.adminReadPermissionLevel())) return;

        ListTag list = new ListTag();

        for (WallAudit.Entry entry : WallAudit.recent(100)) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Time", entry.time());
            tag.putString("Actor", entry.actor());
            tag.putString("Action", entry.action());
            tag.putBoolean("Success", entry.success());
            tag.putString("Wall", entry.wallId());
            tag.putString("Dimension", entry.dimension());
            tag.putString("Position", entry.position());
            tag.putString("Media", entry.media());
            tag.putString("Reason", entry.reason());
            list.add(tag);
        }

        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminAuditMessage(list));
    }

    public static void adminConfigUpdate(@Nullable ServerPlayer player, @NotNull String key, @NotNull String value, int expectedVersion) {
        if (player == null) return;

        if (!player.hasPermissions(ServerConfig.adminWritePermissionLevel())) {
            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminConfigResultMessage(false, "forbidden"));
            WallAudit.log(WallPolicy.Action.CONFIG, player, null, false, "forbidden");
            return;
        }

        ServerConfig.Result result = ServerConfig.apply(key, value, expectedVersion);
        WallAudit.log(WallPolicy.Action.CONFIG, player, null, result.success(), key + "=" + value + " " + result.message());
        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminConfigResultMessage(result.success(), result.message()));

        if (result.success()) NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminConfigMessage(ServerConfig.toTag()));
    }

    private static void reject(@NotNull ServerPlayer player, @NotNull WallPolicy.Action action, @Nullable Wall wall, @NotNull String reason) {
        NarutoLog.debug("Rejected wall {} from {} at {}: {}", action, player.getGameProfile().getName(), player.blockPosition(), reason);
        WallAudit.log(action, player, wall, false, reason);
        player.displayClientMessage(Component.translatable("narutoloading.message.wall.denied"), false);
    }
}
