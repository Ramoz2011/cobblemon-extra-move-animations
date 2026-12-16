"""Generates Dark Pulse's particle effects, generic animation file, action effect, pulse style and sounds.

Outputs (paths relative to the repo root):
  src/main/resources/assets/cobblemon/bedrock/particles/moves/darkpulse/*.particle.json
  src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/darkpulse.animation.json
  src/main/resources/data/cobblemon/action_effects/moves/darkpulse.json
  src/main/resources/assets/cobblemon_extra_move_animation/pulse_effects/darkpulse.json  (the pulse, drawn by Java)
  src/main/resources/assets/cobblemon/sounds.json  (only its move.darkpulse.* entries)

Edit the constants below and re-run `python3 docs/tools/darkpulse_gen.py`; don't hand-edit the outputs.
The textures come from docs/tools/darkpulse_textures.py. Design notes: docs/darkpulse_assets.md.

How the pieces fit (the user gathers dark energy into a sphere and hurls it at the target, where it bursts):
- One `parallel` keyframe starts everything in the same server tick; from then on the user's animation, the
  target's animation and the pulse all run on the client's clock, so they stay in step.
- The pulse itself is drawn by Java (client/pulse/PulseScene): the strands winding up into the sphere, the
  sphere, its rings, the trail, the burst, the shockwaves, the last wisps. The action effect starts it with
  `q.user.pulse_effect('darkpulse', q.target, <hurt>, <missed>)`; the numbers below (times, sizes, shake) are
  written to the pulse style file, so both sides keep the same clock.
- The particles add the fine grain: the dark aura and the motes round the user (fired by its animation), and
  the sparks, smoke and shards off the sphere, its trail and its burst (spawned by Java where the pulse is,
  so they can't drift away from it).
- The target plays `target` if the move hurt it (thrown back by the burst), `guard` if something stopped the
  move (Protect, a substitute), `dodge` if it missed (it steps aside and the sphere flies past).
- Damage, accuracy and the flinch chance are the battle's; nothing here changes them.
"""
import json, math, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
RES = os.path.join(ROOT, 'src/main/resources')
PART_DIR = os.path.join(RES, 'assets/cobblemon/bedrock/particles/moves/darkpulse')
ANIM_OUT = os.path.join(RES, 'assets/cobblemon/bedrock/generic/animations/moves/darkpulse.animation.json')
EFFECT_OUT = os.path.join(RES, 'data/cobblemon/action_effects/moves/darkpulse.json')
STYLE_OUT = os.path.join(RES, 'assets/cobblemon_extra_move_animation/pulse_effects/darkpulse.json')
SOUNDS = os.path.join(RES, 'assets/cobblemon/sounds.json')

# ---------------------------------------------------------------- timing (seconds from the start of the move)
T0 = 0.02            # the user's particles fire here
PARTICLE_LAG = 0.175 # ... and their age 0 shows at T0 + this
T_IN = T0 + PARTICLE_LAG
# 1. gathering
GATHER = 0.05        # strands and rings start closing in on the user (Java: shows at once)
GATHER0 = 0.2        # the aura and the motes start (nothing animation-fired shows before ~0.2 s)
# 2. the sphere
FORM = 0.45          # it starts forming in front of the user ...
PULSES = [0.64, 0.86, 1.08]   # ... grows with a jolt at each of these, sending out a ring ...
FULL = 1.15          # ... and is at its full size
# 3. the flight
WINDUP = 1.17        # the user draws it back ...
LAUNCH = 1.28        # ... and hurls it
IMPACT = 1.60        # it reaches the target; the HP bar drops
# 4. the burst and 5. the fading: rings run out and break up, the last wisps curl away
END = 3.1            # nothing of the pulse is left after this
ACTOR_LEN = 2.05
TAIL = 1.3           # the timeline runs on this long after the hit, while the shockwaves fade

# ---------------------------------------------------------------- the pulse (written to the pulse style; see PulseStyle.java)
TEXTURE = 'cobblemon_extra_move_animation:textures/effect/dark_pulse.png'
GATHERING = {'flames': 13, 'flame_time': 0.46, 'flame_width': 0.13,        # the aura round the user's body
             'strands': 10, 'strand_every': 0.07, 'strand_time': 0.5, 'strand_width': 0.12, 'strand_gap': 0.45, 'strand_turns': 1.1,
             'ripples': 5, 'ripple_every': 0.21, 'ripple_time': 0.42, 'ripple_reach': 1.5, 'ripple_width': 0.15}
SPHERE = {'size': {'scale': 0.2, 'add': 0.28, 'min': 0.4, 'max': 0.95},    # radius = the user's height x scale + add, clamped
          'height': 0.72, 'gap': 0.3, 'unrest': 0.06, 'spin': 1.3}
FLIGHT = {'wake_spacing': 0.8, 'wake_time': 0.45, 'trail_time': 0.28}
BURST = {'size': {'scale': 0.5, 'add': 1.1, 'min': 1.6, 'max': 3.6},       # reach = the target's larger side x scale + add, clamped
         'ball_time': 0.42, 'ring_time': 0.62, 'ground_reach': 2.1, 'ground_time': 0.7, 'streaks': 18,
         'wisps': 8, 'wisp_time': 0.75, 'flash_pull': 0.6, 'scatter': 3.2,  # scatter: dissolving motes set off at this many points x the reach
         'blocked_size': 0.62, 'blocked_gap': 0.3}                         # stopped by Protect: a smaller burst, just outside the target
