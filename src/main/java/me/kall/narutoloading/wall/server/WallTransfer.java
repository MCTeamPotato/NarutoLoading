package me.kall.narutoloading.wall.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import me.kall.narutoloading.core.util.NarutoLog;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.WallPutMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Exports individual walls to JSON files and imports them back. The files deliberately contain only
 * wall metadata, never media bytes, so they are safe to share between servers.
 */
public final class WallTransfer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path DIRECTORY = Path.of("config/narutoloading/walls");
    private static final int FORMAT_VERSION = 1;
    private static final int NAME_LIMIT = 96;

    private WallTransfer() {}

    public static @NotNull Path directory() {
        return DIRECTORY;
    }

    public static @Nullable Path export(@NotNull Wall wall) {
        ResourceLocation dimension = wall.identity().dimension();
        BlockPos anchor = wall.identity().leftBottom();

        Entry entry = new Entry(
                FORMAT_VERSION,
                dimension.toString(),
                wall.toLongArray(),
                wall.settings().media(),
                wall.settings().mediaSha256(),
                wall.settings().mediaSize(),
                wall.settings().volume(),
                wall.settings().light(),
                wall.settings().owner() == null ? "" : wall.settings().owner().toString(),
                wall.settings().createdAt()
        );

        String fileName = (dimension.getNamespace() + "_" + dimension.getPath() + "_" + anchor.getX() + "_" + anchor.getY() + "_" + anchor.getZ())
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_.-]", "_") + ".json";

        Path file = DIRECTORY.resolve(fileName);

        try {
            Files.createDirectories(DIRECTORY);
            Path temporary = DIRECTORY.resolve(fileName + ".tmp");

            Files.writeString(temporary, GSON.toJson(entry), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException exception) {
            NarutoLog.error("Could not export wall {}: {}", wall.identity().id(), exception.getMessage());
            return null;
        }

        return file;
    }

    public static @NotNull Result importWall(@NotNull MinecraftServer server, @NotNull String fileName) {
        Path file = resolve(fileName);
        if (file == null) return new Result(null, "invalid-name", false);
        if (!Files.isRegularFile(file)) return new Result(null, "missing-file", false);

        Entry entry;
        try {
            entry = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Entry.class);
        } catch (IOException | JsonSyntaxException exception) {
            NarutoLog.error("Could not read a wall file {}: {}", file, exception.getMessage());
            return new Result(null, "invalid-json", false);
        }

        if (entry == null || entry.corners == null || entry.corners.length != 4) return new Result(null, "invalid-json", false);

        ResourceLocation dimensionId = ResourceLocation.tryParse(entry.dimension == null ? "" : entry.dimension);
        if (dimensionId == null) return new Result(null, "invalid-dimension", false);

        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) return new Result(null, "dimension-not-loaded", false);

        String media = entry.media == null ? "" : entry.media;
        String mediaSha256 = entry.mediaSha256 == null ? "" : entry.mediaSha256;

        if (WallRules.isIllegal(media)) return new Result(null, "invalid-media", false);
        if (WallRules.isIllegalFingerprint(mediaSha256, entry.mediaSize)) return new Result(null, "invalid-fingerprint", false);

        WallStorage storage = WallStorage.get(level);
        if (storage.get(entry.corners) != null) return new Result(null, "exists", false);

        int perDimension = ServerConfig.maxWallsPerDimension();
        if (perDimension > 0 && storage.count() >= perDimension) return new Result(null, "quota", false);

        Wall wall;

        try {
            wall = new Wall(
                    BlockPos.of(entry.corners[0]),
                    BlockPos.of(entry.corners[1]),
                    BlockPos.of(entry.corners[2]),
                    BlockPos.of(entry.corners[3]),
                    dimensionId,
                    media,
                    Math.max(0.0F, Math.min(2.0F, entry.volume)),
                    entry.light,
                    parseOwner(entry.owner),
                    entry.createdAt,
                    entry.version,
                    mediaSha256,
                    entry.mediaSize
            );
        } catch (RuntimeException exception) {
            return new Result(null, "invalid-geometry", false);
        }

        if (wall.areaInvolved().size() > ServerConfig.wallMaxArea()) return new Result(null, "oversized", false);
        if (Math.max(wall.faceWidth(), wall.faceHeight()) > ServerConfig.wallMaxSide()) return new Result(null, "oversized", false);

        storage.add(wall);
        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));
        WallAudit.log(WallPolicy.Action.BUILD, null, wall, true, "import");

        return new Result(wall, "imported", true);
    }

    private static @Nullable Path resolve(@NotNull String fileName) {
        String name = fileName.trim();
        if (name.isEmpty() || name.length() > NAME_LIMIT) return null;

        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (character < 0x20 || character == '/' || character == '\\' || character == ':' || character == '?' || character == '*' || character == '"' || character == '<' || character == '>' || character == '|') return null;
        }

        if (!name.toLowerCase(Locale.ROOT).endsWith(".json")) name += ".json";

        try {
            Path base = DIRECTORY.toAbsolutePath().normalize();
            Path resolved = base.resolve(name).normalize();
            return resolved.startsWith(base) ? resolved : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static @Nullable UUID parseOwner(@Nullable String owner) {
        if (owner == null || owner.isBlank()) return null;

        try {
            return UUID.fromString(owner.trim());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public record Result(@Nullable Wall wall, @NotNull String message, boolean success) {}

    /**
     * Plain field holder instead of a record so Gson can populate it without relying on record support.
     */
    private static final class Entry {
        private int version;
        private String dimension;
        private long[] corners;
        private String media;
        private String mediaSha256;
        private long mediaSize;
        private float volume;
        private boolean light;
        private String owner;
        private long createdAt;

        private Entry() {}

        @SuppressWarnings("ParameterCanBeLocal")
        private Entry(int version, String dimension, long[] corners, String media, String mediaSha256, long mediaSize, float volume, boolean light, String owner, long createdAt) {
            this.version = version;
            this.dimension = dimension;
            this.corners = corners;
            this.media = media;
            this.mediaSha256 = mediaSha256;
            this.mediaSize = mediaSize;
            this.volume = volume;
            this.light = light;
            this.owner = owner;
            this.createdAt = createdAt;
        }
    }
}
