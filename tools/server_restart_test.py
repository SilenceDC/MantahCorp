"""Starts a real dedicated server twice and checks that an escape in progress survives the restart."""
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUN = ROOT / "run"
TRIKE = "@e[type=jurassicreborn:triceratops,limit=1]"
RAPTOR = "@e[type=jurassicreborn:velociraptor,limit=1]"


class Server:
    def __init__(self):
        self.lines = []
        self.process = subprocess.Popen(["./gradlew", "runServer", "--console=plain"], cwd=ROOT, text=True,
                                        stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        threading.Thread(target=self._read, daemon=True).start()

    def _read(self):
        for line in self.process.stdout:
            self.lines.append(line.rstrip())
            print(line, end="", flush=True)

    def expect(self, pattern, timeout=60, since=0):
        end = time.time() + timeout
        while time.time() < end:
            for line in self.lines[since:]:
                match = re.search(pattern, line)
                if match:
                    return match
            if self.process.poll() is not None:
                break
            time.sleep(0.2)
        self.fail(f"Never saw: {pattern}")

    def fail(self, reason):
        recent = " | ".join(line[-160:] for line in self.lines[-12:])
        print(f"::error title=Server restart test::{reason} | last lines: {recent}", flush=True)
        self.process.kill()
        sys.exit(1)

    def command(self, command, reply=None):
        since = len(self.lines)
        self.process.stdin.write(command + "\n")
        self.process.stdin.flush()
        if reply:
            self.expect(reply, since=since)

    def until_status(self, pattern, timeout=30):
        end = time.time() + timeout
        while time.time() < end:
            since = len(self.lines)
            self.command("mantah status", "Dinosaurs: ")
            if any(re.search(pattern, line) for line in self.lines[since:]):
                return
            time.sleep(1)
        self.fail(f"Status never matched: {pattern}")

    def until_passed(self, test, timeout=20):
        """For things that take a moment, such as a robot walking to its station."""
        end = time.time() + timeout
        while time.time() < end:
            since = len(self.lines)
            self.command(test, "Test (passed|failed)")
            if any("Test passed" in line for line in self.lines[since:]):
                return
            time.sleep(1)
        since = len(self.lines)
        self.command("execute as @e[type=mantahcorp:brad] run data get entity @s")
        time.sleep(2)
        self.fail(f"Never passed: {test}. Robot: {self.lines[since:]}")

    def stop(self):
        self.command("stop")
        self.process.wait(timeout=120)


RUN.mkdir(exist_ok=True)
(RUN / "eula.txt").write_text("eula=true\n")
(RUN / "server.properties").write_text(
    "online-mode=false\nlevel-type=minecraft\\:flat\nspawn-monsters=false\nspawn-animals=false\nlevel-seed=1\nmax-tick-time=-1\n")

first = Server()
first.expect(r"Facility online: 0 dinosaurs", timeout=900)
first.command("setworldspawn 0 -60 0", "spawn")
# Without players, Minecraft stops moving everything after 15 seconds, unless a chunk is kept loaded by hand.
first.command("forceload add 0 0", "force loaded|force load")
# This one starves without its AI, and nobody shall help it here.
first.command("mantah medical manual", "Medical response")
first.command("summon jurassicreborn:velociraptor 4 -60 4 {NoAI:1b}", "Summoned")
first.command(f"mantah dinosaur register {RAPTOR} Blue", "Registered Blue as D-001")
first.command('mantah area add "North Paddock" 0 -62 0 10 -50 10', "Created containment area")
first.command(f'mantah dinosaur assign {RAPTOR} "North Paddock"', "Assigned")
first.command(f"mantah tracker implant {RAPTOR}", "Implanted a tracker")
first.command("mantah area seal \"North Paddock\"", "Sealed North Paddock")
first.command("summon jurassicreborn:triceratops 20 -60 20", "Summoned")
first.command(f"mantah chip implant {TRIKE}", "Implanted a control chip")
first.command("mantah chip emergency", "Stopped 1 dinosaurs")
first.command("fill 20 -60 -10 22 -58 -10 mantahcorp:security_door", "filled")
first.command("mantah connect 20 -60 -10 22 -58 -10", "Door connected")
first.command("fill 26 -61 -12 28 -61 -10 mantahcorp:elevator_platform", "filled")
first.command("mantah connect 26 -61 -12 28 -61 -10", "Elevator connected")
first.command("mantah dome build Oasis -14 -60 4 10 8 people", "Construction has started")
time.sleep(8)
first.command("mantah dome climate Oasis desert", "Changed the climate of Oasis")
first.command("mantah lockdown start", "Lockdown started")
first.command("setblock 6 -60 -6 mantahcorp:brad_station", "Changed the block")
first.command("summon mantahcorp:brad 2 -60 -6 {Order:\"CHARGE\"}", "Summoned")
first.until_status(r"Units: 1")
first.command("mantah area add \"Ward\" 40 -62 0 50 -50 10", "Created containment area")
first.command("mantah area purpose Ward quarantine", "is now used for")
first.command("fill 40 -61 20 44 -61 30 mantahcorp:medical_floor", "filled")
first.command("setblock 39 -60 25 mantahcorp:treatment_arm", "Changed the block")
first.command("mantah connect 40 -61 20 44 -61 30", "Treatment bay connected")
first.command(f"data modify entity {TRIKE} Health set value 5f", "Modified")
first.until_status(r"Medical: 2 cases, 1 bays")
first.command("fill -20 -60 20 -18 -59 20 mantahcorp:command_screen", "filled")
first.command("setblock -19 -60 16 mantahcorp:command_console", "Changed the block")
first.command("setblock -24 -56 20 mantahcorp:security_camera[facing=down]", "Changed the block")
first.until_status(r"1 cameras, 1 screens, 0 reports")
first.command("setblock 30 -60 -20 mantahcorp:supply_depot", "Changed the block")
first.command('item replace block 30 -60 -20 container.0 with mantahcorp:meat_feed 20', "Replaced")
first.command("mantah setting supply_days next", "is now: 5")
first.command("mantah setting feeding next", "is now: off")
first.command("mantah setting power next", "is now: on")
first.command("fill 40 -60 -20 46 -60 -20 mantahcorp:power_cable", "filled")
first.command("setblock 39 -60 -20 mantahcorp:power_generator", "Changed the block")
first.command("item replace block 39 -60 -20 container.0 with minecraft:coal 20", "Replaced")
first.command("setblock 47 -60 -20 mantahcorp:battery_bank", "Changed the block")
first.command("setblock 43 -60 -19 mantahcorp:power_distributor", "Changed the block")
first.until_status(r"Power: on, 1 grids, 1 with power")
first.command("mantah response manual", "ask first")
first.command(f"tp {RAPTOR} 14 -60 14", "Teleported")
first.until_status(r"Escapes: 1")
first.until_passed("execute if block 6 -60 -6 mantahcorp:brad_station[charging=true]")
first.stop()

second = Server()
second.expect(r"Facility online: 2 dinosaurs, 1 units, 3 areas, 1 open incidents, 1 stations, 1 chips, 3 doors, 1 elevators, 1 domes, 2 trackers", timeout=600)
second.until_status(r"2 registered, 2 loaded.*Escapes: 1.*Chips: 1.*ask first")
second.until_status(r"Medical: 2 cases, 1 bays, ask first")
second.until_status(r"1 cameras, 1 screens, 0 reports")
second.until_status(r"1 depots, feeding off, a flight every 5 days\. Power: on, 1 grids, 1 with power")
second.command("setblock 42 -60 -20 minecraft:air", "Changed the block")
second.until_status(r"Power: on, 2 grids", timeout=60)
second.command("execute if data block 30 -60 -20 Items[{id:\"mantahcorp:meat_feed\",count:20}]", "Test passed")
second.command(f"tp {RAPTOR} 4 -60 4", "Teleported")
second.until_status(r"Escapes: 0")
second.until_status(r"1 cameras, 1 screens, 1 reports")
second.command("setblock -19 -60 20 minecraft:air", "Changed the block")
second.until_status(r"1 cameras, 3 screens, 1 reports")
second.command("fill -20 -60 20 -18 -59 20 minecraft:air", "filled")
second.until_status(r"1 cameras, 0 screens, 1 reports")
second.command("execute if block 6 -60 -6 mantahcorp:brad_station[charging=true]", "Test passed")
time.sleep(5)  # Longer than the drug lasts, so only a remembered order keeps it asleep.
second.command(f"execute unless data entity {TRIKE} {{TranquilizerTicks:0}}", "Test passed")
second.command("execute if block 21 -59 -10 mantahcorp:security_door[phase=closed]", "Test passed")
second.command("execute if block -14 -52 4 mantahcorp:dome_glass", "Test passed")
second.command("mantah dome remove Oasis", "Oasis is being taken down")
time.sleep(8)
second.command("execute if block -14 -52 4 minecraft:air", "Test passed")
second.command("mantah area unseal \"North Paddock\"", "Opened North Paddock again")
second.command(f"mantah tracker remove {RAPTOR}", "Removed the tracker")
second.command("mantah lockdown end", "Lockdown ended")
second.command(f"mantah chip remove {TRIKE}", "Removed the control chip")
second.stop()
print("Server restart test passed.")
