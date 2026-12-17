"""Generates X-Scissor's particle effects, generic animation file, action effect, slash style and sounds.

Outputs (paths relative to the repo root):
  src/main/resources/assets/cobblemon/bedrock/particles/moves/xscissor/*.particle.json
  src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/xscissor.animation.json
  src/main/resources/data/cobblemon/action_effects/moves/xscissor.json
  src/main/resources/assets/cobblemon_extra_move_animation/slash_effects/xscissor.json  (the blades, drawn by Java)
  src/main/resources/assets/cobblemon/sounds.json  (only its move.xscissor.* entries)

Edit the constants below and re-run `python3 docs/tools/xscissor_gen.py`; don't hand-edit the outputs.
The textures come from docs/tools/xscissor_textures.py. Design notes: docs/xscissor_assets.md.

How the pieces fit (the user rushes in, cuts twice, leaps back, and the X it left bursts on the target):
- One `parallel` keyframe starts everything in the same server tick; from then on the user's animation, the
  target's animation and the blades all run on the client's clock, so they stay in step.
- The blades are drawn by Java (client/slash/SlashScene): the user's glow, the two cuts, the cross they leave,
  its burst, the pieces it breaks into. The action effect starts them with
  `q.user.slash_effect('xscissor', q.target, <hurt>, <missed>)`; the numbers below (times, sizes, shake) are
  written to the slash style file, so both sides keep the same clock.
- The particles add the fine grain: sparks where the blades cross, sparks and splinters off the burst, motes
  off the blades as they break. Java spawns them where the blades are, so they can't drift away from them.
- The rush has to end at the target whatever the distance: the server measures it once (v.xs_units), and one
  of the `dash_*` animations, each made for a distance, carries the user there and back.
- The target plays `target` if the move hurt it (jerked by each cut, thrown back by the burst), `guard` if
  something stopped the move (Protect, a substitute), `dodge` if it missed (it leaps aside before the cuts).
- Damage and accuracy are the battle's; nothing here changes them.
"""
import json, math, os, re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
RES = os.path.join(ROOT, 'src/main/resources')
PART_DIR = os.path.join(RES, 'assets/cobblemon/bedrock/particles/moves/xscissor')
ANIM_OUT = os.path.join(RES, 'assets/cobblemon/bedrock/generic/animations/moves/xscissor.animation.json')
EFFECT_OUT = os.path.join(RES, 'data/cobblemon/action_effects/moves/xscissor.json')
STYLE_OUT = os.path.join(RES, 'assets/cobblemon_extra_move_animation/slash_effects/xscissor.json')
SOUNDS = os.path.join(RES, 'assets/cobblemon/sounds.json')

# ---------------------------------------------------------------- timing (seconds from the start of the move)
# 1. preparation
READY = 0.04             # the user starts to glow and drops into a crouch
GLINTS = [0.19, 0.24]    # light catches on its blades, first on its left, then on its right
# 2. the rush
DASH = 0.32
ARRIVE = 0.42
# 3. the cuts: one from the user's upper left, the next from its upper right
CUTS = [0.42, 0.55]
CUT = 0.10               # each takes this long across the target
CROSS = CUTS[1] + CUT / 2   # ... so the second goes through the first here
LEAP0, LEAP1 = 0.66, 0.88   # the user leaps back to its place
# 4. the burst: the HP bar drops
IMPACT = 0.80
# 5. the cross breaks apart
BREAK = 1.12
END = 1.9                # nothing of the blades is left after this
ACTOR_LEN = 1.25
TAIL = 0.95              # the timeline runs on this long after the hit, while the pieces fade

# ---------------------------------------------------------------- the rush
DASH_POWER = 1.6         # share of the way = (share of the time) ^ this; SlashScene.rushed uses the same
DASH_STEP = 8            # model units between dash variants (half a block at scale 1)
DASH_VARIANTS = 32       # dash_0 .. dash_32 cover 0 .. 256 units
STOP = 0.5               # the user stops with its middle this many max(width, height) from the target's body
SCALE_EXPR = ("v.xs_s = (q.user.species.hitbox_width > 0 && q.user.species.hitbox_fixed == 0)"
              " ? math.clamp(q.user.width / q.user.species.hitbox_width, 0.1, 8)"
              " : math.max(q.user.species.base_scale, 0.1)")
