package me.kall.narutoloading.media;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import me.kall.narutoloading.core.util.GamePaths;
import me.kall.narutoloading.core.util.NarutoLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local-only media metadata (favourites, tags, playlists, play counts). It never touches the world
 * save and never influences what other players see.
 */
public final class LibraryStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String FILE = "config/narutoloading/library.json";
    private static final int FORMAT_VERSION = 1;
    private static final int TAG_LIMIT = 32;
    private static final int TAG_LENGTH_LIMIT = 32;
    private static final int PLAYLIST_NAME_LIMIT = 48;

    private final ExecutorService saver = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "NarutoLibrary");
        thread.setDaemon(true);
        return thread;
    });

    private final AtomicBoolean dirty = new AtomicBoolean();

    private final Map<String, Meta> entries = new LinkedHashMap<>();
    private final Map<String, List<String>> playlists = new LinkedHashMap<>();

    public LibraryStore() {
        this.load();
    }

    public boolean favorite(@NotNull String name) {
        Meta meta = this.entries.get(key(name));
        return meta != null && meta.favorite;
    }

    public void favorite(@NotNull String name, boolean value) {
        this.meta(name).favorite = value;
        this.touch();
    }

    public @NotNull List<String> tags(@NotNull String name) {
        Meta meta = this.entries.get(key(name));
        return meta == null ? List.of() : List.copyOf(meta.tags);
    }

    public void tags(@NotNull String name, @NotNull List<String> tags) {
        Meta meta = this.meta(name);
        meta.tags.clear();

        for (String tag : tags) {
            String trimmed = tag.trim();
            if (trimmed.isEmpty() || trimmed.length() > TAG_LENGTH_LIMIT) continue;
            if (meta.tags.size() >= TAG_LIMIT) break;
            if (!meta.tags.contains(trimmed)) meta.tags.add(trimmed);
        }

        this.touch();
    }

    public void played(@NotNull String name) {
        Meta meta = this.meta(name);

        meta.lastPlayedAt = System.currentTimeMillis() / 1000L;
        meta.playCount++;
        this.touch();
    }

    public long lastPlayedAt(@NotNull String name) {
        Meta meta = this.entries.get(key(name));
        return meta == null ? 0L : meta.lastPlayedAt;
    }

    public int playCount(@NotNull String name) {
        Meta meta = this.entries.get(key(name));
        return meta == null ? 0 : meta.playCount;
    }

    public @NotNull List<String> playlistNames() {
        return List.copyOf(this.playlists.keySet());
    }

    public @NotNull List<String> playlist(@NotNull String name) {
        List<String> entries = this.playlists.get(key(name));
        return entries == null ? List.of() : List.copyOf(entries);
    }

    public boolean addToPlaylist(@NotNull String playlist, @NotNull String media) {
        String id = key(playlist);
        if (id.isEmpty() || id.length() > PLAYLIST_NAME_LIMIT) return false;

        List<String> entries = this.playlists.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (!entries.contains(media)) entries.add(media);

        this.touch();
        return true;
    }

    public boolean removeFromPlaylist(@NotNull String playlist, @NotNull String media) {
        List<String> entries = this.playlists.get(key(playlist));
        if (entries == null) return false;

        boolean removed = entries.remove(media);
        if (removed) this.touch();

        return removed;
    }

    public boolean removePlaylist(@NotNull String playlist) {
        if (this.playlists.remove(key(playlist)) == null) return false;

        this.touch();
        return true;
    }

    public void flush() {
        if (!this.dirty.getAndSet(false)) return;

        try {
            this.save();
        } catch (IOException exception) {
            NarutoLog.error("Could not write {}: {}", FILE, exception.getMessage());
        }
    }

    private void touch() {
        this.dirty.set(true);

        try {
            this.saver.execute(this::flush);
        } catch (RuntimeException ignored) {
        }
    }

    private @NotNull Meta meta(@NotNull String name) {
        return this.entries.computeIfAbsent(key(name), ignored -> new Meta(name));
    }

    private static @NotNull String key(@NotNull String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private void save() throws IOException {
        Path file = GamePaths.gameDir().resolve(FILE);
        Path parent = file.getParent();

        if (parent != null) Files.createDirectories(parent);

        Stored stored = new Stored();
        stored.version = FORMAT_VERSION;
        stored.entries = new ArrayList<>(this.entries.values());
        stored.playlists = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : this.playlists.entrySet()) stored.playlists.add(new StoredPlaylist(entry.getKey(), entry.getValue()));

        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(stored), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private void load() {
        Path file = GamePaths.gameDir().resolve(FILE);
        if (!Files.isRegularFile(file)) return;

        Stored stored;
        try {
            stored = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Stored.class);
        } catch (IOException | JsonSyntaxException exception) {
            NarutoLog.error("Could not read {}: {}", FILE, exception.getMessage());
            this.backup(file);
            return;
        }

        if (stored == null) return;

        if (stored.entries != null) {
            for (Meta meta : stored.entries) {
                if (meta == null || meta.name == null || meta.name.isBlank()) continue;
                if (meta.tags == null) meta.tags = new ArrayList<>();

                this.entries.put(key(meta.name), meta);
            }
        }

        if (stored.playlists != null) {
            for (StoredPlaylist playlist : stored.playlists) {
                if (playlist == null || playlist.name == null || playlist.name.isBlank()) continue;

                List<String> entries = this.playlists.computeIfAbsent(key(playlist.name), ignored -> new ArrayList<>());
                if (playlist.entries == null) continue;

                for (String media : playlist.entries) {
                    if (media != null && !media.isBlank() && !entries.contains(media)) entries.add(media);
                }
            }
        }
    }

    private void backup(@NotNull Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            NarutoLog.error("Could not back up a broken {}: {}", FILE, exception.getMessage());
        }
    }

    private static final class Stored {
        private int version;
        private List<Meta> entries;
        private List<StoredPlaylist> playlists;
    }

    private static final class Meta {
        private String name;
        private boolean favorite;
        private List<String> tags = new ArrayList<>();
        private long lastPlayedAt;
        private int playCount;

        private Meta(@NotNull String name) {
            this.name = name;
        }
    }

    private static final class StoredPlaylist {
        private String name;
        private List<String> entries;

        private StoredPlaylist(@NotNull String name, @NotNull List<String> entries) {
            this.name = name;
            this.entries = new ArrayList<>(entries);
        }
    }
}
