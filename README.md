# Jenny Mod / Fapcraft for NeoForge 26.1.2

> [!IMPORTANT]
> **Work in progress.** The NeoForge 26.1.2 port in [`neoforge/`](neoforge/) is not finished and
> not ready to play. So far the scene system, the companion systems, Jenny, Ellie, Bia, the slime girl
> and Bee are ported, roughly a third of the mod. Expect missing features, bugs and breaking changes, and do not use it on a world you care
> about. The last playable version is still the **1.12.2 release** (see
> [Playing the 1.12.2 release](#playing-the-1122-release) below).

<p align="center">
  <a href="#what-this-will-become">What this will become</a> &nbsp;·&nbsp;
  <a href="#port-status">Port status</a> &nbsp;·&nbsp;
  <a href="#building-the-port">Building the port</a> &nbsp;·&nbsp;
  <a href="#playing-the-1122-release">Playing the 1.12.2 release</a> &nbsp;·&nbsp;
  <a href="#origins">Origins</a> &nbsp;·&nbsp;
  <a href="#license">License</a>
</p>

**Warning: this is an 18+ project (adults only).**

> [!NOTE]
> **Credit:** this project is built on the work of
> [**ReverseEngineeringEnthusiasts**](https://github.com/ReverseEngineeringEnthusiasts), who first
> deobfuscated the mod and started the port in
> [ReverseEngineeringEnthusiasts/Jenny-Mod-Fapcraft](https://github.com/ReverseEngineeringEnthusiasts/Jenny-Mod-Fapcraft).
> Their readable 1.12.2 source is what made this port possible. The 1.12.2 releases below are theirs.

## What this will become

A complete, open-source port of Fapcraft (Jenny Mod) from Forge 1.12.2 to current Minecraft:
**Minecraft 26.1.2 on NeoForge, with GeckoLib 5**. The goal is the full 1.12.2 feature set, rebuilt
on modern APIs, and safe to run on a multiplayer server.

### Everything from 1.12.2

- **The girls:** Jenny, Ellie, Bia, the slime girl, Bee, Luna (the cat girl) and Allie, each with
  her own scenes, dialogue, sounds and animations.
- **Goblins:** goblin lairs in the world with the queen on her throne, gold-stealing goblins to
  catch, and goblins to carry on your shoulder and throw.
- **Kobold tribes:** tribe members that take on tasks, kobold and tribe eggs, and the Dragon
  Staff to give them orders.
- **Galath:** her flying boss fight, riding her with boost charges, and her summoning coin.
- **Companions:** girls follow you, keep a home, wear armor and carry a weapon or bow from
  their equipment screen, fight with you, and go down instead of dying while they have a master.
- **Items and world:** the sex fire block, the horny potion, houses generated in the world, loot
  tables, commands and the `sexmod.json` config.
- **Player-girl forms:** drink the horny potion to play as a girl.
- **Customization:** the NPC editor wand, custom model loading and downloads, and the guide book.

### Not carried over

Every scene in the port is consensual: the player picks it from the girl's menu, both
characters are adults, and the player can leave at any time. 1.12.2 content that does not fit
is left out: forced scenes (Galath's pounce and escape minigame, the scene on the knocked-out
Galath, the goblin queen's ambush), Manglelie (framed as Galath's daughter), and the horny
potion used on NPC girls. The bee's and slime girl's scenes, which started when a player came
close, start from their menu instead. [`neoforge/CONTENT-EXCLUSIONS.md`](neoforge/CONTENT-EXCLUSIONS.md)
lists every item, where it is in the 1.12.2 source and why, for anyone handling it separately.

### Better than 1.12.2

- **The server makes every decision.** The 1.12.2 mod trusted whatever the client sent. Any
  player could teleport other players, overwrite inventories or give themselves diamonds. In
  the port, clients only *ask* (for example: "start option `blowjob`" or "go faster"). The
  server checks who is asking, how far away they are, who owns the girl, whether she is busy
  and whether they can pay.
- **Scenes run on the server.** Timings are read from the animation files, so every player sees
  the same scene, and a scene can't be started or hijacked from a modified client.
- **Modern rendering.** GeckoLib 5 with render layers: the scene partner is drawn inside the
  girl's rig with their own skin (slim or wide arms), with a proper first-person camera.
- **Tested.** Unit tests run with every build, and in-game GameTests (`runGameTestServer`) cover
  scene flow, request validation (range, ownership, prices, other players), the scene controls,
  the companion commands and each girl's scenes and refusals.
- **Assets stay in one place.** The 1.12.2 models, animations, textures, sounds and translations
  in `src/main/resources` are converted automatically at build time, so the two versions share
  them.

## Port status

| Area | Status |
|---|---|
| Project setup, asset conversion, networking with server-side checks | ✅ Done |
| Jenny: entity, models, menu, all scenes, dialogue and sounds | ✅ Done |
| Scene client side: partner skin in the rig, first-person camera, horny meter, transitions, controls | ✅ Done |
| Companions: follow, home, equipment, armor, combat, downed state | ✅ Done |
| Ellie: carry scene, cowgirl and missionary at a bed, dress up | ✅ Done |
| Bed scenes: finding a bed and walking to it (shared by the girls to come) | ✅ Done |
| Bia: talk, anal and prone doggy at a bed, head pat, strip | ✅ Done (not yet checked in game) |
| Slime girl: blowjob, doggy, strip, all from her menu | ✅ Done (not yet checked in game; pregnancy not ported) |
| Bee: her scene from the menu, taming, chest, flight | ✅ Done (not yet checked in game) |
| Luna (the cat girl), Allie | ⏳ Not started |
| Goblin and lairs, Kobold tribes, Galath | ⏳ Not started (parts need decisions, see below) |
| Manglelie, forced scenes | ⛔ Not ported on purpose |
| Items, sex fire block, horny potion, world generation, loot, commands, config | ⏳ Not started |
| Player-girl forms, NPC editor wand, custom models, guide book | ⏳ Not started |

Known issues and open points:
- The Allie, Goblin and Galath animation files use a `relative_to` format that GeckoLib 5
  rejects. They need fixing before those characters can be ported.
- Galath can only be tamed through a scene that is not ported, so she needs a new way to be
  befriended. The goblin thief's offer of sex instead of returning stolen gold needs a decision
  too. Both are described in `CONTENT-EXCLUSIONS.md`.
- Girls come only from spawn eggs: natural spawns, houses, loot tables and items are not ported.
- Everything was tested on a GameTest server and a single-player dev client. Nobody has played
  it on a multiplayer server yet, and sounds have not been heard (the build machine has no
  audio).
- The repository's CI builds only the 1.12.2 release jar. The port is built and tested by hand.

Details of what is ported, how it was checked and what is still missing are in
[`neoforge/README.md`](neoforge/README.md).

## Building the port

You need Java 25. From the repository root:

```bash
cd neoforge
./gradlew build              # builds the jar into build/libs/ and runs the unit tests
./gradlew runGameTestServer  # runs the in-game GameTests on a test server
./gradlew runClient          # starts a development client
```

The jar needs NeoForge 26.1.2 and GeckoLib 5.5.3 or later.

## Playing the 1.12.2 release

Until the port is finished, the 1.12.2 version is the one to play. Its source is the
deobfuscated and remapped mod in [`src/`](src/), and the docs for it are in [`docs/`](docs/).

Download the latest `.jar` from the
[releases page](https://github.com/ReverseEngineeringEnthusiasts/Jenny-Mod-Fapcraft/releases/latest).

**Windows**

1. Install Forge 1.12.2 from
   [files.minecraftforge.net](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html).
2. Press `Win + R`, type `%appdata%` and press Enter.
3. Open `.minecraft`, then `mods`.
4. Put the downloaded `.jar` there.
5. Start the Minecraft Launcher, pick the Forge 1.12.2 profile and play.

**Prism Launcher (recommended)**

1. Install [Prism Launcher](https://prismlauncher.org/).
2. Create a new instance, press **Modrinth** and search for "More FPS [FORGE]".
3. In the version filter, pick **1.12.2** and install it.
4. Start it once, then close it.
5. Right-click the instance → **Edit** → **Mods** → **Open Folder**.
6. Put the `.jar` there and make sure it is enabled.
7. Play. You also get some performance mods.

**Linux / macOS:** the same steps, with the mods folder at `~/.minecraft/mods/` (Linux) or
`~/Library/Application Support/minecraft/mods/` (macOS).

### Extras in the 1.12.2 build

- A lot of bug fixes: some came from the ZKM deobfuscation, some from the custom MCP remapping.
- A custom model loader and GUI on the "Girl Wand" item, with one-click downloads from the
  [custom models archive](https://github.com/ReverseEngineeringEnthusiasts/Jenny-Mod-Custom-Models-Archive).
- The legacy wardrobe (the **Legacy** button in the reskin browser) next to the new pack
  browser, with bone-part cycling, girl-specific sliders and 3D part previews.
- Reskin packs are remembered per world (`sexmod/reskins/<world>.json`) and re-applied when you
  return. Missing packs are skipped and listed in `sexmod/reskin_audit.log`.

![Reskin pack browser](screenshots/00-reskin-browser.png)

![Legacy wardrobe](screenshots/01-legacy-wardrobe.png)

![Goblin on the shoulder](screenshots/02-goblin-shoulder.png)

## Origins

This project started as a full reverse engineering of the 1.12.2 mod by
[ReverseEngineeringEnthusiasts](https://github.com/ReverseEngineeringEnthusiasts), in
[Jenny-Mod-Fapcraft](https://github.com/ReverseEngineeringEnthusiasts/Jenny-Mod-Fapcraft).
The later official versions were obfuscated with ZKM 13. They were deobfuscated, decompiled and remapped until
every class, method and field had a meaningful name. The pipeline is documented in this
repository; for the ZKM side see
[zkm-flowdeobf](https://github.com/OpenVapeCN/zkm-flowdeobf),
[Diobf/Deobfuscator](https://github.com/Diobf/Deobfuscator) and
[java-deobfuscator](https://github.com/java-deobfuscator).

Thanks to the other independent efforts that helped with naming:
[palkaline/jenny-mod-re](https://github.com/palkaline/jenny-mod-re) (1.12.2),
[Angina830/Jenny-mod-1.21.1](https://github.com/Angina830/Jenny-mod-1.21.1) (a 1.21 recreation)
and [RukoBlood/jenny-mod-re-clean](https://github.com/RukoBlood/jenny-mod-re-clean).

**Why it matters:** searching for "Jenny Mod" leads to sites full of malware and adware, and the
remaining "official" channel asks for government ID on Discord. Never give your ID to anyone.
With this repository you have the complete, readable source and can check it yourself. The
only outside connection the mod makes is to the Mojang API, to fetch player skins.

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).

### Additional terms (GPLv3 section 7)

As permitted by section 7 of the GPLv3, these additional terms apply to every
copy or modified version of the work:

1. **Attribution.** You must credit the original work to
   **ReverseEngineeringEnthusiasts** in the README or other Appropriate Legal
   Notices. Do not remove or replace that attribution.
2. **Banner.** Do not remove, hide, or replace the banner in
   `src/main/resources/banner.txt` (printed at mod startup), including the
   "Biji Kurdistan" line and the "Reverse engineered in Kurdistan <3" notice.
