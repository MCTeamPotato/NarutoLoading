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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Client-side snapshot of the governance policy, used only to decide whether UI controls are greyed out; all write operations are still decided by the server.
 */
public final class ClientWallPolicy {
    private static final AtomicReference<String> POLICY = new AtomicReference<>("owner");
    private static final AtomicBoolean ALLOW_PUBLIC_EDIT = new AtomicBoolean(true);
    private static final AtomicBoolean ALLOW_PUBLIC_CLEAN = new AtomicBoolean(true);
    private static final AtomicBoolean ADMIN = new AtomicBoolean();

    private ClientWallPolicy() {}

    public static void apply(@NotNull WallPolicyMessage message) {
        POLICY.set(message.policy());
        ALLOW_PUBLIC_EDIT.set(message.allowPublicEdit());
        ALLOW_PUBLIC_CLEAN.set(message.allowPublicClean());
        ADMIN.set(message.admin());
    }

    public static void reset() {
        POLICY.set("owner");
        ALLOW_PUBLIC_EDIT.set(true);
        ALLOW_PUBLIC_CLEAN.set(true);
        ADMIN.set(false);
    }

    public static boolean canEdit(@NotNull Wall wall) {
        return allowed(wall, false);
    }

    public static boolean canClean(@NotNull Wall wall) {
        return allowed(wall, true);
    }

    public static boolean isAdmin() {
        return ADMIN.get();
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
        if (ADMIN.get()) return true;

        String owner = wall.settings().owner();
        String self = self();

        switch (POLICY.get()) {
            case "open" -> {
                return cleaning ? ALLOW_PUBLIC_CLEAN.get() : ALLOW_PUBLIC_EDIT.get();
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
