package me.kall.narutoloading.network;

import me.kall.narutoloading.NarutoLoading;
import me.kall.narutoloading.network.message.AdminAuditMessage;
import me.kall.narutoloading.network.message.AdminAuditRequestMessage;
import me.kall.narutoloading.network.message.AdminConfigMessage;
import me.kall.narutoloading.network.message.AdminConfigRequestMessage;
import me.kall.narutoloading.network.message.AdminConfigResultMessage;
import me.kall.narutoloading.network.message.AdminConfigUpdateMessage;
import me.kall.narutoloading.network.message.AdminActionResultMessage;
import me.kall.narutoloading.network.message.AdminWallActionMessage;
import me.kall.narutoloading.network.message.AdminWallPageMessage;
import me.kall.narutoloading.network.message.AdminWallPageRequestMessage;
import me.kall.narutoloading.network.message.AdminOpenMessage;
import me.kall.narutoloading.network.message.MediaInfoMessage;
import me.kall.narutoloading.network.message.MediaInfoRequestMessage;
import me.kall.narutoloading.network.message.MediaInfoUploadMessage;
import me.kall.narutoloading.network.message.OpenWallConfigMessage;
import me.kall.narutoloading.network.message.WallCleanRequestMessage;
import me.kall.narutoloading.network.message.WallPutMessage;
import me.kall.narutoloading.network.message.WallRemoveMessage;
import me.kall.narutoloading.network.message.WallRemoveRequestMessage;
import me.kall.narutoloading.network.message.WallSyncMessage;
import me.kall.narutoloading.network.message.WallUpdateMessage;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class NarutoNetwork {
    public static final String PROTOCOL_VERSION = "7";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(NarutoLoading.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION),
            NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION)
    );

    private static int messageId;

    private NarutoNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(messageId++, WallSyncMessage.class, WallSyncMessage::encode, WallSyncMessage::decode, WallSyncMessage::handle);
        CHANNEL.registerMessage(messageId++, WallPutMessage.class, WallPutMessage::encode, WallPutMessage::decode, WallPutMessage::handle);
        CHANNEL.registerMessage(messageId++, WallRemoveMessage.class, WallRemoveMessage::encode, WallRemoveMessage::decode, WallRemoveMessage::handle);
        CHANNEL.registerMessage(messageId++, OpenWallConfigMessage.class, OpenWallConfigMessage::encode, OpenWallConfigMessage::decode, OpenWallConfigMessage::handle);

        CHANNEL.registerMessage(messageId++, WallUpdateMessage.class, WallUpdateMessage::encode, WallUpdateMessage::decode, WallUpdateMessage::handle);
        CHANNEL.registerMessage(messageId++, WallRemoveRequestMessage.class, WallRemoveRequestMessage::encode, WallRemoveRequestMessage::decode, WallRemoveRequestMessage::handle);
        CHANNEL.registerMessage(messageId++, WallCleanRequestMessage.class, WallCleanRequestMessage::encode, WallCleanRequestMessage::decode, WallCleanRequestMessage::handle);

        CHANNEL.registerMessage(messageId++, AdminOpenMessage.class, AdminOpenMessage::encode, AdminOpenMessage::decode, AdminOpenMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminConfigRequestMessage.class, AdminConfigRequestMessage::encode, AdminConfigRequestMessage::decode, AdminConfigRequestMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminConfigMessage.class, AdminConfigMessage::encode, AdminConfigMessage::decode, AdminConfigMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminAuditRequestMessage.class, AdminAuditRequestMessage::encode, AdminAuditRequestMessage::decode, AdminAuditRequestMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminAuditMessage.class, AdminAuditMessage::encode, AdminAuditMessage::decode, AdminAuditMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminConfigUpdateMessage.class, AdminConfigUpdateMessage::encode, AdminConfigUpdateMessage::decode, AdminConfigUpdateMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminConfigResultMessage.class, AdminConfigResultMessage::encode, AdminConfigResultMessage::decode, AdminConfigResultMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminWallPageRequestMessage.class, AdminWallPageRequestMessage::encode, AdminWallPageRequestMessage::decode, AdminWallPageRequestMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminWallPageMessage.class, AdminWallPageMessage::encode, AdminWallPageMessage::decode, AdminWallPageMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminWallActionMessage.class, AdminWallActionMessage::encode, AdminWallActionMessage::decode, AdminWallActionMessage::handle);
        CHANNEL.registerMessage(messageId++, AdminActionResultMessage.class, AdminActionResultMessage::encode, AdminActionResultMessage::decode, AdminActionResultMessage::handle);

        CHANNEL.registerMessage(messageId++, MediaInfoRequestMessage.class, MediaInfoRequestMessage::encode, MediaInfoRequestMessage::decode, MediaInfoRequestMessage::handle);
        CHANNEL.registerMessage(messageId++, MediaInfoUploadMessage.class, MediaInfoUploadMessage::encode, MediaInfoUploadMessage::decode, MediaInfoUploadMessage::handle);
        CHANNEL.registerMessage(messageId++, MediaInfoMessage.class, MediaInfoMessage::encode, MediaInfoMessage::decode, MediaInfoMessage::handle);
    }
}
