package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.config.api.Config;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.UnmodifiableView;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public final class ServerConfig {
    public static final String WALL_BLOCKS = "wallBlocks";
    public static final String BUILDER_ITEM = "builderItem";
    public static final String WALL_MAX_SIDE = "wallMaxSide";
    public static final String WALL_MAX_AREA = "wallMaxArea";
    public static final String EDIT_DISTANCE = "editDistance";
    public static final String ALLOW_PLAYER_BUILD = "allowPlayerBuild";
    public static final String PLAYER_BUILD_PERMISSION_LEVEL = "playerBuildPermissionLevel";
    public static final String OP_BYPASS_LEVEL = "opBypassLevel";
    public static final String ALLOW_ANYONE_EDIT = "allowAnyoneEdit";
    public static final String LEGACY_WALLS_OPEN = "legacyWallsOpen";
    public static final String MAX_WALLS_PER_PLAYER = "maxWallsPerPlayer";
    public static final String MAX_WALLS_PER_DIMENSION = "maxWallsPerDimension";
    public static final String BUILD_COOLDOWN_TICKS = "buildCooldownTicks";
    public static final String MAX_UPDATES_PER_MINUTE = "maxUpdatesPerMinute";
    public static final String ALLOWED_DIMENSIONS = "allowedDimensions";
    public static final String BLOCKED_DIMENSIONS = "blockedDimensions";
    public static final String SYNC_WALLS_PER_PAGE = "syncWallsPerPage";
    public static final String AUDIT_LOG = "auditLog";
    public static final String ADMIN_READ_PERMISSION_LEVEL = "adminReadPermissionLevel";
    public static final String ADMIN_WRITE_PERMISSION_LEVEL = "adminWritePermissionLevel";

    private static final String DEFAULT_WALL_BLOCKS = "minecraft:stone,minecraft:stone_bricks,minecraft:chiseled_stone_bricks,minecraft:smooth_stone,minecraft:quartz_block,minecraft:white_concrete,minecraft:iron_block,minecraft:glass";

    private static volatile Snapshot current = load();

    private ServerConfig() {}

    public static @NotNull Snapshot snapshot() {
        return current;
    }

    public static void reload() {
        current = load();
    }

    public static @NotNull Set<String> wallBlocks() {
        return current.wallBlocks;
    }

    public static @NotNull String builderItem() {
        return current.builderItem;
    }

    public static int wallMaxSide() {
        return current.wallMaxSide;
    }

    public static int wallMaxArea() {
        return current.wallMaxArea;
    }

    public static int editDistance() {
        return current.editDistance;
    }

    public static boolean allowPlayerBuild() {
        return current.allowPlayerBuild;
    }

    public static int playerBuildPermissionLevel() {
        return current.playerBuildPermissionLevel;
    }

    public static int opBypassLevel() {
        return current.opBypassLevel;
    }

    public static boolean allowAnyoneEdit() {
        return current.allowAnyoneEdit;
    }

    public static boolean legacyWallsOpen() {
        return current.legacyWallsOpen;
    }

    public static int maxWallsPerPlayer() {
        return current.maxWallsPerPlayer;
    }

    public static int maxWallsPerDimension() {
        return current.maxWallsPerDimension;
    }

    public static int buildCooldownTicks() {
        return current.buildCooldownTicks;
    }

    public static int maxUpdatesPerMinute() {
        return current.maxUpdatesPerMinute;
    }

    public static @NotNull @UnmodifiableView Set<String> allowedDimensions() {
        return current.allowedDimensions;
    }

    public static @NotNull @UnmodifiableView Set<String> blockedDimensions() {
        return current.blockedDimensions;
    }

    public static int syncWallsPerPage() {
        return current.syncWallsPerPage;
    }

    public static boolean auditLog() {
        return current.auditLog;
    }

    public static int adminReadPermissionLevel() {
        return current.adminReadPermissionLevel;
    }

    public static int adminWritePermissionLevel() {
        return current.adminWritePermissionLevel;
    }

    public static @NotNull CompoundTag toTag() {
        Snapshot snapshot = current;
        CompoundTag tag = new CompoundTag();

        tag.putString(WALL_BLOCKS, String.join(",", snapshot.wallBlocks));
        tag.putString(BUILDER_ITEM, snapshot.builderItem);
        tag.putInt(WALL_MAX_SIDE, snapshot.wallMaxSide);
        tag.putInt(WALL_MAX_AREA, snapshot.wallMaxArea);
        tag.putInt(EDIT_DISTANCE, snapshot.editDistance);
        tag.putBoolean(ALLOW_PLAYER_BUILD, snapshot.allowPlayerBuild);
        tag.putInt(PLAYER_BUILD_PERMISSION_LEVEL, snapshot.playerBuildPermissionLevel);
        tag.putInt(OP_BYPASS_LEVEL, snapshot.opBypassLevel);
        tag.putBoolean(ALLOW_ANYONE_EDIT, snapshot.allowAnyoneEdit);
        tag.putBoolean(LEGACY_WALLS_OPEN, snapshot.legacyWallsOpen);
        tag.putInt(MAX_WALLS_PER_PLAYER, snapshot.maxWallsPerPlayer);
        tag.putInt(MAX_WALLS_PER_DIMENSION, snapshot.maxWallsPerDimension);
        tag.putInt(BUILD_COOLDOWN_TICKS, snapshot.buildCooldownTicks);
        tag.putInt(MAX_UPDATES_PER_MINUTE, snapshot.maxUpdatesPerMinute);
        tag.putString(ALLOWED_DIMENSIONS, String.join(",", snapshot.allowedDimensions));
        tag.putString(BLOCKED_DIMENSIONS, String.join(",", snapshot.blockedDimensions));
        tag.putInt(SYNC_WALLS_PER_PAGE, snapshot.syncWallsPerPage);
        tag.putBoolean(AUDIT_LOG, snapshot.auditLog);
        tag.putInt(ADMIN_READ_PERMISSION_LEVEL, snapshot.adminReadPermissionLevel);
        tag.putInt(ADMIN_WRITE_PERMISSION_LEVEL, snapshot.adminWritePermissionLevel);
        return tag;
    }

    private static @NotNull Snapshot load() {
        try {
            return new Snapshot(defaults(Config.builder().file("config/narutoloading-server.properties")).autoCreate(true).build());
        } catch (Throwable throwable) {
            return new Snapshot(defaults(Config.builder()).build());
        }
    }

    private static @NotNull Config.Builder defaults(@NotNull Config.Builder builder) {
        return builder.prefix("narutoloading.server.")
                .header("NarutoLoading server settings.\nwallBlocks: comma separated block ids that may form a wall frame.\nbuilderItem: item id used to select wall corners while sneaking.")
                .defaultValue(WALL_BLOCKS, DEFAULT_WALL_BLOCKS)
                .defaultValue(BUILDER_ITEM, "minecraft:stick")
                .defaultValue(WALL_MAX_SIDE, 64)
                .defaultValue(WALL_MAX_AREA, 2048)
                .defaultValue(EDIT_DISTANCE, 64)
                .defaultValue(ALLOW_PLAYER_BUILD, true)
                .defaultValue(PLAYER_BUILD_PERMISSION_LEVEL, 0)
                .defaultValue(OP_BYPASS_LEVEL, 2)
                .defaultValue(ALLOW_ANYONE_EDIT, false)
                .defaultValue(LEGACY_WALLS_OPEN, true)
                .defaultValue(MAX_WALLS_PER_PLAYER, 32)
                .defaultValue(MAX_WALLS_PER_DIMENSION, 512)
                .defaultValue(BUILD_COOLDOWN_TICKS, 20)
                .defaultValue(MAX_UPDATES_PER_MINUTE, 30)
                .defaultValue(ALLOWED_DIMENSIONS, "")
                .defaultValue(BLOCKED_DIMENSIONS, "")
                .defaultValue(SYNC_WALLS_PER_PAGE, 64)
                .defaultValue(AUDIT_LOG, true)
                .defaultValue(ADMIN_READ_PERMISSION_LEVEL, 1)
                .defaultValue(ADMIN_WRITE_PERMISSION_LEVEL, 2);
    }

    private static @NotNull @UnmodifiableView Set<String> parseIds(@NotNull String value) {
        Set<String> ids = new LinkedHashSet<>();

        for (String part : value.split(",")) {
            String id = part.trim().toLowerCase(Locale.ROOT);
            if (!id.isEmpty()) ids.add(id);
        }

        return Collections.unmodifiableSet(ids);
    }

    public static final class Snapshot {
        private final Set<String> wallBlocks;
        private final String builderItem;
        private final int wallMaxSide, wallMaxArea, editDistance;
        private final boolean allowPlayerBuild;
        private final int playerBuildPermissionLevel, opBypassLevel;
        private final boolean allowAnyoneEdit, legacyWallsOpen;
        private final int maxWallsPerPlayer, maxWallsPerDimension;
        private final int buildCooldownTicks, maxUpdatesPerMinute;
        private final Set<String> allowedDimensions, blockedDimensions;
        private final int syncWallsPerPage;
        private final boolean auditLog;
        private final int adminReadPermissionLevel, adminWritePermissionLevel;

        private Snapshot(@NotNull Config config) {
            this.wallBlocks = parseIds(config.getString(WALL_BLOCKS, DEFAULT_WALL_BLOCKS));
            this.builderItem = config.getString(BUILDER_ITEM, "minecraft:stick").trim().toLowerCase(Locale.ROOT);
            this.wallMaxSide = Math.max(1, config.getInt(WALL_MAX_SIDE, 64));
            this.wallMaxArea = Math.max(1, config.getInt(WALL_MAX_AREA, 2048));
            this.editDistance = Math.max(1, config.getInt(EDIT_DISTANCE, 64));
            this.allowPlayerBuild = config.getBoolean(ALLOW_PLAYER_BUILD, true);
            this.playerBuildPermissionLevel = Math.max(0, Math.min(4, config.getInt(PLAYER_BUILD_PERMISSION_LEVEL, 0)));
            this.opBypassLevel = Math.max(0, Math.min(4, config.getInt(OP_BYPASS_LEVEL, 2)));
            this.allowAnyoneEdit = config.getBoolean(ALLOW_ANYONE_EDIT, false);
            this.legacyWallsOpen = config.getBoolean(LEGACY_WALLS_OPEN, true);
            this.maxWallsPerPlayer = Math.max(0, config.getInt(MAX_WALLS_PER_PLAYER, 32));
            this.maxWallsPerDimension = Math.max(0, config.getInt(MAX_WALLS_PER_DIMENSION, 512));
            this.buildCooldownTicks = Math.max(0, config.getInt(BUILD_COOLDOWN_TICKS, 20));
            this.maxUpdatesPerMinute = Math.max(1, config.getInt(MAX_UPDATES_PER_MINUTE, 30));
            this.allowedDimensions = parseIds(config.getString(ALLOWED_DIMENSIONS, ""));
            this.blockedDimensions = parseIds(config.getString(BLOCKED_DIMENSIONS, ""));
            this.syncWallsPerPage = Math.max(1, Math.min(1024, config.getInt(SYNC_WALLS_PER_PAGE, 64)));
            this.auditLog = config.getBoolean(AUDIT_LOG, true);
            this.adminReadPermissionLevel = Math.max(0, Math.min(4, config.getInt(ADMIN_READ_PERMISSION_LEVEL, 1)));
            this.adminWritePermissionLevel = Math.max(0, Math.min(4, config.getInt(ADMIN_WRITE_PERMISSION_LEVEL, 2)));
        }
    }
}
