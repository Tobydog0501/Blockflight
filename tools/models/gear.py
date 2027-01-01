"""What the pilot carries. In centimetres; every model says which cube it fits into (`fit`), which becomes one block for the item's display settings."""
import math

from . import drones, mats as M, parts as P
from .shapes import Shape, aim, bar, box, cube, cut, drum, join, octagon, plate, quad, sheet as surface


class Gear:
    """view: where the picture in the slot is taken from; up: what's up in it; slot: the item's name if it isn't the model's."""

    def __init__(self, density, view=(-0.7, 0.7, 0.9), up=(0.0, 1.0, 0.0), slot=None):
        self.m = P.Paints(density)
        self.groups, self.pivots = {}, {}
        self.view, self.up, self.slot = view, up, slot
        self.size = None

    def put(self, name, *shapes): self.groups.setdefault(name, Shape()).add(*shapes)


def lipo(frame):
    """A LiPo with its leads: the main one with its yellow plug, the balance lead with the white one."""
    g = Gear(drones.DENSITY[frame], (0.8, 0.75, 0.75), slot="lipo_battery" + ("" if frame == "5in" else "_" + frame))
    m, (n, mah) = g.m, drones.LIPOS[frame]
    w, h, l = {"3in": (2.4, 2.0, 4.9), "5in": (3.7, 3.14, 7.4), "7in": (5.0, 4.2, 10.4), "10in": (7.2, 5.8, 15.4)}[frame]
    k = {"3in": 0.72, "5in": 1.0, "7in": 1.12, "10in": 1.35}[frame]
    g.put("item", P.lipo(m, frame, w, h, l, n, mah))
    z, x = l / 2, 0.37 * k
    for s, c in ((-1, M.RED), (1, M.BLACK)):
        a, b = -w * 0.22, 0.35 * k
        g.put("item", P.lead(m, [(a + s * x, h * 0.28, z - 0.05), (a + s * x, h * 0.30, z + 1.3 * k), (a + s * x + 0.3 * k, h * 0.05, z + 2.5 * k), (a + s * x + 0.4 * k, -h * 0.30, z + 3.2 * k)], 0.34 * k, c))
    g.put("item", P.xt(m).scale(k).turn("y", 180).turn("x", 42).move(-w * 0.22 + 0.4 * k, -h * 0.30 - 0.5 * k, z + 3.7 * k))
    y = -h * 0.12
    g.put("item", bar([(w * 0.28, y, z - 0.05), (w * 0.30, y, z + 0.9 * k), (w * 0.34, y - 0.5 * k, z + 1.7 * k), (w * 0.34, y - 0.6 * k, z + 2.2 * k)], 0.8 * k, 0.14 * k, m("ribbon"), ends=False),
          box(-0.55 * k, -0.2 * k, 0, 0.55 * k, 0.2 * k, 0.65 * k, m("plastic", M.WHITE), back=m("plug")).move(w * 0.34, y - 0.6 * k, z + 2.1 * k))
    return g


