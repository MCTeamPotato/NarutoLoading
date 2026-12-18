package me.kall.narutoloading.client.ui.wall;

import me.kall.narutoloading.client.ui.component.Badges;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.media.MediaRepository;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.WallClaimRequestMessage;
import me.kall.narutoloading.network.message.WallCleanRequestMessage;
import me.kall.narutoloading.network.message.WallRemoveRequestMessage;
import me.kall.narutoloading.network.message.WallTeleportRequestMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import me.kall.narutoui.mui.choice.MuiOption;
import me.kall.narutoui.mui.screen.MuiDialog;
import me.kall.narutoui.mui.screen.MuiScreenHost;
import me.kall.narutoui.mui.screen.MuiSettingsSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Detail, edit and action rows for one wall.
 *
 * <p>Both wall pages show the same wall metadata, the same media/volume editor and the same
 * destructive actions; the admin page only adds management rows. Keeping this in one place is what
 * removes the previous near-duplicate page implementations.
 */
public final class WallEditor {
    private final NarutoUiSession session;
    private final WallDraftStore drafts;
    private final @Nullable Consumer<String> logger;

    public WallEditor(@NotNull NarutoUiSession session) {
        this(session, null);
    }

    /**
     * @param logger optional sink for admin actions, used by the admin page's session log
     */
    public WallEditor(@NotNull NarutoUiSession session, @Nullable Consumer<String> logger) {
        this.session = session;
        this.drafts = session.walls();
        this.logger = logger;
    }

    /**
     * Adds size, distance, ownership and (for admins) the audit rows.
     */
    public void summary(@NotNull MuiSettingsSection section, @NotNull Wall wall, boolean admin) {
        section.customLayout(row -> row.add(Badges.row(row.getContext(), row.theme(), this.chips(wall), row.theme().primary())));
        section.description("narutoloading.walls.position", WallDescribe.position(wall));
        section.description("narutoloading.walls.owner", WallDescribe.owner(wall));

        if (!admin) return;

        section.description("narutoloading.admin.created", WallDescribe.created(wall));
        section.description("narutoloading.admin.updatedBy", WallDescribe.updatedBy(wall));
        section.value("narutoloading.admin.area", Integer.toString(wall.shape().areaInvolved().size()));
    }

    /**
     * Adds the staged media and volume editor. Read-only for walls the player may not change.
     */
    public void edit(@NotNull MuiSettingsSection section, @NotNull Wall wall) {
        section.dropdownBound("narutoloading.walls.media", "narutoloading.walls.media.desc", this.mediaOptions(),
                        () -> this.drafts.draft(wall).media(),
                        value -> {
                            this.drafts.media(wall, value);
                            this.session.wallEdited();
                        })
                .enabledWhen(() -> ClientWallPolicy.canEdit(wall))
                .slider("narutoloading.walls.volume", "narutoloading.walls.volume.desc", 0, 200,
                        () -> Math.round(this.drafts.draft(wall).volume() * 100.0F),
                        value -> {
                            this.drafts.volume(wall, value / 100.0F);
                            this.session.wallEdited();
                        },
                        value -> value + "%")
                .enabledWhen(() -> ClientWallPolicy.canEdit(wall));

        if (!ClientWallPolicy.canEdit(wall)) section.note("narutoloading.walls.readonly", "narutoloading.walls.readonly.desc");
    }

    /**
     * Adds the action buttons. Destructive actions ask for confirmation first.
     *
     * @param onRemoved called after a wall was deleted, so the page can drop its selection
     */
    public void actions(@NotNull MuiSettingsSection section, @NotNull Wall wall, boolean admin, @NotNull Runnable onRemoved) {
        section.button("narutoloading.walls.restart", true, () -> this.restart(wall));

        if (admin) {
            section.button("narutoloading.admin.teleport", true, () -> this.teleport(wall));
            section.button("narutoloading.admin.copy", false, () -> this.copy(wall));
            section.button("narutoloading.admin.claim", false, () -> this.claim(wall))
                    .enabledWhen(() -> wall.settings().owner() == null);
        }

        section.button("narutoloading.walls.clean", false, () -> this.clean(wall))
                .enabledWhen(() -> ClientWallPolicy.canClean(wall));

        section.button("narutoloading.walls.remove", false, () -> this.remove(wall, onRemoved))
                .enabledWhen(() -> ClientWallPolicy.canEdit(wall));
    }

    private @NotNull List<String> chips(@NotNull Wall wall) {
        List<String> labels = new ArrayList<>(4);
        labels.add(WallDescribe.size(wall));
        labels.add(WallDescribe.distance(wall));
        labels.add(WallDescribe.media(wall));
        if (this.drafts.isDirty(wall)) labels.add(I18n.get("narutoloading.walls.editor.pending"));
        return labels;
    }

    private @NotNull List<MuiOption<String>> mediaOptions() {
        List<MuiOption<String>> options = new ArrayList<>();
        options.add(MuiOption.of("", I18n.get("narutoloading.walls.media.follow")));

        for (MediaRepository.Media media : this.session.context().media().all()) {
            options.add(MuiOption.of(media.name(), media.name()));
        }

        return options;
    }

    private void log(@NotNull String key) {
        Consumer<String> sink = this.logger;
        if (sink != null) sink.accept(I18n.get(key));
    }

    private void restart(@NotNull Wall wall) {
        Minecraft.getInstance().execute(() -> {
            WallTV<?> tv = WallManager.get(wall);
            if (tv != null) tv.synchronize(true, 0D);
        });

        this.session.flash(I18n.get("narutoloading.status.wallRestarted"), false);
    }

    private void teleport(@NotNull Wall wall) {
        NarutoNetwork.CHANNEL.sendToServer(new WallTeleportRequestMessage(wall));
        this.log("narutoloading.admin.log.teleport");
        this.session.flash(I18n.get("narutoloading.admin.teleport"), false);
        this.session.reloadPage();
    }

    private void copy(@NotNull Wall wall) {
        BlockPos pos = wall.leftBottom();
        Minecraft.getInstance().keyboardHandler.setClipboard(pos.getX() + " " + pos.getY() + " " + pos.getZ());
        this.session.flash(I18n.get("narutoloading.admin.copy.done"), false);
    }

    private void claim(@NotNull Wall wall) {
        MuiScreenHost host = this.session.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.admin.claim"),
                I18n.get("narutoloading.admin.claim.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    NarutoNetwork.CHANNEL.sendToServer(new WallClaimRequestMessage(wall));
                    this.log("narutoloading.admin.log.claim");
                    this.session.reloadPage();
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }

    private void clean(@NotNull Wall wall) {
        MuiScreenHost host = this.session.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.walls.clean.title"),
                I18n.get("narutoloading.walls.clean.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    NarutoNetwork.CHANNEL.sendToServer(new WallCleanRequestMessage(wall));
                    this.log("narutoloading.admin.log.clean");
                    this.session.reloadPage();
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }

    private void remove(@NotNull Wall wall, @NotNull Runnable onRemoved) {
        MuiScreenHost host = this.session.host();
        if (host == null) return;

        MuiDialog.confirm(host,
                I18n.get("narutoloading.walls.remove.title"),
                I18n.get("narutoloading.walls.remove.message"),
                I18n.get("narutoloading.walls.confirm"),
                () -> {
                    this.drafts.revert(wall);
                    NarutoNetwork.CHANNEL.sendToServer(new WallRemoveRequestMessage(wall));
                    this.log("narutoloading.admin.log.remove");
                    onRemoved.run();
                    this.session.reloadPage();
                },
                I18n.get("narutoloading.walls.cancel"),
                () -> {});
    }
}
