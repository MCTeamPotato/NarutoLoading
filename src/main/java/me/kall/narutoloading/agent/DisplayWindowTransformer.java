package me.kall.narutoloading.agent;

import org.jetbrains.annotations.Nullable;

import java.lang.instrument.ClassFileTransformer;
import java.lang.reflect.Method;
import java.security.ProtectionDomain;
import java.util.concurrent.atomic.AtomicReference;

public final class DisplayWindowTransformer implements ClassFileTransformer {
    private static final String DISPLAY_WINDOW = "net/minecraftforge/fml/earlydisplay/DisplayWindow";
    private static final String EARLY_FRAMEBUFFER = "net/minecraftforge/fml/earlydisplay/EarlyFramebuffer";

    private static final AtomicReference<Method> WINDOW_PATCHER = new AtomicReference<>();
    private static final AtomicReference<Method> FRAMEBUFFER_PATCHER = new AtomicReference<>();

    @Override
    public byte @Nullable [] transform(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (DISPLAY_WINDOW.equals(className)) {
            return apply(DISPLAY_WINDOW, windowPatcher(), classfileBuffer);
        }

        if (EARLY_FRAMEBUFFER.equals(className)) {
            return apply(EARLY_FRAMEBUFFER, framebufferPatcher(), classfileBuffer);
        }

        return null;
    }

    private static byte @Nullable [] apply(String target, @Nullable Method patcher, byte[] classFileBuffer) {
        if (patcher == null) return null;

        try {
            return (byte[]) patcher.invoke(null, (Object) classFileBuffer);
        } catch (Throwable throwable) {
            System.err.println("[NarutoLoading Agent] Failed to patch " + target + ": " + throwable.getMessage());
            return null;
        }
    }

    private static @Nullable Method windowPatcher() {
        Method patcher = WINDOW_PATCHER.get();
        if (patcher != null) return patcher;

        synchronized (DisplayWindowTransformer.class) {
            patcher = WINDOW_PATCHER.get();

            if (patcher == null) {
                patcher = load("me.kall.narutoloading.agent.DisplayWindowPatcher");
                WINDOW_PATCHER.set(patcher);
            }
        }

        return patcher;
    }

    private static @Nullable Method framebufferPatcher() {
        Method patcher = FRAMEBUFFER_PATCHER.get();
        if (patcher != null) return patcher;

        synchronized (DisplayWindowTransformer.class) {
            patcher = FRAMEBUFFER_PATCHER.get();

            if (patcher == null) {
                patcher = load("me.kall.narutoloading.agent.EarlyFramebufferPatcher");
                FRAMEBUFFER_PATCHER.set(patcher);
            }
        }

        return patcher;
    }

    private static @Nullable Method load(String name) {
        try {
            return Class.forName(name, true, DisplayWindowTransformer.class.getClassLoader()).getMethod("patch", byte[].class);
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            System.err.println("[NarutoLoading Agent] Patch entry point missing: " + exception.getMessage());
            return null;
        }
    }
}
