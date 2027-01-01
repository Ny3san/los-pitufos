"""Writes src/main/resources/assets/pitufosclient/<name>.json from <name>.blend:

    blender -b cosmeticos/cosmetics/cosmetics.blend --python cosmeticos/cosmetics/export.py
    blender -b cosmeticos/knives/knives.blend --python cosmeticos/cosmetics/export.py

A knife lies along x with its edge down; 0, 0 is where the blade meets the handle. The parts of a butterfly are models of their own.

In the .blend one unit is a pixel of the player model, the origin is the joint of the part it sits on, z points up, the
face looks to -y and +x is the player's left. A collection is one cosmetic: "slot", "part" and "order" are its custom
properties, its materials are named <id>.<number>_<name> and carry
"color", "rough", "metal", "glow" and, if the player can recolour them, "main". The "Tint" of a vertex multiplies the color. <id>.rig has the actions <id>.idle,
.move, .fall, .sneak and, for wings, .fly: loops of 64 frames, one per game tick. dev.pitufos.client.modules.visual.CosmeticModel reads the file.
"""
import base64, json, math, os, random, struct
import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'pitufosclient', os.path.splitext(os.path.basename(bpy.data.filepath))[0] + '.json')
CLIPS, LOOP, SAMPLES = ('idle', 'move', 'fall', 'sneak', 'fly'), 64, 32
RAYS, REACH, DARKEST = 40, 5.0, 0.5
LOD = 0.3  # the share of faces Blender's Decimate keeps in "lod", which players further away wear
FAR = 0.08  # and in the "lod" of that one, for those who are even further away
# the player around a part: {from, to} of each box
PLAYER = {
    'head': [((-4, -4, 0), (4, 4, 8)), ((-4, -2, -12), (4, 2, 0))],
    'body': [((-4, -2, -12), (4, 2, 0)), ((-4, -4, 0), (4, 4, 8)), ((4, -2, -12), (8, 2, 0)), ((-8, -2, -12), (-4, 2, 0))],
    'item': []}
random.seed(1)


def hemisphere():
    """Directions around +z, more of them near it, evenly spread."""
    out = []
    for i in range(RAYS):
        r, a = math.sqrt((i + 0.5) / RAYS), i * 2.399963
        out.append(Vector((r * math.cos(a), r * math.sin(a), math.sqrt(1 - r * r))))
    return out


def game(v): return v[0], -v[2], v[1]  # y down and the face to -z, as the game has it


def model(collection):
    meshes = [o for o in collection.objects if o.type == 'MESH']
    rig = next((o for o in collection.objects if o.type == 'ARMATURE'), None)
    ident = meshes[0].name.split('.')[0]
    if rig: rig.data.pose_position = 'REST'
    depsgraph = bpy.context.evaluated_depsgraph_get()
    depsgraph.update()
    bones = list(rig.data.bones) if rig else []
    number = {b.name: i for i, b in enumerate(bones)}
    corners, faces, materials = [], [], {}
    solid_v, solid_f, closed = [], [], True
    for o in meshes:
        me = o.evaluated_get(depsgraph).to_mesh()
        tint = me.color_attributes['Tint']
        painted = tint.domain == 'CORNER'  # a color per face, as pixel.py makes them
        start = len(solid_v)
        solid_v += [v.co.copy() for v in me.vertices]
        for m in me.materials: materials[int(m.name.split('.')[1].split('_')[0])] = m
        names = [g.name for g in o.vertex_groups]
        for p in me.polygons:
            solid_f.append([start + v for v in p.vertices])
            mat = int(me.materials[p.material_index].name.split('.')[1].split('_')[0])
            face = []
            for li in p.loop_indices:
                v = me.loops[li].vertex_index
                w = sorted(((g.weight, number[names[g.group]]) for g in me.vertices[v].groups if names[g.group] in number), reverse=True)[:2] or [(1, 0)]
                if len(w) == 1: w.append((0, w[0][1]))
                share = round(255 * w[0][0] / (w[0][0] + w[1][0]))
                n = me.corner_normals[li].vector
                key = (*(round(c * 256) for c in me.vertices[v].co), *(round(c * 127) for c in n), *(min(255, round(c * 127.5)) for c in tint.data[li if painted else v].color[:3]), mat, w[0][1], w[1][1], share)
                face.append(key)
            faces.append(face)
        half = {(p.vertices[i - 1], v) for p in me.polygons for i, v in enumerate(p.vertices)}
        closed &= all((b, a) in half for a, b in half)
        o.evaluated_get(depsgraph).to_mesh_clear()
    # how much of the sky each corner sees, with the player in the way
    for low, high in PLAYER[collection['part']]:
        o = len(solid_v)
        solid_v += [Vector([(low, high)[k >> i & 1][i] for i in range(3)]) for k in range(8)]
        solid_f += [[o + i for i in f] for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3))]
    tree = BVHTree.FromPolygons(solid_v, solid_f)
    sky = hemisphere()
    light, buried = {}, set()
    for key in {k[:6] for f in faces for k in f}:
        n = Vector(key[3:6]).normalized()
        turn = Vector((0, 0, 1)).rotation_difference(n)
        at = Vector(key[:3]) / 256 + n * 0.04
        dark, free = 0.0, False
        for d in sky:
            hit = tree.ray_cast(at, turn @ d)[3]
            if hit is None: free = True
            elif hit < REACH: dark += 1 - hit / REACH
            else: free = True
        light[key] = 1 - (1 - DARKEST) * min(1, dark / RAYS * 1.25)
        if not free: buried.add(key)
    before = len(faces)
    if not rig: faces = [f for f in faces if any(k[:6] not in buried for k in f)]
    index, verts, quads = {}, [], []
    def corner(k):
        share = 1 if materials[k[9]]['glow'] >= .5 else light[k[:6]]  # no shadow falls on a light
        k = (*k[:6], *(round(c * share) for c in k[6:9]), *k[9:])
        if k not in index:
            index[k] = len(verts)
            verts.append(k)
        return index[k]
    for f in faces:
        c = [corner(k) for k in f]
        for i in range(1, len(c) - 1, 2): quads.append((c[0], c[i], c[i + 1], c[min(i + 2, len(c) - 1)]))
    quads = pairs(quads)
    data = bytearray(struct.pack('<ii', len(verts), len(quads)))
    for k in verts:
        data += struct.pack('<3h3b3B4B', *game(k), *game(k[3:6]), *k[6:9], *k[9:13])
    for q in quads: data += struct.pack('<4H', *q)
    out = {'name': collection.name, 'slot': collection['slot'], 'part': collection['part'],
           'materials': [[materials[i]['color'], materials[i]['rough'], materials[i]['metal'], materials[i]['glow'], *([1] if 'main' in materials[i] else [])] for i in range(max(materials) + 1)],
           'mesh': base64.b64encode(data).decode()}
    if closed or 'closed' in collection: out['closed'] = 1  # what is missing now lies inside another body
    if rig:
        out['bones'] = [[number[b.parent.name] if b.parent else -1, *(round(c, 3) for c in game(b.head_local))] for b in bones]
        out['clips'] = base64.b64encode(clips(rig, ident)).decode()
        rig.data.pose_position = 'POSE'
    print(f'{collection.name}: {len(verts)} corners, {len(quads)} quads ({before - len(faces)} hidden faces left out), {len(bones)} bones')
    return out