# -1 with nobody to rush at
DISTANCE_EXPR = (
    f"{SCALE_EXPR}; v.xs_units = (q.target.width > 0) ? math.clamp((q.user.distance_to_pos(q.target.x, q.target.y, q.target.z)"
    f" - 0.5 * q.target.width - {STOP} * math.max(q.user.width, q.user.height)) * 16 / v.xs_s, 0, {DASH_STEP * DASH_VARIANTS}) : -1"
)

# ---------------------------------------------------------------- the blades (written to the slash style; see SlashStyle.java)
TEXTURE = 'cobblemon_extra_move_animation:textures/effect/x_scissor.png'
USER = {'motes': 26, 'aura': 0.4, 'glints': GLINTS, 'lines': 7, 'stop': STOP}
CROSS_SHAPE = {'reach': {'scale': 0.62, 'add': 0.75, 'min': 1.2, 'max': 3.6},     # upper arms = the target's larger side x scale + add, clamped
               'angle': 46, 'lower': 0.8, 'lowest': 0.6, 'height': 0.55, 'bow': 0.05, 'bulge': 0.1, 'turn': 30,
               'gap': {'scale': 0.36, 'add': 0.15, 'min': 0.25, 'max': 1.2},        # in front of the target's hitbox: room for its limbs
               'behind': {'scale': 0.25, 'add': 0.1, 'min': 0.15, 'max': 0.8}}
BLADE = {'width': {'scale': 0.07, 'add': 0.02, 'min': 0.1, 'max': 0.26},          # half width = the upper arm x scale + add, clamped
         'thin': 0.36, 'swell': 1.7, 'trail': 0.34, 'trail_time': 0.26, 'echoes': 2, 'echo_gap': 0.1, 'needles': 5, 'halo': 0.6}
BURST = {'strokes': 4, 'sparks': 12, 'flash': 1.25, 'flash_time': 0.16}
PIECES = {'count': 17, 'time': 0.42, 'drift': 0.28}
BLOCKED = {'size': 0.85, 'gap': 0.2}
MISS = {'side': 0.3}
SHAKE = {'amplitude': 1.1, 'duration': 0.32, 'frequency': 17, 'full_range': 10, 'max_range': 32}
BREAK_POINTS = 6         # motes set off at this many points of each blade as it breaks

# ---------------------------------------------------------------- body tints (Java hook q.<who>.model_tint)
USER_TINT, USER_TINT_STRENGTH = (0.45, 1.0, 0.35), 0.4         # the glow on the user's own body as it gets ready
TARGET_TINT, TARGET_TINT_STRENGTH, TARGET_FLASH = (0.62, 1.0, 0.4), 0.55, 0.5    # the target lit green by the burst

# ---------------------------------------------------------------- palette (#AARRGGBB), the ramp of xscissor_textures.py
EMERALD = '#FF0B7B41'
GREEN = '#FF14A84B'
LEAF = '#FF3FCF3F'
LIME = '#FF84EC38'
YELLOW = '#FFBDFB55'
PALE = '#FFE2FF9C'
WHITE = '#FFFBFFEA'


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


T_SPARK = tex('generic/minihit', 39, 26)                  # 3 frames 13x13, left to right: a bold four-point spark (white)
T_ORB = tex('generic/orb/mediumfadeorb', 99, 9)          # 11 frames 9x9; the middle of frame 5 is 3x3 plain white
T_SPLINTER = tex('moves/xscissor_splinter', 48, 16)      # ours: three splinters of a blade, 16x16 each

UV_MOTE = {"uv": [48, 3], "uv_size": [3, 3]}              # only that: a square mote, like those Java draws round the user
UV_SPLINTER = {"uv": ["16 * math.floor(v.particle_random_4 * 2.999)", 0], "uv_size": [16, 16]}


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


# ================================================================= particles, spawned by Java at a point of the blades
# No entity there: the defaults stand in for its size, and the axes are the world's.
K = "(v.particle_age / v.particle_lifetime)"
ENTITY_DEFAULTS = "v.entity_width = 1; v.entity_height = 1;"


