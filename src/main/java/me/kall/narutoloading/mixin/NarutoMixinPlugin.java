package me.kall.narutoloading.mixin;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.core.util.log.NarutoLogger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class NarutoMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String s) {
        MixinExtrasBootstrap.init();
        NarutoLog.setLogger(new NarutoLogger());
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override public String getRefMapperConfig() { return ""; }
    @Override public void acceptTargets(Set<String> set, Set<String> set1) {}
    @Override public List<String> getMixins() { return List.of(); }
    @Override public void preApply(String targetClassName, ClassNode classNode, String mixinClassName, IMixinInfo iMixinInfo) {}
    @Override public void postApply(String s, ClassNode classNode, String s1, IMixinInfo iMixinInfo) {}
}
