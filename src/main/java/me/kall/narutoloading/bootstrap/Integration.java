package me.kall.narutoloading.bootstrap;

import net.minecraftforge.fml.loading.FMLLoader;
import org.jetbrains.annotations.NotNull;

public final class Integration {
    public static final boolean DUPLICATIONLESS = modLoaded("duplicationless");

    static {
        System.out.println("[NarutoLoading] Integration.DUPLICATIONLESS = " + DUPLICATIONLESS);
    }

    private Integration() {}

    public static boolean modLoaded(@NotNull String modId) {
        return FMLLoader.getLoadingModList().getModFileById(modId) != null;
    }
}
