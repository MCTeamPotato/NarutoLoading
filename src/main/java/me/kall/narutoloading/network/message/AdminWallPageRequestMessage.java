package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminWallPageRequestMessage {
    private static final int QUERY_LIMIT = 256;
    private static final int DIMENSION_LIMIT = 128;

    private final int page;
    private final int size;
    private final String query;
    private final String dimension;

    public AdminWallPageRequestMessage(int page, int size, @NotNull String query, @NotNull String dimension) {
        this.page = page;
        this.size = size;
        this.query = query;
        this.dimension = dimension;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.page);
        buffer.writeVarInt(this.size);
        buffer.writeUtf(this.query, QUERY_LIMIT);
        buffer.writeUtf(this.dimension, DIMENSION_LIMIT);
    }

    public static @NotNull AdminWallPageRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminWallPageRequestMessage(buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(QUERY_LIMIT), buffer.readUtf(DIMENSION_LIMIT));
    }

    public static void handle(AdminWallPageRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.adminWalls(context.getSender(), message.page, message.size, message.query, message.dimension));
        context.setPacketHandled(true);
    }
}
