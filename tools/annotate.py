"""Shows the useful part of a log on the GitHub checks page: annotate.py <error|notice> <title> <file>"""
import re
import sys
from pathlib import Path

# GitHub cuts an annotation at 64 KB, and shows ten per step.
CHUNK = 12000
CHUNKS = 5
INTERESTING = re.compile(r"error:|warning:.*removal|ERROR|FATAL|Exception|FAILED|Caused by|^\s+at com\.silencedc|::error|"
                         r"What went wrong|Could not|expected:|failed|> Task .*FAILED|^\s+(symbol|location):|tour")

level, title, name = sys.argv[1:]
lines = Path(name).read_text("utf-8", errors="replace").splitlines()
if level == "error":
    keep = set(range(max(0, len(lines) - 60), len(lines)))
    for i, line in enumerate(lines):
        if INTERESTING.search(line):
            keep.update(range(i, min(len(lines), i + 3)))
    # Failed in-game tests go first, so a long log never hides them.
    failed = [line for line in lines if "LogTestReporter" in line or "Server load" in line or line.startswith("::error")]
    for i, line in enumerate(lines):
        if "Minecraft Crash Report" in line:
            failed += lines[i:i + 40]
            break
    lines = failed + [lines[i] for i in sorted(keep)]
text = "\n".join(line[:1500 if "LogTestReporter" in line else 400] for line in lines)
chunks = [text[i:i + CHUNK] for i in range(0, len(text), CHUNK)]
for chunk in chunks[:CHUNKS - 2] + chunks[max(CHUNKS - 2, len(chunks) - 2):]:
    print(f"::{level} title={title}::" + chunk.replace("%", "%25").replace("\r", "").replace("\n", "%0A"))
