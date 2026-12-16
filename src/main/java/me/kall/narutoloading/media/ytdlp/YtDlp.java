package me.kall.narutoloading.media.ytdlp;

import me.kall.narutoloading.core.util.Executable;
import me.kall.narutoloading.media.MediaNaming;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class YtDlp {
    private static final String MAX_DOWNLOAD_SIZE = "4G";

    public final AtomicReference<@Nullable String> ytdlp = new AtomicReference<>();

    public @Nullable String downloadVideo(String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        return this.downloadVideo(null, url, outputDirectory, name, progress);
    }

    public @Nullable String downloadVideo(@Nullable Executable.Task task, String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        return this.download(task, url, outputDirectory, name, "bestvideo", progress);
    }

    public @Nullable String downloadAudio(String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        return this.downloadAudio(null, url, outputDirectory, name, progress);
    }

    public @Nullable String downloadAudio(@Nullable Executable.Task task, String url, Path outputDirectory, String name, @Nullable Consumer<String> progress) {
        return this.download(task, url, outputDirectory, name + MediaNaming.AUDIO_SUFFIX, "bestaudio", progress);
    }

    private @Nullable String download(@Nullable Executable.Task task, String url, Path outputDirectory, String stem, String format, @Nullable Consumer<String> progress) {
        String ytdlp = this.ytdlp.get();
        if (ytdlp == null) return null;

        if (!MediaNaming.isHttpUrl(url)) {
            System.err.println("[NarutoLoading] Refusing to download a non-http(s) link: " + url);
            return null;
        }

        if (!MediaNaming.isSafeStem(stem)) {
            System.err.println("[NarutoLoading] Refusing to download into an unsafe file name: " + stem);
            return null;
        }

        Path outputRoot = outputDirectory.toAbsolutePath().normalize();
        Path outputTemplate = outputRoot.resolve(template(stem) + ".%(ext)s").normalize();
        if (!outputTemplate.startsWith(outputRoot)) {
            System.err.println("[NarutoLoading] Refusing to download outside the media folder: " + outputTemplate);
            return null;
        }

        Path record;
        try {
            Files.createDirectories(outputRoot);
            record = Files.createTempFile("narutoloading-ytdlp", ".txt");
        } catch (IOException exception) {
            System.err.println("[NarutoLoading] Exception preparing download. Url: " + url + ". Output Directory: " + outputRoot + ". Exception: " + exception.getMessage());
            return null;
        }

        try {
            String output = Executable.runCommand(progress, task, Executable.DEFAULT_TIMEOUT_MILLIS,
                    ytdlp,
                    "-o", outputTemplate.toString(),
                    "--format", format,
                    "--no-playlist",
                    "--progress",
                    "--no-simulate",
                    "--force-overwrites",
                    "--max-filesize", MAX_DOWNLOAD_SIZE,
                    "--print-to-file", "after_move:%(filepath)s", record.toString(),
                    url);

            if (output == null) return null;

            String recorded = lastNonEmptyLine(Files.readString(record));
            if (recorded == null) {
                System.err.println("[NarutoLoading] yt-dlp did not report an output filepath for url: " + url);
                return null;
            }

            Path recordedPath;
            try {
                recordedPath = Path.of(recorded).toAbsolutePath().normalize();
            } catch (InvalidPathException exception) {
                System.err.println("[NarutoLoading] yt-dlp reported an invalid output path for url: " + url + ". Path: " + recorded);
                return null;
            }

            if (!recordedPath.startsWith(outputRoot) || !Files.isRegularFile(recordedPath)) {
                System.err.println("[NarutoLoading] yt-dlp reported an output outside the media folder for url: " + url + ". Path: " + recordedPath);
                return null;
            }

            return recordedPath.toString();
        } catch (IOException exception) {
            System.err.println("[NarutoLoading] Exception reading download result for url: " + url + ". Exception: " + exception.getMessage());
            return null;
        } finally {
            deleteStale(record);
        }
    }

    private static @NotNull String template(@NotNull String stem) {
        return stem.replace("%", "%%");
    }

    private static @Nullable String lastNonEmptyLine(@NotNull String text) {
        String last = null;
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) last = trimmed;
        }

        return last;
    }

    private static void deleteStale(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            System.err.println("[NarutoLoading] Exception deleting stale " + path + ": " + exception.getMessage());
        }
    }
}
