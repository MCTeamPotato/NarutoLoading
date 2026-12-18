package me.kall.narutoloading.config;

import me.kall.narutoloading.config.api.Config;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public final class Setting<T> {
    private static final double[] STEP_CANDIDATES = {1.0D, 0.5D, 0.2D, 0.1D, 0.05D, 0.02D, 0.01D, 0.005D, 0.001D};

    private final String key;
    private final T defaultValue;
    private final Function<String, T> parser;
    private final Function<T, String> serializer;
    private final @Nullable Double min;
    private final @Nullable Double max;
    private final @Nullable Double step;
    private final boolean playback;

    private Setting(@NotNull String key, @NotNull T defaultValue, @NotNull Function<String, T> parser, @NotNull Function<T, String> serializer, @Nullable Double min, @Nullable Double max, @Nullable Double step, boolean playback) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.parser = parser;
        this.serializer = serializer;
        this.min = min;
        this.max = max;
        this.step = step;
        this.playback = playback;
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Integer> integer(@NotNull String key, int defaultValue, boolean playback) {
        return integer(key, defaultValue, Integer.MIN_VALUE, Integer.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Integer> integer(@NotNull String key, int defaultValue, int min, int max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseInteger, String::valueOf, (double) min, (double) max, null, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Double> decimal(@NotNull String key, double defaultValue, boolean playback) {
        return decimal(key, defaultValue, -Double.MAX_VALUE, Double.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Double> decimal(@NotNull String key, double defaultValue, double min, double max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseDouble, String::valueOf, min, max, null, playback);
    }

    @Contract(value = "_, _, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Double> decimal(@NotNull String key, double defaultValue, double min, double max, double step, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseDouble, String::valueOf, min, max, step, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Float> single(@NotNull String key, float defaultValue, boolean playback) {
        return single(key, defaultValue, -Float.MAX_VALUE, Float.MAX_VALUE, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Float> single(@NotNull String key, float defaultValue, float min, float max, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseFloat, String::valueOf, (double) min, (double) max, null, playback);
    }

    @Contract(value = "_, _, _, _, _, _ -> new", pure = true)
    public static @NotNull Setting<Float> single(@NotNull String key, float defaultValue, float min, float max, float step, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseFloat, String::valueOf, (double) min, (double) max, (double) step, playback);
    }

    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Setting<Boolean> bool(@NotNull String key, boolean defaultValue, boolean playback) {
        return new Setting<>(key, defaultValue, Setting::parseBoolean, String::valueOf, null, null, null, playback);
    }

    @Contract("_, _, _ -> new")
    public static @NotNull Setting<String> text(@NotNull String key, @NotNull String defaultValue, boolean playback) {
        return new Setting<>(key, defaultValue, Function.identity(), Function.identity(), null, null, null, playback);
    }

    @Contract(value = "_, _, _, _, _ -> new", pure = true)
    public static <T> @NotNull Setting<T> mapped(@NotNull String key, @NotNull T defaultValue, @NotNull Function<String, T> parser, @NotNull Function<T, String> serializer, boolean playback) {
        return new Setting<>(key, defaultValue, parser, serializer, null, null, null, playback);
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

    /**
     * @return {@code true} when this setting declares a numeric range
     */
    public boolean hasRange() {
        return this.min != null && this.max != null;
    }

    public @Nullable Double min() {
        return this.min;
    }

    public @Nullable Double max() {
        return this.max;
    }

    public @Nullable Double step() {
        return this.step;
    }

    /**
     * @return the inclusive minimum, or {@link Integer#MIN_VALUE} when the setting is unbounded
     */
    public int minInt() {
        return this.min == null ? Integer.MIN_VALUE : (int) Math.floor(this.min);
    }

    /**
     * @return the inclusive maximum, or {@link Integer#MAX_VALUE} when the setting is unbounded
     */
    public int maxInt() {
        return this.max == null ? Integer.MAX_VALUE : (int) Math.ceil(this.max);
    }

    public double minDouble() {
        return this.min == null ? -Double.MAX_VALUE : this.min;
    }

    public double maxDouble() {
        return this.max == null ? Double.MAX_VALUE : this.max;
    }

    /**
     * Returns the increment used by slider controls. An explicit step wins; otherwise a readable
     * step is derived from the range so every UI slider agrees with the stored bounds.
     *
     * @return the step, always greater than {@code 0}
     */
    public double stepDouble() {
        if (this.step != null) return this.step;
        if (!this.hasRange()) return 1.0D;

        double span = this.max - this.min;
        if (!(span > 0.0D) || Double.isInfinite(span)) return 1.0D;

        double target = span / 100.0D;
        for (double candidate : STEP_CANDIDATES) {
            if (candidate <= target) return candidate;
        }

        return STEP_CANDIDATES[STEP_CANDIDATES.length - 1];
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
