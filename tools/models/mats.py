"""The painters: how each material looks on a side of any size. Dark, muted, flat tones; the upper edge catches the light."""
import math

from .paint import (ALUMINIUM, COPPER, DULL, GLASS, GOLD, IRON, METAL, PLASTIC, clamp, mix, rnd, text_width)

# Colours
BLACK, DARK, GREY, LIGHT = (0.155, 0.158, 0.168), (0.215, 0.218, 0.228), (0.40, 0.41, 0.43), (0.62, 0.63, 0.65)
STEEL, GUNMETAL, BRASS = (0.56, 0.57, 0.60), (0.29, 0.30, 0.325), (0.66, 0.50, 0.24)
RED, YELLOW, WHITE = (0.62, 0.13, 0.11), (0.85, 0.64, 0.14), (0.84, 0.83, 0.79)
OLIVE, SAND = (0.27, 0.30, 0.19), (0.55, 0.49, 0.36)
LED_BLUE, LED_RED, LED_GREEN = (0.35, 0.62, 1.0), (1.0, 0.20, 0.15), (0.35, 1.0, 0.45)

# Every frame's colour: its props, its motors and the label of its LiPo.
FRAME = {"3in": (0.29, 0.56, 0.26), "5in": (0.66, 0.18, 0.145), "7in": (0.19, 0.42, 0.70), "10in": (0.82, 0.62, 0.15)}


def shade(color, k): return tuple(clamp(v * k) for v in color)


def tone(c, color, rim=0.17, grain=0.03, fall=0.05, seed=1):
    """One colour, a touch darker downwards, with a light upper edge and a dark lower one."""
    w, h = c.w, c.h
    def px(x, y):
        k = 1 + fall * (1 - 2 * (y + 0.5) / h)
        if w * h > 2: k += grain * (2 * rnd(x, y, seed + w * 7 + h) - 1)
        if h >= 3 and y == 0: k += rim
        elif h >= 4 and y == h - 1: k -= 0.7 * rim
        if w >= 4 and x == 0: k += 0.45 * rim
        elif w >= 4 and x == w - 1: k -= 0.35 * rim
        return shade(color, k)
    c.each(px)
    if h >= 4 and w >= 4: c.raise_(lambda x, y: 0.0 if x in (0, w - 1) or y in (0, h - 1) else 0.5)
    return c


# ---------------------------------------------------------------- plain materials
def plastic(c, m): tone(c, m.color, m.more.get("rim", 0.17)).material(0.36, PLASTIC)
def rubber(c, m): tone(c, m.color, 0.08, 0.05).material(0.12, DULL)
def gloss(c, m): tone(c, m.color, 0.2, 0.015).material(0.74, PLASTIC)
def paint(c, m): tone(c, m.color, 0.15, 0.045).material(0.26, DULL)
def notched(c, m):
    """A body cut into squares, along which it breaks up."""
    tone(c, m.color, 0.12, 0.04)
    c.each(lambda x, y: shade(c.color[y * c.w + x], 0.66 if x % 3 == 2 or y % 3 == 2 else 1.0)).raise_(lambda x, y: -1.5 * (x % 3 == 2 or y % 3 == 2)).material(0.24, DULL)


def metal(c, m): tone(c, m.color, 0.24, 0.03, 0.08).material(0.64, METAL)
def steel(c, m): tone(c, m.color, 0.22, 0.05, 0.06).material(0.7, IRON)
def glow(c, m): c.each(lambda x, y: m.color).material(0.6, GLASS, light=1.0)


def printed(c, m):
    """3D-printed plastic: layer lines."""
    tone(c, m.color, 0.1, 0.02)
    c.each(lambda x, y: shade(c.color[y * c.w + x], 1.05 if y % 2 else 0.95)).raise_(lambda x, y: 0.5 * (y % 2)).material(0.3, PLASTIC)


