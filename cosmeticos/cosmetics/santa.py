"""Run on cosmetics.blend before export.py and pictures.py."""
import bpy
from math import radians
from mathutils import Euler, Vector

def collection(name):
    c = bpy.data.collections.get(name)
    if not c:
        c = bpy.data.collections.new(name)
        bpy.context.scene.collection.children.link(c)
    return c

hat = collection('Santa Hat')
hat['slot'], hat['part'], hat['order'], hat['lod'] = 'Hat', 'head', 18, 1

def wool(index, color):
    name = f'santa.{index}_wool'
    mat = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    mat['color'], mat['rough'], mat['metal'], mat['glow'] = color, .94, 0., 0.
    if index == 0:
        mat['main'] = 1
    mat.diffuse_color = [pow(c / 255, 2.2) for c in bytes.fromhex(color)] + [1]
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes['Principled BSDF']
    bsdf.inputs['Base Color'].default_value = mat.diffuse_color
    bsdf.inputs['Roughness'].default_value = .94
    return mat

red, cream = wool(0, 'C1271B'), wool(1, 'F2EDE3')

def box(name, material, y, z, width, depth, height, tilt=0):
    key = 'santa.' + name
    mesh = bpy.data.meshes.get(key) or bpy.data.meshes.new(key)
    mesh.clear_geometry()
    mesh.materials.clear()
    rotation = Euler((radians(tilt), 0, 0)).to_matrix()
    verts = [rotation @ Vector((x * width / 2, d * depth / 2, h * height / 2)) + Vector((0,y,z))
             for h in (-1,1) for d in (-1,1) for x in (-1,1)]
    mesh.from_pydata(verts, [], [(0,2,3,1),(4,5,7,6),(0,1,5,4),(2,6,7,3),(0,4,6,2),(1,3,7,5)])
    mesh.materials.append(material)
    tint = mesh.color_attributes.new(name='Tint', type='FLOAT_COLOR', domain='POINT')
    for i, point in enumerate(tint.data):
        shade = (1.08 if i >= 4 else .88) + .045 * (i % 2)
        point.color = (shade,shade,shade,1)
    if key not in hat.objects:
        hat.objects.link(bpy.data.objects.new(key,mesh))

box('brim',cream,0,6.85,10.1,10.1,2.65)
box('base',red,0,8.55,9,9,1.15)
box('fold',red,.15,9.6,7.7,7.5,2.05,-10)
box('crown',red,1.1,10.55,4.85,4.8,1.95,-24)
box('tail',red,3.55,11.05,3.1,4.25,1.65,16)
box('tip',red,5.35,10.62,1.85,2.95,1.3,-51)
box('pom',cream,5.94,9.05,2.5,2.5,2.5,12)

# A second shelf option shares the hat meshes and uses the halo in its rest pose.
combo = collection('Santa Hat Halo')
combo['slot'], combo['part'], combo['order'] = 'Hat', 'head', 19
for obj in hat.objects:
    if obj.name not in combo.objects:
        combo.objects.link(obj)
ring = [o for o in bpy.data.collections['Halo'].objects if o.type == 'MESH']
points = [v.co for o in ring for v in o.data.vertices]
scale = 9.8 / (max(v.x for v in points) - min(v.x for v in points))
bottom = min(v.z for v in points)
for obj in ring:
    name = 'santa.' + obj.name
    if name in combo.objects:
        continue
    mesh = obj.data.copy()
    for v in mesh.vertices:
        v.co.z -= bottom
        v.co *= scale
        v.co.z += 13.2
    for i, source in enumerate(mesh.materials):
        key = 'santa.' + str(2 + int(source.name.split('.')[1].split('_')[0])) + '_halo'
        mat = bpy.data.materials.get(key) or source.copy()
        mat.name = key
        if 'main' in mat:
            del mat['main']
        mesh.materials[i] = mat
    combo.objects.link(bpy.data.objects.new(name, mesh))
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath)
