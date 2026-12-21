# Porting handoff notes

Working notes for whoever continues the NeoForge 26.1.2 port. `README.md` (next to this file)
covers what is ported and how to build. This file covers how the port is designed, the traps
already found, and the plan for the remaining work. Update it as you go.

## Ground rules

- **Server decides, client asks.** Clients send only an option id (`RequestGirlActionPayload`)
  or a scene input (`SceneInputPayload`: FASTER / FINISH / LEAVE). Every change of girl state
  happens on the server after `BaseGirlEntity.refusalFor` (owner, busy, partner, range) and
  the price check. Never port a 1.12.2 packet that carries state, UUIDs, positions or
  inventories from the client: those were the exploits (TeleportPlayerPacket,
  UploadGirlInventoryPacket, MakeRichWishPacket, SetEntityDataPacket, ...). Look up the sending
  player from the payload context, never from packet data.
- **Scenes are timed on the server.** `SceneTimings` reads keyframe times (`*Done`, `becomeNude`,
  `pearl`, ...) from the animation JSON in the jar. Client keyframe handlers (`onKeyframe`) only
  play sounds, dialogue, meter changes and fades.
- **Assets are not copied.** `migrateLegacyAssets` (in `build.gradle`) converts
  `../src/main/resources/assets/sexmod` at build time. Fix asset problems in the conversion step,
  or in the 1.12.2 files themselves, rather than by forking copies into `neoforge/`.
- **Consent rule.** Sex scenes start only from an option the player picks, with willing adult
  characters, and the partner can always leave. `CONTENT-EXCLUSIONS.md` lists the 1.12.2
  content that is excluded or redesigned for this reason (Manglelie, parts of Galath and the
  goblin queen, the bee and slime proximity triggers, the horny potion on NPCs). Add to it
  whenever a girl is ported.
- **Keep the startup banner.** `banner.txt` comes from `../src/main/resources` unchanged and is
  logged by `Fapcraft`. The license (GPLv3 section 7 terms in the root README) forbids removing
  or replacing it.
- **Testing:**
  - Unit tests go in `src/test`.
  - Server behaviour gets GameTests in `gametest/ModGameTests.java`. They are registered only
    with `-Dsexmod.gametests`, which `runGameTestServer` sets.
  - Add a GameTest for every new request path, including the refusal cases.
  - Run `./gradlew build` and `./gradlew runGameTestServer` before every commit.

## How to check things

- `./gradlew runGameTestServer`: exit code 0 and "All N required tests passed".
- **Do not run `runServer` with `eula=true`.** Accepting the Minecraft EULA on the user's behalf
  was refused in an earlier session. The GameTest server needs no EULA.
