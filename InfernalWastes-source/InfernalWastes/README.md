# The Infernal Wastes (Paper 1.21.11)

A hell dimension plugin built from the "Infernal Wastes" design doc.

## Build
Requires Java 21 and Maven.

    mvn clean package

The jar is `target/InfernalWastes-1.0.0.jar` -> drop it in `plugins/`.
On first start the plugin creates the world `infernal_wastes` and builds the arrival platform + Throne of the Damned
(takes a few seconds). Do not delete `plugins/InfernalWastes/data.yml` unless you also reset the world.

## Getting started (admin)
    /infernal give <player> hellbound_lantern
    /infernal give <player> infernal_heart
    /infernal tp                      teleport to the arrival platform
    /infernal rebuild                 rebuild throne room + arrival (resets altars, fresh Crown in the chamber)
    /infernal crown restore           put a fresh Crown into the sealed chamber chest
    /infernal embrace <seconds>       set your Hell's Embrace timer (testing)
Permission: `infernalwastes.admin` (op by default).

## What's implemented
- **Hellbound Lantern** - right-click: fire ring (3 s) -> ground cracks -> teleport into a long fall down a fire/lava tunnel -> landing with title. Costs one Infernal Heart, 120 s cooldown. Inside the dimension it returns you home, only at exit locations (arrival platform + exit shrines). Upgradeable with a Heart of Damnation (shapeless craft: faster gate, 60 s cooldown).
- **First descent cinematic** - throne floating over lava, silhouette on it, "Another soul has fallen." Once per player; shown only to that player.
- **Dimension** - custom NETHER-type world with its own generator: Burning Fields, Ashen Kingdom, Blood Pits (lava arenas with bridges + chest), Throne plateau. Water evaporates, compasses spin, lava is fast (nether-type world), beds blocked, spawn points blocked.
- **Infernal Curse** - no Elytra, Nether/End portals blocked, Burning Atmosphere, Infernal Heat (random fire-resistance suppression), Ash Blindness (Ashen Kingdom), death drops an Infernal Fragment.
- **Hell's Embrace** - 0-5 min 1 HP/30 s; 5-10 min 1 HP/20 s; 10-15 min + random fire eruptions; 15+ min 2 HP/20 s.
- **Exclusive items** - Infernal Core (mob drops), Ashen Shard (mined from Ashen Kingdom ore), Heart of Damnation (Blood Pit chests), Cinder Fragment (magma blocks), plus recipes: Cinder Charm (offhand), Hellforged Chestplate, Infernal Blade.
- **Crown of the Damned** - one exists, sealed behind the throne (four altars must each be fed one of the four exclusive items). Worn: free elytra, portals, immune to atmosphere/blindness/heat/environmental fire. Infernal Authority: **sneak + right-click while wearing it**, 45 s cooldown. True Ruler: hidden wall passages open near the wearer, special chests glow through walls for the wearer, only the wearer can use the Original Gate in the throne room.
- **First Prisoner** - lore books in ruins, outposts, pits and the hidden alcoves.
- Infernal Hearts also appear (low chance) in nether fortress / bastion / ruined portal chests.

## Interpretation notes
- Right-clicking a helmet equips it in vanilla, so the Crown ability triggers on sneak + right-click while it is *worn* (matches "abilities only function while worn").
- The "Infernal Fragment" use isn't specified in the doc: right-click gives Absorption II + Regeneration. Change in `InfernalListener#onInteract`.
- The descent tunnel is particles, not built blocks.
- Hell's Embrace timer is in memory: it restarts when a player re-enters / rejoins inside the dimension.
- The crown item is made invulnerable and never despawns, but can still be lost to the void; use `/infernal crown restore`.
