"""
The blocks. What stands still is a normal block model made of boxes (Minecraft draws it with the terrain); what turns is a mesh that the game turns.
Sizes are in pixels, 16 to a block; textures have 4 of their own per pixel.
"""
import math

from . import mats as M, parts as P
from .shapes import Shape, box, drum

DETAIL = 4


class Block:
    """A block model: boxes with a material per side. paints: those of another version of the block, to have one texture for both."""

    def __init__(self, paints=None):
        self.m = paints or P.Paints(DETAIL, back=M.GUNMETAL)
        self.boxes = []

    def box(self, x0, y0, z0, x1, y1, z1, mat, turn=None, light=0, **sides):
        """turn: (axis, degrees, middle), 22.5 or 45 degrees. sides: another material for a side, None to leave it out."""
        self.boxes.append(((x0, y0, z0), (x1, y1, z1), {s: sides.get(s, mat) for s in ("right", "left", "top", "bottom", "back", "front")}, turn, light))

    def drum(self, r, y0, y1, mat, x=8.0, z=8.0, top=None, bottom=None, light=0):
        """An eight-sided part: four boxes across each other. Their ends lie a hair apart, or they would flicker."""
        k = r * math.tan(math.radians(22.5))
        for i, (a, b, turn) in enumerate(((r, k, None), (k, r, None), (r, k, ("y", 45, (x, y0, z))), (k, r, ("y", 45, (x, y0, z))))):
            e = 0.004 * i
            ends = {"front": mat if b == r else None, "back": mat if b == r else None, "left": mat if a == r else None, "right": mat if a == r else None}
            self.box(x - a, y0 - e if bottom else y0, z - b, x + a, y1 + e, z + b, mat, turn, light, top=top or mat, bottom=bottom, **ends)

    def shape(self):
        """The same as a mesh, for the pictures."""
        s = Shape()
        for a, b, sides, turn, _ in self.boxes:
            part = box(*a, *b, None, **sides)
            if turn:
                axis, degrees, middle = turn
                part = part.move(*(-v for v in middle)).turn(axis, degrees).move(*middle)
            s.add(part)
        return s

    def elements(self, sheet_w, sheet_h):
        """The boxes as Minecraft's model files have them."""
        out = []
        names = {"right": "east", "left": "west", "top": "up", "bottom": "down", "back": "south", "front": "north"}
        for a, b, sides, turn, light in self.boxes:
            faces = {}
            size = {"right": (2, 1), "left": (2, 1), "top": (0, 2), "bottom": (0, 2), "back": (0, 1), "front": (0, 1)}
            for side, mat in sides.items():
                if mat is None: continue
                u, v = size[side]
                p = mat.piece(b[u] - a[u], b[v] - a[v])
                # Minecraft's undersides are upside down against ours.
                x0, y0, x1, y1 = p.x / sheet_w * 16, p.y / sheet_h * 16, (p.x + p.w) / sheet_w * 16, (p.y + p.h) / sheet_h * 16
                faces[names[side]] = {"uv": [round(q, 4) for q in ((x1, y1, x0, y0) if side == "bottom" else (x0, y0, x1, y1))], "texture": "#all"}
                at = {"right": b[0] == 16, "left": a[0] == 0, "top": b[1] == 16, "bottom": a[1] == 0, "back": b[2] == 16, "front": a[2] == 0}[side]
                if at and not turn: faces[names[side]]["cullface"] = names[side]
            e = {"from": [round(q, 4) for q in a], "to": [round(q, 4) for q in b]}
            if turn: e["rotation"] = {"angle": turn[1], "axis": turn[0], "origin": list(turn[2])}
            if light: e["light_emission"] = light
            e["faces"] = faces
            out.append(e)
        return out


def lamp(b, x0, y0, z0, x1, y1, z1, color, on, **sides):
    """A small lamp: dull when it's off."""
    b.box(x0, y0, z0, x1, y1, z1, b.m("glow", color, glow=True) if on else b.m("gloss", M.shade(color, 0.32)), light=15 if on else 0, **sides)


