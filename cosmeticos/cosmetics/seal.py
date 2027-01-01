"""Build the Seal Hat collection before export.py and pictures.py."""
import bpy
from math import radians
from mathutils import Euler, Vector

name = 'Seal Hat'
hat = bpy.data.collections.get(name)
if not hat:
    hat = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(hat)
hat['slot'], hat['part'], hat['order'], hat['lod'] = 'Hat', 'head', 20, 1

def material(i, color):
    key = f'seal.{i}_fur'
    mat = bpy.data.materials.get(key) or bpy.data.materials.new(key)
    mat['color'], mat['rough'], mat['metal'], mat['glow'] = color, .91, 0., 0.
    if i == 0:
        mat['main'] = 1
    mat.diffuse_color = [pow(c / 255, 2.2) for c in bytes.fromhex(color)] + [1]
    mat.use_nodes = True
    shader = mat.node_tree.nodes['Principled BSDF']
    shader.inputs['Base Color'].default_value = mat.diffuse_color
    shader.inputs['Roughness'].default_value = .91
    return mat

snow, ice, ink, pearl = [material(i,c) for i,c in enumerate(('F5F5F2','C9CDD2','181820','FFFFFF'))]

def block(part, mat, center, size, angles=(0,0,0), bevel=0):
    key = 'seal.' + part
    mesh = bpy.data.meshes.get(key) or bpy.data.meshes.new(key)
    mesh.clear_geometry()
    mesh.materials.clear()
    rot = Euler(tuple(map(radians,angles))).to_matrix()
    w,d,h = size
    vertices = [rot @ Vector((x*w/2,y*d/2,z*h/2)) + Vector(center)
                for z in (-1,1) for y in (-1,1) for x in (-1,1)]
    mesh.from_pydata(vertices, [], [(0,2,3,1),(4,5,7,6),(0,1,5,4),(2,6,7,3),(0,4,6,2),(1,3,7,5)])
    mesh.materials.append(mat)
    tint = mesh.color_attributes.new(name='Tint', type='FLOAT_COLOR', domain='POINT')
    for i,point in enumerate(tint.data):
        k = 1.06 if i>=4 or mat == pearl else .88
        point.color = (k,k,k if i>=4 else k*1.06,1)
    obj = hat.objects.get(key)
    if not obj:
        obj = bpy.data.objects.new(key,mesh)
        hat.objects.link(obj)
    obj.modifiers.clear()
    if bevel:
        mod = obj.modifiers.new('Soft corners','BEVEL')
        mod.width, mod.segments = bevel, 1

block('belly',ice,(0,0,8.65),(7.45,7.9,1.35),bevel=.36)
block('body',snow,(0,-.55,10.65),(7.9,6.7,4.65),bevel=.55)
block('head',snow,(0,-3.85,10.25),(6.45,3.05,4.3),bevel=.33)
block('rump',snow,(0,3,10.12),(6.55,3.35,3.72),(-14,0,0),.33)
block('tail',snow,(0,4.75,9.32),(4.75,2.3,2.7),(-27,0,0),.24)
block('muzzle',ice,(0,-5.55,9.2),(2.25,.72,1.58),bevel=.15)
block('nose',ink,(0,-5.98,9.5),(1.06,.29,.64),bevel=.09)
block('mouth',ink,(0,-5.94,9.04),(.22,.14,.46))
for s in (-1,1):
    def side(part,mat,x,y,z,size,angles=(0,0,0),bevel=0):
        block(part+str(s),mat,(s*x,y,z),size,angles,bevel)
    side('flipper',ice,4.55,-1.65,8.15,(.85,2.35,4.45),(-9,-34*s,0),.14)
    side('fluke',ice,1.39,5.88,8.23,(2.03,2.17,.75),(-31,0,-14*s),.12)
    side('eye',ink,1.62,-5.42,10.62,(1.27,.19,1.37),bevel=.08)
    side('spark',pearl,1.9,-5.54,11.02,(.36,.08,.36))
    side('brow',ice,1.13,-5.4,11.78,(.38,.1,.32))
    side('whisker',ink,1.96,-5.45,9.39,(1.84,.15,.18),(0,8*s,0))
    side('whiskerLow',ink,1.74,-5.45,8.94,(1.49,.15,.18),(0,23*s,0))

for obj in hat.objects:
    for v in obj.data.vertices:
        v.co.y *= .925
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath)
