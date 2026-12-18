package me.kall.narutoloading.client.ui.util;

import icyllis.modernui.core.Context;
import icyllis.modernui.util.DisplayMetrics;
import me.kall.narutoui.mui.layout.MuiControls;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;

/**
 * Sizes for the few areas that need a fixed extent inside a scrolling page.
 *
 * <p>Everything else grows from its content. An embedded list cannot, because the page's content
 * height is {@code WRAP_CONTENT}, so its height is derived from the window instead of a constant:
 * the old admin list was a fixed {@code 360dp}, which overflowed small windows and wasted space on
 * large ones.
 */
public final class LayoutMetrics {
    private LayoutMetrics() {}

    /**
     * Returns a list height proportional to the window, clamped to a usable range.
     *
     * @param context screen context
     * @param share   fraction of the viewport height to use
     * @param minDp   smallest height in DP
     * @param maxDp   largest height in DP
     * @return the height in pixels
     */
    public static int listHeight(@NotNull Context context, float share, int minDp, int maxDp) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float density = Math.max(1.0F, metrics.density);
        int viewportDp = Math.round(metrics.heightPixels / density);
        int heightDp = Math.round(viewportDp * share);

        return MuiControls.dp(context, Mth.clamp(heightDp, minDp, maxDp));
    }
}
