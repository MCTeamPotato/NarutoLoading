package me.kall.narutoloading.client.ui.session;

import me.kall.narutoloading.client.ClientUiControl;
import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.config.Setting;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.playback.produce.audio.AudioProducer;
import org.jetbrains.annotations.NotNull;
import java.util.Set;

/**
 * Applies the runtime side effects of a committed settings change.
 *
 * <p>Pages only write the draft; nothing here runs until the player presses Apply. Each effect is
 * listed once, so adding a setting means adding it to one switch instead of remembering every place
 * the old auto-save used to touch.
 */
final class SettingsApplier {
    private SettingsApplier() {}

    /**
     * Runs the effects for the settings that actually changed.
     *
     * <p>Must be called on the render thread: refreshing media and restarting playback touch client
     * state that is not thread-safe on the Modern UI thread.
     *
     * @param context the mod context
     * @param changed settings whose value differs from the applied snapshot
     */
    static void apply(@NotNull NarutoContext context, @NotNull Set<Setting<?>> changed) {
        if (changed.isEmpty()) return;

        if (changed.contains(NarutoSettings.AUDIO_VOLUME)) {
            AudioProducer audio = ClientUiControl.active().audio.get();
            if (audio != null) audio.volume(NarutoConfig.volume());
        }

        boolean reloadMedia = changed.contains(NarutoSettings.SOURCES_DIR)
                || changed.contains(NarutoSettings.MAX_VIDEO_WIDTH)
                || changed.contains(NarutoSettings.MAX_VIDEO_HEIGHT);

        if (reloadMedia) {
            double seekTo = ClientUiControl.positionSec();
            context.media().refresh();
            ClientUiControl.restart(seekTo);
        }

        if (changed.contains(NarutoSettings.FFMPEG_DIR)) context.reloadFFmpeg();
        if (changed.contains(NarutoSettings.YTDLP_DIR)) context.tools().reloadYtDlp();
    }

    /**
     * @return {@code true} when one of the changed settings drives the shimmer effect
     */
    static boolean isShimmer(@NotNull Set<Setting<?>> changed) {
        return changed.contains(NarutoSettings.SHIMMER)
                || changed.contains(NarutoSettings.SHIMMER_SPEED)
                || changed.contains(NarutoSettings.SHIMMER_SCALE)
                || changed.contains(NarutoSettings.SHIMMER_STRENGTH)
                || changed.contains(NarutoSettings.SHIMMER_FPS);
    }

    /**
     * @return {@code true} when one of the changed settings drives a shimmer value
     */
    static boolean isShimmer(@NotNull Setting<?> setting) {
        return setting == NarutoSettings.SHIMMER
                || setting == NarutoSettings.SHIMMER_SPEED
                || setting == NarutoSettings.SHIMMER_SCALE
                || setting == NarutoSettings.SHIMMER_STRENGTH
                || setting == NarutoSettings.SHIMMER_FPS;
    }
}
