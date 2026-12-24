"""
The shapes the models are built from, in the style of detailed Blockbench models: boxes, plates with corners cut at 45 degrees, eight-sided "round" parts,
and wires and prop blades made of short pieces. Every side is flat and has its own piece of texture.

Everything is in centimetres: x to the right, y up, z to the back (a drone's nose points to -z). Faces have three or four corners, counterclockwise seen
from outside.
"""
import math

EPS = 1e-9


def add(a, b): return (a[0] + b[0], a[1] + b[1], a[2] + b[2])
def sub(a, b): return (a[0] - b[0], a[1] - b[1], a[2] - b[2])
def mul(a, k): return (a[0] * k, a[1] * k, a[2] * k)
def dot(a, b): return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def length(a): return math.sqrt(dot(a, a))


def unit(a, fallback=(0.0, 1.0, 0.0)):
    n = length(a)
    return mul(a, 1 / n) if n > EPS else fallback


class Face:
    """One flat side: its corners, where they are on its piece of texture (0..1 from the left and top), and its shade per corner (1 = unshaded)."""
    __slots__ = ("p", "uv", "piece", "n", "c")

    def __init__(self, p, uv, piece, c=None):
        self.p, self.uv, self.piece, self.c = p, uv, piece, c or [1.0] * len(p)
        self.n = unit(self.area())

    def area(self):
        """Its direction, twice as long as its area."""
        p = self.p
        if len(p) == 3: return cross(sub(p[1], p[0]), sub(p[2], p[0]))
        return cross(sub(p[2], p[0]), sub(p[3], p[1]))


class Shape:
    """Faces that belong together. The methods that move it return a new one."""

    def __init__(self, faces=None):
        self.faces = faces if faces is not None else []

    def add(self, *others):
        for o in others: self.faces.extend(o.faces)
        return self

    def map(self, point, flip=False):
        out = []
        for f in self.faces:
            p, uv, c = [point(q) for q in f.p], list(f.uv), list(f.c)
            if flip:
                p.reverse()
                uv.reverse()
                c.reverse()
            out.append(Face(p, uv, f.piece, c))
        return Shape(out)

    def move(self, x=0.0, y=0.0, z=0.0):
        return self.map(lambda p: (p[0] + x, p[1] + y, p[2] + z))

    def turn(self, axis, degrees):
        """Around the x, y or z axis, counterclockwise looking at the origin from the axis' positive end."""
        a = math.radians(degrees)
        c, s = math.cos(a), math.sin(a)
        if axis == "x": return self.map(lambda p: (p[0], p[1] * c - p[2] * s, p[1] * s + p[2] * c))
        if axis == "y": return self.map(lambda p: (p[0] * c + p[2] * s, p[1], p[2] * c - p[0] * s))
        return self.map(lambda p: (p[0] * c - p[1] * s, p[0] * s + p[1] * c, p[2]))

    def scale(self, x, y=None, z=None):
        if y is None: y = z = x
        return self.map(lambda p: (p[0] * x, p[1] * y, p[2] * z), x * y * z < 0)

    def mirror(self, axis="x"):
        return self.scale(*(-1 if a == axis else 1 for a in "xyz"))

    def bounds(self):
        ps = [p for f in self.faces for p in f.p]
        return tuple(min(p[i] for p in ps) for i in range(3)) + tuple(max(p[i] for p in ps) for i in range(3))


def key(p):
    return (round(p[0] * 2000), round(p[1] * 2000), round(p[2] * 2000))


def join(*shapes):
    out = Shape()
    for s in shapes: out.add(s)
    return out


# ---------------------------------------------------------------- texture
def lay(mat, w, h):
    """A piece of texture for a side of this size (cm), and a function from a place on the side (0..1) to one on the piece."""
    if mat.turn: return mat.piece(h, w), lambda u, v: (v, 1 - u)
    return mat.piece(w, h), lambda u, v: (u, v)


