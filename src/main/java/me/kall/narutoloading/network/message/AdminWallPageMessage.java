package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminWallPageMessage {
    private static final String WALLS_KEY = "Walls";

    private final int page;
    private final int size;
    private final int total;
    private final String query;
    private final String dimension;
    private final ListTag walls;

    public AdminWallPageMessage(int page, int size, int total, @NotNull String query, @NotNull String dimension, @NotNull ListTag walls) {
        this.page = page;
        this.size = size;
        this.total = total;
        this.query = query;
        this.dimension = dimension;
        this.walls = walls;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.page);
        buffer.writeVarInt(this.size);
        buffer.writeVarInt(this.total);
        buffer.writeUtf(this.query, 256);
        buffer.writeUtf(this.dimension, 128);

        CompoundTag tag = new CompoundTag();
        tag.put(WALLS_KEY, this.walls);
        buffer.writeNbt(tag);
    }

    public static @NotNull AdminWallPageMessage decode(@NotNull FriendlyByteBuf buffer) {
        int page = buffer.readVarInt();
        int size = buffer.readVarInt();
        int total = buffer.readVarInt();
        String query = buffer.readUtf(256);
        String dimension = buffer.readUtf(128);
        CompoundTag tag = buffer.readNbt();
        ListTag walls = tag == null ? new ListTag() : tag.getList(WALLS_KEY, Tag.TAG_COMPOUND);
        return new AdminWallPageMessage(page, size, total, query, dimension, walls);
    }

    public static void handle(AdminWallPageMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.adminWalls(message.page, message.size, message.total, message.query, message.dimension, message.walls));
        context.setPacketHandled(true);
    }
}
