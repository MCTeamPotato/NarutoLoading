package me.kall.narutoloading.playback;

import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.media.ffmpeg.data.AudioArgs;
import me.kall.narutoloading.media.ffmpeg.data.VideoArgs;
import me.kall.narutoloading.playback.render.FrameRenderer;
import me.kall.narutoloading.playback.produce.audio.AudioProducer;
import me.kall.narutoloading.playback.produce.util.TimeLine;
import me.kall.narutoloading.playback.produce.video.AbstractFrameProducer;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public abstract class AbstractTV<T> {
    private static final long VIDEO_WARM_TIMEOUT_NANOS = 3_000_000_000L;

    public final AtomicReference<@Nullable AbstractFrameProducer<T>> video = new AtomicReference<>();
    public final AtomicReference<@Nullable AudioProducer> audio = new AtomicReference<>();

    public final AtomicReference<@Nullable TimeLine> timeLine = new AtomicReference<>();

    public final AtomicReference<@Nullable CompletableFuture<@Nullable AbstractFrameProducer<T>>> nextVideoTask = new AtomicReference<>();
    public final AtomicReference<@Nullable CompletableFuture<@Nullable AudioProducer>> nextAudioTask = new AtomicReference<>();

    public final FrameRenderer<T> renderer;

    private final AtomicBoolean running = new AtomicBoolean();

    private final AtomicBoolean videoDelayed = new AtomicBoolean();

    private final AtomicLong setupNanos = new AtomicLong();

    public AbstractTV(FrameRenderer<T> renderer) {
        this.renderer = renderer;
    }

    public synchronized boolean isRunning() {
        return this.running.get();
    }

    public abstract boolean prerequisite();

    public abstract @Nullable VideoArgs newVideoArgs();
    public abstract @Nullable AudioArgs newAudioArgs();

    public abstract @Nullable AbstractFrameProducer<T> createVideo(@Nullable VideoArgs videoArgs);
    public abstract @Nullable AudioProducer createAudio(@Nullable AudioArgs audioArgs);

    protected abstract String label();

    protected float initialAudioVolume() {
        return NarutoConfig.volume();
    }

    protected @Nullable TimeLine newTimeLine(@Nullable VideoArgs videoArgs, @Nullable AudioArgs audioArgs, double seekTo) {
        if (videoArgs == null && audioArgs == null) return null;

        TimeLine timeLine = videoArgs != null ? TimeLine.video(videoArgs.duration(), videoArgs.fps()) : TimeLine.audio(audioArgs.duration());

        return timeLine.withPauseListener(this::pauseAudio).withResumeListener(this::resumeAudio).seekTo(seekTo);
    }

    private void pauseAudio() {
        AudioProducer audio = this.audio.get();
        if (audio != null) audio.shutdown();
    }

    private void resumeAudio(double at) {
        AudioProducer audio = this.audio.get();
        if (audio == null) return;

        audio.volume(this.initialAudioVolume());
        audio.setup(at);
    }

    private @Nullable AbstractFrameProducer<T> buildVideo(@Nullable VideoArgs videoArgs) {
        if (videoArgs == null) return null;
        AbstractFrameProducer<T> video = this.createVideo(videoArgs);
        if (video == null) return null;

        video.label(this.label());
        return video.withWarmListener(() -> this.startClock(video, null));
    }

    private @Nullable AbstractFrameProducer<T> prewarmVideo(@Nullable VideoArgs videoArgs) {
        AbstractFrameProducer<T> video = this.buildVideo(videoArgs);
        if (video != null) video.setup(0D);
        return video;
    }

    public void prewarm(@Nullable VideoArgs videoArgs) {
        if (videoArgs == null) return;
        if (this.nextVideoTask.get() != null) return;

        this.nextVideoTask.compareAndSet(null, CompletableFuture.supplyAsync(() -> this.prewarmVideo(videoArgs)));
    }

    protected @Nullable AudioProducer buildAudio(@Nullable AudioArgs audioArgs) {
        if (audioArgs == null) return null;
        AudioProducer audio = this.createAudio(audioArgs);
        if (audio == null) return null;

        audio.label(this.label());
        return audio.withWarmListener(() -> this.startClock(null, audio));
    }

    public synchronized void setAudioEnabled(boolean enabled) {
        if (!enabled) {
            AudioProducer audio = this.audio.getAndSet(null);
            if (audio != null) audio.shutdown();
            return;
        }

        if (this.audio.get() != null || !this.isRunning()) return;

        TimeLine timeLine = this.timeLine.get();
        if (timeLine == null || timeLine.paused()) return;

        AudioArgs audioArgs = this.newAudioArgs();
        if (audioArgs == null) return;

        AudioProducer audio = this.buildAudio(audioArgs);
        if (audio == null) return;

        this.audio.set(audio);
        audio.volume(this.initialAudioVolume());
        audio.setup(timeLine.positionSec());

        if (audio.off.get()) {
            this.audio.compareAndSet(audio, null);
            audio.shutdown();
        }
    }

    private void startClock(@Nullable AbstractFrameProducer<T> video, @Nullable AudioProducer audio) {
        if (video != null) {
            if (this.video.get() != video) return;
        } else {
            if (this.video.get() != null && !this.videoDelayed.get()) return;
            if (audio == null || this.audio.get() != audio) return;
        }

        TimeLine timeLine = this.timeLine.get();
        if (timeLine == null) return;

        timeLine.start();

        if (video != null) {
            AudioProducer current = this.audio.get();
            if (current != null) current.eager();
        }
    }

    public synchronized void setup(double seekTo) {
        if (!this.prerequisite()) return;

        this.videoDelayed.set(false);
        this.setupNanos.set(System.nanoTime());

        CompletableFuture<@Nullable AbstractFrameProducer<T>> nextVideoTask = this.nextVideoTask.getAndSet(null);
        AbstractFrameProducer<T> nextVideo = nextVideoTask != null ? nextVideoTask.join() : null;

        CompletableFuture<@Nullable AudioProducer> nextAudioTask = this.nextAudioTask.getAndSet(null);
        AudioProducer nextAudio = nextAudioTask != null ? nextAudioTask.join() : null;

        AbstractFrameProducer<T> video = this.video.get();
        AudioProducer audio = this.audio.get();

        VideoArgs videoArgs = video == null ? this.newVideoArgs() : video.args;
        AudioArgs audioArgs = audio == null ? this.newAudioArgs() : audio.args;

        TimeLine timeLine = this.newTimeLine(videoArgs, audioArgs, seekTo);
        this.timeLine.set(timeLine);

        AbstractFrameProducer<T> newVideo = nextVideo != null ? nextVideo : this.buildVideo(videoArgs);
        AudioProducer newAudio = nextAudio != null ? nextAudio : this.buildAudio(audioArgs);

        boolean warmVideo = newVideo != null && !newVideo.off.get();

        if (newVideo != null && !warmVideo) newVideo.setup(seekTo);

        if (newAudio != null && newAudio.off.get()) {
            newAudio.volume(this.initialAudioVolume());
            newAudio.setup(seekTo);
        }

        if (newVideo != null && newVideo.off.get()) {
            newVideo.shutdown();
            newVideo = null;
        }

        if (newAudio != null && newAudio.off.get()) {
            newAudio.shutdown();
            newAudio = null;
        }

        this.video.set(newVideo);
        this.audio.set(newAudio);

        if (newVideo != null) {
            int width = newVideo.scaledWidth();
            int height = newVideo.scaledHeight();

            this.renderer.setup(width, height, seekTo, warmVideo);

            newVideo.eager();

            AbstractFrameProducer.Frame<T> frame = newVideo.fetch(timeLine == null ? seekTo : timeLine.positionSec());
            this.renderer.update(width, height, frame == null ? null : frame.data());
        }

        this.running.set(newVideo != null || newAudio != null);
    }

    public synchronized void tick() {
        this.tick(true);
    }

    public synchronized void tick(boolean render) {
        if (!this.isRunning()) this.setup(0D);

        AbstractFrameProducer<T> video = this.video.get();
        AudioProducer audio = this.audio.get();
        TimeLine timeLine = this.timeLine.get();

        if (video != null) video.eager();

        if (audio != null && video != null && timeLine != null && !timeLine.isStarted() && !this.videoDelayed.get() && System.nanoTime() - this.setupNanos.get() >= VIDEO_WARM_TIMEOUT_NANOS) {
            this.videoDelayed.set(true);
            NarutoLog.error("[NarutoLoading] Video is not ready after " + (VIDEO_WARM_TIMEOUT_NANOS / 1_000_000_000L) + "s, letting audio start the clock.");
        }

        if (audio != null && (video == null || this.videoDelayed.get() || (timeLine != null && timeLine.isStarted()))) audio.eager();

        if (timeLine == null) return;

        if (timeLine.expired()) {
            this.synchronize(false, 0D);
            return;
        }

        if (timeLine.tick()) {
            NarutoLog.error("[NarutoLoading] Lag spike is detected. Synchronizing...");
            this.synchronize(true, timeLine.positionSec());
            return;
        }

        if (!timeLine.isStarted()) {
            if (render && video != null) this.renderer.render();
            return;
        }

        if (video != null) {
            if (timeLine.nearEnd()) this.prewarm(video.args);

            if (timeLine.due()) {
                AbstractFrameProducer.Frame<T> frame = video.fetch(timeLine.positionSec());

                if (video.consumeStarvation()) timeLine.detectLagSpike();

                if (render) this.renderer.update(video.scaledWidth(), video.scaledHeight(), frame == null ? null : frame.data());
            }

            if (render) this.renderer.render();
        }

        if (audio != null && timeLine.nearEnd()) this.nextAudioTask.compareAndSet(null, CompletableFuture.supplyAsync(() -> this.buildAudio(audio.args)));
    }

    public synchronized void shutdown(boolean next) {
        this.stop(next, true);
    }

    public synchronized void synchronize(boolean next, double seekTo) {
        this.stop(next, false);
        this.setup(seekTo);
    }

    private void stop(boolean next, boolean releaseRenderer) {
        this.running.set(false);
        this.videoDelayed.set(false);

        AbstractFrameProducer<T> video = this.video.getAndSet(null);
        AudioProducer audio = this.audio.getAndSet(null);

        this.timeLine.set(null);
        if (releaseRenderer) this.renderer.shutdown();

        if (video != null) video.shutdown();
        if (audio != null) audio.shutdown();

        if (next) {
            CompletableFuture<@Nullable AbstractFrameProducer<T>> nextVideoTask = this.nextVideoTask.getAndSet(null);
            CompletableFuture<@Nullable AudioProducer> nextAudioTask = this.nextAudioTask.getAndSet(null);

            if (nextVideoTask != null) {
                nextVideoTask.thenAccept(nextVideo -> {
                    if (nextVideo != null) nextVideo.shutdown();
                });
            }

            if (nextAudioTask != null) {
                nextAudioTask.thenAccept(nextAudio -> {
                    if (nextAudio != null) nextAudio.shutdown();
                });
            }
        }
    }
}