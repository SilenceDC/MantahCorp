"""Starts a real dedicated server twice and checks that an escape in progress survives the restart."""
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUN = ROOT / "run"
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
        sys.exit(f"::error title=Server restart test::Never saw: {pattern}")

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
        sys.exit(f"::error title=Server restart test::Status never matched: {pattern}")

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
first.command("summon jurassicreborn:velociraptor 4 -60 4 {NoAI:1b}", "Summoned")
first.command(f"mantah dinosaur register {RAPTOR} Blue", "Registered Blue as D-001")
first.command('mantah area add "North Paddock" 0 -62 0 10 -50 10', "Created containment area")
first.command(f'mantah dinosaur assign {RAPTOR} "North Paddock"', "Assigned")
first.command("mantah response manual", "ask first")
first.command(f"tp {RAPTOR} 14 -60 14", "Teleported")
first.until_status(r"Escapes: 1")
first.stop()

second = Server()
second.expect(r"Facility online: 1 dinosaurs, 0 units, 1 areas, 1 open incidents", timeout=600)
second.until_status(r"1 registered, 1 loaded.*Escapes: 1.*ask first")
second.command(f"tp {RAPTOR} 4 -60 4", "Teleported")
second.until_status(r"Escapes: 0")
second.stop()
print("Server restart test passed.")
