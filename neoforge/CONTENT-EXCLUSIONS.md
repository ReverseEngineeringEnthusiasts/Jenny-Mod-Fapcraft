# Content the port does not carry over

This file lists the 1.12.2 content that the NeoForge port deliberately leaves out, or changes,
for content reasons. It is meant for whoever handles that content separately. Each entry says
what the content is, where it lives in the 1.12.2 source (`../src`), why it is not ported as-is,
and what the port does instead. The descriptions are kept factual: names of classes, actions,
animations, packets and text, enough to find everything.

Update this file whenever a girl is ported and something is left out or changed.

## The rule the port follows

A sex scene is ported only when all of these are true:

1. **The player chooses it.** It starts from an option the player picks in the girl's menu
   (`RequestGirlActionPayload`, validated by `BaseGirlEntity.refusalFor`). It never starts
   because the player walked close, slept, or was caught by an AI routine.
2. **Both characters are willing and able to agree.** Nothing that is framed as forced, as an
   ambush, as taking advantage of someone knocked out, asleep or dosed with a potion, or as
   payment extracted under threat.
3. **Both characters are adults.** No sexual content involving a character framed as a child
   (by story, relationships or behaviour, not only by size).
4. **Either side can stop.** The partner can always leave (`SceneInput.LEAVE`, a GameTest
   covers it).

Content that fails (1) but is otherwise fine is **redesigned** to be opt-in rather than dropped.
Content that fails (2) or (3) is **excluded**. Where it is unclear, it is marked
**needs a decision** and is not ported until someone decides (nothing is at the moment).

## Summary

| Character | Content | Status |
|---|---|---|
| Manglelie | All sexual content; she is framed as Galath's adopted daughter | Excluded (whole character not ported) |
| Galath | Wild "rape" pounce, escape minigame, lethal finish | Excluded |
| Galath | "Corrupt" scene on the paralysed (knocked-out) Galath, which also makes the player her master | Excluded |
| Galath | Mastership through defeat ("her soul is bound to the coin") | Redesigned: she gives in when beaten, and a gift afterwards makes peace |
| Galath | Tamed menu `cowgirl` (plays the `rape_*` animations) | Excluded with those animations |
| Galath | Tamed menu `anal` (plays the `corrupt_*` animations) | Excluded (decided December 2026) |
| Galath | Morning blowjob on waking up | Excluded |
| Galath | Threesome with Manglelie; corruption beam that holds hostile mobs for a threesome | Excluded |
| Goblin | Queen's breeding ambush at the throne (player locked, guards pin him down) and the guard "rewards" | Excluded |
| Goblin | Caught thief offers sex instead of returning the stolen item ("use her") | Excluded: a caught thief only returns the item (decided December 2026) |
| Goblin | Any goblin scene: the player form's `anal` and `paizuri` | Not ported: goblins have no scenes |
| Player forms | Scenes with another player start from a client packet, without a checked yes | Redesigned: the other player has to accept |
| Player forms | Goblin, kobold and Galath forms' scenes; a Manglelie form | Excluded |
| Villagers | Horny potion starts a scene with the nearest girl | Excluded |
| Bee | Wild bee chases the nearest player, locks them and starts a scene | Redesigned: opt-in |
| Slime girl | Scene starts when a player comes within 1 block; player locked; self-started doggy waits for a locked player | Redesigned: opt-in |
| Slime girl | Pregnancy after a scene: she bears a slime that grows into a new slime girl with scenes | Excluded, as for the kobold egg |
| Ellie, slime girl, Bee | Horny potion used on an NPC girl makes her start sex (dosing) | Excluded (the player transformation is a separate system) |
| Kobold | Mating press rewards an egg that hatches, 10 minutes later, into a new kobold with the full scene menu | Excluded: no kobold scenes and no player-fathered eggs (decided December 2026) |
| Kobold | Any kobold scene | Excluded with the above |

Reviewed and portable as menu-driven scenes: Jenny (done), Ellie's carry, cowgirl, missionary
and strip flows, Bia, Luna (the cat girl, done), Allie (done). Galath, the goblins and the
kobolds are ported without scenes.

## Manglelie: excluded

