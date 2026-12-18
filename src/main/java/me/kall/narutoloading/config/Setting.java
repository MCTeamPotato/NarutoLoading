package me.kall.narutoloading.config;

import me.kall.narutoloading.config.api.Config;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public final class Setting<T> {
    private final String key;
    private final T defaultValue;
    private final Function<String, T> parser;
    private final Function<T, String> serializer;
    private final @Nullable Double min;
    private final @Nullable Double max;
    private final boolean playback;

    private Setting(@NotNull String key, @NotNull T defaultValue, @NotNull Function<String, T> parser, @NotNull Function<T, String> serializer, @Nullable Double min, @Nullable Double max, boolean playback) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.parser = parser;
        this.serializer = serializer;
        this.min = min;
        this.max = max;
        this.playback = playback;
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Integer> integer(@NotNull String key, int defaultValue, boolean playback) {
        return integer(key, defaultValue, Integer.MIN_VALUE, Integer.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Integer> integer(@NotNull String key, int defaultValue, int min, int max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseInteger, String::valueOf, (double) min, (double) max, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Double> decimal(@NotNull String key, double defaultValue, boolean playback) {
        return decimal(key, defaultValue, -Double.MAX_VALUE, Double.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Double> decimal(@NotNull String key, double defaultValue, double min, double max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseDouble, String::valueOf, min, max, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Float> single(@NotNull String key, float defaultValue, boolean playback) {
        return single(key, defaultValue, -Float.MAX_VALUE, Float.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Float> single(@NotNull String key, float defaultValue, float min, float max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseFloat, String::valueOf, (double) min, (double) max, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Boolean> bool(@NotNull String key, boolean defaultValue, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseBoolean, String::valueOf, null, null, playback);
    }

    @Contract("_, _, _ -> new")
    public static @NotNull Setting<String> text(@NotNull String key, @NotNull String defaultValue, boolean playback) {
        return new Setting<>(key, defaultValue, Function.identity(), Function.identity(), null, null, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static <T> @NotNull Setting<T> mapped(@NotNull String key, @NotNull T defaultValue, @NotNull Function<String, T> parser, @NotNull Function<T, String> serializer, boolean playback) {
        return new Setting<>(key, defaultValue, parser, serializer, null, null, playback);
    }

    public @NotNull String key() {
        return this.key;
    }

    public @NotNull T defaultValue() {
        return this.defaultValue;
    }

    public boolean playback() {
        return this.playback;
    }

    public @NotNull String encodedDefault() {
        return this.serializer.apply(this.defaultValue);
    }

    public @NotNull T read(@NotNull Config config) {
        String value = config.getString(this.key);
        if (value == null) return this.defaultValue;

        T parsed = this.parser.apply(value);
        return parsed == null ? this.defaultValue : this.clamp(parsed);
    }

    public void write(@NotNull Config config, @NotNull T value) {
        config.set(this.key, this.serializer.apply(this.clamp(value)));
    }

    @SuppressWarnings("unchecked")
    private T clamp(@NotNull T value) {
        if (this.min == null || this.max == null || !(value instanceof Number number)) return value;

        double clamped = Math.max(this.min, Math.min(this.max, number.doubleValue()));
        if (value instanceof Integer) return (T) Integer.valueOf((int) clamped);
        if (value instanceof Float) return (T) Float.valueOf((float) clamped);
        if (value instanceof Double) return (T) Double.valueOf(clamped);

        return value;
    }

    private static @Nullable Integer parseInteger(@NotNull String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static @Nullable Double parseDouble(@NotNull String value) {
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static @Nullable Float parseFloat(@NotNull String value) {
        try {
            return Float.parseFloat(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static @Nullable Boolean parseBoolean(@NotNull String value) {
        return Config.parseBoolean(value);
    }
}
