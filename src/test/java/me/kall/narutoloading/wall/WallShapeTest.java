package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallShapeTest {
    @Test
    void detectsTheThinAxisAndFaceSize() {
        WallShape shape = new WallShape(
                new BlockPos(0, 0, 0),
                new BlockPos(0, 2, 0),
                new BlockPos(3, 0, 0),
                new BlockPos(3, 2, 0)
        );

        assertEquals(Direction.Axis.Z, shape.axisThickness());
        assertEquals(4, shape.faceWidth());
        assertEquals(3, shape.faceHeight());
        assertEquals(12, shape.areaInvolved().size());
    }

    @Test
    void rejectsShapesWithoutExactlyOneThinAxis() {
        assertThrows(IllegalArgumentException.class, () -> new WallShape(
                new BlockPos(0, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(0, 2, 2),
                new BlockPos(2, 2, 2)
        ));
    }

    @Test
    void borderContainsItsCorners() {
        BlockPos bottomFrom = new BlockPos(0, 0, 0);
        BlockPos topFrom = new BlockPos(0, 2, 0);
        BlockPos bottomTo = new BlockPos(3, 0, 0);
        BlockPos topTo = new BlockPos(3, 2, 0);

        WallShape shape = new WallShape(bottomFrom, topFrom, bottomTo, topTo);

        assertTrue(shape.borderInvolved().contains(bottomFrom.asLong()));
        assertTrue(shape.borderInvolved().contains(topFrom.asLong()));
        assertTrue(shape.borderInvolved().contains(bottomTo.asLong()));
        assertTrue(shape.borderInvolved().contains(topTo.asLong()));
    }
}
