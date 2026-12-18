package me.kall.narutoloading.client.ui;

import icyllis.modernui.core.Context;
import icyllis.modernui.view.View;
import icyllis.modernui.widget.LinearLayout;
import icyllis.modernui.widget.TextView;
import me.kall.narutoloading.client.ui.util.MouseHold;
import me.kall.narutoloading.client.ui.util.SaveDebouncer;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.*;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import me.kall.narutoui.mui.choice.MuiOption;
import me.kall.narutoui.mui.layout.MuiControls;
import me.kall.narutoui.mui.layout.MuiLayout;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.theme.MuiTheme;
import me.kall.narutoui.mui.widget.MuiLazyList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 管理员墙体管理页：左侧墙列表，右侧详情与处置动作。所有写操作仍由服务端复核。
 */
final class AdminWallsPage implements SettingsPageBuilder {
    private static final int LIST_HEIGHT_DP = 360;
    private static final int SESSION_LIMIT = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    enum Sort {
        DISTANCE,
        AREA,
        CREATED,
        OWNER,
        MEDIA
    }

    private final NarutoScreen screen;
    private final NarutoContext context;
    private final SaveDebouncer saver = new SaveDebouncer();
    private final LinkedList<String> session = new LinkedList<>();

    private String search = "";
    private Sort sort = Sort.DISTANCE;
    private @Nullable Wall selected;
    private @Nullable MuiTheme rowTheme;
    private String pendingMedia = "";
    private float pendingVolume = 1.0F;
    private boolean dirty;

    AdminWallsPage(@NotNull NarutoScreen screen, @NotNull NarutoContext context) {
        this.screen = screen;
        this.context = context;
    }

    @Override
    public void build(@NotNull MuiSettingsPage page) {
        page.shimmerAll();
        this.saver.anchor(page.context().content());

        MuiTheme theme = page.theme();
        this.rowTheme = theme;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (!ClientWallPolicy.isAdmin() || level == null || minecraft.getConnection() == null || !NarutoNetwork.CHANNEL.isRemotePresent(minecraft.getConnection().getConnection())) {
            page.section("narutoloading.admin.unavailable", section -> section
                    .note("narutoloading.admin.unavailable", "narutoloading.admin.unavailable.desc"));
            return;
        }

        List<Wall> walls = this.filtered(this.sorted(this.walls(level)));
        this.resolveSelection(walls);
        Wall wall = this.selected;

        page.section("narutoloading.admin.tools", section -> section
                .textField("narutoloading.admin.search", "narutoloading.admin.search.desc", this.search, value -> {
                    this.search = value;
                    this.reload();
                })
                .dropdown("narutoloading.admin.sort", sorts(), this.sort, value -> {
                    this.sort = value;
                    this.reload();
                })
                .button("narutoloading.admin.refresh", true, this::refresh)
                .value("narutoloading.admin.count.title", Integer.toString(walls.size())));

        page.section("narutoloading.admin.list", section -> section.customLayout(area -> this.list(area, theme, walls)));

        if (wall != null) this.detail(page, wall);

        page.section("narutoloading.admin.session", section -> {
            if (this.session.isEmpty()) {
                section.description("narutoloading.admin.session.none");
                return;
            }

            for (String entry : this.session) section.note(entry);
        });

        if (this.dirty) this.markDirty();
    }

    void destroy() {
        if (this.dirty) this.send();
    }

    private void list(@NotNull MuiLayout area, @NotNull MuiTheme theme, @NotNull List<Wall> walls) {
        Context context = area.getContext();

        if (walls.isEmpty()) {
            area.text(I18n.get("narutoloading.admin.noResult"), 12, theme.onSurfaceVariant());
            return;
        }

        MuiLazyList<Wall> list = new MuiLazyList<>(context, theme);
        list.rowFactory(ctx -> this.row(ctx, theme))
                .rowBinder(this::bind)
                .items(walls)
                .selected(this.selected)
                .onRowClicked(this::select);

        LinearLayout.LayoutParams params = MuiControls.fill();
        params.height = MuiControls.dp(context, LIST_HEIGHT_DP);
        area.add(list, params);
    }

