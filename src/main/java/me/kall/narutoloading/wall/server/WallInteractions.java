package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.OpenWallConfigMessage;
import me.kall.narutoloading.network.message.WallPolicyMessage;
import me.kall.narutoloading.network.message.WallSyncMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

public final class WallInteractions {
    private WallInteractions() {}

    /**
     * Sneak-right-click a wall: with an empty hand opens the config screen; holding the builder item selects corners.
     *
     * @return {@code true} if the interaction was consumed and the caller should cancel the event
     */
    public static boolean interact(@NotNull ServerPlayer player, @NotNull BlockPos pos, @NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            Wall wall = WallStorage.get(player.serverLevel()).get(pos.asLong());
            if (wall == null) return false;

            NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenWallConfigMessage());
            return true;
        }

        if (!WallRules.isBuilderItem(stack)) return false;

        WallBuilder.select(player, pos, "");
        return true;
    }

    public static void sync(@NotNull ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ListTag list = new ListTag();

        for (Wall wall : WallStorage.get(level).all()) list.add(wall.toTag());

        sendPolicy(player);
        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WallSyncMessage(list));
    }

    public static void sendPolicy(@NotNull ServerPlayer player) {
        NarutoNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new WallPolicyMessage(ServerConfig.wallPolicy(), ServerConfig.allowPublicEdit(), ServerConfig.allowPublicClean(), WallPolicy.isAdmin(player))
        );
    }

    /**
     * Pushes the new governance policy to online players after config reload.
     */
    public static void broadcastPolicy(@NotNull MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sendPolicy(player);
    }
}
