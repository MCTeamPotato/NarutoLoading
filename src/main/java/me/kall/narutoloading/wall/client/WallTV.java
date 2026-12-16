package me.kall.narutoloading.wall.client;

import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.media.ffmpeg.data.AudioArgs;
import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import me.kall.narutoloading.playback.AbstractTV;
import me.kall.narutoloading.playback.produce.NarutoProducers;
import me.kall.narutoloading.playback.produce.audio.AudioProducer;
import me.kall.narutoloading.playback.produce.util.TimeLine;
import me.kall.narutoloading.playback.produce.video.AbstractFrameProducer;
import me.kall.narutoloading.playback.render.FrameRenderer;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.light.WallLights;
import me.kall.narutoloading.wall.client.render.WallBufferRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;

public abstract class WallTV<T> extends AbstractTV<T> {
    public enum State { DORMANT, ACTIVE }

    public enum VideoMode { FULL, DISTANT, PAUSED }

    private static final double AUDIO_FADE_SECONDS = 1.2D;

    public final Wall wall;

    protected final MediaRepository media;

    State state = State.DORMANT;
    long lastVisibleNanos;

    boolean restartOnActivate;
    boolean videoWanted;
    boolean audioWanted;
    VideoMode videoMode = VideoMode.PAUSED;

    private boolean budgetDenied;

    private float audioGain;
    private long lastAudioTickNanos;

    protected WallTV(@NotNull FrameRenderer<T> renderer, @NotNull Wall wall, @NotNull MediaRepository media) {
        super(renderer);
        this.wall = wall;
        this.media = media;
    }

    public boolean isActive() {
        return this.state == State.ACTIVE;
    }

    public float audioGain() {
        return this.audioGain;
    }

    public void setVideoWanted(boolean wanted) {
        this.videoWanted = wanted;

        if (!this.isActive()) {
            this.setVideoPaused(true);
            return;
        }

        if (wanted) {
            this.setVideoPaused(false);
            if (this.video.get() == null) this.attachVideo(this.positionSec());
            return;
        }

        this.setVideoPaused(true);
    }

    public void setVideoMode(VideoMode mode, int distantFps) {
        this.videoMode = mode;

        boolean paused = mode == VideoMode.PAUSED;
        this.setVideoPaused(paused);

        long interval = mode == VideoMode.DISTANT && distantFps > 0 ? 1_000_000_000L / distantFps : 0L;
        this.setVideoIntervalNanos(interval);
    }

    public void setAudioWanted(boolean wanted) {
        this.audioWanted = wanted;
    }

    public void resetAudioGain() {
        this.audioGain = 0F;
        this.lastAudioTickNanos = 0L;
    }

    public void tickAudio(float target) {
        long now = System.nanoTime();
        long last = this.lastAudioTickNanos;

        this.lastAudioTickNanos = now;

        if (last == 0L) {
            this.audioGain = 0F;
        } else {
            double delta = (double) (now - last) / 1_000_000_000D;
            double step = Math.min(1D, delta / AUDIO_FADE_SECONDS);
            this.audioGain += (target - this.audioGain) * (float) step;
        }

        if (target <= 0.001F && this.audioGain <= 0.001F) this.audioGain = 0F;

        AudioProducer audio = this.audio.get();

        if (audio == null && this.audioWanted && target > 0.001F && this.isRunning()) {
            this.setAudioEnabled(true);
            audio = this.audio.get();
            if (audio != null) audio.volume(0F);
        }

        if (audio != null) audio.volume(this.audioGain);

        if (!this.audioWanted && this.audioGain <= 0.001F && audio != null) this.setAudioEnabled(false);
    }

    private double positionSec() {
        TimeLine timeLine = this.timeLine.get();
        return timeLine == null ? 0D : timeLine.positionSec();
    }

    public boolean hasAudio() {
        if (!NarutoConfig.worldAudioEnabled()) return false;
        if (WallMediaStatus.of(this.wall).status() == MediaStatus.MISMATCH) return false;

        MediaRepository.Media media = this.wall.settings().media().isBlank() ? this.media.current() : this.media.find(this.wall.settings().media());
        return media != null && media.audio() != null;
    }

    public void updatePlaceholder() {
        if (this.video.get() != null) this.budgetDenied = false;

        if (this.budgetDenied) {
            String name = this.wall.settings().media();
            this.renderer.placeholder(I18n.get("narutoloading.media.status.budget"), name.isBlank() ? I18n.get("narutoloading.media.status.budget.desc") : name);
            return;
        }

        WallMediaStatus.Result result = WallMediaStatus.of(this.wall, () -> Minecraft.getInstance().execute(this::updatePlaceholder));
        MediaStatus status = result.status();

        if (status == MediaStatus.MISMATCH || status == MediaStatus.MISSING) {
            if (this.video.get() != null || this.audio.get() != null) {
                WallLights.release(this.wall);
                this.shutdown(true);
            }
        } else if (this.video.get() != null) {
            return;
        }

        if (status == MediaStatus.OK) {
            this.renderer.placeholder(I18n.get(MediaStatus.PROBING.labelKey()), result.mediaName().isBlank() ? I18n.get(MediaStatus.PROBING.descriptionKey()) : result.mediaName());
            return;
        }

        String description = I18n.get(status.descriptionKey());
        String subtitle = result.mediaName().isBlank() ? description : result.mediaName() + " · " + description;

        this.renderer.placeholder(I18n.get(status.labelKey()), subtitle);
    }

    @Override
    protected void onVideoUnavailable(boolean budgetDenied) {
        this.budgetDenied = budgetDenied;
        if (budgetDenied) this.updatePlaceholder();
    }

    @Override
    public boolean prerequisite() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.dimension().location().equals(this.wall.identity().dimension())) return true;

        if (this.isRunning()) this.shutdown(true);
        return false;
    }

    @Override
    public @Nullable VideoArgs newVideoArgs() {
        if (!this.videoWanted) return null;

        MediaStatus status = WallMediaStatus.of(this.wall).status();
        if (status != MediaStatus.OK && status != MediaStatus.PROBING) return null;

        MediaRepository.Media media = this.wall.settings().media().isBlank() ? this.media.current() : this.media.find(this.wall.settings().media());
        return media == null ? null : media.video();
    }

    @Override
    public @Nullable AudioArgs newAudioArgs() {
        if (!this.audioWanted || !NarutoConfig.worldAudioEnabled()) return null;
        if (WallMediaStatus.of(this.wall).status() == MediaStatus.MISMATCH) return null;

        MediaRepository.Media media = this.wall.settings().media().isBlank() ? this.media.current() : this.media.find(this.wall.settings().media());
        return media == null ? null : media.audio();
    }

    @Override
    public @Nullable AudioProducer createAudio(@Nullable AudioArgs audioArgs) {
        return NarutoProducers.buildAudio(NarutoContext.get().tools().ffmpeg.ffmpeg.get(), audioArgs);
    }

    public static final class Buffer extends WallTV<ByteBuffer> {
        public Buffer(@NotNull Wall wall, @NotNull MediaRepository media) {
            super(new WallBufferRenderer(wall), wall, media);
        }

        @Override
        public @NotNull AbstractFrameProducer<ByteBuffer> createVideo(@Nullable VideoArgs videoArgs) {
            return NarutoProducers.buildWorldBuffer(NarutoContext.get().tools().ffmpeg.ffmpeg.get(), videoArgs);
        }
    }
}
