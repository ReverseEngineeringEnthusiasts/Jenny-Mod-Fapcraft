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
- **Broken animation files:** the Allie, Goblin and Galath animation files fail in GeckoLib 5:
  `"relative_to": {"rotation": "entity"}` must become a string. Fix this in
  `migrateLegacyAssets` before porting those girls. `LegacyGeckoAssetsTest.PORTED` checks that
  a girl's files bake.
- **Faithful quirks kept on purpose:**
  - Jenny's eyes only blink while idle.
  - Fast loops fall back to the slow loop one cycle after FASTER input stops. The client
    resends FASTER every 8 ticks while sneak is held.
- **Mod environment:**
  - Java 25.
  - NeoForge 26.1.2.130, GeckoLib `com.geckolib:geckolib-neoforge-26.1.2:5.5.3` (cloudsmith maven).
  - Minecraft 26.x uses official names (`Identifier`, `ValueInput`/`ValueOutput`,
    `GuiGraphicsExtractor` with `extract*` methods and ARGB colours).

## Companion systems: where it stopped

Done (commit "Start companion systems"):
- `entity/GirlEquipment`: weapon → MAINHAND, bow → OFFHAND, plus the four armor slots, with the
  1.12.2 item rules.
- `menu/GirlEquipmentMenu` and `registry/ModMenus`: 6 slots at the old `girlinventory.png`
  positions. The server menu edits her equipment directly. `stillValid` requires the master
  within 8 blocks.
- `entity/CompanionGoal`: port of `GirlFollowGoal` (IDLE / FOLLOW / ATTACK / RIDE / DOWNED,
  melee via `doHurtTarget`, bow shots, teleport beyond follow range). **Not registered yet.**
- `BaseGirlEntity`: `DATA_ATTACK_MODE`, `DATA_ATTACK_COUNT`, `getMasterPlayer`,
  `isCompanionFree`, `isDowned`, `startAttackAnimation`.

To do, in order:
1. **Menu options.** Make `BaseGirlEntity.options(player)` final: companion options first, then
   an abstract `sceneOptions(player)` (rename Jenny's `options`). Companion options are free and
   need no partner:
   - With no master: `followme`.
   - For the master: `stopfollowme`, `setnewhome`, `gohome` (only once a home is set) and
     `equipment`.

   In `handleActionRequest`, handle these ids in the base class instead of `startOption`.
   Labels already exist as `action.names.*`.
2. **What each command does:**
   - `followme` sets the master and says `<girl>.dialogue.followme` with the player's name.
   - `stopfollowme` clears the master and says `bye`.
   - `setnewhome` stores the girl's `blockPosition()`. Save it as `Home` (long) in
     `addAdditionalSaveData`.
   - `gohome` plays `THROW_PEARL`. At the `pearl` keyframe tick (server, via `isKeyframe`) she
     teleports home and the master is cleared; she says `bye2`.
   - `equipment` calls `player.openMenu(new SimpleMenuProvider((id, inv, p) -> GirlEquipmentMenu.server(id, inv, this), getDisplayName()))`.
3. **Goals:**
   - Register `CompanionGoal` at priority 1.
   - Add a `TemptGoal` for emerald, diamond, gold ingot and ender pearl at speed ~0.67.
   - Add `OpenDoorGoal` (call `setCanOpenDoors` on the ground navigation).
   - The stroll goal runs only while `getMasterPlayer() == null`.
   - Attributes: `ATTACK_DAMAGE` 1, `ATTACK_SPEED` 4, `ATTACK_KNOCKBACK`.
   - In the constructor, call `setDropChance(slot, 2.0F)` for all six slots so equipment always
     drops on death.
4. **Downed state and regeneration:**
   - Override `die`: while she has a master and is not downed, set health 1 and action `DOWNED`
     instead of dying.
   - While downed, `hurtServer` returns false unless the source is in
     `DamageTypeTags.BYPASSES_INVULNERABILITY`.
   - At full health she revives (action NULL).
   - Regeneration every 80 ticks when hurt: +1 without a master; +4 with one, or +1 with heart
     particles when a monster is within 7 blocks.
5. **Jenny's animations:**
   - `ATTACK` uses `attack{count % 3}`; force-reset the controller when `getAttackCount()`
     changes.
   - Other mappings: `BOW` → `bowcharge`, `THROW_PEARL` → `throwpearl`, `DOWNED`, `SIT` and
     `RIDE`.
   - Add `RUN` to the movement controller for horizontal speed above ~0.3 blocks per tick.
6. **Client:**
   - **`GirlEquipmentScreen`** (`AbstractContainerScreen`): blit `girlinventory.png` u33 v16,
     176×114, image height 114, no labels. Register it in `RegisterMenuScreensEvent`.
   - **Armor layer** (replaces `OutfitBonesLayer`). For each slot with armor, show the armor
     bones and hide the matching flesh group. Jenny's groups (from 1.12.2 `JennyNpcModel`):

     | Slot | Armor bones | Flesh group hidden while worn |
     |---|---|---|
     | Head | armorHelmet | — |
     | Chest | armorShoulderR/L, armorChest, armorBoobs | boobsFlesh, upperBodyL/R |
     | Legs | armorBootyR/L, armorPantsLowL/R, armorPantsUpR/L, armorHip | fleshL/R, vagina, curvesL/R, kneeL/R |
     | Feet | armorShoesL/R | — |

     Draw the armor cubes like `PartnerBodyLayer` does, with the girl's texture and a V offset
     by material in 4096 px rows: diamond and anything else +0, gold +72, iron/chain +144,
     leather +288 tinted with `DYED_COLOR` (default `DyedItemColor.LEATHER_COLOR`). Factor the
     cube capture and emit out of `PartnerBodyLayer` into a shared helper first.
   - **Weapon layer** (`BlockAndItemGeoLayer` on bone `weapon`):
     - attack mode 1 shows the main hand, attack mode 2 the off-hand bow;
     - rotate X 140° for bows and slashes;
     - for attack variant 0 (stab), translate (0, -0.03, -0.2), then rotate X 50°.
7. **Tests:**
   - GameTests: follow command and ownership; others cannot open her equipment;
     `stopfollowme` releases her; `setnewhome`/`gohome` teleports; downed instead of death;
     revive on heal.
   - A unit test for the `GirlEquipment.accepts` rules.
   - Check the rendering with the Xvfb preview.

## After companions

1. The other NPC girls: Ellie, Bia, the slime girl, Bee, Luna, Allie, Manglelie and the cat
   girl. Each has a `docs/characters/<name>.md` reference (animations, keyframes, dialogue,
   sounds, bone groups, quirks).
   - The pattern is `JennyEntity`: an animation table, options, a `nextAfter` graph, `slowFor`
     and `onKeyframe`.
   - Bia and Luna need the bed search; doggy needs it too. Jenny currently starts doggy in
     place.
   - Fix `relative_to` first for Allie.
2. Goblin (queen, lair, throw), the Kobold tribes (`docs/systems/tribe-system.md`) and Galath.
3. Items, the sex fire block, the horny potion (it skips payment), world generation
   (`docs/systems/worldgen-config.md`; the old `.nbt` structures are in the 1.12.2 assets),
   loot, commands (`docs/systems/commands.md`) and the `sexmod.json` config.
4. Player-girl forms, the NPC editor wand and custom models (`docs/systems/custom-models.md`),
   and the guide book.

Keep the `README.md` status sections and this file current at each milestone.
