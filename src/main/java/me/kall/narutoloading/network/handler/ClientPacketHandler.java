package me.kall.narutoloading.network.handler;

import me.kall.narutoloading.client.ui.NarutoScreen;
import me.kall.narutoloading.network.message.WallPolicyMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import me.kall.narutoloading.wall.client.WallManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ClientPacketHandler {
    private ClientPacketHandler() {}

    public static void sync(@NotNull ListTag tags) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        ResourceLocation dimension = level.dimension().location();
        List<Wall> walls = new ArrayList<>(tags.size());

        for (int index = 0; index < tags.size(); index++) {
            Wall wall = Wall.fromTag(tags.getCompound(index), dimension);
            if (wall != null) walls.add(wall);
        }

        WallManager.applyRemote(walls);
        NarutoScreen.remoteChanged();
    }

    public static void put(@Nullable CompoundTag tag) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || tag == null) return;

        Wall wall = Wall.fromTag(tag, level.dimension().location());
        if (wall == null) return;

        WallManager.putRemote(wall);
        NarutoScreen.remoteChanged();
    }

    public static void remove(long @NotNull [] corners) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        Wall wall = Wall.fromCorners(corners, level.dimension().location());
        if (wall == null) return;

        WallManager.remove(wall);
        NarutoScreen.remoteChanged();
    }

    public static void openConfig() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        minecraft.setScreen(NarutoScreen.create(minecraft.screen, null, NarutoScreen.PAGE_WALLS));
    }

    public static void policy(@NotNull WallPolicyMessage message) {
        ClientWallPolicy.apply(message);
        NarutoScreen.remoteChanged();
    }

    public static void openAdmin() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        minecraft.setScreen(NarutoScreen.create(minecraft.screen, null, NarutoScreen.PAGE_ADMIN));
    }

    public static void disconnected() {
        ClientWallPolicy.reset();
    }
}
