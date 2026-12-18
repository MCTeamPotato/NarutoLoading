package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class WallClaimRequestMessage {
    private final long[] corners;

    public WallClaimRequestMessage(@NotNull Wall wall) {
        this.corners = wall.toLongArray();
    }

    private WallClaimRequestMessage(long[] corners) {
        this.corners = corners;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeLongArray(this.corners);
    }

    public static @NotNull WallClaimRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new WallClaimRequestMessage(buffer.readLongArray());
    }

    public static void handle(WallClaimRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.claim(context.getSender(), message.corners));
        context.setPacketHandled(true);
    }
}
