package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.config.api.Config;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.UnmodifiableView;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

public final class ServerConfig {
    public static final String WALL_BLOCKS = "wallBlocks";
    public static final String BUILDER_ITEM = "builderItem";
    public static final String WALL_MAX_SIDE = "wallMaxSide";
    public static final String WALL_MAX_AREA = "wallMaxArea";
    public static final String EDIT_DISTANCE = "editDistance";

    public static final String WALL_POLICY = "wallPolicy";
    public static final String MAX_WALLS_PER_PLAYER = "maxWallsPerPlayer";
    public static final String MAX_AREA_PER_PLAYER = "maxAreaPerPlayer";
    public static final String CREATE_COOLDOWN_SECONDS = "createCooldownSeconds";
    public static final String ALLOW_PUBLIC_EDIT = "allowPublicEdit";
    public static final String ALLOW_PUBLIC_CLEAN = "allowPublicClean";
    public static final String ADMIN_PERMISSION_LEVEL = "adminPermissionLevel";

    public static final String POLICY_OPEN = "open";
    public static final String POLICY_OWNER = "owner";
    public static final String POLICY_PERMISSION = "permission";

    private static final String DEFAULT_WALL_BLOCKS = "minecraft:stone,minecraft:stone_bricks,minecraft:chiseled_stone_bricks,minecraft:smooth_stone,minecraft:quartz_block,minecraft:white_concrete,minecraft:iron_block,minecraft:glass";

    private static final AtomicReference<Config> CONFIG = new AtomicReference<>(create());
    private static final AtomicReference<Set<String>> WALL_BLOCK_SET = new AtomicReference<>(parseBlocks(CONFIG.get().getString(WALL_BLOCKS, DEFAULT_WALL_BLOCKS)));

    private ServerConfig() {}

    public static synchronized void reload() {
        CONFIG.set(create());
        WALL_BLOCK_SET.set(parseBlocks(CONFIG.get().getString(WALL_BLOCKS, DEFAULT_WALL_BLOCKS)));
        NarutoLog.info("Reloaded the server config.");
    }

    private static @NotNull Config create() {
        try {
            return defaults(Config.builder().file("config/narutoloading-server.properties")).autoCreate(true).build();
        } catch (Throwable throwable) {
            NarutoLog.error("[NarutoLoading] Exception loading the server config file, falling back to in-memory defaults: " + throwable.getMessage());
            return defaults(Config.builder()).build();
        }
    }

    private static @NotNull Config.Builder defaults(@NotNull Config.Builder builder) {
        return builder.prefix("narutoloading.server.")
                .header("""
                        NarutoLoading server settings.
                        wallBlocks: comma separated block ids that may form a wall frame.
                        builderItem: item id used to select wall corners while sneaking.
                        wallPolicy: open | owner | permission. Who may edit, remove or clean a wall.
                          open = anyone in range, owner = only the builder or an admin, permission = only admins.
                        maxWallsPerPlayer: max walls one player may own, 0 disables the limit.
                        maxAreaPerPlayer: max total wall area one player may own, 0 disables the limit.
                        createCooldownSeconds: minimum seconds between two wall creations by the same player, 0 disables it.
                        allowPublicEdit: with wallPolicy=open, allow non-owners to edit and remove walls.
                        allowPublicClean: with wallPolicy=open, allow non-owners to clean walls.
                        adminPermissionLevel: permission level treated as wall admin.""")
                .defaultValue(WALL_BLOCKS, DEFAULT_WALL_BLOCKS)
                .defaultValue(BUILDER_ITEM, "minecraft:stick")
                .defaultValue(WALL_MAX_SIDE, 64)
                .defaultValue(WALL_MAX_AREA, 2048)
                .defaultValue(EDIT_DISTANCE, 64)
                .defaultValue(WALL_POLICY, POLICY_OWNER)
                .defaultValue(MAX_WALLS_PER_PLAYER, 0)
                .defaultValue(MAX_AREA_PER_PLAYER, 0)
                .defaultValue(CREATE_COOLDOWN_SECONDS, 0)
                .defaultValue(ALLOW_PUBLIC_EDIT, true)
                .defaultValue(ALLOW_PUBLIC_CLEAN, true)
                .defaultValue(ADMIN_PERMISSION_LEVEL, 2);
    }

    public static @NotNull Set<String> wallBlocks() {
        return WALL_BLOCK_SET.get();
    }

    public static @NotNull String builderItem() {
        return CONFIG.get().getString(BUILDER_ITEM, "minecraft:stick").trim().toLowerCase(Locale.ROOT);
    }

    public static int wallMaxSide() {
        return Math.max(1, CONFIG.get().getInt(WALL_MAX_SIDE, 64));
    }

    public static int wallMaxArea() {
        return Math.max(1, CONFIG.get().getInt(WALL_MAX_AREA, 2048));
    }

    public static int editDistance() {
        return Math.max(1, CONFIG.get().getInt(EDIT_DISTANCE, 64));
    }

    /**
     * @return {@link #POLICY_OPEN}, {@link #POLICY_OWNER}, or {@link #POLICY_PERMISSION}; falls back to {@link #POLICY_OWNER} if unrecognized
     */
    public static @NotNull String wallPolicy() {
        String value = CONFIG.get().getString(WALL_POLICY, POLICY_OWNER).trim().toLowerCase(Locale.ROOT);
        if (value.equals(POLICY_OPEN) || value.equals(POLICY_PERMISSION) || value.equals(POLICY_OWNER)) return value;
        return POLICY_OWNER;
    }

    public static int maxWallsPerPlayer() {
        return Math.max(0, CONFIG.get().getInt(MAX_WALLS_PER_PLAYER, 0));
    }

    public static int maxAreaPerPlayer() {
        return Math.max(0, CONFIG.get().getInt(MAX_AREA_PER_PLAYER, 0));
    }

    public static int createCooldownSeconds() {
        return Math.max(0, CONFIG.get().getInt(CREATE_COOLDOWN_SECONDS, 0));
    }

    public static boolean allowPublicEdit() {
        return CONFIG.get().getBoolean(ALLOW_PUBLIC_EDIT, true);
    }

    public static boolean allowPublicClean() {
        return CONFIG.get().getBoolean(ALLOW_PUBLIC_CLEAN, true);
    }

    public static int adminPermissionLevel() {
        return Math.max(0, Math.min(4, CONFIG.get().getInt(ADMIN_PERMISSION_LEVEL, 2)));
    }

    private static @NotNull @UnmodifiableView Set<String> parseBlocks(@NotNull String value) {
        Set<String> blocks = new LinkedHashSet<>();

        for (String part : value.split(",")) {
            String id = part.trim().toLowerCase(Locale.ROOT);
            if (!id.isEmpty()) blocks.add(id);
        }

        return Collections.unmodifiableSet(blocks);
    }
}
