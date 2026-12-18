package me.kall.narutoloading.core.util.log;

import org.jetbrains.annotations.NotNull;

public final class NarutoLog {
    private static volatile ILogger logger = new ILogger() {};

    private NarutoLog() {}

    public static void setLogger(@NotNull ILogger logger) {
        NarutoLog.logger = logger;
    }

    public static void info(String message) {
        logger.info(message);
    }

    public static void warn(String message) {
        logger.warn(message);
    }

    public static void error(String message) {
        logger.error(message);
    }

    public static void error(String message, Throwable throwable) {
        logger.error(message, throwable);
    }

    public static void debug(String message) {
        logger.debug(message);
    }

    /**
     * 记录墙的治理操作（创建、改片、删除、清空）。始终写入，不受调试开关影响。
     */
    public static void audit(String message) {
        logger.audit(message);
    }
}
