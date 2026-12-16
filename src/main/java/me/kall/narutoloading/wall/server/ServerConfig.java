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
    public static final String MEDIA_INFO_SYNC = "mediaInfoSync";
    public static final String MEDIA_INFO_MAX_BYTES = "mediaInfoMaxBytes";
    public static final String MEDIA_INFO_MAX_ENTRIES = "mediaInfoMaxEntries";
    public static final String MEDIA_INFO_UPLOAD_PERMISSION_LEVEL = "mediaInfoUploadPermissionLevel";

    private static final String DEFAULT_WALL_BLOCKS = "minecraft:stone,minecraft:stone_bricks,minecraft:chiseled_stone_bricks,minecraft:smooth_stone,minecraft:quartz_block,minecraft:white_concrete,minecraft:iron_block,minecraft:glass";

    private static final String FILE = "config/narutoloading-server.properties";
    private static final String VERSION_KEY = "Version";
    private static final int PNG_LIMIT = 64 * 1024;

    private static volatile State state = load(0);

    private ServerConfig() {}

    public static @NotNull Snapshot snapshot() {
        return state.snapshot;
    }

    public static int version() {
        return state.version;
    }

    public static void reload() {
        state = load(state.version + 1);
    }

    public static @NotNull Set<String> wallBlocks() {
        return state.snapshot.wallBlocks;
    }

    public static @NotNull String builderItem() {
        return state.snapshot.builderItem;
    }

    public static int wallMaxSide() {
        return state.snapshot.wallMaxSide;
    }

    public static int wallMaxArea() {
        return state.snapshot.wallMaxArea;
    }

    public static int editDistance() {
        return state.snapshot.editDistance;
    }

    public static boolean allowPlayerBuild() {
        return state.snapshot.allowPlayerBuild;
    }

    public static int playerBuildPermissionLevel() {
        return state.snapshot.playerBuildPermissionLevel;
    }

    public static int opBypassLevel() {
        return state.snapshot.opBypassLevel;
    }

    public static boolean allowAnyoneEdit() {
        return state.snapshot.allowAnyoneEdit;
    }

    public static boolean legacyWallsOpen() {
        return state.snapshot.legacyWallsOpen;
    }

    public static int maxWallsPerPlayer() {
        return state.snapshot.maxWallsPerPlayer;
    }

    public static int maxWallsPerDimension() {
        return state.snapshot.maxWallsPerDimension;
    }

    public static int buildCooldownTicks() {
        return state.snapshot.buildCooldownTicks;
    }

    public static int maxUpdatesPerMinute() {
        return state.snapshot.maxUpdatesPerMinute;
    }

    public static @NotNull @UnmodifiableView Set<String> allowedDimensions() {
        return state.snapshot.allowedDimensions;
    }

    public static @NotNull @UnmodifiableView Set<String> blockedDimensions() {
        return state.snapshot.blockedDimensions;
    }

    public static int syncWallsPerPage() {
        return state.snapshot.syncWallsPerPage;
    }

    public static boolean auditLog() {
        return state.snapshot.auditLog;
    }

    public static int adminReadPermissionLevel() {
        return state.snapshot.adminReadPermissionLevel;
    }

    public static int adminWritePermissionLevel() {
        return state.snapshot.adminWritePermissionLevel;
    }

    public static boolean mediaInfoSync() {
        return state.snapshot.mediaInfoSync;
    }

    public static int mediaInfoMaxBytes() {
        return state.snapshot.mediaInfoMaxBytes;
    }

    public static int mediaInfoMaxEntries() {
        return state.snapshot.mediaInfoMaxEntries;
    }

    public static int mediaInfoUploadPermissionLevel() {
        return state.snapshot.mediaInfoUploadPermissionLevel;
    }

    public static @NotNull CompoundTag toTag() {
        Snapshot snapshot = state.snapshot;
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
        tag.putBoolean(MEDIA_INFO_SYNC, snapshot.mediaInfoSync);
        tag.putInt(MEDIA_INFO_MAX_BYTES, snapshot.mediaInfoMaxBytes);
        tag.putInt(MEDIA_INFO_MAX_ENTRIES, snapshot.mediaInfoMaxEntries);
        tag.putInt(MEDIA_INFO_UPLOAD_PERMISSION_LEVEL, snapshot.mediaInfoUploadPermissionLevel);
        tag.putInt(VERSION_KEY, state.version);
        return tag;
    }

    public static @NotNull Result apply(@NotNull String key, @NotNull String value, int expectedVersion) {
        State state = ServerConfig.state;
        if (expectedVersion != state.version) return new Result(false, "stale");

        String normalized;
        try {
            normalized = normalize(key, value);
        } catch (RuntimeException exception) {
            return new Result(false, "invalid:" + key);
        }

        try {
            state.config.set(key, normalized).save();
        } catch (RuntimeException exception) {
            return new Result(false, "save-failed");
        }

        ServerConfig.state = new State(state.config, new Snapshot(state.config), state.version + 1);
        return new Result(true, "ok");
    }

    private static @NotNull String normalize(@NotNull String key, @NotNull String value) {
        String trimmed = value.trim();

        switch (key) {
            case WALL_BLOCKS:
            case ALLOWED_DIMENSIONS:
            case BLOCKED_DIMENSIONS: {
                String ids = trimmed.toLowerCase(Locale.ROOT);
                if (key.equals(WALL_BLOCKS) && ids.isEmpty()) throw new IllegalArgumentException();
                for (String part : ids.split(",")) {
                    String id = part.trim();
                    if (id.isEmpty()) continue;
                    if (!id.contains(":")) throw new IllegalArgumentException();
                }
                return ids;
            }
            case BUILDER_ITEM: {
                String id = trimmed.toLowerCase(Locale.ROOT);
                if (!id.contains(":")) throw new IllegalArgumentException();
                return id;
            }
            case ALLOW_PLAYER_BUILD:
            case ALLOW_ANYONE_EDIT:
            case LEGACY_WALLS_OPEN:
            case MEDIA_INFO_SYNC:
            case AUDIT_LOG: {
                Boolean parsed = Config.parseBoolean(trimmed);
                if (parsed == null) throw new IllegalArgumentException();
                return parsed.toString();
            }
            case PLAYER_BUILD_PERMISSION_LEVEL:
            case OP_BYPASS_LEVEL:
            case ADMIN_READ_PERMISSION_LEVEL:
            case ADMIN_WRITE_PERMISSION_LEVEL:
            case MEDIA_INFO_UPLOAD_PERMISSION_LEVEL:
                return Integer.toString(integer(trimmed, 0, 4));
            case WALL_MAX_SIDE:
            case WALL_MAX_AREA:
            case EDIT_DISTANCE:
                return Integer.toString(integer(trimmed, 1, 65_536));
            case MAX_WALLS_PER_PLAYER:
            case MAX_WALLS_PER_DIMENSION:
                return Integer.toString(integer(trimmed, 0, 1_000_000));
            case BUILD_COOLDOWN_TICKS:
                return Integer.toString(integer(trimmed, 0, 120_000));
            case MAX_UPDATES_PER_MINUTE:
                return Integer.toString(integer(trimmed, 1, 100_000));
            case SYNC_WALLS_PER_PAGE:
                return Integer.toString(integer(trimmed, 1, 1024));
            case MEDIA_INFO_MAX_BYTES:
                return Integer.toString(integer(trimmed, 1024, PNG_LIMIT));
            case MEDIA_INFO_MAX_ENTRIES:
                return Integer.toString(integer(trimmed, 0, 10_000));
            default:
                throw new IllegalArgumentException();
        }
    }

    private static int integer(@NotNull String value, int min, int max) {
        int parsed = Integer.parseInt(value);
        if (parsed < min || parsed > max) throw new IllegalArgumentException();
        return parsed;
    }

    private static @NotNull State load(int version) {
        try {
            Config config = defaults(Config.builder().file(FILE)).autoCreate(true).build();
            return new State(config, new Snapshot(config), version);
        } catch (Throwable throwable) {
            Config config = defaults(Config.builder()).build();
            return new State(config, new Snapshot(config), version);
        }
    }

    public record Result(boolean success, @NotNull String message) {}

    private static final class State {
        private final Config config;
        private final Snapshot snapshot;
        private final int version;

        private State(@NotNull Config config, @NotNull Snapshot snapshot, int version) {
            this.config = config;
            this.snapshot = snapshot;
            this.version = version;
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
                .defaultValue(ADMIN_WRITE_PERMISSION_LEVEL, 2)
                .defaultValue(MEDIA_INFO_SYNC, true)
                .defaultValue(MEDIA_INFO_MAX_BYTES, 32768)
                .defaultValue(MEDIA_INFO_MAX_ENTRIES, 512)
                .defaultValue(MEDIA_INFO_UPLOAD_PERMISSION_LEVEL, 0);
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
        private final boolean mediaInfoSync;
        private final int mediaInfoMaxBytes, mediaInfoMaxEntries, mediaInfoUploadPermissionLevel;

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
            this.mediaInfoSync = config.getBoolean(MEDIA_INFO_SYNC, true);
            this.mediaInfoMaxBytes = Math.max(1024, Math.min(PNG_LIMIT, config.getInt(MEDIA_INFO_MAX_BYTES, 32768)));
            this.mediaInfoMaxEntries = Math.max(0, Math.min(10_000, config.getInt(MEDIA_INFO_MAX_ENTRIES, 512)));
            this.mediaInfoUploadPermissionLevel = Math.max(0, Math.min(4, config.getInt(MEDIA_INFO_UPLOAD_PERMISSION_LEVEL, 0)));
        }
    }
}
