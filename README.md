# Penchancement

An addon for [Penchant](https://github.com/WoXayZ/PenchantNeoforged) (WoXayZ's NeoForge port, "Penchant Reforged") on NeoForge 1.21.1. It adds new enchantments that live in Penchant's system: you unlock them at Penchant's enchanting table, and they level up as you use them. Every use of an ability counts towards the next level, alongside the wear Penchant already counts.

The mechanics are inspired by [Enchancement](https://modrinth.com/mod/enchancement) by MoriyaShiine. Nothing of Enchancement's is used here: the code, numbers, textures and texts are this mod's own.

## Enchantments (first batch: movement)

| Enchantment | Armour | Levels | What it does |
|---|---|---|---|
| Strafe | Chestplate | I–III | The chestplate key launches you the way you are walking, or backwards if you stand still. Higher levels go further and recharge faster. |
| Amphibious | Chestplate | I–III | Underwater you mine as fast as on land and swim faster. You also hold your breath longer and stop burning sooner. |
| Dash | Leggings | I–III | In the air, the leggings key launches you where you look, once until you land. |
| Slide | Leggings | I–III | Hold the leggings key while running to slide along the ground, much faster than sprinting. In the air the key slams you down: no fall damage, and everything near is thrown back and hurt. |
| Gale | Leggings | I–III | Jump again in the air, once per level. Hold jump while falling to glide; you take no fall damage while gliding. |
| Bouncy | Boots | I–III | No fall damage, and a hard landing bounces you back up unless you sneak. Crouch to charge a high jump, then jump. |
| Buoy | Boots | I–II | Walk on water; sneak to go under. Hold jump in water to rise fast, and get a burst of speed as you leave it. |
| Sticky | Boots | I–II | Slide slowly down walls and jump off them, twice per level before you land. |

An item takes only one of this mod's enchantments: they are all in one exclusive set, `#penchancement:unique`, and so will be the ones still to come. They combine freely with vanilla enchantments, except the ones they replace.

## Vanilla enchantments replaced

Some of these enchantments do what a vanilla one does, and more. The vanilla ones are put in Penchant's `#penchant:disabled` tag, so they stay off the enchanting table, out of loot and trades, and can't be put on items any more. Items enchanted with them earlier keep them.

| Vanilla | Replaced by |
|---|---|
| Aqua Affinity, Respiration, Depth Strider | Amphibious |
| Feather Falling | Bouncy |
| Frost Walker | Buoy |

To keep one of them, override `data/penchant/tags/enchantment/disabled.json` in a datapack.

There are two keys, both rebindable under Controls → Penchancement:
- **Chestplate ability** (Strafe), Left Alt by default.
- **Leggings ability** (Dash, Slide), Left Ctrl by default.

The Leggings ability default is the sprint key on purpose: with Slide, holding it while running slides instead of sprinting.

## With Penchant

- In Penchant's table, each enchantment needs about a dozen books (Gale needs 18) and costs 4 experience levels (Gale costs 6).
- Each level takes about 20–40 uses of the ability, scaled by the item's durability as Penchant scales its own enchantments. Uses held over time, such as gliding, sliding, wall sliding or walking on water, count once every half second.
- The enchantments are tagged `#penchant:uncommon` (Gale `#penchant:rare`). They can appear as enchanted books in loot and in trades.

## Requirements

- NeoForge 1.21.1.
- Penchant Reforged (WoXayZ's NeoForge port of Penchant) for 1.21.1, and its dependency Patchouli.

## Building

Penchant's NeoForge port isn't on any public maven, so the mod compiles against `src/stubs`, which holds only the signature of the one Penchant method it calls. The stubs are not in the jar, so `./gradlew build` works without Penchant.

To run the game in development, put the port's jar at `libs/penchant.jar` (the folder is git-ignored). Then `./gradlew runShots` starts a client that tries every enchantment in a flat survival world. It presses the keys a player would, measures how far the player went, whether they fell or got hurt, and whether Penchant counted the use, and prints `[check] PASS` / `[check] FAIL` lines.

## License

MIT.
