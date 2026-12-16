package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminConfigRequestMessage {
    public void encode(@NotNull FriendlyByteBuf buffer) {}

    public static @NotNull AdminConfigRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminConfigRequestMessage();
    }

    public static void handle(AdminConfigRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.adminConfig(context.getSender()));
        context.setPacketHandled(true);
    }
}
