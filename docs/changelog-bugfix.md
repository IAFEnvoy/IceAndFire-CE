# Ice and Fire Community Edition 2.2.4 — Minecraft 1.21.1

Changes since 2.2.3 for NeoForge.

## Bug fixes

- Fixed a crash when Stymphalian birds chose flight targets while flock membership changed in the same tick (#314).
- Fixed a server-side leak after killing a dragon or fully harvesting its corpse. Removed dragon parts no longer stay in the world registry or slow down entity queries (#313).

## Rendering performance

- Dragon skulls now reuse their models across frames, reducing rendering work when several skulls are on display (#312).
- Sea serpents now reuse animation poses during swimming, jumping, biting and roaring. Dragons also reuse their base pose.
