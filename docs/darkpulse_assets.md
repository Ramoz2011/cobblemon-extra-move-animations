# Dark Pulse — Asset Notes & Integration Guide

Dark Pulse (Dark, Special, 80 power, 100% accuracy, 20% chance to flinch, one target). Cobblemon 1.7.3 plays
only its generic move animation for it, and nothing animates it in 1.8.4, upstream `main` or the unreleased
`action_effect_tweaks` branch (checked 2026-12-15). So nothing is replaced.

Everything is generated:
- `python3 docs/tools/darkpulse_textures.py` writes the three textures;
- `python3 docs/tools/darkpulse_gen.py` writes the particles, the generic animations, the action effect, the
  pulse style and the `move.darkpulse.*` sound entries.

Edit the constants at the top of the scripts rather than the outputs, then check with
`python3 docs/tools/validate_move.py darkpulse` (0 problems).

Only the visuals are new. Damage, accuracy and the flinch chance stay the battle's own.

## Look

The user gathers dark energy into a churning black sphere and hurls it at the target, where it bursts into black
and violet shockwaves. Thick, warped black rings with torn violet edges are the move's signature: they close in
on the user, stand in the sphere's wake and run out of the burst.

Everything is drawn from one ramp, black through deep purple to pale lavender:

`#040108 #0E0418 #1C0733 #300C58 #4A1487 #6A22B8 #8B3BE0 #AC66F7 #D0A0FF #F3E4FF`

| Part | Colours |
| --- | --- |
| The sphere | near-black, churned through with violet veins, a violet light along its edge |
| Dark bands (rings, strands, streaks) | black and deep purple, torn violet edges |
| Bright bands | violet with a pale core |
| Smoke and shards | black with a violet rim |
| Flash | violet with a pale heart, for 0.22 s |
| Body tints | the user darkens to violet while it charges; a target that is hit is lit violet |

## Choreography (move time, seconds; one server tick starts it all, then it runs on the client clock)

| Time | User | Pulse (Java) | Particles, sound, camera |
| --- | --- | --- | --- |
| 0.05–1.28 | draws itself in and trembles, harder and harder | black flames round its body, 10 strands winding up it into the sphere, 5 rings closing in over the ground, a pool of shadow under it | smoke off its body and motes swirling in (from 0.2) |
| 0.45–1.15 | knocked back a little at each jolt | the sphere forms in front of it and grows with a jolt and a ring at 0.64, 0.86 and 1.08; crescents circle it, wisps lick off it, darts of darkness are drawn in | purple sparks and black wisps off its surface; a heartbeat at each jolt |
| 1.17 | rears back | the sphere is drawn back and squeezed | |
| 1.28 | hurls it (with its arms, if it has any) | two rings thrown off | a burst of smoke |
| 1.28–1.60 | | it flies, drawn out by its speed, with a smoky trail, three strands wound round that, and rings left standing in its wake | smoke and shards torn off behind it |
| 1.60 | | **the burst:** the flash, a dark ball swelling out (clear in the middle), shockwaves in every plane, a wave over the ground, 18 streaks | smoke, shards and sparks flung out; the camera shakes for 0.5 s; the battle drops the HP bar (`remove_holds`) |
| 1.74–3.2 | | the rings break up, the last strands curl upwards and go out one by one | motes drift up and dissolve |

What becomes of it is the battle's answer:
- **Hit:** the target is thrown back and shudders.
- **Stopped (Protect):** a burst 0.62 times the size, just outside the target, which is only nudged. No
  camera shake.
- **Missed:** the target hops aside, the sphere tears past it and comes apart 4.5 blocks behind. No burst, flash
  or shake.
- **No target left:** the sphere flies straight ahead and comes apart.

**A miss stays a miss:** every hit check is `q.hurt(x) == true && q.missed(x) == false`, because Cobblemon 1.7.3
also counts end-of-turn damage towards the turn's last move (see `stoneedge_assets.md`).

**With no target, `q.hurt(q.target.uuid)` throws** and cancels the whole action effect, while `q.target.width`
just reads 0. So the Java calls only ask about the target when `q.target.width > 0`.

## How the pieces fit

- **Action effect** `data/cobblemon/action_effects/moves/darkpulse.json`: one `parallel` keyframe starts the
  user's animation, the target's, the pulse and the two body tints in the same tick.