MISS = {'past': 4.5, 'side': 0.35, 'up': 0.2}
SHAKE = {'amplitude': 1.25, 'duration': 0.5, 'frequency': 14, 'full_range': 10, 'max_range': 32}

# ---------------------------------------------------------------- body tints (Java hook q.<who>.model_tint)
USER_TINT, USER_TINT_STRENGTH = (0.42, 0.24, 0.66), 0.5        # the dark aura on the user's own body, growing with the charge
TARGET_TINT, TARGET_TINT_STRENGTH, TARGET_FLASH = (0.74, 0.48, 1.0), 0.6, 0.55   # the target lit violet by the flash

# ---------------------------------------------------------------- palette (#AARRGGBB), the ramp of darkpulse_textures.py
BLACK = '#FF0E0418'
INK = '#FF1C0733'
DEEP = '#FF300C58'
PURPLE = '#FF4A1487'
VIOLET = '#FF6A22B8'
BRIGHT = '#FF8B3BE0'
GLOW = '#FFAC66F7'
PALE = '#FFD0A0FF'
HOT = '#FFF3E4FF'


# ================================================================= helpers
def t(x):
    s = f"{x:.4f}".rstrip('0').rstrip('.')
    return s if '.' in s else s + '.0'


def r(x, n=4):
    v = round(x, n)
    return 0 if v == 0 else v


def clamp(v, a, b):
    return max(a, min(b, v))


def smooth(x):
    x = clamp(x, 0.0, 1.0)
    return x * x * (3 - 2 * x)


def ease_out(x, p=2.0):
    return 1 - (1 - clamp(x, 0.0, 1.0)) ** p


def ease_in(x, p=2.0):
    return clamp(x, 0.0, 1.0) ** p


EASES = {'s': smooth, 'o': ease_out, 'i': ease_in, 'l': lambda x: clamp(x, 0.0, 1.0)}


def keyed(points):
    """[(time, value or tuple, ease)] -> fn(time) -> list; `ease` shapes the segment ending at that point."""
    pts = [(p[0], list(p[1]) if isinstance(p[1], (tuple, list)) else [p[1]], p[2] if len(p) > 2 else 's') for p in points]

    def fn(x):
        if x <= pts[0][0]:
            return list(pts[0][1])
        for (a, va, _), (b, vb, e) in zip(pts, pts[1:]):
            if x <= b:
                k = EASES[e]((x - a) / (b - a))
                return [va[i] + (vb[i] - va[i]) * k for i in range(len(va))]
        return list(pts[-1][1])
    return fn


def tex(path, w, h):
    return f"textures/particles/{path}", w, h


T_PUFF = tex('moves/darkpulse_smoke', 128, 16)           # ours, 8 frames 16x16: black smoke with a violet edge, tearing apart
T_ORB = tex('generic/orb/mediumfadeorb', 99, 9)          # 11 frames 9x9; frame 5 is a solid round orb (white)
T_SPARK = tex('generic/minihit', 39, 26)                  # 3 frames 13x13, left to right: a bold four-point spark (white)
T_SHARD = tex('moves/darkpulse_shard', 48, 16)           # ours: three black shards with a violet rim, 16x16 each

UV_DOT = {"uv": [45, 0], "uv_size": [9, 9]}
UV_SHARD = {"uv": ["16 * math.floor(v.particle_random_4 * 2.999)", 0], "uv_size": [16, 16]}


def frame_uv(index, fw, fh):
    """Static UV of frame `index` (a MoLang expression) of a sheet laid out left-to-right."""
    return {"uv": [f"{fw} * ({index})", 0], "uv_size": [fw, fh]}


def puff_frame(k):
    """The smoke's frame for a 0..1 progress."""
    return frame_uv(f"math.floor(math.clamp({k}, 0, 0.999) * 8)", 16, 16)


# the smoke is drawn in its own colours; its frames break it up, so it has no need to fade
SMOKE = {"color": [1, 1, 1, 0.95]}


def flipbook(fw, fh, count):
    return {"flipbook": {"base_UV": [0, 0], "size_UV": [fw, fh], "step_UV": [fw, 0],
                         "frames_per_second": 20, "max_frame": count, "stretch_to_lifetime": True}}


def rgb(hexcol):
    v = int(hexcol[-6:], 16)
    return ((v >> 16 & 255) / 255, (v >> 8 & 255) / 255, (v & 255) / 255)


def ramp(k, stops, alpha):
    """Tint array [r, g, b, a] blending through `stops` [(0..1, '#AARRGGBB')] by the MoLang progress k."""
    chans = []
    for ch in range(3):
        expr = f"{r(rgb(stops[0][1])[ch], 3)}"
        for (a, ca), (b, cb) in zip(stops, stops[1:]):
            d = rgb(cb)[ch] - rgb(ca)[ch]
            if abs(d) > 1e-4:
                expr += f" + {r(d, 3)} * math.clamp(({k} - {r(a, 3)}) / {r(b - a, 3)}, 0, 1)"
        chans.append(expr)
    return {"color": chans + [alpha]}


