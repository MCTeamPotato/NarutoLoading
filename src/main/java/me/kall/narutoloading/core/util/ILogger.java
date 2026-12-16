package me.kall.narutoloading.core.util;

import java.util.Arrays;

public interface ILogger {
    ILogger SYSTEM = new ILogger() {};

    default void debug(String message, Object... arguments) { this.log("DEBUG", message, arguments); }

    default void info(String message, Object... arguments) { this.log("INFO", message, arguments); }

    default void warn(String message, Object... arguments) { this.log("WARN", message, arguments); }

    default void error(String message, Object... arguments) { this.log("ERROR", message, arguments); }

    default void error(String message, Throwable throwable) { this.print("ERROR", message, throwable, new Object[0]); }

    private void log(String level, String message, Object[] arguments) {
        Throwable throwable = null;

        if (arguments.length > 0 && arguments[arguments.length - 1] instanceof Throwable last) {
            throwable = last;
            arguments = Arrays.copyOf(arguments, arguments.length - 1);
        }

        this.print(level, message, throwable, arguments);
    }

    private void print(String level, String message, Throwable throwable, Object[] arguments) {
        System.err.println("[NarutoLoading] [" + level + "] " + format(message, arguments));

        if (throwable != null) throwable.printStackTrace(System.err);
    }

    private static String format(String message, Object[] arguments) {
        if (arguments.length == 0) return message;

        StringBuilder formatted = new StringBuilder(message.length() + 32);
        int argument = 0;
        int cursor = 0;

        while (argument < arguments.length) {
            int placeholder = message.indexOf("{}", cursor);
            if (placeholder < 0) break;

            formatted.append(message, cursor, placeholder).append(arguments[argument++]);
            cursor = placeholder + 2;
        }

        formatted.append(message, cursor, message.length());
        return formatted.toString();
    }
}
