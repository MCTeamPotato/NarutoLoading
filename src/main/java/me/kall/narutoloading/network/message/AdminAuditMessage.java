package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminAuditMessage {
    private final ListTag entries;

    public AdminAuditMessage(@NotNull ListTag entries) {
        this.entries = entries;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        CompoundTag tag = new CompoundTag();
        tag.put("Entries", this.entries);
        buffer.writeNbt(tag);
    }

    public static @NotNull AdminAuditMessage decode(@NotNull FriendlyByteBuf buffer) {
        CompoundTag tag = buffer.readNbt();
        return new AdminAuditMessage(tag == null ? new ListTag() : tag.getList("Entries", Tag.TAG_COMPOUND));
    }

    public static void handle(AdminAuditMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.adminAudit(message.entries));
        context.setPacketHandled(true);
    }
}
