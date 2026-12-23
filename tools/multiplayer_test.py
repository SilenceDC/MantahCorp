"""Installs a normal NeoForge server, puts the finished jar into it, and lets two real clients play there together."""
import re
import shutil
import struct
import subprocess
import sys
import threading
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUN = ROOT / "runs/production"
PROPERTIES = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text().splitlines() if "=" in line and not line.startswith("#"))
NEO = PROPERTIES["neo_version"]


class Process:
    def __init__(self, name, command, cwd):
        self.name = name
        self.lines = []
        self.process = subprocess.Popen(command, cwd=cwd, text=True, errors="replace", stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        ALL.append(self)
        threading.Thread(target=self._read, daemon=True).start()

    def _read(self):
        for line in self.process.stdout:
            self.lines.append(line.rstrip())
            print(f"[{self.name}] {line}", end="", flush=True)

    def expect(self, pattern, timeout=60, since=0):
        end = time.time() + timeout
        while time.time() < end:
            for line in self.lines[since:]:
                if match := re.search(pattern, line):
                    return match
            if self.process.poll() is not None:
                break
            time.sleep(0.1)
        fail(f"{self.name} never said: {pattern}")


ALL = []


def fail(reason):
    recent = " | ".join(line[-200:] for process in ALL for line in process.lines[-6:])
    print(f"::error title=Multiplayer test::{reason} | last lines: {recent}", flush=True)
    for process in ALL:
        process.process.kill()
    sys.exit(1)


def install():
    shutil.rmtree(RUN, ignore_errors=True)
    (RUN / "mods").mkdir(parents=True)
    installer = RUN / "installer.jar"
    urllib.request.urlretrieve(f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{NEO}/neoforge-{NEO}-installer.jar", installer)
    subprocess.run(["java", "-jar", installer.name, "--installServer"], cwd=RUN, check=True, stdout=subprocess.DEVNULL)
    built = [jar for jar in (ROOT / "build/libs").glob("*.jar") if "sources" not in jar.name]
    if len(built) != 1:
        sys.exit(f"Expected one jar, found {built}")
    for jar in built + list((ROOT / "build/dependency-jars").glob("*.jar")):
        shutil.copy(jar, RUN / "mods")
    print("Mods:", sorted(jar.name for jar in (RUN / "mods").iterdir()), flush=True)
    (RUN / "eula.txt").write_text("eula=true\n")
    (RUN / "user_jvm_args.txt").write_text("-Xmx3G\n")
    (RUN / "server.properties").write_text("online-mode=false\nlevel-type=minecraft\\:flat\nspawn-monsters=false\nspawn-animals=false\n"
                                           "level-seed=1\nmax-tick-time=-1\ngamemode=creative\nenforce-secure-profile=false\nspawn-protection=0\nview-distance=8\n")


def start():
    global server
    server = Process("server", ["bash", "run.sh", "nogui"], RUN)
    return server


def command(text, reply=None, timeout=60):
    since = len(server.lines)
    server.process.stdin.write(text + "\n")
    server.process.stdin.flush()
    if reply:
        return server.expect(reply, timeout, since)


def until(test, timeout=60):
    end = time.time() + timeout
    while time.time() < end:
        if command(test, "Test (passed|failed)").group(1) == "passed":
            return
        time.sleep(1)
    fail(f"Never passed: {test}")


counter = 0


def do(player, text, timeout=60):
    """Gives a player a task and returns when it is done."""
    global counter
    counter += 1
    since = len(clients[player].lines)
    command(f'tellraw {player} "do:{counter}:{text}"')
    clients[player].expect(rf"PLAYER {player} did {counter}:", timeout, since)


def place(player, x, y, z, yaw=0, pitch=0):
    command(f"tp {player} {x} {y} {z} {yaw} {pitch}", "Teleported")
    do(player, "wait 20")


# --- Reading what was saved ---

def read_nbt(path):
    import gzip
    data = gzip.decompress(path.read_bytes())
    at = 0

    def take(form):
        nonlocal at
        size = struct.calcsize(form)
        value = struct.unpack_from(form, data, at)[0]
        at += size
        return value

    def text():
        nonlocal at
        size = take(">H")
        at += size
        return data[at - size:at].decode("utf-8", "replace")

    def value(kind):
        if kind in (1, 2, 3, 4, 5, 6):
            return take({1: ">b", 2: ">h", 3: ">i", 4: ">q", 5: ">f", 6: ">d"}[kind])
        if kind == 8:
            return text()
        if kind in (7, 11, 12):
            return [take({7: ">b", 11: ">i", 12: ">q"}[kind]) for _ in range(take(">i"))]
        if kind == 9:
            of = take(">b")
            return [value(of) for _ in range(take(">i"))]
        found = {}
        while (of := take(">b")) != 0:
            name = text()
            found[name] = value(of)
        return found

    take(">b")
    text()
    return value(10)


def saved():
    everything = read_nbt(RUN / "world/data/mantahcorp_facility.dat")["data"]
    # Find the facility, however deep it lies.
    while "areas" not in everything:
        everything = next(v for v in everything.values() if isinstance(v, dict))
    return everything


install()
start()
server.expect(r"Facility online: 0 dinosaurs", 600)
print("::notice title=Multiplayer test::The finished jar starts on a normal NeoForge server", flush=True)
for line in ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 3000", "setworldspawn 0 -60 0", "forceload add 0 0"):
    command(line)

# A small facility: two consoles with a screen each, an elevator, a door, a dome and robots.
for x in (-10, 6):
    command(f"fill {x} -60 20 {x + 4} -58 20 mantahcorp:command_screen[facing=north]", "filled")
    command(f"setblock {x + 2} -60 17 mantahcorp:command_console[facing=north]", "Changed the block")
command("fill 20 -61 10 24 -61 14 mantahcorp:elevator_platform", "filled")
command("setblock 26 -61 12 mantahcorp:floor_marker", "Changed the block")
command("setblock 26 -45 12 mantahcorp:floor_marker", "Changed the block")
command("mantah connect 20 -61 10 24 -58 14", "Elevator connected")
command("setblock 22 -60 10 minecraft:stone", "Changed the block")
command("setblock 22 -60 11 mantahcorp:control_panel[facing=south]", "Changed the block")
command("fill -30 -60 0 -28 -58 0 mantahcorp:security_door", "filled")
command("mantah connect -30 -60 0 -28 -58 0", "Door connected")
command("setblock -27 -59 0 minecraft:stone", "Changed the block")
command("setblock -27 -59 1 mantahcorp:control_panel[facing=south]", "Changed the block")
LOCKED = "execute if block -27 -59 1 mantahcorp:control_panel[screen=locked]"  # Every panel shows a lockdown.
command("mantah dome build Oasis 0 -60 60 10 8 people", "Construction has started")
command('mantah area add "North Paddock" 40 -62 -40 60 -45 -20', "Created containment area")
command("mantah medical manual", "Medical response")
command("summon jurassicreborn:velociraptor 50 -60 -30 {NoAI:1b}", "Summoned")
command("mantah dinosaur register @e[type=jurassicreborn:velociraptor,limit=1] Blue", "Registered Blue")
command("setblock 0 -60 -20 mantahcorp:storage_bay", "Changed the block")
command("setblock 4 -56 -24 mantahcorp:security_camera[facing=down]", "Changed the block")
for i in range(6):
    command(f"summon mantahcorp:drone {-10 + 4 * i} -58 -10", "Summoned")



def packed(x, y, z):
    """A position the way Minecraft saves it."""
    value = (x & 0x3FFFFFF) << 38 | (z & 0x3FFFFFF) << 12 | (y & 0xFFF)
    return value - (1 << 64) if value >= 1 << 63 else value


ROUTE = f"[L;{packed(-40, -60, -30)}L,{packed(-40, -60, -40)}L,{packed(-30, -60, -35)}L]"
WALKER = f'execute if entity @e[type=mantahcorp:brad,nbt={{Order:"PATROL",Route:{ROUTE}}}]'
command(f'summon mantahcorp:brad -36 -60 -34 {{Order:"PATROL",Route:{ROUTE}}}', "Summoned")
until(WALKER)

clients = {}
for name, task in (("Alice", "runPlayerOne"), ("Bob", "runPlayerTwo")):
    folder = ROOT / f"runs/player{'One' if name == 'Alice' else 'Two'}"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "options.txt").write_text("onboardAccessibility:false\ntutorialStep:none\npauseOnLostFocus:false\nsoundCategory_master:0.0\nskipMultiplayerWarning:true\nrenderDistance:8\n")
    clients[name] = Process(name, ["./gradlew", task, "--console=plain"], ROOT)
    clients[name].expect(f"PLAYER {name} here", 900)
command("mantah access Alice security", "Alice")
command("list", "2 of a max")
command("gamemode creative @a")

# Both know the dome, and see its climate change.
for name in clients:
    do(name, "domes 1")
command("mantah dome climate Oasis arctic", "Changed the climate")
for name in clients:
    do(name, "climate ARCTIC")

# Somebody without access gets nothing, neither the tablet nor a lockdown sent by hand.
for name, x in (("Alice", -2), ("Bob", 2)):
    command(f"item replace entity {name} weapon.mainhand with mantahcorp:command_tablet", "Replaced")
    place(name, x, -60, 0)
do("Bob", "use")
do("Bob", "nothing")
do("Bob", "perform LOCKDOWN")
do("Bob", "wait 20")
command(LOCKED, "Test failed")
do("Alice", "use")
do("Alice", "tablet")
command("mantah access Bob staff", "Bob")
do("Bob", "use")
do("Bob", "tablet")
do("Bob", "section UNITS")
do("Alice", "section INFRASTRUCTURE")
do("Alice", "photo multiplayer_tablet")

# Alice starts a lockdown on her tablet. The door shuts for both, and Bob cannot end it.
do("Alice", "perform LOCKDOWN")
for name in clients:
    do(name, "state -29 -60 0 phase=closed")
until(LOCKED)
do("Bob", "perform LOCKDOWN")
do("Bob", "wait 30")
command(LOCKED, "Test passed")
command("mantah lockdown end", "Lockdown ended")
for name in clients:
    do(name, "close")

# Two consoles at once, each with its own page. Everybody sees both walls.
command("clear @a", "Removed")
place("Alice", -8, -60, 15)
place("Bob", 8, -60, 15)
do("Alice", "click -8 -60 17")
do("Bob", "click 8 -60 17")
for name in clients:
    do(name, "center")
do("Alice", "page FLEET")
do("Bob", "page DINOSAURS")
# The corner that holds a wall's state is the lowest one on the left, seen from the front.
def wall_corner(x):
    for corner in (x, x + 4):
        if command(f"execute if block {corner} -60 20 mantahcorp:command_screen[corner=true]", "Test (passed|failed)").group(1) == "passed":
            return f"{corner} -60 20"
    for corner in (x, x + 4):
        if command(f"execute if block {corner} -58 20 mantahcorp:command_screen[corner=true]", "Test (passed|failed)").group(1) == "passed":
            return f"{corner} -58 20"
    fail("No corner in the wall of screens")


left, right = wall_corner(-10), wall_corner(6)
for name in clients:
    do(name, f"wall {left} FLEET")
    do(name, f"wall {right} DINOSAURS")
do("Alice", "photo multiplayer_console")

# Alice raises a wall of drones from her console, Bob sees it and walks through it.
do("Alice", "barrier -14 -4 14 -4")
do("Bob", "close")
place("Bob", 0.5, -60, -9, 0, 5)
do("Bob", "links 5", 90)
do("Bob", "photo multiplayer_drones")
do("Bob", "walk 0", 60)
command("execute if entity @e[type=mantahcorp:drone,nbt={Order:\"BARRIER\"}]", "Test passed")
do("Alice", "close")

# Both ride the same elevator.
place("Alice", 21.5, -60, 12.5, 0, 20)
place("Bob", 23.5, -60, 12.5, 90, 0)
do("Alice", "click 22 -60 11")
do("Alice", "floor")
do("Bob", "wait 40")
do("Bob", "photo multiplayer_elevator")
for name, other in (("Alice", "Bob"), ("Bob", "Alice")):
    do(name, "ride -45", 90)
    do(name, f"other {other} -45")

# A robot goes into storage by hand.
command("summon mantahcorp:brad 2 -60 -20", "Summoned")
place("Bob", 0.5, -60, -23)
do("Bob", "click 0 -60 -20")
until("execute if block 0 -60 -20 mantahcorp:storage_bay[stored=1]")

# Bob drops out while he works at a console, and comes back.
place("Bob", 8, -60, 15)
do("Bob", "click 8 -60 17")
do("Bob", "center")
do("Bob", "rejoin", 120)
do("Bob", "domes 1")
do("Bob", "wait 40")
do("Bob", "click 8 -60 17")
do("Bob", "center")
do("Alice", f"wall {right} DINOSAURS")
ticks = command("tick query", r"Average time per tick: ([\d.]+)")
print(f"::notice title=Multiplayer test::Two players, {ticks.group(1)} ms per tick on the normal server", flush=True)

for name, client in clients.items():
    do(name, "quit")
    client.process.wait(timeout=180)
time.sleep(3)
command("stop")
server.process.wait(timeout=120)
before = saved()

start()
server.expect(r"Facility online: 1 dinosaurs, 8 units, 1 areas, 0 open incidents", 300)
until("execute if block 0 -60 -20 mantahcorp:storage_bay[stored=1]")
until("execute if entity @e[type=mantahcorp:drone,nbt={Order:\"BARRIER\"}]")
until(WALKER)
command("stop")
server.process.wait(timeout=120)
after = saved()

# Everything somebody built or decided is exactly what it was.
different = [key for key in ("areas", "domes", "stations", "chips", "trackers", "personnel", "infrastructure") if before.get(key) != after.get(key)]
if different or [u["id"] for u in before["units"]] != [u["id"] for u in after["units"]] or [u["name"] for u in before["units"]] != [u["name"] for u in after["units"]]:
    fail(f"Changed by the restart: {different or 'units'}")
names = {person.get("name") for person in after["personnel"]}
if not {"Alice", "Bob"} <= names:
    fail(f"Permissions are lost: {names}")

bad = [line for process in ALL for line in process.lines
       if re.search(r"/(ERROR|FATAL)\]", line) and "mantahcorp" in line.lower() or re.match(r"\s+at com\.silencedc", line) or "Exception caught during firing" in line]
if bad:
    fail(f"Errors in the log: {bad[:5]}")
print("Multiplayer test passed.")