**Why.** The 1.12.2 code frames her as a child of Galath: she is "adopted" by a wild Galath
(`HUG_MANG` then `RIDE_MOMMY_HEAD`, she rides on Galath's head), the code and data call Galath
her "mommy" (NBT `sexmod:mommy`, log lines "removed non-wild mang for lack of mommy", "mommy
thinks she got no daughter but she actually does have one"), the character doc calls it a
"mommy/daughter bond", she flees players (`AvoidPlayerGoal`, `scared_run`), and "mommy
protects her". The same character is used in sexual scenes with Galath. Under rule (3) none of
her sexual content is ported. Her non-sexual role is only as Galath's companion, so the port
does not include her at all.

**Where (1.12.2):**
- `common/entity/girl/ManglelieEntity.java`, `client/model/entity/ManglelieNpcModel.java`,
  `client/render/entity/ManglelieRenderer.java`, `NpcType.MANGLELIE` (id 618151).
- Assets: `geo/manglelie/manglelie.geo.json`, `geo/galath/galath_con_mang.geo.json` (combined
  Galath and Manglelie rig), `animations/manglelie/manglelie.animation.json`,
  `textures/entity/manglelie/`.
- Actions: `RIDE_MOMMY_HEAD`, `HUG_MANG`, `THREESOME_SLOW/FAST/CUM`, and on Galath's side
  `PUSSY_LICKING`, `MASTERBATE_SITTING`, `MASTERBATE_SITTING_CUM`.
- Animations: `animation.shared.double_holding_*` (slow, soft, hard, back, cum and variants),
  `animation.manglelie.sit_on_galath*`, `running`, `scared_run`.
- Galath code that drives her: `GalathEntity` `tickSeekMangleliePartner`,
  `canStartPussyLicking`, `startPussyLicking`, `startMasterbateSitting`, `handleManglelieOwned`,
  the `threesome` menu option, `asGirl()` ("[sneak] + [right click] if you want to edit
  Manglelie instead"), and `OwnershipSavedData` (manglelie-owned player set).
- Docs: `docs/characters/manglelie.md`, `docs/characters/galath.md`.

## Galath

Reference: `docs/characters/galath.md`. Code: `common/entity/galath/GalathEntity.java`,
`GalathPlayerEntity.java`, `GalathFlightData.java`, `client/model/entity/GalathNpcModel.java`,
`client/render/entity/GalathRenderer.java`, `common/item/GalathCoinItem.java`,
`common/world/data/OwnershipSavedData.java`.

### Wild "rape" pounce and escape minigame: excluded

**What.** A wild Galath fighting a player picks the `RAPE` flight action
(`GalathFlightData.RAPE`): she hovers (`RAPE_PREPARE`, 48 ticks), dives (`RAPE_CHARGE`, progress
in data key 119 `RAPE_PROGRESS`), and on contact anchors the player and locks their movement,
then plays `RAPE_INTRO`, `RAPE_ON_GOING` (variants `rape0..2`), `RAPE_CUM`, `RAPE_CUM_IDLE`. The
player can only escape through a key-press minigame. `tickWildRapeCum` then deals lethal damage
(2.1474836E9) at tick 15 of `RAPE_CUM`.

**Why.** Rule (2): a forced scene by design.

**Where:**
- Actions `RAPE_PREPARE`, `RAPE_CHARGE`, `RAPE_INTRO`, `RAPE_ON_GOING`, `RAPE_CUM`,
  `RAPE_CUM_IDLE` (`common/entity/base/Action.java`).
- Animations `animation.galath.rape_prepare`, `rape_charge`, `rape_intro`, `rape0`, `rape1`,
  `rape2`, `rape_cum`, `rape_cum_idle` in `animations/galath/galath.animation.json`.
- Keyframe cues `enableRapeUI`, `removeUI`, `rapeIntroDone`, `rape_switch`, `poundRape`.
- `client/gui/hud/EscapeMinigameHud.java`, `textures/gui/escape_minigame_ui.png`.
- Packets `network/galath/GalathBackOffPacket.java` and `GalathPouncePacket.java`
  (`docs/systems/networking.md` lists them as GalathBackOffRapePacket and
  GalathRapePouncePacket).
- `GalathPlayerEntity.getCumAction` maps `RAPE_ON_GOING` to `RAPE_CUM`.

### "Corrupt" scene on the paralysed Galath: excluded

**What.** When a wild Galath is beaten (a charged energy ball hits her) she is knocked out
(`KNOCK_OUT_FLY`, `KNOCK_OUT_GROUND`, `PARALYZED`). Nearby players are told "Galath is
paralyzed! Now it's time to corrupt her" and "(Walk to her and right click her)". Right-clicking
the knocked-out Galath (`processGirlInteract`) starts `CORRUPT_INTRO` then
`CORRUPT_SLOW/FAST/CUM` with her anchored and the player locked. Afterwards `GIVE_COIN` and
`grantCoinAndBindMaster()` make the player her master.

**Why.** Rule (2): she is knocked out, so the scene takes advantage of someone who cannot agree.

**What is still portable:** the boss fight itself (flight state machine, energy balls, skeleton
guards, sword attack, knock-out and stand-up, boss bar) has no sexual content.

### Mastership through defeat: redesigned

**What (1.12.2).** The coin's text reads "Defeating a succubus makes her accept the victor as her
master, granting him a coin to which her soul is bound. Using the coin summons her, offering
services on demand." The only way to own her was the excluded scene above.

**Decided (December 2026), ported.** A beaten Galath is not killed: she gives in, gets up, stops
fighting and waits five minutes. Whoever then picks "Make peace" and gives her three diamonds gets
her coin and becomes her master. Nothing can be started while she is down. Hurting her after she
gave in kills her. The coin text is rewritten. Tamed, she is called and sent away with the coin,
follows, fights monsters and carries her master through the air. She has no scenes.

### Tamed menu `cowgirl`: excluded

The tamed menu option `cowgirl` (and the player form's owner command `cowgirl`) plays
`RAPE_INTRO` / `RAPE_ON_GOING`, the animations from the forced scene. It is excluded together
with them. A consensual cowgirl scene for Galath would need different animations.

### Tamed menu `anal` (`CORRUPT_*`): excluded

The option was chosen by her master from the menu, but it plays the `corrupt_*` animations made for
the knocked-out scene. Decided December 2026: not ported. Actions `CORRUPT_INTRO`, `CORRUPT_SLOW`,
`CORRUPT_FAST`, `CORRUPT_CUM`; cues `corruptSwitch`, `corrupt_hard`, `corrupt_hard_end`,
`setCamCorrupt`.

### Morning blowjob on waking: excluded as-is

**What.** `onWake` (server) spawns a tamed Galath next to the bed when her master wakes up and
starts `MORNING_BLOWJOB_SLOW` immediately, with Manglelie spawned to join her
(`canStartPussyLicking`). The scene starts while the player sleeps or wakes, without a choice.

**Why.** Rules (1) and (2), and it includes Manglelie (rule 3). A version without Manglelie
that is offered as a choice after waking (rule 1) could be designed later. Actions
`MORNING_BLOWJOB_SLOW/FAST/CUM`; the bed-space message "For Galath and Manglelie to *wake you
up with a blowjob* ...".

### Corruption beam threesome on mobs: excluded

A tamed Galath with Manglelie shoots a "corruption" arrow at a hostile mob, holds it
(no-clip, no gravity, uncollidable) and turns it into a threesome with both girls
(`handleCorruptStart`, `handleCorruptTimer`, `setCorruptEntity`). Excluded under rules (2) and
(3).

### Other Galath content

`MASTERBATE` (a solo pose when wild, 10% chance, tracking the master when tamed) is not ported, as
she has no sexual content in the port; the futa toggle (`CommandFuta`) is not a content issue.

## Goblin

Reference: `docs/characters/goblin.md`. Code: `common/entity/goblin/GoblinEntity.java`,
`GoblinPlayerEntity.java`, worldgen in `ConfigWorldGenHandler`.

### Queen's breeding ambush: excluded

**What.** The goblin queen sits on her throne in the lair. `tryStartBreeding` scans an
11×6×11 zone around the throne; a player standing there is bound and locked
(`SetPlayerMovementPacket(false)`), and the queen and two guards leap at him (`JUMP_0..2`,
`handleJumpThrow`) with the line "Eh.. go pin him down, before he runs off!". Then
`BREEDING_INTRO_0..2`, `BREEDING_SLOW_0`, `BREEDING_FAST_0`, `BREEDING_1`, `BREEDING_SLOW_2`,
`BREEDING_FAST_2`, `BREEDING_CUM_0..2`. Afterwards (`handleThrowCooldown`) two guards are
released as `AWAIT_PICK_UP` "rewards" ("I will bear of one of my guards to serve as your
personal Onahole. Choose wisely~") and the queen becomes pregnant (`PREGNANT`, 8400 ticks).

**Why.** Rule (2): an ambush where the player is held down.

**Where:** the actions above; animations `animation.goblin.jump_1..3`, `breeding_intro_1..3`,
`breeding_slow_1l/1r/3`, `breeding_fast_1s/1c/3`, `breeding_2`, `breeding_cum_1..3`,
`await_pick_up`; cues `breedingHmm`, `breedingFound`, `breedingEnough`, `jumpCam`,
`breeding_cumCam`; the throne-zone constants `THRONE_SIZE`, `THRONE_OFFSET_YAW_*`,
`THROW_OFFSET_YAW_*`, `GUARD_LEFT_OFFSET`, `GUARD_RIGHT_OFFSET`, `BREEDING_PLAYER_OFFSET`.

**What is still portable:** the lair and throne worldgen, the queen sitting on her throne, and
pregnancy as a state if a consensual scene uses it.

### Caught thief offers sex: excluded

**What.** A goblin steals gold and runs. If the player catches her (`CATCH`), she says "would
you rather have this stupid... thing?" / "...or use me?~" (`CATCH_BJ`, `CATCH_BJ_IDLE`) and the
menu offers "use her" (paizuri, then she is sent home and removed) or "take ur stuff back"
(item returned, she is thrown).

**Why.** She offers and the player picks, which fits rule (1). But the offer is made
by someone caught stealing, to avoid giving the item back, which reads as sex under pressure.
The non-sexual parts are portable: the theft, the chase, "take ur stuff back", the throw, and
carrying a goblin on the shoulder. Decided December 2026: only those are ported.

### Other goblin scenes

The player form's `anal`/`paizuri` owner commands are not ported either: goblins have no scenes.

### What the port does instead

- Goblins are always dressed: she wears leather armor that never drops, `GoblinLayer` draws her
  chest as part of the leather top and never draws what the armor covers, and the nude model
  (`goblin.geo.json`) is not in the jar.
- The queen takes a tribute instead of giving "rewards": one gold block, picked from her menu, and
  one of her guards joins the giver as a companion. The thefts stop for a while.
- A caught thief says "fine, take ur stupid... thing back!" and hands the item over. The "or use
  me" line is gone.
- The pregnancy (`PREGNANT`, 8400 ticks, new goblins afterwards) came only from the ambush and is
  dropped with it.

## Bee: redesigned as opt-in

**What (1.12.2).** `handleBeeIdle`: a wild, masterless bee counts `hornyTimer` up (starting at
3200). At 4800 she flies to the nearest player within 10 blocks, and within 1.5 blocks she locks
the player (`SetPlayerMovementPacket(false)`), pulls him 0.2 blocks toward her and starts
`CITIZEN_START`. The horny potion resets the timer to 6.9420184E7.

**Why.** Rule (1): the player never chooses.

**What the port does.** She may still approach and show interest, but the scene starts only
when the player picks it from her menu, with the usual server checks and LEAVE. GameTests check
that being near her does not start anything.

## Slime girl: redesigned as opt-in

**What (1.12.2).** `SlimeEntity.checkInteractionTrigger` (server AI tick, while pregnant with
`TICKS_UNTIL_BIRTH >= 2`): a player within 1.0 block is anchored and locked and the blowjob
starts (`SUCKBLOWJOB`). She can also self-start doggy (`STARTDOGGY`, `doggygoonbed`), then wait
in `WAITDOGGY` for a nearby player to be locked in. She has no menu at all.

**Why.** Rule (1).

**What the port does.** Gives her a menu with the blowjob and doggy options. Walking near her
does nothing. GameTests check that.

## Slime girl: pregnancy excluded

**What (1.12.2).** Finishing a scene made her pregnant. She then bore a `WildSlimeEntity`, which
after 8,400 ticks became a new slime girl with the same scenes.

**Why.** Player-fathered offspring that grows up into a sexual character, which the rule on
kobold eggs already excludes. New slime girls come from natural spawning in swamps instead.

## Horny potion used on NPC girls: excluded

**What.** Splashing or dosing an NPC girl with the horny potion makes her start sex:
- Ellie: `EllieEntity.handleHornyPotion` binds the nearest player within 10 blocks, dashes at
  him (`DASH`), locks him in a hug (`handleSitUpFinish`, `HUG`, `HUGIDLE`) and leads into a
  scene.
- Slime girl: dosing triggers `UNDRESS`.
- Bee: resets her approach timer (see above).

**Why.** Rule (2): she is drugged into it, and the player is caught by it.

**What the port does.** Ellie's cowgirl and missionary, which the NPC reached only through the
potion dash and hug, are menu options instead: she leads her partner to a bed and starts when
the partner comes close. Because of that, her hug content is unused: the animations `dash`,
`hug`, `hugidle` and `hugselected`, and the lines `ellie.dialogue.mommyhorny`,
`ellie.dialogue.whattodo`, "Hmm..." and "Hey!". The `hugselected` lines `ellie.dialogue.iknow`
and `ellie.dialogue.followmedarling` are spoken as she sets off for the bed.

**Not covered here:** the horny potion as the player's transformation into a girl
(`common/potion/HornyPotion.java`, `UpdatePlayerModelPacket`, the player-girl forms). That is a
separate system, see "Player forms" below.

The same goes for villagers, who got a goal to find a girl (`GirlAiBase`).

## Player forms: scenes need both players

**What (1.12.2).** A transformed player's scenes start from `SexPromptPacket`, whose sender names
both players and whether it was accepted, or directly from a command on the form's entity. The
server moved and locked both players (`teleportPlayerToGirl`).

**Why.** Rules (1), (2) and (4), and here both sides are real people.

**What the port does.** One player asks for one scene, the other accepts or declines it in chat.
Only the asked player's own answer counts, everything is checked again when they accept, a request
runs out after 30 seconds, after a no the same player cannot ask again for a minute, and
`/fapcraft requests off` refuses every request. Bia's form skips the talk after which her partner
would pick the scene, so only what was agreed starts. Either player can leave at any time.

The goblin, kobold and Galath forms are looks only: no scenes, and always dressed. There is no
Manglelie form (1.12.2 had none either).

## Kobold: scenes and eggs from scenes excluded

The payment, blowjob, anal and mating-press scenes start from a menu (rule 1). Two things stop
them from being ported as they are:

**The egg loop (rule 3, by story).** After `MATING_PRESS_CUM` the player is given a
`KoboldEggItem` (`handleActionCooldown`, 132 ticks; the `renderEgg` cue shows the egg in the
rig). Placed, it becomes a `KoboldEggEntity` that hatches after `HATCH_TIME` = 12000 ticks
(10 minutes): `spawnHatchExplosion` creates a new `KoboldEntity` with `createKobold`, joins it to
the tribe, gives it the player as master and announces "<name> has become a new tribe member!"
(`hatchEgg`). Nothing distinguishes it from the other kobolds: it has the full menu, sexual
scenes included, from the moment it hatches. So the scenes are offered to the player's own
offspring, minutes after it hatched. Under rule 3 (framed as a child by story, not only by
size) this is not ported as it is.

**Size (rule 3, by appearance).** The NPC's size comes from a gene (`SIZE_SCALAR` 0..0.25, render
scale `1.4 - (0.25 - SIZE_SCALAR)`, model scale `1 - shrink`); smaller kobolds also get a higher
voice pitch (`playSoundAtVolume`). No scene is ported, so this only decides how they look.

**Decided (December 2026):** the kobolds are ported without scenes, and the player cannot father
eggs. Tribes come only from the tribe egg item and world generation.

The tribe systems themselves (tribe egg, leader, mining and building tasks, combat, beds and
chests, the Dragon Staff) are not sexual and are portable.

**What the port does.** Kobolds always wear leather that never drops, `KoboldLayer` never draws what
it covers, there is no chest-size gene, and there is no egg item. The nude model, the egg's files
and the animations `anal*`, `blowjob*`, `mating_press*` and `paymentBackpack` are not
in the jar, and the scene icons are wiped from `textures/gui/command.png`. The insults in 1.12.2's
`TOXIC_LINES` are not ported either.

**Where:** `common/entity/kobold/KoboldEntity.java` (`handleActionCooldown`, mating press
actions `MATING_PRESS_START/SOFT/HARD/CUM`, cue `renderEgg`, `isRenderEgg`),
`KoboldEggEntity.java` (`HATCH_TIME`, `spawnHatchExplosion`, `hatchEgg`), `KoboldEggItem`,
`KoboldManager.addTribeMember`; docs `docs/characters/kobold.md`, `docs/systems/tribe-system.md`.

## Custom parts: not on goblins and kobolds

1.12.2 put any custom model on any girl. The port takes parts from resource packs and cannot know what a
pack adds, so goblins and kobolds, who have no sexual content here, wear none (`wearsParts()`). The girl
wand changes their hair, ears, horns and colours only. `/models`, the in-game downloader of a third-party
model archive, is not ported.

## Assets

`migrateLegacyAssets` (`build.gradle`, `excludedFiles` and `excludedAnimations`) leaves these out of
the jar: Manglelie's geo, animation and texture files, `geo/galath/galath_con_mang.geo.json`,
`textures/gui/escape_minigame_ui.png`, and from the shared animation files the scene animations of
Galath (`corrupt_*`, `rape*`, `hug_mang`, `shared.bed_*` and the rest) and of the goblins
(`breeding_*`, `paizuri_*`, `nelson_*`, `jump_1..3`, `catch_*Bj`), and the kobold files listed above. The legacy lang keys still ship.
