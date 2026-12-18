package me.kall.narutoloading.client.ui.wall;

import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.WallManager;
import me.kall.narutoloading.wall.client.WallTV;
import me.kall.narutoloading.wall.geometry.WallGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Collects the walls of the current dimension and resolves the one under the crosshair.
 *
 * <p>Both wall pages need exactly this, and used to keep their own copies of the collection and
 * ray-casting code.
 */
public final class WallCatalog {
    private WallCatalog() {}

    /**
     * @return {@code true} when there is a world with live wall data
     */
    public static boolean available() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.getConnection() != null;
    }

    /**
     * @return every wall in the current dimension, nearest first
     */
    public static @NotNull List<Wall> byDistance() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) return List.of();

        List<Wall> walls = new ArrayList<>();
        for (WallTV<?> tv : WallManager.getIn(level.dimension().location())) walls.add(tv.wall);

        walls.sort(Comparator.comparingDouble(WallManager::distanceTo));
        return walls;
    }

    /**
     * @return the wall under the crosshair, or {@code null}
     */
    public static @Nullable Wall crosshair(@NotNull List<Wall> walls) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) return null;

        float partialTick = minecraft.getPartialTick();
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 view = player.getViewVector(partialTick);

        Wall target = null;
        double best = Double.MAX_VALUE;

        for (Wall wall : walls) {
            Vec3 intersection = WallGeometry.getIntersection(eye, view, wall);
            if (intersection == null) continue;

            double distance = eye.distanceToSqr(intersection);
            if (distance < best) {
                best = distance;
                target = wall;
            }
        }

        return target;
    }

    /**
     * Resolves the wall a page should show: keep the current selection when it still exists,
     * otherwise fall back to the crosshair, then to the nearest wall.
     *
     * @param current current selection, may be {@code null}
     * @param walls   walls shown by the page
     * @return the wall to show, or {@code null} when the list is empty
     */
    public static @Nullable Wall resolve(@Nullable Wall current, @NotNull List<Wall> walls) {
        if (current != null && walls.contains(current)) return current;

        Wall target = crosshair(walls);
        if (target != null) return target;

        return walls.isEmpty() ? null : walls.get(0);
    }
}