# ---------------------------------------------------------------- shapes
def quad(a, b, c, d, mat):
    """A flat side: top left, bottom left, bottom right, top right as seen from its front."""
    piece, at = lay(mat, (length(sub(d, a)) + length(sub(c, b))) / 2, (length(sub(b, a)) + length(sub(c, d))) / 2)
    return Shape([Face([a, b, c, d], [at(0, 0), at(0, 1), at(1, 1), at(1, 0)], piece)])


SIDES = ("right", "left", "top", "bottom", "back", "front")


def box(x0, y0, z0, x1, y1, z1, mat, **mats):
    """
    A box from one corner to the other. `mats` gives sides (right, left, top, bottom, back, front) their own material; None leaves one out. Textures stand
    upright on the sides; on top and bottom their top edge is at the front (-z).
    """
    corners = {
        "right": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
        "left": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
        "top": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
        "bottom": [(x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y0, z0)],
        "back": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
        "front": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
    }
    return join(*(quad(*corners[side], mats.get(side, mat)) for side in SIDES if mats.get(side, mat) is not None))


def cube(w, h, d, mat, **mats):
    """A box around the origin."""
    return box(-w / 2, -h / 2, -d / 2, w / 2, h / 2, d / 2, mat, **mats)


def octagon(r, x=0.0, z=0.0):
    """Corners (x, z), counterclockwise seen from above, of an eight-sided outline that's 2 r wide from flat side to flat side."""
    k = r * math.tan(math.radians(22.5))
    return [(x + a, z + b) for a, b in ((-k, r), (k, r), (r, k), (r, -k), (k, -r), (-k, -r), (-r, -k), (-r, k))]


def cut(w, d, c, x=0.0, z=0.0):
    """A w x d rectangle with its corners cut off at 45 degrees, c along each side."""
    a, b = w / 2, d / 2
    return [(x + p, z + q) for p, q in ((-a + c, b), (a - c, b), (a, b - c), (a, -b + c), (a - c, -b), (-a + c, -b), (-a, -b + c), (-a, b - c))]


def drum(steps, mat, top=None, bottom=None, sides=octagon):
    """
    An eight-sided part around the y axis: steps of (y0, y1, r) or (y0, y1, r, material) from the bottom up. `top` and `bottom` give the ends their
    own material (False: open).
    """
    s = Shape()
    for i, step in enumerate(steps):
        y0, y1, r = step[:3]
        m = step[3] if len(step) > 3 else mat
        ring = sides(r)
        for a, b in zip(ring, ring[1:] + ring[:1]):
            s.add(quad((a[0], y1, a[1]), (a[0], y0, a[1]), (b[0], y0, b[1]), (b[0], y1, b[1]), m))
        above = steps[i + 1][2] if i + 1 < len(steps) else 0
        below = steps[i - 1][2] if i > 0 else 0
        last, first = i + 1 == len(steps), i == 0
        if above < r and not (last and top is False): s.add(sheet(ring, y1, (top or m) if last else m))
        if below < r and not (first and bottom is False): s.add(sheet(ring, y0, (bottom or m) if first else m, up=False))
    return s


def sheet(outline, y, mat, up=True, holes=()):
    """A flat surface with this outline of (x, z) points. One piece of texture lies over all of it, its top edge at the front (-z)."""
    loops = [_ccw(outline)] + [_ccw(h)[::-1] for h in holes]
    points = [p for l in loops for p in l]
    starts, n = [], 0
    for l in loops:
        starts.append(n)
        n += len(l)
    x0, x1, z0, z1 = min(p[0] for p in points), max(p[0] for p in points), min(p[1] for p in points), max(p[1] for p in points)
    piece, at = lay(mat, x1 - x0, z1 - z0)
    flat = [(p[0], -p[1]) for p in points]
    s = Shape()
    eight = [(0, 1, 2, 3), (0, 3, 4, 7), (4, 5, 6, 7)]     # what all eight-sided outlines come down to
    for t in eight if len(points) == 8 and not holes else quads(triangulate(flat, starts[1:]), flat):
        t = t if up else t[::-1]
        def u(i): return (points[i][0] - x0) / (x1 - x0) if up else (x1 - points[i][0]) / (x1 - x0)
        s.faces.append(Face([(points[i][0], y, points[i][1]) for i in t], [at(u(i), (points[i][1] - z0) / (z1 - z0)) for i in t], piece))
    return s


