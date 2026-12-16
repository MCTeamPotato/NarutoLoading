package me.kall.narutoloading.core.util;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class Executable {
    public static final long DEFAULT_TIMEOUT_MILLIS = TimeUnit.MINUTES.toMillis(30L);
    private static final int MAX_OUTPUT_CHARS = 512 * 1024;

    private Executable() {}

    public static final class Task {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final AtomicReference<Process> process = new AtomicReference<>();

        public boolean cancel() {
            if (!this.cancelled.compareAndSet(false, true)) return false;

            Process running = this.process.get();
            if (running != null) kill(running);
            return true;
        }

        public boolean cancelled() {
            return this.cancelled.get();
        }

        private boolean attach(@NotNull Process running) {
            this.process.set(running);
            if (!this.cancelled.get()) return true;

            kill(running);
            return false;
        }

        private void detach(@NotNull Process running) {
            this.process.compareAndSet(running, null);
        }
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, @Nullable List<String> command) {
        return runCommand(outputLineConsumer, null, DEFAULT_TIMEOUT_MILLIS, command);
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, long timeoutMillis, String @NotNull ... command) {
        if (command.length == 0) return null;
        return runCommand(outputLineConsumer, null, timeoutMillis, List.of(command));
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, @Nullable Task task, long timeoutMillis, String @NotNull ... command) {
        if (command.length == 0) return null;
        return runCommand(outputLineConsumer, task, timeoutMillis, List.of(command));
    }

    public static @Nullable String runCommand(@Nullable Consumer<String> outputLineConsumer, @Nullable Task task, long timeoutMillis, @Nullable List<String> command) {
        if (command == null || command.isEmpty()) return null;
        if (task != null && task.cancelled()) return null;

        Process process;

        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException exception) {
            System.err.println("[NarutoLoading] Exception starting command " + Arrays.toString(command.toArray()) + " : " + exception.getMessage());
            exception.printStackTrace(System.err);
            return null;
        }

        if (task != null && !task.attach(process)) return null;

        AtomicBoolean timedOut = new AtomicBoolean();
        Thread watchdog = startWatchdog(process, timeoutMillis, timedOut);
        StringBuilder output = new StringBuilder();
        boolean truncated = false;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (outputLineConsumer != null) outputLineConsumer.accept(line);

                if (truncated) continue;

                if (output.length() + line.length() + 1 > MAX_OUTPUT_CHARS) {
                    truncated = true;
                    continue;
                }

                output.append(line.trim()).append('\n');
            }
        } catch (IOException exception) {
            System.err.println("[NarutoLoading] Exception consuming input stream of command " + Arrays.toString(command.toArray()) + " : " + exception.getMessage());
            exception.printStackTrace(System.err);
            return null;
        } finally {
            watchdog.interrupt();
            if (task != null) task.detach(process);
        }

        if (timedOut.get()) {
            System.err.println("[NarutoLoading] Command " + Arrays.toString(command.toArray()) + " timed out after " + timeoutMillis + " ms and was stopped.");
            return null;
        }

        if (task != null && task.cancelled()) {
            System.err.println("[NarutoLoading] Command " + Arrays.toString(command.toArray()) + " was cancelled.");
            return null;
        }

        try {
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                System.err.println("[NarutoLoading] Command " + Arrays.toString(command.toArray()) + " exited with code " + exitCode + ". Read log for details.");
                return null;
            }
        } catch (InterruptedException exception) {
            System.err.println("[NarutoLoading] The execution thread of command " + Arrays.toString(command.toArray()) + " is interrupted: " + exception.getMessage());
            exception.printStackTrace(System.err);
            Thread.currentThread().interrupt();
            return null;
        }

        return output.toString().trim();
    }

    public static @Nullable String runCommand(String @NotNull ... command) {
        return runCommand(null, DEFAULT_TIMEOUT_MILLIS, command);
    }

    private static @NotNull Thread startWatchdog(@NotNull Process process, long timeoutMillis, @NotNull AtomicBoolean timedOut) {
        Thread watchdog = new Thread(() -> {
            try {
                if (!process.waitFor(Math.max(1L, timeoutMillis), TimeUnit.MILLISECONDS)) {
                    timedOut.set(true);
                    kill(process);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }, "NarutoCommandWatchdog-" + System.nanoTime());

        watchdog.setDaemon(true);
        watchdog.start();
        return watchdog;
    }

    private static void kill(@NotNull Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }
}
