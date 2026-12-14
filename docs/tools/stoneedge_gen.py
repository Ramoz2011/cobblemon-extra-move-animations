"""Generates Stone Edge's particle effects, generic animation file, action effect, spike style and sounds.

Outputs (paths relative to the repo root):
  src/main/resources/assets/cobblemon/bedrock/particles/moves/stoneedge/*.particle.json
  src/main/resources/assets/cobblemon/bedrock/generic/animations/moves/stoneedge.animation.json
  src/main/resources/data/cobblemon/action_effects/moves/stoneedge.json
  src/main/resources/assets/cobblemon_extra_move_animation/spike_effects/stoneedge.json  (the rocks, drawn by Java)
  src/main/resources/assets/cobblemon/sounds.json  (only its move.stoneedge.* entries)

Edit the constants below and re-run `python3 docs/tools/stoneedge_gen.py`; don't hand-edit the outputs.
Design notes: docs/stoneedge_assets.md.

How the pieces fit (jagged stone spikes burst out of the ground round the target and strike it):
- One `parallel` keyframe starts everything in the same server tick; from then on the user's animation,
  the target's animations and the rocks all run on the client's clock, so they stay in step.
- The rocks themselves are 3D meshes drawn by Java (client/spike/SpikeSequence), wearing the textures of
  real stone blocks: pebbles rising round the user, a ring of spikes bursting out of the ground round the
  target, the big spikes thrusting in at it from its flanks and from behind, and the crumbling. Where each
  big spike goes into the target's body Java also spawns the impact burst, chips and dust (Snowstorm
  effects at a world point), so they land with the spike; bursts that crowd one small target share
  one set. The action effect starts them with `q.user.spike_effect('stoneedge', q.target, <hit>)`
  (HIT_TARGET below); the numbers
  below (times, sizes, shake) are written to the spike style file, so both sides keep the same clock.
- The user's animation fires the gathering particles (dust drawn in, grit hopping, earthy motes) and the
  dust ring of the slam. A fissure of dust runs along the ground from the user to the target (action
  effect, user -> target). The target always plays `field` (rumble, eruption, crumble and settling dust);
  `target` if the move hurt it (jolted by the strike, pinned, dropped), `dodge` if it missed.
- Damage, accuracy and the crit chance are the battle's; nothing here changes them.
"""
import json, math, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
RES = os.path.join(ROOT, 'src/main/resources')
PART_DIR = os.path.join(RES, 'assets/cobblemon/bedrock/particles/moves/stoneedge')
ANIM_OUT = os.path.join(RES, 'assets/cobblemon/bedrock/generic/animations/moves/stoneedge.animation.json')
EFFECT_OUT = os.path.join(RES, 'data/cobblemon/action_effects/moves/stoneedge.json')
STYLE_OUT = os.path.join(RES, 'assets/cobblemon_extra_move_animation/spike_effects/stoneedge.json')
SOUNDS = os.path.join(RES, 'assets/cobblemon/sounds.json')

# ---------------------------------------------------------------- timing (seconds from the start of the move)
T0 = 0.02            # the user's particles fire here
PARTICLE_LAG = 0.175 # path-locked particles fired by an animation: their age 0 shows at T0 + this
T_IN = T0 + PARTICLE_LAG
EMIT_LAG = 0.075     # an action-effect emitter's first particles are born about this late
FX_LEAD = 0.075      # the target's animations fire their burst particles this early so they show on time
# 1. gathering
GATHER = 0.15        # pebbles start rising out of the ground round the user (Java: shows at once)
GATHER0 = 0.2        # the gathering particles start (nothing animation-fired shows before ~0.2 s)
GATHER_PEAK = 0.42   # the pebbles hang at their highest, trembling
RELEASE = 0.55       # the user slams the ground: the pebbles are driven into it, the fissure sets off
# 2. eruption
ERUPT = 0.80         # the first spike of the ring breaks the ground round the target
ERUPT_STEP = 0.035   # ... the next one this much later, sweeping round
ERUPT_RISE = 0.09    # how long one spike takes to burst all the way out
FISSURE0 = RELEASE + 0.04
FISSURE1 = ERUPT - 0.02   # the fissure's front reaches the ring as it erupts
# 3. strike
IMPACT = 1.10        # the first big spike's tip reaches the target
THRUST_STEP = 0.025  # ... the others right after it
THRUST_RISE = 0.08   # how long a big spike takes to thrust out of the ground to the target
# 5. crumbling
CRUMBLE = 1.62       # the first spike starts to crumble (the big ones first, then the ring)
CRUMBLE_STEP = 0.03
CRUMBLE_TIME = 0.26  # how long one spike takes to sink back into the ground
END = 2.8            # nothing of the rocks is left after this
ACTOR_LEN = 1.2
TAIL = 1.2           # the timeline runs on this long after the hit, while the spikes crumble

# ---------------------------------------------------------------- the rocks (written to the spike style)
# The stone the rocks are made of: block, weight, tint (#RRGGBB). Grey, dark grey and earthy.
STONES = [('minecraft:stone', 3.0, '#FFFFFF'),
          ('minecraft:andesite', 2.0, '#FFFFFF'),
          ('minecraft:tuff', 2.0, '#FFFFFF'),
          ('minecraft:deepslate', 1.5, '#FFFFFF'),
          ('minecraft:stone', 1.4, '#CDB89B')]     # earthy: plain stone tinted a dry tan (dripstone's streaks read as wood grain on a spike)
