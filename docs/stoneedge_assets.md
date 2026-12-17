# Stone Edge — Asset Notes & Integration Guide

Stone Edge (Rock, Physical, 100 power, 80% accuracy, high critical-hit ratio, one target). Cobblemon 1.7.3
plays only its generic move animation for it, and nothing animates it in 1.8.4, upstream `main` or the
unreleased `action_effect_tweaks` branch (checked 2026-12-12). So nothing is replaced.

Everything is generated: `python3 docs/tools/stoneedge_gen.py` writes the particles, the generic
animations, the action effect, the spike style and the `move.stoneedge.*` sound entries. Edit the constants
at the top of the generator rather than the outputs, then check with
`python3 docs/tools/validate_move.py stoneedge` (0 problems).

## Look

Jagged stone spikes burst out of the ground round the target, the biggest thrust in at it from its flanks
and from behind, and everything crumbles back into the earth. The rocks are real 3D meshes, not sprites.
They wear the textures of real stone blocks, so they read as Minecraft stone from any side.

| Stone (block texture) | Weight | Tint |
| --- | --- | --- |
| `minecraft:stone` | 3 | none |
| `minecraft:andesite` | 2 | none |
| `minecraft:tuff` | 2 | none |
| `minecraft:deepslate` | 1.5 | none (the dark grey ones) |
| `minecraft:stone` | 1.4 | `#CDB89B` (the earthy ones; dripstone looked like wood grain) |

Each rock is also 0.9–1.04 times as bright as the next.

| Particles | Colour |
| --- | --- |
| Dust: light / dark | `#B8AC94` / `#857A68` |
| Grit: dark / light | `#5E5852` / `#9A948A` |
| Earth | `#7A6248` |
| The power gathering round the user | `#E2C48A` |
| Impact burst | `#EDE6DA` |

## Choreography (move time, seconds; one server tick starts it all, then it runs on the client clock)

| Time | User | Rocks (Java) | Particles and camera |
| --- | --- | --- | --- |
| 0.15–0.42 | gathers power | 7 pebbles rise out of the ground round it and hang, trembling | dust drawn in, grit hopping, earthy motes (from 0.2) |
| 0.55 | slams the ground | the pebbles are driven into it | dust ring; a fissure of dust runs to the target (0.59–0.78) |
| 0.80–1.05 | | 8 spikes burst out of the ground round the target, sweeping round (0.035 s apart) | ground rumble and grit round the target; a light camera rumble |
| 1.05 | | | the battle drops the HP bar (`remove_holds`) |
| 1.10 | | 4 big spikes thrust in at the target (0.025 s apart), each tip stopping in its body | **hit:** a stone burst, impact lines, dust and stone chips where each spike goes in; the camera shakes |
| 1.62–2.8 | | the spikes crumble (big ones first) and sink back; chunks break off, bounce and settle | crumbling grit, dust settling |

Target reactions:
- **Hit:** jolted by the strike, pinned, then dropped.
- **Missed:** dodges. The big spikes stop short of it. There's no burst and no camera shake (the light
  rumble as the ring comes up stays).

Every outcome gets the torn ground (a dark patch with cracks) round each spike's foot. It fades with the
crumble.

**A miss stays a miss:** in Cobblemon 1.7.3, `q.hurt` is also true on a miss when Stone Edge is the last
move of the turn and the target takes end-of-turn damage (sandstorm, poison, burn, Leech Seed). Cobblemon
credits the move with every battle-log line up to the next move, ability or activate line. So every hit
check here is `q.hurt(x) == true && q.missed(x) == false`. Found with Pikachu under Tyranitar's Sand
Stream.

## How the pieces fit

- **Action effect** `data/cobblemon/action_effects/moves/stoneedge.json`: one `parallel` keyframe starts
  the user's, field and target animations, the fissure and the rocks in the same tick.
