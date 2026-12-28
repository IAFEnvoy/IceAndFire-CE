# Ice and Fire Community Edition 2.2.4 — Minecraft 26.1.2

Changes since 2.2.3 for NeoForge.

## Bug fixes

- Fixed a crash when Stymphalian birds chose flight targets while flock membership changed in the same tick (#314).
- Loading dragon colors no longer produces Variant type warnings. Both current color names and legacy numeric IDs are supported (#311).

## Rendering performance

- Dragon skulls now reuse their models across frames, reducing rendering work when several skulls are on display (#312).
- Sea serpents now reuse animation poses during swimming, jumping, biting and roaring. Dragons also reuse their base pose.
- Dragons and sea serpents now load their models on first use after a resource reload to avoid reusing data from the previous resource pack.
