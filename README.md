# Vitrux Client

A Fabric client for Minecraft **26.3**, based on [Meteor Client](https://github.com/MeteorDevelopment/meteor-client) and specialized in **X-ray**: it predicts ores from the world seed instead of reading the blocks the server sends.

Vitrux is a standalone fork, not a Meteor addon. You do not need Meteor Client, and running both together is not supported. It keeps the upstream module set and adds **Seed XRay**, **Base Finder**, the modules `auto-farm`, `auto-trader`, `chest-tracker`, `new-chunks` and `mace-assist`, privacy changes and its own branding.

**[Download the latest release](https://github.com/mrdragon1-code/vitrux-client/releases/latest)**

[![Join the Discord server](https://img.shields.io/badge/Discord-Join%20the%20server-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/VZaTYw5uN6)

## Install

1. Create a Fabric profile for Minecraft 26.3 (Fabric Loader 0.19.5 or newer, Java 25).
2. Put the Vitrux jar from the release into the `mods` folder. It is the only file needed; [Fabric API](https://modrinth.com/mod/fabric-api) is not required, and having it there as well is fine.
3. In game, press **Right Shift** to open the GUI. The **Seed XRay** and **Base Finder** tabs are in the top bar, and the Discord icon at its end opens the server. Among the module windows, **XRay** holds everything that finds ores, blocks and bases: `seed-xray`, `xray`, `base-finder`, `stash-finder`, `block-esp`, `storage-esp`, `tunnel-esp` and `structure-xray`, which draws the walls, stairs, doors and containers of what is built underground.

**Updating from Vexora** (the old name of this client): delete the Vexora jar from `mods` first. Your settings are copied on the first start; keys you had rebound for the GUI and the commands go back to Right Shift and the period key.

## Included mods

The jar brings these with it, so there is nothing else to install for them. If a newer copy of one is already in `mods`, Fabric Loader uses that one.

| Mod | What it does |
| --- | --- |
| [Sodium](https://modrinth.com/mod/sodium) | much faster world rendering and fewer stutters (PolyForm Shield License, see [CREDITS.md](CREDITS.md)). If you add [Iris](https://modrinth.com/mod/iris) for shaders, use 1.12.3 or newer |
| [Lithium](https://modrinth.com/mod/lithium) | faster game logic, mostly on the server side, also in singleplayer |
| [BadOptimizations](https://modrinth.com/mod/badoptimizations) | skips client work that changes nothing, such as redundant light map updates |
| [ImmediatelyFast](https://modrinth.com/mod/immediatelyfast) | faster drawing of the HUD, text, entities and other things drawn one by one |
| [More Culling](https://modrinth.com/mod/moreculling) | leaves out faces that cannot be seen, such as inside leaves (brings [Cloth Config](https://modrinth.com/mod/cloth-config) along) |
| [FerriteCore](https://modrinth.com/mod/ferrite-core) | lower memory use |
| [spark](https://modrinth.com/mod/spark) | profiler, to see where time goes (`/spark`) |
| [ViaFabricPlus](https://modrinth.com/mod/viafabricplus) | joins servers of other Java versions, such as 1.21.11 (see below) |

## Servers of other versions

Vitrux runs on Minecraft 26.3, and the bundled ViaFabricPlus lets it join servers of older and newer Java versions. In the multiplayer screen, pick the version with the ViaFabricPlus button at the top right, or set one per server in the Add or Edit Server screen. Bedrock servers are not included.

Seed XRay works on 1.21.11 servers too: ores there are placed as in 26.3. On a local 1.21.11 server its predictions matched the real ores at least as well as on 26.3 (diamond, gold, iron, redstone and lapis above 96%, coal and copper lower, as on 26.3). Other versions were not tried.

## Styles

Vitrux comes with seven looks, each with its own artwork, shapes and motion:

| Style | Idea | In the GUI |
|---|---|---|
| **Sakura** (default) | blossom viewing, soft and cute | round windows with little ears, bows, flower switches, hearts, falling petals |
| **Ink Gold** | a master's study, mended with gold | nearly square, gold hairlines and corner flourishes, EB Garamond titles, gold dust |
| **Night Teal** | a night aquarium | pills with a lit edge, waves, Comfortaa titles, rising bubbles |
| **Slate Red** | a tidy workshop | cut corners, a red tab, notched sliders, JetBrains Mono titles, quick motion |
| **Matcha Neko** | a cat café | ears, paw prints as switches, falling leaves |
| **Galaxy** | a night of stargazing | planets for switches, stars as ticks, twinkling sky |
| **Snowfall** | a winter night | icicles under the windows, snowflakes, northern lights in the menus, calm motion |

A style paints the game's menus (artwork, buttons, sliders, checkboxes and tabs) and the Vitrux GUI. Pick it with the **Theme** button at the bottom of Minecraft's **Options** screen or with the `style` setting in the Config tab. Colors you changed yourself are kept, texts use Nunito and only titles change face, a font you picked replaces both, and the *Vitrux Mono* theme stays black and white. The **Vitrux GUI** button next to it opens the GUI, with or without a world. On the title screen the Discord icon beside the small buttons opens the Vitrux server. Switch off `vitrux-main-menu` to get the vanilla menus back.

## Discord presence

The module **discord-presence** (Misc, off by default) shows *Vitrux Client* with its icon as your activity on Discord. Switch it on while the Discord app is running; there is nothing to set up. Discord loads the picture from this repository.

To show it under another name, create an application in the [Discord developer portal](https://discord.com/developers/applications) and put its *Application ID* into the setting `application-id`. The setting `image-key` takes the https address of a picture, such as the others in [`tools/discord/`](tools/discord), or the name of an art asset uploaded to your application. Switch the module off and on after changing them.

By default the activity shows the Minecraft version and "In game" or the menu you are in: no player name, server or world. Discord's own game detection may list Minecraft next to it, which you can turn off in Discord's activity settings. The module only sets your activity; it does not change Discord's in-game overlay.

## Seed XRay

Servers with anti-xray (Paper engine modes, Orebfuscator) never send hidden ores to the client, so a normal X-ray cannot show them. Seed XRay does not read those blocks at all. It replays the game's own ore generation for every loaded chunk from the **world seed** and marks the result, in the Overworld and in the Nether.

It needs the world seed of the server (setting `seed`, remembered per server). In singleplayer the real seed is read automatically. On servers the client also tries to find it: seeds you already know, the answer to `/seed`, and a search of every 32-bit seed against the seed hash the server sends. A random 64-bit seed cannot be found this way.

On a server of your own you do not need to be an operator: type `seed` (without the slash) in the server console and paste the answer into the seed box. The whole console line works too.

The **Seed XRay tab** gathers everything in one page:

- on/off switch and the state of the seed;
- the seed box with *Set*, *Detect automatically* and *Forget seed*;
- a *Quick choice* drop-down with ready-made sets (All, Rare, Valuable, Metals, Nether, Ancient debris, Gold, Diamond);
- a radius slider (1 to 16 chunks);
- every material with its colour, live count and checkbox;
- the nearest predicted ores with coordinates.

The **Seed XRay HUD element** shows the seed check, simulation progress, marks per material and the nearest mark. An optional **proximity alert** tells you once in chat when a hidden diamond, emerald or ancient debris is close.

Commands:

| Command | What it does |
| --- | --- |
| `.seed`, `.seed <value>`, `.seed detect`, `.seed clear` | Show, set, detect or forget the seed |
| `.ores`, `.ores <material>` | List the nearest predicted ores |
| `.ores filter <set or materials>` | Choose what to show, e.g. `.ores filter debris gold` |
| `.discord` | Open the Vitrux Discord server |

### Accuracy and limits

In one singleplayer test world the prediction found 98.1% of the real ores in the Overworld (99.0% of the predicted ones existed) and 99.1% in the Nether (99.9%). Other worlds and servers can differ.

- Feature order, decoration seeding, placement modifiers, math and vein rules come from the game's own classes; only the world access is replaced (`OreSimulator`).
- It uses the terrain the client already has and the vanilla worldgen registries. A server that changes worldgen with a datapack is not reproduced.
- Large noise-based copper and iron veins are reproduced by running the game's Overworld terrain pass (`VeinTerrain`, setting `simulate-veins`). Structures are not part of that pass.
- Vein overlaps across chunk borders depend on the order the server generated the chunks. This cannot be resolved from the client.
- **Seed check:** if the seed hash sent by the server equals the hash of your seed, the module shows `seed verified`. Otherwise it compares the ores next to air with the prediction and shows `seed ok`, `seed?` or `seed wrong` (a heuristic).
- A large radius needs more CPU and memory; the block checks are spread over the ticks.

## Hidden containers

Some anti-xray setups (Paper's engine modes, for one) replace the block of a buried chest or barrel but still list its position in the chunk data, which the game normally drops. With **hidden-containers** on (the default), `xray` draws a box on each of those positions. A box goes away when its chunk unloads, when the block is mined or revealed, and when you change world or dimension. The settings are in the *Hidden Containers* group of `xray`: on or off, colour and fill opacity.

It only works where the server still sends those entries. A server or plugin that leaves them out (Orebfuscator and similar plugins may) gives it nothing to show, and a container whose block is sent as it is has no box: `storage-esp` shows those.

## Base Finder

Looks through the chunks around you for the blocks a player base is made of, and warns you in red when it finds a possible one. It has its own tab; the module is `base-finder` in *XRay*.

- A place is reported when it has **2 of 3** (default) or **all 3** of: storage (chests, trapped and copper chests, barrels, shulker boxes), furnaces (blast furnaces and smokers too) and beds. Enchanting tables and bookshelves raise its score. Each kind can be switched off.
- A **radius** slider from 1 to 32 chunks.
- For each place: the exact spot (a block in its densest part), whether it is *underground*, *on the surface* or *in the sky*, what is there, *Goto* (with Baritone it walks there, without it copies the coordinates) and *Ignore*. *Ignore my position* is for your own base.
- **Hide villages** and **Hide other generated structures** (abandoned camps, trial chambers, ancient cities, igloos, spawner rooms). A place with a shulker box or an enchanting table is never hidden. Dungeons, mineshafts, strongholds, shipwrecks and the like only hold storage, so they do not qualify when two or three groups are asked.
- A red banner and a chat line once for every new place; boxes, lines and distances in the world.
- What it found is remembered on your computer, per world or server and dimension, in `vitrux-client/bases/`.

It only sees the chunks the server sends, so no farther than the view distance, and a server that hides containers or sends fake blocks does the same to Base Finder. Structures are recognised by a few blocks near them: a base next to a village bell, without shulker box or enchanting table, is left out until you switch *Hide villages* off.

## Privacy

- No requests to upstream servers: the online-player ping, the cape lists and the addon commit checks are removed.
- `discord-presence` is not switched on at first start. When on, it talks to the Discord app on your computer, and Discord shows your activity to others according to your Discord settings; it fetches the default picture from this repository.
- `server-spoof` is switched on at first start: client brand `vanilla`, and the `fabric` / `minecraft:register` channels are not sent.

## Build from source

Requires JDK 25.

```
./gradlew build            # jar in build/libs/
./gradlew verifyOreSim     # headless check of the simulator on a synthetic world
./gradlew verifyMixins     # applies every mixin without starting the game
```

For an in-game check, create the file `vitrux-client/run-selftest` in the game folder (write `exit` in it to close the game when done) and start a singleplayer world. The result is written to `vitrux-client/selftest.txt`.

## Use it responsibly

Many servers forbid X-ray and modified clients. Check the rules of the server you play on.

## License

GPL-3.0, see `LICENSE`. Vitrux Client is a modified version of Meteor Client by MineGame159, squidoodly, seasnail and the Meteor Development team, changed from December 2026 onwards. Source headers keep the original copyright notices. Bundled libraries, fonts and images are listed in [CREDITS.md](CREDITS.md).

Vitrux Client is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft.
