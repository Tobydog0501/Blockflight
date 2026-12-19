#!/usr/bin/env python3
"""Generates the item models and recipes for drones, LiPos, warheads, the dropper and VTXs. Run from the repo root."""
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
ITEMS = ["drone_3in", "drone_7in", "drone_10in", "lipo_battery_3in", "lipo_battery_7in", "lipo_battery_10in",
         "he_warhead", "thermal_warhead", "ap_warhead", "creative_warhead", "payload_dropper", "vtx_1w", "vtx_1g3"]
for item in ITEMS:
    write(os.path.join(ASSETS, "items", item + ".json"),
          {"model": {"type": "minecraft:model", "model": "blockflight:item/" + item}})
    write(os.path.join(ASSETS, "models", "item", item + ".json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": "blockflight:item/" + item}})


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

# Warheads: a casing plus 1..8 TNT (casings since 0.6.5: HE copper, thermal redstone, AP iron).
for kind, casing in (("he", COPPER), ("thermal", REDSTONE), ("ap", IRON)):
    for tnt in range(1, 9):
        name = kind + "_warhead" + ("" if tnt == 1 else "_%d_tnt" % tnt)
        shapeless(name, [casing] + ["minecraft:tnt"] * tnt, "blockflight:" + kind + "_warhead", {"blockflight:tnt": tnt})
print("data written")