def particle(pid, texture, components, uv, size, tinting=None):
    path, tw, th = texture
    bb = {"size": size, "facing_camera_mode": "rotate_xyz", "uv": dict({"texture_width": tw, "texture_height": th}, **uv)}
    comps = dict(components)
    comps["minecraft:particle_appearance_billboard"] = bb
    if tinting is not None:
        comps["minecraft:particle_appearance_tinting"] = tinting
    # one material for the whole move: Cobblemon draws all particles with the last one's blending
    pe = {"description": {"identifier": f"cobblemon:{pid}",
                          "basic_render_parameters": {"material": "particles_blend", "texture": path}},
          "components": comps}
    return {"format_version": "1.10.0", "particle_effect": pe}


def window(since, life, fade_in=0.03):
    """1 while 0 <= since < life (soft edges), else 0."""
    return f"math.clamp(({since}) / {fade_in}, 0, 1) * math.clamp(({life} - ({since})) * 30, 0, 1)"


K = "(v.particle_age / v.particle_lifetime)"
ENTITY_DEFAULTS = "v.entity_width = 1; v.entity_height = 1;"
SPIN_ICON = {"rotation": "math.floor(v.particle_random_4 * 4) * 90"}


# ================================================================= 1. gathering (user animation, root locator)
# Fired at T0 while root_part is still at rest. Every particle is spawned at once and shown only in its own
# time window (sizes go to 0 outside it).
USER_SIZES = [
    "v.bl = math.clamp(math.max(v.entity_width, v.entity_height), 0.5, 3.5)",   # body size (blocks)
    "v.fs = math.clamp(0.5 + 0.45 * v.bl, 0.7, 2.0)",    # effect scale: grows slowly with the body
    "v.rw = 0.5 * v.entity_width",                       # the body's radius
    f"v.tt = v.particle_age + {r(T_IN)}",                # move time this particle is showing
]


