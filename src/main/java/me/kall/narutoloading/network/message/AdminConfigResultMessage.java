package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminConfigResultMessage {
    private static final int MESSAGE_LIMIT = 256;

    private final boolean success;
    private final String message;

    public AdminConfigResultMessage(boolean success, @NotNull String message) {
        this.success = success;
        this.message = message;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.success);
        buffer.writeUtf(this.message, MESSAGE_LIMIT);
    }

    public static @NotNull AdminConfigResultMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminConfigResultMessage(buffer.readBoolean(), buffer.readUtf(MESSAGE_LIMIT));
    }

    public static void handle(AdminConfigResultMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.adminConfigResult(message.success, message.message));
        context.setPacketHandled(true);
    }
}
