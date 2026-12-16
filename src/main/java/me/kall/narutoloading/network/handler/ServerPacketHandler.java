package me.kall.narutoloading.network.handler;

import it.unimi.dsi.fastutil.longs.LongSet;
import me.kall.narutoloading.core.util.NarutoLog;
import me.kall.narutoloading.core.metrics.NarutoMetrics;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.*;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.WallShape;
import me.kall.narutoloading.wall.data.WallStorage;
import me.kall.narutoloading.wall.server.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class ServerPacketHandler {
    private ServerPacketHandler() {}

    public static void update(@Nullable ServerPlayer player, long @NotNull [] corners, @NotNull String media, float volume, boolean light, @NotNull String mediaSha256, long mediaSize) {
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

        if (WallRules.isIllegalFingerprint(mediaSha256, mediaSize)) {
            reject(player, WallPolicy.Action.EDIT, wall, "invalid-fingerprint");
            return;
        }

        wall.settings().media(media);
        wall.settings().volume(Mth.clamp(volume, 0.0F, 2.0F));
        wall.settings().light(light);
        wall.settings().mediaSha256(mediaSha256);
        wall.settings().mediaSize(mediaSize);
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

    public static void adminWalls(@Nullable ServerPlayer player, int page, int size, @NotNull String query, @NotNull String dimension) {
        if (player == null || !player.hasPermissions(ServerConfig.adminReadPermissionLevel())) return;

        MinecraftServer server = player.getServer();
        if (server == null) return;

        int pageSize = Math.max(1, Math.min(100, size));
        int requestedPage = Math.max(0, page);
        String filter = query.trim().toLowerCase(Locale.ROOT);
        List<Wall> matches = new ArrayList<>();

        for (ServerLevel level : server.getAllLevels()) {
            if (!dimension.isEmpty() && !level.dimension().location().toString().equals(dimension)) continue;

            for (Wall wall : WallStorage.get(level).all()) {
                if (matches(wall, filter)) matches.add(wall);
            }
        }

        matches.sort(Comparator.comparing((Wall wall) -> wall.identity().dimension().toString()).thenComparing(wall -> wall.identity().id()));

        int total = matches.size();
        int from = Math.min(requestedPage * pageSize, total);
        int to = Math.min(from + pageSize, total);
        ListTag walls = new ListTag();

        for (int index = from; index < to; index++) {
            Wall wall = matches.get(index);
            CompoundTag tag = wall.toTag();
            tag.putString("Dimension", wall.identity().dimension().toString());
            tag.putInt("Area", wall.areaInvolved().size());
            walls.add(tag);
        }

        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminWallPageMessage(requestedPage, pageSize, total, query, dimension, walls));
    }

    public static void adminWallAction(@Nullable ServerPlayer player, @NotNull String action, long @NotNull [] corners, @NotNull String dimension, @NotNull String target) {
        if (player == null) return;

        if (!player.hasPermissions(ServerConfig.adminWritePermissionLevel())) {
            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "forbidden"));
            return;
        }

        MinecraftServer server = player.getServer();
        ResourceLocation dimensionId = ResourceLocation.tryParse(dimension);
        if (server == null || dimensionId == null) {
            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "invalid-dimension"));
            return;
        }

        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) {
            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "dimension-not-loaded"));
            return;
        }

        Wall wall = WallStorage.get(level).get(corners);
        if (wall == null) {
            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "wall-missing"));
            return;
        }

        switch (action) {
            case "chown" -> {
                ServerPlayer targetPlayer = server.getPlayerList().getPlayerByName(target);
                if (targetPlayer == null) {
                    NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "player-offline"));
                    return;
                }

                wall.settings().owner(targetPlayer.getUUID());
                wall.settings().touch();
                WallStorage.get(level).update(wall);
                NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));
                WallAudit.log(WallPolicy.Action.CHOWN, player, wall, true, targetPlayer.getGameProfile().getName());
                NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(true, "chown"));
            }
            case "teleport" -> {
                teleportToWall(player, level, wall);
                WallAudit.log(WallPolicy.Action.TELEPORT, player, wall, true, "teleport");
                NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(true, "teleport"));
            }
            default -> NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminActionResultMessage(false, "unknown-action"));
        }
    }

    public static void mediaInfoRequest(@Nullable ServerPlayer player, @NotNull String sha256) {
        if (player == null || !ServerConfig.mediaInfoSync()) return;
        if (!isSha256(sha256)) return;

        MediaInfoStorage.Entry entry = MediaInfoStorage.get(player.serverLevel()).get(sha256);
        if (entry == null) return;

        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MediaInfoMessage(entry.sha256(), entry.name(), entry.width(), entry.height(), entry.png()));
    }

    public static void mediaInfoUpload(@Nullable ServerPlayer player, @NotNull String sha256, @NotNull String name, int width, int height, byte @NotNull [] png) {
        if (player == null || !ServerConfig.mediaInfoSync()) return;
        if (!player.hasPermissions(ServerConfig.mediaInfoUploadPermissionLevel())) return;
        if (!isSha256(sha256) || WallRules.isIllegal(name)) return;
        if (png.length <= 0 || png.length > ServerConfig.mediaInfoMaxBytes()) return;
        if (png.length < 8 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return;

        MediaInfoStorage storage = MediaInfoStorage.get(player.serverLevel());
        storage.put(new MediaInfoStorage.Entry(
                sha256,
                name,
                Math.max(0, Math.min(16_384, width)),
                Math.max(0, Math.min(16_384, height)),
                png,
                System.currentTimeMillis(),
                player.getGameProfile().getName()
        ), ServerConfig.mediaInfoMaxEntries());
    }

    private static boolean isSha256(@NotNull String sha256) {
        return sha256.length() == 64 && !WallRules.isIllegalFingerprint(sha256, 0L);
    }

    private static boolean matches(@NotNull Wall wall, @NotNull String query) {        if (query.isEmpty()) return true;

        String owner = wall.settings().owner() == null ? "legacy" : wall.settings().owner().toString();
        String haystack = (wall.settings().media() + " " + owner + " " + wall.identity().dimension() + " " + wall.identity().leftBottom().toShortString()).toLowerCase(Locale.ROOT);
        return haystack.contains(query);
    }

    private static void teleportToWall(@NotNull ServerPlayer player, @NotNull ServerLevel level, @NotNull Wall wall) {
        WallShape shape = wall.shape();
        double x = shape.centerX();
        double y = shape.centerY();
        double z = shape.centerZ();

        switch (shape.axisThickness()) {
            case X -> x = player.getX() < shape.centerX() ? shape.minX() - 1.5D : shape.maxX() + 1.5D;
            case Y -> y = player.getY() < shape.centerY() ? shape.minY() - 1.5D : shape.maxY() + 1.5D;
            case Z -> z = player.getZ() < shape.centerZ() ? shape.minZ() - 1.5D : shape.maxZ() + 1.5D;
        }

        player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
    }

    private static void reject(@NotNull ServerPlayer player, @NotNull WallPolicy.Action action, @Nullable Wall wall, @NotNull String reason) {
        NarutoMetrics.WALL_REJECTS.increment();
        NarutoLog.debug("Rejected wall {} from {} at {}: {}", action, player.getGameProfile().getName(), player.blockPosition(), reason);
        WallAudit.log(action, player, wall, false, reason);
        player.displayClientMessage(Component.translatable("narutoloading.message.wall.denied"), false);
    }
}
