#!/usr/bin/env python3
"""
Builds the 3D models of the drones, items and blocks (see tools/models/) and writes, below src/main/resources/assets/blockflight:

  meshes/<model>.obj                       the shapes of what the mod draws itself, in centimetres (opens in Blender)
  textures/entity/<sheet>.png, _n, _s      their texture, and its normal and specular map for shader packs (LabPBR)
  models/block/, textures/block/           the blocks, as Minecraft's own block models
  textures/item/<item>.png                 the pictures in the inventory's slots
  icon.png                                 the mod's icon

Run from the repo root: python3 tools/gen_models.py [model...]. Needs nothing but Python; takes about ten seconds. How items are held is in gen_data.py.
"""
import json
import math
import os
import sys
from multiprocessing import Pool

from models import blocks, drones, gear, paint, parts, payloads, shade

ROOT = os.path.join("src", "main", "resources", "assets", "blockflight")


def number(v): return "0" if abs(v) < 0.0005 else ("%.3f" % v).rstrip("0").rstrip(".")


def write_obj(name, sheet_name, sheet, groups, pivots=None, size=None):
    """The model as an .obj file. Corners carry their shade as a colour after the position, as Blender and others read it."""
    out = ["# Made by tools/gen_models.py. Centimetres, y up, a drone's nose points to -z.", "usemtl " + sheet_name]
    for k, p in (pivots or {}).items(): out.append("# pivot %s %s" % (k, " ".join(map(number, p))))
    if size: out.append("# size " + number(size))
    seen, count = ({}, {}, {}), [0, 0, 0]
    def index(kind, text):
        if text not in seen[kind]:
            count[kind] += 1
            seen[kind][text] = count[kind]
            out.append(("v ", "vt ", "vn ")[kind] + text)
        return seen[kind][text]
    for group, shape in groups.items():
        out.append("g " + group)
        for f in shape.faces:
            corners = []
            n = index(2, " ".join(map(number, f.n)))
            for p, (u, v), c in zip(f.p, f.uv, f.c):
                q = f.piece
                a = index(0, " ".join(map(number, p)) + (" " + number(c)) * 3)
                b = index(1, "%.5f %.5f" % ((q.x + u * q.w) / sheet.w, 1 - (q.y + v * q.h) / sheet.h))
                corners.append("%d/%d/%d" % (a, b, n))
            out.append("f " + " ".join(corners))
    path = os.path.join(ROOT, "meshes", name + ".obj")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f: f.write("\n".join(out) + "\n")
    return sum(len(s.faces) for s in groups.values())


# What stands still on a drone: these parts throw shadows on each other, and on the pack and the antennas.
BODY = ("frame", "arms", "legs", "feet")


def bake(groups, pool=1):
    for name, s in groups.items():
        around = [k for k in BODY if k in groups and k != name] if name.startswith(BODY + ("pack", "vtx")) else ()
        shade.bake(s.faces, [f for k in around for f in groups[k].faces], pool=pool)


def drone(frame):
    m = parts.Paints(drones.DENSITY[frame])
    near, far = drones.Drone(m, frame), drones.Drone(m, frame, False)
    m.sheet.pack()
    name = "drone_" + frame
    wide = 2 * (near.reach + near.motor.prop_radius)
    for d, n in ((near, name), (far, name + "_far")):
        bake(d.groups)
        write_obj(n, name, m.sheet, d.groups, d.pivots, wide)
    m.sheet.save(os.path.join(ROOT, "textures", "entity"), name)
    bare = assembled(near, pack=False)
    slot("drone" + ("" if frame == "5in" else "_" + frame), bare, (-0.55, 1.15, -0.9))
    if frame == "5in":
        # The mod's icon.
        rows = shade.render(assembled(near), 128, 128, shade.frame(assembled(near), (-0.6, 0.85, -0.95), 22, 0.05), 5, studio=True, background=(0.114, 0.141, 0.188))
        paint.write_png(os.path.join(ROOT, "icon.png"), 128, 128, rows)
    return name, m.sheet


def assembled(d, pack=True, vtx="400mw", tilt=30.0, spin=(10, 40, 70, 20), left=(100, 100, 100, 100)):
    """All faces of a drone where the game puts them."""
    out = []
    def put(name, move=lambda s: s): out.extend(move(d.groups[name]).faces if name in d.groups else ())
    for name in BODY: put(name)
    put("camera", lambda s: s.turn("x", tilt).move(*d.pivots["camera"]))
    put("vtx_" + vtx)
    if pack:
        put("pack")
        put("glow")
    r = d.pivots["motor"][0]
    for i, (sx, sz) in enumerate(drones.SIGNS):
        ccw = i in (0, 3)
        a = spin[i] * (1 if ccw else -1)
        put("bell", lambda s: s.turn("y", a).move(sx * r, 0, sz * r))
        for b in range(3):
            def place(s):
                s = s.turn("y", 120 * b)
                return (s if ccw else s.mirror("x")).turn("y", a).move(sx * r, 0, sz * r)
            put("blade_%d" % left[i], place)
    return out


