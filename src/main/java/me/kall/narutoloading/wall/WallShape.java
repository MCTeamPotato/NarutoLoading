package me.kall.narutoloading.wall;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

public final class WallShape {
    private final int minX, maxX, minY, maxY, minZ, maxZ;
    private final int widthX, widthY, widthZ;
    private final double centerX, centerY, centerZ;
    private final Direction.Axis axisThickness;
    private final AABB bounds;
    private final LongSet areaInvolved, borderInvolved;

    public WallShape(@NotNull BlockPos leftBottom, @NotNull BlockPos leftTop, @NotNull BlockPos rightBottom, @NotNull BlockPos rightTop) {
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;

        BlockPos[] positions = {leftBottom, rightBottom, leftTop, rightTop};

        for (BlockPos pos : positions) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();

            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
            if (z < minZ) minZ = z;
            if (z > maxZ) maxZ = z;
        }

        this.minX = minX;
        this.maxX = maxX + 1;
        this.minY = minY;
        this.maxY = maxY + 1;
        this.minZ = minZ;
        this.maxZ = maxZ + 1;

        this.centerX = (double) (this.minX + this.maxX) / 2.0D;
        this.centerY = (double) (this.minY + this.maxY) / 2.0D;
        this.centerZ = (double) (this.minZ + this.maxZ) / 2.0D;

        this.widthX = this.maxX - this.minX;
        this.widthY = this.maxY - this.minY;
        this.widthZ = this.maxZ - this.minZ;

