"""Generates Dark Pulse's three custom textures (pure stdlib, no Pillow).

Outputs (paths relative to src/main/resources/assets/):
  cobblemon_extra_move_animation/textures/effect/dark_pulse.png   64x160, the sheet the Java meshes wear
  cobblemon/textures/particle/moves/darkpulse_shard.png           48x16, three black shards with a violet rim
  cobblemon/textures/particle/moves/darkpulse_smoke.png           128x16, black smoke breaking up, 8 frames

The sheet is a stack of strips as wide as the whole image. Minecraft repeats a texture past its edge, so a
strip tiles along U and can run round a ring or down a ribbon of any length. Across a ribbon the whole
height of its strip is used. (PulseShapes.Strip holds the same rows.)
  rows   0-31  SWIRL   the sphere's skin: near-black, churned through with violet veins; opaque, tiles along U
  rows  32-47  DARK    a band of black energy: violet streaks inside, torn violet edges
  rows  48-63  BRIGHT  a band of violet energy with a pale core
  rows  64-79  SMOKE   torn dark-violet smoke, streaked along U
  rows  80-95  HALO    a glow on one side only: bright at the top of the strip, gone at the bottom
  rows 96-159  GLOW    a round glow (64x64)

Everything is drawn in one ramp from black through deep purple to a pale lavender (Cobblemon's own
Shadow Ball is drawn in the same blacks and purples). Minecraft's entity shader throws away texels with an
alpha under 0.1 and the sheet isn't smoothed, so the edges are hard pixel edges, like Cobblemon's sprites.
Run `python3 docs/tools/darkpulse_textures.py`.
"""
import math, os, struct, zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets')
SHEET = os.path.join(ASSETS, 'cobblemon_extra_move_animation/textures/effect/dark_pulse.png')
SHARD = os.path.join(ASSETS, 'cobblemon/textures/particle/moves/darkpulse_shard.png')
PUFF = os.path.join(ASSETS, 'cobblemon/textures/particle/moves/darkpulse_smoke.png')

# black -> deep purple -> violet -> pale lavender; every pixel is one of these (the round glow runs between them)
RAMP = ['#040108', '#0E0418', '#1C0733', '#300C58', '#4A1487', '#6A22B8', '#8B3BE0', '#AC66F7', '#D0A0FF', '#F3E4FF']
W, H = 64, 160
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


def shade(rung, alpha=255):
    v = int(RAMP[max(0, min(len(RAMP) - 1, int(rung)))][1:], 16)
    return (v >> 16 & 255, v >> 8 & 255, v & 255, max(0, min(255, int(alpha))))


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


def clamp(x, a=0.0, b=1.0):
    return max(a, min(b, x))


# ---------------------------------------------------------------- the strips
def swirl(x, y):
    """The sphere's skin. y runs from the pole behind to the pole in front, x round the sphere. The veins
    are the ridges of a noise stretched along a slant, so they wind round the sphere in a spiral, and they
    are brightest where they run close together."""
    u, v = x / 64, y / 32
    warp = 0.5 * (noise(u * 6, v * 4, 3, 6) - 0.5)
    slant = u + 1.1 * v + 0.16 * warp
    n1 = noise(slant * 5, v * 3.4 + 1.3 * warp, 11, 5)
    n2 = noise(slant * 10, v * 6.5 + warp, 12, 10)
    ridge = max(1 - abs(2 * n1 - 1), 0.92 * (1 - abs(2 * n2 - 1)))      # 1 along the veins
    vein = clamp((ridge - 0.66) / 0.34)
    churn = 0.6 * noise(slant * 8, v * 9, 13, 8) + 0.4 * noise(slant * 16, v * 18, 14, 16)
    rung = 0.1 + 2.7 * churn * (0.35 + 0.65 * ridge) + 6.4 * vein ** 1.5 * (0.3 + 0.95 * churn)
    return shade(rung)


