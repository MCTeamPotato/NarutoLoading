package me.kall.narutoloading.client.ui.component;

import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.core.tool.ToolRegistry;
import me.kall.narutoui.mui.util.MuiFilePicker;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Choose, install and re-detect yt-dlp.
 *
 * <p>Both the general page and the download card expose these actions; keeping them here means the
 * install flow and its messages are defined once, and both entry points stage {@code YTDLP_DIR}
 * through the session instead of writing the config directly.
 */
public final class YtDlpActions {
    private final NarutoContext context;
    private final NarutoUiSession session;

    public YtDlpActions(@NotNull NarutoContext context, @NotNull NarutoUiSession session) {
        this.context = context;
        this.session = session;
    }

    public @Nullable String executable() {
        return this.context.tools().ytDlp.ytdlp.get();
    }

    public boolean ready() {
        return this.executable() != null;
    }

    /**
     * Opens the file picker and installs the chosen binary.
     *
     * @param refresh called after the attempt, so the caller can rebuild its own rows
     */
    public void choose(@NotNull Runnable refresh) {
        MuiFilePicker.openFile(I18n.get("narutoloading.general.ytdlp.choose"), "yt-dlp", source -> this.install(source, refresh), ToolRegistry.YTDLP_FILE_FILTER);
    }

    /**
     * Looks for yt-dlp again in the configured folders.
     *
     * @param refresh called after the attempt
     */
    public void redetect(@NotNull Runnable refresh) {
        this.context.tools().reloadYtDlp();
        refresh.run();
        this.session.flash(I18n.get("narutoloading.general.tool.redetected"), false);
    }

    private void install(@NotNull Path source, @NotNull Runnable refresh) {
        if (!Files.isRegularFile(source)) {
            this.session.flash(I18n.get("narutoloading.general.ytdlp.invalid", source.getFileName().toString()), true);
            return;
        }

        String installed = this.context.tools().installYtDlp(source);
        if (installed == null) {
            refresh.run();
            this.session.flash(I18n.get("narutoloading.general.ytdlp.installFailed"), true);
            return;
        }

        Path parent = source.getParent();
        if (parent != null) this.session.set(NarutoSettings.YTDLP_DIR, parent.toString());

        refresh.run();
        this.session.flash(I18n.get("narutoloading.general.ytdlp.installed", source.getFileName().toString()), false);
    }
}
