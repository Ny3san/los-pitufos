"""The pixel-painted bodies of santa.py, seal.py, easter.py and mini_me.py: one size of pixel, matt colors, and a coarser twin for players
further away in the collection "<name> lod". Every pixel is a face, its color the "Tint" of its corners."""
import bpy
from math import radians
from mathutils import Euler, Quaternion, Vector, noise

PIXEL = .55
FAR = 2.1  # how much bigger the pixels of the twin are


def rgb(color): return [c for c in bytes.fromhex(color)]


def grain(p, scale=.6, seed=0):
    """-1 to 1, in soft patches of a few pixels."""
    return noise.noise(Vector(p) * scale + Vector((seed * 7.3, seed * 3.1, seed * 5.7)))


def pick(colors, k):
    """The color of a ramp at 0 to 1. Few steps, or it is noise and not paint."""
    return colors[max(0, min(len(colors) - 1, int(k * len(colors))))]


class Cosmetic:
    def __init__(self, name, ident, slot, part, order, materials, bones=()):
        """materials: {name: (color, main)}, bones: {name: (parent, joint)}"""
        self.ident = ident
        for c in [bpy.data.collections.get(name), bpy.data.collections.get(name + ' lod')]:
            if c:
                for data in {o.data for o in c.objects}:  # takes its objects along
                    (bpy.data.meshes if isinstance(data, bpy.types.Mesh) else bpy.data.armatures).remove(data)
                bpy.data.collections.remove(c)
        for a in [a for a in bpy.data.actions if a.name.startswith(ident + '.')]: bpy.data.actions.remove(a)
        for m in [m for m in bpy.data.materials if m.name.startswith(ident + '.')]: bpy.data.materials.remove(m)
        self.near, self.far = bpy.data.collections.new(name), bpy.data.collections.new(name + ' lod')
        for c in (self.near, self.far):
            bpy.context.scene.collection.children.link(c)
            # holes: only where another body covers them
            c['slot'], c['part'], c['closed'] = slot, part, 1
        self.near['order'] = order
        self.materials = {}
        for i, (key, (color, main)) in enumerate(materials.items()): self.materials[key] = self.material(i, key, color, main)
        self.names = list(materials)
        self.bases = [rgb(color) for color, _ in materials.values()]
        self.rig = self.armature(bones) if bones else None

    def material(self, i, key, color, main):
        m = bpy.data.materials.new(f'{self.ident}.{i}_{key}')
        m['color'], m['rough'], m['metal'], m['glow'] = color, .92, 0., 0.
        if main: m['main'] = 1
        m.diffuse_color = [pow(c / 255, 2.2) for c in rgb(color)] + [1]
        m.use_nodes = True
        nodes, links = m.node_tree.nodes, m.node_tree.links
        bsdf = nodes['Principled BSDF']
        bsdf.inputs['Roughness'].default_value = .92
        # the game multiplies the color by the tint before the light, in sRGB
        tint, gamma, mix = nodes.new('ShaderNodeAttribute'), nodes.new('ShaderNodeGamma'), nodes.new('ShaderNodeVectorMath')
        tint.attribute_name, gamma.inputs['Gamma'].default_value, mix.operation = 'Tint', 2.2, 'MULTIPLY'
        mix.inputs[1].default_value = m.diffuse_color[:3]
        links.new(tint.outputs['Color'], gamma.inputs['Color'])
        links.new(gamma.outputs['Color'], mix.inputs[0])
        links.new(mix.outputs[0], bsdf.inputs['Base Color'])
        return m

    def armature(self, bones):
        arm = bpy.data.armatures.new(self.ident)
        rig = bpy.data.objects.new(self.ident + '.rig', arm)
        self.near.objects.link(rig)
        self.far.objects.link(rig)
        bpy.context.view_layer.objects.active = rig
        bpy.ops.object.mode_set(mode='EDIT')
        for name, (parent, joint) in bones.items():
            b = arm.edit_bones.new(name)
            b.head, b.tail = joint, Vector(joint) + Vector((0, 1, 0))  # so that its axes are those of the model
            if parent: b.parent = arm.edit_bones[parent]
        bpy.ops.object.mode_set(mode='OBJECT')
        rig.animation_data_create()
        return rig

    def clip(self, name, pose):
        """pose(turn): {bone: (x, y, z in degrees[, move])} for turn 0 to 1; its waves have to fit into the loop a whole number of times."""
        action = self.rig.animation_data.action = bpy.data.actions.new(f'{self.ident}.{name}')
        action.use_fake_user = True  # only one of them is in use when the file is saved
        for frame in range(0, 65, 2):
            for bone, (x, y, z, *move) in pose(frame / 64).items():
                p = self.rig.pose.bones[bone]
                p.rotation_quaternion = Quaternion((0, 0, 1), radians(z)) @ Quaternion((0, 1, 0), radians(y)) @ Quaternion((1, 0, 0), radians(x))
                p.location = move[0] if move else (0, 0, 0)
                p.keyframe_insert('rotation_quaternion', frame=frame)
                p.keyframe_insert('location', frame=frame)

    def body(self, name, far=False): return Body(self, name, far)

    def save(self):
        if self.rig: self.rig.animation_data.action = bpy.data.actions[self.ident + '.idle']
        bpy.context.scene.frame_set(0)
        bpy.context.preferences.filepaths.save_version = 0
        bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath)