def plate(outline, y0, y1, mat, edge=None, holes=(), top=True, bottom=True):
    """A flat part cut out along an outline of (x, z) points, with holes."""
    s = Shape()
    if top: s.add(sheet(outline, y1, mat if top is True else top, True, holes))
    if bottom: s.add(sheet(outline, y0, mat if bottom is True else bottom, False, holes))
    for l in [_ccw(outline)] + [_ccw(h)[::-1] for h in holes]:
        for a, b in zip(l, l[1:] + l[:1]):
            s.add(quad((a[0], y1, a[1]), (a[0], y0, a[1]), (b[0], y0, b[1]), (b[0], y1, b[1]), edge or mat))
    return s


def bar(path, w, h, mat, ends=True, up=(0.0, 1.0, 0.0), end_mat=None):
    """A wire, strap or strut with a square section, w wide and h high, along a path of points: one straight piece per step."""
    rings = []
    side = None
    for i, p in enumerate(path):
        into = unit(sub(p, path[i - 1])) if i else None
        out = unit(sub(path[i + 1], p)) if i + 1 < len(path) else None
        ahead = unit(add(into, out)) if into and out else into or out
        across = cross(ahead, up) if side is None else sub(side, mul(ahead, dot(side, ahead)))
        if length(across) < 1e-6: across = cross(ahead, (0.0, 0.0, 1.0))
        side = unit(across)
        top = cross(side, ahead)
        # At a bend the section is cut at half the angle, so it has to be a little higher or wider there.
        k = 1 / max(0.5, dot(ahead, out or into))
        bend = unit(sub(out, into), (0, 0, 0)) if into and out else (0, 0, 0)
        ks, kt = 1 + (k - 1) * abs(dot(bend, side)), 1 + (k - 1) * abs(dot(bend, top))
        rings.append([add(p, add(mul(side, x * w / 2 * ks), mul(top, y * h / 2 * kt))) for x, y in ((1, 1), (-1, 1), (-1, -1), (1, -1))])
    s = Shape()
    for a, b in zip(rings, rings[1:]):
        for k in range(4):
            j = (k + 1) % 4
            f = quad(b[k], a[k], a[j], b[j], mat)
            if dot(f.faces[0].n, sub(mul(add(a[k], a[j]), 0.5), mul(add(add(a[0], a[1]), add(a[2], a[3])), 0.25))) < 0: f = quad(b[j], a[j], a[k], b[k], mat)
            s.add(f)
    if ends:
        m = end_mat or mat
        for ring, away in ((rings[0], sub(path[0], path[1])), (rings[-1], sub(path[-1], path[-2]))):
            f = quad(ring[0], ring[1], ring[2], ring[3], m)
            s.add(f if dot(f.faces[0].n, away) > 0 else quad(ring[1], ring[0], ring[3], ring[2], m))
    return s


def aim(shape, at, direction):
    """Turns something that stands along +y so that it points in a direction, and puts its foot at a point."""
    d = unit(direction)
    tilt = math.degrees(math.acos(max(-1, min(1, d[1]))))
    return shape.turn("x", tilt).turn("y", math.degrees(math.atan2(d[0], d[2]))).move(*at)


# ---------------------------------------------------------------- outlines
def _area(loop):
    return sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(loop, loop[1:] + loop[:1])) / 2


def _ccw(loop):
    """Counterclockwise seen from above: x to the right, z towards us."""
    loop = [tuple(p) for p in loop]
    return loop if _area(loop) < 0 else loop[::-1]


