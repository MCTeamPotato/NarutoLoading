package me.kall.narutoloading.wall.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * World-scoped cache of media metadata reported by clients. Entries are "last report wins" and are
 * treated as untrusted decorations; nothing here is required for playback.
 */
public final class MediaInfoStorage extends SavedData {
    public static final String DATA_NAME = "NarutoLoadingMediaInfo";

    private static final String ENTRIES_KEY = "Entries";
    private static final String SHA_KEY = "Sha256";
    private static final String NAME_KEY = "Name";
    private static final String WIDTH_KEY = "Width";
    private static final String HEIGHT_KEY = "Height";
    private static final String PNG_KEY = "Png";
    private static final String UPDATED_KEY = "Updated";
    private static final String REPORTER_KEY = "Reporter";

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private MediaInfoStorage() {}

    public static @NotNull MediaInfoStorage get(@NotNull ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(tag -> load(level, tag), MediaInfoStorage::new, DATA_NAME);
    }

    public @Nullable Entry get(@NotNull String sha256) {
        return this.entries.get(sha256);
    }

    public void put(@NotNull Entry entry, int maxEntries) {
        this.entries.put(entry.sha256(), entry);
        this.setDirty();

        if (maxEntries <= 0 || this.entries.size() <= maxEntries) return;

        List<String> keys = new ArrayList<>(this.entries.keySet());
        keys.sort((left, right) -> Long.compare(this.entries.get(left).updatedAt(), this.entries.get(right).updatedAt()));

        for (int index = 0; index < keys.size() - maxEntries; index++) this.entries.remove(keys.get(index));
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag) {
        ListTag list = new ListTag();

        for (Entry entry : this.entries.values()) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString(SHA_KEY, entry.sha256());
            entryTag.putString(NAME_KEY, entry.name());
            entryTag.putInt(WIDTH_KEY, entry.width());
            entryTag.putInt(HEIGHT_KEY, entry.height());
            entryTag.putByteArray(PNG_KEY, entry.png());
            entryTag.putLong(UPDATED_KEY, entry.updatedAt());
            entryTag.putString(REPORTER_KEY, entry.reporter());
            list.add(entryTag);
        }

        tag.put(ENTRIES_KEY, list);
        return tag;
    }

    private static @NotNull MediaInfoStorage load(@NotNull ServerLevel level, @NotNull CompoundTag tag) {
        MediaInfoStorage storage = new MediaInfoStorage();
        ListTag list = tag.getList(ENTRIES_KEY, Tag.TAG_COMPOUND);

        for (int index = 0; index < list.size(); index++) {
            CompoundTag entryTag = list.getCompound(index);
            String sha256 = entryTag.getString(SHA_KEY);
            if (sha256.length() != 64) continue;

            storage.entries.put(sha256, new Entry(
                    sha256,
                    entryTag.getString(NAME_KEY),
                    entryTag.getInt(WIDTH_KEY),
                    entryTag.getInt(HEIGHT_KEY),
                    entryTag.getByteArray(PNG_KEY),
                    entryTag.getLong(UPDATED_KEY),
                    entryTag.getString(REPORTER_KEY)
            ));
        }

        return storage;
    }

    public record Entry(@NotNull String sha256, @NotNull String name, int width, int height, byte @NotNull [] png, long updatedAt, @NotNull String reporter) {}
}
