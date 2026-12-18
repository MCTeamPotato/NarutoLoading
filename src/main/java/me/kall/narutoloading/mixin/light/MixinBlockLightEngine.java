package me.kall.narutoloading.mixin.light;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.kall.narutoloading.client.light.VirtualBlockLights;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.BlockLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets the vanilla block light engine treat the video-wall emitters as real light sources.
 *
 * <p>Everything downstream — propagation, occlusion, section invalidation, entity light, shader
 * lightmaps — then behaves exactly like a real light, which is what the per-quad lightmap boost
 * could not reproduce.
 */
@Mixin(BlockLightEngine.class)
public abstract class MixinBlockLightEngine {
    @ModifyReturnValue(method = "getEmission(JLnet/minecraft/world/level/block/state/BlockState;)I", at = @At("RETURN"))
    private int narutoloading$virtualEmission(int original, long position, BlockState state) {
        return Math.max(VirtualBlockLights.emission(position), original);
    }
}