def radio():
    """The layout of a compact two-stick radio (a RadioMaster Pocket's, without its logo). Its face looks up (+y), its top edge is at the front (-z)."""
    g = Gear(6.0, (-0.15, 1.0, 0.35), up=(0.0, 0.0, -1.0))
    m = g.m
    shell, dark, rub, steel = m("plastic", M.DARK), m("plastic", M.BLACK), m("rubber", M.BLACK), m("metal", M.LIGHT)
    put = lambda *s: g.put("item", *s)
    # The case, in three layers so that its edges step in, with grips at the lower corners.
    put(plate(cut(15.6, 9.4, 1.7), -0.8, 0.8, shell))
    wells = [octagon(2.05, s * 4.55, -1.0) for s in (-1, 1)]
    put(plate(cut(15.0, 8.8, 1.6), 0.8, 1.35, shell, holes=wells, bottom=False))
    put(plate(cut(14.6, 8.4, 1.6), -1.4, -0.8, shell, top=False))
    for s in (-1, 1):
        put(plate(cut(3.5, 5.8, 0.9, s * 6.05, 2.9), -2.1, 1.0, shell), plate(cut(3.1, 5.2, 0.8, s * 6.05, 2.9), -2.5, -2.1, rub, top=False))
        put(cube(0.3, 2.3, 3.6, m("ribs", M.BLACK)).move(s * 7.8, -0.6, 2.9))
    # Sticks in their wells.
    for s in (-1, 1):
        x, z = s * 4.55, -1.0
        ring = plate(octagon(2.35, x, z), 1.35, 1.5, m("metal", M.GREY), holes=[octagon(2.05, x, z)], bottom=False)
        put(ring, surface(octagon(2.05, x, z), 0.82, m("gimbal")))
        put(drum([(0.82, 1.0, 1.05), (1.0, 1.15, 0.7)], dark, bottom=False).move(x, 0, z))
        stick = drum([(1.1, 2.5, 0.18, m("metal", M.GREY)), (2.5, 3.5, 0.42, m("ribs", M.STEEL)), (3.5, 3.62, 0.30)], steel, bottom=False)
        put(stick.move(x, 0, z))
        # Trims: beside and below each stick.
        put(cube(1.7, 0.16, 0.36, dark, bottom=None).move(x, 1.43, z + 2.95), cube(0.36, 0.16, 1.7, dark, bottom=None).move(x - s * 2.85, 1.43, z))
    # Screen, buttons and roller below, the power button above.
    put(plate(cut(5.6, 3.3, 0.35, 0, 2.45), 1.35, 1.55, dark, bottom=False))
    g.put("glow", quad((-2.45, 1.56, 1.2), (-2.45, 1.56, 3.65), (2.45, 1.56, 3.65), (2.45, 1.56, 1.2), m("lcd", glow=True, fine=2.0)))
    for i in range(3): put(cube(0.75, 0.16, 0.5, m("rubber", M.GREY), bottom=None).move(-3.45, 1.43, 1.55 + 0.85 * i))
    put(box(3.15, 1.35, 1.5, 3.65, 1.75, 2.9, m("ribs", M.GREY), bottom=None), cube(0.75, 0.16, 0.5, m("rubber", M.GREY), bottom=None).move(3.45, 1.43, 3.4))
    put(drum([(1.35, 1.52, 0.72, m("metal", M.GREY)), (1.52, 1.64, 0.48)], dark, bottom=False).move(0, 0, -1.6))
    g.put("glow", plate(octagon(0.58, 0, -1.6), 1.525, 1.53, m("glow", M.LED_BLUE, glow=True), holes=[octagon(0.48, 0, -1.6)], bottom=False))
    put(quad((-1.6, 1.36, -3.7), (-1.6, 1.36, -2.7), (1.6, 1.36, -2.7), (1.6, 1.36, -3.7), m("label", M.DARK, text="2.4G")))
    # Shoulders: two switches on each side, a wheel on the left, a button on the right.
    for x, tilt in ((-6.3, 35), (-4.6, 80), (4.6, 35), (6.3, 80)):
        lever = join(drum([(0, 0.35, 0.36, m("metal", M.GREY)), (0.35, 1.15, 0.13)], steel, bottom=False), drum([(1.1, 1.6, 0.21)], steel))
        put(aim(lever, (x, 0.35, -4.65), (0, math.cos(math.radians(tilt)), -math.sin(math.radians(tilt)))))
    put(drum([(-0.3, 0.3, 0.75, m("ribs", M.GREY))], m("plastic", M.GREY)).turn("z", 90).move(-2.7, 0.35, -4.45), cube(1.1, 0.7, 0.4, m("plastic", M.GREY), back=None).move(2.8, 0.2, -4.85))
    # The antenna, folded up from its hinge.
    put(box(-1.3, -0.7, -5.25, 1.3, 0.5, -4.6, dark, back=None), drum([(-0.95, 0.95, 0.42)], m("metal", M.GREY)).turn("z", 90).move(0, -0.1, -5.35))
    put(plate(cut(2.1, 5.2, 0.45, 0, -2.9), -0.42, 0.42, dark, m("plastic", M.BLACK)).turn("x", 38).move(0, -0.1, -5.35))
    # The back: a cover over the module bay, a battery door, screws.
    put(plate(cut(5.4, 4.2, 0.5, 0, -0.6), -1.9, -1.4, dark, top=False), box(-3.2, -1.55, 2.1, 3.2, -1.4, 3.7, shell, top=None))
    for x, z in ((-5.6, -3.2), (5.6, -3.2), (-3.9, 3.4), (3.9, 3.4)): put(P.bolt(m, x, -1.4, z, 0.45, up=False))
    return g


def across(outline, z0, z1, mat, edge=None, holes=()):
    """A plate standing upright, its outline (x, y) as seen from behind, from z0 to z1."""
    flip = lambda l: [(x, -y) for x, y in l]
    return plate(flip(outline), z0, z1, mat, edge, [flip(h) for h in holes]).turn("x", 90)


