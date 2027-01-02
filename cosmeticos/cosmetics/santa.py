"""Santa Hat. blender -b cosmetics.blend --python santa.py, then export.py and pictures.py."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from math import sin, tau
from pixel import Cosmetic, grain, pick, rgb

hat = Cosmetic('Santa Hat', 'santa', 'Hat', 'head', 18, {'wool': ('C8221D', True), 'fur': ('F4F6F4', False)}, {
    'hat': (None, (0, 0, 8)), 'fold': ('hat', (-.6, 0, 11.2)), 'tail': ('fold', (-2.6, 0, 13.1)), 'pom': ('tail', (-5.6, 0, 12.1))})

WOOL = [rgb(c) for c in ('A4161D', 'B51B1D', 'C5211D', 'D02A1F', 'DB3622')]
FUR = [rgb(c) for c in ('DCE4E7', 'E9EFF0', 'F4F8F7', 'FDFEFC')]


def wool(side, i, j, wide, high, p):
    k = .58 + .42 * grain(p, .55) + .2 * grain(p, 1.7, 1)
    if i in (0, wide - 1) or j in (0, high - 1): k -= .34  # a seam around each piece
    return 'wool', pick(WOOL, k)


def fur(side, i, j, wide, high, p):
    k = .8 + .4 * grain(p, .8, 2)
    if i in (0, wide - 1) or j in (0, high - 1): k -= .42
    return 'fur', pick(FUR, k)


for far in (False, True):
    b = hat.body('hat', far)
    b.box((0, 0, 7.05), (10.2, 10.2, 2.8), fur, bone='hat')
    b.box((0, 0, 8.95), (9.2, 9.2, 1.5), wool, bone='hat')
    # it falls to the player's right, -x
    b.box((-.1, 0, 10.55), (8.1, 8.1, 3), wool, (0, -6, 0), .84, 'hat')
    b.box((-.95, 0, 12.2), (5.4, 5.7, 3.3), wool, (0, -27, 0), .8, 'fold')
    b.box((-3.1, 0, 13.05), (4.3, 3.9, 2.7), wool, (0, -17, 0), .9, 'tail')
    b.box((-5.3, 0, 12), (2.3, 2.5, 2.6), wool, (0, 24, 0), 1, 'tail')
    b.box((-5.85, 0, 10.35), (2.8, 2.8, 2.8), fur, (0, 9, 0), 1, 'pom')
    b.finish()


def sway(waves, fold, tail, pom, lean=0, lift=0):
    """The tail follows the fold, the pompom the tail."""
    def pose(t):
        a = tau * waves * t
        return {'hat': (0, 0, 0), 'fold': (fold * sin(a), lean * .4 + fold * .5 * sin(a), 0), 'tail': (tail * sin(a - .7), lift + tail * .5 * sin(a - .7), 0),
                'pom': (pom * sin(a - 1.4), lift * .5 + pom * .6 * sin(a - 1.4), 0)}
    return pose


hat.clip('idle', sway(1, 1, 2.5, 5))
hat.clip('move', sway(3, 1.5, 4, 8, lift=3))
hat.clip('fall', sway(2, 1.5, 4, 7, lift=16))
hat.clip('sneak', sway(1, .8, 2, 4, lean=-6, lift=-7))
hat.save()
