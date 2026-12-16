package me.kall.narutoloading.playback.render;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface FrameRenderer<T> {
    void setup(int width, int height, double seekTo, boolean ready);

    default void placeholder(@NotNull String title, @NotNull String subtitle) {}

    void update(int width, int height, @Nullable T frame);

    void render();

    void shutdown();
}