def goggles():
    """
    Analog box goggles: a receiver with a flat and a round antenna, foam towards the face. "item" lies with its strap in a loop; "worn" is made for a head:
    16 cm wide, its middle at the origin, and 20 cm fill the block that a head's item is drawn in.
    """
    g = Gear(4.0, (-0.55, 0.35, -1.0))
    m = g.m
    shell, dark, rub, strap = m("plastic", M.DARK), m("plastic", M.BLACK), m("rubber", M.BLACK), m("fabric", M.DARK)

    def front(put, y):
        """Everything in front of the face, which is at z = -8."""
        z = -8.0
        nose = [(-7.4, 3.5), (7.4, 3.5), (7.4, -2.6), (6.4, -3.6), (2.4, -3.6), (1.2, -1.4), (-1.2, -1.4), (-2.4, -3.6), (-6.4, -3.6), (-7.4, -2.6)]
        up = lambda s: s.move(y=y)
        put(up(across(nose, z - 1.3, z - 0.02, m("foam", M.BLACK))))
        put(up(across(cut(16.6, 8.4, 1.5), z - 5.2, z - 1.3, shell)), up(across(cut(15.0, 6.9, 1.3), z - 5.9, z - 5.2, dark)))
        # The front: a grille between two receiver bays, a coloured line, a lamp.
        put(up(box(-1.7, -2.3, z - 6.15, 1.7, 2.3, z - 5.9, m("grille", M.BLACK), back=None)))
        for s in (-1, 1): put(up(across(cut(4.6, 4.8, 0.7, s * 4.7, 0), z - 6.3, z - 5.9, m("plastic", M.GUNMETAL))), up(box(s * 4.7 - 1.7, -1.9, z - 6.42, s * 4.7 + 1.7, -1.5, z - 6.3, m("plastic", (0.20, 0.42, 0.62)), back=None)))
        put(up(box(-0.35, 2.55, z - 5.98, 0.35, 2.85, z - 5.9, m("glow", M.LED_GREEN, glow=True), back=None)))
        # Buttons on top, knobs for the distance of the eyes below.
        for x in (-2.4, -1.2, 0.0): put(up(cube(0.8, 0.3, 0.8, m("rubber", M.GREY), bottom=None).move(x, 4.33, z - 3.0)))
        put(up(cube(1.0, 0.7, 1.0, m("ribs", M.GREY), bottom=None).move(2.2, 4.5, z - 3.0)))
        for s in (-1, 1): put(up(cube(1.8, 0.5, 0.8, m("ribs", M.GREY), top=None).move(s * 4.4, -4.4, z - 3.6)), up(cube(0.8, 3.6, 2.2, dark).move(s * 8.5, 0, z - 2.6)))
        # Antennas: a patch on the left, a stubby one on the right.
        put(up(drum([(0, 0.7, 0.42)], m("metal", M.BRASS), bottom=False).move(-6.2, 4.1, z - 4.4)), up(box(-8.9, 4.8, z - 4.9, -3.5, 10.0, z - 3.9, m("plastic", M.GUNMETAL), front=m("plastic", (0.24, 0.25, 0.27), rim=0.3))))
        put(up(drum([(0, 0.7, 0.42, m("metal", M.BRASS)), (0.7, 2.6, 0.24), (2.6, 2.9, 0.62), (2.9, 4.7, 0.95), (4.7, 5.0, 0.62)], dark, bottom=False).move(6.2, 4.1, z - 4.4)))

    front(lambda *s: g.put("item", *s), -2.0)
    loop = [(-8.7, -2.0, -10.6), (-9.0, -2.0, -6.0), (-7.4, -2.0, -1.0), (-3.0, -2.0, 1.6), (3.0, -2.0, 1.6), (7.4, -2.0, -1.0), (9.0, -2.0, -6.0), (8.7, -2.0, -10.6)]
    g.put("item", bar(loop, 0.35, 3.0, strap, ends=False), box(-1.5, -3.7, 1.35, 1.5, -0.3, 1.95, dark))
    front(lambda *s: g.put("worn", *s), -0.8)
    # The strap goes over the outer layer of a player's skin (hair, a hood), which is 18 cm wide.
    y, k = -0.8, 9.1
    for s in (-1, 1):
        g.put("worn", box(min(s * k, s * (k + 0.35)), y - 1.5, -10.4, max(s * k, s * (k + 0.35)), y + 1.5, k + 0.35, strap))
        g.put("worn", box(min(s * 8.6, s * (k + 0.55)), y - 1.8, -11.0, max(s * 8.6, s * (k + 0.55)), y + 1.8, -9.6, dark))
    g.put("worn", box(-k, y - 1.5, k, k, y + 1.5, k + 0.35, strap), box(-1.6, y - 1.9, k + 0.3, 1.6, y + 1.9, k + 0.8, dark, front=None))
    g.put("worn", box(-1.1, k, -9.0, 1.1, k + 0.3, k + 0.3, strap, bottom=None), box(-1.1, y + 1.5, k, 1.1, k + 0.3, k + 0.3, strap, front=None), box(-1.1, 3.4, -9.3, 1.1, k + 0.3, -9.0, strap))
    g.size = 20.0
    return g


