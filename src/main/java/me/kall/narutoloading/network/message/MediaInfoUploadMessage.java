package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class MediaInfoUploadMessage {
    private static final int SHA_LIMIT = 64;
    private static final int NAME_LIMIT = 128;
    private static final int PNG_LIMIT = 64 * 1024;

    private final String sha256;
    private final String name;
    private final int width;
    private final int height;
    private final byte[] png;

    public MediaInfoUploadMessage(@NotNull String sha256, @NotNull String name, int width, int height, byte @NotNull [] png) {
        this.sha256 = sha256;
        this.name = name;
        this.width = width;
        this.height = height;
        this.png = png;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeUtf(this.sha256, SHA_LIMIT);
        buffer.writeUtf(this.name, NAME_LIMIT);
        buffer.writeVarInt(this.width);
        buffer.writeVarInt(this.height);
        buffer.writeByteArray(this.png);
    }

    public static @NotNull MediaInfoUploadMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new MediaInfoUploadMessage(buffer.readUtf(SHA_LIMIT), buffer.readUtf(NAME_LIMIT), buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray(PNG_LIMIT));
    }

    public static void handle(MediaInfoUploadMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.mediaInfoUpload(context.getSender(), message.sha256, message.name, message.width, message.height, message.png));
        context.setPacketHandled(true);
    }
}
