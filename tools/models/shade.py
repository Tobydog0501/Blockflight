"""
Light on the models: a light shadow in their corners, worked out once and stored in the models' colours, and a small renderer for the pictures in the
inventory's slots.
"""
import math
from multiprocessing import Pool

from .shapes import add, cross, dot, mul, sub, unit


class Tracer:
    """Finds out whether anything is in the way of a line, with the triangles sorted into a tree of boxes."""

    LEAF = 4

    def __init__(self, faces):
        self.tris = []
        for f in faces:
            for i in range(1, len(f.p) - 1):
                a, b, c = f.p[0], f.p[i], f.p[i + 1]
                self.tris.append((a, sub(b, a), sub(c, a), tuple(map(min, a, b, c)), tuple(map(max, a, b, c))))
        self.nodes = []
        if self.tris: self._build(list(range(len(self.tris))))

    def _build(self, ids):
        t = self.tris
        lo = tuple(min(t[i][3][k] for i in ids) - 1e-6 for k in range(3))
        hi = tuple(max(t[i][4][k] for i in ids) + 1e-6 for k in range(3))
        me = len(self.nodes)
        self.nodes.append(None)
        if len(ids) <= self.LEAF:
            self.nodes[me] = (lo, hi, [t[i][:3] for i in ids], 0)
        else:
            k = max(range(3), key=lambda k: hi[k] - lo[k])
            ids.sort(key=lambda i: t[i][3][k] + t[i][4][k])
            half = len(ids) // 2
            self._build(ids[:half])
            right = len(self.nodes)
            self._build(ids[half:])
            self.nodes[me] = (lo, hi, None, right)
        return me

    def blocked(self, o, d, far):
        if not self.nodes: return False
        ox, oy, oz = o
        dx, dy, dz = d
        ix = 1 / dx if abs(dx) > 1e-9 else 1e9
        iy = 1 / dy if abs(dy) > 1e-9 else 1e9
        iz = 1 / dz if abs(dz) > 1e-9 else 1e9
        nodes = self.nodes
        stack = [0]
        while stack:
            n = stack.pop()
            lo, hi, tris, right = nodes[n]
            t0, t1 = (lo[0] - ox) * ix, (hi[0] - ox) * ix
            if t0 > t1: t0, t1 = t1, t0
            a, b = (lo[1] - oy) * iy, (hi[1] - oy) * iy
            if a > b: a, b = b, a
            if a > t0: t0 = a
            if b < t1: t1 = b
            a, b = (lo[2] - oz) * iz, (hi[2] - oz) * iz
            if a > b: a, b = b, a
            if a > t0: t0 = a
            if b < t1: t1 = b
            if t0 > t1 or t1 < 0 or t0 > far: continue
            if tris is None:
                stack.append(right)
                stack.append(n + 1)
                continue
            for (vx, vy, vz), (e1x, e1y, e1z), (e2x, e2y, e2z) in tris:
                px, py, pz = dy * e2z - dz * e2y, dz * e2x - dx * e2z, dx * e2y - dy * e2x
                det = e1x * px + e1y * py + e1z * pz
                if -1e-12 < det < 1e-12: continue
                inv = 1 / det
                tx, ty, tz = ox - vx, oy - vy, oz - vz
                u = (tx * px + ty * py + tz * pz) * inv
                if u < 0 or u > 1: continue
                qx, qy, qz = ty * e1z - tz * e1y, tz * e1x - tx * e1z, tx * e1y - ty * e1x
                v = (dx * qx + dy * qy + dz * qz) * inv
                if v < 0 or u + v > 1: continue
                t = (e2x * qx + e2y * qy + e2z * qz) * inv
                if 1e-4 < t < far: return True
        return False


def _directions(n):
    golden = math.pi * (3 - math.sqrt(5))
    out = []
    for i in range(n):
        y = 1 - 2 * (i + 0.5) / n
        r = math.sqrt(1 - y * y)
        out.append((r * math.cos(golden * i), y, r * math.sin(golden * i)))
    return out


DIRS = _directions(72)
_job = None


def _light(points):
    tracer, reach = _job
    out = []
    for p, n in points:
        o = add(p, mul(n, 0.015))
        got = total = 0.0
        for d in DIRS:
            c = dot(n, d)
            if c < 0.08: continue
            total += c
            if not tracer.blocked(o, d, reach): got += c
        out.append(got / total if total else 1.0)
    return out


