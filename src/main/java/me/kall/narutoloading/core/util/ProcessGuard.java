package me.kall.narutoloading.core.util;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ProcessGuard {
    private static final Set<Process> PROCESSES = ConcurrentHashMap.newKeySet();

    static {
        Thread hook = new Thread(ProcessGuard::killAll, "NarutoLoading-ProcessGuard");
        Runtime.getRuntime().addShutdownHook(hook);
    }

    private ProcessGuard() {}

    public static void register(Process process) {
        PROCESSES.add(process);
    }

    public static void unregister(Process process) {
        PROCESSES.remove(process);
    }

    public static void kill(Process process) {
        PROCESSES.remove(process);
        if (process == null || !process.isAlive()) return;

        process.destroyForcibly();
    }

    public static void killAll() {
        for (Process process : PROCESSES) {
            if (process == null || !process.isAlive()) continue;

            try {
                process.destroyForcibly();
            } catch (Throwable ignored) {
                // The process already exited or the JVM is going down.
            }
        }

        PROCESSES.clear();
    }
}
