# 1.1.0
- World walls now play continuously in their dimension. Removed the sleep distance, simultaneous decode cap, out-of-view decode pause and audible wall cap; every wall within the audio distance can be heard.
- Walls out of view keep decoding and fetching frames, but skip texture upload and drawing, so they stay current without paying the render cost.
- Wall audio now starts at the correct distance-based gain instead of briefly using the global volume.
- Removed wall glow entirely: the per-wall toggle, the global setting and the block-light injection are gone. Old worlds still load, and the retired config keys are cleaned up automatically.
- Right-clicking a wall with an empty hand now opens the regular settings screen directly on the World Walls page; the separate wall editor was removed.
- Split wall data into identity, shape, settings and codec components. Save data stays compatible.
- Bumped the network protocol to 2. Servers and clients must be updated together.
- Unified log output, registered external FFmpeg/ffprobe/yt-dlp processes for cleanup on shutdown, and added a timeout to FFprobe.
- Settings are clamped to safe ranges, and `/narutoloading reload` now reloads the server config.
- Clients report their network capabilities when joining, laying the groundwork for paged wall sync and media availability.
- Added unit tests for wall geometry/identity, media naming, config parsing and capability messaging.
- Added wall ownership and server-side governance: walls remember their builder, and `wallPolicy` (`open`/`owner`/`permission`) decides who may edit, remove or clean them. Optional per-player wall count/area quotas, a creation cooldown, and `allowPublicEdit`/`allowPublicClean` for open servers are available in `narutoloading-server.properties`.
- Walls created by players now store `Owner`, `CreatedAt` and `UpdatedBy` in their NBT. Legacy unowned walls are admin-only until an admin runs `/narutoloading wall claim <pos>`.
- Server denies unauthorized wall requests with a readable message, and writes create/update/remove/clean/claim operations to an `[AUDIT]` log line.
- The wall screen shows the owner and greys out controls the player may not use; the server still re-validates every request.
- Added an admin wall screen (`/narutoloading admin`) with a searchable, sortable wall list, wall details (owner, timestamps, area), and teleport / claim / change media / clean / remove actions.
- Added optional video lighting: the nearest playing walls become real light sources in the client block light engine, so their brightness propagates like a torch and reaches glass, dark corners, entities, particles and shader lightmaps. With Lighto 1.2.0+ the same emitters also carry color, which propagates through Lighto's color field. Intensity, update rate, emitter spacing and smoothing are configurable on the World Walls page.
- Bumped the network protocol to 4 for the admin screen and claim/teleport packets. Servers and clients must be updated together.

# 1.0.1
- Fixed wall glow being disabled whenever another mod also touched block lighting. The glow is now injected into the block light engine instead of overriding `BlockState#getLightEmission`, so the switch is always available and no longer greys itself out.
- Fixed custom shader draws leaking the color and depth write masks. A leaked `glDepthMask(false)` disabled depth writes for the rest of the frame, which made the world render back to front and left a flat fog colour behind GUIs.
- Fixed wall framebuffer setup binding framebuffer 0 instead of restoring the framebuffer that was bound before.

# 1.0.0
- Initial release.
