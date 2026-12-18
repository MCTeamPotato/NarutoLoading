package me.kall.narutoloading.playback.early;

import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.agent.bootstrap.EarlyBridge;
import me.kall.narutoloading.core.NarutoContext;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class EarlySessionHandoff {
    private static final AtomicReference<PlaybackSession> ADOPTED = new AtomicReference<>();

    private static final AtomicReference<Method> DETACH_METHOD = new AtomicReference<>();
    private static final AtomicBoolean DETACH_CHECKED = new AtomicBoolean();

    private EarlySessionHandoff() {
    }

    public static @Nullable PlaybackSession current() {
        PlaybackSession session = adopt();

        if (session == null) return null;

        if (session.finished()) {
            ADOPTED.set(null);
            session.close();
            return null;
        }

        return session;
    }

    public static void stop() {
        PlaybackSession session = adopt();
        ADOPTED.set(null);

        if (session != null) session.close();
    }

    private static @Nullable PlaybackSession adopt() {
        PlaybackSession session = ADOPTED.get();

        if (session != null) return session;

        Object raw = System.getProperties().remove(EarlyBridge.SESSION_PROPERTY);
        if (raw == null) return null;

        String earlyMedia = System.getProperty(EarlyBridge.MEDIA_PROPERTY);
        if (earlyMedia != null) {
            System.clearProperty(EarlyBridge.MEDIA_PROPERTY);
            NarutoContext.get().media().adopt(earlyMedia);
        }

        try {
            Class<?> type = raw.getClass();
            Method position;
            try {
                position = type.getMethod("positionSec");
            } catch (NoSuchMethodException ignored) {
                // An older session without a position can still be presented; it just restarts at 0.
                position = null;
            }

            Method duration;
            try {
                duration = type.getMethod("durationSec");
            } catch (NoSuchMethodException ignored) {
                // Without a duration the client player cannot know when to prewarm; it starts on time.
                duration = null;
            }

            session = new Borrowed(raw, type.getMethod("present", boolean.class), type.getMethod("finished"), position, duration, type.getMethod("close"));
        } catch (Throwable throwable) {
            NarutoLog.error("[NarutoLoading] Unusable early video session: " + throwable.getMessage());
            return null;
        }

        ADOPTED.set(session);
        return session;
    }

    public static void detach() {
        Method detach = DETACH_METHOD.get();

        if (detach == null) {
            if (DETACH_CHECKED.get()) return;
            DETACH_CHECKED.set(true);

            try {
                Class<?> bridge = Class.forName("me.kall.narutoloading.agent.bootstrap.EarlyBridge", true, ClassLoader.getSystemClassLoader());
                detach = bridge.getMethod("detach");
                DETACH_METHOD.set(detach);
            } catch (Throwable throwable) {
                return;
            }
        }

        try {
            detach.invoke(null);
        } catch (Throwable ignored) {
            // The session was already detached or closed.
        }
    }

    private record Borrowed(Object session, Method presentMethod, Method finishedMethod, @Nullable Method positionMethod, @Nullable Method durationMethod, Method closeMethod) implements PlaybackSession {
        @Override
        public void present(boolean flipY) {
            try {
                this.presentMethod.invoke(this.session, flipY);
            } catch (Throwable throwable) {
                NarutoLog.error("[NarutoLoading] Failed to present the early video: " + throwable.getMessage());
            }
        }

        @Override
        public boolean finished() {
            try {
                return (boolean) this.finishedMethod.invoke(this.session);
            } catch (Throwable throwable) {
                NarutoLog.error("[NarutoLoading] Failed to check the early video: " + throwable.getMessage());
                return false;
            }
        }

        @Override
        public double positionSec() {
            Method method = this.positionMethod;
            if (method == null) return 0D;

            try {
                return ((Number) method.invoke(this.session)).doubleValue();
            } catch (Throwable throwable) {
                return 0D;
            }
        }

        @Override
        public double durationSec() {
            Method method = this.durationMethod;
            if (method == null) return Double.POSITIVE_INFINITY;

            try {
                return ((Number) method.invoke(this.session)).doubleValue();
            } catch (Throwable throwable) {
                return Double.POSITIVE_INFINITY;
            }
        }

        @Override
        public void close() {
            try {
                this.closeMethod.invoke(this.session);
            } catch (Throwable throwable) {
                NarutoLog.error("[NarutoLoading] Failed to close the early video: " + throwable.getMessage());
            }
        }
    }
}
