# Handoff: where the port stands and how to continue

Last updated: 2026-12-14, after porting Luna and Allie and checking every girl in the preview.

## State

- Branch `claude/pensive-albattani-698d3f` (the earlier work was merged to `master` in #6).
- `./gradlew build` passes, and `./gradlew runGameTestServer` reports "All 60 required tests
  passed" (59 mod GameTests + 1 external).
- Ported girls: Jenny, Ellie, Bia, the slime girl (`sexmod:slime_girl`), Bee (`sexmod:bee`),
  Luna (`sexmod:luna`). Each has a spawn egg in the Spawn Eggs tab. Allie (`sexmod:allie`) is
  summoned with her lamp (`sexmod:allies_lamp`, Tools tab), as in 1.12.2.
- Every ported girl's scenes were run in the Xvfb preview; `README.md` lists what was checked
  and what was not. Fixes from that pass: Allie's reverse cowgirl turned the partner the wrong
  way; Jenny's doggy now walks to a bed first (it started in place). The preview hook gained
  `devGirl` for every girl, multi-step options (`talk>anal`), shot/camera/faster ticks, and the
  `fly` and `tame` modes (`PORTING.md`, "How to check things").
- Not ported, waiting for the owner (see "Decisions needed" below): the kobold scenes, the
  goblin thief's offer, Galath's taming and her tamed scenes. Nothing of the Kobold tribes,
  Goblin or Galath is ported yet, not even their non-sexual parts.

## Decisions needed from the owner

1. **Kobolds** (`CONTENT-EXCLUSIONS.md`, Kobold rows): the mating press rewards an egg that
   hatches 10 minutes later into a new kobold that already offers the full scene menu to the
   player who fathered it. Options: port the scenes without the egg; keep eggs but make the
   hatched kobold non-sexual (or drop eggs); or leave kobold scenes out. Their size also still
   has to be checked in the preview before any scene is ported.
2. **Goblin thief**: a caught thief offers sex instead of returning the item. Port it as an
   opt-in menu choice, or leave it out? The queen's ambush stays excluded either way, so
   without this the goblins have no scenes at all.
3. **Galath**: 1.12.2 made the player her master by defeating and "corrupting" her (excluded).
   She needs a new way to be befriended before any tamed content, and her tamed `anal` scene
   (it plays the `corrupt_*` animations) needs a decision too.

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

The previous session ported Luna and Allie and checked every ported girl in the preview.
What is left needs the owner's decisions (`neoforge/HANDOFF.md`, "Decisions needed"). Ask the
owner about them first if they have not answered yet. Then, in this order:

1. **Non-sexual parts that need no decision**, one commit each, with GameTests:
   - Galath as a wild boss: her flight AI and attacks (`GalathFlightData` without `RAPE`), her
     coin item and loot, without the pounce, the knock-out "corrupt" scene or Manglelie.
   - Goblins without scenes: the thief stealing and running, being caught and giving the item
     back, the lair worldgen without the queen's ambush.
   - Allie's lamp in chest loot (mineshaft, desert pyramid, dungeon, woodland mansion, weight 5).
2. **The characters the owner has decided on**, following the per-girl pattern in `PORTING.md`
   (`AnimTable`, `nextAfter`, `<Name>GameTests`, spawn egg, `ModEntities`, `FapcraftClient`,
   `ArmorBones`, `LegacyGeckoAssetsTest.PORTED`, lang keys). Check kobolds and goblins read as
   adults in the preview (`-Psexmod.devGirl=<id>`) before porting any of their scenes.
3. **Preview** each new character as `README.md` describes for the others, and record what you
   checked. Still unchecked from the last pass: sounds, Luna's head pat and walk/run switch,
   Allie's rich wish, lamp in hand and shrinking, Bia's head pat, the slime girl's blowjob and
   the Bee's chest close up.

Commit on the designated branch with the required trailer, and push. Open a pull request only
when asked.

---

## Known open points

- Allie: her lamp is not in chest loot yet (1.12.2: mineshaft, desert pyramid, dungeon, woodland
  mansion, weight 5). She has no player form. Her `turnPartner` values were checked in the
  preview (deepthroat 180/30, reverse cowgirl now 180/20); the shrink speed (0.03 per tick;
  1.12.2 shrank 0.01 per frame) was not. 1.12.2 used a wish even when she panicked over sand; the port does the same.

- Luna, not ported: her idle fishing (the `luna_hook` entity, `LunaRodItem`, the rod slot in her
  equipment menu, the catch she eats or throws away; actions `FISHING_*`). Her default iron axe
  is not given either (no port girl gets 1.12.2's starting weapon yet). Her `turnPartner(180, 0)`
  for the sitting scene follows 1.12.2's yaw; the pitch 0 looked right in the preview.

- Slime girl, not ported: her pregnancy, the wild slime it produces and its growing up into a
  new slime girl, and her hopping (she walks with the player-form walk animation).
- Natural spawns: none yet, for any girl (1.12.2 spawned the slime girl in swamps and Bee in
  forests). There is no world generation.
- Bee: 1.12.2 ran a coin flip after the scene and kept the flag. The port does the same. A tame
  bee cannot become wild again.
- Bia's `BED_EDGE_ALONG` poses need the bed to continue past the block she lies on. That is an
  approximation of 1.12.2's `canPlaceStructure` check.
- The `endScene` step-out position for seated girls was tuned for Ellie. After Bia's
  `stepForward` onto the bed it may put the partner on the bed. Not yet checked in the preview
  (the preview never leaves a scene).
- Jenny's doggy undresses her when she climbs on the bed (1.12.2 made her strip first, which
  also kept her undressed). The 1.12.2 join distance was 0.5 blocks; the port uses 1, like the
  slime girl.
- The slime girl's doggy keeps 1.12.2's pitch 60; the partner's own shoulders fill much of the
  first-person view at that angle.
- There is no CI for the port, and nothing has run on a multiplayer server.
