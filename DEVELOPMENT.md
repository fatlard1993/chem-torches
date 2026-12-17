# Development

For what the mod is and how it plays, see [README.md](README.md).

## Building and testing

```
./gradlew build
mc-test --full chem-torches
```

Compiles against Pandorical's working tree as a subproject. The client gametests (`src/gametest`) run their bodies only at `-Ptest.level=full`, and `-Ppictures` retakes the readme's picture through `Showcase`; `FlameColours`, `TorchesAndFire` and `Lasting` feed campfires, place torches and throw chems into fire, go to the Nether and back and reopen the world, and read the colour the client would draw it in through vanilla's `BlockColors`. Version targets live in `gradle.properties`.

## Installing

Server-side, alongside Pandorical, which connecting clients need. The models, the grey flames, the torch sprites and the tint all reach the client through Pandorical; the coloured sparks on feeding are vanilla dust particles.

## How it works

| File | Responsibility |
|------|---------------|
| `Additive.java` | What a fire can be fed, and the colour each burns |
| `Painting.java` | Every coloured flame in a loaded chunk, painted onto every client |
| `Campfires.java` | Feeding a campfire by hand, the saved colour, and dousing |
| `Torches.java`, `ColouredTorchItem.java` | Coloured torches: placing, the saved colour, drops, letting go |
| `Fires.java` | Fire with a chem thrown in, for a while |
| `Thrown.java` | A thrown chem landing in fire or on a campfire |
| `mixin/CampfireDouseMixin.java` | Washing a campfire's colour out when vanilla's `CampfireBlock.douse` puts it out |
| `mixin/ItemEntityMixin.java` | Each item's tick, for `Thrown` |
| `mixin/TorchChangedMixin.java` | `LevelChunk.setBlockState` replacing a torch, for `Torches` |
| `mixin/TorchDropsMixin.java` | `BlockBehaviour.getDrops` for a torch: the coloured torch for a plain one |
| `mixin/TorchPickMixin.java` | `BlockStateBase.getCloneItemStack`, the server's pick block, for a torch: the coloured torch for a plain one |

Every coloured flame is a vanilla block (`campfire`, `torch`, `wall_torch`, `fire`) painted per position through Pandorical's positional block tint.

**Painting.** No client keeps a paint past a reconnect or a change of dimension, and a paint is keyed by position alone. So whatever burns a colour is shown through `Painting` while its chunk is loaded: it keeps every shown flame per level with the `Source` that showed it, and a source hides only its own, since a spot can change hands within a tick (fire burning out and a torch set in its place); paints or unpaints everyone in the level as each changes, paints a player the whole level on `onPlayerReady`, and on a change of dimension unpaints the level left.

**Campfires.** The colour is an `Additive`, a persistent Fabric attachment on the block entity, stored by name so retuning a colour reaches fires already burning. Shown on `BLOCK_ENTITY_LOAD` (read at the end of the tick, once the saved data is in) and on feeding; hidden on `BLOCK_ENTITY_UNLOAD`, which comes for a broken campfire as well as an unloaded chunk, and on dousing. Only a lit `minecraft:campfire` takes one. A thrown chem is taken one at a time, as by hand: a campfire burns nothing lying on it.

**Torches.** A coloured torch is no block of its own: a Pandorical client draws a synced block from a stand-in with no `animateTick`, so it would have no flame particles. `ColouredTorchItem` places a vanilla torch through `BlockItem.place` on a plain torch stack (standing or on a wall, as the torch item decides) and records the colour in a persistent attachment on the chunk, a map of position to `Additive`. The client draws a real torch, and Pandorical colours the particles a painted block throws, so its flame and smoke wear the colour too. The item is a plain `Item`, not a `BlockItem`: one registered for the torch block would claim it, and every plain torch would pick and drop as the coloured one. Shown on `CHUNK_LOAD`, hidden on `CHUNK_UNLOAD`. When a torch block is replaced, `TorchChangedMixin` queues it and the colour is let go of at the end of the tick, whatever stands there by then (a plain torch set in its place is plain), unless a coloured torch was set there since; not at once: a broken block's drops are worked out after it is gone as often as before (a player's break removes it first, `destroyBlock` drops first), and `TorchDropsMixin` reads the colour, by the loot origin, to drop the coloured torch. Every drop, by hand, by losing its support or by explosion, goes through `getDrops`.

**Fire.** `Thrown` sees a chem's item in a fire block on its tick and burns the whole stack. `Fires` keeps a patch where it landed, for `TICKS_EACH` (20 seconds) a chem, up to `LONGEST` (5 minutes), and paints every fire block within `REACH` (2) of it. Twice a second each painted fire is let go once its time is up, its chunk unloaded, or it is no longer fire, and every patch still burning paints fire lit in its reach since, the newest patch first: on a burning block the fire dies and lights again every few seconds, and without this the colour patched out long before its time. A fresh throw recolours fire another patch painted. In memory only.

**The colour layer.** A tint multiplies, so laid over vanilla's orange most colours come out muddy, and a texture drained to grey would leave every plain flame a flat orange. So each model keeps vanilla's flame untouched and adds a copy of every flame face pushed a hair out along its normal (a quarter pixel, a tenth on the two-pixel torch), wearing a grey flame and the tint. An unpainted flame's tint is `Painting.UNPAINTED`, `0x00FFFFFF`: no alpha, and the terrain shader's cutout test drops every texel of the layer, so vanilla's flame is all that shows. A painted one is opaque and covers the orange behind with the same flame shape, flickering in step since both strips share vanilla's frame timing. The game passes a tint's alpha through to the vertex colour (`ARGB.scaleRGB` keeps it); if that ever stops being true, every campfire, torch and fire shows the grey layer, white, in front.

## Art

`generate_assets.py` writes the layered models (`assets/minecraft/models/block/`: campfire, torch, wall torch and the ten fire models), the grey flames, the coloured torches' sprites and item models, and the icon, all from the vanilla jar. Deterministic; re-run it after a Minecraft version bump.
