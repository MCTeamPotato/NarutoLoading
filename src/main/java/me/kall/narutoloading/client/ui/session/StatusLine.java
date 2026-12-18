package me.kall.narutoloading.client.ui.session;

import icyllis.modernui.core.Context;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.TextView;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.theme.MuiTheme;
import org.jetbrains.annotations.NotNull;

/**
 * Status text shown at the left of the fixed action bar.
 *
 * <p>It keeps one "permanent" line that describes the editing state (unsaved changes, applying) and
 * lets a short-lived message briefly replace it, for example after a wall action. When the flash
 * expires the permanent line comes back, so the bar never ends up with stale text.
 */
final class StatusLine {
    private final TextView view;
    private final int normalColor;
    private final int errorColor;

    private @NotNull CharSequence permanent = "";
    private int generation;

    StatusLine(@NotNull Context context, @NotNull MuiTheme theme) {
        this.view = MuiControls.text(context, theme, "", 12, theme.onSurfaceVariant());
        this.view.setSingleLine(true);
        this.normalColor = theme.onSurfaceVariant();
        this.errorColor = theme.error();
    }

    @NotNull View view() {
        return this.view;
    }

    /**
     * Sets the persistent line shown whenever no flash is active.
     */
    void permanent(@NotNull CharSequence text) {
        this.permanent = text;
        if (this.generation == 0) this.paint(text, false);
    }

    /**
     * Shows a temporary message, then restores the permanent line.
     *
     * @param text        message
     * @param failed      {@code true} to color the message like an error
     * @param millis      how long the message stays, in milliseconds
     */
    void flash(@NotNull CharSequence text, boolean failed, long millis) {
        int current = ++this.generation;
        this.paint(text, failed);

        this.view.postDelayed(() -> {
            if (current != this.generation) return;
            this.generation = 0;
            this.paint(this.permanent, false);
        }, Math.max(0L, millis));
    }

    /**
     * Clears any flash and shows the permanent line again.
     */
    void refresh() {
        this.generation = 0;
        this.paint(this.permanent, false);
    }

    private void paint(@NotNull CharSequence text, boolean failed) {
        this.view.setText(text);
        this.view.setTextColor(failed ? this.errorColor : this.normalColor);
    }
}
