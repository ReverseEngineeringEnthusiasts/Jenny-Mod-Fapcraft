# Fapcraft: notes for Claude

This repository has two parts. `src/` is the deobfuscated 1.12.2 Forge mod: the reference,
whose assets are also shared. `neoforge/` is the in-progress port to Minecraft 26.1.2,
NeoForge and GeckoLib 5. Adults-only content.

Before working on the port, read:
- `neoforge/HANDOFF.md`: current status, open points and the prompt for continuing the work.
- `neoforge/PORTING.md`: design rules, known traps, what is half done and the order of
  remaining work.
- `neoforge/README.md`: what is ported, how to build, test and preview.
- `docs/systems/*.md` and `docs/characters/*.md`: reference for every 1.12.2 system and
  character.

Rules:
- The server decides everything. Clients send only option ids and scene inputs, and every
  request is validated on the server. Never port a 1.12.2 packet that trusts client state.
- Do not edit `src/` except to fix legacy assets that the port converts at build time.
- Keep `banner.txt` and the README's license section and attribution (GPLv3 section 7 terms).
- Before committing: `cd neoforge && ./gradlew build && ./gradlew runGameTestServer`. Add a
  GameTest for each new server request path.
- Never run a server with `eula=true`. Use `runGameTestServer`, or the Xvfb dev preview, instead.
- Keep `neoforge/README.md` (status) and `neoforge/PORTING.md` current at each milestone.
