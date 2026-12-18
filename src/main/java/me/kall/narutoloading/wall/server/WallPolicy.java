package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The single authority for wall governance decisions. Greying out controls in the client UI is only a UX nicety; every write operation must pass through here again.
 */
public final class WallPolicy {
    public enum Action {
        EDIT,
        REMOVE,
        CLEAN
    }

    private static final Map<UUID, Long> LAST_CREATE = new HashMap<>();

    private WallPolicy() {}

    public static boolean isAdmin(@NotNull ServerPlayer player) {
        return player.hasPermissions(ServerConfig.adminPermissionLevel());
    }

    public static boolean allowed(@NotNull ServerPlayer player, @NotNull Wall wall, @NotNull Action action) {
        if (isAdmin(player)) return true;

        String uuid = player.getUUID().toString();
        String owner = wall.settings().owner();

        switch (ServerConfig.wallPolicy()) {
            case ServerConfig.POLICY_OPEN -> {
                if (action == Action.CLEAN) return ServerConfig.allowPublicClean();
                return ServerConfig.allowPublicEdit();
            }
            case ServerConfig.POLICY_PERMISSION -> {
                return false;
            }
            default -> {
                return owner != null && owner.equals(uuid);
            }
        }
    }

    /**
     * Pre-creation limits: policy, quota, and cooldown.
     *
     * @param area area of the wall to build (size of {@link me.kall.narutoloading.wall.WallShape#areaInvolved()})
     * @return language key for the denial reason; {@code null} if building is allowed
     */
    public static @Nullable String createDenial(@NotNull ServerPlayer player, int area) {
        if (ServerConfig.wallPolicy().equals(ServerConfig.POLICY_PERMISSION) && !isAdmin(player)) {
            return "narutoloading.message.wall.denied.permission";
        }

        UUID uuid = player.getUUID();

        int maxWalls = ServerConfig.maxWallsPerPlayer();
        long maxArea = ServerConfig.maxAreaPerPlayer();

        if (maxWalls > 0 || maxArea > 0) {
            Counts counts = counts(player.getServer(), uuid);

            if (maxWalls > 0 && counts.walls >= maxWalls) return "narutoloading.message.wall.denied.wallQuota";
            if (maxArea > 0 && counts.area + area > maxArea) return "narutoloading.message.wall.denied.areaQuota";
        }

        int cooldown = ServerConfig.createCooldownSeconds();
        if (cooldown > 0) {
            Long last = LAST_CREATE.get(uuid);
            long now = player.serverLevel().getGameTime();
            if (last != null && now - last < cooldown * 20L) return "narutoloading.message.wall.denied.cooldown";
        }

        return null;
    }

    public static void markCreated(@NotNull ServerPlayer player) {
        LAST_CREATE.put(player.getUUID(), player.serverLevel().getGameTime());
    }

    public static void forget(@NotNull UUID player) {
        LAST_CREATE.remove(player);
    }

    public static @NotNull Counts counts(@Nullable MinecraftServer server, @NotNull UUID uuid) {
        if (server == null) return new Counts(0, 0L);

        String owner = uuid.toString();
        int walls = 0;
        long area = 0L;

        for (ServerLevel level : server.getAllLevels()) {
            for (Wall wall : WallStorage.get(level).all()) {
                if (!owner.equals(wall.settings().owner())) continue;

                walls++;
                area += wall.shape().areaInvolved().size();
            }
        }

        return new Counts(walls, area);
    }

    public record Counts(int walls, long area) {}
}