def band(x, y, seed, tear):
    """Across a ribbon: how far from its middle line this pixel is (0 = the middle, 1 = the edge), pulled
    about by noise so the edge is torn, in longer licks on some stretches than on others."""
    d = abs((y + 0.5) / 8 - 1)
    side = 0 if y < 8 else 50
    n = noise(x / 64 * 10, side, seed, 10) * 0.5 + noise(x / 64 * 22, side, seed + 1, 22) * 0.5
    return d + tear * (n - 0.5)


def dark(x, y):
    d = band(x, y, 21, 0.62)
    # violet streaks running along inside the black
    streak = noise(x / 64 * 7, y * 0.9, 22, 7) * 0.65 + noise(x / 64 * 20, y * 0.9, 23, 20) * 0.35
    if d < 0.5:
        return shade(5 if streak > 0.73 else 3 if streak > 0.64 else 1 if streak > 0.5 else 0)
    if d < 0.6:
        return shade(4)
    if d < 0.72:
        return shade(7 if streak > 0.6 else 6)
    if d < 0.84:
        return shade(6, 170)
    if d < 1.02:
        return shade(5, 88)
    return CLEAR


def bright(x, y):
    d = band(x, y, 31, 0.5)
    if d < 0.12:
        return shade(9)
    if d < 0.28:
        return shade(8)
    if d < 0.44:
        return shade(7, 240)
    if d < 0.6:
        return shade(6, 205)
    if d < 0.78:
        return shade(5, 145)
    if d < 0.98:
        return shade(5, 70)
    return CLEAR


def smoke(x, y):
    """Streaks of dark violet smoke with holes torn in them, thinning out towards both edges."""
    d = abs((y + 0.5) / 8 - 1)
    n = 0.6 * noise(x / 64 * 6, y / 2.6, 41, 6) + 0.4 * noise(x / 64 * 14, y / 1.6, 42, 14)
    body = n + 0.42 * (1 - d * d) - 0.5 * d ** 3
    if body < 0.5:
        return CLEAR
    if body < 0.6:
        return shade(5, 95)
    if body < 0.7:
        return shade(5, 150)
    if body < 0.82:
        return shade(4, 190)
    if body < 0.94:
        return shade(2, 215)
    return shade(0, 225)


def halo(x, y):
    k = (y + 0.5) / 16
    k += 0.16 * (noise(x / 64 * 12, 0, 51, 12) - 0.5) * k
    steps = [(0.1, 8, 235), (0.2, 7, 205), (0.32, 6, 165), (0.46, 5, 125), (0.62, 5, 85), (0.8, 5, 50), (0.95, 5, 28)]
    for edge, rung, alpha in steps:
        if k < edge:
            return shade(rung, alpha)
    return CLEAR


def glow(x, y):
    """Pale in the middle, violet further out. The colours run smoothly from one rung of the ramp to the
    next, in twenty steps: it is drawn blocks wide, where the ramp's own steps would show as hard discs."""
    d = math.hypot(x + 0.5 - 32, y + 0.5 - 32) / 32
    if d >= 1:
        return CLEAR
    k = math.floor((1 - d) * 20) / 19
    rung = 5 + 4.2 * k ** 1.5
    low = int(rung)
    mix = [round(p + (q - p) * (rung - low)) for p, q in zip(shade(low)[:3], shade(low + 1)[:3])]
    return (*mix, round(255 * min(1, 1.25 * k) ** 1.5))


def sheet():
    rows = []
    for y in range(H):
        row = []
        for x in range(W):
            if y < 32:
                p = swirl(x, y)
            elif y < 48:
                p = dark(x, y - 32)
            elif y < 64:
                p = bright(x, y - 48)
            elif y < 80:
                p = smoke(x, y - 64)
            elif y < 96:
                p = halo(x, y - 80)
            else:
                p = glow(x, y - 96)
            row.append(p)
        rows.append(row)
    return rows