    private @NotNull View row(@NotNull Context context, @NotNull MuiTheme theme) {
        LinearLayout row = MuiControls.column(context);
        row.setPadding(MuiControls.dp(context, 8), MuiControls.dp(context, 6), MuiControls.dp(context, 8), MuiControls.dp(context, 6));

        TextView title = MuiControls.text(context, theme, "", 13, theme.onSurface());
        title.setSingleLine(true);
        TextView detail = MuiControls.text(context, theme, "", 11, theme.onSurfaceVariant());
        detail.setSingleLine(true);

        row.addView(title, MuiControls.fill());
        row.addView(detail, MuiControls.fill());
        return row;
    }

    private void bind(@NotNull View row, @NotNull Wall wall, boolean selected) {
        if (!(row instanceof LinearLayout layout) || layout.getChildCount() < 2) return;

        MuiTheme theme = this.rowTheme;
        String media = wall.media().isBlank() ? I18n.get("narutoloading.walls.media.follow") : wall.media();
        String title = wall.leftBottom().toShortString() + "  " + wall.shape().faceWidth() + "×" + wall.shape().faceHeight()
                + "  " + Math.round(WallManager.distanceTo(wall)) + "m";
        String detail = I18n.get("narutoloading.admin.owner") + ": " + owner(wall) + "   " + media;

        TextView titleView = (TextView) layout.getChildAt(0);
        titleView.setText(selected ? "● " + title : title);
        if (theme != null) titleView.setTextColor(selected ? theme.primary() : theme.onSurface());
        ((TextView) layout.getChildAt(1)).setText(detail);
    }

    private void detail(@NotNull MuiSettingsPage page, @NotNull Wall wall) {
        page.section("narutoloading.admin.detail", section -> {
            section.description("narutoloading.walls.position", describe(wall))
                    .description("narutoloading.admin.owner", owner(wall))
                    .description("narutoloading.admin.created", time(wall.settings().createdAt()))
                    .description("narutoloading.admin.updatedBy", updatedBy(wall))
                    .value("narutoloading.admin.area", Integer.toString(wall.shape().areaInvolved().size()));

            List<MuiOption<String>> options = new ArrayList<>();
            options.add(MuiOption.of("", I18n.get("narutoloading.walls.media.follow")));
            for (MediaRepository.Media media : this.context.media().all()) options.add(MuiOption.of(media.name(), media.name()));

            section.dropdown("narutoloading.walls.media", "narutoloading.walls.media.desc", options, this.pendingMedia, value -> {
                        this.pendingMedia = value;
                        this.markDirty();
                    })
                    .enabledWhen(() -> ClientWallPolicy.canEdit(wall))
                    .slider("narutoloading.walls.volume", "narutoloading.walls.volume.desc", 0, 200, () -> Math.round(this.pendingVolume * 100.0F), value -> {
                        this.pendingVolume = value / 100.0F;
                        this.markDirty();
                    }, value -> value + "%")
                    .enabledWhen(() -> ClientWallPolicy.canEdit(wall));

            section.button("narutoloading.admin.teleport", true, () -> this.teleport(wall))
                    .button("narutoloading.admin.copy", false, () -> this.copy(wall))
                    .button("narutoloading.admin.claim", false, () -> this.claim(wall))
                    .enabledWhen(() -> wall.settings().owner() == null)
                    .button("narutoloading.walls.clean", false, () -> this.clean(wall))
                    .enabledWhen(() -> ClientWallPolicy.canClean(wall))
                    .button("narutoloading.walls.remove", false, () -> this.remove(wall))
                    .enabledWhen(() -> ClientWallPolicy.canEdit(wall));
        });
    }

