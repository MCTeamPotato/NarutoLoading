package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class OpenAdminWallScreenMessage {
    public void encode(@NotNull FriendlyByteBuf buffer) {}

    public static @NotNull OpenAdminWallScreenMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new OpenAdminWallScreenMessage();
    }

    public static void handle(OpenAdminWallScreenMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(ClientPacketHandler::openAdmin);
        context.setPacketHandled(true);
    }
}
