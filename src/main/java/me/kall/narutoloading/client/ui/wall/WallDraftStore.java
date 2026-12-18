package me.kall.narutoloading.client.ui.wall;

import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.WallUpdateMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.client.ClientWallPolicy;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Staged per-wall media and volume edits.
 *
 * <p>Wall settings live on the server, so they cannot ride the local config draft. Instead each
 * wall keeps a small draft here, compared against the wall's live values to decide whether it is
 * dirty. {@link #commit()} sends one update per changed wall when the player presses Apply, which
 * replaces the previous debounced auto-send and the "still holding the mouse button" retry loop.
 */
public final class WallDraftStore {
    private final Map<Wall, Draft> drafts = new LinkedHashMap<>();

    /**
     * One staged wall edit.
     *
     * @param media  media name, empty to follow the library selection
     * @param volume per-wall volume multiplier
     */
    public record Draft(@NotNull String media, float volume) {}

    /**
     * Returns the staged value for a wall, falling back to its live values.
     */
    public @NotNull Draft draft(@NotNull Wall wall) {
        Draft draft = this.drafts.get(wall);
        return draft == null ? new Draft(wall.media(), wall.volume()) : draft;
    }

    public void media(@NotNull Wall wall, @NotNull String media) {
        Draft current = this.draft(wall);
        this.drafts.put(wall, new Draft(media, current.volume()));
    }

    public void volume(@NotNull Wall wall, float volume) {
        Draft current = this.draft(wall);
        this.drafts.put(wall, new Draft(current.media(), volume));
    }

    /**
     * Drops the draft for one wall, so it falls back to its live values again.
     */
    public void revert(@NotNull Wall wall) {
        this.drafts.remove(wall);
    }

    /**
     * Drops every staged wall edit.
     */
    public void revertAll() {
        this.drafts.clear();
    }

    public boolean isDirty(@NotNull Wall wall) {
        Draft draft = this.drafts.get(wall);
        if (draft == null) return false;

        return !draft.media().equals(wall.media()) || Math.abs(draft.volume() - wall.volume()) > 1.0E-4F;
    }

    public boolean anyDirty() {
        for (Wall wall : this.drafts.keySet()) {
            if (this.isDirty(wall)) return true;
        }
        return false;
    }

    /**
     * Returns the number of walls with staged edits that differ from their live values.
     */
    int dirtyCount() {
        int count = 0;
        for (Wall wall : this.drafts.keySet()) {
            if (this.isDirty(wall)) count++;
        }
        return count;
    }

    /**
     * Sends every staged wall edit. Walls the player may no longer edit are skipped, matching the
     * server-side re-validation. Cleared drafts are dropped even when the send is skipped.
     */
    public void commit() {
        if (this.drafts.isEmpty()) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) return;

        for (Map.Entry<Wall, Draft> entry : this.drafts.entrySet()) {
            Wall wall = entry.getKey();
            Draft draft = entry.getValue();

            if (draft.media().equals(wall.media()) && Math.abs(draft.volume() - wall.volume()) <= 1.0E-4F) continue;
            if (!ClientWallPolicy.canEdit(wall)) continue;

            Wall updated = this.updated(wall, draft);
            if (updated == null) continue;

            NarutoNetwork.CHANNEL.sendToServer(new WallUpdateMessage(updated));
        }

        this.drafts.clear();
    }

    private @Nullable Wall updated(@NotNull Wall wall, @NotNull Draft draft) {
        Wall updated = Wall.fromCorners(wall.toLongArray(), wall.dimension());
        if (updated == null) return null;

        updated.settings().media(draft.media());
        updated.settings().volume(draft.volume());
        return updated;
    }
}
