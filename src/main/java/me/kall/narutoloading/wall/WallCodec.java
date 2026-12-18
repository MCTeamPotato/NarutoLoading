package me.kall.narutoloading.wall;

import me.kall.narutoloading.core.util.log.NarutoLog;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class WallCodec {
    public static final String CORNERS_KEY = "Corners";
    public static final String MEDIA_KEY = "Media";
    public static final String VOLUME_KEY = "Volume";
    public static final String OWNER_KEY = "Owner";
    public static final String CREATED_AT_KEY = "CreatedAt";
    public static final String UPDATED_BY_KEY = "UpdatedBy";

    private WallCodec() {}

    @Contract("_ -> new")
    public static @NotNull CompoundTag write(@NotNull Wall wall) {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray(CORNERS_KEY, wall.toLongArray());
        tag.putString(MEDIA_KEY, wall.media());
        tag.putFloat(VOLUME_KEY, wall.volume());

        WallSettings settings = wall.settings();
        String owner = settings.owner();
        if (owner != null) tag.putString(OWNER_KEY, owner);
        if (settings.createdAt() > 0L) tag.putLong(CREATED_AT_KEY, settings.createdAt());

        String updatedBy = settings.updatedBy();
        if (updatedBy != null) tag.putString(UPDATED_BY_KEY, updatedBy);

        return tag;
    }

    public static @Nullable Wall read(@NotNull CompoundTag tag, @NotNull ResourceLocation dimension) {
        long[] corners = tag.getLongArray(CORNERS_KEY);
        if (corners.length != 4) return null;

        return of(
                corners,
                dimension,
                tag.getString(MEDIA_KEY),
                tag.contains(VOLUME_KEY) ? tag.getFloat(VOLUME_KEY) : 1.0F,
                tag.contains(OWNER_KEY) ? tag.getString(OWNER_KEY) : null,
                tag.contains(CREATED_AT_KEY) ? tag.getLong(CREATED_AT_KEY) : 0L,
                tag.contains(UPDATED_BY_KEY) ? tag.getString(UPDATED_BY_KEY) : null
        );
    }

    public static @Nullable Wall readCorners(long @NotNull [] corners, @NotNull ResourceLocation dimension) {
        return corners.length != 4 ? null : of(corners, dimension, "", 1.0F, null, 0L, null);
    }

    private static @Nullable Wall of(long @NotNull [] corners, @NotNull ResourceLocation dimension, @NotNull String media, float volume, @Nullable String owner, long createdAt, @Nullable String updatedBy) {
        try {
            Wall wall = new Wall(
                    BlockPos.of(corners[0]),
                    BlockPos.of(corners[1]),
                    BlockPos.of(corners[2]),
                    BlockPos.of(corners[3]),
                    dimension,
                    media,
                    Math.max(0.0F, Math.min(2.0F, volume))
            );

            wall.settings().owner(owner);
            wall.settings().createdAt(createdAt);
            wall.settings().updatedBy(updatedBy);
            return wall;
        } catch (RuntimeException exception) {
            NarutoLog.error("[NarutoLoading] Skipping a wall with invalid corners: " + exception.getMessage());
            return null;
        }
    }
}