- **Rendering check without a screen**, via the dev-only `src/dev` hook (`DevScenePreview`):
  1. Get a world from `runGameTestServer`, which leaves one in
     `run/gametestserver/gametestworld`.
  2. Copy it to `run/saves/scene` and delete its `session.lock`.
  3. Run `xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClient -Psexmod.devScene=blowjob -Psexmod.devWorld=scene`.

  What the hook does:
  - Makes the player creative and moves them to 0/0.
  - Spawns Jenny 1.2 blocks away and starts the option.
  - Takes screenshots at fixed ticks into `run/screenshots/`, switching to third person at tick
    1100 and to front view at 1600.
  - Logs positions as `[devScene]` lines and quits at tick 2000.

  Extend the hook rather than writing new ones. Sound can't be checked: the container has no
  audio device.

  `-Psexmod.devScene=companion` instead equips armor and weapons, makes her follow, puts an
  invulnerable husk next to her and then 12 blocks away, opens the equipment menu, downs her and
  saves `run/screenshots/companion-<step>.png`. Its steps count her own ticks, not server ticks.

  `-Psexmod.devGirl=<entity id>` (`ellie`, `bia`, `slime_girl`, `bee`, `luna`, `allie`) spawns
  that girl instead of Jenny; `allie` is summoned as by the lamp's second wish. Outside the
  companion preview a bed is always placed four blocks ahead. Once she waits at a bed (Ellie,
  Bia, Luna, Jenny's doggy, the slime bed) the hook moves the player next to her, which starts
  the scene. Other properties, all passed through by `runClient`:
  - `-Psexmod.devScene=talk>anal`: steps separated by `>` are picked one after another,
    whenever she offers the next one (Bia's talk menu). Once every step is picked the hook stops
    aiming the player and closes any menu left open.
  - `-Psexmod.devShots=150,300,...`: screenshot ticks (client ticks); it quits 100 ticks after
    the last one. `-Psexmod.devThird=<tick>` and `-Psexmod.devFront=<tick>` switch the camera.
    A screenshot on the same tick as the switch still shows the old view.
  - `-Psexmod.devFaster=<tick>`: sends the sneak input every 8 ticks for 160 ticks from then.
  - `-Psexmod.devScene=fly` sends her up into the air and back every 200 ticks (the Bee);
    `-Psexmod.devScene=tame` tames the Bee.
  Copy the world afresh before every run: the client saves it on exit, and a girl from the
  previous run is still there next time.

  Preview traps:
  - A fresh `run/options.txt` shows the accessibility onboarding screen, which blocks
    `--quickPlaySingleplayer`. Set `onboardAccessibility:false`. The hook logs the blocking
    screen as `[devScene] waiting ... screen ...`.
  - Chunks around the player can take hundreds of ticks to generate under software GL. Until
    then entities do not tick, do not move and do not sync equipment.
  - The GameTest world is on peaceful, so monsters vanish. The companion preview sets normal.
  - `setYRot` on the server player never reaches the client. Turn players with `teleportTo`
    and a rotation, as `beginScene` and `turnPartner` do. A preview hook that aims the client
    (`lookAt`) must stop before the server turns the partner, or the client sends its own
    rotation back and undoes the turn.

## Traps already found

- **GeckoLib render-state generics:**
  - GeckoLib 5 injects `GeoRenderState` into `EntityRenderState` at runtime only. Code that uses
    `LivingEntityRenderState` as GeckoLib's `R` does not compile.
  - Write layers generic in `R extends GeoRenderState` and attach them raw in the renderer (see
    `GirlRenderer`'s constructor).
  - Cast the render state to `GeoRenderState` to add data.
  - You cannot override `adjustModelBonesForRender` in `GirlRenderer`. Use a layer's
    `preRender` bone updater instead (see `OutfitBonesLayer`).
- **Bone snapshots exist only during the render pass.** Per-bone tasks run inside
  `renderPosed`, but the geometry is drawn later. Capture poses during the task and emit them
  later (`PartnerBodyLayer.collect`/`emit`).
- **Bone position listeners:**
  - GeckoLib reports a bone's position at its pivot. When walking bones yourself, call
    `translateToPivotPoint` before `RenderUtil.providePositionsToListeners`.
  - The listener's `worldPos` goes through float matrices and is off by up to a block far from
    0/0. Use `DataTickets.POSITION` plus `localPos` instead.
- **Hidden subtrees fire no listeners.** Bones under a hidden parent never fire position
  listeners in the main pass. `steve` is hidden, so its `Head2`/`boyCam` positions are taken
  in `PartnerBodyLayer`'s own walk.
- **First-person camera.** The real partner stands at the girl's origin, so the first-person
  camera is moved into the rig: to `boyCam` for actions with `useBoyCam`, otherwise to `Head2`
  plus 4.5 px. Jenny has no `boyCam`.
- **Model conventions:**
  - Every girl rig has a `steve` partner body with slim (`*ArmAlex`) and wide (`*ArmSteve`)
    arm bones.
  - Cubes that sample the skin's unused corner (u < 7, v < 3) use `partner_tint.png`.
  - `armor*` bones are hidden until the equipment rendering exists.
  - The girl models' UVs are in 64-unit space on 4096 px textures.
- **Old sound naming:** group `girls.jenny.huh`, index i → key `girls.jenny.huh.huh{i}`.
  `ModSounds` registers everything from `sounds.json`.
- **`relative_to`:** the Allie, Goblin and Galath animation files have
  `"relative_to": {"rotation": "entity"}`, which GeckoLib 5 reads as a string and ignores.
  `migrateLegacyAssets` rewrites it to `"relative_to": "entity"`. All legacy files bake now;
  `LegacyGeckoAssetsTest.PORTED` checks the ported girls' files.
- **Unit tests have no bound item components or tags** ("Components not bound yet"). Anything
  that makes an `ItemStack` or checks a tag is a GameTest.
- **GameTests, the world:** apart from the block under the test origin, the area around a
  test is air down to the ground several blocks below, and ground navigation drops a target to
  the first solid block below it. Tests that walk build their own floor (`EllieGameTests.bed`)
  and remove it again. Tests that place blocks others react to (beds reach 22 blocks) run in a
  batch of their own: `ModGameTests.test(name, ticks, batch, body)`. Batches are test
  environments and run one after another.
- **GameTests:** the runner force-loads only the chunks the one-block `empty` structure touches.
  A test placed next to a chunk border then had its entities in a chunk that never ticked
  (`tickCount` 0), so `companion_fights_for_master` failed about one run in four.
  `ModGameTests.test` now force-loads the chunks within 16 blocks of every test (the runner
  unforces them after the batch). Keep that wrapper for new tests.
- **Goals need their attributes:** `TemptGoal` crashes the mob's tick without `TEMPT_RANGE`.
- **Faithful quirks kept on purpose:**
  - Jenny's eyes only blink while idle.
  - Fast loops fall back to the slow loop one cycle after FASTER input stops. The client
    resends FASTER every 8 ticks while sneak is held.
- **Mod environment:**
  - Java 25.
  - NeoForge 26.1.2.130, GeckoLib `com.geckolib:geckolib-neoforge-26.1.2:5.5.3` (cloudsmith maven).
  - Minecraft 26.x uses official names (`Identifier`, `ValueInput`/`ValueOutput`,
    `GuiGraphicsExtractor` with `extract*` methods and ARGB colours).

## Companion systems

Done, server side (all covered by GameTests in `gametest/CompanionGameTests.java`):
- **Menu.** `BaseGirlEntity.options(player)` is final: companion commands first, then the girl's
  `sceneOptions(player)`. No master: `followme`. For the master: `stopfollowme`, `setnewhome`,
  `gohome` (only with a home in the same dimension) and `equipment`. Companion commands are free,
  need no partner and are handled in `BaseGirlEntity.runCompanionCommand`, after the usual
  `refusalFor` checks.
- **Busy.** `refusalFor` now accepts the companion actions (ATTACK, BOW, SIT, RIDE) as "free";
  DOWNED, THROW_PEARL and scenes are busy. Before a scene starts, `leaveCompanionPose` gets her
  off any mount and back to NULL.
- **Commands.** `followme` sets the master; `stopfollowme` clears it; `setnewhome` stores her
  `blockPosition()` (synced as `DATA_HOME`, saved as `Home` + `HomeDimension`); `gohome` releases
  her and plays THROW_PEARL. `throwpearl` fires `pearl` twice: the first is the throw (sound),
  the second (2.875 s) teleports her home and ends the action (`SceneTimings.occurrenceAt`).
  `equipment` opens `GirlEquipmentMenu` on the server.
- **Home default.** As in 1.12.2, a girl without a home takes the spot where she first ticks,
  so `gohome` is effectively always offered to the master.
- **Dialogue** after a server decision goes through `speak(key, args)`: a system chat line to
  players within 40 blocks. Keys come from `companionDialogue(line)` (Jenny: `followme`, `bye`,
  `bye2`; Ellie/Bia have their own `stopfollowme`/`gohome` keys, so override it for them).
- **Goals and attributes.** `CompanionGoal` at priority 1, `OpenDoorGoal`, `TemptGoal` (emerald,
  diamond, gold ingot, ender pearl, 0.67) and the stroll only while she has no master online.
  Attributes add `ATTACK_DAMAGE` 1, `ATTACK_SPEED` 4, `ATTACK_KNOCKBACK` 0 and `TEMPT_RANGE` 10.
  Drop chance 2.0 for all six equipment slots.
- **Downed.** `die` downs a girl with a master (health 1, DOWNED) unless the source bypasses
  invulnerability (`/kill`, the void). While downed, `hurtServer` ignores everything else and she
  takes no requests. `heal` to full health revives her. Losing her master also revives her.
  DOWNED is the one action that is saved (`Downed`).
- **Regeneration** every 80 ticks while hurt: +1 without a master; with one, +4 (or +1 with a
  monster within 7 blocks) plus as many heart particles.
- **Jenny's animations.** ATTACK plays `attack{count % 3}` on both sides (`animationFor`), and
  the action controller resets when the count changes. The movement controller picks
  run/fastwalk/walk from her client position delta (`RUN_SPEED` 0.17, `FAST_WALK_SPEED` 0.09
  blocks per tick, estimated from vanilla mob movement, not measured).
- **Equipment rules.** Armor slots take only items that give armor in that slot (1.12.2 took
  only `ItemArmor`): no elytra, pumpkins or heads.

Done, client side:
- **`GirlEquipmentScreen`** draws `girlinventory.png` (u33 v16, 176×114, no labels), registered
  in `RegisterMenuScreensEvent`.
- **`ArmorLayer`** (replaced `OutfitBonesLayer`) hides every `armor*` bone in the main pass and
  draws the worn slots' bones in per-bone tasks through `RigCubes` (the capture/emit helper
  shared with `PartnerBodyLayer`). Per-girl bone groups live in `ArmorBones` (Jenny's from
  1.12.2 `JennyNpcModel`); a slot's flesh group is hidden only if the current model has armor
  bones for it, so the nude model (which has none) keeps her body whole.
- **Armor texture bands run along U, not V** (the old plan was wrong): diamond and anything
  else at the bones' own UVs, gold +72 px, iron +144, chainmail +216, leather +288 tinted with
  `DYED_COLOR` (default `DyedItemColor.LEATHER_COLOR`). 1.12.2 drew chainmail with the iron
  band; the texture has a chainmail band, so it is used.
- **`WeaponLayer`** (`BlockAndItemGeoLayer` on bone `weapon`): attack mode 1 the main hand, 2 the
  bow; X 140° for bows and slashes, the stab (`attack0`) translated (0, -0.03, -0.2) and X 50°.
- **Idle look:** `CompanionGoal` holds the LOOK flag, so while idle it looks at the master itself.

Checked by hand with `-Psexmod.devScene=companion` (see "How to check things"): armor of every
material band but iron (gold helmet, chainmail chest, dyed leather legs, diamond boots), the
sword during melee, the bow during the shot, the equipment screen with all six slots filled,
the companion following, fighting a dummy (melee, then bow from 12 blocks, then chasing), coming
back, going down and regenerating. Not checked: iron armor on the model, the bow's pull
animation (not ported: 1.12.2 faked the item use count), the run animation threshold, sounds.

## After companions

1. The other NPC girls. Done: Ellie, Bia, the slime girl, Bee, Luna, Allie (`<Name>Entity`,
   `<Name>GameTests`). Manglelie is not ported (see `CONTENT-EXCLUSIONS.md`).
   Each has a `docs/characters/<name>.md` reference (animations, keyframes, dialogue, sounds,
   bone groups, quirks).
   - The pattern is `BiaEntity` / `BeeGirlEntity`: an `AnimTable` (action -> animation), options,
     a `nextAfter` graph, `actionLength` (input loops return empty), `slowFor`, `onSceneInput`
     and `onKeyframe` (a port of the 1.12.2 sound listener; state changes stay on the server).
   - Bed scenes: `leadToBed(partner, poses, firstAction)` finds the nearest free sit pose with
     `BedSearch`, walks her there, seats her with physics off and starts the action. Poses come
     from each girl's 1.12.2 bed code: `BED_END` (Ellie), `BED_EDGE` and `BED_EDGE_ALONG` (Bia),
     `BED_EDGE` also for Luna and Jenny's doggy. `stepForward` moves a seated girl onto the bed.
   - The partner joins a waiting bed scene with `partnerJoined(distance, delayTicks)`.
   - A menu step inside a scene (Bia's talk -> anal/doggy): `partnerMenuDuring(action)` lets the
     partner (only) through `refusalFor`, opens the menu on the partner's client when that action
     starts, and `sceneOptions` returns the choices while `isInScene()`.
   - To act on an action's last tick instead of `nextAfter`, use `isLastTick` (a `*Done`
     keyframe is the last tick, so `isKeyframe(..., "xDone")` never fires).
   - Per-state bone hiding: override `hiddenBones()` (`HiddenBonesLayer`).
   - Companion hooks: `isCompanionType()` (slime: never; bee: once tame), `fightsAndRides()`,
     `hasEquipment()`, `companionDialogue`, `companionSound`, `onArriveHome`, `chatLine`.
   - Flying girls (Bee): `FlyingMoveControl` + `FlyingPathNavigation`; the door goal is only
     added for ground navigation.
   - Turn the partner with `turnPartner(yaw, pitch)` when a scene starts, where 1.12.2 set
     `rotationYaw`. The first-person camera uses the partner's own rotation. Check the yaw in the
     preview: the camera sits at the rig's `Head2`, and when that is in front of her (the
     `pov` in the `[devScene]` lines lies along her heading) the partner faces her heading
     reversed (180), even where the animation turns her round (Allie's reverse cowgirl).
   - A loop with variants uses `DATA_VARIANT`, re-rolled on the server. An input loop whose
     variant changes each cycle (Luna's `TOUCH_BOOBS_SLOW`) keeps its animation length, re-rolls
     on `isLastTick` and calls `restartActionTimer()`.
   - The GameTest mock player is always creative (`isCreative()` is hard-wired), so it never
     pays. Check prices with `GirlOption.takePrice` on its inventory (`LunaGameTests.fishPrices`).
   - Game-bus listeners (Luna's creeper goal) are added in `ModRegistries.register`.
   - Spawn eggs: recolour Jenny's egg texture with the 1.12.2 egg colours
     (`registerSpawnEntity` in the legacy `ModEntities`); add the girl's folder to
     `LegacyGeckoAssetsTest.PORTED`.
   - A girl whose scene is offered from the start (Allie): `beginScene` at once and open the
     menu with `partnerMenuDuring` on her waiting action; she discards herself when the scene
     ends (`noSave()` on her entity type).
   - Per-girl render size: override `renderScale(partialTick)`; `ScaleLayer` applies it to the
     rig's top-level bones (GirlRenderer cannot override GeckoLib's generic scale method).
   - GeckoLib items (the lamp): implement `GeoItem`, hand a `GeoRenderProvider` over from the
     client (`AlliesLampItem.renderProvider`, set in `FapcraftClient`), and point the item
     definition at `{"type": "minecraft:special", "model": {"type": "geckolib:geckolib"}}`.
   - Timed item use (the lamp's rub) is vanilla item use: `getUseDuration` and
     `finishUsingItem`, so the server times it.
   - Galath (`GalathEntity`) runs her own state machine in `customServerAiStep` instead of
     `CompanionGoal`. Mock players are creative, so tests give her a target with `setFightTarget`.
   - A player drawn in a rig outside a scene (riding Galath): override `riggedPlayer()`.
   - Geometry 1.12.2 built from marker bones (Galath's wings): `GalathLayer` records the markers'
     poses in one per-bone task and emits quads from them, like `RigCubes`.
   - Set head and body yaw after `snapTo`, or the client shows her turned to yaw 0.
   - 26.1 loads every file under `data/<ns>/loot_modifiers/`; there is no index file.
   - Preview Galath with `-Psexmod.devScene=galath-tour`.
2. Goblins: done, without scenes (`CONTENT-EXCLUSIONS.md`).
   - `GoblinEntity` has roles (FREE, QUEEN, GUARD, THIEF) and runs its own goals. Her look is packed
     into `DATA_VARIANT` (`GoblinLook`).
   - GeckoLib cannot tint single bones: `GoblinLayer` skips the body in the main pass and emits it
     again, sorted by colour.
   - A girl drawn on a player (the shoulder): override `attachedTo()`; `GirlRenderer` then draws
     her at that player's position. An item in her hand outside fights: `shownItem()`.
   - `GoblinLairFeature` (`ModFeatures`, `data/sexmod/worldgen`, a biome modifier) looks for a cave
     floor at y bottom+8..60 in half of the chunks and places the 1.12.2 template. 26.1 reads the
     old `.nbt` files as they are (copied to `data/sexmod/structure`).
   - GameTests: neighbours in a batch are about 6 blocks apart, so discard only your own entities,
     and keep things that fly close by (further chunks may not tick yet).
   - Preview with `-Psexmod.devScene=goblin-tour`.
   Kobolds: done, without scenes (`CONTENT-EXCLUSIONS.md`).
   - `tribe/Tribes` is one `SavedData` per dimension; `Tribe` holds the members, leader, master, beds,
     chests, jobs and enemies. A kobold only saves her tribe's id and joins when she first ticks, so
     world generation just spawns entities. Every tribe is ticked every 10 ticks.
   - `TribeTask` keeps no progress: what is left is read from the world. `KoboldGoal` is the whole AI,
     a list of things to do where the first match wins.
   - The staff sends only a command id (`StaffCommandPayload`); the server ray traces from the player.
     `TribeInfoPayload` goes to whoever holds a staff, about their own tribe only, and only if their
     connection knows it (`hasChannel`; GameTest players do not).
   - Client boxes are `Gizmos`, called from `ClientTickEvent.Post` (`ClientTribe`).
   - GameTests: rival tribes fight, so each test has its own batch. The test runner puts a barrier at
     (0, 1, 0) before the body runs.
   - Changed from 1.12.2: a campfire instead of burning netherrack in the ground, 10 health for all,
     a faster walk, no slurs in what they say, the tribe gives up a tree or tunnel nobody can reach.
   - Preview with `-Psexmod.devScene=kobold-tour`. Entities spawned right after login can be unloaded
     and loaded again as new objects: look them up each tick.
3. World: done.
   - `GirlHouseStructure` (type `sexmod:girl_house`) is one structure per girl in
     `data/sexmod/worldgen/structure`, each with its own `structure_set`, because Bia's birch
     forests are too rare for a shared grid. Spacing roughly follows 1.12.2's distances (62 and 156
     **chunks**, not blocks as `docs/` says). The template's lowest layer replaces the ground.
   - `GirlHousePiece` ignores the entities saved in the templates and spawns the girl itself.
   - `NaturalSpawns`: girls are persistent and do not count for the mob cap, so the slime girl and
     Bee only appear 96 blocks away from the next of their kind. Galath replaces a naturally
     spawned wither skeleton or blaze once per 1000 blocks (`galath_sightings` saved data).
   - `ModConfig.WORLD_GENERATION` turns off houses, lairs and wild tribes. `shouldLoadOtherSkins`
     is not ported; `allowFlying` is `playerFormFlying`.
   - Skipped: the winchester (no logic in 1.12.2), the secret map (only a name), the
     non-spreading fire (nothing in the port uses it), `/futa` and the developer commands.
   - Preview with `-Psexmod.devScene=house-tour`. Worldgen tests can run a real
     `NoiseBasedChunkGenerator` in the flat GameTest world, in parallel (`WorldGameTests.places`).
   Luna's fishing and the slime girl's hopping: done.
   - `LunaFishingGoal` finds the water and the spot, `LunaEntity` runs the actions, `LunaHookEntity`
     is the float (never hooks players or animals, unlike 1.12.2) and rolls the loot. The rod is
     synced data, not an equipment slot; her menu is `ModMenus.LUNA_EQUIPMENT` with a seventh slot.
   - A goal with `requiresUpdateEveryTick` still ticks once after its condition ends: check it in `tick`.
   - Template blocks that cross a chunk border: `GirlHousePiece.connect` explains why the known-shape
     flag is set and shapes are joined afterwards.
   - Preview with `-Psexmod.devScene=idle-tour`.
4. Player forms and the horny potion: done.
   - A form is a synced, saved attachment on the player (`ModAttachments.FORM`, `form.PlayerForm`).
     `client.ClientForms` keeps a girl per transformed player that is in no level, copies the player to
     her every tick and draws her from `RenderPlayerEvent.Pre`. Add a girl by adding a `FormType`.
   - `PlayerForms.pick` works once per potion (`FormState.mayPick`); the client cannot change form alone.
   - `FormScenes`: ask, then the other player's own answer. Then a girl entity stands in for the
     transformed player (`BaseGirlEntity.playForm`, `startFormScene`), so the NPC scene code runs
     unchanged. She is never saved and discards herself when the scene ends or her player is gone.
     Girls whose scene starts behind a second menu override `startFormScene` (Bia, Allie), so exactly
     the agreed scene starts.
   - Mock players are not ticked by the server: GameTests call `player.doTick()`.
   - Preview with `-Psexmod.devScene=form-tour`.
5. The girl wand, custom parts and the guide book: done.
   - `custom.GirlDesign` is what the wand edits and the model code. `custom.GirlEditing` checks the wand,
     distance, owner and scene on the server; the editor (`GirlEditorScreen`) works on a copy and sends
     one `EditGirlPayload`.
   - Girls keep part ids only (`DATA_PARTS`, `PlayerForm.parts`). `client.GirlParts` reads the definitions
     from resource packs, `PartsLayer` draws them. Format: `CUSTOM-PARTS.md`.
   - `isCreative()` is always true for GameTest's mock players; `hasInfiniteMaterials()` follows their game mode.
   - Replaced by resource packs: `sexmod/custom_models`, `/reloadcustommodels` (F3+T), files sent by a
     server and `/whitelistserver` (vanilla server packs ask first), the reskin browser. Not ported: `/models`,
     which downloaded a third-party archive, and `sexmod/player_skin` (the partner body uses the player's own skin).
   - `GuideBook.VERSION` hands the book out again when raised; its pages are `guide.sexmod.<n>`.
   - Preview with `-Psexmod.devScene=wand-tour`, after `cp -r examples/girl-parts run/resourcepacks/`.

Nothing on this list is left. `HANDOFF.md` has the known open points.

Keep the `README.md` status sections and this file current at each milestone.
