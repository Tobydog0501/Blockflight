"""
Painting the models' textures. Every model has its own sheet, and every side of every box its own little piece of it, painted for its size: a few pixels per
centimetre, flat tones, lighter edges. Sides of the same size and material share a piece.

Every pixel also has a height, from which the normal map is made, and a material, for the specular map. Both follow the LabPBR 1.3 standard that
shader packs read (https://shaderlabs.org/wiki/LabPBR_Material_Standard).
"""
import math
import os
import struct
import zlib

# LabPBR's green channel: how much a surface reflects head-on, or which metal it is.
DULL, PLASTIC, GLASS = 8, 11, 14
IRON, GOLD, ALUMINIUM, COPPER, METAL = 230, 231, 232, 234, 255


def write_png(path, w, h, rows):
    """rows: bytes of RGBA pixels, one per line of the picture."""
    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    # Each row as the difference to the pixel on its left or above, whichever should pack better; or all of them as they are, if that turns out smaller.
    raw, last = bytearray(), bytes(w * 4)
    for row in rows:
        options = [bytes([1]) + bytes((row[i] - (row[i - 4] if i >= 4 else 0)) & 255 for i in range(w * 4)),
                   bytes([2]) + bytes((a - b) & 255 for a, b in zip(row, last)), bytes([0]) + bytes(row)]
        raw += min(options, key=lambda o: sum(min(v, 256 - v) for v in o[1:]))
        last = row
    packed = min(zlib.compress(bytes(raw), 9), zlib.compress(b"".join(b"\0" + bytes(row) for row in rows), 9), key=len)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", packed) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "wb") as f: f.write(png)


def rgb(text):
    text = text.lstrip("#")
    return tuple(int(text[i:i + 2], 16) / 255 for i in (0, 2, 4))


def mix(a, b, t): return tuple(x + (y - x) * t for x, y in zip(a, b))
def clamp(v, lo=0.0, hi=1.0): return lo if v < lo else hi if v > hi else v


