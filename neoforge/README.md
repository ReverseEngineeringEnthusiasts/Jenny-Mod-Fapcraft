# Fapcraft for NeoForge 26.1.2 (port in progress)

Adults only (18+). This directory is the 26.1.2 port of the 1.12.2 mod in `../src`.
The 1.12.2 code stays where it is as the reference until every girl is ported.

| | |
|---|---|
| Minecraft | 26.1.2 (unobfuscated, so no mappings or reobfuscation) |
| Loader | NeoForge 26.1.2.130, built with ModDevGradle 2.0.150 |
| Animation | GeckoLib 5.5.3 (`com.geckolib:geckolib-neoforge-26.1.2`) |
| Java | 25 |

## Build, test, run

```bash
cd neoforge
./gradlew build              # jar in build/libs/, runs the unit tests
./gradlew runGameTestServer  # server-side GameTests for scenes and request validation
./gradlew runClient          # dev client
```

To release, set `mod_version` in `gradle.properties`, update `RELEASE_NOTES.md`, and push the tag
`v<mod_version>`. `.github/workflows/release-port.yml` then builds the jar and publishes it. Update the
download links in the root README and on the website too.

To look at a scene without playing it, the dev-only `src/dev` source set (never in the jar)
has a preview hook. Copy a world into `run/saves/<name>`, then:

```bash
xvfb-run -a ./gradlew runClient -Psexmod.devScene=blowjob -Psexmod.devWorld=<name>
```

It makes the player creative at 0/0, spawns Jenny, starts the option, switches camera
modes, saves `run/screenshots/scene-<tick>.png` and closes the game.

The build downloads from `maven.neoforged.net`, Mojang's `piston-meta`/`piston-data`/
`libraries.minecraft.net`/`resources.download.minecraft.net`, and GeckoLib's
`dl.cloudsmith.io` maven.

## Assets

Models, animations, textures, sounds and translations are not duplicated here. The
`migrateLegacyAssets` task copies them from `../src/main/resources/assets/sexmod` into the
26.x/GeckoLib 5 layout at build time:

- `geo/<girl>/*.geo.json` → `assets/sexmod/geckolib/models/<girl>/`
- `animations/<girl>/*.animation.json` → `assets/sexmod/geckolib/animations/<girl>/`
- `lang/*.lang` → `lang/*.json` (`entity.jenny.name` becomes `entity.sexmod.jenny`, likewise `item.*`)

New translation keys go in `src/main/lang/<locale>.json` and are merged over the converted
ones. Files in `src/main/resources` override generated files at the same path.

## What changed in the design

In 1.12.2 the client drove everything. When an animation reached a keyframe such as
`stripDone`, the client told the server which action came next, and many packets carried
player UUIDs, item stacks or positions for the server to apply. Here:

- **The server runs scenes.** `SceneTimings` reads the keyframe times (`becomeNude`,
  `...Done`) from the animation JSON in the jar, and `BaseGirlEntity.tick()` advances the
  scene. The animations stay the single source of truth for timing.
- **Clients only ask.** `RequestGirlActionPayload` (an option id) and `SceneInputPayload`
  (faster, finish, leave) run the scenes; the staff, form and wand packets carry ids too
  (`network/ModNetwork`). Handlers take the player from
  the connection and check the distance. The girl then checks her owner, whether she is
  busy, and whether she actually offers that option, and the server takes the price from
  the player's inventory itself, all or nothing.
- **Scenes are not saved.** A girl always loads idle with no partner.

## Status

At a glance (December 2026):

