package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class WallIdentityTest {
    private static final ResourceLocation DIMENSION = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");

    @Test
    void normalizesSwappedTopCorners() {
        BlockPos bottomFrom = new BlockPos(0, 0, 0);
        BlockPos bottomTo = new BlockPos(3, 0, 0);

        WallIdentity identity = WallIdentity.of(
                bottomFrom,
                bottomTo,
                new BlockPos(3, 2, 0),
                new BlockPos(0, 2, 0),
                DIMENSION
        );

        assertEquals(bottomFrom, identity.leftBottom());
        assertEquals(bottomTo, identity.rightBottom());
        assertEquals(new BlockPos(0, 2, 0), identity.leftTop());
        assertEquals(new BlockPos(3, 2, 0), identity.rightTop());
    }

    @Test
    void identityIsStableForTheSameCorners() {
        WallIdentity first = WallIdentity.of(
                new BlockPos(0, 0, 0),
                new BlockPos(3, 0, 0),
                new BlockPos(0, 2, 0),
                new BlockPos(3, 2, 0),
                DIMENSION
        );

        WallIdentity second = WallIdentity.of(
                new BlockPos(3, 0, 0),
                new BlockPos(0, 0, 0),
                new BlockPos(3, 2, 0),
                new BlockPos(0, 2, 0),
                DIMENSION
        );

        assertNotEquals(first, second);
        assertEquals(first.id(), WallIdentity.of(
                new BlockPos(0, 0, 0),
                new BlockPos(3, 0, 0),
                new BlockPos(0, 2, 0),
                new BlockPos(3, 2, 0),
                DIMENSION
        ).id());
    }
}
