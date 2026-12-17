"""Generates X-Scissor's two custom textures (pure stdlib, no Pillow).

Outputs (paths relative to src/main/resources/assets/):
  cobblemon_extra_move_animation/textures/effect/x_scissor.png    64x192, the sheet the Java blades wear
  cobblemon/textures/particle/moves/xscissor_splinter.png         48x16, three splinters of a broken blade

The sheet is a stack of strips as wide as the whole image. Minecraft repeats a texture past its edge, so a
strip tiles along U and can run down a blade of any length. Across a blade the whole height of its strip is
used. (SlashShapes.Strip holds the same rows.)
  rows   0-15  HOT     a blade at its brightest: white-hot along the ridge, lime flanks. Solid
  rows  16-31  LIME    a blade as it cools: lime with a pale ridge, emerald back. Solid
  rows  32-47  COLD    a blade going out: an emerald heart between two glowing lime edges. Solid
  rows  48-63  SHEATH  the energy round a blade: lime inside, then emerald, dark emerald at its torn edges
  rows  64-95  TRAIL   the energy a blade drags behind it, one-sided: dense at the top, torn into streaks below
  rows  96-111 GLASS   a see-through copy of a blade: a crisp lit edge at the top, clear towards the back
  rows 112-127 NEEDLE  a thin cut: a white line in lime
  rows 128-191 STAR    a glint with four points (64x64), for adding on top of the picture

On the three solid strips the top half is the facet on a blade's cutting side (row 0 is the edge itself) and
the bottom half the one on its back; they meet at the ridge in the middle. The star is drawn with Minecraft's
"eyes" render type, which adds a pixel's colour whatever its alpha says, so there the light is in the colour
itself, black where there is none. The white core of NEEDLE doubles as the plain white that round glows tint.

Every colour is a rung of one ramp: emerald, lime, yellow-green, white. Its bright half are the colours of
Cobblemon's own bug impact (6ABE30, 99E550, C4F766, DCFFB9). Run `python3 docs/tools/xscissor_textures.py`.
"""
import math, os, struct, zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets')
SHEET = os.path.join(ASSETS, 'cobblemon_extra_move_animation/textures/effect/x_scissor.png')
SPLINTER = os.path.join(ASSETS, 'cobblemon/textures/particle/moves/xscissor_splinter.png')

# near black -> emerald -> green -> lime -> yellow-green -> white
RAMP = ['#02160D', '#04301C', '#075230', '#0B7B41', '#14A84B', '#3FCF3F', '#84EC38', '#BDFB55', '#E2FF9C', '#FBFFEA']
W, H = 64, 192
CLEAR = (0, 0, 0, 0)


# ---------------------------------------------------------------- helpers
def write_png(path, px):
    h, w = len(px), len(px[0])
    raw = b''.join(b'\x00' + bytes(c for p in row for c in p) for row in px)

    def chunk(t, b):
        return struct.pack('>I', len(b)) + t + b + struct.pack('>I', zlib.crc32(t + b) & 0xffffffff)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))
    print('wrote', os.path.relpath(path, ROOT), f'{w}x{h}')


def clamp(x, a=0.0, b=1.0):
    return max(a, min(b, x))


def shade(rung, alpha=255):
    v = int(RAMP[max(0, min(len(RAMP) - 1, int(rung)))][1:], 16)
    return (v >> 16 & 255, v >> 8 & 255, v & 255, max(0, min(255, int(alpha))))


def blend(rung):
    """The ramp's colour at a fraction of a rung."""
    rung = clamp(rung, 0, len(RAMP) - 1)
    low = min(len(RAMP) - 2, int(rung))
    return [p + (q - p) * (rung - low) for p, q in zip(shade(low)[:3], shade(low + 1)[:3])]


def light(rung, strength):
    """Light to be added to the picture: the colour itself says how much."""
    return (*[round(c * clamp(strength)) for c in blend(rung)], 255)


def _hash(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 2147483647) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535.0


def noise(x, y, seed, period):
    """Smooth noise in 0..1 that repeats every `period` along x, so a strip tiles."""
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = x - ix, y - iy
    sx, sy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = _hash(ix % period, iy, seed), _hash((ix + 1) % period, iy, seed)
    c, d = _hash(ix % period, iy + 1, seed), _hash((ix + 1) % period, iy + 1, seed)
    return (a + (b - a) * sx) * (1 - sy) + (c + (d - c) * sx) * sy


def streaks(x, y, seed, long=5, short=13):
    """0..1, running along the blade: long streaks with shorter ones in them, a new set on every row."""
    return 0.65 * noise(x / 64 * long, y * 0.9, seed, long) + 0.35 * noise(x / 64 * short, y * 0.9 + 7, seed + 1, short)


# ---------------------------------------------------------------- the solid strips: row 0 = cutting edge, 7|8 = ridge, 15 = back
HOT = [4, 7, 8, 9, 9, 9, 9, 9, 9, 9, 9, 8, 8, 7, 6, 4]
LIME = [3, 6, 7, 7, 8, 8, 8, 9, 7, 7, 6, 6, 6, 5, 4, 3]
COLD = [8, 7, 6, 4, 3, 3, 4, 6, 3, 3, 2, 3, 3, 5, 7, 7]


def solid(rows, seed, swing):
    def pixel(x, y):
        k = streaks(x, y, seed)
        return shade(rows[y] + (1 if k > 0.7 and rows[y] < 9 else -1 if k < 0.5 - swing else 0))
    return pixel


