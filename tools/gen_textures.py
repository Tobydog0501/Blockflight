#!/usr/bin/env python3
"""Generates the mod's pixel-art textures (no external dependencies). Run from the repo root."""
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

# ---------------------------------------------------------------- entity (64x64)
# Regions match the texOffs used in DroneModel.
tex = [[T for _ in range(64)] for _ in range(64)]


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
write_png(os.path.join(ROOT, "textures", "entity", "drone.png"), tex)

# The Creative Kamikaze Drone's sheet: the same, with a purple payload tube.
rect(32, 28, 28, 14, hexc("8e3fd6"), hexc("7031b0"))
rect(32, 34, 28, 2, hexc("eeeeee"))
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
print("textures written")