def world_burst(count, update, life):
    return {"minecraft:emitter_initialization": {"creation_expression": ENTITY_DEFAULTS},
            "minecraft:emitter_rate_instant": {"num_particles": count},
            "minecraft:emitter_lifetime_once": {"active_time": 0.1},
            "minecraft:emitter_shape_point": {},
            "minecraft:particle_initialization": {"per_update_expression": ";".join(["v.k = " + K] + list(update)) + ";"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": life},
            "minecraft:particle_initial_speed": 0}


def shown(ticks=2):
    """Size factor: 0 for a particle's first ticks, then 1. Cobblemon leaves it at the emitter for one tick and
    takes another to bring it to its first position, and a whole burst on one spot looks like dirt. Java sets the
    effects off early enough for the third tick to be the moment they belong to (SlashSequence.PARTICLE_LEAD)."""
    return f"math.clamp(v.particle_age * 100 - {5 * ticks - 1}, 0, 1)"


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


SPARK_SPIN = {"rotation": "90 * v.particle_random_3"}
MOTE_SPIN = spin(140)
HOT_TO_LIME = [(0.0, WHITE), (0.35, YELLOW), (1.0, LEAF)]
MOTE = [(0.0, WHITE), (0.25, PALE), (0.45, YELLOW), (0.65, LIME), (1.0, GREEN)]      # white for as long as it is over the white of the blades


def p_cross():
    """Sparks struck where the second blade cuts through the first."""
    comps = world_burst(10, ANY_WAY, "0.21 + 0.14 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.18 + (0.35 + 0.65 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.5))")
    comps["minecraft:particle_initial_spin"] = SPARK_SPIN
    sz = "(0.08 + 0.08 * v.particle_random_4) * (1 - 0.5 * v.k) * " + shown()
    return particle("xscissor_cross", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", HOT_TO_LIME, "1 - math.pow(v.k, 4)"))


def p_crossmotes():
    """... and the motes of energy that go with them."""
    comps = world_burst(9, ANY_WAY, "0.35 + 0.25 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.15 + (0.3 + 0.6 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2))", "-0.25 * v.k * v.k")
    comps["minecraft:particle_initial_spin"] = MOTE_SPIN
    sz = "(0.022 + 0.026 * v.particle_random_3) * (1 - math.pow(v.k, 2)) * " + shown()
    return particle("xscissor_crossmotes", T_ORB, comps, UV_MOTE, [sz, sz], tinting=ramp("v.k", MOTE, "1"))


def p_burst():
    """Sparks thrown off the burst."""
    comps = world_burst(14, UPWARDS, "0.29 + 0.2 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.4 + (0.8 + 1.4 * v.particle_random_3) * (1 - math.pow(1 - v.k, 3))")
    comps["minecraft:particle_initial_spin"] = SPARK_SPIN
    sz = "(0.1 + 0.1 * v.particle_random_4) * (1 - 0.6 * v.k) * " + shown()
    return particle("xscissor_burst", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", HOT_TO_LIME, "1 - math.pow(v.k, 4)"))


def p_burstmotes():
    """Motes of bug energy round the target, dropping and going out."""
    comps = world_burst(18, UPWARDS, "0.5 + 0.35 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.35 + (0.6 + 1.3 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.4))", "-0.7 * v.k * v.k")
    comps["minecraft:particle_initial_spin"] = MOTE_SPIN
    sz = "(0.026 + 0.036 * v.particle_random_3) * (1 - math.pow(v.k, 2)) * " + shown()
    return particle("xscissor_burstmotes", T_ORB, comps, UV_MOTE, [sz, sz],
                    tinting=ramp("math.min(v.k * (1 + 0.7 * v.particle_random_2), 1)", MOTE, "1"))


def p_splinters():
    """Splinters of the blades, tumbling. Their dark edges only show once they are clear of the white middle."""
    comps = world_burst(8, UPWARDS, "0.5 + 0.3 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.4 + (0.8 + 1.1 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.4))", "-0.9 * v.k * v.k")
    comps["minecraft:particle_initial_spin"] = spin(560)
    sz = "(0.09 + 0.08 * v.particle_random_3) * (1 - math.pow(v.k, 3)) * " + shown(3)
    return particle("xscissor_splinters", T_SPLINTER, comps, UV_SPLINTER, [sz, sz])


def p_dust():
    """What the blades crumble to (Java sets one off at each of several points along them): motes that drift up and go out."""
    update = ANY_WAY + ["v.dl = 0.12 * v.particle_random_4",
                        "v.sn = math.max(v.particle_age - v.dl, 0)",
                        "v.q = math.clamp(v.sn / (v.particle_lifetime - v.dl), 0, 1)"]
    comps = world_burst(4, update, "0.4 + 0.4 * v.particle_random_3")
    comps["minecraft:particle_motion_parametric"] = flung("0.06 + (0.15 + 0.3 * v.particle_random_4) * (1 - math.pow(1 - v.q, 2))", "0.22 * v.q")
    comps["minecraft:particle_initial_spin"] = MOTE_SPIN
    sz = "(0.022 + 0.028 * v.particle_random_2) * math.clamp(v.sn * 25, 0, 1) * (1 - math.pow(v.q, 2))"
    return particle("xscissor_dust", T_ORB, comps, UV_MOTE, [sz, sz],
                    tinting=ramp("v.q", [(0.0, PALE), (0.3, YELLOW), (0.6, LIME), (1.0, EMERALD)], "1"))


def p_blocked():
    """Cuts glancing off whatever stopped them."""
    comps = world_burst(12, ANY_WAY, "0.23 + 0.16 * v.particle_random_4")
    comps["minecraft:particle_motion_parametric"] = flung("0.2 + (0.5 + 0.8 * v.particle_random_3) * (1 - math.pow(1 - v.k, 3))")
    comps["minecraft:particle_initial_spin"] = SPARK_SPIN
    sz = "(0.08 + 0.07 * v.particle_random_4) * (1 - 0.6 * v.k) * " + shown()
    return particle("xscissor_blocked", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", HOT_TO_LIME, "1 - math.pow(v.k, 4)"))


# ================================================================= animations
# Model units are 1/16 block at the species' own scale: +x = the Pokemon's left, +y = up, +z = backwards.
# Rotations: +x leans forward, +y brings its left side to the front, +z leans to its left.
STEP = 0.025


def vec(v):
    return [r(c, 3) for c in v]


def dense_keys(fn, end, tol=0.02, extra=(), step=STEP, start=0.0):
    """Sample fn every `step` (plus `extra` times) from `start` to `end`; drop points that linear
    interpolation reproduces within `tol`."""
    n = int((end - start) / step + 1e-9)
    xs = sorted(set([r(start + i * step) for i in range(n + 1)] + [end] + [r(x) for x in extra if start <= x <= end]))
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


def exact(points):
    return {t(k): vec(v) for k, v in points}


# ---- the user: drops low, rushes in, cuts with its left side, then its right, and leaps back
DOWN = 0.22                              # lowest point of the crouch
HIT1, HIT2 = CUTS[0] + 0.07, CUTS[1] + 0.07     # each swing at its furthest
PITCH = keyed([(0, 0), (READY, 0), (DOWN, 11), (DASH, 13), (DASH + 0.05, 21, 'o'), (ARRIVE, 15), (HIT1, 10), (CUTS[1], 9), (HIT2, 14),
               (LEAP0 + 0.05, 2), (LEAP0 + 0.12, -8), (LEAP1, -2), (LEAP1 + 0.07, 4), (LEAP1 + 0.22, 0)])
YAW = keyed([(0, 0), (DOWN, 0), (DASH, -10), (ARRIVE, -20), (HIT1, 24, 'o'), (CUTS[1], 27), (HIT2, -25, 'o'), (LEAP0, -23), (LEAP1, -5), (LEAP1 + 0.15, 0)])
ROLL = keyed([(0, 0), (DASH, 0), (ARRIVE, 5), (HIT1, -8, 'o'), (CUTS[1], -6), (HIT2, 8, 'o'), (LEAP0, 7), (LEAP1, 0)])
SCALE = keyed([(0, (1, 1, 1)), (READY, (1, 1, 1)), (DOWN, (1.05, 0.91, 1.05)), (DASH, (1.05, 0.9, 1.06)), (DASH + 0.05, (0.94, 1.0, 1.14), 'o'),
               (ARRIVE + 0.04, (1, 1, 1)), (LEAP1 - 0.02, (1, 1, 1)), (LEAP1 + 0.05, (1.05, 0.94, 1.05)), (LEAP1 + 0.17, (1, 1, 1))])
KEY_TIMES = [READY, DOWN, DASH, DASH + 0.05, ARRIVE, ARRIVE + 0.04, HIT1, CUTS[1], HIT2, LEAP0, LEAP0 + 0.05, LEAP0 + 0.12,
             LEAP1 - 0.02, LEAP1, LEAP1 + 0.05, LEAP1 + 0.07, LEAP1 + 0.15, LEAP1 + 0.17, LEAP1 + 0.22]
DRAWN_BACK = keyed([(0, 0), (READY, 0), (DOWN, 1.6), (DASH, 2.2), (ARRIVE, 0), (HIT1, -2.2, 'o'), (CUTS[1], -0.8), (HIT2, -2.6, 'o'), (LEAP0, -1.6), (LEAP1, 0)])
CROUCH = keyed([(0, 0), (READY, 0), (DOWN, -1.1), (DASH, -1.2), (DASH + 0.04, 0)])


def rushed(x):
    """Share of its way to the target the user has covered."""
    return clamp((x - DASH) / (ARRIVE - DASH), 0.0, 1.0) ** DASH_POWER


def returned(x):
    return smooth((x - LEAP0) / (LEAP1 - LEAP0))


def dash_animation(units):
    """The user's way to a target this many model units off, and back (everything else it does is in `actor`)."""
    hop = min(8.0, 3.0 + 0.1 * units)

    def position(x):
        back = returned(x)
        return [0.0, CROUCH(x)[0] + hop * math.sin(math.pi * clamp((x - LEAP0) / (LEAP1 - LEAP0), 0, 1)),
                DRAWN_BACK(x)[0] - units * rushed(x) * (1 - back)]
    return {'animation_length': ACTOR_LEN,
            'bones': {'root_part': {'position': dense_keys(position, ACTOR_LEN, 0.04, KEY_TIMES, step=0.0125)}}}


# Pokemon with arms cut with them (the others throw their whole body into it)
ARM_POSES = {           # left-arm delta [x, y, z] degrees; the right arm mirrors it
    'rest': [0, 0, 0],
    'ready': [-55, -20, -35],    # spread to the side, blades out
    'raised': [-135, -35, 15],   # up and out, ready to come down
    'cut': [-42, 42, 22],        # down and across to the other side
    'relax': [-14, 10, 4],
}
LEFT_KEYS = [(0.0, 'rest'), (READY, 'rest'), (DOWN, 'ready'), (DASH, 'ready'), (CUTS[0], 'raised'), (HIT1, 'cut'), (LEAP0, 'cut'),
             (LEAP1, 'relax'), (LEAP1 + 0.2, 'rest')]
RIGHT_KEYS = [(0.0, 'rest'), (READY, 'rest'), (DOWN, 'ready'), (DASH, 'ready'), (CUTS[0], 'raised'), (CUTS[1], 'raised'), (HIT2, 'cut'), (LEAP0 + 0.06, 'cut'),
              (LEAP1 + 0.02, 'relax'), (LEAP1 + 0.22, 'rest')]
ARM_BONES = [('arm_left', 'arm_right'), ('left_upper_arm', 'right_upper_arm'), ('left_arm', 'right_arm')]
HEAD = [(0.0, 0), (READY, 0), (DOWN, -8), (DASH, -10), (ARRIVE, -8), (HIT2, -4), (LEAP1, 2), (LEAP1 + 0.2, 0)]     # its eyes stay on the target


def actor_animation():
    left = [(k, ARM_POSES[pose]) for k, pose in LEFT_KEYS] + [(ACTOR_LEN, ARM_POSES['rest'])]
    right = [(k, [v[0], -v[1], -v[2]]) for k, v in [(k, ARM_POSES[pose]) for k, pose in RIGHT_KEYS] + [(ACTOR_LEN, ARM_POSES['rest'])]]
    bones = {'root_part': {
        'rotation': dense_keys(lambda x: [PITCH(x)[0], YAW(x)[0], ROLL(x)[0]], ACTOR_LEN, 0.2, KEY_TIMES, step=0.0125),
        'scale': dense_keys(SCALE, ACTOR_LEN, 0.004, KEY_TIMES)}}
    for left_bone, right_bone in ARM_BONES:
        bones[left_bone] = {'rotation': exact(left)}
        bones[right_bone] = {'rotation': exact(right)}
    bones['head'] = {'rotation': exact([(k, [v, 0, 0]) for k, v in HEAD] + [(ACTOR_LEN, [0, 0, 0])])}
    # each sound starts early enough for its loudest moment to fall where it belongs
    sounds = {
        t(READY): [{'effect': 'move.xscissor.ready'}],
        t(DASH - 0.03): [{'effect': 'move.xscissor.dash'}],
        t(CUTS[0] - 0.02): [{'effect': 'move.xscissor.slash1'}, {'effect': 'move.xscissor.edge1'}],
        t(CUTS[1] - 0.02): [{'effect': 'move.xscissor.slash2'}, {'effect': 'move.xscissor.edge2'}],
        t(CROSS - 0.02): [{'effect': 'move.xscissor.cross'}],
    }
    return {
        'animation_length': ACTOR_LEN,
        'bones': bones,
        'sound_effects': {k: sounds[k] for k in sorted(sounds, key=float)},
    }


# ---- the target
MID1, MID2 = CUTS[0] + CUT / 2, CROSS        # each blade is in the middle of it here


def target_animation():
    """A target the move hurt: jerked aside by each cut, then thrown back as the cross bursts."""
    I = IMPACT
    # the first cut goes from its right to its left, the second the other way
    pos = keyed([(0, (0, 0, 0)), (MID1, (0, 0, 0)), (MID1 + 0.03, (1.7, -0.3, 0.9), 'o'), (MID2, (0.6, 0, 0.5)), (MID2 + 0.03, (-1.9, -0.3, 1.3), 'o'),
                 (MID2 + 0.14, (-0.5, 0, 0.6)), (I, (-0.3, 0, 0.5)), (I + 0.05, (0, 1.6, 5.2), 'o'), (I + 0.12, (0, 1.1, 6.8)), (I + 0.28, (0, 0, 4.2)),
                 (I + 0.46, (0, 0, 1.6)), (I + 0.68, (0, 0, 0))])
    lean = keyed([(0, (0, 0)), (MID1, (0, 0)), (MID1 + 0.03, (-3, 8), 'o'), (MID2, (-1, 2)), (MID2 + 0.03, (-4, -9), 'o'), (MID2 + 0.14, (-1, -2)), (I, (0, 0)),
                  (I + 0.05, (-14, 0), 'o'), (I + 0.12, (-11, 0)), (I + 0.28, (-5, 0)), (I + 0.46, (1.5, 0)), (I + 0.68, (0, 0))])
    scale = keyed([(0, (1, 1, 1)), (I, (1, 1, 1)), (I + 0.04, (1.08, 0.9, 1.08), 'o'), (I + 0.13, (0.96, 1.05, 0.96)), (I + 0.28, (1, 1, 1))])
    keys = (MID1, MID1 + 0.03, MID2, MID2 + 0.03, MID2 + 0.14, I, I + 0.04, I + 0.05, I + 0.12, I + 0.13, I + 0.28, I + 0.46, I + 0.68)

    def shudder(x):
        if x <= I:
            return 0.0
        return 4.0 * math.exp(-(x - I) * 5.0) * smooth((x - I) / 0.03) * math.sin(2 * math.pi * 13 * (x - I))

    length = r(I + 0.72)
    return {
        'animation_length': length,
        'bones': {'root_part': {
            'position': dense_keys(pos, length, 0.02, keys, step=0.0125),
            'rotation': dense_keys(lambda x: [lean(x)[0], 0.0, lean(x)[1] + shudder(x)], length, 0.15, keys, step=0.0125),
            'scale': dense_keys(scale, length, 0.005, keys)}},
        'sound_effects': {t(I - 0.11): [{'effect': 'move.xscissor.burst'}], t(I - 0.05): [{'effect': 'impact.bug'}],
                          t(I - 0.01): [{'effect': 'move.xscissor.impact'}], t(BREAK): [{'effect': 'move.xscissor.break'}]},
    }


def guard_animation():
    """Something stopped the move (Protect, a substitute): the target is only pushed."""
    I = IMPACT
    pos = [(0.0, [0, 0, 0]), (I, [0, 0, 0]), (I + 0.06, [0, -0.3, 1.7]), (I + 0.15, [0, -0.2, 1.4]), (I + 0.38, [0, 0, 0])]
    sc = [(0.0, [1, 1, 1]), (I, [1, 1, 1]), (I + 0.06, [1.03, 0.97, 1.03]), (I + 0.2, [1, 1, 1]), (I + 0.38, [1, 1, 1])]
    return {
        'animation_length': r(I + 0.42),
        'bones': {'root_part': {'position': exact(pos), 'scale': exact(sc)}},
        'sound_effects': {t(I - 0.05): [{'effect': 'move.xscissor.guard'}], t(I + 0.05): [{'effect': 'move.xscissor.break'}]},
    }


def dodge_animation():
    """A target the move missed: leaps to its left as the user rushes in, and the blades cut the air on its right (see SlashStage)."""
    D = 0.25
    pos = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.08, [6.5, 3.6, 0.8]), (D + 0.17, [12, 3.0, 1.6]), (D + 0.27, [14, 0, 1.6]), (D + 0.62, [13.5, 0, 1.6]),
           (D + 0.98, [0, 0, 0])]
    rot = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.08, [0, 0, 8]), (D + 0.17, [0, 0, 5]), (D + 0.27, [0, 0, -3]), (D + 0.42, [0, 0, 0]), (D + 0.98, [0, 0, 0])]
    return {
        'animation_length': r(D + 1.0),
        'bones': {'root_part': {'position': exact(pos), 'rotation': exact(rot)}},
        'sound_effects': {t(D): [{'effect': 'move.xscissor.dodge'}]},
    }


