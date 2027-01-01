#!/usr/bin/env python3
"""Generates the item model files and blockstates, most recipes, and what unlocks each of them in the recipe book. Run from the repo root."""
import json
import os

ASSETS = os.path.join("src", "main", "resources", "assets", "blockflight")
DATA = os.path.join("src", "main", "resources", "data", "blockflight")


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


# ---------------------------------------------------------------- item models
# Items are 3D models everywhere but in a slot, where they're a picture of it. The files are written for 1.21.4 and newer (items/); older versions read
# models/item/, which their build scripts turn into the form they want.
def rounded(v): return [round(x, 3) for x in v]


def pose(rotation, translation, scale):
    return {"rotation": rounded(rotation), "translation": rounded(translation), "scale": [round(scale, 3)] * 3}


def display(first, third, ground=0.5, fixed=((0, 0, 0), (0, 0, 0), 0.9), **more):
    """
    How an item is held. Its model fills one block; every pose is a rotation, a move (pixels) and a size. "fixed" is an item frame; a shelf (1.21.9 and newer)
    shows things from the other side, so there it's turned by half a turn.
    """
    (rx, ry, rz), (x, y, z), size = fixed
    d = {"firstperson_righthand": pose(*first), "thirdperson_righthand": pose(*third),
         "ground": pose((0, 0, 0), (0, 2, 0), ground), "fixed": pose(*fixed), "on_shelf": pose((-rx, (ry + 180) % 360, rz), (-x, y, -z), size)}
    d.update({k: pose(*v) for k, v in more.items()})
    return d


def item_model(name, obj):
    write(os.path.join(ASSETS, "models", "item", name + ".json"), obj)


