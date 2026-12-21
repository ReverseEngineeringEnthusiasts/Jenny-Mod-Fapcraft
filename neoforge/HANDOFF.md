# Handoff: where the port stands and how to continue

Last updated: 2026-12-21, after chest loot and Galath.

## State

- Branch `claude/great-cori-m3qb8z`.
- `./gradlew build runGameTestServer` reports "All 74 required tests passed" (73 mod GameTests +
  1 external).
- Ported girls: Jenny, Ellie, Bia, the slime girl (`sexmod:slime_girl`), Bee (`sexmod:bee`),
  Luna (`sexmod:luna`). Each has a spawn egg in the Spawn Eggs tab. Allie (`sexmod:allie`) is
  summoned with her lamp (`sexmod:allies_lamp`, Tools tab), as in 1.12.2.
- Every ported girl's scenes were run in the Xvfb preview; `README.md` lists what was checked
  and what was not. Fixes from that pass: Allie's reverse cowgirl turned the partner the wrong
  way; Jenny's doggy now walks to a bed first (it started in place). The preview hook gained
  `devGirl` for every girl, multi-step options (`talk>anal`), shot/camera/faster ticks, and the
  `fly` and `tame` modes (`PORTING.md`, "How to check things").
- Galath (`sexmod:galath`) is a wild boss with a coin and no scenes.
- Not started: goblins, kobold tribes, and everything under "What is left" below.

## Decisions made (December 2026)

Kobolds are ported without scenes and without player-fathered eggs. A caught goblin thief only gives
the item back. Galath is befriended with a gift after the fight and has no scenes. Details in
`CONTENT-EXCLUSIONS.md`.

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
stop. Leave out everything `CONTENT-EXCLUSIONS.md` excludes. Record anything new you leave out or redesign in
`CONTENT-EXCLUSIONS.md`.

What is left, in this order, one commit per milestone, with GameTests and a preview of each new
character:

1. **Goblins** without scenes: the theft, the chase, giving the item back, carrying and throwing,
   the queen and her lair (world generation, `/locatenearestgoblinlair`).
2. **Kobold tribes** without scenes: tribe egg, leader, tasks, combat, Dragon Staff.
3. **World**: girl houses, natural spawns (slime girl in swamps, Bee in forests, Galath in place of
   some wither skeletons and blazes), the config, commands and the remaining items.
4. **Gaps**: Luna's fishing, the slime girl's hopping.
5. **Player forms**, custom models, the NPC editor wand and the guide book.

Commit on the designated branch with the required trailer, and push. Open a pull request only
when asked.

---

## Known open points

- Galath: no natural spawning yet. She keeps the diamonds if the player walks off before she hands
  over the coin. 1.12.2 built an obsidian raft when she was knocked out over water; she floats up.
- Allie: she has no player form. Her `turnPartner` values were checked in the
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
