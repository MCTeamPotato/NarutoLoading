package me.kall.narutoloading.client.ui.session;

import icyllis.modernui.core.Context;
import icyllis.modernui.core.Core;
import icyllis.modernui.mc.MuiModApi;
import icyllis.modernui.view.Gravity;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.Button;
import icyllis.modernui.widget.LinearLayout;
import me.kall.narutoloading.client.ClientUiControl;
import me.kall.narutoloading.client.ui.NarutoTheme;
import me.kall.narutoloading.client.ui.wall.WallDraftStore;
import me.kall.narutoloading.config.NarutoConfig;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.config.Setting;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.core.util.GamePaths;
import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.playback.produce.audio.AudioProducer;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.shimmer.MuiShimmer;
import me.kall.narutoui.mui.shimmer.MuiShimmerConfig;
import me.kall.narutoui.mui.theme.MuiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Editing session shared by every page and the fixed action bar.
 *
 * <p>Values are staged in a draft map: rows write the draft, previews read the draft, and only
 * Apply writes {@code config/narutoloading.properties} and runs the runtime side effects. This
 * replaces the previous mix of debounced auto-save, debounced playback reload and single-step undo,
 * which made it unclear when a change reached disk.
 *
 * <p>Per-wall media and volume edits are staged in {@link WallDraftStore} and sent with the same
 * Apply, so the whole screen has one commit point.
 */
public final class NarutoUiSession implements MuiShimmerConfig {
    private static final long FLASH_MILLIS = 4000L;

    private final NarutoContext context;
    /** Snapshot of the values currently persisted in the config file. */
    private final Map<Setting<?>, Object> applied;
    /** Values being edited; previews read from here. */
    private final Map<Setting<?>, Object> draft;
    private final WallDraftStore walls = new WallDraftStore();

    private @Nullable MuiScreenHost host;
    private @Nullable StatusLine status;
    private @Nullable Button revertButton;
    private @Nullable Button applyButton;
    private @Nullable Button doneButton;

    private boolean applying;
    private boolean closeDialogOpen;

    public NarutoUiSession(@NotNull NarutoContext context) {
        this.context = context;
        this.applied = NarutoConfig.snapshot();
        this.draft = new LinkedHashMap<>(this.applied);
    }

    public @NotNull NarutoContext context() {
        return this.context;
    }

    /**
     * Returns the staged per-wall edits, committed together with the config.
     */
    public @NotNull WallDraftStore walls() {
        return this.walls;
    }

    /**
     * Marks the session dirty after a wall edit, so the action bar enables Apply. Wall drafts live
     * outside the config draft, so they have to announce themselves.
     */
    public void wallEdited() {
        this.refreshActions();
    }