def build_animation_file():
    animations = {
        'animation.xscissor.actor': actor_animation(),
        'animation.xscissor.target': target_animation(),
        'animation.xscissor.guard': guard_animation(),
        'animation.xscissor.dodge': dodge_animation()}
    for k in range(DASH_VARIANTS + 1):
        animations[f'animation.xscissor.dash_{k}'] = dash_animation(k * DASH_STEP)
    return {'format_version': '1.8.0', 'animations': animations}


# ================================================================= the action effect
def play(anim):
    return f"q.play_animation(q.bedrock_stateful('xscissor', '{anim}', 'endures_primary_animations'))"


# What the battle reported decides what plays; nothing here works anything out for itself.
IS_USER = "q.entity.is_user == true"
FOE = "q.entity.is_user == false"
# Cobblemon 1.7.3 credits a move with everything up to the next move, ability or activate line, so when X-Scissor is
# the last move of a turn and misses, the target's end-of-turn damage (sandstorm, poison, burn, Leech Seed...) makes
# q.hurt true as well as q.missed. A miss is a miss, whatever hurt it later.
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
    # Every keyframe costs a server tick in 1.7.3, so after the one that measures the way the whole start is one
    # `parallel` (one tick). Only the keyframes whose condition holds send anything.
    user_tint = tint_call('user', USER_TINT, USER_TINT_STRENGTH, 0, READY, DOWN - READY, DASH - DOWN, 0.14)
    # the target lights up with the burst
    target_tint = tint_call('target', TARGET_TINT, TARGET_TINT_STRENGTH, TARGET_FLASH, IMPACT, 0.03, 0.05, 0.24)
    start = [{'type': 'entity_molang', 'entityCondition': IS_USER, 'expressions': [play('actor')]}]
    half = DASH_STEP / 2
    for k in range(DASH_VARIANTS + 1):
        low = [f"v.xs_units >= {k * DASH_STEP - half:g}"] if k > 0 else []          # the first one also stands for "nobody there"
        high = [f"v.xs_units < {k * DASH_STEP + half:g}"] if k < DASH_VARIANTS else []
        start.append({'type': 'entity_molang', 'condition': ' && '.join(low + high), 'entityCondition': IS_USER, 'expressions': [play(f'dash_{k}')]})
    start += [
        {'type': 'entity_molang', 'entityCondition': FOE_HIT, 'expressions': [play('target')]},
        {'type': 'entity_molang', 'entityCondition': FOE_GUARDED, 'expressions': [play('guard')]},
        {'type': 'entity_molang', 'entityCondition': FOE_MISSED, 'expressions': [play('dodge')]},
        # the Java side: the blades themselves, the glow on the user's body, the target lit by the burst
        # (each returns 0 and does nothing if its hook isn't there; with no target the blades cut the air ahead)
        {'type': 'molang', 'expressions': f"({AIMED}) ? q.user.slash_effect('xscissor', q.target, {HURT}, {MISSED}) "
                                          ": q.user.slash_effect('xscissor', 0, 0, 1)"},
        {'type': 'molang', 'expressions': user_tint},
        {'type': 'molang', 'expressions': f"({AIMED}) ? (({HURT} && !({MISSED})) ? {target_tint} : 0) : 0"},
    ]
    # the parallel above already took a tick; the HP bar drops as the cross bursts, and the timeline runs on while
    # it breaks apart
    return {'timeline': [
        {'type': 'add_holds', 'holds': ['effects']},
        {'type': 'molang', 'expressions': DISTANCE_EXPR},
        {'type': 'parallel', 'keyframes': start},
        {'type': 'pause', 'pause': r(IMPACT - 0.05)},
        {'type': 'remove_holds', 'holds': ['effects']},
        {'type': 'pause', 'pause': TAIL},
    ]}