def slot(name, faces, view, fov=20.0, up=(0.0, 1.0, 0.0)):
    """A picture for the inventory, 64 x 64."""
    cam = shade.frame(faces, view, fov, 0.02, up=up)
    paint.write_png(os.path.join(ROOT, "textures", "item", name + ".png"), 64, 64, shade.render(faces, 64, 64, cam, 6, studio=True))


def item(name, g):
    g.m.sheet.pack()
    bake(g.groups)
    b = [f(s.bounds()[i] for s in g.groups.values()) for f, i in ((min, 0), (min, 1), (min, 2), (max, 3), (max, 4), (max, 5))]
    write_obj(name, name, g.m.sheet, g.groups, g.pivots, g.size or max(b[i + 3] - b[i] for i in range(3)))
    g.m.sheet.save(os.path.join(ROOT, "textures", "entity"), name)
    if g.view: slot(g.slot or name, [f for k in ("item", "glow") if k in g.groups for f in g.groups[k].faces], g.view, up=g.up)
    return name, g.m.sheet


def hanging():
    """Warheads, bombs and the dropper, near and far on one sheet."""
    m = parts.Paints(6.0)
    near, far = payloads.Payloads(m), payloads.Payloads(m, False)
    m.sheet.pack()
    for p, name in ((near, "payloads"), (far, "payloads_far")):
        bake(p.groups)
        write_obj(name, "payloads", m.sheet, p.groups, size=12)
    m.sheet.save(os.path.join(ROOT, "textures", "entity"), "payloads")
    for item_name, part in (("he_warhead", "he"), ("thermal_warhead", "thermal"), ("ap_warhead", "ap"), ("creative_warhead", "he_creative")):
        slot(item_name, near.groups[part].faces, (-0.75, 0.45, -0.75))
    slot("payload_dropper", near.groups["dropper"].faces, (-0.8, -0.35, -0.6))
    slot("dummy_payload", near.groups["dummy"].faces, (-0.75, 0.45, -0.75))
    slot("scout_component", near.groups["scout"].faces, (-0.72, -0.18, -0.85))
    return "payloads", m.sheet


def block(name):
    """The block models with their texture, the mesh of what turns, and the picture for the slot."""
    entity = os.path.join(ROOT, "textures", "entity")
    made = {}
    if name == "drone_jammer":
        made[name] = blocks.jammer(False)
        made[name + "_on"] = blocks.jammer(True, made[name].m)
        view, picture = (-0.62, 0.5, -1.0), made[name + "_on"]
    elif name == "drone_radar":
        made[name] = blocks.radar_base(False)
        made[name + "_on"] = blocks.radar_base(True, made[name].m)
        made[name + "_item"] = picture = blocks.radar_antenna(blocks.radar_base(False, made[name].m))
        view = (-0.62, 0.45, -1.0)
        turning = blocks.radar_antenna(blocks.Block())
        turning.m.sheet.back = None
        shape = turning.shape().move(-8, 0, -8)
        turning.m.sheet.pack()
        bake({"antenna": shape})
        write_obj("radar_antenna", "radar_antenna", turning.m.sheet, {"antenna": shape})
        turning.m.sheet.save(entity, "radar_antenna")
    elif name == "drone_alarm":
        made[name] = picture = blocks.alarm(False)
        made[name + "_on"] = blocks.alarm(True, made[name].m)
        view = (-0.62, 0.45, -1.0)
        m = parts.Paints(blocks.DETAIL)
        light = blocks.beacon(m)
        m.sheet.pack()
        write_obj("alarm_light", "alarm_light", m.sheet, light)
        m.sheet.save(entity, "alarm_light")
    elif name == "drone_interceptor":
        made[name + "_stand"] = stand = blocks.interceptor_stand(False)
        made[name + "_stand_on"] = blocks.interceptor_stand(True, stand.m)
        for n in range(5): made[name + "_tubes_%d" % n] = blocks.interceptor_tubes(n, stand.m)
        made[name + "_item"] = picture = blocks.interceptor_item(stand.m)
        view = (-0.7, 0.35, -1.0)
    elif name == "antenna_mast":
        made[name] = picture = blocks.mast()
        view = (-0.62, 0.35, -1.0)
    else:
        made[name] = picture = blocks.screen()
        view = (-0.62, 0.4, -1.0)
    sheet = picture.m.sheet
    faces = picture.shape().faces
    # Asking for the boxes' files makes the textures of their sides; only then is it known where those go on the sheet.
    for b in made.values(): b.elements(1, 1)
    sheet.pack(square=True)
    sheet.save(os.path.join(ROOT, "textures", "block"), name)
    for n, b in made.items():
        texture = "blockflight:block/" + name
        with open(os.path.join(ROOT, "models", "block", n + ".json"), "w") as f:
            json.dump({"parent": "minecraft:block/block", "textures": {"all": texture, "particle": texture}, "elements": b.elements(sheet.w, sheet.h)}, f, separators=(",", ":"))
            f.write("\n")
    shade.bake(faces, reach=6, strength=0.45, pool=1)
    slot(name, faces, view)
    return name, sheet