        this.bounds = new AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);

        this.axisThickness = testAxis();

        this.areaInvolved = new LongOpenHashSet(this.widthX * this.widthY * this.widthZ);

        for (int x = this.minX; x < this.maxX; x++) {
            for (int y = this.minY; y < this.maxY; y++) {
                for (int z = this.minZ; z < this.maxZ; z++) {
                    this.areaInvolved.add(BlockPos.asLong(x, y, z));
                }
            }
        }

        LongList leftEdge = line(leftBottom, leftTop);
        LongList rightEdge = line(rightBottom, rightTop);
        LongList bottomEdge = line(leftBottom, rightBottom);
        LongList topEdge = line(leftTop, rightTop);

        this.borderInvolved = new LongOpenHashSet(leftEdge.size() + rightEdge.size() + bottomEdge.size() + topEdge.size() - 4);

        this.borderInvolved.addAll(leftEdge);
        this.borderInvolved.addAll(rightEdge);
        this.borderInvolved.addAll(bottomEdge);
        this.borderInvolved.addAll(topEdge);
    }

    public int minX() {
        return this.minX;
    }

    public int maxX() {
        return this.maxX;
    }

    public int minY() {
        return this.minY;
    }

    public int maxY() {
        return this.maxY;
    }

    public int minZ() {
        return this.minZ;
    }

    public int maxZ() {
        return this.maxZ;
    }

    public int widthX() {
        return this.widthX;
    }

    public int widthY() {
        return this.widthY;
    }

    public int widthZ() {
        return this.widthZ;
    }

    public double centerX() {
        return this.centerX;
    }

    public double centerY() {
        return this.centerY;
    }

    public double centerZ() {
        return this.centerZ;
    }

    public Direction.Axis axisThickness() {
        return this.axisThickness;
    }

    public @NotNull AABB bounds() {
        return this.bounds;
    }

    public @NotNull LongSet areaInvolved() {
        return this.areaInvolved;
    }

    public @NotNull LongSet borderInvolved() {
        return this.borderInvolved;
    }

    private Direction.@NotNull Axis testAxis() {
        Direction.Axis axisThickness = null;

        if (this.widthX == 1) axisThickness = Direction.Axis.X;

        if (this.widthY == 1) {
            if (axisThickness != null) throw new IllegalArgumentException("Expected exactly one axis to have thickness 1, but got widthX=" + this.widthX + ", widthY=" + this.widthY + ", widthZ=" + this.widthZ);
            axisThickness = Direction.Axis.Y;
        }

        if (this.widthZ == 1) {
            if (axisThickness != null) throw new IllegalArgumentException("Expected exactly one axis to have thickness 1, but got widthX=" + this.widthX + ", widthY=" + this.widthY + ", widthZ=" + this.widthZ);
            axisThickness = Direction.Axis.Z;
        }

        if (axisThickness == null) throw new IllegalArgumentException("Failed to find one axis to have thickness 1. WidthX: " + this.widthX + ". WidthY: " + this.widthY + ". WidthZ: " + this.widthZ);
        return axisThickness;
    }

    public int faceWidth() {
        if (this.axisThickness == Direction.Axis.X) {
            return this.widthZ;
        } else {
            return this.widthX;
        }
    }

    @SuppressWarnings("SuspiciousNameCombination")
    public int faceHeight() {
        if (this.axisThickness == Direction.Axis.Y) {
            return this.widthZ;
        } else {
            return this.widthY;
        }
    }

    @Contract("_, _, _, _, _ -> new")
    public double @NotNull [] sortedCorners(double camX, double camY, double camZ, int videoWidth, int videoHeight) {
        double faceX = 0, faceY = 0, faceZ = 0;

        switch (this.axisThickness) {
            case X -> faceX = Math.abs(camX - this.minX) <= Math.abs(camX - this.maxX) ? this.minX : this.maxX;
            case Y -> faceY = Math.abs(camY - this.minY) <= Math.abs(camY - this.maxY) ? this.minY : this.maxY;
            case Z -> faceZ = Math.abs(camZ - this.minZ) <= Math.abs(camZ - this.maxZ) ? this.minZ : this.maxZ;
        }

        boolean landscape = videoWidth <= 0 || videoHeight <= 0 || videoWidth >= videoHeight;

        int first = 0, second = 0;
        switch (this.axisThickness) {
            case X -> {
                first = 2;
                second = 3;
            }
            case Z -> {
                first = 0;
                second = 1;
            }
            case Y -> {
                boolean longerX = this.widthX >= this.widthZ;
                boolean useX = landscape ? longerX : !longerX;
                first = useX ? 0 : 2;
                second = useX ? 1 : 3;
            }
        }

        double bestScore = Double.POSITIVE_INFINITY;
        double bottomFromX = 0, bottomFromY = 0, bottomFromZ = 0, bottomToX = 0, bottomToY = 0, bottomToZ = 0;

        for (int k = 0; k < 2; k++) {
            int index = k == 0 ? first : second;
            double fromX = 0, fromY = 0, fromZ = 0, toX = 0, toY = 0, toZ = 0;
            double midX = 0, midY = 0, midZ = 0;

            switch (this.axisThickness) {
                case X -> {
                    switch (index) {
                        case 2 -> { fromX = faceX; fromY = this.minY; fromZ = this.minZ; toX = faceX; toY = this.minY; toZ = this.maxZ; midX = faceX; midY = this.minY; midZ = this.centerZ; }
                        case 3 -> { fromX = faceX; fromY = this.maxY; fromZ = this.minZ; toX = faceX; toY = this.maxY; toZ = this.maxZ; midX = faceX; midY = this.maxY; midZ = this.centerZ; }
                    }
                }
                case Y -> {
                    switch (index) {
                        case 0 -> { fromX = this.minX; fromY = faceY; fromZ = this.minZ; toX = this.maxX; toY = faceY; toZ = this.minZ; midX = this.centerX; midY = faceY; midZ = this.minZ; }
                        case 1 -> { fromX = this.minX; fromY = faceY; fromZ = this.maxZ; toX = this.maxX; toY = faceY; toZ = this.maxZ; midX = this.centerX; midY = faceY; midZ = this.maxZ; }
                        case 2 -> { fromX = this.minX; fromY = faceY; fromZ = this.minZ; toX = this.minX; toY = faceY; toZ = this.maxZ; midX = this.minX; midY = faceY; midZ = this.centerZ; }
                        case 3 -> { fromX = this.maxX; fromY = faceY; fromZ = this.minZ; toX = this.maxX; toY = faceY; toZ = this.maxZ; midX = this.maxX; midY = faceY; midZ = this.centerZ; }
                    }
                }
                case Z -> {
                    switch (index) {
                        case 0 -> { fromX = this.minX; fromY = this.minY; fromZ = faceZ; toX = this.maxX; toY = this.minY; toZ = faceZ; midX = this.centerX; midY = this.minY; midZ = faceZ; }
                        case 1 -> { fromX = this.minX; fromY = this.maxY; fromZ = faceZ; toX = this.maxX; toY = this.maxY; toZ = faceZ; midX = this.centerX; midY = this.maxY; midZ = faceZ; }
                    }
                }
            }

            double score = this.axisThickness == Direction.Axis.Y
                    ? Mth.square(midX - camX) + Mth.square(midY - camY) + Mth.square(midZ - camZ)
                    : midY;

            if (score < bestScore) {
                bestScore = score;
                bottomFromX = fromX; bottomFromY = fromY; bottomFromZ = fromZ;
                bottomToX = toX; bottomToY = toY; bottomToZ = toZ;
            }
        }

        double topFromX = bottomFromX, topFromY = bottomFromY, topFromZ = bottomFromZ;
        double topToX = bottomToX, topToY = bottomToY, topToZ = bottomToZ;

        switch (this.axisThickness) {
            case X -> {
                if (bottomFromZ == bottomToZ) {
                    double newZ = (bottomFromZ == this.minZ) ? this.maxZ : this.minZ;
                    topFromZ = newZ; topToZ = newZ;
                } else {
                    double newY = (bottomFromY == this.minY) ? this.maxY : this.minY;
                    topFromY = newY; topToY = newY;
                }
            }
            case Y -> {
                if (bottomFromZ == bottomToZ) {
                    double newZ = (bottomFromZ == this.minZ) ? this.maxZ : this.minZ;
                    topFromZ = newZ; topToZ = newZ;
                } else {
                    double newX = (bottomFromX == this.minX) ? this.maxX : this.minX;
                    topFromX = newX; topToX = newX;
                }
            }
            case Z -> {
                if (bottomFromY == bottomToY) {
                    double newY = (bottomFromY == this.minY) ? this.maxY : this.minY;
                    topFromY = newY; topToY = newY;
                } else {
                    double newX = (bottomFromX == this.minX) ? this.maxX : this.minX;
                    topFromX = newX; topToX = newX;
                }
            }
        }

        return new double[]{bottomFromX, bottomFromY, bottomFromZ, bottomToX, bottomToY, bottomToZ, topFromX, topFromY, topFromZ, topToX, topToY, topToZ};
    }

    public static @NotNull LongList line(@NotNull BlockPos from, @NotNull BlockPos to) {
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