def bake(faces, others=(), reach=3.0, strength=0.55, inset=0.12, pool=None):
    """
    Gives every corner of the faces its shade: darker the less it sees of its surroundings within `reach` cm. `others` are faces that also cast shadows on
    them but are drawn separately. The light is taken a little inside the corner, as the corner itself often touches the next part.
    """
    global _job
    _job = (Tracer(list(faces) + list(others)), reach)
    points = []
    for f in faces:
        k = 1 / len(f.p)
        middle = (sum(p[0] for p in f.p) * k, sum(p[1] for p in f.p) * k, sum(p[2] for p in f.p) * k)
        for p in f.p: points.append((add(p, mul(sub(middle, p), inset)), f.n))
    if pool == 1 or len(points) < 200:
        light = _light(points)
    else:
        step = max(20, len(points) // 48)
        with Pool() as workers: light = [v for part in workers.map(_light, [points[i:i + step] for i in range(0, len(points), step)]) for v in part]
    light = iter(light)
    for f in faces:
        f.c = [1.0 if f.piece.mat.glow else 1 - strength * (1 - v ** 0.8) for _, v in zip(f.p, light)]
    return faces


# ---------------------------------------------------------------- pictures
class Camera:
    """Looks from one point at another. fov: degrees from top to bottom."""

    def __init__(self, eye, at, fov=30.0, up=(0.0, 1.0, 0.0)):
        self.eye = eye
        self.back = unit(sub(eye, at))
        self.right = unit(cross(up, self.back))
        self.up = cross(self.back, self.right)
        self.zoom = 1 / math.tan(math.radians(fov) / 2)

    def see(self, p):
        q = sub(p, self.eye)
        return dot(q, self.right), dot(q, self.up), -dot(q, self.back)


def frame(faces, direction, fov=24.0, margin=0.04, aspect=1.0, up=(0.0, 1.0, 0.0)):
    """A camera that has all of the faces in the picture, seen from this direction."""
    points = [p for f in faces for p in f.p]
    lo = [min(p[k] for p in points) for k in range(3)]
    hi = [max(p[k] for p in points) for k in range(3)]
    at = tuple((a + b) / 2 for a, b in zip(lo, hi))
    far = math.dist(lo, hi) / 2 / math.sin(math.radians(fov) / 2)
    d = unit(direction)
    for _ in range(6):
        cam = Camera(add(at, mul(d, far)), at, fov, up)
        xs, ys = [], []
        for p in points:
            x, y, z = cam.see(p)
            xs.append(x / z * cam.zoom / aspect)
            ys.append(y / z * cam.zoom)
        mx, my = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
        at = add(at, add(mul(cam.right, mx * far / cam.zoom * aspect), mul(cam.up, my * far / cam.zoom)))
        size = max(max(xs) - min(xs), max(ys) - min(ys)) / 2
        far *= size / (1 - margin) * 0.999 + 0.001
    return Camera(add(at, mul(d, far)), at, fov, up)


# The lights Minecraft has in the world: two from above, and some from everywhere.
GAME_LIGHTS = (unit((0.2, 1.0, -0.7)), unit((-0.2, 1.0, 0.7)))


def render(faces, w, h, cam, ss=2, studio=True, background=None):
    """
    Draws the faces (with their baked colours): rows of RGBA bytes. studio: lit like a product photo, with reflections, for the slots; else about as the game
    draws them.
    """
    W, H = w * ss, h * ss
    size = W * H
    depth = [1e30] * size
    owner = [None] * size
    half_w, half_h, zoom = W / 2, H / 2, cam.zoom * H / 2
    for f in faces:
        seen = [cam.see(p) for p in f.p]
        if min(q[2] for q in seen) < 0.1: continue
        flat = [(half_w + x / z * zoom, half_h - y / z * zoom, 1 / z) for x, y, z in seen]
        for i in range(1, len(flat) - 1):
            a, b, c = flat[0], flat[i], flat[i + 1]
            area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
            if area >= -1e-9: continue  # seen from behind
            y0, y1 = max(0, math.ceil(min(a[1], b[1], c[1]) - 0.5)), min(H - 1, math.floor(max(a[1], b[1], c[1]) - 0.5))
            inv = 1 / area
            edges = ((a, b), (b, c), (c, a))
            for y in range(y0, y1 + 1):
                yy = y + 0.5
                x0, x1 = 1e9, -1e9
                for p, q in edges:
                    if (p[1] <= yy) != (q[1] <= yy):
                        x = p[0] + (yy - p[1]) * (q[0] - p[0]) / (q[1] - p[1])
                        if x < x0: x0 = x
                        if x > x1: x1 = x
                if x0 > x1: continue
                first, last = max(0, math.ceil(x0 - 0.5)), min(W - 1, math.floor(x1 - 0.5))
                for x in range(first, last + 1):
                    xx = x + 0.5
                    wb = ((xx - a[0]) * (c[1] - a[1]) - (yy - a[1]) * (c[0] - a[0])) * inv
                    wc = ((b[0] - a[0]) * (yy - a[1]) - (b[1] - a[1]) * (xx - a[0])) * inv
                    wa = 1 - wb - wc
                    z = wa * a[2] + wb * b[2] + wc * c[2]
                    k = y * W + x
                    if -z < depth[k]:
                        depth[k] = -z
                        owner[k] = (f, i, wa * a[2] / z, wb * b[2] / z, wc * c[2] / z)
    pixels = [None] * size
    key, fill = unit((-0.45, 0.85, 0.55)), unit((0.8, 0.35, 0.4))
    # These lights belong to the camera, so that every picture has the same.
    if studio:
        def world(v): return add(add(mul(cam.right, v[0]), mul(cam.up, v[1])), mul(cam.back, v[2]))
        key, fill = unit(world((-0.5, 0.8, 0.6))), unit(world((0.85, 0.1, 0.5)))
    for k in range(size):
        o = owner[k]
        if o is None: continue
        f, i, wa, wb, wc = o
        def of(v): return tuple(wa * p + wb * q + wc * r for p, q, r in zip(v[0], v[i], v[i + 1]))
        n = f.n
        (u, v), p, dim = of(f.uv), of(f.p), wa * f.c[0] + wb * f.c[i] + wc * f.c[i + 1]
        c = f.piece.canvas
        at = min(max(int(v * c.h), 0), c.h - 1) * c.w + min(max(int(u * c.w), 0), c.w - 1)
        base = c.color[at]
        if f.piece.mat.glow:
            pixels[k] = base
            continue
        albedo = (base[0] * dim, base[1] * dim, base[2] * dim)
        if not studio:
            l = min(1.0, 0.4 + 0.6 * (max(0, dot(n, GAME_LIGHTS[0])) + max(0, dot(n, GAME_LIGHTS[1]))))
            pixels[k] = (albedo[0] * l, albedo[1] * l, albedo[2] * l)
            continue
        view = unit(sub(cam.eye, p))
        smooth, metal = c.smooth[at], c.f0[at] >= 230
        facing = max(0.0, dot(n, view))
        light = 0.34 + 0.16 * n[1] + 0.62 * max(0, dot(n, key)) + 0.26 * max(0, dot(n, fill))
        away = sub(mul(n, 2 * dot(n, view)), view)
        # What it mirrors: a bright sky with a soft lamp in it, a darker floor.
        up = dot(away, cam.up)
        sky = 0.30 + 0.45 * max(0.0, min(1.0, up * 1.6 + 0.4))
        lamp = max(0.0, dot(away, key))
        sharp = 4 + 90 * smooth ** 3
        shine = sky + (1.6 + 1.6 * smooth) * lamp ** sharp + 0.5 * max(0.0, dot(away, fill)) ** (sharp * 0.6)
        edge = (1 - facing) ** 5
        if metal:
            a = 0.25 * light + (0.42 + 0.6 * smooth) * shine
            pixels[k] = tuple(v * a + edge * 0.25 * sky for v in albedo)
        else:
            s = (0.035 + 0.5 * edge) * smooth * shine * 1.6
            pixels[k] = tuple(v * light + s for v in albedo)
    rows = []
    n2 = ss * ss
    for y in range(h):
        row = bytearray()
        for x in range(w):
            r = g = b = 0.0
            hit = 0
            for sy in range(ss):
                k = (y * ss + sy) * W + x * ss
                for c in pixels[k:k + ss]:
                    if c is not None:
                        hit += 1
                        r += min(1.0, c[0]) ** 2
                        g += min(1.0, c[1]) ** 2
                        b += min(1.0, c[2]) ** 2
            if background is not None:
                br, bg, bb = background
                miss = n2 - hit
                r, g, b = r + br * br * miss, g + bg * bg * miss, b + bb * bb * miss
                hit = n2
            if hit: row += bytes((round(math.sqrt(r / hit) * 255), round(math.sqrt(g / hit) * 255), round(math.sqrt(b / hit) * 255), round(hit / n2 * 255)))
            else: row += b"\0\0\0\0"
        rows.append(bytes(row))
    return rows
