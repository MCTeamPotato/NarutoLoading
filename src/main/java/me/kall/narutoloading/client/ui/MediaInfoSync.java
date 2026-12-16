package me.kall.narutoloading.client.ui;

import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.core.util.NarutoLog;
import me.kall.narutoloading.media.MediaInfoCache;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.MediaInfoRequestMessage;
import me.kall.narutoloading.network.message.MediaInfoUploadMessage;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges local thumbnails and the server's media info cache. Both directions are best-effort: a
 * failure only costs a preview image, never playback.
 */
final class MediaInfoSync {
    private static final int UPLOAD_LIMIT = 32 * 1024;

    private static final Set<String> UPLOADED = ConcurrentHashMap.newKeySet();

    private MediaInfoSync() {}

    static boolean request(@NotNull String sha256) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) return false;
        if (!NarutoNetwork.CHANNEL.isRemotePresent(minecraft.getConnection().getConnection())) return false;
        if (!MediaInfoCache.requestOnce(sha256)) return false;

        NarutoNetwork.CHANNEL.sendToServer(new MediaInfoRequestMessage(sha256));
        return true;
    }

    static void upload(@NotNull MediaRepository.Media media, @NotNull Path thumbnail) {
        VideoArgs video = media.video();
        if (video == null) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) return;
        if (!NarutoNetwork.CHANNEL.isRemotePresent(minecraft.getConnection().getConnection())) return;

        NarutoContext.get().fingerprints().of(Path.of(video.absPath())).thenAccept(fingerprint -> {
            String sha256 = fingerprint.sha256();
            if (!UPLOADED.add(sha256)) return;

            byte[] png = read(thumbnail);
            if (png == null || png.length == 0 || png.length > UPLOAD_LIMIT) {
                UPLOADED.remove(sha256);
                return;
            }

            NarutoNetwork.CHANNEL.sendToServer(new MediaInfoUploadMessage(sha256, media.name(), video.width(), video.height(), png));
        });
    }

    static void reset() {
        UPLOADED.clear();
        MediaInfoCache.clearRequests();
    }

    private static byte @Nullable [] read(@NotNull Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException exception) {
            NarutoLog.error("Could not read a thumbnail {}: {}", path.getFileName(), exception.getMessage());
            return null;
        }
    }
}
