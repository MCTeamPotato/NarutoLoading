package me.kall.narutoloading.config;

import me.kall.narutoloading.media.MediaRepository;

import java.util.List;
import java.util.Locale;

public final class NarutoSettings {
    public static final Setting<Integer> MAX_VIDEO_WIDTH = Setting.integer(NarutoConfig.MAX_VIDEO_WIDTH, 1920, true);
    public static final Setting<Integer> MAX_VIDEO_HEIGHT = Setting.integer(NarutoConfig.MAX_VIDEO_HEIGHT, 1080, true);
    public static final Setting<Float> AUDIO_VOLUME = Setting.single(NarutoConfig.AUDIO_VOLUME, 1.0F, false);
    public static final Setting<String> FFMPEG_DIR = Setting.text(NarutoConfig.FFMPEG_DIR, "", false);
    public static final Setting<String> YTDLP_DIR = Setting.text(NarutoConfig.YTDLP_DIR, "", false);
    public static final Setting<String> SOURCES_DIR = Setting.text(NarutoConfig.SOURCES_DIR, "narutoloading", true);
    public static final Setting<MediaRepository.Mode> SELECT_MODE = Setting.mapped(NarutoConfig.SELECT_MODE, MediaRepository.Mode.RANDOM, MediaRepository.Mode::parse, mode -> mode.name().toLowerCase(Locale.ROOT), true);
    public static final Setting<String> FIXED_NAME = Setting.text(NarutoConfig.FIXED_NAME, "", true);
    public static final Setting<Boolean> MEDIA_FAVORITES_ONLY = Setting.bool(NarutoConfig.MEDIA_FAVORITES_ONLY, false, false);
    public static final Setting<MediaRepository.Sort> MEDIA_SORT = Setting.mapped(NarutoConfig.MEDIA_SORT, MediaRepository.Sort.NAME, MediaRepository.Sort::parse, sort -> sort.name().toLowerCase(Locale.ROOT), true);
    public static final Setting<String> MEDIA_PLAYLIST = Setting.text(NarutoConfig.MEDIA_PLAYLIST, "", true);
    public static final Setting<Boolean> MUTE_MUSIC = Setting.bool(NarutoConfig.MUTE_MUSIC, true, false);
    public static final Setting<Boolean> DEBUG_TIME_COSTS = Setting.bool(NarutoConfig.DEBUG_TIME_COSTS, false, false);
    public static final Setting<Integer> DEBUG_TIME_COSTS_INTERVAL = Setting.integer(NarutoConfig.DEBUG_TIME_COSTS_INTERVAL, 3, false);
    public static final Setting<Boolean> DEBUG_OVERLAY = Setting.bool(NarutoConfig.DEBUG_OVERLAY, false, false);
    public static final Setting<String> THEME = Setting.text(NarutoConfig.THEME, "AUTO", false);
    public static final Setting<Boolean> SHIMMER = Setting.bool(NarutoConfig.SHIMMER, true, false);
    public static final Setting<Double> SHIMMER_SPEED = Setting.decimal(NarutoConfig.SHIMMER_SPEED, 1.0D, false);
    public static final Setting<Double> SHIMMER_SCALE = Setting.decimal(NarutoConfig.SHIMMER_SCALE, 1.0D, false);
    public static final Setting<Double> SHIMMER_STRENGTH = Setting.decimal(NarutoConfig.SHIMMER_STRENGTH, 1.0D, false);
    public static final Setting<Integer> SHIMMER_FPS = Setting.integer(NarutoConfig.SHIMMER_FPS, 30, false);
    public static final Setting<Boolean> FADABLE = Setting.bool(NarutoConfig.FADABLE, true, false);
    public static final Setting<Integer> TICKS_BEFORE_FADE = Setting.integer(NarutoConfig.TICKS_BEFORE_FADE, 100, false);
    public static final Setting<Integer> FADE_OUT_STEP = Setting.integer(NarutoConfig.FADE_OUT_STEP, 1, false);
    public static final Setting<Integer> FADE_IN_STEP = Setting.integer(NarutoConfig.FADE_IN_STEP, 5, false);
    public static final Setting<Integer> WORLD_MAX_WIDTH = Setting.integer(NarutoConfig.WORLD_MAX_WIDTH, 1280, true);
    public static final Setting<Integer> WORLD_MAX_HEIGHT = Setting.integer(NarutoConfig.WORLD_MAX_HEIGHT, 720, true);
    public static final Setting<Integer> WORLD_VIDEO_DISTANCE = Setting.integer(NarutoConfig.WORLD_VIDEO_DISTANCE, 128, false);
    public static final Setting<Integer> WORLD_FULL_RATE_DISTANCE = Setting.integer(NarutoConfig.WORLD_FULL_RATE_DISTANCE, 48, false);
    public static final Setting<Integer> WORLD_DISTANT_FPS = Setting.integer(NarutoConfig.WORLD_DISTANT_FPS, 12, false);
    public static final Setting<Integer> WORLD_DECODE_BUDGET = Setting.integer(NarutoConfig.WORLD_DECODE_BUDGET, 8, false);
    public static final Setting<Integer> WORLD_BUFFER_MB = Setting.integer(NarutoConfig.WORLD_BUFFER_MB, 64, false);
    public static final Setting<Integer> GLOBAL_DECODE_BUFFER_MB = Setting.integer(NarutoConfig.GLOBAL_DECODE_BUFFER_MB, 384, false);
    public static final Setting<Integer> MAX_CONCURRENT_DECODERS = Setting.integer(NarutoConfig.MAX_CONCURRENT_DECODERS, 8, false);
    public static final Setting<Integer> DECODER_STALL_TIMEOUT_SEC = Setting.integer(NarutoConfig.DECODER_STALL_TIMEOUT_SEC, 15, false);
    public static final Setting<String> VIDEO_DECODE_MODE = Setting.text(NarutoConfig.VIDEO_DECODE_MODE, "AUTO", false);
    public static final Setting<Boolean> WORLD_PAUSE_OFFSCREEN = Setting.bool(NarutoConfig.WORLD_PAUSE_OFFSCREEN, true, false);
    public static final Setting<Boolean> WORLD_CULL_FACES = Setting.bool(NarutoConfig.WORLD_CULL_FACES, true, false);
    public static final Setting<Boolean> WORLD_LIGHT_ENABLED = Setting.bool(NarutoConfig.WORLD_LIGHT_ENABLED, true, false);
    public static final Setting<Boolean> WORLD_AUDIO_ENABLED = Setting.bool(NarutoConfig.WORLD_AUDIO_ENABLED, true, false);
    public static final Setting<Float> WORLD_VOLUME = Setting.single(NarutoConfig.WORLD_VOLUME, 1.0F, false);
    public static final Setting<Integer> WORLD_AUDIBLE_DISTANCE = Setting.integer(NarutoConfig.WORLD_AUDIBLE_DISTANCE, 64, false);
    public static final Setting<Integer> WORLD_MAX_AUDIBLE = Setting.integer(NarutoConfig.WORLD_MAX_AUDIBLE, 4, false);

