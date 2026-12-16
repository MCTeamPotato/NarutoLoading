package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminOpenMessage {
    private final boolean writeAllowed;

    public AdminOpenMessage(boolean writeAllowed) {
        this.writeAllowed = writeAllowed;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.writeAllowed);
    }

    public static @NotNull AdminOpenMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminOpenMessage(buffer.readBoolean());
    }

    public static void handle(AdminOpenMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.openAdmin(message.writeAllowed));
        context.setPacketHandled(true);
    }
}