def locked(count, end_time, pos, update=()):
    return {
        "minecraft:emitter_initialization": {"creation_expression": ENTITY_DEFAULTS},
        "minecraft:emitter_rate_instant": {"num_particles": count},
        "minecraft:emitter_lifetime_once": {"active_time": 0.1},
        "minecraft:emitter_shape_point": {},
        "minecraft:particle_initialization": {"per_update_expression": ";".join(USER_SIZES + list(update)) + ";"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": r(end_time - T_IN)},
        "minecraft:particle_initial_speed": 0,
        "minecraft:particle_motion_parametric": {"relative_position": pos},
    }


def ring_pos(radius, height):
    return [f"{radius} * math.cos(v.an)", height, f"{radius} * math.sin(v.an)"]


def p_aura():
    """Dark smoke rising off the top of the user's body, thicker as the charge builds (the flames round it are Java's)."""
    last = LAUNCH - 0.12
    # sqrt: they set off ever closer together; v.f runs 0..1 over the charge
    update = ["v.f = math.sqrt(v.particle_random_1)",
              f"v.tb = {GATHER0} + {r(last - GATHER0)} * v.f",
              "v.lf = 0.4 + 0.15 * v.particle_random_4",
              "v.sn = v.tt - v.tb",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_2 + 45 * v.k",
              "v.rd = v.rw * (0.35 + 0.55 * v.particle_random_3)"]
    pos = ring_pos("v.rd", "v.entity_height * (0.6 + 0.35 * v.particle_random_4) + (0.35 + 0.4 * v.f) * v.fs * v.k")
    sz = f"(0.13 + 0.08 * v.particle_random_3) * (0.7 + 0.5 * v.f) * v.fs * {window('v.sn', 'v.lf')}"
    return particle("darkpulse_aura", T_PUFF, locked(20, LAUNCH + 0.45, pos, update), puff_frame("v.k"), [sz, sz], tinting=SMOKE)


def p_motes():
    """Small dark motes swirling in round the user's body."""
    last = LAUNCH - 0.2
    update = [f"v.tb = {GATHER0} + {r(last - GATHER0)} * v.particle_random_1",
              "v.lf = 0.38 + 0.16 * v.particle_random_4",
              "v.sn = v.tt - v.tb",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_2 + 230 * math.pow(v.k, 1.3)",
              "v.rd = v.rw * 0.8 + 0.1 + (0.55 + 0.6 * v.particle_random_3) * (1 - math.pow(v.k, 1.5))"]
    pos = ring_pos("v.rd", "v.entity_height * (0.06 + 0.75 * v.particle_random_4) + 0.25 * v.k")
    sz = f"(0.035 + 0.035 * v.particle_random_3) * v.fs * (1 - 0.5 * v.k) * {window('v.sn', 'v.lf')}"
    # two in three black to purple, the rest bright violet
    hue = "math.clamp((v.particle_random_2 * 7.3 - math.floor(v.particle_random_2 * 7.3)) * 1.1, 0, 1)"
    return particle("darkpulse_motes", T_ORB, locked(46, LAUNCH + 0.3, pos, update), UV_DOT, [sz, sz],
                    tinting=ramp(hue, [(0.0, BLACK), (0.5, DEEP), (0.66, VIOLET), (0.8, GLOW), (1.0, PALE)],
                                 "0.95 * (1 - math.pow(v.k, 4))"))


# ================================================================= spawned by Java at a point in the world
# No entity: the defaults stand in for its size, and the axes are the world's.
def world_burst(count, update, life):
    return {"minecraft:emitter_initialization": {"creation_expression": ENTITY_DEFAULTS},
            "minecraft:emitter_rate_instant": {"num_particles": count},
            "minecraft:emitter_lifetime_once": {"active_time": 0.1},
            "minecraft:emitter_shape_point": {},
            "minecraft:particle_initialization": {"per_update_expression": ";".join(["v.k = " + K] + list(update)) + ";"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": life},
            "minecraft:particle_initial_speed": 0}


# every particle's own way out, evenly over a ball: v.dx/dy/dz (length 1)
ANY_WAY = ["v.an = 360 * v.particle_random_1",
           "v.dy = 2 * v.particle_random_2 - 1",
           "v.fl = math.sqrt(1 - v.dy * v.dy)",
           "v.dx = v.fl * math.cos(v.an)",
           "v.dz = v.fl * math.sin(v.an)"]
# ... the same, less what would go straight into the ground
UPWARDS = [ANY_WAY[0], "v.dy = 1.35 * v.particle_random_2 - 0.4"] + ANY_WAY[2:]


def flung(out, rise="0"):
    """Position `out` blocks along the particle's own way, plus `rise` upwards."""
    return {"relative_position": [f"v.dx * ({out})", f"v.dy * ({out}) + {rise}", f"v.dz * ({out})"]}


def spin(rate=500):
    return {"rotation": "360 * v.particle_random_3", "rotation_rate": f"(v.particle_random_4 - 0.5) * {2 * rate}"}


# ---- off the sphere while it forms (one set a tick, at a random point of its surface)
def p_spark():
    """Purple sparks crackling off the sphere."""
    comps = world_burst(2, ANY_WAY, "0.14 + 0.12 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.06 + (0.15 + 0.3 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2))")
    comps["minecraft:particle_initial_spin"] = {"rotation": "90 * v.particle_random_3"}
    sz = "(0.08 + 0.08 * v.particle_random_4) * (1 - 0.4 * v.k)"
    return particle("darkpulse_spark", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", [(0.0, PALE), (0.35, GLOW), (1.0, VIOLET)], "1 - math.pow(v.k, 4)"))


def p_wisp():
    """A wisp of darkness peeling off it and rising."""
    comps = world_burst(1, ANY_WAY, "0.34 + 0.16 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.12 * v.k", "0.35 * v.k * v.k + 0.1 * v.k")
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "(0.16 + 0.1 * v.particle_random_3) * (0.8 + 0.4 * v.k)"
    return particle("darkpulse_wisp", T_PUFF, comps, puff_frame("v.k"), [sz, sz], tinting=SMOKE)


# ---- the launch
def p_launch():
    """The sphere tearing loose: dark smoke bursting off the user's hands."""
    comps = world_burst(9, ANY_WAY, "0.26 + 0.14 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.25 + (0.5 + 0.5 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.5))")
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "(0.22 + 0.12 * v.particle_random_3) * (0.7 + 0.5 * v.k)"
    return particle("darkpulse_launch", T_PUFF, comps, puff_frame("v.k"), [sz, sz], tinting=SMOKE)


# ---- the trail (two sets a tick along the flight)
def p_trail():
    """Smoke the sphere leaves hanging behind it, tearing apart."""
    comps = world_burst(2, ANY_WAY, "0.36 + 0.2 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.05 + 0.3 * (1 - math.pow(1 - v.k, 2))", "0.1 * v.k")
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "(0.2 + 0.12 * v.particle_random_3) * (0.8 + 0.4 * v.k)"
    return particle("darkpulse_trail", T_PUFF, comps, puff_frame("v.k"), [sz, sz], tinting=SMOKE)


def p_trailshard():
    """A black shard torn off in flight, tumbling behind."""
    comps = world_burst(1, ANY_WAY, "0.34 + 0.2 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.1 + 0.55 * (1 - math.pow(1 - v.k, 2))", "-0.5 * v.k * v.k")
    comps["minecraft:particle_initial_spin"] = spin(420)
    sz = "(0.1 + 0.08 * v.particle_random_3) * (1 - math.pow(v.k, 3))"
    return particle("darkpulse_trailshard", T_SHARD, comps, UV_SHARD, [sz, sz])


# ---- the burst
def p_shards():
    """Black shards flung out of the burst on every side, slowing, dropping and shrinking away."""
    comps = world_burst(18, UPWARDS, "0.5 + 0.35 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.35 + (1.7 + 1.5 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.4))",
                                                          "-1.1 * v.k * v.k")
    comps["minecraft:particle_initial_spin"] = spin(520)
    sz = "(0.16 + 0.15 * v.particle_random_3) * (1 - math.pow(v.k, 3))"
    return particle("darkpulse_shards", T_SHARD, comps, UV_SHARD, [sz, sz])


def p_burstsparks():
    """Violet sparks thrown out ahead of them."""
    comps = world_burst(14, UPWARDS, "0.28 + 0.2 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.3 + (1.3 + 1.7 * v.particle_random_3) * (1 - math.pow(1 - v.k, 3))")
    comps["minecraft:particle_initial_spin"] = {"rotation": "90 * v.particle_random_3"}
    sz = "(0.12 + 0.1 * v.particle_random_4) * (1 - 0.6 * v.k)"
    return particle("darkpulse_burstsparks", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", [(0.0, PALE), (0.4, GLOW), (1.0, VIOLET)], "1 - math.pow(v.k, 4)"))


def p_burstsmoke():
    """Dark smoke rolling out of the burst, far and thin enough to leave the target in sight."""
    comps = world_burst(11, UPWARDS, "0.55 + 0.3 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.5 + (1.0 + 0.9 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.5))",
                                                          "0.25 * v.k")
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "(0.28 + 0.18 * v.particle_random_3) * (0.7 + 0.5 * v.k)"
    return particle("darkpulse_burstsmoke", T_PUFF, comps, puff_frame("v.k"), [sz, sz], tinting=SMOKE)


# ---- the fading
def p_dissolve():
    """What is left of it: motes drifting upwards and dissolving into the air (Java sets them off round the burst)."""
    update = ANY_WAY + ["v.dl = 0.15 + 0.3 * v.particle_random_4",     # they wait for the shockwave to pass
                        "v.sn = math.max(v.particle_age - v.dl, 0)",
                        "v.q = math.clamp(v.sn / (v.particle_lifetime - v.dl), 0, 1)"]
    comps = world_burst(4, update, "1.0 + 0.6 * v.particle_random_3")
    comps["minecraft:particle_motion_parametric"] = {"relative_position": [
        "v.dx * (0.15 + 0.35 * v.q) + 0.07 * math.sin(300 * v.sn + 360 * v.particle_random_4)",
        "0.25 * v.dy + (0.5 + 0.5 * v.particle_random_3) * v.q",
        "v.dz * (0.15 + 0.35 * v.q) + 0.07 * math.cos(260 * v.sn + 360 * v.particle_random_4)"]}
    sz = "(0.035 + 0.04 * v.particle_random_3) * math.clamp(v.sn * 12, 0, 1) * (1 - math.pow(v.q, 2))"
    return particle("darkpulse_dissolve", T_ORB, comps, UV_DOT, [sz, sz],
                    tinting=ramp("v.particle_random_2", [(0.0, INK), (0.4, PURPLE), (0.65, BRIGHT), (1.0, PALE)], "1 - math.pow(v.q, 3)"))


def p_miss():
    """A missed sphere coming apart in the air."""
    comps = world_burst(9, ANY_WAY, "0.4 + 0.25 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.1 + (0.4 + 0.4 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2))", "0.25 * v.k")
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "(0.22 + 0.12 * v.particle_random_3) * (0.8 + 0.4 * v.k)"
    return particle("darkpulse_miss", T_PUFF, comps, puff_frame("v.k"), [sz, sz], tinting=SMOKE)


# ================================================================= animations
STEP = 0.025


def vec(v):
    return [r(c, 3) for c in v]


def dense_keys(fn, end, tol=0.02, extra=(), step=STEP, start=0.0):
    """Sample fn every `step` (plus `extra` times) from `start` to `end`; drop points that linear
    interpolation reproduces within `tol`."""
    n = int((end - start) / step + 1e-9)
    xs = sorted(set([r(start + i * step) for i in range(n + 1)] + [end] + [x for x in extra if start <= x <= end]))
    xs = [x for x in xs if x <= end]
    pts = [(x, [float(c) for c in fn(x)]) for x in xs]
    keep = [pts[0]]
    for i in range(1, len(pts) - 1):
        a, b = keep[-1], pts[i + 1]
        guess = [a[1][j] + (b[1][j] - a[1][j]) * (pts[i][0] - a[0]) / (b[0] - a[0]) for j in range(len(a[1]))]
        if max(abs(g - v) for g, v in zip(guess, pts[i][1])) > tol:
            keep.append(pts[i])
    keep.append(pts[-1])
    return {t(x): vec(v) for x, v in keep}


# ---- the user: draws itself in and strains as the power gathers, rears back, hurls the sphere
BACK = LAUNCH - 0.03       # furthest back
THROW = LAUNCH + 0.05      # furthest forward
POS = keyed([(0, (0, 0, 0)), (0.1, (0, 0, 0)), (0.42, (0, -1.1, 0.5)), (WINDUP, (0, -1.0, 0.6)),
             (BACK, (0, -0.5, 2.4), 'o'), (THROW, (0, 0.2, -3.2), 'o'), (LAUNCH + 0.18, (0, 0, -2.6)),
             (LAUNCH + 0.65, (0, 0, 0))])
PITCH = keyed([(0, 0), (0.1, 0), (0.42, 7), (WINDUP, 5), (BACK, -13, 'o'), (THROW, 14, 'o'), (LAUNCH + 0.18, 11),
               (LAUNCH + 0.65, 0)])
SCALE = keyed([(0, (1, 1, 1)), (WINDUP, (1, 1, 1)), (BACK, (0.97, 1.04, 0.97), 'o'), (THROW, (1.05, 0.95, 1.05), 'o'),
               (LAUNCH + 0.2, (1, 1, 1))])
KEY_TIMES = [0.1, 0.42, WINDUP, BACK, THROW, LAUNCH + 0.18, LAUNCH + 0.2, LAUNCH + 0.65]
for _p in PULSES:
    KEY_TIMES += [_p, _p + 0.03, _p + 0.12]


def jolt(x):
    """0..1 just after each pulse of the sphere: the body is knocked back a little by its own power."""
    return max([0.0] + [ease_out((x - p) / 0.03) * (1 - smooth((x - p - 0.03) / 0.14)) for p in PULSES if x >= p])


def tremble(x):
    """Strains harder and harder until it lets go, then a short shudder from the recoil."""
    a = (0.5 + 1.7 * smooth((x - 0.2) / 0.9)) * smooth((x - 0.15) / 0.15) * (1 - smooth((x - WINDUP) / 0.06))
    b = 1.2 * math.exp(-(x - THROW) * 9) * smooth((x - THROW) / 0.02) if x > THROW else 0.0
    return a * math.sin(2 * math.pi * 14 * x) + b * math.sin(2 * math.pi * 11 * x)


def actor_pos(x):
    p = POS(x)
    return [p[0], p[1] + 0.5 * jolt(x), p[2] + 0.9 * jolt(x)]


def actor_scale(x):
    s, j = SCALE(x), jolt(x)
    return [s[0] + 0.025 * j, s[1] + 0.025 * j, s[2] + 0.025 * j]


# Pokemon with arms gather the power between their hands and throw it (the others play the body motion alone)
ARM_POSES = {           # left-arm delta [x, y, z] degrees; the right arm mirrors it
    'rest': [0, 0, 0],
    'focus': [-20, 20, 15],      # hands drawn in front of the chest
    'charge': [-55, -8, -50],    # raised forward and up round the sphere
    'windup': [-80, -10, -60],   # further up and back
    'throw': [-55, 0, -5],       # thrust forward at the target
    'relax': [-18, 0, -2],
}
ARM_KEYS = [(0.0, 'rest'), (0.2, 'focus'), (0.5, 'focus'), (0.75, 'charge'), (WINDUP, 'charge'), (BACK, 'windup'),
            (THROW, 'throw'), (LAUNCH + 0.2, 'throw'), (LAUNCH + 0.45, 'relax'), (LAUNCH + 0.7, 'rest')]
ARM_BONES = [('arm_left', 'arm_right'), ('left_upper_arm', 'right_upper_arm'), ('left_arm', 'right_arm')]
HEAD_KEYS = [(0.0, 0), (0.15, 0), (0.42, 9), (WINDUP, 5), (BACK, -11), (THROW, 8), (LAUNCH + 0.2, 5), (LAUNCH + 0.65, 0)]


def exact(points):
    return {t(k): vec(v) for k, v in points}


def actor_animation():
    left = [(k, ARM_POSES[pose]) for k, pose in ARM_KEYS] + [(ACTOR_LEN, ARM_POSES['rest'])]
    right = [(k, [v[0], -v[1], -v[2]]) for k, v in left]
    bones = {'root_part': {
        'position': dense_keys(actor_pos, ACTOR_LEN, 0.02, KEY_TIMES),
        'rotation': dense_keys(lambda x: [PITCH(x)[0] - 1.6 * jolt(x), 0.0, tremble(x)], ACTOR_LEN, 0.15, KEY_TIMES, step=0.0125),
        'scale': dense_keys(actor_scale, ACTOR_LEN, 0.004, KEY_TIMES)}}
    for left_bone, right_bone in ARM_BONES:
        bones[left_bone] = {'rotation': exact(left)}
        bones[right_bone] = {'rotation': exact(right)}
    bones['head'] = {'rotation': exact([(k, [v, 0, 0]) for k, v in HEAD_KEYS] + [(ACTOR_LEN, [0, 0, 0])])}
    sounds = {
        t(0.08): [{'effect': 'move.darkpulse.gather'}],
        t(0.12): [{'effect': 'move.darkpulse.charge'}],
        t(LAUNCH - 0.02): [{'effect': 'move.darkpulse.launch'}, {'effect': 'move.darkpulse.whoosh'}],
    }
    for i, p in enumerate(PULSES):
        sounds[t(p - 0.03)] = [{'effect': f'move.darkpulse.pulse{i + 1}'}]
    return {
        'animation_length': ACTOR_LEN,
        'bones': bones,
        'particle_effects': {t(T0): [{'effect': f'cobblemon:darkpulse_{n}', 'locator': 'root'} for n in ('aura', 'motes')]},
        'sound_effects': {k: sounds[k] for k in sorted(sounds, key=float)},
    }


def target_animation():
    """A target the move hurt: thrown back by the burst, shuddering, then finding its feet again."""
    I = IMPACT
    pos = keyed([(0, (0, 0, 0)), (I, (0, 0, 0)), (I + 0.05, (0, 1.6, 5.5), 'o'), (I + 0.13, (0, 1.0, 7.5)),
                 (I + 0.3, (0, 0, 4.6)), (I + 0.5, (0, 0, 1.8)), (I + 0.75, (0, 0, 0))])
    pitch = keyed([(0, 0), (I, 0), (I + 0.05, -14, 'o'), (I + 0.13, -11), (I + 0.3, -5), (I + 0.5, 1.5), (I + 0.75, 0)])
    scale = keyed([(0, (1, 1, 1)), (I, (1, 1, 1)), (I + 0.04, (1.08, 0.9, 1.08), 'o'), (I + 0.14, (0.96, 1.05, 0.96)),
                   (I + 0.3, (1, 1, 1))])
    keys = (I, I + 0.04, I + 0.05, I + 0.13, I + 0.14, I + 0.3, I + 0.5, I + 0.75)

    def shudder(x):
        if x <= I:
            return 0.0
        return 4.0 * math.exp(-(x - I) * 4.5) * smooth((x - I) / 0.03) * math.sin(2 * math.pi * 13 * (x - I))

    length = r(I + 0.8)
    return {
        'animation_length': length,
        'bones': {'root_part': {
            'position': dense_keys(pos, length, 0.02, keys),
            'rotation': dense_keys(lambda x: [pitch(x)[0], 0.0, shudder(x)], length, 0.15, keys, step=0.0125),
            'scale': dense_keys(scale, length, 0.005, keys)}},
        # the burst itself (Java) and its particles come with it
        'sound_effects': {t(I - 0.01): [{'effect': 'impact.dark'}, {'effect': 'move.darkpulse.impact'}, {'effect': 'move.darkpulse.boom'}],
                          t(I + 0.4): [{'effect': 'move.darkpulse.fade'}]},
    }


def guard_animation():
    """Something stopped the move (Protect, a substitute): the target is only pushed."""
    I = IMPACT
    pos = [(0.0, [0, 0, 0]), (I, [0, 0, 0]), (I + 0.06, [0, -0.3, 1.8]), (I + 0.16, [0, -0.2, 1.5]), (I + 0.4, [0, 0, 0])]
    sc = [(0.0, [1, 1, 1]), (I, [1, 1, 1]), (I + 0.06, [1.03, 0.97, 1.03]), (I + 0.2, [1, 1, 1]), (I + 0.4, [1, 1, 1])]
    return {
        'animation_length': r(I + 0.45),
        'bones': {'root_part': {'position': exact(pos), 'scale': exact(sc)}},
        'sound_effects': {t(I - 0.01): [{'effect': 'move.darkpulse.guard'}], t(I + 0.3): [{'effect': 'move.darkpulse.fade'}]},
    }


def dodge_animation():
    """A target the move missed: hops to its left, and the sphere tears past on its right (see PulseStage)."""
    D = IMPACT - 0.22
    pos = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.1, [6.5, 3.4, 0.8]), (D + 0.22, [11, 2.8, 1.2]), (D + 0.34, [12.5, 0, 1.0]),
           (D + 0.6, [10, 0, 0.6]), (D + 0.95, [0, 0, 0])]
    rot = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.1, [0, 0, 7]), (D + 0.22, [0, 0, 4]), (D + 0.34, [0, 0, -3]),
           (D + 0.5, [0, 0, 0]), (D + 0.95, [0, 0, 0])]
    return {
        'animation_length': r(D + 0.95),
        'bones': {'root_part': {'position': exact(pos), 'rotation': exact(rot)}},
        'sound_effects': {t(IMPACT - 0.05): [{'effect': 'move.darkpulse.miss'}], t(IMPACT + 0.2): [{'effect': 'move.darkpulse.fade'}]},
    }


