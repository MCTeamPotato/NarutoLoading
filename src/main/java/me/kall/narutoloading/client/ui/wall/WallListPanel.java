package me.kall.narutoloading.client.ui.wall;

import icyllis.modernui.core.Context;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.LinearLayout;
import icyllis.modernui.widget.TextView;
import me.kall.narutoloading.client.ui.util.LayoutMetrics;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.theme.MuiTheme;
import me.kall.narutoui.mui.widget.MuiLazyList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * The wall list shared by the regular and admin pages: one lazy list, one row layout, one
 * selection highlight.
 */
public final class WallListPanel {
    private WallListPanel() {}

    /**
     * Creates a list bound to the given walls.
     *
     * @param context  screen context
     * @param theme    active theme
     * @param walls    walls to show
     * @param selected current selection, or {@code null}
     * @param onSelect selection callback
     * @return the list view
     */
    public static @NotNull MuiLazyList<Wall> create(@NotNull Context context, @NotNull MuiTheme theme, @NotNull List<Wall> walls, @Nullable Wall selected, @NotNull Consumer<Wall> onSelect) {
        MuiLazyList<Wall> list = new MuiLazyList<>(context, theme);
        list.rowFactory(row -> row(row, theme))
                .rowBinder(WallListPanel::bind)
                .items(walls)
                .selected(selected)
                .onRowClicked(onSelect);
        return list;
    }

    /**
     * Returns layout params that give an embedded list a window-relative height.
     *
     * @param context screen context
     * @param share   fraction of the viewport to use
     * @return the params
     */
    public static @NotNull LinearLayout.LayoutParams params(@NotNull Context context, float share) {
        LinearLayout.LayoutParams params = MuiControls.fill();
        params.height = LayoutMetrics.listHeight(context, share, 200, 760);
        return params;
    }

    private static @NotNull View row(@NotNull Context context, @NotNull MuiTheme theme) {
        LinearLayout row = MuiControls.column(context);
        row.setPadding(MuiControls.dp(context, 10), MuiControls.dp(context, 7), MuiControls.dp(context, 10), MuiControls.dp(context, 7));

        TextView title = MuiControls.text(context, theme, "", 13, theme.onSurface());
        title.setSingleLine(true);
        TextView detail = MuiControls.text(context, theme, "", 11, theme.onSurfaceVariant());
        detail.setSingleLine(true);

        row.addView(title, MuiControls.fill());
        row.addView(detail, MuiControls.fill());
        return row;
    }

    private static void bind(@NotNull View row, @NotNull Wall wall, boolean selected) {
        if (!(row instanceof LinearLayout layout) || layout.getChildCount() < 2) return;

        TextView titleView = (TextView) layout.getChildAt(0);
        String title = WallDescribe.size(wall) + "  " + WallDescribe.distance(wall);
        titleView.setText(selected ? "● " + title : title);

        ((TextView) layout.getChildAt(1)).setText(WallDescribe.media(wall) + "  ·  " + WallDescribe.owner(wall));
    }
}