def prop_disc():
    """The blur of a prop that turns too fast to see, from above: three soft lobes and the bright ring of the tips. White: the game gives it its colour."""
    n = 64
    rows = []
    for y in range(n):
        row = bytearray()
        for x in range(n):
            dx, dy = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if r > 1 or r < 0.09: alpha = 0
            else:
                alpha = 0.42 + 0.17 * math.cos(3 * a + 2.2 * r) + 0.05 * math.cos(21 * r)
                if r > 0.93: alpha += 0.16
                alpha *= min(1, (1.03 - r) * 12) * min(1, 0.45 + r)
            light = 255 if r > 0.93 else 225
            row += bytes((light, light, light, round(255 * max(0, alpha)))) if alpha > 0 else b"\0\0\0\0"
        rows.append(bytes(row))
    paint.write_png(os.path.join(ROOT, "textures", "entity", "prop_disc.png"), n, n, rows)


def fiber():
    """The glass fiber behind a drone, from the side: solid in its middle, softer to both edges. White: the game gives it its colour."""
    across = (30, 120, 220, 255, 255, 220, 120, 30)
    paint.write_png(os.path.join(ROOT, "textures", "entity", "fiber.png"), 8, 8, [bytes((255, 255, 255, a)) * 8 for a in across])


def net():
    """The Anti-Drone Net: strands with knots where they cross, 8 meshes to a block, on one flat face. The pattern goes on from block to block."""
    def picture(path, mesh, thick, edge):
        rows = []
        for y in range(64):
            row = bytearray()
            for x in range(64):
                a, b = x % mesh, y % mesh
                rim = edge and (min(x, y) < edge or max(x, y) >= 64 - edge)
                on = a < thick or b < thick or (a in (thick, mesh - 1) and b in (thick, mesh - 1))      # (the corners: a knot)
                if not on and not rim: row += b"\0\0\0\0"; continue
                # Twisted cord: light and dark along it, the upper side lighter.
                k = 0.86 + 0.20 * ((x + y) % 4 < 2) + (0.12 if b == 0 or a == 0 else 0) + 0.10 * (paint.rnd(x, y, 9) - 0.5)
                row += bytes(round(255 * min(1, max(0, c * k))) for c in ((0.50, 0.54, 0.38) if not rim else (0.40, 0.43, 0.30))) + b"\xff"
            rows.append(bytes(row))
        paint.write_png(os.path.join(ROOT, "textures", path, "drone_net.png"), 64, 64, rows)
    picture("block", 8, 2, 0)
    picture("item", 10, 3, 4)
    side = {"uv": [0, 0, 16, 16], "texture": "#all"}
    with open(os.path.join(ROOT, "models", "block", "drone_net.json"), "w") as f:
        json.dump({"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False, "textures": {"all": "blockflight:block/drone_net", "particle": "blockflight:block/drone_net"},
                   "elements": [{"from": [0, 0, 8], "to": [16, 16, 8], "shade": False, "faces": {"north": side, "south": side}}]}, f, separators=(",", ":"))
        f.write("\n")


def make(name):
    kind, _, rest = name.partition("_")
    if name == "prop_disc": return prop_disc() or name
    if name == "drone_net": return net() or name
    if name == "fiber": return fiber() or name
    if name == "payloads": done = hanging()
    elif name in BLOCKS: done = block(name)
    elif kind == "drone" and rest in drones.DENSITY: done = drone(rest)
    elif kind == "lipo": done = item(name, gear.lipo(rest))
    else: done = item(name, getattr(gear, name)())
    return "%s: sheet %d x %d" % (done[0], done[1].w, done[1].h)


BLOCKS = ["drone_jammer", "drone_radar", "radar_screen", "drone_alarm", "drone_interceptor", "antenna_mast"]
MODELS = BLOCKS + ["drone_3in", "drone_5in", "drone_7in", "drone_10in", "payloads", "lipo_3in", "lipo_5in", "lipo_7in", "lipo_10in", "radio", "goggles", "handheld_jammer", "vtx_1w", "vtx_1g3", "fiber_spool", "spare_props", "radar_map", "handheld_radar", "interceptor_missile", "direction_finder", "drone_crew", "prop_disc", "fiber", "drone_net"]

if __name__ == "__main__":
    with Pool() as pool:
        for line in pool.imap(make, sys.argv[1:] or MODELS): print(line, flush=True)