def handheld_jammer():
    """An anti-drone rifle: three antenna barrels for the control, video and GPS bands, the transmitter behind them, a grip, a sight and a stock. Muzzles to -z."""
    g = Gear(3.0, (-1.0, 0.35, -0.45))
    m = g.m
    olive, dark, black, grey = m("paint", M.OLIVE), m("plastic", M.DARK), m("plastic", M.BLACK), m("metal", M.GUNMETAL)
    put = lambda *s: g.put("item", *s)
    lie = lambda steps, mat, x, y: drum([(-a, -b, *r) for a, b, *r in steps], mat).turn("x", -90).move(x, y)
    # The transmitter: a stepped box with a cooler, its panel on the left.
    put(across(cut(7.0, 8.6, 1.4, 0, 0.6), -9.0, 13.0, olive), across(cut(6.0, 7.4, 1.2, 0, 0.6), 13.0, 15.5, dark), across(cut(8.4, 10.6, 1.8, 0, 1.0), -11.5, -9.0, black))
    put(box(-3.75, -1.6, -6.0, -3.5, 3.0, 9.0, m("panel", M.GUNMETAL), right=None), box(3.5, -1.2, -7.0, 3.95, 3.0, 11.0, m("fins", M.GREY), left=None))
    put(box(-3.9, 3.4, -8.6, -3.45, 4.1, -2.0, m("hazard"), right=None))
    # Barrels: the big one on top, two below, rings around them.
    for x, y, r, end in ((0, 4.6, 2.5, -42.0), (-3.0, -1.7, 1.9, -36.0), (3.0, -1.7, 1.9, -36.0)):
        put(lie([(-11.5, -14.0, r + 0.5, grey), (-14.0, end, r), (end, end - 1.6, r + 0.45, m("ribs", M.BLACK))], dark, x, y))
        put(lie([(-22.0, -23.0, r + 0.25)], grey, x, y))
        put(drum([(0, 0.05, r * 0.72)], m("plastic", (0.42, 0.42, 0.38)), bottom=False).turn("x", -90).move(x, y, end - 1.6))
    put(across([(-5.2, 0.8), (-2.6, 7.4), (2.6, 7.4), (5.2, 0.8), (5.2, -3.4), (3.8, -4.4), (-3.8, -4.4), (-5.2, -3.4)], -31.0, -29.6, grey))
    for x, c in ((-2.1, M.RED), (2.1, M.BLACK)): put(bar([(x, 4.9, -6.0), (x, 6.3, -8.5), (x * 0.9, 7.3, -11.0), (x * 0.5, 7.2, -13.5)], 0.6, 0.6, m("rubber", c), ends=False))
    # Rail and sight.
    put(box(-1.1, 4.9, -7.0, 1.1, 5.7, 12.0, m("ribs", M.GUNMETAL), bottom=None), box(-1.5, 5.7, 0.5, 1.5, 6.9, 5.5, black, bottom=None))
    put(box(-1.6, 6.9, 0.8, -1.25, 9.6, 2.2, black), box(1.25, 6.9, 0.8, 1.6, 9.6, 2.2, black), box(-1.6, 9.6, 0.8, 1.6, 9.95, 2.2, black))
    put(box(-0.22, 8.0, 1.4, 0.22, 8.4, 1.45, m("glow", M.LED_RED, glow=True)))
    # Grip, trigger and its guard, the front handle.
    grip = box(-1.3, -8.6, -1.7, 1.3, 0, 1.7, m("ribs", M.BLACK, every=3)).add(box(-1.45, -9.3, -1.9, 1.45, -8.6, 1.9, black))
    put(grip.turn("x", -16).move(0, -3.2, 8.4), box(-0.35, -5.6, 3.9, 0.35, -3.2, 4.6, m("metal", M.GREY), top=None))
    put(bar([(0, -3.5, 1.4), (0, -6.4, 2.0), (0, -6.6, 6.6)], 0.9, 0.45, black, ends=False))
    put(box(-1.2, -9.4, -7.2, 1.2, -3.0, -4.4, m("ribs", M.BLACK, every=3), top=None), box(-1.5, -10.0, -7.5, 1.5, -9.4, -4.1, black))
    # The stock with the battery in it.
    put(box(-1.0, 2.2, 15.5, 1.0, 3.6, 28.0, grey, front=None), box(-1.0, -2.4, 15.5, 1.0, -1.2, 28.0, grey, front=None), box(-2.0, -1.2, 17.0, 2.0, 2.2, 25.0, m("plastic", M.YELLOW)), box(-2.05, -0.9, 18.0, 2.05, 1.9, 24.0, m("label", M.BLACK, text="LIPO")))
    put(across(cut(3.4, 9.6, 0.8, 0, 0.2), 28.0, 29.2, black), across(cut(3.0, 9.0, 0.8, 0, 0.2), 29.2, 30.6, m("rubber", M.BLACK)))
    for x, z, c in ((-3.8, 9.6, M.LED_GREEN), (-3.8, 10.8, M.LED_RED)): g.put("glow", cube(0.2, 0.7, 0.7, m("glow", c, glow=True)).move(x + 0.05, 2.4, z))
    return g