    /**
     * @return the shell host, or {@code null} before the screen view exists
     */
    public @Nullable MuiScreenHost host() {
        return this.host;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(@NotNull Setting<T> setting) {
        return (T) this.draft.get(setting);
    }

    /**
     * Stages a value and previews it. Nothing is persisted until {@link #apply()}.
     */
    public <T> void set(@NotNull Setting<T> setting, T value) {
        T previous = this.get(setting);
        if (Objects.equals(previous, value)) return;

        this.draft.put(setting, value);

        if (setting == NarutoSettings.THEME) {
            this.previewTheme();
        } else if (SettingsApplier.isShimmer(setting)) {
            MuiShimmer.refresh();
        } else if (setting == NarutoSettings.AUDIO_VOLUME) {
            this.previewVolume();
        }

        this.refreshActions();
    }

    /**
     * @return whether any local setting or wall edit differs from what is applied
     */
    public boolean isDirty() {
        return !this.changedSettings().isEmpty() || this.walls.anyDirty();
    }

    private @NotNull Set<Setting<?>> changedSettings() {
        Set<Setting<?>> changed = new LinkedHashSet<>();
        for (Map.Entry<Setting<?>, Object> entry : this.draft.entrySet()) {
            if (!Objects.equals(entry.getValue(), this.applied.get(entry.getKey()))) {
                changed.add(entry.getKey());
            }
        }
        return changed;
    }

    /**
     * Discards every staged change and rebuilds the shell so previews fall back to the applied
     * values.
     */
    public void revert() {
        if (this.applying) return;

        boolean themeChanged = !Objects.equals(this.draft.get(NarutoSettings.THEME), this.applied.get(NarutoSettings.THEME));

        this.draft.clear();
        this.draft.putAll(this.applied);
        this.walls.revertAll();

        this.refreshShell(themeChanged);
        this.previewVolume();
        MuiShimmer.refresh();
        this.refreshActions();
        this.flash(I18n.get("narutoloading.status.reverted"), false);
    }

    /**
     * Stages the defaults for every setting. Nothing is persisted until Apply, so a reset can still
     * be discarded like any other edit.
     */
    public void stageDefaults() {
        if (this.applying) return;

        boolean themeChanged = !Objects.equals(this.draft.get(NarutoSettings.THEME), NarutoSettings.THEME.defaultValue());

        for (Setting<?> setting : NarutoSettings.ALL) this.draft.put(setting, setting.defaultValue());
        this.walls.revertAll();

        this.refreshShell(themeChanged);
        this.previewVolume();
        MuiShimmer.refresh();
        this.refreshActions();
        this.flash(I18n.get("narutoloading.status.defaultsStaged"), false);
    }

    public void apply() {
        this.apply(false);
    }

    /**
     * Apply and close, used by Done when there are pending changes.
     */
    public void applyAndClose() {
        this.apply(true);
    }

    private void apply(boolean closeAfter) {
        if (this.applying) return;

        Set<Setting<?>> changed = this.changedSettings();
        if (changed.isEmpty() && !this.walls.anyDirty()) {
            if (closeAfter) this.closeNow();
            return;
        }

        this.applying = true;
        this.refreshActions();

        Minecraft minecraft = Minecraft.getInstance();
        Runnable task = () -> this.applyOnRenderThread(changed, closeAfter);
        if (minecraft.isSameThread()) {
            task.run();
        } else {
            minecraft.execute(task);
        }
    }

    /**
     * Writes the config and sends wall updates on the render thread: media refresh and playback
     * restart are not safe from the Modern UI thread.
     */
    private void applyOnRenderThread(@NotNull Set<Setting<?>> changed, boolean closeAfter) {
        boolean themeChanged = changed.contains(NarutoSettings.THEME);
        Throwable failure = null;

        try {
            if (!changed.isEmpty()) {
                Map<Setting<?>, Object> values = new LinkedHashMap<>();
                for (Setting<?> setting : changed) values.put(setting, this.draft.get(setting));

                NarutoConfig.writeAll(values);
                NarutoConfig.save();
                SettingsApplier.apply(this.context, changed);
            }
        } catch (Throwable throwable) {
            failure = throwable;
        }

        if (failure == null) {
            try {
                this.walls.commit();
            } catch (Throwable throwable) {
                failure = throwable;
            }
        }

        Throwable error = failure;
        MuiModApi.postToUiThread(() -> this.finishApply(changed, themeChanged, error, closeAfter));
    }

    private void finishApply(@NotNull Set<Setting<?>> changed, boolean themeChanged, @Nullable Throwable error, boolean closeAfter) {
        this.applying = false;

        if (error != null) {
            NarutoLog.error("[NarutoLoading] Exception applying settings: " + error.getMessage());
            this.refreshActions();
            this.flash(I18n.get("narutoloading.status.applyFailed"), true);

            MuiScreenHost current = this.host;
            if (current != null) {
                MuiDialog.notice(current,
                        I18n.get("narutoloading.status.applyFailed"),
                        message(error),
                        I18n.get("narutoloading.ok"),
                        () -> {});
            }
            return;
        }

        for (Setting<?> setting : changed) this.applied.put(setting, this.draft.get(setting));

        if (SettingsApplier.isShimmer(changed)) MuiShimmer.refresh();

        if (closeAfter) {
            this.closeNow();
            return;
        }

        this.refreshShell(themeChanged);
        this.refreshActions();
        this.flash(I18n.get("narutoloading.status.applied"), false);
    }

    /**
     * Consulted by the screen's close guard. Shows the unsaved-changes dialog and keeps the screen
     * open when anything is pending.
     */
    public boolean onCloseRequested() {
        if (this.applying) return false;
        if (!this.isDirty()) return true;

        MuiScreenHost current = this.host;
        if (current == null) return true;

        if (Core.isOnUiThread()) {
            this.showCloseDialog(current);
        } else {
            MuiModApi.postToUiThread(() -> this.showCloseDialog(current));
        }
        return false;
    }

    private void showCloseDialog(@NotNull MuiScreenHost host) {
        if (this.closeDialogOpen || this.host != host) return;
        this.closeDialogOpen = true;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.unsaved.title"),
                I18n.get("narutoloading.unsaved.message"),
                I18n.get("narutoloading.unsaved.discard"),
                () -> {
                    this.closeDialogOpen = false;
                    host.close();
                },
                I18n.get("narutoloading.unsaved.keepEditing"),
                () -> this.closeDialogOpen = false);
    }

    private void closeNow() {
        MuiScreenHost current = this.host;
        if (current != null) current.close();
    }

    public void onHostCreated(@NotNull MuiScreenHost host) {
        this.host = host;
        this.refreshActions();
    }

    /**
     * Restores preview-only state when the screen goes away without applying.
     */
    public void onDestroyed() {
        if (this.isDirty()) this.previewVolume();

        this.host = null;
        this.status = null;
        this.revertButton = null;
        this.applyButton = null;
        this.doneButton = null;
        this.applying = false;
        this.closeDialogOpen = false;
    }

