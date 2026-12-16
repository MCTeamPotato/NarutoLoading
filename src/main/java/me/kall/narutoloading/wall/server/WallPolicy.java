package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class WallPolicy {
    public enum Action { BUILD, EDIT, REMOVE, CLEAN, OPEN_CONFIG, CONFIG, CHOWN, TELEPORT }

    private WallPolicy() {}

    public static boolean allowed(@NotNull ServerPlayer player, @Nullable Wall wall, @NotNull Action action) {
        if (action == Action.OPEN_CONFIG) return true;
        if (action == Action.BUILD) return canBuild(player, player.serverLevel());
        if (player.hasPermissions(ServerConfig.opBypassLevel())) return true;
        if (ServerConfig.allowAnyoneEdit()) return true;
        if (wall == null) return false;
        if (wall.settings().owner() != null) return wall.settings().owner().equals(player.getUUID());
        return ServerConfig.legacyWallsOpen();
    }

    public static boolean canBuild(@NotNull ServerPlayer player, @NotNull ServerLevel level) {
        if (player.hasPermissions(ServerConfig.opBypassLevel())) return true;
        if (!ServerConfig.allowPlayerBuild()) return false;
        if (!player.hasPermissions(ServerConfig.playerBuildPermissionLevel())) return false;

        ResourceLocation dimension = level.dimension().location();
        String id = dimension.toString();
        if (!ServerConfig.blockedDimensions().isEmpty() && ServerConfig.blockedDimensions().contains(id)) return false;
        if (!ServerConfig.allowedDimensions().isEmpty() && !ServerConfig.allowedDimensions().contains(id)) return false;

        WallStorage storage = WallStorage.get(level);
        int perPlayer = ServerConfig.maxWallsPerPlayer();
        if (perPlayer > 0 && storage.countOwnedBy(player.getUUID()) >= perPlayer) return false;

        int perDimension = ServerConfig.maxWallsPerDimension();
        return perDimension <= 0 || storage.count() < perDimension;
    }

    public static @NotNull String denyMessage(@NotNull Action action) {
        return action == Action.BUILD ? "narutoloading.message.wall.buildDenied" : "narutoloading.message.wall.notOwner";
    }
}