def vtx(big):
    """A video transmitter: a board in a finned aluminium case, its antenna on an SMA socket, a cable. big: the 1.3 GHz one, with a fan and a long whip."""
    g = Gear(8.0 if not big else 6.0, (-0.8, 0.8, 0.9))
    m = g.m
    put = lambda *s: g.put("item", *s)
    w, h, l = (4.6, 1.7, 6.4) if big else (3.4, 1.2, 4.4)
    case = m("metal", M.GREY if big else M.LIGHT)
    side = m("plastic", (0.10, 0.22, 0.15), rim=0)
    low = 0.18 + h * 0.62
    put(box(-w / 2 - 0.15, 0, -l / 2 - 0.15, w / 2 + 0.15, 0.18, l / 2 + 0.15, side, top=m("board", seed=4, mask=(0.07, 0.17, 0.11))))
    put(box(-w / 2, 0.18, -l / 2, w / 2, low, l / 2, case, bottom=None))
    n = 9 if big else 7
    for i in range(n):
        x = -w / 2 + (i + 0.5) * w / n
        if big and abs(x) < 1.25: continue
        put(box(x - w / n * 0.27, low, -l / 2, x + w / n * 0.27, 0.18 + h, l / 2, case, bottom=None))
    if big:
        put(box(-1.3, low, -1.6, 1.3, 0.35 + h, 1.6, m("plastic", M.BLACK), bottom=None), drum([(0.35 + h, 0.42 + h, 1.05, m("plastic", M.DARK))], None, top=m("grille", M.GUNMETAL), bottom=False))
    put(box(-w / 2 - 0.02, 0.22, -l * 0.42, w / 2 + 0.02, low - 0.04, l * 0.42, m("label", M.BLACK, text="1.3 GHZ" if big else "5.8G 1W"), top=None, bottom=None, front=None, back=None))
    for x in (-w / 2 - 0.0, w / 2):
        for z in (-l / 2, l / 2): put(cube(0.3, 0.12, 0.3, m("bolt", M.STEEL), bottom=None).move(x * 0.90, low + 0.06, z * 0.92))
    # Socket and antenna at the front, standing up; the cable at the back.
    k = 1.0 if big else 0.78
    put(box(-0.45, 0.2, -l / 2 - 0.9, 0.45, 0.9, -l / 2, m("metal", M.BRASS)))
    put(P.antenna(m, "1g3" if big else "1w").scale(k).move(0, 0.85, -l / 2 - 0.45))
    for i, c in enumerate((M.RED, M.BLACK, M.YELLOW, M.WHITE)):
        x = -0.45 + i * 0.3
        put(bar([(x, 0.3, l / 2 + 0.05), (x, 0.32, l / 2 + 0.9), (x * 0.8, 0.12, l / 2 + 1.9)], 0.22, 0.22, m("rubber", c), ends=False))
    put(cube(1.3, 0.42, 0.7, m("plastic", M.WHITE), back=m("plug")).move(0, 0.14, l / 2 + 2.1))
    g.put("glow", cube(0.3, 0.14, 0.2, m("glow", M.LED_RED, glow=True)).move(w / 2 - 0.4, 0.24, l / 2 + 0.06), cube(0.3, 0.14, 0.2, m("glow", M.LED_BLUE, glow=True)).move(w / 2 - 0.9, 0.24, l / 2 + 0.06))
    return g


def fiber_spool():
    """A spool of fiber as it's fitted to a drone, standing on its front plate, with the plug that goes into the flight controller."""
    g = Gear(8.0, (-0.8, 0.55, 0.9))
    m = g.m
    s = P.spool(m).turn("x", -90)
    g.put("item", s, bar([(1.2, 0.15, 2.0), (1.7, 0.15, 3.0), (0.6, 0.15, 3.9)], 0.26, 0.26, m("rubber", M.BLACK), ends=False), cube(0.9, 0.5, 0.8, m("plastic", M.WHITE), back=m("plug")).move(0.2, 0.25, 4.1))
    return g


