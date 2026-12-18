package me.kall.narutoloading.core.util.log;

public interface ILogger {
    default void info(String message) {
        System.out.println(format("INFO", message));
    }

    default void warn(String message) {
        System.err.println(format("WARN", message));
    }

    default void error(String message) {
        System.err.println(format("ERROR", message));
    }

    default void error(String message, Throwable throwable) {
        System.err.println(format("ERROR", message) + ": " + throwable.getMessage());
        throwable.printStackTrace(System.err);
    }

    default void debug(String message) {
        System.out.println(format("DEBUG", message));
    }

    default void audit(String message) {
        System.out.println(format("AUDIT", message));
    }

    private static String format(String level, String message) {
        String text = message.startsWith("[NarutoLoading") ? message : "[NarutoLoading] " + message;
        return "[" + level + "] " + text;
    }
}
