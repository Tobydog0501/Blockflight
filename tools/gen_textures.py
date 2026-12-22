#!/usr/bin/env python3
"""Generates the mod's pixel-art textures (no external dependencies). Run from the repo root."""
import math
import os
import struct
import zlib

ROOT = os.path.join("src", "main", "resources", "assets", "blockflight")


def write_png(path, pixels):
    h = len(pixels)
    w = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in pixels)

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


T = (0, 0, 0, 0)


def from_art(art, palette):
    return [[palette[ch] for ch in row] for row in art]


# ---------------------------------------------------------------- items (16x16)
DRONE = [
    "................",
    ".rrr........rrr.",
    "rrrrr......rrrrr",
    "rrMrr......rrMrr",
    "rrrAr......rArrr",
    ".rrrAA....AArrr.",
    "......AAAA......",
    "......BCCB......",
    "......BYYB......",
    "......AAAA......",
    ".rrrAA....AArrr.",
    "rrrAr......rArrr",
    "rrMrr......rrMrr",
    "rrrrr......rrrrr",
    ".rrr........rrr.",
    "................",
]
DRONE_PAL = {".": T, "r": hexc("e8463a"), "M": hexc("bdbdbd"), "A": hexc("2a2a2a"), "B": hexc("1a1a1a"),
             "C": hexc("101010"), "Y": hexc("2f6fd6")}

# The drone frame carrying a TNT-style payload where the body was.
KAMIKAZE = [
    "................",
    ".rrr........rrr.",
    "rrrrr......rrrrr",
    "rrMrr......rrMrr",
    "rrrAr......rArrr",
    ".rrrAA....AArrr.",
    "......AYYA......",
    ".....TTTTTT.....",
    ".....WWWWWW.....",
    ".....TTTTTT.....",
    ".rrrAATTTTAArrr.",
    "rrrAr..ff..rArrr",
    "rrMrr......rrMrr",
    "rrrrr......rrrrr",
    ".rrr........rrr.",
    "................",
]
KAMIKAZE_PAL = dict(DRONE_PAL, T=hexc("c8352b"), W=hexc("eeeeee"), f=hexc("d6a531"))
# The Creative Kamikaze Drone: same art, purple warhead.
CREATIVE_KAMIKAZE_PAL = dict(KAMIKAZE_PAL, T=hexc("8e3fd6"))

GOGGLES = [
    "................",
    "................",
    "................",
    "..SSSSSSSSSSSS..",
    ".SDDDDDDDDDDDDS.",
    "SDDDDDDDDDDDDDDS",
    "SDLLLDDDDDDLLLDS",
    "SDLGLDDDDDDLGLDS",
    "SDLLLDDAADDLLLDS",
    "SDDDDDAAAADDDDDS",
    ".SDDDDA..ADDDDS.",
    "..SSSS....SSSS..",
    "................",
    "................",
    "................",
    "................",
]
GOGGLES_PAL = {".": T, "S": hexc("111111"), "D": hexc("3b3b44"), "L": hexc("1c1c22"), "G": hexc("55c6ff"),
               "A": hexc("26262c")}

RADIO = [
    "...........a....",
    "...........a....",
    "...........a....",
    "..........aa....",
    "..HHHHHHHHHHHH..",
    ".HBBBBBBBBBBBBH.",
    ".HBBsBBBBBBsBBH.",
    ".HBsKsBBBBsKsBH.",
    ".HBBsBBBBBBsBBH.",
    ".HBBBBSSSSBBBBH.",
    ".HBBBBSggSBBBBH.",
    ".HBBBBSSSSBBBBH.",
    ".HBBBBBBBBBBBBH.",
    "..HHHHHHHHHHHH..",
    "................",
    "................",
]
RADIO_PAL = {".": T, "a": hexc("2b2b2b"), "H": hexc("1a1a1a"), "B": hexc("4a4f57"), "s": hexc("7a7f88"),
             "K": hexc("d9d9d9"), "S": hexc("111111"), "g": hexc("6cf08a")}

write_png(os.path.join(ROOT, "textures", "item", "drone.png"), from_art(DRONE, DRONE_PAL))
write_png(os.path.join(ROOT, "textures", "item", "kamikaze_drone.png"), from_art(KAMIKAZE, KAMIKAZE_PAL))
write_png(os.path.join(ROOT, "textures", "item", "creative_kamikaze_drone.png"), from_art(KAMIKAZE, CREATIVE_KAMIKAZE_PAL))
write_png(os.path.join(ROOT, "textures", "item", "goggles.png"), from_art(GOGGLES, GOGGLES_PAL))
write_png(os.path.join(ROOT, "textures", "item", "radio.png"), from_art(RADIO, RADIO_PAL))