def build_animation_file():
    return {'format_version': '1.8.0', 'animations': {
        'animation.darkpulse.actor': actor_animation(),
        'animation.darkpulse.target': target_animation(),
        'animation.darkpulse.guard': guard_animation(),
        'animation.darkpulse.dodge': dodge_animation()}}


# ================================================================= the action effect
def play(anim):
    return f"q.play_animation(q.bedrock_stateful('darkpulse', '{anim}', 'endures_primary_animations'))"


# What the battle reported decides what plays; nothing here works anything out for itself.
USER = "q.entity.is_user == true"
FOE = "q.entity.is_user == false"
# Cobblemon 1.7.3 credits a move with everything up to the next move, ability or activate line, so when Dark
# Pulse is the last move of a turn and misses, the target's end-of-turn damage (sandstorm, poison, burn,
# Leech Seed...) makes q.hurt true as well as q.missed. A miss is a miss, whatever hurt it later.
FOE_HIT = f"{FOE} && q.hurt(q.entity.uuid) == true && q.missed(q.entity.uuid) == false"
FOE_MISSED = f"{FOE} && q.missed(q.entity.uuid) == true"
FOE_GUARDED = f"{FOE} && q.hurt(q.entity.uuid) == false && q.missed(q.entity.uuid) == false"
# With nobody left to aim at there is no q.target, and asking the battle about it throws, which cancels the whole
# effect; its width just reads 0.
AIMED = "q.target.width > 0"
HURT = "q.hurt(q.target.uuid) == true"
MISSED = "q.missed(q.target.uuid) == true"


