# Jenny Mod / Fapcraft for NeoForge 26.1.2

> [!IMPORTANT]
> **Feature complete, not play-tested.** Everything planned for the NeoForge 26.1.2 port in
> [`neoforge/`](neoforge/) is in and passes its automated tests, but nobody has played it on a real
> server yet. [**Download the alpha**](https://github.com/gsmp-org/fapcraft-gsmp/releases/download/v2.0.0-alpha.1/fapcraft-26.1.2-2.0.0-alpha.1.jar)
> or see [how to install it](#installing-the-port). Expect bugs, and back up any world you care about. If you want something proven, play the
> [1.12.2 release](#playing-the-1122-release).

<p align="center">
  <a href="#what-is-in-the-port">What is in it</a> &nbsp;·&nbsp;
  <a href="#installing-the-port">Installing</a> &nbsp;·&nbsp;
  <a href="#how-to-play">How to play</a> &nbsp;·&nbsp;
  <a href="#port-status">Port status</a> &nbsp;·&nbsp;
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

## What is in the port

An open-source port of Fapcraft (Jenny Mod) from Forge 1.12.2 to **Minecraft 26.1.2 on NeoForge,
with GeckoLib 5**, rebuilt on modern APIs and designed for multiplayer servers.

- **Seven girls with scenes:** Jenny, Ellie, Bia, the slime girl, Bee, Luna (the cat girl) and
  Allie, each with her own menu, dialogue, sounds and animations.
- **Companions:** girls follow you, keep a home, wear armor, carry a weapon and a bow, fight at your
  side, and go down instead of dying while they have a master.
- **Goblins:** lairs with a queen on her throne, thieves that run off with your gold, and goblins
  you can carry on your shoulder and throw. No scenes.
- **Kobold tribes:** claim one with the Dragon Staff. They fell trees, dig tunnels, fill chests,
  sleep in beds and defend you. No scenes.
- **Galath:** a flying boss. Beat her and make peace, then call her with her coin, let her fight for
  you and fly on her back. No scenes.
- **World:** the houses of four girls, goblin lairs, kobold camps, natural spawns, loot and a config file.
- **Play as a girl:** the horny potion lets you pick one of ten forms. Scenes between two players
  start only after both agree.
- **Customization:** the girl wand and its editor, with custom parts and skins from ordinary
  [resource packs](neoforge/CUSTOM-PARTS.md).
- **Guide book:** every player gets one on their first visit to a world.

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
  the companion commands and each girl's scenes and refusals. 135 of them run today.
- **Assets stay in one place.** The 1.12.2 models, animations, textures, sounds and translations
  in `src/main/resources` are converted automatically at build time, so the two versions share
  them.

## Installing the port

1. Install [NeoForge](https://neoforged.net/) 26.1.2.130 or later for Minecraft 26.1.2.
2. Download [fapcraft-26.1.2-2.0.0-alpha.1.jar](https://github.com/gsmp-org/fapcraft-gsmp/releases/download/v2.0.0-alpha.1/fapcraft-26.1.2-2.0.0-alpha.1.jar)
   and put it in the `mods` folder. All versions, with checksums, are on the
   [releases page](https://github.com/gsmp-org/fapcraft-gsmp/releases).
3. Add [GeckoLib](https://github.com/bernie-g/geckolib) 5.5.3 or later for NeoForge 26.1.2.

A server needs both files too.

To build the jar yourself you need Java 25:

```bash
git clone https://github.com/gsmp-org/fapcraft-gsmp
cd fapcraft-gsmp/neoforge
./gradlew build              # the jar lands in build/libs/
```

For development:

```bash
./gradlew runGameTestServer  # runs the in-game GameTests on a test server
./gradlew runClient          # starts a development client
```

## How to play

Right-click a girl to open her menu; each option shows its price. The guide book explains the rest.

| Control | What it does |
|---|---|
| Sneak | faster, during a scene |
| Jump | finish, once the meter is full |
| Right Shift | leave the scene |
| G | menu of the goblin on your shoulder |
| L | dress or undress while playing as a girl |

The last three can be rebound in the controls menu.

| Item | How to get it |
|---|---|
| Girl wand | a gold ingot and two sticks, laid diagonally |
| Dragon Staff | an end crystal, a gold block and a stick, in a column |
| Horny potion | brew a poppy into a mundane potion |
| Allie's lamp | chests in mineshafts, desert pyramids, dungeons and woodland mansions |
| Galath's coin | beat Galath, then give her three diamonds |

| Command | What it does |
|---|---|
| `/fapcraft accept <player>`, `/fapcraft decline <player>` | answer another player who asks you for a scene |
| `/fapcraft requests on`, `/fapcraft requests off` | whether others may ask you at all |
| `/setmodelcode <code>` | give the girl you look at, or your own form, a model code (girl wand in hand) |
| `/locatenearestgoblinlair` | find the nearest loaded goblin queen |

Server options are in `config/sexmod-common.toml`: `worldGeneration`, `playerFormFlying` and `guideBook`.

## Port status

| Area | Status |
|---|---|
| Scenes run and checked by the server, partner skins, first-person camera, controls | ✅ Done |
| Companions: follow, home, equipment, armor, combat, downed state | ✅ Done |
| Jenny, Ellie, Bia, slime girl, Bee, Luna, Allie, with their scenes | ✅ Done |
| Goblins and lairs, kobold tribes, Galath | ✅ Done, without scenes |
| Items, horny potion, world generation, natural spawns, loot, commands, config | ✅ Done |
| Player-girl forms, girl wand, custom parts, guide book | ✅ Done |
| Playing it for real: a multiplayer server, sounds, a generated world | ⏳ Next |
| Manglelie, forced scenes | ⛔ Not ported on purpose |

Known issues and open points:
- Everything was tested on a GameTest server and in a single-player dev client. Nobody has played it
  on a multiplayer server yet, and nobody has heard the sounds (the build machine has no audio).
- Custom parts on Allie and Galath are gone after they leave, because each call creates them anew.
- Some in-game tests fail now and then because tests that run side by side get in each other's way.

[`neoforge/README.md`](neoforge/README.md) has the details: what is ported, how it was checked and
what is still open.

## Playing the 1.12.2 release

Until the port has been played more, the 1.12.2 version is the safer choice. Its source is the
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
port opens no connections of its own. The 1.12.2 version fetches player skins from Mojang, checks
GitHub for updates, and downloads model packs from GitHub when you ask it to.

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