# ---------------------------------------------------------------- entity (64x128)
# Regions match the texOffs used in DroneModel.
tex = [[T for _ in range(64)] for _ in range(128)]


def rect(x, y, w, h, color, speckle=None):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            c = color
            if speckle and (xx * 7 + yy * 13) % 5 == 0:
                c = speckle
            tex[yy][xx] = c


rect(0, 0, 32, 16, hexc("2b2b2b"), hexc("3a3a3a"))   # body (carbon)
rect(32, 0, 12, 6, hexc("b8b8b8"), hexc("8c8c8c"))   # motors
rect(0, 16, 22, 10, hexc("2f6fd6"), hexc("2a5fb8"))  # battery
rect(24, 16, 11, 6, hexc("101010"))                  # camera
rect(26, 18, 2, 2, hexc("55c6ff"))                   # lens glint
rect(40, 16, 4, 6, hexc("e8463a"))                   # antenna
rect(0, 28, 28, 14, hexc("222222"), hexc("333333"))  # arms
rect(0, 44, 30, 3, hexc("e8463a"))                   # prop blade A
rect(0, 48, 30, 15, hexc("e8463a"))                  # prop blade B
rect(32, 28, 28, 14, hexc("c8352b"), hexc("a82a22"))  # kamikaze payload tube (TNT red)
rect(32, 34, 28, 2, hexc("eeeeee"))                  # white band around the tube
rect(32, 44, 6, 3, hexc("d6a531"))                   # brass impact fuse
HE_RED, THERMAL_ORANGE, AP_COPPER = hexc("c8352b"), hexc("e07a1f"), hexc("b87333")


def warheads(he, he_dark, thermal, thermal_dark, ap, ap_dark):
    rect(32, 28, 28, 14, he, he_dark)                # HE tube
    rect(32, 34, 28, 2, hexc("eeeeee"))              # white band around it
    rect(0, 76, 24, 12, thermal, thermal_dark)       # thermobaric canister
    rect(0, 80, 24, 2, hexc("ffd24a"))               # yellow band
    rect(0, 64, 20, 10, ap, ap_dark)                 # AP shaped charge
    rect(0, 68, 20, 1, hexc("3a3a3a"))               # its ring
    for i, c in enumerate((he, thermal, ap)):        # dropper bombs, by type
        rect(32 + i * 8, 90, 7, 4, c)
        rect(32 + i * 8, 90, 7, 1, hexc("3a3a3a"))


rect(24, 64, 12, 6, hexc("8c8c8c"), hexc("6e6e6e"))  # AP standoff probe (steel)
rect(0, 90, 30, 14, hexc("3a3f45"), hexc("2c3036"))  # dropper rail
warheads(HE_RED, hexc("a82a22"), THERMAL_ORANGE, hexc("c0651a"), AP_COPPER, hexc("9a5f2a"))
write_png(os.path.join(ROOT, "textures", "entity", "drone.png"), tex)

# A creative warhead's sheet: the same, with purple warheads.
PURPLE, PURPLE_DARK = hexc("8e3fd6"), hexc("7031b0")
warheads(PURPLE, PURPLE_DARK, PURPLE, PURPLE_DARK, PURPLE, PURPLE_DARK)
write_png(os.path.join(ROOT, "textures", "entity", "creative_drone.png"), tex)

