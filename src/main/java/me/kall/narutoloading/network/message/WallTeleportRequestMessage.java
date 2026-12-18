package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class WallTeleportRequestMessage {
    private final long[] corners;

    public WallTeleportRequestMessage(@NotNull Wall wall) {
        this.corners = wall.toLongArray();
    }

    private WallTeleportRequestMessage(long[] corners) {
        this.corners = corners;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeLongArray(this.corners);
    }

    public static @NotNull WallTeleportRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new WallTeleportRequestMessage(buffer.readLongArray());
    }

    public static void handle(WallTeleportRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.teleport(context.getSender(), message.corners));
        context.setPacketHandled(true);
    }
}