def pictured(item, model, cases=()):
    """An item that shows this model, and its picture in a slot. cases: other models in other places."""
    texture = "blockflight:item/" + item
    slot = {"type": "minecraft:model", "model": texture + "_slot"}
    write(os.path.join(ASSETS, "items", item + ".json"),
          {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
                     "cases": [{"when": "gui", "model": slot}] + list(cases), "fallback": model}})
    # The picture on one flat face; "generated" items would get a side for every pixel at its edge.
    item_model(item + "_slot", {"gui_light": "front", "textures": {"particle": texture, "slot": texture},
                                "elements": [{"from": [0, 0, 8], "to": [16, 16, 8], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#slot"}}}]})


def mesh(item, name, part=None):
    """A model from meshes/, drawn by the mod (client/render/MeshItems.java) and held as models/item/<item>.json says."""
    return {"type": "minecraft:special", "base": "blockflight:item/" + item, "model": dict({"type": "blockflight:mesh", "mesh": name}, **({"part": part} if part else {}))}


def held(item, poses, texture=None):
    item_model(item, {"textures": {"particle": "blockflight:item/" + (texture or item)}, "display": poses})


def mesh_item(item, name, poses, part=None, head=None):
    pictured(item, mesh(item, name, part), [{"when": "head", "model": mesh(item, name, head)}] if head else [])
    held(item, poses)


FACING_OUT = (-90, 180, 0)   # turned so that its top faces out of an item frame
# Drones as big as in the world: 5" 30 cm, 3" 19, 7" 40, 10" 56 (the third person hand is 0.9375 of a block's scale).
for item, name, cm in (("drone_3in", "drone_3in", 19.2), ("drone", "drone_5in", 29.6), ("drone_7in", "drone_7in", 40), ("drone_10in", "drone_10in", 56.2)):
    k = cm / 93.75
    mesh_item(item, name, display(((14, 28, 0), (-3.2, 4.6, -1.0 - 3 * k), 0.55 + 0.35 * k), ((75, 0, 0), (0, 1.5, -2.0), k * 1.1), 0.35 + 0.5 * k, fixed=(FACING_OUT, (0, 0, 0), 0.95)))
# Old names that nobody gets any more (ModItems.OLD_NAMES) look like the 5" drone.
for old in ("kamikaze_drone", "creative_kamikaze_drone"):
    with open(os.path.join(ASSETS, "items", "drone.json")) as f: write(os.path.join(ASSETS, "items", old + ".json"), json.load(f))
    item_model(old, {"parent": "blockflight:item/drone"})
for size, k in (("3in", 0.7), ("5in", 0.85), ("7in", 1.0), ("10in", 1.15)):
    item = "lipo_battery" + ("" if size == "5in" else "_" + size)
    mesh_item(item, "lipo_" + size, display(((12, -62, 0), (-1.0, 3.8, 0), 0.55 * k), ((0, 90, 0), (0, 2.5, 1), 0.34 * k), 0.4 * k, fixed=((0, 90, 0), (0, 0, 0), 0.9)))
mesh_item("radio", "radio", display(((58, 6, 0), (-3.6, 5.4, -1.0), 0.66), ((60, 0, 0), (0, 2.5, -1.5), 0.42), 0.4, fixed=(FACING_OUT, (0, 0, 0), 0.9)))
mesh_item("radar_map", "radar_map", display(((62, 4, 0), (-7.0, 4.6, -1.0), 0.62), ((60, 0, 0), (0, 3.0, -1.5), 0.44), 0.45, fixed=(FACING_OUT, (0, 0, 0), 0.95)))
mesh_item("goggles", "goggles", display(((8, 148, 0), (-2.6, 5.2, -1.0), 0.60), ((75, 0, 0), (0, 2.5, -1.5), 0.42), 0.45, fixed=((0, 0, 0), (0, 0, 0), 0.9),
                                        head=((0, 0, 0), (0, 0, 0), 1)), head="worn")
for item, k in (("vtx_1w", 0.52), ("vtx_1g3", 0.64)):
    mesh_item(item, item, display(((20, -34, 0), (-1.6, 4.8, 0), k), ((75, 0, 0), (0, 3.0, -1.0), 0.65 * k), 0.8 * k, fixed=((-34, 222, 0), (0, 0, -4), 0.95)))
mesh_item("fiber_spool", "fiber_spool", display(((14, -30, 0), (-1.8, 4.4, 0), 0.48), ((75, 0, 0), (0, 3.0, -1.0), 0.32), 0.40, fixed=((-34, 222, 0), (0, 0, -3), 0.9)))
mesh_item("spare_props", "spare_props", display(((52, 0, 0), (-2.0, 4.8, 0), 0.56), ((75, 0, 0), (0, 2.5, -1.5), 0.36), 0.42, fixed=(FACING_OUT, (0, 0, 0), 0.9)))
# Warheads: these poses are for 900 g; the game draws heavier ones bigger.
for item in ("he_warhead", "thermal_warhead", "ap_warhead", "creative_warhead", "dummy_payload"):
    mesh_item(item, "payloads", display(((10, 38, 0), (-2.4, 4.6, -1.0), 0.50), ((62, 0, 0), (0, 3.5, -2.5), 0.40), 0.42, fixed=((0, 90, 0), (0, 0, 0), 0.8)))
mesh_item("interceptor_missile", "interceptor_missile", display(((12, 40, 0), (-2.2, 3.6, -1.0), 0.95), ((62, 0, 0), (0, 3.5, -3.0), 0.72), 0.6, fixed=((0, 90, 45), (0, 0, 0), 1.0)))
mesh_item("payload_dropper", "payloads", display(((-14, 62, 0), (-1.6, 4.4, 0), 0.62), ((0, 0, 0), (0, 2.5, 1), 0.40), 0.45, fixed=((0, 90, 0), (0, 0, 0), 0.8)), part="dropper")

mesh_item("scout_component", "payloads", display(((-10, 200, 0), (-1.8, 5.6, 0), 0.95), ((62, 0, 0), (0, 3.5, -1.5), 0.55), 0.6, fixed=((-20, 200, 0), (0, 0, 0), 1.3)), part="scout")
# The Handheld Radar: like a tablet, its scope towards whoever holds it.
mesh_item("handheld_radar", "handheld_radar", display(((58, 5, 0), (-5.0, 4.9, -1.0), 0.60), ((60, 0, 0), (0, 3.0, -1.5), 0.40), 0.42, fixed=(FACING_OUT, (0, 0, 0), 0.9)))

# The Direction Finder: held out in front, its antenna where one looks.
mesh_item("direction_finder", "direction_finder", display(((9, 9, 0), (-3.4, 4.4, -3.4), 0.86), ((72, 0, 0), (0, 1.5, -3.4), 0.8), 0.6, fixed=((0, 90, 0), (0, 0, 0), 1.0)))

mesh_item("drone_crew", "drone_crew", display(((8, 34, 0), (-1.6, 3.0, -1.0), 0.62), ((75, 0, 0), (0, 2.5, -1.5), 0.40), 0.5, fixed=((0, 0, 0), (0, 0, 0), 0.9)))

# The Handheld Jammer: carried with its barrels down, and aimed while it's jamming, when both arms point forward. In the first person that pose makes up for
# the way Minecraft turns a bow as it's drawn.
aiming = {"type": "minecraft:condition", "property": "minecraft:using_item", "on_true": mesh("handheld_jammer_aimed", "handheld_jammer"), "on_false": mesh("handheld_jammer", "handheld_jammer")}
pictured("handheld_jammer", aiming)
held("handheld_jammer", display(((6, 14, 0), (-1.6, 1.3, -1.3), 1.2), ((38, 0, 0), (0, 2.0, -3.0), 0.9), 0.7, fixed=((0, 90, 0), (0, 0, 0), 1.0)))
held("handheld_jammer_aimed", display(((21.2, 14, 4), (-0.17, 0, -1.33), 1.15), ((0, 0, 0), (0, 1.0, -3.0), 0.9)), "handheld_jammer")


# ---------------------------------------------------------------- recipes
def shaped(name, pattern, key, result, count=1):
    r = {"type": "minecraft:crafting_shaped", "category": "equipment", "key": key, "pattern": pattern,
         "result": {"id": result}}
    if count > 1:
        r["result"]["count"] = count
    write(os.path.join(DATA, "recipe", name + ".json"), r)


def shapeless(name, ingredients, result, components=None):
    r = {"type": "minecraft:crafting_shapeless", "category": "equipment", "ingredients": ingredients,
         "result": {"id": result}}
    if components:
        r["result"]["components"] = components
    write(os.path.join(DATA, "recipe", name + ".json"), r)


MEMBRANE, IRON, EYE, REDSTONE = "minecraft:phantom_membrane", "minecraft:iron_ingot", "minecraft:ender_eye", "minecraft:redstone"
# Drones: the 5" (drone.json) is P P / IEI / PRP.
shaped("drone_3in", ["S S", "IEI", "SRS"], {"S": "minecraft:stick", "I": IRON, "E": EYE, "R": REDSTONE}, "blockflight:drone_3in")
shaped("drone_7in", ["PIP", "IEI", "PRP"], {"P": MEMBRANE, "I": IRON, "E": EYE, "R": REDSTONE}, "blockflight:drone_7in")
shaped("drone_10in", ["PIP", "IEI", "PBP"], {"P": MEMBRANE, "I": IRON, "E": EYE, "B": "minecraft:redstone_block"},
       "blockflight:drone_10in")

# LiPos: the 5" (lipo_battery.json) is CSC / CRC / CRC; a recharge is the pack plus redstone.
COPPER, SLIME, BLOCK = "minecraft:copper_ingot", "minecraft:slime_ball", "minecraft:redstone_block"
shaped("lipo_battery_3in", ["CSC", "CRC"], {"C": COPPER, "S": SLIME, "R": REDSTONE}, "blockflight:lipo_battery_3in")
shaped("lipo_battery_7in", ["CSC", "CBC", "CRC"], {"C": COPPER, "S": SLIME, "R": REDSTONE, "B": BLOCK}, "blockflight:lipo_battery_7in")
shaped("lipo_battery_10in", ["CSC", "CBC", "CBC"], {"C": COPPER, "S": SLIME, "B": BLOCK}, "blockflight:lipo_battery_10in")
for size, dust in (("3in", 1), ("7in", 2), ("10in", 3)):
    item = "blockflight:lipo_battery_" + size
    shapeless("lipo_battery_" + size + "_recharge", [item] + [REDSTONE] * dust, item, {"blockflight:battery_charge": 1.0})

shaped("payload_dropper", ["IDI", " R "], {"I": IRON, "D": "minecraft:dropper", "R": REDSTONE}, "blockflight:payload_dropper")

# Video transmitters (a lightning rod is the antenna).
ROD, GOLD = "minecraft:lightning_rod", "minecraft:gold_ingot"
shaped("vtx_1w", ["CLC", "RGR"], {"C": COPPER, "L": ROD, "R": REDSTONE, "G": GOLD}, "blockflight:vtx_1w")
shaped("vtx_1g3", [" L ", "GBG", "GEG"], {"L": ROD, "G": GOLD, "B": BLOCK, "E": "minecraft:ender_pearl"}, "blockflight:vtx_1g3")

shaped("fiber_spool", ["GGG", "RIR", "GGG"], {"G": "minecraft:glass", "R": REDSTONE, "I": IRON}, "blockflight:fiber_spool")

# Warheads: a casing plus 1..8 TNT (casings since 0.6.5: HE copper, thermal redstone, AP iron).
for kind, casing in (("he", COPPER), ("thermal", REDSTONE), ("ap", IRON)):
    for tnt in range(1, 9):
        name = kind + "_warhead" + ("" if tnt == 1 else "_%d_tnt" % tnt)
        shapeless(name, [casing] + ["minecraft:tnt"] * tnt, "blockflight:" + kind + "_warhead", {"blockflight:tnt": tnt})


# A dummy is filled with sand instead: as much of it as a warhead has TNT, and weighs as much.
DUMMIES = ["dummy_payload" + ("" if sand == 1 else "_%d_sand" % sand) for sand in range(1, 9)]
for sand, name in enumerate(DUMMIES, 1):
    shapeless(name, ["minecraft:blue_dye"] + ["minecraft:sand"] * sand, "blockflight:dummy_payload", {"blockflight:dummy_payload": sand})

shaped("scout_component", [" R ", "CSC", " I "], {"R": REDSTONE, "C": COPPER, "S": "minecraft:spyglass", "I": IRON}, "blockflight:scout_component")


# ---------------------------------------------------------------- blocks (their models: gen_models.py)
def drop_self(name, **state):
    """state: the one the block has to be in, for blocks of two halves. Written twice: Minecraft 26 spells conditions another way, and each version skips the other's."""
    entry, explosion = {"type": "minecraft:item", "name": "blockflight:" + name}, "minecraft:survives_explosion"
    if state:
        entry["conditions"] = [{"condition": "minecraft:block_state_property", "block": "blockflight:" + name, "properties": state}]
        entry["condition"] = {"type": "minecraft:match_block", "blocks": "blockflight:" + name, "state": state}
    write(os.path.join(DATA, "loot_table", "blocks", name + ".json"),
          {"type": "minecraft:block",
           "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [entry], "conditions": [{"condition": explosion}], "condition": {"type": explosion}}],
           "random_sequence": "blockflight:blocks/" + name})


def block_item(name, model_name, first, **more):
    pictured(name, {"type": "minecraft:model", "model": "blockflight:item/" + name})
    item_model(name, {"parent": "blockflight:block/" + model_name, "display": {k: pose(*v) for k, v in dict(more, firstperson_righthand=first).items()}})


def variants(name, states):
    write(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": {k: dict({"model": "blockflight:block/" + m}, **({"y": y} if y else {})) for k, m, y in states}})


for name in ("drone_jammer", "drone_radar", "drone_alarm"):
    variants(name, [("powered=false", name, 0), ("powered=true", name + "_on", 0)])
    drop_self(name)
FACING = (("north", 0), ("east", 90), ("south", 180), ("west", 270))
variants("radar_screen", [("facing=" + f, "radar_screen", y) for f, y in FACING])
drop_self("radar_screen")
variants("drone_interceptor", [("facing=%s,half=lower,powered=%s" % (f, on), "drone_interceptor_stand" + ("_on" if on == "true" else ""), y) for f, y in FACING for on in ("false", "true")]
         + [("facing=%s,half=upper,missiles=%d" % (f, n), "drone_interceptor_tubes_%d" % n, y) for f, y in FACING for n in range(5)])
drop_self("drone_interceptor", half="lower")
variants("antenna_mast", [("", "antenna_mast", 0)])
drop_self("antenna_mast")
write(os.path.join(ASSETS, "blockstates", "drone_net.json"), {"variants": {"axis=" + a: dict({"model": "blockflight:block/drone_net"}, **turn) for a, turn in (("x", {"y": 90}), ("y", {"x": 90}), ("z", {}))}})
drop_self("drone_net")
# (TaCZ's bullets go through what's in this list.)
write(os.path.join("src", "main", "resources", "data", "tacz", "tags", "block", "bullet_ignore.json"), {"replace": False, "values": ["blockflight:drone_net"]})
# The placed radar's antenna turns (RadarRenderer); the item has it standing still.
# With its antennas the jammer is nearly two blocks high.
block_item("drone_jammer", "drone_jammer", ((4, 150, 0), (-1.0, 1.0, 0), 0.40), on_shelf=((0, 180, 0), (0, 0, 0), 0.85))
block_item("drone_radar", "drone_radar_item", ((6, 150, 0), (-1.0, 3.4, 0), 0.44))
block_item("radar_screen", "radar_screen", ((4, 150, 0), (-1.0, 2.4, 0), 0.40))
block_item("drone_alarm", "drone_alarm", ((8, 20, 0), (-1.2, 5.0, 0), 0.50), fixed=((0, 0, 0), (0, 1.8, 0), 0.7))

block_item("antenna_mast", "antenna_mast", ((6, 150, 0), (-1.0, 2.6, 0), 0.46))
block_item("drone_net", "drone_net", ((0, 20, 0), (-1.0, 3.2, 0), 0.5))

# It's two blocks high; its item model has the middle of both in the middle.
block_item("drone_interceptor", "drone_interceptor_item", ((4, 150, 0), (-1.0, 4.6, 0), 0.27), thirdperson_righthand=((75, 45, 0), (0, 2.5, 0), 0.27),
           ground=((0, 0, 0), (0, 4, 0), 0.2), fixed=((0, 0, 0), (0, 0, 0), 0.4), on_shelf=((0, 180, 0), (0, 0, 0), 0.5))

PANE = "minecraft:glass_pane"
shaped("drone_radar", ["CEC", " L ", "IBI"], {"C": COPPER, "E": EYE, "L": ROD, "I": IRON, "B": BLOCK}, "blockflight:drone_radar")
shaped("radar_map", ["L  ", "CPC", "IRI"], {"L": ROD, "C": COPPER, "P": PANE, "I": IRON, "R": REDSTONE}, "blockflight:radar_map")
shaped("radar_screen", ["III", "PPP", "CRC"], {"I": IRON, "P": PANE, "C": COPPER, "R": REDSTONE}, "blockflight:radar_screen")
shaped("drone_alarm", [" G ", "INI", "IRI"], {"G": "minecraft:red_stained_glass", "I": IRON, "N": "minecraft:note_block", "R": REDSTONE},
       "blockflight:drone_alarm")
shaped("drone_interceptor", ["DID", "IRI", "IBI"], {"D": "minecraft:dispenser", "I": IRON, "R": REDSTONE, "B": "minecraft:iron_block"}, "blockflight:drone_interceptor")
shaped("interceptor_missile", [" I ", "ITI", "RGR"], {"I": IRON, "T": "minecraft:tnt", "R": REDSTONE, "G": "minecraft:gunpowder"}, "blockflight:interceptor_missile")

shaped("handheld_radar", ["CEC", "IPI", " R "], {"C": COPPER, "E": EYE, "I": IRON, "P": PANE, "R": REDSTONE}, "blockflight:handheld_radar")
shaped("direction_finder", ["LLL", "CNC", " R "], {"L": ROD, "C": COPPER, "N": "minecraft:compass", "R": REDSTONE}, "blockflight:direction_finder")
shaped("antenna_mast", [" L ", "CRC", " I "], {"L": ROD, "C": COPPER, "R": REDSTONE, "I": IRON}, "blockflight:antenna_mast")
shaped("drone_net", ["SSS", "SKS", "SSS"], {"S": "minecraft:string", "K": "minecraft:stick"}, "blockflight:drone_net", 8)

# ---------------------------------------------------------------- the recipe book
def unlock(names, *items):
    """The recipe book shows these recipes once the player has had one of these items: what's special about the recipe, or what its result goes with."""
    for name in names if isinstance(names, (list, tuple)) else (names,):
        has = {"has_" + i.split(":")[1]: {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [i]}]}} for i in items}
        write(os.path.join(DATA, "advancement", "recipes", name + ".json"),
              {"parent": "minecraft:recipes/root", "criteria": has, "requirements": [list(has)], "rewards": {"recipes": ["blockflight:" + name]}})


DRONES = ["blockflight:drone_3in", "blockflight:drone", "blockflight:drone_7in", "blockflight:drone_10in"]
unlock(["drone_3in", "drone", "drone_7in", "drone_10in", "goggles", "radio", "drone_radar"], EYE, *DRONES)
for size in ("_3in", "", "_7in", "_10in"):
    unlock("lipo_battery" + size, SLIME, "blockflight:drone" + size)
    unlock("lipo_battery" + size + "_recharge", "blockflight:lipo_battery" + size)
unlock(["spare_props", "vtx_1w", "vtx_1g3"], *DRONES)
unlock(["antenna_mast", "direction_finder"], ROD, "blockflight:radio")
unlock("drone_net", "minecraft:string")
unlock("fiber_spool", *DRONES[1:])
unlock("payload_dropper", "minecraft:dropper", *DRONES[1:])
unlock([kind + "_warhead" + ("" if tnt == 1 else "_%d_tnt" % tnt) for kind in ("he", "thermal", "ap") for tnt in range(1, 9)], "minecraft:tnt")
unlock(DUMMIES, *DRONES[1:])
unlock("scout_component", "minecraft:spyglass", *DRONES)
unlock("handheld_radar", EYE, "blockflight:drone_radar")
unlock(["handheld_jammer", "drone_jammer"], ROD, *DRONES)
unlock(["radar_map", "radar_screen", "drone_alarm", "drone_interceptor"], "blockflight:drone_radar")
unlock("interceptor_missile", "blockflight:drone_interceptor")
print("data written")
