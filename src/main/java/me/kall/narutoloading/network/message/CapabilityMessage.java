package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class CapabilityMessage {
    private final int flags;

    public CapabilityMessage(int flags) {
        this.flags = flags;
    }

    public int flags() {
        return this.flags;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.flags);
    }

    public static @NotNull CapabilityMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new CapabilityMessage(buffer.readVarInt());
    }

    public static void handle(CapabilityMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.capabilities(context.getSender(), message.flags));
        context.setPacketHandled(true);
    }
}
