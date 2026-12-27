"""Parts that several models use: motors, props, cameras, LiPos, antennas, plugs, legs."""
import math

from . import mats as M
from .paint import Mat, Sheet
from .shapes import Shape, bar, box, cube, cut, drum, join, octagon, plate, quad, sheet as surface


class Paints:
    """The materials of one model: m("carbon"), m("plastic", BLACK), m("board", seed=3). density: pixels per centimetre."""

    def __init__(self, density, back=None): self.sheet = Sheet(density, back)

    def __call__(self, name, color=(1.0, 1.0, 1.0), **more): return Mat(self.sheet, getattr(M, name), color, **more)


def table(points, t):
    """Reads a value from (share, value) pairs."""
    for (a, va), (b, vb) in zip(points, points[1:]):
        if t <= b: return va + (vb - va) * max(0.0, (t - a) / (b - a))
    return points[-1][1]


def bolt(m, x, y, z, size=0.42, up=True, color=M.GUNMETAL):
    """The head of a screw on a plate."""
    h, t = size / 2, 0.09
    return box(x - h, y if up else y - t, z - h, x + h, y + t if up else y, z + h, m("bolt", color), **{"bottom" if up else "top": None})


# ---------------------------------------------------------------- motors and props
class Motor:
    """
    A brushless motor standing at height y, 2 r wide and h high up to where the prop sits. The base stays, the bell turns: it's built around the motor's axis,
    with the prop's hub on it.
    """

    def __init__(self, m, y, r, h, prop_radius, color, fine=True, pitch=10.4, chord=1.5, hub=0.58):
        self.m, self.y, self.r, self.h, self.prop_radius, self.color, self.fine = m, y, r, h, prop_radius, color, fine
        self.pitch, self.chord, self.hub = pitch, chord, hub
        self.seat = y + h
        self.hub_h = 1.1 * hub

    def base(self):
        m, y, r = self.m, self.y, self.r
        if not self.fine: return Shape()
        return drum([(y, y + 0.15 * r, r * 0.96, m("metal", M.GUNMETAL)), (y + 0.15 * r, y + 0.40 * r, r * 0.80, m("coils"))], None, bottom=False, top=False)

    def bell(self):
        m, y, r, top, hub = self.m, self.y, self.r, self.seat, self.hub
        color = M.shade(self.color, 0.95)
        if not self.fine:
            s = drum([(y, top - 0.2 * r, r, m("bell", color))], None, bottom=False, top=m("metal", color))
            return s.add(box(-hub * 0.8, top - 0.2 * r, -hub * 0.8, hub * 0.8, top + 1.7 * hub, hub * 0.8, m("gloss", self.color), bottom=None))
        low, shoulder = y + 0.36 * r, top - 0.16 * r
        s = drum([(low, shoulder, r)], m("bell", color), top=False, bottom=m("steel", M.DARK))
        # Down between the spokes: the coils.
        s.add(surface(octagon(r * 0.93), shoulder - 0.13 * r, m("coils_top")))
        ring = plate(octagon(r), shoulder - 0.001, shoulder, m("metal", color), holes=[octagon(r * 0.86)], bottom=False)
        s.add(Shape([f for f in ring.faces if f.n[1] > 0.9]))
        inner = octagon(r * 0.86)
        for a, b in zip(inner, inner[1:] + inner[:1]):
            s.add(quad((b[0], shoulder, b[1]), (b[0], shoulder - 0.13 * r, b[1]), (a[0], shoulder - 0.13 * r, a[1]), (a[0], shoulder, a[1]), m("metal", M.shade(color, 0.6))))
        w = 0.13 * r
        for k in range(3):
            s.add(box(-r * 0.9, shoulder - 0.12 * r, -w, r * 0.9, shoulder + 0.05 * r, w, m("metal", color), left=None, right=None, bottom=None).turn("y", 60 * k + 15))
        s.add(drum([(shoulder, top, r * 0.42)], m("metal", color), bottom=False))
        # The prop's hub, the nut and the end of the shaft.
        s.add(drum([(top, top + self.hub_h, hub)], m("gloss", self.color), bottom=False))
        y1 = top + self.hub_h
        s.add(drum([(y1, y1 + 0.55 * hub, hub * 0.66)], m("metal", M.shade(color, 0.8)), bottom=False))
        return s.add(cube(hub * 0.52, 0.5 * hub, hub * 0.52, m("steel", M.STEEL), bottom=None).move(y=y1 + 0.78 * hub))

    def top(self): return self.seat + self.hub_h + 1.03 * self.hub

    def blade(self, keep=1.0):
        """The first of three blades, along +x, for a prop that turns counterclockwise seen from above. keep: the share of it that's left."""
        m, r, root = self.m, self.prop_radius, self.hub * 0.8
        chords = [(0.0, 0.62), (0.14, 0.72), (0.30, 0.95), (0.5, 1.0), (0.72, 0.90), (0.88, 0.72), (1.0, 0.46)]
        def width(t): return self.chord * table(chords, t)
        def angle(t): return math.degrees(math.atan(self.pitch / (2 * math.pi * max(t, 0.17) * r))) * 0.92
        y = self.seat + self.hub_h * 0.5
        s = Shape()
        splinter = 0.055 * r
        end = max(root + splinter, r * keep)
        cuts = [root, 0.24 * r, 0.42 * r, 0.60 * r, 0.78 * r, 0.92 * r, r] if self.fine else [root, 0.5 * r, r]
        for x0, x1 in zip(cuts, cuts[1:]):
            if x0 >= end - 0.05: break
            x1 = min(x1, end)
            t = (x0 + x1) / 2 / r
            w, a = width(t), angle(t)
            mat = m("blade", self.color, t0=round(x0 / r, 2), t1=round(x1 / r, 2))
            thick = 0.20 - 0.10 * t
            if not self.fine:
                p = quad((x0, 0, -w * 0.45), (x0, 0, w * 0.55), (x1, 0, w * 0.55), (x1, 0, -w * 0.45), mat)
                piece = join(p, quad((x1, 0, -w * 0.45), (x1, 0, w * 0.55), (x0, 0, w * 0.55), (x0, 0, -w * 0.45), mat))
            else:
                torn = m("torn", self.color) if x1 == end and keep < 1 else mat
                piece = box(x0, -thick / 2, -w * 0.45, x1, thick / 2, w * 0.55, mat, left=None if x0 == root else mat, right=torn)
            s.add(piece.turn("x", a))
        if self.fine and keep < 1:
            # A splinter that's still on.
            t = end / r
            w, a = width(t), angle(t)
            s.add(box(end, -0.05, -w * 0.45, end + splinter, 0.05, -w * 0.08, m("torn", self.color), left=None).turn("x", a))
        return s.move(y=y)


