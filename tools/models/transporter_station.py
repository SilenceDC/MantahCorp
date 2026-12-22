"""The transport bay: a drive-over charging plate between two guide rails.

    python3 tools/models/transporter_station.py
"""
from brad_station import GREY, STEEL, tread
from kit import RESOURCES, Model, _save, armor, flat, metal
from transporter import SHELL


def build(charging):
    m = Model("transporter_station")
    glow = (110, 255, 140) if charging else (255, 190, 60)
    m.bone("base", None, (0, 0, 0))
    m.bone("lights", "base", (0, 0, 0))
    m.box("base", (-9, 0, -22), (9, 1.2, 22), metal(STEEL))
    m.box("base", (-8, 1.2, -21), (8, 2, 21), metal((92, 98, 104), tread))
    m.box("lights", (-1, 1.95, -18), (1, 2.1, 18), flat(glow))
    m.pair("base", (11, 0, -23), (23, .6, 23), metal(GREY))
    m.pair("base", (22, .5, -23), (23.5, 3, 23), armor(SHELL))
    for z in (-22, 18.5):
        m.pair("lights", (22.2, 3, z), (23.3, 3.6, z + 3.5), flat(glow))
    m.bake()
    return m


if __name__ == "__main__":
    for charging in (False, True):
        station = build(charging)
        station.write_block("transporter_station" + ("_charging" if charging else ""), {"lights"})
    _save(RESOURCES / "models/item/transporter_station.json", {"parent": "mantahcorp:block/transporter_station"})
    print(f"transporter_station: {station.cube_count()} boxes, texture {station.texture.shape[1]}x{station.texture.shape[0]}")
