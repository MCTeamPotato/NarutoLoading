package me.kall.narutoloading.core;

import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.core.tool.ToolRegistry;
import me.kall.narutoloading.core.util.Workers;
import me.kall.narutoloading.media.download.DownloadService;
import me.kall.narutoloading.media.LibraryStore;
import me.kall.narutoloading.media.MediaFingerprints;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.media.MediaThumbnails;
import me.kall.narutoloading.media.probe.ProbeService;
import me.kall.narutoloading.playback.ClientUiTV;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

public final class NarutoContext {
    private static final NarutoContext INSTANCE = new NarutoContext();

    private final Workers workers;
    private final ToolRegistry tools;
    private final ProbeService probe;
    private final LibraryStore library;
    private final MediaRepository media;
    private final MediaFingerprints fingerprints;
    private final MediaThumbnails thumbnails;
    private final DownloadService downloads;
    private final ClientUiTV.Buffer clientUi;

    private NarutoContext() {
        this.workers = new Workers();
        this.tools = new ToolRegistry();
        this.probe = new ProbeService(this.tools.ffmpeg, this.workers.probe());
        this.library = new LibraryStore();
        this.media = new MediaRepository(NarutoConfig::sourcesDir, NarutoConfig::selectMode, NarutoConfig::fixedName, this.probe::readVideo, this.probe::readAudio, this.workers.download(), this.library);
        this.fingerprints = new MediaFingerprints(this.workers.fingerprint());
        this.thumbnails = new MediaThumbnails(this.fingerprints, this.workers.thumbnail(), this.tools.ffmpeg.ffmpeg::get);
        this.downloads = new DownloadService(this.tools.ytDlp, this.workers.download());
        this.clientUi = new ClientUiTV.Buffer(this.media, this.tools.ffmpeg);
    }

    public static @NotNull NarutoContext get() {
        return INSTANCE;
    }

    public @NotNull Workers workers() {
        return this.workers;
    }

    public @NotNull ToolRegistry tools() {
        return this.tools;
    }

    public @NotNull ProbeService probe() {
        return this.probe;
    }

    public @NotNull MediaRepository media() {
        return this.media;
    }

    public @NotNull LibraryStore library() {
        return this.library;
    }

    public @NotNull MediaFingerprints fingerprints() {
        return this.fingerprints;
    }

    public @NotNull MediaThumbnails thumbnails() {
        return this.thumbnails;
    }

    public @NotNull DownloadService downloads() {
        return this.downloads;
    }

    public @NotNull ClientUiTV.Buffer clientUi() {
        return this.clientUi;
    }

    public void reloadFFmpeg() {
        this.tools.reloadFFmpeg();
        this.media.invalidate();
    }

    public void useFfmpegDirectory(@NotNull Path directory) {
        NarutoConfig.set(NarutoConfig.FFMPEG_DIR, directory.toString());
        NarutoConfig.save();
        this.reloadFFmpeg();
    }
}