| Area | State |
|---|---|
| Scene engine, server validation, partner rendering, HUD, controls | Done |
| Companion systems (follow, home, equipment, armor, combat, downed) | Done |
| Jenny | Done |
| Ellie | Done |
| Bia | Done |
| Slime girl | Done, scenes from her menu; hops around in swamps |
| Bee | Done, scene from her menu, and in forests |
| Luna | Done, scenes from her menu; goes fishing on her own |
| Allie | Done, summoned with her lamp (found in chests) |
| Galath | Done without scenes: wild boss, peace after the fight, coin, riding; appears in place of a Nether monster |
| Goblins | Done without scenes: theft and chase, carrying and throwing, the queen and her lair |
| Kobold tribes | Done without scenes and eggs: claiming, the Dragon Staff, felling, digging, fights, camps and beds |
| Manglelie, forced scenes, horny potion on NPC girls | Not ported on purpose |
| World | Done: girl houses, goblin lairs, kobold tribes, natural spawns, `config/sexmod-common.toml`, monsters that hunt owned kobolds |
| Horny potion, player forms | Done: brewed, one pick per potion, scenes between two players only after both agree |
| Girl wand, custom parts, guide book | Done: parts and skins are resource packs, see [`CUSTOM-PARTS.md`](CUSTOM-PARTS.md) |

Size (before Bia, slime girl and Bee): the port was 43 Java files (about 6,000 lines) against 351 files (about 69,000 lines) of
decompiled 1.12.2 code. About 47 1.12.2 packets, many of them trusting the client, are
replaced by two payloads that the server validates.

Ported:
- Jenny: entity, attributes, spawn egg, GeckoLib 5 renderer with the dressed and nude
  models, movement/action/eyes animation controllers, and the action menu (blowjob,
  boobjob, doggy, strip/dress up, at the 1.12.2 prices). For doggy she walks to the free side
  of the nearest bed after the payment (or says there is no bed in sight), undresses and climbs
  on, and it starts once the partner steps up within a block behind her.
- Scene flow for all of Jenny's options. Holding sneak keeps the fast loop going (she
  drops back to the slow loop one cycle after you let go), jump finishes once the meter is
  full, Right Shift (rebindable) leaves, and walking more than 12 blocks away ends the scene.
- Scene client side: the partner is drawn as the rig's `steve` body with their own skin
  (slim or wide arms), their real model and first-person hand are hidden, the first-person
  camera sits at the partner's eyes (or `boyCam` for actions made for it), movement and
  attack/use clicks are locked, she and the partner face each other.
- All of Jenny's sound and dialogue keyframes, the horny meter HUD and the black wipe.
  Every legacy sound is registered from `sounds.json`.
- Companions: follow me / stop following / set home / go home (pearl throw) / the equipment
  screen, the companion goal (follow, teleport, melee and bow combat, riding along),
  tempting with emeralds, diamonds, gold and pearls, door opening, the downed state instead of
  death, regeneration, Jenny's attack/bow/pearl/downed/sit/ride/run animations, armor drawn on
  her rig by material (with leather dye) and her weapon in hand.
- Ellie: entity, spawn egg, renderer (dressed and nude models, armor with her headband,
  hotpants and slip hidden under armor), movement with crouching under low ceilings, all
  her companion lines, and her scenes: "Face fuck" (carry, four slow variants), cowgirl and
  missionary at a bed, and dress up. For the bed scenes she leads her partner to the nearest
  bed (up to 22 blocks), sits down and starts once the partner comes within 1.5 blocks.
  1.12.2 reached those only through the horny-potion hug, which is not ported (see
  `CONTENT-EXCLUSIONS.md`). The bed search (`BedSearch`) and the walk to the bed are shared
  code for the girls still to come.
- Player forms: the horny potion (mundane potion and a poppy; also splash, lingering and arrow) lets a
  player pick one of ten forms, or their own body again, five seconds after drinking it. The form is
  saved, changes the eye height, lets the bee, Allie and Galath fly (`playerFormFlying`), wears the
  player's armor and held item, and undresses with L. Right-clicking a player with an empty hand, when
  one of the two is transformed, asks them for a scene; they accept or decline in chat
  (`/fapcraft accept|decline <player>`, `/fapcraft requests off` refuses all). Either can leave with
  Right Shift. Goblin, kobold and Galath forms have no scenes. The potion puts animals in love.
