# Penchancement

An addon for [Penchant](https://github.com/WoXayZ/PenchantNeoforged) (WoXayZ's NeoForge port, "Penchant Reforged") on NeoForge 1.21.1. It adds new enchantments that live in Penchant's system: you unlock them at Penchant's enchanting table, and they level up as you use them. Every use of an ability counts towards the next level, alongside the wear Penchant already counts.

The enchantments behave as closely as they can to [Enchancement](https://modrinth.com/mod/enchancement)'s, by MoriyaShiine, going by what Enchancement's enchantments are described to do. Nothing of Enchancement's is used here: the code, numbers, textures and texts are this mod's own.

## Enchantments

### Movement

| Enchantment | Armour | Levels | What it does |
|---|---|---|---|
| Strafe | Chestplate | I–III | Tap the chestplate key (Left Shift, the sneak key) while walking, and you're launched the way you walk. Only a tap counts: holding it to sneak or bridge does nothing. Higher levels go further and recharge faster. |
| Adrenaline | Chestplate | I–II | The more health you're missing, the faster you move and the less damage you take: up to 50% faster (75% at level II) and up to 25% less damage per level. |
| Wardenspine | Chestplate | I–II | Whoever strikes you in melee takes 1.5 damage per level and is blinded for 2 seconds per level. A blow from behind does 30% less per level. |
| Amphibious | Chestplate | I–III | Underwater you mine as fast as on land and swim faster. You also hold your breath longer and stop burning sooner. A Riptide trident keeps working for 2 seconds, plus 1 per level, after you leave water or rain. |
| Dash | Leggings | I–III | In the air, the leggings key launches you where you look, once until you land. |
| Slide | Leggings | I–III | Hold the leggings key while running to slide along the ground, much faster than sprinting. In the air the key slams you down: no fall damage, and everything near is knocked back. |
| Gale | Leggings | I–III | Jump again in the air, once per level. Hold jump while falling to glide; you take no fall damage while gliding. |
| Bouncy | Boots | I–III | No fall damage, and a hard landing bounces you back up unless you sneak. Crouch to charge a high jump, then jump. |
| Buoy | Boots | I–II | Walk on water and lava; sneak to go under. Under water you sink instead of floating, and walk along the bottom; hold jump to rise fast. Leaving water gives a burst of speed. |
| E-Speed | Boots | I–II | Sprinting fills the E-Meter (a bar under the crosshair) in 3 seconds, and the fuller it is, the faster you run: up to 40% faster at level I and 60% at level II. When it's full, hold jump in the air to float while it drains. |
| Sticky | Boots | I–II | Slide slowly down walls and jump off them, twice per level before you land. Walking leaves a honey trail that slows every creature that steps in it. |

### Helmets, weapons and tools

![E-Speed's meter, full, under the crosshair](docs/e_meter.png)


| Enchantment | Item | Levels | What it does |
|---|---|---|---|
| Perception | Helmet | I–II | Night vision, and creatures within 16 blocks (32 at level II) glow, so you see them through walls. |
| Veil | Helmet | I–II | Monsters notice you from 60% (level II: 35%) of the usual distance. Other players can't see your name tag through walls. |
| Assimilation | Helmet | I–II | When you're hungry and haven't been hurt for 6 seconds (level II: 3), you eat on your own. It takes food from the off hand first, then the hotbar, and picks food that fills you without waste. It never eats food with harmful effects, such as rotten flesh. Eating by hand is faster too: 60% of the usual time (level II: 40%). |
| Berserk | Sword | I–III | The more health you're missing, the harder you hit: up to 2 extra damage per level. |
| Frostbite | Sword | I–II | Hits freeze the target as powder snow does. A frozen kill is left standing as an ice statue (its drops fall as usual). You can push the statue about. Any blow shatters it, or it shatters on its own after 30 seconds, and the shards freeze everything within 3 blocks. |
| Beheading | Axe | I–III | A blow to the head does 20% more damage per level. A 4% chance per level that a kill drops its head (zombie, skeleton, wither skeleton, creeper, piglin). For a player, the chance is five times that. |
| Lumberjack | Axe | I–II | Chopping a log fells the whole trunk, up to 32 logs per level, unless you sneak. A shield it knocks aside stays down 2 seconds longer per level. |
| Burrowing | Pickaxe, shovel | I | Mines three by three in the plane of the face you hit, unless you sneak. Only blocks the tool can mine and that aren't much harder than the one you hit. As a weapon, a quarter of the target's armour points are added to the blow. |
| Extracting | Pickaxe | I–III | Mining an ore extracts its whole vein, up to 8 blocks per level, unless you sneak. The vein's ore and experience come out where you mined, and each ore turns to the rock it sat in: stone, deepslate or netherrack. |
| Molten | Sword, axe, pickaxe, shovel, hoe | I–II | Enchancement's Fire Aspect. It sets what it hits alight for 2 seconds per level, smelts what it mines (iron ore drops iron, sand drops glass), and lights fires like flint and steel when you sneak and use it on a block. |
| Apex | Hoe | I–II | +1 damage and +0.5 reach per level. A hit from 2.5 blocks away or more is always critical. |

### Bows and crossbows

| Enchantment | Item | Levels | What it does |
|---|---|---|---|
| Chaos | Bow | I–II | Each arrow carries a random harmful effect for 5 seconds per level. If you sneak as you shoot, it's a helpful one instead. |
| Delay | Bow | I–II | Arrows stop where they're shot and hang there for up to 3 seconds, hitting up to 50% harder per level the longer they wait. Punch the air to send them off early; sneak as they go to send them where you look. |
| Phasing | Bow | I–II | Arrows fly straight, without gravity, through blocks and past shields, for 5 seconds. |
| Brimstone | Crossbow | I–II | Shoots a laser instead of a bolt. It goes through every creature in its way, past armour: 5 damage plus 2 per level, doubling over 64 blocks. Each shot costs you 1 health plus 1 per level, but never your last. |
| Scatter | Crossbow | I–II | Also loads amethyst shards. A shard bursts into a spray of 7 (9 at level II) that hit for 2.5 each. |
| Torch | Crossbow | I–II | Loads torches only, and charges much faster. A torch sets what it hits alight for 3 seconds per level. If you sneak as you shoot, it's placed where it lands. |

### Tridents, maces, shovels and fishing rods

| Enchantment | Item | Levels | What it does |
|---|---|---|---|
| Leech | Trident | I–II | Melee hits heal you 20% of their damage per level. A thrown trident sticks in what it hits for 3 seconds, draining 1.5 health (2 at level II) twice a second and giving it to you. |
| Warp | Trident | I | A thrown trident that hits a block takes you where it landed. |
| Meteor | Mace | I–II | A smash attack sets its target and everything within 3 blocks alight for 3 seconds per level and slams them down. Hold use for a second to launch straight up, burning and hurting what stands around you; come down for a smash. |
| Thunderstruck | Mace | I–II | A hit arcs to up to 2 creatures near the target (3 at level II) for 3 damage (4). Hold use for a second to launch forward and hang in the air for a few seconds; punch while hanging to dash down where you look, for a smash. |
| Scooping | Shovel | I–III | +1 damage per level and counts as Looting of its level. Use the shovel on a creature standing on soft ground (dirt, sand, gravel, snow…) to bury it up to its middle for 3 seconds per level: it can't move, and its fall or suffocation doesn't hurt it. |
| Disarm | Fishing rod | I–II | Reeling in a hooked creature pulls the item out of its hand and flings it to you. A hooked player keeps the item, but can't use it for 5 seconds per level. |
| Grapple | Fishing rod | I–II | The bobber latches onto the block it hits; reeling in pulls you to it, and you take no fall damage after. A hooked creature is reeled in harder. |

Extra blocks broken by Lumberjack and Burrowing are broken as if the player broke each one: they give drops and experience, wear the tool, and let other mods have their say.

An item takes only one of this mod's enchantments: they are all in one exclusive set, `#penchancement:unique`, and so will be the ones still to come. They combine freely with vanilla enchantments, except the ones they replace.

## Where to find them

Penchant unlocks an enchantment at its table once you have its book, so where the books turn up matters. Each enchantment has its own places, where its book is much likelier than in other loot. These are added to the chests' loot through Penchant's loot modifications (`data/penchancement/penchant/loot_modification`) and can be changed or removed by a datapack. The books are level I; Penchant raises the level as you use them.

| Where | Books | Chance per chest |
|---|---|---|
| Ancient city | Perception, Veil, Wardenspine | 27% |
| Ancient city ice box, igloo | Frostbite | 25% |
| Abandoned mineshaft | Extracting, Burrowing, Torch | 23% |
| Dungeon | Chaos, Delay | 17% |
| Stronghold library | Phasing, Delay, Perception | 33% |
| Trial chambers vault | Strafe, Dash, Gale, Slide, Bouncy, E-Speed | 33% |
| Trial chambers ominous vault | Meteor, Thunderstruck | 25% |
| Nether fortress | Molten, Brimstone | 20% |
| Ruined portal | Molten | 7% |
| Bastion (other chests and bridge) | Berserk, Adrenaline | 17% |
| Bastion treasure | Berserk, Adrenaline | 33% |
| Woodland mansion | Beheading, Lumberjack | 25% |
| Pillager outpost | Scatter, Torch | 25% |
| Jungle temple | Apex, Sticky | 33% |
| Desert pyramid | Scooping | 11% |
| Shipwreck treasure | Amphibious, Buoy | 14% |
| Shipwreck supplies | Assimilation, Grapple | 17% |
| Small ocean ruin | Amphibious, Buoy | 20% |
| Big ocean ruin | Leech, Amphibious | 20% |
| Buried treasure | Leech, Buoy | 33% |
| End city | Warp, Phasing | 25% |
| Fishing treasure | Disarm, Grapple | 20% |
| Village houses | Assimilation | 8% |

Elsewhere they still turn up as Penchant has them: in random loot, and the uncommon ones in librarians' trades.

## Vanilla enchantments replaced

Some of these enchantments do what a vanilla one does, and more. The vanilla ones are put in Penchant's `#penchant:disabled` tag, so they stay off the enchanting table, out of loot and trades, and can't be put on items any more. Items enchanted with them earlier keep them.

| Vanilla | Replaced by |
|---|---|
| Aqua Affinity, Respiration, Depth Strider | Amphibious |
| Feather Falling | Bouncy |
| Frost Walker | Buoy |
| Thorns | Wardenspine |
| Fire Aspect | Molten |

To keep one of them, override `data/penchant/tags/enchantment/disabled.json` in a datapack.

There are two keys, both rebindable under Controls → Penchancement:
- **Chestplate ability** (Strafe), Left Shift by default: a tap, so it doesn't get in the way of sneaking.
- **Leggings ability** (Dash, Slide), Left Ctrl by default.

The Leggings ability default is the sprint key on purpose: with Slide, holding it while running slides instead of sprinting.

## With Penchant

- In Penchant's table, each enchantment needs about a dozen books (the rare ones need 18) and costs 4 experience levels (the rare ones cost 6).
- Movement enchantments level up by use: each level takes about 20–40 uses of the ability, scaled by the item's durability as Penchant scales its own enchantments. Uses held over time, such as gliding, sliding, wall sliding or walking on water, count once every half second.
- Weapons and tools level up as they wear, the same way Penchant levels its own enchantments.
- Helmet enchantments level up in their own ways. Assimilation counts once per meal. Perception and Veil count once every half minute that a monster is within 16 blocks.
- The enchantments are tagged `#penchant:uncommon`; Gale, Frostbite, Burrowing, Extracting, Wardenspine, Phasing, Brimstone, Warp, Meteor and Thunderstruck are `#penchant:rare`. They can appear as enchanted books in loot and in trades.

## Requirements

- NeoForge 1.21.1.
- Penchant Reforged (WoXayZ's NeoForge port of Penchant) for 1.21.1, and its dependency Patchouli.

## Building

Penchant's NeoForge port isn't on any public maven, so the mod compiles against `src/stubs`, which holds only the signature of the one Penchant method it calls. The stubs are not in the jar, so `./gradlew build` works without Penchant.

To run the game in development, put the port's jar at `libs/penchant.jar` (the folder is git-ignored). Then `./gradlew runShots` starts a client that tries every enchantment in a flat survival world. It presses the keys a player would, measures how far the player went, whether they fell or got hurt, and whether Penchant counted the use, and prints `[check] PASS` / `[check] FAIL` lines. Weapons are tried on an iron golem, heads on 60 zombies, and the tools on a wall, an ore vein and a tree.

## License

MIT.
