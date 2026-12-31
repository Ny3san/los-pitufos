"""Writes textures/knife/urban_masked.png, the paint of Karambit | Urban Masked: python cosmeticos/knives/urban_masked.py (needs numpy, the Python of Blender has it).

Strips of tape laid over each other and sprayed in greys, each sharp on the taped side and soft on the other. It repeats on
all sides. CsKnife lays it over the knife from the side, like the spray paints of Counter-Strike.
"""
import math, os, random, struct, zlib
import numpy as np

SIZE = 512
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'pitufosclient', 'textures', 'knife', 'urban_masked.png')
PAINTS = [(222, 226, 228), (190, 198, 203), (142, 153, 162), (104, 116, 127), (74, 85, 96), (242, 244, 244)]
random.seed(11)

image = np.full((SIZE, SIZE, 3), (164, 173, 180), 'f')
ys, xs = np.mgrid[0:SIZE, 0:SIZE].astype('f')
for i in range(46):
    paint = random.choices(PAINTS, (4, 5, 5, 4, 2, 2))[0]
    a = math.radians(random.choice((62, 62, 58, -28, -32, 14, 105)) + random.uniform(-5, 5))
    big = 1 - i / 60  # the last strips are the small ones on top
    half_long, half_wide = random.uniform(60, 130) * big, random.uniform(16, 46) * big
    slant, soft, strong = random.uniform(-.6, .6), random.uniform(10, 34), random.uniform(.55, .95)
    # the nearest copy, so a strip goes on at the other side
    dx = (xs - random.uniform(0, SIZE) + SIZE / 2) % SIZE - SIZE / 2
    dy = (ys - random.uniform(0, SIZE) + SIZE / 2) % SIZE - SIZE / 2
    u, v = dx * math.cos(a) + dy * math.sin(a), -dx * math.sin(a) + dy * math.cos(a)
    u = u + v * slant
    sharp = np.clip(half_wide - v + .5, 0, 1) * np.clip(half_long - np.abs(u) + .5, 0, 1)
    spray = np.clip((v + half_wide) / soft, 0, 1)
    cover = (sharp * spray * spray * (3 - 2 * spray) * strong)[..., None]
    image += (np.array(paint, 'f') - image) * cover
# the drift of the spray can, and hairline scratches
drift = sum(np.sin(2 * math.pi * (fx * xs + fy * ys) / SIZE + p) for fx, fy, p in ((1, 2, .3), (3, -1, 1.7), (-2, 5, 4.0), (5, 3, 2.2))) * 2.2
image += drift[..., None]
for _ in range(26):
    x, y, a, n = random.uniform(0, SIZE), random.uniform(0, SIZE), random.uniform(-.5, .9), random.randint(18, 70)
    for t in range(n): image[int(y + t * math.sin(a)) % SIZE, int(x + t * math.cos(a)) % SIZE] += 16 * math.sin(math.pi * t / n)

pixels = np.clip(image, 0, 255).round().astype(np.uint8) // 2 * 2
above = np.concatenate([np.zeros_like(pixels[:1]), pixels[:-1]])
raw = b''.join(b'\x02' + (row - before).tobytes() for row, before in zip(pixels, above))
chunk = lambda kind, data: struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
with open(OUT, 'wb') as f:
    f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))
print(os.path.getsize(OUT) // 1024, 'KB')