- Bia: entity, spawn egg, renderer (her leaves hidden under a helmet), her companion lines
  (1.12.2 had them in the lang file only), the brown wool she drops, and her scenes: talk (her
  menu then opens again for the partner with anal or doggy; she answers, then leads the partner
  to the nearest bed), head pat and strip/dress up. At the bed the partner joins by standing
  within 1 block for 22 ticks, as in 1.12.2.
- Slime girl (`sexmod:slime_girl`): entity, spawn egg, renderer (the slime bed of her rig shows
  only during doggy), and a menu with blowjob, doggy (on her slime bed, starting once the partner
  comes within a block) and strip/dress up. 1.12.2 had no menu and locked in any player who came
  close; walking near her does nothing here. She gets around by
  hopping and spawns in swamps. Her pregnancy is left out (`CONTENT-EXCLUSIONS.md`). As in 1.12.2 she has no lines, no companion
  commands and no name tag.
- Bee (`sexmod:bee`): a flying girl with a spawn egg and her one scene from the menu. Afterwards
  she takes to the partner half the time (hearts) and becomes tame: a tame bee carries a
  27-slot chest for her master and follows, goes home and takes a new home, but does not fight,
  ride or wear equipment. A wild bee still flies up to a player now and then and shows hearts,
  but nothing starts unless the player picks it (1.12.2 locked the player in).
- Luna (`sexmod:luna`, assets named `cat`): entity, spawn egg, renderer, her lines, hurt and
  death sounds, creepers keeping away from her, and her scenes at the 1.12.2 fish prices: sex
  (3 raw cod; she eats the fish, then leads the partner to the nearest bed, sits at its edge and
  starts once the partner stands within 1.25 blocks for 25 ticks), touch boobs (2 raw salmon,
  with its two slow variants) and a free head pat. Left alone near
  water she fishes: she eats what is edible and throws the rest away. Her equipment menu has a
  slot for her rod, whose Lure and Luck of the Sea count.
- Allie (`sexmod:allie`) and her lamp (`sexmod:allies_lamp`, in the Tools tab, drawn with its
  GeckoLib model and rub animation): holding use on the lamp for 95 ticks summons her two
  blocks ahead, using one of the lamp's three wishes. She introduces herself (the long version
  on the first wish), then her menu opens for the player who summoned her: "Make me rich!"
  (1-2 diamonds, gold ingots and emeralds, spawned by the server), deepthroat or reverse cowgirl
  (with its three slow and three fast variants). She leaves once the wish is done, when the
  player leaves the scene, or after a minute without a choice. Over sand she panics and leaves.
  The lamp turns up in mineshaft, desert pyramid, dungeon and woodland mansion chests (a global
  loot modifier with the 1.12.2 odds).
- Galath (`sexmod:galath`): a boss with a red boss bar. She attacks survival players within 20
  blocks: she keeps changing position in the air, throws two energy balls that call wither skeleton
  guards (or explode away from her target) and dashes in with a sword. A player can put out the
  balls in her hands, shoot a flying one, or hit it back into her, which knocks her out of the air.
  Beaten, she gives in; a gift of three diamonds then gets her coin (`sexmod:galath_coin`). The coin
  calls her (hold use for four seconds) and sends her away. Tamed, she follows, fights monsters near
  her master and carries them: look to steer, forward/back/strafe to move, jump to boost (three
  charges, shown on the HUD). The server moves her from the keys vanilla sends; 1.12.2 let the
  client send her velocity. No sexual content, see `CONTENT-EXCLUSIONS.md`.
- Goblins (`sexmod:goblin`): each with her own skin, hair, eyes, ears and earrings. A free goblin can
  be picked up, sits on the player's shoulder (the G key opens her menu there), and can be put down or
  thrown. A queen sits on a throne in her lair with two guards; every 32000 ticks one goblin sneaks to
  a player within 100 blocks, takes a gold item and runs. Catch her within 3.5 blocks and she hands
  it back; otherwise she disappears with it. A gold block as tribute stops the thefts for a while and
  one guard comes along with the giver. Lairs generate in caves; `/locatenearestgoblinlair` finds the
  nearest loaded queen. No sexual content, always dressed, see `CONTENT-EXCLUSIONS.md`.
