#!/usr/bin/env python3
"""Generates the item models and recipes for drones, LiPos, warheads, the dropper, VTXs and the radar. Run from the repo root."""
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


# ---------------------------------------------------------------- radar, its displays and the alarm
def model(name, obj):
    write(os.path.join(ASSETS, "models", name + ".json"), obj)


def box(a, b, sides, top=None, uv=None):
    faces = {}
    for f in ("north", "south", "east", "west", "up", "down"):
        faces[f] = {"texture": top if top and f in ("up", "down") else sides}
        if uv and not (top and f in ("up", "down")):
            faces[f]["uv"] = uv
    return {"from": a, "to": b, "faces": faces}


def drop_self(name):
    write(os.path.join(DATA, "loot_table", "blocks", name + ".json"),
          {"type": "minecraft:block",
           "pools": [{"rolls": 1, "bonus_rolls": 0,
                      "entries": [{"type": "minecraft:item", "name": "blockflight:" + name}],
                      "conditions": [{"condition": "minecraft:survives_explosion"}]}],
           "random_sequence": "blockflight:blocks/" + name})


def block_item(name, model_name):
    write(os.path.join(ASSETS, "items", name + ".json"),
          {"model": {"type": "minecraft:model", "model": "blockflight:" + model_name}})
    model("item/" + name, {"parent": "blockflight:" + model_name})


BLOCK_PARENT = "minecraft:block/block"
BLOCK_TEX = "blockflight:block/"
radar_body = [box([1, 0, 1], [15, 4, 15], "#base", "#top"), box([6, 4, 6], [10, 9, 10], "#top")]
for suffix in ("", "_on"):
    model("block/drone_radar" + suffix,
          {"parent": BLOCK_PARENT, "textures": {"base": BLOCK_TEX + "drone_radar_base" + suffix, "top": BLOCK_TEX + "drone_radar_top",
                                                "particle": BLOCK_TEX + "drone_radar_top"}, "elements": radar_body})
write(os.path.join(ASSETS, "blockstates", "drone_radar.json"),
      {"variants": {"powered=false": {"model": BLOCK_TEX + "drone_radar"}, "powered=true": {"model": BLOCK_TEX + "drone_radar_on"}}})
# The placed block's antenna turns (RadarRenderer); the item has it standing still.
model("block/drone_radar_item",
      {"parent": BLOCK_PARENT, "textures": {"base": BLOCK_TEX + "drone_radar_base", "top": BLOCK_TEX + "drone_radar_top",
                                            "particle": BLOCK_TEX + "drone_radar_top"},
       "elements": radar_body + [box([1, 9, 7], [15, 16, 9], "#top"), box([7, 11.5, 4], [9, 13.5, 7], "#base")]})
block_item("drone_radar", "block/drone_radar_item")
drop_self("drone_radar")

model("block/radar_screen", {"parent": "minecraft:block/orientable",
                             "textures": {"top": BLOCK_TEX + "radar_screen_side", "front": BLOCK_TEX + "radar_screen_front",
                                          "side": BLOCK_TEX + "radar_screen_side"}})
write(os.path.join(ASSETS, "blockstates", "radar_screen.json"),
      {"variants": {"facing=" + f: dict({"model": BLOCK_TEX + "radar_screen"}, **({"y": y} if y else {}))
                    for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
block_item("radar_screen", "block/radar_screen")
drop_self("radar_screen")

for suffix in ("", "_on"):
    model("block/drone_alarm" + suffix,
          {"parent": BLOCK_PARENT, "textures": {"base": BLOCK_TEX + "drone_alarm_base", "dome": BLOCK_TEX + "drone_alarm_dome" + suffix,
                                                "particle": BLOCK_TEX + "drone_alarm_base"},
           "elements": [box([3, 0, 3], [13, 4, 13], "#base"), box([5, 4, 5], [11, 11, 11], "#dome")]})
write(os.path.join(ASSETS, "blockstates", "drone_alarm.json"),
      {"variants": {"powered=false": {"model": BLOCK_TEX + "drone_alarm"}, "powered=true": {"model": BLOCK_TEX + "drone_alarm_on"}}})
write(os.path.join(ASSETS, "textures", "block", "drone_alarm_dome_on.png.mcmeta"), {"animation": {"frametime": 5}})
block_item("drone_alarm", "block/drone_alarm")
drop_self("drone_alarm")

write(os.path.join(ASSETS, "items", "radar_map.json"), {"model": {"type": "minecraft:model", "model": "blockflight:item/radar_map"}})
model("item/radar_map", {"parent": "minecraft:item/generated", "textures": {"layer0": "blockflight:item/radar_map"}})

PANE = "minecraft:glass_pane"
shaped("drone_radar", ["CEC", " L ", "IBI"], {"C": COPPER, "E": EYE, "L": ROD, "I": IRON, "B": BLOCK}, "blockflight:drone_radar")
shaped("radar_map", ["L  ", "CPC", "IRI"], {"L": ROD, "C": COPPER, "P": PANE, "I": IRON, "R": REDSTONE}, "blockflight:radar_map")
shaped("radar_screen", ["III", "PPP", "CRC"], {"I": IRON, "P": PANE, "C": COPPER, "R": REDSTONE}, "blockflight:radar_screen")
shaped("drone_alarm", [" G ", "INI", "IRI"], {"G": "minecraft:red_stained_glass", "I": IRON, "N": "minecraft:note_block", "R": REDSTONE},
       "blockflight:drone_alarm")
print("data written")
