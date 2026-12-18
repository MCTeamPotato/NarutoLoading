package me.kall.narutoloading.bootstrap;

import me.kall.narutoloading.core.util.log.NarutoLog;
import net.minecraftforge.fml.loading.FMLLoader;
import org.jetbrains.annotations.NotNull;

public final class Integration {
    public static final boolean DUPLICATIONLESS = modLoaded("duplicationless");

    static {
        NarutoLog.info("[NarutoLoading] Integration.DUPLICATIONLESS = " + DUPLICATIONLESS);
    }

    private Integration() {}

    public static boolean modLoaded(@NotNull String modId) {
        return FMLLoader.getLoadingModList().getModFileById(modId) != null;
    }
}
