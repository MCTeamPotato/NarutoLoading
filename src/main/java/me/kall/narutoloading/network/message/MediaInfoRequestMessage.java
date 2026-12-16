package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class MediaInfoRequestMessage {
    private static final int SHA_LIMIT = 64;

    private final String sha256;

    public MediaInfoRequestMessage(@NotNull String sha256) {
        this.sha256 = sha256;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeUtf(this.sha256, SHA_LIMIT);
    }

    public static @NotNull MediaInfoRequestMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new MediaInfoRequestMessage(buffer.readUtf(SHA_LIMIT));
    }

    public static void handle(MediaInfoRequestMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.mediaInfoRequest(context.getSender(), message.sha256));
        context.setPacketHandled(true);
    }
}
