package me.kall.narutoloading.client.ui.page;

import me.kall.narutoloading.NarutoLoading;
import me.kall.narutoloading.client.ui.NarutoTheme;
import me.kall.narutoloading.client.ui.component.SettingRows;
import me.kall.narutoloading.client.ui.component.ToolCard;
import me.kall.narutoloading.client.ui.component.YtDlpActions;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.util.MuiFilePicker;
import net.minecraft.SharedConstants;
import net.minecraft.client.resources.language.I18n;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.NotNull;
import java.nio.file.Path;

/**
 * Appearance, external tools, advanced options and the FAQ.
 */
public final class GeneralPage {
    private final NarutoContext context;
    private final NarutoUiSession session;
    private final YtDlpActions ytDlpActions;

    public GeneralPage(@NotNull NarutoContext context, @NotNull NarutoUiSession session) {
        this.context = context;
        this.session = session;
        this.ytDlpActions = new YtDlpActions(context, session);
    }

    public void build(@NotNull MuiSettingsPage page) {
        page.shimmerAll()
                .section("narutoloading.general.section.theme", section -> section
                        .choiceGridBound("narutoloading.general.theme", "narutoloading.general.theme.desc", NarutoTheme.options(), () -> NarutoTheme.normalized(this.session.get(NarutoSettings.THEME)), value -> this.session.set(NarutoSettings.THEME, value)))
                .section("narutoloading.general.section.shimmer", section -> section
                        .toggle("narutoloading.general.shimmer", "narutoloading.general.shimmer.desc", () -> this.session.get(NarutoSettings.SHIMMER), value -> this.session.set(NarutoSettings.SHIMMER, value))
                        .slider("narutoloading.general.shimmerSpeed", "narutoloading.general.shimmerSpeed.desc", NarutoSettings.SHIMMER_SPEED.minDouble(), NarutoSettings.SHIMMER_SPEED.maxDouble(), NarutoSettings.SHIMMER_SPEED.stepDouble(), () -> this.session.get(NarutoSettings.SHIMMER_SPEED), value -> this.session.set(NarutoSettings.SHIMMER_SPEED, value), SettingRows.decimals(1))
                        .enabledWhen(() -> this.session.get(NarutoSettings.SHIMMER))
                        .slider("narutoloading.general.shimmerScale", "narutoloading.general.shimmerScale.desc", NarutoSettings.SHIMMER_SCALE.minDouble(), NarutoSettings.SHIMMER_SCALE.maxDouble(), NarutoSettings.SHIMMER_SCALE.stepDouble(), () -> this.session.get(NarutoSettings.SHIMMER_SCALE), value -> this.session.set(NarutoSettings.SHIMMER_SCALE, value), SettingRows.decimals(1))
                        .enabledWhen(() -> this.session.get(NarutoSettings.SHIMMER))
                        .slider("narutoloading.general.shimmerStrength", "narutoloading.general.shimmerStrength.desc", NarutoSettings.SHIMMER_STRENGTH.minDouble(), NarutoSettings.SHIMMER_STRENGTH.maxDouble(), NarutoSettings.SHIMMER_STRENGTH.stepDouble(), () -> this.session.get(NarutoSettings.SHIMMER_STRENGTH), value -> this.session.set(NarutoSettings.SHIMMER_STRENGTH, value), SettingRows.decimals(2))
                        .enabledWhen(() -> this.session.get(NarutoSettings.SHIMMER))
                        .slider("narutoloading.general.shimmerFps", "narutoloading.general.shimmerFps.desc", NarutoSettings.SHIMMER_FPS.minInt(), NarutoSettings.SHIMMER_FPS.maxInt(), () -> this.session.get(NarutoSettings.SHIMMER_FPS), value -> this.session.set(NarutoSettings.SHIMMER_FPS, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.SHIMMER)));

        this.ffmpeg().build(page);
        this.ytDlp().build(page);

        page.section("narutoloading.general.section.advanced", section -> section
                .toggle("narutoloading.general.debug", "narutoloading.general.debug.desc", () -> this.session.get(NarutoSettings.DEBUG_TIME_COSTS), value -> this.session.set(NarutoSettings.DEBUG_TIME_COSTS, value))
                .number("narutoloading.general.debugInterval", "narutoloading.general.debugInterval.desc", NarutoSettings.DEBUG_TIME_COSTS_INTERVAL.minInt(), NarutoSettings.DEBUG_TIME_COSTS_INTERVAL.maxInt(), () -> this.session.get(NarutoSettings.DEBUG_TIME_COSTS_INTERVAL), value -> this.session.set(NarutoSettings.DEBUG_TIME_COSTS_INTERVAL, value))
                .enabledWhen(() -> this.session.get(NarutoSettings.DEBUG_TIME_COSTS))
                .description("narutoloading.general.configFile", configFile().toString())
                .button("narutoloading.general.reset", true, this::confirmReset));

        page.section("narutoloading.general.section.about", section -> section
                .value("narutoloading.general.version", modVersion())
                .value("narutoloading.general.minecraft", SharedConstants.getCurrentVersion().getName())
                .note("narutoloading.general.shortcuts", "narutoloading.general.shortcuts.desc"));

        page.collapsibleSection("narutoloading.general.faq", "narutoloading.general.faq.desc", false, section -> section
                .note("narutoloading.general.faq.ffmpeg", "narutoloading.general.faq.ffmpeg.desc")
                .note("narutoloading.general.faq.black", "narutoloading.general.faq.black.desc")
                .note("narutoloading.general.faq.wall", "narutoloading.general.faq.wall.desc"));
    }