def carbon(c, m):
    """Carbon plate: the twill as a faint slant."""
    s = m.more.get("seed", 0)
    def px(x, y):
        k = 0.172 if (x + y + s) % 4 < 2 else 0.140
        k *= 1 + 0.05 * (2 * rnd(x, y, 3 + s) - 1)
        if c.w > 4 and c.h > 4 and (x in (0, c.w - 1) or y in (0, c.h - 1)): k *= 1.28
        return (k, k * 1.005, k * 1.05)
    c.each(px).raise_(lambda x, y: 0.3 * ((x + y + s) % 4 < 2)).material(0.72, PLASTIC)


def layers(c, m):
    """The cut edge of a carbon plate."""
    c.each(lambda x, y: shade((0.125, 0.127, 0.135), (1.18 if y % 2 == 0 else 0.88) + 0.08 * rnd(x // 2, y, 5))).material(0.3, DULL)


def fabric(c, m):
    """Webbing: a weave, and seams along both edges."""
    def px(x, y):
        k = 1.10 if (x + y) % 2 else 0.90
        if c.w > 5 and x in (1, c.w - 2): k = 1.35 if y % 2 else 0.8
        return shade(m.color, k)
    c.each(px).raise_(lambda x, y: 0.5 * ((x + y) % 2)).material(0.08, DULL, soft=30)


def ribbon(c, m):
    """A flat cable: its wires side by side."""
    c.each(lambda x, y: shade((RED, WHITE, GREY, WHITE)[x % 4] if x < c.w - 1 else BLACK, 1.05 if y % 2 else 0.95)).material(0.3, PLASTIC)


def foam(c, m): c.each(lambda x, y: shade(m.color, 0.85 + 0.3 * rnd(x, y, 44))).raise_(lambda x, y: rnd(x, y, 44)).material(0.05, DULL, soft=40)


def fins(c, m):
    """A cooler: ribs with dark gaps, across the texture (or along it: m.more["along"])."""
    along = m.more.get("along", False)
    def px(x, y):
        k = (y if along else x) % 2
        return shade(m.color, 1.15 if k == 0 else 0.42)
    c.each(px).raise_(lambda x, y: 2.0 * ((y if along else x) % 2 == 0)).material(0.6, ALUMINIUM)


def bolt(c, m):
    """The head of a screw."""
    tone(c, m.color, 0.3, 0)
    if c.w > 2 and c.h > 2: c.rect(c.w // 2 - (c.w % 2 == 0), c.h // 2 - (c.h % 2 == 0), 2 - c.w % 2, 2 - c.h % 2, shade(m.color, 0.35))
    c.material(0.65, IRON)


def windings(c, m):
    """Fiber on a spool: fine lines side by side, with a glint."""
    def px(x, y): return shade(m.color, (0.80 if y % 2 else 1.0) + 0.10 * (rnd(x // 3, y, 12) - 0.5) + (0.18 if (x + 2 * y) % 11 == 0 else 0))
    c.each(px).raise_(lambda x, y: 0.5 * (y % 2)).material(0.8, GLASS)


def ribs(c, m):
    """Grooves across: grips, knurled rings, bellows."""
    n = m.more.get("every", 2)
    tone(c, m.color, 0.12, 0.02)
    c.each(lambda x, y: shade(c.color[y * c.w + x], 0.62 if y % n == n - 1 else 1.0)).raise_(lambda x, y: -1.5 * (y % n == n - 1)).material(0.3, PLASTIC)


# ---------------------------------------------------------------- motors and props
def bell(c, m):
    """The motor's steel ring: a coloured rim on top, a dark one below."""
    tone(c, (0.36, 0.37, 0.395), 0.1, 0.03)
    c.each(lambda x, y: m.color if y == 0 else shade(c.color[y * c.w + x], 0.6) if y == c.h - 1 else None).material(0.7, IRON)


def coils(c, m):
    """Copper windings from the side, the dark teeth of the stator between them."""
    c.each(lambda x, y: shade((0.60, 0.32, 0.15), (1.12 if (x + y) % 2 else 0.85)) if x % 3 else (0.10, 0.10, 0.11)).material(0.55, COPPER)


def coils_top(c, m):
    """The stator from above, through the bell."""
    a, b = (c.w - 1) / 2, (c.h - 1) / 2
    def px(x, y):
        dx, dy = x - a, y - b
        k = math.atan2(dy, dx) / (2 * math.pi) * 12 % 1
        return (0.09, 0.09, 0.10) if math.hypot(dx, dy) < a * 0.36 or k < 0.34 else shade((0.58, 0.31, 0.15), 0.8 + 0.4 * rnd(x, y, 6))
    c.each(px).material(0.5, COPPER)


def blade(c, m):
    """A piece of a prop: t0 to t1 of its length. Clear plastic: thinner, so lighter, towards the tip and at the edges."""
    t0, t1 = m.more["t0"], m.more["t1"]
    def px(x, y):
        t = t0 + (t1 - t0) * (x + 0.5) / c.w
        k = 0.86 + 0.26 * t
        if c.h >= 4 and y == 0: k += 0.22
        elif c.h >= 4 and y == c.h - 1: k += 0.08
        elif c.h >= 5 and y == c.h // 2: k -= 0.06
        return shade(m.color, k + 0.03 * (2 * rnd(x, y, 8) - 1))
    c.each(px).material(0.72, PLASTIC, soft=140)


def torn(c, m):
    """Where a blade broke off."""
    c.each(lambda x, y: mix(m.color, (0.9, 0.9, 0.9), 0.35 + 0.35 * rnd(x, y, 9))).material(0.1, DULL)


# ---------------------------------------------------------------- electronics
def board(c, m):
    """A circuit board from above: pads along the sides, chips, small parts."""
    s = m.more.get("seed", 1)
    mask = m.more.get("mask", (0.075, 0.10, 0.12))
    c.each(lambda x, y: shade(mask, 1.35 if rnd(x // 3, y, s) > 0.7 or rnd(x, y // 3, s + 1) > 0.75 else 1.0)).material(0.5, PLASTIC)
    w, h = c.w, c.h
    for x in range(1, w - 1, 2):
        for y in (0, h - 1): c.put(x, y, (0.70, 0.56, 0.26), smooth=0.7, f0=GOLD)
    n = w * h // 26
    for i in range(n):
        x, y = 1 + int(rnd(i, 1, s) * (w - 3)), 2 + int(rnd(i, 2, s) * (h - 5))
        c.put(x, y, ((0.52, 0.42, 0.28), (0.42, 0.42, 0.43), (0.16, 0.16, 0.17))[i % 3], height=0.8)
    if w >= 10 and h >= 10:
        k = w // 3
        c.rect(w // 2 - k // 2, h // 2 - k // 2, k, k, (0.10, 0.10, 0.11), smooth=0.4, height=1.5)
        c.put(w // 2 - k // 2, h // 2 - k // 2, (0.42, 0.42, 0.42))


def gps(c, m):
    """A GPS antenna: a ceramic tile with its silver patch."""
    tone(c, (0.60, 0.54, 0.42), 0.12, 0.03).material(0.4, PLASTIC)
    q = max(1, c.w // 5)
    c.rect(q, q, c.w - 2 * q, c.h - 2 * q, (0.66, 0.66, 0.67), smooth=0.7, f0=METAL).rect(c.w // 2, c.h // 2, 1, 1, (0.25, 0.25, 0.25))


def lens(c, m):
    """The camera's glass: dark, with a coloured shimmer and a glint."""
    a = (c.w - 1) / 2
    def px(x, y):
        r = math.hypot(x - a, y - a) / (c.w / 2)
        if r > 0.86: return (0.13, 0.13, 0.14)
        if r > 0.60: return (0.055, 0.055, 0.065)
        return mix((0.05, 0.09, 0.17), (0.17, 0.09, 0.27), r / 0.6)
    c.each(px).material(0.92, GLASS)
    g = max(1, c.w // 7)
    c.rect(round(a - c.w * 0.20), round(a - c.w * 0.24), g, g, (0.66, 0.74, 0.84))
    c.put(round(a + c.w * 0.14), round(a + c.w * 0.18), (0.36, 0.22, 0.48))


def plug(c, m):
    """The end of a connector: pins in a light housing."""
    c.each(lambda x, y: (0.22, 0.22, 0.23) if x % 2 and 0 < y < max(2, c.h - 1) and x < c.w - 1 else shade(WHITE, 0.95)).material(0.3, PLASTIC)


# ---------------------------------------------------------------- LiPos
def lipo(c, m):
    """
    The printed wrap: the frame's colour, a white stripe, black, and the pack's numbers. flip: colour on the right, so that all sides of a pack match
    although every side reads from left to right.
    """
    color, w, h, flip = m.color, c.w, c.h, m.more.get("flip", 0)
    slant = 0.3 if h >= 8 else 0
    cut = round(w * (0.62 if w >= 34 else 0.60))
    def px(x, y):
        q = w - 1 - x if flip else x
        k = q + (y - h / 2) * slant * (-1 if flip else 1)
        base = color if k < cut else WHITE if k < cut + 1 else (0.13, 0.13, 0.14)
        f = 1 + 0.03 * (2 * rnd(x, y, 7) - 1) + (0 if h < 4 else 0.16 if y == 0 else -0.14 if y == h - 1 else 0)
        if q in (0, w - 1): f -= 0.22          # where the wrap shrinks over the ends
        elif q in (1, w - 2): f -= 0.08
        return shade(base, f)
    c.each(px).material(0.6, PLASTIC)
    if h < 8: return
    ink = WHITE if sum(color) < 1.5 else (0.10, 0.10, 0.11)
    mah, cells_ = str(m.more["mah"]), "%dS" % m.more["cells"]
    size = 2 if text_width(mah, 2) <= cut - 5 and h >= 20 else 1
    tall = 7 * size
    more = h >= tall + 9
    y = (h - tall - (6 if more else 0) + 1) // 2
    c.text(w - 2 - text_width(mah, size) if flip else 2, y, mah, ink, size)
    x = 2 if flip else w - 2 - text_width(cells_, size)
    c.text(x, y, cells_, WHITE, size)
    if more:
        word = "MAH LIPO" if size == 2 else "MAH"
        c.text(w - 2 - text_width(word, small=True) if flip else 2, y + tall + 1, word, ink, small=True, a=0.75)
        for i in range(text_width(cells_, size)):
            if rnd(i, 3, 5) > 0.4: c.rect(x + i, y + tall + 1, 1, 4, shade(WHITE, 0.8))


def cells(c, m):
    """The end of a pack: the edges of its cells under the wrap."""
    c.each(lambda x, y: shade((0.17, 0.17, 0.18), 1.25 if y % 3 == 0 else 0.9 + 0.12 * rnd(x, y, 12))).raise_(lambda x, y: 0.8 * (y % 3 != 0)).material(0.5, PLASTIC)


# ---------------------------------------------------------------- the radio
def gimbal(c, m):
    """The bottom of a stick's well: the slots the stick moves in."""
    a = (c.w - 1) / 2
    def px(x, y):
        dx, dy = abs(x - a), abs(y - a)
        if max(dx, dy) > a * 0.80: return (0.10, 0.10, 0.11)
        if dx < a * 0.16 and dy < a * 0.72 or dy < a * 0.16 and dx < a * 0.72: return (0.045, 0.045, 0.05)
        return shade((0.20, 0.20, 0.215), 1 + 0.05 * (2 * rnd(x, y, 21) - 1))
    c.each(px).material(0.4, PLASTIC)


def lcd(c, m):
    """The radio's screen, half as fine as the real 128 x 64: the model's name, its flight time, sticks, batteries."""
    paper, ink = (0.50, 0.68, 0.84), (0.06, 0.10, 0.22)
    c.each(lambda x, y: paper).material(0.8, GLASS, light=0.45)
    w, h = c.w, c.h
    c.rect(0, 0, w, 7, ink).text(2, 1, "7.9V", paper, small=True).text(w - 21, 1, "12:34", paper, small=True)
    c.text((w - text_width("QUAD")) // 2, 10, "QUAD", ink)
    c.text((w - text_width("03:21", small=True)) // 2, 20, "03:21", ink, small=True)
    for x in (2, w - 11):
        c.frame(x, 10, 9, 9, ink).rect(x + 4, 14, 1, 1, ink)
        c.frame(x, 21, 9, 4, ink).rect(x + 1, 22, 5, 2, ink)
    c.rect(0, h - 4, w, 1, ink)
    for x in range(2, w - 2, 3): c.rect(x, h - 2, 2, 1, ink)


def label(c, m):
    """A few words on plain plastic."""
    tone(c, m.color, 0.1, 0.02).material(0.3, PLASTIC)
    text = m.more["text"]
    small = text_width(text) > c.w - 1 or c.h < 8
    c.text((c.w - text_width(text, small=small)) // 2, (c.h - (5 if small else 7)) // 2, text, m.more.get("ink", (0.62, 0.62, 0.60)), small=small)


# ---------------------------------------------------------------- goggles, jammer, tablet
def grille(c, m):
    """Slots of a fan or a speaker."""
    tone(c, m.color, 0.1, 0.02)
    c.each(lambda x, y: (0.05, 0.05, 0.055) if y % 2 and 0 < x < c.w - 1 and y < c.h - 1 else None).raise_(lambda x, y: -1.0 * (y % 2)).material(0.3, PLASTIC)


def hazard(c, m):
    """Yellow and black stripes."""
    c.each(lambda x, y: shade((0.80, 0.62, 0.12), 0.95 + 0.1 * rnd(x, y, 31)) if (x + y) // max(2, c.h // 2) % 2 else (0.12, 0.12, 0.12)).material(0.3, PLASTIC)


def panel(c, m):
    """A control panel: a small display, switches, sockets."""
    tone(c, m.color, 0.14, 0.02).material(0.3, PLASTIC)
    w, h = c.w, c.h
    c.rect(2, 2, w // 3, max(2, h // 3), (0.07, 0.14, 0.10), smooth=0.8)
    for i in range(2, w // 3 + 1, 2): c.put(i, 3, (0.35, 0.85, 0.45), light=0.6)
    for i, x in enumerate(range(w // 2, w - 2, 3)): c.put(x, 2, (LED_RED, LED_GREEN, (0.9, 0.7, 0.2))[i % 3], light=0.8)
    for x in range(3, w - 2, 4): c.rect(x, h - 3, 2, 2, (0.50, 0.50, 0.52), smooth=0.6, f0=METAL)


def scope(c, m):
    """A radar picture: rings, the beam, three contacts. Like the real one (client/radar/RadarScope)."""
    w, h = c.w, c.h
    a, b, r = (w - 1) / 2, (h - 1) / 2, min(w, h) / 2 - 1
    back, line, beam = (0.025, 0.075, 0.045), (0.12, 0.35, 0.21), (0.35, 0.90, 0.48)
    def px(x, y):
        d = math.hypot(x - a, y - b)
        if d > r + 0.3: return shade(back, 0.7)
        color = back
        if abs(x - a) < 0.6 or abs(y - b) < 0.6: color = mix(back, line, 0.6)
        if any(abs(d - r * k) < 0.5 for k in (0.33, 0.66, 0.98)): color = line
        behind = (math.degrees(math.atan2(x - a, b - y)) - 52) % 360
        if d < r and behind > 318: color = mix(color, beam, 0.75 * (behind - 318) / 42)
        return color
    c.each(px).material(0.85, GLASS, light=0.5)
    for dx, dy, color in ((0.42, -0.55, LED_RED), (-0.5, -0.2, LED_RED), (-0.15, 0.55, LED_GREEN)): c.rect(round(a + dx * r), round(b + dy * r), 2, 2, color, light=1.0)


def spectrum(c, m):
    """The finder's screen: the noise of the band with one radio sticking out of it, on a grid."""
    paper, ink, grid = (0.035, 0.070, 0.050), (0.42, 0.95, 0.56), (0.075, 0.155, 0.110)
    w, h = c.w, c.h
    c.each(lambda x, y: grid if x % 6 == 3 or y % 5 == 3 else paper).material(0.85, GLASS, light=0.5)
    for x in range(1, w - 1):
        top = 0.16 + 0.14 * rnd(x, 3, 61) + 0.62 * math.exp(-((x - w * 0.60) / (w * 0.065)) ** 2)
        y = round((h - 2) * (1 - top))
        c.rect(x, y, 1, 1, mix(ink, (1, 1, 1), 0.35), light=1.0).rect(x, y + 1, 1, h - 2 - y, ink, a=0.34, light=0.7)


def planks(c, m):
    """Rough boards one above the other, with their grain and a nail at each end."""
    n = m.more.get("wide", 9)
    def px(x, y):
        k = 0.90 + 0.16 * rnd(0, y // n, 71) + 0.10 * (rnd(x // 5, y, 72) - 0.5) - (0.42 if y % n == n - 1 else 0)
        if y % n == n // 2 and x in (2, c.w - 3): return shade(m.color, 0.45)
        return shade(m.color, k)
    c.each(px).raise_(lambda x, y: -1.0 * (y % n == n - 1)).material(0.12, DULL)


def stencil(c, m):
    """The same boards with a drone painted on them through a stencil: four rings on a cross."""
    planks(c, m)
    a, b, r, ink = (c.w - 1) / 2, (c.h - 1) / 2, min(c.w, c.h) * 0.27, (0.13, 0.12, 0.11)
    for s in (-1, 1): c.line(a - r, b - s * r, a + r, b + s * r, ink, a=0.88, width=2.2)
    for sx in (-1, 1):
        for sy in (-1, 1): c.dot(a + sx * r + 0.5, b + sy * r + 0.5, r * 0.62, ink, a=0.88, inner=r * 0.36)
    c.rect(round(a - r * 0.30), round(b - r * 0.42), round(r * 0.62) + 1, round(r * 0.86) + 1, ink, a=0.88)


def dial(c, m):
    """A compass from above: a white disc with a mark at every 45 degrees, its needle red to the north."""
    a = (c.w - 1) / 2
    def px(x, y):
        dx, dy = x - a, y - a
        r, turn = math.hypot(dx, dy) / (c.w / 2), math.degrees(math.atan2(dx, -dy)) % 45
        if r > 0.90: return (0.16, 0.16, 0.17)
        if r > 0.66 and min(turn, 45 - turn) < 6: return (0.20, 0.20, 0.22)
        # The needle, a little off the ship's head.
        along, across = dx * 0.34 - dy * 0.94, dx * 0.94 + dy * 0.34
        if abs(across) < c.w * 0.09 * (1 - abs(along) / (c.w * 0.40)): return LED_RED if along > 0 else (0.25, 0.26, 0.30)
        return shade(WHITE, 0.97)
    c.each(px).material(0.85, GLASS)


# ---------------------------------------------------------------- blocks
def elements(c, m):
    """The face of a flat antenna: rows of small patches in a frame."""
    def px(x, y):
        if x < 2 or y < 2 or x >= c.w - 2 or y >= c.h - 2: return shade(m.color, 1.12 if y < 2 or x < 2 else 0.85)
        return shade(m.color, 0.62) if x % 3 == 2 or y % 3 == 2 else shade(m.color, 1.0 + 0.06 * (2 * rnd(x // 3, y // 3, 41) - 1))
    c.each(px).raise_(lambda x, y: 0.8 * (x % 3 != 2 and y % 3 != 2)).material(0.4, PLASTIC)


def dome(c, m):
    """Red glass with upright ribs."""
    c.each(lambda x, y: shade(m.color, (1.35 if x % 4 == 0 else 0.92) * (1.1 - 0.25 * y / max(1, c.h)))).raise_(lambda x, y: 1.0 * (x % 4 == 0)).material(0.85, GLASS)


def dome_on(c, m):
    c.each(lambda x, y: mix(m.color, (1.0, 0.72, 0.55), 0.55 if x % 4 == 0 else 0.12 + 0.25 * (1 - abs(2 * y / max(1, c.h) - 1)))).material(0.85, GLASS, light=1.0)