TEXEL_BLOCKS = 1.0           # one repeat of a block texture covers this many blocks (= the block's own size)
LIGHTING_UP_BIAS = 0.4       # tips the mesh's normals up: Minecraft's entity shader leaves steep sides dark
FOOT_SHADE = 0.6             # how dark a rock is where it meets the ground ...
FOOT_HEIGHT = 0.45           # ... brightening over this height
PEBBLES = {'count': 7, 'size_min': 0.07, 'size_max': 0.13, 'gap_min': 0.2, 'gap_max': 0.8,
           'hover_min': 0.15, 'hover_max': 0.45}
# Sized to the target, and big enough to show past its body from the player's place behind the user.
RING = {'count': 8, 'gap': 0.45, 'spread': 0.45, 'thickness': 0.21, 'lean': 12, 'front_cut': 0.55,
        'height': {'scale': 0.75, 'add': 0.45, 'min': 0.7, 'max': 2.6},   # x the target's height, plus add, clamped
        'vary_min': 0.6, 'vary_max': 1.25}                                 # each spike: that height x a share in this range
# Four: two at the target's flanks (whole in the player's view) and two behind it. They aim at the upper body.
STRIKE = {'count': 4, 'gap': 0.45, 'gap_width': 0.4, 'spread': 0.5, 'thickness': 0.2, 'min_radius': 0.18, 'max_radius': 0.55,
          'aim_height': 0.62, 'tip_inset': 0.6, 'miss_short': 0.4, 'spur': 0.45, 'max_elevation': 62,
          'min_elevation': 42, 'clear_angle': 60, 'max_length': 4.5,
          'burst_margin': 0.35, 'burst_margin_width': 0.3,  # each strike's burst: this far + this x half width back down the spike from the hitbox
          'burst_spacing': 1.0,                             # a burst this close to an earlier one adds no particles (small targets get one flash, not four)
          'flash_pull': 0.6}                                # ... and its flash this far towards each player's camera, clear of the body
CHUNKS = {'impact': 8, 'tip_chips': 2, 'per_block': 3, 'max_per_spike': 6, 'gravity': 20, 'restitution': 0.32,
          'rest': 0.35}
DEBRIS = {'erupt': 2, 'erupt_big': 4, 'crumble': 3, 'impact': 8, 'ground': 3, 'ground_big': 5}
# The ground torn open round each spike: dark at the foot, fading out to a ragged edge (patch x the foot's radius),
# with cracks running off it that narrow and fade. Opaque dark strips read as twigs from a low camera.
SCAR = {'patch': 1.8, 'shade': 0.38, 'alpha': 0.85, 'cracks': 2, 'crack_length': 0.55, 'crack_width': 0.11}
SHAKE = {'amplitude': 1.1, 'duration': 0.45, 'frequency': 15, 'rumble_amplitude': 0.25, 'rumble_duration': 0.3,
         'full_range': 10, 'max_range': 32}

# ---------------------------------------------------------------- palette (#AARRGGBB)
DUST = '#FFB8AC94'       # light grey-tan dust
DUST_DARK = '#FF857A68'  # darker, earthier dust
GRIT = '#FF5E5852'       # dark grey grit
GRIT_LIGHT = '#FF9A948A' # light grey grit
EARTH = '#FF7A6248'      # earthy brown
GLOW = '#FFE2C48A'       # the earthy power gathering round the user
PALE = '#FFEDE6DA'       # the impact burst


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


T_PUFF = tex('generic/fire/cloudyfire_white', 160, 16)   # 10 frames 16x16: a puff that swells and breaks up
T_SMOKE = tex('generic/smoke/smoke', 16, 96)             # 6 frames 16x16, top to bottom: a puff thinning out
T_ORB = tex('generic/orb/mediumfadeorb', 99, 9)          # 11 frames 9x9; frame 5 is a solid round orb (white)
T_ROCK = tex('generic/impact/impact_rock_white', 8, 56)  # 7 frames 8x8, top to bottom: a rock chunk breaking up (grey)
T_SPARK = tex('generic/minihit', 39, 26)                  # 3 frames 13x13, left to right: a bold four-point hit spark (white)
T_LINES = tex('generic/dashburst', 320, 64)              # 5 frames 64x64, left to right: impact lines bursting out (white)

UV_DOT = {"uv": [45, 0], "uv_size": [9, 9]}


def frame_uv(index, fw, fh, horizontal=True):
    """Static UV of frame `index` (a MoLang expression) of a sheet laid out left-to-right or top-to-bottom."""
    return {"uv": [f"{fw} * ({index})", 0] if horizontal else [0, f"{fh} * ({index})"], "uv_size": [fw, fh]}


def frames(k, count):
    """Frame index for a 0..1 progress over `count` frames."""
    return f"math.floor(math.clamp({k}, 0, 0.999) * {count})"


def puff_frame(k, first=1, last=8):
    """cloudyfire frame for a 0..1 progress: the puff swells (low frames) and breaks up (high frames)."""
    return frame_uv(f"{first} + {frames(k, last - first + 1)}", 16, 16)