def tint_call(who, colour, strength, flash, delay, rise, hold, fall):
    args = [*colour, strength, flash, delay, rise, hold, fall]
    return f"q.{who}.model_tint({', '.join(str(r(a)) for a in args)})"


def build_effect_file():
    # Every keyframe costs a server tick in 1.7.3, so the whole start is one `parallel` (one tick).
    user_tint = tint_call('user', USER_TINT, USER_TINT_STRENGTH, 0, GATHER0 - 0.05, FULL - GATHER0, LAUNCH - FULL - 0.02, 0.3)
    target_tint = tint_call('target', TARGET_TINT, TARGET_TINT_STRENGTH, TARGET_FLASH, IMPACT - 0.01, 0.03, 0.06, 0.28)
    start = [
        {'type': 'entity_molang', 'entityCondition': USER, 'expressions': [play('actor')]},
        {'type': 'entity_molang', 'entityCondition': FOE_HIT, 'expressions': [play('target')]},
        {'type': 'entity_molang', 'entityCondition': FOE_GUARDED, 'expressions': [play('guard')]},
        {'type': 'entity_molang', 'entityCondition': FOE_MISSED, 'expressions': [play('dodge')]},
        # the Java side: the pulse itself, the dark aura on the user's body, the target lit by the flash
        # (each returns 0 and does nothing if its hook isn't there; with no target the sphere flies off ahead)
        {'type': 'molang', 'expressions': f"({AIMED}) ? q.user.pulse_effect('darkpulse', q.target, {HURT}, {MISSED}) "
                                          ": q.user.pulse_effect('darkpulse', 0, 0, 1)"},
        {'type': 'molang', 'expressions': user_tint},
        {'type': 'molang', 'expressions': f"({AIMED}) ? (({HURT} && !({MISSED})) ? {target_tint} : 0) : 0"},
    ]
    # the parallel above already took a tick; the HP bar drops as the pulse bursts, and the timeline runs on
    # while the shockwaves fade
    return {'timeline': [
        {'type': 'add_holds', 'holds': ['effects']},
        {'type': 'parallel', 'keyframes': start},
        {'type': 'pause', 'pause': r(IMPACT - 0.05)},
        {'type': 'remove_holds', 'holds': ['effects']},
        {'type': 'pause', 'pause': TAIL},
    ]}


