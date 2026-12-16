# NarutoLoading

Video loading screens and synchronised in-world video walls for Minecraft.

NarutoLoading replaces the splash, main menu and world-loading screens with your own video (sound
included) and turns block frames into video walls that play in the world. It ships no media:
bring your own files.

## Features

- Video loading screens with optional fade-in/out, shimmer overlay and volume control.
- In-world video walls: build a block frame with the configured builder item, pick media, done.
- Wall glow, distance-based playback, per-wall volume and audio falloff.
- Server-side ownership, quotas, rate limits, audit log and an admin panel.
- Media availability states: the client tells you when a file is missing, of a different version or
  cannot be decoded, instead of showing a black wall.
- Local media library: favourites, tags, playlists, sorting, thumbnails.
- Decode budget: native memory and FFmpeg process counts are capped, with a stall watchdog.
- `/narutoloading stats` for diagnosing stutter/black walls.

## Quick start

1. Install the mod plus the required client dependencies (see Requirements).
2. Install `ffmpeg` and `ffprobe` (same version, same folder) or point the mod at them in
   **Settings → General**.
3. Drop videos/audio into the `narutoloading/` folder in your game directory (same base name pairs
   video and audio, e.g. `naruto.mp4` + `naruto.m4a`).
4. Press `F12` (default) to open settings and check FFmpeg and the media folder.
5. In a world, sneak and use the builder item (`minecraft:stick` by default) on two frame corners.

## Requirements

- Minecraft 1.20.1 with Forge 47.x (Java 17) — see [Compatibility](docs/COMPATIBILITY.md).
- Modern UI and Naruto UI on the client.
- FFmpeg + FFprobe for video/audio probing and playback.
- Optional: yt-dlp for the "download from link" feature.
- On servers, walls need the mod on the server too; other players need the same media file locally
  (the server only synchronises names, hashes and small previews, never video bytes).

## Client vs server

- Loading screens are entirely client-side.
- Video walls are server-authoritative: building, editing and syncing all go through the server.
- Media files are never uploaded by default. See `mediaDistribution` in the admin manual — it is
  planned and disabled by default, and P2 does not transfer video bytes.

## Documentation

- [Compatibility and known limits](docs/COMPATIBILITY.md)
- [Server admin manual](docs/admin/server-config.md)
- [Profiling guide](docs/admin/profiling.md)
- [Multi-version maintenance](docs/MULTIVERSION.md)
- [Release checklist](docs/RELEASE.md)
- [P2 roadmap](docs/P2-ROADMAP.md)
- [CurseForge page text](docs/CURSEFORGE.md)

## License and credits

LGPL-3.0. No media files are bundled; FFmpeg and yt-dlp keep their own licenses. Settings UI is
built on Modern UI and Naruto UI.