# ================================================================= the slash style (client resource, read by Java)
def build_style_file():
    def effects(*names):
        return [f'cobblemon:xscissor_{n}' for n in names]
    return {
        'texture': TEXTURE,
        'time': {'ready': READY, 'dash': DASH, 'arrive': ARRIVE, 'cuts': CUTS, 'cut': CUT, 'impact': IMPACT, 'break': BREAK, 'end': END},
        'user': USER, 'cross': CROSS_SHAPE, 'blade': BLADE, 'burst': BURST, 'pieces': PIECES, 'blocked': BLOCKED, 'miss': MISS, 'shake': SHAKE,
        'particles': {'cross': effects('cross', 'crossmotes'), 'burst': effects('burst', 'burstmotes', 'splinters'),
                      'break': effects('dust'), 'break_points': BREAK_POINTS, 'blocked': effects('blocked')},
    }


# ================================================================= sounds (aliases of Cobblemon's and Minecraft's own files)
def variants(name, numbers, volume, pitch):
    return [(f"{name}{i}", volume, pitch) for i in numbers]


SOUND_EVENTS = {
    'move.xscissor.ready': variants('minecraft:item/axe/scrape', (1, 2, 3), 1.0, 1.45),                   # blades drawn over each other
    'move.xscissor.dash': variants('minecraft:item/trident/throw', (1, 2), 0.7, 0.95),                    # it rushes in
    'move.xscissor.slash1': [('cobblemon:move/aerialace/aerialace_actor_2', 0.9, 1.2)],                   # each cut: air and edge
    'move.xscissor.slash2': [('cobblemon:move/aerialace/aerialace_actor_2', 1.0, 1.38)],
    'move.xscissor.edge1': variants('minecraft:entity/player/attack/sweep', (1, 2, 3, 6), 0.7, 1.3),
    'move.xscissor.edge2': variants('minecraft:entity/player/attack/sweep', (1, 2, 3, 6), 0.8, 1.5),
    'move.xscissor.cross': variants('minecraft:entity/player/attack/crit', (1, 2, 3), 0.45, 1.65),        # sparks as the blades meet
    'move.xscissor.burst': [('cobblemon:move/aerialace/aerialace_target', 1.0, 1.1)],                     # the cross bursts, with Cobblemon's own impact.bug
    'move.xscissor.impact': [('cobblemon:move/bodyslam/bodyslam_target', 0.7, 1.2)],
    'move.xscissor.break': variants('minecraft:block/amethyst_cluster/break', (1, 2, 3, 4), 0.9, 1.4),    # ... and falls to pieces
    'move.xscissor.guard': variants('cobblemon:move/impact_generic/impact_generic_bug_', range(1, 9), 0.55, 1.2),
    'move.xscissor.dodge': variants('minecraft:entity/player/attack/sweep', (4, 5, 7), 0.5, 0.8),         # the target leaps aside
}


