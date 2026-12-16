package me.kall.narutoloading.media;

import me.kall.narutoloading.core.util.GamePaths;
import me.kall.narutoloading.core.util.NarutoLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side cache of thumbnails that were reported by other players through the server. The PNG
 * itself is untrusted UI decoration, so it is only ever written into the local thumbnail folder and
 * shown in menus, never used for playback.
 */
public final class MediaInfoCache {
    private static final int MAX_ENTRIES = 512;

    private static final Map<String, Entry> INFO = new ConcurrentHashMap<>();
    private static final Set<String> REQUESTED = ConcurrentHashMap.newKeySet();

    private MediaInfoCache() {}

    public static @Nullable Path thumbnail(@NotNull String sha256) {
        if (sha256.length() != 64) return null;

        Path path = archive(sha256);

        try {
            return Files.isRegularFile(path) && Files.size(path) > 0L ? path : null;
        } catch (IOException exception) {
            return null;
        }
    }

    public static void accept(@NotNull String sha256, @NotNull String name, int width, int height, byte @NotNull [] png) {
        if (sha256.length() != 64 || png.length == 0) return;

        INFO.put(sha256, new Entry(name, width, height, System.currentTimeMillis()));
        trim();

        Path path = archive(sha256);
        if (Files.isRegularFile(path)) return;

        CompletableFutureWriter.write(path, png);
    }

    /**
     * @return true when this sha256 was requested for the first time in this session
     */
    public static boolean requestOnce(@NotNull String sha256) {
        if (sha256.length() != 64) return false;
        return REQUESTED.add(sha256);
    }

    public static void clearRequests() {
        REQUESTED.clear();
    }

    private static void trim() {
        if (INFO.size() <= MAX_ENTRIES) return;

        INFO.entrySet().stream()
                .sorted((left, right) -> Long.compare(left.getValue().receivedAt(), right.getValue().receivedAt()))
                .limit(INFO.size() - MAX_ENTRIES)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(INFO::remove);
    }

    public static @NotNull Path archive(@NotNull String sha256) {
        return GamePaths.gameDir().resolve("config/narutoloading/thumbnails").resolve(sha256 + ".png");
    }

    private record Entry(@NotNull String name, int width, int height, long receivedAt) {}

    private static final class CompletableFutureWriter {
        private static void write(@NotNull Path path, byte @NotNull [] png) {
            Thread thread = new Thread(() -> {
                try {
                    Files.createDirectories(path.getParent());
                    Path temporary = path.resolveSibling(path.getFileName() + ".tmp");

                    Files.write(temporary, png);
                    Files.move(temporary, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException exception) {
                    NarutoLog.error("Could not cache a shared thumbnail {}: {}", path.getFileName(), exception.getMessage());
                }
            }, "NarutoThumbnailWriter");

            thread.setDaemon(true);
            thread.start();
        }
    }
}
