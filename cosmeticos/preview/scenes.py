"""Renders the backgrounds of the previews in the menu (gui/Preview) into src/main/resources/assets/pitufosclient/textures/gui/preview:

    blender -b --python cosmeticos/preview/scenes.py -- [night cave nether map]

Everything is made here: 16 by 16 pixel textures from noise, a world of blocks, the light. Preview.scene puts the ground at
74 % of the height and feet at 85 %, so the middle stays calm and the front is flat.
"""
import math, os, random, sys
import bpy
import numpy as np
from mathutils import Vector, noise

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'pitufosclient', 'textures', 'gui', 'preview')
WIDE, HIGH = 960, 276  # three pixels for each of the menu
# colour, how rough the noise is, glow
TILES = {'grass': ('5E8F45', .16, 0), 'side': ('5E8F45', .14, 0), 'dirt': ('75543A', .18, 0), 'stone': ('7C7F85', .11, 0), 'log': ('5A4128', .14, 0),
         'leaves': ('3F6E35', .34, 0), 'deep': ('4A4B54', .16, 0), 'water': ('2F5FA8', .07, 0), 'sand': ('CDBD8A', .08, 0), 'lava': ('FF6A14', .3, 1.1),
         'light': ('FFC766', .22, 1.5), 'rack': ('6E2B2B', .24, 0), 'soul': ('43322B', .2, 0), 'planks': ('9A7443', .1, 0), 'snow': ('E4ECF4', .05, 0),
         'gold': ('7C7F85', .11, 0), 'gem': ('4A4B54', .16, 0), 'basalt': ('3A3A42', .16, 0)}
NAMES = list(TILES)


def rgb(text): return np.array([int(text[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def tile(name):
    color, rough, _ = TILES[name]
    r = np.random.default_rng(NAMES.index(name) + 5)
    fine = r.random((16, 16)) - .5
    wide = np.kron(r.random((4, 4)) - .5, np.ones((4, 4)))
    out = rgb(color)[None, None] * (1 + rough * 1.5 * (fine + wide * .8))[..., None]
    if name == 'log': out *= (1 + .16 * np.sin(np.arange(16) * 2.4))[None, :, None]
    if name == 'planks': out *= np.where(np.arange(16) % 4 == 0, .72, 1)[:, None, None]
    if name in ('gold', 'gem'):
        ore = rgb('F2C744' if name == 'gold' else '58E0DA')
        for _ in range(7):
            x, y = r.integers(1, 14, 2)
            out[y:y + 2, x:x + 2] = ore * r.uniform(.8, 1.1)
    return np.clip(out, 0, 1)


def atlas():
    tiles = {n: tile(n) for n in NAMES}
    ragged = np.random.default_rng(3).integers(10, 14, 16)  # row 0 is the lowest: dirt under an uneven edge of grass
    for x in range(16): tiles['side'][:ragged[x], x] = tiles['dirt'][:ragged[x], x]
    pixels = np.ones((16, 16 * len(NAMES), 4), 'f')
    for i, n in enumerate(NAMES): pixels[:, i * 16:i * 16 + 16, :3] = tiles[n]
    image = bpy.data.images.new('atlas', pixels.shape[1], 16)
    image.pixels.foreach_set(pixels.ravel())
    out = []
    for glow in sorted({t[2] for t in TILES.values()}):
        m = bpy.data.materials.new(f'glow{glow}')
        m.use_nodes = True
        tree = m.node_tree
        picture = tree.nodes.new('ShaderNodeTexImage')
        picture.image, picture.interpolation = image, 'Closest'
        shader = tree.nodes['Principled BSDF']
        shader.inputs['Roughness'].default_value = .95
        shader.inputs['Specular IOR Level'].default_value = .1
        tree.links.new(picture.outputs[0], shader.inputs['Base Color'])
        if glow:
            tree.links.new(picture.outputs[0], shader.inputs['Emission Color'])
            shader.inputs['Emission Strength'].default_value = glow
        out.append((glow, m))
    return out


SIDES = (((0, 0, 1), ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))), ((0, 0, -1), ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0))),
         ((0, -1, 0), ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))), ((0, 1, 0), ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1))),
         ((-1, 0, 0), ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1))), ((1, 0, 0), ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))))