def jammer(on, paints=None):
    """An equipment case in a metal frame: coolers on both sides, its panel in front, a cable box at the back, a whip antenna at each corner of the top."""
    b = Block(paints)
    m = b.m
    olive, metal, black, dark = m("paint", M.OLIVE), m("metal", M.GUNMETAL), m("plastic", M.BLACK), m("plastic", M.DARK)
    b.box(0.8, 0.8, 0.8, 15.2, 15.4, 15.2, olive, bottom=None)
    # The frame: posts at the corners, bars between them.
    for x in (0, 14):
        for z in (0, 14): b.box(x, 0, z, x + 2, 16, z + 2, metal)
    for y in (0, 14.4):
        for z in (0, 14.6): b.box(2, y, z, 14, y + 1.6, z + 1.4, metal, left=None, right=None)
        for x in (0, 14.6): b.box(x, y, 2, x + 1.4, y + 1.6, 14, metal, front=None, back=None)
    b.box(1.4, 0, 1.4, 14.6, 0.8, 14.6, black, top=None)
    b.box(1.4, 15.4, 1.4, 14.6, 15.8, 14.6, dark, bottom=None)
    # Coolers on the left and on the right.
    for i in range(7):
        z = 2.7 + i * 1.6
        b.box(0.1, 2.6, z, 0.8, 13.4, z + 0.8, m("metal", M.GREY), right=None)
        b.box(15.2, 2.6, z, 15.9, 13.4, z + 0.8, m("metal", M.GREY), left=None)
    # The panel in front: a display, switches, lamps; a warning stripe below.
    b.box(3.0, 5.2, 0.35, 13.0, 13.2, 0.8, m("plastic", M.GUNMETAL), back=None)
    b.box(8.2, 9.4, 0.2, 12.2, 12.2, 0.35, m("glow", (0.20, 0.55, 0.32), glow=True) if on else m("gloss", (0.07, 0.12, 0.10)), back=None, light=10 if on else 0)
    for i, c in enumerate((M.LED_RED, (1.0, 0.62, 0.15), M.LED_GREEN)): lamp(b, 6.2 - 1.4 * i, 11.2, 0.15, 7.0 - 1.4 * i, 12.0, 0.35, c, on, back=None)
    for i in range(4): b.box(4.0 + i * 2.2, 6.4, -0.25, 4.7 + i * 2.2, 7.8, 0.35, m("metal", M.LIGHT), back=None)
    b.box(3.6, 9.6, 0.1, 6.8, 10.4, 0.35, m("ribs", M.BLACK), back=None)
    b.box(3.0, 2.4, 0.5, 13.0, 4.2, 0.8, m("hazard"), back=None)
    # The back: a cover with sockets.
    b.box(3.4, 3.0, 15.2, 12.6, 12.6, 15.65, m("plastic", M.GUNMETAL), front=None)
    for x in (4.6, 7.2, 9.8): b.box(x, 4.4, 15.65, x + 1.6, 6.0, 16, m("metal", M.BRASS), front=None)
    b.box(4.6, 8.2, 15.65, 11.4, 11.2, 15.8, m("grille", M.BLACK), front=None)
    # The antennas. The middle of the top stays free, for a lightning rod or a radar on it.
    for x in (0.95, 15.05):
        for z in (0.95, 15.05):
            b.box(x - 0.8, 16, z - 0.8, x + 0.8, 16.9, z + 0.8, m("metal", M.BRASS), bottom=None)
            b.box(x - 0.5, 16.9, z - 0.5, x + 0.5, 19.4, z + 0.5, black, bottom=None)
            b.box(x - 0.24, 19.4, z - 0.24, x + 0.24, 28.6, z + 0.24, black, bottom=None, top=None)
            lamp(b, x - 0.4, 28.6, z - 0.4, x + 0.4, 29.6, z + 0.4, M.LED_RED, on)
    return b


def radar_base(on, paints=None):
    """What of the radar stands still: a base on feet with coolers and a lamp, and the column the antenna turns on."""
    b = Block(paints)
    m = b.m
    paint, dark, metal = m("paint", (0.42, 0.45, 0.43)), m("plastic", M.DARK), m("metal", M.GUNMETAL)
    for x in (1.4, 12.2):
        for z in (1.4, 12.2): b.box(x, 0, z, x + 2.4, 0.7, z + 2.4, m("rubber", M.BLACK))
    b.box(1.6, 0.7, 1.6, 14.4, 3.4, 14.4, paint, top=dark)
    b.box(1, 0.9, 4, 15, 3.1, 12, m("metal", M.GREY), left=m("fins", M.GREY), right=m("fins", M.GREY), top=dark)
    b.box(4, 0.9, 1, 12, 3.1, 15, m("metal", M.GREY), front=m("fins", M.GREY), back=m("panel", M.GUNMETAL), top=dark)
    b.box(2.6, 3.4, 2.6, 13.4, 3.7, 13.4, metal, bottom=None)
    lamp(b, 12.2, 3.7, 3.0, 13.0, 4.2, 3.8, M.LED_RED, on, bottom=None)
    lamp(b, 3.0, 3.7, 3.0, 3.8, 4.0, 3.8, M.LED_GREEN, True, bottom=None)
    b.drum(3.0, 3.7, 4.6, metal)
    b.drum(2.0, 4.6, 7.6, paint)
    b.drum(2.5, 7.6, 8.3, m("ribs", M.DARK))
    b.box(9.6, 3.7, 11.0, 10.4, 6.6, 11.8, m("rubber", M.BLACK), bottom=None)
    return b