- **Rocks** (Java): `q.user.spike_effect('stoneedge', q.target, <hit>)`.
  - Server: `spike/SpikeEffect` sends `SpikePayload` (style, user, target, hit, a random seed) to players
    within 200 blocks whose client has the mod's channel.
  - Client: `client/spike/SpikeSequence` builds the whole layout from the seed, so every player sees
    the same rocks. It works from where the two Pokémon stand and their hitboxes only (never bones), so it
    fits any model, and it sizes the big spikes and their aim to the target.
  - `client/spike/Rock` holds the meshes:
    - a spike has 5–7 uneven sides, twisted rings, a slight bend and an off-centre tip;
    - a chunk is a cube with every corner knocked out of place;
    - every facet is flat-shaded and shows its own patch of the block texture at the block's pixel size.
  - Rocks are cut off at the ground height every frame, so a spike always comes out of the earth, never
    teleports in. That holds on grass, on a one-block bridge or on water.
  - Drawing happens after entities, with `entitySolid` and the block atlas. The torn ground uses
    `entityTranslucent`.
  - Each rock takes the light at its foot. Its normals are tipped towards the sky (`LIGHTING_UP_BIAS`)
    so the entity shader doesn't leave steep sides black. It darkens towards the ground (`FOOT_SHADE`).
  - Bursts are Snowstorm effects at a world point (`SpawnSnowstormParticleHandler`), spawned by Java as
    each big spike lands, so they land with it:
    - they sit just outside the target's hitbox, because the model would hide them inside;
    - the flash is pulled up to 0.6 block towards each player's own camera;
    - bursts crowding one small target share one set (`burst_spacing`).
- **Camera shake** (`client/shake/CameraShake`):
  - Only the view shakes; aim and movement are untouched.
  - It is full strength within 10 blocks of the target and gone at 32 blocks.
  - It is scaled by Minecraft's own Damage Tilt accessibility slider, so turning that off turns this off.
  - Fabric applies it with a mixin on `Camera.setup`, NeoForge with `ViewportEvent.ComputeCameraAngles`.
- **Timing** (`client/clock/MoveClock`, shared by every Java effect of the mod): the rocks keep the same clock as
  Cobblemon's animations, which start at the fraction of a tick the last frame showed. Each piece is set off early
  by the time it takes to show, so all of them land on their moment, on the nearest tick:
  - Snowstorm effects (bursts, dust) show 0.1 s after Java spawns them, so they go 0.1 s early;
  - Minecraft's own particles (grit) show 0.05 s after, so they go 0.05 s early;
  - rocks and chunks are drawn by Java and show at once;
  - the rumble and the impact shake start between ticks, exactly on their moments (`MoveClock.until`).
- **Spike style** `assets/cobblemon_extra_move_animation/spike_effects/stoneedge.json` holds every number
  the Java side uses. The generator writes it from the same timing constants as the action effect.
- If the Java hook is missing, its MoLang call returns 0: the move keeps its particles and animations,
  without the rocks.

## Files

- `docs/tools/stoneedge_gen.py`
- `src/main/resources/assets/cobblemon/bedrock/particles/moves/stoneedge/` (17 particles):
  - gather: `gatherdust`, `gathergrit`, `motes`, `pebble`;
  - slam: `slam`, `slamgrit`;
  - fissure: `fissure`, `fissuregrit`;
  - round the target: `rumble`, `erupt`, `eruptbig`, `crumble`, `settle`;
  - strike (spawned by Java): `impact`, `impactlines`, `impactdust`, `chips`.
- `src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/stoneedge.animation.json`:
  `actor`, `field`, `target`, `dodge`.
- `src/main/resources/data/cobblemon/action_effects/moves/stoneedge.json`
- `src/main/resources/assets/cobblemon_extra_move_animation/spike_effects/stoneedge.json`
- `src/main/resources/assets/cobblemon/sounds.json`: `move.stoneedge.*` entries, all aliases of sounds
  the game already has:
  - `gather` = Eruption;
  - `slam` = Bulldoze;
  - `fissure`, `crumblegravel` = gravel digging;
  - `erupt` = evoker fangs;
  - `eruptcrack` = tuff and deepslate breaking;
  - `thrust`, `impact` = the mace's ground smash (light and heavy);
  - `crumble` = tumblestone breaking.
- Java, under `src/main/java/_1dknone/cobblemon_extra_move_animation/`:
  - `spike/SpikePayload.java`, `spike/SpikeEffect.java`;
  - registered in `ExtraMoveAnimations.java`.
- Java, client, under `src/client/java/_1dknone/cobblemon_extra_move_animation/client/`:
  - `spike/SpikeClient.java`, `spike/SpikeStyle.java`, `spike/SpikeSequence.java`, `spike/Rock.java`;
  - `shake/CameraShake.java`;
  - registered in `ExtraMoveAnimationsClient.java`.
