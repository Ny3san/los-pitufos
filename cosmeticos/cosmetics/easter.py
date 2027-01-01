"""Create the two shoulder bones, layered plumage and spring garlands."""
import bpy
from math import sin, cos, tau, radians
from mathutils import Vector, Quaternion

scene = bpy.context.scene
name = 'Easter Feather Wings'
old = bpy.data.collections.get(name)
if old:
    for o in list(old.objects):
        assert o.name.startswith('easter.')
        bpy.data.objects.remove(o, do_unlink=True)
    bpy.data.collections.remove(old)
    for action in list(bpy.data.actions):
        if action.name.startswith('easter.'):
            bpy.data.actions.remove(action)
c = bpy.data.collections.new(name)
scene.collection.children.link(c)
c['slot'], c['part'], c['order'], c['lod'] = 'Back', 'body', 21, .65
mats = []
for i, rgb in enumerate(('FFF5E6','CEDFE9','F9BFD8','B999B5','8AC969','508046','FF8898','85BEFF','FFE482')):
    m = bpy.data.materials.get(f'easter.{i}_spring') or bpy.data.materials.new(f'easter.{i}_spring')
    m['color'], m['rough'], m['metal'], m['glow'] = rgb, .83, 0., .58 if i==8 else 0.
    if i==0: m['main']=1
    m.diffuse_color = [pow(x/255,2.2) for x in bytes.fromhex(rgb)]+[1]
    m.use_nodes=True
    m.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value=m.diffuse_color
    mats.append(m)

arm=bpy.data.armatures.new('easter')
rig=bpy.data.objects.new('easter.rig',arm)
c.objects.link(rig)
bpy.context.view_layer.objects.active=rig
bpy.ops.object.mode_set(mode='EDIT')
for s in (-1,1):
    b=arm.edit_bones.new(str(s))
    b.head=(s*1.55,3.35,-2)
    b.tail=(s*1.55,4.35,-2)
bpy.ops.object.mode_set(mode='OBJECT')

for s in (-1,1):
    verts, faces, colors, tints = [], [], [], []
    # Convex tapered prisms in the wing plane, visible from both sides.
    def blade(a,b,width,tip,depth,color,thick=.32):
        x,z=a
        dx,dz=b[0]-x,b[1]-z
        length=(dx*dx+dz*dz)**.5
        first=len(verts)
        profile=((0,0),(.36,-width*.5),(.83,-tip*.5),(1,0),(.83,tip*.5),(.36,width*.5))
        if length<3.5:
            profile=((0,-width*.45),(.75,-tip*.5),(1,tip*.38),(0,width*.45))
        n=len(profile)
        for face in (-1,1):
            for t,w in profile:
                u=x+t*dx-w*dz/length
                h=z+t*dz+w*dx/length
                verts.append((s*u,depth+.17*u+.11*h+face*thick/2,h))
                k=.86+.28*t
                tints.append((k,k,k,1))
        surfaces=[list(range(n)),list(reversed(range(n,2*n)))]
        surfaces.extend([[(j+1)%n,j,j+n,(j+1)%n+n] for j in range(n)])
        for f in surfaces:
            faces.append([first+i for i in (f if s==1 else f[::-1])])
            colors.append(color)

    for i,(x,z) in enumerate([(15.6,10.7),(15.45,8.5),(15,6.6),(15.6,4.3),(15,2.3),(14,.5),(12,-.65),(9,-2.7),(6.8,-4.3)]):
        root=(2.2+.25*i,-2-.25*i)
        mid=(root[0]*.38+x*.62,root[1]*.38+z*.62)
        d=4.5+.15*i
        blade(root,(x,z),3.4,1.65,d,1 if i%3 else 0,.46)
        for side in (-1,1):
            blade(mid,(x,z),1.75,1.25,d+side*.27,2 if i%3==1 else 0,.09)
            blade(root,mid,2.05,1.18,d+side*.33,3 if i%3==2 else 1,.14)
    # Curled stems trace the leading edge and trail below the cape.
    for path in [[(1.6,-2),(4.6,.4),(7,1.9),(8,4),(7.4,5.4),(6.3,5.6),(5.65,4.7),(6.1,4.1),(6.7,4.35)],
                 [(1.6,-2),(2.6,-6.6),(4,-9.65),(6,-11.7),(7.5,-11.1),(7.65,-10),(6.8,-9.4),(6.15,-10)]]:
        for j,(a,b) in enumerate(zip(path,path[1:])):
            end=tuple(v+.24*(v-u) for u,v in zip(a,b))
            blade(a,end,.88,.72,5.35,4 if j%3 else 5,1.65)
    for x,z,r,col in [(6.6,1.55,1.32,6),(3.75,-8.7,1.02,7),(11.6,1.4,.71,7),(4.5,-4.2,.78,6)]:
        if s<0: col=13-col
        for side in (-1,1):
            d=5.15+side*1.73
            for k in range(4):
                a=tau*k/4+.32
                blade((x,z),(x+r*cos(a),z+r*sin(a)),r*.82,r*.54,d,col,.23)
            blade((x,z-.47*r),(x,z+.47*r),r*.85,r*.64,d+side*.16,8,.18)
    mesh=bpy.data.meshes.new('easter.plumes')
    mesh.from_pydata(verts,[],faces)
    for m in mats: mesh.materials.append(m)
    for f,i in zip(mesh.polygons,colors): f.material_index=i
    attr=mesh.color_attributes.new(name='Tint',type='FLOAT_COLOR',domain='POINT')
    for p,t in zip(attr.data,tints): p.color=t
    obj=bpy.data.objects.new('easter.plumes',mesh)
    c.objects.link(obj)
    obj.vertex_groups.new(name=str(s)).add(list(range(len(verts))),1,'REPLACE')
    obj.modifiers.new('Shoulder','ARMATURE').object=rig

rig.animation_data_create()
for clip,cycles,amp,fold,lift in [('idle',4,6,3,0),('move',5,9,6,-3),('fall',6,11,4,4),('sneak',4,3,36,-12),('fly',9,15,8,6)]:
    rig.animation_data.action=bpy.data.actions.new('easter.'+clip)
    for frame in range(0,65,2):
        a=tau*cycles*frame/64
        for s in (-1,1):
            p=rig.pose.bones[str(s)]
            p.rotation_quaternion=Quaternion((0,0,1),s*radians(fold+amp*sin(a))) @ Quaternion((0,1,0),-s*radians(lift+amp*.24*cos(a)))
            p.keyframe_insert('rotation_quaternion',frame=frame)
rig.animation_data.action=bpy.data.actions['easter.idle']
scene.frame_set(0)
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath)
