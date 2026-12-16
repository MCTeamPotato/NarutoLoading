package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ServerPacketHandler;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class WallUpdateMessage {
    private static final int MEDIA_LIMIT = 256;
    private static final int SHA256_LIMIT = 64;

    private final long[] corners;
    private final String media;
    private final float volume;
    private final boolean light;
    private final String mediaSha256;
    private final long mediaSize;

    public WallUpdateMessage(@NotNull Wall wall) {
        this.corners = wall.toLongArray();
        this.media = wall.settings().media();
        this.volume = wall.settings().volume();
        this.light = wall.settings().light();
        this.mediaSha256 = wall.settings().mediaSha256();
        this.mediaSize = wall.settings().mediaSize();
    }

    private WallUpdateMessage(long[] corners, String media, float volume, boolean light, String mediaSha256, long mediaSize) {
        this.corners = corners;
        this.media = media;
        this.volume = volume;
        this.light = light;
        this.mediaSha256 = mediaSha256;
        this.mediaSize = mediaSize;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeLongArray(this.corners);
        buffer.writeUtf(this.media, MEDIA_LIMIT);
        buffer.writeFloat(this.volume);
        buffer.writeBoolean(this.light);
        buffer.writeUtf(this.mediaSha256, SHA256_LIMIT);
        buffer.writeLong(this.mediaSize);
    }

    public static @NotNull WallUpdateMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new WallUpdateMessage(buffer.readLongArray(), buffer.readUtf(MEDIA_LIMIT), buffer.readFloat(), buffer.readBoolean(), buffer.readUtf(SHA256_LIMIT), buffer.readLong());
    }

    public static void handle(WallUpdateMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ServerPacketHandler.update(context.getSender(), message.corners, message.media, message.volume, message.light, message.mediaSha256, message.mediaSize));
        context.setPacketHandled(true);
    }
}
