package me.kall.narutoloading.client.ui.page;

import icyllis.modernui.core.Context;
import icyllis.modernui.mc.MuiModApi;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.Button;
import icyllis.modernui.widget.LinearLayout;
import icyllis.modernui.widget.TextView;
import me.kall.narutoloading.client.ClientUiControl;
import me.kall.narutoloading.client.ui.component.Badges;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.client.ui.util.Folders;
import me.kall.narutoloading.client.ui.util.LayoutMetrics;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.media.MediaNaming;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoui.mui.choice.MuiOption;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.layout.MuiLayout;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.theme.MuiTheme;
import me.kall.narutoui.mui.util.MuiFilePicker;
import me.kall.narutoui.mui.widget.MuiLazyList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The media library: what plays on the next load, the shared entry list, the folder and the
 * selection mode.
 *
 * <p>The entries are browsed in a list instead of a dropdown, so the current, kind and length of
 * every entry are visible at once while the hero card keeps the active entry on top.
 */
public final class MediaPage {
    private final NarutoContext context;
    private final NarutoUiSession session;
    private final DownloadCard download;
    private @Nullable MuiTheme rowTheme;

    public MediaPage(@NotNull NarutoContext context, @NotNull NarutoUiSession session, @Nullable String link) {
        this.context = context;
        this.session = session;
        this.download = new DownloadCard(context, session, link);
    }

    public void build(@NotNull MuiSettingsPage page) {
        MediaRepository media = this.context.media();
        MediaRepository.Media current = media.current();
        List<MediaRepository.Media> all = media.all();
        this.rowTheme = page.theme();

        page.shimmerAll()
                .section("narutoloading.media.section.current", section -> {
                    section.customLayout(row -> {
                        MuiTheme theme = row.theme();
                        row.spacing(6)
                                .heading(current == null ? I18n.get("narutoloading.media.current.none") : current.name(), 20)
                                .add(Badges.row(row.getContext(), theme, this.summary(current, all), theme.primary()));
                    });

                    if (!all.isEmpty()) {
                        List<MuiOption<String>> options = new ArrayList<>(all.size());
                        for (MediaRepository.Media entry : all) options.add(MuiOption.of(entry.name(), entry.name()));

                        section.dropdown("narutoloading.media.pick", "narutoloading.media.pick.desc", options, current == null ? null : current.name(), this::select);
                    }

                    section.customLayout(row -> {
                        Context context = row.getContext();
                        MuiTheme theme = row.theme();

                        Button next = MuiControls.button(context, theme, "narutoloading.media.next", true, view -> this.next());
                        Button restart = MuiControls.button(context, theme, "narutoloading.media.restart", true, view -> this.restart());
                        Button importMedia = MuiControls.button(context, theme, "narutoloading.media.import", true, view -> this.importMedia());
                        Button open = MuiControls.button(context, theme, "narutoloading.media.open", true, view -> this.openFolder());

                        row.add(MuiLayout.row(context, theme).padding(0).spacing(8).addWeighted(next, 1.0F).addWeighted(restart, 1.0F), MuiControls.fill());

                        LinearLayout.LayoutParams second = MuiControls.fill();
                        second.topMargin = MuiControls.dp(context, 8);
                        row.add(MuiLayout.row(context, theme).padding(0).spacing(8).addWeighted(importMedia, 1.0F).addWeighted(open, 1.0F), second);
                    });

                    section.note("narutoloading.media.note", "narutoloading.media.note.desc");
                });

        if (!all.isEmpty()) {
            page.section("narutoloading.media.section.library", section -> section
                    .value("narutoloading.media.count", Integer.toString(all.size()))
                    .customLayout(row -> {
                        Context context = row.getContext();
                        LinearLayout.LayoutParams params = MuiControls.fill();
                        params.height = LayoutMetrics.listHeight(context, 0.38F, 180, 420);
                        row.add(this.library(context, row.theme(), all, current), params);
                    }));
        }

        page.section("narutoloading.media.section.folder", section -> section
                .textField("narutoloading.media.folder", "narutoloading.media.folder.desc", () -> this.session.get(NarutoSettings.SOURCES_DIR), value -> this.session.set(NarutoSettings.SOURCES_DIR, value))
                .button("narutoloading.media.folder.choose", true, this::chooseFolder)
                .description("narutoloading.media.folder.resolved", this.session.draftSourcesFolder().toString())
                .note("narutoloading.media.folder.note", "narutoloading.media.folder.note.desc")
                .note("narutoloading.media.folder.formats", "narutoloading.media.folder.formats.desc"));

        page.section("narutoloading.media.section.pick", section -> section
                .dropdownBound("narutoloading.media.mode", "narutoloading.media.mode.desc", modes(), () -> this.session.get(NarutoSettings.SELECT_MODE), value -> this.session.set(NarutoSettings.SELECT_MODE, value))
                .textField("narutoloading.media.fixedName", "narutoloading.media.fixedName.desc", () -> this.session.get(NarutoSettings.FIXED_NAME), value -> this.session.set(NarutoSettings.FIXED_NAME, value))
                .enabledWhen(() -> this.session.get(NarutoSettings.SELECT_MODE) == MediaRepository.Mode.FIXED));

        this.download.build(page);
    }

