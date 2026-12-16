package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public record WallIdentity(@NotNull BlockPos leftBottom, @NotNull BlockPos rightBottom, @NotNull BlockPos leftTop, @NotNull BlockPos rightTop, @NotNull ResourceLocation dimension) {
    @Contract("_, _, _, _, _ -> new")
    public static @NotNull WallIdentity of(@NotNull BlockPos bottom1, @NotNull BlockPos bottom2, @NotNull BlockPos top1, @NotNull BlockPos top2, @NotNull ResourceLocation dimension) {
        BlockPos topFor1;
        BlockPos topFor2;

        long dot = ((long) top1.getX() - bottom1.getX()) * ((long) bottom2.getX() - bottom1.getX())
                + ((long) top1.getY() - bottom1.getY()) * ((long) bottom2.getY() - bottom1.getY())
                + ((long) top1.getZ() - bottom1.getZ()) * ((long) bottom2.getZ() - bottom1.getZ());

        if (dot == 0L) {
            topFor1 = top1;
            topFor2 = top2;
        } else {
            topFor1 = top2;
            topFor2 = top1;
        }

        return new WallIdentity(bottom1, bottom2, topFor1, topFor2, dimension);
    }

    public @NotNull String id() {
        long mixed = 1125899906842597L;
        mixed = mixed * 31L + this.leftBottom.asLong();
        mixed = mixed * 31L + this.rightBottom.asLong();
        mixed = mixed * 31L + this.leftTop.asLong();
        mixed = mixed * 31L + this.rightTop.asLong();
        mixed = mixed * 31L + this.dimension.hashCode();
        return Long.toHexString(mixed);
    }

    @Contract(" -> new")
    public long @NotNull [] toLongArray() {
        return new long[]{this.leftBottom.asLong(), this.rightBottom.asLong(), this.leftTop.asLong(), this.rightTop.asLong()};
    }
}
