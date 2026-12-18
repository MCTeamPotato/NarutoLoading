package me.kall.narutoloading.core.util;

import me.kall.narutoloading.core.util.log.NarutoLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public final class Executable {
    private Executable() {}

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, @Nullable List<String> command) {
        return runCommand(outputLineConsumer, command, 0L);
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, @Nullable List<String> command, long timeoutMillis) {
        if (command == null || command.isEmpty()) return null;

        Process process;

        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException exception) {
            NarutoLog.error("Exception starting command " + Arrays.toString(command.toArray()) + " : " + exception.getMessage(), exception);
            return null;
        }

        ProcessGuard.register(process);
        Thread watchdog = watch(process, timeoutMillis);

        try {
            StringBuilder output = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (outputLineConsumer != null) outputLineConsumer.accept(line);
                    output.append(line.trim()).append("\n");
                }
            } catch (IOException exception) {
                NarutoLog.error("Exception consuming input stream of command " + Arrays.toString(command.toArray()) + " : " + exception.getMessage(), exception);
                return null;
            }

            try {
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    NarutoLog.error("Command " + Arrays.toString(command.toArray()) + " exited with code " + exitCode + ". Read log for details.");
                    return null;
                }
            } catch (InterruptedException exception) {
                NarutoLog.error("The execution thread of command " + Arrays.toString(command.toArray()) + " is interrupted: " + exception.getMessage(), exception);
                Thread.currentThread().interrupt();
                return null;
            }

            return output.toString().trim();
        } finally {
            if (watchdog != null) watchdog.interrupt();
            ProcessGuard.unregister(process);
        }
    }

    public static @Nullable String runCommand(String @NotNull ... command) {
        return runCommand(null, command);
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, String @NotNull ... command) {
        if (command.length == 0) return null;
        return runCommand(outputLineConsumer, List.of(command));
    }

    private static @Nullable Thread watch(Process process, long timeoutMillis) {
        if (timeoutMillis <= 0L) return null;

        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(timeoutMillis);
            } catch (InterruptedException ignored) {
                return;
            }

            if (!process.isAlive()) return;

            NarutoLog.warn("Command timed out after " + timeoutMillis + " ms: " + process.info().command().orElse("?"));
            process.destroyForcibly();
        }, "NarutoLoading-CommandTimeout");

        thread.setDaemon(true);
        thread.start();

        return thread;
    }
}
