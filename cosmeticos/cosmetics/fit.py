"""Scales a cosmetic of cosmetics.blend down to the player's size, then saves the .blend:

    blender -b art/cosmetics/cosmetics.blend --python art/cosmetics/fit.py

A hat is at most WIDEST[slot] pixels across (the head is 8), shrunk around the top of the head; wings around the upper
back. Meshes, bones and the moves of the animations shrink together. Run export.py and pictures.py after it.
"""
import bpy
from mathutils import Matrix, Vector

WIDEST = {'Hat': (12.5, Vector((0, 0, 8))), 'Back': (32, Vector((0, 2, -2)))}

for c in bpy.data.collections:
    if c.get('slot') not in WIDEST: continue
    most, pivot = WIDEST[c['slot']]
    meshes = [o for o in c.objects if o.type == 'MESH']
    rig = next((o for o in c.objects if o.type == 'ARMATURE'), None)
    if rig: rig.data.pose_position = 'REST'
    points = [o.matrix_world @ v.co for o in meshes for v in o.data.vertices]
    span = max(max(p[i] for p in points) - min(p[i] for p in points) for i in (0, 1))
    if span <= most: continue
    f = most / span
    s = Matrix.Translation(pivot) @ Matrix.Scale(f, 4) @ Matrix.Translation(-pivot)
    for o in meshes: o.data.transform(o.matrix_world.inverted() @ s @ o.matrix_world)
    if rig:
        rig.data.transform(rig.matrix_world.inverted() @ s @ rig.matrix_world)
        ident = meshes[0].name.split('.')[0]
        for a in bpy.data.actions:
            if not a.name.startswith(ident + '.'): continue
            for layer in a.layers:
                for strip in layer.strips:
                    for bag in strip.channelbags:
                        for fc in bag.fcurves:
                            if not fc.data_path.endswith('.location'): continue
                            for k in fc.keyframe_points:
                                for point in (k.co, k.handle_left, k.handle_right): point[1] *= f
        rig.data.pose_position = 'POSE'
    for o in meshes: o.data.update()
    print(f'{c.name}: {span:.1f} -> {most} px ({f:.2f})')

bpy.ops.wm.save_mainfile()
