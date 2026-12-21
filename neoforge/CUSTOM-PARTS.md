# Custom parts and new skins

Hats, outfits and new looks for the girls are ordinary **resource packs**. Nothing goes into a mod
folder, and a server can offer a pack the vanilla way (`resource-pack` in `server.properties`), which
asks the player first. `examples/girl-parts` is a working pack: copy it to `resourcepacks`, turn it
on, and use a girl wand on a girl.

## A part

`assets/<namespace>/girl_parts/<name>.json`:

```json
{
  "bone": "head",
  "girls": ["jenny", "slime_girl"],
  "hides": ["hair"],
  "show_undressed": true,
  "author": "You"
}
```

| Field | Meaning | Default |
|---|---|---|
| `bone` | `head`, `left_hand`, `right_hand`, `left_foot`, `right_foot`, or the name of any bone of her rig | none: an outfit |
| `girls` | entity ids that can wear it: `jenny`, `ellie`, `bia`, `slime_girl`, `bee`, `luna`, `allie`, `galath` | all of them |
| `hides` | bones of hers that are not drawn while she wears it (with everything attached to them) | none |
| `show_undressed` | whether it stays on when she undresses | `true` |
| `glowing` | drawn at full brightness | `false` |
| `model` | GeckoLib model id | the part's own id |
| `texture` | texture path | `<namespace>:textures/girl_parts/<name>.png` |
| `author` | for your own notes | |

- The model is a Blockbench Bedrock/GeckoLib geometry at
  `assets/<namespace>/geckolib/models/<name>.geo.json`.
- **With a bone**, model the part around `0, 0, 0`: that point sits on the bone's pivot. Parts for the
  same hand, foot or head replace each other.
- **Without a bone** it is an outfit: model it on the girl's own model and give each bone the name of the
  bone it should follow (`torso`, `armL`, `lowerArmL`, `legL`, `shinL`, ...). Bones with other names
  follow their parent.
- `girl_part.<namespace>.<name>` in a language file names it in the editor.
- Reload with F3+T. A part whose JSON is broken is reported in the log and skipped.

The server stores only part ids. Players without the pack see the girl without the part, and the
editor lists it as "no pack". Goblins and kobolds wear no parts; the wand changes their looks instead.

## A new skin

Replace the girl's own files in a resource pack: `assets/sexmod/textures/entity/<girl>/<girl>.png`, and
if you like the model under `assets/sexmod/geckolib/models/<girl>/` (keep all bone names).

## From a 1.12.2 part

The model and texture can be used as they are. The `.cfg` becomes the JSON file:

| 1.12.2 | Here |
|---|---|
| `wear_type` `HEAD`, `HAND_L`, `HAND_R`, `FOOT_L`, `FOOT_R` | `bone`: `head`, `left_hand`, `right_hand`, `left_foot`, `right_foot` |
| `CUSTOM_BONE` with `custom_bone` | `bone`: that name |
| `GIRL_SPECIFIC` | no `bone` |
| `which_girls` | `girls` (`slime` is `slime_girl`, `cat` is `luna`) |
| `bones_to_hide` | `hides` |
| `enable_when_nude` | `show_undressed` |
| `which_lighting` `NONE` | `glowing` |
| `gui_size_factor`, `gui_vertical_positioning`, `version` | not needed |

## Model codes

A code such as `$mypack:hat,mypack:shoes` or `2a5f31$` is everything the wand edits: the look of a goblin
or kobold in hex, `$`, then the parts. Hit a girl with the wand to copy hers, paste it in the editor, or
use `/setmodelcode <code>` with the wand in hand.
