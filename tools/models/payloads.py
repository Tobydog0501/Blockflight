"""
What a drone carries, hanging from y = 0 (the underside of a 5" drone's frame) with the nose to -z. The sizes are for 900 g on a 5"; the game scales them with
the weight and the frame, and entity/DroneHitboxes.java has the space they take.
"""

from . import mats as M, parts as P
from .shapes import Shape, bar, box, cube, drum, quad

GREEN_GREY, BLACK, PURPLE, PURPLE_DARK = (0.335, 0.365, 0.315), (0.165, 0.168, 0.178), (0.36, 0.20, 0.52), (0.25, 0.14, 0.37)
BAND_YELLOW, BAND_RED, BAND_WHITE = (0.80, 0.62, 0.13), (0.58, 0.14, 0.11), (0.80, 0.79, 0.82)
# Dropper: where the first bomb hangs and how far apart they are (DroneMesh.java has the same).
SLOT_FRONT, SLOT_STEP = -4.8, 2.4


def lying(steps, mat, y):
    """An eight-sided body along z, `steps` from its tail to its nose: (z from, z to, half its width, material)."""
    return drum([(-a, -b, *rest) for a, b, *rest in steps], mat).turn("x", -90).move(y=y)


def clamp(m, r, y, z, width=0.55):
    """A steel band around the body, screwed to the frame above it."""
    t = 0.06
    ring = drum([(-width / 2, width / 2, r + t)], m("steel", M.GUNMETAL)).turn("x", -90).move(y=y, z=z)
    return Shape([f for f in ring.faces if max(p[1] for p in f.p) < 0.02 or abs(f.n[1]) < 0.9]).add(box(-0.5, -0.12, z - width / 2 - 0.1, 0.5, 0.0, z + width / 2 + 0.1, m("steel", M.GUNMETAL), top=None))


def stencil(m, text, x, y, z, high, color, body):
    """Letters on both sides of a body, half its width at x."""
    long = (len(text) * 4 + 1) / m.sheet.density
    out = Shape()
    for s in (-1, 1):
        a, b = (z - long / 2, z + long / 2) if s < 0 else (z + long / 2, z - long / 2)
        out.add(quad((s * x, y + high / 2, a), (s * x, y - high / 2, a), (s * x, y - high / 2, b), (s * x, y + high / 2, b), m("label", body, text=text, ink=color)))
    return out


def warhead(m, kind, creative=False, fine=True):
    paint = lambda c: m("paint", c)
    dark, brass, steel = m("plastic", M.DARK), m("metal", M.BRASS), m("steel", M.STEEL)
    if kind == "he":
        # High explosive: a notched body that breaks into fragments, an impact fuse at the nose.
        body, band = (PURPLE, BAND_WHITE) if creative else (M.OLIVE, BAND_YELLOW)
        y, skin = -1.5, m("notched", body)
        if not fine: return lying([(2.0, -5.6, 1.5, paint(body)), (-5.6, -6.3, 1.5, paint(band)), (-6.3, -7.6, 1.5, paint(body)), (-7.6, -10.0, 0.6, brass)], None, y)
        s = lying([(2.0, 1.5, 1.05, dark), (1.5, -5.5, 1.5, skin), (-5.5, -6.2, 1.5, paint(band)), (-6.2, -7.3, 1.5, paint(body)), (-7.3, -8.1, 1.12, paint(body)), (-8.1, -9.3, 0.62, m("ribs", M.BRASS)),
                   (-9.3, -10.0, 0.32, steel)], None, y)
        s.add(clamp(m, 1.5, y, -4.1), clamp(m, 1.5, y, 0.4), stencil(m, "HE", 1.515, y, -1.8, 1.2, band, body))
        wire, back = (0.7, y + 0.5, 1.9), 1.6
    elif kind == "thermal":
        # Thermobaric: a fat, thin-walled canister full of fuel.
        body, band = (PURPLE, BAND_WHITE) if creative else (GREEN_GREY, BAND_RED)
        y = -2.0
        if not fine: return lying([(1.0, -4.4, 2.0, paint(body)), (-4.4, -5.2, 2.0, paint(band)), (-5.2, -6.2, 2.0, paint(body)), (-6.2, -8.0, 0.9, dark)], None, y)
        s = lying([(1.0, 0.6, 1.65, dark), (0.6, 0.2, 2.0, m("metal", M.GREY)), (0.2, -4.3, 2.0, paint(body)), (-4.3, -5.1, 2.0, paint(band)), (-5.1, -6.0, 2.0, paint(body)), (-6.0, -6.3, 2.0, m("metal", M.GREY)),
                   (-6.3, -6.8, 1.5, paint(body)), (-6.8, -7.5, 0.8, dark), (-7.5, -8.0, 0.42, brass)], None, y)
        s.add(clamp(m, 2.0, y, -3.4), clamp(m, 2.0, y, -0.5), stencil(m, "TB", 2.015, y, -1.9, 1.4, band, body))
        for x in (-1.0, 1.0): s.add(cube(0.35, 0.35, 0.16, m("bolt", M.LIGHT), front=None).move(x, y - 0.7, 0.95))
        wire, back = (0.8, y + 0.9, 0.95), 0.7
    else:
        # Armour piercing: a shaped charge. The stepped nose keeps it at the right distance from what it hits.
        body, band = (PURPLE_DARK, BAND_WHITE) if creative else (BLACK, BAND_YELLOW)
        y, skin = -2.0, m("paint", body)
        if not fine: return lying([(2.0, 0.4, 1.3, skin), (0.4, -3.6, 2.0, skin), (-3.6, -5.2, 1.4, skin), (-5.2, -9.0, 0.45, steel)], None, y)
        s = lying([(2.0, 1.3, 0.72, brass), (1.3, 0.5, 1.30), (0.5, -0.3, 1.68), (-0.3, -2.4, 2.0), (-2.4, -2.8, 2.0, paint(band)), (-2.8, -3.5, 2.0), (-3.5, -4.2, 1.68), (-4.2, -4.9, 1.32), (-4.9, -5.6, 0.96),
                   (-5.6, -6.2, 0.62, dark), (-6.2, -8.3, 0.32, steel), (-8.3, -9.0, 0.50, m("ribs", M.GUNMETAL))], skin, y)
        s.add(clamp(m, 2.0, y, -0.7), clamp(m, 1.68, y, 0.1, 0.4), stencil(m, "AP", 2.015, y, -1.7, 1.4, band, body))
        wire, back = (0.5, y + 0.6, 1.8), 1.5
    # The firing wire, up to the flight controller.
    for dx, c in ((-0.14, M.RED), (0.14, M.WHITE)):
        s.add(bar([(wire[0] + dx, wire[1], wire[2] - 0.3), (wire[0] + dx, wire[1] + 0.35, wire[2] - 0.05), (wire[0] + dx, -0.25, back), (wire[0] + dx, 0.05, back - 0.35)], 0.16, 0.16, m("rubber", c), ends=False))
    return s