def vtx_1w(): return vtx(False)
def vtx_1g3(): return vtx(True)


def interceptor_missile():
    """What a Drone Interceptor is loaded with: a white body with a red nose, four fins at the tail and four small ones in front. Its nose points to -z."""
    g = Gear(3.0, (-0.8, 0.5, -0.62))
    m = g.m
    white, red, dark, steel = m("paint", M.WHITE), m("paint", M.RED), m("plastic", M.DARK), m("metal", M.STEEL)
    put = lambda *s: g.put("item", *s)
    steps = [(29.0, 27.4, 2.5, m("metal", M.GUNMETAL)), (27.4, 26.0, 3.2, dark), (26.0, 13.0, 3.9), (13.0, 12.0, 4.05, m("metal", M.GREY)), (12.0, -10.0, 3.9), (-10.0, -11.4, 3.95, red),
             (-11.4, -17.0, 3.9), (-17.0, -20.0, 3.4, red), (-20.0, -23.0, 2.6, red), (-23.0, -25.6, 1.7, red), (-25.6, -27.4, 0.8, steel)]
    put(drum([(-a, -b, *r) for a, b, *r in steps], white).turn("x", -90))
    put(drum([(0, 0.06, 1.7)], m("gloss", (0.05, 0.052, 0.058)), bottom=False).turn("x", 90).move(z=29.0))
    for i in range(4):
        tail = plate([(3.6, 15.5), (9.4, 21.5), (9.4, 27.0), (3.6, 27.0)], -0.35, 0.35, m("metal", M.GREY))
        front = plate([(3.6, -8.6), (6.6, -5.6), (6.6, -3.8), (3.6, -3.8)], -0.25, 0.25, m("metal", M.GREY))
        put(tail.add(front).turn("z", 45 + 90 * i))
    # A cover along the back for the cables, and screws round the joint.
    put(box(-0.8, 3.7, -9.0, 0.8, 4.5, 11.0, dark, bottom=None))
    for i in range(4): put(P.bolt(m, 0, 4.05, 12.5, 0.7).turn("z", 45 + 90 * i))
    return g


def spare_props():
    """A set of four orange props, two for each way round, on a stick with a nut."""
    g = Gear(5.0, (-0.25, 1.0, 0.55))
    m = g.m
    color = (0.80, 0.38, 0.09)
    prop = P.Motor(m, 0, 1.0, 0.0, 6.3, color)
    hub = drum([(0, prop.hub_h, prop.hub)], m("gloss", color)).move(y=0)
    for i in range(4):
        one = join(hub, *(prop.blade().turn("y", 120 * k) for k in range(3)))
        # Two and two that lie into each other.
        g.put("item", (one if i < 2 else one.mirror("x")).turn("y", (20, 11, 76, 85)[i]).move(y=i * 0.70))
    g.put("item", drum([(-0.7, 3.4, 0.2, m("metal", M.STEEL)), (3.4, 3.5, 0.34)], m("metal", M.GREY)), drum([(-0.45, -0.02, 0.62)], m("ribs", M.GREY)), drum([(2.76, 3.15, 0.5)], m("metal", M.GREY)))
    return g


def radar_map():
    """A rugged tablet with a radar picture on it. Its face looks up (+y), its top edge is at the front (-z)."""
    g = Gear(5.0, (-0.1, 1.0, 0.3), up=(0.0, 0.0, -1.0))
    m = g.m
    case, rub, dark = m("paint", M.OLIVE), m("rubber", M.BLACK), m("plastic", M.BLACK)
    put = lambda *s: g.put("item", *s)
    put(plate(cut(17.4, 19.0, 1.4), -0.9, 0.8, case), plate(cut(15.8, 17.2, 1.0), 0.8, 1.05, dark, bottom=False))
    for sx in (-1, 1):
        for sz in (-1, 1): put(plate(cut(3.2, 3.2, 1.0, sx * 7.7, sz * 8.5), -1.2, 1.15, rub))
        put(box(min(sx * 8.7, sx * 9.1), -0.7, -3.2, max(sx * 8.7, sx * 9.1), 0.7, 3.2, m("ribs", M.BLACK)))
    g.put("glow", quad((-6.9, 1.07, -7.6), (-6.9, 1.07, 6.2), (6.9, 1.07, 6.2), (6.9, 1.07, -7.6), m("scope", glow=True)))
    put(plate([(-7.3, -8.0), (7.3, -8.0), (7.3, 6.6), (-7.3, 6.6)], 1.05, 1.25, m("plastic", M.GUNMETAL), holes=[[(-6.9, -7.6), (6.9, -7.6), (6.9, 6.2), (-6.9, 6.2)]], bottom=False))
    for i in range(5): put(cube(1.7, 0.3, 0.9, m("rubber", M.GREY if i != 4 else (0.55, 0.16, 0.13)), bottom=None).move(-5.2 + 2.6 * i, 1.2, 7.6))
    g.put("glow", cube(0.4, 0.08, 0.4, m("glow", M.LED_GREEN, glow=True), bottom=None).move(7.0, 1.10, -8.1))
    # The antenna at the top corner, the hand strap across the back.
    put(drum([(0, 0.7, 0.5, m("metal", M.BRASS)), (0.7, 1.1, 0.55, m("ribs", M.DARK)), (1.1, 6.2, 0.62), (6.2, 6.7, 0.42)], rub, bottom=False).turn("x", -90).move(5.2, 0, -9.5))
    put(bar([(0, -0.9, -6.5), (0, -2.3, -4.0), (0, -2.3, 4.0), (0, -0.9, 6.5)], 4.2, 0.35, m("fabric", M.DARK), ends=False))
    return g


