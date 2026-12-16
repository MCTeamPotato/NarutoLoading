package me.kall.narutoloading.client.ui;

import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.media.MediaFingerprint;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.wall.Wall;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

final class WallFingerprintSync {
    private WallFingerprintSync() {}

    static @Nullable MediaRepository.Media resolve(@NotNull String mediaName) {
        MediaRepository repository = NarutoContext.get().media();
        return mediaName.isBlank() ? repository.current() : repository.find(mediaName);
    }

    static @Nullable MediaFingerprint cached(@Nullable MediaRepository.Media media) {
        if (media == null || media.video() == null) return null;
        return NarutoContext.get().fingerprints().cached(Path.of(media.video().absPath()));
    }

    static @NotNull CompletableFuture<MediaFingerprint> of(@NotNull MediaRepository.Media media) {
        return NarutoContext.get().fingerprints().of(Path.of(media.video().absPath()));
    }

    static void apply(@NotNull Wall wall, @NotNull MediaFingerprint fingerprint) {
        wall.settings().mediaSha256(fingerprint.sha256());
        wall.settings().mediaSize(fingerprint.size());
    }
}
