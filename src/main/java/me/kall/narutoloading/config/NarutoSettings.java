package me.kall.narutoloading.config;

import me.kall.narutoloading.media.MediaRepository;

import java.util.List;
import java.util.Locale;

public final class NarutoSettings {
    /**
     * Client tick rate. World lighting cannot refresh more often than this, so it is also the upper
     * bound of {@link #VIDEO_LIGHT_WORLD_HZ}.
     */
    public static final int TICKS_PER_SECOND = 20;

    public static final Setting<Integer> MAX_VIDEO_WIDTH = Setting.integer(NarutoConfig.MAX_VIDEO_WIDTH, 1920, 16, 3840, true);
    public static final Setting<Integer> MAX_VIDEO_HEIGHT = Setting.integer(NarutoConfig.MAX_VIDEO_HEIGHT, 1080, 16, 2160, true);
    public static final Setting<Float> AUDIO_VOLUME = Setting.single(NarutoConfig.AUDIO_VOLUME, 1.0F, 0.0F, 1.0F, 0.05F, false);
    public static final Setting<String> FFMPEG_DIR = Setting.text(NarutoConfig.FFMPEG_DIR, "", false);
    public static final Setting<String> YTDLP_DIR = Setting.text(NarutoConfig.YTDLP_DIR, "", false);
    public static final Setting<String> SOURCES_DIR = Setting.text(NarutoConfig.SOURCES_DIR, "narutoloading", true);
    public static final Setting<MediaRepository.Mode> SELECT_MODE = Setting.mapped(NarutoConfig.SELECT_MODE, MediaRepository.Mode.RANDOM, MediaRepository.Mode::parse, mode -> mode.name().toLowerCase(Locale.ROOT), true);
    public static final Setting<String> FIXED_NAME = Setting.text(NarutoConfig.FIXED_NAME, "", true);
    public static final Setting<Boolean> MUTE_MUSIC = Setting.bool(NarutoConfig.MUTE_MUSIC, true, false);
    public static final Setting<Boolean> DEBUG_TIME_COSTS = Setting.bool(NarutoConfig.DEBUG_TIME_COSTS, false, false);
    public static final Setting<Integer> DEBUG_TIME_COSTS_INTERVAL = Setting.integer(NarutoConfig.DEBUG_TIME_COSTS_INTERVAL, 3, 1, 3600, false);
    public static final Setting<String> THEME = Setting.text(NarutoConfig.THEME, "AUTO", false);
    public static final Setting<Boolean> SHIMMER = Setting.bool(NarutoConfig.SHIMMER, true, false);
    public static final Setting<Double> SHIMMER_SPEED = Setting.decimal(NarutoConfig.SHIMMER_SPEED, 1.0D, 0.1D, 10.0D, 0.1D, false);
    public static final Setting<Double> SHIMMER_SCALE = Setting.decimal(NarutoConfig.SHIMMER_SCALE, 1.0D, 0.1D, 10.0D, 0.1D, false);
    public static final Setting<Double> SHIMMER_STRENGTH = Setting.decimal(NarutoConfig.SHIMMER_STRENGTH, 1.0D, 0.0D, 1.0D, 0.05D, false);
    public static final Setting<Integer> SHIMMER_FPS = Setting.integer(NarutoConfig.SHIMMER_FPS, 30, 1, 240, false);
    public static final Setting<Boolean> FADABLE = Setting.bool(NarutoConfig.FADABLE, true, false);
    public static final Setting<Integer> TICKS_BEFORE_FADE = Setting.integer(NarutoConfig.TICKS_BEFORE_FADE, 100, 0, 1200, false);
    public static final Setting<Integer> FADE_OUT_STEP = Setting.integer(NarutoConfig.FADE_OUT_STEP, 1, 0, 100, false);
    public static final Setting<Integer> FADE_IN_STEP = Setting.integer(NarutoConfig.FADE_IN_STEP, 5, 0, 100, false);
    public static final Setting<Integer> WORLD_MAX_WIDTH = Setting.integer(NarutoConfig.WORLD_MAX_WIDTH, 1280, 16, 3840, true);
    public static final Setting<Integer> WORLD_MAX_HEIGHT = Setting.integer(NarutoConfig.WORLD_MAX_HEIGHT, 720, 16, 2160, true);
    public static final Setting<Boolean> WORLD_CULL_FACES = Setting.bool(NarutoConfig.WORLD_CULL_FACES, true, false);
    public static final Setting<Boolean> WORLD_AUDIO_ENABLED = Setting.bool(NarutoConfig.WORLD_AUDIO_ENABLED, true, false);
    public static final Setting<Float> WORLD_VOLUME = Setting.single(NarutoConfig.WORLD_VOLUME, 1.0F, 0.0F, 2.0F, 0.05F, false);
    public static final Setting<Integer> WORLD_AUDIO_MAX_DISTANCE = Setting.integer(NarutoConfig.WORLD_AUDIO_MAX_DISTANCE, 32, 1, 256, false);
    public static final Setting<Boolean> VIDEO_LIGHT_ENABLED = Setting.bool(NarutoConfig.VIDEO_LIGHT_ENABLED, true, false);
    public static final Setting<Double> VIDEO_LIGHT_INTENSITY = Setting.decimal(NarutoConfig.VIDEO_LIGHT_INTENSITY, 1.0D, 0.0D, 2.0D, 0.05D, false);
    public static final Setting<Integer> VIDEO_LIGHT_WORLD_HZ = Setting.integer(NarutoConfig.VIDEO_LIGHT_WORLD_HZ, 10, 1, TICKS_PER_SECOND, false);
    public static final Setting<Integer> VIDEO_LIGHT_EMITTER_STEP = Setting.integer(NarutoConfig.VIDEO_LIGHT_EMITTER_STEP, 1, 1, 8, false);
    public static final Setting<Double> VIDEO_LIGHT_SMOOTHING = Setting.decimal(NarutoConfig.VIDEO_LIGHT_SMOOTHING, 0.35D, 0.0D, 0.95D, 0.05D, false);

    public static final List<Setting<?>> ALL = List.of(
            MAX_VIDEO_WIDTH,
            MAX_VIDEO_HEIGHT,
            AUDIO_VOLUME,
            FFMPEG_DIR,
            YTDLP_DIR,
            SOURCES_DIR,
            SELECT_MODE,
            FIXED_NAME,
            MUTE_MUSIC,
            DEBUG_TIME_COSTS,
            DEBUG_TIME_COSTS_INTERVAL,
            THEME,
            SHIMMER,
            SHIMMER_SPEED,
            SHIMMER_SCALE,
            SHIMMER_STRENGTH,
            SHIMMER_FPS,
            FADABLE,
            TICKS_BEFORE_FADE,
            FADE_OUT_STEP,
            FADE_IN_STEP,
            WORLD_MAX_WIDTH,
            WORLD_MAX_HEIGHT,
            WORLD_CULL_FACES,
            WORLD_AUDIO_ENABLED,
            WORLD_VOLUME,
            WORLD_AUDIO_MAX_DISTANCE,
            VIDEO_LIGHT_ENABLED,
            VIDEO_LIGHT_INTENSITY,
            VIDEO_LIGHT_WORLD_HZ,
            VIDEO_LIGHT_EMITTER_STEP,
            VIDEO_LIGHT_SMOOTHING
    );

    private NarutoSettings() {}
}
