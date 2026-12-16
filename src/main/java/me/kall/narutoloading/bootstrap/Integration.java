package me.kall.narutoloading.bootstrap;

import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import org.jetbrains.annotations.NotNull;

public final class Integration {
    public static final boolean EMBEDDIUM_PIPELINE = modFileHas("embeddium", "org/embeddedt/embeddium/impl/modern/render/chunk/compile/pipeline/BlockOcclusionCache.class");
    public static final boolean SODIUM_PIPELINE = modFileHas("embeddium", "me/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/BlockOcclusionCache.class");
    public static final boolean DUPLICATIONLESS = modLoaded("duplicationless");

    static {
        System.out.println("[NarutoLoading] Integration.EMBEDDIUM_PIPELINE = " + EMBEDDIUM_PIPELINE);
        System.out.println("[NarutoLoading] Integration.SODIUM_PIPELINE = " + SODIUM_PIPELINE);
        System.out.println("[NarutoLoading] Integration.DUPLICATIONLESS = " + DUPLICATIONLESS);
    }

    private Integration() {}

    public static boolean modLoaded(@NotNull String modId) {
        LoadingModList modList = FMLLoader.getLoadingModList();
        return modList != null && modList.getModFileById(modId) != null;
    }

    public static boolean modFileHas(@NotNull String modId, @NotNull String path) {
        LoadingModList modList = FMLLoader.getLoadingModList();
        if (modList == null) return false;
        IModFileInfo info = modList.getModFileById(modId);
        return info != null && info.getFile().findResource(path) != null;
    }
}