# Shares of a blade that can be left; the game picks the nearest one.
BROKEN = (1.0, 0.92, 0.82, 0.70, 0.58, 0.46, 0.34, 0.24, 0.15)


def heading(sx, sz): return math.degrees(math.atan2(sx, sz))


# ---------------------------------------------------------------- frame
def arm(m, sx, sz, reach, y0, y1, root, pad, start=1.2, fine=True):
    """One carbon arm from the middle of the frame out to its motor at (sx, sz) * reach. root: its width there; pad: half the width of the motor's place."""
    l = reach * math.sqrt(2)
    k = pad * math.tan(math.radians(22.5))
    if not fine:
        s = box(-k, y0, start, k, y1, l + pad * 0.7, m("carbon"), front=None)
        return s.turn("y", heading(sx, sz))
    end = [(a, l + b) for a, b in ((-k, -pad), (-pad, -k), (-pad, k), (-k, pad), (k, pad), (pad, k), (pad, -k), (k, -pad))]
    outline = [(-root / 2, start), (-root / 2, start + root * 1.1), (-k, start + root * 1.6)] + end + [(k, start + root * 1.6), (root / 2, start + root * 1.1), (root / 2, start)]
    return plate(outline, y0, y1, m("carbon", seed=1), m("layers")).turn("y", heading(sx, sz))