def pairs(quads):
    """Two triangles side by side as one quad, half the corners for the game to draw: it cuts a quad from its first corner to its third."""
    out, open_ = [], {}
    for q in quads:
        if q[2] != q[3]:
            out.append(q)
            continue
        for i in range(3):
            a, b, c = q[i], q[(i + 1) % 3], q[(i + 2) % 3]
            other = open_.pop((b, a), None)  # the neighbour runs along this edge the other way
            if not other: continue
            n, d = other
            for edge in [e for e, (m, _) in open_.items() if m == n]: del open_[edge]
            out[n] = (a, d, b, c)
            break
        else:
            for i in range(3): open_[q[i], q[(i + 1) % 3]] = (len(out), q[(i + 2) % 3])
            out.append(q)
    return out


def fewer(c, share):
    meshes = [o for o in c.objects if o.type == 'MESH']
    for o in meshes: o.modifiers.new('lod', 'DECIMATE').ratio = share
    out = {k: v for k, v in model(c).items() if k in ('mesh', 'closed')}
    for o in meshes: o.modifiers.remove(o.modifiers['lod'])
    return out


def clips(rig, ident):
    """Per clip, bone and sample: the turn around the axes of the model as a quaternion {x, y, z, w} and the move, both from the rest pose."""
    data = bytearray()
    rig.data.pose_position = 'POSE'
    for clip in CLIPS:
        action = bpy.data.actions.get(f'{ident}.{clip}')
        if clip == 'fly' and not action: continue
        rig.animation_data.action = action
        rig.animation_data.action_slot = action.slots[0]
        for p in rig.pose.bones: p.rotation_quaternion, p.location = (1, 0, 0, 0), (0, 0, 0)  # a bone without keys rests
        poses = []
        for i in range(SAMPLES):
            bpy.context.scene.frame_set(LOOP * i // SAMPLES)
            poses.append([(p.rotation_quaternion.normalized(), p.location.copy()) for p in rig.pose.bones])
        for b, bone in enumerate(rig.data.bones):
            rest = bone.matrix_local.to_quaternion()
            last = None
            for pose in poses:
                q, move = pose[rig.pose.bones.find(bone.name)]
                q = rest @ q @ rest.inverted()
                if q.w < 0: q.negate()
                if last and last.dot(q) < 0: q.negate()
                last = q
                data += struct.pack('<7h', *(round(c * 32767) for c in (*game((q.x, q.y, q.z)), q.w)), *(round(c * 256) for c in game(rest @ move)))
    return data


def cosmetics():
    found = [c for c in bpy.data.collections if 'order' in c]  # the twins of pixel.py have none
    return sorted(found, key=lambda c: c['order'])


if __name__ == '__main__':
    for c in bpy.data.collections: c.hide_viewport = False  # Blender does not animate what is hidden
    everything = []
    for c in cosmetics():
        out = model(c)
        share = c.get('lod', LOD)  # a custom property "lod" of 1 keeps thin shapes, like the Halo, whole
        twin = bpy.data.collections.get(c.name + ' lod')
        if twin: out['lod'] = {k: v for k, v in model(twin).items() if k in ('mesh', 'closed')}
        elif c['part'] != 'item' and share < 1: out['lod'] = fewer(c, share)  # a knife is only ever in your own hand
        # Decimate would smear the face of a pixel twin, and those have few corners already; only the wings are still worth it
        if 'lod' in out and (not twin or c['slot'] == 'Back'): out['lod']['lod'] = fewer(c, FAR)
        everything.append(out)
    with open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('[\n' + ',\n'.join(' ' + json.dumps(m, separators=(',', ':')) for m in everything) + '\n]\n')
    print(f'{len(everything)} models, {os.path.getsize(OUT) // 1024} KB')
