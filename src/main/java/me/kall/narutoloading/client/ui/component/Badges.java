package me.kall.narutoloading.client.ui.component;

import icyllis.modernui.core.Context;
import me.kall.narutoui.mui.layout.MuiLayout;
import me.kall.narutoui.mui.theme.MuiTheme;
import me.kall.narutoui.mui.widget.MuiBadge;
import org.jetbrains.annotations.NotNull;
import java.util.List;

/**
 * Small read-only metadata pills, used by the pages to show state without adding sentence rows.
 */
public final class Badges {
    private Badges() {}

    /**
     * Builds a horizontal row of badges.
     *
     * @param context screen context
     * @param theme   active theme
     * @param labels  badge labels
     * @return the row
     */
    public static @NotNull MuiLayout row(@NotNull Context context, @NotNull MuiTheme theme, @NotNull List<String> labels) {
        return row(context, theme, labels, theme.onSurfaceVariant());
    }

    /**
     * Builds a horizontal row of badges sharing one accent.
     *
     * @param context screen context
     * @param theme   active theme
     * @param labels  badge labels
     * @param accent  ARGB accent
     * @return the row
     */
    public static @NotNull MuiLayout row(@NotNull Context context, @NotNull MuiTheme theme, @NotNull List<String> labels, int accent) {
        MuiLayout row = MuiLayout.row(context, theme).padding(0).spacing(6);
        for (String label : labels) row.add(new MuiBadge(context, theme, label, accent));
        return row;
    }
}
