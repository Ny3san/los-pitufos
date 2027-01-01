"""Easter Feather Wings. blender -b cosmetics.blend --python easter.py, then export.py and pictures.py."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from math import cos, pi, radians, sin, tau
from mathutils import Vector
from pixel import FAR, PIXEL, Cosmetic, grain, pick, rgb

bones = {}
for side, s in (('L', 1), ('R', -1)): bones.update({'arm.' + side: (None, (s * 1.5, 3.2, -1.6)), 'hand.' + side: ('arm.' + side, (s * 7.5, 5.3, 3))})
wings = Cosmetic('Easter Feather Wings', 'easter', 'Back', 'body', 21, {
    'feather': ('D9DEE2', True), 'stem': ('7FB765', False), 'rose': ('EE8790', False), 'sky': ('8DBBF5', False), 'pollen': ('FFE98C', False)}, bones)

SIZE = PIXEL * 1.12  # a wing has two sides to fill
ROOT = Vector((1.9, -1.9))
TURN = radians(40)  # the pixels lie along the long feathers
DOWN = [rgb(c) for c in ('B58FAF', 'BFA9C2', 'C3BECA', 'C5DAE0', 'CDE3E7', 'DFE3E5')]  # from the quill to the vane
TIPS = [[rgb(c) for c in tip] for tip in (('FAD9D8', 'FFF6F4'), ('F7B9E0', 'FBCDE8'), ('F6BEDD', 'FFE9C4'), ('EFC6C4', 'FFE3B4'))]
# direction in degrees and length of each feather, per layer; the later layer lies on top
LAYERS = [([(51, 18.6), (40, 17.4), (28.5, 15.4), (16, 12.9), (2, 10.7), (-14, 8.9), (-31, 7.4), (-50, 6)], 3.1),
          ([(47, 11.8), (34, 10.9), (19, 9.3), (2, 7.5), (-18, 6), (-40, 4.7)], 2.7),
          ([(43, 6.7), (23, 5.9), (0, 4.8), (-26, 3.8)], 2.4)]
HEIGHTS = [.15, .26, .38]


def feather(at, angle, length, width):
    """Where a place lies on a feather: along it from 0 to 1, across it from -1 to 1; None beside it."""
    a = radians(angle)
    d = at - ROOT
    t, w = (d.x * cos(a) + d.y * sin(a)) / length, -d.x * sin(a) + d.y * cos(a)
    if not 0 < t < 1: return None
    half = width / 2 * (.5 + .5 * min(1, t / .45)) * (1 if t < .66 else max(0, 1 - ((t - .66) / .34) ** 2) ** .6)
    return None if abs(w) > half else (t, w / half)


def plumage(far):
    """The pixels of a wing: {(i, j): (level, look)}"""
    size, cells = SIZE * (FAR if far else 1), {}
    for i in range(-40, 60):
        for j in range(-45, 45):
            at = plane(i + .5, j + .5, size)
            for level, (fan, width) in enumerate(LAYERS):
                for n, (angle, length) in enumerate(fan):
                    found = feather(at, angle, length, width)
                    if not found: continue
                    t, w = found
                    wild = .09 * grain((i * .9, j * .9, level * 5 + n * 3.7), .8)
                    if t + wild > .93: color = TIPS[(n + level) % 4][1]
                    elif t + wild > (.8 if level == 0 else .9) + .1 * w: color = TIPS[(n + level) % 4][0]
                    elif w < -.45 and t < .78: color = DOWN[0]  # the shadow beside the next feather
                    else: color = pick(DOWN, (t + wild) / .85 + .12 * w)
                    cells[i, j] = (level, ('feather', color))
    # the tips of each layer throw a shadow on the one below
    for (i, j), (level, _) in list(cells.items()):
        if cells.get((i - 1, j), (0,))[0] > level: cells[i, j] = (level, ('feather', DOWN[1]))
    return cells


def plane(i, j, size): return ROOT + Vector((i * cos(TURN) - j * sin(TURN), i * sin(TURN) + j * cos(TURN))) * size


def depth(u, v):
    """The wing leaves the back, passes behind the head and sweeps back."""
    k = max(0, min(1, (u - 1.3) / 3.2))
    return 3.1 + 1.7 * k * k * (3 - 2 * k) + .15 * max(0, u - 4) + .05 * max(0, v)


def curve(points, steps):
    """Smooth through all points (Catmull-Rom)."""
    p = [Vector(q) for q in points]
    p = [2 * p[0] - p[1], *p, 2 * p[-1] - p[-2]]
    out = []
    for k in range(1, len(p) - 2):
        for n in range(steps):
            t = n / steps
            out.append(.5 * (2 * p[k] + (p[k + 1] - p[k - 1]) * t + (2 * p[k - 1] - 5 * p[k] + 4 * p[k + 1] - p[k + 2]) * t * t + (3 * p[k] - p[k - 1] - 3 * p[k + 1] + p[k + 2]) * t ** 3))
    return out + [p[-2]]


def curl(center, radius, start, turns, n):
    """Points that wind inwards from a place on a circle."""
    return [(center[0] + radius * (1 - .62 * k / n) * cos(start + turns * tau * k / n), center[1] + radius * (1 - .62 * k / n) * sin(start + turns * tau * k / n)) for k in range(n + 1)]


STEMS = [([(1.5, -4.4), (1.35, -1.9), (3.3, .3), (5.9, 2.5)] + curl((5.75, 6.1), 2.5, -.55, .98, 9), 1.15),
         ([(1.45, -2.4), (1.7, -5.4), (2.9, -8.4), (4.7, -10.7)] + curl((6.5, -9.6), 2, -1.9, .98, 8), 1),
         ([(1.9, -3.1), (3, -4.4), (4.5, -4.3)], .8)]
FLOWERS = [(5.9, 2.7, .5, 'big'), (2.6, -7.7, .42, 'big'), (4.9, -4.2, .42, 'small'), (4.9, -10.8, .42, 'small'), (11.9, 4.4, .42, 'small')]
SHAPES = {'big': ['..ab...', '.babba.', 'abaccba', 'bbcdcab', 'abccbba', '.abbab.', '...ba..'],
          'small': ['.aba.', 'abcba', 'bcdcb', 'abcab', '.bab.']}
PETALS = {'rose': [rgb(c) for c in ('D9707F', 'F29AA0')], 'sky': [rgb(c) for c in ('7C9EEA', 'A9D2FB')]}
GREEN = [rgb(c) for c in ('6B8F4E', '77A65B', '83BB68', '9AD383')]


for far in (False, True):
    cells = plumage(far)
    b = wings.body('wings', far)
    for side, s in (('L', 1), ('R', -1)):
        size = SIZE * (FAR if far else 1)

        def put(u, v, d): return Vector((s * u, depth(u, v) + d, v))

        def bend(p):
            k = max(0, min(1, (s * p.x - 5) / 5))
            k = k * k * (3 - 2 * k)
            return {'arm.' + side: 1 - k, 'hand.' + side: k}

        b.sheet(cells, lambda i, j, d: put(*plane(i, j, size), d), HEIGHTS, (0, 1, 0), bend)
        for n, (points, width) in enumerate(STEMS):
            path = curve(points, 1 if far else 2)
            # light from above, dark below, and a few leaves of another green
            b.tube(path, put, lambda t: width * (1 - .3 * t), 1.55 if n < 2 else 1.2,
                   lambda f, k, t: ('stem', GREEN[(3, 2, 0, 2)[f] - ((k * 5 + n) % 3 == 0 and f % 2)]), bend)
        for n, (u, v, pixel, shape) in enumerate(FLOWERS):
            kind = ('rose', 'sky')[(n in (2, 3)) ^ (s < 0)]
            shape = SHAPES[shape]
            if far: shape, pixel = ['.b.', 'bcb', '.b.'], pixel * len(shape) / 3
            half = len(shape) / 2
            petals = {}
            for j, row in enumerate(shape):
                for i, c in enumerate(row):
                    if c != '.': petals[i, j] = (1, ('pollen', rgb('FFF6BC' if c == 'd' else 'FFE27C'))) if c in 'cd' else (0, (kind, PETALS[kind][c == 'b']))
            on = depth(u, v)
            thick = .72 if n == 4 else 1.02
            b.sheet(petals, lambda i, j, d: Vector((s * (u + (i - half) * pixel), on + d, v + (j - half) * pixel)), [thick, thick + .2], (0, 1, 0), lambda p, at=Vector((s * u, 0, v)): bend(at))
    b.finish()


def beat(waves, rest, wide, lift=0, roll=3, wrist=5, lag=.9):
    """Opens and closes around the shoulder; the hand follows a little later, so the wing bends like a real one."""
    def pose(t):
        a = tau * waves * t
        out = {}
        for side, s in (('L', 1), ('R', -1)):
            out['arm.' + side] = (0, -s * (lift + roll * cos(a)), s * (rest + wide * sin(a)))
            out['hand.' + side] = (0, -s * roll * .6 * cos(a - lag), s * (wrist * .5 + wrist * sin(a - lag)))
        return out
    return pose


wings.clip('idle', beat(1, 14, 10))
wings.clip('move', beat(2, 19, 9, roll=4, wrist=6))
wings.clip('fall', beat(2, 7, 7, lift=13, roll=3))
wings.clip('sneak', beat(1, 44, 4, lift=-9, roll=2, wrist=9))
wings.clip('fly', beat(2, 15, 17, lift=5, roll=7, wrist=10))
wings.save()
