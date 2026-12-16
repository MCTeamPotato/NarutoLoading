package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminConfigMessage {
    private final CompoundTag config;

    public AdminConfigMessage(@NotNull CompoundTag config) {
        this.config = config;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeNbt(this.config);
    }

    public static @NotNull AdminConfigMessage decode(@NotNull FriendlyByteBuf buffer) {
        CompoundTag tag = buffer.readNbt();
        return new AdminConfigMessage(tag == null ? new CompoundTag() : tag);
    }

    public static void handle(AdminConfigMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.adminConfig(message.config));
        context.setPacketHandled(true);
    }
}
