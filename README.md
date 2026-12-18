# SMP-Core

An all-in-one SMP management plugin for **Paper 1.21.11**, inspired by the paid
"SMP Core" plugin (see [this showcase](https://www.youtube.com/watch?v=QO-FvA1c3C0)).
Everything is controlled in-game from a 4-page GUI - no config editing required.

## Build

```bash
mvn -B package
# -> target/SMP-Core-1.0.0.jar
```

Requires JDK 21. The GitHub Actions workflow (`.github/workflows/build.yml`)
builds the jar automatically on every push and uploads it as the
`SMP-Core-jar` artifact.

## Install

Drop `SMP-Core-1.0.0.jar` into `plugins/` and restart. Requires Paper 1.21.11+.

## Commands

| Command | Description |
|---|---|
| `/settings` | Open the settings GUI (4 pages) |
| `/banitem` | Ban the item in your hand |
| `/itemlimit <amount\|clear>` | Limit how many of the held item a player may carry |
| `/ritual` | Start a ritual with the held item |
| `/altar <create\|spawn\|delete\|list> [name]` | Manage altars (`create` while holding the reward) |
| `/sckit <save\|join\|list\|delete> [name]` | First-join kits (`save` snapshots your inventory, `join none` disables) |
| `/invsee <player>` | View a player's inventory |
| `/enderchest <player>` | View a player's ender chest |
| `/sbroadcast <message>` | Broadcast a message |
| `/setcustomspawn` | Set the join spawn |
| `/setrespawnspawn` | Set the respawn point |
| `/start` | Shrink the border, start the grace period, launch & glide |
| `/vanish` | Toggle vanish |

Permission: `smpcore.admin` (default: op) for everything.

## Features (GUI pages)

**Page 1 - combat & bans:** PvP, naked protection, AFK protection, infinite
restock, one player sleep, locator bar, death ban (spectate/ban), dimension
ban (nether/end), mace settings (one-time craft / ban / no durability loss),
TNT minecart ban, bed bombing ban, crystal PvP ban, netherite ban, villager
kill ban, enchant ban & level limits with per-item bypass list, potion &
tipped-arrow bans (tier 1 / tier 2), banned item list, anti-drain,
breach & attribute swap bans, anti-xray (Paper engine modes), combat rules
(tag time, punishment, display, min damage, riptide/elytra bans), health
indicator, seed-cracker protection, hide durability, anti mini-map.

**Page 2 - numbers:** cooldowns (spear, mace, shield, ender pearl, wind
charge, riptide, enchanted golden apple), damage limiters (spear, mace,
minecart, TNT, crystal, arrow, fall), item stack limits, global damage
modification.

**Page 3 - toys:** rituals (radius / duration / color / bound item - crafting
the item starts a particle ceremony that drops it after the timer), glowing
items, immortal dead drops, kill sound, golden head (absorption / regen /
speed / cooldown), vanish, stop-storing list, altars, happy ghast speed,
shield tweaks, clumps (XP orb merging), custom recipes, one-time crafts,
first join kits, warden heart, start settings, string duper & wall disables.

**Page 4:** info, command list, save & close.

All changes persist to `plugins/SMP-Core/data.yml` automatically (also saved
whenever you close a menu).

## Notes / honest limitations

- **Anti-xray** has no Bukkit API; the GUI writes `anticheat.anti-xray.*` into
  `config/paper-world-defaults.yml` and each world's `paper-world.yml`, then
  asks you to restart. Paper config comments may be stripped by the rewrite.
- **Locator bar** toggling uses the `waypoint_transmit_range` /
  `waypoint_receive_range` attributes (1.21.6+); on older servers the toggle
  is a no-op.
- **Hide client health indicator** can only hide *server-provided* indicators;
  third-party client mods cannot be disabled from the server. The built-in
  health bar (action bar showing the health of the player you look at) works
  fully server-side.
- **Shield "skip damage tick"** and **seed-cracker protection** are best
  effort: the former has no API, the latter blocks `/seed` for non-ops (full
  seed protection needs packet-level obfuscation).
- **Happy ghast speed** is a velocity nudge; vehicle physics vary by client.
- **Combat log kill** drops the quitting player's loot at their location and
  wipes their inventory (`kill` punishment), or just announces (`announce`).
- Pre-start safety (no damage / no hunger loss) only applies while
  *Start State* is off **and** the world border is below *Before Size*
  (default 100), matching the original plugin.
