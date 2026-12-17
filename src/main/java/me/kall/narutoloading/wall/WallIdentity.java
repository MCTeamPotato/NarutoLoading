package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public final class WallIdentity {
    private final BlockPos leftBottom, leftTop, rightBottom, rightTop;
    private final ResourceLocation dimension;

    private final String id;
    private final int hash;

    private WallIdentity(@NotNull BlockPos leftBottom, @NotNull BlockPos leftTop, @NotNull BlockPos rightBottom, @NotNull BlockPos rightTop, @NotNull ResourceLocation dimension) {
        this.leftBottom = leftBottom;
        this.leftTop = leftTop;
        this.rightBottom = rightBottom;
        this.rightTop = rightTop;
        this.dimension = dimension;

        long mixed = 1125899906842597L;
        mixed = mixed * 31L + leftBottom.asLong();
        mixed = mixed * 31L + rightBottom.asLong();
        mixed = mixed * 31L + leftTop.asLong();
        mixed = mixed * 31L + rightTop.asLong();
        mixed = mixed * 31L + dimension.hashCode();

        this.id = Long.toHexString(mixed);
        this.hash = Objects.hash(leftBottom, leftTop, rightBottom, rightTop, dimension);
    }

    public static @NotNull WallIdentity of(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension) {
        BlockPos topFor1, topFor2;
        if (((long) topCorner1.getX() - bottomCorner1.getX()) * ((long) bottomCorner2.getX() - bottomCorner1.getX()) + ((long) topCorner1.getY() - bottomCorner1.getY()) * ((long) bottomCorner2.getY() - bottomCorner1.getY()) + ((long) topCorner1.getZ() - bottomCorner1.getZ()) * ((long) bottomCorner2.getZ() - bottomCorner1.getZ()) == 0) {
            topFor1 = topCorner1;
            topFor2 = topCorner2;
        } else {
            topFor1 = topCorner2;
            topFor2 = topCorner1;
        }

        return new WallIdentity(bottomCorner1, topFor1, bottomCorner2, topFor2, dimension);
    }

    public @NotNull BlockPos leftBottom() {
        return this.leftBottom;
    }

    public @NotNull BlockPos leftTop() {
        return this.leftTop;
    }

    public @NotNull BlockPos rightBottom() {
        return this.rightBottom;
    }

    public @NotNull BlockPos rightTop() {
        return this.rightTop;
    }

    public @NotNull ResourceLocation dimension() {
        return this.dimension;
    }

    public @NotNull String id() {
        return this.id;
    }

    public int hash() {
        return this.hash;
    }

    @Contract(" -> new")
    public long @NotNull [] toLongArray() {
        return new long[]{this.leftBottom.asLong(), this.rightBottom.asLong(), this.leftTop.asLong(), this.rightTop.asLong()};
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof WallIdentity other)) return false;

        return this.leftBottom.equals(other.leftBottom) && this.rightBottom.equals(other.rightBottom) && this.leftTop.equals(other.leftTop) && this.rightTop.equals(other.rightTop) && this.dimension.equals(other.dimension);
    }

    @Override
    public int hashCode() {
        return this.hash;
    }
}