# ================================================================= the pulse style (client resource, read by Java)
def build_style_file():
    def effects(*names):
        return [f'cobblemon:darkpulse_{n}' for n in names]
    return {
        'texture': TEXTURE,
        'time': {'gather': GATHER, 'form': FORM, 'pulses': PULSES, 'full': FULL, 'windup': WINDUP, 'launch': LAUNCH,
                 'impact': IMPACT, 'end': END},
        'gathering': GATHERING, 'sphere': SPHERE, 'flight': FLIGHT, 'burst': BURST, 'miss': MISS, 'shake': SHAKE,
        'particles': {'sphere': effects('spark', 'wisp'), 'launch': effects('launch'), 'trail': effects('trail', 'trailshard'),
                      'burst': effects('burstsmoke', 'shards', 'burstsparks'), 'scatter': effects('dissolve'),
                      'miss': effects('miss', 'dissolve')},
    }


# ================================================================= sounds (aliases of Cobblemon's and Minecraft's own files)
def variants(name, count, volume, pitch):
    return [(f"{name}{i}", volume, pitch) for i in range(1, count + 1)]


SOUND_EVENTS = {
    'move.darkpulse.gather': [('minecraft:mob/illusion_illager/prepare_blind', 1.0, 0.75)],     # a dark breath as it begins
    'move.darkpulse.charge': variants('minecraft:mob/warden/sonic_charge', 4, 0.75, 1.33),     # power rising, at its height as the sphere is thrown
    'move.darkpulse.pulse1': variants('minecraft:mob/warden/heartbeat_', 4, 1.0, 0.9),         # one deep beat with every jolt of the sphere
    'move.darkpulse.pulse2': variants('minecraft:mob/warden/heartbeat_', 4, 1.0, 1.0),
    'move.darkpulse.pulse3': variants('minecraft:mob/warden/heartbeat_', 4, 1.0, 1.12),
    'move.darkpulse.launch': [('minecraft:mob/breeze/shoot', 0.9, 0.62)],                      # the sphere tearing loose
    'move.darkpulse.whoosh': variants('minecraft:item/mace/smash_air', 3, 0.7, 0.65),          # ... and rushing off
    'move.darkpulse.impact': variants('minecraft:mob/warden/sonic_boom', 4, 0.7, 1.35),        # the burst, with Cobblemon's own impact.dark
    'move.darkpulse.boom': variants('minecraft:random/explode', 4, 0.5, 0.6),
    'move.darkpulse.guard': [(f'cobblemon:move/impact_generic/impact_generic_dark_{i}', 0.6, 1.15) for i in range(1, 9)],
    'move.darkpulse.miss': variants('minecraft:item/mace/smash_air', 3, 0.5, 0.95),            # rushing past
    'move.darkpulse.fade': variants('minecraft:enchant/soulspeed/soulspeed', 5, 0.8, 0.65),    # the last wisps going out
}