def dropper(m, fine=True):
    """A rail with a small servo and a hook for each of its five bombs."""
    if not fine: return box(-0.7, -0.6, -6.5, 0.7, 0, 6.5, m("metal", M.GUNMETAL), top=None)
    s = box(-0.62, -0.5, -6.5, 0.62, 0, 6.5, m("metal", M.GUNMETAL), top=None)
    s.add(box(-0.42, -0.62, -6.2, 0.42, -0.5, 6.2, m("plastic", M.BLACK), top=None))
    for i in range(5):
        z, side = SLOT_FRONT + i * SLOT_STEP, 1 if i % 2 else -1
        s.add(cube(0.36, 0.62, 1.1, m("plastic", (0.17, 0.24, 0.38))).move(side * 0.80, -0.34, z), cube(0.30, 0.16, 0.7, m("plastic", M.WHITE)).move(side * 0.55, -0.70, z))
        s.add(box(-0.13, -1.0, z - 0.32, 0.13, -0.62, z - 0.2, m("steel", M.STEEL), top=None), box(-0.13, -1.0, z - 0.2, 0.13, -0.88, z + 0.25, m("steel", M.STEEL)))
        s.add(P.bolt(m, -side * 0.45, -0.5, z + 1.2, 0.3, up=False))
    for x, c in ((-0.55, M.RED), (0.55, M.YELLOW)): s.add(box(x - 0.07, -0.64, -6.0, x + 0.07, -0.5, 6.4, m("rubber", c), top=None))
    return s


def bomb(m, kind, creative=False, fine=True):
    """A small finned bomb hanging nose down: from y = -1 to -3.4, its middle on the y axis."""
    body, band = {"he": (M.OLIVE, BAND_YELLOW), "thermal": (GREEN_GREY, BAND_RED), "ap": (BLACK, BAND_YELLOW)}[kind]
    if creative: body, band = PURPLE, BAND_WHITE
    paint = lambda c: m("paint", c)
    if not fine: return drum([(-3.4, -3.1, 0.36, m("metal", M.BRASS)), (-3.1, -1.8, 0.72, paint(body)), (-1.8, -1.0, 0.3, m("plastic", M.DARK))], None)
    steps = {"he": [(-3.4, -3.2, 0.20, m("steel", M.STEEL)), (-3.2, -2.95, 0.42, m("metal", M.BRASS)), (-2.95, -2.5, 0.74, m("notched", body)), (-2.5, -2.3, 0.74, paint(band)), (-2.3, -1.85, 0.74, m("notched", body))],
             "thermal": [(-3.4, -3.2, 0.26, m("metal", M.BRASS)), (-3.2, -2.45, 0.78, paint(body)), (-2.45, -2.25, 0.78, paint(band)), (-2.25, -1.8, 0.78, paint(body))],
             "ap": [(-3.4, -3.1, 0.16, m("steel", M.STEEL)), (-3.1, -2.85, 0.42), (-2.85, -2.6, 0.62), (-2.6, -2.35, 0.78), (-2.35, -2.2, 0.78, paint(band)), (-2.2, -1.85, 0.78)]}[kind]
    s = drum(steps + [(-1.85, -1.7, 0.45, m("plastic", M.DARK)), (-1.7, -1.0, 0.18, m("plastic", M.DARK))], paint(body))
    for a in (45, 135): s.add(box(-0.74, -1.62, -0.05, 0.74, -1.02, 0.05, m("plastic", M.GREY)).turn("y", a))
    return s


class Payloads:
    """All of them on one sheet, each a part of its own."""

    def __init__(self, m, fine=True):
        self.groups = {}
        for kind in ("he", "thermal", "ap"):
            for creative in (False, True):
                end = "_creative" if creative else ""
                self.groups[kind + end] = warhead(m, kind, creative, fine)
                self.groups["bomb_" + kind + end] = bomb(m, kind, creative, fine)
        self.groups["dropper"] = dropper(m, fine)
