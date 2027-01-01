"""Renders the cards of the Cosmetics page into src/main/resources/assets/pitufosclient/textures/gui/cosmetics.png:

    blender -b cosmeticos/cosmetics/cosmetics.blend --python cosmeticos/cosmetics/pictures.py

One cell per model of cosmetics.json, in its order (Cosmetics.picture finds them by it), on a grey doll. Run it after export.py.
"""
import math, os, tempfile
import bpy
import numpy as np
from mathutils import Vector

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'pitufosclient', 'textures', 'gui', 'cosmetics.png')
CELL, COLUMNS, ROWS = 128, 6, 4  # the same numbers as in Cosmetics.java
# corner and size of the parts of the doll, from the joint of the part a model sits on
DOLL = {'head': [((-4, -4, 0), (8, 8, 8)), ((-4, -2, -5), (8, 4, 5)), ((-8, -2, -5), (4, 4, 5)), ((4, -2, -5), (4, 4, 5))],
        'body': [((-4, -4, 0), (8, 8, 8)), ((-4, -2, -12), (8, 4, 12)), ((-8, -2, -12), (4, 4, 12)), ((4, -2, -12), (4, 4, 12))],
        # sits where MiniMe.java puts it
        'Mini-Me': [((-1.76, -1.76, 5.8), (3.5, 3.5, 3.5)), ((-1.44, -.72, 1.5), (2.88, 1.44, 4.3)), ((-2.88, -.72, 1.5), (1.44, 1.44, 4.3)), ((1.44, -.72, 1.5), (1.44, 1.44, 4.3)),
                    ((-1.5, -4.3, 1.5), (1.4, 4.3, 1.4)), ((.1, -4.3, 1.5), (1.4, 4.3, 1.4))]}


def box(corner, size, material):
    bpy.ops.mesh.primitive_cube_add(size=1, location=[c + s / 2 for c, s in zip(corner, size)])
    o = bpy.context.object
    o.scale = [s - 0.02 for s in size]
    o.data.materials.append(material)
    return o


def sun(turn, power):
    light = bpy.data.lights.new('sun', 'SUN')
    light.energy, light.angle = power, 0.3
    o = bpy.data.objects.new('sun', light)
    o.rotation_euler = turn
    bpy.context.scene.collection.objects.link(o)


def main():
    s = bpy.context.scene
    models = sorted((c for c in bpy.data.collections if 'order' in c), key=lambda c: c['order'])
    assert len(models) <= COLUMNS * ROWS, 'the sheet is full'
    everything = {o for c in models for o in c.objects}
    for o in bpy.data.objects: o.hide_render = True
    for c in bpy.data.collections: c.hide_render = c.hide_viewport = False
    grey = bpy.data.materials.new('doll')
    grey.use_nodes = True
    grey.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = (0.055, 0.06, 0.07, 1)
    grey.node_tree.nodes['Principled BSDF'].inputs['Roughness'].default_value = 0.9
    dolls = {part: [box(*b, grey) for b in boxes] for part, boxes in DOLL.items()}
    camera = bpy.data.objects.new('camera', bpy.data.cameras.new('camera'))
    camera.data.type = 'ORTHO'
    camera.data.clip_end = 1000
    s.collection.objects.link(camera)
    s.camera = camera
    s.world = bpy.data.worlds.new('sky')
    s.world.use_nodes = True
    s.world.node_tree.nodes['Background'].inputs[0].default_value = (0.75, 0.82, 1, 1)
    s.world.node_tree.nodes['Background'].inputs[1].default_value = 0.7
    s.render.engine = 'CYCLES'
    s.cycles.samples, s.cycles.use_denoising = 48, True
    s.render.film_transparent = True
    s.render.resolution_x = s.render.resolution_y = CELL
    s.render.resolution_percentage = 100
    s.view_settings.view_transform = 'Standard'
    s.render.image_settings.file_format, s.render.image_settings.color_mode = 'PNG', 'RGBA'
    sheet = np.zeros((ROWS * CELL, COLUMNS * CELL, 4), np.float32)
    lights = {}
    for i, c in enumerate(models):
        doll = c.name if c.name in DOLL else c['part']
        back = doll == 'body'
        for part, boxes in dolls.items():
            for o in boxes: o.hide_render = part != doll
        for o in everything: o.hide_render = o.type != 'MESH' or o.name not in c.objects
        for rig in (o for o in c.objects if o.type == 'ARMATURE'): rig.data.pose_position = 'REST'
        bpy.context.view_layer.update()
        # from the front a little to the side; things on the back from behind, the flat ring of the halo from higher up
        look = Vector((0.55, 1, -1 if c.name == 'Halo' else -0.42) if not back else (-0.5, -1, -0.35)).normalized()
        if c.name == 'Santa Hat':
            look = Vector((1, .32, -.24)).normalized()
        turn = look.to_track_quat('-Z', 'Y')
        side, up = turn @ Vector((1, 0, 0)), turn @ Vector((0, 1, 0))
        points = [o.matrix_world @ Vector(p) for o in c.objects if o.type == 'MESH' for p in o.bound_box]
        points += [o.matrix_world @ Vector(p) for o in dolls[doll][:{'head': 1, 'body': 2}.get(doll)] for p in o.bound_box]
        xs, ys = [p @ side for p in points], [p @ up for p in points]
        camera.data.ortho_scale = max(max(xs) - min(xs), max(ys) - min(ys)) * 1.06
        camera.rotation_euler = turn.to_euler()
        camera.location = side * ((max(xs) + min(xs)) / 2) + up * ((max(ys) + min(ys)) / 2) - look * 200
        if back not in lights:
            lights[back] = True
            sun((math.radians(48), 0, math.radians(-35 if not back else 150)), 2.6)
        s.render.filepath = os.path.join(tempfile.gettempdir(), 'pitufos-cosmetic.png')
        bpy.ops.render.render(write_still=True)
        image = bpy.data.images.load(s.render.filepath)
        pixels = np.array(image.pixels[:], np.float32).reshape(CELL, CELL, 4)  # its first row is the lowest
        bpy.data.images.remove(image)
        top, left = (ROWS - 1 - i // COLUMNS) * CELL, i % COLUMNS * CELL
        sheet[top:top + CELL, left:left + CELL] = pixels
        print('RENDERED', c['order'], c.name)
    out = bpy.data.images.new('sheet', COLUMNS * CELL, ROWS * CELL, alpha=True)
    out.pixels = sheet.ravel()
    out.filepath_raw, out.file_format = os.path.abspath(OUT), 'PNG'
    out.save()
    print('SHEET', os.path.getsize(OUT) // 1024, 'KB')


main()