- Kobolds (`sexmod:kobold`) live in tribes of four with a crowned leader and a colour of their own.
  Wild tribes roam, fell trees and replant them, and sit round a campfire at night; rival tribes
  fight. With a Dragon Staff (end crystal, gold block, stick) you name and claim one. Hold use to
  open the staff's wheel: follow or stay, mark beds and chests, fell a tree, dig a 3x3x30 tunnel,
  show where everyone is. A claimed tribe works only when everyone has a bed, sleeps in those beds,
  puts what it digs up into the marked chests, defends itself and dies for good. `sexmod:tribe_egg`
  spawns a wild tribe.
- Girl wand (`sexmod:girl_wand`, gold ingot and two sticks): used on a girl nobody else owns, or in the
  air by a transformed player, it opens an editor with a preview. Goblins and kobolds get another look;
  the other girls wear custom parts from resource packs ([`CUSTOM-PARTS.md`](CUSTOM-PARTS.md), example in
  `examples/girl-parts`). Hitting a girl with it copies her model code, `/setmodelcode` applies one.
- Guide book: every player gets it once per world (`guideBook` in the config).
- Jenny, Ellie and Bia start with an iron sword and a bow, Luna with an iron axe and a bow.
- Drops: Jenny, Ellie, Bia and the slime girl drop what they did in 1.12.2; Galath drops leather
  (she had no loot table).
- Tests: `SceneTimingsTest`, `LegacyGeckoAssetsTest` (GeckoLib 5 bakes Jenny's and Ellie's
  files) and 135 mod GameTests covering scene flow, hijacking by other players, range, unknown options,
  owners, prices, the sneak/jump loop rules, every companion command and its refusals, the
  equipment slot rules, downed/revive, regeneration and a fight, and Ellie's options by
  outfit, the carry loop and its variants, dress up, refusals during a scene, no bed, and both
  bed scenes from the walk to the start, leaving on the way included; Bia's talk menu step (partner
  only, only then), both her bed scenes and head pat; the slime girl's and Bee's scenes starting
  from the menu only (standing next to them starts nothing), Bee's taming and her chest;
  Luna's fish prices, touching with its variants, head pat, no bed, the bed scene and creepers;
  Allie's lamp (summon, wishes used, empty lamp, one Allie at a time), the menu step (summoner
  only, only then), the rich wish, both scenes, sending her away and the sand panic; Jenny's
  doggy with and without a bed; Galath's refusals while wild, her sword, balls, guards and knock-out,
  giving in and making peace, killing her, the coin's owner rules, flying and boosting; goblin theft, catching, carrying, throwing, tribute and lair; kobold claims, staff orders and refusals, felling, digging and storing, following, fights, sleep and camps; chest loot
  and drops; the girl wand's edits, refusals and bad codes; the guide book.

Checked by hand: a dev client under Xvfb (software GL) ran the blowjob scene; screenshots
show the rig, partner skin, hidden real body, first-person view and HUD as intended. The
companion preview (`-Psexmod.devScene=companion`) showed armor in gold, chainmail, dyed
leather and diamond, the sword and bow in hand, the equipment screen, and her following,
fighting, returning and going down. Not checked: sounds (no audio device in the container),
slim-arm skins, other actions' poses, iron armor on the model, the run animation threshold.
The bow's pull animation is not ported.

Ellie was checked the same way (`-Psexmod.devGirl=ellie` with `-Psexmod.devScene=cowgirl`,
`missionary` or `facefuck`): she walks to the bed, sits down, says her lines, and each scene
plays with the partner's first-person view on her (looking up for cowgirl, down for
missionary and the carry). Not checked for Ellie: her sounds, her combat poses and weapon
positions, armor on her model, and the front third-person camera during scenes (it ends up
inside her model).

