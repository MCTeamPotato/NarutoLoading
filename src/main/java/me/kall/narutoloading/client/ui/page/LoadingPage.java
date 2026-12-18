package me.kall.narutoloading.client.ui.page;

import me.kall.narutoloading.client.ui.component.Badges;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.List;

/**
 * Settings for the video shown while a world loads: output size, sound and the idle fade.
 */
public final class LoadingPage {
    private final NarutoUiSession session;

    public LoadingPage(@NotNull NarutoContext context, @NotNull NarutoUiSession session) {
        this.session = session;
    }

    public void build(@NotNull MuiSettingsPage page) {
        page.shimmerAll()
                .section("narutoloading.loading.section.video", section -> section
                        .customLayout(row -> row.add(Badges.row(
                                row.getContext(), row.theme(), this.videoSummary(), row.theme().primary())))
                        .number("narutoloading.loading.width", "narutoloading.loading.width.desc", NarutoSettings.MAX_VIDEO_WIDTH.minInt(), NarutoSettings.MAX_VIDEO_WIDTH.maxInt(), () -> this.session.get(NarutoSettings.MAX_VIDEO_WIDTH), value -> this.session.set(NarutoSettings.MAX_VIDEO_WIDTH, value))
                        .number("narutoloading.loading.height", "narutoloading.loading.height.desc", NarutoSettings.MAX_VIDEO_HEIGHT.minInt(), NarutoSettings.MAX_VIDEO_HEIGHT.maxInt(), () -> this.session.get(NarutoSettings.MAX_VIDEO_HEIGHT), value -> this.session.set(NarutoSettings.MAX_VIDEO_HEIGHT, value)))
                .section("narutoloading.loading.section.sound", section -> section
                        .slider("narutoloading.loading.volume", "narutoloading.loading.volume.desc", 0, 100, () -> Math.round(this.session.get(NarutoSettings.AUDIO_VOLUME) * 100.0F), value -> this.session.set(NarutoSettings.AUDIO_VOLUME, value / 100.0F), value -> value + "%")
                        .toggle("narutoloading.loading.mute", "narutoloading.loading.mute.desc", () -> this.session.get(NarutoSettings.MUTE_MUSIC), value -> this.session.set(NarutoSettings.MUTE_MUSIC, value)))
                .section("narutoloading.loading.section.fade", section -> section
                        .toggle("narutoloading.loading.fade", "narutoloading.loading.fade.desc", () -> this.session.get(NarutoSettings.FADABLE), value -> this.session.set(NarutoSettings.FADABLE, value))
                        .number("narutoloading.loading.fadeTicks", "narutoloading.loading.fadeTicks.desc", NarutoSettings.TICKS_BEFORE_FADE.minInt(), NarutoSettings.TICKS_BEFORE_FADE.maxInt(), () -> this.session.get(NarutoSettings.TICKS_BEFORE_FADE), value -> this.session.set(NarutoSettings.TICKS_BEFORE_FADE, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.FADABLE))
                        .number("narutoloading.loading.fadeOut", "narutoloading.loading.fadeOut.desc", NarutoSettings.FADE_OUT_STEP.minInt(), NarutoSettings.FADE_OUT_STEP.maxInt(), () -> this.session.get(NarutoSettings.FADE_OUT_STEP), value -> this.session.set(NarutoSettings.FADE_OUT_STEP, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.FADABLE))
                        .number("narutoloading.loading.fadeIn", "narutoloading.loading.fadeIn.desc", NarutoSettings.FADE_IN_STEP.minInt(), NarutoSettings.FADE_IN_STEP.maxInt(), () -> this.session.get(NarutoSettings.FADE_IN_STEP), value -> this.session.set(NarutoSettings.FADE_IN_STEP, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.FADABLE))
                        .note("narutoloading.loading.fade.note", "narutoloading.loading.fade.note.desc"));
    }

    private @NotNull List<String> videoSummary() {
        List<String> labels = new ArrayList<>(2);
        labels.add(this.session.get(NarutoSettings.MAX_VIDEO_WIDTH) + "×" + this.session.get(NarutoSettings.MAX_VIDEO_HEIGHT));
        labels.add(I18n.get("narutoloading.loading.volume") + " " + Math.round(this.session.get(NarutoSettings.AUDIO_VOLUME) * 100.0F) + "%");
        return labels;
    }
}