# ---------------------------------------------------------------- the shards
# Outlines in a 16x16 frame, and one crack in each.
SHAPES = [
    [(7, 0.5), (10.5, 6), (9.5, 15.5), (6.5, 11), (4.5, 6.5)],                      # a long splinter
    [(1, 10), (5, 3.5), (9, 5.5), (15, 1.5), (12, 9), (10.5, 14), (5.5, 12)],       # a torn wedge
    [(3, 4.5), (8, 1), (10, 5), (14.5, 8), (9.5, 10.5), (8, 15), (4.5, 10)],        # a jagged star point
]
CRACKS = [((7.5, 4), (8, 12)), ((5, 9), (12, 5)), ((6, 5), (9, 11))]


def inside(poly, px, py):
    c = False
    for (x1, y1), (x2, y2) in zip(poly, poly[1:] + poly[:1]):
        if (y1 > py) != (y2 > py) and px < x1 + (py - y1) * (x2 - x1) / (y2 - y1):
            c = not c
    return c


def shard_frame(poly, crack):
    solid = [[inside(poly, x + 0.5, y + 0.5) for x in range(16)] for y in range(16)]

    def filled(x, y):
        return 0 <= x < 16 and 0 <= y < 16 and solid[y][x]
    (ax, ay), (bx, by) = crack
    out = []
    for y in range(16):
        row = []
        for x in range(16):
            if not solid[y][x]:
                row.append(CLEAR)
                continue
            if not (filled(x - 1, y) and filled(x + 1, y) and filled(x, y - 1) and filled(x, y + 1)):
                row.append(shade(8 if (x + y) % 7 == 0 else 6 if y < 9 else 5))     # the lit rim
                continue
            px, py = x + 0.5, y + 0.5
            k = clamp(((px - ax) * (bx - ax) + (py - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2))
            off = math.hypot(px - (ax + (bx - ax) * k), py - (ay + (by - ay) * k))
            row.append(shade(4 if off < 0.6 else 1 if x + y < 14 else 0))
        out.append(row)
    return out


def shards():
    frames = [shard_frame(p, c) for p, c in zip(SHAPES, CRACKS)]
    return [sum((f[y] for f in frames), []) for y in range(16)]


# ---------------------------------------------------------------- the smoke
PUFF_FRAMES = 8
# The clots a puff is made of: which way each drifts, its size, and when (0..1) it has shrunk to nothing.
CLOTS = [((0.05, 0.3), 1.0, 0.9), ((-0.95, -0.15), 0.74, 0.86), ((0.85, -0.45), 0.7, 1.0), ((0.4, 0.9), 0.6, 0.74),
         ((-0.35, -1.0), 0.56, 1.06), ((-0.7, 0.8), 0.46, 0.66)]


def puff_pixel(x, y, p):
    """One pixel of the smoke, `p` (0..1) of the way through its life: round clots, black with a violet edge,
    that swell, drift apart and shrink away one after another. It never has to fade, because black that is
    half see-through turns a dirty grey."""
    px, py = x + 0.5 - 8, y + 0.5 - 8
    apart = 2.3 + 3.4 * p ** 0.8
    deep = 0
    for (cx, cy), size, gone in CLOTS:
        radius = 4.2 * size * (0.8 + 0.5 * min(1, p / 0.25)) * math.sqrt(clamp((gone - p) / 0.55))
        if radius > 0.5:
            deep = max(deep, radius - math.hypot(px - cx * apart, py - cy * apart))     # pixels from the edge
    if deep <= 0:
        return CLEAR
    deep += 2.4 * (noise(x / 2.3 + 5 * p, y / 2.3, 61, 64) - 0.5) - 0.2      # torn edges
    if deep <= 0:
        return CLEAR
    if deep < 1:
        return shade(6 if px + 2 * py < 0 else 5, 235)      # lit from above
    return shade(3 if deep < 1.9 else 1 if deep < 3.1 else 0, 240)


def puffs():
    return [[puff_pixel(x % 16, y, (x // 16) / (PUFF_FRAMES - 1)) for x in range(16 * PUFF_FRAMES)] for y in range(16)]


if __name__ == '__main__':
    write_png(SHEET, sheet())
    write_png(SHARD, shards())
    write_png(PUFF, puffs())
