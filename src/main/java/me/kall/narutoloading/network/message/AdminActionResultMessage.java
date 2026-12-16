package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminActionResultMessage {
    private final boolean success;
    private final String message;

    public AdminActionResultMessage(boolean success, @NotNull String message) {
        this.success = success;
        this.message = message;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.success);
        buffer.writeUtf(this.message, 256);
    }

    public static @NotNull AdminActionResultMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminActionResultMessage(buffer.readBoolean(), buffer.readUtf(256));
    }

    public static void handle(AdminActionResultMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.adminActionResult(message.success, message.message));
        context.setPacketHandled(true);
    }
}
