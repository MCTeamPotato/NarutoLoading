package me.kall.narutoloading.agent.bootstrap;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

public final class EarlyBridge {
    public static final String ACTIVE_PROPERTY = "narutoloading.early";
    public static final String SESSION_PROPERTY = "narutoloading.early.session";
    public static final String MEDIA_PROPERTY = "narutoloading.early.media";

    private static final AtomicReference<Function<ClassLoader, EarlyVideo>> FACTORY = new AtomicReference<>();
    private static final AtomicReference<EarlyVideo> VIDEO = new AtomicReference<>();
    private static final AtomicBoolean CREATED = new AtomicBoolean();

    private EarlyBridge() {}

    public static void install(Function<ClassLoader, EarlyVideo> earlyFactory) {
        FACTORY.set(earlyFactory);
        System.setProperty(ACTIVE_PROPERTY, "1");
    }

    public static void render(ClassLoader loader) {
        EarlyVideo current = VIDEO.get();

        if (current == null) {
            if (CREATED.get()) return;
            CREATED.set(true);

            Function<ClassLoader, EarlyVideo> earlyFactory = FACTORY.get();
            if (earlyFactory == null) return;

            try {
                current = earlyFactory.apply(loader);
            } catch (Throwable throwable) {
                System.err.println("[NarutoLoading Agent] Failed to create the early video: " + throwable.getMessage());
                return;
            }

            VIDEO.set(current);
            if (current == null) return;
        }

        current.present(true);
    }

    @SuppressWarnings("unused")
    public static void detach() {
        FACTORY.set(null);
        System.clearProperty(ACTIVE_PROPERTY);

        EarlyVideo current = VIDEO.getAndSet(null);

        if (current != null) System.getProperties().put(SESSION_PROPERTY, current);
    }
}
