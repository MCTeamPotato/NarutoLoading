package me.kall.narutoloading.client.ui.page;

import me.kall.narutoloading.client.light.VideoLightSupport;
import me.kall.narutoloading.client.ui.component.SettingRows;
import me.kall.narutoloading.client.ui.session.NarutoUiSession;
import me.kall.narutoloading.client.ui.wall.WallCatalog;
import me.kall.narutoloading.client.ui.wall.WallEditor;
import me.kall.narutoloading.client.ui.wall.WallListPanel;
import me.kall.narutoloading.config.NarutoSettings;
import me.kall.narutoloading.core.NarutoContext;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoui.mui.screen.MuiSettingsPage;
import me.kall.narutoui.mui.screen.MuiWorkbenchPage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.List;

/**
 * In-world video walls: pick a wall on the left, edit it on the right, then tune the global
 * rendering, audio and light defaults below it.
 *
 * <p>The page is a workbench so the wall list and the editor sit side by side and each scrolls on
 * its own; the list height follows the window instead of a hard-coded value.
 */
public final class WallsPage {
    private final NarutoUiSession session;
    private final WallEditor editor;

    private @Nullable Wall selected;

    public WallsPage(@NotNull NarutoContext context, @NotNull NarutoUiSession session) {
        this.session = session;
        this.editor = new WallEditor(session);
    }

    public void build(@NotNull MuiWorkbenchPage page) {
        page.shimmerAll();

        List<Wall> walls = WallCatalog.byDistance();
        Wall wall = WallCatalog.resolve(this.selected, walls);
        this.selected = wall;

        page.split(0.38F,
                master -> master.page().section("narutoloading.walls.list", section -> {
                    if (!WallCatalog.available()) {
                        section.note("narutoloading.walls.unavailable", "narutoloading.walls.unavailable.desc")
                                .note("narutoloading.walls.build", "narutoloading.walls.build.desc");
                        return;
                    }

                    if (walls.isEmpty()) {
                        section.note("narutoloading.walls.empty", "narutoloading.walls.empty.desc")
                                .note("narutoloading.walls.build", "narutoloading.walls.build.desc");
                        return;
                    }

                    section.value("narutoloading.walls.count", Integer.toString(walls.size()))
                            .customLayout(row -> row.add(
                                    WallListPanel.create(row.getContext(), row.theme(), walls, wall, this::select),
                                    WallListPanel.params(row.getContext(), 0.62F)));
                }),
                detail -> {
                    if (wall != null) {
                        detail.page().section("narutoloading.walls.section.wall", section -> {
                            this.editor.summary(section, wall, false);
                            this.editor.edit(section, wall);
                        });

                        detail.page().section("narutoloading.walls.section.actions", section -> this.editor.actions(section, wall, false, () -> this.selected = null));
                    } else {
                        detail.page().section("narutoloading.walls.section.selected", section -> section
                                .note("narutoloading.walls.unavailable", "narutoloading.walls.unavailable.desc"));
                    }

                    this.globals(detail.page());
                });
    }

