package me.kall.narutoloading.core.util.log;

import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicReference;

public final class NarutoLog {
    private static final AtomicReference<ILogger> LOGGER = new AtomicReference<>(new ILogger() {});

    private NarutoLog() {}

    public static void setLogger(@NotNull ILogger logger) {
        NarutoLog.LOGGER.set(logger);
    }

    public static void info(String message) {
        LOGGER.get().info(message);
    }

    public static void warn(String message) {
        LOGGER.get().warn(message);
    }

    public static void error(String message) {
        LOGGER.get().error(message);
    }

    public static void error(String message, Throwable throwable) {
        LOGGER.get().error(message, throwable);
    }

    public static void debug(String message) {
        LOGGER.get().debug(message);
    }

    public static void audit(String message) {
        LOGGER.get().audit(message);
    }
}