- Loader hooks for the shake:
  - Fabric: `client/fabric/mixin/CameraMixin.java` (listed in `cobblemon_extra_move_animation.client.mixins.json`);
  - NeoForge: `ExtraMoveAnimationsNeoForgeClient.java`.

The move appears in the "This mod / Cobblemon" settings screen by itself.

## Customising

All of these are constants at the top of `stoneedge_gen.py`. Re-run it. In the dev client, copy into
`build/resources/main` (`rsync -a --exclude fabric.mod.json src/main/resources/ build/resources/main/`),
then press F3+T (particles, sounds, spike style) and run `/reload` (action effect).

- **Timing:** `GATHER`, `GATHER_PEAK`, `RELEASE`, `ERUPT`, `ERUPT_STEP`, `ERUPT_RISE`, `IMPACT`,
  `THRUST_STEP`, `THRUST_RISE`, `CRUMBLE`, `CRUMBLE_STEP`, `CRUMBLE_TIME`, `END`, `TAIL`.
- **Which stones:** `STONES` (block, weight, tint). Any block with a texture works.
- **Rock sizes and layout:**
  - `PEBBLES` round the user;
  - `RING` round the target: count, gap, lean, and `front_cut`, which keeps the ring low on the side
    facing the user;
  - `STRIKE` for the big spikes: count, size, elevation, `miss_short`, `burst_margin`, `burst_spacing`,
    `flash_pull`.
- **Chunks and debris:** `CHUNKS` (how many, gravity, bounce), `DEBRIS` (vanilla block particles per
  event).
- **Torn ground:** `SCAR` (patch size, darkness, opacity, cracks).
- **Shake:** `SHAKE` (amplitude in degrees, duration, frequency, the rumble, `full_range`, `max_range`).
- **Lighting:** `LIGHTING_UP_BIAS`, `FOOT_SHADE`, `FOOT_HEIGHT`, `TEXEL_BLOCKS`.
- **Particle colours:** the palette constants. **Particle intensity:** each particle function's count and
  its size expression.

Rendering notes for whoever touches `Rock`:
- Clamp vertex colours to 1. `setColor(float...)` stores `(int) (c * 255)` in a byte. A channel just
  over 1 doesn't saturate: it wraps round to black. This showed as black facets on the brighter rocks.
- Keep the layout's random calls apart from world and camera checks, or two players would see
  different rocks.

## Testing (2026-12-13, Cobblemon 1.7.3, headless rig)

**Singleplayer (Fabric, production jar):** a Lv50 Tyranitar against a Lv100 Onix (tall), Hippowdon
and Pikachu (small).
- Seen from the side, over the user's shoulder, from high above and from behind the target.
- The rocks read as solid stone from every side.
- The flash shows from each angle, because it is pulled towards each player's camera.
- Hits: the spikes erupt round the target, the big ones hit its flanks, then one flash per strike (one
  for small Pikachu), and the shake. The HP drop matches the strike.
- Misses: the spikes stop short, there's no flash or shake, and the target dodges. This holds with a
  sandstorm hurting Pikachu at the end of the turn too.

**Dedicated server** (Fabric dev server with the client's production jar):
- One miss and one hit (Onix 200 → 187 HP) went through the real network codec.
- The shake landed at the same moment as in singleplayer.
- No warnings from the mod on either side.

**NeoForge 21.1.248** (production jar, MDG harness): one miss and one hit (207 → 192). The camera
shake works through `ViewportEvent`. No warnings from the mod.

**Timing** (2026-12-17, Fabric singleplayer, Tyranitar against Blastoise): before this, the rocks ran up to a tick
ahead of the animations and the shake came up to 0.1 s early.
- A probe logged the rocks' clock against the user's animation on every frame: no difference on any of 72 frames.
- In a 60 fps recording the rumble starts at 0.80 s and the strike shake 0.30 s later, with the first strike flash.

**Found and fixed during testing:**
- black facets: the colour overflow described in the rendering notes;
- flashes on a sandstorm miss: the `q.missed` check;
- four flashes stacked on a small target: `burst_spacing`;
- big spikes too flat to show past the body: `min_elevation` and spike length scaled to the target.

**Not tested:**
- In-game on Cobblemon 1.8.x.
- Two players watching at once. The layout comes from one seed, so both build the same rocks.
- Shader packs.
- Sounds: the test rig records no audio.
