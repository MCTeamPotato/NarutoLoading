package me.kall.narutoloading.mixin.light;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.kall.narutoloading.wall.client.light.WallLights;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockLightEngine.class)
public abstract class MixinBlockLightEngine extends LightEngine<BlockLightSectionStorage.BlockDataLayerStorageMap, BlockLightSectionStorage> {
    protected MixinBlockLightEngine(LightChunkGetter chunkSource, BlockLightSectionStorage storage) {
        super(chunkSource, storage);
    }

    @ModifyReturnValue(method = "getEmission", at = @At("RETURN"))
    private int narutoloading$wallLight(int original, long packedPos, BlockState state) {
        return Math.max(original, WallLights.emissionAt(this.chunkSource.getLevel(), packedPos));
    }
}