def rnd(x, y, seed=0):
    """A random number (0..1) that's always the same for the same place."""
    n = (int(x) * 374761393 + int(y) * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def noise(x, y, size, seed=0):
    """Soft blotches of about this size (pixels), 0..1."""
    gx, gy = x / size, y / size
    x0, y0 = math.floor(gx), math.floor(gy)
    fx, fy = gx - x0, gy - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = rnd(x0, y0, seed) + (rnd(x0 + 1, y0, seed) - rnd(x0, y0, seed)) * fx
    b = rnd(x0, y0 + 1, seed) + (rnd(x0 + 1, y0 + 1, seed) - rnd(x0, y0 + 1, seed)) * fx
    return a + (b - a) * fy


# ---------------------------------------------------------------- letters: rows of five (big) or three (small) bits
BIG = {k: [int(v[i:i + 2], 16) for i in range(0, 14, 2)] for k, v in {
    "A": "0E11111F111111", "B": "1E11111E11111E", "C": "0E11101010110E", "D": "1E11111111111E", "E": "1F10101E10101F", "F": "1F10101E101010",
    "G": "0E11101711110F", "H": "1111111F111111", "I": "0E04040404040E", "J": "0702020202120C", "K": "11121418141211", "L": "1010101010101F",
    "M": "111B1515111111", "N": "11191513111111", "O": "0E11111111110E", "P": "1E11111E101010", "Q": "0E11111115120D", "R": "1E11111E141211",
    "S": "0F10100E01011E", "T": "1F040404040404", "U": "1111111111110E", "V": "11111111110A04", "W": "111111151B1B11", "X": "11110A040A1111",
    "Y": "11110A04040404", "Z": "1F01020408101F", "0": "0E11131519110E", "1": "040C040404040E", "2": "0E11010608101F", "3": "1F02040201110E",
    "4": "02060A121F0202", "5": "1F101E0101110E", "6": "0608101E11110E", "7": "1F010204080808", "8": "0E11110E11110E", "9": "0E11110F01020C",
    ".": "00000000000C0C", ",": "000000000C0408", "-": "0000001F000000", "+": "0004041F040400", "/": "01010204081010", "!": "04040404040004",
    "\"": "0A0A0A00000000", "%": "18190204081303", ":": "000C0C000C0C00", "(": "02040808080402", ")": "08040202020408", " ": "00000000000000",
    "m": "00001A15151515", "h": "10101619111111", "z": "00001F0204081F", "a": "00000E010F110F", "k": "10101214181412", "w": "0000111115150A",
}.items()}
_S = """
A .#. #.# ### #.# #.#|B ##. #.# ##. #.# ##.|C .## #.. #.. #.. .##|D ##. #.# #.# #.# ##.|E ### #.. ##. #.. ###|F ### #.. ##. #.. #..|G .## #.. #.# #.# .##
H #.# #.# ### #.# #.#|I ### .#. .#. .#. ###|J ..# ..# ..# #.# .#.|K #.# #.# ##. #.# #.#|L #.. #.. #.. #.. ###|M #.# ### ### #.# #.#|N ##. #.# #.# #.# #.#
O .#. #.# #.# #.# .#.|P ##. #.# ##. #.. #..|Q .#. #.# #.# .#. ..#|R ##. #.# ##. #.# #.#|S .## #.. .#. ..# ##.|T ### .#. .#. .#. .#.|U #.# #.# #.# #.# ###
V #.# #.# #.# #.# .#.|W #.# #.# ### ### #.#|X #.# #.# .#. #.# #.#|Y #.# #.# .#. .#. .#.|Z ### ..# .#. #.. ###|0 ### #.# #.# #.# ###|1 .#. ##. .#. .#. ###
2 ### ..# ### #.. ###|3 ### ..# ### ..# ###|4 #.# #.# ### ..# ..#|5 ### #.. ### ..# ###|6 ### #.. ### #.# ###|7 ### ..# ..# .#. .#.|8 ### #.# ### #.# ###
9 ### #.# ### ..# ###|. ... ... ... ... .#.|- ... ... ### ... ...|+ ... .#. ### .#. ...|/ ..# ..# .#. #.. #..|: ... .#. ... .#. ...|% #.# ..# .#. #.. #.#
! .#. .#. .#. ... .#.|" #.# #.# ... ... ...|( ..# .#. .#. .#. ..#|) #.. .#. .#. .#. #..
"""
SMALL = {}
for _entry in _S.strip().replace("\n", "|").split("|"):
    SMALL[_entry[0]] = [int(r.replace("#", "1").replace(".", "0"), 2) for r in _entry[2:].split(" ")]
SMALL[" "] = [0] * 5


def text_width(text, size=1, small=False): return len(text) * (4 if small else 6) * size - size


class Canvas:
    """A piece of the sheet while it's being painted. Colours are 0..1, heights in pixels."""

    def __init__(self, w, h, color=(1, 1, 1), smooth=0.3, f0=PLASTIC):
        self.w, self.h = w, h
        self.color = [color] * (w * h)
        self.height = [0.0] * (w * h)
        self.smooth = [smooth] * (w * h)
        self.f0 = [f0] * (w * h)
        self.soft = [0] * (w * h)      # LabPBR's blue channel: porosity (to 64), light shining through (from 65)
        self.light = [0.0] * (w * h)

    def each(self, fn):
        """fn(x, y) -> the colour, or None to leave it."""
        for y in range(self.h):
            for x in range(self.w):
                c = fn(x, y)
                if c is not None: self.color[y * self.w + x] = c if isinstance(c, tuple) else (c, c, c)
        return self

    def raise_(self, fn):
        for y in range(self.h):
            for x in range(self.w): self.height[y * self.w + x] += fn(x, y)
        return self

    def put(self, x, y, color=None, a=1.0, smooth=None, f0=None, height=None, light=None, soft=None):
        if not (0 <= x < self.w and 0 <= y < self.h) or a <= 0: return
        i = int(y) * self.w + int(x)
        if color is not None: self.color[i] = mix(self.color[i], color, min(1, a))
        if a >= 0.5:
            if smooth is not None: self.smooth[i] = smooth
            if f0 is not None: self.f0[i] = f0
            if height is not None: self.height[i] = height
            if light is not None: self.light[i] = light
            if soft is not None: self.soft[i] = soft

    def rect(self, x, y, w, h, color=None, a=1.0, **material):
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)): self.put(xx, yy, color, a, **material)
        return self

    def frame(self, x, y, w, h, color, a=1.0, **material):
        self.rect(x, y, w, 1, color, a, **material)
        self.rect(x, y + h - 1, w, 1, color, a, **material)
        self.rect(x, y + 1, 1, h - 2, color, a, **material)
        self.rect(x + w - 1, y + 1, 1, h - 2, color, a, **material)
        return self

    def dot(self, cx, cy, r, color, a=1.0, inner=0.0, **material):
        """A round spot, or a ring, with soft edges."""
        for y in range(int(cy - r - 1), int(cy + r + 2)):
            for x in range(int(cx - r - 1), int(cx + r + 2)):
                n = 0
                for sy in (0.17, 0.5, 0.83):
                    for sx in (0.17, 0.5, 0.83):
                        d = math.hypot(x + sx - cx, y + sy - cy)
                        n += inner <= d <= r
                if n: self.put(x, y, color, a * n / 9, **material)
        return self

    def line(self, x0, y0, x1, y1, color, a=1.0, width=1.0, **material):
        l = math.hypot(x1 - x0, y1 - y0) or 1
        for y in range(int(min(y0, y1) - width - 1), int(max(y0, y1) + width + 2)):
            for x in range(int(min(x0, x1) - width - 1), int(max(x0, x1) + width + 2)):
                px, py = x + 0.5 - x0, y + 0.5 - y0
                t = clamp((px * (x1 - x0) + py * (y1 - y0)) / (l * l))
                d = math.hypot(px - t * (x1 - x0), py - t * (y1 - y0))
                self.put(x, y, color, a * clamp(width / 2 + 0.5 - d), **material)
        return self

    def text(self, x, y, text, color, size=1, small=False, a=1.0, **material):
        font, wide, tall = (SMALL, 3, 5) if small else (BIG, 5, 7)
        for ch in text:
            rows = font.get(ch) or font.get(ch.upper()) or font[" "]
            for r in range(tall):
                for b in range(wide):
                    if rows[r] >> (wide - 1 - b) & 1: self.rect(x + b * size, y + r * size, size, size, color, a, **material)
            x += (wide + 1) * size
        return self

    def material(self, smooth=None, f0=None, soft=None, light=None):
        n = self.w * self.h
        if smooth is not None: self.smooth = [smooth] * n
        if f0 is not None: self.f0 = [f0] * n
        if soft is not None: self.soft = [soft] * n
        if light is not None: self.light = [light] * n
        return self