- **The pulse** (Java): `q.user.pulse_effect('darkpulse', q.target, <hurt>, <missed>)`.
  - Server: `pulse/PulseEffect` sends `PulsePayload` (style, user, target, outcome, a random seed) to every
    player within 200 blocks whose client has the mod's channel, in the battle or not.
  - Client, in `client/pulse/`:
    - `PulseSequence` keeps the time, finds out where everyone stands, and sets off the particles and the shake;
    - `PulseStage` works out the sphere's place, its flight and the burst, from positions and hitboxes only
      (never bones), so it fits any model;
    - `PulseScene` says what it looks like at any moment, from the time, the stage and the seed, so every player
      sees the same pulse;
    - `PulseShapes` draws rings, ribbons, the sphere and the glows into `client/render/VertexGrid`, which Muddy
      Water's wave uses too.
  - The pulse follows both Pokémon until the launch. From then on it keeps to the line it was thrown along.
  - The rings on the ground run over steps and slopes, and leave out what they can't follow (a cliff, a wall).
- **Particles** are the fine grain on top. The user's animation fires `aura` and `motes`. Java spawns the rest
  where the pulse will be when they show (0.1 s later), so they can't drift away from it. The burst's particles go
  off 0.1 s early, so they show with the flash.
- **Camera shake:** the same `client/shake/CameraShake` as Stone Edge, scaled by Minecraft's Damage Tilt slider.
  It starts exactly on the impact.
- **Timing:** `client/clock/MoveClock`, the clock Cobblemon's animations use, as in Stone Edge. The pulse and the
  two body tints keep it exactly.
- **Pulse style** `assets/cobblemon_extra_move_animation/pulse_effects/darkpulse.json` holds every number the
  Java side uses. The generator writes it from the same timing constants as the action effect.
- If the Java hook is missing, its call returns 0: the move keeps its animations and the user's particles,
  without the sphere and the burst.

**Cost:** at most about 1,950 quads a frame (2,200 against a giant target) and some 0.12 ms a frame to lay out on
a Steam Deck. About 220 to 250 small particles over the whole move.

## Files

- `docs/tools/darkpulse_gen.py`, `docs/tools/darkpulse_textures.py`
- `src/main/resources/assets/cobblemon/bedrock/particles/moves/darkpulse/` (12 particles):
  - fired by the user's animation: `aura`, `motes`;
  - spawned by Java: `spark`, `wisp` (the sphere), `launch`, `trail`, `trailshard` (the flight), `burstsmoke`,
    `shards`, `burstsparks`, `dissolve` (the burst), `miss`.
- `src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/darkpulse.animation.json`: `actor`,
  `target`, `guard`, `dodge`.
- `src/main/resources/data/cobblemon/action_effects/moves/darkpulse.json`
- `src/main/resources/assets/cobblemon_extra_move_animation/pulse_effects/darkpulse.json`
- Textures:
  - `src/main/resources/assets/cobblemon_extra_move_animation/textures/effect/dark_pulse.png` (the Java side);
  - `src/main/resources/assets/cobblemon/textures/particle/moves/darkpulse_shard.png` and `darkpulse_smoke.png`.
- `src/main/resources/assets/cobblemon/sounds.json`: `move.darkpulse.*` entries, all aliases of sounds the game
  already has:
  - `gather` = the illusioner's blindness spell;
  - `charge`, `impact` = the warden's sonic boom, charging and going off;
  - `pulse1` to `pulse3` = the warden's heartbeat, a little higher each time;
  - `launch` = the breeze's shot;
  - `whoosh`, `miss` = the mace's smash through the air;
  - `boom` = an explosion, low and quiet;
  - `guard` = Cobblemon's generic dark impact;
  - `fade` = the soul speed enchantment.
- Java, under `src/main/java/_1dknone/cobblemon_extra_move_animation/`:
  - `pulse/PulseEffect.java`, `pulse/PulsePayload.java`;
  - `battle/MoveOutcome.java` (hit, missed or blocked; X-Scissor uses it too);
  - registered in `ExtraMoveAnimations.java`.
- Java, client, under `src/client/java/_1dknone/cobblemon_extra_move_animation/client/`:
  - `pulse/PulseClient.java`, `pulse/PulseSequence.java`, `pulse/PulseStage.java`, `pulse/PulseScene.java`,
    `pulse/PulseShapes.java`, `pulse/PulseStyle.java`;
  - `render/VertexGrid.java` (was `wave/WaveGrid.java`);
  - `render/Body.java` and `style/StyleJson.java` (where a Pokemon stands; reading a style file; X-Scissor uses
    them too);
  - registered in `ExtraMoveAnimationsClient.java`.

The move appears in the "This mod / Cobblemon" settings screen by itself.

## Customising