    public void onDestroyed() {
        this.download.onDestroyed();
    }

    private @NotNull MuiLazyList<MediaRepository.Media> library(@NotNull Context context, @NotNull MuiTheme theme, @NotNull List<MediaRepository.Media> all, @Nullable MediaRepository.Media current) {
        MuiLazyList<MediaRepository.Media> list = new MuiLazyList<>(context, theme);
        list.rowFactory(row -> this.row(row, theme))
                .rowBinder(this::bind)
                .items(all)
                .selected(current)
                .onRowClicked(media -> this.select(media.name()));
        return list;
    }

    private @NotNull View row(@NotNull Context context, @NotNull MuiTheme theme) {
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

    private void bind(@NotNull View row, @NotNull MediaRepository.Media media, boolean selected) {
        if (!(row instanceof LinearLayout layout) || layout.getChildCount() < 2) return;

        MuiTheme theme = this.rowTheme;
        TextView titleView = (TextView) layout.getChildAt(0);
        titleView.setText(selected ? "● " + media.name() : media.name());
        if (theme != null) titleView.setTextColor(selected ? theme.primary() : theme.onSurface());
        ((TextView) layout.getChildAt(1)).setText(this.describe(media));
    }

    private @NotNull String describe(@NotNull MediaRepository.Media media) {
        List<String> parts = new ArrayList<>(3);

        if (media.video() != null) {
            parts.add(media.video().width() + "×" + media.video().height());
            parts.add(duration(media.video().duration()));
        }
        if (media.audio() != null) parts.add(I18n.get("narutoloading.media.kind.audio"));

        return String.join("  ·  ", parts);
    }

    private @NotNull List<String> summary(@Nullable MediaRepository.Media current, @NotNull List<MediaRepository.Media> all) {
        List<String> labels = new ArrayList<>(3);
        labels.add(Integer.toString(all.size()));

        if (current != null && current.video() != null) {
            labels.add(current.video().width() + "×" + current.video().height());
            labels.add(duration(current.video().duration()));
        }
        if (current != null && current.audio() != null) labels.add(I18n.get("narutoloading.media.kind.audio"));

        return labels;
    }

    private static @NotNull String duration(double seconds) {
        if (!(seconds > 0.0D)) return "—";

        long total = Math.round(seconds);
        return String.format(Locale.ROOT, "%d:%02d", total / 60L, total % 60L);
    }

    private void select(@NotNull String name) {
        this.switchMedia(() -> this.context.media().select(name));
    }

    private void next() {
        this.switchMedia(() -> this.context.media().advance());
    }

    private void restart() {
        this.switchMedia(() -> {});
    }

    private void switchMedia(@NotNull Runnable selection) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            selection.run();
            ClientUiControl.restart(0D);
            MuiModApi.postToUiThread(this.session::reloadPage);
        });
    }

    private void importMedia() {
        MuiFilePicker.openFile(I18n.get("narutoloading.media.import"), I18n.get("narutoloading.media.import.filter"), this::installMedia, MediaNaming.fileFilters());
    }

    private void installMedia(@NotNull Path source) {
        this.context.media().importMedia(source).whenComplete((target, throwable) -> {
            if (throwable != null) NarutoLog.error("[NarutoLoading] Exception importing " + source + ": " + throwable.getMessage());

            if (target == null) {
                this.notifyImport(I18n.get("narutoloading.media.import.failed"));
                return;
            }

            String name = MediaNaming.mediaName(target.getFileName().toString());
            this.context.media().refresh(() -> this.selectImported(name));
        });
    }

    private void selectImported(@NotNull String name) {
        Minecraft.getInstance().execute(() -> {
            boolean selected = this.context.media().select(name);
            if (selected) ClientUiControl.restart(0D);

            MuiModApi.postToUiThread(() -> {
                if (!selected) {
                    this.notifyImport(I18n.get("narutoloading.media.import.unplayable", name));
                    return;
                }

                this.session.reloadPage();
            });
        });
    }

    private void notifyImport(@NotNull String message) {
        MuiModApi.postToUiThread(() -> {
            MuiScreenHost host = this.session.host();
            if (host == null) return;

            MuiDialog.notice(host, I18n.get("narutoloading.media.import.title"), message, I18n.get("narutoloading.ok"), () -> {});
        });
    }

    private void chooseFolder() {
        MuiFilePicker.openFolder(I18n.get("narutoloading.media.folder.choose"), path -> {
            this.session.set(NarutoSettings.SOURCES_DIR, path.toString());
            this.session.reloadPage();
        });
    }

    private void openFolder() {
        Folders.open(this.folder());
    }

    private @NotNull Path folder() {
        return this.session.sourcesFolder();
    }

    private static @NotNull @Unmodifiable List<MuiOption<MediaRepository.Mode>> modes() {
        return List.of(
                MuiOption.of(MediaRepository.Mode.RANDOM, I18n.get("narutoloading.media.mode.random")),
                MuiOption.of(MediaRepository.Mode.SEQUENTIAL, I18n.get("narutoloading.media.mode.sequential")),
                MuiOption.of(MediaRepository.Mode.FIXED, I18n.get("narutoloading.media.mode.fixed")));
    }
}