def update_sounds():
    with open(SOUNDS) as f:
        sounds = json.load(f)
    for key, entries in SOUND_EVENTS.items():
        sounds[key] = {'sounds': [{'name': name, 'volume': volume, 'pitch': pitch} for name, volume, pitch in entries]}
    for stale in [k for k in sounds if k.startswith('move.darkpulse.') and k not in SOUND_EVENTS]:
        del sounds[stale]
    with open(SOUNDS, 'w') as f:
        f.write(json.dumps(sounds, indent=2) + '\n')
    print('updated', os.path.relpath(SOUNDS, ROOT), f'({len(SOUND_EVENTS)} move.darkpulse.* events)')


# ================================================================= output
def all_particles():
    return [p_aura(), p_motes(), p_spark(), p_wisp(), p_launch(), p_trail(), p_trailshard(),
            p_shards(), p_burstsparks(), p_burstsmoke(), p_dissolve(), p_miss()]


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write('\n')
    print('wrote', os.path.relpath(path, ROOT))


if __name__ == '__main__':
    os.makedirs(PART_DIR, exist_ok=True)
    wanted = set()
    for p in all_particles():
        pid = p['particle_effect']['description']['identifier'].split(':')[1]
        wanted.add(pid + '.particle.json')
        write(os.path.join(PART_DIR, pid + '.particle.json'), p)
    for stale in set(os.listdir(PART_DIR)) - wanted:
        os.remove(os.path.join(PART_DIR, stale))
        print('removed stale', stale)
    write(ANIM_OUT, build_animation_file())
    write(EFFECT_OUT, build_effect_file())
    write(STYLE_OUT, build_style_file())
    update_sounds()