def handheld_radar():
    """A radar to carry: a round scope between two grips, and in front of it its flat antenna, tilted to the sky. The scope looks up (+y), its top is at the front (-z)."""
    g = Gear(5.0, (-0.35, 1.0, 0.62), up=(0.0, 0.0, -1.0))
    m = g.m
    case, black, dark, grey = m("paint", M.SAND), m("plastic", M.BLACK), m("plastic", M.DARK), m("metal", M.GUNMETAL)
    put = lambda *s: g.put("item", *s)
    put(plate(cut(10.6, 9.6, 2.0), -1.2, 1.0, case), plate(cut(9.0, 8.2, 1.6), 1.0, 1.2, dark, bottom=False))
    # The grips, with rubber where the hands are, and a button for the thumb.
    for s in (-1, 1):
        a, b = sorted((s * 5.1, s * 7.4))
        put(box(a, -1.7, -3.6, b, 1.3, 5.0, m("ribs", M.BLACK, every=3)), box(a + 0.1, -1.9, 4.9, b - 0.1, 1.1, 5.7, black, front=None))
        put(cube(1.0, 0.35, 1.0, m("rubber", M.RED if s > 0 else M.GREY), bottom=None).move(s * 6.25, 1.4, -2.3))
    # The scope in its ring.
    put(drum([(1.2, 1.75, 4.0)], grey, top=False, bottom=False))
    put(surface(octagon(4.0), 1.75, grey, holes=[octagon(3.5)]))
    g.put("glow", surface(octagon(3.55), 1.55, m("scope", glow=True)))
    g.put("glow", cube(0.4, 0.08, 0.4, m("glow", M.LED_GREEN, glow=True), bottom=None).move(3.6, 1.24, 3.4))
    # The antenna on its two struts, and the cable to it.
    face = box(-5.0, -0.45, -3.3, 5.0, 0.45, 3.3, black, top=m("elements", (0.42, 0.44, 0.43)), bottom=m("fins", M.GREY))
    put(face.turn("x", 38).move(0, 2.1, -7.6))
    for s in (-1, 1): put(box(min(s * 3.2, s * 3.8), -0.6, -7.4, max(s * 3.2, s * 3.8), 0.3, -4.6, grey))
    put(bar([(0, -0.4, -4.7), (0, -1.1, -6.0), (0, -0.2, -7.4), (0, 1.1, -7.7)], 0.5, 0.5, m("rubber", M.BLACK), ends=False))
    return g