    private void globals(@NotNull MuiSettingsPage page) {
        page.collapsibleCard("narutoloading.walls.render", "narutoloading.walls.section.render", "narutoloading.walls.render.summary", true, null, section -> section
                        .number("narutoloading.walls.width", "narutoloading.walls.width.desc", NarutoSettings.WORLD_MAX_WIDTH.minInt(), NarutoSettings.WORLD_MAX_WIDTH.maxInt(), () -> this.session.get(NarutoSettings.WORLD_MAX_WIDTH), value -> this.session.set(NarutoSettings.WORLD_MAX_WIDTH, value))
                        .number("narutoloading.walls.height", "narutoloading.walls.height.desc", NarutoSettings.WORLD_MAX_HEIGHT.minInt(), NarutoSettings.WORLD_MAX_HEIGHT.maxInt(), () -> this.session.get(NarutoSettings.WORLD_MAX_HEIGHT), value -> this.session.set(NarutoSettings.WORLD_MAX_HEIGHT, value))
                        .toggle("narutoloading.walls.cullFaces", "narutoloading.walls.cullFaces.desc", () -> this.session.get(NarutoSettings.WORLD_CULL_FACES), value -> this.session.set(NarutoSettings.WORLD_CULL_FACES, value)));

        page.collapsibleCard("narutoloading.walls.audio", "narutoloading.walls.section.audio", "narutoloading.walls.audio.summary", false, null, section -> section
                        .toggle("narutoloading.walls.audioEnabled", "narutoloading.walls.audioEnabled.desc", () -> this.session.get(NarutoSettings.WORLD_AUDIO_ENABLED), value -> this.session.set(NarutoSettings.WORLD_AUDIO_ENABLED, value))
                        .slider("narutoloading.walls.audioVolume", "narutoloading.walls.audioVolume.desc", NarutoSettings.WORLD_VOLUME.minDouble(), NarutoSettings.WORLD_VOLUME.maxDouble(), NarutoSettings.WORLD_VOLUME.stepDouble(), () -> (double) this.session.get(NarutoSettings.WORLD_VOLUME), value -> this.session.set(NarutoSettings.WORLD_VOLUME, (float) value), SettingRows.decimals(2))
                        .enabledWhen(() -> this.session.get(NarutoSettings.WORLD_AUDIO_ENABLED))
                        .number("narutoloading.walls.audioDistance", "narutoloading.walls.audioDistance.desc", NarutoSettings.WORLD_AUDIO_MAX_DISTANCE.minInt(), NarutoSettings.WORLD_AUDIO_MAX_DISTANCE.maxInt(), () -> this.session.get(NarutoSettings.WORLD_AUDIO_MAX_DISTANCE), value -> this.session.set(NarutoSettings.WORLD_AUDIO_MAX_DISTANCE, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.WORLD_AUDIO_ENABLED)));

        page.collapsibleCard("narutoloading.walls.light", "narutoloading.walls.section.light", "narutoloading.walls.light.summary", false, null, section -> section
                        .toggle("narutoloading.walls.lightEnabled", "narutoloading.walls.lightEnabled.desc", () -> this.session.get(NarutoSettings.VIDEO_LIGHT_ENABLED), value -> this.session.set(NarutoSettings.VIDEO_LIGHT_ENABLED, value))
                        .slider("narutoloading.walls.lightIntensity", "narutoloading.walls.lightIntensity.desc", NarutoSettings.VIDEO_LIGHT_INTENSITY.minDouble(), NarutoSettings.VIDEO_LIGHT_INTENSITY.maxDouble(), NarutoSettings.VIDEO_LIGHT_INTENSITY.stepDouble(), () -> this.session.get(NarutoSettings.VIDEO_LIGHT_INTENSITY), value -> this.session.set(NarutoSettings.VIDEO_LIGHT_INTENSITY, value), SettingRows.decimals(2))
                        .enabledWhen(() -> this.session.get(NarutoSettings.VIDEO_LIGHT_ENABLED))
                        .number("narutoloading.walls.lightHz", "narutoloading.walls.lightHz.desc", NarutoSettings.VIDEO_LIGHT_WORLD_HZ.minInt(), NarutoSettings.VIDEO_LIGHT_WORLD_HZ.maxInt(), () -> this.session.get(NarutoSettings.VIDEO_LIGHT_WORLD_HZ), value -> this.session.set(NarutoSettings.VIDEO_LIGHT_WORLD_HZ, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.VIDEO_LIGHT_ENABLED))
                        .number("narutoloading.walls.lightStep", "narutoloading.walls.lightStep.desc", NarutoSettings.VIDEO_LIGHT_EMITTER_STEP.minInt(), NarutoSettings.VIDEO_LIGHT_EMITTER_STEP.maxInt(), () -> this.session.get(NarutoSettings.VIDEO_LIGHT_EMITTER_STEP), value -> this.session.set(NarutoSettings.VIDEO_LIGHT_EMITTER_STEP, value))
                        .enabledWhen(() -> this.session.get(NarutoSettings.VIDEO_LIGHT_ENABLED))
                        .slider("narutoloading.walls.lightSmoothing", "narutoloading.walls.lightSmoothing.desc", NarutoSettings.VIDEO_LIGHT_SMOOTHING.minDouble(), NarutoSettings.VIDEO_LIGHT_SMOOTHING.maxDouble(), NarutoSettings.VIDEO_LIGHT_SMOOTHING.stepDouble(), () -> this.session.get(NarutoSettings.VIDEO_LIGHT_SMOOTHING), value -> this.session.set(NarutoSettings.VIDEO_LIGHT_SMOOTHING, value), SettingRows.decimals(2))
                        .enabledWhen(() -> this.session.get(NarutoSettings.VIDEO_LIGHT_ENABLED)))
                .note("narutoloading.walls.light.note", VideoLightSupport.colorAvailable() ? "narutoloading.walls.light.note.desc" : "narutoloading.walls.light.note.missing");
    }

    private void select(@NotNull Wall wall) {
        if (wall == this.selected) return;

        this.selected = wall;
        this.session.reloadPage();
    }
}