    private void select(@NotNull Wall wall) {
        if (wall == this.selected) return;

        this.send();
        this.selected = wall;
        this.pendingMedia = wall.media();
        this.pendingVolume = wall.volume();
        this.dirty = false;

        this.reload();
    }

    private void resolveSelection(@NotNull List<Wall> walls) {
        Wall target = this.selected;
        if (target == null) target = crosshair(walls);
        if (target != null && !walls.contains(target)) target = null;
        if (target == null && !walls.isEmpty()) target = walls.get(0);

        if (target == this.selected) return;

        this.selected = target;
        this.pendingMedia = target == null ? "" : target.media();
        this.pendingVolume = target == null ? 1.0F : target.volume();
        this.dirty = false;
    }

    private void markDirty() {
        Wall wall = this.selected;
        if (wall != null && !ClientWallPolicy.canEdit(wall)) return;

        this.dirty = true;
        this.saver.schedule(this::saveWhenReleased);
    }

    /**
     * 鼠标左键仍在按住/拖动时（例如正在拖音量滑杆）不提交，等松手后再排一次保存。
     */
    private void saveWhenReleased() {
        if (MouseHold.leftDown()) {
            this.markDirty();
            return;
        }

        this.send();
    }

    private void send() {
        Wall wall = this.selected;
        if (wall == null || !this.dirty) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) return;

        Wall updated = Wall.fromCorners(wall.toLongArray(), wall.dimension());
        if (updated == null) return;

        updated.settings().media(this.pendingMedia);
        updated.settings().volume(this.pendingVolume);