def triangulate(points, hole_starts=()):
    """Triangles (as indices) that fill a flat outline of (x, y) points, counterclockwise, with holes (clockwise) after it."""
    bounds = [0, *hole_starts, len(points)]
    loops = [list(range(a, b)) for a, b in zip(bounds, bounds[1:])]
    outer = loops[0]
    if _area([points[i] for i in outer]) < 0: outer = outer[::-1]
    # Cut from each hole to the outline, so that it's one loop.
    for hole in sorted(loops[1:], key=lambda h: -max(points[i][0] for i in h)):
        if _area([points[i] for i in hole]) > 0: hole = hole[::-1]
        h = max(range(len(hole)), key=lambda k: points[hole[k]][0])
        best = None
        for k, i in enumerate(outer):
            d = math.dist(points[i], points[hole[h]])
            if (best is None or d < best[0]) and _clear(points, outer, loops[1:], points[i], points[hole[h]]): best = (d, k)
        k = best[1] if best else 0
        outer = outer[:k + 1] + hole[h:] + hole[:h + 1] + outer[k:]
    out = []
    loop = outer
    while len(loop) > 3:
        best = None
        for k in range(len(loop)):
            a, b, c = loop[k - 1], loop[k], loop[(k + 1) % len(loop)]
            pa, pb, pc = points[a], points[b], points[c]
            turn = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pb[1] - pa[1]) * (pc[0] - pa[0])
            if turn <= 1e-10: continue
            if any(_inside(points[i], pa, pb, pc) for i in loop if points[i] not in (pa, pb, pc)): continue
            # The ear with the best shape: twice its area for its longest side.
            shape = turn / max(math.dist(pa, pb), math.dist(pb, pc), math.dist(pc, pa)) ** 2
            if best is None or shape > best[0]: best = (shape, k)
        if best is None: break
        k = best[1]
        out.append((loop[k - 1], loop[k], loop[(k + 1) % len(loop)]))
        loop = loop[:k] + loop[k + 1:]
    if len(loop) == 3: out.append(tuple(loop))
    return [t for t in out if len({points[i] for i in t}) == 3]


def _clear(points, outer, holes, a, b):
    for loop in [outer, *holes]:
        for k in range(len(loop)):
            c, d = points[loop[k]], points[loop[(k + 1) % len(loop)]]
            if c in (a, b) or d in (a, b): continue
            def side(p, q, r): return (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])
            if side(a, b, c) * side(a, b, d) < 0 and side(c, d, a) * side(c, d, b) < 0: return False
    return True


def _inside(p, a, b, c):
    def side(q, r): return (r[0] - q[0]) * (p[1] - q[1]) - (r[1] - q[1]) * (p[0] - q[0])
    return side(a, b) >= -1e-12 and side(b, c) >= -1e-12 and side(c, a) >= -1e-12


def quads(tris, points):
    """Joins triangles in pairs where that makes a proper four-cornered face: Minecraft draws a triangle as a whole face too."""
    edges = {}
    for t, tri in enumerate(tris):
        for k in range(3): edges[(tri[k], tri[(k + 1) % 3])] = (t, k)
    pairs = []
    for t, tri in enumerate(tris):
        for k in range(3):
            a, b, c = tri[k], tri[(k + 1) % 3], tri[(k + 2) % 3]
            other = edges.get((b, a))
            if other is None or other[0] <= t: continue
            d = tris[other[0]][(other[1] + 2) % 3]
            corners = [points[i] for i in (a, d, b, c)]
            turns = []
            for i in range(4):
                p, q, r = corners[i - 1], corners[i], corners[(i + 1) % 4]
                l = math.dist(p, q) * math.dist(q, r) or 1
                turns.append(((q[0] - p[0]) * (r[1] - q[1]) - (q[1] - p[1]) * (r[0] - q[0])) / l)
            if min(turns) > 0.02: pairs.append((-min(turns), t, other[0], (a, d, b, c)))
    used, out = set(), []
    for _, t, o, face in sorted(pairs):
        if t in used or o in used: continue
        used |= {t, o}
        out.append(face)
    return out + [tri for t, tri in enumerate(tris) if t not in used]