    public void reloadPage() {
        MuiScreenHost current = this.host;
        if (current != null) current.reloadCurrentPage();
    }

    public void reloadAllPages() {
        MuiScreenHost current = this.host;
        if (current != null) current.reloadAllPages();
    }

    /**
     * Shows a short-lived message in the action bar.
     */
    public void flash(@NotNull CharSequence text, boolean failed) {
        StatusLine line = this.status;
        if (line != null) line.flash(text, failed, FLASH_MILLIS);
    }

    /**
     * Resolves the media folder from the applied config, so imports and downloads always target the
     * folder the player has committed rather than a pending draft value.
     */
    public @NotNull Path sourcesFolder() {
        try {
            return GamePaths.resolve(Path.of(NarutoConfig.sourcesDir().toString()));
        } catch (RuntimeException exception) {
            return GamePaths.gameDir();
        }
    }

    /**
     * Resolves the folder currently typed in the draft, for previewing the path line only.
     */
    public @NotNull Path draftSourcesFolder() {
        String value = this.get(NarutoSettings.SOURCES_DIR);
        try {
            return GamePaths.resolve(Path.of(value));
        } catch (RuntimeException exception) {
            return GamePaths.gameDir();
        }
    }

    /**
     * Builds the fixed action bar. Called again whenever the shell is rebuilt (resize, theme
     * change), so the button references are refreshed here.
     */
    public @NotNull View buildActionBar(@NotNull Context context) {
        MuiTheme theme = NarutoTheme.resolve(this.get(NarutoSettings.THEME), context);
        LinearLayout bar = MuiControls.row(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        this.status = new StatusLine(context, theme);
        bar.addView(this.status.view(), MuiControls.wrap());
        bar.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1.0F));

        this.revertButton = MuiControls.button(context, theme, I18n.get("narutoloading.action.revert"), true, view -> this.revert());
        bar.addView(this.revertButton, buttonParams(context));

        this.applyButton = MuiControls.button(context, theme, I18n.get("narutoloading.action.apply"), true, view -> this.apply());
        bar.addView(this.applyButton, buttonParams(context));

        this.doneButton = MuiControls.button(context, theme, I18n.get("narutoloading.action.done"), false, view -> {
            if (this.isDirty()) {
                this.applyAndClose();
            } else {
                this.closeNow();
            }
        });
        bar.addView(this.doneButton, buttonParams(context));

        this.refreshActions();
        return bar;
    }

    private void refreshActions() {
        boolean dirty = !this.applying && this.isDirty();

        if (this.revertButton != null) this.revertButton.setEnabled(dirty);
        if (this.applyButton != null) this.applyButton.setEnabled(dirty);
        if (this.doneButton != null) {
            this.doneButton.setEnabled(!this.applying);
            this.doneButton.setText(I18n.get(dirty ? "narutoloading.action.doneApply" : "narutoloading.action.done"));
        }

        StatusLine line = this.status;
        if (line != null) {
            line.permanent(this.applying
                    ? I18n.get("narutoloading.status.applying")
                    : dirty ? I18n.get("narutoloading.status.pending") : "");
        }
    }

    private void previewTheme() {
        MuiScreenHost current = this.host;
        if (current != null) current.onThemeChanged();
    }

    private void previewVolume() {
        AudioProducer audio = ClientUiControl.active().audio.get();
        if (audio != null) audio.volume(this.get(NarutoSettings.AUDIO_VOLUME));
    }

    private void refreshShell(boolean themeChanged) {
        MuiScreenHost current = this.host;
        if (current == null) return;

        if (themeChanged) {
            current.onThemeChanged();
        } else {
            current.reloadAllPages();
        }
    }

    private static @NotNull LinearLayout.LayoutParams buttonParams(@NotNull Context context) {
        LinearLayout.LayoutParams params = MuiControls.wrap();
        params.leftMargin = MuiControls.dp(context, 8);
        params.gravity = Gravity.CENTER_VERTICAL;
        return params;
    }

    private static @NotNull String message(@NotNull Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    @Override
    public boolean enabled() {
        return this.get(NarutoSettings.SHIMMER);
    }

    @Override
    public int fps() {
        return this.get(NarutoSettings.SHIMMER_FPS);
    }

    @Override
    public double speed() {
        return this.get(NarutoSettings.SHIMMER_SPEED);
    }

    @Override
    public double scale() {
        return this.get(NarutoSettings.SHIMMER_SCALE);
    }

    @Override
    public double strength() {
        return this.get(NarutoSettings.SHIMMER_STRENGTH);
    }

    @Override
    @Contract(value = " -> new", pure = true)
    public int @NotNull [] ramp() {
        return NarutoTheme.ramp(this.get(NarutoSettings.THEME));
    }
}
