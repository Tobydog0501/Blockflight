#!/usr/bin/env python3
"""
Draws the radar's scope (textures/gui/radar.png), which the Portable Radar Map and the Radar Screen show. All other textures come with their models, from
gen_models.py. Run from the repo root; needs nothing but Python.
"""
import math
import os

from models.paint import write_png

ROOT = os.path.join("src", "main", "resources", "assets", "blockflight")
T = (0, 0, 0, 0)


def hexc(s): return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)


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

# An enemy on the ground that a scout has marked: just seen, then fading twice.
SPOT = ["..#..", ".###.", "#####", ".###.", "..#.."]
for i, shade in enumerate(("ffa030", "d07c1c", "98590f")):
    for y in range(5):
        for x in range(5):
            if SPOT[y][x] == "#":
                scope[60 + y][96 + i * 6 + x] = hexc(shade)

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
write_png(os.path.join(ROOT, "textures", "gui", "radar.png"), 128, 128, [b"".join(bytes(p) for p in row) for row in scope])
