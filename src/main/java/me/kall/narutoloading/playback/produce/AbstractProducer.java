package me.kall.narutoloading.playback.produce;

import me.kall.narutoloading.core.util.log.NarutoLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public abstract class AbstractProducer {
    private static final File PRODUCER_ERROR_LOG = ErrorLog.initialize();
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    public final AtomicBoolean off = new AtomicBoolean(true);

    protected final AtomicBoolean ready = new AtomicBoolean();
    private final AtomicBoolean eager = new AtomicBoolean();
    private final Object waiter = new Object();

    private final ProcessRunner runner = new ProcessRunner();
    private final AtomicReference<Runnable> warmListener = new AtomicReference<>();

    private final int id = SEQUENCE.incrementAndGet();
    private String label = "Unknown";

    protected abstract @Nullable String[] setCommand(double seekTo);

    protected abstract void forInput(InputStream input) throws IOException, InterruptedException;

    protected abstract String role();

    public void label(@NotNull String label) {
        this.label = label;
    }

    protected @NotNull String threadName(@NotNull String role) {
        return "NarutoLoading-" + this.label + "-" + role + "#" + this.id;
    }

    public void setup(double seekTo) {
        String[] command = this.setCommand(seekTo);
        if (command == null || command[0] == null) return;

        this.off.set(false);
        this.onSetup(seekTo);

        this.runner.start(this.threadName(this.role()), command, PRODUCER_ERROR_LOG, this::forInput, throwable -> {
            if (this.off.get()) return;
            NarutoLog.error("[NarutoLoading] Exception during " + Arrays.toString(command) + " execution: " + throwable.getMessage());
        });
    }

    protected void onSetup(double seekTo) {}

    protected AbstractProducer withWarmListener(Runnable warmListener) {
        this.warmListener.set(warmListener);
        return this;
    }

    protected void notifyWarmListener() {
        Runnable warmListener = this.warmListener.get();
        if (warmListener != null) warmListener.run();
    }

    public void eager() {
        synchronized (this.waiter) {
            this.eager.set(true);
            this.waiter.notify();
        }
    }

    protected boolean awaitEager() {
        synchronized (this.waiter) {
            while (!this.eager.get() && !this.off.get()) {
                try {
                    this.waiter.wait();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return this.eager.get() && !this.off.get();
        }
    }

    public void shutdown() {
        this.off.set(true);

        synchronized (this.waiter) {
            this.eager.set(false);
            this.ready.set(false);
            this.waiter.notify();
        }

        this.runner.stop();
    }
}
