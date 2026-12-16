package me.kall.narutoloading.wall.client;

import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.media.MediaFingerprint;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import me.kall.narutoloading.wall.Wall;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

public final class WallMediaStatus {
    private WallMediaStatus() {}

    public static @NotNull Result of(@NotNull Wall wall) {
        return of(wall, null);
    }

    public static @NotNull Result of(@NotNull Wall wall, @Nullable Runnable onChanged) {
        MediaRepository repository = NarutoContext.get().media();
        String configured = wall.settings().media();
        MediaRepository.Media media = configured.isBlank() ? repository.current() : repository.find(configured);

        if (media == null) return new Result(MediaStatus.MISSING, null, configured);

        VideoArgs video = media.video();
        if (video == null) return new Result(MediaStatus.UNPLAYABLE, media, media.name());

        String expected = wall.settings().mediaSha256();
        if (expected.isBlank()) return new Result(MediaStatus.OK, media, media.name());

        Path path = Path.of(video.absPath());
        MediaFingerprint fingerprint = NarutoContext.get().fingerprints().cached(path);

        if (fingerprint == null) {
            if (onChanged != null) NarutoContext.get().fingerprints().of(path).whenComplete((value, throwable) -> {
                if (value != null) onChanged.run();
            });

            return new Result(MediaStatus.PROBING, media, media.name());
        }

        long expectedSize = wall.settings().mediaSize();
        boolean sizeMismatch = expectedSize > 0L && expectedSize != fingerprint.size();

        if (!expected.equalsIgnoreCase(fingerprint.sha256()) || sizeMismatch) return new Result(MediaStatus.MISMATCH, media, media.name());

        return new Result(MediaStatus.OK, media, media.name());
    }

    public record Result(@NotNull MediaStatus status, @Nullable MediaRepository.Media media, @NotNull String mediaName) {}
}
