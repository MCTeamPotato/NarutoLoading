package me.kall.narutoloading.wall;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

public final class WallIndex {
    private final LongSet areaInvolved;
    private final LongSet borderInvolved;

    public WallIndex(@NotNull WallIdentity identity, @NotNull WallShape shape) {
        this.areaInvolved = new LongOpenHashSet(shape.widthX() * shape.widthY() * shape.widthZ());

        for (int x = shape.minX(); x < shape.maxX(); x++) {
            for (int y = shape.minY(); y < shape.maxY(); y++) {
                for (int z = shape.minZ(); z < shape.maxZ(); z++) {
                    this.areaInvolved.add(BlockPos.asLong(x, y, z));
                }
            }
        }

        LongList leftEdge = getLine(identity.leftBottom(), identity.leftTop());
        LongList rightEdge = getLine(identity.rightBottom(), identity.rightTop());
        LongList bottomEdge = getLine(identity.leftBottom(), identity.rightBottom());
        LongList topEdge = getLine(identity.leftTop(), identity.rightTop());

        this.borderInvolved = new LongOpenHashSet(leftEdge.size() + rightEdge.size() + bottomEdge.size() + topEdge.size() - 4);
        this.borderInvolved.addAll(leftEdge);
        this.borderInvolved.addAll(rightEdge);
        this.borderInvolved.addAll(bottomEdge);
        this.borderInvolved.addAll(topEdge);
    }

    public @NotNull LongSet areaInvolved() {
        return this.areaInvolved;
    }

    public @NotNull LongSet borderInvolved() {
        return this.borderInvolved;
    }

    public static @NotNull LongList getLine(@NotNull BlockPos from, @NotNull BlockPos to) {
        int diffAxes = 0;
        if (from.getX() != to.getX()) diffAxes++;
        if (from.getY() != to.getY()) diffAxes++;
        if (from.getZ() != to.getZ()) diffAxes++;
        if (diffAxes > 1) throw new IllegalArgumentException("Line must be axis-aligned. from: [" + from.toShortString() + "], to: [" + to.toShortString() + "]");

        LongList line = new LongArrayList(Math.max(Math.abs(to.getX() - from.getX()), Math.max(Math.abs(to.getY() - from.getY()), Math.abs(to.getZ() - from.getZ()))) + 1);

        int dx = Integer.compare(to.getX(), from.getX());
        int dy = Integer.compare(to.getY(), from.getY());
        int dz = Integer.compare(to.getZ(), from.getZ());

        int x = from.getX(), y = from.getY(), z = from.getZ();
        int toX = to.getX(), toY = to.getY(), toZ = to.getZ();

        line.add(BlockPos.asLong(x, y, z));
        while (x != toX || y != toY || z != toZ) {
            x += dx;
            y += dy;
            z += dz;
            line.add(BlockPos.asLong(x, y, z));
        }
        return line;
    }
}