    public static final List<Setting<?>> ALL = List.of(
            MAX_VIDEO_WIDTH,
            MAX_VIDEO_HEIGHT,
            AUDIO_VOLUME,
            FFMPEG_DIR,
            YTDLP_DIR,
            SOURCES_DIR,
            SELECT_MODE,
            FIXED_NAME,
            MEDIA_FAVORITES_ONLY,
            MEDIA_SORT,
            MEDIA_PLAYLIST,
            MUTE_MUSIC,
            DEBUG_TIME_COSTS,
            DEBUG_TIME_COSTS_INTERVAL,
            DEBUG_OVERLAY,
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
            WORLD_VIDEO_DISTANCE,
            WORLD_FULL_RATE_DISTANCE,
            WORLD_DISTANT_FPS,
            WORLD_DECODE_BUDGET,
            WORLD_BUFFER_MB,
            GLOBAL_DECODE_BUFFER_MB,
            MAX_CONCURRENT_DECODERS,
            DECODER_STALL_TIMEOUT_SEC,
            VIDEO_DECODE_MODE,
            WORLD_PAUSE_OFFSCREEN,
            WORLD_CULL_FACES,
            WORLD_LIGHT_ENABLED,
            WORLD_AUDIO_ENABLED,
            WORLD_VOLUME,
            WORLD_AUDIBLE_DISTANCE,
            WORLD_MAX_AUDIBLE
    );

    private NarutoSettings() {}
}