class Piece:
    """The texture of one side (or several alike)."""
    __slots__ = ("mat", "w", "h", "x", "y", "canvas")

    def __init__(self, mat, w, h):
        self.mat, self.w, self.h = mat, w, h
        self.x = self.y = 0
        self.canvas = Canvas(w, h)
        mat.painter(self.canvas, mat)


class Mat:
    """
    What a side is made of: a painter (see mats.py), a colour, and what else the painter wants to know. turn: the texture lies on its side. glow: it shines by
    itself.
    """

    def __init__(self, sheet, painter, color=(1.0, 1.0, 1.0), turn=False, glow=False, fine=1.0, **more):
        self.sheet, self.painter, self.color, self.turn, self.glow, self.fine, self.more = sheet, painter, color, turn, glow, fine, more

    def but(self, **changes):
        now = dict(sheet=self.sheet, painter=self.painter, color=self.color, turn=self.turn, glow=self.glow, fine=self.fine, **self.more)
        now.update(changes)
        return Mat(**now)

    def piece(self, w, h):
        """The texture for a side of w x h cm."""
        k = self.sheet.density * self.fine
        return self.sheet.piece(self, max(1, round(w * k)), max(1, round(h * k)))

    def key(self):
        return self.painter.__name__, tuple(round(c, 3) for c in self.color), self.glow, tuple(sorted((k, str(v)) for k, v in self.more.items()))


