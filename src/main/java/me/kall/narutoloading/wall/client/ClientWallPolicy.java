package me.kall.narutoloading.wall.client;

import me.kall.narutoloading.network.message.WallPolicyMessage;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 客户端侧的治理策略快照，只用来决定 UI 是否置灰；一切写操作仍由服务端判定。
 */
public final class ClientWallPolicy {
    private static volatile String policy = "owner";
    private static volatile boolean allowPublicEdit = true;
    private static volatile boolean allowPublicClean = true;
    private static volatile boolean admin;

    private ClientWallPolicy() {}

    public static void apply(@NotNull WallPolicyMessage message) {
        policy = message.policy();
        allowPublicEdit = message.allowPublicEdit();
        allowPublicClean = message.allowPublicClean();
        admin = message.admin();
    }

    public static void reset() {
        policy = "owner";
        allowPublicEdit = true;
        allowPublicClean = true;
        admin = false;
    }

    public static boolean canEdit(@NotNull Wall wall) {
        return allowed(wall, false);
    }

    public static boolean canClean(@NotNull Wall wall) {
        return allowed(wall, true);
    }

    public static boolean isAdmin() {
        return admin;
    }

    public static @Nullable String ownerName(@Nullable Wall wall) {
        if (wall == null) return null;

        return playerName(wall.settings().owner());
    }

    /**
     * Resolves a stored player UUID to the current display name, when that player is known.
     *
     * @param uuid the stored UUID string
     * @return the player name, or {@code null} when the player is offline or the id is invalid
     */
    public static @Nullable String playerName(@Nullable String uuid) {
        if (uuid == null) return null;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && uuid.equals(player.getUUID().toString())) return player.getGameProfile().getName();

        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return null;

        try {
            PlayerInfo info = connection.getPlayerInfo(UUID.fromString(uuid));
            return info == null ? null : info.getProfile().getName();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static boolean allowed(@NotNull Wall wall, boolean cleaning) {
        if (admin) return true;

        String owner = wall.settings().owner();
        String self = self();

        switch (policy) {
            case "open" -> {
                return cleaning ? allowPublicClean : allowPublicEdit;
            }
            case "permission" -> {
                return false;
            }
            default -> {
                return owner != null && owner.equals(self);
            }
        }
    }

    private static @Nullable String self() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : player.getUUID().toString();
    }
}
