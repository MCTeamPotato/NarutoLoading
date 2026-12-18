package me.kall.narutoloading.network;

import io.netty.buffer.Unpooled;
import me.kall.narutoloading.network.message.CapabilityMessage;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CapabilityMessageTest {
    @Test
    void capabilityBitsCombine() {
        int flags = Capability.WALL_SYNC | Capability.MEDIA_PRESENCE;

        assertTrue(Capability.supports(flags, Capability.WALL_SYNC));
        assertTrue(Capability.supports(flags, Capability.MEDIA_PRESENCE));
        assertFalse(Capability.supports(flags, Capability.PAGED_WALL_SYNC));
    }

    @Test
    void roundTripsThroughTheBuffer() {
        int flags = Capability.WALL_SYNC | Capability.PAGED_WALL_SYNC;
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        new CapabilityMessage(flags).encode(buffer);

        assertEquals(flags, CapabilityMessage.decode(buffer).flags());
        buffer.release();
    }
}
