package me.kall.narutoloading.network.message;

import me.kall.narutoloading.network.handler.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

/**
 * The server synchronizes the wall governance policy to the client for UI greying out only; real validation always happens on the server.
 */
public final class WallPolicyMessage {
    private final String policy;
    private final boolean allowPublicEdit;
    private final boolean allowPublicClean;
    private final boolean admin;

    public WallPolicyMessage(@NotNull String policy, boolean allowPublicEdit, boolean allowPublicClean, boolean admin) {
        this.policy = policy;
        this.allowPublicEdit = allowPublicEdit;
        this.allowPublicClean = allowPublicClean;
        this.admin = admin;
    }

    public String policy() {
        return this.policy;
    }

    public boolean allowPublicEdit() {
        return this.allowPublicEdit;
    }

    public boolean allowPublicClean() {
        return this.allowPublicClean;
    }

    public boolean admin() {
        return this.admin;
    }

    public void encode(@NotNull FriendlyByteBuf buffer) {
        buffer.writeUtf(this.policy, 32);
        buffer.writeBoolean(this.allowPublicEdit);
        buffer.writeBoolean(this.allowPublicClean);
        buffer.writeBoolean(this.admin);
    }

    public static @NotNull WallPolicyMessage decode(@NotNull FriendlyByteBuf buffer) {
        return new WallPolicyMessage(buffer.readUtf(32), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean());
    }

    public static void handle(WallPolicyMessage message, @NotNull Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> ClientPacketHandler.policy(message));
        context.setPacketHandled(true);
    }
}
