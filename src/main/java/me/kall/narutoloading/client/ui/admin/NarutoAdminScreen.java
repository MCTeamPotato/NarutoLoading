package me.kall.narutoloading.client.ui.admin;

import icyllis.modernui.core.Context;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.LinearLayout;
import icyllis.modernui.widget.TextView;
import me.kall.narutoloading.client.ui.NarutoScreen;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.AdminAuditRequestMessage;
import me.kall.narutoloading.network.message.AdminConfigRequestMessage;
import me.kall.narutoloading.network.message.WallCleanRequestMessage;
import me.kall.narutoloading.network.message.WallRemoveRequestMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import me.kall.narutoui.mui.background.MuiBackground;
import me.kall.narutoui.mui.factory.MuiWidgetFactory;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.layout.MuiLayout;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.screen.MuiSettingsScreen;
import me.kall.narutoui.mui.theme.MuiTheme;
import me.kall.narutoui.mui.widget.MuiLazyList;
import me.kall.narutoui.mui.widget.MuiLogo;
import me.kall.narutoui.mui.widget.MuiMasterDetail;
import me.kall.narutoui.mui.widget.MuiSearchField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class NarutoAdminScreen {
    private static @Nullable NarutoAdminScreen OPEN;

    private final boolean writeAllowed;
    private final List<Wall> walls = new ArrayList<>();

    private @Nullable MuiScreenHost host;
    private @Nullable MuiLazyList<Wall> wallList;
    private @Nullable MuiLayout detailView;
    private @Nullable MuiTheme theme;
    private @Nullable CompoundTag config;
    private ListTag audit = new ListTag();
    private @Nullable Wall selected;
    private String query = "";

    private NarutoAdminScreen(boolean writeAllowed) {
        this.writeAllowed = writeAllowed;
    }

    public static @NotNull Screen create(@Nullable Screen parent, boolean writeAllowed) {
        NarutoAdminScreen screen = new NarutoAdminScreen(writeAllowed);
        OPEN = screen;
        return screen.build(parent);
    }

    public static void config(@NotNull CompoundTag tag) {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;
        screen.config = tag;
        screen.reload();
    }

    public static void audit(@NotNull ListTag entries) {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;
        screen.audit = entries;
        screen.reload();
    }

    public static void remoteChanged() {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;
        screen.refreshWalls();
        screen.reload();
    }

    private @NotNull Screen build(@Nullable Screen parent) {
        return MuiSettingsScreen.builder("NarutoLoading Admin")
                .subtitle("narutoloading.admin.subtitle")
                .widgetFactory(MuiWidgetFactory.shimmer())
                .background(MuiBackground.transparent())
                .themeProvider(MuiTheme::modern)
                .railHeader((context, theme) -> MuiLogo.create(context, theme, "A"))
                .initialPage("narutoloading.admin.nav.overview")
                .page("narutoloading.admin.nav.overview", "narutoloading.admin.overview.title", "narutoloading.admin.overview.subtitle", this::buildOverview)
                .page("narutoloading.admin.nav.walls", "narutoloading.admin.walls.title", "narutoloading.admin.walls.subtitle", this::buildWalls)
                .page("narutoloading.admin.nav.policy", "narutoloading.admin.policy.title", "narutoloading.admin.policy.subtitle", this::buildPolicy)
                .page("narutoloading.admin.nav.audit", "narutoloading.admin.audit.title", "narutoloading.admin.audit.subtitle", this::buildAudit)
                .page("narutoloading.admin.nav.about", "narutoloading.admin.about.title", "narutoloading.admin.about.subtitle", this::buildAbout)
                .onCreated(fragment -> {
                    this.host = fragment;
                    this.requestData();
                })
                .onDestroyed(fragment -> {
                    this.host = null;
                    if (OPEN == this) OPEN = null;
                })
                .create(parent);
    }

    private void requestData() {
        if (Minecraft.getInstance().getConnection() == null) return;
        NarutoNetwork.CHANNEL.sendToServer(new AdminConfigRequestMessage());
        NarutoNetwork.CHANNEL.sendToServer(new AdminAuditRequestMessage());
    }

    private void buildOverview(@NotNull MuiSettingsPage page) {
        this.refreshWalls();

        List<Wall> walls = this.walls;
        int active = 0;
        int owners = 0;

        for (Wall wall : walls) {
            WallTV<?> tv = WallManager.get(wall);
            if (tv != null && tv.isActive()) active++;
            if (wall.settings().owner() != null) owners++;
        }

        int total = walls.size();
        int activeCount = active;
        int ownerCount = owners;

        page.shimmerAll()
                .section("narutoloading.admin.overview.status", section -> section
                        .value("narutoloading.admin.overview.walls", Integer.toString(total))
                        .value("narutoloading.admin.overview.active", Integer.toString(activeCount))
                        .value("narutoloading.admin.overview.owners", Integer.toString(ownerCount))
                        .value("narutoloading.admin.overview.permission", this.writeAllowed ? "Edit" : "View")
                        .value("narutoloading.admin.overview.config", this.config == null ? "Waiting for server" : "Loaded"))
                .section("narutoloading.admin.overview.commands", section -> section
                        .text("/narutoloading admin")
                        .text("/narutoloading wall list")
                        .text("/narutoloading wall info <pos>")
                        .text("/narutoloading config reload"));
    }

    private void buildWalls(@NotNull MuiSettingsPage page) {
        Context context = page.context().context();
        MuiTheme theme = page.theme();
        this.theme = theme;
        this.refreshWalls();

        page.customLayout(content -> {
            MuiMasterDetail split = new MuiMasterDetail(context, theme)
                    .ratio(0.38F)
                    .emptyDetail("Select a wall");

            MuiLayout master = MuiLayout.column(context, theme).padding(0).spacing(8);

            MuiSearchField search = MuiSearchField.create(context, theme, "Search owner, media or dimension...")
                    .onQuery(value -> {
                        this.query = value;
                        this.refreshList();
                    });
            master.add(search, new LinearLayout.LayoutParams(MuiControls.MATCH, MuiControls.WRAP));

            MuiLazyList<Wall> list = new MuiLazyList<>(context, theme);
            list.rowFactory(rowContext -> {
                TextView row = MuiControls.text(rowContext, theme, "", 12, theme.onSurface());
                row.setPadding(MuiControls.dp(rowContext, 8), MuiControls.dp(rowContext, 6), MuiControls.dp(rowContext, 8), MuiControls.dp(rowContext, 6));
                return row;
            });
            list.rowBinder((row, wall, isSelected) -> {
                TextView text = (TextView) row;
                text.setText(this.label(wall));
                text.setTextColor(isSelected ? theme.primary() : theme.onSurface());
            });
            list.onRowClicked(this::selectWall);
            master.add(list, MuiControls.fill());

            this.wallList = list;
            split.master(master);

            this.detailView = MuiLayout.column(context, theme).padding(12).spacing(8);
            split.detail(this.detailView);

            content.add(split, new LinearLayout.LayoutParams(MuiControls.MATCH, MuiControls.dp(context, 420)));
            this.refreshList();
            this.fillDetail();
        });
    }

    private void buildPolicy(@NotNull MuiSettingsPage page) {
        page.shimmerAll();

        CompoundTag config = this.config;

        if (config == null) {
            page.section("narutoloading.admin.policy.title", section -> section.note("Waiting for server configuration..."));
            return;
        }

        page.section("narutoloading.admin.policy.access", section -> section
                .value("allowPlayerBuild", String.valueOf(config.getBoolean("allowPlayerBuild")))
                .value("playerBuildPermissionLevel", String.valueOf(config.getInt("playerBuildPermissionLevel")))
                .value("opBypassLevel", String.valueOf(config.getInt("opBypassLevel")))
                .value("allowAnyoneEdit", String.valueOf(config.getBoolean("allowAnyoneEdit")))
                .value("legacyWallsOpen", String.valueOf(config.getBoolean("legacyWallsOpen"))))
                .section("narutoloading.admin.policy.limits", section -> section
                        .value("maxWallsPerPlayer", String.valueOf(config.getInt("maxWallsPerPlayer")))
                        .value("maxWallsPerDimension", String.valueOf(config.getInt("maxWallsPerDimension")))
                        .value("buildCooldownTicks", String.valueOf(config.getInt("buildCooldownTicks")))
                        .value("maxUpdatesPerMinute", String.valueOf(config.getInt("maxUpdatesPerMinute"))))
                .section("narutoloading.admin.policy.rules", section -> section
                        .value("wallMaxSide", String.valueOf(config.getInt("wallMaxSide")))
                        .value("wallMaxArea", String.valueOf(config.getInt("wallMaxArea")))
                        .value("editDistance", String.valueOf(config.getInt("editDistance")))
                        .value("wallBlocks", config.getString("wallBlocks"))
                        .value("builderItem", config.getString("builderItem")))
                .section("narutoloading.admin.policy.sync", section -> section
                        .value("syncWallsPerPage", String.valueOf(config.getInt("syncWallsPerPage")))
                        .value("auditLog", String.valueOf(config.getBoolean("auditLog"))));
    }

    private void buildAudit(@NotNull MuiSettingsPage page) {
        page.shimmerAll();

        List<String> lines = new ArrayList<>();
        for (int index = 0; index < this.audit.size(); index++) {
            CompoundTag tag = this.audit.getCompound(index);
            lines.add((tag.getBoolean("Success") ? "OK  " : "DENY  ") + tag.getString("Action") + "  " + tag.getString("Actor") + "  " + tag.getString("Position") + "  " + tag.getString("Reason"));
        }

        page.section("narutoloading.admin.audit.recent", section -> {
            if (lines.isEmpty()) {
                section.note("No audit entries yet.");
                return;
            }

            for (String line : lines) section.text(line);
        });
    }

    private void buildAbout(@NotNull MuiSettingsPage page) {
        page.shimmerAll().section("narutoloading.admin.about.info", section -> section
                .value("narutoloading.admin.about.protocol", NarutoNetwork.PROTOCOL_VERSION)
                .value("narutoloading.admin.about.permission", this.writeAllowed ? "Edit" : "View")
                .note("This screen is read-only in the current build. Server policy editing and ownership transfer are the next P2.1 slice."));
    }

    private void refreshWalls() {
        this.walls.clear();
        for (WallTV<?> tv : WallManager.list()) this.walls.add(tv.wall);
        this.walls.sort(Comparator.comparing((Wall wall) -> wall.identity().dimension().toString()).thenComparing(wall -> wall.identity().id()));
        if (this.selected != null && !this.walls.contains(this.selected)) this.selected = null;
        this.refreshList();
    }

    private void refreshList() {
        MuiLazyList<Wall> list = this.wallList;
        if (list == null) return;
        list.items(this.filtered());
        list.selected(this.selected);
    }

    private @NotNull List<Wall> filtered() {
        String text = this.query.trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) return List.copyOf(this.walls);

        List<Wall> result = new ArrayList<>();
        for (Wall wall : this.walls) {
            String owner = wall.settings().owner() == null ? "legacy" : wall.settings().owner().toString();
            String haystack = (wall.settings().media() + " " + wall.identity().dimension() + " " + owner + " " + wall.identity().leftBottom().toShortString()).toLowerCase(Locale.ROOT);
            if (haystack.contains(text)) result.add(wall);
        }

        return result;
    }

    private void selectWall(@NotNull Wall wall) {
        this.selected = wall;
        MuiLazyList<Wall> list = this.wallList;
        if (list != null) list.selected(wall);
        this.fillDetail();
    }

    private void fillDetail() {
        MuiLayout detail = this.detailView;
        MuiTheme theme = this.theme;
        if (detail == null || theme == null) return;

        Context context = detail.getContext();
        detail.removeAllViews();

        Wall wall = this.selected;
        if (wall == null) {
            detail.add(MuiControls.text(context, theme, "Select a wall to inspect it.", 13, theme.onSurfaceVariant()));
            return;
        }

        detail.add(MuiControls.text(context, theme, "Wall " + wall.identity().id(), 16, theme.onSurface()));
        detail.add(MuiControls.text(context, theme, "Owner: " + owner(wall) + "   Dimension: " + wall.identity().dimension(), 12, theme.onSurfaceVariant()));
        detail.add(MuiControls.text(context, theme, wall.identity().leftBottom().toShortString() + " -> " + wall.identity().rightBottom().toShortString() + "   " + wall.shape().widthX() + "x" + wall.shape().widthY(), 12, theme.onSurfaceVariant()));
        detail.add(MuiControls.text(context, theme, "Media: " + (wall.settings().media().isBlank() ? "<library>" : wall.settings().media()) + "   Volume: " + Math.round(wall.settings().volume() * 100.0F) + "%   Glow: " + wall.settings().light(), 12, theme.onSurfaceVariant()));

        MuiLayout actions = MuiLayout.row(context, theme).padding(0).spacing(8);
        actions.add(MuiControls.button(context, theme, "Open editor", true, view -> this.openEditor(wall)), MuiControls.fill());
        actions.add(MuiControls.button(context, theme, "Remove", true, view -> this.confirmRemove(wall)), MuiControls.fill());
        actions.add(MuiControls.button(context, theme, "Clear", true, view -> this.confirmClean(wall)), MuiControls.fill());
        detail.add(actions, MuiControls.fill());

        if (!this.writeAllowed) detail.add(MuiControls.text(context, theme, "Read-only administrator.", 10, theme.error()));
    }

    private @NotNull String owner(@NotNull Wall wall) {
        UUID owner = wall.settings().owner();
        return owner == null ? "legacy / server" : owner.toString().substring(0, 8);
    }

    private @NotNull String label(@NotNull Wall wall) {
        WallTV<?> tv = WallManager.get(wall);
        String state = tv != null && tv.isActive() ? "active" : "dormant";
        return wall.settings().media().isBlank() ? "<library>  " + state : wall.settings().media() + "  " + state + "  " + wall.shape().widthX() + "x" + wall.shape().widthY();
    }

    private void openEditor(@NotNull Wall wall) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(NarutoScreen.createForWall(minecraft.screen, wall));
    }

    private void confirmRemove(@NotNull Wall wall) {
        MuiScreenHost host = this.host;
        if (host == null) return;

        MuiDialog.confirm(host, "Remove wall", "Delete this wall definition? The frame blocks stay.", "Remove", () -> this.remove(wall), "Cancel", null);
    }

    private void confirmClean(@NotNull Wall wall) {
        MuiScreenHost host = this.host;
        if (host == null) return;

        MuiDialog.confirm(host, "Clear wall", "Destroy every block inside the frame except the border.", "Clear", () -> this.clean(wall), "Cancel", null);
    }

    private void remove(@NotNull Wall wall) {
        NarutoNetwork.CHANNEL.sendToServer(new WallRemoveRequestMessage(wall));
    }

    private void clean(@NotNull Wall wall) {
        NarutoNetwork.CHANNEL.sendToServer(new WallCleanRequestMessage(wall));
    }

    private void reload() {
        MuiScreenHost host = this.host;
        if (host != null) host.reloadCurrentPage();
    }
}
