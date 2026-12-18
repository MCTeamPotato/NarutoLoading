package me.kall.narutoloading.network;

public final class Capability {
    public static final int WALL_SYNC = 1;
    public static final int PAGED_WALL_SYNC = 1 << 1;
    public static final int MEDIA_PRESENCE = 1 << 2;

    private static final int CLIENT = WALL_SYNC;

    private Capability() {}

    public static int client() {
        return CLIENT;
    }

    public static boolean supports(int flags, int capability) {
        return (flags & capability) == capability;
    }
}
