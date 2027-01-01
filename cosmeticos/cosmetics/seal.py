"""Seal Hat. blender -b cosmetics.blend --python seal.py, then export.py and pictures.py."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from math import sin, tau
from pixel import Cosmetic, grain, pick, rgb

seal = Cosmetic('Seal Hat', 'seal', 'Hat', 'head', 20, {'fur': ('F1EFEA', True), 'ink': ('1B1B1F', False), 'shine': ('FFFFFF', False)}, {
    'body': (None, (0, 0, 9)), 'head': ('body', (0, -2.4, 10.4)), 'hip': ('body', (0, 2, 10.6)), 'tail': ('hip', (0, 3.9, 9.9)), 'fluke': ('tail', (0, 5, 8.3)),
    'arm.L': ('body', (4, -.6, 9.6)), 'arm.R': ('body', (-4, -.6, 9.6))})

FUR = [rgb(c) for c in ('CBC9C5', 'DAD7D2', 'E6E3DD', 'F0EDE8', 'F9F7F4')]
BELLY = [rgb(c) for c in ('BFC8CD', 'CAD2D5', 'D5D9D9')]
INK, NOSE, BROW, WHITE = rgb('141417'), rgb('2A2A30'), rgb('8A8B88'), rgb('FFFFFF')
# the face from the top, its half from the side to the middle: o eye, b brow, w whisker
FACE = ['...b...',
        '.......',
        '..ooo..',
        '..ooo..',
        '..ooo..',
        '.......',
        'ww.....',
        '..w....',
        '.......']


def fur(side, i, j, wide, high, p):
    k = .6 + .75 * grain((p.x, p.y * .5, p.z), 1) + .25 * grain(p, 2.3, 3)  # strands run along the body
    if side == 'bottom' or j == 0 and side != 'top': return 'fur', pick(BELLY, k)
    if side != 'top' and j == 1 and high > 4 and (i * 7 + wide) % 3: return 'fur', pick(BELLY, k + .3)
    return 'fur', pick(FUR, k)


def face(side, i, j, wide, high, p):
    if side != 'front': return fur(side, i, j, wide, high, p)
    row, column = int((high - .5 - j) / high * 9), int((i + .5) / wide * 14)
    mark = FACE[row][min(column, 13 - column)]
    if mark in 'ow': return 'ink', INK
    if mark == 'b': return 'fur', BROW
    return 'fur', pick(BELLY if row > 7 else FUR, .58 + .4 * grain(p, .9))


def muzzle(side, i, j, wide, high, p):
    if side == 'front' and j < high - 2 and abs(i - (wide - 1) / 2) < .6: return 'ink', NOSE
    return 'fur', pick(FUR, .8 if side == 'top' else .5 + .3 * grain(p, 1))


def shine(side, i, j, wide, high, p): return 'shine', WHITE


def nose(side, i, j, wide, high, p): return 'ink', NOSE if side == 'top' else INK


for far in (False, True):
    b = seal.body('seal', far)
    b.box((0, -.45, 11), (8.3, 5.3, 5.3), fur, bone='body')
    b.box((0, -3.6, 10.75), (7.7, 3.2, 4.9), face, bone='head')
    b.box((0, -5.3, 9.7), (3.3, .8, 1.65), muzzle, bone='head')
    b.box((0, -5.55, 10.3), (1.65, .75, .85), nose, bone='head')
    b.box((0, 2.7, 10.6), (6.9, 3.9, 4.3), fur, (-16, 0, 0), bone='hip')
    b.box((0, 4.55, 9.2), (5, 2.7, 2.9), fur, (-40, 0, 0), bone='tail')
    for s, side in ((1, 'L'), (-1, 'R')):
        b.box((s * 2.2 + .3, -5.2, 11.65), (.5, .1, .5), shine, bone='head')  # on the same side of both eyes
        b.box((s * 1.35, 5.35, 7.2), (2.1, 2.9, .9), fur, (-62, 0, -s * 15), bone='fluke')
        b.box((s * 5, -.7, 7.8), (.95, 2.5, 4.9), fur, (0, -s * 21, 0), bone='arm.' + side)
    b.finish()


def swim(waves, nod, wag, wave, flap, droop=0, spread=0, tuck=0):
    """A slow wave from the head to the flukes; the flippers pat one after the other."""
    def pose(t):
        a = tau * waves * t
        return {'body': (.25 * nod * sin(a), 0, 0), 'head': (tuck + nod * sin(a), .5 * nod * sin(a + 1.2), 0),
                'hip': (-droop * .3 + wave * .4 * sin(a - .9), 0, wag * .35 * sin(a - .6)),
                'tail': (-droop + wave * .8 * sin(a - 1.6), 0, wag * .7 * sin(a - 1.2)),
                'fluke': (-droop + wave * 1.3 * sin(a - 2.3), 0, wag * sin(a - 1.8)),
                'arm.L': (0, -spread - flap * (1 + sin(a - .5)), 0), 'arm.R': (0, spread + flap * (1 + sin(a - 1.5)), 0)}
    return pose


seal.clip('idle', swim(1, 1.8, 7, 4, 4))
seal.clip('move', swim(2, 2.6, 10, 6, 6, droop=-4, spread=4))
seal.clip('fall', swim(2, 2, 6, 7, 9, droop=-16, spread=26))
seal.clip('sneak', swim(1, 1.2, 4, 3, 2, droop=8, tuck=5))
seal.save()
