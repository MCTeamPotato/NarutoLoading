package me.kall.narutoloading.media.ffmpeg.data;

import me.kall.narutoloading.core.util.log.NarutoLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

public record VideoArgs(String absPath, double fps, int width, int height, double duration, double startSec) {
    public VideoArgs(String absPath, double fps, int width, int height, double duration, double startSec) {
        this.absPath = absPath;
        this.fps = fps;
        this.width = width;
        this.height = height;
        this.duration = duration;
        this.startSec = startSec;

        NarutoLog.info("[NarutoLoading] VideoArgs created. Path: " + this.absPath + ". Fps: " + this.fps + ". Width: " + this.width + ". Height: " + this.height + ". Duration: " + this.duration + " seconds. Start Offset: " + this.startSec + " seconds.");
    }

    public int scaledWidth(int maxWidth, int maxHeight) {
        return this.scale(this.width, maxWidth, maxHeight);
    }

    public int scaledHeight(int maxWidth, int maxHeight) {
        return this.scale(this.height, maxWidth, maxHeight);
    }

    private int scale(int size, int maxWidth, int maxHeight) {
        double scale = Math.min(1D, Math.min((double) maxWidth / (double) this.width, (double) maxHeight / (double) this.height));
        return ((int) (size * scale)) & ~1;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof VideoArgs other)) return false;
        return Double.compare(this.fps, other.fps) == 0 && this.width == other.width && this.height == other.height && Double.compare(this.duration, other.duration) == 0 && Double.compare(this.startSec, other.startSec) == 0 && Objects.equals(this.absPath, other.absPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.absPath, this.fps, this.width, this.height, this.duration, this.startSec);
    }

    @Override
    public @NotNull String toString() {
        return "absPath:" + Base64.getEncoder().encodeToString(this.absPath.getBytes(StandardCharsets.UTF_8))
                + ",fps:" + this.fps
                + ",width:" + this.width
                + ",height:" + this.height
                + ",duration:" + this.duration
                + ",startSec:" + this.startSec;
    }

    public static @Nullable VideoArgs fromString(String videoArgsStr) {
        try {
            String[] args = videoArgsStr.split(",");
            return new VideoArgs(
                    new String(Base64.getDecoder().decode(args[0].split(":")[1]), StandardCharsets.UTF_8),
                    Double.parseDouble(args[1].split(":")[1]),
                    Integer.parseInt(args[2].split(":")[1]),
                    Integer.parseInt(args[3].split(":")[1]),
                    Double.parseDouble(args[4].split(":")[1]),
                    Double.parseDouble(args[5].split(":")[1])
            );
        } catch (Exception exception) {
            NarutoLog.error("[NarutoLoading] Exception parsing video args " + videoArgsStr + ": " + exception.getMessage());
            return null;
        }
    }
}