    private @NotNull ToolCard ffmpeg() {
        ToolCard.Tool tool = new ToolCard.Tool(
                "narutoloading.general.section.ffmpeg",
                () -> this.context.tools().ffmpeg.ffmpeg.get() != null,
                () -> this.context.tools().ffmpeg.ffmpeg.get(),
                () -> this.context.tools().ffmpeg.ffprobe.get(),
                "narutoloading.general.ffmpeg.probe",
                "narutoloading.general.ffmpeg.ready",
                "narutoloading.general.ffmpeg.missing",
                "narutoloading.general.ffmpeg.path",
                "narutoloading.general.ffmpeg.hint",
                "narutoloading.general.ffmpeg.hint.desc",
                "narutoloading.general.ffmpeg.choose",
                this::chooseFfmpeg,
                this::redetectFfmpeg);

        return new ToolCard(this.context, this.session, tool);
    }

    private @NotNull ToolCard ytDlp() {
        ToolCard.Tool tool = new ToolCard.Tool(
                "narutoloading.general.section.ytdlp",
                () -> this.context.tools().ytDlp.ytdlp.get() != null,
                () -> this.context.tools().ytDlp.ytdlp.get(),
                null,
                null,
                "narutoloading.general.ytdlp.ready",
                "narutoloading.general.ytdlp.missing",
                "narutoloading.general.ytdlp.path",
                "narutoloading.general.ytdlp.hint",
                "narutoloading.general.ytdlp.hint.desc",
                "narutoloading.general.ytdlp.choose",
                this::chooseYtDlp,
                this::redetectYtDlp);

        return new ToolCard(this.context, this.session, tool);
    }

    private void chooseFfmpeg(@NotNull ToolCard card) {
        MuiFilePicker.openFolder(I18n.get("narutoloading.general.ffmpeg.choose"), path -> {
            this.context.useFfmpegDirectory(path);
            card.refresh();
            this.session.flash(I18n.get("narutoloading.general.ffmpeg.selected"), false);
        });
    }

    private void redetectFfmpeg(@NotNull ToolCard card) {
        this.context.reloadFFmpeg();
        card.refresh();
        this.session.flash(I18n.get("narutoloading.general.tool.redetected"), false);
    }

    private void chooseYtDlp(@NotNull ToolCard card) {
        this.ytDlpActions.choose(card::refresh);
    }

    private void redetectYtDlp(@NotNull ToolCard card) {
        this.ytDlpActions.redetect(card::refresh);
    }

    private void confirmReset() {
        MuiScreenHost host = this.session.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.general.reset.title"),
                I18n.get("narutoloading.general.reset.message"),
                I18n.get("narutoloading.general.reset.confirm"),
                this.session::stageDefaults,
                I18n.get("narutoloading.general.reset.cancel"),
                () -> {});
    }

    private static @NotNull Path configFile() {
        return FMLPaths.CONFIGDIR.get().resolve("narutoloading.properties");
    }

    private static @NotNull String modVersion() {
        return ModList.get().getModContainerById(NarutoLoading.MOD_ID).map(container -> container.getModInfo().getVersion().toString()).orElse("?");
    }
}