# ---------------------------------------------------------------- the see-through strips
def sheath(x, y):
    """Symmetrical: what shows beside the blade is the outer half. Its dark rim keeps the blade apart from
    green grass as well as from the sky."""
    d = abs((y + 0.5) / 8 - 1)
    side = 0 if y < 8 else 40
    n = 0.55 * noise(x / 64 * 7, side, 21, 7) + 0.45 * noise(x / 64 * 19, side, 22, 19)
    d += 0.42 * (n - 0.5)
    if d < 0.34:
        return shade(7, 235)
    if d < 0.48:
        return shade(6, 215)
    if d < 0.62:
        return shade(4, 190)
    if d < 0.78:
        return shade(3, 150)
    if d < 0.98:
        return shade(2, 95)
    return CLEAR


def trail(x, y):
    """Streaks along the blade, thinning out and darkening away from it."""
    k = (y + 0.5) / 32
    n = 0.5 * noise(x / 64 * 4, y * 0.55, 31, 4) + 0.5 * noise(x / 64 * 11, y * 0.9, 32, 11)
    body = n + 0.62 * (1 - k) ** 1.3 - 0.34 * k
    if body < 0.42:
        return CLEAR
    rung = 7.4 - 5.2 * k + 2.2 * (n - 0.5)
    alpha = 60 + 190 * clamp((body - 0.42) / 0.5) * (1 - 0.55 * k)
    return shade(round(clamp(rung, 2, 8)), alpha)


def glass(x, y):
    """The cutting edge is the only bright part; behind it the copy is clear green glass."""
    k = (y + 0.5) / 16
    n = streaks(x, y, 41)
    if y == 0:
        return shade(4, 150)
    if y < 3:
        return shade(8 if n > 0.45 else 7, 235)
    if k < 0.36:
        return shade(6, 190)
    if k < 0.6:
        return shade(5 if n > 0.5 else 4, 150)
    if k < 0.82:
        return shade(4 if n > 0.55 else 3, 105)
    return shade(3, 60) if n > 0.4 else CLEAR


def needle(x, y):
    d = abs((y + 0.5) / 8 - 1)
    if d < 0.3:
        return shade(9)
    if d < 0.5:
        return shade(8, 245)
    if d < 0.7:
        return shade(6, 215)
    return shade(4, 150)


# ---------------------------------------------------------------- the light
def star(x, y):
    """Four long points, upright, and four short ones between them."""
    px, py = abs(x + 0.5 - 32) / 32, abs(y + 0.5 - 32) / 32
    far, off = max(px, py), min(px, py)
    point = clamp(1 - far) ** 1.4 * clamp(1 - off / (0.02 + 0.1 * (1 - far) ** 2))
    dx, dy = (px + py) / math.sqrt(2), abs(px - py) / math.sqrt(2)
    short = 0.8 * clamp(1 - dx / 0.42) ** 1.2 * clamp(1 - dy / (0.02 + 0.06 * clamp(1 - dx / 0.42)))
    core = clamp(1 - math.hypot(px, py) / 0.2) ** 1.1
    k = math.floor(clamp(max(point, short) + core) * 12) / 12
    return light(4.5 + 4.5 * k ** 0.7, k)


STRIPS = [(0, solid(HOT, 1, 0.22)), (16, solid(LIME, 3, 0.14)), (32, solid(COLD, 5, 0.12)), (48, sheath), (64, trail),
          (96, glass), (112, needle), (128, star)]


def sheet():
    rows = []
    for y in range(H):
        top, pixel = [s for s in STRIPS if s[0] <= y][-1]
        rows.append([pixel(x, y - top) for x in range(W)])
    return rows


# ---------------------------------------------------------------- the splinters
# Outlines in a 16x16 frame, and the ridge of each: splinters of a blade, long and sharp.
SHAPES = [
    ([(12.5, 0.5), (11, 7), (4, 15.5), (3.5, 10)], ((12, 1.5), (4.5, 14))),
    ([(2, 2.5), (8, 4), (14.5, 12.5), (7.5, 10.5)], ((3, 3.5), (13.5, 12))),
    ([(8.5, 1), (11, 6.5), (8, 15), (5, 8)], ((8.5, 2), (8, 14))),
]


def inside(poly, px, py):
    c = False
    for (x1, y1), (x2, y2) in zip(poly, poly[1:] + poly[:1]):
        if (y1 > py) != (y2 > py) and px < x1 + (py - y1) * (x2 - x1) / (y2 - y1):
            c = not c
    return c


def splinter_frame(poly, ridge):
    solid_px = [[inside(poly, x + 0.5, y + 0.5) for x in range(16)] for y in range(16)]

    def filled(x, y):
        return 0 <= x < 16 and 0 <= y < 16 and solid_px[y][x]
    (ax, ay), (bx, by) = ridge
    out = []
    for y in range(16):
        row = []
        for x in range(16):
            if not solid_px[y][x]:
                row.append(CLEAR)
                continue
            px, py = x + 0.5, y + 0.5
            side = (bx - ax) * (py - ay) - (by - ay) * (px - ax)        # which facet this pixel is on
            off = abs(side) / math.hypot(bx - ax, by - ay)
            edge = not (filled(x - 1, y) and filled(x + 1, y) and filled(x, y - 1) and filled(x, y + 1))
            row.append(shade(9 if off < 0.7 else (7 if side > 0 else 5) if not edge else 6 if side > 0 else 4))
        out.append(row)
    return out


def splinters():
    frames = [splinter_frame(p, c) for p, c in SHAPES]
    return [sum((f[y] for f in frames), []) for y in range(16)]


if __name__ == '__main__':
    write_png(SHEET, sheet())
    write_png(SPLINTER, splinters())
