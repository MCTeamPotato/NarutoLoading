package me.kall.narutoloading.client.ui.util;

import me.kall.narutoloading.core.util.log.NarutoLog;
import net.minecraft.Util;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Opens a local folder in the system file browser, creating it first when missing.
 */
public final class Folders {
    private Folders() {}

    public static void open(@NotNull Path folder) {
        try {
            Files.createDirectories(folder);
        } catch (IOException exception) {
            NarutoLog.error("[NarutoLoading] Exception creating " + folder + ": " + exception.getMessage());
        }

        try {
            Util.getPlatform().openFile(folder.toFile());
        } catch (Throwable throwable) {
            NarutoLog.error("[NarutoLoading] Exception opening " + folder + ": " + throwable.getMessage());
        }
    }
}