class Box:
    def __init__(self, center, size, tilt, top): self.center, self.size, self.turn, self.top = Vector(center), size, Euler([radians(a) for a in tilt]).to_matrix(), top

    def at(self, x, y, z):
        """-1 to 1 along each side"""
        k = 1 + (self.top - 1) * (z + 1) / 2
        return self.center + self.turn @ Vector((x * k * self.size[0] / 2, y * k * self.size[1] / 2, z * self.size[2] / 2))

    def holds(self, p, rim=.12):
        x, y, z = self.turn.transposed() @ (p - self.center)
        if abs(z) > self.size[2] / 2 - rim: return False
        k = 1 + (self.top - 1) * (z / self.size[2] + .5)
        return abs(x) < k * self.size[0] / 2 - rim and abs(y) < k * self.size[1] / 2 - rim


class Body:
    """Collects faces and becomes one mesh."""

    def __init__(self, owner, name, far):
        self.owner, self.name, self.far = owner, name, far
        self.pixel = PIXEL * (FAR if far else 1)
        self.places, self.verts, self.weights, self.faces, self.looks, self.boxes = {}, [], [], [], [], []

    def quad(self, points, out, look, bone=None):
        """look: (material, color); bone: a name, or a function of the place that gives {name: share}"""
        points = [Vector(p) for p in points]
        normal = (points[2] - points[0]).cross(points[3] - points[1])
        if normal.dot(Vector(out)) < 0: points.reverse()
        face = []
        for p in points:
            share = bone(p) if callable(bone) else {bone: 1} if bone else {}
            key = (*(round(c, 4) for c in p), *share)
            if key not in self.places:
                self.places[key] = len(self.verts)
                self.verts.append(p)
                self.weights.append(share)
            face.append(self.places[key])
        self.faces.append(face)
        self.looks.append(look)

    def box(self, center, size, paint, tilt=(0, 0, 0), top=1, bone=None, pixel=1):
        """paint(side, i, j, across, high, place) gives the look of a pixel; top: the share of the width that is left up there."""
        self.boxes.append((Box(center, size, tilt, top), paint, bone, self.pixel * pixel))

    def build_boxes(self):
        sides = {'left': (0, 1, 1, 2), 'right': (0, -1, 1, 2), 'back': (1, 1, 0, 2), 'front': (1, -1, 0, 2), 'top': (2, 1, 0, 1), 'bottom': (2, -1, 0, 1)}
        for box, paint, bone, pixel in self.boxes:
            count = [max(1, round(s / pixel)) for s in box.size]
            others = [b for b, *_ in self.boxes if b is not box]
            for side, (axis, sign, a, b) in sides.items():
                for i in range(count[a]):
                    for j in range(count[b]):
                        def at(di, dj):
                            p = [0, 0, 0]
                            p[axis], p[a], p[b] = sign, (i + di) / count[a] * 2 - 1, (j + dj) / count[b] * 2 - 1
                            return box.at(*p)
                        corners = [at(0, 0), at(1, 0), at(1, 1), at(0, 1)]
                        if any(all(o.holds(p) for p in corners) for o in others): continue
                        out = [0, 0, 0]
                        out[axis] = sign
                        self.quad(corners, box.turn @ Vector(out), paint(side, i, j, count[a], count[b], sum(corners, Vector()) / 4), bone)

    def sheet(self, cells, place, heights, out, bone=None):
        """Pixels that stand out of a plane on both sides. cells: {(i, j): (level, look)}; place(i, j, depth) takes corners of the grid to the model; out: the way depth grows."""
        out = Vector(out)
        for (i, j), (level, look) in cells.items():
            h = heights[level]
            corners = [(i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)]
            for s in (-1, 1): self.quad([place(*c, s * h) for c in corners], out * s, look, bone)
            middle = place(i + .5, j + .5, 0)
            dim = (look[0], [c * .94 for c in look[1]])
            for n, (di, dj) in enumerate(((0, -1), (1, 0), (0, 1), (-1, 0))):
                beside = cells.get((i + di, j + dj))
                low = heights[beside[0]] if beside else None
                if low is not None and low >= h: continue
                a, b = corners[n], corners[(n + 1) % 4]
                for d, e in [(-h, h)] if low is None else [(-h, -low), (low, h)]:
                    points = [place(*a, d), place(*b, d), place(*b, e), place(*a, e)]
                    self.quad(points, (place(*a, 0) + place(*b, 0)) / 2 - middle, dim, bone)

    def tube(self, path, place, wide, deep, paint, bone=None):
        """A square stem along points of a plane; wide(t) is its width there, paint(side, k, t) its look."""
        rings, n = [], len(path)
        for k, p in enumerate(path):
            along = (path[min(n - 1, k + 1)] - path[max(0, k - 1)]).normalized()
            side = Vector((-along.y, along.x)) * wide(k / (n - 1)) / 2
            d = deep * (.55 + .45 * wide(k / (n - 1)) / wide(0)) / 2
            rings.append([place(*(p + side), d), place(*(p + side), -d), place(*(p - side), -d), place(*(p - side), d)])
        for k in range(n - 1):
            a, b = rings[k], rings[k + 1]
            middle = sum(a + b, Vector()) / 8
            for s in range(4):
                points = [a[s], a[(s + 1) % 4], b[(s + 1) % 4], b[s]]
                self.quad(points, sum(points, Vector()) / 4 - middle, paint(s, k, k / (n - 1)), bone)
        for ring, other in ((rings[0], rings[1]), (rings[-1], rings[-2])): self.quad(ring, sum(ring, Vector()) / 4 - sum(other, Vector()) / 4, paint(1, 0 if ring is rings[0] else n - 1, 0), bone)

    def finish(self):
        self.build_boxes()
        owner = self.owner
        mesh = bpy.data.meshes.new(f'{owner.ident}.{self.name}')
        mesh.from_pydata(self.verts, [], self.faces)
        for m in owner.materials.values(): mesh.materials.append(m)
        tint = mesh.color_attributes.new(name='Tint', type='FLOAT_COLOR', domain='CORNER')
        for face, (material, color) in zip(mesh.polygons, self.looks):
            face.material_index = owner.names.index(material)
            shade = [min(2, c / max(1, b)) for c, b in zip(color, owner.bases[face.material_index])]
            for corner in face.loop_indices: tint.data[corner].color = (*shade, 1)
        obj = bpy.data.objects.new(mesh.name, mesh)
        (owner.far if self.far else owner.near).objects.link(obj)
        if owner.rig:
            for name in owner.rig.data.bones.keys(): obj.vertex_groups.new(name=name)
            for v, share in enumerate(self.weights):
                for name, w in share.items():
                    if w > 0: obj.vertex_groups[name].add([v], w, 'REPLACE')
            obj.modifiers.new('Rig', 'ARMATURE').object = owner.rig
        spans = [max(v[i] for v in self.verts) - min(v[i] for v in self.verts) for i in range(3)]
        print(f'PIXEL {mesh.name}{" lod" if self.far else ""}: {len(self.faces)} faces, {" x ".join(f"{s:.1f}" for s in spans)} px')
