package me.kall.narutoloading.client.ui;

import icyllis.modernui.mc.MuiModApi;
import icyllis.modernui.widget.FrameLayout;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoui.mui.background.MuiImageBackground;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.screen.MuiSettingsSection;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Thumbnail widget for a local media entry. The image is generated once per fingerprint and reused
 * from {@code config/narutoloading/thumbnails}.
 */
final class MediaPreview {
    private static final int HEIGHT_DP = 160;

    private MediaPreview() {}

    static void add(@NotNull MuiSettingsSection section, @NotNull MediaRepository.Media media, @NotNull Runnable reload) {
        Path path = NarutoContext.get().thumbnails().cached(media);

        if (path == null) {
            section.note("narutoloading.wall.thumbnail", "narutoloading.wall.thumbnail.desc");
            NarutoContext.get().thumbnails().of(media).thenAccept(thumbnail -> {
                if (thumbnail == null) return;

                MediaInfoSync.upload(media, thumbnail);
                MuiModApi.postToUiThread(reload);
            });
            return;
        }

        MediaInfoSync.upload(media, path);
        show(section, path);
    }

    static void show(@NotNull MuiSettingsSection section, @NotNull Path path) {
        FrameLayout preview = new FrameLayout(section.page().context());
        MuiImageBackground background = new MuiImageBackground(path, 0.0D);
        background.attach(preview);

        section.custom(preview);
        preview.getLayoutParams().height = MuiControls.dp(section.page().context(), HEIGHT_DP);
        preview.requestLayout();
    }
}
