# X-Scissor — Asset Notes & Integration Guide

X-Scissor (Bug, Physical, 80 power, 100% accuracy, one target, no other effect). Cobblemon 1.7.3 plays only its
generic move animation for it, and nothing animates it in 1.8.4, upstream `main` or the unreleased
`action_effect_tweaks` branch (checked 2026-12-16). So nothing is replaced.

Everything is generated:
- `python3 docs/tools/xscissor_textures.py` writes the two textures;
- `python3 docs/tools/xscissor_gen.py` writes the particles, the generic animations, the action effect, the
  slash style and the `move.xscissor.*` sound entries.

Edit the constants at the top of the scripts rather than the outputs, then check with
`python3 docs/tools/validate_move.py xscissor` (0 problems).

Only the visuals are new. Damage and accuracy stay the battle's own.

## Look

The user drops low, rushes in and cuts twice. The two cuts cross through exactly the same point and leave a giant
green X hanging on the target, which bursts, cools down and breaks into splinters.

A blade is a solid wedge, not a beam: a nearly straight cutting edge, a curved back and a ridge between them, so
the two look like a pair of scissors and really cut into each other where they cross. See-through copies hang
behind it at different depths and shift against it as the camera moves.

Everything the Java side draws comes from one ramp, dark emerald through lime and yellow-green to white. Its
bright half are the colours of Cobblemon's own bug impact:

`#02160D #04301C #075230 #0B7B41 #14A84B #3FCF3F #84EC38 #BDFB55 #E2FF9C #FBFFEA`

| Part | Colours |
| --- | --- |
| A cut as it passes, the crossing, the burst | white-hot with lime flanks |
| The cross after the burst | lime with a pale ridge, then emerald between two lime edges |
| Energy behind and round the blades | lime to dark emerald, torn edges |
| Motes | start white or pale, go out green |
| Wide glows | lime round the cross, emerald round the user |
| Body tints | the user glows green as it gets ready; a target that is hit is lit green |

## Choreography (move time, seconds; one server tick starts it all, then it runs on the client clock)

| Time | User | Blades (Java) | Particles, sound, camera |
| --- | --- | --- | --- |
| 0.04–0.32 | drops into a crouch, arms spread if it has any | a green glow round its body, 26 motes drawn in, a glint on its left (0.19) and its right (0.24) | blades drawn over each other |
| 0.32–0.42 | rushes to the target | 7 streaks along its way | a throw |
| 0.42–0.52 | cuts with its left side | the first blade, from its upper left to its lower right, with 5 thin cuts beside it | the target is jerked aside at 0.47 |
| 0.55–0.65 | cuts with its right side | the second blade, the other way. It goes through the first at 0.60: the crossing flashes white, with a four-pointed glint along the blades | sparks and motes off the crossing; the target is jerked back |
| 0.66–0.88 | leaps back to its place | both cuts hang there as thin lines | |
| 0.80 | | **the burst:** a flash, both blades swell to 1.7 times their width, strokes along the arms of the X, 12 sparks, light on the ground | sparks, motes and splinters flung out; the camera shakes for under a third of a second; the battle drops the HP bar (`remove_holds`) |
| 0.88–1.12 | lands | the X stands there and cools from white through lime to emerald | |
| 1.12–1.9 | | each blade cracks into 17 pieces that tumble apart and shrink away | 48 motes drift up and go out; crystal breaking |

What becomes of it is the battle's answer:
- **Hit:** the target is thrown back and shudders.
- **Stopped (Protect):** the X is 0.85 times the size and further in front of the target. It only flares up and
  shatters at once, and the target is nudged. No camera shake.
- **Missed:** the target leaps aside before the cuts, which fall where it isn't any more and fade. No burst, no
  splinters, no shake.
- **No target left:** the user stays where it is and cuts the air in front of it.

**A miss stays a miss:** every hit check is `q.hurt(x) == true && q.missed(x) == false`, because Cobblemon 1.7.3
also counts end-of-turn damage towards the turn's last move (see `stoneedge_assets.md`).

