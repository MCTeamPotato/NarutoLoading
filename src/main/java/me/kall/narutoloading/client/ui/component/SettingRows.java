package me.kall.narutoloading.client.ui.component;

import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.config.Setting;
import me.kall.narutoui.mui.screen.MuiSettingsSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.function.DoubleFunction;

/**
 * Binds a {@link Setting} to a settings row.
 *
 * <p>Every control range, step and default comes from the {@link Setting} itself, so a page can no
 * longer drift away from the persisted bounds (the old pages hard-coded narrower ranges than the
 * config allowed, which made some values unreachable from the UI).
 */
public final class SettingRows {
    private SettingRows() {}

    public static void toggle(@NotNull MuiSettingsSection section, @NotNull NarutoUiSession session, @NotNull Setting<Boolean> setting, @NotNull CharSequence title, @Nullable CharSequence description) {
        section.toggle(title, description, () -> session.get(setting), value -> session.set(setting, value));
    }

    public static void number(@NotNull MuiSettingsSection section, @NotNull NarutoUiSession session, @NotNull Setting<Integer> setting, @NotNull CharSequence title, @Nullable CharSequence description) {
        section.number(title, description, setting.minInt(), setting.maxInt(), () -> session.get(setting), value -> session.set(setting, value));
    }

    public static void slider(@NotNull MuiSettingsSection section, @NotNull NarutoUiSession session, @NotNull Setting<Integer> setting, @NotNull CharSequence title, @Nullable CharSequence description) {
        section.slider(title, description, setting.minInt(), setting.maxInt(), () -> session.get(setting), value -> session.set(setting, value));
    }

    public static void slider(@NotNull MuiSettingsSection section, @NotNull NarutoUiSession session, @NotNull Setting<Double> setting, @NotNull CharSequence title, @Nullable CharSequence description, @NotNull DoubleFunction<CharSequence> format) {
        section.slider(title, description, setting.minDouble(), setting.maxDouble(), setting.stepDouble(), () -> session.get(setting), value -> session.set(setting, value), format);
    }

    /**
     * Binds a {@code 0..1} float setting to a percentage slider.
     */
    public static void percent(@NotNull MuiSettingsSection section, @NotNull NarutoUiSession session, @NotNull Setting<Float> setting, @NotNull CharSequence title, @Nullable CharSequence description) {
        section.slider(title, description, 0, 100, () -> Math.round(session.get(setting) * 100.0F), value -> session.set(setting, value / 100.0F), value -> value + "%");
    }

    /**
     * Formats a decimal setting with a fixed number of digits.
     */
    public static @NotNull DoubleFunction<CharSequence> decimals(int digits) {
        String pattern = "%." + digits + "f";
        return value -> String.format(java.util.Locale.ROOT, pattern, value);
    }
}