All of these are constants at the top of `darkpulse_gen.py`. Re-run it. In the dev client, copy into
`build/resources/main` (`rsync -a --exclude fabric.mod.json src/main/resources/ build/resources/main/`), then
press F3+T (textures, particles, sounds, pulse style) and run `/reload` (action effect).

- **Timing:** `GATHER`, `FORM`, `PULSES`, `FULL`, `WINDUP`, `LAUNCH`, `IMPACT`, `END`, `TAIL`.
- **Gathering:** `GATHERING` (flames, strands and ground rings: how many, how wide, how long).
- **Sphere:** `SPHERE` (its size by the user's height, where it hangs, how much it heaves and spins).
- **Flight:** `FLIGHT` (rings in its wake, length of the trail).
- **Burst:** `BURST` (its size by the target's larger side, how long each part lasts, the reach over the ground,
  streaks, wisps, and `blocked_size` for a stopped one).
- **Miss:** `MISS` (how far past the target it flies, and how far to the side).
- **Shake:** `SHAKE` (amplitude in degrees, duration, frequency, `full_range`, `max_range`).
- **Body tints:** `USER_TINT`, `TARGET_TINT` and their strengths.
- **Colours:** `RAMP` in `darkpulse_textures.py` for everything the Java side draws, the smoke and the shards;
  the palette constants in `darkpulse_gen.py` for motes and sparks.

Rendering notes for whoever touches `PulseShapes` or `PulseScene`:
- Black that is half see-through looks like grey dirt. So dark bands get thinner as they fade, and only turn
  see-through at the very end (`Strip.slim`, `Strip.solid`).
- A band narrower than a pixel breaks up into dots. So it never gets narrower than `HAIRLINE`; it gets fainter.
- Rings and ribbons turn their width to the camera and are warped out of their own plane, so they never vanish or
  turn into a straight line when seen edge-on.
- The burst sits near the front of a very wide target, and the flash is pulled towards each player's camera.
  Otherwise a big model hides both.
- The sphere is the only solid part. Everything see-through shares one buffer, which Minecraft sorts.

**Known quirk:** Cobblemon draws all particles in one go, with the blending of the last one. Protect's own
particles are additive, so right after a Protect the smoke has pale edges for about 0.2 s. The sphere, the rings
and the flash are drawn by Java and aren't affected.

## Testing (2026-12-15, headless rig)

**Singleplayer** (Fabric, Cobblemon 1.7.3, production jar), real battles:
- Users: Umbreon, tiny Gastly, big Tyranitar, and a wild Umbreon attacking the player's.
- Targets: Blissey, Pidgeot, tiny Joltik (knocked out by it) and huge Wailord.
- Seen from the side, from behind the user, from behind the target, from high above and straight down; by day, at
  dusk and at night.
- Hits, a Protect, and misses, including one followed by sandstorm damage in the same turn.
- Uneven ground: a one-block ledge, stairs, and a user walking down stairs while it charges.
- The camera shakes on a hit (up to 8 pixels at 720p) and stays still on a miss.
- Muddy Water still looks the same; its mesh class moved to `client/render/`.

**Dedicated server** (Fabric dev server with the client's production jar): a hit and a miss went through the real
network codec, and a player outside any battle saw the pulse as well.

**NeoForge 21.1.248** (production jar): hits on Cobblemon 1.7.3 and 1.8.4, by day and (1.8.4) at night. Muddy
Water too.

No warnings from the mod in any of these logs.

**Timing** (2026-12-17, Fabric singleplayer, Tyranitar against Blastoise): before this, the pulse ran up to a tick
ahead of the animations, its particles showed a tick late and the shake came up to 0.1 s early.
- A probe logged the pulse's clock against the user's animation on every frame (122 frames), and the two body
  tints' clocks against theirs (91 and 118 frames): no difference.
- In a 60 fps recording the flash and the shake start on the same frame, and no dark clump shows in the middle of
  the burst.

**Found and fixed during testing:**
- a Wailord hid the whole burst inside its body: it now comes out at the front;
- rings lost a piece at one-block steps, and kept to the old ground when the user walked: the ground is now felt
  out every half block, and again whenever the user has moved;
- puffs of smoke looked like balls: they have torn edges now;
- with no target left, the action effect stopped with an error: the `q.target.width` check.

**Not tested:**
- Double battles, and a target behind a Substitute.
- Cobblemon 1.8.4 on Fabric (only on NeoForge).
- Two players watching at once. The pulse comes from one seed, so both build the same one.
- Shader packs.
- Sounds by ear: the test rig records no audio. The log reports none missing.