**With no target, `q.hurt(q.target.uuid)` throws** and cancels the whole action effect, while `q.target.width`
just reads 0. So the Java calls only ask about the target when `q.target.width > 0`.

## How the pieces fit

- **Action effect** `data/cobblemon/action_effects/moves/xscissor.json`: one keyframe measures the way to the
  target, then one `parallel` keyframe starts the user's animations, the target's, the blades and the two body
  tints in the same tick.
- **The rush** has to end at the target whatever the distance and the user's size. The way is measured in the
  user's own model units (`v.xs_units`), and one of 33 `dash_*` animations, each made for one distance (half a
  block apart), carries it there and back on top of `actor`.
- **The user's arms:** `actor` swings them under the three names Cobblemon's models use for them. A Pokémon
  without any throws its whole body into each cut.
- **The blades** (Java): `q.user.slash_effect('xscissor', q.target, <hurt>, <missed>)`.
  - Server: `slash/SlashEffect` sends `SlashPayload` (style, user, target, outcome, a random seed) to every
    player within 200 blocks whose client has the mod's channel, in the battle or not.
  - Client, in `client/slash/`:
    - `SlashSequence` keeps the time, finds out where everyone stands, and sets off the particles and the shake;
    - `SlashStage` works out where the blades cross and how long they are, from positions and hitboxes only
      (never bones), so it fits any model;
    - `SlashScene` says what it looks like at any moment, from the time, the stage, the seed and the camera;
    - `SlashShapes` draws the blades, needles, splinters and glows into `client/render/VertexGrid`, which Dark
      Pulse and Muddy Water use too.
  - Until the first cut it follows both Pokémon. From then on the cross stays where it was cut.
- **An X from every side:** the cross faces the user, but each player's client turns it until it is at most 30
  degrees off that player's line of sight, and pulls it out of the target's body towards their camera. So nobody
  sees it edge-on or buried in the model. The time, the outcome and the seed are the same for everyone.
- **Particles** are the fine grain on top. Java spawns them where the blades are, so they can't drift away.
- **Camera shake:** the same `client/shake/CameraShake` as Stone Edge and Dark Pulse, scaled by Minecraft's Damage
  Tilt slider.
- **Slash style** `assets/cobblemon_extra_move_animation/slash_effects/xscissor.json` holds every number the
  Java side uses. The generator writes it from the same timing constants as the action effect.
- If the Java hook is missing, its call returns 0: the move keeps its animations and sounds, without the blades.

**Cost:** at most about 770 quads a frame, 250 on average, and 0.03 ms a frame to lay out on a Steam Deck (0.07 ms
at worst). 107 small particles over a hit, 79 over a stopped one, 19 over a miss.

## Files

- `docs/tools/xscissor_gen.py`, `docs/tools/xscissor_textures.py`
- `src/main/resources/assets/cobblemon/bedrock/particles/moves/xscissor/` (7 particles, all spawned by Java):
  - `cross`, `crossmotes` (the crossing);
  - `burst`, `burstmotes`, `splinters` (the burst);
  - `dust` (the blades breaking apart);
  - `blocked` (stopped by something).
- `src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/xscissor.animation.json`: `actor`,
  `dash_0` to `dash_32`, `target`, `guard`, `dodge`.
- `src/main/resources/data/cobblemon/action_effects/moves/xscissor.json`
- `src/main/resources/assets/cobblemon_extra_move_animation/slash_effects/xscissor.json`
- Textures:
  - `src/main/resources/assets/cobblemon_extra_move_animation/textures/effect/x_scissor.png` (the Java side);
  - `src/main/resources/assets/cobblemon/textures/particle/moves/xscissor_splinter.png`.
