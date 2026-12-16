package me.kall.narutoloading.core.util;

import org.jetbrains.annotations.NotNull;

public final class NarutoLog {
    private static final String LOGGER_CLASS = "me.kall.narutoloading.core.util.NarutoLogger";

    private static volatile ILogger logger = ILogger.SYSTEM;

    private NarutoLog() {}

    public static void initialize() {
        try {
            logger = (ILogger) Class.forName(LOGGER_CLASS).getDeclaredConstructor().newInstance();
        } catch (Throwable unavailable) {
            logger = ILogger.SYSTEM;
        }
    }

    public static void debug(@NotNull String message, Object @NotNull ... arguments) {
        logger.debug(message, arguments);
    }

    public static void info(@NotNull String message, Object @NotNull ... arguments) {
        logger.info(message, arguments);
    }

    public static void warn(@NotNull String message, Object @NotNull ... arguments) {
        logger.warn(message, arguments);
    }

    public static void error(@NotNull String message, Object @NotNull ... arguments) {
        logger.error(message, arguments);
    }

    public static void error(@NotNull String message, @NotNull Throwable throwable) {
        logger.error(message, throwable);
    }
}
