"""The seat of the Mini-Me; the game puts your own skin on it (MiniMe.java). blender -b cosmetics.blend --python mini_me.py, then export.py and pictures.py."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pixel import Cosmetic, grain, pick, rgb

seat = Cosmetic('Mini-Me', 'mini', 'Shoulder', 'item', 22, {'oak': ('7E5D3B', False), 'walnut': ('553628', False)})
OAK = [rgb(c) for c in ('664A2F', '745435', '80603D', '8C6A44')]
WALNUT = [rgb(c) for c in ('46291F', '523226', '5E3B2C')]


def plank(name, colors):
    def paint(side, i, j, wide, high, p):
        k = .62 + .55 * grain((p.x * .35, p.y * 1.6, p.z), 1.3) + (.15 if side == 'top' else -.12)  # the grain runs along the board
        if side != 'top' and j == 0: k -= .2
        return name, pick(colors, k)
    return paint


for far in (False, True):
    b = seat.body('seat', far)
    b.box((0, 0, 1.05), (4.7, 4, .9), plank('oak', OAK), pixel=.85)
    b.box((0, 0, .3), (3.8, 3.2, .7), plank('walnut', WALNUT), pixel=.85)
    b.finish()
seat.save()