def flipbook(fw, fh, count, horizontal=True):
    return {"flipbook": {"base_UV": [0, 0], "size_UV": [fw, fh], "step_UV": [fw, 0] if horizontal else [0, fh],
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


def particle(pid, texture, components, uv, size, camera="rotate_xyz", tinting=None):
    path, tw, th = texture
    bb = {"size": size, "facing_camera_mode": camera, "uv": dict({"texture_width": tw, "texture_height": th}, **uv)}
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


def swell(k, rate=1.3):
    """A puff's size curve over its life: swells quickly, then slowly gives way."""
    return f"(0.6 + 0.6 * math.sin(180 * math.min({k} * {rate}, 1)))"


K = "(v.particle_age / v.particle_lifetime)"
ENTITY_DEFAULTS = "v.entity_width = 1; v.entity_height = 1;"
SPIN_ICON = {"rotation": "math.floor(v.particle_random_4 * 4) * 90"}
GRIT_TINT = ramp("v.particle_random_4", [(0.0, GRIT), (0.6, GRIT_LIGHT), (1.0, EARTH)], "1")


def dust_tint(k, alpha):
    return ramp(k, [(0.0, DUST), (1.0, DUST_DARK)], alpha)


# ================================================================= 1. gathering (user animation, root locator)
# Fired at T0 while root_part is still at rest. Path-locked: every particle is spawned at once and shown
# only in its own time window (sizes go to 0 outside it).
USER_SIZES = [
    "v.bl = math.clamp(math.max(v.entity_width, v.entity_height), 0.5, 3.0)",   # body size (blocks)
    "v.fs = math.clamp(0.45 + 0.5 * v.bl, 0.7, 1.9)",    # effect scale: grows slowly with the body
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


def p_gatherdust():
    """Dust drawn in low along the ground towards the user's feet, swirling slowly."""
    update = [f"v.tb = {GATHER0} + 0.2 * v.particle_random_1",
              "v.lf = 0.3 + 0.1 * v.particle_random_4",
              "v.k = math.clamp((v.tt - v.tb) / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_2 + 100 * v.k",
              "v.rd = v.rw + 0.25 + (0.8 + 0.5 * v.particle_random_3) * math.pow(1 - v.k, 1.2)"]
    pos = ring_pos("v.rd", "0.06 + 0.12 * v.k + 0.08 * v.particle_random_3")
    sz = f"(0.26 + 0.12 * v.particle_random_4) * v.fs * {swell('v.k')} * {window('v.tt - v.tb', 'v.lf')}"
    comps = locked(14, RELEASE + 0.1, pos, update)
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    return particle("stoneedge_gatherdust", T_PUFF, comps, puff_frame("v.k", 2, 8), [sz, sz],
                    tinting=dust_tint("v.k", "0.55 * (1 - v.k * v.k)"))


def p_gathergrit():
    """Grit hopping up off the ground round the user and pulled in towards it."""
    update = [f"v.tb = {GATHER0} + 0.3 * v.particle_random_1",
              "v.lf = 0.22 + 0.08 * v.particle_random_4",
              "v.sn = v.tt - v.tb",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_2",
              "v.rd = v.rw + 0.15 + (0.7 + 0.6 * v.particle_random_3) * (1 - 0.5 * v.k)"]
    pos = ring_pos("v.rd", "0.02 + (0.12 + 0.22 * v.particle_random_3) * 4 * v.k * (1 - v.k)")
    sz = f"(0.03 + 0.025 * v.particle_random_4) * v.fs * {window('v.sn', 'v.lf', 0.02)}"
    return particle("stoneedge_gathergrit", T_ORB, locked(26, RELEASE, pos, update), UV_DOT, [sz, sz], tinting=GRIT_TINT)


def p_motes():
    """Earthy motes of power rising round the user's body as it gathers its strength."""
    update = [f"v.tb = {GATHER0} + 0.24 * v.particle_random_1",
              "v.lf = 0.3 + 0.08 * v.particle_random_4",
              "v.sn = v.tt - v.tb",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_2 + 140 * v.k",
              "v.rd = v.rw * (0.75 + 0.3 * v.particle_random_3) + 0.12"]
    pos = ring_pos("v.rd", "v.entity_height * (0.05 + 0.75 * v.k * (0.6 + 0.4 * v.particle_random_3))")
    sz = f"(0.045 + 0.03 * v.particle_random_3) * v.fs * (1 - 0.6 * v.k) * {window('v.sn', 'v.lf')}"
    return particle("stoneedge_motes", T_ORB, locked(16, RELEASE, pos, update), UV_DOT, [sz, sz],
                    tinting=ramp("v.k", [(0.0, GLOW), (1.0, DUST)], "0.85 * (1 - v.k * v.k)"))


def p_slam():
    """The slam: a ring of dust bursting out along the ground round the user."""
    update = [f"v.sn = v.tt - {RELEASE} - 0.03 * v.particle_random_4",
              "v.lf = 0.45 + 0.15 * v.particle_random_4",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.an = 360 * v.particle_random_1",
              "v.rd = v.rw + 0.1 + (0.9 + 0.5 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.5))"]
    pos = ring_pos("v.rd", "0.08 + (0.15 + 0.2 * v.particle_random_2) * v.k")
    sz = f"(0.3 + 0.14 * v.particle_random_3) * v.fs * {swell('v.k', 1.4)} * {window('v.sn', 'v.lf', 0.02)}"
    comps = locked(16, RELEASE + 0.7, pos, update)
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    return particle("stoneedge_slam", T_PUFF, comps, puff_frame("v.k", 1, 9), [sz, sz],
                    tinting=dust_tint("v.k", "0.7 * (1 - v.k * v.k)"))


def p_slamgrit():
    """Grit kicked up by the slam, falling back."""
    update = [f"v.sn = v.tt - {RELEASE} - 0.02 * v.particle_random_4",
              "v.s = math.max(v.sn, 0)",
              "v.lf = 0.42 + 0.15 * v.particle_random_4",
              "v.an = 360 * v.particle_random_1",
              "v.rd = v.rw * 0.8 + (0.8 + 1.4 * v.particle_random_3) * v.s",
              "v.hy = 0.05 + (2.2 + 2.2 * v.particle_random_2) * v.s - 9 * v.s * v.s"]
    pos = ring_pos("v.rd", "v.hy")
    sz = f"(0.035 + 0.03 * v.particle_random_3) * v.fs * {window('v.sn', 'v.lf', 0.02)} * math.clamp(v.hy * 8, 0, 1)"
    return particle("stoneedge_slamgrit", T_ORB, locked(22, RELEASE + 0.65, pos, update), UV_DOT, [sz, sz], tinting=GRIT_TINT)


# ================================================================= 2. the fissure (action effect, user root -> the target)
# One emitter on the user aimed at the target's root. In the parametric frame the target's feet are at
# (-dx, dy, -dz). A particle of age a stands for move time a + EMIT_LAG.
LANE_DEFAULTS = ENTITY_DEFAULTS + " v.target_deltax = 0; v.target_deltay = 0; v.target_deltaz = 4;"
LANE = [
    f"v.te = v.particle_age + {EMIT_LAG}",
    "v.hd = math.max(math.sqrt(v.target_deltax * v.target_deltax + v.target_deltaz * v.target_deltaz), 0.01)",
    "v.fx = -v.target_deltax / v.hd",
    "v.fz = -v.target_deltaz / v.hd",
    "v.x0 = 0.5 * v.entity_width + 0.35",           # just past the user's body ...
    "v.x1 = math.max(v.x0 + 0.3, v.hd - 0.75)",     # ... to the ring round the target
]


def lane_pos(along, lateral, up):
    """A point `along` the line to the target, `lateral` across it, `up` above the ground under it."""
    ground = f"v.target_deltay * math.clamp(({along}) / v.hd, 0, 1)"
    return [f"v.fx * ({along}) - v.fz * ({lateral})", f"{ground} + {up}", f"v.fz * ({along}) + v.fx * ({lateral})"]


def lane_emitter(count, end_time, pos, update):
    return {
        "minecraft:emitter_initialization": {"creation_expression": LANE_DEFAULTS},
        "minecraft:emitter_rate_instant": {"num_particles": count},
        "minecraft:emitter_lifetime_once": {"active_time": 0.1},
        "minecraft:emitter_shape_point": {},
        "minecraft:particle_initialization": {"per_update_expression": ";".join(LANE + list(update)) + ";"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": r(end_time - EMIT_LAG)},
        "minecraft:particle_initial_speed": 0,
        "minecraft:particle_motion_parametric": {"relative_position": pos},
    }


def p_fissure():
    """Puffs of dust bursting up one after another along the ground, as the power runs to the target."""
    update = ["v.f = v.particle_random_1",
              f"v.tb = {FISSURE0} + {r(FISSURE1 - FISSURE0)} * v.f",
              "v.sn = v.te - v.tb",
              "v.lf = 0.38 + 0.14 * v.particle_random_4",
              "v.k = math.clamp(v.sn / v.lf, 0, 1)",
              "v.al = v.x0 + (v.x1 - v.x0) * v.f",
              "v.lt = (v.particle_random_2 - 0.5) * 0.5"]
    pos = lane_pos("v.al", "v.lt", "0.05 + (0.18 + 0.22 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2))")
    sz = f"(0.2 + 0.1 * v.particle_random_3) * {swell('v.k')} * {window('v.sn', 'v.lf', 0.02)}"
    comps = lane_emitter(20, ERUPT + 0.6, pos, update)
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    return particle("stoneedge_fissure", T_PUFF, comps, puff_frame("v.k", 1, 8), [sz, sz],
                    tinting=dust_tint("v.k", "0.6 * (1 - v.k * v.k)"))


def p_fissuregrit():
    """Grit jumping off the ground along the fissure as it passes."""
    update = ["v.f = v.particle_random_1",
              f"v.tb = {FISSURE0} + {r(FISSURE1 - FISSURE0)} * v.f + 0.02 * v.particle_random_4",
              "v.sn = v.te - v.tb",
              "v.s = math.max(v.sn, 0)",
              "v.al = v.x0 + (v.x1 - v.x0) * v.f + 0.3 * (v.particle_random_3 - 0.5) * v.s",
              "v.lt = (v.particle_random_2 - 0.5) * (0.3 + 1.6 * v.s)",
              "v.up = (1.5 + 1.5 * v.particle_random_3) * v.s - 9 * v.s * v.s"]
    pos = lane_pos("v.al", "v.lt", "v.up")
    sz = f"(0.03 + 0.025 * v.particle_random_3) * {window('v.sn', '0.36', 0.02)} * math.clamp(v.up * 8, 0, 1)"
    return particle("stoneedge_fissuregrit", T_ORB, lane_emitter(26, ERUPT + 0.4, pos, update), UV_DOT, [sz, sz],
                    tinting=GRIT_TINT)


# ================================================================= 3. round the target (its `field` animation)
# Fired FX_LEAD before their time. In the target's frame -z faces the user.
TARGET_SIZES = [
    "v.bl = math.clamp(math.max(v.entity_width, v.entity_height), 0.5, 3.0)",
    "v.fx = math.clamp(0.55 + 0.4 * v.bl, 0.7, 1.8)",       # impact scale
    "v.rw = 0.5 * v.entity_width",
]


def burst(count, update=(), sizes=TARGET_SIZES):
    return {"minecraft:emitter_initialization": {"creation_expression": ENTITY_DEFAULTS},
            "minecraft:emitter_rate_instant": {"num_particles": count},
            "minecraft:emitter_lifetime_once": {"active_time": 0.1},
            "minecraft:emitter_shape_point": {},
            "minecraft:particle_initialization": {"per_update_expression": ";".join(list(sizes) + list(update)) + ";"}}


def parametric(comps, life, pos):
    comps["minecraft:particle_lifetime_expression"] = {"max_lifetime": life}
    comps["minecraft:particle_initial_speed"] = 0
    comps["minecraft:particle_motion_parametric"] = {"relative_position": pos}
    return comps


def p_rumble():
    """Just before the eruption: grit hopping on the ground round the target, one bit after another."""
    update = ["v.dl = 0.12 * v.particle_random_4",
              "v.a = math.max(v.particle_age - v.dl, 0)",
              "v.an = 360 * v.particle_random_1",
              "v.y = 0.02 + (1.1 + 1.0 * v.particle_random_3) * v.a - 7 * v.a * v.a"]
    comps = parametric(burst(14, update), "0.34 + 0.1 * v.particle_random_2",
                       ring_pos("(v.rw + 0.25 + 0.6 * v.particle_random_2)", "v.y"))
    sz = "(0.03 + 0.025 * v.particle_random_3) * v.fx * math.clamp((v.particle_age - v.dl) * 40, 0, 1) * math.clamp(v.y * 10, 0, 1)"
    return particle("stoneedge_rumble", T_ORB, comps, UV_DOT, [sz, sz], tinting=GRIT_TINT)


def p_settle():
    """After the crumbling: a low haze of dust spreading out over the ground and settling."""
    update = ["v.k = " + K,
              "v.an = 360 * v.particle_random_1 + 25 * v.k"]
    comps = parametric(burst(12, update), "0.9 + 0.35 * v.particle_random_4",
                       ring_pos("(v.rw + 0.2 + 0.9 * v.particle_random_2 + 0.35 * v.k)",
                                "0.06 + (0.25 + 0.35 * v.particle_random_3) * (1 - v.k)"))
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = "math.min((0.42 + 0.2 * v.particle_random_4) * v.fx, 0.8) * (0.75 + 0.35 * v.k)"
    return particle("stoneedge_settle", T_SMOKE, comps, flipbook(16, 16, 6, horizontal=False), [sz, sz],
                    tinting=dust_tint("v.k", "0.45 * math.clamp(v.k * 6, 0, 1) * (1 - v.k)"))


# ================================================================= 4. at each rock (spawned by Java at a point in the world)
# No entity: the defaults stand in for its size, and the axes are the world's.
def world_burst(count, update):
    return burst(count, update, sizes=())


def p_impact():
    """A big spike striking: a hard, white hit spark (spawned by Java, brought towards the camera, clear of the body)."""
    comps = world_burst(1, ["v.k = " + K])
    comps["minecraft:particle_lifetime_expression"] = {"max_lifetime": "0.15 + 0.03 * v.particle_random_1"}
    comps["minecraft:particle_initial_speed"] = 0
    comps["minecraft:particle_motion_dynamic"] = {}
    comps["minecraft:particle_initial_spin"] = {"rotation": "90 * v.particle_random_2"}
    sz = "(0.85 + 0.3 * v.particle_random_3) * (0.85 + 0.3 * v.k)"
    return particle("stoneedge_impact", T_SPARK, comps, flipbook(13, 13, 3), [sz, sz],
                    tinting=ramp("v.k", [(0.0, '#FFFFFFFF'), (1.0, PALE)], "1 - math.pow(v.k, 4)"))


def p_impactlines():
    """... and impact lines bursting out round it."""
    comps = world_burst(1, ["v.k = " + K])
    comps["minecraft:particle_lifetime_expression"] = {"max_lifetime": "0.22 + 0.04 * v.particle_random_1"}
    comps["minecraft:particle_initial_speed"] = 0
    comps["minecraft:particle_motion_dynamic"] = {}
    comps["minecraft:particle_initial_spin"] = {"rotation": "360 * v.particle_random_2"}
    sz = "1.3 + 0.3 * v.particle_random_3"
    return particle("stoneedge_impactlines", T_LINES, comps, flipbook(64, 64, 5), [sz, sz],
                    tinting=ramp("v.k", [(0.0, PALE), (1.0, DUST)], "0.9 * (1 - v.k * v.k)"))


def p_chips():
    """Stone chips flying off the strike and bouncing on the ground (Cobblemon's rock impact, in stone greys)."""
    comps = {
        "minecraft:emitter_initialization": {"creation_expression": ENTITY_DEFAULTS},
        "minecraft:emitter_rate_instant": {"num_particles": 7},
        "minecraft:emitter_lifetime_once": {"active_time": 0.1},
        "minecraft:emitter_shape_sphere": {"radius": 0.12, "surface_only": True, "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "0.55 + 0.25 * v.particle_random_1"},
        "minecraft:particle_initial_speed": "4.5 + 4.5 * v.particle_random_2",
        "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -24, 0], "linear_drag_coefficient": 1.5},
        "minecraft:particle_motion_collision": {"collision_radius": 0.06, "coefficient_of_restitution": 0.35,
                                                "collision_drag": 3},
        "minecraft:particle_initial_spin": {"rotation": "360 * v.particle_random_3",
                                            "rotation_rate": "(v.particle_random_4 - 0.5) * 900"},
    }
    sz = f"(0.11 + 0.09 * v.particle_random_3) * (1 - 0.3 * {K})"
    return particle("stoneedge_chips", T_ROCK, comps, flipbook(8, 8, 7, horizontal=False), [sz, sz],
                    tinting=ramp("v.particle_random_1", [(0.0, GRIT), (0.5, GRIT_LIGHT), (1.0, EARTH)],
                                 f"1 - math.pow({K}, 4)"))


def p_impactdust():
    """A cloud of dust bursting out of the strike."""
    update = ["v.k = " + K,
              "v.an = 360 * v.particle_random_1",
              "v.el = 70 * (v.particle_random_2 - 0.3)",
              "v.out = 0.15 + (0.6 + 0.6 * v.particle_random_3) * (1 - math.pow(1 - v.k, 2.5))"]
    pos = ["v.out * math.cos(v.el) * math.cos(v.an)", "v.out * math.sin(v.el) + 0.15 * v.k",
           "v.out * math.cos(v.el) * math.sin(v.an)"]
    comps = parametric(world_burst(8, update), "0.5 + 0.22 * v.particle_random_4", pos)
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = f"(0.42 + 0.18 * v.particle_random_4) * {swell('v.k', 1.4)}"
    return particle("stoneedge_impactdust", T_PUFF, comps, puff_frame("v.k", 1, 9), [sz, sz],
                    tinting=dust_tint("v.k", "0.75 * (1 - v.k * v.k)"))


def base_puffs(pid, count, life, spread, rise, size, alpha, stops=((0.0, DUST), (1.0, DUST_DARK))):
    update = ["v.k = " + K,
              "v.an = 360 * v.particle_random_1"]
    pos = ring_pos(f"({spread[0]} + {spread[1]} * v.particle_random_2 * (1 - math.pow(1 - v.k, 2.5)))",
                   f"0.05 + ({rise[0]} + {rise[1]} * v.particle_random_3) * (1 - math.pow(1 - v.k, 2))")
    comps = parametric(world_burst(count, update), life, pos)
    comps["minecraft:particle_initial_spin"] = SPIN_ICON
    sz = f"({size[0]} + {size[1]} * v.particle_random_4) * {swell('v.k')}"
    return particle(pid, T_PUFF, comps, puff_frame("v.k", 1, 9), [sz, sz], tinting=ramp("v.k", list(stops), alpha))


def p_erupt():
    """A spike of the ring breaking out of the ground: dust thrown up round its foot."""
    return base_puffs("stoneedge_erupt", 5, "0.35 + 0.15 * v.particle_random_4", (0.12, 0.35), (0.2, 0.35),
                      (0.2, 0.1), "0.65 * (1 - v.k * v.k)")


def p_eruptbig():
    """A big spike thrusting out of the ground."""
    return base_puffs("stoneedge_eruptbig", 8, "0.42 + 0.18 * v.particle_random_4", (0.2, 0.5), (0.3, 0.45),
                      (0.28, 0.14), "0.7 * (1 - v.k * v.k)")


def p_crumble():
    """A spike crumbling back into the ground: a slower, heavier puff of dust at its foot."""
    return base_puffs("stoneedge_crumble", 5, "0.5 + 0.2 * v.particle_random_4", (0.15, 0.4), (0.12, 0.3),
                      (0.24, 0.12), "0.55 * (1 - v.k * v.k)", stops=((0.0, DUST_DARK), (1.0, DUST)))


def p_pebble():
    """A pebble driven into the ground by the slam."""
    return base_puffs("stoneedge_pebble", 3, "0.25 + 0.1 * v.particle_random_4", (0.05, 0.15), (0.04, 0.08),
                      (0.1, 0.06), "0.6 * (1 - v.k * v.k)")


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


def fx(time):
    return t(max(0.0, time - FX_LEAD))


# ---- the user: crouches and trembles as it gathers its strength, rears up and slams the ground
SLAM = RELEASE + 0.01
POS = keyed([(0, (0, 0, 0)), (0.1, (0, 0, 0)), (0.3, (0, -1.0, 0.4)), (0.43, (0, -0.8, 0.6)),
             (0.5, (0, 1.4, 1.2), 'o'), (SLAM, (0, -1.6, -0.8), 'i'), (0.68, (0, -1.2, -0.5)),
             (0.82, (0, -0.6, -0.2)), (1.15, (0, 0, 0))])
PITCH = keyed([(0, 0), (0.1, 0), (0.3, 5), (0.43, 4), (0.5, -10, 'o'), (SLAM, 14, 'i'), (0.68, 11), (0.82, 6), (1.15, 0)])
SCALE = keyed([(0, (1, 1, 1)), (0.43, (1, 1, 1)), (0.5, (0.97, 1.05, 0.97), 'o'), (SLAM, (1.07, 0.9, 1.07), 'i'),
               (0.68, (0.99, 1.02, 0.99)), (0.8, (1, 1, 1))])
KEY_TIMES = (0.1, 0.3, 0.43, 0.5, SLAM, 0.68, 0.8, 0.82, 1.15)


def tremble(x):
    """Strains while gathering (0.15-0.45), shudders from the slam (0.56-0.8)."""
    a = 1.6 * smooth((x - 0.15) / 0.15) * (1 - smooth((x - 0.42) / 0.05))
    b = 1.4 * math.exp(-(x - SLAM) * 9) * smooth((x - SLAM) / 0.02) if x > SLAM else 0.0
    return a * math.sin(2 * math.pi * 14 * x) + b * math.sin(2 * math.pi * 11 * x)


def actor_animation():
    return {
        'animation_length': ACTOR_LEN,
        'bones': {'root_part': {
            'position': dense_keys(POS, ACTOR_LEN, 0.02, KEY_TIMES),
            'rotation': dense_keys(lambda x: [PITCH(x)[0], 0.0, tremble(x)], ACTOR_LEN, 0.15, KEY_TIMES, step=0.0125),
            'scale': dense_keys(SCALE, ACTOR_LEN, 0.005, KEY_TIMES)}},
        'particle_effects': {t(T0): [{'effect': f'cobblemon:stoneedge_{n}', 'locator': 'root'} for n in
                                     ('gatherdust', 'gathergrit', 'motes', 'slam', 'slamgrit')]},
        'sound_effects': {
            t(GATHER - 0.05): [{'effect': 'move.stoneedge.gather'}],
            t(RELEASE - 0.01): [{'effect': 'move.stoneedge.slam'}],
            t(RELEASE + 0.04): [{'effect': 'move.stoneedge.fissure'}],
        },
    }


def field_animation():
    """The target, hit or missed: the ground rumbling, the spikes bursting out round it, crumbling, the dust."""
    last_erupt = ERUPT + (RING['count'] - 1) * ERUPT_STEP
    return {
        'animation_length': r(CRUMBLE + 0.45),
        'bones': {},
        'particle_effects': {
            fx(ERUPT - 0.12): [{'effect': 'cobblemon:stoneedge_rumble', 'locator': 'root'}],
            fx(CRUMBLE + 0.12): [{'effect': 'cobblemon:stoneedge_settle', 'locator': 'root'}],
        },
        'sound_effects': {
            t(ERUPT - 0.01): [{'effect': 'move.stoneedge.erupt'}, {'effect': 'move.stoneedge.eruptcrack'}],
            t((ERUPT + last_erupt) / 2): [{'effect': 'move.stoneedge.eruptcrack'}],
            t(IMPACT - THRUST_RISE - 0.01): [{'effect': 'move.stoneedge.thrust'}],
            t(CRUMBLE): [{'effect': 'move.stoneedge.crumble'}, {'effect': 'move.stoneedge.crumblegravel'}],
            t(CRUMBLE + 0.18): [{'effect': 'move.stoneedge.crumble'}],
        },
    }


def target_animation():
    """A target the move hurt: jolted up by the spikes, pinned and shuddering, dropped as they crumble."""
    I, C = IMPACT, CRUMBLE
    pos = keyed([(0, (0, 0, 0)), (I, (0, 0, 0)), (I + 0.04, (0, 2.2, -0.6), 'o'), (I + 0.1, (0, 2.6, -0.8)),
                 (I + 0.22, (0, 2.1, -0.5)), (C, (0, 1.7, -0.3)), (C + 0.14, (0, -0.4, 0), 'i'), (C + 0.26, (0, 0, 0))])
    pitch = keyed([(0, 0), (I, 0), (I + 0.04, 7, 'o'), (I + 0.2, 4), (C, 3), (C + 0.14, -2, 'i'), (C + 0.3, 0)])
    scale = keyed([(0, (1, 1, 1)), (I, (1, 1, 1)), (I + 0.04, (0.94, 1.08, 0.94), 'o'), (I + 0.15, (0.97, 1.03, 0.97)),
                   (C, (0.98, 1.02, 0.98)), (C + 0.14, (1.06, 0.93, 1.06), 'i'), (C + 0.3, (1, 1, 1))])
    keys = (I, I + 0.04, I + 0.1, I + 0.15, I + 0.2, I + 0.22, C, C + 0.14, C + 0.26, C + 0.3)

    def shudder(x):
        if x <= I:
            return 0.0
        return 3.5 * math.exp(-(x - I) * 5) * smooth((x - I) / 0.03) * math.sin(2 * math.pi * 13 * (x - I))

    length = r(C + 0.35)
    return {
        'animation_length': length,
        'bones': {'root_part': {
            'position': dense_keys(pos, length, 0.02, keys),
            'rotation': dense_keys(lambda x: [pitch(x)[0], 0.0, shudder(x)], length, 0.15, keys, step=0.0125),
            'scale': dense_keys(scale, length, 0.005, keys)}},
        # the burst, chips and dust come from where each big spike meets the body (spawned by Java with them)
        'sound_effects': {t(I): [{'effect': 'move.stoneedge.impact'}, {'effect': 'impact.rock'}]},
    }


def exact(points):
    return {t(k): vec(v) for k, v in points}


def dodge_animation():
    """A target the move missed: hops clear towards the open side as the spikes close in on it."""
    D = IMPACT - 0.16
    pos = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.08, [0, 4.0, -2.2]), (D + 0.2, [0, 4.6, -3.4]), (D + 0.34, [0, 0, -3.6]),
           (D + 0.5, [0, 0, -2.4]), (D + 0.85, [0, 0, 0])]
    rot = [(0.0, [0, 0, 0]), (D, [0, 0, 0]), (D + 0.08, [-8, 0, 0]), (D + 0.2, [-4, 0, 0]), (D + 0.34, [3, 0, 0]),
           (D + 0.5, [0, 0, 0])]
    return {
        'animation_length': r(D + 0.85),
        'bones': {'root_part': {'position': exact(pos), 'rotation': exact(rot)}},
    }


def build_animation_file():
    return {'format_version': '1.8.0', 'animations': {
        'animation.stoneedge.actor': actor_animation(),
        'animation.stoneedge.field': field_animation(),
        'animation.stoneedge.target': target_animation(),
        'animation.stoneedge.dodge': dodge_animation()}}


# ================================================================= the action effect
def play(anim):
    return f"q.play_animation(q.bedrock_stateful('stoneedge', '{anim}', 'endures_primary_animations'))"


# What the battle reported decides what plays; nothing here works anything out for itself.
USER = "q.entity.is_user == true"
FOE = "q.entity.is_user == false"
# Cobblemon 1.7.3 credits a move with everything up to the next move, ability or activate line, so when
# Stone Edge is the last move of a turn and misses, the target's end-of-turn damage (sandstorm, poison,
# burn, Leech Seed...) makes q.hurt true as well as q.missed. A miss is a miss, whatever hurt it later.
FOE_HIT = f"{FOE} && q.hurt(q.entity.uuid) == true && q.missed(q.entity.uuid) == false"
FOE_MISSED = f"{FOE} && q.missed(q.entity.uuid) == true"
HIT_TARGET = "q.hurt(q.target.uuid) == true && q.missed(q.target.uuid) == false"


def build_effect_file():
    # Every keyframe costs a server tick in 1.7.3, so the whole start is one `parallel` (one tick).
    start = [
        {'type': 'entity_molang', 'entityCondition': USER, 'expressions': [play('actor')]},
        {'type': 'entity_molang', 'entityCondition': FOE, 'expressions': [play('field')]},
        {'type': 'entity_molang', 'entityCondition': FOE_HIT, 'expressions': [play('target')]},
        {'type': 'entity_molang', 'entityCondition': FOE_MISSED, 'expressions': [play('dodge')]},
    ]
    for layer in ('fissure', 'fissuregrit'):
        start.append({'type': 'entity_particles', 'entityCondition': USER, 'effect': f'cobblemon:stoneedge_{layer}',
                      'locators': ['root'], 'targetLocators': ['root']})
    # the rocks (Java hook; returns 0 and draws nothing if it isn't there). The third argument says
    # whether the move hurt the target (and didn't miss it): the big spikes only reach it if it did.
    start.append({'type': 'molang', 'expressions': f"q.user.spike_effect('stoneedge', q.target, {HIT_TARGET})"})
    # the parallel above already took a tick; the HP bar drops as the spikes strike, and the timeline
    # runs on while they crumble
    return {'timeline': [
        {'type': 'add_holds', 'holds': ['effects']},
        {'type': 'parallel', 'keyframes': start},
        {'type': 'pause', 'pause': r(IMPACT - 0.05)},
        {'type': 'remove_holds', 'holds': ['effects']},
        {'type': 'pause', 'pause': TAIL},
    ]}


# ================================================================= the spike style (client resource, read by Java)
def build_style_file():
    return {
        'stones': [{'block': b, 'weight': w, 'tint': c} for b, w, c in STONES],
        'texel_blocks': TEXEL_BLOCKS, 'lighting_up_bias': LIGHTING_UP_BIAS,
        'foot_shade': FOOT_SHADE, 'foot_height': FOOT_HEIGHT,
        'time': {'gather': GATHER, 'gather_peak': GATHER_PEAK, 'release': RELEASE, 'erupt': ERUPT,
                 'erupt_step': ERUPT_STEP, 'erupt_rise': ERUPT_RISE, 'impact': IMPACT, 'thrust_step': THRUST_STEP,
                 'thrust_rise': THRUST_RISE, 'crumble': CRUMBLE, 'crumble_step': CRUMBLE_STEP,
                 'crumble_time': CRUMBLE_TIME, 'end': END},
        'pebbles': PEBBLES, 'ring': RING, 'strike': STRIKE, 'chunks': CHUNKS, 'debris': DEBRIS, 'scar': SCAR,
        'shake': SHAKE,
        'particles': {'erupt': 'cobblemon:stoneedge_erupt', 'erupt_big': 'cobblemon:stoneedge_eruptbig',
                      'crumble': 'cobblemon:stoneedge_crumble', 'pebble': 'cobblemon:stoneedge_pebble',
                      'strike': ['cobblemon:stoneedge_chips', 'cobblemon:stoneedge_impactdust'],
                      'strike_flash': ['cobblemon:stoneedge_impact', 'cobblemon:stoneedge_impactlines']},
    }


# ================================================================= sounds (aliases of Cobblemon's and Minecraft's own files)
def variants(name, count, volume, pitch):
    return [(f"{name}{i}", volume, pitch) for i in range(1, count + 1)]


SOUND_EVENTS = {
    'move.stoneedge.gather': [('cobblemon:move/eruption/eruption_actor', 0.5, 0.55)],          # a low rumble round the user
    'move.stoneedge.slam': [('cobblemon:move/bulldoze/bulldoze_actor', 0.9, 0.85)],            # the slam
    'move.stoneedge.fissure': variants('minecraft:dig/gravel', 4, 0.7, 0.6),                     # the ground grinding open
    'move.stoneedge.erupt': [('minecraft:mob/evocation_illager/fangs', 0.9, 0.75)],            # spikes snapping out of the ground
    'move.stoneedge.eruptcrack': variants('minecraft:block/tuff/break', 5, 1.0, 0.7)
                                 + variants('minecraft:block/deepslate/break', 4, 1.0, 0.75),  # stone cracking
    'move.stoneedge.thrust': variants('minecraft:item/mace/smash_ground', 4, 1.0, 0.8),         # the big spikes driving up
    'move.stoneedge.impact': [('minecraft:item/mace/smash_ground_heavy', 1.0, 0.9)],           # the strike
    'move.stoneedge.crumble': [(f'cobblemon:block/tumblestone/tumblestone_break_{i}', 0.9, 0.7) for i in range(1, 5)],
    'move.stoneedge.crumblegravel': variants('minecraft:dig/gravel', 4, 0.8, 0.75),
}


def update_sounds():
    with open(SOUNDS) as f:
        sounds = json.load(f)
    for key, entries in SOUND_EVENTS.items():
        sounds[key] = {'sounds': [{'name': name, 'volume': volume, 'pitch': pitch} for name, volume, pitch in entries]}
    for stale in [k for k in sounds if k.startswith('move.stoneedge.') and k not in SOUND_EVENTS]:
        del sounds[stale]
    with open(SOUNDS, 'w') as f:
        f.write(json.dumps(sounds, indent=2) + '\n')
    print('updated', os.path.relpath(SOUNDS, ROOT), f'({len(SOUND_EVENTS)} move.stoneedge.* events)')


# ================================================================= output
def all_particles():
    return [p_gatherdust(), p_gathergrit(), p_motes(), p_slam(), p_slamgrit(),
            p_fissure(), p_fissuregrit(),
            p_rumble(), p_settle(), p_impact(), p_impactlines(), p_chips(), p_impactdust(),
            p_erupt(), p_eruptbig(), p_crumble(), p_pebble()]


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