def motor_wires(m, sx, sz, r0, r1, y, w, ties=(), arm_w=1.2, arm_h=0.5):
    """The three wires of a motor lying on its arm from r0 to r1, held by cable ties."""
    s = Shape()
    for k in (-1, 0, 1): s.add(box(k * w / 3 - w * 0.14, y, r0, k * w / 3 + w * 0.14, y + w * 0.2, r1, m("rubber", M.BLACK), bottom=None))
    for r in ties:
        t = 0.05
        s.add(box(-arm_w / 2 - t, y - arm_h - t, r, arm_w / 2 + t, y + w * 0.2 + t, r + 0.22, m("plastic", M.DARK)), cube(0.24, 0.16, 0.30, m("plastic", M.DARK), bottom=None).move(arm_w * 0.3, y + w * 0.2 + t + 0.08, r + 0.11))
    return s.turn("y", heading(sx, sz))


def leg(m, sx, sz, reach, y0, y1, ground, arm_w, back=2.6, fine=True, k=1.0):
    """
    A printed leg on an arm (y0 to y1) in three pieces: a clamp around the arm, a strut down and out, and a rubber foot on the ground. The game makes the strut
    longer, and puts the foot lower, for a payload that wouldn't fit under the drone (DroneMesh.java). k: how thick it is, against the 5". From far away it's
    just the strut.
    """
    r = reach * math.sqrt(2) - back
    drop = y0 - ground
    out = 0.42 * drop
    mat = m("printed", M.BLACK)
    turned = lambda s: s.turn("y", heading(sx, sz))
    if not fine: return None, turned(bar([(0, y0, r), (0, ground, r + out)], 0.5 * k, 0.4 * k, mat, ends=False)), None
    clamp = box(-arm_w / 2 - 0.16 * k, y0 - 0.16 * k, r - 0.55 * k, arm_w / 2 + 0.16 * k, y1 + 0.2 * k, r + 0.55 * k, mat)
    strut = bar([(0, y0 - 0.1 * k, r), (0, y0 - 0.45 * drop, r + 0.30 * out), (0, ground + 0.2 * k, r + out)], 0.62 * k, 0.36 * k, mat, ends=False)
    clamp.add(box(-0.18 * k, y0 - 0.55 * k, r + 0.1 * k, 0.18 * k, y0 - 0.1 * k, r + 0.75 * k, mat, top=None))
    foot = box(-0.52 * k, ground, r + out - 0.42 * k, 0.52 * k, ground + 0.24 * k, r + out + 0.48 * k, m("rubber", M.DARK))
    return turned(clamp), turned(strut), turned(foot)


def standoff(m, x, z, y0, y1, color, r=0.23, fine=True):
    if fine: return drum([(y0, y1, r)], m("metal", color), top=False, bottom=False).move(x, 0, z)
    return box(x - r * 0.8, y0, z - r * 0.8, x + r * 0.8, y1, z + r * 0.8, m("metal", color), top=None, bottom=None)


def circuit(m, x0, y, z0, x1, z1, seed=1, **more):
    """A circuit board."""
    side = m("plastic", (0.10, 0.14, 0.12), rim=0)
    return box(x0, y, z0, x1, y + 0.14, z1, side, top=m("board", seed=seed, **more), bottom=m("board", seed=seed + 5, **more))