def radar_antenna(b):
    """
    The antenna that turns, facing north: a flat panel full of small elements, 14 x 7 pixels as the radar's beam has it (radar/RadarBeam), a drive and a
    counterweight behind it. Around the block's middle.
    """
    m = b.m
    white, dark, metal = m("paint", (0.60, 0.62, 0.60)), m("plastic", M.DARK), m("metal", M.GUNMETAL)
    b.box(1, 9, 7, 15, 16, 8.2, white, front=m("elements", (0.50, 0.52, 0.51)))
    b.box(1.5, 9.5, 8.2, 14.5, 15.5, 8.8, dark, front=None)
    for x in (2.4, 5.0, 10.2, 12.8): b.box(x, 9.3, 8.8, x + 0.8, 15.7, 9.4, metal, front=None)
    b.box(2.0, 12.0, 9.4, 14.0, 13.0, 9.8, metal, front=None)
    b.box(5.6, 8.3, 7.0, 10.4, 9.0, 11.0, metal)
    b.box(6.2, 9.0, 8.8, 9.8, 12.4, 11.2, dark, front=None, back=m("grille", M.DARK), bottom=None)
    b.box(7.2, 12.4, 9.8, 8.8, 13.6, 10.8, m("metal", M.BRASS), bottom=None)
    return b


def screen():
    """A rugged monitor: the glass lies back behind its bezel, buttons below, coolers behind. Its front is to the north."""
    b = Block()
    m = b.m
    case, black, metal = m("paint", (0.30, 0.32, 0.33)), m("plastic", M.BLACK), m("metal", M.GUNMETAL)
    b.box(0, 0, 0.8, 16, 16, 15.2, case, front=m("gloss", (0.035, 0.045, 0.04)))
    # The bezel: 14 x 14 pixels are left for the scope.
    b.box(0, 15, 0, 16, 16, 0.8, black, back=None)
    b.box(0, 0, 0, 16, 1, 0.8, black, back=None)
    b.box(0, 1, 0, 1, 15, 0.8, black, back=None, top=None, bottom=None)
    b.box(15, 1, 0, 16, 15, 0.8, black, back=None, top=None, bottom=None)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)): b.box(x, y, 0.1, x + 1, y + 1, 0.8, black, back=None)
    for i in range(3): b.box(1.6 + 1.3 * i, 0.3, -0.2, 2.5 + 1.3 * i, 0.75, 0, m("rubber", M.GREY), back=None)
    lamp(b, 13.6, 0.3, -0.12, 14.2, 0.75, 0, M.LED_GREEN, True, back=None)
    # The back: a cooler within a rim. The rim closes the block all round, as Minecraft doesn't draw what's behind a full block.
    b.box(0, 14.8, 15.2, 16, 16, 16, metal, front=None)
    b.box(0, 0, 15.2, 16, 1.2, 16, metal, front=None)
    b.box(0, 1.2, 15.2, 1.2, 14.8, 16, metal, front=None, top=None, bottom=None)
    b.box(14.8, 1.2, 15.2, 16, 14.8, 16, metal, front=None, top=None, bottom=None)
    b.box(2.2, 2.2, 15.2, 13.8, 13.8, 15.8, metal, front=None, back=m("grille", M.GUNMETAL))
    # Two steel bands around the case, grips between them, a handle on top.
    for z in (2.4, 12.2):
        b.box(-0.3, 0, z, 0, 16.3, z + 1.3, metal, right=None)
        b.box(16, 0, z, 16.3, 16.3, z + 1.3, metal, left=None)
        b.box(0, 16, z, 16, 16.3, z + 1.3, metal, bottom=None, left=None, right=None)
    for x, side in ((-0.35, "right"), (16, "left")):
        b.box(x, 4.4, 5.6, x + 0.35, 11.6, 10.4, m("ribs", M.DARK), **{side: None})
    b.box(5, 16, 7.0, 11, 16.5, 8.8, m("rubber", M.BLACK), bottom=None)
    return b


