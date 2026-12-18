package me.kall.narutoloading.playback.produce;

import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.core.util.ProcessGuard;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class ProcessRunner {
    private final AtomicReference<ExecutorService> executor = new AtomicReference<>();
    private final AtomicReference<Process> process = new AtomicReference<>();
    private final AtomicReference<InputStream> input = new AtomicReference<>();

    public void start(@NotNull String threadName, String @NotNull [] command, @Nullable File errorLog, @NotNull InputHandler handler, @NotNull Consumer<Throwable> onFailure) {
        ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, threadName);
            thread.setDaemon(true);
            return thread;
        });

        ExecutorService previous = this.executor.getAndSet(executor);
        if (previous != null) previous.shutdownNow();

        executor.submit(() -> {
            try {
                ProcessBuilder builder = new ProcessBuilder(command);
                if (errorLog != null) builder.redirectError(ProcessBuilder.Redirect.appendTo(errorLog));

                Process process = builder.start();
                this.process.set(process);
                ProcessGuard.register(process);

                InputStream input = process.getInputStream();
                this.input.set(input);

                handler.handle(input);
            } catch (IOException | InterruptedException exception) {
                onFailure.accept(exception);
            } finally {
                Process process = this.process.getAndSet(null);
                if (process != null) {
                    ProcessGuard.unregister(process);
                    if (process.isAlive()) process.destroyForcibly();
                }
            }
        });
    }

    public void stop() {
        Process process = this.process.getAndSet(null);
        if (process != null) ProcessGuard.kill(process);

        ExecutorService executor = this.executor.getAndSet(null);
        if (executor != null) executor.shutdownNow();

        InputStream input = this.input.getAndSet(null);
        if (input != null) {
            try {
                input.close();
            } catch (IOException exception) {
                NarutoLog.error("[NarutoLoading] Failed to close input stream: " + exception.getMessage());
            }
        }
    }

    public interface InputHandler {
        void handle(@NotNull InputStream input) throws IOException, InterruptedException;
    }
}