def update_sounds():
    with open(SOUNDS) as f:
        sounds = json.load(f)
    for key, entries in SOUND_EVENTS.items():
        sounds[key] = {'sounds': [{'name': name, 'volume': volume, 'pitch': pitch} for name, volume, pitch in entries]}
    for stale in [k for k in sounds if k.startswith('move.xscissor.') and k not in SOUND_EVENTS]:
        del sounds[stale]
    with open(SOUNDS, 'w') as f:
        f.write(json.dumps(sounds, indent=2) + '\n')
    print('updated', os.path.relpath(SOUNDS, ROOT), f'({len(SOUND_EVENTS)} move.xscissor.* events)')


# ================================================================= output
def all_particles():
    return [p_cross(), p_crossmotes(), p_burst(), p_burstmotes(), p_splinters(), p_dust(), p_blocked()]


def dumps(data):
    """indent=2, but arrays of plain numbers and strings stay on one line (keyframes, lists of effects)."""
    text = json.dumps(data, indent=2, ensure_ascii=False)
    return re.sub(r'\[\s+((?:-?[\d.e+-]+|"[^"\n]*")(?:,\s+(?:-?[\d.e+-]+|"[^"\n]*"))*)\s+\]',
                  lambda m: '[' + re.sub(r',\s+', ', ', m.group(1)) + ']', text)


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        f.write(dumps(data) + '\n')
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
