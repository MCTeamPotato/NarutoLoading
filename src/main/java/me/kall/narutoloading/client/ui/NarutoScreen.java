package me.kall.narutoloading.client.ui;

import icyllis.modernui.mc.MuiModApi;
import me.kall.narutoloading.client.fade.FadeCenter;
import me.kall.narutoloading.client.ui.page.AdminWallsPage;
import me.kall.narutoloading.client.ui.page.DownloadPage;
import me.kall.narutoloading.client.ui.page.GeneralPage;
import me.kall.narutoloading.client.ui.page.LoadingPage;
import me.kall.narutoloading.client.ui.page.MediaPage;
import me.kall.narutoloading.client.ui.page.WallsPage;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoui.mui.background.MuiBackground;
import me.kall.narutoui.mui.factory.MuiWidgetFactory;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsScreen;
import me.kall.narutoui.mui.shimmer.MuiShimmerProfile;
import me.kall.narutoui.mui.widget.MuiHintBadge;
import me.kall.narutoui.mui.widget.MuiLogo;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Entry point and assembler for the configuration screen.
 *
 * <p>This class only wires the shell together: it creates the editing session, registers the pages
 * and hands the action bar / close guard to the session. Everything else lives in its own class:
 * {@link NarutoUiSession} owns the draft and commit flow, {@code SettingsApplier} owns the runtime
 * side effects, and each page owns its own layout.
 */
public final class NarutoScreen {
    public static final String PAGE_MEDIA = "narutoloading.nav.media";
    public static final String PAGE_WALLS = "narutoloading.nav.walls";
    public static final String PAGE_ADMIN = "narutoloading.nav.admin";

    private static final String PAGE_LOADING = "narutoloading.nav.loading";
    private static final String PAGE_GENERAL = "narutoloading.nav.general";
    private static final String PAGE_DOWNLOAD = "narutoloading.nav.download";

    private static @Nullable NarutoScreen OPEN;

    private final NarutoContext context;
    private final NarutoUiSession session;
    private final MuiShimmerProfile shimmerProfile;
    private final MediaPage mediaPage;
    private final DownloadPage downloadPage;
    private final LoadingPage loadingPage;
    private final WallsPage wallsPage;
    private final @Nullable AdminWallsPage adminPage;
    private final GeneralPage generalPage;
    private final @Nullable String initialPage;
    private final boolean hasLink;

    private @Nullable MuiScreenHost host;
    private boolean destroyed;

    private NarutoScreen(@Nullable String link, @Nullable String initialPage, @NotNull NarutoContext context) {
        this.context = context;
        this.initialPage = initialPage;
        this.hasLink = link != null && !link.isBlank();
        this.session = new NarutoUiSession(context);
        this.shimmerProfile = MuiShimmerProfile.create(this.session);

        this.mediaPage = new MediaPage(context, this.session);
        this.downloadPage = new DownloadPage(context, this.session, link);
        this.loadingPage = new LoadingPage(context, this.session);
        this.wallsPage = new WallsPage(context, this.session);
        this.adminPage = ClientWallPolicy.isAdmin() ? new AdminWallsPage(context, this.session) : null;
        this.generalPage = new GeneralPage(context, this.session);

        context.media().refresh();
    }

    public static void register(@NotNull FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> create(parent)));
    }

    public static @NotNull Screen create(@Nullable Screen parent) {
        return create(parent, null, null);
    }

    public static @NotNull Screen create(@Nullable Screen parent, @Nullable String link) {
        return create(parent, link, null);
    }

    public static @NotNull Screen create(@Nullable Screen parent, @Nullable String link, @Nullable String initialPage) {
        return new NarutoScreen(link, initialPage, NarutoContext.get()).build(parent);
    }

    private @NotNull Screen build(@Nullable Screen parent) {
        FadeCenter.preview(
                () -> this.session.get(NarutoSettings.FADABLE),
                () -> this.session.get(NarutoSettings.TICKS_BEFORE_FADE),
                () -> this.session.get(NarutoSettings.FADE_OUT_STEP),
                () -> this.session.get(NarutoSettings.FADE_IN_STEP));

        MuiSettingsScreen.Builder builder = MuiSettingsScreen.builder("NarutoLoading")
                .subtitle("narutoloading.screen.subtitle")
                .widgetFactory(MuiWidgetFactory.shimmer())
                .shimmerProfile(this.shimmerProfile)
                .shimmerNavigation()
                .shimmerTitles()
                .pauseGame(false)
                .background(MuiBackground.transparent())
                .themeProvider(context -> NarutoTheme.resolve(this.session.get(NarutoSettings.THEME), context))
                .railHeader((context, theme) -> MuiLogo.create(context, theme, "N"))
                .railFooter((context, theme) -> MuiHintBadge.create(context, theme, "narutoloading.screen.footer"))
                .actionBar(this.session::buildActionBar)
                .onCloseRequested(this.session::onCloseRequested)
                .onCreated(fragment -> {
                    this.host = fragment;
                    OPEN = this;
                    this.session.onHostCreated(fragment);
                    this.ensureMediaScanned();
                })
                .onDestroyed(fragment -> this.onDestroyed());

        String initial = this.initialPage == null ? (this.hasLink ? PAGE_DOWNLOAD : PAGE_MEDIA) : this.initialPage;
        if (PAGE_ADMIN.equals(initial) && this.adminPage == null) initial = PAGE_WALLS;

        builder.initialPage(initial)
                .page(PAGE_MEDIA, "narutoloading.media.title", "narutoloading.media.subtitle", this.mediaPage::build)
                .page(PAGE_DOWNLOAD, "narutoloading.download.title", "narutoloading.download.subtitle", this.downloadPage::build)
                .page(PAGE_LOADING, "narutoloading.loading.title", "narutoloading.loading.subtitle", this.loadingPage::build)
                .workbenchPage(PAGE_WALLS, "narutoloading.walls.title", "narutoloading.walls.subtitle", this.wallsPage::build)
                .page(PAGE_GENERAL, "narutoloading.general.title", "narutoloading.general.subtitle", this.generalPage::build);

        AdminWallsPage admin = this.adminPage;
        if (admin != null) builder.workbenchPage(PAGE_ADMIN, "narutoloading.admin.title", "narutoloading.admin.subtitle", admin::build);

        return builder.create(parent);
    }

    public static void remoteChanged() {
        NarutoScreen screen = OPEN;
        if (screen == null) return;

        MuiModApi.postToUiThread(screen.session::reloadPage);
    }

    private void ensureMediaScanned() {
        if (!this.context.media().all().isEmpty()) return;

        this.context.media().refresh(() -> MuiModApi.postToUiThread(() -> {
            if (this.destroyed) return;
            this.session.reloadPage();
        }));
    }

    private void onDestroyed() {
        this.destroyed = true;
        this.downloadPage.onDestroyed();
        this.session.onDestroyed();

        this.host = null;
        if (OPEN == this) OPEN = null;
        FadeCenter.clearPreview();
    }
}