def mast():
    """The goggles' second antenna: a pole on crossed feet, a receiver on it, and two round antennas on an arm at its top."""
    b = Block()
    m = b.m
    metal, grey, black, dark = m("metal", M.GUNMETAL), m("metal", M.GREY), m("rubber", M.BLACK), m("plastic", M.DARK)
    b.box(2.6, 0.5, 7.3, 13.4, 1.3, 8.7, metal)
    b.box(7.3, 0.5, 2.6, 8.7, 1.32, 13.4, metal)
    for x, z in ((1.6, 6.8), (12.0, 6.8), (6.8, 1.6), (6.8, 12.0)): b.box(x, 0, z, x + 2.4, 1.6, z + 2.4, black)
    b.drum(1.7, 1.3, 2.4, metal)
    b.drum(0.75, 2.4, 12.4, grey)
    for y in (4.4, 11.0): b.drum(1.05, y, y + 0.7, black)
    # The receiver, its lamp, and the cable that comes out of it.
    b.box(6.0, 6.2, 5.6, 10.0, 10.2, 7.3, dark, front=m("panel", M.GUNMETAL))
    lamp(b, 9.0, 10.2, 6.0, 9.6, 10.5, 6.6, M.LED_GREEN, True, bottom=None)
    b.box(7.6, 2.4, 6.5, 8.2, 6.2, 7.1, black, top=None, bottom=None)
    b.box(3.0, 12.4, 7.3, 13.0, 13.2, 8.7, metal)
    for x in (4.0, 12.0):
        b.drum(0.4, 13.2, 14.4, black, x=x)
        b.drum(1.6, 14.4, 15.0, dark, x=x)
        b.drum(1.3, 15.0, 15.9, m("plastic", M.RED), x=x)
    return b


def alarm(on, paints=None):
    """A siren under a red dome."""
    b = Block(paints)
    m = b.m
    paint, metal, dark = m("paint", (0.36, 0.38, 0.40)), m("metal", M.GUNMETAL), m("plastic", M.DARK)
    b.box(3, 0, 3, 13, 0.8, 13, metal)
    b.box(3.6, 0.8, 3.6, 12.4, 3.4, 12.4, paint, front=m("grille", M.DARK), back=m("grille", M.DARK), left=m("grille", M.DARK), right=m("grille", M.DARK), bottom=None)
    b.box(3, 3.4, 3, 13, 4, 13, metal, bottom=None)
    for x in (3.3, 12.1):
        for z in (3.3, 12.1): b.box(x, 0.8, z, x + 0.6, 3.4, z + 0.6, metal, top=None, bottom=None)
    glass = m("dome_on", (0.95, 0.20, 0.14), glow=True) if on else m("dome", (0.46, 0.085, 0.06))
    b.drum(3.0, 4.0, 4.7, dark)
    b.drum(2.8, 4.7, 9.4, glass, light=15 if on else 0)
    b.drum(2.2, 9.4, 10.4, glass, light=15 if on else 0)
    b.drum(1.1, 10.4, 11.0, dark)
    return b


TILT = ("x", -45, (8, 8, 8))    # the box of tubes: made standing up, then its top is tipped to the front


def interceptor_stand(on, paints=None):
    """The lower half of the interceptor: four feet, a column on a base with a control box at the back, and a fork that holds the tubes. Its front is to the north."""
    b = Block(paints)
    m = b.m
    olive, metal, dark, black = m("paint", M.OLIVE), m("metal", M.GUNMETAL), m("plastic", M.DARK), m("rubber", M.BLACK)
    for x in (0.6, 12.0):
        for z in (0.6, 12.0): b.box(x, 0, z, x + 3.4, 0.8, z + 3.4, black)
    b.box(1.2, 0.8, 1.2, 14.8, 2.4, 14.8, olive, top=dark)
    for x in (1.6, 13.0):
        for z in (1.6, 13.0): b.box(x, 2.4, z, x + 1.4, 2.8, z + 1.4, m("metal", M.GREY), bottom=None)
    b.box(3.4, 1.0, 0.9, 12.6, 2.2, 1.2, m("hazard"), back=None)
    b.drum(4.4, 2.4, 3.4, metal)
    b.drum(3.2, 3.4, 9.0, olive)
    b.drum(3.8, 9.0, 9.8, m("ribs", M.DARK))
    # The fork.
    b.box(0.8, 9.8, 5.4, 15.2, 12.0, 10.6, olive)
    for x in (0.8, 13.6): b.box(x, 12.0, 5.4, x + 1.6, 16, 10.6, olive, top=None, bottom=None)
    # The control box, its lamp and the cable up to the tubes.
    b.box(4.2, 2.4, 11.3, 11.8, 7.6, 14.3, dark, back=m("panel", M.GUNMETAL), bottom=None)
    b.box(5.0, 7.6, 11.9, 11.0, 7.9, 13.7, metal, bottom=None)
    lamp(b, 5.4, 7.9, 12.4, 6.2, 8.5, 13.2, M.LED_RED, on, bottom=None)
    lamp(b, 9.8, 7.9, 12.4, 10.6, 8.3, 13.2, M.LED_GREEN, True, bottom=None)
    b.box(7.5, 7.9, 11.5, 8.5, 9.9, 12.5, black, bottom=None)
    b.box(7.5, 9.9, 10.4, 8.5, 10.9, 12.5, black)
    return b


