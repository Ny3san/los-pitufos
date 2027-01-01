"""blender -b -t 2 -P cosmeticos/cosmetics/mini_me.py"""
import bpy
from pathlib import Path
from mathutils import Vector

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
palette = {}
for name, rgb in dict(hair='19191e', fringe='323238', skin='cda899', blue='405682',
                      denim='839aaa', white='faf5ed', ice='afdbef', iris='583e71',
                      oak='805d43', walnut='543b2c').items():
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = [pow(x/255, 2.2) for x in bytes.fromhex(rgb)] + [1]
    palette[name] = mat

def box(parent, name, color, loc, size):
    bpy.ops.mesh.primitive_cube_add(size=1)
    obj = bpy.context.object
    obj.name = name
    obj.parent = parent
    obj.location = loc
    obj.scale = size
    obj.data.materials.append(palette[color])

def joint(parent, name, loc):
    bpy.ops.object.empty_add(type='PLAIN_AXES')
    obj = bpy.context.object
    obj.name, obj.parent, obj.location = name, parent, loc
    return obj

def avatar(root, tiny):
    box(root,'Jacket','blue',(0,0,6),(8,4,12))
    box(root,'Shirt','white',(0,-2.04,6),(4,.1,12))
    head = joint(root,'Head',(0,0,12))
    head.scale = (1.22 if tiny else 1,)*3
    box(head,'Face','skin',(0,0,4),(8,8,8))
    box(head,'Hair','hair',(0,0,6.25),(8.4,8.4,4))
    box(head,'Nape','hair',(0,2,3),(8.3,4.3,6))
    for i,h in enumerate([3,2,1,2,2,1,3,3]):
        box(head,'Bangs','fringe' if i in (1,6) else 'hair',(i-3.5,-4.15,5-h/2),(1,.24,h))
    for d in [-1,1]:
        box(head,'Eye','white',(2*d,-4.03,2.5),(2,.1,1))
        box(head,'Iris','iris',(1.5*d,-4.1,2.5),(1,.1,1))
        arm = joint(root,'Arm',(6*d,0,10))
        arm.rotation_euler.x = -.25 if tiny else 0
        box(arm,'Hand','skin',(0,0,-4),(4,4,12))
        box(arm,'Sleeve','blue',(0,0,-1),(4.2,4.2,6.2))
        for x,z in [(3,1),(1,3)]:
            box(arm,'Star','ice',(0,-2.13,-1),(x,.1,z))
        leg = joint(root,'Leg',(2*d,0,0))
        leg.rotation_euler.x = -1.37 if tiny else 0
        box(leg,'Jeans','denim',(0,0,-4),(4,4,8))
        box(leg,'Sneaker','white',(0,0,-10),(4,4.2,4))

owner = joint(None,'Owner',(0,0,0))
avatar(owner,False)
pet = joint(owner,'Mini-Me',(8,0,12))
pet.scale = (.36,)*3
box(pet,'Seat','oak',(0,0,1.5),(12,10,1))
box(pet,'Base','walnut',(0,0,.5),(10,8,1))
body = joint(pet,'Seated',(0,0,4))
avatar(body,True)
bpy.ops.object.camera_add(location=(28,-55,30))
scene.camera = cam = bpy.context.object
cam.rotation_euler = (Vector((6,0,16))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 17
scene.render.engine = 'BLENDER_WORKBENCH'
scene.display.shading.color_type = 'MATERIAL'
scene.display.shading.show_cavity = True
scene.render.resolution_x = scene.render.resolution_y = 640
scene.render.filepath = '//mini_me.png'
bpy.ops.wm.save_as_mainfile(filepath=str(Path(__file__).with_suffix('.blend')))
bpy.ops.render.render(write_still=True)
