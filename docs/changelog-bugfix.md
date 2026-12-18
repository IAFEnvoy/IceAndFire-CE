# Ice and Fire Community Edition 2.2.3 — Minecraft 26.1.2

Changes since 2.2.2 (November 24, 2026). Loader: NeoForge.

## Dragon riding

- Forward and backward flight now follows the rider's viewing angle by default. Servers can disable happyGhastControl to restore horizontal movement.
- Hold F7 and scroll to zoom the riding camera. The action bar hint appears only while the key is held.
- You can now hold W and Space together to take off.
- Holding X to descend now checks the full area under the dragon so it can switch back to walking on uneven ground.
- Walking dragons no longer start or continue roaring while ridden.
- Dragon bodies turn more smoothly. Tail segments follow the turn gradually, with the direction corrected.
- Corrected the size of the shadow beneath dragons.

## Multiplayer

- Dragon screens retain the last known owner's name when the owner is offline, far away or in another dimension. The name is saved with the dragon and refreshed when the owner returns.
- Enable `allowOtherPlayerInteractions` to let other players feed and care for owned dragons. It defaults to off. Binding and control remain exclusive to the owner.

## Dragonseeker

- Reworked detection to match Dragonseeker 1.2.1. The three craftable tiers now give sound cues instead of chat messages. Distance to the nearest eligible loaded dragon affects the chance and volume of a successful ping.
- Basic, Epic and Legendary seekers have 128, 256 and 512 durability respectively. Each use costs one point, even on a miss. The Godly seeker retains coordinate readouts and never wears out.
- Each tier has separate settings for range, ping chance, volume, pitch and whether to detect tamed dragons or corpses.
- Craft a Legendary Dragonseeker with a dragon skull above two matching fire, ice or lightning dragonsteel ingots.
- Updated tooltips and translations for the new controls and seeker settings.

## Other fixes

- Dragons now break only blocks obstructing their movement ([#305](https://github.com/IAFEnvoy/IceAndFire-CE/issues/305)).
- Added missing translations for Soft Block Griefing.
- Lightning dragonsteel armor can now be repaired with lightning dragonsteel ingots.
- Added species-specific spawn egg sprites.
- Fixed death worm variant drops while preserving custom loot table overrides.
- Enabled Ice and Fire banner patterns in the loom.
- Fixed rendering and loot selection for dragons with legacy or invalid color variants ([#309](https://github.com/IAFEnvoy/IceAndFire-CE/issues/309)).
