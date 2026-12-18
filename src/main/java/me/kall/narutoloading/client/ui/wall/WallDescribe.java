package me.kall.narutoloading.client.ui.wall;

import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.WallShape;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoloading.wall.client.WallManager;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Text and formatting shared by the wall pages.
 *
 * <p>The regular and admin pages used to carry their own copies of the position, owner and
 * timestamp formatting, which is how two different "unowned" translation keys ended up in the
 * language file. One implementation keeps them identical.
 */
public final class WallDescribe {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int SHORT_UUID = 8;

    private WallDescribe() {}

    /**
     * @return {@code width×height · x, y, z}
     */
    public static @NotNull String position(@NotNull Wall wall) {
        BlockPos pos = wall.leftBottom();
        return wall.shape().faceWidth() + "×" + wall.shape().faceHeight() + " · " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    /**
     * @return {@code width×height}
     */
    public static @NotNull String size(@NotNull Wall wall) {
        WallShape shape = wall.shape();
        return shape.faceWidth() + "×" + shape.faceHeight();
    }

    /**
     * @return the rounded distance from the camera, in blocks
     */
    public static @NotNull String distance(@NotNull Wall wall) {
        return Math.round(WallManager.distanceTo(wall)) + "m";
    }

    /**
     * @return the media name, or the "follow the library" label
     */
    public static @NotNull String media(@NotNull Wall wall) {
        String media = wall.media();
        return media.isBlank() ? I18n.get("narutoloading.walls.media.follow") : media;
    }

    /**
     * @return the resolving player name, the shortened UUID, or the unowned label
     */
    public static @NotNull String owner(@NotNull Wall wall) {
        String name = ClientWallPolicy.ownerName(wall);
        if (name != null) return name;

        String owner = wall.settings().owner();
        return owner == null ? I18n.get("narutoloading.walls.owner.legacy") : shorten(owner);
    }

    /**
     * @return who last changed the wall, or an em dash when unknown
     */
    public static @NotNull String updatedBy(@NotNull Wall wall) {
        String updatedBy = wall.settings().updatedBy();
        if (updatedBy == null) return "—";

        String name = ClientWallPolicy.playerName(updatedBy);
        return name == null ? shorten(updatedBy) : name;
    }

    /**
     * @return the creation timestamp, or an em dash for legacy walls
     */
    public static @NotNull String created(@NotNull Wall wall) {
        long millis = wall.settings().createdAt();
        return millis <= 0L ? "—" : TIMESTAMP.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    private static @NotNull String shorten(@NotNull String value) {
        return value.length() <= SHORT_UUID ? value : value.substring(0, SHORT_UUID);
    }
}