def interceptor_tubes(missiles, paints=None):
    """The upper half: the ends of the fork, and between them a box of four tubes, tipped to the front, with the noses of the missiles in it."""
    b = Block(paints)
    m = b.m
    olive, metal, black = m("paint", M.OLIVE), m("metal", M.GUNMETAL), m("gloss", (0.05, 0.052, 0.058))
    for x, out in ((0.8, 0.4), (13.6, 15.2)):
        b.box(x, 0, 5.4, x + 1.6, 10.2, 10.6, olive, bottom=None)
        b.box(out, 6.4, 6.4, out + 0.4, 9.6, 9.6, metal)    # the bolt it turns on
    a, z = 2.6, 13.4
    b.box(a, 0.4, a, z, 14.4, z, olive, TILT, top=black, bottom=m("grille", M.GUNMETAL))
    for y, h, mat in ((2.2, 1.0, metal), (9.6, 1.0, metal), (12.2, 1.4, m("hazard"))):
        b.box(a - 0.2, y, a - 0.2, z + 0.2, y + h, z + 0.2, mat, TILT)
    # The front ends of the tubes: a frame and a cross in it, which leaves four openings.
    t, c = 0.8, 0.6
    b.box(a, 14.4, a, z, 15.6, a + t, olive, TILT, bottom=None)
    b.box(a, 14.4, z - t, z, 15.6, z, olive, TILT, bottom=None)
    for x in (a, z - t): b.box(x, 14.4, a + t, x + t, 15.6, z - t, olive, TILT, bottom=None, front=None, back=None)
    b.box(8 - c, 14.4, a + t, 8 + c, 15.5, z - t, metal, TILT, bottom=None, front=None, back=None)
    for x0, x1 in ((a + t, 8 - c), (8 + c, z - t)): b.box(x0, 14.4, 8 - c, x1, 15.5, 8 + c, metal, TILT, bottom=None, left=None, right=None)
    # The upper two are loaded first. Tipped, the back of the box is its upper side.
    middle = (a + t + 8 - c) / 2
    for i in range(missiles):
        x, w = middle if i % 2 else 16 - middle, 16 - middle if i < 2 else middle
        for r, y0, y1, color in ((1.5, 14.4, 15.4, M.WHITE), (1.1, 15.4, 16.3, M.RED), (0.6, 16.3, 17.0, M.RED)):
            b.box(x - r, y0, w - r, x + r, y1, w + r, m("paint", color), TILT, bottom=None)
    return b


def interceptor_item(paints):
    """Both halves with all four missiles, half a block lower, so that the item's middle is the block's."""
    b = Block(paints)
    for half, up in ((interceptor_stand(False, paints), -8), (interceptor_tubes(4, paints), 8)):
        for p, q, sides, turn, light in half.boxes:
            lift = lambda v: (v[0], v[1] + up, v[2])
            b.boxes.append((lift(p), lift(q), sides, turn and (turn[0], turn[1], lift(turn[2])), light))
    return b


def beacon(m):
    """
    The dome of an alarm that's on, a hair around the block model's: its eight sides one by one, from north to the east, as the game lights them up in turn.
    White, as the game gives them their colour. Around the block's middle.
    """
    glass = m("dome", (0.80, 0.80, 0.80), glow=True)
    s = drum([(4.7, 9.4, 2.84), (9.4, 10.4, 2.24)], glass, top=False, bottom=False)
    sides = {"side_%d" % i: Shape() for i in range(8)}
    for f in s.faces:
        if abs(f.n[1]) < 0.5: sides["side_%d" % (round(math.degrees(math.atan2(f.n[0], -f.n[2])) / 45) % 8)].faces.append(f)
    return sides
