package me.kall.narutoloading.client.ui.util;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * 判断鼠标左键是否仍处于按下/拖动状态。滑杆拖动期间不应提交保存，避免中途打断拖拽。
 */
public final class MouseHold {
    private MouseHold() {}

    public static boolean leftDown() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null) return false;
        return GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }
}
