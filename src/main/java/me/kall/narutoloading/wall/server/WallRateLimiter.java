package me.kall.narutoloading.wall.server;

import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WallRateLimiter {
    private static final long WINDOW_MILLIS = 60_000L;
    private static final Map<UUID, Bucket> BUCKETS = new ConcurrentHashMap<>();

    private WallRateLimiter() {}

    public static boolean allow(@NotNull UUID player) {
        int limit = ServerConfig.maxUpdatesPerMinute();
        if (limit <= 0) return true;

        Bucket bucket = BUCKETS.computeIfAbsent(player, key -> new Bucket());
        synchronized (bucket) {
            long now = System.currentTimeMillis();
            if (now - bucket.windowStart >= WINDOW_MILLIS) {
                bucket.windowStart = now;
                bucket.count = 0;
            }

            if (bucket.count >= limit) return false;
            bucket.count++;
            return true;
        }
    }

    public static void forget(@NotNull UUID player) {
        BUCKETS.remove(player);
    }

    private static final class Bucket {
        private long windowStart;
        private int count;
    }
}
