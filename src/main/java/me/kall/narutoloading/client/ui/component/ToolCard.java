package me.kall.narutoloading.client.ui.component;

import icyllis.modernui.core.Context;
import icyllis.modernui.widget.Button;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.layout.MuiLayout;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.screen.MuiSettingsSection;
import me.kall.narutoui.mui.theme.MuiTheme;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * One external-tool card: state, resolved paths, an optional hint and the choose/redetect actions.
 *
 * <p>FFmpeg and yt-dlp need the same card, and so did the download card, which used to duplicate
 * the whole choose/install/redetect flow. Each tool now only supplies its paths and two actions.
 */
public final class ToolCard {
    /**
     * Declarative description of one external tool.
     *
     * @param titleKey         section title
     * @param installed        whether the tool is usable
     * @param primary          primary executable or folder path supplier
     * @param secondary        optional second path supplier, for example {@code ffprobe}
     * @param secondaryLabelKey label key for the second path, or {@code null}
     * @param readyKey         state text when installed
     * @param missingKey       state text when missing
     * @param primaryLabelKey  label key for the primary path
     * @param hintTitleKey     optional hint title, shown only while missing
     * @param hintDescKey      optional hint body
     * @param chooseKey        choose-button label
     * @param choose           choose action, receiving this card so it can refresh it
     * @param redetect         re-detect action, receiving this card so it can refresh it
     */
    public record Tool(@NotNull String titleKey,
                @NotNull BooleanSupplier installed,
                @NotNull Supplier<String> primary,
                @Nullable Supplier<String> secondary,
                @Nullable String secondaryLabelKey,
                @NotNull String readyKey,
                @NotNull String missingKey,
                @NotNull String primaryLabelKey,
                @Nullable String hintTitleKey,
                @Nullable String hintDescKey,
                @NotNull String chooseKey,
                @NotNull Consumer<ToolCard> choose,
                @NotNull Consumer<ToolCard> redetect) {}

    private final NarutoContext context;
    private final NarutoUiSession session;
    private final Tool tool;

    private @Nullable MuiSettingsSection section;

    public ToolCard(@NotNull NarutoContext context, @NotNull NarutoUiSession session, @NotNull Tool tool) {
        this.context = context;
        this.session = session;
        this.tool = tool;
    }

    public @NotNull NarutoContext context() {
        return this.context;
    }

    public @NotNull NarutoUiSession session() {
        return this.session;
    }

    /**
     * Adds the card to a page.
     */
    public void build(@NotNull MuiSettingsPage page) {
        this.section = null;
        page.section(this.tool.titleKey(), section -> {
            this.section = section;
            this.fill(section);
        });
    }

    /**
     * Rebuilds only this card, so a choose/redetect does not reload the whole page.
     */
    public void refresh() {
        MuiSettingsSection current = this.section;
        if (current != null) current.rebuild(this::fill);
    }

    private void fill(@NotNull MuiSettingsSection section) {
        boolean ready = this.tool.installed().getAsBoolean();

        section.value("narutoloading.general.tool.state", I18n.get(ready ? this.tool.readyKey() : this.tool.missingKey()));
        section.description(this.tool.primaryLabelKey(), pathOrNone(this.tool.primary().get()));

        String secondaryLabelKey = this.tool.secondaryLabelKey();
        if (secondaryLabelKey != null) {
            Supplier<String> secondary = this.tool.secondary();
            section.description(secondaryLabelKey, pathOrNone(secondary == null ? null : secondary.get()));
        }

        String hintTitleKey = this.tool.hintTitleKey();
        if (!ready && hintTitleKey != null) section.note(hintTitleKey, this.tool.hintDescKey());

        section.customLayout(row -> {
            Context context = row.getContext();
            MuiTheme theme = row.theme();

            Button choose = MuiControls.button(context, theme, this.tool.chooseKey(), true, view -> this.tool.choose().accept(this));
            Button redetect = MuiControls.button(context, theme, "narutoloading.general.tool.redetect", true, view -> this.tool.redetect().accept(this));

            row.add(MuiLayout.row(context, theme).padding(0).spacing(8).addWeighted(choose, 1.0F).addWeighted(redetect, 1.0F), MuiControls.fill());
        });
    }

    private static @NotNull String pathOrNone(@Nullable String path) {
        return path == null || path.isBlank() ? I18n.get("narutoloading.general.tool.none") : path;
    }
}
