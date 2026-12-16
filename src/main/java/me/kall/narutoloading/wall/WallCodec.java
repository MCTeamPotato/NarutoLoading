package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class WallCodec {
    private WallCodec() {}

    public static @NotNull CompoundTag toTag(@NotNull Wall wall) {
        WallIdentity identity = wall.identity();
        WallSettings settings = wall.settings();

        CompoundTag tag = new CompoundTag();
        tag.putLongArray(Wall.CORNERS_KEY, identity.toLongArray());
        tag.putString(Wall.MEDIA_KEY, settings.media());
        tag.putFloat(Wall.VOLUME_KEY, settings.volume());
        tag.putBoolean(Wall.LIGHT_KEY, settings.light());
        if (settings.owner() != null) tag.putString(Wall.OWNER_KEY, settings.owner().toString());
        if (settings.createdAt() != 0L) tag.putLong(Wall.CREATED_AT_KEY, settings.createdAt());
        if (settings.version() != 0) tag.putInt(Wall.VERSION_KEY, settings.version());
        if (!settings.mediaSha256().isBlank()) tag.putString(Wall.MEDIA_SHA256_KEY, settings.mediaSha256());
        if (settings.mediaSize() > 0L) tag.putLong(Wall.MEDIA_SIZE_KEY, settings.mediaSize());
        return tag;
    }

    public static @Nullable Wall fromTag(@NotNull CompoundTag tag, @NotNull ResourceLocation dimension) {
        long[] corners = tag.getLongArray(Wall.CORNERS_KEY);
        if (corners.length != 4) return null;

        UUID owner = null;
        if (tag.contains(Wall.OWNER_KEY)) {
            try {
                owner = UUID.fromString(tag.getString(Wall.OWNER_KEY));
            } catch (IllegalArgumentException ignored) {
            }
        }

        long createdAt = tag.contains(Wall.CREATED_AT_KEY) ? tag.getLong(Wall.CREATED_AT_KEY) : 0L;
        int version = tag.contains(Wall.VERSION_KEY) ? tag.getInt(Wall.VERSION_KEY) : 0;
        String mediaSha256 = tag.getString(Wall.MEDIA_SHA256_KEY);
        long mediaSize = tag.contains(Wall.MEDIA_SIZE_KEY) ? tag.getLong(Wall.MEDIA_SIZE_KEY) : 0L;

        return of(corners, dimension, tag.getString(Wall.MEDIA_KEY), tag.contains(Wall.VOLUME_KEY) ? tag.getFloat(Wall.VOLUME_KEY) : 1.0F, tag.getBoolean(Wall.LIGHT_KEY), owner, createdAt, version, mediaSha256, mediaSize);
    }

    public static @Nullable Wall fromCorners(long @NotNull [] corners, @NotNull ResourceLocation dimension) {
        return corners.length != 4 ? null : of(corners, dimension, "", 1.0F, false, null, 0L, 0, "", 0L);
    }

    private static @Nullable Wall of(long @NotNull [] corners, @NotNull ResourceLocation dimension, @NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version, @Nullable String mediaSha256, long mediaSize) {
        try {
            return new Wall(
                    BlockPos.of(corners[0]),
                    BlockPos.of(corners[1]),
                    BlockPos.of(corners[2]),
                    BlockPos.of(corners[3]),
                    dimension,
                    media,
                    Math.max(0.0F, Math.min(2.0F, volume)),
                    light,
                    owner,
                    createdAt,
                    version,
                    mediaSha256,
                    mediaSize
            );
        } catch (RuntimeException exception) {
            System.err.println("[NarutoLoading] Skipping a wall with invalid corners: " + exception.getMessage());
            return null;
        }
    }
}
