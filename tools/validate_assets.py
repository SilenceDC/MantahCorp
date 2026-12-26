"""Checks that every asset MantahCorp refers to exists. Exits with an error if any check fails."""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/mantahcorp"
JAVA = ROOT / "src/main/java"
errors = []


def check(ok, message):
    if not ok:
        errors.append(message)


def strict_object(pairs):
    keys = [k for k, _ in pairs]
    for key in {k for k in keys if keys.count(k) > 1}:
        errors.append(f"duplicate key {key!r}")
    return dict(pairs)


documents = {}
for path in RES.rglob("*.json"):
    try:
        documents[path] = json.loads(path.read_text("utf-8"), object_pairs_hook=strict_object)
    except ValueError as e:
        errors.append(f"{path.relative_to(ROOT)}: {e}")

lang = documents.get(ASSETS / "lang/en_us.json", {})
sources = {p: p.read_text("utf-8") for p in JAVA.rglob("*.java")}

# Model textures exist.
for path, model in documents.items():
    if "models" in path.parts:
        for ref in model.get("textures", {}).values():
            if ref.startswith("mantahcorp:"):
                check((ASSETS / "textures" / (ref.split(":")[1] + ".png")).is_file(),
                      f"{path.name}: missing texture {ref}")

# Every item has a model and a name.
for text in sources.values():
    for name in re.findall(r'ITEMS\.register\w*\("(\w+)"', text):
        check((ASSETS / f"models/item/{name}.json").is_file(), f"item {name}: missing model")
        check(f"item.mantahcorp.{name}" in lang, f"item {name}: missing name")

# Every block has states, drops, an item and a name, and its states point at real models.
for text in sources.values():
    for name in re.findall(r'(?:BLOCKS\.register\w*|= station)\("(\w+)"', text):
        definition = documents.get(ASSETS / f"blockstates/{name}.json", {})
        states = list(definition.get("variants", {}).values()) + [part["apply"] for part in definition.get("multipart", [])]
        check(states, f"block {name}: missing states")
        for state in states:
            check((ASSETS / f"models/{state['model'].split(':')[1]}.json").is_file(), f"block {name}: missing {state['model']}")
        check((ASSETS / f"models/item/{name}.json").is_file(), f"block {name}: missing item model")
        check((RES / f"data/mantahcorp/loot_table/blocks/{name}.json").is_file(), f"block {name}: drops nothing")
        check(f"block.mantahcorp.{name}" in lang, f"block {name}: missing name")

# Every entity has a name, a model, a texture and animations that only move bones it has.
for text in sources.values():
    for name in re.findall(r'TYPES\.register\("(\w+)"', text):
        check(f"entity.mantahcorp.{name}" in lang, f"entity {name}: missing name")
        if name in ("emp_pulse", "elevator_car"):
            continue  # Drawn by code.
        check((ASSETS / f"textures/entity/{name}.png").is_file(), f"entity {name}: missing texture")
        geometry = documents.get(ASSETS / f"geo/entity/{name}.geo.json")
        clips = documents.get(ASSETS / f"animations/entity/{name}.animation.json")
        check(geometry and clips, f"entity {name}: missing model or animations")
        if geometry and clips:
            bones = geometry["minecraft:geometry"][0]["bones"]
            names = {bone["name"] for bone in bones}
            for bone in bones:
                check(bone.get("parent", bone["name"]) in names, f"entity {name}: unknown parent of {bone['name']}")
            for clip, data in clips["animations"].items():
                for bone in data["bones"]:
                    check(bone in names, f"entity {name}: animation {clip} moves unknown bone {bone}")
            if not clips["animations"]:
                # Moved by code: every bone it asks for by its whole name has to be there.
                for bone in ("root", "paint", "glass", "head", "tail", "steer"):
                    check(bone in names, f"entity {name}: missing bone {bone}")
                continue
            own = {"drone": "DroneEntity.java", "transporter": "TransporterEntity.java", "seaplane": "SeaplaneEntity.java", "water_drone": "WaterDroneEntity.java"}
            users = [t for p, t in sources.items() if (p.name == own[name] if name in own else p.name not in own.values())]
            for clip in re.findall(r'thenLoop\("(\w+)"\)', "".join(users)):
                check(clip in clips["animations"], f"entity {name}: missing animation {clip}")

clips = {clip for path, data in documents.items() if path.name.endswith(".animation.json") for clip in data["animations"]}
for text in sources.values():
    for clip in re.findall(r'thenPlay\("(\w+)"\)|BLAST\w* = "(\w+)"', text):
        check("".join(clip) in clips, f"missing animation {''.join(clip)}")

# Every particle has pictures.
for text in sources.values():
    for name in re.findall(r'PARTICLES\.register\("(\w+)"', text):
        textures = documents.get(ASSETS / f"particles/{name}.json", {}).get("textures", [])
        check(textures, f"particle {name}: missing definition")
        for ref in textures:
            check((ASSETS / f"textures/particle/{ref.split(':')[1]}.png").is_file(), f"particle {name}: missing {ref}")

