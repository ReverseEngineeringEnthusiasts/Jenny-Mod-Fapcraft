# Handoff: where the port stands and how to continue

Last updated: 2026-12-14, after porting Luna and Allie.

## State

- Branch `claude/pensive-albattani-698d3f` (the earlier work was merged to `master` in #6).
- `./gradlew build` passes, and `./gradlew runGameTestServer` reports "All 58 required tests
  passed" (57 mod GameTests + 1 external).
- Ported girls: Jenny, Ellie, Bia, the slime girl (`sexmod:slime_girl`), Bee (`sexmod:bee`),
  Luna (`sexmod:luna`). Each has a spawn egg in the Spawn Eggs tab. Allie (`sexmod:allie`) is
  summoned with her lamp (`sexmod:allies_lamp`, Tools tab), as in 1.12.2.
- Not checked in the preview client: Bia, the slime girl, Bee, Luna and Allie. Their server logic is covered
  by GameTests, and their GeckoLib files bake (`LegacyGeckoAssetsTest`). Nothing else about them
  has been looked at: rendering, camera angles, bone hiding, sounds or the Bee's flight.
- Left to port: Kobold tribes, Goblin and Galath (only the
  content `CONTENT-EXCLUSIONS.md` allows), then items, world generation, commands and config.
- The agreed plan: **port every character first, then test each one in the Xvfb preview and fix
  what is wrong.**

## Prompt for the next Claude Code session

Copy everything below into a new session on this repository.

---

You are continuing the NeoForge 26.1.2 port of Fapcraft in `neoforge/`. This is an adults-only
mod. `src/` is the 1.12.2 reference.

Before you change anything, read these files:
- `CLAUDE.md`
- `neoforge/HANDOFF.md`
- `neoforge/PORTING.md`, especially "After companions", which describes the per-girl pattern and
  the base hooks
- `neoforge/README.md`, the "Status" section
- `neoforge/CONTENT-EXCLUSIONS.md`

Follow the rules in `CLAUDE.md`:
- The server decides everything.
- Add a GameTest for every request path, refusals included.
- Run `cd neoforge && ./gradlew build && ./gradlew runGameTestServer` before each commit.
- Never run a server with `eula=true`.
- Keep `neoforge/README.md` and `neoforge/PORTING.md` current at each milestone.

Content rule: port only scenes the player picks from a menu, between willing adults who can
stop. Leave out everything `CONTENT-EXCLUSIONS.md` excludes. Do not port the entries marked
"needs a decision" until the owner decides. Record anything new you leave out or redesign in
`CONTENT-EXCLUSIONS.md`.

The task has two phases. Do them in this order:

1. **Port the remaining characters, one commit each.**
   1. **Luna (the cat girl).** Read `docs/characters/luna.md` and the 1.12.2 `LunaEntity`. Her
      assets are in the `cat/` folders.
   2. **Allie.** First make GeckoLib 5 accept the `"relative_to": {"rotation": "entity"}`
      animation format. Do this in `MigrateLegacyAssets` (`buildSrc` / `build.gradle`), not by
      editing `src/`. Then port her and her lamp.
   3. **Kobold tribes** (`docs/systems/tribe-system.md`). Check in the preview that kobolds read
      as adults before you port their scenes.
   4. **Goblin.** Do not port the queen's breeding ambush. The thief's offer needs a decision.
   5. **Galath.** Port only the parts that are not excluded. Her taming needs a decision.

   For each character:
   - Copy the pattern of `BiaEntity` and `BeeGirlEntity` (`AnimTable`, `nextAfter`,
     `actionLength`, `slowFor`, `onSceneInput`, `onKeyframe`).
   - Write a `<Name>GameTests` class and register it in `ModGameTests`.
   - Add a spawn egg: recolour Jenny's egg texture with the 1.12.2 egg colours
     (a few lines of PIL: map Jenny's base/outline/spot colours).
   - Register the entity and its attributes in `ModEntities`, and the renderer in
     `FapcraftClient`.
   - Add an `ArmorBones` entry for her.
   - Add her folder to `LegacyGeckoAssetsTest.PORTED`.
   - Add any new lang keys to `neoforge/src/main/lang/en_us.json`.
2. **Test and fix each girl in the preview.** Run the Xvfb dev client: `runClient` with
   `-Psexmod.devGirl=<girl>` and `-Psexmod.devScene=<option>`. `PORTING.md`, "How to check
   things", has the details. For every girl, check:
   - her model, textures and armor;
   - per-state bone hiding (the slime bed, the Bee's chest);
   - her animations and the first-person camera in each scene. The `turnPartner` yaw and pitch
     values for Bia, the slime girl and Bee were never looked at;
   - the Bee's flying;
   - Jenny's doggy bed search, which is still missing.
   Fix what is wrong, and record what you checked in `neoforge/README.md`.

Commit on the designated branch with the required trailer, and push. Open a pull request only
when asked.

---

## Known open points

- Allie: her lamp is not in chest loot yet (1.12.2: mineshaft, desert pyramid, dungeon, woodland
  mansion, weight 5). She has no player form. Her `turnPartner` values (deepthroat 180/30,
  reverse cowgirl 0/30) and the shrink speed (0.03 per tick; 1.12.2 shrank 0.01 per frame) were
  not looked at. 1.12.2 used a wish even when she panicked over sand; the port does the same.

- Luna, not ported: her idle fishing (the `luna_hook` entity, `LunaRodItem`, the rod slot in her
  equipment menu, the catch she eats or throws away; actions `FISHING_*`). Her default iron axe
  is not given either (no port girl gets 1.12.2's starting weapon yet). Her `turnPartner(180, 0)`
  for the sitting scene follows 1.12.2's yaw; the pitch is a guess.

- Slime girl, not ported: her pregnancy, the wild slime it produces and its growing up into a
  new slime girl, and her hopping (she walks with the player-form walk animation).
- Natural spawns: none yet, for any girl (1.12.2 spawned the slime girl in swamps and Bee in
  forests). There is no world generation.
- Bee: 1.12.2 ran a coin flip after the scene and kept the flag. The port does the same. A tame
  bee cannot become wild again.
- Bia's `BED_EDGE_ALONG` poses need the bed to continue past the block she lies on. That is an
  approximation of 1.12.2's `canPlaceStructure` check.
- The `endScene` step-out position for seated girls was tuned for Ellie. After Bia's
  `stepForward` onto the bed it may put the partner on the bed. Check this in the preview.
- There is no CI for the port, and nothing has run on a multiplayer server.