class Sheet:
    """A model's texture. density: pixels per centimetre."""

    def __init__(self, density, back=None):
        """back: the colour between the pieces (block textures need one, as Minecraft blends them for the distance)."""
        self.density, self.back = density, back
        self.pieces = {}
        self.w = self.h = 0

    def piece(self, mat, w, h):
        k = (mat.key(), w, h)
        if k not in self.pieces: self.pieces[k] = Piece(mat, w, h)
        return self.pieces[k]

    def pack(self, square=False):
        """Finds the smallest sheet all pieces fit on, each with a border of a pixel so that its neighbours never show."""
        area = sum((p.w + 2) * (p.h + 2) for p in self.pieces.values())
        size = 16
        while True:
            for w, h in ((size, size),) if square else ((size, size), (size * 2, size)):
                if w * h >= area and self._place(w, h):
                    self.w, self.h = w, h
                    return self
            size *= 2

    def _place(self, width, height):
        sky = [(0, 0, width)]  # (x, y, width) of the free edge
        for r in sorted(self.pieces.values(), key=lambda r: (-r.h, -r.w, str(r.mat.key()))):
            w, h = r.w + 2, r.h + 2
            best = None
            for i, (x, _, _) in enumerate(sky):
                if x + w > width: break
                y, left, j = 0, w, i
                while left > 0:
                    y = max(y, sky[j][1])
                    left -= sky[j][2]
                    j += 1
                if best is None or y < best[0]: best = (y, x)
            if best is None or best[0] + h > height: return False
            y, x = best
            r.x, r.y = x + 1, y + 1
            new = []
            for sx, sy, sw in sky:
                if sx + sw <= x or sx >= x + w:
                    new.append((sx, sy, sw))
                    continue
                if sx < x: new.append((sx, sy, x - sx))
                if sx + sw > x + w: new.append((x + w, sy, sx + sw - x - w))
            sky = sorted(new + [(x, y + h, w)])
        return True

    def images(self):
        """The three pictures as rows of bytes: colour, normals, material."""
        w, h = self.w, self.h
        back = bytes(4) if self.back is None else bytes(round(v * 255) for v in self.back) + b"\xff"
        color = [bytearray(back * w) for _ in range(h)]
        normal = [bytearray(b"\x80\x80\xff\xff" * w) for _ in range(h)]
        spec = [bytearray(b"\x00\x0a\x00\xff" * w) for _ in range(h)]
        for r in self.pieces.values():
            c = r.canvas
            def at(field, x, y): return field[min(max(y, 0), r.h - 1) * r.w + min(max(x, 0), r.w - 1)]
            for y in range(-1, r.h + 1):
                for x in range(-1, r.w + 1):
                    i, row = 4 * (r.x + x), r.y + y
                    color[row][i:i + 4] = bytes(round(clamp(v) * 255) for v in at(c.color, x, y)) + b"\xff"
                    nx = (at(c.height, x - 1, y) - at(c.height, x + 1, y)) * 0.5
                    ny = (at(c.height, x, y - 1) - at(c.height, x, y + 1)) * 0.5
                    l = math.sqrt(nx * nx + ny * ny + 1)
                    normal[row][i:i + 4] = bytes((round((nx / l * 0.5 + 0.5) * 255), round((ny / l * 0.5 + 0.5) * 255), 255, 255))
                    light = 1.0 if r.mat.glow else at(c.light, x, y)
                    spec[row][i:i + 4] = bytes((round(clamp(at(c.smooth, x, y)) * 255), at(c.f0, x, y), at(c.soft, x, y), round(clamp(light) * 254) if light > 0 else 255))
        return color, normal, spec

    def save(self, folder, name):
        for suffix, rows in zip(("", "_n", "_s"), self.images()):
            write_png(os.path.join(folder, name + suffix + ".png"), self.w, self.h, rows)