# Every sound is registered, used, has its files, a subtitle, and nothing comes from the base game but rain and thunder.
sounds = documents.get(ASSETS / "sounds.json", {})
registered = set(re.findall(r'= register\("(\w+)"\)', "".join(t for p, t in sources.items() if p.name == "ModSounds.java")))
check(registered == set(sounds), f"sounds: code and sounds.json differ in {registered ^ set(sounds)}")
everything = "".join(t for p, t in sources.items() if p.name != "ModSounds.java")
for name, entry in sounds.items():
    check(entry.get("subtitle") in lang, f"sound {name}: missing subtitle")
    check(f"ModSounds.{name.upper()}" in everything, f"sound {name}: never played")
    for ref in entry["sounds"]:
        file = ASSETS / f"sounds/{ref.split(':')[1]}.ogg"
        check(file.is_file() and file.read_bytes()[:4] == b"OggS", f"sound {name}: missing {ref}")
for path, text in sources.items():
    for name in re.findall(r"\bSoundEvents\.(\w+)", text):
        check(name in ("LIGHTNING_BOLT_THUNDER", "WEATHER_RAIN", "WEATHER_RAIN_ABOVE"), f"{path.name}: plays {name} of the base game")

# Textures named in code exist.
for path, text in sources.items():
    for name in re.findall(r'id\("(textures/[\w/]+\.png)"\)', text):
        check((ASSETS / name).is_file(), f"{path.name}: missing {name}")

# Literal translation keys exist.
prefixes = ("tablet.mantahcorp.", "command.mantahcorp.", "log.mantahcorp.", "item.mantahcorp.", "itemGroup.mantahcorp", "message.mantahcorp.", "hologram.mantahcorp.", "monitor.mantahcorp.", "center.mantahcorp.", "hud.mantahcorp.")
for path, text in sources.items():
    for key in re.findall(r'translatable\("([\w.]+)"\s*[,)]', text):
        check(key in lang or not key.startswith(prefixes), f"{path.name}: missing translation {key}")
    if path.name in ("Facility.java", "MindControl.java", "Doors.java", "Elevators.java", "Tracking.java", "Areas.java", "DinosaurTracker.java", "Domes.java", "Bays.java", "Medical.java", "Cameras.java", "CommandCenter.java", "Archive.java", "Storage.java", "Flights.java", "Power.java", "Laboratory.java", "Workshop.java", "Behavior.java"):
        for key in re.findall(r'[^\w]log\(Severity\.\w+,\s*"(\w+)"\s*,', text):
            check(f"log.mantahcorp.{key}" in lang, f"{path.name}: missing translation log.mantahcorp.{key}")
    if path.name == "CenterView.java":
        for key in re.findall(r'\bt\("([\w.]+\w)"\s*[,)]', text):
            check(f"center.mantahcorp.{key}" in lang, f"{path.name}: missing translation center.mantahcorp.{key}")

# Everything the laboratory can find out has its texts.
def constants(name):
    body = re.sub(r"/\*.*?\*/", "", sources[next(p for p in sources if p.name == name)], flags=re.S)
    return [n.lower() for n in re.findall(r"^    ([A-Z_]+)\(", body, re.M)]


for project in constants("Project.java"):
    for key in ("tablet.mantahcorp.project.%s", "tablet.mantahcorp.project.%s.about", "log.mantahcorp.research_started.%s", "log.mantahcorp.research_done.%s"):
        check(key % project in lang, f"missing translation {key % project}")
for upgrade in constants("Upgrade.java"):
    for key in ("tablet.mantahcorp.upgrade.%s", "log.mantahcorp.upgrade_ordered.%s", "log.mantahcorp.upgraded.%s", "tablet.mantahcorp.action.upgrade_%s"):
        check(key % upgrade in lang, f"missing translation {key % upgrade}")

# Whatever dinosaurs feel and do has its texts.
def words(name, enum):
    body = next(text for path, text in sources.items() if path.name == name)
    listed = re.search(r"enum " + enum + r" \{(.*?)[;}]", re.sub(r"/\*.*?\*/", "", body, flags=re.S), re.S)[1]
    return [w.lower() for w in re.findall(r"\b([A-Z_]{3,})\b", listed)]


for name, enum, keys in (("Comfort.java", "Cause", ("tablet.mantahcorp.behavior.cause_%s", "log.mantahcorp.stressed.%s")),
                         ("Temperament.java", "Temperament", ("tablet.mantahcorp.behavior.is_%s", "log.mantahcorp.character.%s")),
                         ("Mood.java", "Level", ("tablet.mantahcorp.behavior.level_%s",)),
                         ("Behavior.java", "Kind", ("tablet.mantahcorp.behavior.does_%s",)),
                         ("LivingSettings.java", "Outbreaks", ("tablet.mantahcorp.setting.value_%s",)),
                         ("Behavior.java", "Answer", ("message.mantahcorp.behavior.%s",)), ("Chauffeur.java", "Answer", ("message.mantahcorp.vehicle.%s",))):
    for word in words(name, enum):
        for key in keys:
            check(word == "started" or key % word in lang, f"missing translation {key % word}")

# Jurassic Reborn stays behind its gateway.
for path, text in sources.items():
    check("net.vit.jurassicreborn" not in text or path.name == "JurassicRebornGateway.java",
          f"{path.name}: only JurassicRebornGateway may use Jurassic Reborn classes")

if errors:
    for error in errors:
        print(f"::error title=Asset validation::{error}")
    sys.exit(1)
print(f"Assets are valid: {len(documents)} JSON files, {len(lang)} translations.")
