package me.kall.narutoloading.client.ui;

import me.kall.narutoloading.media.MediaInfoCache;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoui.mui.screen.MuiSettingsSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

final class WallThumbnail {
    private WallThumbnail() {}

    static void add(@NotNull MuiSettingsSection section, @NotNull Wall wall, @Nullable MediaRepository.Media media, @NotNull Runnable reload) {
        if (media != null) {
            MediaPreview.add(section, media, reload);
            return;
        }

        String sha256 = wall.settings().mediaSha256();
        if (sha256.isBlank()) return;

        Path shared = MediaInfoCache.thumbnail(sha256);
        if (shared != null) {
            section.note("narutoloading.wall.thumbnail.shared", "narutoloading.wall.thumbnail.shared.desc");
            MediaPreview.show(section, shared);
            return;
        }

        if (MediaInfoSync.request(sha256)) {
            section.note("narutoloading.wall.thumbnail.pending", "narutoloading.wall.thumbnail.pending.desc");
        } else {
            section.note("narutoloading.wall.thumbnail.missing", "narutoloading.wall.thumbnail.missing.desc");
        }
    }
}
