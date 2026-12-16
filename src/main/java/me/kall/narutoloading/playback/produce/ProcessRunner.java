package me.kall.narutoloading.playback.produce;

import me.kall.narutoloading.config.NarutoConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class ProcessRunner {
    private static final double NANOS_PER_SECOND = 1_000_000_000D;

    private final AtomicReference<ExecutorService> executor = new AtomicReference<>();
    private final AtomicReference<Process> process = new AtomicReference<>();
    private final AtomicReference<InputStream> input = new AtomicReference<>();
    private final AtomicReference<ScheduledExecutorService> watchdog = new AtomicReference<>();
    private final AtomicReference<Consumer<Throwable>> onFailure = new AtomicReference<>();

    private final AtomicBoolean failed = new AtomicBoolean();

    private volatile long lastActivityNanos = System.nanoTime();

    public void touch() {
        this.lastActivityNanos = System.nanoTime();
    }

    public void start(String @NotNull [] command, @Nullable File errorLog, @NotNull InputHandler handler, @NotNull Consumer<Throwable> onFailure) {
        ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "NarutoProducer_" + System.nanoTime());
            thread.setDaemon(true);
            return thread;
        });

        this.executor.set(executor);
        this.onFailure.set(onFailure);
        this.failed.set(false);
        this.touch();

        executor.submit(() -> {
            try {
                ProcessBuilder builder = new ProcessBuilder(command);
                if (errorLog != null) builder.redirectError(ProcessBuilder.Redirect.appendTo(errorLog));

                Process process = builder.start();
                this.process.set(process);

                InputStream input = process.getInputStream();
                this.input.set(input);

                this.startWatchdog(process);

                handler.handle(input);
            } catch (IOException | InterruptedException exception) {
                this.fail(exception);
            }
        });
    }

    private void startWatchdog(@NotNull Process process) {
        int timeoutSec = NarutoConfig.decoderStallTimeoutSec();
        if (timeoutSec <= 0) return;

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "NarutoWatchdog_" + System.nanoTime());
            thread.setDaemon(true);
            return thread;
        });

        this.watchdog.set(scheduler);

        long timeoutNanos = (long) (Math.max(1, timeoutSec) * NANOS_PER_SECOND);
        long period = Math.max(250L, Math.min(5_000L, timeoutNanos / 4L / 1_000_000L));

        try {
            scheduler.scheduleWithFixedDelay(() -> {
                if (!process.isAlive()) return;
                if (System.nanoTime() - this.lastActivityNanos < timeoutNanos) return;

                process.destroyForcibly();
                this.fail(new IOException("FFmpeg produced no output for " + timeoutSec + "s"));
            }, period, period, TimeUnit.MILLISECONDS);
        } catch (RuntimeException ignored) {
        }
    }

    private void fail(@NotNull Throwable throwable) {
        if (!this.failed.compareAndSet(false, true)) return;

        Consumer<Throwable> consumer = this.onFailure.getAndSet(null);
        if (consumer == null) return;

        try {
            consumer.accept(throwable);
        } catch (RuntimeException ignored) {
        }
    }

    public void stop() {
        ScheduledExecutorService scheduler = this.watchdog.getAndSet(null);
        if (scheduler != null) scheduler.shutdownNow();

        Process process = this.process.getAndSet(null);
        if (process != null && process.isAlive()) {
            process.destroy();

            try {
                if (!process.waitFor(500L, TimeUnit.MILLISECONDS)) process.destroyForcibly();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }

        ExecutorService executor = this.executor.getAndSet(null);
        if (executor != null) executor.shutdownNow();

        InputStream input = this.input.getAndSet(null);
        if (input != null) {
            try {
                input.close();
            } catch (IOException exception) {
                System.err.println("[NarutoLoading] Failed to close input stream: " + exception.getMessage());
            }
        }
    }

    public interface InputHandler {
        void handle(@NotNull InputStream input) throws IOException, InterruptedException;
    }
}
