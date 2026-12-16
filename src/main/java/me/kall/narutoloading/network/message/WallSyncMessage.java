package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class WallSyncMessage {
    private static final String WALLS_KEY = "Walls";

    private final int syncId;
    private final int page;
    private final int pages;
    private final ListTag walls;

    public WallSyncMessage(int syncId, int page, int pages, @NotNull ListTag walls) {
        this.syncId = syncId;
        this.page = page;
        this.pages = pages;
        this.walls = walls;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.syncId);
        buffer.writeVarInt(this.page);
        buffer.writeVarInt(this.pages);

        CompoundTag tag = new CompoundTag();
        tag.put(WALLS_KEY, this.walls);
        buffer.writeNbt(tag);
    }

    public static @NotNull WallSyncMessage decode(@NotNull FriendlyByteBuf buffer) {
        int syncId = buffer.readVarInt();
        int page = buffer.readVarInt();
        int pages = buffer.readVarInt();

        CompoundTag tag = buffer.readNbt();
        ListTag walls = tag == null ? new ListTag() : tag.getList(WALLS_KEY, Tag.TAG_COMPOUND);
        return new WallSyncMessage(syncId, page, pages, walls);
    }

    public static void handle(WallSyncMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.sync(message.syncId, message.page, message.pages, message.walls));
        context.setPacketHandled(true);
    }
}
