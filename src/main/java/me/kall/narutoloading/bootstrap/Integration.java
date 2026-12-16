package me.kall.narutoloading.bootstrap;

import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import org.jetbrains.annotations.NotNull;

public final class Integration {
    public static final boolean EMBEDDIUM = modLoaded("embeddium");
    public static final boolean EMBEDDIUM_LEGACY = EMBEDDIUM && modFileHas("embeddium", "org/embeddedt/embeddium/impl/modern/render/chunk/compile/pipeline/BlockOcclusionCache.class");
    public static final boolean SODIUM_PIPELINE = EMBEDDIUM && modFileHas("embeddium", "me/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/BlockOcclusionCache.class");
    public static final boolean DUPLICATIONLESS = modLoaded("duplicationless");

    private Integration() {}

    public static boolean modLoaded(@NotNull String modId) {
        LoadingModList modList = FMLLoader.getLoadingModList();
        return modList != null && modList.getModFileById(modId) != null;
    }

    private static boolean modFileHas(@NotNull String modId, @NotNull String path) {
        LoadingModList modList = FMLLoader.getLoadingModList();
        if (modList == null) return false;

        ModFileInfo modFile = modList.getModFileById(modId);
        return modFile != null && modFile.getFile().findResource(path) != null;
    }
}
