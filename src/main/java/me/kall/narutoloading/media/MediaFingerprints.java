package me.kall.narutoloading.media;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

public final class MediaFingerprints {
    private final ExecutorService executor;
    private final Map<Path, Entry> cache = new ConcurrentHashMap<>();
    private final Map<Path, CompletableFuture<MediaFingerprint>> pending = new ConcurrentHashMap<>();

    public MediaFingerprints(@NotNull ExecutorService executor) {
        this.executor = executor;
    }

    public @Nullable MediaFingerprint cached(@NotNull Path path) {
        try {
            long modified = Files.getLastModifiedTime(path).toMillis();
            long size = Files.size(path);
            Entry entry = this.cache.get(path);

            if (entry != null && entry.modified() == modified && entry.size() == size) return entry.fingerprint();

            this.cache.remove(path);
        } catch (IOException exception) {
            this.cache.remove(path);
        }

        return null;
    }

    public @NotNull CompletableFuture<MediaFingerprint> of(@NotNull Path path) {
        MediaFingerprint cached = this.cached(path);
        if (cached != null) return CompletableFuture.completedFuture(cached);

        CompletableFuture<MediaFingerprint> existing = this.pending.get(path);
        if (existing != null) return existing;

        CompletableFuture<MediaFingerprint> future = CompletableFuture.supplyAsync(() -> compute(path), this.executor);
        this.pending.put(path, future);

        future.whenComplete((fingerprint, throwable) -> {
            this.pending.remove(path, future);
            if (fingerprint == null) return;

            try {
                this.cache.put(path, new Entry(Files.getLastModifiedTime(path).toMillis(), Files.size(path), fingerprint));
            } catch (IOException ignored) {
            }
        });

        return future;
    }

    private static @NotNull MediaFingerprint compute(@NotNull Path path) {
        try (InputStream input = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 20];
            int read;

            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);

            return new MediaFingerprint(HexFormat.of().formatHex(digest.digest()), Files.size(path));
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not fingerprint " + path, exception);
        }
    }

    private record Entry(long modified, long size, @NotNull MediaFingerprint fingerprint) {}
}