# ---------------------------------------------------------------- camera
def camera(m, k, fine=True):
    """An FPV camera, k wide, its middle at the origin, looking along -z."""
    shell = m("plastic", M.BLACK)
    if not fine:
        s = cube(k, k, k * 0.85, shell)
        return s.add(drum([(0, k * 0.62, k * 0.38)], shell, top=m("lens"), bottom=False).turn("x", -90).move(z=-k * 0.42))
    s = cube(k, k, k * 0.36, shell).move(z=-k * 0.22)
    s.add(cube(k * 0.86, k * 0.86, k * 0.5, m("metal", M.GUNMETAL), front=None).move(z=k * 0.21))
    s.add(cube(k * 0.6, k * 0.24, k * 0.1, m("plastic", M.WHITE), front=None).move(y=-k * 0.2, z=k * 0.5))
    barrel = drum([(0, k * 0.14, k * 0.40), (k * 0.14, k * 0.40, k * 0.33, m("ribs", M.DARK)), (k * 0.40, k * 0.66, k * 0.40)], shell, top=m("lens"), bottom=False)
    return s.add(barrel.turn("x", -90).move(z=-k * 0.40))


# ---------------------------------------------------------------- power
def xt(m, w=1.55, h=0.8, d=1.5, fine=True):
    """An XT60 (or, smaller, XT30) plug, its middle at the origin, the wires at +z."""
    mat = m("plastic", M.YELLOW)
    if not fine: return cube(w, h, d, mat)
    s = box(-w / 2, -h / 2, -d / 2, w / 2, h / 2, d * 0.12, mat, front=m("plug"))
    s.add(box(-w * 0.44, -h * 0.40, d * 0.12, w * 0.44, h * 0.40, d * 0.30, mat, front=None))
    for x in (-w * 0.24, w * 0.24): s.add(box(x - h * 0.24, -h * 0.24, d * 0.30, x + h * 0.24, h * 0.24, d / 2, m("metal", M.BRASS), front=None))
    return s


def lead(m, points, w, color): return bar(points, w, w, m("rubber", color), ends=False)


def lipo(m, frame, w, h, l, cells, mah, fine=True):
    """A pack lying along z, its middle at the origin: cells in a printed wrap. Its colour is at the back, its number of cells at the front."""
    X, Y, Z = w / 2, h / 2, l / 2
    c = min(0.24, 0.08 * min(w, h)) if fine else 0
    a = m("lipo", M.FRAME[frame], cells=cells, mah=mah, fine=1.12)
    b = a.but(flip=1)
    s = join(quad((-X + c, Y, Z), (X - c, Y, Z), (X - c, Y, -Z), (-X + c, Y, -Z), a),
             quad((X, Y - c, Z), (X, -Y + c, Z), (X, -Y + c, -Z), (X, Y - c, -Z), a), quad((-X, Y - c, -Z), (-X, -Y + c, -Z), (-X, -Y + c, Z), (-X, Y - c, Z), b),
             quad((X - c, -Y, Z), (-X + c, -Y, Z), (-X + c, -Y, -Z), (X - c, -Y, -Z), a))
    if fine:
        s.add(quad((X - c, Y, Z), (X, Y - c, Z), (X, Y - c, -Z), (X - c, Y, -Z), a), quad((-X + c, Y, -Z), (-X, Y - c, -Z), (-X, Y - c, Z), (-X + c, Y, Z), b),
              quad((X, -Y + c, Z), (X - c, -Y, Z), (X - c, -Y, -Z), (X, -Y + c, -Z), a), quad((-X, -Y + c, -Z), (-X + c, -Y, -Z), (-X + c, -Y, Z), (-X, -Y + c, Z), b))
    end = m("cells")
    ring = cut(w, h, c) if fine else [(-X, Y), (X, Y), (X, -Y), (-X, -Y)]
    s.add(surface(ring, 0, end).turn("x", 90).move(z=Z), surface(ring, 0, end).turn("x", -90).move(z=-Z))
    return s


