package me.kall.narutoloading.client.ui.admin;

import icyllis.modernui.core.Context;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.Button;
import icyllis.modernui.widget.LinearLayout;
import icyllis.modernui.widget.TextView;
import me.kall.narutoloading.client.ui.NarutoScreen;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.AdminAuditRequestMessage;
import me.kall.narutoloading.network.message.AdminConfigRequestMessage;
import me.kall.narutoloading.network.message.AdminConfigUpdateMessage;
import me.kall.narutoloading.network.message.AdminWallActionMessage;
import me.kall.narutoloading.network.message.AdminWallPageRequestMessage;
import me.kall.narutoloading.network.message.WallCleanRequestMessage;
import me.kall.narutoloading.network.message.WallRemoveRequestMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import me.kall.narutoui.mui.background.MuiBackground;
import me.kall.narutoui.mui.factory.MuiWidgetFactory;
import me.kall.narutoui.mui.field.MuiTextField;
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
import net.minecraft.resources.ResourceLocation;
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
    private String dimension = "";
    private String lastResult = "";
    private String ownerTarget = "";
    private String auditQuery = "";
    private int page;
    private int pageSize = 50;
    private int total;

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

    public static void configResult(boolean success, @NotNull String message) {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;

        screen.lastResult = (success ? "Saved" : "Rejected") + ": " + message;
        if (!success && message.equals("stale")) screen.requestData();
        screen.reload();
    }

    public static void adminWalls(int page, int size, int total, @NotNull String query, @NotNull String dimension, @NotNull ListTag tags) {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;

        screen.page = page;
        screen.pageSize = Math.max(1, size);
        screen.total = Math.max(0, total);
        screen.query = query;
        screen.dimension = dimension;
        screen.walls.clear();

        for (int index = 0; index < tags.size(); index++) {
            CompoundTag tag = tags.getCompound(index);
            ResourceLocation dimensionId = ResourceLocation.tryParse(tag.getString("Dimension"));
            Wall wall = dimensionId == null ? null : Wall.fromTag(tag, dimensionId);
            if (wall != null) screen.walls.add(wall);
        }

        if (screen.selected != null && !screen.walls.contains(screen.selected)) screen.selected = null;
        screen.refreshList();
        screen.fillDetail();
        screen.reload();
    }

    public static void actionResult(boolean success, @NotNull String message) {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;

        screen.lastResult = (success ? "Done" : "Rejected") + ": " + message;
        screen.requestWalls();
        screen.reload();
    }

    public static void remoteChanged() {
        NarutoAdminScreen screen = OPEN;
        if (screen == null) return;
        screen.requestWalls();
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
        this.requestWalls();
    }

    private void requestWalls() {
        if (Minecraft.getInstance().getConnection() == null) return;
        NarutoNetwork.CHANNEL.sendToServer(new AdminWallPageRequestMessage(this.page, this.pageSize, this.query, this.dimension));
    }

    private void buildOverview(@NotNull MuiSettingsPage page) {
        List<Wall> walls = this.walls;
        int active = 0;
        int owners = 0;

        for (Wall wall : walls) {
            WallTV<?> tv = WallManager.get(wall);
            if (tv != null && tv.isActive()) active++;
            if (wall.settings().owner() != null) owners++;
        }

        int activeCount = active;
        int ownerCount = owners;

        page.shimmerAll()
                .section("narutoloading.admin.overview.status", section -> section
                        .value("narutoloading.admin.overview.walls", Integer.toString(this.total))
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

        page.customLayout(content -> {
            MuiMasterDetail split = new MuiMasterDetail(context, theme)
                    .ratio(0.38F)
                    .emptyDetail("Select a wall");

            MuiLayout master = MuiLayout.column(context, theme).padding(0).spacing(8);

            MuiSearchField search = MuiSearchField.create(context, theme, "Search owner, media or dimension...")
                    .onQuery(value -> {
                        this.query = value;
                        this.page = 0;
                        this.requestWalls();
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

            MuiLayout pager = MuiLayout.row(context, theme).padding(0).spacing(8);
            pager.add(MuiControls.button(context, theme, "Prev", true, view -> {
                if (this.page <= 0) return;
                this.page--;
                this.requestWalls();
            }), MuiControls.fill());
            pager.add(MuiControls.text(context, theme, (this.page + 1) + " / " + Math.max(1, (this.total + this.pageSize - 1) / this.pageSize), 11, theme.onSurfaceVariant()), MuiControls.wrap());
            pager.add(MuiControls.button(context, theme, "Next", true, view -> {
                if ((this.page + 1) * this.pageSize >= this.total) return;
                this.page++;
                this.requestWalls();
            }), MuiControls.fill());
            master.add(pager, MuiControls.fill());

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

        page.section("narutoloading.admin.policy.access", section -> {
            if (!this.lastResult.isBlank()) section.note(this.lastResult);

            section.toggle("allowPlayerBuild", () -> config.getBoolean("allowPlayerBuild"), value -> this.update("allowPlayerBuild", Boolean.toString(value)))
                    .number("playerBuildPermissionLevel", 0, 4, () -> config.getInt("playerBuildPermissionLevel"), value -> this.update("playerBuildPermissionLevel", Integer.toString(value)))
                    .number("opBypassLevel", 0, 4, () -> config.getInt("opBypassLevel"), value -> this.update("opBypassLevel", Integer.toString(value)))
                    .toggle("allowAnyoneEdit", () -> config.getBoolean("allowAnyoneEdit"), value -> this.update("allowAnyoneEdit", Boolean.toString(value)))
                    .toggle("legacyWallsOpen", () -> config.getBoolean("legacyWallsOpen"), value -> this.update("legacyWallsOpen", Boolean.toString(value)))
                    .enabledWhen(() -> this.writeAllowed);
        }).section("narutoloading.admin.policy.limits", section -> section
                .number("maxWallsPerPlayer", 0, 1_000_000, () -> config.getInt("maxWallsPerPlayer"), value -> this.update("maxWallsPerPlayer", Integer.toString(value)))
                .number("maxWallsPerDimension", 0, 1_000_000, () -> config.getInt("maxWallsPerDimension"), value -> this.update("maxWallsPerDimension", Integer.toString(value)))
                .number("buildCooldownTicks", 0, 120_000, () -> config.getInt("buildCooldownTicks"), value -> this.update("buildCooldownTicks", Integer.toString(value)))
                .number("maxUpdatesPerMinute", 1, 100_000, () -> config.getInt("maxUpdatesPerMinute"), value -> this.update("maxUpdatesPerMinute", Integer.toString(value)))
                .enabledWhen(() -> this.writeAllowed))
                .section("narutoloading.admin.policy.rules", section -> section
                        .number("wallMaxSide", 1, 65_536, () -> config.getInt("wallMaxSide"), value -> this.update("wallMaxSide", Integer.toString(value)))
                        .number("wallMaxArea", 1, 65_536, () -> config.getInt("wallMaxArea"), value -> this.update("wallMaxArea", Integer.toString(value)))
                        .number("editDistance", 1, 65_536, () -> config.getInt("editDistance"), value -> this.update("editDistance", Integer.toString(value)))
                        .textField("wallBlocks", () -> config.getString("wallBlocks"), value -> this.update("wallBlocks", value))
                        .textField("builderItem", () -> config.getString("builderItem"), value -> this.update("builderItem", value))
                        .textField("allowedDimensions", () -> config.getString("allowedDimensions"), value -> this.update("allowedDimensions", value))
                        .textField("blockedDimensions", () -> config.getString("blockedDimensions"), value -> this.update("blockedDimensions", value))
                        .enabledWhen(() -> this.writeAllowed))
                .section("narutoloading.admin.policy.sync", section -> section
                        .number("syncWallsPerPage", 1, 1024, () -> config.getInt("syncWallsPerPage"), value -> this.update("syncWallsPerPage", Integer.toString(value)))
                        .toggle("auditLog", () -> config.getBoolean("auditLog"), value -> this.update("auditLog", Boolean.toString(value)))
                        .enabledWhen(() -> this.writeAllowed));
    }

    private void update(@NotNull String key, @NotNull String value) {
        if (!this.writeAllowed) return;

        CompoundTag config = this.config;
        if (config == null) return;

        this.lastResult = "Saving " + key + "...";
        NarutoNetwork.CHANNEL.sendToServer(new AdminConfigUpdateMessage(key, value, config.getInt("Version")));
        this.reload();
    }

    private void buildAudit(@NotNull MuiSettingsPage page) {
        page.shimmerAll();

        String filter = this.auditQuery.trim().toLowerCase(Locale.ROOT);
        List<String> lines = new ArrayList<>();

        for (int index = 0; index < this.audit.size(); index++) {
            CompoundTag tag = this.audit.getCompound(index);
            String line = (tag.getBoolean("Success") ? "OK  " : "DENY  ") + tag.getString("Action") + "  " + tag.getString("Actor") + "  " + tag.getString("Position") + "  " + tag.getString("Reason");
            if (filter.isEmpty() || line.toLowerCase(Locale.ROOT).contains(filter)) lines.add(line);
        }

        page.section("narutoloading.admin.audit.recent", section -> {
            section.textField("Filter", () -> this.auditQuery, value -> {
                this.auditQuery = value;
                this.reload();
            });

            if (lines.isEmpty()) {
                section.note(this.auditQuery.isBlank() ? "No audit entries yet." : "No matching audit entries.");
                return;
            }

            for (String line : lines) section.text(line);
        });
    }

    private void buildAbout(@NotNull MuiSettingsPage page) {
        page.shimmerAll().section("narutoloading.admin.about.info", section -> section
                .value("narutoloading.admin.about.protocol", NarutoNetwork.PROTOCOL_VERSION)
                .value("narutoloading.admin.about.permission", this.writeAllowed ? "Edit" : "View")
                .note("Policy editing and wall ownership/teleport actions are available to server administrators."));
    }

    private void refreshList() {
        MuiLazyList<Wall> list = this.wallList;
        if (list == null) return;
        list.items(List.copyOf(this.walls));
        list.selected(this.selected);
    }

    private void selectWall(@NotNull Wall wall) {
        this.selected = wall;
        this.ownerTarget = "";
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

        MuiTextField target = MuiTextField.create(context, theme, this.ownerTarget).hint("Player name").onChange(value -> this.ownerTarget = value);
        detail.add(target, MuiControls.fill());

        MuiLayout adminActions = MuiLayout.row(context, theme).padding(0).spacing(8);

        Button transfer = MuiControls.button(context, theme, "Transfer owner", true, view -> this.sendAction("chown", wall, this.ownerTarget));
        Button teleport = MuiControls.button(context, theme, "Teleport", true, view -> this.sendAction("teleport", wall, ""));
        transfer.setEnabled(this.writeAllowed);
        teleport.setEnabled(this.writeAllowed);

        adminActions.add(transfer, MuiControls.fill());
        adminActions.add(teleport, MuiControls.fill());
        detail.add(adminActions, MuiControls.fill());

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

    private void sendAction(@NotNull String action, @NotNull Wall wall, @NotNull String target) {
        if (!this.writeAllowed) return;
        NarutoNetwork.CHANNEL.sendToServer(new AdminWallActionMessage(action, wall.toLongArray(), wall.identity().dimension().toString(), target.trim()));
    }

    private void reload() {
        MuiScreenHost host = this.host;
        if (host != null) host.reloadCurrentPage();
    }
}
