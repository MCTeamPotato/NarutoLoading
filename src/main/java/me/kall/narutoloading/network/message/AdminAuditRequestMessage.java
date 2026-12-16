package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminAuditRequestMessage {
    public void encode(@NotNull FriendlyByteBuf buffer) {}

    public static @NotNull AdminAuditRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminAuditRequestMessage();
    }

    public static void handle(AdminAuditRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.adminAudit(context.getSender()));
        context.setPacketHandled(true);
    }
}