def strap(m, half, y0, y1, z, width, color=M.DARK, fine=True):
    """A strap around something: from y0 to y1, `half` to each side, its middle at z."""
    t, mat, z0, z1 = 0.1, m("fabric", color), z - width / 2, z + width / 2
    s = join(box(-half, y1 - t, z0, half, y1, z1, mat, bottom=None, top=mat.but(turn=True)),
             box(half - t, y0 + t, z0, half, y1 - t, z1, mat, left=None, top=None, bottom=None), box(-half, y0 + t, z0, -half + t, y1 - t, z1, mat, right=None, top=None, bottom=None))
    if fine:
        s.add(box(-half, y0, z0, half, y0 + t, z1, mat, top=None))
    return s


# ---------------------------------------------------------------- antennas
def antenna(m, kind, fine=True):
    """Video antennas standing along +y, foot at the origin: the 3" whip, the 5.8 GHz lollipop, a stubby one for 1 W, a long 1.3 GHz whip."""
    black, dark = m("rubber", M.BLACK), m("plastic", M.DARK)
    if kind == "25mw":
        return join(box(-0.07, 0, -0.07, 0.07, 1.9, 0.07, black, bottom=None), box(-0.12, 1.9, -0.12, 0.12, 3.5, 0.12, dark))
    if kind == "400mw":
        s = box(-0.12, 0, -0.12, 0.12, 2.5, 0.12, black, bottom=None, top=None)
        if not fine: return s.add(box(-0.65, 2.5, -0.65, 0.65, 3.6, 0.65, dark))
        return s.add(drum([(2.4, 2.58, 0.50), (2.58, 3.42, 0.74), (3.42, 3.6, 0.52)], dark))
    if not fine:
        return box(-0.35, 0, -0.35, 0.35, 4.0, 0.35, black, bottom=None) if kind == "1w" else join(box(-0.35, 0, -0.35, 0.35, 3.0, 0.35, black, bottom=None), box(-0.2, 3.0, -0.2, 0.2, 11.8, 0.2, black, bottom=None))
    s = drum([(0, 0.55, 0.32, m("metal", M.BRASS))], None, bottom=False)
    if kind == "1w": return s.add(drum([(0.55, 0.8, 0.36, m("ribs", M.DARK)), (0.8, 3.7, 0.44), (3.7, 4.0, 0.30)], black, bottom=False))
    s.add(drum([(0.55, 0.9, 0.36, m("ribs", M.DARK)), (0.9, 2.6, 0.44), (2.6, 3.0, 0.32)], black, bottom=False))
    return s.add(box(-0.2, 3.0, -0.2, 0.2, 11.3, 0.2, black, bottom=None), box(-0.27, 11.3, -0.27, 0.27, 11.8, 0.27, dark))


def spool(m, fine=True):
    """
    A spool of glass fiber lying along +z, for a 5": its plates, the windings between them, and the guide the fiber runs out of. It reaches 2.2 to the sides
    (entity/DroneHitboxes.java, SPOOL_WIDE) and is 5 long.
    """
    dark, glass = m("plastic", M.DARK), m("windings", (0.72, 0.80, 0.84))
    if not fine: return drum([(0, 0.35, 2.2), (0.35, 3.3, 1.75, glass), (3.3, 3.65, 2.2), (3.65, 5.0, 0.9)], dark).turn("x", 90)
    s = drum([(0, 0.3, 2.2), (0.3, 0.4, 1.95, m("metal", M.GUNMETAL)), (0.4, 3.25, 1.78, glass), (3.25, 3.35, 1.95, m("metal", M.GUNMETAL)), (3.35, 3.65, 2.2), (3.65, 4.3, 1.35, m("ribs", M.DARK)), (4.3, 4.85, 0.8), (4.85, 5.0, 0.35, m("metal", M.BRASS))], dark)
    s = s.turn("x", 90)
    # The bracket it hangs in, and the first bit of fiber.
    for x in (-0.9, 0.9): s.add(box(x - 0.2, -0.45, -0.6, x + 0.2, 0.45, 0.02, m("printed", M.BLACK)))
    return s.add(bar([(0, 0, 4.95), (0, -0.15, 5.9), (0.1, -0.7, 7.2)], 0.08, 0.08, glass, ends=False))