def build(blocks, materials):
    """blocks: {(x, y, z): name}. Only faces next to air."""
    verts, faces, uv, mats = [], [], [], []
    glows = [g for g, _ in materials]
    for (x, y, z), name in blocks.items():
        for (dx, dy, dz), corners in SIDES:
            if (x + dx, y + dy, z + dz) in blocks: continue
            use = name if name != 'grass' or dz == 1 else 'dirt' if dz == -1 else 'side'
            o, i = len(verts), NAMES.index(use)
            verts += [(x + a, y + b, z + c) for a, b, c in corners]
            faces.append((o, o + 1, o + 2, o + 3))
            uv += [((i + .002 + a * .996) / len(NAMES), b) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            mats.append(glows.index(TILES[use][2]))
    mesh = bpy.data.meshes.new('world')
    mesh.from_pydata(verts, [], faces)
    mesh.uv_layers.new().data.foreach_set('uv', [c for p in uv for c in p])
    for _, m in materials: mesh.materials.append(m)
    mesh.polygons.foreach_set('material_index', mats)
    bpy.context.collection.objects.link(bpy.data.objects.new('world', mesh))


def wave(x, y, size, seed): return noise.noise(Vector((x / size, y / size, seed * 7.3)))


def tree(blocks, x, y, z, tall):
    for h in range(tall): blocks[x, y, z + h] = 'log'
    for h, r in ((tall - 2, 2), (tall - 1, 2), (tall, 1), (tall + 1, 1)):
        for a in range(-r, r + 1):
            for b in range(-r, r + 1):
                if abs(a) == r and abs(b) == r and (r == 1 or random.random() < .6): continue
                blocks.setdefault((x + a, y + b, z + h), 'leaves')


def lamp(at, power, color, size=.3):
    data = bpy.data.lights.new('lamp', 'POINT')
    data.energy, data.color, data.shadow_soft_size = power, color, size
    ob = bpy.data.objects.new('lamp', data)
    ob.location = at
    bpy.context.collection.objects.link(ob)


def sun(turn, power, color, soft=.05):
    data = bpy.data.lights.new('sun', 'SUN')
    data.energy, data.color, data.angle = power, color, soft
    ob = bpy.data.objects.new('sun', data)
    ob.rotation_euler = [math.radians(a) for a in turn]
    bpy.context.collection.objects.link(ob)


def look(at, turn, lens=24, shift=0.0, ortho=0):
    data = bpy.data.cameras.new('camera')
    data.lens, data.shift_y = lens, shift
    if ortho: data.type, data.ortho_scale = 'ORTHO', ortho
    ob = bpy.data.objects.new('camera', data)
    ob.location, ob.rotation_euler = at, [math.radians(a) for a in turn]
    bpy.context.collection.objects.link(ob)
    bpy.context.scene.camera = ob


def sky(low, high, power=1.0):
    world = bpy.data.worlds.new('sky')
    bpy.context.scene.world = world
    world.use_nodes = True
    t = world.node_tree
    place, split, ramp = t.nodes.new('ShaderNodeTexCoord'), t.nodes.new('ShaderNodeSeparateXYZ'), t.nodes.new('ShaderNodeValToRGB')
    t.links.new(place.outputs['Generated'], split.inputs[0])
    t.links.new(split.outputs[2], ramp.inputs[0])
    ramp.color_ramp.elements[0].color, ramp.color_ramp.elements[1].color = (*low, 1), (*high, 1)
    ramp.color_ramp.elements[1].position = .42
    t.links.new(ramp.outputs[0], t.nodes['Background'].inputs[0])
    t.nodes['Background'].inputs[1].default_value = power


def glowing(verts, faces, color, power):
    m = bpy.data.materials.new('glowing')
    m.use_nodes = True
    s = m.node_tree.nodes['Principled BSDF']
    s.inputs['Base Color'].default_value = (0, 0, 0, 1)
    s.inputs['Emission Color'].default_value, s.inputs['Emission Strength'].default_value = (*color, 1), power
    mesh = bpy.data.meshes.new('glowing')
    mesh.from_pydata(verts, [], faces)
    mesh.materials.append(m)
    bpy.context.collection.objects.link(bpy.data.objects.new('glowing', mesh))


def meadow(x, y):
    """Height of the field: flat in front, hills behind."""
    far = max(0, min(1, (y - 12) / 30))
    return round(far * (7.5 * (wave(x, y, 17, 1) + .42) + 4.5 * far) + (wave(x, y, 8, 4) * 1.3 if y > 10 else 0))


def night():
    blocks = {}
    for x in range(-66, 67):
        for y in range(-14, 62):
            top = meadow(x, y)
            pond = y in range(4, 12) and wave(x, y, 9, 8) > .1 and abs(x) > 5
            for z in range(max(-2, top - 5), top + 1): blocks[x, y, z] = 'grass' if z == top else 'dirt' if z > top - 3 else 'stone'
            if pond: blocks[x, y, top] = 'water'
            elif top > 9: blocks[x, y, top] = 'snow' if top > 10 else 'stone'
    for x, y, tall in ((-13, 13, 5), (-17, 17, 6), (-9, 22, 5), (15, 15, 6), (20, 19, 5), (11, 25, 5), (26, 24, 6), (-25, 23, 6), (-30, 30, 5), (3, 33, 5), (-4, 38, 6), (34, 33, 6), (18, 37, 5), (-38, 21, 6), (43, 25, 5), (-47, 33, 6), (52, 36, 6)): tree(blocks, x, y, meadow(x, y) + 1, tall)
    # a small house with light in its windows
    x0, y0 = -23, 27
    z0 = max(meadow(x, y) for x in range(x0, x0 + 7) for y in range(y0, y0 + 5)) + 1
    for x in range(7):
        for y in range(5):
            for z in range(-4, 4): blocks[x0 + x, y0 + y, z0 + z] = 'stone' if z < 0 else 'light' if y == 0 and z in (1, 2) and x in (1, 2, 4, 5) else 'planks'
            for z in range(4):
                if z <= y <= 4 - z: blocks[x0 + x, y0 + y, z0 + 4 + z] = 'log'
    for x, y in ((-6, 15), (8, 17), (-19, 24)):
        z = meadow(x, y) + 1
        blocks[x, y, z], blocks[x, y, z + 1] = 'log', 'light'
        lamp((x + .5, y - .6, z + 1.5), 160, (1, .66, .3))
    build(blocks, atlas())
    # moon and stars
    m, r = Vector((26, 95, 32)), 3.3
    glowing([m + Vector((a * r, 0, b * r)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], [(0, 1, 2, 3)], (.86, .92, 1), 1.6)
    stars, faces = [], []
    for _ in range(170):
        p, s = Vector((random.uniform(-95, 95), 110, random.uniform(6, 62))), random.uniform(.1, .24)
        faces.append(tuple(range(len(stars), len(stars) + 4)))
        stars += [p + Vector((a * s, 0, b * s)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    glowing(stars, faces, (.8, .88, 1), .9)
    sky((.055, .085, .17), (.008, .013, .035), 1.5)
    sun((58, 0, 148), .35, (.6, .72, 1))
    sun((52, 0, -28), 1.05, (.55, .68, 1))
    look((.5, -26, 3.1), (90, 0, 0), 24, .058)


def cave():
    blocks = {}
    for x in range(-28, 29):
        for y in range(-7, 24):
            floor = round(max(0, y - 9) * .22 + wave(x, y, 6, 2) * 1.6 * min(1, max(0, y - 6) / 4) + max(0, abs(x + .5) - 13) * .55)
            roof = round(9.2 - max(0, y - 7) * .17 + wave(x, y, 5, 5) * 2.6 - max(0, abs(x) - 11) * .3)
            for z in range(-3, floor + 1): blocks[x, y, z] = 'deep' if wave(x + z, y, 5, 6) < .05 else 'stone'
            for z in range(roof, 14): blocks[x, y, z] = 'stone' if wave(x + z, y, 4, 7) < .1 else 'deep'
            if y > 21:
                for z in range(-3, 14): blocks[x, y, z] = 'deep'
            if y in range(8, 21) and wave(x, y, 5, 9) > .22 and abs(x) > 3:
                blocks[x, y, floor] = 'lava'
                if (x + y) % 4 == 0: lamp((x + .5, y + .5, floor + 1.7), 45, (1, .38, .1))
    for (x, y, z), name in list(blocks.items()):
        if name in ('stone', 'deep') and random.random() < .022: blocks[x, y, z] = random.choice(('gold', 'gem'))
    for x, y in ((-7, 12), (9, 14), (-15, 9), (16, 8)):
        z = max(k for (a, b, k), n in blocks.items() if a == x and b == y and k < 7) + 1
        blocks[x, y, z] = 'log'
        blocks[x, y, z + 1] = 'light'
        lamp((x + .5, y - .6, z + 1.6), 150, (1, .68, .34))
    build(blocks, atlas())
    sky((.03, .04, .07), (.03, .04, .07), 1)
    lamp((0, -9, 6), 700, (.55, .68, 1), 3)
    look((.5, -18, 2.9), (90, 0, 0), 24, .058)


def nether():
    blocks = {}
    for x in range(-56, 57):
        for y in range(-14, 52):
            lake = y in range(9, 34) and wave(x, y, 12, 3) > -.12
            floor = round(max(0, y - 9) * .08 + wave(x, y, 9, 2) * 3.2 * min(1, max(0, y - 7) / 6) + max(0, abs(x) - 18) * .45)
            floor = -1 if lake else max(0, floor)
            for z in range(-4, floor + 1): blocks[x, y, z] = 'lava' if lake and z == floor else 'soul' if wave(x, y, 6, 11) > .28 and z == floor else 'rack'
            roof = round(19 - max(0, y - 9) * .1 + wave(x, y, 7, 5) * 5)
            for z in range(roof, 25): blocks[x, y, z] = 'rack'
            if y > 12 and wave(x, y, 3, 14) > .5: blocks[x, y, roof - 1] = 'light'
            if lake and (x % 7, y % 7) == (3, 3): lamp((x + .5, y + .5, 2), 260, (1, .36, .09), 1)
    for x, y, r in ((-14, 17, 2), (13, 21, 2), (24, 15, 3), (-27, 26, 3), (4, 34, 2)):
        for a in range(-r, r + 1):
            for b in range(-r, r + 1):
                if abs(a) + abs(b) <= r:
                    for z in range(-2, 24 if abs(a) + abs(b) < r else random.randint(3, 9)): blocks[x + a, y + b, z] = 'basalt'
    build(blocks, atlas())
    sky((.16, .035, .02), (.05, .012, .012), 1)
    lamp((0, -16, 8), 1500, (1, .62, .5), 3)
    look((.5, -26, 3.1), (90, 0, 0), 24, .058)


def map():
    blocks = {}
    for x in range(-52, 53):
        for y in range(-18, 19):
            h = wave(x, y, 19, 2) * 1.25 + wave(x, y, 7, 4) * .4
            top = round(max(0, h + .1) * 9)
            name = 'water' if h < -.18 else 'sand' if h < -.08 else 'grass' if top < 5 else 'stone' if top < 7 else 'snow'
            for z in range(top - 2, top + 1): blocks[x, y, z] = name
            if name == 'grass' and wave(x, y, 6, 9) > .12 and random.random() < .4: blocks[x, y, top + 1] = blocks[x, y, top + 2] = 'leaves'
    build(blocks, atlas())
    sky((.35, .42, .55), (.35, .42, .55), .4)
    sun((42, 0, -50), 1.15, (1, .95, .86), .02)
    look((0, 0, 60), (0, 0, 0), ortho=92)


def render(name):
    random.seed(4)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    globals()[name]()
    s = bpy.context.scene
    s.render.engine = 'CYCLES'
    s.cycles.samples, s.cycles.use_denoising, s.cycles.max_bounces = 40, True, 4
    s.render.resolution_x, s.render.resolution_y = WIDE, HIGH
    s.view_settings.view_transform = 'Standard'
    s.render.image_settings.color_mode = 'RGB'
    s.render.image_settings.compression = 100
    s.render.filepath = os.path.abspath(os.path.join(OUT, name + '.png'))
    bpy.ops.render.render(write_still=True)
    print('RENDERED', name, os.path.getsize(s.render.filepath) // 1024, 'KB')


if __name__ == '__main__':
    given = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []
    for one in given or ('night', 'cave', 'nether', 'map'): render(one)
