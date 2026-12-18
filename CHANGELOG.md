# 1.2.0
- Reworked the settings screen around a single draft. Changes are previewed immediately but only written to `config/narutoloading.properties` when **Apply** is pressed; **Revert** restores the applied values, **Done** applies and closes, and closing with pending changes asks before discarding them. The previous debounced auto-save and single-step Undo are gone.
- Wall media and volume edits are staged the same way and sent to the server with the same Apply, instead of being auto-sent while dragging a slider.
- Rebuilt the World Walls page as a wall list next to the selected wall's editor, with rendering, sound and video lighting below it. The wall admin page uses the same list, metadata rows and actions, so both pages now behave and read identically.
- The admin wall list and the new media library list size themselves from the window instead of a fixed height.
- The Media page now shows the current entry as a headline and lists every entry with resolution, length and audio marker; clicking an entry switches to it.
- Settings controls read their range, step and default from the config definition. This fixes options whose sliders could not reach values the config actually allowed (shimmer speed/density, shimmer update rate, audio distance, debug interval, and the video size limits).
- The video lighting update rate can now go up to 20 Hz (one update per tick) instead of being capped at 10; the default stays at 10.
- The yt-dlp install/re-detect flow is shared by the General page and the download card instead of being duplicated.
- Requires NarutoUI 1.13.0.

# 1.1.0