The other girls were checked the same way (`-Psexmod.devGirl=<id>`, see `PORTING.md`):
- Luna, `sex`: she eats the fish, walks to the bed, sits at its edge; the partner joins and
  the cowgirl scene plays face to face, slow and fast, nude, with the bed under them in the
  third-person and front views.
- Bia, `talk>anal` and `talk>doggy`: the talk menu step, the walk to the bed, the prone scene
  seen over her back towards the pillow (pitch 40) and doggy on the bed (pitch 60), soft and
  hard loops.
- Slime girl, `doggy`: her slime bed appears under her (it is part of her rig), the partner
  joins and the scene runs slow and fast. Pitch 60 is the 1.12.2 value; at it the partner's own
  shoulders take up much of the lower screen.
- Bee, `sex` (she faces the partner, who keeps his view, as in 1.12.2), `fly` (she climbs about
  seven blocks and comes back down in her hovering pose) and `tame`.
- Allie, `deepthroat` and `reversecowgirl` after the lamp's second wish: her intro, her menu,
  and both scenes from the partner's view. Fixed: reverse cowgirl turned the partner the wrong
  way (now 180 from her heading, pitch 20, like deepthroat's 180/30).
- Jenny, `doggy`: added the bed search 1.12.2 had (see her entry under "Ported"); before, it
  started wherever she stood, and sneak or jump started it from any distance.
- Galath, `-Psexmod.devScene=galath-tour` (`GalathPreview`): idle, both attacks with guards, the
  knock-out with its stars, handing over the coin, the coin in hand, the summon, and a flight with
  a boost and the HUD. Not checked: riding in first person, and fighting a real survival player.
- Kobolds, `-Psexmod.devScene=kobold-tour` (`KoboldPreview`): the looks, the staff, its wheel and the
  marks, naming a tribe, digging, felling, a fight, the beds. Not checked: sounds, how a tribe
  behaves over a long time in a natural world.
- Goblins, `-Psexmod.devScene=goblin-tour` (`GoblinPreview`): the looks, picking up, the shoulder
  in third and first person, the throw, a caught thief giving the item back, and a lair built with
  its queen and guards. Not checked: a lair generated naturally in a real world.
Not checked: sounds, the Bee's chest close up (it is a small box under her arm; the rule that it
shows only while she is tame and idle is 1.12.2's), Luna's walk/run switch and head pat, Allie's
lamp in hand, her rich wish and her shrinking, Bia's head pat, and the slime girl's blowjob.

- Player forms, `-Psexmod.devScene=form-tour` (`FormPreview`): every form from the front and its hand
  in first person, the picker, and a head pat between two players seen from both sides. Not checked:
  two real clients, the other scenes between players, the strip animation on a player.

- Girl wand, `-Psexmod.devScene=wand-tour` (`WandPreview`, with `examples/girl-parts` copied to
  `run/resourcepacks`): both example parts on four girls and on a player's form, the wand, the editor for
  a girl, a goblin and a kobold, every page of the book. Not checked: a real 1.12.2 part, the editor's
  buttons by mouse, a server resource pack.

Not ported yet, or known problems:
- Nothing has run on a multiplayer server with real clients yet; the GameTests use mock
  players. There is no CI for the port, so build and test it by hand before merging.
- Player skin tinting is approximated: the rig parts that sampled the skin's unused corner
  use the mod's skin and blush tones from `textures/entity/partner_tint.png`.

Left out on purpose: `CONTENT-EXCLUSIONS.md` lists the 1.12.2 content the port does not carry
over (forced or non-consensual scenes, Manglelie, the horny potion used on NPC girls) and the
proximity-triggered scenes that are redesigned to start from the menu instead.

Notes for the next ports:
- All legacy GeckoLib files bake in GeckoLib 5. `migrateLegacyAssets` rewrites Bedrock's
  `"relative_to": {"rotation": "entity"}` (Allie, Goblin, Galath) to the string GeckoLib 5 reads.
- To check a girl's files, add her folder name to `LegacyGeckoAssetsTest.PORTED`.
