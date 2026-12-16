package me.kall.narutoloading.media;

import me.kall.narutoloading.core.util.Executable;
import me.kall.narutoloading.core.util.GamePaths;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;

public final class MediaThumbnails {
    private final MediaFingerprints fingerprints;
    private final ExecutorService executor;
    private final Supplier<String> ffmpeg;

    private final Map<Path, CompletableFuture<@Nullable Path>> pending = new ConcurrentHashMap<>();

    public MediaThumbnails(@NotNull MediaFingerprints fingerprints, @NotNull ExecutorService executor, @NotNull Supplier<String> ffmpeg) {
        this.fingerprints = fingerprints;
        this.executor = executor;
        this.ffmpeg = ffmpeg;
    }

    public @Nullable Path cached(@NotNull MediaRepository.Media media) {
        if (media.video() == null) return null;

        Path video = Path.of(media.video().absPath());
        MediaFingerprint fingerprint = this.fingerprints.cached(video);
        if (fingerprint == null) return null;

        Path path = archive(fingerprint);

        try {
            return Files.isRegularFile(path) ? path : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public @NotNull CompletableFuture<@Nullable Path> of(@NotNull MediaRepository.Media media) {
        if (media.video() == null) return CompletableFuture.completedFuture(null);

        Path video = Path.of(media.video().absPath());
        Path existing = this.cached(media);
        if (existing != null) return CompletableFuture.completedFuture(existing);

        CompletableFuture<@Nullable Path> current = this.pending.get(video);
        if (current != null) return current;

        double duration = media.video().duration();
        CompletableFuture<@Nullable Path> future = this.fingerprints.of(video).thenApplyAsync(fingerprint -> this.generate(video, fingerprint, duration), this.executor);
        this.pending.put(video, future);

        future.whenComplete((path, throwable) -> this.pending.remove(video, future));
        return future;
    }

    private @Nullable Path generate(@NotNull Path video, @NotNull MediaFingerprint fingerprint, double duration) {
        String executable = this.ffmpeg.get();
        if (executable == null) return null;

        Path output = archive(fingerprint);

        try {
            Files.createDirectories(output.getParent());
            if (Files.isRegularFile(output) && Files.size(output) > 0L) return output;
        } catch (IOException exception) {
            return null;
        }

        String seek = String.valueOf(Math.max(0D, duration * 0.1D));
        String result = Executable.runCommand(null, 30_000L,
                executable,
                "-ss", seek,
                "-i", video.toAbsolutePath().toString(),
                "-frames:v", "1",
                "-vf", "scale=320:-2",
                "-loglevel", "error",
                "-y", output.toAbsolutePath().toString());

        if (result == null) return null;

        try {
            return Files.isRegularFile(output) && Files.size(output) > 0L ? output : null;
        } catch (IOException exception) {
            return null;
        }
    }

    private static @NotNull Path archive(@NotNull MediaFingerprint fingerprint) {
        return GamePaths.gameDir().resolve("config/narutoloading/thumbnails").resolve(fingerprint.sha256() + ".png");
    }
}