- `src/main/resources/assets/cobblemon/sounds.json`: `move.xscissor.*` entries, all aliases of sounds the game
  already has:
  - `ready` = an axe scraping;
  - `dash` = a trident thrown;
  - `slash1`, `slash2` = Cobblemon's Aerial Ace, the second a little higher;
  - `edge1`, `edge2` = a sword's sweep, the second a little higher;
  - `cross` = a critical hit, high and quiet;
  - `burst`, `impact` = the hits of Aerial Ace and Body Slam, with Cobblemon's own `impact.bug`;
  - `break` = an amethyst cluster breaking;
  - `guard` = Cobblemon's generic bug impact;
  - `dodge` = a sword's sweep, low.
- Java, under `src/main/java/_1dknone/cobblemon_extra_move_animation/`:
  - `slash/SlashEffect.java`, `slash/SlashPayload.java`;
  - `battle/MoveOutcome.java` (hit, missed or blocked; was Dark Pulse's `PulseOutcome`);
  - registered in `ExtraMoveAnimations.java`.
- Java, client, under `src/client/java/_1dknone/cobblemon_extra_move_animation/client/`:
  - `slash/SlashClient.java`, `slash/SlashSequence.java`, `slash/SlashStage.java`, `slash/SlashScene.java`,
    `slash/SlashShapes.java`, `slash/SlashStyle.java`;
  - `render/Body.java` and `style/StyleJson.java` (moved out of Dark Pulse, which uses them too);
  - registered in `ExtraMoveAnimationsClient.java`.

The move appears in the "This mod / Cobblemon" settings screen by itself.

## Customising

All of these are constants at the top of `xscissor_gen.py`. Re-run it. In the dev client, copy into
`build/resources/main` (`rsync -a --exclude fabric.mod.json src/main/resources/ build/resources/main/`), then
press F3+T (textures, particles, sounds, slash style) and run `/reload` (action effect).

- **Timing:** `READY`, `GLINTS`, `DASH`, `ARRIVE`, `CUTS`, `CUT`, `LEAP0`, `LEAP1`, `IMPACT`, `BREAK`, `END`, `TAIL`.
- **Preparation and rush:** `USER` (motes, glow, streaks, how far from the target it stops).
- **The cross:** `CROSS_SHAPE` (its size by the target's, the angle of the blades, how high it hangs, how far in
  front of the target, how far it may turn to the camera).
- **The blades:** `BLADE` (width, the line a cut leaves, how much the burst swells it, trail, copies, thin cuts,
  glow).
- **Burst and end:** `BURST` (strokes, sparks, flash), `PIECES` (how many, how long, how far), `BREAK_POINTS`.
- **Stopped or missed:** `BLOCKED`, `MISS`.
- **Shake:** `SHAKE` (amplitude in degrees, duration, frequency, `full_range`, `max_range`).
- **Body tints:** `USER_TINT`, `TARGET_TINT` and their strengths.
- **Colours:** `RAMP` in `xscissor_textures.py` for everything the Java side draws and the splinters; the palette
  constants in `xscissor_gen.py` for motes and sparks.

Rendering notes for whoever touches `SlashShapes` or `SlashScene`:
- Green light added to a blue sky turns cyan. So the wide glows are laid over the picture (`mist`), and only their
  hearts are added to it (`light`, `star`).
- Minecraft sorts the quads of one see-through buffer by distance, which shuffles layers as close as these. So
  every layer is drawn in its own go: `SlashSequence.render` changes between two render types that look the same.
- **One clock.** Cobblemon starts an animation at the fraction of a tick the last frame showed, not at the tick.
  The blades and the body tints do the same (`client/clock/MoveClock`, shared by every Java effect of the mod).
  Counting whole ticks put them 0.043 s ahead of the Pokémon in singleplayer, and the whole rush takes 0.10 s. The
  camera shake starts on the exact moment too.
- A particle effect set off from Java shows nothing for 0.1 s. Then its particles sit on one spot for a tick, and
  take another tick to get to their first position. All of a burst on one spot looked like dirt on the white-hot
  crossing. So they stay hidden for those two ticks (`shown()` in `xscissor_gen.py`), and each effect is set off
  0.2 s early (`PARTICLE_LEAD`), on the nearest tick.
- Cobblemon's round "orb" textures have grey rims, which look like dirt on the white-hot blades. The motes only
  use the plain white middle of one.
- A blade narrower than a pixel breaks up into dots. So it never gets narrower than `HAIRLINE`.

**Known quirk:** Cobblemon draws all particles in one go, with the blending of the last one, so right after a
Protect the sparks can look paler (see `darkpulse_assets.md`). The blades and the flash are drawn by Java and
aren't affected.

## Testing (2026-12-16 and 17, headless rig)

**Singleplayer** (Fabric, Cobblemon 1.7.3, production jar), real battles:
- Users: Scyther, Scizor, Gallade (three different names for their arms), Leafeon and Absol (no arms), tiny
  Joltik.
- Targets: Blastoise, Steelix, Pidgeot, tiny Joltik.
- Seen from the side, from behind the user, from behind the target and from above; by day and at night.
- Hits, a knock-out, a Protect, a miss (a Pidgeot up in the air), and a call with no target at all.
- The blades against the model's own animation clock, read on every frame of 6 turns: 0.043 s ahead before the
  clock was fixed, 0.0000 s now.
- After the last changes (2026-12-17): the burst's particles fly from their first frame, with no clump; the target's
  glow, the burst and the shake start on the same frame; the body tints keep the model's clock on every frame.
- The camera shake starts on the first frame of the burst and is over after about 0.2 s. The HP bar starts to fall
  just after the burst.
- Sound, recorded from the game and measured: every sound falls on its moment, the burst is the loudest, and
  nothing clips (peak about -4 dB).
- The settings screen lists X-Scissor.
- Dark Pulse still looks the same; some of its code is shared now.

**Dedicated server** (Fabric dev server with the client's production jar): a hit in battle, plus a missed and a
stopped call, went through the real network codec.

**NeoForge 21.1.248** (production jar): hits on Cobblemon 1.7.3 and 1.8.4. Again after the clock was fixed, with
the 1.7.0 release jar on Cobblemon 1.7.3 (2026-12-17): X-Scissor, Dark Pulse and Stone Edge all play in full, and
X-Scissor's burst and camera shake start on the same frame, with the shake over after 0.27 s, as on Fabric.

**1.7.0 release jar on Fabric** (2026-12-17, the showcase GIF): the burst, its flash and the camera shake start on
the same frame, the shake lasts 0.28 s, and the Pokémon's idle frames repeat exactly every 4.0 s, so a 4.0 s cut
loops without a jump.

**Offline:** the action effect was played through Cobblemon's own MoLang runtime.
- A hit, a stop, a miss, a miss with sandstorm damage after it, and no target: the right animations, the right
  call to the blades, and it always runs to its end.
- 20,000 random distances and sizes: always exactly one `dash_*`, at most a quarter of a block off (times the
  user's scale).
- The particles, with the tick order of Cobblemon's particle class: none shows before its moment, and on that moment
  the sparks of the burst are 0.67 blocks out on average and flying. The old files gave the clump seen in the recording.

No warnings from the mod in any of the game's logs.

**Found and fixed during testing:**
- Blastoise's arms and cannons stuck out through the X: its distance from the target now follows the target's size;
- the burst's particles came about 0.17 s after the flash: they are set off early now;
- that also moved the camera shake ahead of the burst: it has its own moment now;
- the blades ran ahead of the Pokémon, and the speed lines of the rush in front of it: one clock now;
- for three frames before the burst its particles sat in a clump on the crossing: they stay hidden until they fly;
- round motes looked like dirt on the white core: they are small squares that start white now.

**Not tested:**
- The dedicated server run is from before the clock was fixed. The clock only runs on the client, and the payload
  format didn't change.
- Double battles, and a target behind a Substitute.
- Cobblemon 1.8.4 on Fabric (only on NeoForge).
- Two players watching at once. The outcome and the seed come from the server, so both see the same cuts.
- Shader packs.
- Sounds by ear.
