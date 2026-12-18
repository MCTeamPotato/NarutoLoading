package me.kall.narutoloading.client.ui.page;

import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.client.ui.wall.WallCatalog;
import me.kall.narutoloading.client.ui.wall.WallDescribe;
import me.kall.narutoloading.client.ui.wall.WallEditor;
import me.kall.narutoloading.client.ui.wall.WallListPanel;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoui.mui.choice.MuiOption;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.screen.MuiWorkbenchPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * Server-wide wall management: browse, filter and act on any wall in the dimension.
 *
 * <p>Shares the list, the metadata rows and the action rows with the regular wall page, so only the
 * filter toolbar, the audit rows and the session log are admin-specific.
 */
public final class AdminWallsPage {
    private static final int SESSION_LIMIT = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    enum Sort {
        DISTANCE,
        AREA,
        CREATED,
        OWNER,
        MEDIA
    }

    private final NarutoUiSession session;
    private final WallEditor editor;
    private final LinkedList<String> sessionLog = new LinkedList<>();

    private String search = "";
    private Sort sort = Sort.DISTANCE;
    private @Nullable Wall selected;

    public AdminWallsPage(@NotNull NarutoContext context, @NotNull NarutoUiSession session) {
        this.session = session;
        this.editor = new WallEditor(session, this::record);
    }

    public void build(@NotNull MuiWorkbenchPage page) {
        page.shimmerAll();

        if (!ClientWallPolicy.isAdmin() || !WallCatalog.available() || !this.connected()) {
            page.full(pane -> pane.page().section("narutoloading.admin.unavailable", section -> section
                    .note("narutoloading.admin.unavailable", "narutoloading.admin.unavailable.desc")));
            return;
        }

        List<Wall> walls = this.filtered(this.sorted(WallCatalog.byDistance()));
        Wall wall = WallCatalog.resolve(this.selected, walls);
        this.selected = wall;

        page.split(0.4F,
                master -> {
                    master.page().section("narutoloading.admin.tools", section -> section
                            .textField("narutoloading.admin.search", "narutoloading.admin.search.desc", this.search, value -> {
                                this.search = value;
                                this.session.reloadPage();
                            })
                            .dropdown("narutoloading.admin.sort", sorts(), this.sort, value -> {
                                this.sort = value;
                                this.session.reloadPage();
                            })
                            .button("narutoloading.admin.refresh", true, this::refresh)
                            .value("narutoloading.admin.count.title", Integer.toString(walls.size())));

                    master.page().section("narutoloading.admin.list", section -> {
                        if (walls.isEmpty()) {
                            section.note("narutoloading.admin.noResult");
                            return;
                        }

                        section.customLayout(row -> row.add(
                                WallListPanel.create(row.getContext(), row.theme(), walls, wall, this::select),
                                WallListPanel.params(row.getContext(), 0.6F)));
                    });
                },
                detail -> {
                    if (wall != null) {
                        detail.page().section("narutoloading.admin.detail", section -> {
                            this.editor.summary(section, wall, true);
                            this.editor.edit(section, wall);
                            this.editor.actions(section, wall, true, () -> this.selected = null);
                        });
                    } else {
                        detail.page().section("narutoloading.admin.detail", section -> section
                                .note("narutoloading.admin.noResult"));
                    }

                    this.log(detail.page());
                });
    }

    private boolean connected() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getConnection() != null && NarutoNetwork.CHANNEL.isRemotePresent(minecraft.getConnection().getConnection());
    }

    private void select(@NotNull Wall wall) {
        if (wall == this.selected) return;

        this.selected = wall;
        this.session.reloadPage();
    }

    private void refresh() {
        this.session.reloadPage();
        this.session.flash(I18n.get("narutoloading.admin.refresh"), false);
    }

    private void log(@NotNull MuiSettingsPage page) {
        page.section("narutoloading.admin.session", section -> {
            if (this.sessionLog.isEmpty()) {
                section.description("narutoloading.admin.session.none");
                return;
            }

            for (String entry : this.sessionLog) section.note(entry);
        });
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
            String haystack = (wall.media() + " " + WallDescribe.owner(wall) + " " + wall.leftBottom().getX() + " " + wall.leftBottom().getZ()).toLowerCase(Locale.ROOT);
            if (haystack.contains(query)) result.add(wall);
        }

        return result;
    }

    /**
     * Records one admin action in the per-session log shown at the bottom of the page.
     */
    void record(@NotNull String action) {
        this.sessionLog.addFirst(TIME.format(Instant.now().atZone(ZoneId.systemDefault())) + "  " + action);
        while (this.sessionLog.size() > SESSION_LIMIT) this.sessionLog.removeLast();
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
}
