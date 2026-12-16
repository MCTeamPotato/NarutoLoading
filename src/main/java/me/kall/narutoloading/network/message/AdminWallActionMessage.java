package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class AdminWallActionMessage {
    private static final int ACTION_LIMIT = 32;
    private static final int TARGET_LIMIT = 32;
    private static final int DIMENSION_LIMIT = 128;

    private final String action;
    private final long[] corners;
    private final String dimension;
    private final String target;

    public AdminWallActionMessage(@NotNull String action, long @NotNull [] corners, @NotNull String dimension, @NotNull String target) {
        this.action = action;
        this.corners = corners;
        this.dimension = dimension;
        this.target = target;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeUtf(this.action, ACTION_LIMIT);
        buffer.writeLongArray(this.corners);
        buffer.writeUtf(this.dimension, DIMENSION_LIMIT);
        buffer.writeUtf(this.target, TARGET_LIMIT);
    }

    public static @NotNull AdminWallActionMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new AdminWallActionMessage(buffer.readUtf(ACTION_LIMIT), buffer.readLongArray(), buffer.readUtf(DIMENSION_LIMIT), buffer.readUtf(TARGET_LIMIT));
    }

    public static void handle(AdminWallActionMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.adminWallAction(context.getSender(), message.action, message.corners, message.dimension, message.target));
        context.setPacketHandled(true);
    }
}
