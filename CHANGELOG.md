# 1.1.0
- A number of QoL changes and updates for better game experience... well I forget them qwq

# 1.0.1
- Fixed wall glow being disabled whenever another mod also touched block lighting. The glow is now injected into the block light engine instead of overriding `BlockState#getLightEmission`, so the switch is always available and no longer greys itself out.
- Fixed custom shader draws leaking the color and depth write masks. A leaked `glDepthMask(false)` disabled depth writes for the rest of the frame, which made the world render back to front and left a flat fog colour behind GUIs.
- Fixed wall framebuffer setup binding framebuffer 0 instead of restoring the framebuffer that was bound before.

# 1.0.0
- Initial release.