# ---------------------------------------------------------------- mod icon (128x128, scaled drone)
icon = []
for y in range(128):
    row = []
    for x in range(128):
        c = DRONE_PAL[DRONE[y // 8][x // 8]]
        row.append(c if c != T else hexc("1d2430"))
    icon.append(row)
write_png(os.path.join(ROOT, "icon.png"), icon)

# ---------------------------------------------------------------- 0.4.0 items (16x16)
LIPO = [
    "................",
    "................",
    "...........rk...",
    "..........rk....",
    "..YYYYYYYYYYY...",
    "..YBBBBBBBBBYk..",
    "..YBWWWBBBBBYk..",
    "..YBBBBBBBBBYk..",
    "..YBBGGGGGBBYk..",
    "..YBBBBBBBBBYk..",
    "..YBBBBBBBBBYk..",
    "..YYYYYYYYYYYk..",
    "...kkkkkkkkkkk..",
    "................",
    "................",
    "................",
]
LIPO_PAL = {".": T, "Y": hexc("2a2a2a"), "B": hexc("3a64c8"), "W": hexc("e8e8e8"), "G": hexc("ffd24a"),
            "r": hexc("e8463a"), "k": hexc("141414")}

PROPS = [
    "................",
    ".........rr.....",
    "........rrrr....",
    "........rrr.....",
    ".......rrr......",
    "..rrr.rrr.......",
    ".rrrrrMMrr......",
    "..rrrrMMrrrr....",
    "......rrr.rrrr..",
    ".....rrr....rr..",
    "....rrr.........",
    "...rrrr.........",
    "...rrr..........",
    "....r...........",
    "................",
    "................",
]
PROPS_PAL = {".": T, "r": hexc("ff8c1a"), "M": hexc("bdbdbd")}

HANDHELD = [
    "................",
    ".A..A..A........",
    ".A..A..A........",
    ".AAAAAAA........",
    "..BBBBBBBBBBB...",
    "..BCCCCCCCCBB...",
    "..BCRRRRRRCBBB..",
    "..BCCCCCCCCBBB..",
    "..BBBBBBBBBBB...",
    "........BBB.....",
    "........BkB.....",
    ".......BBkB.....",
    ".......BBBB.....",
    ".......BBB......",
    "................",
    "................",
]
HANDHELD_PAL = {".": T, "A": hexc("9a9a9a"), "B": hexc("4a5a3a"), "C": hexc("2a2a2a"), "R": hexc("ff3a3a"),
                "k": hexc("1a1a1a")}

for name, art, pal in (("lipo_battery", LIPO, LIPO_PAL), ("spare_props", PROPS, PROPS_PAL),
                       ("handheld_jammer", HANDHELD, HANDHELD_PAL)):
    write_png(os.path.join(ROOT, "textures", "item", name + ".png"), from_art(art, pal))

# ---------------------------------------------------------------- drone jammer block (16x16 faces)
def jammer_side(on):
    lamp = hexc("ff4040") if on else hexc("5a1a1a")
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            edge = x in (0, 15) or y in (0, 15)
            c = hexc("6e6e6e") if edge else hexc("8a8a8a")
            if not edge and (x + y * 3) % 7 == 0:
                c = hexc("7e7e7e")  # brushed metal speckle
            if 3 <= y <= 10 and 3 <= x <= 12 and (x % 2 == 1):
                c = hexc("3a3a3a")  # vent slots
            if 12 <= y <= 13 and 6 <= x <= 9:
                c = lamp
            row.append(c)
        px.append(row)
    return px


def jammer_top(on):
    glow = hexc("ff6a3a") if on else hexc("4a4a4a")
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            edge = x in (0, 15) or y in (0, 15)
            c = hexc("6e6e6e") if edge else hexc("8a8a8a")
            if x in (3, 12) and 3 <= y <= 12 or y in (3, 12) and 3 <= x <= 12:
                c = hexc("b87333")  # copper ring
            if 6 <= x <= 9 and 6 <= y <= 9:
                c = hexc("2a2a2a")  # antenna base
            if 7 <= x <= 8 and 7 <= y <= 8:
                c = glow
            row.append(c)
        px.append(row)
    return px


def jammer_bottom():
    return [[hexc("6e6e6e") if x in (0, 15) or y in (0, 15) else hexc("5e5e5e") for x in range(16)] for y in range(16)]


write_png(os.path.join(ROOT, "textures", "block", "drone_jammer_side.png"), jammer_side(False))
write_png(os.path.join(ROOT, "textures", "block", "drone_jammer_side_on.png"), jammer_side(True))
write_png(os.path.join(ROOT, "textures", "block", "drone_jammer_top.png"), jammer_top(False))
write_png(os.path.join(ROOT, "textures", "block", "drone_jammer_top_on.png"), jammer_top(True))
write_png(os.path.join(ROOT, "textures", "block", "drone_jammer_bottom.png"), jammer_bottom())

print("textures written")

# ---------------------------------------------------------------- 0.6.0 items (16x16)
# Drones by frame size: the 5" art with the frame's prop color.
for name, prop in (("drone_3in", "4ec24e"), ("drone_7in", "3a8fe8"), ("drone_10in", "f2c230")):
    write_png(os.path.join(ROOT, "textures", "item", name + ".png"), from_art(DRONE, dict(DRONE_PAL, r=hexc(prop))))
# LiPos by frame size: the same pack, its wrap in the frame's prop color.
for name, wrap in (("lipo_battery_3in", "4ec24e"), ("lipo_battery_7in", "3a8fe8"), ("lipo_battery_10in", "f2c230")):
    write_png(os.path.join(ROOT, "textures", "item", name + ".png"), from_art(LIPO, dict(LIPO_PAL, B=hexc(wrap))))

WARHEAD = [
    "................",
    ".......ff.......",
    "......fTTf......",
    ".....TTTTTT.....",
    ".....TTTTTT.....",
    ".....WWWWWW.....",
    ".....TTTTTT.....",
    ".....TTDTTT.....",
    ".....TTTTTT.....",
    ".....TTTTTT.....",
    ".....WWWWWW.....",
    ".....TTTTTT.....",
    "....kkkkkkkk....",
    "....kk.kk.kk....",
    "................",
    "................",
]
AP_WARHEAD = [
    ".......pp.......",
    ".......pp.......",
    ".......pp.......",
    "......kkkk......",
    ".....TTTTTT.....",
    "....TTTTTTTT....",
    "....WWWWWWWW....",
    "....TTTTTTTT....",
    "....TTTDTTTT....",
    "....TTTTTTTT....",
    "....TTTTTTTT....",
    "....WWWWWWWW....",
    "....kkkkkkkk....",
    "....kk.kk.kk....",
    "................",
    "................",
]
WARHEAD_PAL = {".": T, "f": hexc("d6a531"), "W": hexc("eeeeee"), "k": hexc("2a2a2a"), "D": hexc("1a1a1a"),
               "p": hexc("8c8c8c")}
for name, art, body, band in (("he_warhead", WARHEAD, "c8352b", "eeeeee"),
                              ("thermal_warhead", WARHEAD, "e07a1f", "ffd24a"),
                              ("ap_warhead", AP_WARHEAD, "b87333", "3a3a3a"),
                              ("creative_warhead", WARHEAD, "8e3fd6", "eeeeee")):
    pal = dict(WARHEAD_PAL, T=hexc(body), W=hexc(band))
    write_png(os.path.join(ROOT, "textures", "item", name + ".png"), from_art(art, pal))

DROPPER = [
    "................",
    "................",
    "................",
    ".kkkkkkkkkkkkkk.",
    ".kSSSSSSSSSSSSk.",
    ".kkkkkkkkkkkkkk.",
    "...h...h...h....",
    "..hrh.hrh.hrh...",
    "..rrr.rrr.rrr...",
    "..rrr.rrr.rrr...",
    "..rrr.rrr.rrr...",
    "...r...r...r....",
    "................",
    "................",
    "................",
    "................",
]
DROPPER_PAL = {".": T, "k": hexc("2c3036"), "S": hexc("5a6068"), "h": hexc("9a9a9a"), "r": hexc("c8352b")}
write_png(os.path.join(ROOT, "textures", "item", "payload_dropper.png"), from_art(DROPPER, DROPPER_PAL))

# Video transmitters: a board with a finned heatsink and an antenna on an SMA connector. The 1.3 GHz one has a long
# rubber-duck antenna and a bigger, darker heatsink.
VTX_1W = [
    "................",
    "...........aa...",
    "..........aaaa..",
    "...........aa...",
    "...........a....",
    "...........g....",
    "...........g....",
    "..pppppppppgpp..",
    "..pHhHhHhHhHhp..",
    "..pHhHhHhHhHhp..",
    "..pHhHhHhHhHhp..",
    "..pHhHhHhHhHhp..",
    "..prpppppppppp..",
    "..pppppppppppp..",
    "...k........k...",
    "................",
]
VTX_1G3 = [
    "...........aa...",
    "...........aa...",
    "...........aa...",
    "...........aa...",
    "...........aa...",
    "...........aa...",
    "...........gg...",
    ".pppppppppppppp.",
    ".pHhHhHhHhHhHhp.",
    ".pHhHhHhHhHhHhp.",
    ".pHhHhHhHhHhHhp.",
    ".pHhHhHhHhHhHhp.",
    ".pHhHhHhHhHhHhp.",
    ".prpppppppppppp.",
    "..k..........k..",
    "................",
]
for name, art, fin, fin2 in (("vtx_1w", VTX_1W, "9aa4b0", "5e6874"), ("vtx_1g3", VTX_1G3, "4a4f8a", "2c2f5c")):
    assert all(len(row) == 16 for row in art) and len(art) == 16, name
    pal = {".": T, "p": hexc("1f7a3a"), "H": hexc(fin), "h": hexc(fin2), "g": hexc("d6a531"), "a": hexc("1c1c1c"),
           "r": hexc("ff3030"), "k": hexc("2a2a2a")}
    write_png(os.path.join(ROOT, "textures", "item", name + ".png"), from_art(art, pal))

# ---------------------------------------------------------------- radar (scope, dish, blocks, map item)
# The scope and everything drawn on it: one 128x128 texture, laid out as client/radar/RadarScope expects.
scope = [[T for _ in range(128)] for _ in range(128)]
SCOPE_BG, RING, RIM = (6, 22, 12, 245), (32, 92, 54, 255), (70, 84, 78, 255)
for y in range(96):
    for x in range(96):
        dx, dy = x + 0.5 - 48, y + 0.5 - 48
        d = (dx * dx + dy * dy) ** 0.5
        if d > 47.5:
            continue
        c = SCOPE_BG
        if d <= 44.5 and (x == 48 or y == 48):
            c = (18, 54, 32, 255)                     # cross hairs
        if any(abs(d - r) < 0.5 for r in (11, 22, 33, 44)):
            c = RING                                  # a ring per quarter of the range
        if d > 46.2:
            c = RIM
        scope[y][x] = c

FONT = {
    "0": "111101101101111", "1": "010110010010111", "2": "111001111100111", "3": "111001111001111", "4": "101101111001001",
    "5": "111100111001111", "6": "111100111101111", "7": "111001001010010", "8": "111101111101111", "9": "111101111001111",
    "+": "000010111010000", "A": "010101111101101", "D": "110101101101110", "G": "011100101101011", "I": "111010010010111",
    "L": "100100100100111", "N": "10011101101110011001", "O": "111101101101111", "R": "110101110101101", "S": "011100010001110",
}


def glyph(img, ch, x, y, color, size=1):
    """Draws a 5 pixel high character (times size); returns its width."""
    width = len(FONT[ch]) // 5
    for i, bit in enumerate(FONT[ch]):
        if bit == "1":
            for yy in range(size):
                for xx in range(size):
                    img[y + (i // width) * size + yy][x + (i % width) * size + xx] = color
    return width * size


# North mark, on a clear patch of the outer ring.
for y in range(1, 9):
    for x in range(45, 53):
        if scope[y][x] != T:
            scope[y][x] = SCOPE_BG
glyph(scope, "N", 47, 3, (150, 220, 170, 255))

# The beam: pivots on its bottom right corner, bright on the leading (right) edge with a fading trail behind it.
for y in range(44):
    for x in range(24):
        dx, dy = 24 - (x + 0.5), 44 - (y + 0.5)
        if dx * dx + dy * dy > 44 * 44:
            continue
        behind = math.degrees(math.atan2(dx, dy))
        if x == 23:
            scope[y][96 + x] = (120, 255, 150, 230)
        elif behind < 28:
            scope[y][96 + x] = (70, 220, 110, int(110 * (1 - behind / 28)))

# Dots: a drone (red, or green for a friend) just swept, then fading twice; and the map's reader.
DOT = [".###.", "#####", "#####", "#####", ".###."]
for row, shades in ((48, ("ff2a2a", "d42020", "a81818")), (54, ("5dff6a", "46cc52", "349a3e"))):
    for i, shade in enumerate(shades):
        for y in range(5):
            for x in range(5):
                if DOT[y][x] == "#":
                    scope[row + y][96 + i * 6 + x] = hexc(shade)
YOU = ["..#..", "..#..", ".###.", ".###.", "##.##"]
for y in range(5):
    for x in range(5):
        if YOU[y][x] == "#":
            scope[48 + y][114 + x] = hexc("ffffff")

for i, ch in enumerate("0123456789+"):
    glyph(scope, ch, i * 4, 100, hexc("ff8a8a"))
    glyph(scope, ch, 48 + i * 4, 100, hexc("a8ffb0"))


def message(text, y):
    """Double size text; returns its width."""
    x = 0
    for ch in text:
        x += (glyph(scope, ch, x, y, hexc("ffb040"), 2) if ch != " " else 6) + 2
    return x - 2


assert message("NO RADAR", 106) == 64 and message("NO SIGNAL", 117) == 74  # RadarScope's NO_..._W
write_png(os.path.join(ROOT, "textures", "gui", "radar.png"), scope)

# The turning antenna (32x32), laid out as client/radar/RadarRenderer expects.
dish = [[hexc("8b9298") for _ in range(32)] for _ in range(32)]
for y in range(7):
    for x in range(14):
        edge = x in (0, 13) or y in (0, 6)
        dish[y][x] = hexc("9aa2a8") if edge else (hexc("d6dbdf") if (x + y) % 2 else hexc("c2c9ce"))   # the face
        dish[8 + y][x] = hexc("70777d") if edge or x % 4 == 1 else hexc("858c92")                      # its back
for y in range(8):
    for x in range(8):
        dish[16 + y][x] = hexc("4a5056")                                                              # drive
        dish[16 + y][8 + x] = hexc("2b2f33")                                                          # feed
write_png(os.path.join(ROOT, "textures", "entity", "radar_dish.png"), dish)


def panel(base, dark, light):
    """A 16x16 metal panel with a bevel."""
    img = [[hexc(base) for _ in range(16)] for _ in range(16)]
    for i in range(16):
        img[0][i] = img[i][0] = hexc(light)
        img[15][i] = img[i][15] = hexc(dark)
    return img


def radar_base(on):
    img = panel("5a6167", "3f454a", "7a8288")
    for x in range(3, 13):
        img[13][x] = hexc("2b2f33")                   # a slot, on the side faces' visible strip
    for x in (12, 13):
        img[13][x] = hexc("ff3a3a") if on else hexc("5a1414")
        img[14][x] = hexc("c02020") if on else hexc("401010")
    return img


write_png(os.path.join(ROOT, "textures", "block", "drone_radar_base.png"), radar_base(False))
write_png(os.path.join(ROOT, "textures", "block", "drone_radar_base_on.png"), radar_base(True))
write_png(os.path.join(ROOT, "textures", "block", "drone_radar_top.png"), panel("666e75", "474d52", "868f96"))

front = panel("33383d", "202428", "4a5056")
for y in range(1, 15):
    for x in range(1, 15):
        front[y][x] = hexc("0a0f0c")
write_png(os.path.join(ROOT, "textures", "block", "radar_screen_front.png"), front)
side = panel("3b4146", "262a2e", "535a60")
for y in range(5, 12, 2):
    for x in range(4, 12):
        side[y][x] = hexc("23272a")                   # vents
write_png(os.path.join(ROOT, "textures", "block", "radar_screen_side.png"), side)

write_png(os.path.join(ROOT, "textures", "block", "drone_alarm_base.png"), panel("4a4f54", "33373b", "646b71"))


def dome(bright):
    img = [[hexc("ff4a3a" if bright else "8c1c14") for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if x % 5 == 0:
                img[y][x] = hexc("ffb0a0" if bright else "a83028")
            if y % 8 == 7:
                img[y][x] = hexc("c02a20" if bright else "5e120c")
    return img


write_png(os.path.join(ROOT, "textures", "block", "drone_alarm_dome.png"), dome(False))
# Going off: two frames, flashing (drone_alarm_dome_on.png.mcmeta).
write_png(os.path.join(ROOT, "textures", "block", "drone_alarm_dome_on.png"), dome(True) + dome(False))

RADAR_MAP = [
    "............a...",
    "............a...",
    "..HHHHHHHHHHHH..",
    "..HBBBBBBBBBBH..",
    "..HBSSSSSSSSBH..",
    "..HBSSggggSSBH..",
    "..HBSgSSlSgSBH..",
    "..HBSgSSlRgSBH..",
    "..HBSgSSlSgSBH..",
    "..HBSgRSSSgSBH..",
    "..HBSSggggSSBH..",
    "..HBSSSSSSSSBH..",
    "..HBBBBBBBBBBH..",
    "..HBkBkBBBrBBH..",
    "..HHHHHHHHHHHH..",
    "................",
]
RADAR_MAP_PAL = {".": T, "a": hexc("9a9a9a"), "H": hexc("23272a"), "B": hexc("4a5a3a"), "S": hexc("06160c"), "g": hexc("2f7a48"),
                 "l": hexc("78ff96"), "R": hexc("ff2a2a"), "k": hexc("1a1a1a"), "r": hexc("ff3a3a")}
write_png(os.path.join(ROOT, "textures", "item", "radar_map.png"), from_art(RADAR_MAP, RADAR_MAP_PAL))