def direction_finder():
    """
    What finds a pilot's radio: an antenna with three elements (a Yagi) on a pistol grip, a receiver with its screen towards whoever holds it, a compass on top.
    It hears best to -z.
    """
    g = Gear(5.0, (-0.95, 0.62, 0.42))
    m = g.m
    dark, black, grey, copper, tip = m("plastic", M.DARK), m("plastic", M.BLACK), m("metal", M.GREY), m("metal", (0.66, 0.38, 0.24)), m("rubber", M.RED)
    put = lambda *s: g.put("item", *s)
    # The boom with its elements: the one behind is the longest, the one in front the shortest. The cable goes to the middle one.
    put(box(-0.55, -0.55, -31.0, 0.55, 0.55, -4.0, grey, back=None), cube(1.3, 1.3, 0.6, black).move(0, 0, -31.0))
    for z, half in ((-9.0, 8.8), (-17.5, 8.1), (-29.0, 7.3)):
        put(box(-1.15, -0.95, z - 0.75, 1.15, 1.2, z + 0.75, black), P.bolt(m, 0, 1.2, z, 0.7))
        for s in (-1, 1):
            rod = lambda a, b, r, mat: drum([(a, b, r)], mat).turn("z", -90 * s).move(0, 0.1, z)
            put(rod(1.15, half, 0.32, copper), rod(half, half + 0.7, 0.46, tip))
    put(box(-1.0, -2.0, -18.6, 1.0, -0.95, -16.4, dark, top=None))
    put(bar([(0, -1.6, -16.4), (0, -1.9, -14.0), (0, -1.3, -11.5), (0.3, -1.6, -7.5), (0.5, -1.5, -4.6)], 0.45, 0.45, m("rubber", M.BLACK), ends=False))
    # The receiver, cut off at a slant at the back, where its screen is.
    side = [(-5.0, 2.7), (2.2, 2.7), (5.0, -0.4), (5.0, -2.3), (-5.0, -2.3)]
    put(plate([(-z, -y) for z, y in side], -2.7, 2.7, dark).turn("x", 90).turn("y", 90))
    put(box(-2.85, -1.9, -4.2, 2.85, 0.6, 1.6, m("ribs", M.BLACK), top=None, bottom=None, front=None, back=None))
    put(box(-2.2, -1.6, -5.4, 2.2, 1.7, -5.0, black, back=None))
    slope = math.degrees(math.atan2(3.1, 2.8))
    screen = join(plate(cut(4.7, 3.7, 0.4), 0, 0.14, black, bottom=False))
    glass = quad((-2.0, 0.16, -1.5), (-2.0, 0.16, 1.5), (2.0, 0.16, 1.5), (2.0, 0.16, -1.5), m("spectrum", glow=True, fine=1.4))
    lean = lambda s: s.turn("x", slope).move(0, 1.15, 3.6)
    put(lean(screen))
    g.put("glow", lean(glass))
    # The compass, a knob for the volume, a lamp.
    put(drum([(2.7, 3.05, 1.75), (3.05, 3.2, 1.5, m("metal", M.BRASS))], black, top=m("dial"), bottom=False).move(0, 0, -1.9))
    put(drum([(0, 0.75, 0.62, m("ribs", M.GREY))], m("plastic", M.GREY), bottom=False).turn("z", -90).move(2.7, 1.5, 0.4))
    g.put("glow", cube(0.45, 0.12, 0.45, m("glow", M.LED_GREEN, glow=True), bottom=None).move(-1.9, 2.76, 1.4))
    # The grip, with a button for the finger.
    grip = box(-1.25, -8.4, -1.6, 1.25, 0, 1.6, m("ribs", M.BLACK, every=3)).add(box(-1.4, -9.1, -1.8, 1.4, -8.4, 1.8, black))
    put(grip.turn("x", -14).move(0, -2.2, 1.6), cube(1.0, 1.0, 0.5, m("rubber", M.RED), back=None).turn("x", -14).move(0, -4.0, 0.22))
    return g


def drone_crew():
    """A crate of a drone crew: rough boards with an iron band round it, a stencilled drone, rope handles, and an antenna sticking out under its lid."""
    g = Gear(2.6, (-0.62, 0.62, 0.9))
    m = g.m
    wood, dark = (0.40, 0.30, 0.19), (0.27, 0.20, 0.13)
    boards, mark, iron, rope = m("planks", wood), m("stencil", wood), m("steel", M.GUNMETAL), m("fabric", (0.50, 0.42, 0.28))
    put = lambda *s: g.put("item", *s)
    put(box(-12.0, 0, -8.5, 12.0, 13.0, 8.5, boards, front=mark, back=mark, bottom=m("planks", dark)))
    put(box(-12.6, 13.0, -9.1, 12.6, 15.2, 9.1, m("planks", (0.44, 0.33, 0.21), wide=11)))
    for x in (-8.6, 8.6): put(box(x - 0.9, -0.25, -8.9, x + 0.9, 13.0, 8.9, iron, top=None), box(x - 0.9, 13.0, -9.5, x + 0.9, 15.6, 9.5, iron))
    for s in (-1, 1):
        put(bar([(s * 12.0, 9.6, -3.4), (s * 13.6, 8.2, -2.6), (s * 13.9, 7.4, 0), (s * 13.6, 8.2, 2.6), (s * 12.0, 9.6, 3.4)], 0.9, 0.9, rope, ends=False))
    put(box(-1.1, 11.4, 8.5, 1.1, 14.2, 9.7, m("metal", M.BRASS)))
    put(P.antenna(m, "1g3").scale(1.15).turn("z", 24).move(-4.0, 13.4, -4.4))
    g.put("glow", cube(0.8, 0.5, 0.8, m("glow", M.LED_RED, glow=True), bottom=None).move(4.6, 15.4, 4.0))
    return g
