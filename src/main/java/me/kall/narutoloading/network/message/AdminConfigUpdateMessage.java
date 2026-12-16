package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminConfigUpdateMessage {
    private static final int KEY_LIMIT = 64;
    private static final int VALUE_LIMIT = 8192;

    private final String key;
    private final String value;
    private final int expectedVersion;

    public AdminConfigUpdateMessage(@NotNull String key, @NotNull String value, int expectedVersion) {
        this.key = key;
        this.value = value;
        this.expectedVersion = expectedVersion;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeUtf(this.key, KEY_LIMIT);
        buffer.writeUtf(this.value, VALUE_LIMIT);
        buffer.writeVarInt(this.expectedVersion);
    }

    public static @NotNull AdminConfigUpdateMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminConfigUpdateMessage(buffer.readUtf(KEY_LIMIT), buffer.readUtf(VALUE_LIMIT), buffer.readVarInt());
    }

    public static void handle(AdminConfigUpdateMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.adminConfigUpdate(context.getSender(), message.key, message.value, message.expectedVersion));
        context.setPacketHandled(true);
    }
}
