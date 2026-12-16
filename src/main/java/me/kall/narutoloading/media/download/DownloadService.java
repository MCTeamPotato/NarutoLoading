package me.kall.narutoloading.media.download;

import me.kall.narutoloading.core.util.Executable;
import me.kall.narutoloading.media.ytdlp.YtDlp;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class DownloadService {
    private final YtDlp ytDlp;
    private final ExecutorService download;
    private final DownloadState state = new DownloadState();
    private final AtomicReference<Executable.Task> active = new AtomicReference<>();

    public DownloadService(@NotNull YtDlp ytDlp, @NotNull ExecutorService download) {
        this.ytDlp = ytDlp;
        this.download = download;
    }

    public @NotNull DownloadState state() {
        return this.state;
    }

    public boolean cancel() {
        Executable.Task task = this.active.getAndSet(null);
        return task != null && task.cancel();
    }

    @Contract("_, _, _, _ -> new")
    public @NotNull CompletableFuture<@Nullable String> downloadVideo(String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        Executable.Task task = new Executable.Task();
        this.active.set(task);
        return CompletableFuture.supplyAsync(() -> this.run(task, () -> this.ytDlp.downloadVideo(task, url, outputDirectory, name, progress)), this.download);
    }

    @Contract("_, _, _, _ -> new")
    public @NotNull CompletableFuture<@Nullable String> downloadAudio(String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        Executable.Task task = new Executable.Task();
        this.active.set(task);
        return CompletableFuture.supplyAsync(() -> this.run(task, () -> this.ytDlp.downloadAudio(task, url, outputDirectory, name, progress)), this.download);
    }

    private @Nullable String run(@NotNull Executable.Task task, @NotNull DownloadCall call) {
        try {
            return call.call();
        } finally {
            this.active.compareAndSet(task, null);
        }
    }

    @FunctionalInterface
    private interface DownloadCall {
        @Nullable String call();
    }
}