        this.dirty = false;
        NarutoNetwork.CHANNEL.sendToServer(new WallUpdateMessage(updated));
        this.log(I18n.get("narutoloading.admin.log.saved"), false);
        this.screen.status(I18n.get("narutoloading.status.wallSaved"));
    }

    private void teleport(@NotNull Wall wall) {
        NarutoNetwork.CHANNEL.sendToServer(new WallTeleportRequestMessage(wall));
        this.log(I18n.get("narutoloading.admin.log.teleport"), true);
        this.screen.status(I18n.get("narutoloading.admin.teleport"));
    }

    private void copy(@NotNull Wall wall) {
        BlockPos pos = wall.leftBottom();
        Minecraft.getInstance().keyboardHandler.setClipboard(pos.getX() + " " + pos.getY() + " " + pos.getZ());
        this.screen.status(I18n.get("narutoloading.admin.copy.done"));
    }

    private void claim(@NotNull Wall wall) {
        MuiScreenHost host = this.screen.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.admin.claim"),
                I18n.get("narutoloading.admin.claim.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    this.send();
                    NarutoNetwork.CHANNEL.sendToServer(new WallClaimRequestMessage(wall));
                    this.log(I18n.get("narutoloading.admin.log.claim"), true);
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }

    private void clean(@NotNull Wall wall) {
        MuiScreenHost host = this.screen.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.walls.clean.title"),
                I18n.get("narutoloading.walls.clean.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    this.send();
                    NarutoNetwork.CHANNEL.sendToServer(new WallCleanRequestMessage(wall));
                    this.log(I18n.get("narutoloading.admin.log.clean"), true);
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }

    private void remove(@NotNull Wall wall) {
        MuiScreenHost host = this.screen.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.walls.remove.title"),
                I18n.get("narutoloading.walls.remove.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    this.selected = null;
                    this.dirty = false;
                    NarutoNetwork.CHANNEL.sendToServer(new WallRemoveRequestMessage(wall));
                    this.log(I18n.get("narutoloading.admin.log.remove"), true);
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }

    private void refresh() {
        this.reload();
        this.screen.status(I18n.get("narutoloading.admin.refresh"));
    }

    private void reload() {
        icyllis.modernui.mc.MuiModApi.postToUiThread(this.screen::reloadPage);
    }

    private void log(@NotNull String action, boolean refresh) {
        Instant now = Instant.now();
        String time = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(now);

        this.session.addFirst(time + "  " + action);
        while (this.session.size() > SESSION_LIMIT) this.session.removeLast();

        if (refresh) this.reload();
    }

    private @NotNull List<Wall> walls(@NotNull ClientLevel level) {
        List<Wall> walls = new ArrayList<>();
        for (WallTV<?> tv : WallManager.getIn(level.dimension().location())) walls.add(tv.wall);
        return walls;
    }

    private @NotNull List<Wall> sorted(@NotNull List<Wall> walls) {
        Comparator<Wall> comparator = switch (this.sort) {
            case AREA -> Comparator.comparingInt((Wall wall) -> wall.shape().areaInvolved().size());
            case CREATED -> Comparator.comparingLong((Wall wall) -> wall.settings().createdAt());
            case OWNER -> Comparator.comparing((Wall wall) -> {
                String owner = wall.settings().owner();
                return owner == null ? "" : owner;
            });
            case MEDIA -> Comparator.comparing(Wall::media);
            default -> Comparator.comparingDouble(WallManager::distanceTo);
        };

        walls.sort(comparator);
        return walls;
    }

    private @NotNull List<Wall> filtered(@NotNull List<Wall> walls) {
        String query = this.search.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return walls;

        List<Wall> result = new ArrayList<>();
        for (Wall wall : walls) {
            String haystack = (wall.media() + " " + owner(wall) + " " + wall.leftBottom().getX() + " " + wall.leftBottom().getZ()).toLowerCase(Locale.ROOT);
            if (haystack.contains(query)) result.add(wall);
        }

        return result;
    }

    private static @NotNull String owner(@NotNull Wall wall) {
        String name = ClientWallPolicy.ownerName(wall);
        if (name != null) return name;

        String owner = wall.settings().owner();
        if (owner == null) return I18n.get("narutoloading.admin.owner.legacy");
        return owner.length() <= 8 ? owner : owner.substring(0, 8);
    }

    private static @NotNull String updatedBy(@NotNull Wall wall) {
        String updatedBy = wall.settings().updatedBy();
        if (updatedBy == null) return "—";
        String name = ClientWallPolicy.ownerName(wall);
        return name == null ? (updatedBy.length() <= 8 ? updatedBy : updatedBy.substring(0, 8)) : name;
    }

    private static @NotNull String time(long millis) {
        return millis <= 0L ? "—" : TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    private static @NotNull String describe(@NotNull Wall wall) {
        BlockPos pos = wall.leftBottom();
        return wall.shape().faceWidth() + "×" + wall.shape().faceHeight() + " · " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private static @NotNull List<MuiOption<Sort>> sorts() {
        List<MuiOption<Sort>> options = new ArrayList<>();
        options.add(MuiOption.of(Sort.DISTANCE, I18n.get("narutoloading.admin.sort.distance")));
        options.add(MuiOption.of(Sort.AREA, I18n.get("narutoloading.admin.sort.area")));
        options.add(MuiOption.of(Sort.CREATED, I18n.get("narutoloading.admin.sort.created")));
        options.add(MuiOption.of(Sort.OWNER, I18n.get("narutoloading.admin.sort.owner")));
        options.add(MuiOption.of(Sort.MEDIA, I18n.get("narutoloading.admin.sort.media")));
        return options;
    }

    private static @Nullable Wall crosshair(@NotNull List<Wall> walls) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return null;

        var eye = minecraft.player.getEyePosition(minecraft.getPartialTick());
        var view = minecraft.player.getViewVector(minecraft.getPartialTick());

        Wall target = null;
        double best = Double.MAX_VALUE;

        for (Wall wall : walls) {
            var intersection = me.kall.narutoloading.wall.geometry.WallGeometry.getIntersection(eye, view, wall);
            if (intersection == null) continue;

            double distance = eye.distanceToSqr(intersection);
            if (distance < best) {
                best = distance;
                target = wall;
            }
        }

        return target;
    }
}
